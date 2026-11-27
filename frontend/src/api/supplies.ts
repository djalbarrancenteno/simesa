import { apiRequest } from './http';
import type {
  SupplyDto,
  CreateSupplyRequest,
} from './types';

/** GET /api/supplies — listar insumos y materias primas. */
export function listSupplies(
  lowStock?: boolean,
  isActive?: boolean
): Promise<SupplyDto[]> {
  const params = new URLSearchParams();
  if (lowStock !== undefined) params.append('lowStock', String(lowStock));
  if (isActive !== undefined) params.append('isActive', String(isActive));
  const path = `/supplies?${params.toString()}`;
  return apiRequest<SupplyDto[]>(path);
}

/** POST /api/supplies — registrar nuevo insumo. */
export function createSupply(input: CreateSupplyRequest): Promise<SupplyDto> {
  return apiRequest<SupplyDto>('/supplies', { method: 'POST', body: input });
}

/** PUT /api/supplies/{id} — actualizar insumo. */
export function updateSupply(id: number, input: CreateSupplyRequest): Promise<SupplyDto> {
  return apiRequest<SupplyDto>(`/supplies/${id}`, { method: 'PUT', body: input });
}

/** PUT /api/supplies/{id}/stock — actualizar stock existente. */
export function updateSupplyStock(id: number, quantity: number, adjustmentType: string, reason?: string): Promise<SupplyDto> {
  return apiRequest<SupplyDto>(`/supplies/${id}/stock`, {
    method: 'PUT',
    body: { quantity, adjustment_type: adjustmentType, reason },
  });
}