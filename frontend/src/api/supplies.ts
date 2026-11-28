import { apiRequest } from './http';
import type { CreateSupplyRequest, SupplyDto } from './types';

export interface SupplyFilters {
  /** `true` ⇒ solo insumos bajo su stock mínimo. */
  lowStock?: boolean;
  isActive?: boolean;
}

/** GET /api/supplies — insumos y materias primas. */
export function listSupplies(filters: SupplyFilters = {}): Promise<SupplyDto[]> {
  const params = new URLSearchParams();
  if (filters.lowStock !== undefined) params.append('lowStock', String(filters.lowStock));
  if (filters.isActive !== undefined) params.append('isActive', String(filters.isActive));
  const query = params.toString();
  return apiRequest<SupplyDto[]>(query.length > 0 ? `/supplies?${query}` : '/supplies');
}

/** POST /api/supplies — registra un insumo. */
export function createSupply(input: CreateSupplyRequest): Promise<SupplyDto> {
  return apiRequest<SupplyDto>('/supplies', { method: 'POST', body: input });
}

/** PUT /api/supplies/{id} — actualiza un insumo. */
export function updateSupply(id: number, input: CreateSupplyRequest): Promise<SupplyDto> {
  return apiRequest<SupplyDto>(`/supplies/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/supplies/{id} — desactiva un insumo (baja lógica). */
export function deactivateSupply(id: number): Promise<void> {
  return apiRequest<void>(`/supplies/${id}`, { method: 'DELETE' });
}
