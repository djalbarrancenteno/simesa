import { apiRequest } from './http';
import type { PreparationAreaDto, PreparationAreaRequest } from './types';

/** GET /api/preparation-areas — todos los roles; ordenado por nombre, incluye `categoriesCount`. */
export function listPreparationAreas(): Promise<PreparationAreaDto[]> {
  return apiRequest<PreparationAreaDto[]>('/preparation-areas');
}

/** POST /api/preparation-areas — solo admin; 201 creado; 409 si el nombre ya existe. */
export function createPreparationArea(input: PreparationAreaRequest): Promise<PreparationAreaDto> {
  return apiRequest<PreparationAreaDto>('/preparation-areas', { method: 'POST', body: input });
}

/** PUT /api/preparation-areas/{id} — solo admin; 404 inexistente; 409 renombrado con referencias. */
export function updatePreparationArea(id: number, input: PreparationAreaRequest): Promise<PreparationAreaDto> {
  return apiRequest<PreparationAreaDto>(`/preparation-areas/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/preparation-areas/{id} — físico; 204 sin cuerpo; 409 con categorías/productos asociados. */
export function deletePreparationArea(id: number): Promise<void> {
  return apiRequest<void>(`/preparation-areas/${id}`, { method: 'DELETE' });
}
