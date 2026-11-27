import { errorMessage } from '../api/http';
import { performLogin } from '../auth/session';
import { el, networkIndicator, toast } from '../ui/dom';

/**
 * Pantalla de inicio de sesión (RF-01 / CH-M01-04).
 * Simple, táctil y legible en tablet: un solo formulario con usuario y
 * contraseña, mensajes de error en español y manejo explícito del 401.
 */
export function renderLogin(root: HTMLElement): void {
  const page = el('div', { class: 'login-page' });
  const card = el('div', { class: 'login-card card' });

  const brand = el('div', { class: 'login-brand' }, [
    el('img', { class: 'login-logo', src: '/icons/icon-192.png', alt: 'Icono de SIMESA', width: '72', height: '72' }),
    el('h1', { class: 'login-title', text: 'SIMESA' }),
    el('p', { class: 'login-subtitle', text: 'Sistema Integral de Mesas, Salón y Almacén' }),
  ]);

  const statusRow = el('div', { class: 'login-status' }, [networkIndicator()]);

  const errorAlert = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });

  const usernameField = el('div', { class: 'field' }, [
    el('label', { for: 'login-username', text: 'Usuario' }),
    el('input', {
      id: 'login-username',
      class: 'input',
      name: 'username',
      type: 'text',
      autocomplete: 'username',
      autocapitalize: 'none',
      spellcheck: 'false',
      maxlength: '50',
      required: '',
    }),
  ]);
  const passwordField = el('div', { class: 'field' }, [
    el('label', { for: 'login-password', text: 'Contraseña' }),
    el('input', {
      id: 'login-password',
      class: 'input',
      name: 'password',
      type: 'password',
      autocomplete: 'current-password',
      required: '',
    }),
  ]);

  const submitBtn = el('button', {
    class: 'btn btn-primary btn-block',
    type: 'submit',
    text: 'Ingresar',
  });

  const form = el('form', { class: 'login-form', novalidate: '' }, [
    usernameField,
    passwordField,
    errorAlert,
    submitBtn,
  ]);

  const footer = el('p', {
    class: 'login-footer muted',
    text: 'Módulo 1 — Autenticación y seguridad (JWT, expiración 12 h)',
  });

  card.append(brand, statusRow, form, footer);
  page.appendChild(card);
  root.appendChild(page);

  const showError = (message: string): void => {
    errorAlert.textContent = message;
    errorAlert.hidden = false;
  };
  const clearError = (): void => {
    errorAlert.textContent = '';
    errorAlert.hidden = true;
  };

  const usernameInput = usernameField.querySelector<HTMLInputElement>('input');
  usernameInput?.focus();

  form.addEventListener('submit', (event) => {
    event.preventDefault();
    clearError();

    const username = usernameInput?.value.trim() ?? '';
    const password = passwordField.querySelector<HTMLInputElement>('input')?.value ?? '';

    if (username.length === 0 || password.length === 0) {
      showError('Ingrese su usuario y su contraseña.');
      return;
    }

    submitBtn.disabled = true;
    submitBtn.textContent = 'Ingresando…';

    void performLogin(username, password)
      .then(() => {
        toast('Bienvenido a SIMESA.', 'success');
        window.location.hash = '#/panel';
      })
      .catch((error: unknown) => {
        // 401: credenciales inválidas; el backend devuelve el mensaje en español.
        showError(errorMessage(error));
        submitBtn.disabled = false;
        submitBtn.textContent = 'Ingresar';
        passwordField.querySelector<HTMLInputElement>('input')?.select();
      });
  });
}
