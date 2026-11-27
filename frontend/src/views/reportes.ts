import { downloadExportFile, exportDataset } from '../api/exports';
import { errorMessage } from '../api/http';
import { getCashBalanceReport, getOperationsReport } from '../api/reports';
import type {
  CashBalanceReportDto,
  ExportDataset,
  ExportFormat,
  OperationsReportDto,
  ReportFilters,
} from '../api/types';
import {
  el,
  clear,
  formatUtc,
  renderEmpty,
  renderError,
  renderLoading,
  selectField,
  textField,
  toast,
} from '../ui/dom';

/** Formato monetario a 2 decimales (solo presentación; los totales los calcula el backend). */
const fmt = (value: number | null): string => (value === null ? '—' : value.toFixed(2));

/** Tarjeta KPI compacta. */
function kpiCard(label: string, value: string): HTMLElement {
  return el('div', { class: 'card kpi-card' }, [
    el('span', { class: 'kpi-label', text: label }),
    el('span', { class: 'kpi-value', text: value }),
  ]);
}

type ReportTab = 'cash' | 'operations';

/**
 * Reportes y Exportación (Módulo 6, RF-32/RF-33): exclusivo del administrador
 * (función de supervisión, §9.2 del contrato; el router restringe la ruta).
 * Muestra el balance de caja consolidado y el reporte operativo con filtros de
 * fecha/cajero/turno, y descarga los datasets ventas/compras/anulaciones en
 * CSV o XLSX con el nombre de archivo que entrega el backend.
 */
export async function renderReportes(content: HTMLElement): Promise<void> {
  clear(content);
  content.appendChild(el('h1', { class: 'page-title', text: 'Reportes y Exportación' }));
  content.appendChild(
    el('p', {
      class: 'page-subtitle',
      text: 'Balance de caja, reporte operativo y exportación para auditoría externa (Módulo 6).',
    }),
  );

  let activeTab: ReportTab = 'cash';
  let currentFilters: ReportFilters = {};

  /* ------------------------------- Pestañas ------------------------------ */
  const tabsNav = el('div', { class: 'tabs', role: 'tablist' });
  const cashTabBtn = el('button', { class: 'tab-button active', type: 'button', role: 'tab', text: 'Cuadre de caja' });
  const opsTabBtn = el('button', { class: 'tab-button', type: 'button', role: 'tab', text: 'Reporte operativo' });
  tabsNav.append(cashTabBtn, opsTabBtn);

  const filtersCard = el('div', { class: 'card' });
  const resultsSection = el('section');
  const exportCard = el('div', { class: 'card' });
  content.append(tabsNav, filtersCard, resultsSection, exportCard);

  function setActiveTab(tab: ReportTab): void {
    activeTab = tab;
    cashTabBtn.classList.toggle('active', tab === 'cash');
    opsTabBtn.classList.toggle('active', tab === 'operations');
    void loadResults();
  }

  cashTabBtn.addEventListener('click', () => setActiveTab('cash'));
  opsTabBtn.addEventListener('click', () => setActiveTab('operations'));

  /* -------------------------------- Filtros ------------------------------ */
  const fromField = textField('Desde (fecha, inclusiva)', { type: 'date' });
  const toField = textField('Hasta (fecha, inclusiva)', { type: 'date' });
  const userField = textField('Cajero — userId (opcional)', { type: 'number', placeholder: 'Todos' });
  const shiftField = textField('Turno — cashShiftId (opcional)', { type: 'number', placeholder: 'Todos' });

  /** Lee y normaliza los filtros; devuelve null si el rango es inválido (espejo del 400 del backend). */
  function readFilters(): ReportFilters | null {
    const from = fromField.input.value.trim();
    const to = toField.input.value.trim();
    if (from !== '' && to !== '' && from > to) {
      fromField.setError('El rango de fechas no es válido');
      return null;
    }
    fromField.setError(null);
    const filters: ReportFilters = {};
    if (from !== '') filters.from = from;
    if (to !== '') filters.to = to;
    const userId = Number(userField.input.value);
    if (userField.input.value.trim() !== '' && Number.isFinite(userId)) filters.userId = userId;
    const cashShiftId = Number(shiftField.input.value);
    if (shiftField.input.value.trim() !== '' && Number.isFinite(cashShiftId)) filters.cashShiftId = cashShiftId;
    return filters;
  }

  const consultBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Consultar' });
  const clearBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Limpiar filtros' });
  consultBtn.addEventListener('click', () => {
    const filters = readFilters();
    if (filters === null) return;
    currentFilters = filters;
    void loadResults();
  });
  clearBtn.addEventListener('click', () => {
    fromField.input.value = '';
    toField.input.value = '';
    userField.input.value = '';
    shiftField.input.value = '';
    fromField.setError(null);
    currentFilters = {};
    void loadResults();
  });

  filtersCard.appendChild(el('h2', { class: 'card-title', text: 'Filtros' }));
  filtersCard.append(fromField.wrap, toField.wrap, userField.wrap, shiftField.wrap);
  filtersCard.appendChild(
    el('p', { class: 'muted', text: 'Fechas ISO AAAA-MM-DD inclusivas en UTC. Los filtros se combinan con AND.' }),
  );
  filtersCard.appendChild(el('div', { class: 'toolbar' }, [consultBtn, clearBtn]));

  /* ------------------------------- Resultados ---------------------------- */
  async function loadResults(): Promise<void> {
    renderLoading(resultsSection, 'Consultando reporte…');
    try {
      if (activeTab === 'cash') {
        renderCashReport(await getCashBalanceReport(currentFilters));
      } else {
        renderOpsReport(await getOperationsReport(currentFilters));
      }
    } catch (error) {
      renderError(resultsSection, errorMessage(error), () => void loadResults());
    }
  }

  function renderCashReport(report: CashBalanceReportDto): void {
    clear(resultsSection);
    resultsSection.appendChild(el('h2', { class: 'section-title', text: 'Cuadre de caja' }));
    const totals = report.totals;
    const grid = el('div', { class: 'kpi-grid' });
    grid.append(
      kpiCard('Turnos', String(report.shiftsCount)),
      kpiCard('Facturas', String(totals.invoicesCount)),
      kpiCard('Facturas anuladas', String(totals.voidedInvoicesCount)),
      kpiCard('Subtotal (Bs)', fmt(totals.subtotalLcu)),
      kpiCard('IVA (Bs)', fmt(totals.taxLcu)),
      kpiCard('IGTF (Bs)', fmt(totals.igtfLcu)),
      kpiCard('Ventas (Bs)', fmt(totals.salesLcu)),
      kpiCard('Efectivo cobrado (Bs)', fmt(totals.cashPaidLcu)),
      kpiCard('Efectivo cobrado (FC)', `$${fmt(totals.cashPaidFc)}`),
      kpiCard('Vueltos (Bs)', fmt(totals.changeGivenLcu)),
      kpiCard('Vueltos (FC)', `$${fmt(totals.changeGivenFc)}`),
      kpiCard('Electrónico (Bs)', fmt(totals.electronicLcu)),
      kpiCard('Efectivo esperado (Bs)', fmt(totals.expectedCashLcu)),
      kpiCard('Efectivo esperado (FC)', `$${fmt(totals.expectedCashFc)}`),
      kpiCard('Contado (Bs)', fmt(totals.finalCountedCashLcu)),
      kpiCard('Diferencia (Bs)', fmt(totals.differenceLcu)),
    );
    resultsSection.appendChild(grid);

    if (report.shifts.length === 0) {
      renderEmpty(resultsSection, 'No hay turnos de caja en el alcance de los filtros.');
      return;
    }

    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Turno', 'Cajero', 'Apertura', 'Cierre', 'Estado', 'Facturas', 'Facturado (Bs)', 'Esperado (Bs)', 'Fondo (Bs)', 'Fondo (FC)']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const shift of report.shifts) {
      const tr = el('tr');
      tr.append(
        el('td', { text: `#${shift.id}` }),
        el('td', { text: shift.cashierName }),
        el('td', { text: formatUtc(shift.openedAt) }),
        el('td', { text: shift.closedAt !== null ? formatUtc(shift.closedAt) : '—' }),
      );
      const statusCell = el('td');
      statusCell.appendChild(
        el('span', {
          class: shift.status === 'OPEN' ? 'badge badge-ok' : 'badge badge-muted',
          text: shift.statusLabel,
        }),
      );
      tr.appendChild(statusCell);
      tr.append(
        el('td', { text: String(shift.summary.invoicesCount) }),
        el('td', { text: fmt(shift.summary.totalInvoicedLcu) }),
        el('td', { text: fmt(shift.summary.expectedCashLcu) }),
        el('td', { text: fmt(shift.initialCashLcu) }),
        el('td', { text: `$${fmt(shift.initialCashFc)}` }),
      );
      body.appendChild(tr);
    }
    table.appendChild(body);
    resultsSection.appendChild(el('div', { class: 'table-wrap' }, [table]));
    resultsSection.appendChild(
      el('p', {
        class: 'muted',
        text: 'El contado y la diferencia consolidados solo suman turnos cerrados (un turno OPEN no tiene acta).',
      }),
    );
  }

  function renderOpsReport(report: OperationsReportDto): void {
    clear(resultsSection);
    resultsSection.appendChild(el('h2', { class: 'section-title', text: 'Reporte operativo' }));
    const grid = el('div', { class: 'kpi-grid' });
    grid.append(
      kpiCard('Facturas vendidas', String(report.sales.invoicesCount)),
      kpiCard('Ventas totales (Bs)', fmt(report.sales.totalLcu)),
      kpiCard('Subtotal (Bs)', fmt(report.sales.subtotalLcu)),
      kpiCard('IVA (Bs)', fmt(report.sales.taxLcu)),
      kpiCard('IGTF (Bs)', fmt(report.sales.igtfLcu)),
      kpiCard('Facturas anuladas', String(report.voids.voidedInvoicesCount)),
      kpiCard('Monto anulado (Bs)', fmt(report.voids.voidedTotalLcu)),
      kpiCard('Reintegradas al inventario', String(report.voids.reintegratedCount)),
      kpiCard('Mermas registradas', String(report.voids.wasteCount)),
      kpiCard('Compras (facturas)', String(report.purchases.invoicesCount)),
      kpiCard('Compras (Bs)', fmt(report.purchases.totalLcu)),
    );
    resultsSection.appendChild(grid);

    resultsSection.appendChild(el('h3', { class: 'card-title', text: 'Pagos por método' }));
    if (report.paymentsByMethod.length === 0) {
      renderEmpty(resultsSection, 'No hay pagos registrados en el alcance de los filtros.');
    } else {
      const table = el('table', { class: 'table' });
      const head = el('tr');
      for (const title of ['Método', 'Transacciones', 'Cobrado (Bs)', 'Cobrado (FC)', 'Vueltos (Bs)', 'Vueltos (FC)']) {
        head.appendChild(el('th', { scope: 'col', text: title }));
      }
      table.appendChild(el('thead', {}, [head]));
      const body = el('tbody');
      for (const row of report.paymentsByMethod) {
        const tr = el('tr');
        tr.append(
          el('td', { text: row.paymentMethodLabel }),
          el('td', { text: String(row.transactionsCount) }),
          el('td', { text: fmt(row.amountPaidLcu) }),
          el('td', { text: `$${fmt(row.amountPaidFc)}` }),
          el('td', { text: fmt(row.changeGivenLcu) }),
          el('td', { text: `$${fmt(row.changeGivenFc)}` }),
        );
        body.appendChild(tr);
      }
      table.appendChild(body);
      resultsSection.appendChild(el('div', { class: 'table-wrap' }, [table]));
    }
    resultsSection.appendChild(
      el('p', {
        class: 'muted',
        text: 'Las compras solo responden al rango de fechas; los filtros de cajero y turno no les aplican.',
      }),
    );
  }

  /* ------------------------------ Exportación ---------------------------- */
  const datasetField = selectField(
    'Dataset a exportar',
    [
      { value: 'sales', label: 'Ventas (incluidas las anuladas, con marca)' },
      { value: 'purchases', label: 'Compras' },
      { value: 'voids', label: 'Anulaciones' },
    ],
    'sales',
  );
  const csvBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Descargar CSV' });
  const xlsxBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Descargar Excel (.xlsx)' });

  async function onExport(format: ExportFormat): Promise<void> {
    const dataset = datasetField.input.value as ExportDataset;
    csvBtn.disabled = true;
    xlsxBtn.disabled = true;
    try {
      const file = await exportDataset(dataset, format, currentFilters);
      downloadExportFile(file);
      toast(`Archivo ${file.filename} descargado.`, 'success');
    } catch (error) {
      toast(errorMessage(error), 'error');
    } finally {
      csvBtn.disabled = false;
      xlsxBtn.disabled = false;
    }
  }

  csvBtn.addEventListener('click', () => void onExport('csv'));
  xlsxBtn.addEventListener('click', () => void onExport('xlsx'));

  exportCard.appendChild(el('h2', { class: 'card-title', text: 'Exportación para auditoría' }));
  exportCard.appendChild(datasetField.wrap);
  exportCard.appendChild(
    el('p', {
      class: 'muted',
      text: 'Las descargas aplican los filtros activos. El CSV es UTF-8 con BOM y el XLSX es un libro mínimo sin estilos.',
    }),
  );
  exportCard.appendChild(el('div', { class: 'toolbar' }, [csvBtn, xlsxBtn]));

  await loadResults();
}
