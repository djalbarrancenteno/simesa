import { apiRequest } from './http';
import type {
  CategoryDto,
  CreateCategoryRequest,
  UpdateCategoryRequest,
} from './types';

/** GET /api/categories — consultar todas las categorías (todos los roles con permisos). */
export function listCategories(includeInactive?: boolean): Promise<CategoryDto[]> {
  const path = includeInactive !== undefined
    ? `/categories?includeInactive=${includeInactive}`
    : `/categories`;
  return apiRequest<CategoryDto[]>(path);
}

/** POST /api/categories — crear nueva categoría. */
export function createCategory(input: CreateCategoryRequest): Promise<CategoryDto> {
  return apiRequest<CategoryDto>('/categories', { method: 'POST', body: input });
}

/** PUT /api/categories/{id} — modificar categoría. */
export function updateCategory(id: number, input: UpdateCategoryRequest): Promise<CategoryDto> {
  return apiRequest<CategoryDto>(`/categories/${id}`, { method: 'PUT', body: input });
}

/** PUT /api/categories/{id}/activar — activar categoría. */
export function activateCategory(id: number): Promise<CategoryDto> {
  return apiRequest<CategoryDto>(`/categories/${id}/activar`, { method: 'PUT' });
}

/** PUT /api/categories/{id}/desactivar — desactivar categoría. */
export function deactivateCategory(id: number): Promise<CategoryDto> {
  return apiRequest<CategoryDto>(`/categories/${id}/desactivar`, { method: 'PUT' });
}