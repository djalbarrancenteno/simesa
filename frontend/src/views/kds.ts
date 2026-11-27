import { errorMessage, isOffline } from '../api/http';
import { getKdsQueue, setKdsItemStatus } from '../api/kds';
import type { KdsDispatchStatus } from '../api/kds';
import { listPreparationAreas } from '../api/preparationAreas';
import type { ItemStatus, KdsQueueItemDto, KdsQueueOrderDto } from '../api/types';
import { getCurrentUser } from '../auth/session';
import {
  deleteKdsAction,
  enqueueKdsAction,
  getAll,
  getKdsQueueCache,
  listKdsPendingActions,
  saveKdsQueueCache,
  savePreparationAreas,
} from '../db';
import type { KdsPendingActionRecord, PreparationAreaRecord } from '../db';
import { el, formatUtc, noticeBanner, renderEmpty, renderError, renderLoading, toast } from '../ui/dom';

/** Cadencias de polling disponibles (ms); 0 = pausado. */
const CADENCE_OPTIONS: readonly { value: string; label: string }[] = [
  { value: '5000', label: 'Cada 5 s' },
  { value: '10000', label: 'Cada 10 s' },
  { value: '15000', label: 'Cada 15 s' },
  { value: '30000', label: 'Cada 30 s' },
  { value: '0', label: 'Pausado' },
];

/** Timer y listener del polling del KDS (limpieza garantizada al navegar fuera). */
let pollTimer: number | null = null;
let pollListener: (() => void) | null = null;

/** Detiene el polling y desconecta el listener de hashchange (desmonte de la vista). */
function stopPolling(): void {
  if (pollTimer !== null) {
    window.clearInterval(pollTimer);
    pollTimer = null;
  }
  if (pollListener !== null) {
    window.removeEventListener('hashchange', pollListener);
    pollListener = null;
  }
}

/** Clase de badge por estado de despacho (solo presentación del `statusLabel`). */
function itemBadgeClass(status: ItemStatus): string {
  switch (status) {
    case 'PREPARING':
      return 'badge badge-warn';
    case 'READY':
      return 'badge badge-ok';
    case 'PENDING':
      return 'badge badge-muted';
    default:
      return 'badge badge-muted';
  }
}

/**
 * Cocina — Pantalla KDS (RF-19, RF-20, CH-M04-03): cola FIFO de comandas SENT
 * por área de preparación, transiciones de despacho (PREPARING/READY y, como
 * admin, DELIVERED), caché offline de la cola y cola local de acciones.
 */
export async function renderKds(content: HTMLElement): Promise<void> {
  // Limpia restos de un montaje previo (interval/listener huérfanos).
  stopPolling();

  content.innerHTML = '';
  content.appendChild(el('h1', { class: 'page-title', text: 'Cocina — Pantalla KDS' }));
  content.appendChild(
    el('p', { class: 'page-subtitle', text: 'Cola de despacho por área de preparación (RF-19/RF-20).' }),
  );

  const user = getCurrentUser();
  const isAdmin = user?.role === 'admin';
  const isKitchen = user?.role === 'kitchen';
  // kitchen/admin habilitan los botones de despacho; solo admin habilita DELIVERED.
  const canDispatch = isKitchen || isAdmin;

  let currentArea = '';
  let firstLoad = true;
  let loadInFlight = false;

  const toolbar = el('div', { class: 'toolbar' });
  const areaSelect = el('select', { class: 'input', 'aria-label': 'Filtrar por área' });
  const cadenceSelect = el('select', { class: 'input', 'aria-label': 'Cadencia de actualización' });
  const refreshBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Actualizar ahora' });
  const lastUpdated = el('span', { class: 'muted' });
  areaSelect.appendChild(el('option', { value: '', text: 'Todas las áreas' }));
  for (const option of CADENCE_OPTIONS) {
    cadenceSelect.appendChild(el('option', { value: option.value, text: option.label }));
  }
  cadenceSelect.value = '5000';
  toolbar.append(areaSelect, cadenceSelect, refreshBtn, lastUpdated);
  if (isAdmin) {
    toolbar.appendChild(el('a', { class: 'btn btn-ghost', href: '#/areas', text: 'Áreas de preparación' }));
  }

  /** Avisos de acciones KDS encoladas mientras no hay conexión. */
  const pendingBar = el('div', { class: 'toolbar' });
  const queueRegion = el('div', { class: 'list-region' });
  content.append(toolbar, pendingBar, queueRegion);

  areaSelect.addEventListener('change', () => {
    currentArea = areaSelect.value;
    void loadQueue();
  });
  cadenceSelect.addEventListener('change', () => {
    startPolling();
    void loadQueue();
  });
  refreshBtn.addEventListener('click', () => {
    void loadQueue();
  });

  /* ------------------------------ Filtro de áreas ------------------------------ */

  async function loadAreas(): Promise<void> {
    try {
      const areas = await listPreparationAreas();
      void savePreparationAreas(areas).catch(() => undefined);
      populateAreaOptions(areas.filter((area) => area.isActive).map((area) => area.name));
    } catch (error) {
      if (!isOffline(error)) return; // Otro error: el filtro queda en "Todas las áreas".
      const mirrored = await getAll<PreparationAreaRecord>('preparation_areas').catch(
        () => [] as PreparationAreaRecord[],
      );
      populateAreaOptions(mirrored.filter((area) => area.isActive).map((area) => area.name));
    }
  }

  function populateAreaOptions(names: readonly string[]): void {
    const selected = areaSelect.value;
    areaSelect.innerHTML = '';
    areaSelect.appendChild(el('option', { value: '', text: 'Todas las áreas' }));
    for (const name of names) {
      areaSelect.appendChild(el('option', { value: name, text: name }));
    }
    if (selected !== '' && names.includes(selected)) areaSelect.value = selected;
  }

  /* ------------------------------ Cola KDS ------------------------------ */

  async function loadQueue(): Promise<void> {
    if (loadInFlight) return; // Evita solapamientos entre polling y refrescos manuales.
    loadInFlight = true;
    try {
      if (firstLoad) {
        renderLoading(queueRegion, 'Cargando cola…');
        firstLoad = false;
      }
      await flushPendingActions();
      const areaParam = currentArea.length > 0 ? currentArea : undefined;
      let orders: KdsQueueOrderDto[];
      try {
        orders = await getKdsQueue(areaParam);
      } catch (error) {
        if (isOffline(error)) {
          const cache = await getKdsQueueCache(currentArea || 'ALL').catch(() => undefined);
          if (cache) {
            renderQueue(
              cache.orders,
              'Sin conexión: mostrando la última cola conocida (guardada ' + formatUtc(cache.cachedAt) + ').',
            );
            return;
          }
        }
        renderError(queueRegion, errorMessage(error), () => void loadQueue());
        return;
      }
      void saveKdsQueueCache(currentArea || 'ALL', orders).catch(() => undefined);
      renderQueue(orders);
      lastUpdated.textContent = `Última actualización: ${formatUtc(Date.now())}`;
    } finally {
      loadInFlight = false;
    }
  }

  function renderQueue(orders: KdsQueueOrderDto[], offlineNotice?: string): void {
    queueRegion.innerHTML = '';
    if (offlineNotice) queueRegion.appendChild(noticeBanner('warn', offlineNotice));
    if (orders.length === 0) {
      renderEmpty(queueRegion, 'No hay comandas pendientes de preparación en esta área.');
      return;
    }
    const grid = el('div', { class: 'kds-grid' });
    for (const order of orders) grid.appendChild(buildOrderCard(order));
    queueRegion.appendChild(grid);
  }

  function buildOrderCard(order: KdsQueueOrderDto): HTMLElement {
    // Umbrales de prioridad SOLO visuales (≥10 advertencia, ≥20 crítico) sobre el
    // máximo `elapsedMinutes` de la comanda (valor calculado por el backend).
    const maxElapsed = order.items.reduce((max, item) => Math.max(max, item.elapsedMinutes), 0);
    let cardClass = 'kds-card';
    if (maxElapsed >= 20) cardClass += ' kds-card--danger';
    else if (maxElapsed >= 10) cardClass += ' kds-card--warn';
    const card = el('div', { class: cardClass });

    const head = el('div', { class: 'kds-card-head' });
    head.appendChild(el('span', { class: 'kds-table', text: `Mesa ${order.tableNumber ?? '—'}` }));
    head.appendChild(el('span', { class: 'muted', text: order.sectorName ?? '' }));
    head.appendChild(el('span', { class: 'muted', text: `Enviada ${formatUtc(order.sentAt)}` }));
    head.appendChild(el('span', { class: 'muted', text: `${order.dinersCount ?? '—'} comensales` }));
    head.appendChild(el('span', { class: 'muted', text: `Mesonero: ${order.waiterName ?? '—'}` }));
    card.appendChild(head);

    for (const item of order.items) card.appendChild(buildItemRow(order.orderId, item));

    if (canDispatch) {
      const pendingItems = order.items.filter((item) => item.status === 'PENDING');
      const preparingItems = order.items.filter((item) => item.status === 'PREPARING');
      const readyItems = order.items.filter((item) => item.status === 'READY');
      const actions = el('div', { class: 'kds-card-actions' });
      if (pendingItems.length > 0) {
        const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Preparar todo' });
        btn.addEventListener('click', () => {
          void dispatchBatch(btn, order.orderId, pendingItems, 'PREPARING');
        });
        actions.appendChild(btn);
      }
      if (preparingItems.length > 0) {
        const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Todo listo' });
        btn.addEventListener('click', () => {
          void dispatchBatch(btn, order.orderId, preparingItems, 'READY');
        });
        actions.appendChild(btn);
      }
      if (isAdmin && readyItems.length > 0) {
        const btn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Entregar todo' });
        btn.addEventListener('click', () => {
          void dispatchBatch(btn, order.orderId, readyItems, 'DELIVERED');
        });
        actions.appendChild(btn);
      }
      if (actions.childElementCount > 0) card.appendChild(actions);
    }
    return card;
  }

  function buildItemRow(orderId: number, item: KdsQueueItemDto): HTMLElement {
    const row = el('div', { class: 'kds-item' });
    row.appendChild(el('span', { class: 'kds-qty', text: `×${item.quantity}` }));
    row.appendChild(el('strong', { text: item.productName }));
    if (item.notes) row.appendChild(el('span', { class: 'kds-item-notes', text: item.notes }));
    if (item.modifierNames.length > 0) {
      row.appendChild(el('span', { class: 'muted', text: item.modifierNames.join(', ') }));
    }
    // Umbrales SOLO visuales sobre `elapsedMinutes` (NUNCA recalcular: lo fija el backend).
    let elapsedClass = 'kds-elapsed';
    if (item.elapsedMinutes >= 20) elapsedClass += ' kds-elapsed--danger';
    else if (item.elapsedMinutes >= 10) elapsedClass += ' kds-elapsed--warn';
    row.appendChild(el('span', { class: elapsedClass, text: `${item.elapsedMinutes} min` }));
    row.appendChild(el('span', { class: itemBadgeClass(item.status), text: item.statusLabel }));

    if (canDispatch) {
      const actions = el('div', { class: 'kds-item-actions' });
      if (item.status === 'PENDING') {
        const btn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Preparar' });
        btn.addEventListener('click', () => {
          void dispatchStatus(orderId, item.itemId, 'PREPARING');
        });
        actions.appendChild(btn);
      } else if (item.status === 'PREPARING') {
        const btn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Listo' });
        btn.addEventListener('click', () => {
          void dispatchStatus(orderId, item.itemId, 'READY');
        });
        actions.appendChild(btn);
      } else if (item.status === 'READY' && isAdmin) {
        // Solo admin: kitchen nunca ve este botón (el backend respondería 403).
        const btn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Entregado' });
        btn.addEventListener('click', () => {
          void dispatchStatus(orderId, item.itemId, 'DELIVERED');
        });
        actions.appendChild(btn);
      }
      if (actions.childElementCount > 0) row.appendChild(actions);
    }
    return row;
  }

  /* ------------------------------ Despacho ------------------------------ */

  /** Aplica una transición con manejo offline; true si el backend la aceptó. */
  async function applyStatus(orderId: number, itemId: number, next: KdsDispatchStatus): Promise<boolean> {
    try {
      await setKdsItemStatus(orderId, itemId, next);
      return true;
    } catch (error) {
      if (isOffline(error)) {
        await enqueueKdsAction({ orderId, itemId, status: next, queuedAt: Date.now() }).catch(() => undefined);
        toast('Sin conexión: acción guardada para reintentar cuando vuelva la red.', 'info');
      } else {
        toast(errorMessage(error), 'error');
      }
      return false;
    }
  }

  /** Despacho individual de un ítem (Preparar / Listo / Entregado). */
  async function dispatchStatus(orderId: number, itemId: number, next: KdsDispatchStatus): Promise<void> {
    const applied = await applyStatus(orderId, itemId, next);
    if (applied) toast('Estado actualizado.', 'success');
    renderPendingBar();
    void loadQueue();
  }

  /** Despacho en lote de todos los ítems de la comanda en un estado dado (loop secuencial). */
  async function dispatchBatch(
    btn: HTMLButtonElement,
    orderId: number,
    items: readonly KdsQueueItemDto[],
    next: KdsDispatchStatus,
  ): Promise<void> {
    btn.disabled = true;
    let applied = 0;
    for (const item of items) {
      if (await applyStatus(orderId, item.itemId, next)) applied += 1;
    }
    btn.disabled = false;
    if (applied > 0) toast('Estado actualizado.', 'success');
    renderPendingBar();
    void loadQueue();
  }

  /** Vuelca la cola de acciones KDS pendientes (FIFO) antes de refrescar la cola. */
  async function flushPendingActions(): Promise<void> {
    let pending: KdsPendingActionRecord[] = [];
    try {
      pending = await listKdsPendingActions();
    } catch {
      pending = [];
    }
    for (const action of pending) {
      if (action.id === undefined) continue;
      try {
        await setKdsItemStatus(action.orderId, action.itemId, action.status);
        await deleteKdsAction(action.id);
      } catch (error) {
        if (isOffline(error)) return; // Sin red: se reintenta en el próximo ciclo.
        // La acción dejó de ser válida (400/403/404/409): se descarta.
        toast('Acción descartada: ' + errorMessage(error), 'error');
        await deleteKdsAction(action.id).catch(() => undefined);
      }
    }
  }

  /** Muestra (o limpia) el aviso de acciones KDS encoladas sin conexión. */
  function renderPendingBar(): void {
    void listKdsPendingActions()
      .then((pending) => {
        pendingBar.innerHTML = '';
        if (pending.length > 0) {
          pendingBar.appendChild(
            noticeBanner('warn', `${pending.length} acción(es) KDS pendiente(s) de conexión.`),
          );
        }
      })
      .catch(() => {
        pendingBar.innerHTML = '';
      });
  }

  /* ------------------------------ Polling ------------------------------ */

  function startPolling(): void {
    stopPolling();
    const ms = Number(cadenceSelect.value);
    if (ms > 0) {
      pollTimer = window.setInterval(() => {
        void loadQueue();
      }, ms);
    }
    // Desmonte: al navegar fuera de #/kds se detiene el interval.
    pollListener = () => {
      if (!window.location.hash.startsWith('#/kds')) stopPolling();
    };
    window.addEventListener('hashchange', pollListener);
  }

  renderLoading(queueRegion, 'Cargando cola…');
  void loadAreas();
  void loadQueue();
  renderPendingBar();
  startPolling();
}
