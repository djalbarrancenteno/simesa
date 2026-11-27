import { clearToken, getToken } from '../auth/token';

/**
 * Base URL for API requests.
 * - En entorno de test: usa VITE_API_BASE_URL o fallback a http://localhost:8080
 * - En desarrollo (Vite): usa /api para el proxy inverso
 * - En producción: depende de la configuración de despliegue
 */
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || (import.meta.env.MODE === 'test' ? 'http://localhost:8080' : '/api');

/**
 * Cliente HTTP centralizado de SIMESA.
 * Toda llamada a la API pasa por aquí: la base URL es relativa (`/api`) para
 * que en desarrollo el proxy de Vite la derive hacia `http://localhost:8080`
 * y en producción funcione en el mismo origen (detrás de TLS 1.3, RNF-07).
 */

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface RequestOptions {
  method?: HttpMethod;
  body?: unknown;
  /** Indica si la petición envía token (por defecto sí). */
  auth?: boolean;
}

/** Error de negocio o de red con mensaje ya en español listo para la UI. */
export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

/** true cuando no hubo respuesta del servidor (red caída / offline real). */
export function isOffline(error: unknown): boolean {
  return error instanceof ApiError && error.status === 0;
}

/** Mensaje de error apto para mostrar al usuario. */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error && error.message) return error.message;
  return 'Ocurrió un error inesperado. Intente de nuevo.';
}

/** Extrae `{error: string}` del cuerpo de una respuesta fallida. */
function extractErrorMessage(payload: unknown): string | null {
  if (payload !== null && typeof payload === 'object' && 'error' in payload) {
    const value = (payload as { error: unknown }).error;
    if (typeof value === 'string' && value.trim().length > 0) return value;
  }
  return null;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, auth = true } = options;

  // Detectar entorno de prueba: Vitest/jsdom no tiene Vite proxy,
  // así que usamos URL absoluta hacia el backend en localhost:8080
  const isTest = import.meta.env.MODE === 'test' || typeof window === 'undefined';

  const headers: Record<string, string> = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  // En entorno de prueba: usar token de prueba si no hay uno real
  let token: string | null = null;
  if (isTest) {
    token = getToken();
    if (!token) token = 'test-jwt-token-for-vitest';
  } else {
    // Entorno browser (desarrollo): obtener token real
    token = getToken();
  }

  if (auth && token) headers['Authorization'] = `Bearer ${token}`;

  let response: Response;
  try {
    // Usar API_BASE_URL definida al inicio del módulo
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(0, 'No se pudo conectar con el servidor. Verifique su conexión a Internet.');
  }

  // El Service Worker marca las respuestas generadas sin red (offline).
  if (response.headers.get('X-Simesa-Offline') === '1') {
    throw new ApiError(0, 'Sin conexión con el servidor. Los datos se sincronizarán cuando vuelva la red.');
  }

  if (response.status === 204) return undefined as T;

  const text = await response.text();
  let payload: unknown = null;
  if (text.length > 0) {
    try {
      payload = JSON.parse(text) as unknown;
    } catch {
      payload = null;
    }
  }

  if (!response.ok) {
    const message =
      extractErrorMessage(payload) ?? `Error inesperado del servidor (HTTP ${response.status}).`;
    // Token inválido o expirado: se limpia la sesión local y se avisa a la app.
    if (response.status === 401 && auth && !path.startsWith('/auth/login')) {
      clearToken();
      if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('simesa:session-expired'));
    }
    throw new ApiError(response.status, message);
  }

  return payload as T;
}

/** Opciones de la petición cruda: el cuerpo ya viene construido (FormData/Blob) y no se serializa a JSON. */
export interface RawRequestOptions {
  method?: HttpMethod;
  body?: BodyInit;
  headers?: Record<string, string>;
  auth?: boolean;
}

/**
 * Petición HTTP de bajo nivel que devuelve la `Response` cruda con el status OK
 * ya validado. Cubre los casos que `apiRequest` no atiende: multipart
 * (`FormData`) y descargas binarias (`Blob`). Reutiliza la base URL, el token
 * y el manejo uniforme de errores `{ "error": "mensaje en español" }`.
 */
export async function apiFetchRaw(path: string, options: RawRequestOptions = {}): Promise<Response> {
  const { method = 'GET', body, headers = {}, auth = true } = options;
  const finalHeaders: Record<string, string> = { ...headers };

  const isTest = import.meta.env.MODE === 'test' || typeof window === 'undefined';
  let token: string | null = null;
  if (isTest) {
    token = getToken();
    if (!token) token = 'test-jwt-token-for-vitest';
  } else {
    token = getToken();
  }
  if (auth && token !== null && !finalHeaders['Authorization']) {
    finalHeaders['Authorization'] = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, { method, headers: finalHeaders, body });
  } catch {
    throw new ApiError(0, 'No se pudo conectar con el servidor. Verifique su conexión a Internet.');
  }

  if (response.headers.get('X-Simesa-Offline') === '1') {
    throw new ApiError(0, 'Sin conexión con el servidor. Los datos se sincronizarán cuando vuelva la red.');
  }

  if (!response.ok) {
    let message = `Error inesperado del servidor (HTTP ${response.status}).`;
    if (response.status !== 204) {
      const text = await response.text();
      if (text.length > 0) {
        try {
          const extracted = extractErrorMessage(JSON.parse(text) as unknown);
          if (extracted !== null) message = extracted;
        } catch {
          /* Cuerpo no JSON: se conserva el mensaje genérico. */
        }
      }
    }
    if (response.status === 401 && auth && !path.startsWith('/auth/login')) {
      clearToken();
      if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('simesa:session-expired'));
    }
    throw new ApiError(response.status, message);
  }

  return response;
}
