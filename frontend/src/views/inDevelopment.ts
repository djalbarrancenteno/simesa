import { el } from '../ui/dom';

/**
 * Sección de módulos futuros del Módulo 1 (salón, cocina/KDS, caja).
 * NO se simula la funcionalidad: se muestra claramente "Módulo en desarrollo".
 */
export function renderInDevelopment(content: HTMLElement, title: string): void {
  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: title }));

  const box = el('div', { class: 'card state-box' });
  box.appendChild(el('span', { class: 'pill pill-warn', text: 'En desarrollo' }));
  box.appendChild(el('p', { class: 'state-title', text: 'Módulo en desarrollo' }));
  box.appendChild(
    el('p', {
      class: 'state-text',
      text:
        `«${title}» corresponde a un módulo futuro de SIMESA y todavía no está ` +
        'disponible en esta fase del proyecto. El Módulo 1 entrega autenticación, ' +
        'control de acceso, usuarios y terminales.',
    }),
  );
  content.appendChild(box);
}
