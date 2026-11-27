/**
 * Tipos (DTOs) del contrato API del Módulo 1 de SIMESA.
 * Espejo exacto de los endpoints expuestos por el backend en `/api`.
 * Fuente: docs/specs/diccionario_datos.md §2 y contrato congelado del backend.
 */

/** Roles válidos del sistema (RBAC, RF-02). */
export type Role = 'admin' | 'waiter' | 'kitchen' | 'cashier';

export const ROLES: readonly Role[] = ['admin', 'waiter', 'kitchen', 'cashier'];

/** Usuario autenticado devuelto por login y por GET /auth/session. */
export interface SessionUser {
  id: number;
  username: string;
  fullName: string;
  role: Role;
}

/** Respuesta de POST /auth/login (token con expiración de 12 horas). */
export interface LoginResponse {
  token: string;
  /** ISO 8601 UTC de expiración del token. */
  expiresAt: string;
  user: SessionUser;
}

/** Respuesta de GET /auth/session (RF-05: comandas abiertas del usuario). */
export interface SessionResponse {
  user: SessionUser;
  openOrders: number;
}

/** Registro de usuario listado por GET /users (solo admin). */
export interface UserDto {
  id: number;
  username: string;
  fullName: string;
  role: Role;
  active: boolean;
  /** ISO 8601 UTC. */
  createdAt: string;
}

/** Cuerpo de POST /users. */
export interface CreateUserRequest {
  username: string;
  password: string;
  fullName: string;
  role: Role;
}

/** Cuerpo de PUT /users/{id}. */
export interface UpdateUserRequest {
  fullName: string;
  role: Role;
  active: boolean;
}

/** Áreas operativas válidas para terminales (RF-04). */
export type AreaType = 'Sala' | 'Cocina' | 'Barra' | 'Caja';

export const AREA_TYPES: readonly AreaType[] = ['Sala', 'Cocina', 'Barra', 'Caja'];

/** Registro de terminal listado por GET /terminals (solo admin). */
export interface TerminalDto {
  id: number;
  code: string;
  name: string;
  areaType: AreaType;
  authorized: boolean;
  /** Indica si la terminal está activa. */
  active?: boolean;
  /** ISO 8601 UTC. */
  createdAt: string;
}

/* ------------------------------ Módulo 2: Configuración y Promociones ------------------------------ */

/** Categoría del menú (RF-06). */
export interface CategoryDto {
  id: number;
  name: string;
  description: string | null;
  isActive: boolean;
}

/** Cuerpo de POST /categories. */
export interface CreateCategoryRequest {
  name: string;
  description: string | null;
  isActive?: boolean;
}

/** Cuerpo de PUT /categories/{id}. */
export interface UpdateCategoryRequest {
  name: string;
  description: string | null;
  isActive?: boolean;
}

/** Producto simple de venta directa (RF-07). */
export interface ProductSimpleDto {
  id: number;
  categoryId: number;
  name: string;
  description: string | null;
  basePrice: number;
  isComposite: false;
  stockCurrent: number;
  isActive: boolean;
  destinationArea: string;
  available: boolean;
}

/** Cuerpo de POST /products (producto simple). */
export interface CreateProductSimpleRequest {
  categoryId: number;
  name: string;
  description: string | null;
  basePrice: number;
  stockInitial: number;
  isComposite?: boolean;
  destinationArea?: string;
  isActive?: boolean;
}

/** Producto compuesto (receta, RF-08). */
export interface ProductCompositeDto {
  id: number;
  categoryId: number;
  name: string;
  description: string | null;
  basePrice: number;
  isComposite: true;
  isActive: boolean;
  destinationArea: string;
}

/** Línea de receta (RF-08). */
export interface RecipeLineDto {
  id: number;
  productId: number;           // producto compuesto destino
  supplyId: number;           // insumo requerido
  quantity: number;            // cantidad en unidad base del supply
  unitMeasure: string;        // unidad de medida (ej. 'und', 'g', 'ml')
}

/** Cuerpo de POST /recipes. */
export interface CreateRecipeRequest {
  productId: number;
  supplyId: number;
  quantity: number;
  unitMeasure: string;
}

/* ------------------------------ Módulo 2: Promociones ------------------------------ */

/** Promoción programada (RF-10). */
export interface PromotionDto {
  id: number;
  name: string;
  targetType: string;   // free-form string, no enum (product|category)
  targetId: number;
  discountType: string; // free-form string, no enum (percentage|fixed_amount)
  discountValue: number;
  startDate: string;    // ISO date
  endDate: string;      // ISO date
  timeStart: string;    // HH:mm
  timeEnd: string;      // HH:mm
  daysOfWeek?: string;  // días de la semana para promociones recurrentes
  isActive: boolean;
}

/** Cuerpo de POST /promotions. */
export interface CreatePromotionRequest {
  name: string;
  targetType: string;   // free-form string, no enum
  targetId: number;
  discountType: string; // free-form string, no enum
  discountValue: number;
  startDate: string;    // ISO date
  endDate: string;      // ISO date
  timeStart: string;    // HH:mm
  timeEnd: string;      // HH:mm
  daysOfWeek?: string;
}

/** Cuerpo de PUT /promotions/{id}. */
export interface UpdatePromotionRequest {
  name?: string;
  discountType?: string;
  discountValue?: number;
  startDate?: string;
  endDate?: string;
  timeStart?: string;
  timeEnd?: string;
  isActive?: boolean;
}

/* ------------------------------ Módulo 2: Catálogo y Menú ------------------------------ */

/** Administración de insumos y materias primas (RF-25). */
export interface SupplyDto {
  id: number;
  code: string;
  name: string;
  unitBase: 'g' | 'ml' | 'und';
  unitPurchase: 'kg' | 'litros' | 'saco' | 'bulto' | string;
  conversionFactor: number;       // factor de 1 unidad purchase → unidades base
  unitCost: number;               // costo promedio ponderado por unidad base
  stockCurrent: number;           // existencias en unidades base
  minStock: number;               // stock mínimo de seguridad
  isActive: boolean;
}

/** Cuerpo de POST /supplies. */
export interface CreateSupplyRequest {
  code: string;
  name: string;
  unitBase: 'g' | 'ml' | 'und';
  unitPurchase: 'kg' | 'litros' | 'saco' | 'bulto' | string;
  conversionFactor: number;
  isActive?: boolean;
}

/** Proveedor fiscal (RF-26, RF-27). */
export interface SupplierDto {
  id: number;
  taxId: string;                  // RIF / Cédula / NIT
  name: string;                    // razón social
  phone: string | null;
  email: string | null;
  address: string | null;
  isActive: boolean;
  unitBase: 'g' | 'ml' | 'und';
  unitPurchase: 'kg' | 'litros' | 'saco' | 'bulto' | string;
  conversionFactor: number;       // factor de 1 unidad purchase → unidades base
  unitCost: number;               // costo promedio ponderado por unidad base
  stockCurrent: number;           // existencias en unidades base
  minStock: number;               // stock mínimo de seguridad
}

/** Cuerpo de POST /suppliers. */
export interface CreateSupplierRequest {
  taxId: string;
  name: string;
  phone: string | null;
  email: string | null;
  address: string | null;
}

/** Ajuste de inventario / merma (RF-29). */
export interface InventoryAdjustmentDto {
  id: number;
  supplyId: number;
  userId: number;
  adjustmentType: string;   // free-form string, no enum (positive|negative)
  quantity: number;          // en unidades base
  reason: string;            // free-form string, no enum
  createdAt: string;
  updatedAt: string;
}

/** Línea de detalle de factura de compra (RF-27). */
export interface PurchaseDetailDto {
  id: number;
  invoiceId: number;
  supplyId: number;
  quantityPurchased: number;      // en unidades de compra
  unitCost: number;               // costo unitario por unidad de compra
}

/** Factura de compra (RF-27). */
export interface PurchaseInvoiceDto {
  id: number;
  supplierId: number;
  invoiceNumber: string;
  emissionDate: string;           // ISO date string
  totalAmount: number;
  userId: number;
  createdAt: string;
  updatedAt: string;
}

/** Request body para POST /api/purchase-invoices (RF-27). */
export interface PurchaseInvoiceRequest {
  supplierId: number;
  invoiceNumber: string;
  emissionDate: string;           // ISO date string
  totalAmount: number;
  details?: PurchaseDetailDto[];
}
export interface CreateTerminalRequest {
  code: string;
  name: string;
  areaType: AreaType;
  authorized?: boolean;
  active?: boolean;
}

export interface UpdateTerminalRequest {
  code?: string;
  name?: string;
  areaType?: AreaType;
  authorized?: boolean;
  active?: boolean;
}

/* ------------------------------ Módulo 3: Sectores, Mesas y Comandas ------------------------------ */

/** Estado operativo de una mesa física (código serializado, en inglés mayúsculas). */
export type TableStatus = 'AVAILABLE' | 'RESERVED' | 'OCCUPIED' | 'TO_BILL';

/** Estados operativos válidos de una mesa (TableStatus.java). */
export const TABLE_STATUSES: readonly TableStatus[] = ['AVAILABLE', 'RESERVED', 'OCCUPIED', 'TO_BILL'];

/** Estado del ciclo de vida de una comanda (código serializado, en inglés mayúsculas). */
export type OrderStatus = 'OPEN' | 'SENT' | 'PREBILL' | 'PAID' | 'CANCELLED';

/** Estados válidos del ciclo de vida de una comanda (OrderStatus.java). */
export const ORDER_STATUSES: readonly OrderStatus[] = ['OPEN', 'SENT', 'PREBILL', 'PAID', 'CANCELLED'];

/** Estado de despacho KDS de una línea de comanda (código serializado, en inglés mayúsculas). */
export type ItemStatus = 'PENDING' | 'PREPARING' | 'READY' | 'DELIVERED' | 'CANCELLED';

/** Estados de despacho válidos de un ítem (ItemStatus.java). */
export const ITEM_STATUSES: readonly ItemStatus[] = ['PENDING', 'PREPARING', 'READY', 'DELIVERED', 'CANCELLED'];

/** Estado de sincronización offline de comandas, ítems y modificadores. */
export type SyncStatus = 'PENDING' | 'SYNCED' | 'CONFLICT';

/** Sector del salón con conteo de mesas asociadas (RF-11, CH-M03-01). */
export interface SectorDto {
  id: number;
  name: string;
  tablesCount: number;
  createdAt: string;
  updatedAt: string;
}

/** Cuerpo de POST/PUT /api/sectors (solo admin). */
export interface SectorRequest {
  name: string;
}

/** Mesa del salón con sector, estado operativo y comanda activa (RF-11, RF-12). */
export interface TableDto {
  id: number;
  sectorId: number;
  sectorName: string;
  numberIdentifier: string;
  capacity: number;
  status: TableStatus;
  statusLabel: string;
  isActive: boolean;
  activeOrderId: number | null;
  createdAt: string;
  updatedAt: string;
}

/** Cuerpo de POST/PUT /api/tables (solo admin). */
export interface TableRequest {
  sectorId: number;
  numberIdentifier: string;
  capacity?: number;
  status?: TableStatus;
  isActive?: boolean;
}

/** Cuerpo de PATCH /api/tables/{id}/status. */
export interface TableStatusRequest {
  status: TableStatus;
}

/** Modificador aplicado a un ítem de comanda (respuesta, RF-16). */
export interface ModifierDto {
  id: number;
  modifierName: string;
  additionalCost: number;
}

/** Modificador enviado en requests de ítems y en el lote de sync. */
export interface ModifierInput {
  modifierName: string;
  additionalCost?: number;
}

/** Ítem de comanda con total de línea calculado (RF-16, RF-17). */
export interface OrderItemDto {
  id: number;
  clientUuid: string;
  orderId: number;
  productId: number;
  productName: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
  status: ItemStatus;
  statusLabel: string;
  destinationArea: string | null;
  notes: string | null;
  modifiers: ModifierDto[];
  cancelledByUserId: number | null;
  authorizedByUserId: number | null;
  cancellationReason: string | null;
  cancelledAt: string | null;
  isWaste: boolean;
  wasteQuantity: number;
  createdAt: string;
  updatedAt: string;
}

/** Comanda con ítems, totales calculados y etiqueta de estado (RF-13). */
export interface OrderDto {
  id: number;
  clientUuid: string;
  tableId: number;
  tableNumberIdentifier: string;
  userId: number;
  userFullName: string;
  dinersCount: number;
  clientName: string | null;
  clientTaxId: string | null;
  status: OrderStatus;
  statusLabel: string;
  items: OrderItemDto[];
  subtotal: number;
  itemsCount: number;
  syncStatus: string;
  createdAt: string;
  updatedAt: string;
  /** (M4) Sello UTC de la transmisión a despacho; solo lectura. */
  sentAt: string | null;
}

/** Cuerpo de POST /api/orders: apertura idempotente por clientUuid (RF-13, RN-06). */
export interface OpenOrderRequest {
  clientUuid: string;
  tableId: number;
  userId?: number;
  dinersCount?: number;
  clientName?: string;
  clientTaxId?: string;
}

/** Cuerpo de POST /api/orders/{id}/items (RF-16). */
export interface AddOrderItemRequest {
  clientUuid: string;
  productId: number;
  quantity: number;
  unitPrice?: number;
  destinationArea?: string;
  notes?: string;
  modifiers?: ModifierInput[];
}

/** Cuerpo de PATCH /api/orders/{id}/items/{itemId} (RF-17). */
export interface UpdateOrderItemRequest {
  quantity?: number;
  notes?: string;
  modifiers?: ModifierInput[];
  status?: ItemStatus;
  reason?: string;
  authorizedByUserId?: number;
}

/** Cuerpo de PATCH /api/orders/{id}/status (RF-13, RF-21, RN-01). */
export interface OrderStatusUpdateRequest {
  status: OrderStatus;
  reason?: string;
}

/** Cuerpo de POST /api/orders/{id}/transfer (RF-15). */
export interface OrderTransferRequest {
  targetTableId: number;
  targetUserId?: number;
}

/** Cuerpo de POST /api/orders/{id}/merge (RF-15). */
export interface OrderMergeRequest {
  sourceOrderId: number;
}

/** Ítem dentro de una comanda del lote POST /api/orders/sync (CH-M03-08). */
export interface OrderSyncItemPayload {
  clientUuid: string;
  productId: number;
  quantity: number;
  unitPrice?: number;
  status?: ItemStatus;
  destinationArea?: string;
  notes?: string;
  updatedAt?: string;
  modifiers?: ModifierInput[];
}

/** Comanda dentro del lote POST /api/orders/sync (CH-M03-08). */
export interface OrderSyncOrderPayload {
  clientUuid: string;
  tableId: number;
  userId: number;
  dinersCount?: number;
  clientName?: string;
  clientTaxId?: string;
  status: OrderStatus;
  updatedAt: string;
  items?: OrderSyncItemPayload[];
}

/** Cuerpo de POST /api/orders/sync: lote máximo 50 comandas (§4.7). */
export interface OrderSyncRequest {
  deviceId?: string;
  orders: OrderSyncOrderPayload[];
}

/** Conflicto detectado durante la sincronización offline (§6.4). */
export interface OrderSyncConflictDto {
  clientUuid: string;
  itemClientUuid: string | null;
  type: string;
  message: string;
  serverUpdatedAt: string | null;
}

/** Alerta de stock RN-05 generada por ítems aceptados sin stock suficiente. */
export interface StockAlertDto {
  orderClientUuid: string;
  productId: number;
  productName: string;
  required: number;
  available: number;
  message: string;
}

/** Respuesta de POST /api/orders/sync (§6.4). */
export interface OrderSyncResponseDto {
  applied: string[];
  conflicts: OrderSyncConflictDto[];
  serverOrders: OrderDto[];
  stockAlerts: StockAlertDto[];
}

/* ------------------------------ Módulo 4: Despacho KDS ------------------------------ */

/** Área de preparación (RF-18, CH-M04-01): destino de despacho de productos del menú. */
export interface PreparationAreaDto {
  id: number;
  name: string;
  description: string | null;
  isActive: boolean;
  /** Categorías (incluidas inactivas) cuyo `destinationArea` coincide con el nombre. */
  categoriesCount: number;
  createdAt: string;
  updatedAt: string;
}

/** Cuerpo de POST/PUT /api/preparation-areas (solo admin). */
export interface PreparationAreaRequest {
  name: string;
  description?: string | null;
  isActive?: boolean;
}

/** Ítem visible en la cola KDS (§4.3.1). `elapsedMinutes` lo calcula el backend. */
export interface KdsQueueItemDto {
  itemId: number;
  productName: string;
  quantity: number;
  status: ItemStatus;
  statusLabel: string;
  notes: string | null;
  modifierNames: string[];
  itemCreatedAt: string;
  elapsedMinutes: number;
}

/**
 * Comanda de la cola KDS (§4.3.1), FIFO por `sentAt` ASC.
 * `tableNumber` es la clave compacta literal del KDS (≠ `tableNumberIdentifier`
 * de M3, decisión §11.12): no compartir tipos entre ambas claves.
 */
export interface KdsQueueOrderDto {
  orderId: number;
  tableNumber: string | null;
  sectorName: string | null;
  dinersCount: number | null;
  waiterName: string | null;
  sentAt: string;
  items: KdsQueueItemDto[];
}

/** Notificación de comida lista en sala (§4.3.2): comandas OPEN/SENT con ítems READY. */
export interface KdsNotificationDto {
  orderId: number;
  tableNumber: string | null;
  sectorName: string | null;
  readyItemsCount: number;
  readyItemNames: string[];
}

/* ------------------------------ Módulo 5: Caja, Facturación y Cierre de Turno ------------------------------ */

/** Estado del ciclo de vida de un turno de caja (código serializado, en inglés mayúsculas). */
export type CashShiftStatus = 'OPEN' | 'CLOSED';

/** Estados válidos de un turno de caja (CashShiftStatus.java). */
export const CASH_SHIFT_STATUSES: readonly CashShiftStatus[] = ['OPEN', 'CLOSED'];

/** Métodos de pago del cobro (código serializado, en inglés mayúsculas). */
export type PaymentMethod =
  | 'CASH_LCU'
  | 'CASH_FC'
  | 'DEBIT_CARD'
  | 'CREDIT_CARD'
  | 'TRANSFER'
  | 'MOBILE_PAYMENT';

/** Métodos de pago válidos (PaymentMethod.java). */
export const PAYMENT_METHODS: readonly PaymentMethod[] = [
  'CASH_LCU',
  'CASH_FC',
  'DEBIT_CARD',
  'CREDIT_CARD',
  'TRANSFER',
  'MOBILE_PAYMENT',
];

/** Acción de inventario de la anulación de factura (código serializado, en inglés). */
export type InventoryAction = 'REINTEGRATE' | 'WASTE';

/** Acciones de inventario válidas de una anulación (InventoryAction.java). */
export const INVENTORY_ACTIONS: readonly InventoryAction[] = ['REINTEGRATE', 'WASTE'];

/**
 * Resumen de cobros de un turno de caja. Todos los agregados se calculan sobre
 * las facturas NO anuladas del turno (reversión de ingresos por consulta, §6.5)
 * y son calculados SIEMPRE por el servidor: el cliente jamás los reconstruye.
 */
export interface CashShiftSummaryDto {
  invoicesCount: number;
  voidedInvoicesCount: number;
  totalInvoicedLcu: number;
  cashPaidLcu: number;
  cashPaidFc: number;
  changeGivenLcu: number;
  changeGivenFc: number;
  igtfCollectedLcu: number;
  electronicTotalLcu: number;
  expectedCashLcu: number;
  expectedCashFc: number;
}

/**
 * Turno de caja (acta de arqueo incluida cuando aplique).
 * `expectedCashLcu`/`expectedCashFc`/`difference`/`differenceLabel`/`summary`/
 * `finalCountedCash`/`closedAt` son `null` salvo cuando aplique. La fórmula del
 * arqueo es del servidor: apertura + efectivo cobrado − vueltos + IGTF (solo LCU).
 * `difference` positivo = Sobrante, negativo = Faltante, 0 = Cuadrado; el acta
 * de un turno cerrado es INMUTABLE (re-cierre ⇒ 409).
 */
export interface CashShiftDto {
  id: number;
  userId: number;
  userFullName: string;
  openedAt: string;
  closedAt: string | null;
  initialCashLcu: number;
  initialCashFc: number;
  finalCountedCash: number | null;
  status: CashShiftStatus;
  statusLabel: string;
  expectedCashLcu: number | null;
  expectedCashFc: number | null;
  difference: number | null;
  differenceLabel: string | null;
  summary: CashShiftSummaryDto | null;
  createdAt: string;
  updatedAt: string;
}

/** Cuerpo de POST /cash-shifts: el `userId` NUNCA viaja (se resuelve del token). */
export interface CashShiftOpenRequest {
  initialCashLcu?: number;
  initialCashFc?: number;
}

/** Cuerpo de POST /cash-shifts/{id}/close: efectivo contado en Bolívares, ≥ 0. */
export interface CashShiftCloseRequest {
  finalCountedCash: number;
}

/** Bloque de identidad fiscal embebido en la precuenta (fila única system_config). */
export interface CompanyDto {
  companyName: string;
  companyTaxId: string;
  address: string;
  phone: string;
  logoPath: string | null;
}

/** Línea de la precuenta (vista calculada; sin id). */
export interface PrebillItemDto {
  productName: string;
  quantity: number;
  unitPrice: number;
  modifiersTotal: number;
  lineTotal: number;
}

/**
 * Precuenta calculada (RF-21): `igtfAmount` SIEMPRE 0.00 (el IGTF depende de los
 * pagos en efectivo divisas del cobro); `igtfRate` es solo informativa. Los
 * equivalentes FC son informativos (monto LCU / exchangeRate). El cliente nunca
 * recalcula impuestos: muestra los montos tal cual los envía el backend.
 */
export interface PrebillDto {
  orderId: number;
  tableNumberIdentifier: string | null;
  dinersCount: number;
  clientName: string | null;
  clientTaxId: string | null;
  items: PrebillItemDto[];
  subtotal: number;
  taxRate: number;
  taxAmount: number;
  igtfRate: number;
  igtfAmount: number;
  totalAmount: number;
  exchangeRate: number;
  subtotalFc: number;
  taxAmountFc: number;
  totalAmountFc: number;
  company: CompanyDto;
  status: OrderStatus;
  statusLabel: string;
}

/** Pago individual del cobro. CASH_LCU y electrónicos: solo `amountPaidLcu` (> 0);
 * CASH_FC: solo `amountPaidFc` (> 0); los 4 electrónicos exigen `referenceNumber`. */
export interface PaymentRequestItem {
  paymentMethod: PaymentMethod;
  amountPaidLcu?: number;
  amountPaidFc?: number;
  referenceNumber?: string;
}

/**
 * Cuerpo de POST /orders/{id}/payments (RF-23, RN-08): 1..10 pagos. El vuelto lo
 * calcula y registra el SERVIDOR (solo en el último pago en efectivo); el cliente
 * solo puede pedir la moneda con `changeCurrency`. `clientName`/`clientTaxId`
 * opcionales: el servidor resuelve request → comanda → "Consumidor final"/"-".
 * Nunca se envían `sequentialNumber`, `emissionDate` ni `exchangeRate` (RN-03).
 */
export interface CollectPaymentRequest {
  payments: PaymentRequestItem[];
  clientName?: string;
  clientTaxId?: string;
  changeCurrency?: 'LCU' | 'FC';
}

/** Pago registrado de una factura; `changeGiven*` vale 0.00 salvo en el último
 * pago en efectivo del cobro. */
export interface PaymentDto {
  id: number;
  paymentMethod: PaymentMethod;
  paymentMethodLabel: string;
  amountPaidLcu: number;
  amountPaidFc: number;
  referenceNumber: string | null;
  changeGivenLcu: number;
  changeGivenFc: number;
}

/** Línea de detalle de la factura (snapshot de producto, precio y cantidad). */
export interface InvoiceDetailDto {
  id: number;
  productName: string;
  quantity: number;
  unitPrice: number;
  subtotal: number;
}

/**
 * Comprobante administrativo de venta (RF-24). `sequentialNumber` (FAC-NNNNNN) y
 * `exchangeRate` (sello de la tasa usada en la emisión) son SOLO LECTURA: los
 * asigna y sella el servidor. `voided` y los campos de anulación se derivan de
 * la nota de anulación; la comanda NO se reabre y la mesa NO se reocupa.
 */
export interface InvoiceDto {
  id: number;
  sequentialNumber: string;
  orderId: number;
  tableNumberIdentifier: string | null;
  cashShiftId: number | null;
  cashierName: string | null;
  emissionDate: string;
  clientName: string;
  clientTaxId: string;
  subtotal: number;
  taxAmount: number;
  igtfAmount: number;
  totalAmount: number;
  exchangeRate: number;
  details: InvoiceDetailDto[];
  payments: PaymentDto[];
  voided: boolean;
  noteSequentialNumber: string | null;
  voidReason: string | null;
  voidInventoryAction: InventoryAction | null;
  voidedAt: string | null;
  voidedByUserId: number | null;
  createdAt: string;
  updatedAt: string;
}

/** Cuerpo de POST /invoices/{id}/void (solo admin): motivo obligatorio. */
export interface VoidInvoiceRequest {
  reason: string;
  inventoryAction: InventoryAction;
}

/** Fila única de parámetros globales (RF-30/RF-31); GET para todo rol autenticado. */
export interface SystemConfigDto {
  companyName: string;
  companyTaxId: string;
  address: string;
  phone: string;
  logoPath: string | null;
  exchangeRate: number;
  ivaPercentage: number;
  igtfPercentage: number;
  updatedAt: string;
}

/** Cuerpo de PUT /system-config (solo admin): fila única id=1. Las facturas ya
 * emitidas NO se recalculan (tasa sellada por factura). */
export interface SystemConfigRequest {
  companyName: string;
  companyTaxId: string;
  address: string;
  phone: string;
  logoPath?: string | null;
  exchangeRate: number;
  ivaPercentage: number;
  igtfPercentage: number;
}

/* --------------------- Módulo 6: Reportes, Exportación y Parametrización --------------------- */

/** Filtros combinables (AND) de reportes y exportación (§9 del contrato). Fechas ISO AAAA-MM-DD inclusivas en UTC. */
export interface ReportFilters {
  from?: string;
  to?: string;
  userId?: number;
  cashShiftId?: number;
}

/** Totales consolidados del balance de caja (§4.1 spec M6); contado y diferencia solo suman turnos CLOSED. */
export interface CashBalanceTotalsDto {
  invoicesCount: number;
  voidedInvoicesCount: number;
  subtotalLcu: number;
  taxLcu: number;
  igtfLcu: number;
  salesLcu: number;
  cashPaidLcu: number;
  cashPaidFc: number;
  changeGivenLcu: number;
  changeGivenFc: number;
  electronicLcu: number;
  expectedCashLcu: number;
  expectedCashFc: number;
  finalCountedCashLcu: number | null;
  differenceLcu: number | null;
}

/** Fila por turno del balance de caja; `summary` es exactamente el cálculo de M5. */
export interface CashBalanceShiftRowDto {
  id: number;
  userId: number;
  cashierName: string;
  openedAt: string;
  closedAt: string | null;
  status: CashShiftStatus;
  statusLabel: string;
  initialCashLcu: number;
  initialCashFc: number;
  summary: CashShiftSummaryDto;
}

/** Respuesta de GET /reports/cash-balance (RF-32), filas ordenadas openedAt ASC. */
export interface CashBalanceReportDto {
  from: string | null;
  to: string | null;
  userId: number | null;
  cashShiftId: number | null;
  shiftsCount: number;
  totals: CashBalanceTotalsDto;
  shifts: CashBalanceShiftRowDto[];
}

/** Totales de ventas (facturas NO anuladas) del reporte operativo; montos sellados por el backend. */
export interface SalesTotalsDto {
  invoicesCount: number;
  subtotalLcu: number;
  taxLcu: number;
  igtfLcu: number;
  totalLcu: number;
}

/** Totales de anulaciones del reporte operativo con conteo por acción de inventario. */
export interface VoidsTotalsDto {
  voidedInvoicesCount: number;
  voidedTotalLcu: number;
  reintegratedCount: number;
  wasteCount: number;
}

/** Fila por método de pago (solo métodos con al menos una transacción, orden del catálogo). */
export interface PaymentMethodBreakdownDto {
  paymentMethod: PaymentMethod;
  paymentMethodLabel: string;
  transactionsCount: number;
  amountPaidLcu: number;
  amountPaidFc: number;
  changeGivenLcu: number;
  changeGivenFc: number;
}

/** Totales de compras del reporte operativo (solo aplica el rango de fechas, §11.7). */
export interface PurchasesTotalsDto {
  invoicesCount: number;
  totalLcu: number;
}

/** Respuesta de GET /reports/operations (RF-32). */
export interface OperationsReportDto {
  from: string | null;
  to: string | null;
  userId: number | null;
  cashShiftId: number | null;
  sales: SalesTotalsDto;
  voids: VoidsTotalsDto;
  paymentsByMethod: PaymentMethodBreakdownDto[];
  purchases: PurchasesTotalsDto;
}

/** Datasets de exportación (códigos en inglés; el filename que devuelve el backend va en español). */
export type ExportDataset = 'sales' | 'purchases' | 'voids';

/** Formatos de exportación soportados (csv es el default del backend). */
export type ExportFormat = 'csv' | 'xlsx';

/** Archivo descargado por GET /exports/{dataset} (RF-33) con su filename original. */
export interface ExportFileDto {
  blob: Blob;
  filename: string;
  contentType: string;
}

/* --------------------- Módulo 7: Reservas Formales --------------------- */

/** Estado del ciclo de vida de una reserva formal (código serializado, en inglés mayúsculas). */
export type ReservationStatus = 'ACTIVE' | 'FULFILLED' | 'CANCELLED';

/** Estados válidos del ciclo de vida de una reserva (ReservationStatus.java). */
export const RESERVATION_STATUSES: readonly ReservationStatus[] = ['ACTIVE', 'FULFILLED', 'CANCELLED'];

/** Reserva formal (ReservationResponse.java). Fechas ISO-8601 con zona (OffsetDateTime). */
export interface ReservationDto {
  id: number;
  tableId: number | null;
  /** Resuelto por el servidor desde la mesa asociada (solo lectura). */
  tableNumberIdentifier: string | null;
  clientName: string;
  clientPhone: string | null;
  /** ISO-8601 con zona; el backend valida que sea futura (RN-R1). */
  reservationTime: string;
  status: ReservationStatus;
  /** Etiqueta en español («Activa»/«Cumplida»/«Cancelada»); solo lectura. */
  statusLabel: string;
  createdAt: string;
  updatedAt: string;
}

/** Cuerpo de POST/PUT /api/reservations (ReservationRequest.java). */
export interface ReservationRequest {
  tableId: number;
  /** ≤150 caracteres. */
  clientName: string;
  /** Opcional, ≤30 caracteres. */
  clientPhone?: string;
  /** ISO-8601 con zona (UTC recomendado); debe ser futura (RN-R1). */
  reservationTime: string;
}

/** Cuerpo de POST /api/reservations/{id}/convert (ConvertReservationRequest.java). */
export interface ConvertReservationRequest {
  /** UUID v4: clave de idempotencia de comandas M3. */
  clientUuid: string;
  /** ≥1. */
  dinersCount: number;
  /** Opcional: por defecto el backend usa el clientName de la reserva. */
  clientName?: string;
  /** Opcional, ≤30 caracteres. */
  clientTaxId?: string;
}

/** Filtros combinables (AND) de GET /api/reservations. Fechas ISO AAAA-MM-DD inclusivas en UTC. */
export interface ReservationFilters {
  status?: ReservationStatus;
  tableId?: number;
  from?: string;
  to?: string;
}