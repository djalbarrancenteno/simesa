import { ApiError, errorMessage, isOffline } from '../api/http';
import { closeCashShift, getActiveCashShift, openCashShift } from '../api/cashShifts';
import { collectPayment, generatePrebill, getInvoice, listInvoices, voidInvoice } from '../api/invoices';
import { listOrders } from '../api/orders';
import { getSystemConfig, updateSystemConfig } from '../api/systemConfig';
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
  SystemConfigDto,
  SystemConfigRequest,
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

/** Banner informativo de microcorte: la caché de caja es SOLO LECTURA. */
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

/** Bloque de identidad fiscal embebido en comprobantes (fuente: precuenta/config). */
function buildCompanyBlock(company: CompanyDto): HTMLElement {
  return el('div', { class: 'receipt-company' }, [
    el('strong', { text: company.companyName }),
    el('span', { class: 'muted', text: `RIF: ${company.companyTaxId}` }),
    el('span', { class: 'muted', text: `${company.address} · Tel: ${company.phone}` }),
  ]);
}

/** Filas del resumen de cobros del turno (CashShiftSummaryDto); presentación idéntica en card y acta. */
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
 * elimina en `afterprint` (con resguardo por temporizador).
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
 * Caja y Facturación (Módulo 5, RF-21…RF-35): turnos con arqueo (RN-08),
 * cobros multimoneda con IGTF y vuelto server-side (RN-02), facturación con
 * anulación admin-only (RN-07) y parámetros fiscales (RF-30/RF-31).
 * Caja es 100 % online: la caché IndexedDB es solo lectura para microcortes.
 */
export async function renderCaja(content: HTMLElement, params: string[] = []): Promise<void> {
  const user = getCurrentUser();
  const isAdmin = user?.role === 'admin';
  // Enlace directo desde comanda: #/caja/{orderId}.
  let preselectedOrderId = params.length > 0 && Number.isFinite(Number(params[0])) ? Number(params[0]) : null;

  renderLoading(content, 'Cargando caja…');

  const toolbar = el('div', { class: 'toolbar' });
  const refreshBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Actualizar' });
  toolbar.appendChild(refreshBtn);

  const shiftSection = el('section');
  const ordersSection = el('section');
  const invoicesSection = el('section');
  const configSection = el('section');

  clear(content);
  content.appendChild(el('h1', { class: 'page-title', text: 'Caja y Facturación' }));
  content.appendChild(
    el('p', {
      class: 'page-subtitle',
      text: 'Turno de caja, cobros multimoneda, facturación y parámetros fiscales (Módulo 5).',
    }),
  );
  content.append(toolbar, shiftSection, ordersSection, invoicesSection, configSection);

  refreshBtn.addEventListener('click', () => {
    void reloadAll();
  });

  /** Turno activo (real o cacheado) vigente en el último recargado. */
  let currentShift: CashShiftDto | null = null;
  /** Ids de comandas cobrables de la última lista cargada (para el enlace directo). */
  let collectibleIds: number[] = [];

  await reloadAll();

  /* ------------------------- Orquestación de secciones ------------------------- */

  async function reloadAll(): Promise<void> {
    const shift = await loadShift();
    // loadCollectibleOrders nunca rechaza (maneja sus propios errores).
    const orders = await loadCollectibleOrders();
    await Promise.allSettled([loadInvoicesList(), loadConfigCard()]);
    // Enlace directo #/caja/{orderId}: una sola vez, con turno abierto y comanda cobrable.
    if (preselectedOrderId !== null) {
      const target = preselectedOrderId;
      preselectedOrderId = null;
      if (shift !== null && shift.status === 'OPEN' && orders.includes(target)) {
        void onCollect(target);
      }
    }
  }

  /* ----------------------------- Sección 1: turno ----------------------------- */

  /**
   * Turno de caja del usuario: real, formulario de apertura (404) o caché de
   * solo lectura ante microcortes (la emisión fiscal exige conexión).
   */
  async function loadShift(): Promise<CashShiftDto | null> {
    clear(shiftSection);
    shiftSection.appendChild(el('h2', { class: 'section-title', text: 'Turno de caja' }));
    try {
      const shift = await getActiveCashShift();
      void saveActiveCashShiftCache(shift).catch(() => undefined);
      currentShift = shift;
      renderShiftCard(shift, false);
      return shift;
    } catch (error) {
      if (error instanceof ApiError && error.status === 404 && !isOffline(error)) {
        currentShift = null;
        renderOpenShiftForm();
        return null;
      }
      // Fallo de red: caché de solo lectura filtrada por operador (B-1: nunca
      // mostrar el turno OPEN cacheado de otro cajero en una tablet compartida).
      const cached = await getActiveCashShiftCache(getCurrentUser()?.id).catch(() => undefined);
      if (cached && cached.status === 'OPEN') {
        currentShift = cached;
        shiftSection.appendChild(noticeBanner('warn', OFFLINE_NOTICE));
        renderShiftCard(cached, true);
        return cached;
      }
      renderError(shiftSection, errorMessage(error), () => void loadShift());
      return null;
    }
  }

  /** Card del turno abierto con los agregados del resumen (calculados por el backend). */
  function renderShiftCard(shift: CashShiftDto, readOnly: boolean): void {
    const card = el('div', { class: 'card' });
    card.appendChild(el('h3', { class: 'card-title', text: `Turno #${shift.id}` }));
    const meta = el('div', { class: 'toolbar' }, [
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
            el('span', { class: differenceBadgeClass(shift.difference), text: `${shift.differenceLabel} (${fmt(shift.difference)} Bs)` }),
          ]),
        );
      }
    }

    const summary = shift.summary;
    if (summary) {
      card.appendChild(buildSummaryRows(summary));
    }

    if (!readOnly && shift.status === 'OPEN') {
      const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar turno con arqueo' });
      closeBtn.addEventListener('click', () => void openCloseShiftDialog(shift));
      card.appendChild(closeBtn);
    }
    shiftSection.appendChild(card);
  }

  /** Formulario de apertura (404 de GET /cash-shifts/active). Campos opcionales. */
  function renderOpenShiftForm(): void {
    const card = el('div', { class: 'card' });
    card.appendChild(el('h3', { class: 'card-title', text: 'No hay turno abierto' }));
    card.appendChild(
      el('p', { class: 'muted', text: 'Abra un turno de caja para poder cobrar comandas (un turno abierto por cajero).' }),
    );
    const lcuField = textField('Fondo inicial en Bs (LCU)', { type: 'number', placeholder: '0.00' });
    const fcField = textField('Fondo inicial en divisas (FC)', { type: 'number', placeholder: '0.00' });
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
          void reloadAll();
        })
        .catch((error: unknown) => {
          openBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
    card.append(lcuField.wrap, fcField.wrap, openBtn);
    shiftSection.appendChild(card);
  }

  /** Diálogo de arqueo: efectivo contado en Bs obligatorio ≥ 0. */
  async function openCloseShiftDialog(shift: CashShiftDto): Promise<void> {
    const handle = openDialog('Cierre de turno y arqueo');
    const countedField = textField('Efectivo contado en Bolívares', { type: 'number', placeholder: '0.00' });
    handle.body.appendChild(countedField.wrap);
    handle.body.appendChild(
      el('p', {
        class: 'muted',
        text: 'El servidor calcula el efectivo esperado (apertura + efectivo cobrado − vueltos + IGTF) y la diferencia del arqueo.',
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
    // No cancelable: sin botón × y bloqueando Escape/backdrop.
    const closeButton = handle.dialog.querySelector<HTMLElement>('.dialog-close');
    if (closeButton) closeButton.hidden = true;
    handle.dialog.addEventListener('cancel', (event) => event.preventDefault());
    handle.dialog.addEventListener('click', (event) => {
      if (event.target === handle.dialog) event.stopPropagation();
    }, true);

    const content = el('div', { class: 'receipt' });
    content.appendChild(kvRow('Turno:', `#${acta.id}`));
    content.appendChild(kvRow('Cajero:', acta.userFullName));
    content.appendChild(kvRow('Apertura:', formatUtc(acta.openedAt)));
    content.appendChild(kvRow('Fondo inicial (Bs):', fmt(acta.initialCashLcu)));
    content.appendChild(kvRow('Fondo inicial (FC):', `$${fmt(acta.initialCashFc)}`));
    content.appendChild(kvRow('Efectivo esperado (Bs):', fmt(acta.expectedCashLcu ?? 0)));
    content.appendChild(kvRow('Efectivo esperado (FC):', `$${fmt(acta.expectedCashFc ?? 0)}`));
    content.appendChild(kvRow('Efectivo contado (Bs):', fmt(acta.finalCountedCash ?? 0)));
    if (acta.difference !== null && acta.differenceLabel !== null) {
      content.appendChild(
        el('div', { class: 'receipt-row' }, [
          el('span', { class: 'muted', text: 'Diferencia:' }),
          el('span', { class: differenceBadgeClass(acta.difference), text: `${acta.differenceLabel} (${fmt(acta.difference)} Bs)` }),
        ]),
      );
    }
    content.appendChild(kvRow('Cierre:', acta.closedAt ? formatUtc(acta.closedAt) : '—'));

    const summary = acta.summary;
    if (summary) {
      content.appendChild(el('h3', { class: 'card-title', text: 'Resumen del turno' }));
      content.appendChild(buildSummaryRows(summary));
    }
    handle.body.appendChild(content);

    const printBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Imprimir acta' });
    printBtn.addEventListener('click', () => printReceipt('Acta de cierre de turno', content));
    const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar' });
    closeBtn.addEventListener('click', () => handle.close());
    handle.footer.append(printBtn, closeBtn);
    // Al cerrar el acta, la vista vuelve al estado "sin turno".
    handle.dialog.addEventListener('close', () => {
      void reloadAll();
    });
  }

  /* ------------------------ Sección 2: comandas para cobro ------------------------ */

  /** Comandas cobrables: PREBILL + SENT (dedupe por id), con acción de cobro idempotente. */
  async function loadCollectibleOrders(): Promise<number[]> {
    clear(ordersSection);
    ordersSection.appendChild(el('h2', { class: 'section-title', text: 'Comandas para cobro' }));
    const region = el('div');
    ordersSection.appendChild(region);
    try {
      const [prebillOrders, sentOrders] = await Promise.all([
        listOrders({ status: 'PREBILL' }),
        listOrders({ status: 'SENT' }),
      ]);
      const byId = new Map<number, OrderDto>();
      for (const order of [...prebillOrders, ...sentOrders]) {
        if (!byId.has(order.id)) byId.set(order.id, order);
      }
      const orders = [...byId.values()].sort((a, b) => a.id - b.id);
      collectibleIds = orders.map((order) => order.id);
      if (orders.length === 0) {
        renderEmpty(region, 'No hay comandas listas para cobro.');
        return collectibleIds;
      }
      const table = el('table', { class: 'table' });
      const head = el('tr');
      for (const title of ['Comanda', 'Mesa', 'Mesonero', 'Comensales', 'Ítems', 'Subtotal (Bs)', 'Estado', 'Acciones']) {
        head.appendChild(el('th', { scope: 'col', text: title }));
      }
      table.appendChild(el('thead', {}, [head]));
      const body = el('tbody');
      for (const order of orders) {
        const tr = el('tr');
        tr.appendChild(el('td', { text: `#${order.id}` }));
        tr.appendChild(el('td', { text: order.tableNumberIdentifier }));
        tr.appendChild(el('td', { text: order.userFullName }));
        tr.appendChild(el('td', { text: String(order.dinersCount) }));
        tr.appendChild(el('td', { text: String(order.itemsCount) }));
        tr.appendChild(el('td', { text: fmt(order.subtotal) }));
        const statusCell = el('td');
        statusCell.appendChild(el('span', { class: orderBadgeClass(order.status), text: order.statusLabel }));
        tr.appendChild(statusCell);
        const actionsCell = el('td');
        const chargeBtn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Cobrar' });
        chargeBtn.addEventListener('click', () => void onCollect(order.id));
        actionsCell.appendChild(chargeBtn);
        tr.appendChild(actionsCell);
        body.appendChild(tr);
      }
      table.appendChild(body);
      region.appendChild(el('div', { class: 'table-wrap' }, [table]));
      return collectibleIds;
    } catch (error) {
      collectibleIds = [];
      renderError(region, errorMessage(error), () => void loadCollectibleOrders());
      return collectibleIds;
    }
  }

  /** Precuenta (idempotente) + panel de cobro. Los errores del servidor se muestran tal cual. */
  function onCollect(orderId: number): Promise<void> {
    return generatePrebill(orderId)
      .then((prebill) => {
        openCollectionDialog(prebill);
      })
      .catch((error: unknown) => {
        // P. ej. RN-01: «No se puede cobrar: existen ítems pendientes…». Se refresca la tabla.
        toast(errorMessage(error), 'error');
        void loadCollectibleOrders();
      });
  }

  /* --------------------------- Sección 3: panel de cobro --------------------------- */

  /** Fila de pago dinámica del panel de cobro. */
  interface PaymentRow {
    rowEl: HTMLElement;
    method: FieldHandle;
    amount: FieldHandle;
    reference: FieldHandle;
    hint: HTMLElement;
    removeBtn: HTMLButtonElement;
  }

  /** Panel de cobro modal: pagos mixtos, IGTF informativo y vuelto pedido al servidor. */
  function openCollectionDialog(prebill: PrebillDto): void {
    const handle = openDialog(
      `Cobro de comanda #${prebill.orderId} — Mesa ${prebill.tableNumberIdentifier ?? '—'}`,
    );

    handle.body.appendChild(buildCompanyBlock(prebill.company));

    // Ítems de la precuenta.
    const itemsTable = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Producto', 'Cant.', 'P. Unit. (Bs)', 'Modif. (Bs)', 'Total (Bs)']) {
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

    // Totales: SOLO los montos del backend (sin recalcular impuestos en el cliente).
    const totals = el('div', { class: 'receipt' }, [
      kvRow(`Subtotal:`, `${fmt(prebill.subtotal)} Bs`),
      kvRow(`IVA (${prebill.taxRate}%):`, `${fmt(prebill.taxAmount)} Bs`),
      kvRow('IGTF:', `${fmt(prebill.igtfAmount)} Bs`),
      el('p', {
        class: 'muted',
        text: `IGTF (${prebill.igtfRate}%) se cobra aparte en Bs sobre el efectivo en divisas.`,
      }),
      el('div', { class: 'receipt-row' }, [
        el('strong', { text: 'Total a cobrar:' }),
        el('strong', { class: 'receipt-total', text: `${fmt(prebill.totalAmount)} Bs` }),
      ]),
      el('p', {
        class: 'muted',
        text: `Equivalentes informativos a tasa ${prebill.exchangeRate}: ` +
          `Subtotal $${fmt(prebill.subtotalFc)} · IVA $${fmt(prebill.taxAmountFc)} · Total $${fmt(prebill.totalAmountFc)}`,
      }),
    ]);
    handle.body.appendChild(totals);

    // Datos fiscales opcionales: NUNCA bloquean el cobro.
    const clientNameField = textField('Nombre del cliente (opcional)', { maxlength: 150 });
    const clientTaxIdField = textField('RIF/Cédula (opcional)', { maxlength: 30 });
    handle.body.append(clientNameField.wrap, clientTaxIdField.wrap);

    // Pagos dinámicos (1..10).
    const rows: PaymentRow[] = [];
    const paymentsWrap = el('div');
    handle.body.appendChild(el('h3', { class: 'card-title', text: 'Pagos' }));
    handle.body.appendChild(paymentsWrap);
    const addPaymentBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Añadir pago' });
    handle.body.appendChild(addPaymentBtn);

    // Moneda del vuelto: el servidor calcula el monto; el cliente solo elige moneda.
    const changeField = selectField(
      'Vuelto en',
      [
        { value: '', label: 'Moneda del último efectivo (predeterminado)' },
        { value: 'LCU', label: 'Bolívares (LCU)' },
        { value: 'FC', label: 'Divisas (FC)' },
      ],
      '',
    );
    handle.body.appendChild(changeField.wrap);

    const coverage = el('p', { class: 'muted', 'aria-live': 'polite' });
    handle.body.appendChild(coverage);

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const collectBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cobrar' });
    handle.footer.append(cancelBtn, collectBtn);
    cancelBtn.addEventListener('click', () => handle.close());

    /** Crea una fila de pago; actualiza cobertura/vuelto/cobro en cada cambio. */
    function createPaymentRow(): PaymentRow {
      const methodField = selectField(
        'Método de pago',
        PAYMENT_METHODS.map((method) => ({ value: method, label: PAYMENT_METHOD_LABELS[method] })),
        'CASH_LCU',
      );
      const amountField = textField('Monto en Bs', { type: 'number', placeholder: '0.00' });
      const referenceField = textField('N° de referencia', { maxlength: 100 });
      const hint = el('span', { class: 'muted' });
      const removeBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Quitar' });
      const rowEl = el('div', { class: 'field' }, [
        methodField.wrap,
        amountField.wrap,
        referenceField.wrap,
        hint,
        removeBtn,
      ]);

      const row: PaymentRow = { rowEl, method: methodField, amount: amountField, reference: referenceField, hint, removeBtn };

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

    /** Valida las filas y habilita/deshabilita el botón Cobrar (los datos fiscales NO bloquean). */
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

    /** Indicador informativo de cobertura contra el total de la precuenta (en Bs). */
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
        // Coherencia por método (RN-03/§4.8): cada método solo envía su campo aplicable.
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

  /* ------------------------- Comprobante / detalle de factura ------------------------- */

  /**
   * Contenido del comprobante: datos fiscales, líneas, totales sellados por el
   * servidor, pagos con vueltos y (si aplica) el bloque de anulación.
   */
  function buildInvoiceContent(invoice: InvoiceDto, company: CompanyDto | null, showTableFreedNote: boolean): HTMLElement {
    const content = el('div', { class: 'receipt' });
    if (company) content.appendChild(buildCompanyBlock(company));
    content.appendChild(kvRow('Comprobante:', invoice.sequentialNumber));
    content.appendChild(kvRow('Fecha de emisión:', formatUtc(invoice.emissionDate)));
    content.appendChild(kvRow('Mesa:', invoice.tableNumberIdentifier ?? '—'));
    content.appendChild(kvRow('Cajero:', invoice.cashierName ?? '—'));
    content.appendChild(kvRow('Cliente:', invoice.clientName));
    content.appendChild(kvRow('RIF/Cédula:', invoice.clientTaxId));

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
    content.appendChild(el('div', { class: 'table-wrap' }, [table]));

    content.appendChild(el('div', { class: 'receipt' }, [
      kvRow('Subtotal:', `${fmt(invoice.subtotal)} Bs`),
      kvRow('IVA:', `${fmt(invoice.taxAmount)} Bs`),
      kvRow('IGTF (Bs):', fmt(invoice.igtfAmount)),
      el('div', { class: 'receipt-row' }, [
        el('strong', { text: 'Total:' }),
        el('strong', { class: 'receipt-total', text: `${fmt(invoice.totalAmount)} Bs` }),
      ]),
      el('p', { class: 'muted', text: `Tasa BCV aplicada: 1 USD = ${fmt(invoice.exchangeRate)} Bs` }),
    ]));

    if (invoice.payments.length > 0) {
      content.appendChild(el('h3', { class: 'card-title', text: 'Pagos' }));
      for (const payment of invoice.payments) {
        const line = el('div', { class: 'receipt-row' }, [
          el('span', { text: payment.paymentMethodLabel }),
          el('span', {
            text:
              (payment.amountPaidFc > 0 ? `$${fmt(payment.amountPaidFc)}` : `${fmt(payment.amountPaidLcu)} Bs`) +
              (payment.referenceNumber ? ` · Ref: ${payment.referenceNumber}` : ''),
          }),
        ]);
        content.appendChild(line);
        if (payment.changeGivenLcu > 0) {
          content.appendChild(kvRow('Vuelto (Bs):', fmt(payment.changeGivenLcu)));
        }
        if (payment.changeGivenFc > 0) {
          content.appendChild(kvRow('Vuelto (FC):', `$${fmt(payment.changeGivenFc)}`));
        }
      }
    }

    if (invoice.voided) {
      content.appendChild(el('h3', { class: 'card-title', text: 'Anulación' }));
      content.appendChild(
        el('div', { class: 'receipt' }, [
          kvRow('Nota de anulación:', invoice.noteSequentialNumber ?? '—'),
          kvRow('Motivo:', invoice.voidReason ?? '—'),
          kvRow(
            'Acción sobre el inventario:',
            invoice.voidInventoryAction === 'REINTEGRATE'
              ? 'Reintegrar al inventario'
              : invoice.voidInventoryAction === 'WASTE'
                ? 'Registrar merma'
                : '—',
          ),
          kvRow('Anulada:', invoice.voidedAt ? formatUtc(invoice.voidedAt) : '—'),
        ]),
      );
      content.appendChild(el('span', { class: 'badge badge-muted', text: 'Anulada' }));
    }

    if (showTableFreedNote) {
      content.appendChild(el('p', { class: 'muted', text: 'Mesa liberada.' }));
    }
    return content;
  }

  /** Comprobante tras el cobro: al cerrarlo se recarga toda la vista. */
  function openReceiptDialog(invoice: InvoiceDto, company: CompanyDto): void {
    const handle = openDialog(`Comprobante ${invoice.sequentialNumber}`);
    const content = buildInvoiceContent(invoice, company, true);
    handle.body.appendChild(content);
    const printBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Imprimir' });
    printBtn.addEventListener('click', () => printReceipt('Comprobante de venta', content));
    const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar' });
    closeBtn.addEventListener('click', () => handle.close());
    handle.footer.append(printBtn, closeBtn);
    handle.dialog.addEventListener('close', () => {
      void reloadAll();
    });
  }

  /* ------------------------- Sección 4: historial de facturas ------------------------- */

  /** Historial del turno activo (o global para admin sin turno); caché solo lectura. */
  async function loadInvoicesList(): Promise<void> {
    clear(invoicesSection);
    invoicesSection.appendChild(el('h2', { class: 'section-title', text: 'Historial de facturas' }));
    const region = el('div');
    invoicesSection.appendChild(region);
    try {
      const shift = currentShift;
      const invoices =
        shift !== null ? await listInvoices({ cashShiftId: shift.id }) : await listInvoices();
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
      renderError(region, errorMessage(error), () => void loadInvoicesList());
    }
  }

  /** Tabla del historial; `interactive` desactiva acciones al servir desde caché. */
  function renderInvoicesTable(region: HTMLElement, invoices: InvoiceDto[], interactive: boolean): void {
    if (invoices.length === 0) {
      renderEmpty(region, 'No hay facturas emitidas todavía.');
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
      tr.appendChild(el('td', { text: invoice.sequentialNumber }));
      tr.appendChild(el('td', { text: formatUtc(invoice.emissionDate) }));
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

  /** Detalle completo de factura (GET /invoices/{id}). */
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

  /** Anulación (solo admin): motivo obligatorio + confirmación + nota ANU-… server-side. */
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
        text: 'La comanda NO se reabre y la mesa NO se reocupa. La anulación no es reversible.',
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
          message: `¿Anular la factura ${invoice.sequentialNumber}? Se emitirá una nota ANU-… y no es reversible.`,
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
            void loadInvoicesList();
            void openInvoiceDetailDialog(invoice.id);
          })
          .catch((error: unknown) => {
            voidBtn.disabled = false;
            toast(errorMessage(error), 'error');
          });
      })();
    });
  }

  /* --------------------- Sección 5: parámetros fiscales y tasa BCV --------------------- */

  /** Card de parámetros (lectura para todos; edición solo admin y con conexión). */
  async function loadConfigCard(): Promise<void> {
    clear(configSection);
    configSection.appendChild(el('h2', { class: 'section-title', text: 'Parámetros fiscales y tasa BCV' }));
    const region = el('div');
    configSection.appendChild(region);
    try {
      const config = await getSystemConfig();
      void saveSystemConfigCache(config).catch(() => undefined);
      renderConfigDisplay(region, config, false);
    } catch (error) {
      if (isOffline(error)) {
        const cached = await getSystemConfigCache().catch(() => undefined);
        if (cached) {
          region.appendChild(noticeBanner('warn', OFFLINE_NOTICE));
          renderConfigDisplay(region, cached, true);
          return;
        }
      }
      renderError(region, errorMessage(error), () => void loadConfigCard());
    }
  }

  function renderConfigDisplay(region: HTMLElement, config: SystemConfigDto, readOnly: boolean): void {
    const card = el('div', { class: 'card' });
    card.appendChild(el('div', { class: 'receipt' }, [
      el('div', { class: 'receipt-row' }, [
        el('span', { class: 'muted', text: 'Razón social:' }),
        el('span', { text: config.companyName }),
      ]),
      kvRow('RIF:', config.companyTaxId),
      kvRow('Dirección:', config.address),
      kvRow('Teléfono:', config.phone),
      el('div', { class: 'receipt-row' }, [
        el('strong', { text: 'Tasa BCV:' }),
        el('strong', { text: `1 USD = ${fmt(config.exchangeRate)} Bs` }),
      ]),
      kvRow('IVA:', `${config.ivaPercentage}%`),
      kvRow('IGTF:', `${config.igtfPercentage}%`),
      kvRow('Actualizado:', formatUtc(config.updatedAt)),
    ]));
    if (readOnly) {
      card.appendChild(el('p', { class: 'muted', text: 'Parámetros servidos desde la caché local (solo lectura).' }));
    } else if (isAdmin) {
      const editBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Actualizar parámetros' });
      editBtn.addEventListener('click', () => void openConfigDialog(config));
      card.appendChild(editBtn);
    }
    region.appendChild(card);
  }

  /** Diálogo de parámetros fiscales (RF-31): validaciones en cliente; fila única id=1. */
  async function openConfigDialog(config: SystemConfigDto): Promise<void> {
    const handle = openDialog('Parámetros fiscales');
    const nameField = textField('Razón social', { value: config.companyName, maxlength: 150 });
    const taxIdField = textField('RIF de la empresa', { value: config.companyTaxId, maxlength: 30 });
    const addressField = textField('Dirección fiscal', { value: config.address });
    const phoneField = textField('Teléfono', { value: config.phone, maxlength: 50 });
    const logoField = textField('Ruta del logo (opcional)', { value: config.logoPath ?? '', maxlength: 255 });
    const rateField = textField('Tasa BCV (Bs por USD)', { type: 'number', value: String(config.exchangeRate) });
    const ivaField = textField('IVA (%)', { type: 'number', value: String(config.ivaPercentage) });
    const igtfField = textField('IGTF (%)', { type: 'number', value: String(config.igtfPercentage) });
    handle.body.append(
      nameField.wrap,
      taxIdField.wrap,
      addressField.wrap,
      phoneField.wrap,
      logoField.wrap,
      rateField.wrap,
      ivaField.wrap,
      igtfField.wrap,
    );
    handle.body.appendChild(
      el('p', {
        class: 'muted',
        text: 'Los cambios aplican a cobros subsiguientes; las facturas emitidas no se recalculan.',
      }),
    );
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    saveBtn.addEventListener('click', () => {
      let valid = true;
      const requireText = (field: FieldHandle, message: string): void => {
        if (field.input.value.trim() === '') {
          field.setError(message);
          valid = false;
        } else {
          field.setError(null);
        }
      };
      const requireNumber = (field: FieldHandle, min: number, strict: boolean, message: string): void => {
        const value = parseAmount(field.input.value);
        if (value === null || (strict ? value <= min : value < min)) {
          field.setError(message);
          valid = false;
        } else {
          field.setError(null);
        }
      };
      requireText(nameField, 'La razón social es obligatoria');
      requireText(taxIdField, 'El RIF es obligatorio');
      requireText(addressField, 'La dirección es obligatoria');
      requireText(phoneField, 'El teléfono es obligatorio');
      requireNumber(rateField, 0, true, 'La tasa BCV debe ser mayor a 0');
      requireNumber(ivaField, 0, false, 'El IVA no puede ser negativo');
      requireNumber(igtfField, 0, false, 'El IGTF no puede ser negativo');
      if (!valid) return;

      const request: SystemConfigRequest = {
        companyName: nameField.input.value.trim(),
        companyTaxId: taxIdField.input.value.trim(),
        address: addressField.input.value.trim(),
        phone: phoneField.input.value.trim(),
        logoPath: logoField.input.value.trim() === '' ? null : logoField.input.value.trim(),
        exchangeRate: Number(rateField.input.value),
        ivaPercentage: Number(ivaField.input.value),
        igtfPercentage: Number(igtfField.input.value),
      };
      saveBtn.disabled = true;
      updateSystemConfig(request)
        .then(() => {
          handle.close();
          toast('Parámetros actualizados.', 'success');
          void loadConfigCard();
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }
}
