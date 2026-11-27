import { listPurchaseInvoices } from '../api/purchase-invoices';
import { el, renderEmpty, renderError, renderLoading, toast, errorMessage } from '../ui/dom';
import type { PurchaseInvoiceRecord } from '../db/index';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { PurchaseInvoiceDto } from '../api/types';

/** Registro de facturas de compra y entrada de inventario — CH-M02-08 (Must Have, RF-27). */
export async function renderFacturasCompra(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Facturas de Compra' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Registro de facturas de compra y entrada de inventario con actualización automática del costo promedio ponderado.' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva Factura de Compra' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Registro de factura de compra - formulario pendiente.', 'info');
  });

  // Cargar facturas desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    renderLoading(region, 'Cargando facturas de compra…');
    listPurchaseInvoices()
      .then((invoices) => {
        // Sincronizar con IndexedDB
        for (const inv of invoices) {
          upsertRecord('purchase_invoices', {
            id: inv.id,
            supplierId: inv.supplierId,
            invoiceNumber: inv.invoiceNumber,
            emissionDate: inv.emissionDate,
            totalAmount: inv.totalAmount,
            userId: inv.userId,
            createdAt: inv.createdAt,
            updatedAt: inv.updatedAt,
          });
        }
        markSynced('purchase_invoices');
        renderRegionContent(region, invoices);
      })
      .catch((error) => {
        const msg = errorMessage(error);
        getAll<PurchaseInvoiceRecord>('purchase_invoices')
          .then((dbData) => {
            if (dbData.length > 0) {
              toast('Mostrando datos locales (modo offline).', 'info');
              renderRegionContent(region, dbData.map((inv: PurchaseInvoiceRecord) => ({
        id: inv.id,
        supplierId: inv.supplierId,
        invoiceNumber: inv.invoiceNumber,
        emissionDate: inv.emissionDate,
        totalAmount: inv.totalAmount,
        userId: inv.userId,
        createdAt: String(inv.createdAt),
        updatedAt: inv.updatedAt,
      })));
            } else {
              renderError(region, msg, () => void renderFacturasCompra(content));
            }
          })
          .catch(() => renderError(region, msg, () => void renderFacturasCompra(content)));
      });
  }

  loadAndRender();

  function renderRegionContent(region: HTMLElement, invoices: PurchaseInvoiceDto[]): void {
    region.innerHTML = '';
    if (invoices.length === 0) {
      renderEmpty(region, 'No hay facturas de compra registradas. Use "Nueva Factura de Compra" para crear la primera.');
      return;
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Proveedor', 'N° Factura', 'Fecha', 'Total', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const inv of invoices) {
      body.appendChild(buildInvoiceRow(inv, region));
    }
    table.appendChild(body);

    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildInvoiceRow(inv: PurchaseInvoiceDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    const supplierText = inv.supplierId ? 'Proveedor ' + inv.supplierId : '-';
    tr.appendChild(el('td', { text: supplierText }));
    tr.appendChild(el('td', { text: inv.invoiceNumber }));
    tr.appendChild(el('td', { text: inv.emissionDate }));
    tr.appendChild(el('td', { text: '$' + inv.totalAmount.toFixed(2) }));

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Detalles', () => toast('Ver factura', 'info')));
    tr.appendChild(actions);
    return tr;
  }

  function makeButton(label: string, onClick: () => void): HTMLButtonElement {
    const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
    btn.addEventListener('click', onClick);
    return btn;
  }
}