import { getSessionRequest, loginRequest, logoutRequest } from '../api/auth';
import type { LoginResponse, Role, SessionResponse, SessionUser } from '../api/types';
import { clearToken, getToken, setToken } from './token';

/** Etiquetas en español de los roles (RBAC, RF-02). */
export const ROLE_LABELS: Record<Role, string> = {
  admin: 'Administrador',
  waiter: 'Mesonero',
  kitchen: 'Cocina/Barra',
  cashier: 'Cajero',
};

const SESSION_KEY = 'simesa.session';

interface StoredSession {
  user: SessionUser;
  /** ISO 8601 UTC de expiración del token (12 h). */
  expiresAt?: string;
}

let currentUser: SessionUser | null = null;

function readStoredSession(): StoredSession | null {
  try {
    const raw = window.sessionStorage.getItem(SESSION_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as StoredSession;
    if (!parsed || typeof parsed !== 'object' || !parsed.user) return null;
    return parsed;
  } catch {
    return null;
  }
}

function writeStoredSession(user: SessionUser, expiresAt?: string): void {
  try {
    const previous = readStoredSession();
    const session: StoredSession = { user, expiresAt: expiresAt ?? previous?.expiresAt };
    window.sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
  } catch {
    /* Sin almacenamiento persistente: la sesión vive en memoria. */
  }
}

/** Usuario en sesión (memoria) o null si no hay sesión válida. */
export function getCurrentUser(): SessionUser | null {
  return currentUser;
}

/** Guarda el usuario en memoria y en sessionStorage. */
export function setCurrentUser(user: SessionUser, expiresAt?: string): void {
  currentUser = user;
  writeStoredSession(user, expiresAt);
}

/**
 * Restaura la sesión desde sessionStorage (token + usuario + caducidad).
 * Devuelve false si no hay token, hay datos corruptos o el token ya expiró.
 */
export function restoreSession(): boolean {
  if (!getToken()) {
    clearSession();
    return false;
  }
  const stored = readStoredSession();
  if (!stored) return false;
  if (stored.expiresAt && Date.parse(stored.expiresAt) <= Date.now()) {
    clearSession();
    return false;
  }
  currentUser = stored.user;
  return true;
}

/** Elimina token, usuario en memoria y sesión almacenada. */
export function clearSession(): void {
  currentUser = null;
  clearToken();
  try {
    window.sessionStorage.removeItem(SESSION_KEY);
  } catch {
    /* Nada que limpiar. */
  }
}

/** POST /auth/login: guarda token (12 h) y usuario. */
export async function performLogin(username: string, password: string): Promise<SessionUser> {
  const response: LoginResponse = await loginRequest(username, password);
  setToken(response.token);
  setCurrentUser(response.user, response.expiresAt);
  return response.user;
}

/** GET /auth/session: refresca el usuario y devuelve las comandas abiertas. */
export function fetchSession(): Promise<SessionResponse> {
  return getSessionRequest();
}

/**
 * POST /auth/logout con validación previa del servidor (RF-05).
 * Solo limpia el token local cuando el backend confirma el cierre (200).
 * Si responde 409 (comandas abiertas/por cobrar o turno de caja sin cerrar)
 * lanza el error SIN limpiar la sesión: el usuario debe concluir primero.
 * En fallos de red limpia localmente (dispositivos compartidos).
 */
export async function performLogout(): Promise<void> {
  await logoutRequest();
  clearSession();
}

/** Cierra la sesión localmente sin consultar al servidor. */
export function performLocalLogout(): void {
  clearSession();
}
