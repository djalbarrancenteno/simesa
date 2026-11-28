import { el } from './dom';

/**
 * Tira de pestañas estilo POS: botones grandes y táctiles que conmutan el
 * contenido de un área (Salón, Caja, Inventario, Administración…).
 */

export interface TabDef {
  /** Clave interna (estable para deep-links y estado activo). */
  key: string;
  /** Texto visible. */
  label: string;
}

export interface TabStripHandle {
  element: HTMLElement;
  /** Marca una pestaña como activa por clave (no-op si no existe). */
  setActive(key: string): void;
  /** Clave activa actual. */
  activeKey(): string;
}

/** Crea la tira de pestañas; dispara `onSelect` con la clave elegida. */
export function tabStrip(
  tabs: readonly TabDef[],
  initialKey: string,
  onSelect: (key: string) => void,
): TabStripHandle {
  const buttons = new Map<string, HTMLButtonElement>();
  let active = initialKey;

  const nav = el('div', { class: 'tabs', role: 'tablist', 'aria-label': 'Pestañas del área' });
  for (const tab of tabs) {
    const btn = el('button', { class: 'tab-button', type: 'button', role: 'tab', text: tab.label });
    btn.addEventListener('click', () => {
      if (active === tab.key) return;
      active = tab.key;
      applyActive();
      onSelect(tab.key);
    });
    buttons.set(tab.key, btn);
    nav.appendChild(btn);
  }

  function applyActive(): void {
    for (const [key, btn] of buttons) {
      const isActive = key === active;
      btn.classList.toggle('active', isActive);
      btn.setAttribute('aria-selected', isActive ? 'true' : 'false');
    }
  }

  applyActive();

  return {
    element: nav,
    setActive(key: string): void {
      if (!buttons.has(key)) return;
      active = key;
      applyActive();
    },
    activeKey(): string {
      return active;
    },
  };
}
