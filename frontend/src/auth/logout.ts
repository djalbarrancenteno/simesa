import { ApiError, errorMessage } from '../api/http';
import { confirmDialog } from '../ui/dialog';
import { toast } from '../ui/dom';
import { clearSession, fetchSession, performLogout } from './session';

/**
 * Cierre de sesión explícito con validación de comandas abiertas (RF-05).
 *
 * Flujo:
 *  1. GET /api/auth/session → cantidad de comandas abiertas del usuario.
 *  2. Si openOrders > 0 → diálogo de confirmación explícito con el conteo.
 *     Si la validación no fue posible (sin conexión) → diálogo de confirmación
 *     advirtiendo que no se pudo validar.
 *  3. Solo entonces POST /api/auth/logout + limpieza de token y estado.
 */
export async function requestLogout(): Promise<void> {
  let openOrders: number | null = null;
  let validationFailed = false;

  try {
    const session = await fetchSession();
    openOrders = session.openOrders;
  } catch (error) {
    if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
      // Sesión inválida: no hay nada que validar, se cierra localmente.
      clearSession();
      window.location.hash = '#/login';
      return;
    }
    validationFailed = true;
  }

  let confirmed = true;
  if (openOrders !== null && openOrders > 0) {
    confirmed = await confirmDialog({
      title: 'Cerrar sesión',
      message:
        `Tiene ${openOrders} comanda(s) abierta(s) a su nombre. ` +
        'Si cierra sesión, estas comandas permanecerán abiertas en el sistema. ' +
        '¿Desea cerrar sesión de todos modos?',
      confirmLabel: 'Cerrar sesión',
      danger: true,
    });
  } else if (validationFailed) {
    confirmed = await confirmDialog({
      title: 'Cerrar sesión',
      message:
        'No fue posible validar sus comandas abiertas porque no hay conexión ' +
        'con el servidor. ¿Desea cerrar sesión de todos modos?',
      confirmLabel: 'Cerrar sesión',
      danger: true,
    });
  }

  if (!confirmed) return;

  try {
    await performLogout();
    toast('Sesión cerrada correctamente.', 'success');
  } catch (error) {
    // performLogout ya limpió el token local; solo se informa la incidencia.
    toast(`Sesión cerrada localmente. ${errorMessage(error)}`, 'info');
  }

  window.location.hash = '#/login';
}
