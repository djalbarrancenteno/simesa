# Especificación Técnica de Backend — Módulo 5: Turnos de Caja, Precuenta, Pagos Mixtos, IGTF y Facturación

**Estándar de Referencia:** IEEE 830 / ISO/IEC/IEEE 29148
**Versión:** 1.0
**Fecha:** Noviembre 2026
**Fase:** 5.1 — Solo backend (el frontend PWA de caja se especifica en una fase posterior)
**Documentos base:** `docs/specs/especificacion_general.md` (§2.5, §3 RN-01/02/03/07/08, §4.4, §5 CH-M05-01..06), `docs/specs/diccionario_datos.md` (§6, §7), `docs/specs/checklist.md` (Módulo 5), `docs/specs/plan_desarrollo.md` (Módulo 5), `docs/specs/MODULO3_BACKEND_SPEC.md` (§2.5, §4.5, §5, §7.2, §11.1), `docs/specs/MODULO4_BACKEND_SPEC.md` (§4.4.4, §6.2, §6.3, §11.8, §11.16), `docs/requerimentos/RestaurantePWA_Especificacion_Requisitos_IEEE.docx` (RF-21..RF-24, RF-34, RF-35, RNF-02, RNF-06, RN-01..RN-08, §1.2 límites), `docs/requerimentos/secuencia_facturacion_calculo_cobro_mixto.png` (orden de liquidación).
**Código de referencia (estado actual):** `backend/src/main/java/com/simesa/backend/` — módulos 1 a 4 en verde (293 pruebas, Mockito puro, tag `checkpoint-module4-backend`).

> **Regla de oro:** este documento no crea requerimientos nuevos. Toda funcionalidad aquí descrita es trazable a un RF/RN/CH existente o a una decisión ratificada explícitamente citada. Las contradicciones detectadas entre fuentes se resuelven en **§11 Decisiones y desviaciones** o se listan en **§12 Conflictos abiertos** para arbitraje del `@supervisor`.

---

## Índice

1. [§1 Alcance y trazabilidad](#1-alcance-y-trazabilidad)
2. [§2 Modelo de datos final](#2-modelo-de-datos-final)
3. [§3 Enumeraciones y serialización JSON](#3-enumeraciones-y-serialización-json)
4. [§4 Contrato REST](#4-contrato-rest)
5. [§5 Matriz de permisos por rol](#5-matriz-de-permisos-por-rol)
6. [§6 Motor de liquidación, cobro mixto y arqueo](#6-motor-de-liquidación-cobro-mixto-y-arqueo)
7. [§7 Interacción con transiciones existentes](#7-interacción-con-transiciones-existentes)
8. [§8 Cambios en DevDataSeeder e infraestructura](#8-cambios-en-devdataseeder-e-infraestructura)
9. [§9 Plan de pruebas exigido a @qa](#9-plan-de-pruebas-exigido-a-qa)
10. [§10 Checklist de avance backend](#10-checklist-de-avance-backend)
11. [§11 Decisiones y desviaciones](#11-decisiones-y-desviaciones)
12. [§12 Conflictos abiertos](#12-conflictos-abiertos)
13. [§13 Documentos actualizados](#13-documentos-actualizados)
14. [§14 Resumen del contrato resultante](#14-resumen-del-contrato-resultante)

---

## 1. Alcance y trazabilidad

### 1.1 Objetivo de la funcionalidad

Habilitar en el backend el ciclo de caja del Módulo 5: apertura, arqueo y cierre de turnos de caja con fondo inicial en moneda local y divisas (RF-34, RN-08); generación de precuenta detallada con subtotales, impuestos y equivalentes en divisas (RF-21); motor de liquidación multimoneda con desglose de base imponible, IVA e IGTF selectivo sobre efectivo en divisas (RF-22, RN-02); registro de cobros con métodos mixtos, validación de referencias y cálculo/registro exacto de vueltos (RF-23); emisión del comprobante administrativo de venta con correlativo único consecutivo, cierre de comanda y liberación de mesa (RF-24, RN-03, RN-06, RN-07); anulación de facturas por el Administrador con motivo y acción de inventario (RF-35, RN-07); y consulta/modificación de la parametrización fiscal y cambiaria que el módulo consume (`system_config`, RF-30/RF-31, tabla del diccionario §6.6).

El flujo operativo cubierto es el aprobado en `especificacion_general.md` §4.4 (pantalla de Facturación y Caja), pasos 1–7.

**Fuera de alcance de esta fase (Fase 5.1):** interfaz PWA de caja (pantallas, impresión del comprobante — límite §1.2 del docx: «impresiones sobre formatos preimpresos mediante servicios de impresión estándar»), reportes operativos y balance de caja consolidado (RF-32, CH-M06-03), exportación .CSV/.XLSX (RF-33, CH-M06-04), administración UI completa de parámetros (CH-M06-01/02 se cierran en M6; en M5.1 solo se expone el CRUD mínimo de `system_config` que la caja consume), conciliación bancaria automatizada (excluida por el docx §1.2).

### 1.2 Trazabilidad CH-M05-xx → endpoints y reglas

| Ítem checklist | Requisito | Endpoints / reglas que lo cubren | Estado backend |
| :--- | :--- | :--- | :--- |
| **CH-M05-01** | RF-34, RN-08 | `POST /api/cash-shifts`, `GET /api/cash-shifts`, `GET /api/cash-shifts/active`, `GET /api/cash-shifts/{id}`, `POST /api/cash-shifts/{id}/close` (§4.2); arqueo §6.4 | Cubierto |
| **CH-M05-02** | RF-21 | `POST /api/orders/{id}/prebill` (§4.3); transición `OPEN/SENT→PREBILL` + mesa `TO_BILL` ya existente (`OrderService.applyStatusTransition`, M3 §7.2) | Cubierto |
| **CH-M05-03** | RF-22, RN-02 | Motor de liquidación §6.2/§6.3 (subtotal → IVA → total → IGTF → vuelto); `system_config` (§4.7) | Cubierto |
| **CH-M05-04** | RF-23 | `POST /api/orders/{id}/payments` (§4.4): métodos mixtos, `referenceNumber` obligatorio en electrónicos, cobertura y vuelto | Cubierto |
| **CH-M05-05** | RF-24, RN-03, RN-06, RN-07 | Efecto atómico del cobro §4.4.4 (Invoice `FAC-%06d` con `exchange_rate` sellada §11.15 + detalles + pagos + `order→PAID` + mesa `AVAILABLE`); RNF-06 inmutabilidad (sin PUT/DELETE de facturas); `GET /api/invoices`, `GET /api/invoices/{id}` (§4.5) | Cubierto |
| **CH-M05-06** | RF-35 | `POST /api/invoices/{id}/void` (§4.6): solo admin, motivo obligatorio, nota `ANU-%06d` (ratificada por el usuario, §11.16), `REINTEGRATE`/`WASTE`, reversión de ingresos del turno (§6.5) | Cubierto |

**Cobertura transversal:** RN-08 (turno abierto exigido en `POST /payments`, §4.4.3 regla 2), RN-01 (ya implementada en `OrderService`, revalidada en el cobro), RN-06 (liberación de mesa vía `applyStatusTransition`), RNF-06/RN-07 (las facturas no se editan ni eliminan: no existen endpoints `PUT/DELETE /api/invoices`), RNF-02 (consultas de arqueo/balance ≤ 3 s: consultas simples sobre índices, sin cálculos pesados).

### 1.3 Lo que queda para el frontend (Fase 5.2)

| Elemento | Descripción | Dependencia backend |
| :--- | :--- | :--- |
| Apertura de turno | Formulario de fondo inicial (Bs y divisas) | `POST /api/cash-shifts` |
| Pantalla de caja | Lista de mesas `TO_BILL` → precuenta → cobro | `GET /api/tables?status=TO_BILL`, `POST /api/orders/{id}/prebill` |
| Cobro mixto | Formulario de métodos múltiples con desglose servidor | `POST /api/orders/{id}/payments` |
| Impresión de comprobante | Vía servicios de impresión estándar del navegador/servidor (límite docx §1.2) | `GET /api/invoices/{id}` |
| Arqueo | Ingreso del efectivo contado y acta de sobrante/faltante | `POST /api/cash-shifts/{id}/close` |
| Configuración | Formulario admin de empresa/tasas | `GET/PUT /api/system-config` |

### 1.4 Lo que queda para M6

| Elemento pendiente | Motivo |
| :--- | :--- |
| Reportes de operaciones y balance de caja consolidado con filtros | RF-32, CH-M06-03 (Should Have) |
| Exportación .CSV/.XLSX de ventas/anulaciones/compras | RF-33, CH-M06-04 (Should Have) |
| Parametrización UI completa (identidad, respaldos) | CH-M06-01/02 — el CRUD mínimo de `system_config` queda en M5.1 por dependencia de caja (§11.18) |
| Cola de impresión térmica | Diferida desde M4 §11.1 |

---

## 2. Modelo de datos final

### 2.1 Convenciones del modelo

1. Hereda íntegras las convenciones de M3 §2.1 / M4 §2.1: entidades que extienden `com.simesa.backend.model.Auditable` (`created_at`, `updated_at` en UTC vía `ZoneOffset.UTC`, `sync_status`), tablas y columnas físicas en `snake_case` inglés conforme al diccionario §6, atributos Java y claves JSON en `camelCase`, PK `Integer` con `GenerationType.IDENTITY`, **regla UTC** (el servidor sella sus propias marcas) y `sync_status = 'SYNCED'` en toda escritura de M5 (doctrina M3 §11.8: la caja es una pantalla online de LAN).
2. **Sin migraciones manuales:** `ddl-auto=update` crea las seis tablas nuevas (`cash_shifts`, `invoices`, `invoice_details`, `payments`, `void_invoices`, `system_config`). El DDL de §2.8 es el contrato de referencia para la revisión de `@database`; el diccionario §6 ya describe estas tablas (a diferencia de M4, aquí el diccionario ya contiene el esquema: los ajustes menores — columnas heredadas de `Auditable` y códigos de estado en inglés — se documentan en §11.19 y quedan pendientes de actualización para `@database`).
3. **Moneda de facturación (decisión congelada):** la factura se emite en moneda local (LCU = Bolívares). `subtotal`, `taxAmount`, `igtfAmount`, `totalAmount` en LCU. Los pagos registran `amountPaidLcu` y `amountPaidFc` según el método (§4.4.3 regla 5). La tasa `exchangeRate` de `system_config` convierte FC→LCU para la liquidación y para los equivalentes informativos de la precuenta.
4. **Modelo de IVA aditivo (decisión congelada, diccionario §6.2):** `subtotal` = «monto subtotal antes de impuestos»; `totalAmount = subtotal + taxAmount + igtfAmount`. Compatible con RF-22 («desglosando la base imponible, el Impuesto al Valor Agregado (IVA)»).
5. **Dinero:** `BigDecimal` en todos los montos; escala 2 (`DECIMAL(12,2)`) para montos facturados y pagados; `exchange_rate DECIMAL(12,4)`; redondeo `HALF_UP` (§6.2 regla R).
6. **Inmutabilidad (RNF-06/RN-07):** las tablas `invoices` e `invoice_details` no tienen endpoints de edición ni borrado; la corrección es exclusively la anulación (§4.6). No hay `is_active` ni soft delete en ninguna tabla de M5.

### 2.2 Tabla `cash_shifts`

**Propósito:** turnos de caja de los cajeros con fondo inicial en LCU y divisas, arqueo y cierre formal (RN-08, diccionario §6.1).

**Entidad JPA:** `CashShift` (paquete `com.simesa.backend.model`).

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `user_id` | `INTEGER` | NOT NULL | — | FK → `users(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_cash_shifts_user_id`) |
| `opened_at` | `TIMESTAMP WITH TIME ZONE` | NOT NULL | — | UTC, sellado por el servidor al abrir |
| `closed_at` | `TIMESTAMP WITH TIME ZONE` | NULL | — | UTC, sellado al cerrar |
| `initial_cash_lcu` | `DECIMAL(12,2)` | NOT NULL | `0.00` | `>= 0` |
| `initial_cash_fc` | `DECIMAL(12,2)` | NOT NULL | `0.00` | `>= 0` |
| `final_counted_cash` | `DECIMAL(12,2)` | NULL | — | Efectivo contado en LCU al arqueo (§11.14: un solo campo, conteo en Bs) |
| `status` | `VARCHAR(30)` | NOT NULL | `'OPEN'` | Enum `CashShiftStatus` (§3) |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` (§11.19) |

Índices: `idx_cash_shifts_user_id (user_id)`, `idx_cash_shifts_status (status)`.

> **RN-08 · un solo turno abierto por cajero:** se garantiza en la capa de servicio con `existsByUserIdAndStatus(userId, OPEN)` + bloqueo pesimista sobre la fila de `users` en la misma transacción (mismo patrón que RN-06, M3 §11.5: H2 no soporta índices únicos parciales y el despliegue es una única instancia LAN).

### 2.3 Tabla `invoices`

**Propósito:** cabecera del comprobante administrativo de venta (RN-03 correlativo único, RN-07 inmutable; diccionario §6.2).

**Entidad JPA:** `Invoice` (paquete `com.simesa.backend.model`).

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `order_id` | `INTEGER` | NOT NULL | — | FK → `orders(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_invoices_order_id`) |
| `cash_shift_id` | `INTEGER` | NOT NULL | — | FK → `cash_shifts(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_invoices_cash_shift_id`); turno **abierto del usuario autenticado** al cobrar (RN-08) |
| `sequential_number` | `VARCHAR(50)` | NOT NULL | — | `UNIQUE` (`uk_invoices_sequential_number`); formato `FAC-%06d` (§11.3) |
| `emission_date` | `TIMESTAMP WITH TIME ZONE` | NOT NULL | — | UTC de emisión, sellada por el servidor |
| `subtotal` | `DECIMAL(12,2)` | NOT NULL | — | Antes de impuestos (IVA aditivo) |
| `tax_amount` | `DECIMAL(12,2)` | NOT NULL | — | IVA (16.00 % por defecto de `system_config`) |
| `igtf_amount` | `DECIMAL(12,2)` | NOT NULL | `0.00` | IGTF sobre efectivo en divisas (RN-02), en LCU |
| `total_amount` | `DECIMAL(12,2)` | NOT NULL | — | `= subtotal + tax_amount + igtf_amount` |
| `client_name` | `VARCHAR(150)` | NOT NULL | — | Resolución §11.7 (nunca NULL) |
| `client_tax_id` | `VARCHAR(30)` | NOT NULL | — | Resolución §11.7 (nunca NULL) |
| `exchange_rate` | `DECIMAL(12,4)` | NOT NULL | — | **Sello de la tasa usada en la emisión** (decisión ratificada por el usuario, 27-11-2026; §11.15): snapshot de `system_config.exchange_rate` al cobrar; atributo Java `exchangeRate` |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` (§11.19) |

Índices: `idx_invoices_order_id (order_id)`, `idx_invoices_cash_shift_id (cash_shift_id)`, `idx_invoices_emission_date (emission_date)`.

> **Sello de tasa (decisión ratificada por el usuario, 27-11-2026, §11.15):** la factura guarda la `exchange_rate` con la que fue emitida (snapshot de `system_config` en el cobro), para auditabilidad de comprobantes inmutables (RN-07) y verificación LCU↔FC perpetua — precedente del legacy `FacturaVenta.tasa_cambio_bcv`. Las alícuotas (IVA/IGTF) no se sellan (el diccionario §6.2 no las define): quedan evidenciadas por `subtotal`/`tax_amount`/`igtf_amount` y son re-derivables. La columna `exchange_rate` **no figura en el diccionario §6.2 original**; su incorporación al diccionario es transferencia pendiente para `@database` (§13, patrón M3 §11.12).

### 2.4 Tabla `invoice_details`

**Propósito:** snapshot de las líneas facturadas (diccionario §6.3).

**Entidad JPA:** `InvoiceDetail`.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `invoice_id` | `INTEGER` | NOT NULL | — | FK → `invoices(id)` `ON DELETE CASCADE` / `ON UPDATE CASCADE` (`fk_invoice_details_invoice_id`) |
| `product_name` | `VARCHAR(150)` | NOT NULL | — | Snapshot del nombre vigente al cobrar |
| `quantity` | `INTEGER` | NOT NULL | — | `>= 1` |
| `unit_price` | `DECIMAL(12,2)` | NOT NULL | — | Precio unitario **efectivo** (incluye el costo de modificadores, §11.10) |
| `subtotal` | `DECIMAL(12,2)` | NOT NULL | — | `= quantity × unit_price` |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` (§11.19) |

Índice: `idx_invoice_details_invoice_id (invoice_id)`.

> **Regla de snapshot:** se crea una fila por ítem **no anulado** de la comanda al momento del cobro; nunca se recalcula (doctrina M3 §4.5.4). Σ `invoice_details.subtotal` = `invoices.subtotal` (garantía del servicio, §6.2 paso 1).

### 2.5 Tabla `payments`

**Propósito:** pagos parciales/totales de una factura con soporte de pagos mixtos y vueltos (RF-23, diccionario §6.4).

**Entidad JPA:** `Payment`.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `invoice_id` | `INTEGER` | NOT NULL | — | FK → `invoices(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_payments_invoice_id`) |
| `payment_method` | `VARCHAR(50)` | NOT NULL | — | Enum `PaymentMethod` (§3) |
| `amount_paid_lcu` | `DECIMAL(12,2)` | NOT NULL | `0.00` | `>= 0`; obligatorio `> 0` en `CASH_LCU` y electrónicos |
| `amount_paid_fc` | `DECIMAL(12,2)` | NOT NULL | `0.00` | `>= 0`; obligatorio `> 0` en `CASH_FC` |
| `reference_number` | `VARCHAR(100)` | NULL | — | Obligatorio (no vacío) en métodos electrónicos (RF-23); sin verificación externa (límite docx §1.2) |
| `change_given_lcu` | `DECIMAL(12,2)` | NOT NULL | `0.00` | Vuelto entregado en LCU; se registra **solo en el último pago en efectivo** (§6.2 paso 8) |
| `change_given_fc` | `DECIMAL(12,2)` | NOT NULL | `0.00` | Vuelto entregado en divisas; misma regla |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | `created_at`/`updated_at` en diccionario §6.4; `sync_status` heredado (§11.19) |

Índice: `idx_payments_invoice_id (invoice_id)`.

### 2.6 Tabla `void_invoices`

**Propósito:** anulación formal de una factura, autorizada por el Administrador, con motivo y acción de inventario (RF-35, RN-07; diccionario §6.5).

**Entidad JPA:** `VoidInvoice`.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `invoice_id` | `INTEGER` | NOT NULL | — | FK → `invoices(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_void_invoices_invoice_id`); única fila por factura (409 si ya anulada) |
| `user_id` | `INTEGER` | NOT NULL | — | FK → `users(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_void_invoices_user_id`); administrador autorizador |
| `reason` | `TEXT` | NOT NULL | — | Motivo obligatorio en español |
| `inventory_action` | `VARCHAR(30)` | NOT NULL | — | Enum `InventoryAction` (§3): `REINTEGRATE` / `WASTE` |
| `sequential_number` | `VARCHAR(50)` | NOT NULL | — | `UNIQUE` (`uk_void_invoices_sequential_number`); formato `ANU-%06d` (decisión ratificada por el usuario, 27-11-2026; §11.16); atributo Java `sequentialNumber` |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | `created_at` en diccionario §6.5; `updated_at`/`sync_status` heredados (§11.19) |

Índices: `idx_void_invoices_invoice_id (invoice_id)`, `idx_void_invoices_user_id (user_id)`.

> **Correlativo `ANU-%06d` (decisión ratificada por el usuario, 27-11-2026, §11.16):** RF-35 exige «su propio número correlativo» para la nota de anulación y RN-03 correlatividad «por cada serie». La columna `sequential_number` **no figura en el diccionario §6.5 original**; su incorporación al diccionario es transferencia pendiente para `@database` (§13, patrón M3 §11.12). La serie es propia, única, consecutiva y sin saltos, asignada por el servidor con el mismo mecanismo que `FAC-` (bloqueo pesimista sobre el máximo + `UNIQUE` de respaldo, §4.6 regla 5).

### 2.7 Tabla `system_config`

**Propósito:** fila única de parámetros globales: identidad del establecimiento, tasa de cambio y alícuotas (RF-30, RF-31; diccionario §6.6).

**Entidad JPA:** `SystemConfig`.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | — | PK; **fila única `id = 1`**, creada por el seeder (§8.1) |
| `company_name` | `VARCHAR(150)` | NOT NULL | — | `@NotBlank` |
| `company_tax_id` | `VARCHAR(30)` | NOT NULL | — | `@NotBlank` |
| `address` | `TEXT` | NOT NULL | — | `@NotBlank` |
| `phone` | `VARCHAR(50)` | NOT NULL | — | `@NotBlank` |
| `logo_path` | `VARCHAR(255)` | NULL | — | Opcional |
| `exchange_rate` | `DECIMAL(12,4)` | NOT NULL | — | `> 0` (Bs por divisa) |
| `iva_percentage` | `DECIMAL(5,2)` | NOT NULL | `16.00` | `>= 0` |
| `igtf_percentage` | `DECIMAL(5,2)` | NOT NULL | `3.00` | `>= 0` |
| `updated_at` | — | NOT NULL | — | En diccionario §6.6; `created_at`/`sync_status` heredados (§11.19) |

### 2.8 DDL de referencia (H2)

```sql
CREATE TABLE cash_shifts (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  user_id INT NOT NULL,
  opened_at TIMESTAMP WITH TIME ZONE NOT NULL,
  closed_at TIMESTAMP WITH TIME ZONE,
  initial_cash_lcu DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  initial_cash_fc DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  final_counted_cash DECIMAL(12,2),
  status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT fk_cash_shifts_user_id FOREIGN KEY (user_id)
      REFERENCES users (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE invoices (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  order_id INT NOT NULL,
  cash_shift_id INT NOT NULL,
  sequential_number VARCHAR(50) NOT NULL,
  emission_date TIMESTAMP WITH TIME ZONE NOT NULL,
  subtotal DECIMAL(12,2) NOT NULL,
  tax_amount DECIMAL(12,2) NOT NULL,
  igtf_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_amount DECIMAL(12,2) NOT NULL,
  client_name VARCHAR(150) NOT NULL,
  client_tax_id VARCHAR(30) NOT NULL,
  exchange_rate DECIMAL(12,4) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_invoices_sequential_number UNIQUE (sequential_number),
  CONSTRAINT fk_invoices_order_id FOREIGN KEY (order_id)
      REFERENCES orders (id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_invoices_cash_shift_id FOREIGN KEY (cash_shift_id)
      REFERENCES cash_shifts (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE invoice_details (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  invoice_id INT NOT NULL,
  product_name VARCHAR(150) NOT NULL,
  quantity INT NOT NULL,
  unit_price DECIMAL(12,2) NOT NULL,
  subtotal DECIMAL(12,2) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT fk_invoice_details_invoice_id FOREIGN KEY (invoice_id)
      REFERENCES invoices (id) ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE TABLE payments (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  invoice_id INT NOT NULL,
  payment_method VARCHAR(50) NOT NULL,
  amount_paid_lcu DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  amount_paid_fc DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  reference_number VARCHAR(100),
  change_given_lcu DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  change_given_fc DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT fk_payments_invoice_id FOREIGN KEY (invoice_id)
      REFERENCES invoices (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE void_invoices (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  invoice_id INT NOT NULL,
  user_id INT NOT NULL,
  reason TEXT NOT NULL,
  inventory_action VARCHAR(30) NOT NULL,
  sequential_number VARCHAR(50) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_void_invoices_sequential_number UNIQUE (sequential_number),
  CONSTRAINT fk_void_invoices_invoice_id FOREIGN KEY (invoice_id)
      REFERENCES invoices (id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_void_invoices_user_id FOREIGN KEY (user_id)
      REFERENCES users (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE system_config (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  company_name VARCHAR(150) NOT NULL,
  company_tax_id VARCHAR(30) NOT NULL,
  address TEXT NOT NULL,
  phone VARCHAR(50) NOT NULL,
  logo_path VARCHAR(255),
  exchange_rate DECIMAL(12,4) NOT NULL,
  iva_percentage DECIMAL(5,2) NOT NULL DEFAULT 16.00,
  igtf_percentage DECIMAL(5,2) NOT NULL DEFAULT 3.00,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL
);

CREATE INDEX idx_cash_shifts_user_id ON cash_shifts (user_id);
CREATE INDEX idx_cash_shifts_status ON cash_shifts (status);
CREATE INDEX idx_invoices_order_id ON invoices (order_id);
CREATE INDEX idx_invoices_cash_shift_id ON invoices (cash_shift_id);
CREATE INDEX idx_invoices_emission_date ON invoices (emission_date);
CREATE INDEX idx_invoice_details_invoice_id ON invoice_details (invoice_id);
CREATE INDEX idx_payments_invoice_id ON payments (invoice_id);
CREATE INDEX idx_void_invoices_invoice_id ON void_invoices (invoice_id);
CREATE INDEX idx_void_invoices_user_id ON void_invoices (user_id);
```

> `ddl-auto=update` crea las seis tablas automáticamente sobre bases H2 existentes (sin columnas nuevas sobre tablas previas). El DDL es el contrato de referencia para `@database`.

### 2.9 Repositorios requeridos

| Repositorio | Métodos mínimos |
| :--- | :--- |
| `CashShiftRepository` (nuevo) | `existsByUserIdAndStatus`, `findByUserIdAndStatus`, `findByStatus`, `findByUserId`, `findAllByOrderByOpenedAtDesc`, `findTopByUserIdAndStatusOrderByOpenedAtDesc` (turno activo), `findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) |
| `InvoiceRepository` (nuevo) | `findByCashShiftId`, `findByOrderId`, `findAllByOrderByEmissionDateDescIdDesc`, `findTopByOrderBySequentialNumberDesc` **con `@Lock(PESSIMISTIC_WRITE)`** (correlativo, §4.4.4), `countByCashShiftId` |
| `InvoiceDetailRepository` (nuevo) | `findByInvoiceId` |
| `PaymentRepository` (nuevo) | `findByInvoiceId`, `findByCashShiftIdAndPaymentMethod` (vía join, §6.4) |
| `VoidInvoiceRepository` (nuevo) | `findByInvoiceId`, `existsByInvoiceId`, `findByInvoiceIdIn`, `findTopByOrderBySequentialNumberDesc` **con `@Lock(PESSIMISTIC_WRITE)`** (correlativo `ANU-%06d`, §4.6 regla 5) |
| `SystemConfigRepository` (nuevo) | `findById(1)` (fila única; sin más métodos) |
| `OrderItemRepository` (existente) | `findByOrderId` (snapshot de líneas; sin cambios) |
| `ItemModifierRepository` (existente) | `findByOrderItemId` (precio efectivo, §11.10) |
| `RecipeRepository`, `SupplyRepository`, `ProductRepository`, `InventoryAdjustmentRepository`, `SupplyReservationRepository` (existentes) | Sin cambios; usados por la anulación `REINTEGRATE`/`WASTE` (§4.6) |

### 2.10 Entidades legacy a eliminar

**Decisión congelada (reemplazo legacy limpio):** se eliminan `FacturaVenta`, `PagoFactura`, `ParametroSistema` y sus tres repositorios. Verificado en el código actual: **ningún servicio ni controlador las referencia** (las únicas 6 apariciones son las propias entidades y sus repositorios; consulta realizada sobre `backend/src`).

| Archivo | Acción |
| :--- | :--- |
| `model/FacturaVenta.java` | Eliminar |
| `model/PagoFactura.java` | Eliminar |
| `model/ParametroSistema.java` | Eliminar |
| `repository/FacturaVentaRepository.java` | Eliminar |
| `repository/PagoFacturaRepository.java` | Eliminar |
| `repository/ParametroSistemaRepository.java` | Eliminar |

**Justificación:**

1. **Esquema físico divergente del diccionario §6:** `facturas_venta` (`id_factura`, `numero_control`, `tasa_cambio_bcv`, `subtotal_usd`, `monto_iva_usd`, `base_igtf_usd`, `monto_igtf_usd`, `total_final_bs`) modela una factura **en USD** con total en Bs, contradiciendo la decisión congelada de moneda LCU y las columnas del diccionario §6.2 (`subtotal`/`tax_amount`/`igtf_amount`/`total_amount` en LCU). Mantener dos modelos paralelos perpetúa la ambigüedad de cuál es la fuente de verdad.
2. **RN-07/RNF-06:** el modelo legacy no tiene notas de anulación ni snapshot de detalles, y su `numero_control` no sigue el correlativo `FAC-%06d` congelado (RN-03).
3. **Cierra la deuda de M3 §11.1:** la «cirugía mínima» que ajustó `FacturaVenta.order` al tipo `CustomerOrder` era un parche de compilación explícitamente provisional («no se implementa nada más de M5»); esta fase lo sustituye por el modelo definitivo.
4. `parametros_sistema` (`tasa_bcv_vigente`, `alicuota_iva`, `alicuota_igtf`) es sustituido por `system_config` (fila única `id=1`), que añade identidad completa del establecimiento exigida por RF-30 para los comprobantes.

Las tablas físicas `facturas_venta`, `pagos_factura`, `parametros_sistema` quedan huérfanas en bases H2 existentes (`ddl-auto=update` no borra). No se ejecuta `DROP` automático; se documenta como limpieza manual opcional para `@database` (mismo tratamiento que las tablas legacy de M3 §2.10).

---

## 3. Enumeraciones y serialización JSON

### 3.1 Catálogo de enumeraciones nuevas

**Decisión congelada:** códigos en inglés MAYÚSCULAS persistidos y serializados; etiqueta en español expuesta en `*Label`/`paymentMethodLabel` de las respuestas; `@JsonCreator` estricto (doctrina M3 §3.2/§11.12, misma forma que `OrderStatus`).

| Enum Java | Código JSON | Etiqueta español | Columna | Literal del diccionario que sustituye |
| :--- | :--- | :--- | :--- | :--- |
| `CashShiftStatus` | `OPEN` | Abierto | `cash_shifts.status` | `'Abierto'` (§6.1) |
| `CashShiftStatus` | `CLOSED` | Cerrado | `cash_shifts.status` | `'Cerrado'` (§6.1) |
| `PaymentMethod` | `CASH_LCU` | Efectivo LCU | `payments.payment_method` | `Efectivo LCU` (§6.4) |
| `PaymentMethod` | `CASH_FC` | Efectivo Divisa | `payments.payment_method` | `Efectivo Divisa` (§6.4) |
| `PaymentMethod` | `DEBIT_CARD` | Tarjeta Débito | `payments.payment_method` | `Tarjeta Débito` (§6.4) |
| `PaymentMethod` | `CREDIT_CARD` | Tarjeta Crédito | `payments.payment_method` | `Tarjeta Crédito` (§6.4) |
| `PaymentMethod` | `TRANSFER` | Transferencia | `payments.payment_method` | `Transferencia` (§6.4) |
| `PaymentMethod` | `MOBILE_PAYMENT` | Pago Móvil | `payments.payment_method` | `Pago Móvil` (§6.4) |
| `InventoryAction` | `REINTEGRATE` | Reintegrar | `void_invoices.inventory_action` | `'reintegrate'` (§6.5) |
| `InventoryAction` | `WASTE` | Merma | `void_invoices.inventory_action` | `'waste'` (§6.5) |

`OrderStatus`, `TableStatus`, `ItemStatus` (M3/M4) no cambian. La equivalencia completa de estados de M5 se incorporará al diccionario §5.6 por `@database` (§13).

### 3.2 Implementación exigida

Mismo patrón literal de `OrderStatus` (M3 §3.2): constructor con `label`, `@JsonValue getCode() { return name(); }`, `getLabel()`, `@JsonCreator fromCode(String)` estricto sin `trim()`/`toUpperCase()` — un valor distinto produce `400 {"error": "Cuerpo de la solicitud inválido"}` en body y `400 {"error": "Parámetro de la solicitud inválido"}` en query params (`?status=foo`).

Reglas obligatorias:

1. `@Enumerated(EnumType.STRING)` con `@Column(length = …)` acorde al DDL de §2.8.
2. Prohibido persistir o serializar etiquetas en español (regla de jerarquía del proyecto).
3. `statusLabel` / `paymentMethodLabel` / `inventoryActionLabel` se calculan en el `from(...)` del response; nunca se aceptan como entrada.
4. Los servicios comparan con el enum (`PaymentMethod.CASH_FC`), nunca con literales de cadena.

### 3.3 Clases y paquetes

| Clase | Paquete | Notas |
| :--- | :--- | :--- |
| `CashShiftStatus`, `PaymentMethod`, `InventoryAction` | `com.simesa.backend.model.enums` | Nuevas |
| `CashShift`, `Invoice`, `InvoiceDetail`, `Payment`, `VoidInvoice`, `SystemConfig` | `com.simesa.backend.model` | Extienden `Auditable` |
| `CashShiftService`, `InvoiceService`, `SystemConfigService` | `com.simesa.backend.service` | Nuevos (§4) |
| `CashShiftController`, `InvoiceController`, `SystemConfigController`, `PrebillController`* | `com.simesa.backend.controller` | *el endpoint de precuenta vive en `PrebillController` (`POST /api/orders/{id}/prebill`); los demás recursos en sus controladores |

---

## 4. Contrato REST

### 4.1 Reglas transversales

1. Hereda todas las reglas de M3 §4.1 / M4 §4.1: prefijo `/api`, `Bearer <JWT>` obligatorio, autoridades `ROLE_<rol>` con `hasAuthority` (nunca `hasRole`), JSON `camelCase` estricto, errores `{"error": "mensaje en español"}`, `201` en altas, `200` en consultas/actualizaciones, sin paginación, orden determinista en listados.
2. **Caja 100 % online:** ningún endpoint de M5 participa en `POST /api/orders/sync`; la sincronización offline (M3 §6.3.1) sigue rechazando crear comandas en `PREBILL`/`PAID` y las transiciones de cobro requieren turno abierto y correlativo del servidor (RN-03/RN-08 no son offline-safe). Ver §6.6.
3. `PATCH` ya está permitido en CORS (M3 §11.15); los métodos nuevos de M5 son `GET`/`POST`/`PUT`, ya habilitados en `SecurityConfig`.
4. El `userId` y el rol se resuelven del `SecurityContext` con `SecurityUtils.getCurrentUserId(userRepository)` / `getCurrentUserRole()` (M4); **ningún** request de M5 acepta `userId` explícito.
5. Toda escritura fija `syncStatus = "SYNCED"` (doctrina M3 §11.8).

### 4.2 Turnos de caja — `/api/cash-shifts`

Controlador `CashShiftController`, servicio `CashShiftService`.

#### 4.2.1 `POST /api/cash-shifts` (apertura, RF-34)

* **Roles:** `cashier`, `admin` (RF-34 «Cajero o Administrador»).
* **Request `CashShiftOpenRequest`:**

| Campo | Tipo | Validación | Mensaje de error |
| :--- | :--- | :--- | :--- |
| `initialCashLcu` | `number` | opcional, `@DecimalMin("0.0")`, default `0.00` | `"El fondo inicial en moneda local no puede ser negativo"` |
| `initialCashFc` | `number` | opcional, `@DecimalMin("0.0")`, default `0.00` | `"El fondo inicial en divisas no puede ser negativo"` |

* **Semántica:** `user_id` = usuario autenticado (nunca del body); `opened_at = ahora UTC`; `status = OPEN`.
* **Response 201:** `CashShiftResponse` (§4.2.6).
* **Reglas, en orden:**
  1. RN-un-turno: `existsByUserIdAndStatus(userId, OPEN)` → **409** `{"error": "Ya tiene un turno de caja abierto"}`. Garantizado con bloqueo pesimista sobre la fila de `users` (§2.2).
* **Errores:** `400` validación; `409` turno duplicado.

#### 4.2.2 `GET /api/cash-shifts?userId=&status=`

* **Roles:** `admin` (todos), `cashier` (solo los propios).
* **Query params (opcionales, combinables con AND):**

| Param | Tipo | Semántica |
| :--- | :--- | :--- |
| `userId` | `number` | Filtra por cajero. `admin` puede indicar cualquiera; `cashier` solo el propio |
| `status` | `string` (enum) | `OPEN` \| `CLOSED` |

* **Filtro implícito (documentado):** si el rol es `cashier`, el filtro se fuerza a `userId` autenticado aunque el param venga ausente o distinto — si `cashier` envía un `userId` distinto del propio → **403** `{"error": "Solo un administrador puede consultar turnos de otros cajeros"}`.
* **Response 200:** `CashShiftResponse[]` ordenado por `openedAt` DESC, desempate `id` DESC.
* **Errores:** `400` enum inválido; `403` filtro ajeno.

#### 4.2.3 `GET /api/cash-shifts/active`

* **Roles:** `cashier`, `admin`.
* **Semántica:** turno `OPEN` del usuario autenticado (para pintar el estado de caja en la PWA).
* **Response 200:** `CashShiftResponse` con `summary` (§4.2.6).
* **Errores:** **404** `{"error": "No tiene un turno de caja abierto"}`.

#### 4.2.4 `GET /api/cash-shifts/{id}`

* **Roles:** `admin` (cualquiera), `cashier` (solo propio → **403** `{"error": "Solo un administrador puede consultar turnos de otros cajeros"}`).
* **Response 200:** `CashShiftResponse` **con resumen de cobros del turno** (`summary`, §4.2.6). El resumen excluye las facturas anuladas (§6.5).
* **Errores:** **404** `{"error": "Turno de caja no encontrado"}`; `403` ajeno.

#### 4.2.5 `POST /api/cash-shifts/{id}/close` (arqueo, RF-34)

* **Roles:** `cashier` (solo su turno; ajeno → `403` `"Solo el cajero del turno o un administrador pueden cerrarlo"`), `admin` (cualquiera, supervisión).
* **Request `CashShiftCloseRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `finalCountedCash` | `number` | `@NotNull`, `@DecimalMin("0.0")` | `"El efectivo contado no puede ser negativo"` / `"El efectivo contado es obligatorio"` |

* **Semántica (arqueo, §6.4):** `final_counted_cash` = efectivo contado físicamente **en LCU** (§11.14); el servicio calcula `expectedCashLcu` (fórmula congelada §6.4), `expectedCashFc` (informativo) y `difference = finalCountedCash − expectedCashLcu`; sella `closed_at = ahora UTC`, `status = CLOSED`.
* **Response 200:** `CashShiftCloseResponse` (§4.2.7). **Idempotencia de error:** si ya está cerrado → **409** `{"error": "El turno de caja ya está cerrado"}` (no se re-arquea; el acta es inmutable).
* **Errores:** `400` validación; `403` ajeno; `404` turno inexistente; `409` ya cerrado.

#### 4.2.6 `CashShiftResponse`

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `userId` | `number` | Cajero |
| `userFullName` | `string` | Nombre del cajero |
| `openedAt` | `string` | ISO-8601 UTC |
| `closedAt` | `string \| null` | `null` si abierto |
| `initialCashLcu` | `number` | Fondo inicial Bs |
| `initialCashFc` | `number` | Fondo inicial divisas |
| `finalCountedCash` | `number \| null` | Conteo del arqueo |
| `status` | `string` | `OPEN` \| `CLOSED` |
| `statusLabel` | `string` | `Abierto` \| `Cerrado` |
| `expectedCashLcu` | `number \| null` | Solo si `CLOSED` (§6.4) |
| `expectedCashFc` | `number \| null` | Solo si `CLOSED` (informativo) |
| `difference` | `number \| null` | Solo si `CLOSED`: `finalCountedCash − expectedCashLcu` (positivo = sobrante, negativo = faltante) |
| `differenceLabel` | `string \| null` | `Sobrante` \| `Faltante` \| `Cuadrado` |
| `summary` | `object \| null` | Solo en `/{id}`, `/active` y `close`: `invoicesCount`, `voidedInvoicesCount`, `totalInvoicedLcu`, `cashPaidLcu`, `cashPaidFc`, `changeGivenLcu`, `changeGivenFc`, `igtfCollectedLcu`, `electronicTotalLcu`, `expectedCashLcu`, `expectedCashFc` (todos sobre facturas **no anuladas**, §6.5) |
| `createdAt` / `updatedAt` | `string` | ISO-8601 UTC |

#### 4.2.7 `CashShiftCloseResponse`

`CashShiftResponse` con `status = CLOSED` y los campos del acta poblados: `finalCountedCash`, `expectedCashLcu`, `expectedCashFc`, `difference`, `differenceLabel`, `summary`, `closedAt`.

### 4.3 Precuenta — `POST /api/orders/{id}/prebill` (RF-21)

Controlador `PrebillController`, servicio `InvoiceService.generatePrebill`.

* **Roles:** `cashier`, `admin` (§11.6: divergencia consciente respecto al literal «Mesonero o Cajero» de RF-21).
* **Request:** sin cuerpo.
* **Semántica idempotente:**
  * Comanda `OPEN` o `SENT` → aplica la transición `→PREBILL` reutilizando `OrderService.applyStatusTransition` (RN-01 sin ítems `PENDING`/`PREPARING`, custodia, matriz M3 §7.2, mesa → `TO_BILL`) y devuelve la precuenta calculada. `201 Created`.
  * Comanda ya `PREBILL` → **200** con la misma precuenta recalculada (los ítems no son editables en `PREBILL`, así que el contenido coincide; tras una reversión `PREBILL→OPEN` con cambios, la nueva precuenta refleja los ítems vigentes). **No se persiste la precuenta**: es una vista calculada; la persistencia es el estado `PREBILL` de la comanda.
* **Response (`PrebillResponse`):**

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `orderId` | `number` | Comanda |
| `tableNumberIdentifier` | `string` | Mesa |
| `dinersCount` | `number` | — |
| `clientName` | `string \| null` | De la comanda (para el cobro, §11.7) |
| `clientTaxId` | `string \| null` | — |
| `items` | `PrebillItemResponse[]` | Por ítem **no anulado**, orden `id` ASC |
| `items[].productName` | `string` | Nombre vigente (mismo criterio M3) |
| `items[].quantity` | `number` | — |
| `items[].unitPrice` | `number` | Snapshot base |
| `items[].modifiersTotal` | `number` | Σ `additionalCost` del ítem |
| `items[].lineTotal` | `number` | `quantity × (unitPrice + modifiersTotal)` (= `lineTotal` de M3) |
| `subtotal` | `number` | LCU; Σ `lineTotal` (§6.2 paso 1) |
| `taxRate` | `number` | `ivaPercentage` vigente |
| `taxAmount` | `number` | LCU (§6.2 paso 2) |
| `igtfRate` | `number` | `igtf_percentage` vigente, **informativo** (RF-21 «impuestos estimados»: la alícuota se muestra) |
| `igtfAmount` | `number` | Siempre `0.00` en precuenta: el IGTF depende de los pagos (RN-02, §6.2 paso 5) |
| `totalAmount` | `number` | `= subtotal + taxAmount` (LCU) |
| `exchangeRate` | `number` | Tasa vigente FC→LCU |
| `subtotalFc` | `number` | `subtotal / exchangeRate`, redondeado 2 dec (informativo, RF-21 «en la moneda base y en la moneda secundaria») |
| `taxAmountFc` | `number` | Ídem |
| `totalAmountFc` | `number` | Ídem |
| `company` | `object` | `{companyName, companyTaxId, address, phone, logoPath}` de `system_config` (RF-30: reflejados «de forma estándar en los comprobantes de venta y precuentas») |
| `status` / `statusLabel` | `string` | Estado de la comanda tras la operación (`PREBILL`/`Precuenta`) |

* **Reglas, en orden:**
  1. Comanda existe → `404` `"Comanda no encontrada"`.
  2. Al menos un ítem no anulado → `409` `{"error": "La comanda no tiene ítems para facturar"}` (§11.20: evita correlativos gastados en comprobantes vacíos).
  3. Si `OPEN`/`SENT`: delega a `OrderService.applyStatusTransition(order, PREBILL, userId, role, null)` → RN-01 (`409` `"No se puede generar la precuenta: existen ítems pendientes o en preparación"`, literal M3), custodia y matriz de roles.
  4. Cálculo de la vista (§6.2 pasos 1–3 + equivalentes FC).
* **Errores heredados adicionales:** `409` `"No se puede modificar una comanda cobrada"` / `"No se puede modificar una comanda anulada"` (terminales M3).

### 4.4 Cobro — `POST /api/orders/{id}/payments` (RF-23, RF-24)

Controlador `InvoiceController`, servicio `InvoiceService.collectPayment`. **Transaccional y atómico** (§4.4.4).

#### 4.4.1 Request `CollectPaymentRequest`

```json
{
  "payments": [
    { "paymentMethod": "CASH_FC",  "amountPaidFc": 10.00 },
    { "paymentMethod": "CASH_LCU",  "amountPaidLcu": 449.20 },
    { "paymentMethod": "MOBILE_PAYMENT", "amountPaidLcu": 120.00, "referenceNumber": "PMP-889900" }
  ],
  "clientName": "María Pérez",
  "clientTaxId": "V-12345678",
  "changeCurrency": "LCU"
}
```

| Campo | Tipo | Obligatorio | Validación | Mensaje |
| :--- | :--- | :---: | :--- | :--- |
| `payments` | `array` | Sí | `@NotEmpty`, `@Size(max = 10)` (§11.22) | `"Debe indicar al menos un método de pago"` / `"El número de pagos excede el máximo de 10"` |
| `payments[].paymentMethod` | `string` (enum) | Sí | `@NotNull` | `"El método de pago es obligatorio"`; enum inválido ⇒ `400` `"Cuerpo de la solicitud inválido"` |
| `payments[].amountPaidLcu` | `number` | No (default 0) | `@DecimalMin("0.0")` | `"Los montos del pago no pueden ser negativos"` |
| `payments[].amountPaidFc` | `number` | No (default 0) | `@DecimalMin("0.0")` | Ídem |
| `payments[].referenceNumber` | `string` | Ver regla 5 | `@Size(max = 100)` | `"El número de referencia no puede exceder 100 caracteres"` |
| `clientName` | `string` | No | `@Size(max = 150)` | `"El nombre del cliente no puede exceder 150 caracteres"` |
| `clientTaxId` | `string` | No | `@Size(max = 30)` | `"La identificación fiscal no puede exceder 30 caracteres"` |
| `changeCurrency` | `string` | No | `"LCU"` \| `"FC"` (§11.8) | `"La moneda del vuelto debe ser LCU o FC"` |

> **Campos servidoreside no admitidos en el request:** `sequentialNumber`, `emissionDate` y `exchangeRate` no se envían nunca (RN-03; sello de tasa §11.15). El DTO no los define y Jackson ignora propiedades desconocidas: el servidor nunca lee un correlativo, una fecha de emisión ni una tasa del cliente.

#### 4.4.2 Roles

`cashier`, `admin` (RF-23 «al Cajero» + admin como superusuario de la matriz M3). `waiter` y `kitchen` → `403` en `@PreAuthorize`.

#### 4.4.3 Reglas de negocio, en este orden (primera falla gana)

1. **Comanda existe** → `404` `"Comanda no encontrada"`.
2. **RN-08 (turno abierto del usuario en sesión):** existe un `CashShift` con `status = OPEN` del **usuario autenticado** (aplica a `cashier` y a `admin`, §11.23) → si no: `409` `{"error": "No tiene un turno de caja abierto"}`. Ese turno será `invoice.cash_shift_id`.
3. **Estado de la comanda:**
   * `PREBILL` → continúa (la precuenta es paso previo explícito del flujo §4.4: pasos 2→4; §11.9, sin auto-prebill).
   * `OPEN`/`SENT` → `409` `{"error": "La comanda debe estar en estado PREBILL antes del cobro"}`.
   * `PAID` → `409` `"No se puede modificar una comanda cobrada"` (literal M3; cobro duplicado, docx §1.2 «sin fraccionamiento»: un único proceso de cobro consolidado por comanda).
   * `CANCELLED` → `409` `"No se puede modificar una comanda anulada"`.
4. **RN-01 revalidada** (dentro de la transacción): ningún ítem `PENDING`/`PREPARING` → `409` `"No se puede cobrar: existen ítems pendientes o en preparación"` (literal M3). Al menos un ítem no anulado → `409` `"La comanda no tiene ítems para facturar"`.
5. **Coherencia por método** (RF-23 «solicitando el número de referencia en pagos electrónicos»):

| Método | `amountPaidLcu` | `amountPaidFc` | `referenceNumber` | Errores (`400`) |
| :--- | :--- | :--- | :--- | :--- |
| `CASH_LCU` | **> 0 obligatorio** | debe ser `0`/ausente | no aplica | `"El pago en efectivo local debe indicar un monto en moneda local"` / `"El pago en efectivo local no puede registrar monto en divisas"` |
| `CASH_FC` | debe ser `0`/ausente | **> 0 obligatorio** | no aplica | `"El pago en efectivo en divisas debe indicar un monto en divisas"` / `"El pago en divisas no puede registrar monto en moneda local"` |
| `DEBIT_CARD` / `CREDIT_CARD` / `TRANSFER` / `MOBILE_PAYMENT` | **> 0 obligatorio** (se registran en LCU, decisión congelada §2.1.3) | debe ser `0`/ausente | **no vacío** | `"Los pagos electrónicos se registran en moneda local"` / `"El número de referencia es obligatorio para pagos electrónicos"` |

   La referencia **no** se verifica contra bancos (límite docx §1.2: «la verificación de referencias de pago móvil y transferencias será manual», §11.21).
6. **Liquidación** (§6.2 pasos 1–6, con `exchangeRate`/`ivaPercentage`/`igtfPercentage` vigentes de `system_config`).
7. **Cobertura (RF-23 «validando que la suma cubre el total adeudado»):** `Σ(amountPaidLcu + amountPaidFc × exchangeRate) ≥ subtotal + taxAmount` (el **total de la precuenta**, §6.2 paso 7) → si no: `409` `{"error": "El monto pagado no cubre el total adeudado"}`.
8. **Vuelto** (§6.2 paso 8): si `vueltoTotal > 0`, se registra en el **último pago en efectivo** del arreglo (último elemento con método `CASH_LCU` o `CASH_FC`) como `changeGivenLcu` o `changeGivenFc` según `changeCurrency` (default §11.8). Restricción: el vuelto no puede exceder el efectivo entregado en su moneda (Bs entregados = `Σ amountPaidLcu + igtfAmount`, §6.2 paso 8b) → si no se puede cubrir: `409` `{"error": "El vuelto excede el efectivo entregado"}`.

#### 4.4.4 Efecto atómico (una sola transacción `@Transactional`)

1. **Correlativo (RN-03):** `invoiceRepository.findTopByOrderBySequentialNumberDesc()` con `@Lock(PESSIMISTIC_WRITE)` → `FAC-%06d` con `(último + 1)`. Formato congelado: `FAC-000001`, `FAC-000002`, … único, consecutivo, **sin saltos**, asignado por el servidor; **el cliente nunca lo envía**. La restricción `uk_invoices_sequential_number` es la red de seguridad (violación ⇒ `409` de integridad y reintento). La ordenación lexicográfica es válida por el relleno a 6 dígitos. Justificación de concurrencia: bloqueo pesimista + instancia única de backend en LAN (precedente M3 §11.5).
2. **`Invoice`:** `order`, `cashShift` (turno `OPEN` del autenticado), `sequentialNumber`, `emissionDate = ahora UTC`, `subtotal`, `taxAmount`, `igtfAmount`, `totalAmount`, `exchangeRate` (**sello de la tasa usada**: snapshot de `system_config.exchangeRate` al cobrar, decisión ratificada por el usuario §11.15), `clientName`/`clientTaxId` resueltos por §11.7 (`request` → comanda → `"Consumidor final"`/`"-"`).
3. **`InvoiceDetail` por ítem no anulado:** `productName` (snapshot), `quantity`, `unitPrice` efectivo (incluye modificadores, §11.10), `subtotal = quantity × unitPrice`. Σ = `subtotal` de la factura.
4. **`Payment` por elemento del arreglo:** método, montos, `referenceNumber`, y vueltos (`changeGivenLcu`/`changeGivenFc`) **solo en el último pago en efectivo**.
5. **Transición `PREBILL→PAID`** delegada a `OrderService.applyStatusTransition(order, PAID, userId, role, null)` — único punto que escribe `order.setStatus` (doctrina M3 §7.4) — que también libera la mesa a `AVAILABLE` (RN-06) y revalida RN-01/matriz.
6. Persistencia en el orden: invoice → details → payments → transición; cualquier fallo revierte todo (atomicidad).

* **Response 201:** `InvoiceResponse` (§4.5.2) completo.
* **Errores:** los de §4.4.3 más `400` de validación de Bean Validation.

### 4.5 Facturas — `/api/invoices` (consulta, RF-24/RNF-06)

#### 4.5.1 `GET /api/invoices?cashShiftId=&orderId=`

* **Roles:** `admin` (todas), `cashier` (solo las de **sus propios turnos**; filtro implícito por `cash_shift.user_id` — una factura ajena vía filtros no se expone; si `cashier` filtra por un turno ajeno → lista vacía, sin `403` para no filtrar existencia, §11.24).
* **Query params (opcionales, combinables AND):** `cashShiftId` (`number`), `orderId` (`number`).
* **Response 200:** `InvoiceResponse[]` ordenado por `emissionDate` DESC, desempate `id` DESC.
* **Errores:** `404` `"Turno de caja no encontrado"` / `"Comanda no encontrada"` si el filtro referencia recursos inexistentes (coherente con M3 §4.3.3).

#### 4.5.2 `GET /api/invoices/{id}`

* **Roles:** `admin`; `cashier` solo si la factura pertenece a uno de sus turnos → `403` `"Solo un administrador puede consultar facturas de otros turnos"`.
* **Response 200:** `InvoiceResponse`:

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `sequentialNumber` | `string` | `FAC-NNNNNN`, solo lectura, asignado por el servidor |
| `orderId` | `number` | Comanda liquidada |
| `tableNumberIdentifier` | `string \| null` | Mesa histórica de la comanda |
| `cashShiftId` | `number` | Turno emisor |
| `cashierName` | `string` | Cajero del turno |
| `emissionDate` | `string` | ISO-8601 UTC |
| `clientName` / `clientTaxId` | `string` | Facturado (§11.7) |
| `subtotal` / `taxAmount` / `igtfAmount` / `totalAmount` | `number` | LCU; `totalAmount = subtotal + taxAmount + igtfAmount` |
| `exchangeRate` | `number` | Tasa sellada en la emisión (snapshot de `system_config` al cobrar; **solo lectura**, decisión ratificada por el usuario §11.15) |
| `details` | `InvoiceDetailResponse[]` | `{id, productName, quantity, unitPrice, subtotal}`, orden `id` ASC |
| `payments` | `PaymentResponse[]` | `{id, paymentMethod, paymentMethodLabel, amountPaidLcu, amountPaidFc, referenceNumber, changeGivenLcu, changeGivenFc}`, orden `id` ASC |
| `voided` | `boolean` | `true` si existe fila en `void_invoices` (derivado, no columna) |
| `noteSequentialNumber` | `string \| null` | Número de la nota de anulación emitida (`ANU-NNNNNN`, §11.16) si `voided = true`; si no `null` |
| `voidReason` | `string \| null` | Motivo de la anulación |
| `voidInventoryAction` | `string \| null` | `REINTEGRATE` \| `WASTE` |
| `voidedAt` | `string \| null` | `created_at` de la anulación |
| `voidedByUserId` | `number \| null` | Administrador autorizador |
| `createdAt` / `updatedAt` | `string` | ISO-8601 UTC |

* **Errores:** `404` `{"error": "Factura no encontrada"}`; `403` ajena.

> **No existen** `PUT` ni `DELETE` de facturas ni de detalles (RN-07/RNF-06: «queda prohibida la edición física (UPDATE) o eliminación física (DELETE)»). La única corrección es `POST /{id}/void`.

### 4.6 Anulación — `POST /api/invoices/{id}/void` (RF-35)

Controlador `InvoiceController`, servicio `InvoiceService.voidInvoice`. **Exclusivo admin** (RF-35 «exclusivamente al Administrador»): `@PreAuthorize("hasAuthority('ROLE_admin')")`.

* **Request `VoidInvoiceRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `reason` | `string` | `@NotBlank` | `"El motivo de anulación es obligatorio"` |
| `inventoryAction` | `string` (enum) | `@NotNull` | `"La acción sobre el inventario es obligatoria"` |

* **Reglas, en orden:**
  1. Factura existe → `404` `"Factura no encontrada"`.
  2. No anulada previamente → `409` `{"error": "La factura ya está anulada"}`.
  3. `REINTEGRATE`: por cada `InvoiceDetail` se devuelve stock con la lógica inversa de la deducción M4 (§6.2 de esa spec): producto **compuesto** → por línea de receta vigente `supply.stockCurrent += recipe.quantity × detail.quantity`; producto **simple** → `product.stockCurrent += detail.quantity` (§11.12: receta vigente, misma asimetría que la deducción original).
  4. `WASTE`: **sin** movimiento de stock, pero se materializa la pérdida como filas de auditoría por línea de receta de los detalles compuestos: `InventoryAdjustment {supply, user = admin, adjustmentType = "negative", quantity = recipe.quantity × detail.quantity, reason = "Merma"}` — fila de auditoría pura (sin descuento adicional; el stock ya se dedujo al `PREPARING`), escritura directa con `InventoryAdjustmentRepository.save`, prohibido pasar por `InventoryAdjustmentService.createInventoryAdjustment` (patrón congelado M4 §4.4.4/§11.8; ratificado §11.13). Los detalles de productos simples no generan fila (la tabla exige `supply_id`; la pérdida queda evidenciada en `void_invoices`).
  5. **Correlativo de la nota (RN-03, decisión ratificada por el usuario, 27-11-2026, §11.16):** `voidInvoiceRepository.findTopByOrderBySequentialNumberDesc()` con `@Lock(PESSIMISTIC_WRITE)` → `ANU-%06d` con `(último + 1)` (`ANU-000001`, `ANU-000002`, …). Serie **propia** de las notas (independiente de `FAC-`), única, consecutiva y sin saltos, asignada por el servidor con la misma mecánica de §4.4.4 regla 1; la restricción `uk_void_invoices_sequential_number` es la red de seguridad. **Sin nuevo error de contrato:** el correlativo nunca proviene del cliente (el DTO no lo define y Jackson ignora propiedades desconocidas); una violación de `UNIQUE` se traduce en 409 de integridad.
  6. Se crea `VoidInvoice {invoice, user = admin autenticado, reason, inventoryAction, sequentialNumber}` en la misma transacción que el movimiento de inventario de 3/4.
* **Efecto sobre caja (RF-35 «descontando el ingreso del turno de caja correspondiente»):** ninguna columna cambia en `cash_shifts`; los resúmenes y el arqueo del turno emisor **excluyen** las facturas anuladas (§6.5). Si el turno ya estaba cerrado, el acta (`final_counted_cash`, `difference`) **no** se reescribe (inmutabilidad del acta; la anulación queda visible en la factura y en los reportes de M6).
* **Efecto sobre comanda y mesa:** **ninguno**. La comanda permanece `PAID` (RN-07: «no podrá ser reabierta») y la mesa permanece `AVAILABLE` (fue liberada al cobro; RN-06 permite nuevas comandas). §11.13.
* **Response 200:** `InvoiceResponse` con `voided = true`, `noteSequentialNumber` (número `ANU-NNNNNN` de la nota emitida) y campos de anulación poblados. **Nombre de campo definido (`noteSequentialNumber`, decisión documentada):** dentro del mismo `InvoiceResponse` ya existe `sequentialNumber` (serie `FAC-` de la factura); el prefijo `note` evita la colisión y autodocumenta que el valor pertenece a la serie `ANU-`. El atributo Java de la entidad `VoidInvoice` es `sequentialNumber` (columna física `sequential_number`, §2.6) y el DTO lo expone como `noteSequentialNumber`.

### 4.7 Configuración — `/api/system-config`

Controlador `SystemConfigController`, servicio `SystemConfigService`. Justificación de alcance en M5.1: §11.18.

#### 4.7.1 `GET /api/system-config`

* **Roles:** los cuatro (todo rol autenticado necesita tasa y alícuotas para mostrar montos; RF-30: los datos se «reflejan de forma estándar en los comprobantes»).
* **Response 200:** `SystemConfigResponse`:

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `companyName` / `companyTaxId` / `address` / `phone` | `string` | Identidad del establecimiento |
| `logoPath` | `string \| null` | — |
| `exchangeRate` | `number` | Bs por divisa |
| `ivaPercentage` | `number` | % |
| `igtfPercentage` | `number` | % |
| `updatedAt` | `string` | ISO-8601 UTC |

* **Errores:** `404` `{"error": "Configuración del sistema no encontrada"}` (solo si el seeder no corrió).

#### 4.7.2 `PUT /api/system-config` (solo admin, RF-30/RF-31)

* **Roles:** `admin`.
* **Request `SystemConfigRequest`:** todos los campos de la tabla anterior con validaciones: `companyName` `@NotBlank @Size(max=150)` (`"El nombre de la empresa es obligatorio"`), `companyTaxId` `@NotBlank @Size(max=30)` (`"El RIF de la empresa es obligatorio"`), `address` `@NotBlank` (`"La dirección es obligatoria"`), `phone` `@NotBlank @Size(max=50)` (`"El teléfono es obligatorio"`), `logoPath` opcional `@Size(max=255)`, `exchangeRate` `@NotNull @DecimalMin(value = "0.0001")` (`"La tasa de cambio debe ser mayor que cero"`), `ivaPercentage` `@NotNull @DecimalMin("0.0")` (`"El porcentaje de IVA no puede ser negativo"`), `igtfPercentage` `@NotNull @DecimalMin("0.0")` (`"El porcentaje de IGTF no puede ser negativo"`).
* **Semántica:** actualiza **siempre la fila `id = 1`** (creada por el seeder §8.1); no se crea ni se borra (`404` si no existe). «Los cambios aplican de forma inmediata en las transacciones subsiguientes» (flujo §4.6 paso 4 de la especificación general): los cobros posteriores leen la tasa/alícuotas vigentes; facturas emitidas no se recalculan (RN-07).
* **Response 200:** `SystemConfigResponse`.

### 4.8 Catálogo de errores de M5 (literales nuevos)

| HTTP | Mensaje (español) | Origen |
| :--- | :--- | :--- |
| 400 | `El fondo inicial en moneda local no puede ser negativo` / `…en divisas…` | `POST /cash-shifts` |
| 400 | `El efectivo contado es obligatorio` / `El efectivo contado no puede ser negativo` | `close` |
| 400 | `La comanda debe…` — ver reglas específicas | — |
| 400 | `Debe indicar al menos un método de pago` | `payments[]` vacío |
| 400 | `El número de pagos excede el máximo de 10` | §11.22 |
| 400 | `El método de pago es obligatorio` | `paymentMethod` null |
| 400 | `Los montos del pago no pueden ser negativos` | `@DecimalMin` |
| 400 | `El pago en efectivo local debe indicar un monto en moneda local` | coherencia `CASH_LCU` |
| 400 | `El pago en efectivo local no puede registrar monto en divisas` | coherencia `CASH_LCU` |
| 400 | `El pago en efectivo en divisas debe indicar un monto en divisas` | coherencia `CASH_FC` |
| 400 | `El pago en divisas no puede registrar monto en moneda local` | coherencia `CASH_FC` |
| 400 | `Los pagos electrónicos se registran en moneda local` | electrónicos con `amountPaidFc` |
| 400 | `El número de referencia es obligatorio para pagos electrónicos` | RF-23 |
| 400 | `El número de referencia no puede exceder 100 caracteres` | `@Size` |
| 400 | `La moneda del vuelto debe ser LCU o FC` | `changeCurrency` |
| 400 | `El motivo de anulación es obligatorio` | RF-35 |
| 400 | `La acción sobre el inventario es obligatoria` | RF-35 |
| 400 | `El nombre de la empresa es obligatorio` · `El RIF de la empresa es obligatorio` · `La dirección es obligatoria` · `El teléfono es obligatorio` | `PUT /system-config` |
| 400 | `La tasa de cambio debe ser mayor que cero` · `El porcentaje de IVA no puede ser negativo` · `El porcentaje de IGTF no puede ser negativo` | `PUT /system-config` |
| 403 | `Solo un administrador puede consultar turnos de otros cajeros` | visibilidad de turnos |
| 403 | `Solo el cajero del turno o un administrador pueden cerrarlo` | `close` ajeno |
| 403 | `Solo un administrador puede consultar facturas de otros turnos` | `GET /invoices/{id}` |
| 404 | `Turno de caja no encontrado` · `No tiene un turno de caja abierto` · `Factura no encontrada` · `Configuración del sistema no encontrada` | búsquedas |
| 409 | `Ya tiene un turno de caja abierto` | un turno `OPEN` por cajero |
| 409 | `El turno de caja ya está cerrado` | re-arqueo |
| 409 | `La comanda debe estar en estado PREBILL antes del cobro` | §11.9 |
| 409 | `La comanda no tiene ítems para facturar` | §11.20 |
| 409 | `No tiene un turno de caja abierto` | **RN-08** |
| 409 | `El monto pagado no cubre el total adeudado` | RF-23 |
| 409 | `El vuelto excede el efectivo entregado` | RF-23 |
| 409 | `El cobro de la comanda se realiza mediante el registro de pagos` | derogación `PATCH→PAID` (§7.2) |
| 409 | `La factura ya está anulada` | idempotencia de anulación |
| 409 | `No se puede generar la precuenta: existen ítems pendientes o en preparación` / `No se puede cobrar: existen ítems pendientes o en preparación` | **RN-01** (literales M3 reutilizados) |
| 409 | `No se puede modificar una comanda cobrada` / `…anulada` | terminales M3 |

---

## 5. Matriz de permisos por rol

**Nota de autoridad Spring:** idéntica a M3/M4 (`hasAuthority('ROLE_admin')`, etc.; nunca `hasRole`). Las filas **(M5)** son nuevas o cambiadas; el resto hereda M3 §5 / M4 §5.

| Endpoint | admin | waiter | kitchen | cashier |
| :--- | :---: | :---: | :---: | :---: |
| **(M5)** `POST /api/cash-shifts` | ✅ | ❌ | ❌ | ✅ |
| **(M5)** `GET /api/cash-shifts` | ✅ (todos, filtros) | ❌ | ❌ | ✅ (solo propios, §4.2.2) |
| **(M5)** `GET /api/cash-shifts/active` | ✅ | ❌ | ❌ | ✅ |
| **(M5)** `GET /api/cash-shifts/{id}` | ✅ | ❌ | ❌ | ✅ (propio, si no 403) |
| **(M5)** `POST /api/cash-shifts/{id}/close` | ✅ | ❌ | ❌ | ✅ (propio, si no 403) |
| **(M5)** `POST /api/orders/{id}/prebill` | ✅ | ❌ (§11.6) | ❌ | ✅ |
| **(M5)** `POST /api/orders/{id}/payments` | ✅ (RN-08: requiere su turno abierto) | ❌ | ❌ | ✅ (RN-08) |
| **(M5)** `GET /api/invoices`, `GET /api/invoices/{id}` | ✅ | ❌ | ❌ | ✅ (solo turnos propios) |
| **(M5)** `POST /api/invoices/{id}/void` | ✅ (exclusivo) | ❌ | ❌ | ❌ |
| **(M5)** `GET /api/system-config` | ✅ | ✅ | ✅ | ✅ |
| **(M5)** `PUT /api/system-config` | ✅ | ❌ | ❌ | ❌ |
| **(M5-cambio)** `PATCH /api/orders/{id}/status` con `status = PAID` | ❌ (409, §7.2) | ❌ | ❌ | ❌ (409, §7.2) |
| `PATCH /api/orders/{id}/status` resto de transiciones | ✅ | ✅ (según matriz M3) | ❌ | ✅ (`→PREBILL`, `PREBILL→OPEN`; `→PAID` derogado) |

**Reglas complementarias:**

1. RN-08 aplica a **ambos** roles de cobro: también el `admin` necesita su propio turno `OPEN` (§11.23).
2. `cashier` nunca ve turnos ni facturas ajenos (filtros implícitos §4.2.2/§4.5.1); `admin` ve todo.
3. `waiter` puede **solicitar** que caja emita la precuenta, pero la transición queda en manos de `cashier`/`admin` (§11.6); el flujo UI de la Fase 5.2 puede implementar esa solicitud sin exceder la matriz (p. ej. marcando la comanda en la vista de caja).
4. Toda denegación por rol devuelve `403 {"error": "..."}` (`RestAccessDeniedHandler`); toda denegación de negocio usa `ApiException` con su estado.

---

## 6. Motor de liquidación, cobro mixto y arqueo

### 6.1 Objetivo y fuentes

Implementar la liquidación multimoneda de RF-22 con desglose de base imponible, IVA e IGTF selectivo (RN-02), y el arqueo de RF-34 («apertura + cobros − vueltos»). El **orden de cálculo** es el del diagrama de secuencia `secuencia_facturacion_calculo_cobro_mixto.png` — **subtotal → IVA → total → IGTF → vuelto** — compatible con las decisiones congeladas #5–#8 y **verificado visualmente por el usuario del producto, a solicitud del supervisor** (27-11-2026, §12.1).

### 6.2 Fórmulas paso a paso (orden normativo del cobro)

Con `cfg = system_config` vigente (`exchangeRate E`, `ivaPercentage PIVA`, `igtfPercentage PIGTF`), sobre la comanda en `PREBILL` y el request de pagos:

| Paso | Fórmula | Fuente |
| :--- | :--- | :--- |
| **R** (redondeo) | Todo monto LCU/FC a escala 2 dec, `HALF_UP`; equivalentes FC también 2 dec `HALF_UP` | §11.25 |
| **1. subtotal (LCU)** | `Σ` de ítems no anulados: `quantity × (unitPrice + Σ modifiers.additionalCost)` — **idéntico** a `OrderResponse.subtotal` de M3 §4.5.5 (concordancia precuenta ↔ factura) | M3 §4.5.5 |
| **2. taxAmount (LCU)** | `subtotal × PIVA / 100` | RF-22, diccionario §6.2 |
| **3. total de precuenta (LCU)** | `subtotal + taxAmount` (en la precuenta `igtfAmount = 0.00`) | decisión congelada #6 |
| **4. igtfBase (FC)** | `Σ amountPaidFc` de los pagos con método `CASH_FC` | RN-02, decisión congelada #7 |
| **5. igtfAmount (LCU)** | `igtfBase × E × PIGTF / 100` — el IGTF se cobra **en moneda local** y **suma al total a cobrar** | decisión congelada #7 |
| **6. totalAmount (LCU)** | `subtotal + taxAmount + igtfAmount` | decisión congelada #6 |
| **7. Cobertura** | `Σ(amountPaidLcu + amountPaidFc × E) ≥ subtotal + taxAmount` (total de la **precuenta**); si no ⇒ `409` «no cubre el total adeudado» | RF-23; interpretación §11.5 |
| **8a. vueltoTotal (LCU)** | Si `> 0`: `(Σ amountPaidLcu + Σ amountPaidFc×E + igtfAmount) − totalAmount`. Se registra en el **último pago en efectivo**: `changeCurrency = "LCU"` (default) ⇒ `changeGivenLcu = vueltoTotal`; `"FC"` ⇒ `changeGivenFc = vueltoTotal / E` (2 dec) | RF-23; §11.5 |
| **8b. Restricción del vuelto** | `changeGivenLcu ≤ Σ amountPaidLcu + igtfAmount` y `changeGivenFc ≤ Σ amountPaidFc`; si el vuelto no puede cubrirse con el efectivo entregado ⇒ `409` «El vuelto excede el efectivo entregado» | RF-23 |
| **9. Arqueo** | Ver §6.4 | decisión congelada #8, RF-34 |

**Semántica de los montos registrados (§11.5, derivación de las decisiones congeladas #7/#8):** los pagos del request cubren el **total de la precuenta** (`subtotal + taxAmount`); el `igtfAmount` es un **recargo adicional que se cobra siempre en efectivo local (Bs)**, por fuera de los montos registrados — así lo exige la fórmula de arqueo congelada (`+ igtfAmount`, §6.4). Físicamente: el cliente entrega los montos registrados **más** el IGTF en Bs; el cajón recibe `Σ amountPaidLcu + igtfAmount` en Bs y `Σ amountPaidFc` en divisas, y devuelve el vuelto. El ejemplo §6.3 muestra la caja cuadrando exactamente bajo este modelo. **Confirmado por verificación visual del usuario del producto sobre el diagrama de secuencia, a solicitud del supervisor (27-11-2026): ver §12.1.**

**Concordancia matemática (RF-22):** equivalentes FC informativos = monto LCU / `E` (2 dec); en el ejemplo de §6.3, `subtotalFc + taxAmountFc = totalAmountFc`.

### 6.3 Ejemplo numérico completo (precuenta → cobro mixto con IGTF → vuelto → arqueo)

**Parámetros vigentes** (`system_config`): `exchangeRate = 36.0000` Bs/USD, `ivaPercentage = 16.00`, `igtfPercentage = 3.00`.

**Comanda 47** (mesa `M-03`, `PREBILL`, RN-01 cumplida):

| Ítem | Producto | Cant. | Precio base | Modificadores | Precio efectivo | Línea |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 305 | Pasta Carbonara | 2 | 250.00 | Extra queso cheddar +20.00 | 270.00 | 540.00 |
| 306 | Jugo de Mora | 1 | 80.00 | — | 80.00 | 80.00 |
| 307 | Tequeños | 1 | — | — | — | *(anulado: excluido)* |

**Precuenta (`POST /api/orders/47/prebill`):**

| Concepto | LCU | FC (÷36, informativo) |
| :--- | ---: | ---: |
| `subtotal` | 620.00 | 17.22 |
| `taxAmount` (16 %) | 99.20 | 2.76 |
| `igtfAmount` | 0.00 (alícuota 3 % mostrada) | — |
| `totalAmount` | **719.20** | **19.98** |

**Cobro (`POST /api/orders/47/payments`):** el cliente entrega **$10.00 en efectivo divisas** y **Bs 449.20 en efectivo local**; el sistema indica **IGTF a cobrar en Bs: 10.80**.

```json
{
  "payments": [
    { "paymentMethod": "CASH_FC", "amountPaidFc": 10.00 },
    { "paymentMethod": "CASH_LCU", "amountPaidLcu": 449.20 }
  ],
  "changeCurrency": "LCU"
}
```

Liquidación paso a paso:

1. `subtotal = 620.00` (paso 1)
2. `taxAmount = 620.00 × 16 % = 99.20` (paso 2)
3. total de precuenta `= 719.20` (paso 3)
4. `igtfBase = 10.00 FC` (único pago `CASH_FC`, paso 4)
5. `igtfAmount = 10.00 × 36.0000 × 3 % = 10.80 Bs` (paso 5)
6. `totalAmount = 719.20 + 10.80 = 730.00` (paso 6)
7. Cobertura: `10×36 + 449.20 = 809.20 ≥ 719.20` ✓ (paso 7)
8. Vuelto: `(449.20 + 360.00 + 10.80) − 730.00 = 90.00 Bs` ⇒ `changeGivenLcu = 90.00` registrado en `payments[1]` (último pago en efectivo); restricción: `90.00 ≤ 449.20 + 10.80` ✓ (paso 8)

**Factura emitida `FAC-000001`:**

| Campo | Valor |
| :--- | :--- |
| `sequentialNumber` | `FAC-000001` (primer correlativo; RN-03) |
| `exchangeRate` | `36.0000` (tasa **sellada en la emisión**, snapshot de `system_config`; §11.15) |
| `subtotal` / `taxAmount` / `igtfAmount` / `totalAmount` | 620.00 / 99.20 / 10.80 / **730.00** |
| `clientName` / `clientTaxId` | `María Pérez` / `V-12345678` (del request; fallback §11.7 si vacíos) |
| `details` | Pasta Carbonara ×2 @270.00 = 540.00; Jugo de Mora ×1 @80.00 = 80.00 (Σ = 620.00 ✓) |
| `payments` | `[CASH_FC $10.00], [CASH_LCU 449.20, changeGivenLcu 90.00]` |

Efecto atómico: comanda 47 → `PAID`, mesa `M-03` → `AVAILABLE`.

**Física del cajón:** el cliente entregó Bs 460.00 (449.20 registrados + 10.80 de IGTF) + $10.00 y recibió Bs 90.00 de vuelto → neto en caja: **Bs 370.00 + $10.00**.

**Arqueo (turno del cajero; apertura `initialCashLcu = 200.00`, `initialCashFc = 5.00`):**

| Concepto | Valor |
| :--- | ---: |
| `expectedCashLcu` = 200.00 + (449.20 − 90.00) + 10.80 | **570.00** (= 200 + 370 físico ✓) |
| `expectedCashFc` = 5.00 + 10.00 | **15.00** |
| `finalCountedCash` (contado por el cajero) | 569.00 |
| `difference` = 569.00 − 570.00 | **−1.00** → `differenceLabel = "Faltante"` (faltante de Bs 1.00) |

Variante del vuelto en divisas: si `changeCurrency = "FC"`, `changeGivenFc = 90.00 / 36 = 2.50` (≤ $10.00 ✓), `changeGivenLcu = 0`; el acta pasaría a `expectedCashLcu = 200 + 449.20 + 10.80 = 660.00` y `expectedCashFc = 5 + 10 − 2.50 = 12.50`.

### 6.4 Arqueo — fórmula exacta (RF-34, decisión congelada #8)

Sobre las facturas **no anuladas** del turno (`voided = false`, §6.5):

```
expectedCashLcu = initialCashLcu
               + Σ payments(CASH_LCU).amountPaidLcu
               − Σ payments.changeGivenLcu
               + Σ invoices.igtfAmount          ← IGTF cobrado en moneda local

expectedCashFc  = initialCashFc
               + Σ payments(CASH_FC).amountPaidFc
               − Σ payments.changeGivenFc

difference      = finalCountedCash − expectedCashLcu   (> 0 sobrante · < 0 faltante · 0 cuadrado)
```

Correspondencia con RF-34 literal («apertura **+ cobros − vueltos**»): `cobros` = pagos en efectivo registrados **más** el IGTF cobrado en Bs (§11.5); `vueltos` = `changeGiven*`. `final_counted_cash` es **un solo campo** del diccionario §6.1 ⇒ registra el conteo **en Bs** (§11.14); el conteo físico en divisas no se persiste y `expectedCashFc` se devuelve solo como referencia informativa del acta. Aplicación de inmediato en el cierre (`POST /{id}/close`) y en el `summary` de los GET.

### 6.5 Anulación y reversión de caja (RF-35)

1. **Exclusividad:** solo `admin` (RF-35).
2. **Reversión de ingresos:** el `summary` y las fórmulas §6.4 **excluyen** las facturas anuladas → «descontando el ingreso del turno de caja correspondiente» (RF-35). La exclusión es por consulta (`voided = false`), sin reescribir `cash_shifts`.
3. **Turno cerrado:** el acta queda inmutable (RN-07 para el acta de cierre; decisión §11.13); la anulación es visible en la factura (`voided`, `noteSequentialNumber`, `voidReason`) y alimentará los reportes de M6 (RF-32 «anulaciones»).
4. **Inventario:** `REINTEGRATE` devuelve stock (inverso de la deducción M4); `WASTE` no mueve stock y materializa filas de auditoría `Merma` (patrón M4 §4.4.4, ratificado §11.13).
5. **Correlativo de la nota (RN-03, ratificado por el usuario 27-11-2026, §11.16):** cada anulación emite su número propio `ANU-%06d` — serie propia, única, consecutiva y sin saltos, asignada por el servidor con el mismo mecanismo que `FAC-` (bloqueo pesimista sobre el máximo + `UNIQUE` de respaldo, §4.6 regla 5). Se expone como `noteSequentialNumber`.
6. **Comanda y mesa:** sin cambios (`PAID` terminal, mesa `AVAILABLE`) — RN-07.

### 6.6 Modo offline

1. La caja **no opera offline**: no hay endpoint de sincronización para turnos, cobros ni facturas (RN-03 exige correlativo del servidor; RN-08 exige turno abierto verificado en BD).
2. `POST /api/orders/sync` (M3 §6.3.1) **sigue rechazando** crear comandas en `PREBILL`/`PAID` (`VALIDATION_ERROR` «Estado no permitido en creación offline: <CODE>») y las actualizaciones a `PREBILL`/`PAID` siguen validándose contra la matriz M3 §7.2 con el rol autenticado (`waiter`/`admin` del lote nunca pueden cobrar offline). Sin cambios de código: se documenta como invariante.
3. `waiter` puede seguir trabajando offline su captura; el cobro ocurre cuando la comanda llega a caja por la ruta online.

---

## 7. Interacción con transiciones existentes

### 7.1 Matriz de comanda (M3 §7.2 congelada) + efectos M5

| Transición | Roles (M3 congelada) | Estado en M5.1 |
| :--- | :--- | :--- |
| `OPEN→SENT` | `waiter` (custodio), `admin` | Sin cambios (M4: reservas + `sentAt`) |
| `OPEN→PREBILL`, `SENT→PREBILL` | `cashier`, `admin` | Sin cambios de lógica; **nueva vía** `POST /api/orders/{id}/prebill` (idempotente, §4.3) que delega en `OrderService.applyStatusTransition` |
| `PREBILL→OPEN` | `cashier`, `admin` | Sin cambios (reversión; M4 §11.16: `sentAt` se re-sella al reenviar; la precuenta puede re-emitirse tras reversión) |
| `PREBILL→PAID` | `cashier`, `admin` | **Solo vía `POST /api/orders/{id}/payments`** (transacción de cobro §4.4.4); `PATCH /status` con `PAID` ⇒ `409` (§7.2) |
| `→CANCELLED` (desde `OPEN`/`SENT`) | `waiter` (custodio), `admin` | Sin cambios (M4: libera reservas) |
| `PREBILL→CANCELLED` | `admin` | Sin cambios |
| `PAID`, `CANCELLED` | — | Terminales (M3); la anulación de factura **no** toca la comanda (§6.5.5) |

Efectos colaterales de mesa (M3 §7.2): `→PREBILL` ⇒ `OCCUPIED→TO_BILL`; `→PAID` ⇒ `TO_BILL→AVAILABLE`; `PREBILL→OPEN` ⇒ `TO_BILL→OCCUPIED`. La precuenta y el cobro reutilizan estos efectos vía `applyStatusTransition` — **no** se duplica la lógica de mesas.

### 7.2 Derogación de `PATCH /api/orders/{id}/status` con `status = PAID`

**Fuente congelada:** M3 §7.2 ya lo anticipaba — «`PREBILL` | `PAID` | … **En M5 se ejecutará dentro de la transacción de cobro**». Un `PAID` sin factura violaría RF-24 (todo cobro genera comprobante correlativo) y RNF-06/RN-03 (trazabilidad).

**Regla M5:** `PATCH /api/orders/{id}/status` con `status = PAID` responde **409** `{"error": "El cobro de la comanda se realiza mediante el registro de pagos"}` para cualquier rol. El único escritor de `PAID` es `InvoiceService.collectPayment` vía `OrderService.applyStatusTransition`.

**Impacto en pruebas:** el caso O-33 de M3 (`PREBILL→PAID` = 200 vía PATCH) se actualiza a la aserción 409 con el nuevo literal (§9.4, registrado en §11.9 para `@qa`).

### 7.3 RN-01 ya implementada — reutilización

RN-01 (sin ítems `PENDING`/`PREPARING`) ya vive en `OrderService.applyStatusTransition` (M3, líneas ~262–272: literales «No se puede generar la precuenta…» / «No se puede cobrar…»). M5 **no duplica** la validación: la precuenta la delega íntegra, y el cobro la re-ejecuta como guard interno antes de liquidar (misma transacción, defensa en profundidad).

### 7.4 RN-06 — liberación de mesa

La liberación `TO_BILL→AVAILABLE` al cobrar es efecto de `applyStatusTransition` (M3). Tras una anulación de factura la mesa **no** se reocupa (§6.5.5): la comanda sigue `PAID` y RN-06 permite abrir una comanda nueva en esa mesa.

---

## 8. Cambios en DevDataSeeder e infraestructura

### 8.1 Semilla idempotente de `SystemConfig` (fila única `id = 1`)

En el `CommandLineRunner` existente (`DevDataSeeder`), después de roles/usuarios/sectores/mesas/áreas, con el patrón idempotente de clave natural:

```java
// patrón (idempotente, igual que sectores/mesas/áreas)
systemConfigRepository.findById(1)
    .orElseGet(() -> saveSystemConfig(1));
```

| Campo | Valor sembrado | Justificación |
| :--- | :--- | :--- |
| `companyName` | `"Restaurante SIMESA"` | Placeholder de desarrollo; editable vía `PUT /api/system-config` (RF-30) |
| `companyTaxId` | `"J-00000000-0"` | Placeholder RIF; ídem |
| `address` | `"Dirección principal del establecimiento"` | Placeholder; ídem |
| `phone` | `"0000-0000000"` | Placeholder; ídem |
| `logoPath` | `null` | Opcional (diccionario §6.6) |
| `exchangeRate` | `36.0000` | **El docx no fija valor inicial** (verificado en la extracción del IEEE). Decisión ratificada §11.17: tasa de referencia de desarrollo, configurable (RF-31) |
| `ivaPercentage` | `16.00` | Diccionario §6.6 (default explícito) |
| `igtfPercentage` | `3.00` | Diccionario §6.6 (default explícito) |

Reglas: idempotencia por `findById(1)` (reiniciar no duplica ni sobrescribe valores editados por el admin); **no** se siembran turnos, facturas ni pagos; log final `DevDataSeeder: configuración del sistema lista`.

### 8.2 Usuario `cashier` opcional para pruebas manuales

Siguiendo la regla M3 §8.2.6 (waiter opcional): si el usuario `cajero` no existe **opcionalmente** se siembra (`cajero / cajero123`, rol `cashier`, activo) para pruebas manuales de caja. No obligatorio; no duplica si existe.

### 8.3 Dependencias y `SecurityConfig`

* **Sin dependencias nuevas** (regla 100 % offline/LAN). `java.time.Clock` del JDK disponible si se desea inyectar el reloj en pruebas (patrón M4 §3.3.4).
* `SecurityConfig` **sin cambios estructurales**: CORS ya permite `GET/POST/PUT/DELETE/OPTIONS/PATCH` (verificado en `SecurityConfig.java` línea 94). Solo anotaciones `@PreAuthorize` nuevas (§5).

### 8.4 `data.sql`

Sin cambios: sigue sembrando roles/usuario admin; `SystemConfig` va en `DevDataSeeder` (Java) para reutilizar el repositorio y respetar `Auditable` (doctrina M3 §8.3 / M4 §8.4).

---

## 9. Plan de pruebas exigido a @qa

**Patrón obligatorio (idéntico al proyecto):** JUnit 5 + Mockito puro, `@ExtendWith(MockitoExtension.class)`, `@Mock` del repositorio/servicio, `@InjectMocks` del servicio/controlador. Sin MockMvc, sin `@WebMvcTest`, sin contexto Spring en pruebas de unidad (la verificación de `@PreAuthorize` es responsabilidad de `@security`, doctrina M3 §9.2). Las **293 pruebas existentes deben seguir en verde**, con la única aserción actualizada del caso O-33 (§11.9).

### 9.1 `CashShiftServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| CS-01 | Apertura válida | 201/save; `status = OPEN`; `openedAt` UTC sellado; `userId` = autenticado |
| CS-02 | Apertura con fondos por defecto | `initialCashLcu/Fc = 0.00` si el request omite ambos |
| CS-03 | **Un turno abierto**: segundo `POST` del mismo usuario | 409 `"Ya tiene un turno de caja abierto"`; nada escrito |
| CS-04 | Fondo negativo | 400 (Bean Validation) |
| CS-05 | `GET /active` sin turno | 404 `"No tiene un turno de caja abierto"` |
| CS-06 | `GET /active` con turno | 200 con `summary` |
| CS-07 | `GET` lista: `cashier` ve solo los propios | Filtro implícito aplicado |
| CS-08 | `GET` lista: `cashier` con `userId` ajeno | 403 `"Solo un administrador puede consultar turnos de otros cajeros"` |
| CS-09 | `GET /{id}` ajeno para `cashier` | 403 mismo literal |
| CS-10 | Cierre válido (arqueo del ejemplo §6.3) | `expectedCashLcu = 570.00`, `expectedCashFc = 15.00`, `difference = −1.00`, `differenceLabel = "Faltante"`, `status = CLOSED`, `closedAt` UTC |
| CS-11 | Cierre de turno ajeno por `cashier` | 403 `"Solo el cajero del turno o un administrador pueden cerrarlo"` |
| CS-12 | Re-cierre | 409 `"El turno de caja ya está cerrado"`; acta intacta |
| CS-13 | Cierre con conteo exacto | `difference = 0.00`, `differenceLabel = "Cuadrado"` |
| CS-14 | Cierre excluye facturas anuladas | La anulada no aporta pagos ni IGTF al esperado (§6.5) |

### 9.2 `InvoiceServiceTest` — precuenta y cobro

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| INV-01 | Precuenta válida desde `SENT` | 201; delegación a `applyStatusTransition(PREBILL)`; mesa `TO_BILL`; `igtfAmount = 0.00` con `igtfRate` poblado |
| INV-02 | **Idempotencia**: re-`prebill` sobre `PREBILL` | 200 sin nueva transición; mismo contenido |
| INV-03 | **RN-01**: ítem `PENDING` | 409 `"No se puede generar la precuenta: existen ítems pendientes o en preparación"` (literal M3) |
| INV-04 | Todos los ítems anulados | 409 `"La comanda no tiene ítems para facturar"` |
| INV-05 | Precuenta sobre `PAID`/`CANCELLED` | 409 terminales M3 |
| INV-06 | Precuenta excluye ítems anulados y respeta `lineTotal` M3 | `subtotal` = Σ `quantity × (unitPrice + modifiersTotal)` |
| INV-07 | Precuenta equivalentes FC | `subtotalFc/taxAmountFc/totalAmountFc` = monto/36 con 2 dec; suma concordante |
| INV-08 | Precuenta expone `company` de `system_config` | RF-30 |
| PAY-01 | **Cobro del ejemplo §6.3 (happy path mixto)** | Invoice `FAC-000001`: 620.00/99.20/10.80/730.00 con `exchangeRate = 36.0000` sellada (§11.15); `changeGivenLcu = 90.00` en el último pago en efectivo; order `PAID`; mesa `AVAILABLE`; todo en una transacción (verify de los 4 `save` + `applyStatusTransition`) |
| PAY-02 | **RN-08**: sin turno abierto (cashier y admin) | 409 `"No tiene un turno de caja abierto"`; cero escrituras |
| PAY-03 | Comanda `SENT` (sin precuenta previa) | 409 `"La comanda debe estar en estado PREBILL antes del cobro"` (§11.9) |
| PAY-04 | Comanda `PAID` (cobro duplicado) | 409 `"No se puede modificar una comanda cobrada"` |
| PAY-05 | **RN-01** en el cobro | 409 `"No se puede cobrar: existen ítems pendientes o en preparación"` |
| PAY-06 | `CASH_FC` sin `amountPaidFc` | 400 `"El pago en efectivo en divisas debe indicar un monto en divisas"` |
| PAY-07 | `CASH_FC` con `amountPaidLcu > 0` | 400 `"El pago en divisas no puede registrar monto en moneda local"` |
| PAY-08 | Electrónico sin `referenceNumber` | 400 `"El número de referencia es obligatorio para pagos electrónicos"` |
| PAY-09 | Electrónico con `amountPaidFc > 0` | 400 `"Los pagos electrónicos se registran en moneda local"` |
| PAY-10 | `payments` vacío | 400 `"Debe indicar al menos un método de pago"` |
| PAY-11 | 11 pagos | 400 `"El número de pagos excede el máximo de 10"` |
| PAY-12 | Cobertura insuficiente | 409 `"El monto pagado no cubre el total adeudado"`; cero escrituras (validar todo antes de persistir) |
| PAY-13 | **IGTF solo sobre CASH_FC** | Electrónicos y `CASH_LCU` no generan IGTF (RN-02); base = Σ `amountPaidFc` |
| PAY-14 | Vuelto en FC (`changeCurrency = "FC"`) | `changeGivenFc = vuelto/rate` 2 dec; restricción ≤ `Σ amountPaidFc` |
| PAY-15 | Vuelto imposible (sobrepagado todo con tarjeta) | 409 `"El vuelto excede el efectivo entregado"` |
| PAY-16 | **Correlativo RN-03**: dos cobros consecutivos | `FAC-000001`, `FAC-000002` (sin saltos); asignación servidor-side (bloqueo pesimista verificado) |
| PAY-17 | **Cliente facturado** (fallback §11.7) | request → comanda → `"Consumidor final"`/`"-"` en los tres escenarios |
| PAY-18 | Cobro 100 % efectivo local (sin IGTF) | `igtfAmount = 0.00`; `totalAmount = subtotal + taxAmount` |
| PAY-19 | Cobro 100 % electrónico (con referencia) | Sin vuelto; sin IGTF; sin pagos en efectivo |
| PAY-20 | `sequentialNumber` **nunca** viene del cliente | El DTO `CollectPaymentRequest` no define el campo: Jackson ignora propiedades desconocidas y el servidor nunca lee un correlativo del request; la aserción verifica que el record no tenga componente alguno de numeración (RN-03, RF-24 «no editable») |
| PAY-21 | **Sello de tasa (§11.15, ratificado por el usuario)** | `invoice.exchangeRate` = snapshot de `system_config.exchangeRate` al cobrar (`36.0000` en el ejemplo §6.3); `InvoiceResponse.exchangeRate` solo lectura; el request no lo admite (DTO sin el campo) |

### 9.3 `InvoiceServiceTest` — consulta y anulación

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| VOID-01 | Anulación `REINTEGRATE` (compuesto) | `voided = true`; por línea de receta `supply.stockCurrent += recipe.quantity × detail.quantity` (verify) |
| VOID-02 | Anulación `REINTEGRATE` (simple) | `product.stockCurrent += detail.quantity` |
| VOID-03 | Anulación `WASTE` (compuesto) | **Sin** movimiento de stock; filas `InventoryAdjustment {negative, "Merma", user = admin}` por línea de receta; **verify** de que NO se llama a `InventoryAdjustmentService.createInventoryAdjustment` |
| VOID-04 | Anulación `WASTE` (simple) | Sin fila de ajuste (evidencia en `void_invoices`) |
| VOID-05 | Doble anulación | 409 `"La factura ya está anulada"` |
| VOID-06 | Sin `reason` | 400 `"El motivo de anulación es obligatorio"` |
| VOID-07 | `void` por `cashier` | 403 (capa `@PreAuthorize`; verificado por revisión `@security`) |
| VOID-08 | Anulación no cambia comanda ni mesa | order sigue `PAID`; mesa sigue `AVAILABLE` |
| VOID-09 | Anulación excluye ingresos del turno emisor | `summary`/arqueo sin la factura anulada (§6.5) |
| VOID-10 | Anulación sobre turno cerrado | Acta intacta; factura con `voided = true` |
| VOID-11 | **Correlativo de la nota (RN-03, §11.16, ratificado por el usuario)** | Primera anulación ⇒ `ANU-000001`; segunda ⇒ `ANU-000002` (serie **propia**, consecutiva, sin saltos, independiente de `FAC-`); verify del `findTopByOrderBySequentialNumberDesc` con bloqueo pesimista; `noteSequentialNumber` poblado en la respuesta; el request nunca lo envía |
| GET-01 | `GET /api/invoices?cashShiftId=` | Lista ordenada `emissionDate` DESC; `cashier` solo turnos propios |
| GET-02 | `GET /api/invoices/{id}` ajeno para `cashier` | 403 |
| GET-03 | `InvoiceResponse` shape | `details[]`, `payments[]`, `exchangeRate` sellada, `voided`/`noteSequentialNumber` derivados de `void_invoices` |

### 9.4 Regresión M3/M4 y controladores

| Clase | Casos obligatorios |
| :--- | :--- |
| `OrderServiceTest` (regresión) | **O-33 actualizado**: `PATCH status → PAID` ⇒ 409 `"El cobro de la comanda se realiza mediante el registro de pagos"` (§7.2); el resto de transiciones sin cambios |
| `CashShiftControllerTest` | `201` apertura; `200` close con acta; delegación de filtros `userId/status`; propagación de 403/404/409 como `ApiException` con su estado |
| `PrebillControllerTest` | `201` nueva precuenta / `200` idempotente; delegación `orderId`; propagación de RN-01 |
| `InvoiceControllerTest` | `201` cobro con request completo; `GET` delegación de `cashShiftId/orderId`; `void` delegación `id/reason/inventoryAction`; `userId` resuelto del `SecurityContext` (nunca del body) |
| `SystemConfigControllerTest` | `200` GET/PUT; `404` si falta la fila; validaciones 400 con literales §4.7.2 |

### 9.5 Criterios de cierre de la fase

1. `mvn test` en verde con las **293 pruebas previas sin regresiones** (única aserción actualizada: O-33, §11.9).
2. Cobertura de las filas de §1.2 con al menos una prueba por endpoint y por fórmula (liquidación §6.3 numérica reproducida en PAY-01).
3. Obligatorios (riesgos del módulo): 409 de turno abierto (RN-08, ambos roles), correlativo consecutivo sin saltos (RN-03), IGTF exacto solo sobre `CASH_FC` (RN-02), vuelto en el último pago en efectivo con 409 de exceso, arqueo que cuadra con el ejemplo §6.3, inmutabilidad (sin PUT/DELETE de facturas, RNF-06), anulación solo admin con doble 409.
4. Sin dependencias nuevas ni llamadas a CDN (`AGENTS.md`).
5. La fase **no** agrega pruebas con contexto Spring ni MockMvc; todo es Mockito puro (directriz del proyecto desde M4 §9.3).

---

## 10. Checklist de avance backend

### 10.1 Modelo y repositorios

- [ ] Crear `model/enums/{CashShiftStatus,PaymentMethod,InventoryAction}` con `@JsonValue`, `@JsonCreator` estricto y `getLabel()` (§3).
- [ ] Crear `model/CashShift` (`cash_shifts`), `model/Invoice` (`invoices`, `uk_invoices_sequential_number`), `model/InvoiceDetail` (`invoice_details`), `model/Payment` (`payments`), `model/VoidInvoice` (`void_invoices`), `model/SystemConfig` (`system_config`, fila 1) — todos extendiendo `Auditable` (§2).
- [ ] Crear los 6 repositorios de §2.9 con el bloqueo pesimista del correlativo (`findTopByOrderBySequentialNumberDesc`).
- [ ] Verificar en H2 el DDL de §2.8 sobre una base existente.

### 10.2 Turnos de caja (CH-M05-01)

- [ ] `CashShiftService` + `CashShiftController` (§4.2): apertura con un-turno-por-cajero, listado con filtro implícito, `/active`, detalle con `summary`, cierre/arqueo con acta.
- [ ] Fórmula de arqueo §6.4 implementada y excluyendo facturas anuladas.
- [ ] Mensajes de error §4.8 en español.

### 10.3 Precuenta y cobro (CH-M05-02/03/04/05)

- [ ] `PrebillController` + `InvoiceService.generatePrebill` idempotente, delegando en `OrderService.applyStatusTransition` (§4.3).
- [ ] `InvoiceService.collectPayment` transaccional (§4.4): validaciones en orden, liquidación §6.2, correlativo `FAC-%06d`, **sello de `exchangeRate` (snapshot de `system_config`, §11.15, ratificado por el usuario)**, detalles con precio efectivo, pagos con vuelto en el último efectivo, transición `PAID` y liberación de mesa.
- [ ] Fallback de cliente facturado §11.7.
- [ ] `PATCH /orders/{id}/status → PAID` derogado con 409 (§7.2) y actualización del caso O-33.

### 10.4 Consulta y anulación (CH-M05-05/06)

- [ ] `GET /api/invoices` y `GET /api/invoices/{id}` con `voided` derivado (§4.5).
- [ ] `InvoiceService.voidInvoice`: solo admin, 409 doble anulación, **correlativo de nota `ANU-%06d` (bloqueo pesimista + `UNIQUE`, §4.6 regla 5; ratificado por el usuario, §11.16)**, `REINTEGRATE` inverso de M4 §6.2, `WASTE` con filas `Merma` de auditoría pura (patrón M4 §4.4.4), reversión de ingresos por consulta (§6.5).
- [ ] Sin endpoints `PUT/DELETE` de facturas (RNF-06/RN-07).

### 10.5 Configuración (§4.7)

- [ ] `SystemConfigService` + `SystemConfigController`: `GET` (todos) y `PUT` (solo admin) sobre la fila 1 con validaciones §4.7.2.
- [ ] `DevDataSeeder`: fila `id = 1` idempotente con defaults §8.1; usuario `cajero` opcional.

### 10.6 Limpieza legacy

- [ ] Eliminar `FacturaVenta`, `PagoFactura`, `ParametroSistema` y sus 3 repositorios (§2.10, verificado sin usos).
- [ ] Compilación y 293 pruebas en verde tras la eliminación (cierra la deuda M3 §11.1).

### 10.7 Calidad

- [ ] `CashShiftServiceTest` (CS-01..14), `InvoiceServiceTest` (INV/PAY/VOID/GET), regresión `OrderServiceTest` (O-33).
- [ ] `CashShiftControllerTest`, `PrebillControllerTest`, `InvoiceControllerTest`, `SystemConfigControllerTest`.
- [ ] Reproducción numérica del ejemplo §6.3 en pruebas (PAY-01, CS-10).
- [ ] Revisión de `@auditor`, `@security` (RBAC de §5) y `@qa` (plan §9).

---

## 11. Decisiones y desviaciones

Cada punto resuelve una contradicción o vacío detectado entre los documentos aprobados, las decisiones congeladas y el código existente. Las decisiones congeladas del `@supervisor` (numeradas 1–10 en el encargo de fase) se aplican sin cambios; aquí se registran sus derivaciones y las decisiones nuevas que exigen.

### 11.1 Reemplazo legacy limpio (decisión congelada #1)

Se eliminan `FacturaVenta`, `PagoFactura`, `ParametroSistema` y sus repositorios; se crean las entidades del diccionario §6. Verificación propia sobre `backend/src`: las 6 únicas referencias son las propias clases y repositorios — ningún servicio/controlador las usa. Justificación completa en §2.10. Cierra la cirugía provisional M3 §11.1.

### 11.2 Estados y literales en español del diccionario §6 (decisión congelada #3/#4)

El diccionario §6.1/§6.4/§6.5 define valores en español (`'Abierto'`, `'Efectivo LCU'`, `'reintegrate'`). Se persisten códigos en inglés (§3.1) con la tabla de equivalencia; el diccionario se actualizará por `@database` (§13), igual que M3 §11.12 actualizó §5.

### 11.3 Correlativo `FAC-%06d` (decisión congelada #2)

Formato `"FAC-%06d"` (`FAC-000001`, …), único, consecutivo, sin saltos, asignado por el servidor con bloqueo pesimista + `UNIQUE` de respaldo (§4.4.4 regla 1). El relleno a 6 dígitos hace válida la ordenación lexicográfica del `findTopBy…Desc`. Nunca lo envía el cliente (RF-24 «no editable»; contrato §8 prohibición).

### 11.4 IVA aditivo (decisión congelada #6) — verificado contra el docx

`totalAmount = subtotal + taxAmount + igtfAmount` con `subtotal` «antes de impuestos» (diccionario §6.2). RF-22 pide «desglosando la base imponible, el [IVA]», compatible con el modelo aditivo; el docx **no** contiene ningún texto de precios con IVA incluido (verificado en la extracción completa). Sin conflicto detectado con el docx; verificación del diagrama: §12.1.

### 11.5 Semántica de los montos registrados en el cobro (derivación de las decisiones congeladas #7/#8)

**Problema:** las decisiones congeladas exigen simultáneamente (a) «la suma cubre el total» (RF-23), (b) «El IGTF suma al total a cobrar» (#7) y (c) el arqueo con «+ igtfAmount cobrado en LCU» (#8). Si los pagos registrados tuvieran que cubrir el total **con** IGTF, el término `+ igtfAmount` del arqueo duplicaría el conteo (el IGTF ya viajaría dentro de un pago en efectivo registrado).

**Resolución (normativa en esta spec):** los montos del request cubren el **total de la precuenta** (`subtotal + taxAmount`, que es el `totalAmount` que la precuenta muestra con `igtfAmount = 0`); el `igtfAmount` es un **recargo adicional cobrado siempre en efectivo local (Bs)**, registrado en la factura y en el acta, no como fila de pago. Así la fórmula congelada #8 cuadra físicamente (ejemplo §6.3: cajón = `initial + 449.20 − 90.00 + 10.80`). El vuelto se calcula incluyendo el IGTF entregado (§6.2 paso 8a). La lectura alternativa (IGTF dentro del pago en Bs registrado; cobertura sobre el total con IGTF; arqueo sin el término `+igtfAmount`) fue **descartada por verificación visual del usuario del producto sobre el diagrama, a solicitud del supervisor** (27-11-2026, §12.1): la fórmula congelada #8 queda confirmada y `@backend` puede implementarla tal cual.

### 11.6 Precuenta: roles `cashier`/`admin` pese al literal «Mesonero o Cajero» de RF-21

**Conflicto:** RF-21 (docx, literal): «El sistema deberá permitir al **Mesonero o Cajero** emitir un comprobante preliminar…». La especificacion_general §4.4 paso 2 repite «El cajero o mesonero solicita la precuenta». Pero la matriz congelada M3 §7.2 (`OrderService.ORDER_TRANSITIONS`, implementada, probada — caso O-38: waiter `→PREBILL` ⇒ 403 — y cerrada con tag `checkpoint-module4-backend`) autoriza `OPEN/SENT→PREBILL` **solo a `cashier`/`admin`**, y M3 §4.5.2/§5 lo reafirman normativamente.

**Resolución:** se **MANTIENE** `cashier`/`admin` como decisión consciente: (a) la matriz M3 es parte de una especificación aprobada, implementada y verificada — modificarla reabriría un módulo cerrado y rompería el caso O-38 (`waiter` `→PREBILL` ⇒ 403) y la matriz de `OrderService.ORDER_TRANSITIONS`; (b) la custodia y la autoridad de caja (RN-08 y el ciclo cobro) concentran la precuenta en el rol de caja; (c) la colaboración del mesonero queda cubierta por el flujo UI (el mesonero *solicita* la precuenta; la *emite* caja — la Fase 5.2 puede implementar la solicitud sin exceder la matriz, §5 regla 3). La divergencia respecto al literal de RF-21 queda listada en §12.2 para arbitraje del `@supervisor`; si se decide permitir `waiter`, es un cambio de módulo cerrado (matriz + pruebas) que exige re-ratificación explícita.

### 11.7 Cliente facturado: resolución de nombre/RIF (decisión congelada #10)

`invoices.client_name`/`client_tax_id` son NOT NULL (diccionario §6.2) pero `orders.*` son nullable y RF-24 exige «datos del cliente (nombre/razón social y RIF/cédula)». El docx **no** define valores por defecto (verificado). **Decisión ratificada:** `request.clientName ?? order.clientName ?? "Consumidor final"` y `request.clientTaxId ?? order.clientTaxId ?? "-"`. Justificación: el comprobante administrativo siempre es emitible (docx §1.2 lo define como «control administrativo interno», no fiscal), y `"Consumidor final"` es la convención administrativa estándar en Venezuela; `"-"` evita un RIF falso.

### 11.8 `changeCurrency` en el request del cobro (desviación documentada del body mínimo)

RF-23 exige «permitir al Cajero **registrar la moneda** y medio de pago en que fue entregado dicho cambio». El body mínimo propuesto no permitía elegir la moneda del vuelto (el servidor la habría decidido opacamente). **Decisión ratificada:** campo opcional `changeCurrency: "LCU" | "FC"` (default: la moneda del último pago en efectivo; §6.2 paso 8a). Desviación del body propuesto, documentada, con fuente literal RF-23.

### 11.9 Derogación de `PATCH /status → PAID` (impacto en pruebas)

M3 §7.2 ya declaraba «En M5 se ejecutará dentro de la transacción de cobro». Desde M5.1, `PATCH` con `PAID` ⇒ 409 `"El cobro de la comanda se realiza mediante el registro de pagos"` (§7.2). **Única aserción de regresión que cambia:** O-33 (`@qa` debe actualizarla; ninguna otra prueba de M1–M4 toca el `PAID` vía PATCH). El único escritor de `PAID` pasa a ser `InvoiceService.collectPayment` (vía `applyStatusTransition`, doctrina M3 §7.4 del punto único de escritura).

### 11.10 Precio unitario efectivo en `invoice_details` (incluye modificadores)

El diccionario §6.3 define `unit_price` como «precio unitario aplicado». Si se facturara solo el precio base, `Σ invoice_details.subtotal` ≠ `OrderResponse.subtotal` (M3 §4.5.5 incluye `modifiers.additionalCost`) y la factura no reflejaría lo cobrado. **Decisión ratificada:** `unit_price` = precio efectivo (`unitPrice + Σ additionalCost`, 2 dec); `subtotal = quantity × unit_price`; la concordancia `Σ details.subtotal = invoices.subtotal` es garantía del servicio (prueba PAY-01). El desglose base/modificadores queda visible en la comanda (M3) y en la precuenta (`unitPrice` + `modifiersTotal`).

### 11.11 Cobro exige `PREBILL` explícito (sin auto-prebill desde `SENT`)

RF-21+RF-23 y el flujo aprobado §4.4 (pasos 2→4: precuenta → cobro con turno activo) hacen de la precuenta un paso visible del salón (mesa `TO_BILL`). Un auto-prebill oculto saltaría ese estado intermedio que el mesonero ve. **Decisión ratificada:** `SENT`/`OPEN` + `POST /payments` ⇒ 409 `"La comanda debe estar en estado PREBILL antes del cobro"`. El cajero debe llamar primero a `POST /prebill` (idempotente, barato).

### 11.12 `REINTEGRATE` usa la receta vigente (asimetría documentada)

`invoice_details` no persiste la receta (solo nombre/cantidad/precio). La devolución de stock usa la receta **vigente** del producto — la misma asimetría que la deducción original (M4 §6.2, que dedujo con la receta vigente al `PREPARING`). Si la receta cambió entre la venta y la anulación, la devolución puede diferir de lo deducido; se documenta como limitación aceptada (coherente con la doctrina de snapshot de M3/M4: solo precios/nombres/áreas se congelan).

### 11.13 `WASTE` genera filas de auditoría `Merma`; la anulación no reabre comanda ni reescribe el acta

1. RF-35 exige «registrarse como merma»: se materializa por línea de receta de detalles compuestos como `InventoryAdjustment {negative, "Merma", user = admin}` — **fila de auditoría pura sin descuento adicional** (patrón congelado M4 §4.4.4/§11.8: el stock ya se dedujo al `PREPARING`; escritura directa al repositorio, prohibido `InventoryAdjustmentService.createInventoryAdjustment`). Simples sin fila (la tabla exige `supply_id`).
2. La anulación **no** reabre la comanda (`PAID` terminal, RN-07 «no podrá ser reabierta») ni reocupa la mesa.
3. El acta de un turno ya cerrado **no** se reescribe (inmutabilidad del acta; la reversión de ingresos es por consulta, §6.5, y los reportes de M6 mostrarán la anulación).

### 11.14 `final_counted_cash` = conteo en Bs (un solo campo)

RF-34 habla de «los montos contados físicamente» (plural) y de fondos en LCU **y divisas**, pero el diccionario §6.1 define **un solo** campo `final_counted_cash`. **Decisión ratificada (congelada #8):** el campo registra el efectivo contado en **Bs**; el esperado en divisas (`expectedCashFc`) se devuelve como referencia informativa del acta pero no se persiste ni se compara (sin columna para el conteo FC). Si la operación exige acta bidivisa, es cambio de diccionario (`@database`) — listado en §12.4.

### 11.15 Sello de la tasa de cambio en la factura — decisión ratificada por el usuario (27-11-2026)

La primera versión de esta spec documentó como **limitación** que `invoices` no tuviera columna de tasa (el diccionario §6.2 no la define y `system_config` no guarda histórico): la tasa vigente al cobro solo era reconstruible parcialmente desde los montos LCU/FC de `payments`. **El usuario del producto ratificó sellar la tasa** (27-11-2026), honrando el precedente del legacy `FacturaVenta.tasa_cambio_bcv`:

* Columna `exchange_rate DECIMAL(12,4) NOT NULL` en `invoices` (§2.3/§2.8), atributo Java `exchangeRate`: **snapshot de `system_config.exchangeRate` en el momento del cobro** (§4.4.4 regla 2).
* Justificación: (a) auditabilidad de comprobantes **inmutables** (RN-07/RNF-06: la factura no se recalcula nunca, así que la tasa con la que fue emitida debe viajar en ella); (b) verificación LCU↔FC perpetua de pagos y equivalentes (RF-22 «garantizando la concordancia matemática»); (c) precedente del legacy eliminado.
* **Solo lectura:** expuesta como `InvoiceResponse.exchangeRate` (§4.5.2); el request de cobro **no** la admite (§4.4.1). Las alícuotas IVA/IGTF no se sellan (el diccionario §6.2 no las define): quedan evidenciadas por `subtotal`/`tax_amount`/`igtf_amount` y son re-derivables.
* La incorporación de la columna al diccionario §6.2 es **transferencia pendiente para `@database`** (§13, patrón M3 §11.12). Ver §12.5 (RESUELTO).

### 11.16 Correlativo de la nota de anulación `ANU-%06d` — decisión ratificada por el usuario (27-11-2026)

RF-35 exige «un comprobante de anulación **con su propio número correlativo**» y RN-03 correlatividad «estrictamente consecutiva… **por cada serie**», pero `void_invoices` (diccionario §6.5) **no tiene columna de correlativo** y las decisiones congeladas solo definen `FAC-%06d` para facturas. La primera versión de esta spec dejó el punto **diferido** (anulación sin número propio). **El usuario del producto ratificó la decisión inversa (27-11-2026): la nota de anulación SÍ emite correlativo propio en la Fase 5.1.** Decisión incorporada al modelo y al contrato:

* Columna `sequential_number VARCHAR(50) NOT NULL UNIQUE` en `void_invoices` (§2.6/§2.8, restricción `uk_void_invoices_sequential_number`), atributo Java `sequentialNumber`, formato `"ANU-%06d"` — serie **propia** (independiente de `FAC-`), única, consecutiva y sin saltos, asignada por el servidor con la misma mecánica que las facturas: bloqueo pesimista sobre el máximo + `UNIQUE` de respaldo (§4.6 regla 5, `findTopByOrderBySequentialNumberDesc` con `@Lock(PESSIMISTIC_WRITE)`).
* Expuesto como **`noteSequentialNumber`** en `InvoiceResponse` (§4.5.2/§4.6) — nombre de campo definido en `camelCase` con prefijo `note` para no colisionar con el `sequentialNumber` de la factura dentro del mismo DTO y autodocumentar la serie `ANU-`. **Solo lectura:** nunca proviene del cliente (el DTO de anulación solo acepta `reason` e `inventoryAction`).
* La incorporación de la columna al diccionario §6.5 es **transferencia pendiente para `@database`** (§13, patrón M3 §11.12). Ver §12.3 (RESUELTO).

### 11.17 `exchangeRate` por defecto = 36.0000

El docx no fija valor inicial de la tasa (verificado: ninguna cifra de tasa aparece en el IEEE). **Decisión ratificada:** `36.0000` Bs/divisa como valor de desarrollo sembrado (§8.1), editable por el admin (RF-31 «definir y actualizar el valor vigente»). El ejemplo §6.3 usa 36.0000 para que `@qa` lo reproduzca.

### 11.18 Alcance de `system_config` en M5.1

CH-M06-01/02 (parametrización completa) son del Módulo 6, pero la caja consume identidad (RF-30: «reflejados de forma estándar en los comprobantes de venta y precuentas») y tasas (RF-22: «a partir de la tasa oficial configurada»). **Decisión ratificada:** M5.1 expone el CRUD mínimo (`GET` todos / `PUT` admin, fila única) y las casillas CH-M06-01/02 **no** se marcan (se cierran en M6 con la UI completa de parametrización).

### 11.19 Columnas heredadas de `Auditable` sobre el diccionario §6

El diccionario §6 no lista `created_at`/`sync_status` en varias tablas (p. ej. §6.3 `invoice_details` no tiene marcas). **Decisión ratificada (congelada #9):** todas las entidades de M5 extienden `Auditable` por uniformidad con CH-M01-02 (precedente M3 §11.3). El diccionario se actualiza por `@database` (§13).

### 11.20 Comanda sin ítems facturables ⇒ 409

RN-01 no cubre el caso «todos los ítems anulados»: una factura vacía gastaría correlativo (RN-03) y dejaría `subtotal = 0`. **Decisión ratificada:** precuenta y cobro exigen ≥ 1 ítem no anulado → 409 `"La comanda no tiene ítems para facturar"` (espejo del guard M3 «al menos un ítem no anulado» para `OPEN→SENT`).

### 11.21 Referencias de pago sin verificación externa

Límite explícito del docx §1.2: «la verificación de referencias de pago móvil y transferencias será manual». `referenceNumber` solo se valida no-vacío (RF-23 «solicitando el número de referencia») y se persiste para el acta; no hay llamada bancaria ni validación de formato.

### 11.22 Límite defensivo de 10 pagos por cobro

RF-23 no fija máximo de métodos por cobro. **Decisión ratificada:** `@Size(max = 10)` con 400 propio — límite operativo defensivo contra cuerpos anómalos, coherente con los límites de lote de M3 §6.6.

### 11.23 RN-08 aplica también a `admin`

RF-23 dice «al Cajero… en un turno de caja abierto», pero el admin puede cobrar (matriz M3 `PREBILL→PAID` incluye admin). **Decisión ratificada (encargo de fase):** el turno exigido es el del **usuario autenticado**, sea `cashier` o `admin` (`invoice.cash_shift_id` = turno `OPEN` del autenticado). No se acepta cobrar «con el turno de otro».

### 11.24 Visibilidad de `cashier` sobre facturas y turnos ajenos

Mínimo privilegio: `cashier` solo consulta turnos/facturas propios (filtros implícitos §4.2.2/§4.5.1). En listados filtrados por recursos ajenos se devuelve **lista vacía** (no 403) para no filtrar existencia; en acceso directo por `id` sí 403 (consistente con M3 §4.4.1 regla 1). Revisión de `@security` pendiente sobre esta regla.

### 11.25 Redondeo `HALF_UP` a 2 decimales

RF-22 exige «concordancia matemática». **Decisión ratificada:** todos los montos LCU y los equivalentes FC se redondean `HALF_UP` a 2 decimales en cada paso de §6.2; los residuos de redondeo del vuelto en FC (≤ `0.005 × rate`) quedan en caja y se absorben en el arqueo.

---

## 12. Conflictos abiertos

Pendientes de decisión del `@supervisor` (o de verificación/decisión del usuario del producto). Ninguno bloquea la redacción, pero **sí** deben resolverse antes o durante la implementación de `@backend`; los puntos que afectan fórmulas o esquema están marcados. **Estado al cerrar esta especificación (ratificaciones del usuario, 27-11-2026):** 12.1 **resuelto por verificación visual del usuario** (modelo del IGTF confirmado, a solicitud del supervisor); 12.3 **resuelto por ratificación del usuario** (la nota de anulación SÍ emite correlativo `ANU-%06d` en 5.1, incorporado al modelo §2.6/§2.8 y al contrato §4.6); 12.5 **resuelto por ratificación del usuario** (sello de `exchange_rate` en `invoices`, incorporado al modelo §2.3/§2.8 y al contrato §4.4/§4.5). Siguen abiertos: 12.2, 12.4 y 12.6 (trazabilidad/arbitraje).

### 12.1 Modelo de cobro del IGTF — **RESUELTO: verificado por el usuario del producto (27-11-2026)**

**Registro de verificación:** el PNG `secuencia_facturacion_calculo_cobro_mixto.png` no pudo leerse mecánicamente en esta sesión (modelo sin soporte de visión; shell/OCR restringidos a `pandoc`; subagentes anidados no disponibles por límite de profundidad). Se abrió el diagrama **al usuario del producto** en el panel de archivos de la sesión, **a solicitud del supervisor**, y el usuario lo **verificó visualmente y confirmó** el modelo normativo de §6.2:

1. ✔ El IGTF se cobra **en Bs, aparte** de los montos de pago registrados (modelo de esta spec, derivado de la fórmula congelada #8). El modelo alternativo C (IGTF dentro del efectivo en Bs registrado) queda **descartado**.
2. ✔ La cobertura se comprueba contra el **total de la precuenta** (`subtotal + taxAmount`); el arqueo conserva el término `+ igtfAmount` (decisión congelada #8 confirmada, sin re-ratificación necesaria).
3. ✔ El IGTF se cobra en **LCU** (decisión congelada #7) y el vuelto se calcula incluyendo el IGTF entregado (§6.2 paso 8a).

El orden del diagrama — **subtotal → IVA → total → IGTF → vuelto** — queda verificado. **No queda acción pendiente de este punto**; §6.2/§6.3 son normativos definitivos para `@backend` y `@qa`.

### 12.2 RF-21 «Mesonero o Cajero» vs matriz congelada cashier/admin

Divergencia consciente mantenida (§11.6). Si el `@supervisor` ratifica el literal del docx, el cambio (matriz M3 §7.2 + caso O-38 + `OrderService.ORDER_TRANSITIONS`) reabre módulo cerrado y debe tratarse como cambio formal con re-ejecución de QA.

### 12.3 Correlativo de la nota de anulación (RF-35/RN-03 vs diccionario §6.5) — **RESUELTO: ratificado por el usuario (27-11-2026)**

**Conflicto original:** RF-35 exige correlativo propio para la nota de anulación y RN-03 correlatividad «por cada serie», pero el diccionario §6.5 no define la columna y las decisiones congeladas solo cubrían `FAC-%06d`. La primera versión de esta spec lo dejó diferido (anulación sin número; propuesta `ANU-%06d` para fases posteriores).

**Resolución:** el usuario del producto **invirtió el diferimiento y ratificó que la nota SÍ emite correlativo propio en la Fase 5.1**: columna `sequential_number` en `void_invoices` (§2.6/§2.8), formato `"ANU-%06d"`, serie propia asignada por el servidor con bloqueo pesimista + `UNIQUE` (§4.6 regla 5), expuesta como `noteSequentialNumber`. **Pendiente transferido a `@database`:** incorporar la columna al diccionario §6.5 (§13, patrón M3 §11.12). Ver §11.16.

### 12.4 Acta de arqueo unidivisa (RF-34 «montos contados» plural vs `final_counted_cash` único)

Resuelto como conteo en Bs (§11.14), pero si la operación exige acta bidivisa (conteo FC persistido y comparado), es cambio de diccionario §6.1 para `@database`.

### 12.5 Sello de tasa de cambio en la factura — **RESUELTO: ratificado por el usuario (27-11-2026)**

**Conflicto original:** la entidad legacy `FacturaVenta` guardaba la tasa usada (`tasa_cambio_bcv`), pero el diccionario §6.2 no define columna de tasa en `invoices`; la primera versión de esta spec lo documentó como limitación (tasa reconstruible solo parcialmente desde los montos de `payments`).

**Resolución:** el usuario del producto ratificó que **cada factura sella la tasa usada en su emisión**: columna `exchange_rate DECIMAL(12,4) NOT NULL` en `invoices` (§2.3/§2.8), snapshot de `system_config.exchangeRate` al cobrar (§4.4.4 regla 2), expuesta como `exchangeRate` de solo lectura en `InvoiceResponse` (§4.5.2); el request de cobro **no** la admite (§4.4.1). **Pendiente transferido a `@database`:** incorporar la columna al diccionario §6.2 (§13, patrón M3 §11.12). Ver §11.15.

### 12.6 RN-02 literal: «transferencias extranjeras o criptoactivos»

RN-02 (docx y especificacion_general) incluye transferencias extranjeras y criptoactivos en la base del IGTF, pero el catálogo congelado de métodos (diccionario §6.4) solo tiene `TRANSFER` nacional y no tiene método cripto. **Decisión congelada #7 aplicada:** IGTF exclusivamente sobre `CASH_FC`. Punto de extensión documentado: si se añade un método `FOREIGN_TRANSFER`/`CRYPTO` en el futuro, la base del IGTF se extiende (cambio de catálogo + diccionario). No es conflicto de esta fase; se lista para trazabilidad.

---

## 13. Documentos actualizados

| Documento | Cambio aplicado |
| :--- | :--- |
| `docs/specs/MODULO5_BACKEND_SPEC.md` | **Nuevo.** Este documento |
| `docs/specs/FRONTEND_BACKEND_CONTRACT.md` | Nueva **§8 «Contrato del Módulo 5 — Caja, Precuenta, Pagos y Facturación (v1.0)»**: tabla de endpoints, reglas de cliente obligatorias y prohibiciones (estilo de §6/§7) |
| `docs/specs/diccionario_datos.md` | **Sin tocar en esta fase** (regla del proyecto, igual que M4 §12). Pendiente para `@database`: códigos de estado en inglés en §6.1/§6.4/§6.5 con etiqueta de equivalencia (como se hizo en §5.6); columnas heredadas de `Auditable` (§11.19); equivalencias nuevas en §5.6 (`CashShiftStatus`, `PaymentMethod`, `InventoryAction`); **transferencias ratificadas por el usuario (27-11-2026):** columna `sequential_number` de la nota de anulación `ANU-%06d` en §6.5 (§11.16/§12.3) y columna `exchange_rate` sellada en §6.2 (§11.15/§12.5) — patrón M3 §11.12 |
| `docs/specs/checklist.md` | **Aplicado en esta revisión (27-11-2026):** nota de estado «Fase 5.1 backend especificada / frontend pendiente» al inicio del Módulo 5 (estilo de las notas M3/M4) y anotación **Backend (Fase 5.1)** en CH-M05-01..06, con las ratificaciones del usuario (IGTF verificado, `ANU-%06d`, sello de tasa) y la nota de regresión O-33. Las casillas **no** se marcan hasta cerrar la fase completa |
| `docs/specs/plan_desarrollo.md`, `docs/specs/especificacion_general.md` | Sin cambios obligatorios (la trazabilidad CH/RF ya remite aquí). Opcional: nota de alcance de la Fase 5.1 a criterio del `@supervisor` |

---

## 14. Resumen del contrato resultante

| Método | Ruta | Rol mínimo | Propósito |
| :--- | :--- | :--- | :--- |
| POST | `/api/cash-shifts` | `cashier`/`admin` | Abrir turno (409 si ya tiene uno abierto) |
| GET | `/api/cash-shifts?userId=&status=` | `cashier` (propios)/`admin` | Listar turnos (filtro implícito por usuario) |
| GET | `/api/cash-shifts/active` | `cashier`/`admin` | Turno abierto del autenticado (404 si no) |
| GET | `/api/cash-shifts/{id}` | `cashier` (propio)/`admin` | Detalle con resumen de cobros |
| POST | `/api/cash-shifts/{id}/close` | `cashier` (propio)/`admin` | Arqueo: acta con esperado/diferencia (409 ya cerrado) |
| POST | `/api/orders/{id}/prebill` | `cashier`/`admin` | Precuenta idempotente (RF-21, RN-01, mesa `TO_BILL`) |
| POST | `/api/orders/{id}/payments` | `cashier`/`admin` (RN-08) | Cobro mixto atómico: `FAC-NNNNNN` + pagos + vuelto + `PAID` + mesa libre |
| GET | `/api/invoices?cashShiftId=&orderId=` | `cashier` (propios)/`admin` | Listar facturas |
| GET | `/api/invoices/{id}` | `cashier` (propios)/`admin` | Factura con detalles, pagos, tasa sellada y estado de anulación |
| POST | `/api/invoices/{id}/void` | `admin` (exclusivo) | Anulación con motivo + `REINTEGRATE`/`WASTE`; emite nota `ANU-NNNNNN` (409 ya anulada) |
| GET | `/api/system-config` | autenticado | Empresa, tasa y alícuotas vigentes |
| PUT | `/api/system-config` | `admin` | Actualizar fila única (RF-30/RF-31) |
| PATCH | `/api/orders/{id}/status` (`PAID`) | — | **Derogado**: 409, el cobro es `POST /payments` (§7.2) |
