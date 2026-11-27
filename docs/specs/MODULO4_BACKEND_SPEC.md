# Especificación Técnica de Backend — Módulo 4: Despacho a Cocina y Barra (KDS)

**Estándar de Referencia:** IEEE 830 / ISO/IEC/IEEE 29148
**Versión:** 1.0
**Fecha:** Noviembre 2026
**Fase:** 4.1 — Solo backend (el frontend PWA del KDS se especifica en una fase posterior)
**Documentos base:** `docs/specs/especificacion_general.md` (RF-17..RF-20, RF-28, RF-29, RN-01, RN-05, flujo §4.2/§4.3), `docs/specs/plan_desarrollo.md` (CH-M04-01..03), `docs/specs/checklist.md`, `docs/specs/MODULO3_BACKEND_SPEC.md` (§1.4, §4.5, §5, §6.3.1, §7, §11.6/§11.7), `docs/specs/FRONTEND_BACKEND_CONTRACT.md`, `docs/requerimentos/RestaurantePWA_Especificacion_Requisitos_IEEE.docx`.
**Código de referencia (estado actual):** `backend/src/main/java/com/simesa/backend/` — módulos 1 a 3 en verde (204 pruebas, Mockito puro, sin MockMvc).

> **Regla de oro:** este documento no crea requerimientos nuevos. Toda funcionalidad aquí descrita es trazable a un RF/RN/CH existente. Las contradicciones detectadas se resuelven en la sección **§11 Decisiones y desviaciones**.

---

## Índice

1. [§1 Alcance y trazabilidad](#1-alcance-y-trazabilidad)
2. [§2 Modelo de datos final](#2-modelo-de-datos-final)
3. [§3 Enumeraciones y serialización JSON](#3-enumeraciones-y-serialización-json)
4. [§4 Contrato REST](#4-contrato-rest)
5. [§5 Matriz de permisos por rol](#5-matriz-de-permisos-por-rol)
6. [§6 Reservas, deducción de inventario y modo offline](#6-reservas-deducción-de-inventario-y-modo-offline)
7. [§7 Reglas de transición de estados](#7-reglas-de-transición-de-estados)
8. [§8 Cambios en DevDataSeeder e infraestructura](#8-cambios-en-devdataseeder-e-infraestructura)
9. [§9 Plan de pruebas exigido a @qa](#9-plan-de-pruebas-exigido-a-qa)
10. [§10 Checklist de avance backend](#10-checklist-de-avance-backend)
11. [§11 Decisiones y desviaciones](#11-decisiones-y-desviaciones)
12. [§12 Documentos actualizados](#12-documentos-actualizados)

---

## 1. Alcance y trazabilidad

### 1.1 Objetivo de la funcionalidad

Habilitar en el backend el despacho del Módulo 4: parametrización de las áreas de preparación activas y su asociación con las categorías del menú (RF-18), transmisión de comandas a despacho con división automática por destino y reserva temporal de insumos (RF-19), cola KDS cronológica con transiciones de cocina y fuente de la notificación visual en sala (RF-20), deducción definitiva de existencias al pasar ítems a `PREPARING` (RF-28 / CH-M02-09, deuda declarada en M3 §1.4 y §11.9) y materialización de la merma en `inventory_adjustments` (RF-17 / RF-29, deuda declarada en M3 §11.6).

El flujo operativo cubierto es el aprobado en `especificacion_general.md` §4.2 paso 5 («Al confirmar, el sistema reserva stock y transmite los ítems a cocina/barra») y §4.3 completa («visualiza la cola cronológica… deduce automáticamente los insumos según la receta… marca como Listo para Servir… el mesonero recibe la notificación visual»).

**Fuera de alcance de esta fase (Fase 4.1):** interfaz PWA del KDS (pantallas por área, botones, polling), cola de impresión térmica (§11.1), push en tiempo real por WebSocket/SSE (§11.17), precuenta fiscal, cobros y facturación (M5), reservas formales.

### 1.2 Trazabilidad CH-M04-xx → endpoints y reglas

| Ítem checklist | Requisito | Endpoints / reglas que lo cubren | Estado backend |
| :--- | :--- | :--- | :--- |
| **CH-M04-01** | RF-18 | `GET/POST/PUT/DELETE /api/preparation-areas`; `categories.destination_area` como valor por defecto del producto (§2.3, §4.2, §4.4.6) | Cubierto |
| **CH-M04-02** | RF-19, RF-09, RN-05 | Transición `OPEN→SENT` en `PATCH /api/orders/{id}/status` (validación de stock, reservas en `supply_reservations`, sello `sentAt`); adición tardía (§2.4, §2.5, §4.4.1, §4.4.2, §6) | Cubierto |
| **CH-M04-03** | RF-20, RN-01 | `GET /api/kds/queue`, `GET /api/kds/notifications`; transiciones `PENDING→PREPARING→READY` por `ROLE_kitchen` en `PATCH /api/orders/{id}/items/{itemId}` (§4.3, §4.4.3, §7.3, §7.4) | Cubierto |
| **Deuda M3 §1.4** | CH-M02-09, RF-28 | Deducción de existencias al pasar a `PREPARING` (compuesto por receta, simple directo), §4.4.3, §6.2 | Cubierto |
| **Deuda M3 §11.6** | RF-17, RF-29 | Materialización de merma en `inventory_adjustments` (tipo `negative`, motivo `Merma`) desde `cancelItem`/`updateItem`, §4.4.4, §4.4.5, §11.8 | Cubierto |

**Nota RF-09:** el catálogo M2 ya definía la disponibilidad «descontando el stock reservado por órdenes en curso». M2 la implementó sin reservas (M4 no existía); esta fase la realiza por completo extendiendo `ProductService.isProductAvailable` (§6.3).

### 1.3 Lo que queda para el frontend (Fase 4.2)

| Elemento | Descripción | Dependencia backend |
| :--- | :--- | :--- |
| Pantalla KDS por área | Cola cronológica de comandas filtrada por `Cocina` / `Barra`, con cronómetro por ítem | `GET /api/kds/queue?area=` |
| Botones de cocina | «En Preparación» y «Listo para Servir» sobre cada ítem, cuerpo mínimo `{ "status": "PREPARING" }` / `{ "status": "READY" }` | `PATCH /api/orders/{id}/items/{itemId}` |
| Notificación visual en sala | Indicador de comandas con ítems listos sin entregar (RF-20 paso 4) | `GET /api/kds/notifications` (polling, §11.17) |
| Cronómetro | Mostrar `elapsedMinutes` tal como lo devuelve el backend | Campo calculado (§4.3.1) |
| Administración de áreas | CRUD de áreas de preparación (solo admin) | `/api/preparation-areas` |
| Asignación de área por categoría | Selector opcional de área en el admin del menú | `destinationArea` en `CategoryRequest`/`CategoryResponse` (§4.4.6) |
| Cola de impresión | **Fuera de alcance de la fase** (§11.1) | — |

### 1.4 Lo que queda para M5

| Elemento pendiente | Motivo |
| :--- | :--- |
| `PREBILL→PAID` dentro de la transacción de cobro, emisión de `invoices` y liberación de mesa | RF-21..RF-24 |
| Precálculo fiscal de precuenta (subtotal, IVA, IGTF) | RF-21, RN-02 |

Las cuatro deudas que M3 §1.4 dejó para M4 (transiciones de cocina, deducción de stock, materialización de merma y división por destino con reservas) quedan **cerradas** por esta especificación.

---

## 2. Modelo de datos final

### 2.1 Convenciones del modelo

1. Hereda íntegras las convenciones de M3 §2.1: entidades que extienden `com.simesa.backend.model.Auditable` (`created_at`, `updated_at` en UTC, `sync_status`), tablas y columnas en `snake_case` inglés, atributos Java y claves JSON en `camelCase`, PK `Integer` con `GenerationType.IDENTITY`, y la **regla UTC** (el servidor sella sus propias marcas; las marcas del cliente solo se comparan, nunca se persisten).
2. **Sin migraciones manuales:** `ddl-auto=update` crea las dos tablas nuevas y añade las dos columnas nuevas. El DDL de §2.7 es el contrato de referencia para la revisión de `@database` (§12: el diccionario se actualiza aparte y **no** se toca desde esta fase).
3. `sync_status` de toda escritura de M4 se fija en `SYNCED` (doctrina M3 §11.8): el KDS es una pantalla online de LAN; las filas de `supply_reservations` son registro operativo del servidor, nunca se sincronizan al cliente.
4. Los valores `"Cocina"` / `"Barra"` de `destinationArea` **se mantienen** como `String` (decisión ratificada M3 §11.7, coherencia con M2). `preparation_areas` es el catálogo admin de esos nombres; no se introduce ningún enum ni FK que los sustituya (§11.2).

### 2.2 Tabla `preparation_areas` (nueva)

**Propósito:** catálogo de áreas de despacho activas administrado por el rol admin (RF-18). Los nombres sembrados coinciden **deliberadamente** con los valores ya usados por `products.destination_area` y `order_items.destination_area`.

**Entidad JPA:** `PreparationArea` (paquete `com.simesa.backend.model`).

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `name` | `VARCHAR(100)` | NOT NULL | — | `UNIQUE` (`uk_preparation_areas_name`) |
| `description` | `VARCHAR(255)` | NULL | — | — |
| `is_active` | `BOOLEAN` | NOT NULL | `TRUE` | — |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` |

Sin FK salientes. **No** recibe FK entrantes: `categories.destination_area` y `products.destination_area` la referencian **por nombre** (String, §11.2); la integridad se custodia en los endpoints de §4.2 (rename/delete con 409).

**Valores sembrados** (`DevDataSeeder`, §8.1): `"Cocina"` y `"Barra"`, ambas activas.

### 2.3 Columna nueva `categories.destination_area`

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `destination_area` | `VARCHAR(30)` | NULL | — | — |

**Propósito (RF-18):** asociación de cada categoría del menú al área de preparación. **NULL = sin área asignada** (los productos de la categoría caen al default `"Cocina"`). Sirve de **valor por defecto** del producto en `ProductService.createProduct`/`updateProduct` (§4.4.6): si el request no trae `destinationArea`, se toma `category.destinationArea` y, si este es null, `"Cocina"` (default M2 preservado → retrocompatible con las pruebas M2/M3).

**No** se valida contra `preparation_areas` en los writes de categoría/producto (§11.3). Los ítems existentes **no** se recalculan (doctrina de snapshot, M3 §4.5.4).

### 2.4 Columna nueva `orders.sent_at`

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `sent_at` | `TIMESTAMP WITH TIME ZONE` | NULL | — | UTC |

**Propósito (RF-19 «registrando la hora de emisión»):** sello de la transmisión a despacho. Se expone como `sentAt` en `OrderResponse` (`null` si la comanda no ha sido enviada) y da el orden **FIFO cronológico** de la cola KDS (§4.3.1).

Reglas de sellado:

| Ruta | Comportamiento |
| :--- | :--- |
| `PATCH /api/orders/{id}/status` `OPEN→SENT` (online) | `sentAt = ahora UTC` del servidor, en la misma transacción que las reservas |
| `POST /api/orders/sync` (offline) | El applier sella `sentAt = ahora UTC` **al aplicar** cualquier comanda que queda en `SENT` (creación con `status = SENT` o actualización a `SENT`). Sin reservas y sin validación (§6.5, §11.4) |
| Reenvío tras reversión `PREBILL→OPEN` | `OPEN→SENT` vuelve a ejecutarse ⇒ `sentAt` se **re-sella** al nuevo instante (FIFO = última transmisión, §11.16) |

### 2.5 Tabla `supply_reservations` (nueva)

**Propósito (RF-19 «reservando temporalmente los insumos del inventario»):** reserva lógica de insumos por ítem transmitido, entre la transmisión y la deducción definitiva.

**Entidad JPA:** `SupplyReservation` (paquete `com.simesa.backend.model`).

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `supply_id` | `INTEGER` | NOT NULL | — | FK → `supplies(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_supply_reservations_supply_id`) |
| `order_item_id` | `INTEGER` | NOT NULL | — | FK → `order_items(id)` `ON DELETE CASCADE` / `ON UPDATE CASCADE` (`fk_supply_reservations_order_item_id`) |
| `quantity` | `DECIMAL(12,4)` | NOT NULL | — | `= recipe.quantity × item.quantity` en el momento del cálculo |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` |

Restricción `UNIQUE (order_item_id, supply_id)` (`uk_supply_reservations_item_supply`): una fila por línea de receta de cada ítem.

**Semántica de vida de la fila (detalles en §6.2):**

* «Reserva activa» = **fila existente**. Liberar = **borrado físico** de la fila (§11.7); no hay flag de estado ni soft delete.
* `reservedActive(supplyId)` = `Σ quantity` de todas las filas del insumo (al no existir filas liberadas, la suma es directa).
* Solo productos **compuestos** generan filas (una por línea de receta con `quantity > 0`). Los productos simples se controlan directamente sobre `products.stock_current` y no generan reservas (§6.3).
* Un compuesto sin líneas de receta no genera filas ni validaciones (suma vacía).

### 2.6 `order_items` — sin cambios de columna

M4 no añade columnas a `order_items`: todo lo que necesita ya existe desde M3 (`status`, `destination_area`, `is_waste`, `waste_quantity`, `authorized_by_user_id`, `cancellation_reason`). Los cambios de M4 sobre esta tabla son de **comportamiento** (transiciones de cocina, deducción, merma), no de esquema.

### 2.7 DDL de referencia (H2)

```sql
CREATE TABLE preparation_areas (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  description VARCHAR(255),
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_preparation_areas_name UNIQUE (name)
);

CREATE TABLE supply_reservations (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  supply_id INT NOT NULL,
  order_item_id INT NOT NULL,
  quantity DECIMAL(12,4) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_supply_reservations_item_supply UNIQUE (order_item_id, supply_id),
  CONSTRAINT fk_supply_reservations_supply_id FOREIGN KEY (supply_id)
      REFERENCES supplies (id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_supply_reservations_order_item_id FOREIGN KEY (order_item_id)
      REFERENCES order_items (id) ON DELETE CASCADE ON UPDATE CASCADE
);

ALTER TABLE categories ADD COLUMN destination_area VARCHAR(30);
ALTER TABLE orders ADD COLUMN sent_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX idx_supply_reservations_order_item_id ON supply_reservations (order_item_id);
CREATE INDEX idx_supply_reservations_supply_id ON supply_reservations (supply_id);
CREATE INDEX idx_orders_sent_at ON orders (sent_at);
```

> `ddl-auto=update` aplica los `CREATE` y los `ALTER` automáticamente sobre bases H2 existentes (columnas nuevas NULL ⇒ sin riesgo sobre datos previos). El DDL anterior es el contrato de referencia para `@database`; el diccionario de datos se actualiza en su propia tarea (§12).

### 2.8 Repositorios requeridos

| Repositorio | Métodos mínimos |
| :--- | :--- |
| `PreparationAreaRepository` (nuevo) | `findByName`, `existsByName`, `findAllByOrderByNameAsc` |
| `SupplyReservationRepository` (nuevo) | `findByOrderItemId`, `findBySupplyId`, `deleteByOrderItemId`, `deleteByOrderItemIdIn`, `deleteByOrderId` (JPQL vía `OrderItem.orderId`), suma de `quantity` por `supplyId` (`reservedActive`) |
| `CategoryRepository` (extensión) | `countByDestinationArea`, `existsByDestinationArea` |
| `ProductRepository` (extensión) | `existsByDestinationArea` |
| `CustomerOrderRepository` (extensión opcional) | `findByStatus` ya existe; opcional `findByStatusIn(List)` para las notificaciones |
| `OrderItemRepository` | Sin cambios obligatorios (el filtrado por estado/área de la cola puede hacerse en servicio sobre `findByOrderId`) |

No se elimina ninguna entidad legacy en M4.

---

## 3. Enumeraciones y serialización JSON

### 3.1 Catálogo de estados — sin cambios

M4 **no introduce enumeraciones nuevas**. El catálogo de M3 §3.1 permanece intacto (`@JsonValue` = código inglés, `@JsonCreator` estricto, `statusLabel` en español solo lectura). Las dos transiciones que M3 tenía reservadas quedan ahora alcanzables:

| Enum Java | Código JSON | Etiqueta (`statusLabel`) | Ahora alcanzable por |
| :--- | :--- | :--- | :--- |
| `ItemStatus` | `PREPARING` | En Preparación | `kitchen` / `admin` (§7.3); coincide con el botón del flujo §4.3 paso 2 |
| `ItemStatus` | `READY` | Listo para Servir | `kitchen` / `admin` (§7.3); botón del flujo §4.3 paso 3 |

`OrderStatus`, `TableStatus` y sus etiquetas no cambian. RN-01 sigue bloqueando `PREBILL`/`PAID` con ítems `PENDING`/`PREPARING` (M3 §7.2, sin cambios).

### 3.2 Propiedades nuevas — ninguna es enumeración

| Propiedad | Tipo JSON | Naturaleza |
| :--- | :--- | :--- |
| `destinationArea` (en `CategoryRequest`/`CategoryResponse`) | `string \| null` | `String` libre, máx 30; valores sembrados `"Cocina"` / `"Barra"`; **no** se valida contra `preparation_areas` (§11.3) |
| `sentAt` (en `OrderResponse`) | `string \| null` | ISO-8601 UTC (`"2026-11-27T14:03:00Z"`); `null` si la comanda no ha sido transmitida |
| `isActive`, `description`, `categoriesCount` (áreas) | `boolean` / `string \| null` / `number` | Como en `DiningTable`/`Sector` (patrón M2/M3) |
| `elapsedMinutes` (KDS) | `number` | **Calculado al serializar**: minutos enteros (truncados) entre `itemCreatedAt` y el instante de la respuesta en UTC; no se persiste (§11.18) |
| `modifierNames`, `readyItemNames` (KDS) | `string[]` | Solo lectura, derivados de las filas de `item_modifiers` / ítems `READY` |
| `readyItemsCount` (KDS) | `number` | Calculado |

`preparation_areas.name` y todo `destinationArea` permanecen `String`: la parametrización de RF-18 es un **catálogo de nombres**, no un enum ni una FK (§11.2).

### 3.3 Reglas de implementación exigidas

1. CamelCase estricto en todo JSON nuevo; prohibido `snake_case` y prohibido persistir/serializar estados o etiquetas en español (regla de jerarquía del proyecto; doctrina M3 §3.2 y §11.12).
2. `statusLabel` se calcula en el `from(...)` de cada response; nunca se acepta como entrada.
3. Fechas nuevas (`sentAt`) en `OffsetDateTime` UTC, serializadas ISO-8601 con sufijo `Z`.
4. Para que `elapsedMinutes` sea determinista en pruebas, `KdsService` debe obtener el instante actual vía `java.time.Clock` inyectable (sin dependencia nueva) o un método protegido sobrescribible; **nunca** una llamada estática directa no verificable en pruebas (§9.1, KDS-09).
5. Errores con cuerpo uniforme `{"error": "mensaje en español"}` (patrón `ApiException` + `GlobalExceptionHandler`); sin cuerpos de error propios del M4 fuera de ese formato.

---

## 4. Contrato REST

### 4.1 Reglas transversales

1. Hereda todas las reglas de M3 §4.1: prefijo `/api`, `Bearer <JWT>`, autoridades `ROLE_<rol>` (nunca `hasRole` sin prefijo), JSON camelCase, errores `{"error": "..."}`, `201` en altas, `200` en consultas/actualizaciones, idempotencia por `clientUuid` y sin paginación.
2. Recursos nuevos: `/api/preparation-areas` y `/api/kds`. El resto de endpoints de M4 son **cambios sobre endpoints existentes** de M3 (§4.4), sin rutas nuevas de comanda.
3. `PATCH` ya está habilitado en CORS desde M3 §11.15; **sin cambios estructurales** en `SecurityConfig` (solo anotaciones `@PreAuthorize` nuevas/actualizadas, §8.3).

### 4.2 Áreas de preparación — `/api/preparation-areas`

Controlador `PreparationAreaController`, servicio `PreparationAreaService`. No existe `GET /api/preparation-areas/{id}`: la lista completa es pequeña y sirve de caché del cliente (el `id` se toma de la lista).

#### 4.2.1 `GET /api/preparation-areas`
* **Roles:** `admin`, `waiter`, `kitchen`, `cashier`.
* **Query params:** ninguno. Devuelve **todas** las áreas (activas e inactivas; el cliente filtra por `isActive`).
* **Response 200:** `PreparationAreaResponse[]` ordenado por `name` ascendente.

| Campo | Tipo | Descripción |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `name` | `string` | Nombre único del área |
| `description` | `string \| null` | — |
| `isActive` | `boolean` | Habilitación operativa |
| `categoriesCount` | `number` | Categorías cuyo `destinationArea == name` (incluye inactivas; patrón análogo a `tablesCount` de sectores) |
| `createdAt` / `updatedAt` | `string` | ISO-8601 UTC |

#### 4.2.2 `POST /api/preparation-areas`
* **Roles:** `admin`.
* **Request `PreparationAreaRequest`:**

| Campo | Tipo | Validación | Mensaje de error |
| :--- | :--- | :--- | :--- |
| `name` | `string` | `@NotBlank`, `@Size(max = 100)` | `"El nombre del área es obligatorio"` / `"El nombre no puede exceder 100 caracteres"` |
| `description` | `string` | opcional, `@Size(max = 255)` | `"La descripción no puede exceder 255 caracteres"` |
| `isActive` | `boolean` | opcional, default `true` | — |

* **Response 201:** `PreparationAreaResponse`.
* **Errores:** `400` validación; `409` `{"error": "Ya existe un área de preparación con ese nombre"}` — la unicidad se comprueba contra **todas** las filas, incluidas las inactivas.

#### 4.2.3 `PUT /api/preparation-areas/{id}`
* **Roles:** `admin`. **Request:** `PreparationAreaRequest`.
* **Response 200:** `PreparationAreaResponse`.
* **Reglas:**
  1. `404` `{"error": "Área de preparación no encontrada"}` si el `id` no existe.
  2. **Renombrado bloqueado si hay referencias:** si `categories.destination_area` o `products.destination_area` referencian el `name` actual **y** el request cambia ese nombre ⇒ `409` `{"error": "No se puede renombrar el área: tiene categorías o productos asociados"}`. Renombrar un área **sin** referencias está permitido (los snapshots históricos de ítems no se tocan; doctrina §4.5.4 de M3).
  3. `description` e `isActive` son **siempre editables**, incluso con referencias (bajar `isActive` no oculta ítems en vuelo; ver §11.3).
  4. Cambiar `name` a uno ya usado por otra área ⇒ `409` duplicado (mismo literal del POST).

#### 4.2.4 `DELETE /api/preparation-areas/{id}`
* **Roles:** `admin`.
* **Semántica:** borrado **físico** (§11.13). No hay histórico que la referencie: las cadenas `destinationArea` de categorías/productos/ítems son snapshots independientes.
* **Response 204:** sin cuerpo.
* **Errores:** `404` `{"error": "Área de preparación no encontrada"}`; `409` `{"error": "No se puede eliminar el área: tiene categorías o productos asociados"}` si `category.destination_area == name` o `product.destination_area == name`.
* Tras un borrado, el área puede recrearse con el mismo `name` (los snapshots previos siguen siendo válidos como cadenas).

### 4.3 KDS — `/api/kds`

Controlador `KdsController`, servicio `KdsService` (solo lectura; **nunca** escribe estados: las transiciones pasan por `OrderService.updateItem`).

#### 4.3.1 `GET /api/kds/queue?area=`
* **Roles:** `admin`, `waiter`, `kitchen`, `cashier`.
* **Query params:**

| Param | Tipo | Semántica |
| :--- | :--- | :--- |
| `area` | `string` | **Opcional.** Ausente ⇒ todas las áreas. Presente ⇒ nombre **exacto** de un `PreparationArea`; si no existe ⇒ `404` `{"error": "Área de preparación no encontrada"}` (la existencia se comprueba sin considerar `isActive`, §11.3) |

* **Response 200:** `KdsQueueOrderResponse[]`. Contenido y orden:

1. Comandas en estado `SENT` que tengan **al menos un ítem** con `status ∈ {PENDING, PREPARING, READY}` y, si se filtró por área, `destinationArea == area`.
2. Ordenadas por `sentAt` ASC (FIFO de transmisión); desempate por `orderId` ASC (determinismo).
3. Dentro de cada comanda, solo los ítems con `status ∈ {PENDING, PREPARING, READY}` (y del área, si se filtró), ordenados por `itemCreatedAt` ASC (desempate `itemId` ASC).
4. Una comanda **sale** de la cola cuando no le quedan ítems `PENDING/PREPARING/READY` del área (los `DELIVERED`/`CANCELLED` nunca aparecen; las comandas `OPEN/PREBILL/PAID/CANCELLED` tampoco).

| Campo | Tipo | Descripción |
| :--- | :--- | :--- |
| `orderId` | `number` | PK de la comanda |
| `tableNumber` | `string` | Identificador visible de la mesa (`numberIdentifier`, ej. `M-03`; §11.12) |
| `sectorName` | `string` | Sector de la mesa |
| `dinersCount` | `number` | — |
| `waiterName` | `string` | Nombre completo del mesonero custodio |
| `sentAt` | `string` | ISO-8601 UTC (siempre presente en la cola) |
| `items` | `KdsQueueItemResponse[]` | Ver tabla siguiente |

| Campo | Tipo | Descripción |
| :--- | :--- | :--- |
| `itemId` | `number` | PK del ítem |
| `productName` | `string` | Nombre actual del producto (mismo criterio que `OrderItemResponse`) |
| `quantity` | `number` | — |
| `status` | `string` | Código inglés (`PENDING`/`PREPARING`/`READY`) |
| `statusLabel` | `string` | Etiqueta español (patrón M3) |
| `notes` | `string \| null` | — |
| `modifierNames` | `string[]` | Nombres de los modificadores del ítem, por `id` ASC |
| `itemCreatedAt` | `string` | ISO-8601 UTC |
| `elapsedMinutes` | `number` | Minutos enteros (truncados) desde `itemCreatedAt` hasta el instante de la respuesta, UTC |

```json
[
  {
    "orderId": 12,
    "tableNumber": "M-03",
    "sectorName": "Salón Principal",
    "dinersCount": 2,
    "waiterName": "María González",
    "sentAt": "2026-11-27T14:03:00Z",
    "items": [
      {
        "itemId": 305,
        "productName": "Pasta Carbonara",
        "quantity": 2,
        "status": "PENDING",
        "statusLabel": "Pendiente",
        "notes": "Sin cebolla",
        "modifierNames": ["Extra queso cheddar"],
        "itemCreatedAt": "2026-11-27T14:02:30Z",
        "elapsedMinutes": 25
      },
      {
        "itemId": 306,
        "productName": "Jugo de Mora",
        "quantity": 1,
        "status": "PREPARING",
        "statusLabel": "En Preparación",
        "notes": null,
        "modifierNames": [],
        "itemCreatedAt": "2026-11-27T14:02:31Z",
        "elapsedMinutes": 25
      }
    ]
  }
]
```

* **Errores:** `404` área inexistente. No hay `400` (el parámetro es cadena libre, no enum).

#### 4.3.2 `GET /api/kds/notifications`
* **Roles:** `admin`, `waiter`, `kitchen`, `cashier`.
* **Propósito:** fuente backend de la «notificación visual en sala» (RF-20 paso 4): comandas con comida lista esperando ser recogida. La PWA de la Fase 4.2 la consulta por polling (§11.17).
* **Response 200:** `KdsNotificationResponse[]` con las comandas `OPEN` o `SENT` que tengan **al menos un ítem en `READY`** (un ítem `DELIVERED` ya no notifica). Ordenadas por `sentAt` ASC, desempate `orderId` ASC.

| Campo | Tipo | Descripción |
| :--- | :--- | :--- |
| `orderId` | `number` | PK de la comanda |
| `tableNumber` | `string` | `numberIdentifier` de la mesa (§11.12) |
| `sectorName` | `string` | — |
| `readyItemsCount` | `number` | Ítems en `READY` de la comanda |
| `readyItemNames` | `string[]` | Nombres de esos ítems, por `id` ASC |

> Las entradas siempre tienen `sentAt` distinto de null: solo se llega a `READY` tras una transmisión (incluida la comanda `OPEN` resultante de una reversión `PREBILL→OPEN`, que conserva su `sentAt` previo).

```json
[
  {
    "orderId": 12,
    "tableNumber": "M-03",
    "sectorName": "Salón Principal",
    "readyItemsCount": 2,
    "readyItemNames": ["Pasta Carbonara", "Tequeños"]
  }
]
```

### 4.4 Cambios sobre endpoints existentes de M3

#### 4.4.1 `PATCH /api/orders/{id}/status` — la transmisión (RF-19)

* **Roles:** `admin`, `waiter` (custodio) — **matriz M3 sin cambios**. La transmisión a despacho **es** la transición `OPEN→SENT`; no se crea ningún endpoint de «envío a cocina».
* **Request:** `OrderStatusUpdateRequest` sin cambios.
* **Response 200:** `OrderResponse` (ahora con `sentAt` sellado).
* **Reglas aplicadas, en este orden:**
  1. Validaciones M3 intactas: custodia RN-04, transición válida, ≥ 1 ítem no anulado.
  2. **M4 — validación de stock de la transmisión (solo ítems `PENDING`, §11.6), validar TODO antes de escribir nada:**
     * Compuesto: por línea de receta, `needed = recipe.quantity × item.quantity`; exige `supply.stockCurrent − reservedActiveExcludingOwnItem(supplyId) ≥ needed`. La exclusión de las filas del propio ítem da **idempotencia** al cálculo (fórmula y justificación en §6.3 y §11.19).
     * Simple: exige `product.stockCurrent ≥ item.quantity` (más estricta que `isProductAvailable`, que exige `> 0`; §11.19).
     * Primer fallo ⇒ `409` `{"error": "Stock insuficiente para el producto <nombre>"}` (los ítems se evalúan por `id` ascendente ⇒ mensaje determinista) y **no se escribe nada**: estado sigue `OPEN`, `sentAt` sigue `null`, sin filas de reserva.
     * Ítems `READY`/`DELIVERED` presentes (caso reenvío tras reversión) **no se validan ni se reservan**: ya dedujeron existencias en su transmisión anterior (§11.6).
  3. **M4 — inserción de reservas** (solo compuestos, solo ítems `PENDING`): una fila por línea de receta con `quantity = recipe.quantity × item.quantity`.
  4. **M4 — sello `sentAt = ahora UTC`** y persistencia del estado `SENT` en la misma transacción.
* **Anulación de comanda** (`OPEN→CANCELLED`, `SENT→CANCELLED`, reglas M3): además **libera todas las reservas del pedido** (todas las filas de todos los ítems). **No** genera filas de merma: la merma de RF-17 es una ruta de ítem (§7.2).
* **Errores nuevos:** solo el `409` de stock. El resto del catálogo M3 §4.4.5 se conserva.

#### 4.4.2 `POST /api/orders/{id}/items` — adición tardía sobre comanda `SENT`

* **Roles:** `admin`, `waiter` (custodia). Request y validaciones M3 sin cambios (editable `OPEN`/`SENT`, producto existe/activo, RN-05 online).
* **Cambio M4:** `ProductService.isProductAvailable` ahora descuenta reservas activas (§6.3), así que la adición tardía queda cubierta automáticamente. Tras crear el ítem:
  * Comanda `OPEN` ⇒ sin reservas (aún no hay transmisión; comportamiento M3).
  * Comanda `SENT` ⇒ se crean las reservas del ítem nuevo con el mismo mecanismo de §4.4.1 (compuestos; los simples no reservan).
* **Errores:** los de M3, incluido `409` `"Stock insuficiente para el producto <nombre>"` ahora con reservas en la cuenta.

#### 4.4.3 `PATCH /api/orders/{id}/items/{itemId}` — transiciones de despacho (RF-20 / RF-28)

`@PreAuthorize` pasa de `hasAnyAuthority('ROLE_admin','ROLE_waiter')` a **`hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen')`**. Request `OrderItemUpdateRequest` sin cambios de forma.

**Matriz por rol (regla de oro del endpoint):**

| Rol | Cuerpo | Resultado |
| :--- | :--- | :--- |
| `kitchen` | Exclusivamente `{"status": "PREPARING"}` con ítem `PENDING` y comanda `SENT` | **200**: deducción (§6.2) + liberación de reservas + estado `PREPARING` |
| `kitchen` | Exclusivamente `{"status": "READY"}` con ítem `PREPARING` y comanda `SENT` | **200**: solo cambia el estado |
| `kitchen` | `status` `PREPARING`/`READY` **más cualquier otro campo** (`quantity`, `notes`, `modifiers`, `reason`, `authorizedByUserId`) | **403** `{"error": "El rol de cocina solo puede actualizar el estado de preparación"}` |
| `kitchen` | `{"status": "DELIVERED"}` o `{"status": "CANCELLED"}` | **403** mismo literal |
| `kitchen` | Cualquier request sin `status` de despacho (solo `notes`, `quantity`, …) | **403** mismo literal |
| `kitchen` | Ítem correcto pero comanda no `SENT` | **409** `{"error": "La transición de despacho requiere una comanda en estado SENT"}` (§11.15) |
| `kitchen` | `PREPARING` sobre ítem que no está `PENDING`, o `READY` sobre ítem que no está `PREPARING` | **409** `"Transición de estado no permitida: <ORIGEN> → <DESTINO>"` (literal M3) |
| `admin` | Exclusivamente `{"status": "PREPARING"}` / `{"status": "READY"}` (comanda `SENT`) | **200** (admin exento de custodia, M3 §4.5.2); mismos efectos que kitchen |
| `admin` | `status` `PREPARING`/`READY` **mezclado con otros campos** | **400** `{"error": "La transición de despacho solo admite el campo status"}` |
| `waiter` | `{"status": "PREPARING"}` / `{"status": "READY"}` | **409** `{"error": "Transición reservada al área de cocina"}` — **literal M4 actualizado** (antes `"Transición reservada al Módulo 4"`; §11.18) |
| `cashier` | Cualquiera | **403** en la capa de seguridad (`@PreAuthorize`); nunca llega al servicio (§11.14) |
| cualquier rol | Cuerpo vacío `{}` | **400** `"Debe indicar al menos un campo a modificar"` (M3) |

**Reglas complementarias:**

1. El path de `kitchen` **no** pasa por `assertCustody` (RN-04): la cocina no es custodia, opera ítems transmitidos (por eso se exige comanda `SENT`, §11.15). El path de `waiter` sigue pasando por `assertCustody` como en M3.
2. El resto del comportamiento M3 de `updateItem` (cantidad, notas, modificadores, `DELIVERED`, `CANCELLED`, RF-17) no cambia; las transiciones de despacho son una rama nueva dentro del mismo método de `OrderService`.
3. `PREPARING→READY` no toca stock ni reservas: la deducción ocurre una sola vez, al iniciar la preparación.

#### 4.4.4 `DELETE /api/orders/{id}/items/{itemId}` — anulación total con merma materializada

Request, query params y validaciones M3 sin cambios. Efectos M4 añadidos:

1. **Si el ítem tenía reservas** (ítem `PENDING` de una comanda transmitida): se liberan (borrado de sus filas) — RF-17 «si el ítem aún estaba Pendiente, se liberará el stock reservado».
2. **Si el estado previo ≠ `PENDING`** (caso restringido M3 con `reason` + `authorizedByUserId` admin activo, `isWaste = true`, `wasteQuantity = quantity`): por **cada línea de receta** del producto compuesto se crea una fila de auditoría:
   * `InventoryAdjustment { supply = recipe.supply, user = authorizedByUser, adjustmentType = "negative", quantity = recipe.quantity × item.quantity, reason = "Merma" }`.
   * Fila de **auditoría pura**: NO descuenta stock adicional (los insumos ya fueron deducidos al pasar el ítem a `PREPARING`; descontar de nuevo sería doble contabilización, §11.8).
   * Escritura directa con `InventoryAdjustmentRepository.save`; **prohibido** pasar por `InventoryAdjustmentService.createInventoryAdjustment` (además descontaría stock, §11.8).
   * Solo productos compuestos (`inventory_adjustments` exige `supply_id`); el desperdicio de productos simples queda evidenciado en `isWaste`/`wasteQuantity`.
   * `user = authorizedByUser` está **siempre presente** en las rutas de merma (la autorización admin activa es requisito previo de M3).

#### 4.4.5 Disminución de `quantity` con merma (vía `PATCH` ítems)

Comportamiento M3 preservado (`reason` + `authorizedByUserId`, `wasteQuantity += diferencia`). Efectos M4:

| Estado del ítem | Efecto M4 |
| :--- | :--- |
| `PENDING` (con reservas) | Sin merma (libre, M3); las filas se **recalculan** al nuevo `quantity × recipe.quantity` sin validación (la demanda nunca sube) |
| `PENDING` (sin reservas, comanda `OPEN`) | Sin cambios M3 |
| `PREPARING` / `READY` / `DELIVERED` | `cantidadMerma = cantidad anterior − nueva`; por línea de receta del compuesto, fila `InventoryAdjustment { supply, user = authorizedByUser, adjustmentType = "negative", quantity = recipe.quantity × cantidadMerma, reason = "Merma" }` con las mismas reglas de §4.4.4 (auditoría pura, repository directo, solo compuestos) |

El **aumento** de cantidad de un ítem `PENDING` con reservas se valida con exclusión de las filas propias (§6.3) y recalcula las filas al nuevo valor.

#### 4.4.6 Categorías y productos (M2) — delta de DTOs y default de área

* `CategoryRequest` / `CategoryResponse` añaden `destinationArea` (`string`, opcional, `@Size(max = 30)`, mensaje `"El área de destino no puede exceder 30 caracteres"`). `CategoryService` lo persiste como **passthrough** (nullable), sin validación contra `preparation_areas` (§11.3). Desactivar una categoría no altera los `destinationArea` ya resueltos en productos.
* `ProductService.createProduct` / `updateProduct` resuelven el área así: `request.destinationArea != null` ? `request.destinationArea` : (`category.destinationArea != null` ? `category.destinationArea` : `"Cocina"`). El default M2 queda preservado (retrocompatible con pruebas M2/M3); los ítems existentes nunca se recalculan (snapshot).

#### 4.4.7 Exposición de `sentAt`

`GET /api/orders`, `GET /api/orders/{id}`, `GET /api/orders/active`, `PATCH /status`, `transfer`, `merge` y `serverOrders` del sync devuelven `OrderResponse` con `sentAt` (§4.5.1). Ningún request lo acepta (solo lectura, sellado por el servidor).

### 4.5 DTOs de respuesta

#### 4.5.1 `OrderResponse` (delta M3)

Se añade un campo; el resto idéntico a M3 §4.8.1:

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `sentAt` | `string \| null` | ISO-8601 UTC; `null` si la comanda no ha sido transmitida |

#### 4.5.2 `KdsQueueOrderResponse` / `KdsQueueItemResponse` / `KdsNotificationResponse`

Definidos campo a campo en §4.3.1 y §4.3.2 (no se reutilizan `OrderResponse`/`OrderItemResponse`: la cola del KDS es una vista reducida y calculada).

#### 4.5.3 `PreparationAreaRequest` / `PreparationAreaResponse`

Definidos en §4.2.2 y §4.2.1.

#### 4.5.4 Catálogo de errores de M4 (literales nuevos o actualizados)

| HTTP | Mensaje (español) | Origen |
| :--- | :--- | :--- |
| 400 | `La transición de despacho solo admite el campo status` | admin mezclando `status` de despacho con otros campos |
| 400 | `El área de destino no puede exceder 30 caracteres` | `CategoryRequest.destinationArea` |
| 403 | `El rol de cocina solo puede actualizar el estado de preparación` | kitchen con campos ajenos al estado / `DELIVERED` / `CANCELLED` |
| 404 | `Área de preparación no encontrada` | queue con área inexistente; CRUD de áreas por id |
| 409 | `Ya existe un área de preparación con ese nombre` | POST/PUT nombre duplicado (incluye inactivos) |
| 409 | `No se puede renombrar el área: tiene categorías o productos asociados` | PUT renombrado con referencias |
| 409 | `No se puede eliminar el área: tiene categorías o productos asociados` | DELETE con referencias |
| 409 | `Stock insuficiente para el producto <nombre>` | transmisión `OPEN→SENT` (literal M3 reutilizado) |
| 409 | `Transición reservada al área de cocina` | waiter con `PREPARING`/`READY` (**actualiza** el literal M3 `"Transición reservada al Módulo 4"`, §11.18) |
| 409 | `La transición de despacho requiere una comanda en estado SENT` | dispatch sobre comanda no transmitida (§11.15) |

Los mensajes de conflicto del sync pasan a ser: `INVALID_TRANSITION` ⇒ `Transición exclusiva del área de cocina` (antes `"Transición reservada al Módulo 4"`, §11.18).

---

## 5. Matriz de permisos por rol

**Nota de autoridad Spring:** idéntica a M3 §5 (`ROLE_admin`, `ROLE_waiter`, `ROLE_kitchen`, `ROLE_cashier` con `hasAuthority`; nunca `hasRole`). Las filas **(M4)** son nuevas o cambiadas; el resto hereda M3.

| Endpoint | admin | waiter | kitchen | cashier |
| :--- | :---: | :---: | :---: | :---: |
| `GET /api/sectors`, `GET /api/sectors/{id}` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/sectors` | ✅ | ❌ | ❌ | ❌ |
| `GET /api/tables`, `GET /api/tables/{id}` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/tables` | ✅ | ❌ | ❌ | ❌ |
| `PATCH /api/tables/{id}/status` | ✅ | ✅ | ❌ | ✅ |
| CRUD `/api/categories`, `/api/products` (M2) | ✅ | ❌ | ❌ | ❌ |
| **(M4)** `GET /api/preparation-areas` | ✅ | ✅ | ✅ | ✅ |
| **(M4)** `POST/PUT/DELETE /api/preparation-areas` | ✅ | ❌ | ❌ | ❌ |
| **(M4)** `GET /api/kds/queue`, `GET /api/kds/notifications` | ✅ | ✅ | ✅ | ✅ |
| `POST /api/orders` | ✅ | ✅ (solo a su nombre) | ❌ | ❌ |
| `GET /api/orders`, `GET /api/orders/{id}`, `GET /api/orders/active` | ✅ | ✅ | ✅ | ✅ |
| `PATCH /api/orders/{id}/status` | ✅ | ✅ (`OPEN→SENT`, `CANCELLED` con custodia) | ❌ | ✅ (`→PREBILL`, `PREBILL→OPEN`, `PREBILL→PAID`) |
| `POST /api/orders/{id}/items` | ✅ | ✅ (custodia) | ❌ | ❌ |
| **(M4)** `PATCH /api/orders/{id}/items/{itemId}` | ✅ | ✅ (custodia; `PREPARING`/`READY` ⇒ 409) | ✅ (**solo** `status` `PREPARING`/`READY` por lógica de servicio) | ❌ (403 en `@PreAuthorize`) |
| `DELETE /api/orders/{id}/items/{itemId}` | ✅ | ✅ (custodia) | ❌ | ❌ |
| `POST /api/orders/{id}/transfer`, `POST /api/orders/{id}/merge` | ✅ | ✅ (custodia) | ❌ | ❌ |
| `POST /api/orders/sync` | ✅ | ✅ | ❌ | ❌ |

**Reglas complementarias:**

1. La restricción de `kitchen` en `PATCH .../items/{itemId}` es **de servicio**, no de anotación: la anotación admite los tres roles y es `OrderService.updateItem` el que impone «solo `status` de despacho» (403) — por eso sí es verificable con Mockito (§9.1).
2. `cashier` con `PREPARING`/`READY` nunca genera el 409 del servicio: se le deniega antes en la capa de seguridad con 403 (§11.14). El 409 aplica a `waiter` (y a cualquier rol no-cocina que alcance el servicio).
3. `kitchen` mantiene acceso de **lectura** a comandas e ítems (herencia M3) y no gana ninguna otra mutación: no puede crear comandas, añadir ítems, anular, entregar ni trasladar.
4. Toda denegación por rol devuelve `403` con cuerpo `{"error": "..."}` (`RestAccessDeniedHandler`); toda denegación de negocio usa `ApiException` con su estado.

---

## 6. Reservas, deducción de inventario y modo offline

### 6.1 Objetivo

Materializar el ciclo de RF-19 + RF-28 con una única representación del stock:

1. **Transmisión (`OPEN→SENT`):** los insumos del ítem se **reservan** (filas en `supply_reservations`) — RF-19 «reservando temporalmente los insumos», flujo §4.2 paso 5.
2. **Preparación (`PENDING→PREPARING`):** los insumos se **deducen definitivamente** (`stock_current -=`) y la reserva se libera — RF-28 / CH-M02-09, flujo §4.3 paso 2.
3. **Anulación / disminución post-preparación:** la pérdida se **materializa como merma** (filas `inventory_adjustments` motivo `Merma`) — RF-17 / RF-29.

### 6.2 Ciclo de vida de una reserva

| Evento | Efecto en `supply_reservations` | Efecto en stock | Trazabilidad |
| :--- | :--- | :--- | :--- |
| `OPEN→SENT` (online) | Crear una fila por línea de receta de cada ítem `PENDING` compuesto (`quantity = recipe.quantity × item.quantity`) | Ninguno (aún) | `sentAt` sellado |
| `addItem` sobre comanda `SENT` | Crear las filas del ítem nuevo (mismo mecanismo) | Ninguno | — |
| Ítem → `PREPARING` | **Liberar** (borrar) las filas del ítem | **Deducir**: compuesto ⇒ por línea `supply.stockCurrent -= recipe.quantity × item.quantity`; simple ⇒ `product.stockCurrent -= item.quantity`. Deducción **incondicional**: el guard de transición desde `PENDING` la hace idempotente y RN-05 admite saldos negativos transitorios si el stock cayó entre la transmisión y la preparación | Estado del ítem |
| Ítem → `CANCELLED` (desde `PENDING`) | **Liberar** las filas del ítem | Ninguno (nunca se dedujo) | RF-17 «se liberará el stock reservado» |
| Ítem → `CANCELLED` (desde `PREPARING`/`READY`/`DELIVERED`) | Sin filas que liberar (ya se liberaron al `PREPARING`) | Ninguno adicional; se materializa **merma** (§4.4.4) | Filas `inventory_adjustments` |
| Cambio de `quantity` de ítem con filas | **Recalcular** al nuevo `quantity × recipe.quantity`: si aumenta, validar disponibilidad con exclusión propia (§6.3); si disminuye, recalcular sin validación | Ninguno | — |
| Comanda → `CANCELLED` | **Liberar todas** las filas del pedido | Ninguno; sin filas de merma automáticas (§7.2) | `cancellation_reason` M3 |

**Invariantes documentadas (con las acotaciones de §11.5/§11.6):**

1. Todo ítem `PENDING` de una comanda transmitida **por la ruta online** tiene exactamente una fila de reserva por línea de receta (compuestos).
2. En `PAID` no quedan filas de reserva de la comanda: RN-01 obliga a que todo ítem haya pasado por `PREPARING` (deducción + liberación) o `CANCELLED` (liberación).
3. Las comandas creadas/transmitidas **offline** no generan reservas (§6.5): son la excepción RN-05 documentada.

### 6.3 Fórmula de disponibilidad (RF-09 / RN-05 online)

`ProductService.isProductAvailable` se extiende **sin cambiar su firma pública** `isProductAvailable(productId, quantity)` (retrocompatible: con cero reservas se comporta exactamente como en M2). Se añade una sobrecarga interna `isProductAvailable(productId, quantity, excludeOrderItemId)` usada por las rutas que re-validan un ítem que ya tiene filas propias (recurso de transmisión y aumento de cantidad).

| Tipo de producto | Disponible para `quantity` unidades cuando |
| :--- | :--- |
| Compuesto | Para **cada** línea de receta: `supply.stockCurrent − (reservedActive(supplyId) − propias del ítem excluido) ≥ recipe.quantity × quantity` |
| Simple | `product.stockCurrent > 0` (regla M2, sin cambios) |

* `reservedActive(supplyId)` = `Σ quantity` de las filas del insumo (todas las filas existentes están activas, §2.5).
* La **exclusión de las filas propias** (`excludeOrderItemId`) da idempotencia: re-validar nunca cuenta dos veces la demanda del propio ítem, cuyas filas van a ser reemplazadas, no sumadas (justificación en §11.19; alcance de la exclusión según §11.6).
* La validación de transmisión para **simples** usa `product.stockCurrent ≥ item.quantity` (más estricta que `> 0`: al transmitir se compromete la cantidad completa del ítem, §11.19).
* Compuesto sin líneas de receta ⇒ reserva y validación triviales (suma vacía, cero filas).

### 6.4 División automática por destino (RF-19)

No existe ningún endpoint de «división»: cada ítem lleva el snapshot `destination_area` desde su alta (M3 §4.5.4) y **el KDS consulta por área** (`GET /api/kds/queue?area=`). La «división automática de los productos según su destino» queda satisfecha por (a) snapshot por ítem, (b) filtro por área en la cola y (c) una pantalla por área en la Fase 4.2. Decisiones relacionadas: §11.11 (granularidad de ítem en RF-20) y §11.2 (referencia por nombre).

### 6.5 Modo offline (`OrderSyncApplier`) — sin reservas

1. El applier **NO** crea reservas y **NO** valida stock (RN-05: en offline se permiten saldos negativos transitorios; las alertas `stockAlerts` de M3 §6.4 ya cubren el aviso). Las comandas offline llegan ya `SENT` y se preparan contra stock real: la deducción ocurre al `PREPARING` como en la ruta online.
2. El applier **sigue rechazando** `PREPARING`/`READY` en los lotes de cliente (los mesoneros no pueden auto-avanzar ítems; el KDS es pantalla online de LAN): código `INVALID_TRANSITION`, mensaje **actualizado** a `"Transición exclusiva del área de cocina"` (antes `"Transición reservada al Módulo 4"`, §11.18). La prohibición M3 de **crear** ítems `DELIVERED` offline se mantiene (mismo código).
3. `sentAt` **sí se sella offline** con el reloj del servidor al aplicar (creación con `SENT` o actualización a `SENT`), para que la cola FIFO sea total y determinista (§11.4). Coherente con M3 §2.1.4: el servidor sella sus propias marcas.

---

## 7. Reglas de transición de estados

### 7.1 Mesa (`TableStatus`) — sin cambios

Idéntica a M3 §7.1. Ningún endpoint de M4 toca mesas.

### 7.2 Comanda (`OrderStatus`) — matriz M3 + efectos M4

La matriz de roles y destinos **no cambia** (M3 §7.2). Solo se añaden efectos colaterales:

| Transición | Roles (M3) | Efectos adicionales M4 |
| :--- | :--- | :--- |
| `OPEN→SENT` | `waiter` (custodio), `admin` | Validación de stock de ítems `PENDING` (409 antes de escribir nada) ⇒ crear reservas ⇒ sellar `sentAt` (§4.4.1) |
| `OPEN→CANCELLED`, `SENT→CANCELLED` | `waiter` (custodio), `admin`; `PREBILL→CANCELLED` solo admin | **Liberar todas** las reservas del pedido. **Sin** filas de merma automáticas: la merma de RF-17 es ruta de ítem con autorización explícita (§4.4.4) |
| `→PREBILL`, `PREBILL→OPEN`, `→PAID` | M3 | Sin cambios (RN-01 ya bloquea con ítems `PENDING`/`PREPARING`, M3) |

Reenvío tras reversión (`PREBILL→OPEN` y luego `OPEN→SENT`): `sentAt` se re-sella al nuevo instante (§11.16); los ítems `READY`/`DELIVERED` supervivientes no se vuelven a reservar (§11.6).

### 7.3 Ítem (`ItemStatus`) — alcance M4

| Origen | Destino | Quién | Requisitos | Efecto M4 |
| :--- | :--- | :--- | :--- | :--- |
| `PENDING` | `PREPARING` | `kitchen`, `admin` (solo campo `status`; comanda `SENT`) | §7.4 | **Deducción incondicional** (RF-28: compuesto por línea de receta, simple directo) + **liberar reservas** del ítem |
| `PREPARING` | `READY` | `kitchen`, `admin` (solo `status`; comanda `SENT`) | §7.4 | Sin efecto adicional (solo estado) |
| `PENDING` | `CANCELLED` | `waiter` (custodio), `admin` | M3: libre | **Liberar reservas** del ítem (RF-17) |
| `PREPARING`/`READY`/`DELIVERED` | `CANCELLED` | admin autoriza + waiter ejecuta | M3: `reason` + `authorizedByUserId` + merma | **Materializar merma**: filas `inventory_adjustments` (`negative`, `Merma`, auditoría pura, §4.4.4) |
| `READY` | `DELIVERED` | `waiter` (custodio), `admin` | M3 | Sin cambios (el ítem sale de `/api/kds/notifications`) |
| `CANCELLED` | — | — | Terminal | Sin cambios |
| — | `PREPARING`/`READY` por `waiter` | — | — | **409** `"Transición reservada al área de cocina"` (antes «al Módulo 4») |

**Disminución de cantidad** (tabla M3 §7.3) + efectos M4: merma materializada por delta (§4.4.5) en estados restringidos; recálculo de reservas en `PENDING` con filas. **Aumento**: libre (M3) + recálculo con validación por exclusión propia si el ítem tiene filas.

### 7.4 Matriz del rol `kitchen` (resumen operativo del endpoint §4.4.3)

| # | Situación | Resultado |
| :--- | :--- | :--- |
| 1 | `{"status":"PREPARING"}` · ítem `PENDING` · comanda `SENT` | 200 · deduce stock · libera reservas |
| 2 | `{"status":"READY"}` · ítem `PREPARING` · comanda `SENT` | 200 |
| 3 | Cualquier otro campo junto al `status` de despacho | 403 `"El rol de cocina solo puede actualizar el estado de preparación"` |
| 4 | `{"status":"DELIVERED"}` o `{"status":"CANCELLED"}` | 403 mismo literal |
| 5 | Campos ajenos al estado sin `status` de despacho | 403 mismo literal |
| 6 | Comanda no `SENT` | 409 `"La transición de despacho requiere una comanda en estado SENT"` |
| 7 | `PREPARING` sobre ítem no `PENDING` / `READY` sobre ítem no `PREPARING` | 409 `"Transición de estado no permitida: <ORIGEN> → <DESTINO>"` |
| 8 | Custodia RN-04 | **No aplica** a kitchen (no es custodio; opera ítems transmitidos) |

La deducción del caso 1 es **idempotente por construcción**: el guard de transición (`PENDING→PREPARING` una sola vez, luego el ítem ya no es `PENDING`) impide ejecutarla dos veces; por eso no se re-valida stock al preparar (RN-05 admite el saldo negativo transitorio si otro pedido consumió el insumo mientras tanto).

### 7.5 Validación centralizada

1. Las transiciones de despacho se resuelven **dentro** de `OrderService.updateItem` (única puerta del endpoint `PATCH .../items/{itemId}`); no hay un segundo servicio que escriba `ItemStatus`.
2. Deducción, liberación de reservas y filas de merma ocurren en la **misma transacción** que el cambio de estado (atomicidad: si algo falla, el ítem no cambia de estado y el stock no se toca).
3. Los servicios comparan con el enum (`ItemStatus.PREPARING`), nunca con literales de cadena (regla M3 §7.4).
4. `OrderSyncApplier` **nunca** ejecuta transiciones de despacho: las rechaza (§6.5).

---

## 8. Cambios en DevDataSeeder e infraestructura

### 8.1 `DevDataSeeder`

**Objetivo:** que el KDS funcione sin pasos manuales tras arrancar. Se siembran las dos áreas de RF-18, en el `CommandLineRunner` existente, **después** de roles/usuarios/sectores/mesas, con el patrón idempotente de clave natural:

```java
// patrón (idempotente, igual que sectores/mesas)
preparationAreaRepository.findByName("Cocina")
    .orElseGet(() -> save(name="Cocina", description="Cocina general", isActive=true));
preparationAreaRepository.findByName("Barra")
    .orElseGet(() -> save(name="Barra", description="Barra de bebidas", isActive=true));
```

| Regla | Detalle |
| :--- | :--- |
| Idempotencia | `findByName(...).orElseGet(save)` — reiniciar no duplica |
| Nombres | `"Cocina"` y `"Barra"` **exactos**: coinciden con los `destinationArea` ya usados por productos (default M2) e ítems, de modo que el filtro de la cola resuelve sin migración |
| Log final | `DevDataSeeder: 2 áreas de preparación de ejemplo listas` |
| Resto | **No** se siembran categorías ni productos (regla actual); **no** se siembran reservas ni comandas |

### 8.2 `.gitignore`

Añadir `backend-run.log` (artefacto de ejecución local que no debe versionarse).

### 8.3 Dependencias y `SecurityConfig`

* **Sin dependencias nuevas** (regla 100 % offline/LAN: nada de CDNs ni artefactos externos). `java.time.Clock` es del JDK.
* `SecurityConfig` **sin cambios estructurales**: CORS LAN ya configurado y `PATCH` ya permitido (M3 §11.15). Único cambio: la anotación de `OrderController.updateItem` incorpora `ROLE_kitchen` (§4.4.3); endpoints nuevos con `@PreAuthorize` propio (§5).

### 8.4 `data.sql`

Sin cambios: sigue ejecutándose tras el DDL (`spring.jpa.defer-datasource-initialization=true`) y solo siembra roles/usuario admin. Las áreas van en `DevDataSeeder` (Java) para reutilizar repositorios y respetar `Auditable` (doctrina M3 §8.3).

---

## 9. Plan de pruebas exigido a @qa

**Patrón obligatorio (idéntico al proyecto):** JUnit 5 + Mockito puro, `@ExtendWith(MockitoExtension.class)`, `@Mock` del repositorio/servicio, `@InjectMocks` del servicio/controlador. **Sin** MockMvc, sin `@WebMvcTest`, sin contexto Spring en las pruebas de unidad (la verificación de `@PreAuthorize` es responsabilidad de `@security`, doctrina M3 §9.2). Las 204 pruebas existentes deben seguir en verde, con los literales actualizados de §11.18 como únicos cambios de texto.

### 9.1 Pruebas de servicio

#### `PreparationAreaServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| PA-01 | Listar áreas | Orden por `name` ASC; `categoriesCount` correcto (incluye categorías inactivas) |
| PA-02 | Crear área válida | 201/save; `isActive = true` por defecto; `description` nullable |
| PA-03 | Crear con nombre duplicado | 409 `"Ya existe un área de preparación con ese nombre"` |
| PA-04 | Crear con nombre duplicado **inactivo** | 409 (la unicidad incluye inactivos) |
| PA-05 | Crear con nombre en blanco | 400 (Bean Validation) |
| PA-06 | `PUT` `description`/`isActive` de área referenciada | 200 (siempre editables) |
| PA-07 | `PUT` renombrar área referenciada por una **categoría** | 409 `"No se puede renombrar el área: tiene categorías o productos asociados"` |
| PA-08 | `PUT` renombrar área referenciada por un **producto** | 409 mismo literal |
| PA-09 | `PUT` renombrar área sin referencias | 200 |
| PA-10 | `PUT` inexistente | 404 `"Área de preparación no encontrada"` |
| PA-11 | `DELETE` referenciada | 409 `"No se puede eliminar el área: tiene categorías o productos asociados"` |
| PA-12 | `DELETE` sin referencias | Borrado físico (verify delete) |

#### `KdsServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| KDS-01 | Cola sin `area` | Todas las comandas `SENT` con ítems `PENDING/PREPARING/READY` (todas las áreas) |
| KDS-02 | Cola con `area="Cocina"` | Solo ítems con `destinationArea = "Cocina"`; ítems de `Barra` excluidos |
| KDS-03 | `area="Parrilla"` (no existe) | 404 `"Área de preparación no encontrada"` |
| KDS-04 | FIFO | Dos comandas `SENT` ⇒ orden por `sentAt` ASC (desempate `orderId` ASC) |
| KDS-05 | Orden interno | Ítems por `itemCreatedAt` ASC dentro de cada comanda |
| KDS-06 | Salida de cola | Comanda cuyos ítems del área están todos `DELIVERED`/`CANCELLED` ⇒ no aparece |
| KDS-07 | Exclusión de ítems | Ítems `DELIVERED`/`CANCELLED` nunca en `items[]` |
| KDS-08 | Exclusión de comandas | Comandas `OPEN`/`PREBILL`/`PAID`/`CANCELLED` nunca en la cola |
| KDS-09 | `elapsedMinutes` | Con `Clock` fijado 30 min después de `itemCreatedAt` ⇒ `30`; nunca negativo |
| KDS-10 | `modifierNames` | Nombres de los modificadores por `id` ASC |
| KDS-11 | Notificaciones | Comanda `SENT` con 2 ítems `READY` ⇒ entrada con `readyItemsCount = 2` y nombres correctos |
| KDS-12 | Notificación consumida | Ítem pasa a `DELIVERED` ⇒ la comanda sale de `/notifications` |
| KDS-13 | Reversión | Comanda `OPEN` (tras `PREBILL→OPEN`) con ítem `READY` ⇒ sí aparece en notificaciones |
| KDS-14 | Orden de notificaciones | `sentAt` ASC (desempate `orderId` ASC) |

#### `OrderServiceTest` — extensión M4 (continúa la numeración M3 O-01..O-49)

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| O-50 | kitchen `PREPARING` sobre ítem `PENDING` de comanda `SENT` (compuesto) | 200; `supply.stockCurrent` reducido por línea de receta (`recipe.quantity × item.quantity`) y persistido; filas de reserva del ítem borradas; estado `PREPARING` |
| O-51 | kitchen `PREPARING` sobre ítem simple | 200; `product.stockCurrent -= item.quantity` persistido; sin filas de reserva |
| O-52 | kitchen `READY` sobre ítem `PREPARING` | 200; sin cambio de stock ni de reservas |
| O-53 | kitchen con `status` + `quantity` (u otro campo) | 403 `"El rol de cocina solo puede actualizar el estado de preparación"` |
| O-54 | kitchen `{"status":"DELIVERED"}` | 403 mismo literal |
| O-55 | kitchen `{"status":"CANCELLED"}` | 403 mismo literal |
| O-56 | kitchen `PREPARING` sobre comanda `OPEN` | 409 `"La transición de despacho requiere una comanda en estado SENT"` |
| O-57 | kitchen `PREPARING` sobre ítem `READY` | 409 `"Transición de estado no permitida: READY → PREPARING"` |
| O-58 | kitchen `READY` sobre ítem `PENDING` | 409 transición inválida |
| O-59 | waiter `PREPARING`/`READY` | 409 `"Transición reservada al área de cocina"` (literal M4) |
| O-60 | admin `{"status":"PREPARING","quantity":3}` | 400 `"La transición de despacho solo admite el campo status"` |
| O-61 | admin `{"status":"PREPARING"}` (comanda ajena) | 200 (exento de custodia); deduce y libera igual que kitchen |
| O-62 | `OPEN→SENT` compuesto válido | Reservas creadas por línea de receta (`quantity = recipe.quantity × item.quantity`); `sentAt` sellado UTC; `OrderResponse.sentAt` ISO-8601 |
| O-63 | `OPEN→SENT` con ítem simple | Sin filas de reserva; validación `stockCurrent ≥ item.quantity` |
| O-64 | `OPEN→SENT` con stock insuficiente | 409 `"Stock insuficiente para el producto <nombre>"`; **nada escrito** (estado `OPEN`, `sentAt = null`, cero filas) |
| O-65 | `OPEN→SENT` con fallo en el 2.º ítem | 409 y cero filas en total (validar todo antes de insertar) |
| O-66 | `OPEN→SENT` excluyendo filas propias | Un ítem con filas previas no se cuenta dos veces en la validación (idempotencia de la fórmula) |
| O-67 | `OPEN→SENT` con ítem `READY`/`DELIVERED` (reenvío tras reversión) | Ese ítem no se valida ni se reserva; los `PENDING` sí |
| O-68 | Comanda `SENT→CANCELLED` | Todas las filas de reserva del pedido borradas; sin filas de merma |
| O-69 | `cancelItem` sobre ítem `PENDING` de comanda `SENT` | Filas del ítem liberadas; `isWaste = false`; sin filas de ajuste |
| O-70 | `cancelItem` sobre ítem `PREPARING` (RF-17 restringido) | Por línea de receta: fila `InventoryAdjustment { user = authorizedByUser, adjustmentType = "negative", quantity = recipe.quantity × item.quantity, reason = "Merma" }`; **sin** decremento adicional de stock; **verify** de que NO se llama a `InventoryAdjustmentService.createInventoryAdjustment` (solo `InventoryAdjustmentRepository.save`) |
| O-71 | Disminución con merma (`READY`, 3→2) | Filas con `quantity = recipe.quantity × 1`; `wasteQuantity = 1`; sin decremento adicional |
| O-72 | Aumento de ítem `PENDING` con reservas (2→3) | Valida con exclusión de filas propias; filas recalculadas a `recipe.quantity × 3` |
| O-73 | Disminución de ítem `PENDING` con reservas (3→2) | Filas recalculadas a `recipe.quantity × 2` sin validación |
| O-74 | `addItem` sobre comanda `SENT` (compuesto) | Validación con reservas activas en la cuenta; filas del ítem nuevo creadas |
| O-75 | `addItem` sobre comanda `SENT` sin stock (por reservas de otra orden) | 409 `"Stock insuficiente para el producto <nombre>"` |
| O-76 | `addItem` sobre comanda `OPEN` | Sin filas de reserva (comportamiento M3) |
| O-77 | `OrderResponse.sentAt` antes de transmitir | `null`; tras `OPEN→SENT`, ISO-8601 UTC |
| O-78 | Deducción con stock justo/insuficiente | Se permite (saldo negativo transitorio RN-05); sin 409 en `PREPARING` |
| O-79 | Reenvío tras `PREBILL→OPEN` | `sentAt` re-sellado al nuevo instante; FIFO usa la última transmisión |

#### `ProductServiceTest` — extensión

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| P-01 | Compuesto: `stockCurrent = 10`, reservas activas `= 6`, pide `5` | No disponible (10 − 6 < 5) |
| P-02 | Compuesto: `stockCurrent = 10`, reservas `= 6`, pide `4` | Disponible (10 − 6 ≥ 4) |
| P-03 | Retrocompatibilidad | Con cero reservas, comportamiento idéntico a M2 (pruebas existentes en verde) |
| P-04 | Simple | Sin cambios: `stockCurrent > 0` |
| P-05 | Sobrecarga con `excludeOrderItemId` | Las filas del ítem excluido no se descuentan de la disponibilidad |

#### `OrderSyncServiceTest` / applier — regresión M4

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| Y-50 (actualiza Y-18) | Crear ítem `PREPARING`/`READY` offline | `INVALID_TRANSITION` `"Transición exclusiva del área de cocina"`; comanda sin escribir |
| Y-51 | Actualizar ítem a `PREPARING`/`READY` offline | `INVALID_TRANSITION` mismo literal; servidor sin cambios |
| Y-52 | Comanda creada offline con `status = SENT` | Aplicada **sin** reservas y **sin** validación de stock (RN-05 offline); `sentAt` sellado con el reloj del servidor (no `null`) |
| Y-53 (regresión) | Comanda offline sin stock | Aplicada + `stockAlerts` (comportamiento M3 intacto) |

### 9.2 Pruebas de controlador (Mockito puro)

| Clase | Casos obligatorios |
| :--- | :--- |
| `PreparationAreaControllerTest` | `201` en POST; `200` en PUT; **`204` sin cuerpo** en DELETE; delegación de `id`/request; propagación de `ApiException` 404/409 con su estado |
| `KdsControllerTest` | Delegación del parámetro `area` (ausente ⇒ `null`); `200` con lista; propagación del 404 de área inexistente |
| `OrderControllerTest` (regresión) | `PATCH items` delega `orderId`/`itemId`/request/`userId`/rol como en M3; el rol llega al servicio para que la matriz de §4.4.3 sea verificable |

### 9.3 Verificación operativa (sin pruebas automatizadas)

**Directriz de fase:** el M4 **no introduce pruebas de integración**. Todo el plan es Mockito puro (§9.1 y §9.2), igual que los 204 tests existentes de M1–M3: sin contexto Spring, sin `@SpringBootTest`, sin MockMvc. Los casos I-01..I-05 de esta sección son **verificaciones de arranque/operativas** —no tests automatizados— que `@qa`/`@supervisor` ejecutan al re-levantar el backend tras dejar `mvn test` en verde; no forman parte de la suite automatizada y no generan código de prueba nuevo.

| # | Verificación (al re-levantar el backend) | Evidencia esperada |
| :--- | :--- | :--- |
| I-01 | Arranque con `ddl-auto=update` sobre una base existente | Crea `preparation_areas` y `supply_reservations` y añade `categories.destination_area` / `orders.sent_at` sin romper la base existente. El arranque en verde ya lo acredita; asegurar que el log de arranque capture la evidencia (líneas de DDL de Hibernate) |
| I-02 | `DevDataSeeder` idempotente | Dos arranques consecutivos ⇒ 2 áreas (`Cocina`, `Barra`) sin duplicados, sectores y mesas intactos; el log `DevDataSeeder: 2 áreas de preparación de ejemplo listas` aparece en ambos |
| I-03 | Restricción `UNIQUE (order_item_id, supply_id)` | Está declarada en la entidad (`uk_supply_reservations_item_supply`); su efectividad se acredita por el DDL de §2.7 y la revisión de `@auditor`. No hay duplicación posible vía servicio: las reservas se **recrean completas por ítem** (una fila por línea de receta, §6.2), nunca se insertan filas junto a las existentes sin liberar antes las previas |
| I-04 | `ON DELETE CASCADE` de `order_items` sobre las reservas | Garantizado por el mapeo JPA (§2.5); su verificación es de **revisión** (`@auditor`), no operativa: el flujo normal no borra comandas (lo cobrado es inmutable, RN-07) |
| I-05 | Flujo online completo: `OPEN→SENT→PREPARING→READY→DELIVERED→PREBILL→PAID`, con **cero filas de reserva** al final | **El arranque no lo repite**: queda cubierto por los unit tests de servicio de §9.1 mediante verificación cruzada de las llamadas a `SupplyReservationRepository` (O-62 crea las reservas, O-50 libera al `PREPARING`, O-52 `READY` sin efecto, O-68 liberación total por anulación, más las transiciones M3 O-31/O-33 con RN-01). La invariante «en `PAID` no quedan filas» (§6.2) se deduce de esas piezas; no requiere una prueba con contexto Spring |

### 9.4 Criterios de cierre de la fase

1. `mvn test` en verde con las **204 pruebas previas sin regresiones** (los literales de §11.18 son cambios de texto, no de comportamiento).
2. Cobertura de las filas de §1.2 con al menos una prueba por endpoint nuevo y por efecto M4.
3. Obligatorios (los riesgos del módulo): 409 de stock al transmitir **sin escritura parcial**, deducción + liberación al `PREPARING`, 403 de kitchen con campos ajenos, FIFO del KDS por `sentAt`, merma **sin doble descuento**, y el rechazo offline de `PREPARING`/`READY`.
4. Sin dependencias nuevas ni llamadas a CDN (`AGENTS.md`).
5. La fase **NO** agrega pruebas con contexto Spring ni MockMvc; todo es Mockito puro conforme a la directriz del proyecto.

---

## 10. Checklist de avance backend

### 10.1 Modelo y repositorios

- [ ] Crear `model/PreparationArea` (`preparation_areas`, `uk_preparation_areas_name`) extendiendo `Auditable`.
- [ ] Crear `model/SupplyReservation` (`supply_reservations`, `uk_supply_reservations_item_supply`, FKs RESTRICT/CASCADE) extendiendo `Auditable`.
- [ ] Añadir `categories.destination_area` (NULL, VARCHAR(30)) y `orders.sent_at` (NULL, TIMESTAMP WITH TIME ZONE) vía `ddl-auto=update`.
- [ ] Crear `PreparationAreaRepository` y `SupplyReservationRepository` (§2.8).
- [ ] Extender `CategoryRepository` (`countByDestinationArea`, `existsByDestinationArea`) y `ProductRepository` (`existsByDestinationArea`).
- [ ] Verificar en H2 el DDL de §2.7 y que bases existentes arrancan sin error.

### 10.2 Áreas de preparación (CH-M04-01)

- [ ] `PreparationAreaService` + `PreparationAreaController` (GET lista, POST, PUT/{id}, DELETE/{id} físico 204).
- [ ] 409 de nombre duplicado (incluye inactivos), 409 de renombrado/eliminado referenciado, 404.
- [ ] `PreparationAreaRequest`/`PreparationAreaResponse` con validaciones y `categoriesCount`.
- [ ] `CategoryRequest`/`CategoryResponse` con `destinationArea` passthrough.
- [ ] `ProductService.createProduct`/`updateProduct` con la cadena de default `request → category → "Cocina"`.

### 10.3 Transmisión y reservas (CH-M04-02)

- [ ] `OPEN→SENT` en `OrderService.applyStatusTransition`: validación total antes de escribir (409 sin escritura parcial), reservas de ítems `PENDING` compuestos, sello `sentAt`.
- [ ] Lógica de reservas centralizada (servicio o sección dedicada): `reservedActive(supplyId)`, `createReservationsForItem`, `releaseReservationsForItem/Pedido`, recálculo por cambio de `quantity`.
- [ ] `ProductService.isProductAvailable` extendido con reservas activas + sobrecarga con exclusión del propio ítem (firma pública intacta).
- [ ] `addItem` sobre comanda `SENT` crea las reservas del ítem nuevo.
- [ ] Comanda `CANCELLED` libera todas las reservas.
- [ ] `OrderResponse.sentAt` expuesto en todas las rutas de M3.

### 10.4 KDS (CH-M04-03)

- [ ] `KdsService.getQueue(area)` con filtro exacto por nombre (404 inexistente), FIFO `sentAt` ASC, ítems `PENDING/PREPARING/READY` por `createdAt` ASC, `elapsedMinutes` con `Clock` inyectable.
- [ ] `KdsService.getNotifications()` con comandas `OPEN|SENT` con ítems `READY`.
- [ ] `KdsController` + DTOs (`KdsQueueOrderResponse`, `KdsQueueItemResponse`, `KdsNotificationResponse`).

### 10.5 Transiciones de cocina (CH-M04-03 / RF-28)

- [ ] `OrderController.updateItem` con `hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen')`.
- [ ] Rama de despacho en `OrderService.updateItem`: kitchen solo `status` `PREPARING`/`READY` (403 en cualquier otra forma), comanda `SENT` obligatoria, admin sin mezcla de campos (400), waiter 409 con el literal nuevo.
- [ ] Deducción incondicional al `PENDING→PREPARING` (compuesto por receta, simple directo) + liberación de reservas, en la misma transacción.
- [ ] `OrderSyncApplier`: mantener el rechazo de `PREPARING`/`READY` con el literal `"Transición exclusiva del área de cocina"`; sellar `sentAt` al aplicar comandas `SENT`.

### 10.6 Merma (RF-17 / RF-29)

- [ ] `cancelItem` (estado ≠ `PENDING`): filas `InventoryAdjustment` por línea de receta (`negative`, `Merma`, `user = authorizedByUser`), vía `InventoryAdjustmentRepository.save` directo.
- [ ] `updateItem` disminución restringida: filas por delta (`cantidad anterior − nueva`).
- [ ] Verificar que ninguna ruta de merma descuenta stock adicional ni usa `InventoryAdjustmentService.createInventoryAdjustment`.

### 10.7 Infraestructura

- [ ] `DevDataSeeder`: sembrar `"Cocina"` y `"Barra"` activas, idempotente.
- [ ] `.gitignore`: añadir `backend-run.log`.
- [ ] Sin dependencias nuevas; `SecurityConfig` sin cambios estructurales.

### 10.8 Calidad

- [ ] `PreparationAreaServiceTest`, `KdsServiceTest`, extensión de `OrderServiceTest` (O-50..O-79) y `ProductServiceTest` (P-01..P-05).
- [ ] `PreparationAreaControllerTest`, `KdsControllerTest`; regresión de `OrderControllerTest`.
- [ ] Actualizar los literales de §11.18 en las pruebas que los asertan; las 204 pruebas en verde.
- [ ] Verificación operativa I-01..I-05 al re-levantar el backend (§9.3; sin pruebas con contexto Spring ni MockMvc).
- [ ] Revisión de `@auditor` (arquitectura), `@security` (autorización) y `@qa` (plan §9).

---

## 11. Decisiones y desviaciones

Cada punto resuelve una contradicción o vacío detectado entre los documentos aprobados, el contrato fijado para esta fase y el código existente.

### 11.1 Cola de impresión térmica fuera de la Fase 4.1

**Contradicción:** RF-18 define el mecanismo de recepción como «visualización digital en pantalla KDS **o envío a cola de impresión térmica** gestionada por el servidor local», y los títulos de fase la mencionan («Fase 4: Despacho a Cocina/Barra (KDS y Cola de Impresión)»). Pero **ningún CH-M04-01..03 cubre impresión**, y los límites del sistema (IEEE §1.2) excluyen impresoras fiscales con drivers propietarios, admitiendo solo «servicios de impresión estándar del servidor local o del navegador».

**Resolución:** la Fase 4.1 implementa exclusivamente el mecanismo KDS digital. La cola de impresión queda registrada como ítem de una fase posterior (sin crear RF nuevos, mismo tratamiento que M3 §11.11 dio a las reservas); la impresión eventual se resolverá en el cliente/servidor con servicios estándar, sin driver.

### 11.2 Las áreas se referencian por nombre (String), no por FK

**Tensión:** la lectura normalizada de RF-18 («parametrizar las áreas… asociar cada categoría») sugeriría `preparation_area_id` en `categories`/`products`. Pero `products.destination_area` y `order_items.destination_area` ya son `String` `"Cocina"`/`"Barra"` desde M2/M3 (decisión ratificada M3 §11.7), y el default de producto `"Cocina"` está sembrado en datos y pruebas.

**Resolución:** `preparation_areas` es el **catálogo admin** de los nombres ya usados; las referencias siguen siendo cadenas. Introducir FK exigiría migrar M2/M3 y rompería retrocompatibilidad sin beneficio operativo. La integridad se custodia en los endpoints nuevos (renombro/eliminación con 409, §4.2). Riesgo aceptado: una cadena `destinationArea` escrita fuera de los endpoints M4 puede quedar huérfana (ver §11.3).

### 11.3 No se valida `destinationArea` contra `preparation_areas` en los writes de producto/categoría

**Decisión (retrocompatibilidad M2/M3):** `CategoryService`/`ProductService` aceptan cualquier cadena ≤ 30. Validar contra el catálogo rompería pruebas existentes que crean productos sin sembrar áreas y bloquearía datos históricos. La integridad del área se garantiza **solo** en los endpoints nuevos de M4 (duplicados, renombro y eliminación con referencias). Consecuencias documentadas: (a) el filtro `?area=` exige existencia, pero la cola sin filtro muestra ítems de áreas no catalogadas (legacy); (b) desactivar un área (`isActive = false`) no oculta ítems en vuelo — la existencia, no la actividad, gobierna el 404 del §4.3.1.

### 11.4 `sent_at` se sella también en la ruta offline

**Vacío del contrato:** el sello de `sentAt` se definió para `OPEN→SENT` online, pero las comandas offline «llegan ya SENT» (§6.5). Sin sello, la ordenación FIFO de la cola (§4.3.1) sería indeterminada con nulos.

**Resolución:** el applier sella `sentAt` con el **reloj del servidor al aplicar** el lote (creación con `SENT` o actualización a `SENT`). Coherente con la regla M3 §2.1.4 («el servidor sella sus propias marcas»; el reloj del dispositivo nunca se persiste) y con RN-05 offline: **sin reservas y sin validación de stock** — solo el sello temporal, que es metadato de la cola, no una regla de negocio de inventario.

### 11.5 La invariante de reservas queda acotada a la transmisión online

**Contradicción interna del contrato:** la invariante «todo ítem `PENDING` de una comanda `SENT` tiene reservas» choca con la regla «el applier offline no crea reservas».

**Resolución:** la invariante aplica a comandas transmitidas **por la ruta online**; las comandas offline son la excepción documentada de RN-05 (saldos negativos transitorios, sin reservas; se deduce directamente al `PREPARING`). Se redacta así en §6.2 para que `@qa` no pruebe la invariante sobre el flujo offline.

### 11.6 En la transmisión se reservan solo los ítems `PENDING` (no «todo ítem no CANCELLED»)

**Contradicción interna del contrato:** §B.2 del contrato dice «para cada ítem no `CANCELLED`», pero la invariante del mismo contrato habla de «todo ítem `PENDING`» y de que «en `PAID` no quedan filas». En el reenvío tras una reversión `PREBILL→OPEN`, la comanda puede contener ítems `READY`/`DELIVERED` que **ya dedujeron existencias** en su transmisión anterior: reservarlos de nuevo bloquearía stock fantasma y dejaría filas que nadie libera (el ítem jamás volverá a pasar por `PREPARING` ni `CANCELLED`), rompiendo la invariante de `PAID`.

**Resolución:** la validación de stock y la creación de reservas de `OPEN→SENT` aplican **exclusivamente a ítems `PENDING`** (los realmente transmisibles). Los `READY`/`DELIVERED` supervivientes se ignoran. Es la única lectura que hace las dos afirmaciones del contrato compatibles.

### 11.7 Liberar una reserva = borrado físico de la fila

**Interpretación:** el contrato exige que «en `PAID` no queden filas»: si las filas liberadas se conservaran con un flag, seguirían existiendo físicamente. La reserva es un registro **operativo** (contabilidad de stock no confirmado), no de auditoría — la trazabilidad vive en el ítem (estados, `isWaste`, `wasteQuantity`), en las deducciones y en `inventory_adjustments`. Borrado físico mantiene `reservedActive` como una suma directa y evita bugs de flags obsoletos. `ON DELETE CASCADE` desde `order_items` limpia huérfanas si se borra la comanda.

### 11.8 La merma es fila de auditoría pura: sin doble descuento, solo compuestos, en el evento

**Ambigüedad de RF-17:** «si ya estaba En Preparación o Listo para Servir, el descuento de inventario se registrará automáticamente como merma operativa» podría leerse como un **nuevo** descuento. Pero RF-28 ya dedujo los insumos al pasar a `PREPARING`; descontar de nuevo sería doble contabilización.

**Resolución:** la fila `inventory_adjustments` (`adjustmentType = "negative"`, `reason = "Merma"`, `quantity = recipe.quantity × cantidadMerma`, `user = authorizedByUser`) **documenta la pérdida ya deducida**. Reglas derivadas: (a) solo productos compuestos — la tabla exige `supply_id`, y el desperdicio de simples queda evidenciado en `isWaste`/`wasteQuantity`; (b) escritura **directa** con `InventoryAdjustmentRepository.save`, nunca vía `InventoryAdjustmentService.createInventoryAdjustment` (que además descontaría stock); (c) se materializa **en el evento** (anulación/disminución), sin reproceso retroactivo de filas M3 con `is_waste = true` históricas, que permanecen como evidencia (deuda M3 §11.6 queda saldada hacia adelante, no con backfill).

### 11.9 El motivo `"Merma"` amplía el catálogo de `inventory_adjustments.reason`

El diccionario §4.5 ejemplifica motivos (`Vencimiento`, `Rotura`, `Consumo Interno`, `Conteo Físico`) y define la tabla precisamente para «mermas, pérdidas…» (RF-29). `"Merma"` pasa a ser un literal fijo de la tabla; el catálogo formal del diccionario lo registrará `@database` en su propia tarea (§12). No hay cambio de esquema: `reason` es `VARCHAR(100)` libre.

### 11.10 RF-28: solo el disparador «En Preparación»

**Desviación declarada:** RF-28 admite un segundo disparador — «(o al confirmarse la orden para productos de despacho directo sin cocina)». No se implementa: el flujo aprobado (§4.3 paso 2) deduce **al iniciar la preparación**, no existe ruta de «confirmación directa» en ningún CH, y unificar el disparador (simples y compuestos deducen al `PREPARING`) mantiene un solo modelo mental y una sola prueba de deducción. Los productos simples con `destinationArea` fluyen por el KDS igual que los compuestos. Diferido a una fase posterior si la operación real exige confirmación sin cocina.

### 11.11 RF-20 «cada ítem **u orden**»: granularidad de ítem

RF-20 permite actualizar el estado de «cada ítem u orden». El backend implementa la granularidad de **ítem** (el KDS trabaja por ítem; la deducción RF-28 es por ítem). Un avance masivo por comanda es responsabilidad de la PWA de la Fase 4.2 (iterar ítems y llamar al mismo endpoint). No se crea endpoint de transición «de orden» — también cubre la lectura de RF-19: la «división automática por destino» es el snapshot por ítem + el filtro por área (§6.4), no un endpoint de división.

### 11.12 `tableNumber` en los DTO del KDS

**Inconsistencia de nomenclatura con M3:** `OrderResponse`/`TableResponse` usan `tableNumberIdentifier`; el contrato de M4 fija `tableNumber` para los DTO del KDS. Ambos mapean `DiningTable.numberIdentifier` (ej. `M-03`). Se acepta el literal del contrato (pantalla KDS más compacta) y se documenta para que el frontend (F4.2) no mezcle claves: `tableNumber` solo existe en `KdsQueueOrderResponse` y `KdsNotificationResponse`.

### 11.13 `DELETE /api/preparation-areas/{id}` devuelve 204 sin cuerpo

**Desviación del patrón M3:** sectores y mesas devuelven `200` + `MessageResponse` en sus borrados. El contrato de M4 fija `204` para el borrado físico de áreas. Se acepta por decisión de arquitectura (recurso completamente eliminado; la respuesta no aporta información) y se prueba explícitamente (§9.2). `@qa` debe esperarlo — no es un bug de migración.

### 11.14 `cashier` y la transición de despacho

**Contradicción interna del contrato:** el punto C.3 dice «roles waiter/**cashier** con `PREPARING`/`READY` → 409», pero la matriz E (y la herencia M3) excluye `cashier` de `PATCH .../items/{itemId}`. **Resolución:** a `cashier` se le deniega en `@PreAuthorize` con **403** antes de llegar al servicio; el 409 `"Transición reservada al área de cocina"` aplica a `waiter` (y a cualquier rol no-cocina que alcance el servicio). Ambas lecturas convergen en la denegación; prevalece la matriz de §5.

### 11.15 La transición de despacho exige comanda `SENT`

**Vacío del contrato:** «la cocina no es custodia, opera ítems transmitidos» no estaba formalizado como guard. Se formaliza: kitchen **y** admin (en modo despacho) solo ejecutan `PREPARING`/`READY` sobre comandas `SENT`; en caso contrario, 409 `"La transición de despacho requiere una comanda en estado SENT"`. Justificación: (a) un ítem de una comanda `OPEN` no ha sido transmitido — no aparece en el KDS ni tiene reservas, y pre-cocinarlo rompería el modelo RF-19; (b) la deducción presupone transmisión previa; (c) RN-04 sigue eximiendo a kitchen de custodia — el guard es de estado de comanda, no de propiedad.

### 11.16 Re-sellado de `sentAt` en el segundo envío

Tras `PREBILL→OPEN`, la comanda puede transmitirse de nuevo; `sentAt` se actualiza al nuevo instante (la cola FIFO usa la **última** transmisión). No existe `SENT→OPEN` en la matriz M3, así que el doble sellado solo ocurre por reversión y nunca produce duplicados de reservas (los ítems `READY`/`DELIVERED` no se reservan, §11.6).

### 11.17 «Notificación instantánea» = endpoint consultable, sin infraestructura de push

RF-20 y el flujo §4.3 paso 4 hablan de notificación visual instantánea. La Fase 4.1 la sirve como **endpoint de consulta** (`GET /api/kds/notifications`, más la propia cola): la PWA de la Fase 4.2 hará polling en LAN (RNF-02 exige respuestas < 500 ms; una LAN local lo soporta con holgura). No se introduce WebSocket/SSE: sin dependencias nuevas y 100 % offline/LAN (`AGENTS.md`). La cadencia de polling es decisión de la fase frontend.

### 11.18 Literales actualizados y pruebas afectadas

| Literal M3 | Literal M4 | Dónde |
| :--- | :--- | :--- |
| `"Transición reservada al Módulo 4"` (online, waiter en `updateItem`) | `"Transición reservada al área de cocina"` | `OrderService.updateItem` (~líneas 365-369) |
| `"Transición reservada al Módulo 4"` (offline, applier ~línea 147) | `"Transición exclusiva del área de cocina"` (mismo código `INVALID_TRANSITION`) | `OrderSyncApplier` |

`@qa` debe actualizar las aserciones que contengan el literal M3 (caso O-59 de M3 → O-59 de M4; Y-18 → Y-50). La prohibición de **crear** ítems `DELIVERED` offline se mantiene y comparte el código `INVALID_TRANSITION`. Con estos cambios de texto, las 204 pruebas siguen en verde.

### 11.19 Validación de simples al transmitir: `stockCurrent ≥ quantity`

**Asimetría declarada:** `isProductAvailable` para simples exige `stockCurrent > 0` (regla M2, intacta para no alterar pruebas), pero la validación de transmisión (§4.4.1) exige `product.stockCurrent ≥ item.quantity`. Justificación: al transmitir se compromete la cantidad **completa** del ítem (la reserva lógica del simple); la adición mantiene la regla M2 heredada. Igualmente, la exclusión de filas propias en la fórmula de compuestos (§6.3) da idempotencia a toda re-validación de un ítem cuyas filas van a **reemplazarse**, no sumarse (recurso de transmisión, aumento de cantidad).

### 11.20 Anulación de comanda no genera merma automática

**Vacío:** el contrato solo pide liberar reservas al `CANCELLED` de comanda. Los ítems que ya estaban `PREPARING`/`READY` en ese momento pierden su comida (stock ya deducido) sin fila de `Merma`. Se deja así deliberadamente: RF-17 exige autorización y motivo **por ítem**; la anulación de comanda es una ruta M3 con su propio `reason`. Si la operación quiere auditar esas pérdidas, lo hará con el ajuste manual de RF-29 (`InventoryAdjustmentService`). Documentado para que `@backend` no lo implemente por iniciativa propia.

---

## 12. Documentos actualizados

| Documento | Cambio aplicado |
| :--- | :--- |
| `docs/specs/MODULO4_BACKEND_SPEC.md` | **Nuevo.** Este documento |
| `docs/specs/checklist.md` | Módulo 4: nota de estado «Fase 4.1 backend especificada / frontend pendiente» con enlace a este documento (estilo de la nota M3); anotación **Backend (Fase 4.1)** en CH-M04-01..03; nota de cobertura en CH-M02-09. Las casillas **no** se marcan hasta cerrar la fase completa |
| `docs/specs/FRONTEND_BACKEND_CONTRACT.md` | Nueva **§7 «Contrato del Módulo 4 — Despacho KDS»**: tabla de endpoints y reglas de cliente obligatorias (estilo de la §6 de M3) |
| `docs/specs/diccionario_datos.md` | **Sin tocar en esta fase** (regla del proyecto). Pendiente para `@database`: tablas `preparation_areas` y `supply_reservations`; columnas `categories.destination_area` y `orders.sent_at`; nota del catálogo de áreas por nombre (no FK); motivo `"Merma"` en `inventory_adjustments.reason`; literal `"Transición exclusiva del área de cocina"` en el catálogo de conflictos |
| `docs/specs/plan_desarrollo.md`, `docs/specs/especificacion_general.md` | Sin cambios obligatorios (la trazabilidad CH/RF ya remite aquí). Opcional: nota de alcance de la Fase 4.1 a criterio del `@supervisor`, como se hizo en M3 |

---

## 13. Resumen del contrato resultante

| Método | Ruta | Rol mínimo | Propósito |
| :--- | :--- | :--- | :--- |
| GET | `/api/preparation-areas` | autenticado | Listar áreas (`categoriesCount`) |
| POST | `/api/preparation-areas` | `admin` | Crear área (409 duplicado, incluye inactivos) |
| PUT | `/api/preparation-areas/{id}` | `admin` | Actualizar (409 renombrado con referencias) |
| DELETE | `/api/preparation-areas/{id}` | `admin` | Borrado físico (204; 409 con referencias) |
| GET | `/api/kds/queue?area=` | autenticado | Cola KDS FIFO por `sentAt` (404 área inexistente) |
| GET | `/api/kds/notifications` | autenticado | Comandas con ítems `READY` sin entregar |
| PATCH | `/api/orders/{id}/status` | `admin`/`waiter` | `OPEN→SENT`: valida stock, reserva insumos, sella `sentAt` |
| POST | `/api/orders/{id}/items` | `admin`/`waiter` | Adición (tardía sobre `SENT` crea reservas) |
| PATCH | `/api/orders/{id}/items/{itemId}` | `admin`/`waiter`/`kitchen` | Despacho (`PREPARING` deduce y libera; `READY`), RF-17 con merma materializada |
| DELETE | `/api/orders/{id}/items/{itemId}` | `admin`/`waiter` | Anulación con liberación de reservas y merma |
