import { errorMessage } from '../api/http';
import { performLogin } from '../auth/session';
import { el, networkIndicator, toast } from '../ui/dom';
import { homeHashForRole } from './navSections';

/**
 * Inicio de sesión: pantalla limpia con la marca del establecimiento,
 * usuario y contraseña. Los rechazos del servidor (usuario o contraseña
 * incorrectos) se muestran con un mensaje claro, sin detalles técnicos.
 */
export function renderLogin(root: HTMLElement): void {
  const page = el('div', { class: 'login-page' });
  const card = el('div', { class: 'login-card card' });

  const brand = el('div', { class: 'login-brand' }, [
    el('img', { class: 'login-logo', src: '/icons/icon-192.png', alt: '', width: '76', height: '76' }),
    el('h1', { class: 'login-title', text: 'SIMESA' }),
    el('p', { class: 'login-subtitle', text: 'Gestión gastronómica integral' }),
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
      placeholder: 'Su usuario',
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
      placeholder: 'Su contraseña',
    }),
  ]);

  const submitBtn = el('button', {
    class: 'btn btn-primary btn-block btn-lg',
    type: 'submit',
    text: 'Ingresar',
  });

  const form = el('form', { class: 'login-form', novalidate: '' }, [
    usernameField,
    passwordField,
    errorAlert,
    submitBtn,
  ]);

  card.append(brand, statusRow, form);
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
      .then((user) => {
        toast(`Bienvenido, ${user.fullName}.`, 'success');
        window.location.hash = homeHashForRole(user.role);
      })
      .catch((error: unknown) => {
        // Credenciales inválidas u otro problema: mensaje del servidor tal cual.
        showError(errorMessage(error));
        submitBtn.disabled = false;
        submitBtn.textContent = 'Ingresar';
        passwordField.querySelector<HTMLInputElement>('input')?.select();
      });
  });
}
