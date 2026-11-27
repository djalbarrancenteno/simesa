import { listInventoryAdjustments, createInventoryAdjustment } from '../api/inventory-adjustments';
import { el, renderEmpty, renderError, renderLoading, toast } from '../ui/dom';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { InventoryAdjustmentDto } from '../api/types';
import type { InventoryAdjustmentRecord } from '../db/index';

/** Ajustes manuales de inventario y registro obligatorio de mermas — CH-M02-10 (Should Have, RF-29). */
export async function renderAjustesInventario(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Ajustes de Inventario' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Ajustes manuales de inventario y registro obligatorio de mermas con motivos formales y auditoría.' }),
  );

  const region = el('div', { class: 'list-region' });
  const loadBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Cargar Historial' });
  content.insertBefore(loadBtn, content.firstChild);
  content.appendChild(region);

  loadBtn.addEventListener('click', () => {
    renderLoading(region, 'Cargando historial de ajustes…');
    loadAndRender();
  });

  // Cargar ajustes desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    const apiData = await listInventoryAdjustments();
    // Sincronizar con IndexedDB
    for (const adj of apiData) {
      upsertRecord<InventoryAdjustmentRecord>('inventory_adjustments', {
        id: adj.id,
        supplyId: adj.supplyId,
        userId: adj.userId,
        adjustmentType: adj.adjustmentType,
        quantity: adj.quantity,
        reason: adj.reason,
        createdAt: Date.now(),
        updatedAt: Date.now(),
      } as InventoryAdjustmentRecord);
    }
    await markSynced('inventory_adjustments');
    renderRegionContent(region, apiData);
  }

  // Cargar y renderizar inicial
  loadAndRender();

  function renderRegionContent(region: HTMLElement, adjustments: InventoryAdjustmentDto[]): void {
    region.innerHTML = '';
    if (adjustments.length === 0) {
      renderEmpty(region, 'No hay ajustes de inventario registrados. Use "Nuevo Ajuste" para crear el primero.');
      return;
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Insumo', 'Tipo', 'Cantidad', 'Motivo', 'Fecha', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const adj of adjustments) {
      const tr = el('tr');
      const supplyText = adj.supplyId ? 'Insumo ' + adj.supplyId : '-';
      tr.appendChild(el('td', { text: supplyText }));
      tr.appendChild(el('td', { text: adj.adjustment_type }));
      tr.appendChild(el('td', { text: adj.quantity.toString() }));
      tr.appendChild(el('td', { text: adj.reason }));

      const actions = el('td', { class: 'cell-actions' });
      // No tener botón de eliminar por ahora, solo ver
      tr.appendChild(actions);
      body.appendChild(tr);
    }
    table.appendChild(body);

    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }
}