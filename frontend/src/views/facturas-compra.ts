import { errorMessage, isOffline } from '../api/http';
import { createPurchaseInvoice, listPurchaseInvoices } from '../api/purchase-invoices';
import { listSuppliers } from '../api/suppliers';
import { listSupplies } from '../api/supplies';
import type { PurchaseDetailRequest, PurchaseInvoiceDto, SupplierDto, SupplyDto } from '../api/types';
import { openDialog } from '../ui/dialog';
import {
  el,
  noticeBanner,
  renderEmpty,
  renderError,
  renderLoading,
  selectField,
  textField,
  toast,
} from '../ui/dom';

/**
 * Compras: registro de facturas del proveedor con sus líneas de insumos. Al
 * guardar, el sistema incrementa las existencias y actualiza el costo promedio
 * ponderado de cada insumo comprado.
 */
export async function renderFacturasCompra(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Compras a proveedores' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Registrar compra' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    void openPurchaseForm(reload);
  });

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando compras…');
    try {
      renderInvoices(await listPurchaseInvoices());
    } catch (error) {
      if (isOffline(error)) {
        region.appendChild(noticeBanner('warn', 'Sin conexión: el registro de compras requiere del servidor.'));
        return;
      }
      renderError(region, errorMessage(error), () => void reload());
    }
  }

  function renderInvoices(invoices: PurchaseInvoiceDto[]): void {
    region.innerHTML = '';
    if (invoices.length === 0) {
      renderEmpty(region, 'No hay compras registradas todavía.');
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Proveedor', 'N° de factura', 'Fecha', 'Total', 'Insumos', 'Detalle']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const invoice of invoices) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: invoice.supplierName ?? `Proveedor #${invoice.supplierId}` }));
      tr.appendChild(el('td', { class: 'cell-code', text: invoice.invoiceNumber }));
      tr.appendChild(el('td', { text: invoice.emissionDate }));
      tr.appendChild(el('td', { text: `${invoice.totalAmount.toFixed(2)} Bs` }));
      tr.appendChild(el('td', { text: String(invoice.details?.length ?? 0) }));
      const actionsCell = el('td', { class: 'cell-actions' });
      const detailBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Ver' });
      detailBtn.addEventListener('click', () => openInvoiceDetail(invoice));
      actionsCell.appendChild(detailBtn);
      tr.appendChild(actionsCell);
      body.appendChild(tr);
    }
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  /** Detalle de la compra con sus líneas. */
  function openInvoiceDetail(invoice: PurchaseInvoiceDto): void {
    const handle = openDialog(`Compra ${invoice.invoiceNumber}`);
    const box = el('div', { class: 'receipt' }, [
      el('strong', { text: invoice.supplierName ?? `Proveedor #${invoice.supplierId}` }),
      el('span', { class: 'muted', text: `Fecha: ${invoice.emissionDate}` }),
      el('span', { class: 'muted', text: `Total: ${invoice.totalAmount.toFixed(2)} Bs` }),
    ]);
    handle.body.appendChild(box);
    if ((invoice.details ?? []).length > 0) {
      const table = el('table', { class: 'table' });
      const headRow = el('tr');
      for (const title of ['Insumo', 'Cantidad', 'Costo unit. (Bs)']) {
        headRow.appendChild(el('th', { scope: 'col', text: title }));
      }
      table.appendChild(el('thead', {}, [headRow]));
      const body = el('tbody');
      for (const detail of invoice.details ?? []) {
        const tr = el('tr');
        tr.appendChild(el('td', { text: detail.supplyName ?? `Insumo #${detail.supplyId}` }));
        tr.appendChild(el('td', { text: String(detail.quantityPurchased) }));
        tr.appendChild(el('td', { text: detail.unitCost.toFixed(2) }));
        body.appendChild(tr);
      }
      table.appendChild(body);
      handle.body.appendChild(el('div', { class: 'table-wrap' }, [table]));
    } else {
      handle.body.appendChild(el('p', { class: 'muted', text: 'Sin líneas de insumos registradas.' }));
    }
    const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cerrar' });
    closeBtn.addEventListener('click', () => handle.close());
    handle.footer.appendChild(closeBtn);
  }

  void reload();
}

/**
 * Diálogo de registro de compra: proveedor, número de factura, fecha, total y
 * una o más líneas de insumos (cantidad y costo unitario).
 */
async function openPurchaseForm(afterSave: () => Promise<void>): Promise<void> {
  let suppliers: SupplierDto[] = [];
  let supplies: SupplyDto[] = [];
  try {
    [suppliers, supplies] = await Promise.all([listSuppliers(true), listSupplies({ isActive: true })]);
  } catch (error) {
    toast(errorMessage(error), 'error');
    return;
  }
  if (suppliers.length === 0) {
    toast('Registre primero un proveedor activo.', 'info');
    return;
  }
  if (supplies.length === 0) {
    toast('Registre primero insumos activos para detallar la compra.', 'info');
    return;
  }

  const handle = openDialog('Registrar compra');
  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);
  const supplierField = selectField(
    'Proveedor',
    suppliers.map((s) => ({ value: String(s.id), label: s.name })),
  );
  const numberField = textField('N° de factura del proveedor', { maxlength: 50 });
  const dateField = textField('Fecha de emisión', { type: 'date' });
  const totalField = textField('Monto total de la factura (Bs)', { type: 'number', placeholder: '0.00' });
  handle.body.append(supplierField.wrap, numberField.wrap, dateField.wrap, totalField.wrap);

  handle.body.appendChild(el('h3', { class: 'card-title', text: 'Insumos comprados' }));
  const linesBox = el('div');
  handle.body.appendChild(linesBox);
  const addLineBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: '+ Insumo comprado' });
  handle.body.appendChild(addLineBtn);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Registrar compra' });
  handle.footer.append(cancelBtn, saveBtn);
  cancelBtn.addEventListener('click', () => handle.close());

  interface LineHandles {
    rowEl: HTMLElement;
    supply: HTMLSelectElement;
    quantity: HTMLInputElement;
    cost: HTMLInputElement;
  }
  const lines: LineHandles[] = [];

  function addLine(): void {
    const rowEl = el('div', { class: 'payment-row' });
    const supplySelect = el('select', { class: 'input', 'aria-label': 'Insumo' });
    for (const supply of supplies) {
      supplySelect.appendChild(
        el('option', { value: String(supply.id), text: `${supply.name} (${supply.unitPurchase})` }),
      );
    }
    const quantityInput = el('input', { class: 'input', type: 'number', min: '0', step: 'any', placeholder: 'Cantidad', 'aria-label': 'Cantidad comprada' });
    const costInput = el('input', { class: 'input', type: 'number', min: '0', step: 'any', placeholder: 'Costo unitario', 'aria-label': 'Costo unitario' });
    const removeBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Quitar' });
    const line: LineHandles = { rowEl, supply: supplySelect, quantity: quantityInput, cost: costInput };
    removeBtn.addEventListener('click', () => {
      const index = lines.indexOf(line);
      if (lines.length <= 1 || index < 0) return;
      lines.splice(index, 1);
      rowEl.remove();
    });
    const wrapSupply = el('div', { class: 'field' }, [
      el('label', { text: 'Insumo' }),
      supplySelect,
    ]);
    const wrapQty = el('div', { class: 'field' }, [
      el('label', { text: 'Cantidad (unidad de compra)' }),
      quantityInput,
    ]);
    const wrapCost = el('div', { class: 'field' }, [
      el('label', { text: 'Costo por unidad (Bs)' }),
      costInput,
    ]);
    rowEl.append(wrapSupply, wrapQty, wrapCost, removeBtn);
    linesBox.appendChild(rowEl);
    lines.push(line);
  }

  addLineBtn.addEventListener('click', addLine);
  addLine();

  saveBtn.addEventListener('click', () => {
    alertNode.hidden = true;
    const supplierId = Number(supplierField.input.value);
    const invoiceNumber = numberField.input.value.trim();
    const emissionDate = dateField.input.value;
    const totalAmount = Number(totalField.input.value);
    let valid = true;
    if (!Number.isInteger(supplierId) || supplierId <= 0) {
      supplierField.setError('Seleccione un proveedor.');
      valid = false;
    } else supplierField.setError(null);
    if (invoiceNumber.length === 0) {
      numberField.setError('El número de factura es obligatorio.');
      valid = false;
    } else numberField.setError(null);
    if (emissionDate === '') {
      dateField.setError('Indique la fecha de emisión.');
      valid = false;
    } else dateField.setError(null);
    if (!Number.isFinite(totalAmount) || totalAmount <= 0) {
      totalField.setError('El monto total debe ser mayor a 0.');
      valid = false;
    } else totalField.setError(null);

    const details: PurchaseDetailRequest[] = [];
    for (const line of lines) {
      const supplyId = Number(line.supply.value);
      const quantity = Number(line.quantity.value);
      const unitCost = Number(line.cost.value);
      if (!Number.isInteger(supplyId) || supplyId <= 0) {
        alertNode.textContent = 'Seleccione un insumo válido en todas las líneas.';
        alertNode.hidden = false;
        valid = false;
        break;
      }
      if (!Number.isFinite(quantity) || quantity <= 0) {
        alertNode.textContent = 'Las cantidades compradas deben ser mayores a 0.';
        alertNode.hidden = false;
        valid = false;
        break;
      }
      if (!Number.isFinite(unitCost) || unitCost <= 0) {
        alertNode.textContent = 'Los costos unitarios deben ser mayores a 0.';
        alertNode.hidden = false;
        valid = false;
        break;
      }
      details.push({ supplyId, quantityPurchased: quantity, unitCost });
    }
    if (!valid) return;
    if (details.length === 0) {
      alertNode.textContent = 'Agregue al menos un insumo comprado.';
      alertNode.hidden = false;
      return;
    }

    saveBtn.disabled = true;
    void createPurchaseInvoice({ supplierId, invoiceNumber, emissionDate, totalAmount, details })
      .then(() => {
        handle.close();
        toast('Compra registrada: existencias y costos actualizados.', 'success');
        return afterSave();
      })
      .catch((error: unknown) => {
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        saveBtn.disabled = false;
      });
  });
}
