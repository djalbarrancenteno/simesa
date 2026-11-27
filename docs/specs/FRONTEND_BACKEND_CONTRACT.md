# Contrato de Integración Frontend ↔ Backend (SIMESA)

Este documento define las reglas obligatorias de integración entre el frontend (`frontend/src/`) y el backend Spring Boot (`backend/`). Cualquier módulo nuevo o refactorización debe cumplir este contrato antes de ejecutar `tsc`, `vite build` o `vitest`.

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
* **Propiedades comunes verificadas del backend:**
  * Estados activos: `isActive: boolean` (en terminales: `authorized: boolean`).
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
| PATCH | `/api/tables/{id}/status` | admin, waiter, cashier | Body `{ "status": "RESERVED" }` |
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