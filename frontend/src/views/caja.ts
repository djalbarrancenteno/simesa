import { ApiError, errorMessage, isOffline } from '../api/http';
import { closeCashShift, getActiveCashShift, listCashShifts, openCashShift } from '../api/cashShifts';
import { collectPayment, generatePrebill, getInvoice, listInvoices, voidInvoice } from '../api/invoices';
import { listOrders } from '../api/orders';
import { getSystemConfig } from '../api/systemConfig';
import type {
  CashShiftDto,
  CashShiftSummaryDto,
  CollectPaymentRequest,
  CompanyDto,
  InventoryAction,
  InvoiceDto,
  OrderDto,
  PaymentMethod,
  PaymentRequestItem,
  PrebillDto,
} from '../api/types';
import { INVENTORY_ACTIONS, PAYMENT_METHODS } from '../api/types';
import { getCurrentUser } from '../auth/session';
import {
  getActiveCashShiftCache,
  getSystemConfigCache,
  listInvoicesCache,
  saveActiveCashShiftCache,
  saveInvoicesCache,
  saveSystemConfigCache,
} from '../db';
import { tabStrip } from '../ui/tabs';
import {
  el,
  clear,
  formatUtc,
  noticeBanner,
  renderEmpty,
  renderError,
  renderLoading,
  toast,
  selectField,
  textField,
} from '../ui/dom';
import type { FieldHandle } from '../ui/dom';
import { confirmDialog, openDialog } from '../ui/dialog';
import { renderReportesCaja } from './reportes';

/** Aviso de microcorte: la caja es 100 % en línea y su caché es solo lectura. */
const OFFLINE_NOTICE =
  'Sin conexión: mostrando el último turno conocido. Las operaciones de caja requieren conexión.';

/** Etiquetas en español de los métodos de pago (los códigos se comparan en inglés). */
const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  CASH_LCU: 'Efectivo Bs',
  CASH_FC: 'Efectivo Divisas',
  DEBIT_CARD: 'Tarjeta Débito',
  CREDIT_CARD: 'Tarjeta Crédito',
  TRANSFER: 'Transferencia',
  MOBILE_PAYMENT: 'Pago Móvil',
};

/** Métodos electrónicos: exigen número de referencia y se registran en Bs. */
const ELECTRONIC_METHODS: readonly PaymentMethod[] = [
  'DEBIT_CARD',
  'CREDIT_CARD',
  'TRANSFER',
  'MOBILE_PAYMENT',
];

const isElectronicMethod = (method: PaymentMethod): boolean =>
  (ELECTRONIC_METHODS as readonly string[]).includes(method);

const isCashMethod = (method: PaymentMethod): boolean =>
  method === 'CASH_LCU' || method === 'CASH_FC';

/** Formato monetario a 2 decimales (solo presentación; sin recálculos de impuestos). */
const fmt = (value: number): string => value.toFixed(2);

/** Parseo tolerante de montos: vacío o no numérico ⇒ null. */
function parseAmount(value: string): number | null {
  if (value.trim() === '') return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

/** Fila etiqueta/valor de un comprobante o acta. */
function kvRow(label: string, value: string): HTMLElement {
  return el('div', { class: 'receipt-row' }, [
    el('span', { class: 'muted', text: label }),
    el('span', { text: value }),
  ]);
}

/** Bloque de identidad del establecimiento embebido en comprobantes. */
function buildCompanyBlock(company: CompanyDto): HTMLElement {
  return el('div', { class: 'receipt-company' }, [
    el('strong', { text: company.companyName }),
    el('span', { class: 'muted', text: `RIF: ${company.companyTaxId}` }),
    el('span', { class: 'muted', text: `${company.address} · Tel: ${company.phone}` }),
  ]);
}

/** Filas del resumen de cobros del turno; presentación idéntica en tarjeta y acta. */
function buildSummaryRows(summary: CashShiftSummaryDto): HTMLElement {
  return el('div', { class: 'receipt' }, [
    kvRow('Facturas emitidas:', String(summary.invoicesCount)),
    kvRow('Facturas anuladas:', String(summary.voidedInvoicesCount)),
    kvRow('Total facturado (Bs):', fmt(summary.totalInvoicedLcu)),
    kvRow('Efectivo cobrado (Bs):', fmt(summary.cashPaidLcu)),
    kvRow('Efectivo cobrado (FC):', `$${fmt(summary.cashPaidFc)}`),
    kvRow('Vueltos dados (Bs):', fmt(summary.changeGivenLcu)),
    kvRow('Vueltos dados (FC):', `$${fmt(summary.changeGivenFc)}`),
    kvRow('IGTF cobrado (Bs):', fmt(summary.igtfCollectedLcu)),
    kvRow('Totales electrónicos (Bs):', fmt(summary.electronicTotalLcu)),
  ]);
}

/** Clase de badge según el signo de la diferencia del arqueo. */
function differenceBadgeClass(difference: number): string {
  if (difference > 0) return 'badge badge-ok';
  if (difference < 0) return 'badge badge-warn';
  return 'badge badge-muted';
}

/** Clase de badge por código de comanda (solo presentación del statusLabel). */
function orderBadgeClass(status: string): string {
  if (status === 'PREBILL') return 'badge badge-warn';
  if (status === 'SENT') return 'badge badge-ok';
  return 'badge badge-muted';
}

/**
 * Impresión web estándar sin librerías: crea `#print-area` en el body, lo
 * rellena con el título y el contenido clonado, invoca `window.print()` y lo
 * elimina al terminar.
 */
function printReceipt(title: string, node: HTMLElement): void {
  const area = document.createElement('div');
  area.id = 'print-area';
  area.appendChild(el('div', { class: 'print-title', text: title }));
  area.appendChild(node.cloneNode(true) as HTMLElement);
  document.body.appendChild(area);
  const cleanup = (): void => {
    window.removeEventListener('afterprint', cleanup);
    window.clearTimeout(guardTimer);
    if (area.isConnected) area.remove();
  };
  const guardTimer = window.setTimeout(cleanup, 2000);
  window.addEventListener('afterprint', cleanup);
  window.print();
}

/**
 * Caja y Facturación: turnos con arqueo, cuentas por cobrar con liquidación
 * multimoneda (Bs/USD con IVA e IGTF según el método), comprobantes con
 * correlativo asignado por el servidor y anulación exclusiva del
 * administrador. La caja opera 100 % en línea: sin turno abierto no se
 * puede cobrar.
 */
export async function renderCaja(content: HTMLElement, params: string[] = []): Promise<void> {
  const user = getCurrentUser();
  const isAdmin = user?.role === 'admin';
  // Enlace directo desde la comanda: #/caja/{número de comanda}.
  let preselectedOrderId =
    params.length > 0 && Number.isFinite(Number(params[0])) ? Number(params[0]) : null;

  renderLoading(content, 'Cargando caja…');

  /* ------------------------------- Cabecera ------------------------------ */
  const rateChip = el('span', { class: 'badge badge-muted', text: 'Tasa BCV: …' });
  void loadRateChip();

  const head = el('div', { class: 'page-head' }, [
    el('h1', { class: 'page-title', text: 'Caja y Facturación' }),
    el('p', { class: 'page-subtitle', text: 'Turnos de caja, cobros multimoneda y comprobantes.' }),
    rateChip,
  ]);
  content.innerHTML = '';
  content.appendChild(head);

  /* ------------------------------- Pestañas ------------------------------ */
  const tabHost = el('div');
  const tabs = tabStrip(
    [
      { key: 'turnos', label: 'Turnos y Cobros' },
      { key: 'cuentas', label: 'Cuentas por Cobrar' },
      { key: 'reportes', label: 'Reportes de Caja' },
    ],
    preselectedOrderId !== null ? 'cuentas' : 'turnos',
    (key) => showTab(key),
  );
  content.appendChild(tabs.element);
  content.appendChild(tabHost);
  let currentTab = preselectedOrderId !== null ? 'cuentas' : 'turnos';
  /** Turno activo vigente (para el historial de comprobantes del turno). */
  let currentShift: CashShiftDto | null = null;

  function showTab(key: string): void {
    currentTab = key;
    tabs.setActive(key);
    tabHost.innerHTML = '';
    if (key === 'turnos') {
      void renderTurnosTab(tabHost);
    } else if (key === 'cuentas') {
      void renderCuentasTab(tabHost);
    } else {
      void renderReportesTab(tabHost);
    }
  }

  /** Tasa BCV vigente para el encabezado (lectura; la edición es de administración). */
  async function loadRateChip(): Promise<void> {
    try {
      const config = await getSystemConfig();
      void saveSystemConfigCache(config).catch(() => undefined);
      rateChip.textContent = `Tasa BCV: 1 USD = ${fmt(config.exchangeRate)} Bs · IVA ${config.ivaPercentage}% · IGTF ${config.igtfPercentage}%`;
    } catch {
      const cached = await getSystemConfigCache().catch(() => undefined);
      if (cached) {
        rateChip.textContent = `Tasa BCV: 1 USD = ${fmt(cached.exchangeRate)} Bs (guardada)`;
      } else {
        rateChip.textContent = 'Tasa BCV no disponible';
      }
    }
  }

  /* ============================ Pestaña Turnos ============================ */

  async function renderTurnosTab(host: HTMLElement): Promise<void> {
    const shiftSection = el('section');
    const invoicesSection = el('section');
    host.append(shiftSection, invoicesSection);
    currentShift = await loadShiftCard(shiftSection);
    await loadInvoicesList(invoicesSection);
  }

  /**
   * Turno de caja del usuario: real, formulario de apertura (sin turno) o
   * caché de solo lectura ante microcortes (la emisión exige conexión).
   */
  async function loadShiftCard(section: HTMLElement): Promise<CashShiftDto | null> {
    clear(section);
    section.appendChild(el('h2', { class: 'section-title', text: 'Turno de caja' }));
    try {
      const shift = await getActiveCashShift();
      void saveActiveCashShiftCache(shift).catch(() => undefined);
      renderShiftCard(section, shift, false);
      return shift;
    } catch (error) {
      if (error instanceof ApiError && error.status === 404 && !isOffline(error)) {
        renderOpenShiftForm(section);
        return null;
      }
      // Fallo de red: caché de solo lectura filtrada por operador (nunca se
      // muestra el turno abierto de otro cajero en un equipo compartido).
      const cached = await getActiveCashShiftCache(getCurrentUser()?.id).catch(() => undefined);
      if (cached && cached.status === 'OPEN') {
        section.appendChild(noticeBanner('warn', OFFLINE_NOTICE));
        renderShiftCard(section, cached, true);
        return cached;
      }
      renderError(section, errorMessage(error), () => void renderTurnosTab(tabHost));
      return null;
    }
  }

  /** Tarjeta del turno abierto con los agregados calculados por el servidor. */
  function renderShiftCard(section: HTMLElement, shift: CashShiftDto, readOnly: boolean): void {
    const card = el('div', { class: 'card' });
    card.appendChild(el('h3', { class: 'card-title', text: `Turno #${shift.id}` }));
    const meta = el('div', { class: 'order-summary' }, [
      el('span', { class: shift.status === 'OPEN' ? 'badge badge-ok' : 'badge badge-muted', text: shift.statusLabel }),
      el('span', { text: `Cajero: ${shift.userFullName}` }),
      el('span', { text: `Apertura: ${formatUtc(shift.openedAt)}` }),
      el('span', { text: `Fondo inicial Bs: ${fmt(shift.initialCashLcu)}` }),
      el('span', { text: `Fondo inicial FC: $${fmt(shift.initialCashFc)}` }),
    ]);
    card.appendChild(meta);

    if (shift.closedAt) {
      card.appendChild(kvRow('Cierre:', formatUtc(shift.closedAt)));
      card.appendChild(kvRow('Efectivo contado (Bs):', fmt(shift.finalCountedCash ?? 0)));
      card.appendChild(kvRow('Efectivo esperado (Bs):', fmt(shift.expectedCashLcu ?? 0)));
      if (shift.difference !== null && shift.differenceLabel !== null) {
        card.appendChild(
          el('div', { class: 'receipt-row' }, [
            el('span', { class: 'muted', text: 'Diferencia del arqueo:' }),
            el('span', {
              class: differenceBadgeClass(shift.difference),
              text: `${shift.differenceLabel} (${fmt(shift.difference)} Bs)`,
            }),
          ]),
        );
      }
    }

    if (shift.summary) card.appendChild(buildSummaryRows(shift.summary));

    if (!readOnly && shift.status === 'OPEN') {
      const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar turno con arqueo' });
      closeBtn.addEventListener('click', () => void openCloseShiftDialog(shift));
      card.appendChild(closeBtn);
    }
    section.appendChild(card);
  }

  /** Formulario de apertura (el servidor responde 404 sin turno activo). */
  function renderOpenShiftForm(section: HTMLElement): void {
    const card = el('div', { class: 'card' });
    card.appendChild(el('h3', { class: 'card-title', text: 'Sin turno abierto' }));
    card.appendChild(
      el('p', {
        class: 'muted',
        text: 'Abra su turno de caja para poder cobrar comandas (un turno abierto por cajero).',
      }),
    );
    const lcuField = textField('Fondo inicial en Bs', { type: 'number', placeholder: '0.00' });
    const fcField = textField('Fondo inicial en divisas', { type: 'number', placeholder: '0.00' });
    const openBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Abrir turno' });
    openBtn.addEventListener('click', () => {
      const request: { initialCashLcu?: number; initialCashFc?: number } = {};
      const lcu = parseAmount(lcuField.input.value);
      const fc = parseAmount(fcField.input.value);
      // Solo se envían fondos positivos; el servidor asume 0.00 por omisión.
      if (lcu !== null && lcu > 0) request.initialCashLcu = Number(lcu.toFixed(2));
      if (fc !== null && fc > 0) request.initialCashFc = Number(fc.toFixed(2));
      openBtn.disabled = true;
      openCashShift(request)
        .then(() => {
          toast('Turno de caja abierto.', 'success');
          void showTab(currentTab);
        })
        .catch((error: unknown) => {
          openBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
    card.append(lcuField.wrap, fcField.wrap, openBtn);
    section.appendChild(card);
  }

  /** Diálogo de arqueo: efectivo contado en Bs obligatorio ≥ 0. */
  async function openCloseShiftDialog(shift: CashShiftDto): Promise<void> {
    const handle = openDialog('Cierre de turno y arqueo');
    const countedField = textField('Efectivo contado en Bolívares', { type: 'number', placeholder: '0.00' });
    handle.body.appendChild(countedField.wrap);
    handle.body.appendChild(
      el('p', {
        class: 'muted',
        text: 'El sistema calcula el efectivo esperado (apertura + efectivo cobrado − vueltos + IGTF) y la diferencia del arqueo.',
      }),
    );
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar turno' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const counted = parseAmount(countedField.input.value);
      if (counted === null || counted < 0) {
        countedField.setError('El efectivo contado es obligatorio y debe ser mayor o igual a 0');
        return;
      }
      confirmBtn.disabled = true;
      closeCashShift(shift.id, { finalCountedCash: Number(counted.toFixed(2)) })
        .then((acta) => {
          handle.close();
          openActaDialog(acta);
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /** Acta de cierre: diálogo no cancelable (el acta es inmutable). */
  function openActaDialog(acta: CashShiftDto): void {
    const handle = openDialog('Acta de cierre de turno');
    const closeButton = handle.dialog.querySelector<HTMLElement>('.dialog-close');
    if (closeButton) closeButton.hidden = true;
    handle.dialog.addEventListener('cancel', (event) => event.preventDefault());
    handle.dialog.addEventListener('click', (event) => {
      if (event.target === handle.dialog) event.stopPropagation();
    }, true);

    const actaContent = el('div', { class: 'receipt' });
    actaContent.appendChild(kvRow('Turno:', `#${acta.id}`));
    actaContent.appendChild(kvRow('Cajero:', acta.userFullName));
    actaContent.appendChild(kvRow('Apertura:', formatUtc(acta.openedAt)));
    actaContent.appendChild(kvRow('Fondo inicial (Bs):', fmt(acta.initialCashLcu)));
    actaContent.appendChild(kvRow('Fondo inicial (FC):', `$${fmt(acta.initialCashFc)}`));
    actaContent.appendChild(kvRow('Efectivo esperado (Bs):', fmt(acta.expectedCashLcu ?? 0)));
    actaContent.appendChild(kvRow('Efectivo esperado (FC):', `$${fmt(acta.expectedCashFc ?? 0)}`));
    actaContent.appendChild(kvRow('Efectivo contado (Bs):', fmt(acta.finalCountedCash ?? 0)));
    if (acta.difference !== null && acta.differenceLabel !== null) {
      actaContent.appendChild(
        el('div', { class: 'receipt-row' }, [
          el('span', { class: 'muted', text: 'Diferencia:' }),
          el('span', {
            class: differenceBadgeClass(acta.difference),
            text: `${acta.differenceLabel} (${fmt(acta.difference)} Bs)`,
          }),
        ]),
      );
    }
    actaContent.appendChild(kvRow('Cierre:', acta.closedAt ? formatUtc(acta.closedAt) : '—'));

    if (acta.summary) {
      actaContent.appendChild(el('h3', { class: 'card-title', text: 'Resumen del turno' }));
      actaContent.appendChild(buildSummaryRows(acta.summary));
    }
    handle.body.appendChild(actaContent);

    const printBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Imprimir acta' });
    printBtn.addEventListener('click', () => printReceipt('Acta de cierre de turno', actaContent));
    const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar' });
    closeBtn.addEventListener('click', () => handle.close());
    handle.footer.append(printBtn, closeBtn);
    handle.dialog.addEventListener('close', () => {
      void showTab(currentTab);
    });
  }

  /** Historial de comprobantes del turno activo (o global para el administrador). */
  async function loadInvoicesList(section: HTMLElement): Promise<void> {
    clear(section);
    section.appendChild(el('h2', { class: 'section-title', text: 'Comprobantes del turno' }));
    const region = el('div');
    section.appendChild(region);
    const shiftId = currentShift !== null && currentShift.status === 'OPEN' ? currentShift.id : null;
    try {
      const invoices = shiftId !== null ? await listInvoices({ cashShiftId: shiftId }) : await listInvoices();
      void saveInvoicesCache(invoices).catch(() => undefined);
      renderInvoicesTable(region, invoices, true);
    } catch (error) {
      if (isOffline(error)) {
        const cached = await listInvoicesCache().catch(() => [] as InvoiceDto[]);
        if (cached.length > 0) {
          region.appendChild(noticeBanner('warn', OFFLINE_NOTICE));
          renderInvoicesTable(region, cached, false);
          return;
        }
      }
      renderError(region, errorMessage(error), () => void loadInvoicesList(section));
    }
  }

  /** Tabla de comprobantes; `interactive` desactiva acciones desde caché. */
  function renderInvoicesTable(region: HTMLElement, invoices: InvoiceDto[], interactive: boolean): void {
    if (invoices.length === 0) {
      renderEmpty(region, 'Aún no hay comprobantes emitidos.');
      return;
    }
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Comprobante', 'Fecha de emisión', 'Mesa', 'Total (Bs)', 'Cajero', 'Estado']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const invoice of invoices) {
      const tr = el('tr');
      if (interactive) tr.style.cursor = 'pointer';
      tr.appendChild(el('td', { class: 'cell-code', text: invoice.sequentialNumber }));
      tr.appendChild(el('td', { class: 'cell-utc', text: formatUtc(invoice.emissionDate) }));
      tr.appendChild(el('td', { text: invoice.tableNumberIdentifier ?? '—' }));
      tr.appendChild(el('td', { text: fmt(invoice.totalAmount) }));
      tr.appendChild(el('td', { text: invoice.cashierName ?? '—' }));
      const statusCell = el('td');
      statusCell.appendChild(
        el('span', {
          class: invoice.voided ? 'badge badge-muted' : 'badge badge-ok',
          text: invoice.voided ? 'Anulada' : 'Emitida',
        }),
      );
      tr.appendChild(statusCell);
      if (interactive) {
        tr.addEventListener('click', () => void openInvoiceDetailDialog(invoice.id));
      }
      body.appendChild(tr);
    }
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  /* =========================== Pestaña Cuentas ============================= */

  /**
   * Cuentas por cobrar: comandas listas (pre-cuenta o enviadas con todo
   * servido) en una vista dividida; el panel derecho muestra el detalle de la
   * cuenta elegida y el botón de cobro.
   */
  async function renderCuentasTab(host: HTMLElement): Promise<void> {
    const splitView = el('div', { class: 'split-view' });
    const listRegion = el('div');
    const detailPane = el('div', { class: 'split-detail', hidden: '' });
    splitView.append(listRegion, detailPane);
    host.appendChild(splitView);

    let collectible: OrderDto[] = [];

    async function loadCollectible(): Promise<void> {
      renderLoading(listRegion, 'Buscando cuentas por cobrar…');
      try {
        const [prebillOrders, sentOrders] = await Promise.all([
          listOrders({ status: 'PREBILL' }),
          listOrders({ status: 'SENT' }),
        ]);
        const byId = new Map<number, OrderDto>();
        for (const order of [...prebillOrders, ...sentOrders]) {
          if (!byId.has(order.id)) byId.set(order.id, order);
        }
        collectible = [...byId.values()].sort((a, b) => a.id - b.id);
        renderCollectibleList();
        // Enlace directo desde la comanda: cobrar la cuenta indicada.
        if (preselectedOrderId !== null) {
          const target = preselectedOrderId;
          preselectedOrderId = null;
          if (collectible.some((order) => order.id === target)) {
            void onCollect(target);
          }
        }
      } catch (error) {
        renderError(listRegion, errorMessage(error), () => void loadCollectible());
      }
    }

    function renderCollectibleList(): void {
      listRegion.innerHTML = '';
      listRegion.appendChild(el('h2', { class: 'section-title', text: 'Cuentas por cobrar' }));
      if (collectible.length === 0) {
        renderEmpty(listRegion, 'No hay cuentas pendientes por cobrar.');
        detailPane.hidden = true;
        splitView.classList.remove('has-detail');
        return;
      }
      const table = el('table', { class: 'table' });
      const head = el('tr');
      for (const title of ['Cuenta', 'Mesa', 'Atiende', 'Comensales', 'Ítems', 'Subtotal (Bs)', 'Estado', '']) {
        head.appendChild(el('th', { scope: 'col', text: title }));
      }
      table.appendChild(el('thead', {}, [head]));
      const body = el('tbody');
      for (const order of collectible) {
        const tr = el('tr');
        tr.style.cursor = 'pointer';
        tr.appendChild(el('td', { class: 'cell-code', text: `#${order.id}` }));
        tr.appendChild(el('td', { text: order.tableNumberIdentifier }));
        tr.appendChild(el('td', { text: order.userFullName }));
        tr.appendChild(el('td', { text: String(order.dinersCount) }));
        tr.appendChild(el('td', { text: String(order.itemsCount) }));
        tr.appendChild(el('td', { text: fmt(order.subtotal) }));
        const statusCell = el('td');
        statusCell.appendChild(el('span', { class: orderBadgeClass(order.status), text: order.statusLabel }));
        tr.appendChild(statusCell);
        const actionsCell = el('td', { class: 'cell-actions' });
        const chargeBtn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Cobrar' });
        chargeBtn.addEventListener('click', () => void onCollect(order.id));
        actionsCell.appendChild(chargeBtn);
        tr.appendChild(actionsCell);
        tr.addEventListener('click', () => renderCuentaDetail(order));
        body.appendChild(tr);
      }
      table.appendChild(body);
      listRegion.appendChild(el('div', { class: 'table-wrap' }, [table]));
    }

    /** Detalle en vivo de la cuenta elegida (sin cambiar su estado). */
    function renderCuentaDetail(order: OrderDto): void {
      splitView.classList.add('has-detail');
      detailPane.hidden = false;
      detailPane.innerHTML = '';
      const closeRow = el('div', { class: 'sheet-close-row' });
      const closeBtn = el('button', {
        class: 'btn btn-ghost btn-sm',
        type: 'button',
        text: 'Cerrar',
        title: 'Cerrar el detalle de la cuenta',
      });
      closeBtn.addEventListener('click', () => {
        detailPane.hidden = true;
        splitView.classList.remove('has-detail');
      });
      closeRow.appendChild(closeBtn);
      detailPane.appendChild(closeRow);
      const info = el('div', { class: 'order-summary' }, [
        el('span', { class: 'badge badge-role', text: `Cuenta #${order.id}` }),
        el('span', { text: `Mesa ${order.tableNumberIdentifier}` }),
        el('span', { text: `Atiende: ${order.userFullName}` }),
        el('span', { text: `Comensales: ${order.dinersCount}` }),
        el('span', { text: `Subtotal: ${fmt(order.subtotal)} Bs` }),
        el('span', { text: `Ítems: ${order.itemsCount}` }),
      ]);
      detailPane.appendChild(info);
      const chargeBtn = el('button', { class: 'btn btn-primary btn-lg btn-block', type: 'button', text: 'Cobrar esta cuenta' });
      chargeBtn.addEventListener('click', () => void onCollect(order.id));
      detailPane.appendChild(chargeBtn);
      detailPane.appendChild(
        el('p', {
          class: 'muted',
          text: 'El sistema genera la pre-cuenta, calcula impuestos y liquida el cobro en el servidor.',
        }),
      );
    }

    /** Precuenta (idempotente) + panel de liquidación multimoneda. */
    function onCollect(orderId: number): Promise<void> {
      return generatePrebill(orderId)
        .then((prebill) => {
          openCollectionDialog(prebill);
        })
        .catch((error: unknown) => {
          // P. ej. aún hay productos en preparación: el servidor lo explica.
          toast(errorMessage(error), 'error');
          void loadCollectible();
        });
    }

    await loadCollectible();
  }

  /* --------------------------- Panel de liquidación --------------------------- */

  /** Fila de pago dinámica del panel de liquidación. */
  interface PaymentRow {
    rowEl: HTMLElement;
    method: FieldHandle;
    amount: FieldHandle;
    reference: FieldHandle;
    hint: HTMLElement;
    removeBtn: HTMLButtonElement;
  }

  /** Panel de cobro: pagos mixtos, IGTF informativo y vuelto del servidor. */
  function openCollectionDialog(prebill: PrebillDto): void {
    const handle = openDialog(
      `Cobro de cuenta #${prebill.orderId} — Mesa ${prebill.tableNumberIdentifier ?? '—'}`,
    );

    handle.body.appendChild(buildCompanyBlock(prebill.company));

    // Productos de la pre-cuenta.
    const itemsTable = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Producto', 'Cant.', 'P. Unit. (Bs)', 'Extras (Bs)', 'Total (Bs)']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    itemsTable.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const item of prebill.items) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: item.productName }));
      tr.appendChild(el('td', { text: String(item.quantity) }));
      tr.appendChild(el('td', { text: fmt(item.unitPrice) }));
      tr.appendChild(el('td', { text: item.modifiersTotal > 0 ? fmt(item.modifiersTotal) : '—' }));
      tr.appendChild(el('td', { text: fmt(item.lineTotal) }));
      body.appendChild(tr);
    }
    itemsTable.appendChild(body);
    handle.body.appendChild(el('div', { class: 'table-wrap' }, [itemsTable]));

    // Totales: SOLO los montos del servidor (el cliente no recalcula impuestos).
    const totals = el('div', { class: 'receipt' }, [
      kvRow('Subtotal:', `${fmt(prebill.subtotal)} Bs`),
      kvRow(`IVA (${prebill.taxRate}%):`, `${fmt(prebill.taxAmount)} Bs`),
      kvRow('IGTF:', `${fmt(prebill.igtfAmount)} Bs`),
      el('p', {
        class: 'muted',
        text: `El IGTF (${prebill.igtfRate}%) se cobra aparte en Bs sobre el efectivo en divisas.`,
      }),
      el('div', { class: 'receipt-row' }, [
        el('strong', { text: 'Total a cobrar:' }),
        el('strong', { class: 'receipt-total', text: `${fmt(prebill.totalAmount)} Bs` }),
      ]),
      el('p', {
        class: 'muted',
        text:
          `Equivalentes informativos a tasa ${prebill.exchangeRate}: ` +
          `Subtotal $${fmt(prebill.subtotalFc)} · IVA $${fmt(prebill.taxAmountFc)} · Total $${fmt(prebill.totalAmountFc)}`,
      }),
    ]);
    handle.body.appendChild(totals);

    // Datos fiscales opcionales: nunca bloquean el cobro.
    const clientNameField = textField('Nombre del cliente (opcional)', { maxlength: 150 });
    const clientTaxIdField = textField('Cédula / RIF (opcional)', { maxlength: 30 });
    handle.body.append(clientNameField.wrap, clientTaxIdField.wrap);

    // Pagos dinámicos (1..10).
    const rows: PaymentRow[] = [];
    const paymentsWrap = el('div');
    handle.body.appendChild(el('h3', { class: 'card-title', text: 'Formas de pago' }));
    handle.body.appendChild(paymentsWrap);
    const addPaymentBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Añadir pago' });
    handle.body.appendChild(addPaymentBtn);

    // Moneda del vuelto: el servidor calcula el monto; el cliente solo elige.
    const changeField = selectField(
      'Vuelto en',
      [
        { value: '', label: 'Moneda del último efectivo (predeterminado)' },
        { value: 'LCU', label: 'Bolívares' },
        { value: 'FC', label: 'Divisas' },
      ],
      '',
    );
    handle.body.appendChild(changeField.wrap);

    const coverage = el('p', { class: 'muted', 'aria-live': 'polite' });
    handle.body.appendChild(coverage);

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const collectBtn = el('button', { class: 'btn btn-primary btn-lg', type: 'button', text: 'Cobrar' });
    handle.footer.append(cancelBtn, collectBtn);
    cancelBtn.addEventListener('click', () => handle.close());

    /** Crea una fila de pago; refresca cobertura/vuelto/cobro en cada cambio. */
    function createPaymentRow(): PaymentRow {
      const methodField = selectField(
        'Forma de pago',
        PAYMENT_METHODS.map((method) => ({ value: method, label: PAYMENT_METHOD_LABELS[method] })),
        'CASH_LCU',
      );
      const amountField = textField('Monto en Bs', { type: 'number', placeholder: '0.00' });
      const referenceField = textField('N° de referencia', { maxlength: 100 });
      const hint = el('span', { class: 'muted' });
      const removeBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Quitar' });
      const rowEl = el('div', { class: 'payment-row' }, [
        methodField.wrap,
        amountField.wrap,
        referenceField.wrap,
        hint,
        removeBtn,
      ]);

      const row: PaymentRow = {
        rowEl,
        method: methodField,
        amount: amountField,
        reference: referenceField,
        hint,
        removeBtn,
      };

      const updateRowUi = (): void => {
        const method = row.method.input.value as PaymentMethod;
        const amountLabel = row.amount.wrap.querySelector('label');
        if (amountLabel) amountLabel.textContent = method === 'CASH_FC' ? 'Monto en $' : 'Monto en Bs';
        const electronic = isElectronicMethod(method);
        row.reference.wrap.hidden = !electronic;
        if (!electronic) row.reference.setError(null);
        const fc = parseAmount(row.amount.input.value) ?? 0;
        row.hint.textContent =
          method === 'CASH_FC' && fc > 0
            ? `≈ ${fmt(fc * prebill.exchangeRate)} Bs (a tasa ${prebill.exchangeRate})`
            : '';
      };

      const onRowChanged = (): void => {
        updateRowUi();
        updatePaymentUi();
      };

      row.method.input.addEventListener('change', onRowChanged);
      row.amount.input.addEventListener('input', onRowChanged);
      row.reference.input.addEventListener('input', onRowChanged);
      removeBtn.addEventListener('click', () => {
        const index = rows.indexOf(row);
        if (rows.length <= 1 || index < 0) return;
        rows.splice(index, 1);
        row.rowEl.remove();
        updatePaymentUi();
      });

      updateRowUi();
      return row;
    }

    /** Valida las filas y habilita/deshabilita el botón Cobrar. */
    function validateRows(): boolean {
      let valid = rows.length > 0;
      for (const row of rows) {
        const method = row.method.input.value as PaymentMethod;
        const amount = parseAmount(row.amount.input.value);
        if (amount === null || amount <= 0) {
          row.amount.setError('El monto del pago debe ser mayor a 0');
          valid = false;
        } else {
          row.amount.setError(null);
        }
        if (isElectronicMethod(method) && row.reference.input.value.trim() === '') {
          row.reference.setError('El número de referencia es obligatorio para pagos electrónicos');
          valid = false;
        } else {
          row.reference.setError(null);
        }
      }
      return valid;
    }

    /** Indicador informativo de cobertura contra el total (en Bs). */
    function updateCoverage(): void {
      let lcu = 0;
      let fc = 0;
      for (const row of rows) {
        const method = row.method.input.value as PaymentMethod;
        const amount = parseAmount(row.amount.input.value) ?? 0;
        if (method === 'CASH_FC') fc += amount;
        else lcu += amount;
      }
      const covered = lcu + fc * prebill.exchangeRate;
      coverage.textContent = `Cobertura: ${fmt(covered)} Bs de ${fmt(prebill.totalAmount)} Bs (indicativo; el servidor liquida el cobro).`;
    }

    function updatePaymentUi(): void {
      addPaymentBtn.disabled = rows.length >= 10;
      for (const row of rows) row.removeBtn.disabled = rows.length <= 1;
      const hasCash = rows.some((row) => isCashMethod(row.method.input.value as PaymentMethod));
      changeField.wrap.hidden = !hasCash;
      updateCoverage();
      collectBtn.disabled = !validateRows();
    }

    function addRow(): void {
      if (rows.length >= 10) return;
      const row = createPaymentRow();
      rows.push(row);
      paymentsWrap.appendChild(row.rowEl);
      updatePaymentUi();
    }

    addPaymentBtn.addEventListener('click', addRow);
    addRow();

    collectBtn.addEventListener('click', () => {
      if (!validateRows()) return;
      const payments: PaymentRequestItem[] = [];
      for (const row of rows) {
        const method = row.method.input.value as PaymentMethod;
        const amount = parseAmount(row.amount.input.value) ?? 0;
        // Coherencia por método: cada forma de pago envía solo su campo aplicable.
        const item: PaymentRequestItem = { paymentMethod: method };
        if (method === 'CASH_FC') item.amountPaidFc = Number(amount.toFixed(2));
        else item.amountPaidLcu = Number(amount.toFixed(2));
        if (isElectronicMethod(method)) item.referenceNumber = row.reference.input.value.trim();
        payments.push(item);
      }
      const request: CollectPaymentRequest = { payments };
      const clientName = clientNameField.input.value.trim();
      const clientTaxId = clientTaxIdField.input.value.trim();
      if (clientName !== '') request.clientName = clientName;
      if (clientTaxId !== '') request.clientTaxId = clientTaxId;
      const changeCurrency = changeField.input.value;
      if (changeCurrency === 'LCU' || changeCurrency === 'FC') request.changeCurrency = changeCurrency;

      collectBtn.disabled = true;
      collectPayment(prebill.orderId, request)
        .then((invoice) => {
          toast(`Factura ${invoice.sequentialNumber} emitida.`, 'success');
          handle.close();
          openReceiptDialog(invoice, prebill.company);
        })
        .catch((error: unknown) => {
          collectBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });

    updatePaymentUi();
  }

  /* ------------------------- Comprobante de la venta ------------------------- */

  /** Contenido del comprobante: identidad fiscal, líneas, totales sellados por
   *  el servidor, pagos con vueltos y (si aplica) el bloque de anulación. */
  function buildInvoiceContent(
    invoice: InvoiceDto,
    company: CompanyDto | null,
    showTableFreedNote: boolean,
  ): HTMLElement {
    const invoiceContent = el('div', { class: 'receipt' });
    if (company) invoiceContent.appendChild(buildCompanyBlock(company));
    invoiceContent.appendChild(kvRow('Comprobante:', invoice.sequentialNumber));
    invoiceContent.appendChild(kvRow('Fecha de emisión:', formatUtc(invoice.emissionDate)));
    invoiceContent.appendChild(kvRow('Mesa:', invoice.tableNumberIdentifier ?? '—'));
    invoiceContent.appendChild(kvRow('Cajero:', invoice.cashierName ?? '—'));
    invoiceContent.appendChild(kvRow('Cliente:', invoice.clientName));
    invoiceContent.appendChild(kvRow('Cédula / RIF:', invoice.clientTaxId));

    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Producto', 'Cant.', 'P. Unit. (Bs)', 'Subtotal (Bs)']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const detail of invoice.details) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: detail.productName }));
      tr.appendChild(el('td', { text: String(detail.quantity) }));
      tr.appendChild(el('td', { text: fmt(detail.unitPrice) }));
      tr.appendChild(el('td', { text: fmt(detail.subtotal) }));
      body.appendChild(tr);
    }
    table.appendChild(body);
    invoiceContent.appendChild(el('div', { class: 'table-wrap' }, [table]));

    invoiceContent.appendChild(
      el('div', { class: 'receipt' }, [
        kvRow('Subtotal:', `${fmt(invoice.subtotal)} Bs`),
        kvRow('IVA:', `${fmt(invoice.taxAmount)} Bs`),
        kvRow('IGTF (Bs):', fmt(invoice.igtfAmount)),
        el('div', { class: 'receipt-row' }, [
          el('strong', { text: 'Total:' }),
          el('strong', { class: 'receipt-total', text: `${fmt(invoice.totalAmount)} Bs` }),
        ]),
        el('p', { class: 'muted', text: `Tasa BCV aplicada: 1 USD = ${fmt(invoice.exchangeRate)} Bs` }),
      ]),
    );

    if (invoice.payments.length > 0) {
      invoiceContent.appendChild(el('h3', { class: 'card-title', text: 'Pagos' }));
      for (const payment of invoice.payments) {
        const line = el('div', { class: 'receipt-row' }, [
          el('span', { text: payment.paymentMethodLabel }),
          el('span', {
            text:
              (payment.amountPaidFc > 0 ? `$${fmt(payment.amountPaidFc)}` : `${fmt(payment.amountPaidLcu)} Bs`) +
              (payment.referenceNumber ? ` · Ref: ${payment.referenceNumber}` : ''),
          }),
        ]);
        invoiceContent.appendChild(line);
        if (payment.changeGivenLcu > 0) {
          invoiceContent.appendChild(kvRow('Vuelto (Bs):', fmt(payment.changeGivenLcu)));
        }
        if (payment.changeGivenFc > 0) {
          invoiceContent.appendChild(kvRow('Vuelto (FC):', `$${fmt(payment.changeGivenFc)}`));
        }
      }
    }

    if (invoice.voided) {
      invoiceContent.appendChild(el('h3', { class: 'card-title', text: 'Anulación' }));
      invoiceContent.appendChild(
        el('div', { class: 'receipt' }, [
          kvRow('Nota de anulación:', invoice.noteSequentialNumber ?? '—'),
          kvRow('Motivo:', invoice.voidReason ?? '—'),
          kvRow(
            'Acción sobre el inventario:',
            invoice.voidInventoryAction === 'REINTEGRATE'
              ? 'Reintegrado al inventario'
              : invoice.voidInventoryAction === 'WASTE'
                ? 'Registrado como merma'
                : '—',
          ),
          kvRow('Anulada:', invoice.voidedAt ? formatUtc(invoice.voidedAt) : '—'),
        ]),
      );
      invoiceContent.appendChild(el('span', { class: 'badge badge-muted', text: 'Anulada' }));
    }

    if (showTableFreedNote) {
      invoiceContent.appendChild(el('p', { class: 'muted', text: 'Mesa liberada.' }));
    }
    return invoiceContent;
  }

  /** Comprobante tras el cobro: al cerrarlo se refresca la pestaña. */
  function openReceiptDialog(invoice: InvoiceDto, company: CompanyDto): void {
    const handle = openDialog(`Comprobante ${invoice.sequentialNumber}`);
    const invoiceContent = buildInvoiceContent(invoice, company, true);
    handle.body.appendChild(invoiceContent);
    const printBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Imprimir' });
    printBtn.addEventListener('click', () => printReceipt('Comprobante de venta', invoiceContent));
    const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar' });
    closeBtn.addEventListener('click', () => handle.close());
    handle.footer.append(printBtn, closeBtn);
    handle.dialog.addEventListener('close', () => {
      void showTab(currentTab);
    });
  }

  /** Detalle completo de un comprobante. */
  async function openInvoiceDetailDialog(id: number): Promise<void> {
    try {
      const invoice = await getInvoice(id);
      openInvoiceDetailDialogFor(invoice);
    } catch (error) {
      toast(errorMessage(error), 'error');
    }
  }

  function openInvoiceDetailDialogFor(invoice: InvoiceDto): void {
    const handle = openDialog(`Factura ${invoice.sequentialNumber}`);
    handle.body.appendChild(buildInvoiceContent(invoice, null, false));
    const closeBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cerrar' });
    closeBtn.addEventListener('click', () => handle.close());
    handle.footer.appendChild(closeBtn);
    if (isAdmin && !invoice.voided) {
      const voidBtn = el('button', { class: 'btn btn-danger', type: 'button', text: 'Anular factura' });
      voidBtn.addEventListener('click', () => {
        handle.close();
        void openVoidDialog(invoice);
      });
      handle.footer.appendChild(voidBtn);
    }
  }

  /** Anulación: motivo obligatorio + decisión de reintegro o merma (solo admin). */
  async function openVoidDialog(invoice: InvoiceDto): Promise<void> {
    const handle = openDialog('Anular factura');
    const reasonField = textField('Motivo de anulación', { maxlength: 255 });
    const actionField = selectField(
      'Acción sobre el inventario',
      INVENTORY_ACTIONS.map((action) => ({
        value: action,
        label: action === 'REINTEGRATE' ? 'Reintegrar al inventario' : 'Registrar merma',
      })),
      'REINTEGRATE',
    );
    handle.body.appendChild(reasonField.wrap);
    handle.body.appendChild(actionField.wrap);
    handle.body.appendChild(
      el('p', {
        class: 'dialog-text',
        text: 'La comanda no se reabre y la mesa no se reocupa. La anulación no es reversible y emite su propia nota de crédito.',
      }),
    );
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const voidBtn = el('button', { class: 'btn btn-danger', type: 'button', text: 'Anular' });
    handle.footer.append(cancelBtn, voidBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    voidBtn.addEventListener('click', () => {
      const reason = reasonField.input.value.trim();
      if (reason === '') {
        reasonField.setError('El motivo de anulación es obligatorio');
        return;
      }
      void (async () => {
        const confirmed = await confirmDialog({
          title: 'Anular factura',
          message: `¿Anular la factura ${invoice.sequentialNumber}? Se emitirá una nota de anulación y la acción no es reversible.`,
          confirmLabel: 'Anular',
          danger: true,
        });
        if (!confirmed) return;
        voidBtn.disabled = true;
        voidInvoice(invoice.id, {
          reason,
          inventoryAction: actionField.input.value as InventoryAction,
        })
          .then((updated) => {
            handle.close();
            toast(`Factura anulada. Nota ${updated.noteSequentialNumber ?? ''} emitida.`, 'success');
            void showTab(currentTab);
            void openInvoiceDetailDialog(invoice.id);
          })
          .catch((error: unknown) => {
            voidBtn.disabled = false;
            toast(errorMessage(error), 'error');
          });
      })();
    });
  }

  /* =========================== Pestaña Reportes ============================ */

  /**
   * Reportes de caja: el administrador consulta el balance consolidado y el
   * reporte operativo con exportación; el cajero revisa el historial de sus
   * propios turnos.
   */
  async function renderReportesTab(host: HTMLElement): Promise<void> {
    if (isAdmin) {
      await renderReportesCaja(host);
      return;
    }
    const region = el('div');
    host.appendChild(region);
    renderLoading(region, 'Cargando su historial de turnos…');
    try {
      const shifts = await listCashShifts();
      renderShiftHistory(region, shifts);
    } catch (error) {
      renderError(region, errorMessage(error), () => void renderReportesTab(host));
    }
  }

  /** Historial de turnos del cajero autenticado con su resumen de cobros. */
  function renderShiftHistory(region: HTMLElement, shifts: CashShiftDto[]): void {
    clear(region);
    region.appendChild(el('h2', { class: 'section-title', text: 'Mis turnos de caja' }));
    if (shifts.length === 0) {
      renderEmpty(region, 'Todavía no tiene turnos registrados.');
      return;
    }
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Turno', 'Apertura', 'Cierre', 'Estado', 'Facturas', 'Facturado (Bs)', 'Efectivo esperado (Bs)', 'Diferencia']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const shift of shifts) {
      const tr = el('tr');
      tr.appendChild(el('td', { class: 'cell-code', text: `#${shift.id}` }));
      tr.appendChild(el('td', { class: 'cell-utc', text: formatUtc(shift.openedAt) }));
      tr.appendChild(el('td', { class: 'cell-utc', text: shift.closedAt ? formatUtc(shift.closedAt) : '—' }));
      const statusCell = el('td');
      statusCell.appendChild(
        el('span', {
          class: shift.status === 'OPEN' ? 'badge badge-ok' : 'badge badge-muted',
          text: shift.statusLabel,
        }),
      );
      tr.appendChild(statusCell);
      tr.appendChild(el('td', { text: shift.summary ? String(shift.summary.invoicesCount) : '—' }));
      tr.appendChild(el('td', { text: shift.summary ? fmt(shift.summary.totalInvoicedLcu) : '—' }));
      tr.appendChild(
        el('td', { text: shift.summary ? fmt(shift.summary.expectedCashLcu) : '—' }),
      );
      const diffCell = el('td');
      if (shift.difference !== null && shift.differenceLabel !== null) {
        diffCell.appendChild(
          el('span', {
            class: differenceBadgeClass(shift.difference),
            text: `${shift.differenceLabel} (${fmt(shift.difference)} Bs)`,
          }),
        );
      } else {
        diffCell.appendChild(el('span', { text: '—' }));
      }
      tr.appendChild(diffCell);
      body.appendChild(tr);
    }
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  showTab(currentTab);
}
