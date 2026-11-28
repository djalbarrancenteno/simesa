import { apiRequest } from './http';
import type { CategoryDto, CreateCategoryRequest, UpdateCategoryRequest } from './types';

/** GET /api/categories — categorías del menú (`includeInactive=true` incluye bajas). */
export function listCategories(includeInactive?: boolean): Promise<CategoryDto[]> {
  const path = includeInactive !== undefined
    ? `/categories?includeInactive=${includeInactive}`
    : '/categories';
  return apiRequest<CategoryDto[]>(path);
}

/** POST /api/categories — crea una categoría del menú. */
export function createCategory(input: CreateCategoryRequest): Promise<CategoryDto> {
  return apiRequest<CategoryDto>('/categories', { method: 'POST', body: input });
}

/** PUT /api/categories/{id} — modifica una categoría. */
export function updateCategory(id: number, input: UpdateCategoryRequest): Promise<CategoryDto> {
  return apiRequest<CategoryDto>(`/categories/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/categories/{id} — desactiva una categoría (baja lógica). */
export function deactivateCategory(id: number): Promise<void> {
  return apiRequest<void>(`/categories/${id}`, { method: 'DELETE' });
}
