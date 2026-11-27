import { apiRequest } from './http';
import type {
  AddOrderItemRequest,
  OpenOrderRequest,
  OrderDto,
  OrderItemDto,
  OrderMergeRequest,
  OrderStatus,
  OrderStatusUpdateRequest,
  OrderSyncRequest,
  OrderSyncResponseDto,
  OrderTransferRequest,
  UpdateOrderItemRequest,
} from './types';

/** Filtros opcionales de GET /api/orders. */
export interface OrderFilters {
  status?: OrderStatus;
  tableId?: number;
  userId?: number;
}

/** POST /api/orders — apertura idempotente: 201 nueva | 200 replay por clientUuid (RF-13). */
export function openOrder(input: OpenOrderRequest): Promise<OrderDto> {
  return apiRequest<OrderDto>('/orders', { method: 'POST', body: input });
}

/** GET /api/orders — filtros opcionales; ordenado por createdAt descendente. */
export function listOrders(filters: OrderFilters = {}): Promise<OrderDto[]> {
  const params = new URLSearchParams();
  if (filters.status !== undefined) params.append('status', filters.status);
  if (filters.tableId !== undefined) params.append('tableId', String(filters.tableId));
  if (filters.userId !== undefined) params.append('userId', String(filters.userId));
  const query = params.toString();
  return apiRequest<OrderDto[]>(query.length > 0 ? `/orders?${query}` : '/orders');
}

/** GET /api/orders/{id} — incluye items[] con modificadores. */
export function getOrder(id: number): Promise<OrderDto> {
  return apiRequest<OrderDto>(`/orders/${id}`);
}

/** GET /api/orders/active?tableId= — 404 si la mesa no tiene comanda activa (OPEN|SENT). */
export function getActiveOrder(tableId: number): Promise<OrderDto> {
  return apiRequest<OrderDto>(`/orders/active?tableId=${tableId}`);
}

/** PATCH /api/orders/{id}/status — transiciones por rol; reason obligatorio si CANCELLED (RF-13, RF-21). */
export function patchOrderStatus(id: number, input: OrderStatusUpdateRequest): Promise<OrderDto> {
  return apiRequest<OrderDto>(`/orders/${id}/status`, { method: 'PATCH', body: input });
}

/** POST /api/orders/{id}/items — idempotente por clientUuid; 409 sin stock en línea (RF-16). */
export function addOrderItem(orderId: number, input: AddOrderItemRequest): Promise<OrderItemDto> {
  return apiRequest<OrderItemDto>(`/orders/${orderId}/items`, { method: 'POST', body: input });
}

/** PATCH /api/orders/{id}/items/{itemId} — cantidad, notas, modificadores, estado, motivo (RF-17). */
export function updateOrderItem(
  orderId: number,
  itemId: number,
  input: UpdateOrderItemRequest,
): Promise<OrderItemDto> {
  return apiRequest<OrderItemDto>(`/orders/${orderId}/items/${itemId}`, { method: 'PATCH', body: input });
}

/** DELETE /api/orders/{id}/items/{itemId} — anulación total; registra merma si ya se preparó (RF-17). */
export function cancelOrderItem(
  orderId: number,
  itemId: number,
  reason?: string,
  authorizedByUserId?: number,
): Promise<OrderItemDto> {
  const params = new URLSearchParams();
  if (reason !== undefined) params.append('reason', reason);
  if (authorizedByUserId !== undefined) params.append('authorizedByUserId', String(authorizedByUserId));
  const query = params.toString();
  return apiRequest<OrderItemDto>(
    `/orders/${orderId}/items/${itemId}${query.length > 0 ? `?${query}` : ''}`,
    { method: 'DELETE' },
  );
}

/** POST /api/orders/{id}/transfer — traslado de comanda a otra mesa (RF-15). */
export function transferOrder(orderId: number, input: OrderTransferRequest): Promise<OrderDto> {
  return apiRequest<OrderDto>(`/orders/${orderId}/transfer`, { method: 'POST', body: input });
}

/** POST /api/orders/{id}/merge — fusión de la comanda origen dentro de esta (RF-15). */
export function mergeOrders(targetOrderId: number, input: OrderMergeRequest): Promise<OrderDto> {
  return apiRequest<OrderDto>(`/orders/${targetOrderId}/merge`, { method: 'POST', body: input });
}

/** POST /api/orders/sync — lote máximo 50 comandas (CH-M03-08, §4.7). */
export function syncOrders(input: OrderSyncRequest): Promise<OrderSyncResponseDto> {
  return apiRequest<OrderSyncResponseDto>('/orders/sync', { method: 'POST', body: input });
}
