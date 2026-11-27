import { errorMessage, isOffline } from '../api/http';
import { listSupplies, createSupply, updateSupply } from '../api/supplies';
import { el, renderEmpty, renderError, renderLoading, toast } from '../ui/dom';

/** Administración de insumos y materias primas — CH-M02-06 (Must Have, RF-25). */
export async function renderInsumos(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Insumos y Materias Primas' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Administración de insumos con unidades de base, unidad de compra y factor de conversión.' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo Insumo' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Función de nuevo insumo disponible en la versión completa.', 'info');
  });

  // Cargar insumos desde API
  renderLoading(region, 'Cargando insumos…');
  listSupplies()
    .then((supplies) => {
      renderRegionContent(region, supplies);
    })
    .catch((error) => {
      renderError(region, errorMessage(error), () => void renderInsumos(content));
    });
}

/** Renderiza el contenido de la región de insumos. */
function renderRegionContent(region: HTMLElement, supplies: any[]): void {
  region.innerHTML = '';
  if (supplies.length === 0) {
    renderEmpty(region, 'No hay insumos registrados. Use "Nuevo Insumo" para dar de alta el primero.');
    return;
  }

  const table = el('table', { class: 'table' });
  const headRow = el('tr');
  for (const title of ['Código', 'Nombre', 'UM Base', 'UM Compra', 'Factor Conv.', 'Costo Unit.', 'Stock Actual', 'Stock Mín.', 'Estado', 'Acciones']) {
    headRow.appendChild(el('th', { scope: 'col', text: title }));
  }
  table.appendChild(el('thead', {}, [headRow]));

  const body = el('tbody');
  for (const sup of supplies) {
    body.appendChild(buildSupplyRow(sup, region));
  }
  table.appendChild(body);

  region.appendChild(el('div', { class: 'table-wrap' }, [table]));
}

/** Construye una fila de insumo. */
function buildSupplyRow(sup: any, region: HTMLElement): HTMLElement {
  const tr = el('tr');
  tr.appendChild(el('td', { text: sup.code }));
  tr.appendChild(el('td', { text: sup.name }));
  tr.appendChild(el('td', { text: sup.unitBase }));
  tr.appendChild(el('td', { text: sup.unitPurchase }));
  tr.appendChild(el('td', { text: String(sup.conversionFactor) }));
  tr.appendChild(el('td', { text: '$' + sup.unitCost.toFixed(4) }));
  tr.appendChild(el('td', { text: String(sup.stockCurrent) }));
  tr.appendChild(el('td', { text: String(sup.minStock) }));

  const statusCell = el('td', {}, [
    el('span', {
      class: sup.isActive ? 'badge badge-ok' : 'badge badge-muted',
      text: sup.isActive ? 'Activo' : 'Inactivo',
    }),
  ]);
  tr.appendChild(statusCell);

  const actions = el('td', { class: 'cell-actions' });
  actions.appendChild(makeButton('Ver detalles', () => toast('Ver detalles', 'info')));
  tr.appendChild(actions);
  return tr;
}

/** Crea un botón. */
function makeButton(label: string, onClick: () => void): HTMLButtonElement {
  const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
  btn.addEventListener('click', onClick);
  return btn;
}