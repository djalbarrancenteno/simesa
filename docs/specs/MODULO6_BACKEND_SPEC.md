# Especificación Técnica de Backend — Módulo 6: Parametrización, Reportes y Exportación

**Estándar de Referencia:** IEEE 830 / ISO/IEC/IEEE 29148
**Versión:** 1.0
**Fecha:** Noviembre 2026
**Fase:** 6.1 — Solo backend (la UI PWA de configuración, reportes y exportación se especifica en la Fase 6.2)
**Documentos base:** `docs/specs/especificacion_general.md` (§2.3, §2.5, §3 RN-02/03/07/08, §4.6, §5 CH-M06-01..04), `docs/specs/plan_desarrollo.md` (Módulo 6), `docs/specs/checklist.md` (Módulo 6), `docs/specs/diccionario_datos.md` (§6.1–§6.6), `docs/specs/MODULO5_BACKEND_SPEC.md` (§4.7, §6.2–§6.5, §8.1, §9), `docs/specs/FRONTEND_BACKEND_CONTRACT.md`, `docs/requerimentos/RestaurantePWA_Especificacion_Requisitos_IEEE.docx` (RF-30..RF-33 vía distilaciones aprobadas).
**Código de referencia (estado actual):** `backend/src/main/java/com/simesa/backend/` — módulos 1 a 5 en verde (391 pruebas Mockito, tags `checkpoint-module5-backend` / `checkpoint-module5-ok`).

> **Regla de oro:** este documento no crea requerimientos nuevos. Toda funcionalidad aquí descrita es trazable a un RF/RN/CH existente o a una decisión de supervisor citada en §11. Las contradicciones se listan en §12 para arbitraje.

---

## Índice

1. §1 Alcance y trazabilidad
2. §2 Modelo de datos y repositorios
3. §3 Convenciones transversales
4. §4 Contrato REST
5. §5 DTOs nuevos
6. §6 Reglas de negocio aplicadas
7. §7 Seguridad y RBAC
8. §8 Seeder e infraestructura
9. §9 Plan de pruebas exigido
10. §10 Checklist de avance backend
11. §11 Decisiones del supervisor
12. §12 Conflictos abiertos
13. §13 Documentos actualizados
14. §14 Resumen del contrato resultante

---

## 1. Alcance y trazabilidad

### 1.1 Objetivo de la funcionalidad

Cerrar en backend el Módulo 6 (Fase 6.1):

1. **CH-M06-01 (RF-30):** parametrización de identidad del establecimiento (razón social, RIF, dirección, teléfono y logo). El CRUD `GET/PUT /api/system-config` de M5 §4.7 queda **congelado sin cambios**; la única pieza faltante en backend es la **carga y descarga del logotipo** (§4.3).
2. **CH-M06-02 (RF-31):** configuración de tasas de cambio vigentes y alícuotas IVA/IGTF — ya cubierta por `GET/PUT /api/system-config` (M5 §4.7, congelado); se verifica y se deja cubierta.
3. **CH-M06-03 (RF-32):** **reportes operativos** y **balance de caja consolidado** con filtros por fecha (`from`/`to`), cajero (`userId`) y turno (`cashShiftId`) (§4.1 y §4.2).
4. **CH-M06-04 (RF-33):** **exportación** de datos transaccionales — ventas, compras y anulaciones — a formatos estándar abiertos `.CSV` y `.XLSX` para auditoría externa (§4.4).

### 1.2 Trazabilidad CH-M06-xx → endpoints y reglas

| Ítem checklist | Requisito | Endpoints / reglas que lo cubren | Estado backend |
| :--- | :--- | :--- | :--- |
| **CH-M06-01** | RF-30 | `POST /api/system-config/logo`, `GET /api/system-config/logo` (§4.3); `GET/PUT /api/system-config` existente (M5 §4.7, congelado) | Nuevo |
| **CH-M06-02** | RF-31 | `GET/PUT /api/system-config` existente (M5 §4.7) — sin cambios | Cubierto (M5) |
| **CH-M06-03** | RF-32 | `GET /api/reports/cash-balance` (§4.1), `GET /api/reports/operations` (§4.2) | Nuevo |
| **CH-M06-04** | RF-33 | `GET /api/exports/{dataset}?format=` (§4.4) | Nuevo |

**Cobertura transversal:** RN-02/RN-03/RN-07 (los reportes leen valores sellados e inmutables de M5 — subtotal, IVA, IGTF, correlativo, tasa — sin recalcular nada), RN-08 (los reportes no alteran turnos), RNF-02 (consultas de reporte ≤ 3 s: agregación en memoria sobre consultas indexadas, escala LAN), RNF-06/RN-07 (sigue sin existir `PUT/DELETE` de facturación).

### 1.3 Lo que queda para el frontend (Fase 6.2)

| Elemento | Descripción | Dependencia backend |
| :--- | :--- | :--- |
| Pantalla de configuración | Formulario admin de identidad + tasas/alícuotas + logo | `GET/PUT /api/system-config`, `POST/GET /api/system-config/logo` |
| Pantalla de reportes | Filtros y visualización del balance y reporte operativo | `GET /api/reports/*` |
| Exportación | Descarga de archivos para auditoría | `GET /api/exports/{dataset}` |

Las casillas CH-M06-01..04 del checklist **no se marcan** hasta cerrar la Fase 6.2 (mismo patrón que M5 §checklist 74).

---

## 2. Modelo de datos y repositorios

### 2.1 Sin tablas nuevas

**Decisión congelada (§11.1):** el Módulo 6 no crea ninguna tabla. Consume las tablas existentes de M5 (`cash_shifts`, `invoices`, `invoice_details`, `payments`, `void_invoices`, `system_config`, diccionario §6) y M2 (`purchase_invoices`, diccionario §3.4). Sin migraciones; `ddl-auto=update` sin cambios; ninguna columna nueva.

### 2.2 Repositorios (sin cambios o mínimos)

| Repositorio | Uso en M6 | Cambio |
| :--- | :--- | :--- |
| `InvoiceRepository` | `findAllByOrderByEmissionDateDescIdDesc()` (base del filtrado en servicio) | Ninguno |
| `CashShiftRepository` | `findAllByOrderByOpenedAtDesc()` (base del filtrado en servicio) | Ninguno |
| `PaymentRepository` | `findByInvoiceId(...)`, `findByCashShiftIdAndPaymentMethod(...)` | Ninguno |
| `VoidInvoiceRepository` | `findAll()` (JPA) y `findByInvoiceIdIn(...)` | Ninguno |
| `PurchaseInvoiceRepository` | Listado para el dataset `compras` | Si no existe un listado completo, añadir `List<PurchaseInvoice> findAllByOrderByEmissionDateDescIdDesc()` (mismo patrón que `InvoiceRepository`) |
| `UserRepository`, `SystemConfigRepository` | Resolución de nombres y fila 1 | Ninguno |

### 2.3 Propiedades nuevas en `application.properties`
```properties
# --- Módulo 6: Logotipo institucional (CH-M06-01 / RF-30) ---
# Directorio local de subidas (relativo al directorio de trabajo, patrón backup.dir).
simesa.uploads.dir=uploads
# Límites multipart para la carga del logo.
spring.servlet.multipart.max-file-size=2MB
spring.servlet.multipart.max-request-size=3MB
```

`server.port=8080`, `server.address=0.0.0.0` y CORS ya están correctos (M1): sin cambios.

---

## 3. Convenciones transversales

1. Hereda M3 §4.1 / M4 §4.1 / M5 §4.1: prefijo `/api`, `Bearer <JWT>` obligatorio, autoridades `ROLE_<rol>` con `hasAuthority` (nunca `hasRole`), JSON `camelCase` estricto, errores `{"error": "mensaje en español"}`, `200` en consultas, sin paginación, orden determinista en listados.
2. **Filtrado en servicio (decisión congelada §11.2):** los filtros `from`/`to`/`userId`/`cashShiftId` se aplican como predicados en la capa de servicio sobre listados existentes (no se crean métodos de repositorio combinatorios). Justificación: escala LAN, RNF-02 (≤ 3 s), y testeabilidad Mockito pura sin Specifications.
3. **Dinero:** `BigDecimal` escala 2 `HALF_UP`; tasas escala 4; porcentajes escala 2 (igual M5 §2.1.5). Los reportes **nunca recalculan** impuestos: leen los montos sellados de `invoices` (RN-02/RN-03/RN-07).
4. **Solo lectura:** los endpoints de reportes y exportación no escriben nada (`sync_status` y `Auditable` intactos); transacciones `readOnly = true`.
5. Fechas: `LocalDate` ISO (`YYYY-MM-DD`) para filtros; `Instant`/ISO-8601 UTC para marcas de tiempo de respuesta.

---

## 4. Contrato REST

### 4.1 Balance de caja consolidado — `GET /api/reports/cash-balance` (RF-32)

Controlador `ReportController`, servicio `ReportService`.

* **Roles:** `admin` exclusivo (`@PreAuthorize("hasAuthority('ROLE_admin')")`); waiter/kitchen/cashier ⇒ 403 (§11.3).
* **Query params (todos opcionales, combinables con AND):**

| Param | Tipo | Semántica |
| :--- | :--- | :--- |
| `from` | `LocalDate` ISO | Inclutivo: turnos con `opened_at >= from T00:00:00Z` |
| `to` | `LocalDate` ISO | Inclusivo: turnos con `opened_at <= to T23:59:59.999999999Z` |
| `userId` | `number` | Filtra turnos por cajero (`cash_shifts.user_id`) |
| `cashShiftId` | `number` | Filtra el turno exacto (404 si no existe) |

* **Validaciones, en orden (primera falla gana):**
  1. `from` y `to` presentes y `from > to` ⇒ **400** `{"error": "El rango de fechas no es válido"}`.
  2. `cashShiftId` inexistente ⇒ **404** `{"error": "Turno de caja no encontrado"}` (literal M5).
  3. `userId` inexistente ⇒ **404** `{"error": "Usuario no encontrado"}`.
  4. Formato de fecha inválido ⇒ **400** `"Parámetro de la solicitud inválido"` (convención M3 §3.2 para query params).
* **Semántica:** filas por turno (excluyendo del `summary` las facturas anuladas, M5 §6.5) y **totales consolidados = Σ filas**. `finalCountedCashLcu` y `differenceLcu` consolidados solo sobre turnos `CLOSED` (un turno `OPEN` no tiene acta); si no hay turnos cerrados en el alcance ⇒ `null`.
* **Reutilización obligatoria:** el `summary` por turno es el mismo cálculo de M5 (`CashShiftSummaryResponse`: `invoicesCount`, `voidedInvoicesCount`, `totalInvoicedLcu`, `cashPaidLcu`, `cashPaidFc`, `changeGivenLcu`, `changeGivenFc`, `igtfCollectedLcu`, `electronicTotalLcu`, `expectedCashLcu`, `expectedCashFc`, fórmula M5 §6.4). Si el cálculo es privado en `CashShiftService`, se extrae a un componente compartido (p. ej. `CashShiftSummaryCalculator`) **sin cambiar el comportamiento ni las respuestas de M5** (regresión 100% verde).
* **Response 200 — `CashBalanceReportResponse`** (§5):

```json
{
  "from": "2026-11-01",
  "to": "2026-11-30",
  "userId": null,
  "cashShiftId": null,
  "shiftsCount": 1,
  "totals": {
    "invoicesCount": 1,
    "voidedInvoicesCount": 0,
    "subtotalLcu": 620.00,
    "taxLcu": 99.20,
    "igtfLcu": 10.80,
    "salesLcu": 730.00,
    "cashPaidLcu": 449.20,
    "cashPaidFc": 10.00,
    "changeGivenLcu": 90.00,
    "changeGivenFc": 0.00,
    "electronicLcu": 0.00,
    "expectedCashLcu": 570.00,
    "expectedCashFc": 15.00,
    "finalCountedCashLcu": 569.00,
    "differenceLcu": -1.00
  },
  "shifts": [
    {
      "id": 1,
      "userId": 2,
      "cashierName": "Cajero Principal",
      "openedAt": "2026-11-27T10:00:00Z",
      "closedAt": "2026-11-27T18:00:00Z",
      "status": "CLOSED",
      "statusLabel": "Cerrado",
      "initialCashLcu": 200.00,
      "initialCashFc": 5.00,
      "summary": {
        "invoicesCount": 1,
        "voidedInvoicesCount": 0,
        "totalInvoicedLcu": 730.00,
        "cashPaidLcu": 449.20,
        "cashPaidFc": 10.00,
        "changeGivenLcu": 90.00,
        "changeGivenFc": 0.00,
        "igtfCollectedLcu": 10.80,
        "electronicTotalLcu": 0.00,
        "expectedCashLcu": 570.00,
        "expectedCashFc": 15.00
      }
    }
  ]
}
```

  El ejemplo numérico reproduce el turno del ejemplo M5 §6.3 (`FAC-000001`: subtotal 620.00, IVA 99.20, IGTF 10.80, total 730.00; pagos `CASH_FC $10.00` + `CASH_LCU 449.20` con vuelto 90.00; arqueo con conteo 569.00) y es **obligatorio reproducirlo en pruebas** (REP-01).
* **Orden de `shifts`:** `openedAt` ASC, desempate `id` ASC (cronológico para consolidado).
* **Errores:** 400/404 de la lista de validaciones; sin contenido si no hay turnos ⇒ `200` con `shiftsCount: 0`, `shifts: []` y totales en cero (`finalCountedCashLcu`/`differenceLcu` ⇒ `null`).

### 4.2 Reporte operativo — `GET /api/reports/operations` (RF-32)

Controlador `ReportController`, servicio `ReportService`.

* **Roles:** `admin` exclusivo.
* **Query params y validaciones:** idénticos a §4.1 (mismas fechas de corte, mismos errores). Para las **compras** solo aplican `from`/`to` (sobre `emission_date`); `userId`/`cashShiftId` no las filtran (§11.7) y así se documenta en la respuesta.
* **Response 200 — `OperationsReportResponse`** (§5):

```json
{
  "from": "2026-11-01",
  "to": "2026-11-30",
  "userId": null,
  "cashShiftId": null,
  "sales": { "invoicesCount": 1, "subtotalLcu": 620.00, "taxLcu": 99.20, "igtfLcu": 10.80, "totalLcu": 730.00 },
  "voids": { "voidedInvoicesCount": 0, "voidedTotalLcu": 0.00, "reintegratedCount": 0, "wasteCount": 0 },
  "paymentsByMethod": [
    { "paymentMethod": "CASH_LCU", "paymentMethodLabel": "Efectivo LCU", "transactionsCount": 1, "amountPaidLcu": 449.20, "amountPaidFc": 0.00, "changeGivenLcu": 90.00, "changeGivenFc": 0.00 },
    { "paymentMethod": "CASH_FC", "paymentMethodLabel": "Efectivo Divisa", "transactionsCount": 1, "amountPaidLcu": 0.00, "amountPaidFc": 10.00, "changeGivenLcu": 0.00, "changeGivenFc": 0.00 }
  ],
  "purchases": { "invoicesCount": 0, "totalLcu": 0.00 }
}
```

* **Semántica:**
  * `sales`: sobre facturas **no anuladas** del alcance (fecha de corte: `emission_date`): cuenta, Σ subtotal, Σ IVA, Σ IGTF, Σ total.
  * `voids`: sobre facturas **anuladas** del alcance: cuenta, Σ `total_amount` de las anuladas, y conteo por `inventory_action` (`reintegratedCount` = `REINTEGRATE`, `wasteCount` = `WASTE`).
  * `paymentsByMethod`: pagos de facturas **no anuladas** del alcance; una fila por método **con al menos una transacción**; orden fijo del catálogo: `CASH_LCU`, `CASH_FC`, `DEBIT_CARD`, `CREDIT_CARD`, `TRANSFER`, `MOBILE_PAYMENT` (enum M5 §3.1).
  * `purchases`: facturas de compra con `emission_date` en el rango: cuenta y Σ `total_amount`.
* **Errores:** mismos de §4.1.
### 4.3 Logotipo — `/api/system-config/logo` (RF-30, CH-M06-01)

Controlador `SystemConfigController` (se añaden 2 endpoints), servicio `SystemConfigService` (se añaden 2 métodos). `GET/PUT /api/system-config` quedan **congelados** (M5 §4.7).

#### 4.3.1 `POST /api/system-config/logo` (solo admin, multipart/form-data)

* **Request:** part obligatoria `file` (`MultipartFile`).
* **Validaciones, en orden (primera falla gana):**

| Orden | Condición | HTTP | Mensaje |
| :--- | :--- | :--- | :--- |
| 1 | `file` ausente o vacío | 400 | `"El archivo del logotipo es obligatorio"` |
| 2 | Extensión no ∈ {`png`, `jpg`, `jpeg`} (case-insensitive) | 400 | `"El logotipo debe ser un archivo PNG o JPG"` |
| 3 | Tamaño > 2 MiB (2.097.152 bytes) | 400 | `"El logotipo no puede exceder 2 MB"` |
| 4 | Fila `system_config` id=1 inexistente | 404 | `"Configuración del sistema no encontrada"` (literal M5) |

* **Semántica:** escribe el archivo en `${simesa.uploads.dir}/logo.<ext>` (crea el directorio si falta; sobrescribe; elimina el `logo.<ext>` anterior si cambió de extensión); fija `logoPath = "/api/system-config/logo"` (URL canónica, §11.5); guarda la fila 1 con `syncStatus = "SYNCED"`.
* **Response 200:** `SystemConfigResponse` actualizado (mismo DTO de M5).

#### 4.3.2 `GET /api/system-config/logo` (los cuatro roles, autenticado)

* **Semántica:** sirve los bytes del logotipo almacenado. `Content-Type` según extensión: `image/png` o `image/jpeg`. Respuesta cruda (`byte[]` / `ResponseEntity<byte[]>`), **no** envuelta en JSON.
* **Errores:** **404** `{"error": "El logotipo no está configurado"}` si `logoPath` es `null` o el archivo físico no existe.
* **Regla de consistencia con `PUT /api/system-config`:** el PUT de M5 no cambia; una carga posterior fija el `logoPath` canónico. La UI debe usar siempre el `logoPath` devuelto por el upload o por el GET de configuración.

### 4.4 Exportación — `GET /api/exports/{dataset}` (RF-33, CH-M06-04)

Controlador `ExportController`, servicio `ExportService`.

* **Roles:** `admin` exclusivo.
* **Path variable y query params:**

| Param | Valores | Semántica |
| :--- | :--- | :--- |
| `{dataset}` | `sales` \| `purchases` \| `voids` | ventas / compras / anulaciones |
| `format` | `csv` (default) \| `xlsx` | Formato del archivo |
| `from`, `to` | `LocalDate` ISO | Inclutivos sobre `emission_date` (ventas y compras) y `void_invoices.created_at` (anulaciones) |
| `userId` | `number` | ventas: cajero del turno; anulaciones: admin autorizador; **no aplica a compras** (§11.7) |
| `cashShiftId` | `number` | ventas: turno emisor; anulaciones: turno de la factura anulada; **no aplica a compras** |

* **Validaciones, en orden:**
  1. `dataset` inválido ⇒ **400** `{"error": "El tipo de exportación debe ser sales, purchases o voids"}`.
  2. `format` inválido (no vacío ni `csv`/`xlsx`) ⇒ **400** `{"error": "El formato de exportación debe ser csv o xlsx"}`.
  3. `from > to` ⇒ **400** `"El rango de fechas no es válido"`.
  4. `cashShiftId` inexistente ⇒ **404** `"Turno de caja no encontrada..."` — usar literal M5 `"Turno de caja no encontrado"`.
  5. `userId` inexistente ⇒ **404** `"Usuario no encontrado"`.
* **Response 200 (archivo):** `Content-Type: text/csv;charset=UTF-8` (CSV) o `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` (XLSX); cabecera `Content-Disposition: attachment; filename="<dataset-es>_<UTCyyyyMMdd_HHmmss>.<ext>"` con `<dataset-es>` ∈ `ventas` | `compras` | `anulaciones` y timestamp UTC de generación.
* **Datasets y columnas (encabezados en español; una fila por registro; orden cronológico ASC por fecha, desempate id ASC):**

| Dataset | Columnas (una fila por) |
| :--- | :--- |
| `ventas` | `Correlativo, FechaEmision, ComandaId, TurnoId, Cajero, Cliente, RifCliente, Subtotal, IVA, IGTF, Total, TasaCambio, Anulada, NotaAnulacion` — una fila **por factura, incluidas las anuladas** (marca `S`/`N` en `Anulada`; `NotaAnulacion` = `ANU-NNNNNN` o vacío) — §11.6 |
| `compras` | `NumeroFactura, FechaEmision, Proveedor, RifProveedor, Total, RegistradoPor` — una fila por factura de compra |
| `anulaciones` | `NotaAnulacion, FechaAnulacion, FacturaAnulada, TotalFactura, Motivo, AccionInventario, AutorizadoPor` — una fila por nota de anulación; `AccionInventario` = código inglés `REINTEGRATE` \| `WASTE` (regla de códigos en datos, §11.9) |

* **Formato CSV (congelado, §11.4):** UTF-8 **con BOM** (`EF BB BF`); separador coma; saltos de línea CRLF; RFC 4180 (encerrar en comillas dobles los campos que contengan coma, comilla, CR o LF; escapar `"` como `""`); decimales con punto y 2 decimales (tasa con 4); fechas ISO-8601 UTC.
* **Formato XLSX (congelado, §11.4):** ZIP Office Open XML mínimo generado con `java.util.zip` (**sin dependencias nuevas**): entradas obligatorias `[Content_Types].xml`, `_rels/.rels`, `xl/workbook.xml`, `xl/_rels/workbook.xml.rels`, `xl/worksheets/sheet1.xml`; celdas de texto `t="inlineStr"` y numéricas `t="n"`; primera fila de encabezados; nombre de hoja `Ventas` / `Compras` / `Anulaciones`; sin estilos ni `sharedStrings`; escape XML de `&`, `<`, `>`. Generación determinista (misma entrada ⇒ mismos bytes salvo timestamp del nombre de archivo, que va en la cabecera, no en el contenido).
* **Estructura interna exigida:** utilitarios puros y sin estado `com.simesa.backend.util.CsvWriter` (filas `List<List<String>>` → `byte[]`) y `com.simesa.backend.util.XlsxWriter` (hoja `{name, headerRow, rows}` → `byte[]`). El servicio mapea entidades → filas de texto/numeración y delega.

### 4.5 Catálogo de errores de M6 (literales nuevos)

| HTTP | Mensaje (español) | Origen |
| :--- | :--- | :--- |
| 400 | `El rango de fechas no es válido` | `from > to` (reportes y exportación) |
| 400 | `El tipo de exportación debe ser sales, purchases o voids` | `{dataset}` inválido |
| 400 | `El formato de exportación debe ser csv o xlsx` | `format` inválido |
| 400 | `El archivo del logotipo es obligatorio` | `POST /logo` sin part |
| 400 | `El logotipo debe ser un archivo PNG o JPG` | extensión inválida |
| 400 | `El logotipo no puede exceder 2 MB` | tamaño |
| 400 | `Parámetro de la solicitud inválido` | fecha `from`/`to` malformada (convención M3 §3.2) |
| 403 | (handler estándar) | no-admin en `/api/reports/**`, `/api/exports/**`, `POST /api/system-config/logo` |
| 404 | `Turno de caja no encontrado` | filtro `cashShiftId` inexistente (literal M5) |
| 404 | `Usuario no encontrado` | filtro `userId` inexistente |
| 404 | `El logotipo no está configurado` | `GET /logo` sin logo |
| 404 | `Configuración del sistema no encontrada` | fila 1 ausente (literal M5) |
---

## 5. DTOs nuevos (records, `camelCase`, paquete `com.simesa.backend.dto`)

| Record | Campos |
| :--- | :--- |
| `CashBalanceReportResponse` | `from: String, to: String, userId: Integer, cashShiftId: Integer, shiftsCount: int, totals: CashBalanceTotalsResponse, shifts: List<CashBalanceShiftRowResponse>` |
| `CashBalanceTotalsResponse` | `invoicesCount: long, voidedInvoicesCount: long, subtotalLcu: BigDecimal, taxLcu: BigDecimal, igtfLcu: BigDecimal, salesLcu: BigDecimal, cashPaidLcu: BigDecimal, cashPaidFc: BigDecimal, changeGivenLcu: BigDecimal, changeGivenFc: BigDecimal, electronicLcu: BigDecimal, expectedCashLcu: BigDecimal, expectedCashFc: BigDecimal, finalCountedCashLcu: BigDecimal (null), differenceLcu: BigDecimal (null)` |
| `CashBalanceShiftRowResponse` | `id, userId, cashierName: String, openedAt: String, closedAt: String (null), status: String, statusLabel: String, initialCashLcu: BigDecimal, initialCashFc: BigDecimal, summary: CashShiftSummaryResponse` (reutilizado de M5) |
| `OperationsReportResponse` | `from, to, userId, cashShiftId, sales: SalesTotalsResponse, voids: VoidsTotalsResponse, paymentsByMethod: List<PaymentMethodBreakdownResponse>, purchases: PurchasesTotalsResponse` |
| `SalesTotalsResponse` | `invoicesCount: long, subtotalLcu, taxLcu, igtfLcu, totalLcu: BigDecimal` |
| `VoidsTotalsResponse` | `voidedInvoicesCount: long, voidedTotalLcu: BigDecimal, reintegratedCount: long, wasteCount: long` |
| `PaymentMethodBreakdownResponse` | `paymentMethod: String, paymentMethodLabel: String, transactionsCount: long, amountPaidLcu, amountPaidFc, changeGivenLcu, changeGivenFc: BigDecimal` |
| `PurchasesTotalsResponse` | `invoicesCount: long, totalLcu: BigDecimal` |

`statusLabel`/`paymentMethodLabel` se derivan del enum (`getLabel()`, M5 §3.2); nunca se aceptan de entrada. Los montos de `null` permitidos solo donde se indica (`finalCountedCashLcu`, `differenceLcu`, `closedAt`).

---

## 6. Reglas de negocio aplicadas

1. **RN-02/RN-03/RN-07 (lectura de valores sellados):** reportes y exportaciones leen `invoices.subtotal/tax_amount/igtf_amount/total_amount` y `exchange_rate` tal cual fueron sellados en el cobro; **no recalculan** impuestos ni tasas. La anulación es visible pero no reescribe nada.
2. **RN-08 (turno):** los reportes exponen turnos y arqueos existentes; no abren, cierran ni modifican turnos.
3. **RNF-02 (≤ 3 s):** agregación en memoria sobre los listados ya indexados (`emission_date`, `opened_at`); escala LAN de un restaurante.
4. **RNF-06/RN-07 (inalterabilidad):** no existen `PUT/DELETE` de facturación ni de reportes; M6 es de solo lectura salvo el logotipo (fila 1 de `system_config`).

---

## 7. Seguridad y RBAC

| Endpoint | admin | waiter | kitchen | cashier |
| :--- | :---: | :---: | :---: | :---: |
| `GET /api/reports/cash-balance` | ✅ | ❌ | ❌ | ❌ |
| `GET /api/reports/operations` | ✅ | ❌ | ❌ | ❌ |
| `GET /api/exports/{dataset}` | ✅ | ❌ | ❌ | ❌ |
| `POST /api/system-config/logo` | ✅ | ❌ | ❌ | ❌ |
| `GET /api/system-config/logo` | ✅ | ✅ | ✅ | ✅ |

1. Autoridades con `hasAuthority('ROLE_<rol>')` (nunca `hasRole`); denegaciones por `RestAccessDeniedHandler` (403 JSON).
2. El rol `cashier` conserva su visibilidad de turnos propios por los endpoints de M5 (`/api/cash-shifts`), no por los reportes (§11.3).
3. Logotipo: nombre de archivo fijo generado por el servidor (`logo.<ext>`) — nunca se usa el nombre del cliente (evita path traversal); lista blanca de extensiones; `Content-Type` restringido a imágenes (mitiga stored-XSS); límite 2 MB.
4. `SecurityConfig`: sin cambios estructurales (CORS ya permite GET/POST; multipart no requiere configuración adicional más allá de §2.3).

---

## 8. Seeder e infraestructura

1. **`DevDataSeeder`: SIN cambios.** No hay datos maestros nuevos que sembrar: la fila única `system_config` (id=1, defaults M5 §8.1) ya existe y no deben sembrarse turnos, facturas ni compras de reporte.
2. **`application.properties`:** solo las 3 propiedades de §2.3.
3. **`pom.xml`: SIN dependencias nuevas** (regla 100 % offline/LAN de AGENTS.md): CSV con `java.io`/`java.nio`, XLSX con `java.util.zip` (§11.4).
4. **`data.sql`, `SecurityConfig`, CORS, `data.sql` de M1:** sin cambios.

---

## 9. Plan de pruebas (Mockito puro)

**Patrón obligatorio:** JUnit 5 + Mockito, `@ExtendWith(MockitoExtension.class)`, `@Mock` de repositorios/servicios, `@InjectMocks` de servicio/controlador; sin contexto Spring ni MockMvc (doctrina M5 §9). Las **391 pruebas previas deben seguir en verde** sin tocar sus aserciones.

### 9.1 `ReportServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| REP-01 | Balance del ejemplo §4.1 (turno cerrado con 1 factura) | Totales exactos del ejemplo (`salesLcu 730.00`, `expectedCashLcu 570.00`, `differenceLcu −1.00`, …) |
| REP-02 | Balance con factura anulada | La anulada no suma en `sales`/pagos/IGTF; `voidedInvoicesCount` y `voids` visibles (M5 §6.5) |
| REP-03 | Filtros `from`/`to` | Solo turnos con `openedAt` dentro del rango UTC inclusivo |
| REP-04 | Filtro `userId` | Solo turnos del cajero |
| REP-05 | Filtro `cashShiftId` | Solo ese turno |
| REP-06 | `from > to` | 400 `"El rango de fechas no es válido"` |
| REP-07 | `cashShiftId` inexistente | 404 `"Turno de caja no encontrado"` |
| REP-08 | `userId` inexistente | 404 `"Usuario no encontrado"` |
| REP-09 | Sin turnos en el alcance | `shiftsCount 0`, `shifts []`, totales en cero, `finalCountedCashLcu`/`differenceLcu` null |
| REP-10 | Solo turnos OPEN | `finalCountedCashLcu`/`differenceLcu` null; `expectedCash*` sumados |
| REP-11 | Reutilización del `summary` M5 | Cada fila expone `CashShiftSummaryResponse` idéntico al cálculo M5 §6.4 (mismos literales `statusLabel`) |
| REP-12 | Operativo del ejemplo §4.2 | `sales`, `voids`, `paymentsByMethod` (orden de catálogo) y `purchases` exactos |

### 9.2 `ExportServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| EXP-01 | `sales` CSV | BOM `EF BB BF`, encabezados en español, CRLF, decimales con punto, filas ordenadas por fecha ASC |
| EXP-02 | `sales` CSV con campo con coma/comillas | RFC 4180: comillas dobles y `""` escapada |
| EXP-03 | `ventas` incluye anuladas con marca | `Anulada = S` y `NotaAnulacion = ANU-NNNNNN` |
| EXP-04 | `compras` CSV | Columnas §4.4; proveedor y registrador resueltos |
| EXP-05 | `anulaciones` CSV | `AccionInventario` como código `REINTEGRATE`/`WASTE` |
| EXP-06 | `sales` XLSX | `byte[]` es ZIP válido con las 5 entradas obligatorias y `sheet1.xml` con encabezados + filas (verificar con `ZipInputStream`) |
| EXP-07 | XLSX celdas | Texto `inlineStr` con escape XML (`&`, `<`); números `t="n"` con punto decimal |
| EXP-08 | Filenames | `Content-Disposition` con `ventas_…/compras_…/anulaciones_…`, patrón `<dataset-es>_<UTCyyyyMMdd_HHmmss>.<ext>` |
| EXP-09 | `format` ausente | Default `csv` |
| EXP-10 | `format` inválido | 400 `"El formato de exportación debe ser csv o xlsx"` |
| EXP-11 | `dataset` inválido | 400 `"El tipo de exportación debe ser sales, purchases o voids"` |
| EXP-12 | `from > to` | 400 `"El rango de fechas no es válido"` |
| EXP-13 | Filtros por dataset | `userId`/`cashShiftId` filtran ventas y anulaciones; compras ignora esos filtros (§11.7) |
| EXP-14 | Content-Types | `text/csv;charset=UTF-8` y OOXML de §4.4 |
| EXP-15 | CSV con cliente `=HYPERLINK("x","y")` | Celda prefijada con apóstrofo y entrecomillada RFC 4180 (§11.11) |
| EXP-16 | Motivo que inicia con `@` o `-` | Celda prefijada con apóstrofo (§11.11) |
| EXP-17 | Valores normales sin prefijo | Texto sin `-` inicial y celdas numéricas intactas (regresión EXP-01/EXP-02) |
### 9.3 `SystemConfigServiceTest` (adición de logo)

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| LOGO-01 | Upload PNG válido | Guarda `uploads/logo.png`, `logoPath = "/api/system-config/logo"`, `SystemConfigResponse` devuelto |
| LOGO-02 | Upload JPEG cambia extensión | Borra el `logo.png` anterior y guarda `logo.jpeg` |
| LOGO-03 | Sin archivo | 400 `"El archivo del logotipo es obligatorio"` |
| LOGO-04 | Extensión inválida (ej. `gif`, `svg`, `html`) | 400 `"El logotipo debe ser un archivo PNG o JPG"` |
| LOGO-05 | Archivo > 2 MiB | 400 `"El logotipo no puede exceder 2 MB"` |
| LOGO-06 | GET sin logo | 404 `"El logotipo no está configurado"` |
| LOGO-07 | GET con logo | Bytes correctos con `image/png`/`image/jpeg` según extensión |
| LOGO-08 | Upload con fila 1 ausente | 404 `"Configuración del sistema no encontrada"` |

### 9.4 Controladores

| Clase | Casos obligatorios |
| :--- | :--- |
| `ReportControllerTest` | Delegación de params `from/to/userId/cashShiftId` a `ReportService` en ambos GET; propagación de `ApiException` con su estado |
| `ExportControllerTest` | Delegación de `dataset/format/filtros`; respuesta de archivo con Content-Type y Content-Disposition correctos |
| `SystemConfigControllerTest` (nuevos casos) | `POST /logo` delegación multipart (admin); `GET /logo` devuelve bytes; los casos M5 previos intactos |

### 9.5 Criterios de cierre de la fase

1. `mvn test` en verde: 391 previas sin regresiones + nuevas (REP/EXP/LOGO/controladores).
2. Al menos una prueba por endpoint nuevo y por regla de §4.5; reproducción numérica REP-01/REP-12.
3. Sin dependencias nuevas ni llamadas a CDN (AGENTS.md).
4. Sin contexto Spring ni MockMvc en pruebas de unidad.

---

## 10. Checklist de avance backend

### 10.1 Reportes (CH-M06-03)
- [ ] `ReportController` + `ReportService` con `GET /api/reports/cash-balance` y `GET /api/reports/operations` (§4.1/§4.2), admin-only.
- [ ] Filtros `from/to/userId/cashShiftId` con validaciones §4.1 y totales consolidados.
- [ ] Reutilización del `summary` de M5 (componente compartido sin cambios de comportamiento).

### 10.2 Exportación (CH-M06-04)
- [ ] `ExportController` + `ExportService` con `GET /api/exports/{dataset}` (§4.4), admin-only.
- [ ] `CsvWriter` (BOM, CRLF, RFC 4180) y `XlsxWriter` (OOXML mínimo con `java.util.zip`) en `util/`.
- [ ] Datasets ventas/compras/anulaciones con columnas y órdenes de §4.4; Content-Type y filenames correctos.

### 10.3 Parametrización (CH-M06-01/02)
- [ ] `POST /api/system-config/logo` (admin, multipart, validaciones §4.3.1) y `GET /api/system-config/logo` (autenticados) en `SystemConfigController/Service`.
- [ ] Propiedades `simesa.uploads.dir` y multipart en `application.properties` (§2.3).
- [ ] `GET/PUT /api/system-config` de M5 sin cambios (RF-31/RF-30 texto ya cubierto).

### 10.4 Calidad
- [ ] Pruebas §9.1–§9.4 en verde; 391 previas sin regresiones.
- [ ] `FRONTEND_BACKEND_CONTRACT.md` con §9 y nota de estado en `checklist.md` (§13).
- [ ] Revisión de `@security` (RBAC §7, logotipo) y `@auditor` (arquitectura).

---

## 11. Decisiones del supervisor

1. **Sin tablas nuevas:** reportes/exportaciones son agregaciones de solo lectura sobre tablas de M5/M2. Cero migraciones.
2. **Filtrado en servicio (no Specifications):** escala LAN y RNF-02 (≤ 3 s) lo permiten; maximiza testeabilidad Mockito pura y evita explosión combinatoria de finders. Documentado como patrón del módulo.
3. **Reportes y exportaciones admin-only:** RF-32 («reportes operativos y balance de caja consolidados») es función de supervisión/auditoría. El cajero conserva su visibilidad de caja por los endpoints M5 (`/api/cash-shifts`, `summary`). Si en Fase 6.2 el producto pide vista de cajero, es extensión ratificada, no improvisación.
4. **CSV/XLSX sin dependencias:** AGENTS.md prohíbe CDNs y exige dependencias locales; añadir Apache POI introduce descarga nueva y riesgo de compatibilidad con Spring Boot 4.1.2 sin beneficio esencial. El XLSX mínimo OOXML con `java.util.zip` es un formato estándar abierto (ECMA-376) y auditável; CSV sigue RFC 4180 con BOM para compatibilidad Excel.
5. **`logoPath` canónico `/api/system-config/logo`:** el RF-30 exige logo parametrizable; sin upload el campo sería un path inútil para la PWA. El upload (multipart, admin) es la forma estándar; el archivo vive en `${simesa.uploads.dir}` (patrón `backup.dir`) y se sirve con Content-Type de imagen (mitiga stored-XSS).
6. **Dataset `ventas` incluye facturas anuladas con marca:** para auditoría externa (RF-33) el archivo debe reflejar todo lo emitido; los totales de los reportes (RF-32) siguen excluyendo anuladas de `sales` y las muestran en `voids` (M5 §6.5).
7. **`userId`/`cashShiftId` no aplican a compras:** las compras no tienen cajero ni turno en su modelo; se aplica solo el rango de fechas. Documentado en el contrato §9.
8. **Orden cronológico ASC en exportaciones** (auditoría: lectura natural) y `openedAt` ASC en el balance; los listados interactivos de M5 mantienen su orden DESC congelado.
9. **`AccionInventario` como código inglés** (`REINTEGRATE`/`WASTE`): regla de jerarquía del proyecto (códigos en datos, etiquetas para presentación). El frontend puede traducir al mostrar.
10. **Fila única `system_config` y `PUT` de M5 intactos:** cerrar CH-M06-01/02 en backend = CRUD existente + logo; el checklist no se marca hasta la Fase 6.2 (UI).
11. **Neutralización de inyección de fórmulas CSV (CWE-1236) — hallazgo H-01 de @security, ratificado por @supervisor 27-11-2026:** toda celda de **texto** de los CSV exportados cuyo primer carácter sea `=`, `+`, `-`, `@` o tabulación se prefija con un apóstrofo (`'`) antes del escape RFC 4180, para que Excel/LibreOffice no la interprete como fórmula al reimportar el archivo de auditoría. Aplica a los campos de texto provenientes de datos de usuario (`Cliente`, `RifCliente`, `Motivo`, `Cajero`, `Proveedor`, `RegistradoPor`) de los datasets `ventas`, `compras` y `anulaciones`. Las celdas **numéricas** (Subtotal, IVA, IGTF, Total, TasaCambio) no se tocan: un valor que parsea como número (p. ej. un negativo legítimo como `-100.00`) se mantiene numérico; los negativos de reportes (`differenceLcu`) viven en JSON, no en CSV. Los tests EXP-15..17 (§9.2) cubren la regla.
12. **Instanciación manual del `CashShiftSummaryCalculator` en `CashShiftService` — ratificada por @supervisor (27-11-2026, seguimiento de auditoría):** el componente compartido se construye dentro del propio servicio (`new CashShiftSummaryCalculator(...)` con los mismos repositorios) y no se inyecta por constructor: así se preserva la firma congelada del constructor de 5 argumentos y las 391 pruebas Mockito de M5 quedan sin cambios (regresión 100% verde). Candidata a refactor (inyección por constructor + actualización de los tests de M5) en mantenimiento posterior.

---

## 12. Conflictos abiertos

1. **Literal docx de RF-30..RF-33:** esta fase usa las distilaciones aprobadas (`plan_desarrollo.md`, `checklist.md`, diccionario §6). No se re-extrajo el IEEE para M6 (ahorro de cuota). Si la Fase 6.2 detecta un requisito literal no cubierto (p. ej. formatos de reporte específicos), reportarlo a `@supervisor` para arbitraje antes de implementar.
2. Ningún otro conflicto con módulos cerrados: M6 es de solo lectura sobre M5 y no toca contratos existentes.
3. **Pendiente para Fase 6.2 (hardening opcional del logotipo — hallazgo H-03 de @security, decisión del @supervisor: diferido):** añadir validación de magic number del PNG/JPG en `POST /api/system-config/logo` y la cabecera `X-Content-Type-Options: nosniff` en `GET /api/system-config/logo`. Riesgo residual aceptado bajo: el upload es exclusivo del administrador y la descarga fuerza `Content-Type` de imagen; se implementa en la Fase 6.2 junto con la pantalla de configuración.

---

## 13. Documentos actualizados por esta fase

| Documento | Cambio | Responsable |
| :--- | :--- | :--- |
| `docs/specs/MODULO6_BACKEND_SPEC.md` | Creado (este documento) | `@supervisor` (transcrito por `@backend`) |
| `docs/specs/FRONTEND_BACKEND_CONTRACT.md` | Nueva §9 «Contrato del Módulo 6» | `@backend` |
| `docs/specs/checklist.md` | Nota de estado de la Fase 6.1 bajo Módulo 6 (casillas sin marcar) | `@backend` |

---

## 14. Resumen del contrato resultante

| Método | Ruta | Roles | Notas |
| :--- | :--- | :--- | :--- |
| GET | `/api/reports/cash-balance?from=&to=&userId=&cashShiftId=` | admin | Balance por turno + totales consolidados (RF-32) |
| GET | `/api/reports/operations?from=&to=&userId=&cashShiftId=` | admin | Ventas sin anuladas, anulaciones, pagos por método, compras (RF-32) |
| GET | `/api/exports/{dataset}?format=&from=&to=&userId=&cashShiftId=` | admin | `sales|purchases|voids` × `csv|xlsx`; archivo adjunto (RF-33) |
| POST | `/api/system-config/logo` | admin | multipart `file` PNG/JPG ≤ 2 MB; fija `logoPath` canónico (RF-30) |
| GET | `/api/system-config/logo` | todos | Bytes del logo (`image/png`/`image/jpeg`); 404 si no configurado |
| GET/PUT | `/api/system-config` | todos / admin | Congelado M5 §4.7 (RF-30/RF-31) |