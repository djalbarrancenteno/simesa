import { errorMessage, isOffline } from '../api/http';
import { createTerminal, listTerminals, setTerminalAuthorization, updateTerminal } from '../api/terminals';
import { AREA_TYPES, type AreaType, type TerminalDto } from '../api/types';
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
} from '../ui/dom';
import type { FieldHandle } from '../ui/dom';
import { getTerminalCode } from '../terminals/heartbeat';

/** Fila común para listar terminales (remotos o desde la caché local). */
interface TerminalRow {
  id: number;
  code: string;
  name: string;
  areaType: AreaType;
  authorized: boolean;
  connectionStatus: string;
  connectionStatusLabel: string;
  /** Epoch ms UTC. */
  createdAt: number;
}

interface LoadOptions {
  fromCache: boolean;
  syncedAt?: number;
}

/**
 * Terminales del negocio: registro de dispositivos por área operativa,
 * autorización para operar y estado real de conexión. Cada dispositivo se
 * vincula con su código desde el panel «Terminal de este dispositivo» de la
 * barra lateral; mientras la sesión esté abierta anuncia su presencia.
 */
export async function renderTerminales(content: HTMLElement): Promise<void> {
  clear(content);
  content.appendChild(el('h2', { class: 'section-title', text: 'Terminales del negocio' }));
  content.appendChild(
    el('p', {
      class: 'muted',
      text:
        'Registre cada tablet o punto de venta, autorícelo y asígnele su área. ' +
        'El dispositivo se conecta al configurar su código en «Terminal de este dispositivo» (barra lateral).',
    }),
  );

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo terminal' });
  const thisDevice = getTerminalCode();
  const deviceHint = thisDevice
    ? el('p', { class: 'muted', text: `Este equipo está vinculado al terminal «${thisDevice}».` })
    : el('p', {
        class: 'muted',
        text: 'Este equipo aún no tiene código de terminal configurado.',
      });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, deviceHint, region);

  createBtn.addEventListener('click', () => openTerminalForm(null, () => loadTerminals(region)));
  await loadTerminals(region);
}

/* ------------------------------ Carga de datos -------------------------- */

async function loadTerminals(region: HTMLElement): Promise<void> {
  renderLoading(region, 'Cargando terminales…');
  try {
    const terminals = await listTerminals();
    renderTerminalsTable(region, terminals.map(toRow), { fromCache: false });
  } catch (error) {
    if (isOffline(error)) {
      const banner = noticeBanner('warn', 'Sin conexión: el estado de los terminales requiere del servidor.');
      const retry = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Reintentar' });
      retry.addEventListener('click', () => void loadTerminals(region));
      banner.appendChild(retry);
      region.innerHTML = '';
      region.appendChild(banner);
      return;
    }
    renderError(region, errorMessage(error), () => loadTerminals(region));
  }
}

function toRow(terminal: TerminalDto): TerminalRow {
  return {
    id: terminal.id,
    code: terminal.code,
    name: terminal.name,
    areaType: terminal.areaType,
    authorized: terminal.authorized,
    connectionStatus: terminal.connectionStatus,
    connectionStatusLabel: terminal.connectionStatusLabel,
    createdAt: Date.parse(terminal.createdAt),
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
      renderError(container, 'Sin conexión y sin datos guardados.', () => loadTerminals(container));
    } else {
      renderEmpty(container, 'No hay terminales registrados. Use «Nuevo terminal» para dar de alta el primer dispositivo.');
    }
    return;
  }

  const table = el('table', { class: 'table' });
  const headRow = el('tr');
  for (const title of ['Código', 'Nombre', 'Área', 'Autorización', 'Conexión', 'Registrado', 'Acciones']) {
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
        text: row.authorized ? 'Autorizado' : 'Sin autorizar',
      }),
    ]),
  );
  // Estado real de conexión: «Conectado»/«Desconectado» tal como lo refleja
  // el servidor tras el latido autenticado del dispositivo.
  const connected = row.connectionStatus === 'CONNECTED';
  tr.appendChild(
    el('td', {}, [
      el('span', {
        class: connected ? 'badge badge-ok' : 'badge badge-warn',
        text: connected ? 'Conectado' : 'Desconectado',
      }),
    ]),
  );
  tr.appendChild(el('td', { class: 'cell-utc', text: formatUtc(row.createdAt) }));

  const actions = el('td', { class: 'cell-actions' });
  actions.appendChild(actionButton('Editar', () => openTerminalForm(row, reload)));
  actions.appendChild(
    actionButton(
      row.authorized ? 'Desautorizar' : 'Autorizar',
      () => void toggleAuthorization(row, reload),
      row.authorized ? 'btn-danger' : 'btn-ok',
    ),
  );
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

/* --------------------------- Diálogo crear/editar ----------------------- */

function openTerminalForm(existing: TerminalRow | null, reload: () => Promise<void>): void {
  const isEdit = existing !== null;
  const handle = openDialog(isEdit ? 'Editar terminal' : 'Nuevo terminal');

  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);

  let codeField: FieldHandle | null = null;
  if (existing === null) {
    const field = textField('Código único del dispositivo', {
      maxlength: 50,
      placeholder: 'Ej. TABLET-SALON-01',
    });
    codeField = field;
    handle.body.appendChild(field.wrap);
  } else {
    handle.body.appendChild(
      el('div', { class: 'field' }, [
        el('label', { text: 'Código del dispositivo' }),
        el('p', { class: 'readonly-value', text: existing.code }),
        el('p', { class: 'muted', text: 'El código identifica al equipo y no puede modificarse.' }),
      ]),
    );
  }

  const nameField = textField('Nombre visible', {
    value: existing?.name ?? '',
    maxlength: 100,
    placeholder: 'Ej. Tablet Salón 01',
  });
  const areaField = selectField(
    'Área operativa',
    AREA_TYPES.map((area) => ({ value: area, label: area })),
    existing?.areaType ?? 'Sala',
  );
  handle.body.append(nameField.wrap, areaField.wrap);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const submitBtn = el('button', {
    class: 'btn btn-primary',
    type: 'button',
    text: isEdit ? 'Guardar cambios' : 'Registrar terminal',
  });
  handle.footer.append(cancelBtn, submitBtn);
  cancelBtn.addEventListener('click', () => handle.close());

  submitBtn.addEventListener('click', () => {
    alertNode.hidden = true;
    nameField.setError(null);
    areaField.setError(null);
    codeField?.setError(null);

    const code = codeField?.input.value.trim() ?? '';
    const name = nameField.input.value.trim();
    const areaType = areaField.input.value as AreaType;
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

    submitBtn.disabled = true;
    const originalLabel = submitBtn.textContent;
    submitBtn.textContent = 'Guardando…';
    const action =
      existing !== null
        ? updateTerminal(existing.id, { name, areaType })
        : createTerminal({ code, name, areaType });
    void action
      .then(() => {
        handle.close();
        toast(
          existing !== null
            ? 'Terminal actualizado.'
            : `Terminal «${code}» registrado. Autorícelo para habilitarlo.`,
          'success',
        );
        return reload();
      })
      .catch((error: unknown) => {
        // Mensaje del servidor (código duplicado, validación, etc.) tal cual.
        alertNode.textContent = errorMessage(error);
        alertNode.hidden = false;
        submitBtn.disabled = false;
        submitBtn.textContent = originalLabel;
      });
  });
}
