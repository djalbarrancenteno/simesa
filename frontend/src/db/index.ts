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
 *
 * Sin dependencias externas: wrappers propios sobre la API IndexedDB.
 * NOTA: la sincronización de comandas pertenece al Módulo 3; aquí solo se
 * establece la base de datos y los helpers de upsert/consulta.
 */
import type { AreaType, Role } from '../api/types';

export const DB_NAME = 'simesa-db';
export const DB_VERSION = 1;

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


