import { el } from './dom';

/**
 * Diálogos modales nativos (`<dialog>`) usados por todas las vistas:
 * confirmaciones (RF-05, bajas de terminales) y formularios (crear/editar).
 */

export interface DialogHandle {
  dialog: HTMLDialogElement;
  form: HTMLFormElement;
  body: HTMLElement;
  footer: HTMLElement;
  close(): void;
}

/** Abre un diálogo modal con cabecera, formulario, cuerpo y pie. */
export function openDialog(title: string): DialogHandle {
  const dialog = document.createElement('dialog');
  dialog.className = 'dialog';

  const header = el('div', { class: 'dialog-header' }, [
    el('h2', { class: 'dialog-title', text: title }),
  ]);
  const closeButton = el('button', {
    class: 'dialog-close',
    type: 'button',
    'aria-label': 'Cerrar',
    text: '×',
  });
  header.appendChild(closeButton);

  const body = el('div', { class: 'dialog-body' });
  const footer = el('div', { class: 'dialog-footer' });
  const form = el('form', { class: 'dialog-form', novalidate: '' }, [body, footer]);

  dialog.append(header, form);
  document.body.appendChild(dialog);

  const close = (): void => {
    if (dialog.open) dialog.close();
  };
  closeButton.addEventListener('click', close);
  // Clic fuera del contenido (backdrop): cancelar.
  dialog.addEventListener('click', (event) => {
    if (event.target === dialog) close();
  });
  dialog.addEventListener('close', () => dialog.remove());

  dialog.showModal();
  // El foco inicial va al primer campo del formulario (no al botón ×).
  const firstField = form.querySelector<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>(
    'input, select, textarea',
  );
  if (firstField) firstField.focus();

  return { dialog, form, body, footer, close };
}

export interface ConfirmOptions {
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
}

/** Diálogo de confirmación explícito; resuelve true solo si se confirma. */
export function confirmDialog(options: ConfirmOptions): Promise<boolean> {
  return new Promise<boolean>((resolve) => {
    const handle = openDialog(options.title);
    handle.body.appendChild(el('p', { class: 'dialog-text', text: options.message }));

    const cancelBtn = el('button', {
      class: 'btn btn-ghost',
      type: 'button',
      text: options.cancelLabel ?? 'Cancelar',
    });
    const confirmBtn = el('button', {
      class: options.danger ? 'btn btn-danger' : 'btn btn-primary',
      type: 'button',
      text: options.confirmLabel ?? 'Confirmar',
    });
    handle.footer.append(cancelBtn, confirmBtn);

    let settled = false;
    const settle = (value: boolean): void => {
      if (settled) return;
      settled = true;
      resolve(value);
    };
    cancelBtn.addEventListener('click', () => {
      settle(false);
      handle.close();
    });
    confirmBtn.addEventListener('click', () => {
      settle(true);
      handle.close();
    });
    // Escape o cierre del backdrop.
    handle.dialog.addEventListener('close', () => settle(false));
  });
}

export interface AlertOptions {
  title: string;
  message: string;
  confirmLabel?: string;
  /** Estilo del aviso (`danger` para bloqueos operativos). */
  danger?: boolean;
}

/** Diálogo informativo de un solo botón (p. ej. bloqueos al cerrar sesión). */
export function alertDialog(options: AlertOptions): Promise<void> {
  return new Promise<void>((resolve) => {
    const handle = openDialog(options.title);
    handle.body.appendChild(el('p', { class: 'dialog-text', text: options.message }));
    const acceptBtn = el('button', {
      class: options.danger ? 'btn btn-danger' : 'btn btn-primary',
      type: 'button',
      text: options.confirmLabel ?? 'Entendido',
    });
    handle.footer.appendChild(acceptBtn);

    let settled = false;
    const settle = (): void => {
      if (settled) return;
      settled = true;
      resolve();
    };
    acceptBtn.addEventListener('click', () => {
      settle();
      handle.close();
    });
    handle.dialog.addEventListener('close', settle);
  });
}
