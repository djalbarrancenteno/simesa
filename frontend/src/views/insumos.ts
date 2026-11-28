import { errorMessage, isOffline } from '../api/http';
import { createSupply, deactivateSupply, listSupplies, updateSupply } from '../api/supplies';
import type { CreateSupplyRequest, SupplyDto } from '../api/types';
import { confirmDialog, openDialog } from '../ui/dialog';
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
import { getAll, upsertRecord } from '../db';
import type { SupplyRecord } from '../db';

/** Unidades base habituales (el servidor acepta textos libres). */
const UNIT_BASE_OPTIONS = ['g', 'ml', 'und'] as const;

/**
 * Insumos y materias primas: existencias con unidad de base, unidad de compra
 * y factor de conversión, control de stock mínimo y alta/edición directa.
 * Las existencias se descuentan automáticamente cuando cocina despacha.
 */
export async function renderInsumos(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Insumos y materias primas' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo insumo' });
  const lowStockOnly = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Solo bajo mínimo' });
  let lowStockFilter = false;
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn, lowStockOnly]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => openSupplyForm(null, reload));
  lowStockOnly.addEventListener('click', () => {
    lowStockFilter = !lowStockFilter;
    lowStockOnly.classList.toggle('active', lowStockFilter);
    lowStockOnly.textContent = lowStockFilter ? 'Ver todos' : 'Solo bajo mínimo';
    void reload();
  });

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando insumos…');
    try {
      const supplies = await listSupplies(lowStockFilter ? { lowStock: true } : {});
      for (const supply of supplies) {
        void upsertRecord('supplies', {
          id: supply.id,
          code: supply.code,
          name: supply.name,
          unitBase: supply.unitBase,
          unitPurchase: supply.unitPurchase,
          conversionFactor: supply.conversionFactor,
          unitCost: supply.unitCost,
          stockCurrent: supply.stockCurrent,
          minStock: supply.minStock,
          isActive: supply.isActive,
        }).catch(() => undefined);
      }
      renderSupplies(supplies);
    } catch (error) {
      if (isOffline(error)) {
        const mirrored = await getAll<SupplyRecord>('supplies').catch(() => [] as SupplyRecord[]);
        if (mirrored.length > 0) {
          renderSupplies(
            mirrored.map((r) => ({
              id: r.id,
              code: r.code,
              name: r.name,
              unitBase: r.unitBase,
              unitPurchase: r.unitPurchase,
              conversionFactor: r.conversionFactor,
              unitCost: r.unitCost,
              stockCurrent: r.stockCurrent,
              minStock: r.minStock,
              isActive: r.isActive,
            })),
            'Sin conexión: mostrando los insumos guardados localmente.',
          );
          return;
        }
      }
      renderError(region, errorMessage(error), () => void reload());
    }
  }

  function renderSupplies(supplies: SupplyDto[], offlineNotice?: string): void {
    region.innerHTML = '';
    if (offlineNotice) region.appendChild(noticeBanner('warn', offlineNotice));
    if (supplies.length === 0) {
      renderEmpty(region, 'No hay insumos registrados todavía.');
      return;
    }

    const lowCount = supplies.filter((s) => s.stockCurrent <= s.minStock).length;
    if (lowCount > 0 && !lowStockFilter) {
      region.appendChild(
        noticeBanner('warn', `${lowCount} insumo(s) están en o por debajo de su stock mínimo.`),
      );
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Código', 'Nombre', 'Unidad base', 'Unidad de compra', 'Factor', 'Costo unit.', 'Existencias', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const supply of supplies) body.appendChild(buildSupplyRow(supply));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildSupplyRow(supply: SupplyDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { class: 'cell-code', text: supply.code }));
    tr.appendChild(el('td', { text: supply.name }));
    tr.appendChild(el('td', { text: supply.unitBase }));
    tr.appendChild(el('td', { text: supply.unitPurchase }));
    tr.appendChild(el('td', { text: String(supply.conversionFactor) }));
    tr.appendChild(el('td', { text: `${supply.unitCost.toFixed(2)} Bs` }));

    const isLow = supply.stockCurrent <= supply.minStock;
    const stockCell = el('td', {}, [
      el('span', {
        class: isLow ? 'stock-low' : 'stock-ok',
        text: String(supply.stockCurrent),
      }),
      isLow ? el('span', { class: 'badge badge-danger', text: 'Bajo mínimo' }) : null,
    ]);
    tr.appendChild(stockCell);

    const statusCell = el('td');
    statusCell.appendChild(
      el('span', {
        class: supply.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: supply.isActive ? 'Activo' : 'Inactivo',
      }),
    );
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => openSupplyForm(supply, reload));
    actions.appendChild(editBtn);
    const toggleBtn = el('button', {
      class: supply.isActive ? 'btn btn-sm btn-danger' : 'btn btn-sm btn-ok',
      type: 'button',
      text: supply.isActive ? 'Desactivar' : 'Activar',
    });
    toggleBtn.addEventListener('click', () => {
      void confirmDialog({
        title: supply.isActive ? 'Desactivar insumo' : 'Activar insumo',
        message: supply.isActive
          ? `¿Desactivar «${supply.name}»? Dejará de estar disponible para nuevas recetas y compras.`
          : `¿Reactivar «${supply.name}»?`,
        confirmLabel: supply.isActive ? 'Desactivar' : 'Activar',
        danger: supply.isActive,
      })
        .then((ok) => {
          if (!ok) return undefined;
          return (supply.isActive ? deactivateSupply(supply.id) : activateSupplyAgain(supply)).then(() => {
            toast(supply.isActive ? 'Insumo desactivado.' : 'Insumo reactivado.', 'success');
            return reload();
          });
        })
        .catch((error: unknown) => toast(errorMessage(error), 'error'));
    });
    actions.appendChild(toggleBtn);
    tr.appendChild(actions);
    return tr;
  }

  /** Reactivación por alta de edición (el servidor no tiene ruta dedicada). */
  function activateSupplyAgain(supply: SupplyDto): Promise<SupplyDto> {
    return updateSupply(supply.id, supplyToRequest(supply, true));
  }

  function supplyToRequest(supply: SupplyDto, isActive: boolean): CreateSupplyRequest {
    return {
      code: supply.code,
      name: supply.name,
      unitBase: supply.unitBase,
      unitPurchase: supply.unitPurchase,
      conversionFactor: supply.conversionFactor,
      unitCost: supply.unitCost,
      stockCurrent: supply.stockCurrent,
      minStock: supply.minStock,
      isActive,
    };
  }

  /** Diálogo de alta/edición de insumo. */
  function openSupplyForm(existing: SupplyDto | null, afterSave: () => Promise<void>): void {
    const handle = openDialog(existing ? 'Editar insumo' : 'Nuevo insumo');
    const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
    handle.body.appendChild(alertNode);

    const codeField = textField('Código del insumo', {
      value: existing?.code ?? '',
      maxlength: 50,
      placeholder: 'Ej. IN-001',
    });
    if (existing) (codeField.input as HTMLInputElement).readOnly = true;
    const nameField = textField('Nombre', { value: existing?.name ?? '', maxlength: 120 });
    const unitBaseField = selectField(
      'Unidad base (para recetas)',
      UNIT_BASE_OPTIONS.map((unit) => ({ value: unit, label: unit })),
      existing?.unitBase ?? 'und',
    );
    const unitPurchaseField = textField('Unidad de compra', {
      value: existing?.unitPurchase ?? '',
      maxlength: 30,
      placeholder: 'Ej. saco, caja, litros',
    });
    const factorField = textField('Factor de conversión (1 compra → base)', {
      type: 'number',
      value: existing ? String(existing.conversionFactor) : '1',
    });
    const costField = textField('Costo por unidad base (Bs)', {
      type: 'number',
      value: existing ? String(existing.unitCost) : '0',
    });
    const stockField = textField('Existencias actuales', {
      type: 'number',
      value: existing ? String(existing.stockCurrent) : '0',
    });
    const minStockField = textField('Stock mínimo', {
      type: 'number',
      value: existing ? String(existing.minStock) : '0',
    });
    handle.body.append(
      codeField.wrap,
      nameField.wrap,
      unitBaseField.wrap,
      unitPurchaseField.wrap,
      factorField.wrap,
      costField.wrap,
      stockField.wrap,
      minStockField.wrap,
    );

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());

    saveBtn.addEventListener('click', () => {
      alertNode.hidden = true;
      const code = codeField.input.value.trim();
      const name = nameField.input.value.trim();
      const unitBase = unitBaseField.input.value;
      const unitPurchase = unitPurchaseField.input.value.trim();
      const factor = Number(factorField.input.value);
      const cost = Number(costField.input.value);
      const stock = Number(stockField.input.value);
      const minStock = Number(minStockField.input.value);

      let valid = true;
      if (code.length === 0) {
        codeField.setError('El código es obligatorio.');
        valid = false;
      } else codeField.setError(null);
      if (name.length === 0) {
        nameField.setError('El nombre es obligatorio.');
        valid = false;
      } else nameField.setError(null);
      if (unitPurchase.length === 0) {
        unitPurchaseField.setError('La unidad de compra es obligatoria.');
        valid = false;
      } else unitPurchaseField.setError(null);
      if (!Number.isFinite(factor) || factor < 0) {
        factorField.setError('El factor de conversión no puede ser negativo.');
        valid = false;
      } else factorField.setError(null);
      if (!Number.isFinite(cost) || cost < 0) {
        costField.setError('El costo no puede ser negativo.');
        valid = false;
      } else costField.setError(null);
      if (!Number.isFinite(stock) || stock < 0) {
        stockField.setError('Las existencias no pueden ser negativas.');
        valid = false;
      } else stockField.setError(null);
      if (!Number.isFinite(minStock) || minStock < 0) {
        minStockField.setError('El stock mínimo no puede ser negativo.');
        valid = false;
      } else minStockField.setError(null);
      if (!valid) return;

      const request: CreateSupplyRequest = {
        code,
        name,
        unitBase,
        unitPurchase,
        conversionFactor: factor,
        unitCost: cost,
        stockCurrent: stock,
        minStock,
        isActive: existing ? existing.isActive : true,
      };
      saveBtn.disabled = true;
      const action = existing ? updateSupply(existing.id, request) : createSupply(request);
      void action
        .then(() => {
          handle.close();
          toast(existing ? 'Insumo actualizado.' : 'Insumo registrado.', 'success');
          return afterSave();
        })
        .catch((error: unknown) => {
          alertNode.textContent = errorMessage(error);
          alertNode.hidden = false;
          saveBtn.disabled = false;
        });
    });
  }

  void reload();
}
