import { el } from '../ui/dom';
import { tabStrip } from '../ui/tabs';
import { renderAjustesInventario } from './ajustes-inventario';
import { renderFacturasCompra } from './facturas-compra';
import { renderInsumos } from './insumos';
import { renderProveedores } from './proveedores';

/**
 * Área de Inventario y Compras: existencias e insumos (con ajustes y mermas),
 * facturas de compra a proveedores y el directorio de proveedores.
 */
export async function renderInventario(content: HTMLElement, params: string[]): Promise<void> {
  content.innerHTML = '';
  content.appendChild(
    el('div', { class: 'page-head' }, [
      el('h1', { class: 'page-title', text: 'Inventario y Compras' }),
      el('p', { class: 'page-subtitle', text: 'Existencias, compras a proveedores y control de mermas.' }),
    ]),
  );

  const initialTab = ['insumos', 'ajustes', 'compras', 'proveedores'].includes(params[0] ?? '')
    ? (params[0] as string)
    : 'insumos';

  const tabHost = el('div');
  const tabs = tabStrip(
    [
      { key: 'insumos', label: 'Stock e Insumos' },
      { key: 'compras', label: 'Compras' },
      { key: 'proveedores', label: 'Proveedores' },
    ],
    initialTab === 'ajustes' ? 'insumos' : initialTab,
    (key) => {
      const target = key === 'insumos' ? '#/inventario/insumos' : `#/inventario/${key}`;
      if (window.location.hash !== target) {
        window.location.hash = target;
      } else {
        showTab(key);
      }
    },
  );
  content.appendChild(tabs.element);
  content.appendChild(tabHost);

  function showTab(key: string): void {
    tabs.setActive(key);
    tabHost.innerHTML = '';
    if (key === 'compras') {
      void renderFacturasCompra(tabHost);
    } else if (key === 'proveedores') {
      void renderProveedores(tabHost);
    } else {
      void renderInsumos(tabHost);
      const ajustesHost = el('div');
      tabHost.appendChild(ajustesHost);
      void renderAjustesInventario(ajustesHost);
    }
  }

  showTab(initialTab);
}
