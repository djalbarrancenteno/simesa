import { getLogoBlob, getSystemConfig } from '../api/systemConfig';
import type { SessionUser } from '../api/types';
import { ROLE_LABELS } from '../auth/session';
import { requestLogout } from '../auth/logout';
import { getSystemConfigCache } from '../db';
import { openDialog } from '../ui/dialog';
import { el, networkIndicator, toast } from '../ui/dom';
import {
  getTerminalCode,
  getTerminalState,
  onTerminalStateChange,
  setTerminalCode,
  startHeartbeat,
  type TerminalDeviceState,
} from '../terminals/heartbeat';
import { areasForRole, type NavArea } from './navSections';

export interface Shell {
  element: HTMLElement;
  content: HTMLElement;
}

const SIDEBAR_COLLAPSED_KEY = 'simesa.sidebarCollapsed';

/** Baja del observador del chip de terminal del armazón anterior (si lo hay). */
let unsubscribeTerminalChip: (() => void) | null = null;

/* ------------------------------ Identidad ------------------------------- */

/** URL del logotipo cacheada entre montajes del armazón (evita fugas de memoria). */
let cachedLogoUrl: string | null | undefined;
let cachedCompanyName: string | undefined;

/** Carga el logotipo del establecimiento; null si no está configurado. */
async function loadCompanyLogo(): Promise<string | null> {
  if (cachedLogoUrl !== undefined) return cachedLogoUrl;
  try {
    const logo = await getLogoBlob();
    cachedLogoUrl = URL.createObjectURL(logo.blob);
    return cachedLogoUrl;
  } catch {
    cachedLogoUrl = null;
    return null;
  }
}

/** Nombre del establecimiento: servidor → caché local → respaldo tipográfico. */
async function loadCompanyName(): Promise<string> {
  if (cachedCompanyName !== undefined) return cachedCompanyName;
  try {
    cachedCompanyName = (await getSystemConfig()).companyName;
    return cachedCompanyName;
  } catch {
    const cached = await getSystemConfigCache().catch(() => undefined);
    if (cached) {
      cachedCompanyName = cached.companyName;
      return cachedCompanyName;
    }
    cachedCompanyName = 'SIMESA';
    return cachedCompanyName;
  }
}

/** Crea una marca compacta (logo + nombre) reutilizable en ambos cromos. */
function buildBrandTargets(): {
  logo: HTMLImageElement;
  name: HTMLElement;
} {
  const logo = el('img', {
    class: 'brand-logo',
    src: '/icons/icon-192.png',
    alt: '',
    width: '40',
    height: '40',
  });
  const name = el('span', { class: 'brand-name', text: 'SIMESA' });
  return { logo, name };
}

/**
 * Armazón comercial de la aplicación: panel lateral oscuro y colapsable con
 * logotipo del establecimiento, navegación por áreas con color de identidad,
 * perfil del usuario y cierre de sesión. En móvil (360–767 px) la navegación
 * pasa a una barra inferior táctil con una barra superior compacta. El rol de
 * cocina trabaja a pantalla completa con una barra superior mínima.
 */
export function buildShell(user: SessionUser, activeArea: string): Shell {
  const areas = areasForRole(user.role);
  const isKitchen = user.role === 'kitchen';

  const element = el('div', { class: 'app-shell' });
  if (isKitchen) element.classList.add('shell-kitchen');
  if (readCollapsed()) element.classList.add('sidebar-collapsed');
  const active = areas.find((area) => area.key === activeArea);
  if (active) {
    element.style.setProperty('--area-color', active.color);
    element.style.setProperty('--area-surface', active.surface);
  }

  /* --------------------------- Marca del negocio ------------------------ */
  const brandImgs: HTMLImageElement[] = [];
  const brandNames: HTMLElement[] = [];
  const registerBrand = (): { logo: HTMLImageElement; name: HTMLElement } => {
    const brand = buildBrandTargets();
    brandImgs.push(brand.logo);
    brandNames.push(brand.name);
    return brand;
  };

  const desktopBrand = registerBrand();
  void loadCompanyLogo().then((url) => {
    if (url) for (const img of brandImgs) img.src = url;
  });
  void loadCompanyName().then((nameValue) => {
    const clean = nameValue.trim();
    if (clean.length > 0) for (const node of brandNames) node.textContent = clean;
  });

  /* ------------------------------ Navegación ---------------------------- */
  function buildAreaLink(area: NavArea): HTMLElement {
    const link = el('a', { class: 'side-link', href: area.href, title: area.label });
    link.style.setProperty('--area-color', area.color);
    link.appendChild(el('span', { class: 'side-dot', 'aria-hidden': 'true' }));
    link.appendChild(el('span', { class: 'side-label', text: area.label }));
    if (area.key === activeArea) {
      link.classList.add('active');
      link.setAttribute('aria-current', 'page');
    }
    return link;
  }

  /* --------------------------- Botones y chips -------------------------- */
  const terminalChips: HTMLElement[] = [];
  const makeTerminalChip = (): HTMLElement => {
    const chip = el('button', {
      class: 'terminal-chip',
      type: 'button',
      title: 'Configurar el terminal de este dispositivo',
    });
    chip.addEventListener('click', () => openTerminalDialog());
    // Pinta el estado vigente ya mismo (la suscripción notifica solo cambios).
    renderTerminalChip(chip, getTerminalState());
    terminalChips.push(chip);
    return chip;
  };
  if (unsubscribeTerminalChip !== null) unsubscribeTerminalChip();
  unsubscribeTerminalChip = onTerminalStateChange((state) => {
    for (const chip of terminalChips) renderTerminalChip(chip, state);
  });

  const makeLogoutButton = (): HTMLButtonElement => {
    const btn = el('button', {
      class: 'btn btn-ghost btn-sm btn-logout',
      type: 'button',
      text: 'Cerrar sesión',
      title: 'Cerrar sesión',
    });
    btn.addEventListener('click', () => {
      btn.disabled = true;
      void requestLogout().finally(() => {
        btn.disabled = false;
      });
    });
    return btn;
  };

  /* ------------------------------ Contenido ----------------------------- */
  const content = el('main', { class: 'content', id: 'main-content', tabindex: '-1' });

  if (isKitchen) {
    /* Barra superior mínima para el monitor de cocina (pantalla completa). */
    const topbar = el('header', { class: 'kitchen-topbar' }, [
      el('div', { class: 'brand brand-compact' }, [desktopBrand.logo, desktopBrand.name]),
      el('div', { class: 'topbar-actions' }, [
        networkIndicator(),
        makeTerminalChip(),
        makeLogoutButton(),
      ]),
    ]);
    element.append(topbar, content);
    return { element, content };
  }

  /* ------------------------------ Panel lateral ------------------------- */
  const collapseBtn = el('button', {
    class: 'sidebar-toggle',
    type: 'button',
    'aria-label': 'Expandir o contraer el panel lateral',
    text: '‹',
  });
  collapseBtn.addEventListener('click', () => {
    const collapsed = !element.classList.contains('sidebar-collapsed');
    element.classList.toggle('sidebar-collapsed', collapsed);
    collapseBtn.textContent = collapsed ? '›' : '‹';
    try {
      window.localStorage.setItem(SIDEBAR_COLLAPSED_KEY, collapsed ? '1' : '0');
    } catch {
      /* Sin almacenamiento: el estado vive solo en esta vista. */
    }
  });
  collapseBtn.textContent = readCollapsed() ? '›' : '‹';

  const sidebarNav = el('nav', { class: 'sidebar-nav', 'aria-label': 'Áreas de trabajo' });
  for (const area of areas) sidebarNav.appendChild(buildAreaLink(area));

  const initials = user.fullName
    .split(/\s+/)
    .filter((part) => part.length > 0)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('');

  const userChip = el('div', { class: 'user-chip' }, [
    el('span', { class: 'user-avatar', 'aria-hidden': 'true', text: initials || '·' }),
    el('div', { class: 'user-text' }, [
      el('span', { class: 'user-name', text: user.fullName }),
      el('span', { class: 'user-role', text: ROLE_LABELS[user.role] }),
    ]),
  ]);

  const sidebar = el('aside', { class: 'sidebar' });
  sidebar.append(
    el('div', { class: 'sidebar-brand' }, [
      desktopBrand.logo,
      el('div', { class: 'brand-text' }, [desktopBrand.name, el('span', { class: 'brand-sub', text: 'Gestión gastronómica' })]),
      collapseBtn,
    ]),
    sidebarNav,
    el('div', { class: 'sidebar-foot' }, [
      userChip,
      el('div', { class: 'foot-row' }, [networkIndicator(), makeLogoutButton()]),
      makeTerminalChip(),
    ]),
  );

  /* --------------------- Barra superior compacta (móvil) ---------------- */
  const mobileBrand = registerBrand();
  const mobileTopbar = el('header', { class: 'mobile-topbar' }, [
    el('div', { class: 'brand' }, [mobileBrand.logo, mobileBrand.name]),
    el('div', { class: 'topbar-actions' }, [
      networkIndicator(),
      makeTerminalChip(),
      makeLogoutButton(),
    ]),
  ]);

  /* ------------------------- Barra inferior (móvil) --------------------- */
  const bottomNav = el('nav', { class: 'bottom-nav', 'aria-label': 'Áreas de trabajo' });
  if (areas.length > 1) {
    for (const area of areas) {
      const link = el('a', { class: 'bottom-link', href: area.href });
      link.style.setProperty('--area-color', area.color);
      link.appendChild(el('span', { class: 'bottom-dot', 'aria-hidden': 'true' }));
      link.appendChild(el('span', { class: 'bottom-label', text: area.label }));
      if (area.key === activeArea) {
        link.classList.add('active');
        link.setAttribute('aria-current', 'page');
      }
      bottomNav.appendChild(link);
    }
  }

  const appMain = el('div', { class: 'app-main' }, [mobileTopbar, content, bottomNav]);
  element.append(sidebar, appMain);

  return { element, content };
}

/** Pinta un chip de terminal según el estado del latido del dispositivo. */
function renderTerminalChip(chip: HTMLElement, state: TerminalDeviceState): void {
  chip.classList.toggle('is-connected', state.status === 'CONNECTED');
  chip.classList.toggle('is-disconnected', state.status === 'DISCONNECTED');
  if (state.code === null) {
    chip.textContent = 'Configurar terminal';
    chip.title = 'Configurar el terminal de este dispositivo';
    return;
  }
  const label =
    state.status === 'CONNECTED' ? 'Conectado' : state.status === 'PENDING' ? 'Verificando…' : 'Desconectado';
  chip.textContent = `${state.name ?? state.code} · ${label}`;
  chip.title = `Terminal ${state.code} — ${label}`;
}

/** Diálogo de configuración del código de terminal del dispositivo. */
function openTerminalDialog(): void {
  const handle = openDialog('Terminal de este dispositivo');
  handle.body.appendChild(
    el('p', {
      class: 'dialog-text',
      text:
        'Escriba el código del terminal registrado por el administrador para este ' +
        'dispositivo. Mientras su sesión esté abierta, el equipo anuncia su presencia ' +
        'al sistema automáticamente.',
    }),
  );
  const codeField = el('input', {
    class: 'input',
    type: 'text',
    id: 'terminal-code-input',
    placeholder: 'Ej. TABLET-SALON-01',
    maxlength: '50',
    autocomplete: 'off',
    spellcheck: 'false',
  });
  codeField.value = getTerminalCode() ?? '';
  handle.body.appendChild(el('div', { class: 'field' }, [
    el('label', { for: 'terminal-code-input', text: 'Código del terminal' }),
    codeField,
  ]));

  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar y conectar' });
  const clearBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Quitar vínculo' });
  const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
  handle.footer.append(saveBtn, clearBtn, cancelBtn);
  cancelBtn.addEventListener('click', () => handle.close());

  saveBtn.addEventListener('click', () => {
    const code = codeField.value.trim();
    if (code.length === 0) {
      toast('Escriba el código del terminal.', 'error');
      return;
    }
    saveBtn.disabled = true;
    void setTerminalCode(code)
      .then(() => {
        startHeartbeat();
        handle.close();
      })
      .catch(() => {
        saveBtn.disabled = false;
      });
  });

  clearBtn.addEventListener('click', () => {
    void setTerminalCode(null).then(() => {
      toast('Terminal desvinculado de este dispositivo.', 'info');
      handle.close();
    });
  });
}

function readCollapsed(): boolean {
  try {
    return window.localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === '1';
  } catch {
    return false;
  }
}
