import type { Role } from '../api/types';
import { getCurrentUser } from '../auth/session';
import { renderLogin } from '../views/login';
import { renderNotAuthorized } from '../views/notAuthorized';
import { renderPanel } from '../views/panel';
import { renderTerminales } from '../views/terminales';
import { renderUsuarios } from '../views/usuarios';
import { renderCategorias } from '../views/categorias';
import { renderProductosSimple } from '../views/productos-simple';
import { renderProductosCompuesto } from '../views/productos-compuesto';
import { renderIndicadorDisponibilidad } from '../views/indicador-disponibilidad';
import { renderPromociones } from '../views/promociones';
import { renderInsumos } from '../views/insumos';
import { renderProveedores } from '../views/proveedores';
import { renderFacturasCompra } from '../views/facturas-compra';
import { renderAjustesInventario } from '../views/ajustes-inventario';
import { renderSalon } from '../views/salon';
import { renderComanda } from '../views/comanda';
import { renderKds } from '../views/kds';
import { renderCaja } from '../views/caja';
import { renderAreasPreparacion } from '../views/areas-preparacion';
import { renderReportes } from '../views/reportes';
import { renderReservas } from '../views/reservas';
import { renderConfiguracion } from '../views/configuracion';
import { buildShell } from '../views/shell';
import { updateNetworkIndicators } from '../ui/dom';

/**
 * Router por hash (#/…) de SIMESA.
 * Guardias:
 *  - sin sesión válida → #/login;
 *  - con sesión → sección correspondiente al rol (RBAC, RF-02);
 *  - sección sin permiso para el rol → vista "No autorizado".
 */
interface RouteDef {
  section: string;
  roles?: readonly Role[];
  render: (content: HTMLElement, params: string[]) => void | Promise<void>;
}

const routes: Record<string, RouteDef> = {
  panel: { section: 'panel', render: (content) => renderPanel(content) },
  usuarios: { section: 'usuarios', roles: ['admin'], render: (content) => renderUsuarios(content) },
  terminales: { section: 'terminales', roles: ['admin'], render: (content) => renderTerminales(content) },
  categorias: { section: 'categorias', roles: ['admin'], render: (content) => renderCategorias(content) },
  productos_simple: { section: 'productos_simple', roles: ['admin', 'waiter'], render: (content) => renderProductosSimple(content) },
  productos_compuesto: { section: 'productos_compuesto', roles: ['admin'], render: (content) => renderProductosCompuesto(content) },
  indicador_disponibilidad: { section: 'indicador_disponibilidad', roles: ['admin', 'waiter', 'kitchen'], render: (_content, params) => {
    const [, nombre, stockDisponibleStr, esCompuestoStr] = params;
    const nombreVal = nombre ?? '';
    const stockDisponible = parseInt(stockDisponibleStr, 10) ?? 0;
    const esCompuesto = esCompuestoStr ? esCompuestoStr === 'true' : false;
    renderIndicadorDisponibilidad(nombreVal, Number(stockDisponible), esCompuesto);
  }},
  promociones: { section: 'promociones', roles: ['admin'], render: (content) => renderPromociones(content) },
  insumos: { section: 'insumos', roles: ['admin'], render: (content) => renderInsumos(content) },
  proveedores: { section: 'proveedores', roles: ['admin'], render: (content) => renderProveedores(content) },
  facturas_compra: { section: 'facturas_compra', roles: ['admin'], render: (content) => renderFacturasCompra(content) },
  ajustes_inventario: { section: 'ajustes_inventario', roles: ['admin'], render: (content) => renderAjustesInventario(content) },
  salon: { section: 'salon', roles: ['admin', 'waiter'], render: (content) => renderSalon(content) },
  comanda: { section: 'salon', roles: ['admin', 'waiter'], render: (content, params) => renderComanda(content, params) },
  kds: {
    section: 'cocina',
    roles: ['admin', 'kitchen'],
    render: (content) => renderKds(content),
  },
  areas: {
    section: 'areas',
    roles: ['admin'],
    render: (content) => renderAreasPreparacion(content),
  },
  /** Compatibilidad: el KDS vivía en #/cocina durante los Módulos 1–3. */
  cocina: {
    section: 'cocina',
    roles: ['admin', 'kitchen'],
    render: () => {
      window.location.hash = '#/kds';
    },
  },
  caja: {
    section: 'caja',
    roles: ['admin', 'cashier'],
    render: (content, params) => renderCaja(content, params),
  },
  reportes: { section: 'reportes', roles: ['admin'], render: (content) => renderReportes(content) },
  reservas: { section: 'reservas', roles: ['admin', 'waiter', 'cashier'], render: (content) => renderReservas(content) },
  configuracion: { section: 'configuracion', roles: ['admin'], render: (content) => renderConfiguracion(content) },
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

  // Guardia de sesión: sin token/usuario → login.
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

  // Con sesión: la ruta de login redirige al panel.
  if (name === '' || name === 'login' || !routes[name]) {
    window.location.hash = '#/panel';
    return;
  }

  const route = routes[name];
  if (route.roles && !route.roles.includes(user.role)) {
    root.innerHTML = '';
    const shell = buildShell(user, '');
    root.appendChild(shell.element);
    renderNotAuthorized(shell.content);
    updateNetworkIndicators();
    return;
  }

  const shell = buildShell(user, route.section);
  root.innerHTML = '';
  root.appendChild(shell.element);
  updateNetworkIndicators();
  await route.render(shell.content, params);
  shell.content.focus({ preventScroll: true });
}
