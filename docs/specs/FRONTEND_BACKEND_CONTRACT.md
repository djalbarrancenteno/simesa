# Contrato de Integración Frontend ↔ Backend (SIMESA)

Este documento define las reglas obligatorias de integración entre el frontend (`frontend/src/`) y el backend Spring Boot (`backend/`). Cualquier módulo nuevo o refactorización debe cumplir este contrato antes de ejecutar `tsc`, `vite build` o `vitest`.

---

## 0. Cuentas de prueba (seed)

El `DevDataSeeder` (arranque del backend) garantiza de forma **idempotente** las siguientes cuentas operativas reales para probar cada rol (RF-02/RNF-04; patrón M3 §8.2.6). Todas activas, con contraseña hasheada bcrypt (factor de costo 10, RNF-04).

| Usuario | Contraseña | Rol | Uso principal |
| :--- | :--- | :--- | :--- |
| `admin` | `admin123` | `admin` | Panel de control, parametrización, anulación de facturas (RF-35), autorización de terminales (RF-04) |
| `mesonero` | `mesonero123` | `waiter` | Mapa de mesas, apertura/captura de comandas, precuenta (RF-21) |
| `cajero` | `cajero123` | `cashier` | Turnos de caja, cobros mixtos, facturación (RF-23/RF-34) |
| `cocina` | `cocina123` | `kitchen` | KDS: cola por área, `PREPARING`/`READY` (RF-20/RF-28) |

* Idempotencia: `mesonero`, `cajero` y `cocina` se crean solo si no existen (patrón `createIfAbsent`); reiniciar el backend **no duplica ni resetea** sus contraseñas. El `admin` sí se re-normaliza en cada arranque (comportamiento histórico de M1).
* Estos datos son de **desarrollo/pruebas LAN**; en producción el administrador debe desactivar o re-contraseñar todas las cuentas seed (RF-03).

---

## 1. Regla de Fuente de Verdad (Source of Truth)

1. **El backend Spring Boot es la fuente de verdad.** Nunca modificar DTOs, controladores ni entidades del backend para adaptarlos al frontend; el frontend se adapta al backend.
2. Antes de escribir `types.ts`, clientes API, almacenes IndexedDB o pruebas Vitest de un módulo, inspeccionar directamente en `backend/src/main/java/...`:
   * Los archivos `*Controller.java` (rutas exactas, parámetros `@RequestParam` / `@PathVariable`, códigos HTTP y métodos).
   * Los archivos `*Request.java` y `*Response.java` / `*Dto.java` (nombres exactos de propiedades, tipos y validaciones `@NotNull` / `@NotBlank`).

---

## 2. Convenciones de Nomenclatura y Serialización JSON

* **Formato JSON:** Siempre `camelCase` estricto en requests, responses, `types.ts` y registros de IndexedDB (`src/db/index.ts`). Queda prohibido usar `snake_case` (`is_active`, `unit_base`, `stock_current`, etc.).
* **Identificadores y fechas:**
  * IDs numéricos (`number` en TypeScript ↔ `Long` en Java).
  * Fechas ISO-8601 (`string`, ej. `"2026-11-26"` para `LocalDate` o timestamp ISO para `Instant`/`LocalDateTime`).
* **Semántica de `PUT` — cuerpo completo, sin actualización parcial (regla transversal):** los `PUT` de creación/edición exigen el DTO completo con las validaciones `@NotBlank`/`@NotNull` de backend. En particular, `PUT /api/promotions/{id}` exige el cuerpo `PromotionRequest` COMPLETO: `name`, `targetType`, `targetId`, `discountType`, `discountValue`, `startDate`, `endDate`, `daysOfWeek`, `timeStart` y `timeEnd` son obligatorios (`isActive` opcional). **No existe actualización parcial**: para alternar `isActive` el cliente debe reconstruir el body completo desde el DTO. El mismo principio aplica a los demás `PUT` de creación/edición (patrón ya usado por `PUT /api/supplies`).
* **Propiedades comunes verificadas del backend:**
  * Estados activos: `isActive: boolean` (en terminales: `authorized: boolean`, ampliado en §11 con `connectionStatus`).
  * Inventario y productos: `stockCurrent`, `minStock`, `basePrice`, `isComposite`, `destinationArea`, `unitBase`, `unitPurchase`, `conversionFactor`, `unitCost`.
  * Facturas de compra: `supplierId`, `invoiceNumber`, `emissionDate`, `totalAmount` (obligatorio en `POST`), `details: [{ supplyId, quantityPurchased, unitCost }]`.
  * Ajustes de inventario: `supplyId`, `userId` (obligatorio), `adjustmentType` (`"positive"` | `"negative"`), `quantity`, `reason`.
  * **Módulo 3 — salón y comandas (v1.1):**
    * `status` se serializa **siempre como código en inglés y mayúsculas** (`AVAILABLE`, `RESERVED`, `OCCUPIED`, `TO_BILL` / `OPEN`, `SENT`, `PREBILL`, `PAID`, `CANCELLED` / `PENDING`, `PREPARING`, `READY`, `DELIVERED`, `CANCELLED`). Prohibido enviar o comparar etiquetas en español (`"Abierta"`, `"Disponible"`).
    * `statusLabel: string` acompaña a `status` en todas las respuestas y contiene la etiqueta en español para presentación. Es **solo lectura**: nunca se envía en un request.
    * `clientUuid: string` (UUID v4) en `orders` y `orderItems`: clave de idempotencia offline. El frontend debe generarlo antes de encolar la operación.
    * `sectorId`, `sectorName`, `tableId`, `tableNumberIdentifier`, `activeOrderId`, `dinersCount`, `clientName`, `clientTaxId`.
    * `unitPrice`, `lineTotal`, `subtotal`, `itemsCount`, `additionalCost`, `modifierName`.
    * `cancelledByUserId`, `authorizedByUserId`, `cancellationReason`, `cancelledAt`, `isWaste`, `wasteQuantity`.
    * `syncStatus` (`PENDING` | `SYNCED` | `CONFLICT`) en `orders`, `orderItems` y `modifiers`.
    * Fechas `createdAt` / `updatedAt` en ISO-8601 UTC (`"2026-11-27T14:03:00Z"`). El cliente **debe** enviar `updatedAt` en los payloads de sincronización.

---

## 3. Reglas para Pruebas de Integración (Vitest contra Backend Real)

1. **Sin datos asumidos ni IDs fijos:** Cada test que cree o modifique un recurso dependiente (ej. producto con categoría, factura con proveedor e insumo) debe crear previamente sus dependencias vía API usando sufijos únicos (`Date.now()`) para evitar colisiones por restricciones `UNIQUE`.
2. **Validar campos obligatorios del Request DTO:** Si un endpoint requiere `userId` o `totalAmount`, enviarlo explícitamente en el payload de prueba en lugar de depender de endpoints de sesión sin autenticar.
3. **Aislamiento de estado:** En pruebas de filtros (ej. `?available=false`), crear un registro específico que cumpla la condición y verificar que esté presente en la respuesta.

---

## 4. Reglas de TypeScript, Vistas y PowerShell (Entorno Windows)

1. **Strict TypeScript (`noUnusedLocals` / `noUnusedParameters`):**
   * Toda variable o parámetro no utilizado debe eliminarse o prefijarse con `_` (ej. `_region`, `_content`).
   * No duplicar imports de tipos en un mismo archivo.
   * Verificar siempre el orden y tipo exacto de los argumentos al invocar helpers compartidos en `src/router/index.ts`.
2. **Escritura de archivos en Windows PowerShell 5.1:**
   * No usar `Set-Content -Encoding UTF8 -NoNewline` (falla en PS 5.1). Usar siempre:
     `[System.IO.File]::WriteAllText($path, $text, [System.Text.UTF8Encoding]::new($false))`
   * Al aplicar reemplazos masivos con regex en vistas, verificar que el bloque `import` inicial de cada archivo permanezca intacto.

---

## 5. Checklist de Cierre de Módulo (Definition of Done)

Antes de dar por terminado cualquier módulo o hacer commit:
- [ ] `npx tsc --noEmit` devuelve **0 errores**.
- [ ] `npm run build` genera `dist/` sin errores.
- [ ] `npx vitest run` pasa **100% de los tests** contra el backend activo en `localhost:8080`.
- [ ] Cumplimiento estricto de `AGENTS.md` (100% offline/LAN, sin dependencias externas CDN).

---

## 6. Contrato del Módulo 3 — Mesas y Comandas (v1.1)

**Fuente de verdad:** `docs/specs/MODULO3_BACKEND_SPEC.md`. Esta sección es un resumen operativo para el frontend; ante cualquier duda, prevalece la especificación del módulo.

### 6.1 Endpoints

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| GET | `/api/sectors` | admin, waiter, kitchen, cashier | Ordenado por `name`; incluye `tablesCount` |
| POST/PUT/DELETE | `/api/sectors` | admin | `DELETE` es físico y falla con 409 si hay mesas |
| GET | `/api/tables?sectorId=&status=&isActive=` | todos | `status` en inglés; `activeOrderId` evita un GET extra |
| POST/PUT/DELETE | `/api/tables` | admin | `DELETE` es **soft delete** (`isActive=false`) |
| PATCH | `/api/tables/{id}/status` | admin, waiter, cashier (solo liberación) | Body `{ "status": "AVAILABLE" \| "RESERVED" }`. admin/waiter: todas las transiciones de la matriz de mesas; **cashier solo libera tras el cobro** (`OCCUPIED→AVAILABLE`, `TO_BILL→AVAILABLE`); si cashier intenta `AVAILABLE↔RESERVED` → **403** `"El cajero solo puede liberar la mesa (transición a AVAILABLE)"` (hardening RBAC 27-11-2026, RF-12) |
| POST | `/api/orders` | admin, waiter | Body con `clientUuid` para idempotencia; 201 nuevo / 200 replay |
| GET | `/api/orders?status=&tableId=&userId=` | todos | Ordenado por `createdAt` DESC |
| GET | `/api/orders/{id}` | todos | Incluye `items[]` con modificadores |
| GET | `/api/orders/active?tableId=` | todos | 404 si la mesa no tiene comanda activa |
| PATCH | `/api/orders/{id}/status` | admin, waiter, cashier | `reason` obligatorio si `CANCELLED` |
| POST | `/api/orders/{id}/items` | admin, waiter | 409 si no hay stock (online) |
| PATCH | `/api/orders/{id}/items/{itemId}` | admin, waiter | `quantity`, `notes`, `modifiers`, `status`, `reason`, `authorizedByUserId` |
| DELETE | `/api/orders/{id}/items/{itemId}?reason=&authorizedByUserId=` | admin, waiter | Anulación total; motivo obligatorio si el ítem ya se preparó |
| POST | `/api/orders/{id}/transfer` | admin, waiter | Body `{ targetTableId, targetUserId? }` |
| POST | `/api/orders/{id}/merge` | admin, waiter | Body `{ sourceOrderId }`; fusiona origen → destino |
| POST | `/api/orders/sync` | admin, waiter | Lote máx. 50 comandas; devuelve `applied`, `conflicts`, `serverOrders`, `stockAlerts` |

### 6.2 Reglas de cliente obligatorias

1. **Generar `clientUuid` antes de encolar.** Nunca reutilizar el UUID de otra operación.
2. **Enviar `updatedAt` en el lote de sync** con la hora real del dispositivo en UTC; el servidor resuelve por comparación estricta y, en empate, gana el servidor (`STALE`).
3. **No asumir éxito por 200:** revisar siempre `conflicts[]` y refrescar el estado local con `serverOrders[]`.
4. **Estados:** comparar solo contra códigos en inglés; usar `statusLabel` únicamente para mostrar.
5. **Errores:** el cuerpo es siempre `{ "error": "mensaje en español" }`; mostrarlo tal cual al usuario.
6. **PATCH y CORS:** el backend debe permitir el método `PATCH` en la configuración CORS; si un preflight falla, reportarlo a `@backend` (no improvisar un `POST` alternativo).
7. **Ítems anulados:** `subtotal` e `itemsCount` del backend ya excluyen los ítems `CANCELLED`; no recalcular en el cliente para evitar divergencias.

### 6.3 Prohibiciones

* No enviar `statusLabel`, `subtotal`, `itemsCount`, `lineTotal` ni `syncStatus` en requests de escritura (son derivados).
* No usar `snake_case` en IndexedDB ni en `types.ts`.
* No implementar lógica de cobro ni de precuenta fiscal en el cliente: `PREBILL`/`PAID` son transiciones del backend (M5).

---

## 7. Contrato del Módulo 4 — Despacho KDS (v1.0)

**Fuente de verdad:** `docs/specs/MODULO4_BACKEND_SPEC.md`. Esta sección es un resumen operativo para el frontend; ante cualquier duda, prevalece la especificación del módulo.

### 7.1 Endpoints

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| GET | `/api/preparation-areas` | admin, waiter, kitchen, cashier | Ordenado por `name`; incluye `categoriesCount`; devuelve activas e inactivas (filtrar por `isActive`) |
| POST/PUT/DELETE | `/api/preparation-areas` | admin | `DELETE` es físico y devuelve **204 sin cuerpo**; 409 si hay categorías/productos asociados; no existe `GET /{id}` |
| GET | `/api/kds/queue?area=` | todos | `area` opcional (nombre exacto, 404 si no existe); comandas `SENT` en FIFO por `sentAt` ASC, ítems `PENDING/PREPARING/READY` por `itemCreatedAt` ASC |
| GET | `/api/kds/notifications` | todos | Comandas `OPEN`/`SENT` con ítems `READY` sin entregar; base de la notificación visual en sala (polling) |
| PATCH | `/api/orders/{id}/status` | admin, waiter | `OPEN→SENT` ahora valida stock (409), reserva insumos en el servidor y sella `sentAt` (solo lectura en `OrderResponse`) |
| POST | `/api/orders/{id}/items` | admin, waiter | Sobre comanda `SENT` (adición tardía) el backend crea las reservas del ítem nuevo |
| PATCH | `/api/orders/{id}/items/{itemId}` | admin, waiter, kitchen | **kitchen:** cuerpo mínimo `{"status":"PREPARING"}` (ítem `PENDING`) o `{"status":"READY"}` (ítem `PREPARING`); cualquier otro campo ⇒ 403; `DELIVERED`/`CANCELLED` como kitchen ⇒ 403; waiter con esos estados ⇒ 409 |

### 7.2 Reglas de cliente obligatorias

1. **El KDS consulta por área:** `GET /api/kds/queue?area=Cocina` con el nombre exacto del área (los valores sembrados son `Cocina` y `Barra`).
2. **Botones de cocina con cuerpo mínimo:** enviar exclusivamente `{ "status": "PREPARING" }` / `{ "status": "READY" }`; nunca adjuntar `quantity`, `notes`, `modifiers`, `reason` ni `authorizedByUserId` en la misma petición.
3. **`elapsedMinutes` viene calculado** por el backend (minutos desde `itemCreatedAt`, UTC); mostrarlo tal cual, no recalcularlo en el cliente.
4. **Notificación en sala por polling:** consultar `GET /api/kds/notifications` con la cadencia que defina la Fase 4.2 (RNF-02); no existe push en esta fase.
5. **`sentAt` es solo lectura:** el servidor lo sella (también en comandas sincronizadas offline); usarlo para ordenar la cola, nunca enviarlo.
6. **Estados siempre en código inglés** (`PENDING`, `PREPARING`, `READY`, ...); `statusLabel` únicamente para mostrar.
7. **Área por categoría:** `destinationArea` opcional en `CategoryRequest`; si un producto no trae `destinationArea`, el backend resuelve `category.destinationArea` ?? `"Cocina"`.
8. **Errores:** cuerpo uniforme `{ "error": "mensaje en español" }`; mostrarlo tal cual. Literales nuevos relevantes: `"Transición reservada al área de cocina"` (waiter intenta despachar), `"El rol de cocina solo puede actualizar el estado de preparación"` (kitchen con campos extra), `"Stock insuficiente para el producto <nombre>"` (transmisión), `"Área de preparación no encontrada"` (filtro inexistente).

### 7.3 Prohibiciones

* **El mesonero (ni ningún cliente) envía `PREPARING`/`READY`** — ni online ni en lotes offline: el lote los rechaza con `INVALID_TRANSITION` y mensaje `"Transición exclusiva del área de cocina"`. Esas transiciones son exclusivas del rol cocina en el KDS online.
* No enviar `sentAt`, `elapsedMinutes`, `categoriesCount`, `readyItemsCount` ni `readyItemNames` (derivados/solo lectura).
* No implementar reservas ni deducción de stock en el cliente: el backend es la autoridad de inventario (RF-09/RN-05).
* No usar `tableNumber` de los DTO del KDS en types compartidos con `tableNumberIdentifier` de M3: claves distintas para el mismo dato (`numberIdentifier`), ver §11.12 de la especificación.
* La cola de impresión no existe en esta fase: no construir UI de impresión térmica contra el backend (§11.1 de la especificación).

---

## 8. Contrato del Módulo 5 — Caja, Precuenta, Pagos y Facturación (v1.0)

**Fuente de verdad:** `docs/specs/MODULO5_BACKEND_SPEC.md`. Esta sección es un resumen operativo para el frontend; ante cualquier duda, prevalece la especificación del módulo.

> **Derogación legacy:** esta sección **sustituye y deroga** las tablas legacy `facturas_venta`, `pagos_factura` y `parametros_sistema` (entidades `FacturaVenta`/`PagoFactura`/`ParametroSistema` eliminadas del backend, especificación §2.10). Ningún tipo de `types.ts`, store de IndexedDB ni cliente API debe modelar esas tablas: la fuente de verdad de caja/facturación son las tablas `cash_shifts`, `invoices`, `invoice_details`, `payments`, `void_invoices` y `system_config` expuestas por los endpoints de §8.1.

**Propiedades nuevas (todas `camelCase`):** `initialCashLcu`, `initialCashFc`, `finalCountedCash`, `openedAt`, `closedAt`, `expectedCashLcu`, `expectedCashFc`, `difference`, `differenceLabel`, `summary`; `paymentMethod`, `paymentMethodLabel`, `amountPaidLcu`, `amountPaidFc`, `referenceNumber`, `changeGivenLcu`, `changeGivenFc`; `sequentialNumber` (`FAC-NNNNNN`), `noteSequentialNumber` (`ANU-NNNNNN`, nota de anulación), `emissionDate`, `subtotal`, `taxAmount`, `igtfAmount`, `totalAmount`, `clientName`, `clientTaxId`, `exchangeRate` (en `system_config` como tasa vigente y en facturas como **tasa sellada en la emisión**, solo lectura), `voided`, `voidReason`, `voidInventoryAction`, `voidedAt`, `voidedByUserId`; `companyName`, `companyTaxId`, `ivaPercentage`, `igtfPercentage`; en precuenta: `taxRate`, `igtfRate`, `subtotalFc`, `taxAmountFc`, `totalAmountFc`, `company`, `modifiersTotal`.

### 8.1 Endpoints

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| POST | `/api/cash-shifts` | cashier, admin | Body `{ initialCashLcu?, initialCashFc? }` (default 0.00); `userId` implícito del token; **409** `"Ya tiene un turno de caja abierto"` |
| GET | `/api/cash-shifts?userId=&status=` | admin (todos), cashier (solo propios) | `status`: `OPEN` \| `CLOSED`; **cashier** ve solo sus turnos (403 si filtra un `userId` ajeno); orden `openedAt` DESC |
| GET | `/api/cash-shifts/active` | cashier, admin | Turno abierto del usuario actual; **404** `"No tiene un turno de caja abierto"`; incluye `summary` de cobros |
| GET | `/api/cash-shifts/{id}` | admin, cashier (propio) | Detalle con `summary` (excluye facturas anuladas); 403 si el turno es ajeno y el rol es cashier |
| POST | `/api/cash-shifts/{id}/close` | cashier (propio), admin | Body `{ finalCountedCash }` = efectivo contado **en Bs**; devuelve el acta: `expectedCashLcu`, `expectedCashFc` (informativo), `difference`, `differenceLabel` (`Sobrante`/`Faltante`/`Cuadrado`); **409** si ya cerrado (el acta es inmutable) |
| POST | `/api/orders/{id}/prebill` | cashier, admin | **Idempotente**: 201 nueva (`OPEN`/`SENT`→`PREBILL`, mesa→`TO_BILL`) / 200 si ya `PREBILL`. Devuelve subtotal, `taxAmount`, `igtfAmount = 0.00` con `igtfRate` informativo, `totalAmount` y equivalentes FC (`subtotalFc`, `taxAmountFc`, `totalAmountFc`), líneas por ítem no anulado y `company` de `system_config` |
| POST | `/api/orders/{id}/payments` | cashier, admin | **RN-08**: ambos roles exigen su turno `OPEN` (409 `"No tiene un turno de caja abierto"`). La comanda debe estar `PREBILL` (409 si `OPEN`/`SENT`: primero llamar a `/prebill`). Body según §8.2; respuesta `InvoiceResponse` con `sequentialNumber` asignado y `exchangeRate` sellada (ambos solo lectura) |
| GET | `/api/invoices?cashShiftId=&orderId=` | admin, cashier (turnos propios) | Orden `emissionDate` DESC; cashier no ve facturas de otros turnos |
| GET | `/api/invoices/{id}` | admin, cashier (turnos propios) | Incluye `details[]`, `payments[]`, `exchangeRate` (tasa sellada en la emisión, solo lectura) y estado de anulación (`voided`, `noteSequentialNumber`, `voidReason`, `voidInventoryAction`, `voidedAt`) |
| POST | `/api/invoices/{id}/void` | **solo admin** | Body `{ "reason", "inventoryAction": "REINTEGRATE" \| "WASTE" }` (motivo obligatorio); **409** `"La factura ya está anulada"`; emite la nota de anulación y devuelve `noteSequentialNumber` (`ANU-NNNNNN`, serie propia asignada por el servidor igual que `FAC-`); `REINTEGRATE` devuelve stock al inventario, `WASTE` registra merma de auditoría; la comanda NO se reabre ni la mesa se reocupa |
| GET | `/api/system-config` | todos (autenticado) | `{ companyName, companyTaxId, address, phone, logoPath, exchangeRate, ivaPercentage, igtfPercentage, updatedAt }`; base de tasas para mostrar montos |
| PUT | `/api/system-config` | **solo admin** | Actualiza la fila única (seeder `id=1`); aplica a cobros subsiguientes; facturas emitidas no se recalculan |
| PATCH | `/api/orders/{id}/status` con `status = "PAID"` | — | **DEROGADO**: responde **409** `"El cobro de la comanda se realiza mediante el registro de pagos"`; el único camino a `PAID` es `POST /api/orders/{id}/payments` |

### 8.2 Reglas de cliente obligatorias

1. **Numeración servidoreside:** `sequentialNumber` (`FAC-NNNNNN`, RN-03) lo asigna el backend bajo control de concurrencia, y la nota de anulación emite su propio correlativo `noteSequentialNumber` (`ANU-NNNNNN`, serie propia ratificada por el usuario). El cliente solo muestra los valores devueltos en las respuestas de cobro y anulación; **nunca** los genera, envía ni edita (RF-24 «no editable», RN-03 «por cada serie»).
2. **No recalcular impuestos en el cliente:** `subtotal`, `taxAmount`, `igtfAmount`, `totalAmount` y equivalentes FC del backend son la única verdad (RF-22). Mostrar tal cual; el desglose de la precuenta ya excluye ítems anulados.
3. **IGTF solo sobre `CASH_FC` (RN-02):** el servidor calcula el IGTF (en Bs) exclusivamente sobre el efectivo en divisas del request y lo cobra aparte en Bs. Prohibido aplicarlo en el cliente o sobre otros métodos. La precuenta llega con `igtfAmount = 0.00` y `igtfRate` informativo: mostrar la alícuota, no un monto.
4. **Flujo de caja obligatorio:** abrir turno (`POST /cash-shifts`) → precuenta (mesa `TO_BILL`) → cobro (`POST /payments`). Todo cobro exige turno `OPEN` del usuario autenticado, **también para admin** (RN-08).
5. **Métodos de pago en código inglés:** `CASH_LCU`, `CASH_FC`, `DEBIT_CARD`, `CREDIT_CARD`, `TRANSFER`, `MOBILE_PAYMENT`. Montos coherentes por método: `CASH_LCU` ⇒ `amountPaidLcu > 0` (sin `amountPaidFc`); `CASH_FC` ⇒ `amountPaidFc > 0` (sin `amountPaidLcu`); electrónicos ⇒ `amountPaidLcu > 0` + `referenceNumber` obligatorio (RF-23). Máx. 10 pagos por cobro.
6. **El vuelto lo calcula el servidor** y lo registra en el **último pago en efectivo** (`changeGivenLcu`/`changeGivenFc`). El cliente solo puede pedir la moneda del cambio con `changeCurrency: "LCU" | "FC"` (opcional; default: la moneda del último efectivo). 409 `"El vuelto excede el efectivo entregado"` si no es cubrible.
7. **Cliente facturado:** `clientName`/`clientTaxId` opcionales en el cobro; el backend resuelve request → comanda → `"Consumidor final"`/`"-"`. No bloquear el cobro en el cliente por datos fiscales vacíos.
8. **Estados y etiquetas:** comparar solo códigos en inglés (`OPEN`, `CLOSED`, `PAID`…); `statusLabel`/`paymentMethodLabel` solo para mostrar.
9. **PATCH y CORS:** `PATCH` ya está permitido por el backend (M3 §11.15). El cobro usa `POST`; el cambio de parámetros usa `PUT /api/system-config`. Si un preflight falla, reportarlo a `@backend` (no improvisar rutas alternativas).
10. **Errores:** cuerpo uniforme `{ "error": "mensaje en español" }`; mostrarlo tal cual. Literales clave de caja: `"Ya tiene un turno de caja abierto"`, `"No tiene un turno de caja abierto"`, `"La comanda debe estar en estado PREBILL antes del cobro"`, `"El monto pagado no cubre el total adeudado"`, `"El vuelto excede el efectivo entregado"`, `"El número de referencia es obligatorio para pagos electrónicos"`, `"No se puede cobrar: existen ítems pendientes o en preparación"` (RN-01), `"La factura ya está anulada"`.
11. **Caja 100 % online:** turnos, precuenta, cobros, facturas y anulación NO operan offline ni se encolan; el lote `POST /api/orders/sync` (M3) sigue rechazando comandas en `PREBILL`/`PAID`. El modo offline de M3 solo cubre la captura del mesonero.

### 8.3 Prohibiciones

* **No enviar `sequentialNumber`, `noteSequentialNumber`, `emissionDate` ni `exchangeRate`** en ningún request (server-side, RN-03; el DTO del cobro no los acepta — la tasa de cada factura la sella el servidor desde `system_config`, §11.15 del spec).
* **No editar ni eliminar facturas:** no existen endpoints `PUT`/`DELETE` de `/api/invoices` (RN-07/RNF-06). Toda corrección es `POST /api/invoices/{id}/void`, exclusiva del admin; la comanda cobrada y la mesa liberada **no** se reabren.
* **No implementar cobro, impuestos, IGTF, arqueo ni correlativos en el cliente:** el backend es la autoridad de liquidación (RF-22/RF-23; fórmulas y ejemplo numérico en §6 del spec). El cliente captura montos entregados y muestra resultados.
* **No enviar `status = "PAID"`** por `PATCH /api/orders/{id}/status` (derogado, 409); tampoco `changeGivenLcu`/`changeGivenFc`, `voided`, `expectedCashLcu` ni `difference` (todos derivados/solo lectura).
* **No usar etiquetas en español para comparar** (`"Efectivo Divisa"`, `"Cerrado"`, `"Reintegrar"`): siempre códigos (`CASH_FC`, `CLOSED`, `REINTEGRATE`).
* **No consumir las tablas legacy** `facturas_venta`, `pagos_factura`, `parametros_sistema`: derogadas por esta sección (ver nota inicial).
* **No implementar verificación bancaria de `referenceNumber`:** la conciliación de referencias es manual (límite del docx §1.2); el cliente solo exige el campo según el método.
---

## 9. Contrato del Módulo 6 — Parametrización, Reportes y Exportación (v1.0)

**Fuente de verdad:** `docs/specs/MODULO6_BACKEND_SPEC.md`. Esta sección es un resumen operativo para el frontend; ante cualquier duda, prevalece la especificación del módulo.

### 9.1 Endpoints

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| GET | `/api/reports/cash-balance?from=&to=&userId=&cashShiftId=` | admin | Balance de caja consolidado por turno (RF-32); filtra por rango de fechas ISO (inclusivo), cajero y turno; filas con `summary` de M5; 400/404 según §4.5 del spec |
| GET | `/api/reports/operations?from=&to=&userId=&cashShiftId=` | admin | Reporte operativo consolidado (RF-32): ventas (sin anuladas), anulaciones, pagos por método y compras |
| GET | `/api/exports/{dataset}?format=&from=&to=&userId=&cashShiftId=` | admin | Exportación auditoría (RF-33): `dataset` ∈ `sales` \| `purchases` \| `voids`; `format` ∈ `csv` (default) \| `xlsx`; devuelve archivo con `Content-Disposition: attachment` |
| POST | `/api/system-config/logo` | admin | multipart/form-data, part `file`; PNG/JPG/WEBP ≤ 2 MB (validado por magic bytes); fija `logoPath = "/api/system-config/logo"`; devuelve `SystemConfigResponse` |
| GET | `/api/system-config/logo` | todos (autenticado) | Descarga el logotipo (`image/png` \| `image/jpeg` \| `image/webp`); respuesta con `X-Content-Type-Options: nosniff` (H-03); 404 `"El logotipo no está configurado"` |

### 9.2 Reglas de cliente obligatorias

1. **Reportes y exportaciones exclusivos de admin:** waiter/kitchen/cashier ⇒ 403 en `/api/reports/**` y `/api/exports/**` (y `POST /api/system-config/logo`). No mostrar botones de reportes a roles de sala; el cajero consulta su caja por los endpoints de M5 (`/api/cash-shifts`).
2. **Fechas `from`/`to` en ISO `YYYY-MM-DD`, inclusivas en UTC** y `from <= to`; si `from > to` el backend responde **400** `"El rango de fechas no es válido"`. Los filtros `userId`/`cashShiftId` son combinables con AND.
3. **`.CSV` viene UTF-8 con BOM** (`EF BB BF`), separador coma, saltos CRLF y decimales con punto: decodificar tal cual; **no reintentar** decodificaciones alternativas ni re-interpretar el separador.
4. **`.XLSX` es un OOXML mínimo** sin estilos ni `sharedStrings`: abrir tal cual con cualquier lector de hojas de cálculo.
5. **El nombre de archivo viene en `Content-Disposition`** (`ventas_…`, `compras_…`, `anulaciones_…` + timestamp UTC `<UTCyyyyMMdd_HHmmss>.<ext>`): usarlo tal cual para la descarga; **no reconstruirlo** en el cliente.
6. **El logo se sube por `POST /api/system-config/logo`** (multipart, part `file`, PNG/JPG/WEBP ≤ 2 MB (validado por magic bytes)) y se referencia SIEMPRE como `logoPath = "/api/system-config/logo"`; nunca guardar ni enviar otra ruta.
7. **Errores uniformes** `{ "error": "mensaje en español" }`: mostrar el mensaje tal cual.
8. **Los totales del backend (RN-02/RN-03/RN-07) son la única verdad:** `totals`, `summary`, `sales`, `voids`, `paymentsByMethod` y `purchases` llegan calculados; **no recalcular** en el cliente.
9. **El CSV neutraliza la inyección de fórmulas (CWE-1236):** las celdas de texto que inician con `=`, `+`, `-`, `@` o tabulación llegan con un apóstrofo prefijado (§11.11 del spec M6): al reimportar, **no tratar dichas celdas como fórmulas** ni quitar el apóstrofo.

### 9.3 Prohibiciones

* **No exponer reportes ni exportaciones a roles de sala** (admin-only; 403 esperado).
* **No enviar `totals`/`summary` en ningún request** (son derivados; el backend los calcula).
* **No crear endpoints de edición de facturación** (RN-07/RNF-06: no existen `PUT/DELETE` de `/api/invoices`; la corrección sigue siendo `POST /api/invoices/{id}/void`).
* **No enviar el logo como base64 en `PUT /api/system-config`:** el logo se sube por multipart a `POST /api/system-config/logo`.
* **No usar etiquetas españolas de métodos en datos** (`"Efectivo Divisa"`…): solo códigos (`CASH_FC`, `REINTEGRATE`); las etiquetas (`paymentMethodLabel`, `statusLabel`) son solo para mostrar.

## 10. Contrato del Módulo 7 — Reservas formales (v1.0)

**Fuente de verdad:** `docs/specs/MODULO7_BACKEND_SPEC.md`. Esta sección es un resumen operativo para el frontend; ante cualquier duda, prevalece la especificación del módulo.

### 10.1 Endpoints

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| GET | `/api/reservations?status=&tableId=&from=&to=` | todos (autenticado) | Lista ASC por `reservationTime`; filtros combinables AND; `status` ∈ `ACTIVE` \| `FULFILLED` \| `CANCELLED`; `from`/`to` ISO `YYYY-MM-DD` inclusivos en UTC; `from > to` ⇒ **400** `"El rango de fechas no es válido"` (patrón M6) |
| GET | `/api/reservations/{id}` | todos (autenticado) | Detalle; **404** `"Reserva no encontrada"` |
| POST | `/api/reservations` | admin, waiter | Body `{ tableId, clientName, clientPhone?, reservationTime }` con `reservationTime` ISO-8601 con zona y **futura**; **201** + `ReservationResponse` |
| PUT | `/api/reservations/{id}` | admin, waiter | Edición restringida a reservas `ACTIVE` (RN-R7): mesa, datos del cliente y hora; re-evalúa mesa de origen/destino; **200**, 404/409 según spec |
| DELETE | `/api/reservations/{id}` | admin, waiter | Cancelación **lógica** (`status` → `CANCELLED`, RN-R5): **200** con la reserva cancelada; **409** `"La reserva ya está cerrada"` si no está `ACTIVE` |
| POST | `/api/reservations/{id}/convert` | admin, waiter | Body `{ clientUuid, dinersCount, clientName?, clientTaxId }` (RN-R6): **201** + `OrderResponse` de M3 (la comanda creada); reserva → `FULFILLED`, mesa → `OCCUPIED` |

### 10.2 Reglas de cliente obligatorias

1. **Estados en inglés, etiquetas aparte:** `status` ∈ `ACTIVE`/`FULFILLED`/`CANCELLED` (comparar solo códigos); `statusLabel` («Activa»/«Cumplida»/«Cancelada») es solo para mostrar (patrón M3 §11.12).
2. **Vigencia (RN-R1):** `reservationTime` debe ser ≥ hora del servidor al crear y no puede quedar en el pasado al editar (400 `"La fecha y hora de la reserva debe ser futura"`). Enviar siempre ISO-8601 con zona (UTC recomendado).
3. **Auto-liberación (RN-R4):** el backend cancela perezosamente —sin scheduler— las reservas `ACTIVE` vencidas hace más de **15 minutos** y libera las mesas `RESERVED` sin reservas activas, en CADA operación de `/api/reservations`. El libro de reservas (Fase 7.2) debe refrescar por polling LAN; **no** implementar temporizadores locales de cancelación.
4. **Múltiples reservas por mesa (RN-R3):** se permiten varias `ACTIVE` por la misma mesa a horas distintas; la mesa permanece `RESERVED` mientras exista al menos una.
5. **Mesa ocupada (RN-R2/RN-R6):** crear/editar sobre mesa `OCCUPIED`/`TO_BILL` ⇒ **409** `"La mesa está ocupada: no se puede reservar"`; convertir ⇒ **409** `"La mesa está ocupada: no se puede convertir la reserva"`.
6. **Conversión reutiliza M3:** `clientUuid` es obligatorio (idempotencia de comandas M3) y la custodia queda en el usuario que convierte; `clientName` del request es opcional (por defecto, el de la reserva).
7. **Errores uniformes** `{ "error": "mensaje en español" }`: mostrar tal cual.

### 10.3 Prohibiciones

* **No implementar borrado físico de reservas:** `DELETE` es lógico (trazabilidad, RN-R5); no existe purga en el API.
* **No marcar reservas `FULFILLED` desde el cliente:** el único camino es `POST /{id}/convert` (decisión del supervisor §9.4); no existen endpoints de estado manual.
* **No enviar `reservationTime` sin zona ni comparar con `statusLabel`:** siempre ISO-8601 con zona y códigos en inglés.
* **No enviar `tableNumberIdentifier`, `statusLabel`, `createdAt` ni `updatedAt` en requests:** son solo lectura; el servidor los resuelve.
* **No reservar ni convertir sobre mesas inactivas/ocupadas en la UI:** el backend responde 409; ocultar la acción (Fase 7.2).

---

## 11. Contrato del Módulo 1 — Autenticación y Terminales (v1.1, 27-11-2026)

**Fuente de verdad:** `docs/specs/diccionario_datos.md` §2.1-§2.3 y las redacciones RF-01/RF-04/RF-05/RNF-04 del documento IEEE 830. Esta sección formaliza endpoints que el frontend ya consume y el estado de conexión real de terminales (acta de completitud IEEE 830, 27-11-2026).

### 11.1 Endpoints de autenticación

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| POST | `/api/auth/login` | público | Body `{ username, password }`; 200 con `{ token, expiresAt, user }`; **401** `"Credenciales inválidas"` (no revela existencia de la cuenta, RF-01) |
| GET | `/api/auth/session` | autenticado | `{ user, openOrders }` — `openOrders` cuenta comandas `OPEN`+`SENT` del usuario (M3 §8.1; **no** cuenta `PREBILL`) |
| POST | `/api/auth/logout` | autenticado | **RF-05**: el backend valida antes de confirmar. **200** `{"message":"Sesión cerrada correctamente"}` si no hay bloqueos; **409** si el usuario tiene comandas `OPEN`/`SENT` (`"No se puede cerrar sesión: el usuario tiene N comandas abiertas o enviadas"`), comandas `PREBILL` por cobrar bajo su custodia (`"No se puede cerrar sesión: el usuario tiene N comandas por cobrar sin concluir"`) o un turno de caja abierto sin cerrar (`"No se puede cerrar sesión: el usuario tiene un turno de caja abierto sin cerrar"`; cierre formal del turno previo, RN-08). Manejo del token en el cliente (ratificado por el usuario): con **200** elimina el token localmente y vuelve al login; con **409** **mantiene la sesión activa** y muestra al usuario la alerta del servidor (explica qué debe concluirse antes de salir); si la petición falla por red, cierra la sesión localmente avisando al usuario |
| POST | `/api/users/{id}/password` | **solo admin** (`ROLE_admin`) | **RF-03, gestión de cuentas (nuevo, publicado en este ciclo)**: body `ChangePasswordRequest { newPassword }` (`@NotBlank`, máx. 72 caracteres). **200** `{"message":"Contraseña actualizada correctamente"}`; **404** `"Usuario no encontrado"` si el id no existe. Reemplaza el hash bcrypt de la cuenta `id`; **los JWT activos NO se invalidan** (sesión stateless de 12 h: el cambio no expulsa sesiones vigentes) |

### 11.2 Terminales (RF-04)

| Método | Ruta | Roles permitidos | Notas para el frontend |
| :--- | :--- | :--- | :--- |
| GET | `/api/terminals` | admin | Lista de terminales registrados (el filtro de seguridad `/api/terminals/**` es solo-admin) |
| POST | `/api/terminals` | admin | Body `{ code, name, areaType }` (`areaType` ∈ `Sala \| Cocina \| Barra \| Caja`); **409** `"El código del terminal ya existe"`; el terminal nace `authorized = false` y `DISCONNECTED` |
| PUT | `/api/terminals/{id}` | admin | Body `{ name, areaType }` (el código no es editable) |
| POST | `/api/terminals/{id}/authorize` | admin | Body `{ authorized: boolean }` — habilita/deshabilita al terminal para operar transacciones (RF-04); **no** cambia su estado de conexión |
| POST | `/api/terminals/{code}/heartbeat` | autenticado | **Única vía que conecta un terminal real** (RF-04): el dispositivo autenticado con el JWT de su operador anuncia su presencia. **404** `"Terminal no encontrado"` si el código no existe; **403** `"El terminal no está autorizado"` si el admin aún no lo habilitó; 200 con el terminal `CONNECTED` |

**Serialización:** `{ id, code, name, areaType, authorized, connectionStatus, connectionStatusLabel, createdAt }`.

* `connectionStatus: "DISCONNECTED" | "CONNECTED"` — código en inglés para comparar (patrón M3 §11.12); `connectionStatusLabel` («Desconectado»/«Conectado») solo para mostrar.
* **Todo terminal inicia `DISCONNECTED`** (no hay datos seed de terminales ni flags simulados). El paso a `CONNECTED` ocurre **solo** con el latido autenticado de un dispositivo real sobre un terminal autorizado. Crear, editar o autorizar un terminal nunca lo conecta.
* **No existe desconexión por timeout ni por logout del operador**: ninguna especificación lo define (decisión documentada del acta del 27-11-2026). Un terminal conectado permanece así hasta reinicio/borrado de la base de desarrollo.
* **Guardia real de acceso (defensa en profundidad):** `/api/terminals/**` es **solo-admin garantizado por el filtro de seguridad** (`SecurityConfig`), con la única excepción del latido `POST /api/terminals/{code}/heartbeat` (autenticado, por diseño RF-04). En este mismo ciclo el `@PreAuthorize` del controlador se alinea a `hasAuthority('ROLE_admin')` por coherencia; la semántica de los endpoints no cambia.
* Errores con cuerpo uniforme `{ "error": "mensaje en español" }`: mostrar el mensaje tal cual.