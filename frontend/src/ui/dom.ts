import { errorMessage, isOffline } from '../api/http';
import { listKdsPendingActions, listPendingSyncOrders } from '../db';

export { errorMessage, isOffline };

export type Child = Node | string | null | undefined;

/** Crea un elemento DOM con atributos y hijos. `text` asigna el contenido. */
export function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  attrs: Record<string, string> = {},
  children: Child[] = [],
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  for (const [name, value] of Object.entries(attrs)) {
    if (name === 'text') node.textContent = value;
    else node.setAttribute(name, value);
  }
  for (const child of children) {
    if (child !== null && child !== undefined) node.append(child);
  }
  return node;
}

/** Vacía un contenedor. */
export function clear(node: HTMLElement): void {
  node.innerHTML = '';
}

/* ------------------------- Estados de vista ----------------------------- */

export function renderLoading(container: HTMLElement, message = 'Cargando…'): void {
  clear(container);
  const box = el('div', { class: 'state-box state-loading', role: 'status', 'aria-live': 'polite' });
  box.appendChild(el('span', { class: 'spinner', 'aria-hidden': 'true' }));
  box.appendChild(el('p', { class: 'state-text', text: message }));
  container.appendChild(box);
}

export function renderError(
  container: HTMLElement,
  message: string,
  onRetry?: () => void | Promise<void>,
): void {
  clear(container);
  const box = el('div', { class: 'state-box state-error', role: 'alert' });
  box.appendChild(el('p', { class: 'state-title', text: 'No se pudieron cargar los datos' }));
  box.appendChild(el('p', { class: 'state-text', text: message }));
  if (onRetry) {
    const retry = el('button', { class: 'btn btn-primary', type: 'button', text: 'Reintentar' });
    retry.addEventListener('click', () => {
      void onRetry();
    });
    box.appendChild(retry);
  }
  container.appendChild(box);
}

export function renderEmpty(container: HTMLElement, message: string): void {
  clear(container);
  const box = el('div', { class: 'state-box state-empty' });
  box.appendChild(el('p', { class: 'state-title', text: 'Sin datos' }));
  box.appendChild(el('p', { class: 'state-text', text: message }));
  container.appendChild(box);
}

/** Cinta informativa (por ejemplo: datos servidos desde la caché offline). */
export function noticeBanner(kind: 'warn' | 'info', message: string): HTMLElement {
  return el('div', {
    class: kind === 'warn' ? 'alert alert-warn' : 'alert alert-info',
    role: 'status',
    text: message,
  });
}

/* --------------------------- Indicador de red --------------------------- */

/**
 * Actualiza todos los indicadores Online/Offline presentes en la página.
 * Añade el conteo de operaciones pendientes de sincronizar (comandas y
 * despachos guardados localmente) cuando el dispositivo está sin conexión.
 */
export function updateNetworkIndicators(): void {
  const online = window.navigator.onLine;
  const nodes = document.querySelectorAll<HTMLElement>('[data-network-indicator]');
  nodes.forEach((node) => {
    node.textContent = online ? 'En línea' : 'Modo sin conexión';
    node.classList.toggle('is-online', online);
    node.classList.toggle('is-offline', !online);
    node.setAttribute(
      'title',
      online ? 'Conexión activa al servidor' : 'Sin conexión: la app usa datos guardados localmente',
    );
    node.removeAttribute('data-pending-count');
  });
  if (online && nodes.length > 0) {
    void countPendingOffline()
      .then((pending) => {
        if (pending > 0) {
          nodes.forEach((node) => {
            node.textContent = `En línea · ${pending} pendiente(s)`;
            node.setAttribute('data-pending-count', String(pending));
          });
        }
      })
      .catch(() => undefined);
  }
}

/** Total de operaciones guardadas localmente esperando sincronización. */
async function countPendingOffline(): Promise<number> {
  const [orders, actions] = await Promise.all([
    listPendingSyncOrders().catch(() => []),
    listKdsPendingActions().catch(() => []),
  ]);
  return orders.length + actions.length;
}

/** Crea un indicador de estado de red (Online/Offline). */
export function networkIndicator(): HTMLElement {
  const node = el('span', {
    class: 'net-badge',
    'data-network-indicator': '',
    'aria-live': 'polite',
    text: window.navigator.onLine ? 'En línea' : 'Modo sin conexión',
  });
  if (!window.navigator.onLine) node.classList.add('is-offline');
  else node.classList.add('is-online');
  return node;
}

/* -------------------------------- Toast --------------------------------- */

let toastContainer: HTMLElement | null = null;

export function toast(message: string, kind: 'success' | 'error' | 'info' = 'info'): void {
  if (!toastContainer) {
    toastContainer = el('div', { class: 'toast-container', 'aria-live': 'polite' });
    document.body.appendChild(toastContainer);
  }
  const item = el('div', { class: `toast toast-${kind}`, role: 'status', text: message });
  toastContainer.appendChild(item);
  window.setTimeout(() => {
    item.classList.add('toast-leaving');
    window.setTimeout(() => item.remove(), 300);
  }, 3500);
}

/* ----------------------------- Formularios ------------------------------ */

export interface FieldHandle {
  wrap: HTMLElement;
  input: HTMLInputElement | HTMLSelectElement;
  setError(message: string | null): void;
}

function buildField(labelText: string, control: HTMLElement): FieldHandle & {
  errorNode: HTMLElement;
} {
  const errorNode = el('span', { class: 'field-error', hidden: '' });
  const label = el('label', { for: control.id, text: labelText });
  const wrap = el('div', { class: 'field' }, [label, control, errorNode]);
  return {
    wrap,
    input: control as FieldHandle['input'],
    errorNode,
    setError(message: string | null): void {
      errorNode.textContent = message;
      errorNode.hidden = message === null;
      control.classList.toggle('has-error', message !== null);
    },
  };
}

let fieldCounter = 0;

export interface TextFieldOptions {
  type?: string;
  value?: string;
  placeholder?: string;
  autocomplete?: string;
  maxlength?: number;
}

export function textField(labelText: string, options: TextFieldOptions = {}): FieldHandle {
  fieldCounter += 1;
  const input = el('input', {
    id: `field-${fieldCounter}`,
    class: 'input',
    type: options.type ?? 'text',
    name: `field-${fieldCounter}`,
  });
  if (options.value !== undefined) input.value = options.value;
  if (options.placeholder) input.setAttribute('placeholder', options.placeholder);
  if (options.autocomplete) input.setAttribute('autocomplete', options.autocomplete);
  if (options.maxlength !== undefined) input.setAttribute('maxlength', String(options.maxlength));
  return buildField(labelText, input);
}

export function selectField(
  labelText: string,
  options: readonly { value: string; label: string }[],
  selected?: string,
): FieldHandle {
  fieldCounter += 1;
  const select = el('select', {
    id: `field-${fieldCounter}`,
    class: 'input',
    name: `field-${fieldCounter}`,
  });
  for (const option of options) {
    const node = el('option', { value: option.value, text: option.label });
    if (option.value === selected) node.selected = true;
    select.appendChild(node);
  }
  return buildField(labelText, select);
}

export interface CheckboxHandle {
  wrap: HTMLElement;
  isChecked(): boolean;
  setChecked(value: boolean): void;
}

export function checkboxField(labelText: string, checked: boolean): CheckboxHandle {
  fieldCounter += 1;
  const input = el('input', {
    id: `field-${fieldCounter}`,
    type: 'checkbox',
    class: 'checkbox',
    name: `field-${fieldCounter}`,
  });
  input.checked = checked;
  const label = el('label', { class: 'checkbox-label', for: input.id });
  label.append(input, el('span', { text: labelText }));
  const wrap = el('div', { class: 'checkbox-row' }, [label]);
  return {
    wrap,
    isChecked: () => input.checked,
    setChecked: (value: boolean) => {
      input.checked = value;
    },
  };
}

/* ------------------------------ Fechas ---------------------------------- */

/** Formatea una fecha como `dd/MM/yyyy HH:mm UTC` usando siempre UTC. */
export function formatUtc(value: string | number | Date): string {
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  const pad = (n: number): string => String(n).padStart(2, '0');
  return (
    `${pad(date.getUTCDate())}/${pad(date.getUTCMonth() + 1)}/${date.getUTCFullYear()} ` +
    `${pad(date.getUTCHours())}:${pad(date.getUTCMinutes())} UTC`
  );
}
