import { apiRequest } from './http';
import type { KdsNotificationDto, KdsQueueOrderDto, OrderItemDto } from './types';

/** Estado de despacho aplicable desde el KDS (cuerpo mínimo §7.2.2). */
export type KdsDispatchStatus = 'PREPARING' | 'READY' | 'DELIVERED';

/** GET /api/kds/queue — cola FIFO por `sentAt`; `area` opcional (nombre exacto; 404 si no existe). */
export function getKdsQueue(area?: string): Promise<KdsQueueOrderDto[]> {
  const query = area !== undefined && area.length > 0 ? `?area=${encodeURIComponent(area)}` : '';
  return apiRequest<KdsQueueOrderDto[]>(`/kds/queue${query}`);
}

/** GET /api/kds/notifications — comandas con ítems READY sin entregar (polling de sala). */
export function getKdsNotifications(): Promise<KdsNotificationDto[]> {
  return apiRequest<KdsNotificationDto[]>('/kds/notifications');
}

/**
 * PATCH /api/orders/{orderId}/items/{itemId} — transición de despacho del KDS
 * con cuerpo mínimo exclusivo `{ status }` (regla §7.2.2): nunca adjuntar otros campos.
 */
export function setKdsItemStatus(
  orderId: number,
  itemId: number,
  status: KdsDispatchStatus,
): Promise<OrderItemDto> {
  return apiRequest<OrderItemDto>(`/orders/${orderId}/items/${itemId}`, { method: 'PATCH', body: { status } });
}
