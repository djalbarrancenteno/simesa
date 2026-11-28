import { ApiError } from '../api/http';
import { errorMessage } from '../api/http';
import { alertDialog, confirmDialog } from '../ui/dialog';
import { toast } from '../ui/dom';
import { clearSession, fetchSession, performLogout, performLocalLogout } from './session';

/**
 * Cierre de sesión (RF-05).
 *
 * El backend valida ANTES de confirmar: si el usuario tiene comandas abiertas,
 * por cobrar o un turno de caja abierto, responde 409 con el mensaje que
 * explica qué debe concluirse primero. En ese caso la sesión local se
 * MANTIENE ACTIVA y se muestra la advertencia. Solo con confirmación (200)
 * se limpia el token local y se vuelve al inicio de sesión.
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
        'El sistema le impedirá salir hasta concluir o entregar esas comandas. ¿Desea continuar de todos modos?',
      confirmLabel: 'Continuar',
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
    window.location.hash = '#/login';
  } catch (error) {
    if (error instanceof ApiError && error.status === 409) {
      // Bloqueo del servidor (comandas o turno abierto): la sesión permanece activa.
      await alertDialog({
        title: 'No se puede cerrar sesión todavía',
        message: errorMessage(error),
      });
      return;
    }
    // Sin conexión u otro fallo: se cierra localmente para no dejar la sesión
    // abierta en un dispositivo compartido.
    performLocalLogout();
    toast(`Sesión cerrada localmente. ${errorMessage(error)}`, 'info');
    window.location.hash = '#/login';
  }
}
