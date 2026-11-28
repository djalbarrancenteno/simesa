import './style.css';

import { getSessionRequest } from './api/auth';
import { ApiError } from './api/http';
import { clearSession, restoreSession, setCurrentUser } from './auth/session';
import { seedRolesIfEmpty } from './db/index';
import { startRouter } from './router/index';
import { startHeartbeat, stopHeartbeat } from './terminals/heartbeat';
import { toast, updateNetworkIndicators } from './ui/dom';

const appRoot = document.querySelector<HTMLDivElement>('#app');
if (!appRoot) throw new Error('No se encontró el contenedor #app.');

/* ------------------------ Service Worker (PWA) -------------------------- */

function registerServiceWorker(): void {
  if (!('serviceWorker' in window.navigator)) return;
  window.addEventListener('load', () => {
    window.navigator.serviceWorker
      .register('/sw.js')
      .then((registration) => {
        console.info('Service Worker de SIMESA registrado.');

        // Escuchar `updatefound` para notificar cuando haya una nueva versión
        // lista para tomar control.
        registration?.installing?.addEventListener('statechange', () => {
          if (registration.installing?.state === 'installed') {
            if (navigator.serviceWorker.controller) {
              console.info('Nueva versión de la aplicación instalada y lista.');
            } else {
              console.info('Versión instalada para uso sin conexión.');
            }
          }
        });
      })
      .catch((error: unknown) => {
        console.warn('No se pudo registrar el Service Worker:', error);
      });
  });
}

/* ------------------------- Indicador de red ----------------------------- */

function bindNetworkEvents(): void {
  window.addEventListener('online', () => {
    updateNetworkIndicators();
    toast('Conexión restablecida.', 'success');
  });
  window.addEventListener('offline', () => {
    updateNetworkIndicators();
    toast('Sin conexión: la app trabajará con los datos guardados.', 'info');
  });
}

/* --------------------- Expiración de la sesión -------------------------- */

function bindSessionEvents(): void {
  window.addEventListener('simesa:session-expired', () => {
    clearSession();
    stopHeartbeat();
    toast('Su sesión expiró. Inicie sesión nuevamente.', 'error');
    if (window.location.hash !== '#/login') window.location.hash = '#/login';
  });
}

/* --------------------------- Arranque ----------------------------------- */

async function bootstrap(): Promise<void> {
  registerServiceWorker();
  bindNetworkEvents();
  bindSessionEvents();

  // Espejo local del catálogo de roles (idempotente).
  try {
    await seedRolesIfEmpty();
  } catch (error) {
    console.warn('No se pudo inicializar la base local:', error);
  }

  // Restaura token + usuario desde sessionStorage (ver auth/token.ts).
  const restored = restoreSession();

  if (restored) {
    // Refresca la sesión contra el servidor para validar el token vigente.
    try {
      const session = await getSessionRequest();
      setCurrentUser(session.user);
    } catch (error) {
      if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
        clearSession();
      }
      // status 0 (sin red): se conserva la sesión local restaurada.
    }
  }

  updateNetworkIndicators();
  // Latido del terminal configurado en este dispositivo (si lo hay).
  startHeartbeat();
  startRouter(appRoot!);
}

void bootstrap();
