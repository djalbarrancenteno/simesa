import { apiRequest } from './http';
import type { TableDto, TableRequest, TableStatus, TableStatusRequest } from './types';

/** Filtros opcionales de GET /api/tables. */
export interface TableFilters {
  sectorId?: number;
  status?: TableStatus;
  isActive?: boolean;
}

/** GET /api/tables — filtros opcionales por sector, estado y actividad (RF-11, RF-12). */
export function listTables(filters: TableFilters = {}): Promise<TableDto[]> {
  const params = new URLSearchParams();
  if (filters.sectorId !== undefined) params.append('sectorId', String(filters.sectorId));
  if (filters.status !== undefined) params.append('status', filters.status);
  if (filters.isActive !== undefined) params.append('isActive', String(filters.isActive));
  const query = params.toString();
  return apiRequest<TableDto[]>(query.length > 0 ? `/tables?${query}` : '/tables');
}

/** GET /api/tables/{id}. */
export function getTable(id: number): Promise<TableDto> {
  return apiRequest<TableDto>(`/tables/${id}`);
}

/** POST /api/tables — solo admin; defaults: capacity=4, AVAILABLE, isActive=true. */
export function createTable(input: TableRequest): Promise<TableDto> {
  return apiRequest<TableDto>('/tables', { method: 'POST', body: input });
}

/** PUT /api/tables/{id} — solo admin. */
export function updateTable(id: number, input: TableRequest): Promise<TableDto> {
  return apiRequest<TableDto>(`/tables/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/tables/{id} — soft delete: la mesa queda isActive=false. */
export function deleteTable(id: number): Promise<void> {
  return apiRequest<void>(`/tables/${id}`, { method: 'DELETE' });
}

/** PATCH /api/tables/{id}/status — admin, waiter, cashier (CH-M03-02). */
export function patchTableStatus(id: number, input: TableStatusRequest): Promise<TableDto> {
  return apiRequest<TableDto>(`/tables/${id}/status`, { method: 'PATCH', body: input });
}
