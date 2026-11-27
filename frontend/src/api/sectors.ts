import { apiRequest } from './http';
import type { SectorDto, SectorRequest } from './types';

/** GET /api/sectors — todos los roles; ordenado por nombre, incluye `tablesCount` (RF-11). */
export function listSectors(): Promise<SectorDto[]> {
  return apiRequest<SectorDto[]>('/sectors');
}

/** GET /api/sectors/{id}. */
export function getSector(id: number): Promise<SectorDto> {
  return apiRequest<SectorDto>(`/sectors/${id}`);
}

/** POST /api/sectors — solo admin; 201 creado. */
export function createSector(input: SectorRequest): Promise<SectorDto> {
  return apiRequest<SectorDto>('/sectors', { method: 'POST', body: input });
}

/** PUT /api/sectors/{id} — solo admin. */
export function updateSector(id: number, input: SectorRequest): Promise<SectorDto> {
  return apiRequest<SectorDto>(`/sectors/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/sectors/{id} — físico; 409 si el sector tiene mesas asociadas. */
export function deleteSector(id: number): Promise<void> {
  return apiRequest<void>(`/sectors/${id}`, { method: 'DELETE' });
}
