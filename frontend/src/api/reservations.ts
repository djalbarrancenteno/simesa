import { apiRequest } from './http';
import type {
  ConvertReservationRequest,
  OrderDto,
  ReservationDto,
  ReservationFilters,
  ReservationRequest,
} from './types';

/** GET /api/reservations — lista ASC por reservationTime; filtros combinables AND (contrato §10.1). */
export function listReservations(filters: ReservationFilters = {}): Promise<ReservationDto[]> {
  const params = new URLSearchParams();
  if (filters.status !== undefined) params.append('status', filters.status);
  if (filters.tableId !== undefined) params.append('tableId', String(filters.tableId));
  if (filters.from !== undefined) params.append('from', filters.from);
  if (filters.to !== undefined) params.append('to', filters.to);
  const query = params.toString();
  return apiRequest<ReservationDto[]>(query.length > 0 ? `/reservations?${query}` : '/reservations');
}

/** GET /api/reservations/{id} — 404 "Reserva no encontrada". */
export function getReservation(id: number): Promise<ReservationDto> {
  return apiRequest<ReservationDto>(`/reservations/${id}`);
}

/** POST /api/reservations — 201; vigencia futura obligatoria (RN-R1). */
export function createReservation(input: ReservationRequest): Promise<ReservationDto> {
  return apiRequest<ReservationDto>('/reservations', { method: 'POST', body: input });
}

/** PUT /api/reservations/{id} — edición restringida a reservas ACTIVE (RN-R7). */
export function updateReservation(id: number, input: ReservationRequest): Promise<ReservationDto> {
  return apiRequest<ReservationDto>(`/reservations/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/reservations/{id} — cancelación LÓGICA (RN-R5): devuelve la reserva cancelada. */
export function cancelReservation(id: number): Promise<ReservationDto> {
  return apiRequest<ReservationDto>(`/reservations/${id}`, { method: 'DELETE' });
}

/** POST /api/reservations/{id}/convert — 201 + OrderResponse de M3 (RN-R6). Solo admin/waiter. */
export function convertReservation(id: number, input: ConvertReservationRequest): Promise<OrderDto> {
  return apiRequest<OrderDto>(`/reservations/${id}/convert`, { method: 'POST', body: input });
}
