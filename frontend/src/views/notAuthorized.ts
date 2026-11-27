import { el } from '../ui/dom';

/** Acceso denegado por rol (RBAC, RF-02). */
export function renderNotAuthorized(content: HTMLElement): void {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'No autorizado' }));

  const box = el('div', { class: 'card state-box state-error', role: 'alert' });
  box.appendChild(el('p', { class: 'state-title', text: 'Su rol no tiene permiso para esta sección' }));
  box.appendChild(
    el('p', {
      class: 'state-text',
      text:
        'Esta sección está reservada al rol Administrador (RF-02). ' +
        'Si considera que debe tener acceso, solicite los permisos al administrador del sistema.',
    }),
  );
  const back = el('a', { class: 'btn btn-primary', href: '#/panel', text: 'Volver al panel' });
  box.appendChild(back);
  content.appendChild(box);
}
