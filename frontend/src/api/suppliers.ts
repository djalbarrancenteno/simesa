import { apiRequest } from './http';
import type {
  SupplierDto,
  CreateSupplierRequest,
} from './types';

/** GET /api/suppliers — listar proveedores comerciales. */
export function listSuppliers(isActive?: boolean): Promise<SupplierDto[]> {
  const params = new URLSearchParams();
  if (isActive !== undefined) params.append('isActive', String(isActive));
  const path = `/suppliers?${params.toString()}`;
  return apiRequest<SupplierDto[]>(path);
}

/** POST /api/suppliers — registrar nuevo proveedor. */
export function createSupplier(input: CreateSupplierRequest): Promise<SupplierDto> {
  return apiRequest<SupplierDto>('/suppliers', { method: 'POST', body: input });
}

/** PUT /api/suppliers/{id} — actualizar proveedor. */
export function updateSupplier(id: number, input: CreateSupplierRequest): Promise<SupplierDto> {
  return apiRequest<SupplierDto>(`/suppliers/${id}`, { method: 'PUT', body: input });
}

/** PUT /api/suppliers/{id}/activar — activar proveedor. */
export function activateSupplier(id: number): Promise<SupplierDto> {
  return apiRequest<SupplierDto>(`/suppliers/${id}/activar`, { method: 'PUT' });
}

/** PUT /api/suppliers/{id}/desactivar — desactivar proveedor. */
export function deactivateSupplier(id: number): Promise<SupplierDto> {
  return apiRequest<SupplierDto>(`/suppliers/${id}/desactivar`, { method: 'PUT' });
}