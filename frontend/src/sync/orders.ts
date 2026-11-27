/**
 * Cola de sincronización offline de comandas (CH-M03-08, RF-13, RNF-01, RNF-09).
 *
 * Las comandas capturadas sin conexión se guardan en IndexedDB (`orders`,
 * clave `clientUuid`) con `syncStatus = 'PENDING'`. `flushSyncQueue` arma el
 * lote (máx. 50) y lo envía a POST /api/orders/sync; la respuesta se aplica
 * sin asumir éxito: `applied` → SYNCED, `conflicts` → CONFLICT (§6.4).
 */
import { syncOrders } from '../api/orders';
import type { OrderSyncOrderPayload, OrderSyncRequest, OrderSyncResponseDto, StockAlertDto } from '../api/types';
import { listPendingSyncOrders, markOfflineOrderConflict, markOfflineOrderSynced } from '../db';
import type { OfflineOrderRecord } from '../db';

/** Tamaño máximo del lote aceptado por POST /api/orders/sync (§4.7). */
export const SYNC_BATCH_LIMIT = 50;

/** Resumen de una pasada de sincronización para la UI. */
export interface FlushSummary {
  attempted: number;
  applied: string[];
  conflicts: { clientUuid: string; type: string; message: string }[];
  remaining: number;
  stockAlerts: StockAlertDto[];
}

/** Resultado de repartir la respuesta del servidor entre la cola local. */
export interface SyncApplyResult {
  synced: string[];
  conflicted: string[];
  conflictMessages: Record<string, string>;
}

/** Genera un UUID v4 como clave de idempotencia offline (`clientUuid`). */
export function newClientUuid(): string {
  const cryptoObj = globalThis.crypto;
  if (cryptoObj && typeof cryptoObj.randomUUID === 'function') return cryptoObj.randomUUID();
  if (cryptoObj && typeof cryptoObj.getRandomValues === 'function') {
    const bytes = cryptoObj.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Date.now() + Math.floor(Math.random() * 16)) % 16;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}

/** Convierte una comanda offline en payload del lote de sincronización. */
export function toSyncOrderPayload(record: OfflineOrderRecord): OrderSyncOrderPayload {
  return {
    clientUuid: record.clientUuid,
    tableId: record.tableId,
    userId: record.userId,
    dinersCount: record.dinersCount,
    clientName: record.clientName ?? undefined,
    clientTaxId: record.clientTaxId ?? undefined,
    status: record.status,
    updatedAt: new Date(record.updatedAt).toISOString(),
    items: record.items.map((item) => ({
      clientUuid: item.clientUuid,
      productId: item.productId,
      quantity: item.quantity,
      unitPrice: item.unitPrice > 0 ? item.unitPrice : undefined,
      status: item.status,
      destinationArea: item.destinationArea ?? undefined,
      notes: item.notes ?? undefined,
      updatedAt: new Date(item.updatedAt).toISOString(),
      modifiers: item.modifiers.map((modifier) => ({
        modifierName: modifier.modifierName,
        additionalCost: modifier.additionalCost,
      })),
    })),
  };
}

/** Construye el lote (máximo SYNC_BATCH_LIMIT comandas, orden FIFO de la cola). */
export function buildSyncBatch(records: readonly OfflineOrderRecord[], deviceId?: string): OrderSyncRequest {
  return { deviceId, orders: records.slice(0, SYNC_BATCH_LIMIT).map(toSyncOrderPayload) };
}

/** Clasifica los clientUuid de la cola según la respuesta del servidor (función pura). */
export function partitionSyncResponse(
  pending: readonly string[],
  response: OrderSyncResponseDto,
): SyncApplyResult {
  const appliedSet = new Set(response.applied);
  const messagesByUuid = new Map<string, string>();
  for (const conflict of response.conflicts) {
    messagesByUuid.set(conflict.clientUuid, conflict.message);
  }
  const synced: string[] = [];
  const conflicted: string[] = [];
  for (const clientUuid of pending) {
    if (appliedSet.has(clientUuid)) synced.push(clientUuid);
    else if (messagesByUuid.has(clientUuid)) conflicted.push(clientUuid);
  }
  const conflictMessages: Record<string, string> = {};
  for (const [clientUuid, message] of messagesByUuid) conflictMessages[clientUuid] = message;
  return { synced, conflicted, conflictMessages };
}

/**
 * Vuelca la cola: envía hasta 50 comandas PENDING a POST /api/orders/sync y
 * aplica la respuesta (applied → SYNCED; conflicts → CONFLICT). Lanza ApiError
 * si no hay conexión; la UI decide cómo mostrarlo.
 */
export async function flushSyncQueue(deviceId?: string): Promise<FlushSummary> {
  const pending = await listPendingSyncOrders();
  const batch = pending.slice(0, SYNC_BATCH_LIMIT);
  if (batch.length === 0) {
    return { attempted: 0, applied: [], conflicts: [], remaining: 0, stockAlerts: [] };
  }
  const response = await syncOrders(buildSyncBatch(batch, deviceId));
  const batchUuids = batch.map((record) => record.clientUuid);
  const result = partitionSyncResponse(batchUuids, response);
  const serverIds = new Map(response.serverOrders.map((order) => [order.clientUuid, order.id]));
  for (const clientUuid of result.synced) {
    await markOfflineOrderSynced(clientUuid, serverIds.get(clientUuid) ?? null);
  }
  for (const clientUuid of result.conflicted) {
    await markOfflineOrderConflict(clientUuid, result.conflictMessages[clientUuid] ?? 'Conflicto de sincronización');
  }
  const remaining = (await listPendingSyncOrders()).length;
  return {
    attempted: batch.length,
    applied: result.synced,
    conflicts: response.conflicts.map((conflict) => ({
      clientUuid: conflict.clientUuid,
      type: conflict.type,
      message: conflict.message,
    })),
    remaining,
    stockAlerts: response.stockAlerts,
  };
}
