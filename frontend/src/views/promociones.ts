import { errorMessage, isOffline } from '../api/http';
import { createPromotion, deletePromotion, listPromotions, updatePromotion } from '../api/promotions';
import type {
  CreatePromotionRequest,
  PromotionDto,
  UpdatePromotionRequest,
} from '../api/types';
import { listCategories } from '../api/categories';
import { listProducts } from '../api/products';
import type { CategoryDto } from '../api/types';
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

/** Días de la semana para promociones recurrentes. */
const WEEKDAYS: readonly { value: string; label: string }[] = [
  { value: 'MON', label: 'Lunes' },
  { value: 'TUE', label: 'Martes' },
  { value: 'WED', label: 'Miércoles' },
  { value: 'THU', label: 'Jueves' },
  { value: 'FRI', label: 'Viernes' },
  { value: 'SAT', label: 'Sábado' },
  { value: 'SUN', label: 'Domingo' },
];

const WEEKDAY_LABELS: Record<string, string> = Object.fromEntries(
  WEEKDAYS.map((day) => [day.value, day.label]),
);

/** Texto comercial de la vigencia de una promoción. */
function promotionSchedule(promo: PromotionDto): string {
  const days = (promo.daysOfWeek ?? '')
    .toUpperCase()
    .split(',')
    .map((code) => WEEKDAY_LABELS[code.trim()] ?? code.trim())
    .filter((label) => label.length > 0)
    .join(', ');
  return `${promo.startDate} a ${promo.endDate}${days.length > 0 ? ` · ${days}` : ''} · ${promo.timeStart.slice(0, 5)}–${promo.timeEnd.slice(0, 5)}`;
}

/** Texto comercial del descuento. */
function promotionDiscount(promo: PromotionDto): string {
  return promo.discountType === 'percentage'
    ? `${promo.discountValue}% de descuento`
    : `${promo.discountValue.toFixed(2)} Bs de descuento`;
}

/**
 * Reconstruye el body COMPLETO que exige el servidor al actualizar una
 * promoción: el PUT valida todos los campos (nombre, destino, descuento,
 * vigencia y franja horaria), por lo que un body parcial con solo `isActive`
 * sería rechazado. `isActiveOverride` permite alternar el estado sin perder
 * el resto de la definición.
 */
export function promotionToRequest(
  promo: PromotionDto,
  isActiveOverride?: boolean,
): CreatePromotionRequest {
  return {
    name: promo.name,
    targetType: promo.targetType,
    targetId: promo.targetId,
    discountType: promo.discountType,
    discountValue: promo.discountValue,
    startDate: promo.startDate,
    endDate: promo.endDate,
    timeStart: promo.timeStart,
    timeEnd: promo.timeEnd,
    daysOfWeek: promo.daysOfWeek,
    isActive: isActiveOverride ?? promo.isActive,
  };
}

/**
 * Promociones programadas: tarifas por porcentaje o precio fijo con vigencia
 * por rango de fechas, días de la semana y franja horaria. En la toma de
 * comandas el precio vigente se muestra y se aplica automáticamente.
 */
export async function renderPromociones(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Promociones y tarifas especiales' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva promoción' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => void openPromotionForm(null, reload));

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando promociones…');
    try {
      renderPromotions(await listPromotions());
    } catch (error) {
      if (isOffline(error)) {
        region.appendChild(noticeBanner('warn', 'Sin conexión: las promociones requieren del servidor.'));
        return;
      }
      renderError(region, errorMessage(error), () => void reload());
    }
  }

  function renderPromotions(promotions: PromotionDto[]): void {
    region.innerHTML = '';
    if (promotions.length === 0) {
      renderEmpty(region, 'No hay promociones configuradas todavía (Ej. Happy hour de bebidas).');
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['Promoción', 'Descuento', 'Vigencia', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const promo of promotions) body.appendChild(buildPromotionRow(promo));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildPromotionRow(promo: PromotionDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: promo.name }));
    tr.appendChild(el('td', { text: promotionDiscount(promo) }));
    tr.appendChild(el('td', { text: promotionSchedule(promo) }));
    const statusCell = el('td');
    statusCell.appendChild(
      el('span', {
        class: promo.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: promo.isActive ? 'Activa' : 'Inactiva',
      }),
    );
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => void openPromotionForm(promo, reload));
    actions.appendChild(editBtn);
    const toggleBtn = el('button', {
      class: promo.isActive ? 'btn btn-sm btn-danger' : 'btn btn-sm btn-ok',
      type: 'button',
      text: promo.isActive ? 'Desactivar' : 'Activar',
    });
    toggleBtn.addEventListener('click', () => {
      // El servidor exige el body completo en el PUT: se reconstruye desde la
      // promoción vigente alternando únicamente su estado activo.
      const request: UpdatePromotionRequest = promotionToRequest(promo, !promo.isActive);
      void updatePromotion(promo.id, request)
        .then(() => {
          toast(promo.isActive ? 'Promoción desactivada.' : 'Promoción activada.', 'success');
          return reload();
        })
        .catch((error: unknown) => toast(errorMessage(error), 'error'));
    });
    actions.appendChild(toggleBtn);
    const delBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Eliminar' });
    delBtn.addEventListener('click', () => {
      void confirmDialog({
        title: 'Eliminar promoción',
        message: `¿Eliminar la promoción «${promo.name}»? Esta acción no se puede deshacer.`,
        confirmLabel: 'Eliminar',
        danger: true,
      })
        .then((ok) => {
          if (!ok) return undefined;
          return deletePromotion(promo.id).then(() => {
            toast('Promoción eliminada.', 'success');
            return reload();
          });
        })
        .catch((error: unknown) => toast(errorMessage(error), 'error'));
    });
    actions.appendChild(delBtn);
    tr.appendChild(actions);
    return tr;
  }

  void reload();
}

/** Diálogo de alta/edición de promoción programada. */
async function openPromotionForm(
  existing: PromotionDto | null,
  afterSave: () => Promise<void>,
): Promise<void> {
  const handle = openDialog(existing ? 'Editar promoción' : 'Nueva promoción');
  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);

  const nameField = textField('Nombre de la promoción', {
    value: existing?.name ?? '',
    maxlength: 120,
    placeholder: 'Ej. Happy hour de bebidas',
  });
  handle.body.appendChild(nameField.wrap);

  /* ------------------- Destino: producto o categoría ------------------- */
  const [categories, products] = await Promise.all([
    listCategories().catch(() => [] as CategoryDto[]),
    listProducts({ isActive: true }).catch(() => []),
  ]);
  const targetKindField = selectField('Aplica a', [
    { value: 'category', label: 'Una categoría del menú' },
    { value: 'product', label: 'Un producto específico' },
  ], existing?.targetType);
  const categoryField = selectField(
    'Categoría',
    categories.filter((c) => c.isActive).map((c) => ({ value: String(c.id), label: c.name })),
    existing?.targetType === 'category' ? String(existing.targetId) : undefined,
  );
  const productField = selectField(
    'Producto',
    products.map((p) => ({ value: String(p.id), label: p.name })),
    existing?.targetType === 'product' ? String(existing.targetId) : undefined,
  );
  handle.body.append(targetKindField.wrap, categoryField.wrap, productField.wrap);
  const syncTargetVisibility = (): void => {
    const kind = targetKindField.input.value;
    categoryField.wrap.hidden = kind !== 'category';
    productField.wrap.hidden = kind !== 'product';
  };
  targetKindField.input.addEventListener('change', syncTargetVisibility);
  syncTargetVisibility();

  /* ---------------------------- Descuento ------------------------------- */
  const discountTypeField = selectField(
    'Tipo de descuento',
    [
      { value: 'percentage', label: 'Porcentaje (%)' },
      { value: 'fixed_amount', label: 'Monto fijo (Bs)' },
    ],
    existing?.discountType,
  );
  const discountValueField = textField(
    existing?.discountType === 'fixed_amount' ? 'Monto de descuento (Bs)' : 'Porcentaje de descuento',
    { type: 'number', value: existing ? String(existing.discountValue) : '' },
  );
  discountTypeField.input.addEventListener('change', () => {
    const label = discountTypeField.input.value === 'fixed_amount'
      ? 'Monto de descuento (Bs)'
      : 'Porcentaje de descuento';
    const amountLabel = discountValueField.wrap.querySelector('label');
    if (amountLabel) amountLabel.textContent = label;
  });
  handle.body.append(discountTypeField.wrap, discountValueField.wrap);

  /* ----------------------------- Vigencia ------------------------------- */
  const today = new Date();
  const isoToday = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
  const startField = textField('Desde (fecha)', {
    type: 'date',
    value: existing?.startDate ?? isoToday,
  });
  const endField = textField('Hasta (fecha)', {
    type: 'date',
    value: existing?.endDate ?? isoToday,
  });
  const timeStartField = textField('Hora de inicio', {
    type: 'time',
    value: existing ? existing.timeStart.slice(0, 5) : '17:00',
  });
  const timeEndField = textField('Hora de fin', {
    type: 'time',
    value: existing ? existing.timeEnd.slice(0, 5) : '20:00',
  });
  handle.body.append(startField.wrap, endField.wrap, timeStartField.wrap, timeEndField.wrap);

  handle.body.appendChild(el('p', { class: 'page-subtitle', text: 'Días de la semana' }));
  const daysBox = el('div', { class: 'filter-bar' });
  const existingDays = new Set((existing?.daysOfWeek ?? 'MON,TUE,WED,THU,FRI').toUpperCase().split(',').map((d) => d.trim()));
  for (const day of WEEKDAYS) {
    const check = el('input', { type: 'checkbox', class: 'checkbox', id: `promo-day-${day.value}` });
    if (existingDays.has(day.value)) check.checked = true;
    const label = el('label', { class: 'checkbox-label', for: `promo-day-${day.value}` }, [
      check,
      el('span', { text: day.label }),
    ]);
    daysBox.appendChild(label);
  }
  handle.body.appendChild(daysBox);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
  handle.footer.append(cancelBtn, saveBtn);
  cancelBtn.addEventListener('click', () => handle.close());

  saveBtn.addEventListener('click', () => {
    alertNode.hidden = true;
    const name = nameField.input.value.trim();
    const targetType = targetKindField.input.value;
    const targetField = targetType === 'category' ? categoryField : productField;
    const targetId = Number(targetField.input.value);
    const discountType = discountTypeField.input.value;
    const discountValue = Number(discountValueField.input.value);
    const startDate = startField.input.value;
    const endDate = endField.input.value;
    const timeStart = timeStartField.input.value;
    const timeEnd = timeEndField.input.value;
    const days = Array.from(daysBox.querySelectorAll<HTMLInputElement>('input[type="checkbox"]'))
      .filter((check) => check.checked)
      .map((check) => check.id.replace('promo-day-', ''))
      .join(',');

    let valid = true;
    if (name.length === 0) {
      nameField.setError('El nombre es obligatorio.');
      valid = false;
    } else nameField.setError(null);
    if (!Number.isInteger(targetId) || targetId <= 0) {
      targetField.setError('Seleccione el destino de la promoción.');
      valid = false;
    } else targetField.setError(null);
    if (!Number.isFinite(discountValue) || discountValue <= 0) {
      discountValueField.setError('El descuento debe ser mayor a 0.');
      valid = false;
    } else if (discountType === 'percentage' && discountValue > 100) {
      discountValueField.setError('El porcentaje no puede superar 100.');
      valid = false;
    } else discountValueField.setError(null);
    if (startDate === '' || endDate === '' || startDate > endDate) {
      startField.setError('Indique un rango de fechas válido.');
      valid = false;
    } else startField.setError(null);
    if (timeStart === '' || timeEnd === '' || timeStart > timeEnd) {
      timeStartField.setError('La franja horaria no es válida.');
      valid = false;
    } else timeStartField.setError(null);
    if (days.length === 0) {
      alertNode.textContent = 'Marque al menos un día de la semana.';
      alertNode.hidden = false;
      valid = false;
    }
    if (!valid) return;

    const request: CreatePromotionRequest = {
      name,
      targetType,
      targetId,
      discountType,
      discountValue,
      startDate,
      endDate,
      timeStart: `${timeStart}:00`,
      timeEnd: `${timeEnd}:00`,
      daysOfWeek: days,
      isActive: existing ? existing.isActive : true,
    };
    saveBtn.disabled = true;
    const action = existing ? updatePromotion(existing.id, request) : createPromotion(request);
    void action
      .then(() => {
        handle.close();
        toast(existing ? 'Promoción actualizada.' : 'Promoción creada.', 'success');
        return afterSave();
      })
      .catch((error: unknown) => {
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        saveBtn.disabled = false;
      });
  });
}
