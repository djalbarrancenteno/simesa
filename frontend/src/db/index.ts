/**
 * Capa de acceso a IndexedDB de SIMESA (CH-M01-01, parte cliente).
 *
 * Base `simesa-db` con stores espejo del esquema offline del Módulo 1
 * (docs/specs/diccionario_datos.md §2) y control de sincronización por
 * estampas de tiempo UTC (RNF-01 / RNF-09):
 *
 *  - `roles`, `users`, `terminals`: espejo de las tablas del backend.
 *    Los registros almacenan `createdAt`/`updatedAt` en **epoch ms UTC**.
 *  - `sync_meta`: por store, último `syncedAt` en epoch ms UTC.
 *  - `user_terminals`: asignaciones de terminales a usuarios (para modo offline).
 *  - Módulo 2: espejos de catálogo e inventario (`categories`…`purchase_details`).
 *  - Módulo 3 (CH-M03-08): espejos de `sectors` y `tables`, y cola de comandas
 *    offline en `orders` con clave `clientUuid` y `syncStatus` por registro.
 *  - Módulo 4 (CH-M04): espejo de `preparation_areas`, caché de la cola KDS y
 *    cola de acciones de despacho pendientes.
 *  - Módulo 5: caché SOLO LECTURA de caja (`system_config` fila única id=1,
 *    `cash_shifts` turno activo, `invoices_cache` historial) para resiliencia
 *    ante microcortes; la emisión fiscal exige conexión (caja 100 % online).
 *
 * Sin dependencias externas: wrappers propios sobre la API IndexedDB.
 */
import type {
  AreaType,
  CashShiftDto,
  InvoiceDto,
  ItemStatus,
  KdsQueueOrderDto,
  OrderStatus,
  PreparationAreaDto,
  Role,
  SyncStatus,
  SystemConfigDto,
  TableStatus,
} from '../api/types';

export const DB_NAME = 'simesa-db';
export const DB_VERSION = 4;

export const STORE_ROLES = 'roles';
export const STORE_USERS = 'users';
export const STORE_TERMINALS = 'terminals';
export const STORE_SYNC_META = 'sync_meta';
export const STORE_USER_TERMINALS = 'user_terminals'; // CH-M01-01: asignaciones usuario→terminal

/* ---------------------- Módulo 2: Catálogo e Inventario ---------------------- */
export const STORE_CATEGORIES = 'categories';
export const STORE_PRODUCTS = 'products';
export const STORE_SUPPLIES = 'supplies';
export const STORE_PROMOTIONS = 'promotions';
export const STORE_INVENTORY_ADJUSTMENTS = 'inventory_adjustments';
export const STORE_PURCHASE_INVOICES = 'purchase_invoices';
export const STORE_PURCHASE_DETAILS = 'purchase_details';

/* ---------------------- Módulo 3: Salón y comandas offline ---------------------- */
export const STORE_SECTORS = 'sectors';
export const STORE_TABLES = 'tables';
/** Cola de sincronización offline: comandas con clave `clientUuid` (CH-M03-08). */
export const STORE_ORDERS = 'orders';

/* ---------------------- Módulo 4: Despacho KDS ---------------------- */
export const STORE_PREPARATION_AREAS = 'preparation_areas';
/** Caché de la última cola KDS conocida, por filtro de área ('ALL' = sin filtro). */
export const STORE_KDS_QUEUE_CACHE = 'kds_queue_cache';
/** Acciones KDS encoladas mientras no hay conexión (PATCH mínimo `{ status }`). */
export const STORE_KDS_PENDING_ACTIONS = 'kds_pending_actions';

/* ---------------------- Módulo 5: caché de caja (solo lectura) ---------------------- */
/** Fila única de parámetros fiscales y tasa BCV (siempre con id: 1). */
export const STORE_SYSTEM_CONFIG = 'system_config';
/** Último turno de caja activo conocido (solo el OPEN más reciente). */
export const STORE_CASH_SHIFTS = 'cash_shifts';
/** Historial de facturas cacheado para resiliencia ante microcortes. */
export const STORE_INVOICES_CACHE = 'invoices_cache';

/** Última sincronización de un store (epoch ms UTC). */
export interface SyncMeta {
  store: string;
  syncedAt: number;
}

/** Espejo local de `roles`. */
export interface RoleRecord {
  id: number;
  name: Role;
  description: string | null;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `users`. */
export interface UserRecord {
  id: number;
  username: string;
  fullName: string;
  role: Role;
  active: boolean;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `terminals`. */
export interface TerminalRecord {
  id: number;
  code: string;
  name: string;
  areaType: AreaType;
  authorized: boolean;
  active: boolean;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `categories`. */
export interface CategoryRecord {
  id: number;
  name: string;
  description: string | null;
  isActive: boolean;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `products`. */
export interface ProductSimpleRecord {
  id: number;
  categoryId: number;
  name: string;
  description: string | null;
  basePrice: number;
  stockCurrent: number;
  isActive: boolean;
  destinationArea: string;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `supplies`. */
export interface SupplyRecord {
  id: number;
  code: string;
  name: string;
  unitBase: string;
  unitPurchase: string;
  conversionFactor: number;
  unitCost: number;
  stockCurrent: number;
  minStock: number;
  isActive: boolean;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `promotions`. */
export interface PromotionRecord {
  id: number;
  name: string;
  targetType: string;
  targetId: number;
  discountType: string;
  discountValue: number;
  startDate: string;
  endDate: string;
  daysOfWeek: string;
  timeStart: string;
  timeEnd: string;
  isActive: boolean;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `inventory_adjustments`. */
export interface InventoryAdjustmentRecord {
  id: number;
  supplyId: number;
  userId: number;
  adjustmentType: string;
  quantity: number;
  reason: string;
  createdAt: number;
  updatedAt?: number;
}

/** Asignación de un terminal a un usuario (espejo ligero). */
export interface UserTerminalAssignment {
  id: number; // auto‑incremental o ID del terminal
  userId: number;
  terminalId: number;
  assignedAt: number;
  areaType: AreaType;
}

export interface SupplierRecord {
  id: number;
  taxId: string;
  name: string;
  phone: string;
  email: string;
  address: string;
  isActive: boolean;
  createdAt: number;
  updatedAt?: number;
}

export interface PurchaseInvoiceRecord {
  id: number;
  supplierId: number;
  invoiceNumber: string;
  emissionDate: string;
  totalAmount: number;
  userId: number;
  createdAt: number;
  updatedAt: string;
}

/* ---------------------- Módulo 3: registros de salón y comandas ---------------------- */

/** Espejo local de `sectors` (RF-11). */
export interface SectorRecord {
  id: number;
  name: string;
  tablesCount: number;
  createdAt: number;
  updatedAt?: number;
}

/** Espejo local de `tables` (RF-11, RF-12). */
export interface DiningTableRecord {
  id: number;
  sectorId: number;
  sectorName: string;
  numberIdentifier: string;
  capacity: number;
  status: TableStatus;
  statusLabel: string;
  isActive: boolean;
  activeOrderId: number | null;
  createdAt: number;
  updatedAt?: number;
}

/** Modificador embebido en un ítem de comanda offline (RF-16). */
export interface OfflineModifierRecord {
  modifierName: string;
  additionalCost: number;
}

/** Ítem embebido en una comanda offline, identificado por `clientUuid`. */
export interface OfflineOrderItemRecord {
  clientUuid: string;
  productId: number;
  quantity: number;
  unitPrice: number;
  status: ItemStatus;
  destinationArea: string | null;
  notes: string | null;
  modifiers: OfflineModifierRecord[];
  /** epoch ms UTC de la última modificación local del ítem. */
  updatedAt: number;
}

/**
 * Comanda offline (store `orders`, clave `clientUuid`): espejo y cola de
 * sincronización. `syncStatus = 'PENDING'` marca las comandas encoladas.
 */
export interface OfflineOrderRecord {
  clientUuid: string;
  /** Id en el servidor una vez sincronizada; null si aún no existe. */
  serverId: number | null;
  tableId: number;
  userId: number;
  dinersCount: number;
  clientName: string | null;
  clientTaxId: string | null;
  status: OrderStatus;
  items: OfflineOrderItemRecord[];
  /** epoch ms UTC de la última modificación local (comparación LWW). */
  updatedAt: number;
  createdAt: number;
  /** epoch ms UTC de entrada en la cola (orden FIFO del volcado). */
  queuedAt: number;
  syncStatus: SyncStatus;
  lastConflictMessage: string | null;
}

/* ---------------------- Módulo 4: registros de despacho ---------------------- */

/** Espejo local de `preparation_areas` (RF-18). */
export interface PreparationAreaRecord {
  id: number;
  name: string;
  description: string | null;
  isActive: boolean;
  categoriesCount: number;
  createdAt: number;
  updatedAt?: number;
}

/** Caché de la última cola KDS conocida para un filtro de área (resiliencia LAN). */
export interface KdsQueueCacheRecord {
  /** Nombre exacto del área o 'ALL' cuando la cola no se filtró. */
  area: string;
  orders: KdsQueueOrderDto[];
  /** epoch ms UTC del instante en que se guardó. */
  cachedAt: number;
}

/** Acción KDS pendiente de aplicar cuando vuelva la conexión (RFC FIFO por `queuedAt`). */
export interface KdsPendingActionRecord {
  id?: number;
  orderId: number;
  itemId: number;
  status: 'PREPARING' | 'READY' | 'DELIVERED';
  /** epoch ms UTC de entrada en la cola (orden FIFO del volcado). */
  queuedAt: number;
}

/* ---------------------- Módulo 5: registros de caché de caja ---------------------- */

/** Fila única de configuración cacheada (se persiste SIEMPRE con `id: 1`). */
export interface SystemConfigCacheRecord extends SystemConfigDto {
  id: number;
  /** epoch ms UTC del instante en que se guardó. */
  cachedAt: number;
}

/** Turno de caja activo cacheado (DTO del backend tal cual). */
export type CashShiftCacheRecord = CashShiftDto;

/** Factura cacheada (DTO del backend tal cual). */
export type InvoiceCacheRecord = InvoiceDto;

/* --------------------------- Conexión / upgrade ------------------------- */

let dbPromise: Promise<IDBDatabase> | null = null;

export function openDb(): Promise<IDBDatabase> {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise<IDBDatabase>((resolve, reject) => {
    if (!('indexedDB' in window)) {
      reject(new Error('IndexedDB no está disponible en este navegador.'));
      return;
    }
    const request = window.indexedDB.open(DB_NAME, DB_VERSION);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE_ROLES)) {
        db.createObjectStore(STORE_ROLES, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_USERS)) {
        db.createObjectStore(STORE_USERS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_TERMINALS)) {
        db.createObjectStore(STORE_TERMINALS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_SYNC_META)) {
        db.createObjectStore(STORE_SYNC_META, { keyPath: 'store' });
      }
      // CH-M01-01: store nueva para asignaciones usuario‑terminal
      if (!db.objectStoreNames.contains(STORE_USER_TERMINALS)) {
        db.createObjectStore(STORE_USER_TERMINALS, { keyPath: 'id' });
      }
      // Módulo 2: espejos de catálogo e inventario.
      if (!db.objectStoreNames.contains(STORE_CATEGORIES)) {
        db.createObjectStore(STORE_CATEGORIES, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_PRODUCTS)) {
        db.createObjectStore(STORE_PRODUCTS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_SUPPLIES)) {
        db.createObjectStore(STORE_SUPPLIES, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_PROMOTIONS)) {
        db.createObjectStore(STORE_PROMOTIONS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_INVENTORY_ADJUSTMENTS)) {
        db.createObjectStore(STORE_INVENTORY_ADJUSTMENTS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_PURCHASE_INVOICES)) {
        db.createObjectStore(STORE_PURCHASE_INVOICES, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_PURCHASE_DETAILS)) {
        db.createObjectStore(STORE_PURCHASE_DETAILS, { keyPath: 'id' });
      }
      // Módulo 3: salón y cola de comandas offline.
      if (!db.objectStoreNames.contains(STORE_SECTORS)) {
        db.createObjectStore(STORE_SECTORS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_TABLES)) {
        db.createObjectStore(STORE_TABLES, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_ORDERS)) {
        db.createObjectStore(STORE_ORDERS, { keyPath: 'clientUuid' });
      }
      // Módulo 4: despacho KDS (áreas, caché de cola y acciones pendientes).
      if (!db.objectStoreNames.contains(STORE_PREPARATION_AREAS)) {
        db.createObjectStore(STORE_PREPARATION_AREAS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_KDS_QUEUE_CACHE)) {
        db.createObjectStore(STORE_KDS_QUEUE_CACHE, { keyPath: 'area' });
      }
      if (!db.objectStoreNames.contains(STORE_KDS_PENDING_ACTIONS)) {
        db.createObjectStore(STORE_KDS_PENDING_ACTIONS, { keyPath: 'id', autoIncrement: true });
      }
      // Módulo 5: caché de solo lectura para caja (config, turno activo, facturas).
      if (!db.objectStoreNames.contains(STORE_SYSTEM_CONFIG)) {
        db.createObjectStore(STORE_SYSTEM_CONFIG, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_CASH_SHIFTS)) {
        db.createObjectStore(STORE_CASH_SHIFTS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_INVOICES_CACHE)) {
        db.createObjectStore(STORE_INVOICES_CACHE, { keyPath: 'id' });
      }
    };
    request.onsuccess = () => {
      const db = request.result;
      db.onversionchange = () => {
        db.close();
        dbPromise = null;
      };
      resolve(db);
    };
    request.onerror = () => reject(request.error ?? new Error('No se pudo abrir la base local.'));
    request.onblocked = () => reject(new Error('La base local está bloqueada por otra pestaña.'));
  });
  return dbPromise;
}

/* ------------------------------ Utilidades ------------------------------ */

function requestToPromise<T>(request: IDBRequest<T>): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

function txDone(transaction: IDBTransaction): Promise<void> {
  return new Promise<void>((resolve, reject) => {
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error ?? new Error('Transacción abortada.'));
  });
}

/** Normaliza cualquier valor de fecha a epoch ms UTC. */
export function toUtcMs(value: unknown, fallback: number = Date.now()): number {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (typeof value === 'string') {
    const parsed = Date.parse(value);
    if (!Number.isNaN(parsed)) return parsed;
  }
  return fallback;
}

/** Aplica `createdAt`/`updatedAt` en UTC a un registro entrante. */
function withUtcTimestamps<T extends { id: number }>(
  record: T,
  nowUtcMs: number,
  previousCreatedAt?: unknown,
): T & { createdAt: number; updatedAt: number } {
  const source = record as T & { createdAt?: unknown };
  return {
    ...record,
    createdAt: toUtcMs(source.createdAt ?? previousCreatedAt, nowUtcMs),
    updatedAt: nowUtcMs,
  };
}

/* ---------------------------- CRUD --------------------------------- */

/**
 * Upsert con marcas de tiempo UTC: conserva el `createdAt` original si el
 * registro ya existía y actualiza `updatedAt`.
 */
export async function upsertRecord<T extends { id: number }>(
  storeName: string,
  record: T,
  nowUtcMs: number = Date.now(),
): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(storeName, 'readwrite');
  const store = transaction.objectStore(storeName);
  await new Promise<void>((resolve, reject) => {
    const get = store.get(record.id);
    get.onsuccess = () => {
      const previous = get.result as { createdAt?: unknown } | undefined;
      store.put(withUtcTimestamps(record, nowUtcMs, previous?.createdAt));
      resolve();
    };
    get.onerror = () => reject(get.error);
  });
  await txDone(transaction);
}

/** Inserta o actualiza varios registros en una sola transacción. */
export async function upsertMany<T extends { id: number }>(
  storeName: string,
  records: readonly T[],
  nowUtcMs: number = Date.now(),
): Promise<void> {
  if (records.length === 0) return;
  const db = await openDb();
  const transaction = db.transaction(storeName, 'readwrite');
  const store = transaction.objectStore(storeName);
  for (const record of records) store.put(withUtcTimestamps(record, nowUtcMs));
  await txDone(transaction);
}

/**
 * Reemplaza todo el contenido del store (el backend es la fuente de verdad
 * de una lista remota) y devuelve los registros normalizados.
 */
export async function replaceAll<T extends { id: number }>(
  storeName: string,
  records: readonly T[],
  nowUtcMs: number = Date.now(),
): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(storeName, 'readwrite');
  const store = transaction.objectStore(storeName);
  store.clear();
  for (const record of records) store.put(withUtcTimestamps(record, nowUtcMs));
  await txDone(transaction);
}

export async function getAll<T>(storeName: string): Promise<T[]> {
  const db = await openDb();
  const transaction = db.transaction(storeName, 'readonly');
  return requestToPromise(transaction.objectStore(storeName).getAll() as IDBRequest<T[]>);
}

export async function getRecord<T>(storeName: string, key: IDBValidKey): Promise<T | undefined> {
  const db = await openDb();
  const transaction = db.transaction(storeName, 'readonly');
  return requestToPromise(transaction.objectStore(storeName).get(key) as IDBRequest<T | undefined>);
}

/* ---------------------------- sync_meta -------------------------------- */

/** Registra el último `syncedAt` (epoch ms UTC) de un store. */
export async function markSynced(storeName: string, atUtcMs: number = Date.now()): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_SYNC_META, 'readwrite');
  transaction.objectStore(STORE_SYNC_META).put({ store: storeName, syncedAt: atUtcMs } satisfies SyncMeta);
  await txDone(transaction);
}

/** Última sincronización registrada de un store, si existe. */
export async function getSyncMeta(storeName: string): Promise<SyncMeta | undefined> {
  const db = await openDb();
  const transaction = db.transaction(STORE_SYNC_META, 'readonly');
  return requestToPromise(
    transaction.objectStore(STORE_SYNC_META).get(storeName) as IDBRequest<SyncMeta | undefined>,
  );
}

/* ------------------------- Semilla de roles ----------------------------- */

/**
 * Catálogo estático de roles del Módulo 1 (diccionario §2.1). El contrato
 * API congelado no expone un endpoint GET /roles, por lo que el espejo local
 * se siembra con los cuatro roles conocidos. Los `id` son locales y de
 * referencia; la lógica de RBAC usa el campo `role` (string) de la sesión.
 */
const ROLE_CATALOG: readonly Omit<RoleRecord, 'createdAt' | 'updatedAt'>[] = [
  { id: 1, name: 'admin', description: 'Administrador del sistema: gestiona usuarios, terminales y parámetros.' },
  { id: 2, name: 'waiter', description: 'Mesonero: atención en salón y captura de comandas.' },
  { id: 3, name: 'kitchen', description: 'Cocina/Barra: despacho y preparación de pedidos (KDS).' },
  { id: 4, name: 'cashier', description: 'Cajero: turnos, cobros y facturación.' },
];

/** Siembra el store `roles` solo si está vacío (idempotente). */
export async function seedRolesIfEmpty(): Promise<void> {
  const existing = await getAll<RoleRecord>(STORE_ROLES);
  if (existing.length > 0) return;
  const nowUtcMs = Date.now();
  const db = await openDb();
  const transaction = db.transaction([STORE_ROLES, STORE_SYNC_META], 'readwrite');
  const store = transaction.objectStore(STORE_ROLES);
  for (const role of ROLE_CATALOG) store.put(withUtcTimestamps(role, nowUtcMs));
  transaction.objectStore(STORE_SYNC_META).put(
    { store: STORE_ROLES, syncedAt: nowUtcMs } satisfies SyncMeta,
  );
  await txDone(transaction);
}

/* ------------------------- Asignaciones usuario‑terminal ------------------------- */

/** Siembra asignaciones de ejemplo si el store está vacío (idempotente). */
export async function seedUserTerminalAssignmentsIfEmpty(): Promise<void> {
  const existing = await getAll<UserTerminalAssignment>(STORE_USER_TERMINALS);
  if (existing.length > 0) return;
  const nowUtcMs = Date.now();
  const db = await openDb();
  const defaultAssignments: readonly UserTerminalAssignment[] = [
    { id: 1, userId: 1, terminalId: 1, assignedAt: nowUtcMs, areaType: 'Sala' },
    { id: 2, userId: 1, terminalId: 2, assignedAt: nowUtcMs, areaType: 'Cocina' },
  ];
  const transaction = db.transaction([STORE_USER_TERMINALS, STORE_SYNC_META], 'readwrite');
  const store = transaction.objectStore(STORE_USER_TERMINALS);
  for (const assignment of defaultAssignments) store.put(assignment);
  transaction.objectStore(STORE_SYNC_META).put(
    { store: STORE_USER_TERMINALS, syncedAt: nowUtcMs } satisfies SyncMeta,
  );
  await txDone(transaction);
}

/* ---------------------- Módulo 3: sectores, mesas y cola de comandas ---------------------- */

/** Guarda o actualiza una comanda offline completa (clave `clientUuid`). */
export async function upsertOfflineOrder(record: OfflineOrderRecord): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_ORDERS, 'readwrite');
  transaction.objectStore(STORE_ORDERS).put(record);
  await txDone(transaction);
}

/** Obtiene una comanda offline por su `clientUuid`. */
export async function getOfflineOrder(clientUuid: string): Promise<OfflineOrderRecord | undefined> {
  const db = await openDb();
  const transaction = db.transaction(STORE_ORDERS, 'readonly');
  return requestToPromise(
    transaction.objectStore(STORE_ORDERS).get(clientUuid) as IDBRequest<OfflineOrderRecord | undefined>,
  );
}

/** Todas las comandas locales (espejos sincronizados y cola pendiente). */
export async function listOfflineOrders(): Promise<OfflineOrderRecord[]> {
  return getAll<OfflineOrderRecord>(STORE_ORDERS);
}

/** Comandas en cola (syncStatus = 'PENDING') en orden FIFO por `queuedAt`. */
export async function listPendingSyncOrders(): Promise<OfflineOrderRecord[]> {
  const records = await listOfflineOrders();
  return records
    .filter((record) => record.syncStatus === 'PENDING')
    .sort((a, b) => a.queuedAt - b.queuedAt);
}

/** Comanda pendiente de una mesa (para retomar el trabajo sin conexión). */
export async function findPendingOrderByTable(tableId: number): Promise<OfflineOrderRecord | undefined> {
  const pending = await listPendingSyncOrders();
  return pending.find((record) => record.tableId === tableId);
}

/** Marca una comanda como sincronizada y registra su id del servidor. */
export async function markOfflineOrderSynced(clientUuid: string, serverId: number | null): Promise<void> {
  const record = await getOfflineOrder(clientUuid);
  if (!record) return;
  record.syncStatus = 'SYNCED';
  record.serverId = serverId;
  record.lastConflictMessage = null;
  await upsertOfflineOrder(record);
}

/** Marca una comanda como conflictiva conservándola fuera de la cola. */
export async function markOfflineOrderConflict(clientUuid: string, message: string): Promise<void> {
  const record = await getOfflineOrder(clientUuid);
  if (!record) return;
  record.syncStatus = 'CONFLICT';
  record.lastConflictMessage = message;
  await upsertOfflineOrder(record);
}

/** Elimina una comanda local (tras resolverse o descartarse). */
export async function deleteOfflineOrder(clientUuid: string): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_ORDERS, 'readwrite');
  transaction.objectStore(STORE_ORDERS).delete(clientUuid);
  await txDone(transaction);
}

/* ---------------------- Módulo 4: áreas, caché KDS y cola de acciones ---------------------- */

/** Guarda el espejo completo de áreas de preparación (reemplazo total; fuente: backend). */
export async function savePreparationAreas(areas: PreparationAreaDto[]): Promise<void> {
  await replaceAll(STORE_PREPARATION_AREAS, areas.map((area) => ({
    id: area.id,
    name: area.name,
    description: area.description,
    isActive: area.isActive,
    categoriesCount: area.categoriesCount,
    createdAt: area.createdAt,
  })));
  await markSynced(STORE_PREPARATION_AREAS);
}

/** Guarda la última cola KDS conocida para un filtro de área (upsert por `area`). */
export async function saveKdsQueueCache(area: string, orders: KdsQueueOrderDto[]): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_KDS_QUEUE_CACHE, 'readwrite');
  transaction.objectStore(STORE_KDS_QUEUE_CACHE)
    .put({ area, orders, cachedAt: Date.now() } satisfies KdsQueueCacheRecord);
  await txDone(transaction);
}

/** Última cola KDS cacheada para un filtro de área, si existe. */
export async function getKdsQueueCache(area: string): Promise<KdsQueueCacheRecord | undefined> {
  const db = await openDb();
  const transaction = db.transaction(STORE_KDS_QUEUE_CACHE, 'readonly');
  return requestToPromise(
    transaction.objectStore(STORE_KDS_QUEUE_CACHE).get(area) as IDBRequest<KdsQueueCacheRecord | undefined>,
  );
}

/** Encola una acción KDS para reintentarla cuando vuelva la conexión. */
export async function enqueueKdsAction(record: KdsPendingActionRecord): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_KDS_PENDING_ACTIONS, 'readwrite');
  transaction.objectStore(STORE_KDS_PENDING_ACTIONS).put(record);
  await txDone(transaction);
}

/** Acciones KDS pendientes en orden FIFO por `queuedAt`. */
export async function listKdsPendingActions(): Promise<KdsPendingActionRecord[]> {
  const records = await getAll<KdsPendingActionRecord>(STORE_KDS_PENDING_ACTIONS);
  return records.sort((a, b) => a.queuedAt - b.queuedAt);
}

/** Elimina una acción KDS de la cola (tras aplicarse o descartarse). */
export async function deleteKdsAction(id: number): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_KDS_PENDING_ACTIONS, 'readwrite');
  transaction.objectStore(STORE_KDS_PENDING_ACTIONS).delete(id);
  await txDone(transaction);
}

/* ---------------------- Módulo 5: caché de caja (solo lectura) ---------------------- */

/**
 * Persiste la configuración fiscal como fila única `id: 1`. Se usa `put` directo
 * (sin `withUtcTimestamps`) para no contaminar los DTOs del backend con marcas
 * locales: la caché solo sirve para re-lectura en microcortes.
 */
export async function saveSystemConfigCache(config: SystemConfigDto): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_SYSTEM_CONFIG, 'readwrite');
  transaction.objectStore(STORE_SYSTEM_CONFIG).put(
    { ...config, id: 1, cachedAt: Date.now() } satisfies SystemConfigCacheRecord,
  );
  await txDone(transaction);
}

/** Configuración fiscal cacheada, si existe. */
export async function getSystemConfigCache(): Promise<SystemConfigCacheRecord | undefined> {
  return getRecord<SystemConfigCacheRecord>(STORE_SYSTEM_CONFIG, 1);
}

/**
 * Guarda el turno activo del usuario (solo si `status === 'OPEN'`): el store
 * mantiene siempre un único registro (clear + put) para no cachear turnos vencidos.
 */
export async function saveActiveCashShiftCache(shift: CashShiftDto): Promise<void> {
  if (shift.status !== 'OPEN') return;
  const db = await openDb();
  const transaction = db.transaction(STORE_CASH_SHIFTS, 'readwrite');
  const store = transaction.objectStore(STORE_CASH_SHIFTS);
  store.clear();
  store.put(shift satisfies CashShiftCacheRecord);
  await txDone(transaction);
}

/**
 * Último turno activo cacheado (el OPEN más reciente), si existe.
 * Aislamiento por operador (hallazgo B-1): cuando se pasa `userId` solo se
 * resuelven turnos de ESE usuario, para que en una tablet compartida un cajero
 * que inicie sesión durante un microcorte no vea el resumen financiero del
 * turno cacheado del operador anterior.
 */
export async function getActiveCashShiftCache(userId?: number): Promise<CashShiftDto | undefined> {
  const records = await getAll<CashShiftDto>(STORE_CASH_SHIFTS);
  const open = records
    .filter((record) => record.status === 'OPEN' && (userId === undefined || record.userId === userId))
    .sort((a, b) => Date.parse(b.openedAt) - Date.parse(a.openedAt));
  return open[0];
}

/** Reemplaza el historial de facturas cacheado (fuente: backend). */
export async function saveInvoicesCache(invoices: InvoiceDto[]): Promise<void> {
  const db = await openDb();
  const transaction = db.transaction(STORE_INVOICES_CACHE, 'readwrite');
  const store = transaction.objectStore(STORE_INVOICES_CACHE);
  store.clear();
  for (const invoice of invoices) store.put(invoice satisfies InvoiceCacheRecord);
  await txDone(transaction);
}

/** Historial de facturas cacheado (resiliencia ante microcortes). */
export async function listInvoicesCache(): Promise<InvoiceDto[]> {
  return getAll<InvoiceDto>(STORE_INVOICES_CACHE);
}
