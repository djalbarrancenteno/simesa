import { errorMessage, isOffline } from '../api/http';
import { createUser, listUsers, resetUserPassword, updateUser } from '../api/users';
import { ROLES, type Role, type UserDto } from '../api/types';
import { ROLE_LABELS } from '../auth/session';
import {
  STORE_USERS,
  getAll,
  getSyncMeta,
  markSynced,
  replaceAll,
  toUtcMs,
  type UserRecord,
} from '../db/index';
import { confirmDialog, openDialog } from '../ui/dialog';
import {
  checkboxField,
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

/** Fila común para listar usuarios (remotos o desde la caché local). */
interface UserRow {
  id: number;
  username: string;
  fullName: string;
  role: Role;
  active: boolean;
  /** Epoch ms UTC. */
  createdAt: number;
}

interface LoadOptions {
  fromCache: boolean;
  syncedAt?: number;
}

/** Gestión de cuentas de usuario — CH-M01-05 (solo rol admin, RF-03). */
export async function renderUsuarios(content: HTMLElement): Promise<void> {
  clear(content);
  content.appendChild(el('h1', { class: 'page-title', text: 'Usuarios' }));
  content.appendChild(
    el('p', {
      class: 'page-subtitle',
      text: 'Gestión de cuentas de usuario y control de acceso basado en roles (RF-03).',
    }),
  );

  const region = el('div', { class: 'list-region' });
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo usuario' });
  const toolbar = el('div', { class: 'toolbar' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => openUserForm(null, () => loadUsers(region)));
  await loadUsers(region);
}

/* ------------------------------ Carga de datos -------------------------- */

async function loadUsers(region: HTMLElement): Promise<void> {
  renderLoading(region, 'Cargando usuarios…');
  try {
    const users = await listUsers();
    try {
      await replaceAll(STORE_USERS, users.map(toRecord));
      await markSynced(STORE_USERS);
    } catch (cacheError) {
      console.warn('No se pudo actualizar la caché local de usuarios:', cacheError);
    }
    renderUsersTable(region, users.map(toRecord), { fromCache: false });
  } catch (error) {
    if (isOffline(error)) {
      try {
        const cached = await getAll<UserRecord>(STORE_USERS);
        const meta = await getSyncMeta(STORE_USERS);
        if (cached.length > 0) {
          renderUsersTable(region, cached, { fromCache: true, syncedAt: meta?.syncedAt });
          return;
        }
      } catch (dbError) {
        console.warn('No se pudo leer la caché local de usuarios:', dbError);
      }
    }
    renderError(region, errorMessage(error), () => loadUsers(region));
  }
}

function toRecord(user: UserDto): UserRecord {
  return {
    id: user.id,
    username: user.username,
    fullName: user.fullName,
    role: user.role,
    active: user.active,
    createdAt: toUtcMs(user.createdAt),
  };
}

/* ------------------------------ Tabla ----------------------------------- */

function renderUsersTable(container: HTMLElement, rows: readonly UserRow[], options: LoadOptions): void {
  clear(container);

  if (rows.length === 0) {
    if (options.fromCache) {
      renderError(container, 'Sin conexión y sin datos en la caché local.', () => loadUsers(container));
    } else {
      renderEmpty(container, 'No hay usuarios registrados. Use «Nuevo usuario» para crear la primera cuenta.');
    }
    return;
  }

  if (options.fromCache) {
    const when = options.syncedAt ? formatUtc(options.syncedAt) : 'sin registrar';
    const banner = noticeBanner(
      'warn',
      `Sin conexión: mostrando la copia local de usuarios (última sincronización: ${when}).`,
    );
    const retry = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Reintentar' });
    retry.addEventListener('click', () => void loadUsers(container));
    banner.appendChild(retry);
    container.appendChild(banner);
  }

  const table = el('table', { class: 'table' });
  const headRow = el('tr');
  for (const title of ['Usuario', 'Nombre completo', 'Rol', 'Estado', 'Creado (UTC)', 'Acciones']) {
    headRow.appendChild(el('th', { scope: 'col', text: title }));
  }
  table.appendChild(el('thead', {}, [headRow]));

  const body = el('tbody');
  for (const row of rows) body.appendChild(buildUserRow(row, container));
  table.appendChild(body);

  container.appendChild(el('div', { class: 'table-wrap' }, [table]));
}

function buildUserRow(row: UserRow, container: HTMLElement): HTMLElement {
  const reload = (): Promise<void> => loadUsers(container);
  const tr = el('tr');

  tr.appendChild(el('td', { text: row.username }));
  tr.appendChild(el('td', { text: row.fullName }));
  tr.appendChild(el('td', { text: ROLE_LABELS[row.role] }));
  tr.appendChild(
    el('td', {}, [
      el('span', {
        class: row.active ? 'badge badge-ok' : 'badge badge-muted',
        text: row.active ? 'Activo' : 'Inactivo',
      }),
    ]),
  );
  tr.appendChild(el('td', { class: 'cell-utc', text: formatUtc(row.createdAt) }));

  const actions = el('td', { class: 'cell-actions' });
  actions.appendChild(actionButton('Editar', () => openUserForm(row, reload)));
  actions.appendChild(actionButton('Contraseña', () => openPasswordForm(row, reload)));
  actions.appendChild(
    actionButton(
      row.active ? 'Desactivar' : 'Activar',
      () => void toggleStatus(row, reload),
      row.active ? 'btn-danger' : 'btn-ok',
    ),
  );
  tr.appendChild(actions);
  return tr;
}

function actionButton(label: string, onClick: () => void, variant = 'btn-ghost'): HTMLElement {
  const button = el('button', {
    class: `btn btn-sm ${variant}`,
    type: 'button',
    text: label,
  });
  button.addEventListener('click', onClick);
  return button;
}

/* ------------------------------ Acciones -------------------------------- */

async function toggleStatus(row: UserRow, reload: () => Promise<void>): Promise<void> {
  const nextActive = !row.active;
  if (!nextActive) {
    const confirmed = await confirmDialog({
      title: 'Desactivar usuario',
      message:
        `¿Desea desactivar a «${row.fullName}» (${row.username})? ` +
        'No podrá iniciar sesión hasta que vuelva a activarse.',
      confirmLabel: 'Desactivar',
      danger: true,
    });
    if (!confirmed) return;
  }
  try {
    await updateUser(row.id, { fullName: row.fullName, role: row.role, active: nextActive });
    toast(nextActive ? 'Usuario activado.' : 'Usuario desactivado.', 'success');
    await reload();
  } catch (error) {
    toast(errorMessage(error), 'error');
  }
}

/* --------------------------- Diálogo crear/editar ----------------------- */

function openUserForm(existing: UserRow | null, reload: () => Promise<void>): void {
  const current = existing;
  const isEdit = current !== null;
  const handle = openDialog(isEdit ? 'Editar usuario' : 'Nuevo usuario');

  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  handle.body.appendChild(alertNode);

  let usernameField: FieldHandle | null = null;
  let passwordField: FieldHandle | null = null;

  if (current === null) {
    usernameField = textField('Usuario', {
      autocomplete: 'username',
      maxlength: 50,
      placeholder: 'Máximo 50 caracteres',
    });
    passwordField = textField('Contraseña', {
      type: 'password',
      autocomplete: 'new-password',
      placeholder: 'No puede estar vacía',
    });
    handle.body.append(usernameField.wrap, passwordField.wrap);
  } else {
    handle.body.appendChild(
      el('div', { class: 'field' }, [
        el('label', { text: 'Usuario' }),
        el('p', { class: 'readonly-value', text: current.username }),
      ]),
    );
  }

  const fullNameField = textField('Nombre completo', {
    value: current?.fullName ?? '',
    autocomplete: 'name',
    maxlength: 150,
    placeholder: 'Máximo 150 caracteres',
  });
  const roleField = selectField(
    'Rol',
    ROLES.map((role) => ({ value: role, label: ROLE_LABELS[role] })),
    current?.role ?? 'waiter',
  );
  const activeField = current !== null ? checkboxField('Usuario activo', current.active) : null;

  handle.body.appendChild(fullNameField.wrap);
  handle.body.appendChild(roleField.wrap);
  if (activeField) handle.body.appendChild(activeField.wrap);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const submitBtn = el('button', {
    class: 'btn btn-primary',
    type: 'submit',
    text: isEdit ? 'Guardar cambios' : 'Crear usuario',
  });
  handle.footer.append(cancelBtn, submitBtn);
  cancelBtn.addEventListener('click', handle.close);

  handle.form.addEventListener('submit', (event) => {
    event.preventDefault();
    void save();
  });

  async function save(): Promise<void> {
    alertNode.hidden = true;
    fullNameField.setError(null);
    roleField.setError(null);
    usernameField?.setError(null);
    passwordField?.setError(null);

    const username = usernameField?.input.value.trim() ?? '';
    const password = passwordField?.input.value ?? '';
    const fullName = fullNameField.input.value.trim();
    const role = roleField.input.value as Role;
    let valid = true;

    if (usernameField && passwordField) {
      if (username.length === 0) {
        usernameField.setError('El usuario es obligatorio.');
        valid = false;
      } else if (username.length > 50) {
        usernameField.setError('El usuario no puede superar los 50 caracteres.');
        valid = false;
      }
      if (password.length === 0) {
        passwordField.setError('La contraseña no puede estar vacía.');
        valid = false;
      }
    }
    if (fullName.length === 0) {
      fullNameField.setError('El nombre completo es obligatorio.');
      valid = false;
    } else if (fullName.length > 150) {
      fullNameField.setError('El nombre completo no puede superar los 150 caracteres.');
      valid = false;
    }
    if (!valid) return;

    const originalLabel = submitBtn.textContent;
    submitBtn.disabled = true;
    submitBtn.textContent = 'Guardando…';
    try {
      if (current !== null) {
        await updateUser(current.id, {
          fullName,
          role,
          active: activeField ? activeField.isChecked() : current.active,
        });
      } else {
        await createUser({ username, password, fullName, role });
      }
      handle.close();
      toast(current !== null ? 'Usuario actualizado.' : `Usuario «${username}» creado.`, 'success');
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

/* ------------------------- Diálogo nueva contraseña --------------------- */

function openPasswordForm(row: UserRow, reload: () => Promise<void>): void {
  const handle = openDialog(`Restablecer contraseña — ${row.username}`);

  const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
  const passwordField = textField('Nueva contraseña', {
    type: 'password',
    autocomplete: 'new-password',
    placeholder: 'No puede estar vacía',
  });
  handle.body.append(alertNode, passwordField.wrap);

  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  const submitBtn = el('button', {
    class: 'btn btn-primary',
    type: 'submit',
    text: 'Restablecer contraseña',
  });
  handle.footer.append(cancelBtn, submitBtn);
  cancelBtn.addEventListener('click', handle.close);

  handle.form.addEventListener('submit', (event) => {
    event.preventDefault();
    void save();
  });

  async function save(): Promise<void> {
    alertNode.hidden = true;
    passwordField.setError(null);
    const newPassword = passwordField.input.value;
    if (newPassword.length === 0) {
      passwordField.setError('La contraseña no puede estar vacía.');
      return;
    }
    const originalLabel = submitBtn.textContent;
    submitBtn.disabled = true;
    submitBtn.textContent = 'Guardando…';
    try {
      await resetUserPassword(row.id, newPassword);
      handle.close();
      toast(`Contraseña de «${row.username}» restablecida.`, 'success');
      await reload();
    } catch (error) {
      alertNode.textContent = errorMessage(error);
      alertNode.hidden = false;
      submitBtn.disabled = false;
      submitBtn.textContent = originalLabel;
    }
  }
}
