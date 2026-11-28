import { el } from '../ui/dom';
import { homeHashForRole } from './navSections';
import { getCurrentUser } from '../auth/session';

/** Acceso denegado por rol. */
export function renderNotAuthorized(content: HTMLElement): void {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Sección no disponible para su rol' }));

  const box = el('div', { class: 'card state-box state-error', role: 'alert' });
  box.appendChild(el('p', { class: 'state-title', text: 'Su rol no tiene permiso para esta sección' }));
  box.appendChild(
    el('p', {
      class: 'state-text',
      text:
        'Esta área está reservada a otro perfil del negocio. ' +
        'Si considera que debe tener acceso, solicítelo al administrador del sistema.',
    }),
  );
  const user = getCurrentUser();
  const back = el('a', {
    class: 'btn btn-primary',
    href: user ? homeHashForRole(user.role) : '#/login',
    text: 'Volver a mi pantalla de trabajo',
  });
  box.appendChild(back);
  content.appendChild(box);
}
