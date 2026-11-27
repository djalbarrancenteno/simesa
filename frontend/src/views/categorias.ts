import { errorMessage } from '../api/http';
import { listCategories, activateCategory, deactivateCategory } from '../api/categories';
import { el, renderEmpty, renderError, renderLoading, toast } from '../ui/dom';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { CategoryDto } from '../api/types';
import type { CategoryRecord } from '../db/index';

/** Gestión de categorías del menú — CH-M02-01 (Must Have, RF-06). */
export async function renderCategorias(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Categorías del Menú' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Administración de categorías del menú (crear, consultar, modificar, activar/desactivar).' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva categoría' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Función de crear categoría disponible en la versión completa.', 'info');
  });

  // Cargar categorías desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    renderLoading(region, 'Cargando categorías…');
    listCategories()
      .then((categories) => {
        // Sincronizar con IndexedDB
        for (const cat of categories) {
          upsertRecord('categories', {
            id: cat.id,
            name: cat.name,
            description: cat.description,
            isActive: cat.isActive,
            createdAt: Date.now(),
            updatedAt: Date.now(),
          });
        }
        markSynced('categories');
        renderRegionContent(region, categories);
      })
      .catch((error) => {
        const msg = errorMessage(error);
        // Si falla la API, intentar desde IndexedDB offline
        getAll<CategoryRecord>('categories')
          .then((dbData) => {
            if (dbData.length > 0) {
              toast('Mostrando datos locales (modo offline).', 'info');
              renderRegionContent(region, dbData.map((r: CategoryRecord) => ({
                id: r.id,
                name: r.name,
                description: r.description,
                isActive: r.isActive,
              })));
            } else {
              renderError(region, msg, () => void renderCategorias(content));
            }
          })
          .catch(() => renderError(region, msg, () => void renderCategorias(content)));
      });
  }

  loadAndRender();

  // Renderizar contenido de la región
  function renderRegionContent(region: HTMLElement, categories: CategoryDto[]): void {
    region.innerHTML = '';
    if (categories.length === 0) {
      renderEmpty(region, 'No hay categorías registradas. Use "Nueva categoría" para crear la primera.');
      return;
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Nombre', 'Descripción', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const cat of categories) {
      body.appendChild(buildCategoryRow(cat, region));
    }
    table.appendChild(body);

    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  // Construir fila de categoría
  function buildCategoryRow(cat: CategoryDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: cat.name }));
    tr.appendChild(el('td', { text: cat.description || '-' }));
    const statusCell = el('td', {}, [
      el('span', {
        class: cat.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: cat.isActive ? 'Activa' : 'Inactiva',
      }),
    ]);
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Editar', () => toast('Editar categoría', 'info')));
    const toggleLabel = cat.isActive ? 'Desactivar' : 'Activar';
    actions.appendChild(makeToggleButton(toggleLabel, cat.isActive, () => {
      // Llamar a API para activar/desactivar
      if (cat.isActive) {
        deactivateCategory(cat.id).then(() => toast('Categoría desactivada', 'success')).catch(() => toast('Error al desactivar', 'error'));
      } else {
        activateCategory(cat.id).then(() => toast('Categoría activada', 'success')).catch(() => toast('Error al activar', 'error'));
      }
    }));
    tr.appendChild(actions);
    return tr;
  }

  // Crear botón
  function makeButton(label: string, onClick: () => void): HTMLButtonElement {
    const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
    btn.addEventListener('click', onClick);
    return btn;
  }

  // Crear botón de toggle
  function makeToggleButton(label: string, currentActive: boolean, onToggle: () => void): HTMLButtonElement {
    const variant = currentActive ? 'btn-danger' : 'btn-ok';
    const btn = el('button', { class: 'btn btn-sm ' + variant, type: 'button', text: label });
    btn.addEventListener('click', onToggle);
    return btn;
  }
}