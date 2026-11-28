import { apiRequest } from './http';
import type { CreateSupplierRequest, SupplierDto } from './types';

/** GET /api/suppliers — directorio de proveedores. */
export function listSuppliers(isActive?: boolean): Promise<SupplierDto[]> {
  const path = isActive !== undefined ? `/suppliers?isActive=${isActive}` : '/suppliers';
  return apiRequest<SupplierDto[]>(path);
}

/** POST /api/suppliers — registra un proveedor. */
export function createSupplier(input: CreateSupplierRequest): Promise<SupplierDto> {
  return apiRequest<SupplierDto>('/suppliers', { method: 'POST', body: input });
}

/** PUT /api/suppliers/{id} — actualiza un proveedor. */
export function updateSupplier(id: number, input: CreateSupplierRequest): Promise<SupplierDto> {
  return apiRequest<SupplierDto>(`/suppliers/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/suppliers/{id} — desactiva un proveedor (baja lógica). */
export function deactivateSupplier(id: number): Promise<void> {
  return apiRequest<void>(`/suppliers/${id}`, { method: 'DELETE' });
}
