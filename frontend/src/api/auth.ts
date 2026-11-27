import { apiRequest } from './http';
import type { LoginResponse, SessionResponse } from './types';

/** POST /api/auth/login — RF-01. */
export function loginRequest(username: string, password: string): Promise<LoginResponse> {
  return apiRequest<LoginResponse>('/auth/login', {
    method: 'POST',
    body: { username, password },
    auth: false,
  });
}

/** GET /api/auth/session — RF-05 (comandas abiertas del usuario). */
export function getSessionRequest(): Promise<SessionResponse> {
  return apiRequest<SessionResponse>('/auth/session');
}

/** POST /api/auth/logout — el cliente elimina el token localmente. */
export function logoutRequest(): Promise<{ message: string }> {
  return apiRequest<{ message: string }>('/auth/logout', { method: 'POST' });
}
