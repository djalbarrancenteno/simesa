import { apiRequest } from './http';
import type {
  CreateTerminalRequest,
  TerminalDto,
  UpdateTerminalRequest,
} from './types';

/** GET /api/terminals — lista de terminales registrados. */
export function listTerminals(): Promise<TerminalDto[]> {
  return apiRequest<TerminalDto[]>('/terminals');
}

/** POST /api/terminals — registra un terminal (nace sin autorizar y desconectado). */
export function createTerminal(input: CreateTerminalRequest): Promise<TerminalDto> {
  return apiRequest<TerminalDto>('/terminals', { method: 'POST', body: input });
}

/** PUT /api/terminals/{id} — actualiza nombre y área (el código no es editable). */
export function updateTerminal(id: number, input: UpdateTerminalRequest): Promise<TerminalDto> {
  return apiRequest<TerminalDto>(`/terminals/${id}`, { method: 'PUT', body: input });
}

/** POST /api/terminals/{id}/authorize — habilita o deshabilita un terminal. */
export function setTerminalAuthorization(id: number, authorized: boolean): Promise<TerminalDto> {
  return apiRequest<TerminalDto>(`/terminals/${id}/authorize`, {
    method: 'POST',
    body: { authorized },
  });
}

/**
 * POST /api/terminals/{code}/heartbeat — latido autenticado del dispositivo.
 * 200 marca el terminal como CONNECTED; 404 si el código no existe;
 * 403 si aún no fue autorizado por el administrador.
 */
export function sendTerminalHeartbeat(code: string): Promise<TerminalDto> {
  return apiRequest<TerminalDto>(`/terminals/${encodeURIComponent(code)}/heartbeat`, {
    method: 'POST',
  });
}
