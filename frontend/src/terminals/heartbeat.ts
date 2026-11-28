import { sendTerminalHeartbeat } from '../api/terminals';
import { errorMessage } from '../api/http';
import { getCurrentUser } from '../auth/session';
import { toast } from '../ui/dom';

/**
 * Identidad y latido del dispositivo (RF-04).
 *
 * El código de terminal se configura UNA vez por dispositivo y se guarda
 * localmente. Mientras haya sesión activa, se envía un latido autenticado
 * periódico a POST /api/terminals/{code}/heartbeat: es la única vía que marca
 * el terminal como «Conectado» en el sistema. Si el administrador aún no lo
 * autorizó, el servidor responde 403 «El terminal no está autorizado» y se
 * muestra tal cual; 404 «Terminal no encontrado» si el código no existe.
 */

const TERMINAL_CODE_KEY = 'simesa.terminalCode';
const TERMINAL_NAME_KEY = 'simesa.terminalName';
/** Cadencia del latido (ms). */
const HEARTBEAT_INTERVAL_MS = 60000;

let heartbeatTimer: number | null = null;
/** Estado del último latido para no repetir avisos en pantalla. */
let lastStatus: 'ok' | 'error' | null = null;
/** Observadores del estado del terminal (chip del armazón). */
const listeners: Array<(state: TerminalDeviceState) => void> = [];

export interface TerminalDeviceState {
  code: string | null;
  name: string | null;
  status: 'CONNECTED' | 'DISCONNECTED' | 'PENDING';
  lastMessage: string | null;
}

let deviceState: TerminalDeviceState = {
  code: readCode(),
  name: readName(),
  status: 'PENDING',
  lastMessage: null,
};

function readCode(): string | null {
  try {
    return window.localStorage.getItem(TERMINAL_CODE_KEY);
  } catch {
    return null;
  }
}

function readName(): string | null {
  try {
    return window.localStorage.getItem(TERMINAL_NAME_KEY);
  } catch {
    return null;
  }
}

function notify(): void {
  for (const listener of listeners) listener(deviceState);
}

/** Código de terminal configurado en este dispositivo (o null). */
export function getTerminalCode(): string | null {
  return deviceState.code;
}

/** Estado actual del terminal de este dispositivo. */
export function getTerminalState(): TerminalDeviceState {
  return deviceState;
}

/** Suscribe cambios del estado del terminal; devuelve la función de baja. */
export function onTerminalStateChange(listener: (state: TerminalDeviceState) => void): () => void {
  listeners.push(listener);
  listener(deviceState);
  return () => {
    const index = listeners.indexOf(listener);
    if (index >= 0) listeners.splice(index, 1);
  };
}

/**
 * Configura (o borra con `null`) el código de terminal de este dispositivo.
 * Tras configurar, dispara un latido inmediato para validar el registro.
 */
export async function setTerminalCode(code: string | null): Promise<void> {
  try {
    if (code === null) {
      window.localStorage.removeItem(TERMINAL_CODE_KEY);
      window.localStorage.removeItem(TERMINAL_NAME_KEY);
    } else {
      window.localStorage.setItem(TERMINAL_CODE_KEY, code);
    }
  } catch {
    /* Sin almacenamiento: el código vive solo en memoria. */
  }
  deviceState = { ...deviceState, code, name: null, status: 'PENDING', lastMessage: null };
  notify();
  if (code !== null) await heartbeatOnce(true);
}

/** Envía un latido y actualiza el estado local; muestra errores del servidor. */
export async function heartbeatOnce(interactive: boolean): Promise<void> {
  if (!deviceState.code) return;
  if (!getCurrentUser()) return;
  try {
    const terminal = await sendTerminalHeartbeat(deviceState.code);
    deviceState = {
      code: terminal.code,
      name: terminal.name,
      status: terminal.connectionStatus === 'CONNECTED' ? 'CONNECTED' : 'DISCONNECTED',
      lastMessage: null,
    };
    lastStatus = 'ok';
    notify();
    if (interactive) toast(`Terminal «${terminal.name}» conectado al sistema.`, 'success');
  } catch (error) {
    deviceState = { ...deviceState, status: 'DISCONNECTED', lastMessage: errorMessage(error) };
    notify();
    // Los mensajes del servidor (404/403) se muestran tal cual; en cambios de
    // estado se informa una vez en lugar de cada minuto.
    const status = (error as { status?: number }).status ?? 0;
    if (interactive || lastStatus !== 'error' || status === 403 || status === 404) {
      toast(errorMessage(error), 'error');
    }
    lastStatus = 'error';
  }
}

/** Inicia el latido periódico (idempotente); lo detiene si no hay código/sesión. */
export function startHeartbeat(): void {
  stopHeartbeat();
  if (!deviceState.code) return;
  heartbeatTimer = window.setInterval(() => {
    void heartbeatOnce(false);
  }, HEARTBEAT_INTERVAL_MS);
  void heartbeatOnce(false);
}

/** Detiene el latido periódico (cierre de sesión o cambio de configuración). */
export function stopHeartbeat(): void {
  if (heartbeatTimer !== null) {
    window.clearInterval(heartbeatTimer);
    heartbeatTimer = null;
  }
}
