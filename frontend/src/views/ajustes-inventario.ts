import { errorMessage, isOffline } from '../api/http';
import { createInventoryAdjustment, listInventoryAdjustments } from '../api/inventory-adjustments';
import { listSupplies } from '../api/supplies';
import type { InventoryAdjustmentDto, SupplyDto } from '../api/types';import { getCurrentUser } from '../auth/session';
import { openDialog } from '../ui/dialog';
import {
  el,
  formatUtc,
  noticeBanner,
  renderEmpty,
  renderError,
  renderLoading,
  selectField,
  textField,
  toast,
} from '../ui/dom';
import { upsertRecord } from '../db';

/**
 * Ajustes de inventario y mermas: entradas/salidas manuales con motivo
 * obligatorio y su historial auditable. Las salidas negativas se registran
 * como merma para la revisión contable.
 */
export async function renderAjustesInventario(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Ajustes de inventario y mermas' }));

  const region = el('div');
  const newBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Registrar ajuste o merma' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [newBtn]);
  content.append(toolbar, region);

  newBtn.addEventListener('click', () => openAdjustmentForm());

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando el historial de ajustes…');
    try {
      const [adjustments, supplies] = await Promise.all([
        listInventoryAdjustments(),
        listSupplies().catch(() => [] as SupplyDto[]),
      ]);
      for (const adjustment of adjustments) {
        void upsertRecord('inventory_adjustments', {
          id: adjustment.id,
          supplyId: adjustment.supplyId,
          userId: adjustment.userId,
          adjustmentType: adjustment.adjustmentType,
          quantity: adjustment.quantity,
          reason: adjustment.reason,
        }).catch(() => undefined);
      }
      renderAdjustments(adjustments, supplies);
    } catch (error) {
      if (!isOffline(error)) {
        renderError(region, errorMessage(error), () => void reload());
      } else {
        region.appendChild(noticeBanner('warn', 'Sin conexión: el historial requiere del servidor.'));
      }
    }
  }

  function renderAdjustments(adjustments: InventoryAdjustmentDto[], supplies: SupplyDto[]): void {
    region.innerHTML = '';
    if (adjustments.length === 0) {
      renderEmpty(region, 'No hay ajustes de inventario registrados todavía.');
      return;
    }
    const supplyNames = new Map(supplies.map((s) => [s.id, s.name]));
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Insumo', 'Tipo', 'Cantidad', 'Motivo', 'Fecha']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const adjustment of adjustments) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: supplyNames.get(adjustment.supplyId) ?? `Insumo #${adjustment.supplyId}` }));
      const typeCell = el('td');
      typeCell.appendChild(
        el('span', {
          class: adjustment.adjustmentType === 'negative' ? 'badge badge-danger' : 'badge badge-ok',
          text: adjustment.adjustmentType === 'negative' ? 'Merma / salida' : 'Entrada',
        }),
      );
      tr.appendChild(typeCell);
      tr.appendChild(el('td', { text: String(adjustment.quantity) }));
      tr.appendChild(el('td', { text: adjustment.reason }));
      tr.appendChild(el('td', { class: 'cell-utc', text: formatUtc(adjustment.createdAt) }));
      body.appendChild(tr);
    }
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  /** Diálogo de alta de ajuste (entrada positiva o merma negativa). */
  function openAdjustmentForm(): void {
    void listSupplies({ isActive: true })
      .then((supplies) => {
        if (supplies.length === 0) {
          toast('Registre primero un insumo para poder ajustar existencias.', 'info');
          return;
        }
        const handle = openDialog('Registrar ajuste o merma');
        const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
        handle.body.appendChild(alertNode);
        const supplyField = selectField(
          'Insumo',
          supplies.map((s) => ({ value: String(s.id), label: `${s.name} (${s.unitBase})` })),
        );
        const typeField = selectField('Tipo de movimiento', [
          { value: 'positive', label: 'Entrada de existencias' },
          { value: 'negative', label: 'Merma / salida' },
        ]);
        const quantityField = textField('Cantidad', { type: 'number', value: '1' });
        const reasonField = textField('Motivo', { maxlength: 255, placeholder: 'Ej. Conteo físico, rotura, vencimiento' });
        handle.body.append(supplyField.wrap, typeField.wrap, quantityField.wrap, reasonField.wrap);

        const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
        const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Registrar' });
        handle.footer.append(cancelBtn, saveBtn);
        cancelBtn.addEventListener('click', () => handle.close());

        saveBtn.addEventListener('click', () => {
          alertNode.hidden = true;
          const user = getCurrentUser();
          const supplyId = Number(supplyField.input.value);
          const quantity = Number(quantityField.input.value);
          const reason = reasonField.input.value.trim();
          if (!Number.isInteger(supplyId) || supplyId <= 0) {
            supplyField.setError('Seleccione un insumo.');
            return;
          }
          supplyField.setError(null);
          if (!Number.isFinite(quantity) || quantity <= 0) {
            quantityField.setError('La cantidad debe ser mayor a 0.');
            return;
          }
          quantityField.setError(null);
          if (reason.length === 0) {
            reasonField.setError('El motivo es obligatorio para la trazabilidad.');
            return;
          }
          reasonField.setError(null);
          if (!user) {
            toast('Sesión no disponible.', 'error');
            return;
          }
          saveBtn.disabled = true;
          void createInventoryAdjustment({
            supplyId,
            userId: user.id,
            adjustmentType: typeField.input.value,
            quantity,
            reason,
          })
            .then(() => {
              handle.close();
              toast('Ajuste registrado.', 'success');
              return reload();
            })
            .catch((error: unknown) => {
              alertNode.textContent = errorMessage(error);
              alertNode.hidden = false;
              saveBtn.disabled = false;
            });
        });
      })
      .catch((error: unknown) => toast(errorMessage(error), 'error'));
  }

  void reload();
}
