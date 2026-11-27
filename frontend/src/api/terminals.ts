import { apiRequest } from './http';
import type { CreateTerminalRequest, TerminalDto, UpdateTerminalRequest } from './types';

/** GET /api/terminals — solo rol admin (RF-04). */
export function listTerminals(): Promise<TerminalDto[]> {
  return apiRequest<TerminalDto[]>('/terminals');
}

/** POST /api/terminals — 201 creado | 409 duplicado | 400 validación. */
export function createTerminal(input: CreateTerminalRequest): Promise<void> {
  return apiRequest<void>('/terminals', { method: 'POST', body: input });
}

/** PUT /api/terminals/{id} — actualiza nombre, área y estado activo. */
export function updateTerminal(id: number, input: UpdateTerminalRequest): Promise<void> {
  return apiRequest<void>(`/terminals/${id}`, { method: 'PUT', body: input });
}

/** POST /api/terminals/{id}/authorization — autoriza o desautoriza. */
export function setTerminalAuthorization(id: number, authorized: boolean): Promise<void> {
  return apiRequest<void>(`/terminals/${id}/authorization`, {
    method: 'POST',
    body: { authorized },
  });
}

/** DELETE /api/terminals/{id} — 204 sin contenido. */
export function deleteTerminal(id: number): Promise<void> {
  return apiRequest<void>(`/terminals/${id}`, { method: 'DELETE' });
}
