import { errorMessage, isOffline } from '../api/http';
import {
  createProduct,
  deactivateProduct,
  listProductsSimple,
  updateProduct,
} from '../api/products';
import type { CreateProductSimpleRequest, ProductSimpleDto } from '../api/types';
import { listCategories } from '../api/categories';
import { listPreparationAreas } from '../api/preparationAreas';
import type { CategoryDto, PreparationAreaDto } from '../api/types';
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
 * Productos de venta directa: precio base, existencias y área de despacho.
 * El indicador de disponibilidad (en stock / agotado) lo calcula el servidor
 * y se refleja en la toma de comandas.
 */
export async function renderProductosSimple(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Productos de venta directa' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo producto' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => void openProductForm(null, reload));

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando productos…');
    try {
      renderProducts(await listProductsSimple());
    } catch (error) {
      if (isOffline(error)) {
        region.appendChild(noticeBanner('warn', 'Sin conexión: el catálogo requiere del servidor.'));
        return;
      }
      renderError(region, errorMessage(error), () => void reload());
    }
  }

  function renderProducts(products: ProductSimpleDto[]): void {
    region.innerHTML = '';
    if (products.length === 0) {
      renderEmpty(region, 'No hay productos de venta directa registrados todavía.');
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Producto', 'Categoría', 'Precio base', 'Existencias', 'Área', 'Disponibilidad', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const product of products) body.appendChild(buildProductRow(product));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildProductRow(product: ProductSimpleDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: product.name }));
    tr.appendChild(el('td', { text: product.categoryName ?? `Categoría #${product.categoryId}` }));
    tr.appendChild(el('td', { text: `${product.basePrice.toFixed(2)} Bs` }));
    tr.appendChild(el('td', { text: String(product.stockCurrent) }));
    tr.appendChild(el('td', { text: product.destinationArea }));
    const availabilityCell = el('td');
    availabilityCell.appendChild(
      el('span', {
        class: product.available ? 'badge badge-ok' : 'badge badge-danger',
        text: product.available ? 'Disponible' : 'Agotado',
      }),
    );
    tr.appendChild(availabilityCell);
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
    editBtn.addEventListener('click', () => void openProductForm(product, reload));
    actions.appendChild(editBtn);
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
              return reload();
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.appendChild(offBtn);
    }
    tr.appendChild(actions);
    return tr;
  }

  void reload();
}

/** Diálogo de alta/edición de producto simple. */
async function openProductForm(
  existing: ProductSimpleDto | null,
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

  const handle = openDialog(existing ? `Editar «${existing.name}»` : 'Nuevo producto');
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
  const stockField = textField('Existencias', {
    type: 'number',
    value: existing ? String(existing.stockCurrent) : '0',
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
    stockField.wrap,
    areaField.wrap,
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
    const stockRaw = stockField.input.value.trim();
    const stockCurrent = Number(stockRaw);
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
    if (stockRaw !== '' && (!Number.isFinite(stockCurrent) || stockCurrent < 0)) {
      stockField.setError('Las existencias no pueden ser negativas.');
      valid = false;
    } else stockField.setError(null);
    if (!valid) return;

    const request: CreateProductSimpleRequest = {
      categoryId,
      name,
      description: description.length > 0 ? description : null,
      basePrice,
      isComposite: false,
      isActive: existing ? existing.isActive : true,
    };
    if (stockRaw !== '') request.stockCurrent = stockCurrent;
    if (destinationArea !== '') request.destinationArea = destinationArea;

    saveBtn.disabled = true;
    const action = existing ? updateProduct(existing.id, request) : createProduct(request);
    void action
      .then(() => {
        handle.close();
        toast(existing ? 'Producto actualizado.' : 'Producto registrado.', 'success');
        return afterSave();
      })
      .catch((error: unknown) => {
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        saveBtn.disabled = false;
      });
  });
}
