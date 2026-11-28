import { el } from '../ui/dom';
import { tabStrip } from '../ui/tabs';
import { renderAreasPreparacion } from './areas-preparacion';
import { renderCategorias } from './categorias';
import { renderConfiguracion } from './configuracion';
import { renderMesas } from './mesas';
import { renderProductosCompuesto } from './productos-compuesto';
import { renderProductosSimple } from './productos-simple';
import { renderPromociones } from './promociones';
import { renderTerminales } from './terminales';
import { renderUsuarios } from './usuarios';

/** Pestañas del área de Administración. */
const ADMIN_TABS = [
  { key: 'catalogo', label: 'Catálogo y Recetas' },
  { key: 'promociones', label: 'Promociones' },
  { key: 'mesas', label: 'Mesas' },
  { key: 'usuarios', label: 'Usuarios' },
  { key: 'terminales', label: 'Terminales' },
  { key: 'empresa', label: 'Empresa e Impuestos' },
] as const;

const CATALOG_SUBTABS = [
  { key: 'productos', label: 'Productos' },
  { key: 'recetas', label: 'Recetas' },
  { key: 'categorias', label: 'Categorías' },
  { key: 'areas', label: 'Áreas' },
] as const;

const VALID_TABS = new Set<string>(ADMIN_TABS.map((tab) => tab.key));

/**
 * Área de Administración: catálogo del menú con recetas, promociones,
 * mesas y sectores, cuentas de usuario, terminales del negocio y datos de la
 * empresa con sus impuestos.
 */
export async function renderAdministracion(content: HTMLElement, params: string[]): Promise<void> {
  content.innerHTML = '';
  content.appendChild(
    el('div', { class: 'page-head' }, [
      el('h1', { class: 'page-title', text: 'Administración' }),
      el('p', { class: 'page-subtitle', text: 'Configuración del negocio: menú, personal, equipos y empresa.' }),
    ]),
  );

  const initialTab = VALID_TABS.has(params[0] ?? '') ? (params[0] as string) : 'catalogo';
  const subParam = params[1] ?? '';

  const tabHost = el('div');
  const tabs = tabStrip(
    ADMIN_TABS.map((tab) => ({ key: tab.key, label: tab.label })),
    initialTab,
    (key) => {
      const target = `#/administracion/${key}`;
      if (window.location.hash !== target) {
        window.location.hash = target;
      } else {
        showTab(key, '');
      }
    },
  );
  content.appendChild(tabs.element);
  content.appendChild(tabHost);

  function showTab(key: string, subKey: string): void {
    tabs.setActive(key);
    tabHost.innerHTML = '';
    if (key === 'promociones') {
      void renderPromociones(tabHost);
    } else if (key === 'mesas') {
      void renderMesas(tabHost);
    } else if (key === 'usuarios') {
      void renderUsuarios(tabHost);
    } else if (key === 'terminales') {
      void renderTerminales(tabHost);
    } else if (key === 'empresa') {
      void renderConfiguracion(tabHost);
    } else {
      renderCatalogo(tabHost, subKey);
    }
  }

  /** Catálogo con sub-pestañas de productos, recetas, categorías y áreas. */
  function renderCatalogo(host: HTMLElement, subKey: string): void {
    const initialSub = CATALOG_SUBTABS.some((tab) => tab.key === subKey) ? subKey : 'productos';
    const subHost = el('div');
    const subTabs = tabStrip(
      CATALOG_SUBTABS.map((tab) => ({ key: tab.key, label: tab.label })),
      initialSub,
      (key) => {
        subTabs.setActive(key);
        subHost.innerHTML = '';
        if (key === 'recetas') void renderProductosCompuesto(subHost);
        else if (key === 'categorias') void renderCategorias(subHost);
        else if (key === 'areas') void renderAreasPreparacion(subHost);
        else void renderProductosSimple(subHost);
      },
    );
    host.append(subTabs.element, subHost);
    if (initialSub === 'recetas') void renderProductosCompuesto(subHost);
    else if (initialSub === 'categorias') void renderCategorias(subHost);
    else if (initialSub === 'areas') void renderAreasPreparacion(subHost);
    else void renderProductosSimple(subHost);
  }

  showTab(initialTab, subParam);
}
