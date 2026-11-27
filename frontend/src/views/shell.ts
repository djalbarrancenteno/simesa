import type { SessionUser } from '../api/types';
import { requestLogout } from '../auth/logout';
import { ROLE_LABELS } from '../auth/session';
import { el, networkIndicator } from '../ui/dom';
import { NAV_SECTIONS } from './navSections';

export interface Shell {
  element: HTMLElement;
  content: HTMLElement;
}

/** Construye el armazón de la aplicación: cabecera, menú por rol y contenido. */
export function buildShell(user: SessionUser, activeSection: string): Shell {
  const element = el('div', { class: 'app-shell' });

  /* ------------------------------ Cabecera ----------------------------- */
  const brand = el('div', { class: 'brand' }, [
    el('img', { class: 'brand-logo', src: '/icons/icon-192.png', alt: '', width: '36', height: '36' }),
    el('span', { class: 'brand-name', text: 'SIMESA' }),
  ]);

  const userChip = el('div', { class: 'header-user' }, [
    el('span', { class: 'header-user-name', text: user.fullName }),
    el('span', { class: 'badge badge-role', text: ROLE_LABELS[user.role] }),
  ]);

  const logoutBtn = el('button', {
    class: 'btn btn-ghost btn-sm',
    type: 'button',
    text: 'Cerrar sesión',
    title: 'Cerrar sesión (valida comandas abiertas)',
  });
  logoutBtn.addEventListener('click', () => {
    logoutBtn.disabled = true;
    void requestLogout().finally(() => {
      logoutBtn.disabled = false;
    });
  });

  const headerActions = el('div', { class: 'header-actions' }, [
    networkIndicator(),
    logoutBtn,
  ]);

  const header = el('header', { class: 'app-header' }, [brand, userChip, headerActions]);

  /* -------------------------------- Menú ------------------------------ */
  const nav = el('nav', { class: 'app-nav', 'aria-label': 'Secciones principales' });
  const visibleItems = NAV_SECTIONS.filter((item) => item.roles.includes(user.role));
  for (const item of visibleItems) {
    const link = el('a', {
      class: 'nav-link',
      href: item.href,
      text: item.label,
    });
    if (item.section === activeSection) {
      link.classList.add('active');
      link.setAttribute('aria-current', 'page');
    }
    nav.appendChild(link);
  }

  /* ------------------------------ Contenido ---------------------------- */
  const content = el('main', { class: 'content', id: 'main-content', tabindex: '-1' });

  element.append(header, nav, content);
  return { element, content };
}
