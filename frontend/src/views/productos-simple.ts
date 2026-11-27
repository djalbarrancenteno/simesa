import { listProductsSimple } from '../api/products';
import { el, renderEmpty, renderError, renderLoading, toast, errorMessage } from '../ui/dom';
import type { ProductSimpleRecord } from '../db/index';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { ProductSimpleDto } from '../api/types';

/** Registro y gestión de productos simples de venta directa — CH-M02-02 (Must Have, RF-07). */
export async function renderProductosSimple(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Productos Simples' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Productos de venta directa con precio base y existencia inicial.' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo producto simple' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Registro de producto simple - formulario pendiente.', 'info');
  });

  // Cargar productos desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    renderLoading(region, 'Cargando productos simples…');
    listProductsSimple()
      .then((products) => {
        // Sincronizar con IndexedDB
        for (const prod of products) {
          upsertRecord('products', {
            id: prod.id,
            categoryId: prod.categoryId,
            name: prod.name,
            description: prod.description,
            basePrice: prod.basePrice,
            stockCurrent: prod.stockCurrent,
            isActive: prod.isActive,
            destinationArea: prod.destinationArea,
            available: prod.available,
            createdAt: Date.now(),
            updatedAt: Date.now(),
          });
        }
        markSynced('products');
        renderRegionContent(region, products);
      })
      .catch((error) => {
        const msg = errorMessage(error);
        getAll<ProductSimpleRecord>('products')
          .then((dbData) => {
            if (dbData.length > 0) {
              toast('Mostrando datos locales (modo offline).', 'info');
              renderRegionContent(region, dbData.map((r: any) => ({
                id: r.id,
                categoryId: r.category_id,
                name: r.name,
                description: r.description,
                basePrice: r.base_price,
                isComposite: false,
                stockCurrent: r.stock_current,
                isActive: r.is_active,
                destinationArea: r.destination_area,
                available: r.available,
              })));
            } else {
              renderError(region, msg, () => void renderProductosSimple(content));
            }
          })
          .catch(() => renderError(region, msg, () => void renderProductosSimple(content)));
      });
  }

  loadAndRender();

  function renderRegionContent(region: HTMLElement, products: ProductSimpleDto[]): void {
    region.innerHTML = '';
    if (products.length === 0) {
      renderEmpty(region, 'Los productos simples requieren la configuración de categorías previas.');
      return;
    }

    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Nombre', 'Descripción', 'Precio', 'Stock', 'Área', 'Disponible', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const prod of products) {
      body.appendChild(buildProductRow(prod, region));
    }
    table.appendChild(body);

    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildProductRow(prod: ProductSimpleDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: prod.name }));
    tr.appendChild(el('td', { text: prod.description || '-' }));
    tr.appendChild(el('td', { text: '$' + prod.basePrice.toFixed(2) }));
    tr.appendChild(el('td', { text: prod.stockCurrent.toString() }));

    const areaText = prod.destinationArea || '-';
    tr.appendChild(el('td', { text: areaText }));

    const availableText = prod.available ? 'Sí' : 'No';
    tr.appendChild(el('td', { text: availableText }));

    const statusCell = el('td', {}, [
      el('span', {
        class: prod.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: prod.isActive ? 'Activa' : 'Inactiva',
      }),
    ]);
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Detalles', () => toast('Ver detalles', 'info')));
    tr.appendChild(actions);
    return tr;
  }

  function makeButton(label: string, onClick: () => void): HTMLButtonElement {
    const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
    btn.addEventListener('click', onClick);
    return btn;
  }
}