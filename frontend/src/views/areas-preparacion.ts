import { errorMessage, isOffline } from '../api/http';
import {
  createPreparationArea,
  deletePreparationArea,
  listPreparationAreas,
  updatePreparationArea,
} from '../api/preparationAreas';
import type { PreparationAreaRequest } from '../api/types';
import { getAll, savePreparationAreas } from '../db';
import type { PreparationAreaRecord } from '../db';
import { confirmDialog, openDialog } from '../ui/dialog';
import { checkboxField, el, noticeBanner, renderError, renderLoading, textField, toast } from '../ui/dom';

/** Forma mínima usada para renderizar una fila de área (DTO del backend o espejo local). */
interface AreaRow {
  id: number;
  name: string;
  description: string | null;
  isActive: boolean;
  categoriesCount: number;
}

/** Áreas de preparación (RF-18, CH-M04-01): destinos de despacho del menú (solo admin). */
export async function renderAreasPreparacion(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Áreas de Preparación' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Destinos de despacho de los productos del menú (RF-18).' }),
  );
  content.appendChild(el('a', { class: 'btn btn-ghost', href: '#/kds', text: '← Volver al KDS' }));

  const region = el('div', { class: 'list-region' });
  content.appendChild(region);

  async function loadAreas(): Promise<void> {
    renderLoading(region, 'Cargando áreas…');
    try {
      const areas = await listPreparationAreas();
      void savePreparationAreas(areas).catch(() => undefined);
      renderAreas(areas);
    } catch (error) {
      if (isOffline(error)) {
        const mirrored = await getAll<PreparationAreaRecord>('preparation_areas').catch(
          () => [] as PreparationAreaRecord[],
        );
        if (mirrored.length > 0) {
          renderAreas(
            mirrored.map((record) => ({
              id: record.id,
              name: record.name,
              description: record.description,
              isActive: record.isActive,
              categoriesCount: record.categoriesCount,
            })),
            'Sin conexión: mostrando áreas guardadas localmente.',
          );
          return;
        }
      }
      renderError(region, errorMessage(error), () => void loadAreas());
    }
  }

  function renderAreas(areas: readonly AreaRow[], offlineNotice?: string): void {
    region.innerHTML = '';
    if (offlineNotice) region.appendChild(noticeBanner('warn', offlineNotice));
    const newBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva área' });
    newBtn.addEventListener('click', () => openAreaForm());
    region.appendChild(newBtn);
    if (areas.length === 0) {
      region.appendChild(el('p', { class: 'state-text', text: 'No hay áreas de preparación registradas.' }));
      return;
    }
    const titles = ['Área', 'Descripción', 'Categorías', 'Estado', 'Acciones'];
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of titles) head.appendChild(el('th', { scope: 'col', text: title }));
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const area of areas) body.appendChild(buildAreaRow(area));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildAreaRow(area: AreaRow): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: area.name }));
    tr.appendChild(el('td', { text: area.description ?? '—' }));
    tr.appendChild(el('td', { text: String(area.categoriesCount) }));
    const badge = area.isActive
      ? el('span', { class: 'badge badge-ok', text: 'Activa' })
      : el('span', { class: 'badge badge-muted', text: 'Inactiva' });
    tr.appendChild(el('td', {}, [badge]));
    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => openAreaForm(area));
    const delBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Eliminar' });
    delBtn.addEventListener('click', () => {
      void confirmDialog({
        title: 'Eliminar área',
        message: `¿Eliminar "${area.name}"? No es posible si tiene categorías o productos asociados.`,
        danger: true,
        confirmLabel: 'Eliminar',
      })
        .then((ok) => {
          if (!ok) return undefined;
          return deletePreparationArea(area.id).then(() => {
            toast('Área eliminada.', 'success');
            void loadAreas();
          });
        })
        .catch((error: unknown) => toast(errorMessage(error), 'error'));
    });
    actions.append(editBtn, delBtn);
    tr.appendChild(actions);
    return tr;
  }

  function openAreaForm(area?: AreaRow): void {
    const handle = openDialog(area ? 'Editar área' : 'Nueva área');
    const nameField = textField('Nombre del área', { value: area?.name ?? '', maxlength: 100 });
    const descriptionField = textField('Descripción (opcional)', {
      value: area?.description ?? '',
      maxlength: 255,
    });
    const activeField = checkboxField('Área activa', area?.isActive ?? true);
    handle.body.append(nameField.wrap, descriptionField.wrap, activeField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    saveBtn.addEventListener('click', () => {
      const name = nameField.input.value.trim();
      if (name.length === 0) {
        nameField.setError('El nombre del área es obligatorio.');
        return;
      }
      const description = descriptionField.input.value.trim();
      const request: PreparationAreaRequest = {
        name,
        description: description.length > 0 ? description : null,
        isActive: activeField.isChecked(),
      };
      saveBtn.disabled = true;
      const action = area ? updatePreparationArea(area.id, request) : createPreparationArea(request);
      void action
        .then(() => {
          handle.close();
          toast(area ? 'Área actualizada.' : 'Área creada.', 'success');
          void loadAreas();
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  void loadAreas();
}
