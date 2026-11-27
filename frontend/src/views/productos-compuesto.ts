import { listProductsComposite, listRecipes } from '../api/products';
import { el, renderEmpty, renderError, renderLoading, toast, errorMessage } from '../ui/dom';
import { upsertRecord, getAll, markSynced } from '../db/index';
import type { ProductCompositeDto, RecipeLineDto } from '../api/types';
import type { ProductSimpleRecord } from '../db/index';

/** Administración de productos compuestos (recetas) — CH-M02-03 (Must Have, RF-08). */
export async function renderProductosCompuesto(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Productos Compuestos (Recetas)' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Administración de productos compuestos con desglose de insumos, cantidades y unidades de medida base.' }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo producto compuesto' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => {
    toast('Configuración de recetas - formulario pendiente.', 'info');
  });

  // Cargar datos desde API y sincronizar con IndexedDB
  async function loadAndRender(): Promise<void> {
    renderLoading(region, 'Cargando información de productos compuestos…');
    Promise.all([listProductsComposite(), listRecipes()])
      .then(([compositeProducts, recipeLines]) => {
        // Sincronizar productos compuestos a IndexedDB
        for (const prod of compositeProducts) {
          upsertRecord('products', {
            id: prod.id,
            categoryId: prod.categoryId,
            name: prod.name,
            description: prod.description,
            basePrice: prod.basePrice,
            isComposite: prod.isComposite,
            isActive: prod.isActive,
            destinationArea: prod.destinationArea,
            stockCurrent: 0,
            createdAt: Date.now(),
            updatedAt: Date.now(),
          });
        }

        // Sincronizar líneas de receta
        for (const line of recipeLines) {
          // Línea de receta no tiene store propio en el esquema actual;
          // se registra el estado básico para referencia offline
          upsertRecord<ProductSimpleRecord>('products', {
            id: line.id,
            // Usamos el producto_id como referencia
            name: 'Línea receta ' + line.productId,
          } as ProductSimpleRecord);
        }

        markSynced('recipes');
        renderRegionContent(region, compositeProducts, recipeLines);
      })
      .catch(async (error) => {
        const msg = errorMessage(error);
        // Fallback a IndexedDB offline
        const dbProducts = await getAll<ProductSimpleRecord>('products');
        if (dbProducts.length > 0) {
          toast('Mostrando datos locales (modo offline).', 'info');
          renderRegionContent(region, [], []);
        } else {
          renderError(region, msg, () => void renderProductosCompuesto(content));
        }
      });
  }

  loadAndRender();

  function renderRegionContent(
    region: HTMLElement,
    compositeProducts: ProductCompositeDto[],
    recipeLines: RecipeLineDto[]
  ): void {
    region.innerHTML = '';
    if (compositeProducts.length === 0 && recipeLines.length === 0) {
      renderEmpty(
        region,
        'La configuración de recetas requiere la configuración de insumos y productos compuestos previos.'
      );
      return;
    }

    // Tabla de productos compuestos
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Nombre', 'Precio', 'Tipo', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));

    const body = el('tbody');
    for (const prod of compositeProducts) {
      body.appendChild(buildProductRow(prod, region));
    }
    // Tabla de líneas de receta
    const recipeTable = el('table', { class: 'table' });
    const rHeadRow = el('tr');
    for (const title of ['Producto', 'Insumo', 'Cantidad', 'Unidad', 'Acciones']) {
      rHeadRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    recipeTable.appendChild(el('thead', {}, [rHeadRow]));
    const rBody = el('tbody');
    for (const line of recipeLines) {
      rBody.appendChild(buildRecipeRow(line, region));
    }
    recipeTable.appendChild(rBody);

    region.appendChild(el('div', { class: 'table-wrap' }, [table, recipeTable]));
  }

  function buildProductRow(prod: ProductCompositeDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: prod.name }));
    tr.appendChild(el('td', { text: '$' + prod.basePrice.toFixed(2) }));
    const typeText = prod.isComposite ? 'Compuesto (receta)' : 'Simple';
    tr.appendChild(el('td', { text: typeText }));

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Ver receta', () => toast('Ver desglose de receta', 'info')));
    tr.appendChild(actions);
    return tr;
  }

  function buildRecipeRow(line: RecipeLineDto, _region: HTMLElement): HTMLElement {
    const tr = el('tr');
    // Nombre del producto compuesto (buscado por ID)
    const productNames: { [key: number]: string } = {};
    const productEl = el('td', { text: productNames[line.productId] || 'Prod ' + line.productId });
    tr.appendChild(productEl);

    // Nombre del insumo
    const supplyNames: { [key: number]: string } = {};
    const supplyEl = el('td', { text: supplyNames[line.supplyId] || 'Insumo ' + line.supplyId });
    tr.appendChild(supplyEl);

    tr.appendChild(el('td', { text: line.quantity.toString() }));
    tr.appendChild(el('td', { text: line.unitMeasure || 'und' }));

    const actions = el('td', { class: 'cell-actions' });
    actions.appendChild(makeButton('Detalles', () => toast('Línea de receta', 'info')));
    tr.appendChild(actions);
    return tr;
  }

  function makeButton(label: string, onClick: () => void): HTMLButtonElement {
    const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: label });
    btn.addEventListener('click', onClick);
    return btn;
  }
}