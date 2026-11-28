import { errorMessage, isOffline } from '../api/http';
import {
  createProduct,
  deactivateProduct,
  listProductsComposite,
  updateProduct,
} from '../api/products';
import {
  createRecipe,
  deleteRecipe,
  listRecipes,
  listRecipesByProduct,
  updateRecipe,
} from '../api/recipes';
import type {
  CreateProductSimpleRequest,
  CreateRecipeRequest,
  ProductCompositeDto,
  RecipeLineDto,
} from '../api/types';
import { listCategories } from '../api/categories';
import { listPreparationAreas } from '../api/preparationAreas';
import { listSupplies } from '../api/supplies';
import type { CategoryDto, PreparationAreaDto, SupplyDto } from '../api/types';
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

/**
 * Productos de preparación (recetas): cada plato compuesto se arma con las
 * cantidades de sus insumos. La disponibilidad la calcula el servidor según
 * las existencias de esos insumos.
 */
export async function renderProductosCompuesto(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Productos de preparación (recetas)' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo producto de preparación' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => void openCompositeForm(null, reloadAll));

  async function reloadAll(): Promise<void> {
    renderLoading(region, 'Cargando productos de preparación…');
    try {
      const [products, recipes] = await Promise.all([listProductsComposite(), listRecipes()]);
      renderComposite(products, recipes);
    } catch (error) {
      if (isOffline(error)) {
        region.appendChild(noticeBanner('warn', 'Sin conexión: las recetas requieren del servidor.'));
        return;
      }
      renderError(region, errorMessage(error), () => void reloadAll());
    }
  }

  function renderComposite(products: ProductCompositeDto[], recipes: RecipeLineDto[]): void {
    region.innerHTML = '';
    if (products.length === 0) {
      renderEmpty(
        region,
        'No hay productos de preparación. Cree primero el producto y luego agregue sus insumos.',
      );
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Producto', 'Categoría', 'Precio base', 'Área', 'Disponibilidad', 'Insumos', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const product of products) {
      const recipeLines = recipes.filter((line) => line.productId === product.id);
      body.appendChild(buildCompositeRow(product, recipeLines));
    }
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildCompositeRow(product: ProductCompositeDto, recipeLines: RecipeLineDto[]): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: product.name }));
    tr.appendChild(el('td', { text: product.categoryName ?? `Categoría #${product.categoryId}` }));
    tr.appendChild(el('td', { text: `${product.basePrice.toFixed(2)} Bs` }));
    tr.appendChild(el('td', { text: product.destinationArea }));
    const availabilityCell = el('td');
    availabilityCell.appendChild(
      el('span', {
        class: product.available === false ? 'badge badge-danger' : 'badge badge-ok',
        text: product.available === false ? 'Sin insumos' : 'Disponible',
      }),
    );
    tr.appendChild(availabilityCell);
    const recipeCell = el('td');
    if (recipeLines.length === 0) {
      recipeCell.appendChild(el('span', { class: 'badge badge-warn', text: 'Receta incompleta' }));
    } else {
      recipeCell.appendChild(
        el('span', {
          text: recipeLines.map((l) => `${l.supplyName} ×${l.quantity}`).join(', '),
        }),
      );
    }
    tr.appendChild(recipeCell);
    const statusCell = el('td');
    statusCell.appendChild(
      el('span', {
        class: product.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: product.isActive ? 'Activo' : 'Inactivo',
      }),
    );
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => void openCompositeForm(product, reloadAll));
    actions.appendChild(editBtn);
    const recipeBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Receta' });
    recipeBtn.addEventListener('click', () => void openRecipeManager(product));
    actions.appendChild(recipeBtn);
    if (product.isActive) {
      const offBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Desactivar' });
      offBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Desactivar producto',
          message: `¿Desactivar «${product.name}»? Dejará de ofrecerse en la toma de comandas.`,
          confirmLabel: 'Desactivar',
          danger: true,
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deactivateProduct(product.id).then(() => {
              toast('Producto desactivado.', 'success');
              return reloadAll();
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.appendChild(offBtn);
    }
    tr.appendChild(actions);
    return tr;
  }

  void reloadAll();
}

/** Diálogo de alta/edición del producto compuesto. */
async function openCompositeForm(
  existing: ProductCompositeDto | null,
  afterSave: () => Promise<void>,
): Promise<void> {
  let categories: CategoryDto[] = [];
  let areas: PreparationAreaDto[] = [];
  try {
    [categories, areas] = await Promise.all([
      listCategories(),
      listPreparationAreas().catch(() => [] as PreparationAreaDto[]),
    ]);
  } catch (error) {
    toast(errorMessage(error), 'error');
    return;
  }
  const activeCategories = categories.filter((c) => c.isActive);
  if (activeCategories.length === 0) {
    toast('Registre primero una categoría del menú.', 'info');
    return;
  }

  const handle = openDialog(existing ? `Editar «${existing.name}»` : 'Nuevo producto de preparación');
  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);
  const categoryField = selectField(
    'Categoría',
    activeCategories.map((c) => ({ value: String(c.id), label: c.name })),
    existing ? String(existing.categoryId) : undefined,
  );
  const nameField = textField('Nombre del producto', { value: existing?.name ?? '', maxlength: 150 });
  const descriptionField = textField('Descripción (opcional)', {
    value: existing?.description ?? '',
    maxlength: 255,
  });
  const priceField = textField('Precio base (Bs)', {
    type: 'number',
    value: existing ? String(existing.basePrice) : '',
    placeholder: '0.00',
  });
  const areaField = selectField(
    'Área de preparación',
    [
      { value: '', label: 'La de su categoría' },
      ...areas.filter((a) => a.isActive).map((a) => ({ value: a.name, label: a.name })),
    ],
    existing?.destinationArea,
  );
  handle.body.append(
    categoryField.wrap,
    nameField.wrap,
    descriptionField.wrap,
    priceField.wrap,
    areaField.wrap,
  );
  handle.body.appendChild(
    el('p', {
      class: 'muted',
      text: 'Tras guardarlo, use el botón «Receta» para indicar los insumos y sus cantidades.',
    }),
  );

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
  handle.footer.append(cancelBtn, saveBtn);
  cancelBtn.addEventListener('click', () => handle.close());

  saveBtn.addEventListener('click', () => {
    alertNode.hidden = true;
    const categoryId = Number(categoryField.input.value);
    const name = nameField.input.value.trim();
    const description = descriptionField.input.value.trim();
    const basePrice = Number(priceField.input.value);
    const destinationArea = areaField.input.value;
    let valid = true;
    if (!Number.isInteger(categoryId) || categoryId <= 0) {
      categoryField.setError('Seleccione una categoría.');
      valid = false;
    } else categoryField.setError(null);
    if (name.length === 0) {
      nameField.setError('El nombre es obligatorio.');
      valid = false;
    } else nameField.setError(null);
    if (!Number.isFinite(basePrice) || basePrice <= 0) {
      priceField.setError('El precio base debe ser mayor a 0.');
      valid = false;
    } else priceField.setError(null);
    if (!valid) return;

    const request: CreateProductSimpleRequest = {
      categoryId,
      name,
      description: description.length > 0 ? description : null,
      basePrice,
      isComposite: true,
      isActive: existing ? existing.isActive : true,
    };
    if (destinationArea !== '') request.destinationArea = destinationArea;
    saveBtn.disabled = true;
    const action = existing ? updateProduct(existing.id, request) : createProduct(request);
    void action
      .then(() => {
        handle.close();
        toast(existing ? 'Producto actualizado.' : 'Producto registrado. Ahora defina su receta.', 'success');
        return afterSave();
      })
      .catch((error: unknown) => {
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        saveBtn.disabled = false;
      });
  });
}

/** Gestor de receta: lista los insumos del producto y permite agregar/quitar. */
async function openRecipeManager(product: ProductCompositeDto): Promise<void> {
  let supplies: SupplyDto[] = [];
  let lines: RecipeLineDto[] = [];
  try {
    [supplies, lines] = await Promise.all([
      listSupplies({ isActive: true }),
      listRecipesByProduct(product.id),
    ]);
  } catch (error) {
    toast(errorMessage(error), 'error');
    return;
  }
  if (supplies.length === 0) {
    toast('Registre primero insumos activos para construir la receta.', 'info');
    return;
  }

  const handle = openDialog(`Receta de «${product.name}»`);
  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  const listRegion = el('div');
  handle.body.append(alertNode, listRegion);

  function renderLines(): void {
    listRegion.innerHTML = '';
    if (lines.length === 0) {
      listRegion.appendChild(
        el('p', { class: 'muted', text: 'La receta no tiene insumos: el producto aparecerá como «Receta incompleta».' }),
      );
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Insumo', 'Cantidad (unidad base)', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const line of lines) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: line.supplyName }));
      tr.appendChild(el('td', { text: String(line.quantity) }));
      const actions = el('td', { class: 'cell-actions' });
      const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar cantidad' });
      editBtn.addEventListener('click', () => {
        void openEditQuantity(line);
      });
      const delBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Quitar' });
      delBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Quitar insumo',
          message: `¿Quitar ${line.supplyName} de la receta de «${product.name}»?`,
          confirmLabel: 'Quitar',
          danger: true,
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deleteRecipe(line.id).then(() => {
              toast('Insumo quitado de la receta.', 'success');
              return refresh();
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.append(editBtn, delBtn);
      tr.appendChild(actions);
      body.appendChild(tr);
    }
    table.appendChild(body);
    listRegion.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  async function refresh(): Promise<void> {
    lines = await listRecipesByProduct(product.id).catch(() => lines);
    renderLines();
  }

  async function openEditQuantity(line: RecipeLineDto): Promise<void> {
    const quantityField = textField(`Nueva cantidad de ${line.supplyName}`, {
      type: 'number',
      value: String(line.quantity),
    });
    const editHandle = openDialog('Editar cantidad');
    editHandle.body.appendChild(quantityField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    editHandle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => editHandle.close());
    saveBtn.addEventListener('click', () => {
      const quantity = Number(quantityField.input.value);
      if (!Number.isFinite(quantity) || quantity <= 0) {
        quantityField.setError('La cantidad debe ser mayor a 0.');
        return;
      }
      quantityField.setError(null);
      const request: CreateRecipeRequest = {
        productId: line.productId,
        supplyId: line.supplyId,
        quantity,
      };
      saveBtn.disabled = true;
      void updateRecipe(line.id, request)
        .then(() => {
          editHandle.close();
          toast('Cantidad actualizada.', 'success');
          return refresh();
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /* --------------------- Agregar un insumo a la receta ------------------- */
  const supplyField = selectField(
    'Insumo a agregar',
    supplies.map((s) => ({ value: String(s.id), label: `${s.name} (${s.unitBase})` })),
  );
  const quantityField = textField('Cantidad (unidad base)', { type: 'number', value: '1' });
  handle.body.append(supplyField.wrap, quantityField.wrap);

  const closeBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cerrar' });
  const addBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Agregar insumo' });
  handle.footer.append(closeBtn, addBtn);
  closeBtn.addEventListener('click', () => handle.close());

  addBtn.addEventListener('click', () => {
    alertNode.hidden = true;
    const supplyId = Number(supplyField.input.value);
    const quantity = Number(quantityField.input.value);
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
    addBtn.disabled = true;
    const request: CreateRecipeRequest = { productId: product.id, supplyId, quantity };
    void createRecipe(request)
      .then(() => {
        toast('Insumo agregado a la receta.', 'success');
        addBtn.disabled = false;
        return refresh();
      })
      .catch((error: unknown) => {
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        addBtn.disabled = false;
      });
  });

  renderLines();
}
