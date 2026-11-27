/**
 * Almacenamiento del token de sesión (JWT, expiración 12 h — CH-M01-03).
 *
 * DECISIÓN DE ALMACENAMIENTO (pendiente de auditoría por @security):
 * se usa `sessionStorage` y NO `localStorage` por estas razones:
 *
 *  1. SIMESA opera en tablets compartidas de sala/cocina/caja; el token debe
 *     desaparecer al cerrar la ventana/pestaña de la PWA para que el siguiente
 *     operador no encuentre una sesión previa sin explotarla.
 *  2. `localStorage` es de larga persistencia y compartido por todo el origen:
 *     un XSS podría leerlo de forma sencilla y la sesión viviría indefinida
 *     hasta que caducara el JWT (12 h).
 *  3. El trade-off aceptado es que, si el SO mata la ventana de la PWA, el
 *     usuario deberá iniciar sesión de nuevo; en un entorno de rotación de
 *     turnos esto se considera un comportamiento deseable.
 *  4. La sesión además valida su caducidad (`expiresAt`) al restaurarse, y el
 *     backend invalida el token al expirar (GET /auth/session con 401).
 *
 * Alternativa evaluada (para considerar en producción con tablets dedicadas
 * de un solo usuario): `localStorage` + borrado proactivo al cumplir las 12 h.
 */
const TOKEN_KEY = 'simesa.token';

export function getToken(): string | null {
  // En entorno de prueba (Node/Vitest sin window), no hay sesión que recuperar
  if (typeof window === 'undefined') return null;
  try {
    return window.sessionStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export function setToken(token: string): void {
  try {
    window.sessionStorage.setItem(TOKEN_KEY, token);
  } catch {
    /* Almacenamiento no disponible: la sesión vivirá solo en memoria. */
  }
}

export function clearToken(): void {
  try {
    window.sessionStorage.removeItem(TOKEN_KEY);
  } catch {
    /* Nada que limpiar. */
  }
}
