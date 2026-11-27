import { listSuppliers, activateSupplier, deactivateSupplier } from '../api/suppliers';
import { el, renderEmpty, renderError, renderLoading, toast, errorMessage } from '../ui/dom';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { SupplierDto } from '../api/types';
import type { SupplierRecord } from '../db/index';

/** Registro de proveedores comerciales y directorio fiscal — CH-M02-07 (Should Have, RF-26). */
export async function renderProveedores(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Proveedores' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Directorio de proveedores comerciales con RIF/razón social y datos de contacto.' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo Proveedor' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Función de nuevo proveedor disponible en la versión completa.', 'info');
  });

  // Cargar proveedores desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    renderLoading(region, 'Cargando proveedores…');
    listSuppliers()
      .then((suppliers) => {
        // Sincronizar con IndexedDB
        for (const sup of suppliers) {
          upsertRecord('supplies', {
            id: sup.id,
            code: sup.taxId,
            name: sup.name,
            unitBase: sup.unitBase || 'und',
            unitPurchase: sup.unitPurchase || 'unidad',
            conversionFactor: sup.conversionFactor || 1,
            unitCost: sup.unitCost || 0,
            stockCurrent: sup.stockCurrent || 0,
            minStock: sup.minStock || 0,
            isActive: sup.isActive,
            createdAt: Date.now(),
            updatedAt: Date.now(),
          });
        }
        markSynced('suppliers');
        renderRegionContent(region, suppliers);
      })
      .catch((error) => {
        const msg = errorMessage(error);
        getAll<SupplierRecord>('supplies')
          .then((dbData) => {
            if (dbData.length > 0) {
              toast('Mostrando datos locales (modo offline).', 'info');
              renderRegionContent(region, dbData.map((sup: SupplierRecord) => ({
        id: sup.id,
        taxId: sup.taxId,
        name: sup.name,
        phone: sup.phone,
        email: sup.email,
        address: sup.address,
        isActive: sup.isActive,
      } as unknown as SupplierDto)));
            } else {
              renderError(region, msg, () => void renderProveedores(content));
            }
          })
          .catch(() => renderError(region, msg, () => void renderProveedores(content)));
      });
  }

  loadAndRender();

  function renderRegionContent(region: HTMLElement, suppliers: SupplierDto[]): void {
    region.innerHTML = '';
    if (suppliers.length === 0) {
      renderEmpty(region, 'No hay proveedores registrados. Use "Nuevo Proveedor" para dar de alta al primero.');
      return;
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['RIF/Cédula', 'Razón Social', 'Teléfono', 'Email', 'Dirección', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const sup of suppliers) {
      body.appendChild(buildSupplierRow(sup, region));
    }
    table.appendChild(body);

    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildSupplierRow(sup: SupplierDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: sup.taxId }));
    tr.appendChild(el('td', { text: sup.name }));
    tr.appendChild(el('td', { text: sup.phone || '-' }));
    tr.appendChild(el('td', { text: sup.email || '-' }));
    tr.appendChild(el('td', { text: sup.address || '-' }));

    const statusCell = el('td', {}, [
      el('span', {
        class: sup.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: sup.isActive ? 'Activo' : 'Inactivo',
      }),
    ]);
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Ver detalles', () => toast('Ver detalles', 'info')));
    const toggleLabel = sup.isActive ? 'Desactivar' : 'Activar';
    actions.appendChild(makeToggleButton(toggleLabel, sup.isActive, () => {
      // Llamar a API para activar/desactivar
      if (sup.isActive) {
        deactivateSupplier(sup.id).then(() => toast('Proveedor desactivado', 'success')).catch(() => toast('Error al desactivar', 'error'));
      } else {
        activateSupplier(sup.id).then(() => toast('Proveedor activado', 'success')).catch(() => toast('Error al activar', 'error'));
      }
    }));
    tr.appendChild(actions);
    return tr;
  }

  function makeButton(label: string, onClick: () => void): HTMLButtonElement {
    const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
    btn.addEventListener('click', onClick);
    return btn;
  }

  function makeToggleButton(label: string, currentActive: boolean, onToggle: () => void): HTMLButtonElement {
    const variant = currentActive ? 'btn-danger' : 'btn-ok';
    const btn = el('button', { class: 'btn btn-sm ' + variant, type: 'button', text: label });
    btn.addEventListener('click', onToggle);
    return btn;
  }
}