import { errorMessage } from '../api/http';
import { getCurrentUser, fetchSession, ROLE_LABELS } from '../auth/session';
import { NAV_SECTIONS } from './navSections';
import { el, renderError, toast } from '../ui/dom';

/**
 * Panel principal (identidad + estado de sesión + accesos por rol).
 * RF-05: muestra las comandas abiertas del usuario en sesión.
 */
export async function renderPanel(content: HTMLElement): Promise<void> {
  const user = getCurrentUser();
  if (!user) return;

  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Panel' }));

  /* --------------------------- Identidad ------------------------------ */
  const identity = el('div', { class: 'card identity-card' });
  identity.appendChild(el('p', { class: 'identity-hola', text: `Hola, ${user.fullName}` }));
  const identityRows = el('dl', { class: 'identity-grid' });
  appendIdentityRow(identityRows, 'Usuario', user.username);
  appendIdentityRow(identityRows, 'Rol', ROLE_LABELS[user.role]);
  appendIdentityRow(identityRows, 'Identificador', String(user.id));
  identity.appendChild(identityRows);
  content.appendChild(identity);

  /* ---------------------- Comandas abiertas (RF-05) ------------------- */
  const ordersCard = el('div', { class: 'card' });
  ordersCard.appendChild(el('h2', { class: 'card-title', text: 'Estado de la sesión' }));
  const ordersRegion = el('div', { class: 'orders-region' });
  ordersCard.appendChild(ordersRegion);
  content.appendChild(ordersCard);

  await loadOpenOrders(ordersRegion);

  /* --------------------------- Módulos -------------------------------- */
  content.appendChild(el('h2', { class: 'section-title', text: 'Secciones' }));
  const grid = el('div', { class: 'module-grid' });
  for (const section of NAV_SECTIONS.filter((s) => s.roles.includes(user.role))) {
    const card = el('a', { class: 'module-card card', href: section.href });
    card.appendChild(el('span', { class: 'module-name', text: section.label }));
    card.appendChild(
      el('span', {
        class: section.status === 'available' ? 'pill pill-ok' : 'pill pill-warn',
        text: section.status === 'available' ? 'Disponible' : 'En desarrollo',
      }),
    );
    card.appendChild(el('span', { class: 'module-desc muted', text: section.description }));
    grid.appendChild(card);
  }
  content.appendChild(grid);
}

function appendIdentityRow(list: HTMLDListElement, term: string, value: string): void {
  list.appendChild(el('dt', { text: term }));
  list.appendChild(el('dd', { text: value }));
}

async function loadOpenOrders(region: HTMLElement): Promise<void> {
  region.innerHTML = '';
  const loading = el('p', { class: 'state-text muted', text: 'Validando comandas abiertas…' });
  region.appendChild(loading);

  try {
    const session = await fetchSession();
    region.innerHTML = '';
    const count = session.openOrders;
    region.appendChild(
      el('p', { class: 'orders-count' }, [
        el('strong', { text: String(count) }),
        el('span', {
          text: count === 1 ? ' comanda abierta a su nombre' : ' comandas abiertas a su nombre',
        }),
      ]),
    );
    region.appendChild(
      el('p', {
        class: 'muted',
        text:
          count > 0
            ? 'Al cerrar sesión se le pedirá confirmación explícita (RF-05).'
            : 'No tiene comandas pendientes al cerrar sesión.',
      }),
    );
  } catch (error) {
    // Estados de error reintentables (incluye modo offline con backend caído).
    renderError(region, errorMessage(error), () => loadOpenOrders(region));
    toast('No se pudo validar el estado de la sesión.', 'error');
  }
}
