import type { Role } from '../api/types';
import { getCurrentUser } from '../auth/session';
import { renderLogin } from '../views/login';
import { renderNotAuthorized } from '../views/notAuthorized';
import { renderSalon } from '../views/salon';
import { renderComanda } from '../views/comanda';
import { renderKds } from '../views/kds';
import { renderCaja } from '../views/caja';
import { renderReportesCaja } from '../views/reportes';
import { renderInventario } from '../views/inventario';
import { renderAdministracion } from '../views/administracion';
import { buildShell } from '../views/shell';
import { homeHashForRole } from '../views/navSections';
import { updateNetworkIndicators } from '../ui/dom';

/**
 * Enrutador por hash (#/…) de la aplicación.
 * Guardias de acceso por rol (RBAC): sin sesión → inicio de sesión; con sesión,
 * cada rol entra directo a su pantalla operativa y solo ve las rutas permitidas.
 */
interface RouteDef {
  /** Área de navegación a la que pertenece la ruta (color del armazón). */
  section: string;
  roles?: readonly Role[];
  render: (content: HTMLElement, params: string[]) => void | Promise<void>;
}

const routes: Record<string, RouteDef> = {
  salon: {
    section: 'salon',
    roles: ['admin', 'waiter', 'cashier'],
    render: (content, params) => renderSalon(content, params),
  },
  comanda: {
    section: 'salon',
    roles: ['admin', 'waiter'],
    render: (content, params) => renderComanda(content, params),
  },
  kds: {
    section: 'kds',
    roles: ['admin', 'kitchen'],
    render: (content) => renderKds(content),
  },
  caja: {
    section: 'caja',
    roles: ['admin', 'cashier'],
    render: (content, params) => renderCaja(content, params),
  },
  reportes: {
    section: 'caja',
    roles: ['admin'],
    render: (content) => renderReportesCaja(content),
  },
  inventario: {
    section: 'inventario',
    roles: ['admin'],
    render: (content, params) => renderInventario(content, params),
  },
  administracion: {
    section: 'administracion',
    roles: ['admin'],
    render: (content, params) => renderAdministracion(content, params),
  },
};

/**
 * Alias de compatibilidad: rutas del esquema anterior que conservan su hash
 * pero reenvían a la pestaña correspondiente del área comercial nueva.
 */
const LEGACY_ALIASES: Record<string, string> = {
  cocina: '#/kds',
  reservas: '#/salon/reservas',
  usuarios: '#/administracion/usuarios',
  terminales: '#/administracion/terminales',
  configuracion: '#/administracion/empresa',
  categorias: '#/administracion/catalogo',
  productos_simple: '#/administracion/catalogo/productos',
  productos_compuesto: '#/administracion/catalogo/recetas',
  areas: '#/administracion/catalogo/areas',
  promociones: '#/administracion/promociones',
  mesas: '#/administracion/mesas',
  insumos: '#/inventario/insumos',
  ajustes_inventario: '#/inventario/ajustes',
  facturas_compra: '#/inventario/compras',
  proveedores: '#/inventario/proveedores',
};

interface ParsedRoute {
  name: string;
  params: string[];
}

function parseHash(): ParsedRoute {
  const raw = window.location.hash.replace(/^#\/?/, '');
  const parts = raw
    .split('/')
    .map((part) => part.trim())
    .filter((part) => part.length > 0)
    .map((part) => decodeURIComponent(part));
  return { name: parts[0] ?? '', params: parts.slice(1) };
}

export function startRouter(root: HTMLElement): void {
  window.addEventListener('hashchange', () => {
    void dispatch(root);
  });
  void dispatch(root);
}

async function dispatch(root: HTMLElement): Promise<void> {
  const user = getCurrentUser();
  const { name, params } = parseHash();

  // Guardia de sesión: sin token/usuario → inicio de sesión.
  if (!user) {
    if (name !== '' && name !== 'login') {
      window.location.hash = '#/login';
      return;
    }
    root.innerHTML = '';
    renderLogin(root);
    updateNetworkIndicators();
    return;
  }

  const home = homeHashForRole(user.role);

  // Con sesión, la raíz y el login llevan a la pantalla del rol.
  if (name === '' || name === 'login' || name === 'panel') {
    if (window.location.hash !== home) {
      window.location.hash = home;
      return;
    }
    void renderRoute(root, routes.salon, []);
    return;
  }

  // Compatibilidad de hashes antiguos.
  const alias = LEGACY_ALIASES[name];
  if (alias !== undefined) {
    const target = alias === '' ? home : alias;
    if (window.location.hash !== target) {
      window.location.hash = target;
      return;
    }
  }

  const route = routes[name];
  if (!route) {
    window.location.hash = home;
    return;
  }

  if (route.roles && !route.roles.includes(user.role)) {
    root.innerHTML = '';
    const shell = buildShell(user, route.section);
    root.appendChild(shell.element);
    renderNotAuthorized(shell.content);
    updateNetworkIndicators();
    return;
  }

  await renderRoute(root, route, params);
}

async function renderRoute(root: HTMLElement, route: RouteDef, params: string[]): Promise<void> {
  const user = getCurrentUser();
  if (!user) return;
  const shell = buildShell(user, route.section);
  root.innerHTML = '';
  root.appendChild(shell.element);
  updateNetworkIndicators();
  await route.render(shell.content, params);
  shell.content.focus({ preventScroll: true });
}
