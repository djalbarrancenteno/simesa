import { getOrder } from '../api/orders';
import { getKdsNotifications, setKdsItemStatus } from '../api/kds';
import { errorMessage } from '../api/http';
import type { KdsNotificationDto } from '../api/types';
import { el, toast } from '../ui/dom';

/** Cadencia del polling de notificaciones de comida lista en salón (RNF-02, Fase 4.2). */
const SALON_NOTIFICATIONS_POLL_MS = 10000;

/** Timer y listener del polling de la tira (limpieza garantizada al salir de #/salon). */
let pollTimer: number | null = null;
let pollListener: (() => void) | null = null;

/** Detiene el polling y desconecta el listener de hashchange. */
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

/**
 * Tira de notificaciones de comida lista (RF-20, §4.3.2): comandas con ítems
 * READY sin entregar. Se monta en el salón; devuelve una función de desmonte y
 * se autolimpia al salir de #/salon o en el siguiente montaje.
 */
export function mountReadyNotifications(container: HTMLElement): () => void {
  // Limpia restos de un montaje previo (interval/listener huérfanos).
  stopPolling();

  async function loadNotifications(): Promise<void> {
    try {
      const notifications = await getKdsNotifications();
      renderStrip(notifications);
    } catch {
      // Sin conexión u otro error: se vacía la tira en silencio (sin banner),
      // para no interrumpir la operativa del salón.
      container.innerHTML = '';
    }
  }

  function renderStrip(notifications: KdsNotificationDto[]): void {
    container.innerHTML = '';
    if (notifications.length === 0) return;
    const strip = el('div', { class: 'ready-strip', role: 'status', 'aria-live': 'polite' });
    for (const notification of notifications) {
      strip.appendChild(buildReadyCard(notification));
    }
    container.appendChild(strip);
  }

  function buildReadyCard(notification: KdsNotificationDto): HTMLElement {
    const card = el('div', { class: 'ready-card' });
    card.appendChild(
      el('span', {
        class: 'ready-table',
        text: `Mesa ${notification.tableNumber ?? '—'} · ${notification.sectorName ?? ''}`,
      }),
    );
    card.appendChild(
      el('span', {
        text: `${notification.readyItemsCount} listo(s): ${notification.readyItemNames.join(', ')}`,
      }),
    );
    const deliverBtn = el('button', { class: 'btn btn-sm btn-primary', type: 'button', text: 'Entregar' });
    deliverBtn.addEventListener('click', () => {
      void deliverOrder(notification.orderId, deliverBtn);
    });
    card.appendChild(deliverBtn);
    return card;
  }

  async function deliverOrder(orderId: number, btn: HTMLButtonElement): Promise<void> {
    btn.disabled = true;
    try {
      const order = await getOrder(orderId);
      const readyItems = order.items.filter((item) => item.status === 'READY');
      let delivered = 0;
      for (const item of readyItems) {
        await setKdsItemStatus(orderId, item.id, 'DELIVERED');
        delivered += 1;
      }
      toast(`${delivered} ítem(s) entregado(s).`, 'success');
      await loadNotifications();
    } catch (error) {
      btn.disabled = false;
      // Si el mesonero no es el dueño, el backend responde 409 y se muestra tal cual.
      toast(errorMessage(error), 'error');
    }
  }

  pollTimer = window.setInterval(() => {
    void loadNotifications();
  }, SALON_NOTIFICATIONS_POLL_MS);
  // Desmonte: al navegar fuera de #/salon se detiene el interval.
  pollListener = () => {
    if (!window.location.hash.startsWith('#/salon')) stopPolling();
  };
  window.addEventListener('hashchange', pollListener);

  void loadNotifications();

  return () => stopPolling();
}
