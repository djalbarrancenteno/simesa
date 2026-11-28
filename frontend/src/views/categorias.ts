import { errorMessage, isOffline } from '../api/http';
import {
  createCategory,
  deactivateCategory,
  listCategories,
  updateCategory,
} from '../api/categories';
import type { CategoryDto, CreateCategoryRequest, UpdateCategoryRequest } from '../api/types';
import { listPreparationAreas } from '../api/preparationAreas';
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
import { upsertRecord } from '../db';

/**
 * Categorías del menú: alta, edición, área de preparación por defecto y
 * activación/desactivación. Los productos heredan el área de su categoría
 * cuando no definen la suya propia.
 */
export async function renderCategorias(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Categorías del menú' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva categoría' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => void openCategoryForm(null, reload));

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando categorías…');
    try {
      const categories = await listCategories();
      for (const category of categories) {
        void upsertRecord('categories', {
          id: category.id,
          name: category.name,
          description: category.description,
          isActive: category.isActive,
        }).catch(() => undefined);
      }
      renderCategories(categories);
    } catch (error) {
      if (isOffline(error)) {
        region.appendChild(
          noticeBanner('warn', 'Sin conexión: las categorías del menú requieren del servidor.'),
        );
        return;
      }
      renderError(region, errorMessage(error), () => void reload());
    }
  }

  function renderCategories(categories: CategoryDto[]): void {
    region.innerHTML = '';
    if (categories.length === 0) {
      renderEmpty(region, 'No hay categorías registradas todavía (Ej. Entradas, Bebidas, Postres).');
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Nombre', 'Descripción', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const category of categories) body.appendChild(buildCategoryRow(category));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildCategoryRow(category: CategoryDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: category.name }));
    tr.appendChild(el('td', { text: category.description ?? '—' }));
    const statusCell = el('td');
    statusCell.appendChild(
      el('span', {
        class: category.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: category.isActive ? 'Activa' : 'Inactiva',
      }),
    );
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => void openCategoryForm(category, reload));
    actions.appendChild(editBtn);
    if (category.isActive) {
      const offBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Desactivar' });
      offBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Desactivar categoría',
          message: `¿Desactivar «${category.name}»? Sus productos dejarán de ofrecerse en la toma de comandas.`,
          confirmLabel: 'Desactivar',
          danger: true,
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deactivateCategory(category.id).then(() => {
              toast('Categoría desactivada.', 'success');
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

/** Diálogo de alta/edición de categoría con área de preparación opcional. */
async function openCategoryForm(
  existing: CategoryDto | null,
  afterSave: () => Promise<void>,
): Promise<void> {
  let areaOptions: { value: string; label: string }[] = [];
  try {
    const areas = await listPreparationAreas();
    areaOptions = areas.filter((a) => a.isActive).map((a) => ({ value: a.name, label: a.name }));
  } catch {
    areaOptions = [];
  }

  const handle = openDialog(existing ? 'Editar categoría' : 'Nueva categoría');
  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);
  const nameField = textField('Nombre', { value: existing?.name ?? '', maxlength: 100 });
  const descriptionField = textField('Descripción (opcional)', {
    value: existing?.description ?? '',
    maxlength: 255,
  });
  const areaField = selectField(
    'Área de preparación por defecto (opcional)',
    [{ value: '', label: 'Sin área asignada' }, ...areaOptions],
  );
  handle.body.append(nameField.wrap, descriptionField.wrap, areaField.wrap);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
  handle.footer.append(cancelBtn, saveBtn);
  cancelBtn.addEventListener('click', () => handle.close());

  saveBtn.addEventListener('click', () => {
    alertNode.hidden = true;
    const name = nameField.input.value.trim();
    const description = descriptionField.input.value.trim();
    const destinationArea = areaField.input.value;
    if (name.length === 0) {
      nameField.setError('El nombre es obligatorio.');
      return;
    }
    nameField.setError(null);
    saveBtn.disabled = true;
    if (existing) {
      const request: UpdateCategoryRequest = {
        name,
        description: description.length > 0 ? description : null,
        isActive: existing.isActive,
      };
      if (destinationArea !== '') request.destinationArea = destinationArea;
      void updateCategory(existing.id, request)
        .then(() => {
          handle.close();
          toast('Categoría actualizada.', 'success');
          return afterSave();
        })
        .catch((error: unknown) => {
          alertNode.textContent = errorMessage(error);
          alertNode.hidden = false;
          saveBtn.disabled = false;
        });
      return;
    }
    const request: CreateCategoryRequest = {
      name,
      description: description.length > 0 ? description : null,
      isActive: true,
    };
    if (destinationArea !== '') request.destinationArea = destinationArea;
    void createCategory(request)
      .then(() => {
        handle.close();
        toast('Categoría creada.', 'success');
        return afterSave();
      })
      .catch((error: unknown) => {
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        saveBtn.disabled = false;
      });
  });
}
