import { errorMessage, isOffline } from '../api/http';
import {
  createTerminal,
  deleteTerminal,
  listTerminals,
  setTerminalAuthorization,
  updateTerminal,
} from '../api/terminals';
import { AREA_TYPES, type AreaType, type TerminalDto } from '../api/types';
import {
  STORE_TERMINALS,
  getAll,
  getSyncMeta,
  markSynced,
  replaceAll,
  toUtcMs,
  type TerminalRecord,
} from '../db/index';
import { confirmDialog, openDialog } from '../ui/dialog';
import {
  clear,
  el,
  formatUtc,
  noticeBanner,
  renderEmpty,
  renderError,
  renderLoading,
  selectField,
  textField,
  toast,
  type FieldHandle,
} from '../ui/dom';

/** Fila común para listar terminales (remotos o desde la caché local). */
interface TerminalRow {
  id: number;
  code: string;
  name: string;
  areaType: AreaType;
  authorized: boolean;
  /** Epoch ms UTC. */
  createdAt: number;
}

interface LoadOptions {
  fromCache: boolean;
  syncedAt?: number;
}

/** Gestión de terminales — CH-M01-06 (solo rol admin, RF-04). */
export async function renderTerminales(content: HTMLElement): Promise<void> {
  clear(content);
  content.appendChild(el('h1', { class: 'page-title', text: 'Terminales' }));
  content.appendChild(
    el('p', {
      class: 'page-subtitle',
      text: 'Registro, autorización y baja de dispositivos asignados por área operativa (RF-04).',
    }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo terminal' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => openTerminalForm(null, () => loadTerminals(region)));
  await loadTerminals(region);
}

/* ------------------------------ Carga de datos -------------------------- */

async function loadTerminals(region: HTMLElement): Promise<void> {
  renderLoading(region, 'Cargando terminales…');
  try {
    const terminals = await listTerminals();
    try {
      await replaceAll(STORE_TERMINALS, terminals.map(toRecord));
      await markSynced(STORE_TERMINALS);
    } catch (cacheError) {
      console.warn('No se pudo actualizar la caché local de terminales:', cacheError);
    }
    renderTerminalsTable(region, terminals.map(toRecord), { fromCache: false });
  } catch (error) {
    if (isOffline(error)) {
      try {
        const cached = await getAll<TerminalRecord>(STORE_TERMINALS);
        const meta = await getSyncMeta(STORE_TERMINALS);
        if (cached.length > 0) {
          renderTerminalsTable(region, cached, { fromCache: true, syncedAt: meta?.syncedAt });
          return;
        }
      } catch (dbError) {
        console.warn('No se pudo leer la caché local de terminales:', dbError);
      }
    }
    renderError(region, errorMessage(error), () => loadTerminals(region));
  }
}

function toRecord(terminal: TerminalDto): TerminalRecord {
  return {
    id: terminal.id,
    code: terminal.code,
    name: terminal.name,
    areaType: terminal.areaType,
    authorized: terminal.authorized,
    active: terminal.active ?? true,
    createdAt: toUtcMs(terminal.createdAt),
  };
}

/* ------------------------------ Tabla ----------------------------------- */

function renderTerminalsTable(
  container: HTMLElement,
  rows: readonly TerminalRow[],
  options: LoadOptions,
): void {
  clear(container);

  if (rows.length === 0) {
    if (options.fromCache) {
      renderError(container, 'Sin conexión y sin datos en la caché local.', () => loadTerminals(container));
    } else {
      renderEmpty(container, 'No hay terminales registrados. Use «Nuevo terminal» para dar de alta el primer dispositivo.');
    }
    return;
  }

  if (options.fromCache) {
    const when = options.syncedAt ? formatUtc(options.syncedAt) : 'sin registrar';
    const banner = noticeBanner(
      'warn',
      `Sin conexión: mostrando la copia local de terminales (última sincronización: ${when}).`,
    );
    const retry = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Reintentar' });
    retry.addEventListener('click', () => void loadTerminals(container));
    banner.appendChild(retry);
    container.appendChild(banner);
  }

  const table = el('table', { class: 'table' });
  const headRow = el('tr');
  for (const title of ['Código', 'Nombre', 'Área', 'Autorización', 'Creado (UTC)', 'Acciones']) {
    headRow.appendChild(el('th', { scope: 'col', text: title }));
  }
  table.appendChild(el('thead', {}, [headRow]));

  const body = el('tbody');
  for (const row of rows) body.appendChild(buildTerminalRow(row, container));
  table.appendChild(body);

  container.appendChild(el('div', { class: 'table-wrap' }, [table]));
}

function buildTerminalRow(row: TerminalRow, container: HTMLElement): HTMLElement {
  const reload = (): Promise<void> => loadTerminals(container);
  const tr = el('tr');

  tr.appendChild(el('td', { class: 'cell-code', text: row.code }));
  tr.appendChild(el('td', { text: row.name }));
  tr.appendChild(el('td', { text: row.areaType }));
  tr.appendChild(
    el('td', {}, [
      el('span', {
        class: row.authorized ? 'badge badge-ok' : 'badge badge-muted',
        text: row.authorized ? 'Autorizado' : 'No autorizado',
      }),
    ]),
  );
  tr.appendChild(el('td', { class: 'cell-utc', text: formatUtc(row.createdAt) }));

  // Nueva celda: estado activo/inactivo
  const statusCell = el('td', { class: 'cell-status' });
  const statusBadge = el('span', {
    class: row.active ? 'badge badge-ok' : 'badge badge-muted',
    text: row.active ? 'Activo' : 'Inactivo',
  });
  statusCell.appendChild(statusBadge);

  const actions = el('td', { class: 'cell-actions' });
  actions.appendChild(actionButton('Editar', () => openTerminalForm(row, reload)));
  actions.appendChild(
    actionButton(
      row.authorized ? 'Desautorizar' : 'Autorizar',
      () => void toggleAuthorization(row, reload),
      row.authorized ? 'btn-danger' : 'btn-ok',
    ),
  );
  actions.appendChild(actionButton('Eliminar', () => void removeTerminal(row, reload), 'btn-danger'));
  tr.appendChild(statusCell);
  tr.appendChild(actions);
  return tr;
}

function actionButton(label: string, onClick: () => void, variant = 'btn-ghost'): HTMLElement {
  const button = el('button', { class: `btn btn-sm ${variant}`, type: 'button', text: label });
  button.addEventListener('click', onClick);
  return button;
}

/* ------------------------------ Acciones -------------------------------- */

async function toggleAuthorization(row: TerminalRow, reload: () => Promise<void>): Promise<void> {
  const nextValue = !row.authorized;
  const confirmed = await confirmDialog({
    title: nextValue ? 'Autorizar terminal' : 'Desautorizar terminal',
    message: nextValue
      ? `¿Autorizar el terminal «${row.name}» (${row.code}) para operar en el sistema?`
      : `¿Desautorizar el terminal «${row.name}» (${row.code})? Dejará de poder operar en el sistema.`,
    confirmLabel: nextValue ? 'Autorizar' : 'Desautorizar',
    danger: !nextValue,
  });
  if (!confirmed) return;
  try {
    await setTerminalAuthorization(row.id, nextValue);
    toast(nextValue ? 'Terminal autorizado.' : 'Terminal desautorizado.', 'success');
    await reload();
  } catch (error) {
    toast(errorMessage(error), 'error');
  }
}

async function removeTerminal(row: TerminalRow, reload: () => Promise<void>): Promise<void> {
  const confirmed = await confirmDialog({
    title: 'Eliminar terminal',
    message:
      `¿Eliminar el terminal «${row.name}» (${row.code})? ` +
      'Esta acción no se puede deshacer.',
    confirmLabel: 'Eliminar',
    danger: true,
  });
  if (!confirmed) return;
  try {
    await deleteTerminal(row.id);
    toast('Terminal eliminado.', 'success');
    await reload();
  } catch (error) {
    toast(errorMessage(error), 'error');
  }
}

async function toggleStatus(row: TerminalRow, reload: () => Promise<void>): Promise<void> {
  const nextActive = !row.active;
  const confirmed = await confirmDialog({
    title: nextActive ? 'Activar terminal' : 'Desactivar terminal',
    message:
      `¿${nextActive ? 'Activar' : 'Desactivar'} el terminal «${row.name}» (${row.code})? ` +
      (nextActive
        ? 'El terminal pasará a estar activo y podrá operar en el área asignada.'
        : 'El terminal quedará inactivo y no podrá operar hasta que se reactive.'),
    confirmLabel: nextActive ? 'Activar' : 'Desactivar',
    danger: !nextActive,
  });
  if (!confirmed) return;
  try {
    await updateTerminal(row.id, { name: row.name, areaType: row.areaType, active: nextActive });
    toast(nextActive ? 'Terminal activado.' : 'Terminal desactivado.', 'success');
    await reload();
  } catch (error) {
    toast(errorMessage(error), 'error');
  }
}

/* --------------------------- Diálogo crear/editar ----------------------- */

function openTerminalForm(existing: TerminalRow | null, reload: () => Promise<void>): void {
  const current = existing;
  const isEdit = current !== null;
  const handle = openDialog(isEdit ? 'Editar terminal' : 'Nuevo terminal');

  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);

  let codeField: FieldHandle | null = null;
  if (current === null) {
    codeField = textField('Código', {
      maxlength: 50,
      placeholder: 'Serial o código único (máx. 50)',
    });
    handle.body.appendChild(codeField.wrap);
  } else {
    handle.body.appendChild(
      el('div', { class: 'field' }, [
        el('label', { text: 'Código' }),
        el('p', { class: 'readonly-value', text: current.code }),
      ]),
    );
  }

  const nameField = textField('Nombre', {
    value: current?.name ?? '',
    maxlength: 100,
    placeholder: 'Ej. Tablet Salón 01 (máx. 100)',
  });
  const areaField = selectField(
    'Área operativa',
    AREA_TYPES.map((area) => ({ value: area, label: area })),
    current?.areaType ?? 'Sala',
  );
  const activeField = current !== null ? checkboxField('Terminal activo', current.active) : null;
  handle.body.append(nameField.wrap, areaField.wrap);
  if (activeField) handle.body.appendChild(activeField.wrap);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const submitBtn = el('button', {
    class: 'btn btn-primary',
    type: 'submit',
    text: isEdit ? 'Guardar cambios' : 'Crear terminal',
  });
  handle.footer.append(cancelBtn, submitBtn);
  cancelBtn.addEventListener('click', handle.close);

  handle.form.addEventListener('submit', (event) => {
    event.preventDefault();
    void save();
  });

  async function save(): Promise<void> {
    alertNode.hidden = true;
    nameField.setError(null);
    areaField.setError(null);
    codeField?.setError(null);

    const code = codeField?.input.value.trim() ?? '';
    const name = nameField.input.value.trim();
    const areaType = areaField.input.value as AreaType;
    const active = activeField ? activeField.isChecked() : (current?.active ?? true);
    let valid = true;

    if (codeField) {
      if (code.length === 0) {
        codeField.setError('El código es obligatorio.');
        valid = false;
      } else if (code.length > 50) {
        codeField.setError('El código no puede superar los 50 caracteres.');
        valid = false;
      }
    }
    if (name.length === 0) {
      nameField.setError('El nombre es obligatorio.');
      valid = false;
    } else if (name.length > 100) {
      nameField.setError('El nombre no puede superar los 100 caracteres.');
      valid = false;
    }
    if (!valid) return;

    const originalLabel = submitBtn.textContent;
    submitBtn.disabled = true;
    submitBtn.textContent = 'Guardando…';
    try {
      if (current !== null) {
        await updateTerminal(current.id, { name, areaType, active });
      } else {
        await createTerminal({ code, name, areaType, active: active ?? true });
      }
      handle.close();
      toast(current !== null ? 'Terminal actualizado.' : `Terminal «${code}» creado.`, 'success');
      await reload();
    } catch (error) {
      // Muestra el mensaje del backend (409 duplicado, 400 validación, etc.).
      alertNode.textContent = errorMessage(error);
      alertNode.hidden = false;
      submitBtn.disabled = false;
      submitBtn.textContent = originalLabel;
    }
  }
}
