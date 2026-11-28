# Especificación Técnica de Backend — Módulo 3: Mesas, Comandas y Sincronización Offline

**Estándar de Referencia:** IEEE 830 / ISO/IEC/IEEE 29148
**Versión:** 1.0
**Fecha:** Noviembre 2026
**Fase:** 3.1 — Solo backend (el frontend PWA se especifica en una fase posterior)
**Documentos base:** `docs/specs/especificacion_general.md` (RF-11..RF-17, RN-01/04/05/06, flujo 4.2), `docs/specs/diccionario_datos.md` (§5, §7), `docs/specs/plan_desarrollo.md`, `docs/specs/checklist.md` (CH-M03-01..08), `docs/specs/FRONTEND_BACKEND_CONTRACT.md`.
**Código de referencia (estado actual):** `backend/src/main/java/com/simesa/backend/` — módulos 1 y 2 en verde (106 pruebas, tag `checkpoint-module2-ok`).

> **Regla de oro:** este documento no crea requerimientos nuevos. Toda funcionalidad aquí descrita es trazable a un RF/RN/CH existente. Las contradicciones detectadas se resuelven en la sección **§11 Decisiones y desviaciones**.

---

## Índice

1. [§1 Alcance y trazabilidad](#1-alcance-y-trazabilidad)
2. [§2 Modelo de datos final](#2-modelo-de-datos-final)
3. [§3 Enumeraciones y serialización JSON](#3-enumeraciones-y-serialización-json)
4. [§4 Contrato REST](#4-contrato-rest)
5. [§5 Matriz de permisos por rol](#5-matriz-de-permisos-por-rol)
6. [§6 Semántica de sincronización offline](#6-semántica-de-sincronización-offline)
7. [§7 Reglas de transición de estados](#7-reglas-de-transición-de-estados)
8. [§8 Cambios en AuthService y DevDataSeeder](#8-cambios-en-authservice-y-devdataseeder)
9. [§9 Plan de pruebas exigido a @qa](#9-plan-de-pruebas-exigido-a-qa)
10. [§10 Checklist de avance backend](#10-checklist-de-avance-backend)
11. [§11 Decisiones y desviaciones](#11-decisiones-y-desviaciones)
12. [§12 Documentos actualizados](#12-documentos-actualizados)

---

## 1. Alcance y trazabilidad

### 1.1 Objetivo de la funcionalidad

Habilitar en el backend la operación de salón del Módulo 3: administración de sectores y mesas, ciclo de estados de mesa, apertura y custodia de comandas, adición/modificación/anulación de ítems con modificadores, traslado y fusión de comandas, y sincronización offline idempotente por lote con resolución determinista de conflictos por marca de tiempo UTC.

**Fuera de alcance de esta fase (Fase 3.1):** interfaz PWA, IndexedDB, Service Worker, cola de sincronización en cliente, reservas formales (`reservations`), despacho KDS, deducción de inventario por receta, precuenta fiscal, cobros y facturación.

### 1.2 Trazabilidad CH-M03-xx → endpoints y reglas

| Ítem checklist | Requisito | Endpoints / reglas que lo cubren | Estado backend |
| :--- | :--- | :--- | :--- |
| **CH-M03-01** | RF-11 | `GET/POST/PUT/DELETE /api/sectors`, `GET/POST/PUT/DELETE /api/tables`, `PATCH /api/tables/{id}/status`; §2.3, §2.4 | Cubierto |
| **CH-M03-02** | RF-12 | `PATCH /api/tables/{id}/status`; validación de mesa disponible en `POST /api/orders`; §7.1, §7.2 | Cubierto |
| **CH-M03-03** | RF-13 | `POST /api/orders`, `GET /api/orders/active?tableId=`, `GET /api/orders/{id}` | Cubierto |
| **CH-M03-04** | RF-14, RN-04 | Validación de custodia en toda mutación de comanda (§4.5.2); `403` | Cubierto |
| **CH-M03-05** | RF-15 | `POST /api/orders/{id}/transfer`, `POST /api/orders/{id}/merge` | Cubierto |
| **CH-M03-06** | RF-16 | `POST /api/orders/{id}/items`; `item_modifiers`; snapshot de `unit_price` y `destination_area` | Cubierto |
| **CH-M03-07** | RF-17 | `PATCH /api/orders/{id}/items/{itemId}`, `DELETE /api/orders/{id}/items/{itemId}`; §4.4.7, §4.4.8, §7.3 | Cubierto (materialización de merma en M4, ver §11.6) |
| **CH-M03-08** | RNF-01, RNF-09 | `POST /api/orders/sync`; `client_uuid`; `updated_at` UTC; §6 | Cubierto (backend) |

### 1.3 Lo que queda para el frontend (Fase 3.2)

| Elemento | Descripción | Dependencia backend |
| :--- | :--- | :--- |
| Mapa de mesas | Vista por sector con colores por estado (verde/amarillo/rojo/azul) | `GET /api/sectors`, `GET /api/tables` |
| IndexedDB | Stores `sectors`, `tables`, `orders`, `orderItems`, `itemModifiers` con índice por `clientUuid` y `updatedAt` | Contrato §4 |
| Cola offline | Persistencia de operaciones pendientes y envío por lote | `POST /api/orders/sync` |
| Resolución de conflictos UI | Mostrar al mesonero los `conflicts` devueltos y refrescar con `serverOrders` | §6.4 |
| Service Worker / caché | Shell de la PWA y assets 100 % locales | `AGENTS.md` (offline/LAN) |

### 1.4 Lo que queda para M4 y M5

| Módulo | Elemento pendiente | Motivo |
| :--- | :--- | :--- |
| **M4** | Transiciones de ítem `PENDING→PREPARING→READY` ejecutadas por `ROLE_kitchen` | CH-M04-03 |
| **M4** | Deducción de stock por receta al pasar a `PREPARING` (CH-M02-09, hoy pendiente) | RN-05, RF-28 |
| **M4** | Materialización de `inventory_adjustments` (tipo `negative`, motivo `Merma`) a partir de `order_items.is_waste` | RF-17, RF-29 |
| **M4** | División automática por `destination_area` y reserva temporal de insumos | RF-19 |
| **M5** | `PREBILL→PAID` dentro de la transacción de cobro, emisión de `invoices` y liberación de mesa | RF-21..RF-24 |
| **M5** | Precálculo fiscal de precuenta (subtotal, IVA, IGTF) | RF-21, RN-02 |

---

## 2. Modelo de datos final

### 2.1 Convenciones del modelo

1. Todas las entidades de dominio de M3 extienden `com.simesa.backend.model.Auditable`, heredando `created_at`, `updated_at` (ambos `OffsetDateTime` en UTC vía `ZoneOffset.UTC`) y `sync_status VARCHAR(20)` (CH-M01-02).
2. Nombres de tabla y columna en `snake_case` inglés, conforme al diccionario §1.1. Los nombres de atributo Java son `camelCase` y se serializan en JSON como `camelCase` (contrato §2).
3. PK `Integer` con `GenerationType.IDENTITY` (misma convención que M1/M2; el diccionario usa `SERIAL`, equivalente funcional).
4. **Regla UTC:** toda marca de tiempo se persiste y se serializa en UTC. `Auditable.onUpdate()` refresca `updated_at` en cada `@PreUpdate`; los servicios **no** sobrescriben `updated_at`. En `POST /api/orders/sync`, el `updatedAt` enviado por el cliente se usa **solo para comparar** (resolución de conflictos) y **no** se persiste: el servidor sella sus propias marcas con su reloj UTC, de modo que la secuencia de `updated_at` del servidor es siempre monótona y auditable.
5. `sync_status` se inicializa en `PENDING` por `Auditable.onCreate()`. Los servicios de M3 lo fijan explícitamente a `SYNCED` tras persistir (ver §11.8).

### 2.2 Mapeo del nombre reservado `tables`

`tables` colisiona con `INFORMATION_SCHEMA.TABLES` en H2 y es palabra reservada en varios motores. **Solución adoptada:** declarar la tabla entre comillas invertidas en la anotación, de modo que Hibernate emita el identificador citado según el dialecto (`"tables"` en H2/PostgreSQL).

```java
@Entity
@Table(name = "`tables`",
       uniqueConstraints = @UniqueConstraint(name = "uk_tables_number_identifier",
                                             columnNames = "number_identifier"))
public class DiningTable extends Auditable { /* ... */ }
```

Reglas derivadas:

* La clase Java se llama `DiningTable` (nunca `Table`, que colisionaría con `jakarta.persistence.Table`); el repositorio es `DiningTableRepository`.
* Todo SQL nativo (`data.sql`, scripts de respaldo) debe escribir `"tables"` citado.
* Las consultas JPQL usan el nombre de la entidad (`DiningTable`), no el nombre físico: no requieren cambios.
* Prohibido renombrar la tabla a `dining_tables` o similar: el diccionario §5.2 fija `tables`.

### 2.3 Tabla `sectors`

**Propósito:** agrupa las mesas por zona física (Salón Principal, Terraza, VIP).

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `name` | `VARCHAR(100)` | NOT NULL | — | `UNIQUE` (`uk_sectors_name`) |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | NOT NULL | — | Heredado `Auditable` |
| `updated_at` | `TIMESTAMP WITH TIME ZONE` | NOT NULL | — | Heredado `Auditable` |
| `sync_status` | `VARCHAR(20)` | NOT NULL | `'PENDING'` | Heredado `Auditable` |

Sin FK salientes. `ON DELETE` aplica desde `tables` (RESTRICT).

### 2.4 Tabla `tables`

**Propósito:** cada mesa física del salón con capacidad y estado operativo.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `sector_id` | `INTEGER` | NOT NULL | — | FK → `sectors(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_tables_sector_id`) |
| `number_identifier` | `VARCHAR(30)` | NOT NULL | — | `UNIQUE` (`uk_tables_number_identifier`) |
| `capacity` | `INTEGER` | NOT NULL | `4` | `CHECK (capacity >= 1)` a nivel de servicio |
| `status` | `VARCHAR(20)` | NOT NULL | `'AVAILABLE'` | Enum `TableStatus` (§3) |
| `is_active` | `BOOLEAN` | NOT NULL | `TRUE` | — |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` |

Índice: `idx_tables_sector_id (sector_id)`.

### 2.5 Tabla `orders`

**Propósito:** comanda activa asociada a una mesa, con mesonero custodio y datos fiscales opcionales.

**Entidad JPA:** `CustomerOrder` — **no** `Order` — por colisión con la palabra reservada `ORDER` de HQL/JPQL (§11.16). El nombre físico de la tabla sigue siendo `orders` y el JSON no cambia.

```java
@Entity
@Table(name = "orders",
       uniqueConstraints = @UniqueConstraint(name = "uk_orders_client_uuid",
                                             columnNames = "client_uuid"))
public class CustomerOrder extends Auditable { /* ... */ }
```

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `client_uuid` | `UUID` | NOT NULL | — | `UNIQUE` (`uk_orders_client_uuid`); generado por el servidor si el cliente no lo envía |
| `table_id` | `INTEGER` | NOT NULL | — | FK → `"tables"(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_orders_table_id`) |
| `user_id` | `INTEGER` | NOT NULL | — | FK → `users(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_orders_user_id`) |
| `diners_count` | `INTEGER` | NOT NULL | `1` | `>= 1` |
| `client_name` | `VARCHAR(150)` | NULL | — | — |
| `client_tax_id` | `VARCHAR(30)` | NULL | — | — |
| `status` | `VARCHAR(20)` | NOT NULL | `'OPEN'` | Enum `OrderStatus` (§3) |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` |

Índices: `idx_orders_table_id (table_id)`, `idx_orders_user_id (user_id)`, `idx_orders_status (status)`.

> **RN-06** (una sola comanda activa por mesa) se garantiza en la capa de servicio con bloqueo pesimista sobre la fila de `tables` y consulta `existsByTableIdAndStatusIn(tableId, [OPEN, SENT])`. H2 no soporta índices parciales, por lo que no se implementa como restricción DDL (§11.5).

### 2.6 Tabla `order_items`

**Propósito:** línea de producto dentro de una comanda, con snapshot de precio y área de despacho.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `client_uuid` | `UUID` | NOT NULL | — | `UNIQUE (order_id, client_uuid)` (`uk_order_items_order_client_uuid`); generado por el servidor si falta |
| `order_id` | `INTEGER` | NOT NULL | — | FK → `orders(id)` `ON DELETE CASCADE` / `ON UPDATE CASCADE` (`fk_order_items_order_id`) |
| `product_id` | `INTEGER` | NOT NULL | — | FK → `products(id)` `ON DELETE RESTRICT` / `ON UPDATE CASCADE` (`fk_order_items_product_id`) |
| `quantity` | `INTEGER` | NOT NULL | `1` | `>= 1` |
| `unit_price` | `DECIMAL(12,2)` | NOT NULL | — | Snapshot de `products.base_price` al momento de la captura |
| `status` | `VARCHAR(20)` | NOT NULL | `'PENDING'` | Enum `ItemStatus` (§3) |
| `destination_area` | `VARCHAR(30)` | NOT NULL | — | Snapshot de `products.destination_area` (`Cocina`/`Barra`) |
| `notes` | `VARCHAR(255)` | NULL | — | Observaciones de preparación |
| `cancelled_by_user_id` | `INTEGER` | NULL | — | FK → `users(id)` `ON DELETE RESTRICT` (`fk_order_items_cancelled_by`) |
| `authorized_by_user_id` | `INTEGER` | NULL | — | FK → `users(id)` `ON DELETE RESTRICT` (`fk_order_items_authorized_by`); admin que autorizó (RF-17) |
| `cancellation_reason` | `VARCHAR(255)` | NULL | — | Motivo obligatorio cuando el estado previo era `PREPARING`/`READY`/`DELIVERED` |
| `cancelled_at` | `TIMESTAMP WITH TIME ZONE` | NULL | — | UTC |
| `is_waste` | `BOOLEAN` | NOT NULL | `FALSE` | `TRUE` si la anulación/disminución se registró como merma |
| `waste_quantity` | `DECIMAL(12,2)` | NOT NULL | `0.00` | Cantidad acumulada anulada como merma |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` |

Índices: `idx_order_items_order_id (order_id)`, `idx_order_items_status (status)`.

> Las columnas `cancelled_by_user_id`, `authorized_by_user_id`, `cancellation_reason`, `cancelled_at`, `is_waste` y `waste_quantity` **no figuran** en el diccionario §5.4 original; se añaden porque RF-17 exige motivo, autorizador y registro de merma. Justificación en §11.6.

### 2.7 Tabla `item_modifiers`

**Propósito:** extras o sustituciones sobre un ítem, con costo adicional.

| Columna | Tipo SQL | Nulabilidad | Default | Restricciones |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | NOT NULL | identidad | PK |
| `order_item_id` | `INTEGER` | NOT NULL | — | FK → `order_items(id)` `ON DELETE CASCADE` / `ON UPDATE CASCADE` (`fk_item_modifiers_order_item_id`) |
| `modifier_name` | `VARCHAR(100)` | NOT NULL | — | — |
| `additional_cost` | `DECIMAL(12,2)` | NOT NULL | `0.00` | `>= 0` |
| `created_at` / `updated_at` / `sync_status` | — | NOT NULL | — | Heredados `Auditable` (uniformidad CH-M01-02) |

### 2.8 DDL de referencia (H2)

```sql
CREATE TABLE sectors (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_sectors_name UNIQUE (name)
);

CREATE TABLE "tables" (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  sector_id INT NOT NULL,
  number_identifier VARCHAR(30) NOT NULL,
  capacity INT NOT NULL DEFAULT 4,
  status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_tables_number_identifier UNIQUE (number_identifier),
  CONSTRAINT fk_tables_sector_id FOREIGN KEY (sector_id)
      REFERENCES sectors (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE orders (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  client_uuid UUID NOT NULL,
  table_id INT NOT NULL,
  user_id INT NOT NULL,
  diners_count INT NOT NULL DEFAULT 1,
  client_name VARCHAR(150),
  client_tax_id VARCHAR(30),
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_orders_client_uuid UNIQUE (client_uuid),
  CONSTRAINT fk_orders_table_id FOREIGN KEY (table_id)
      REFERENCES "tables" (id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_orders_user_id FOREIGN KEY (user_id)
      REFERENCES users (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE order_items (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  client_uuid UUID NOT NULL,
  order_id INT NOT NULL,
  product_id INT NOT NULL,
  quantity INT NOT NULL DEFAULT 1,
  unit_price DECIMAL(12,2) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  destination_area VARCHAR(30) NOT NULL,
  notes VARCHAR(255),
  cancelled_by_user_id INT,
  authorized_by_user_id INT,
  cancellation_reason VARCHAR(255),
  cancelled_at TIMESTAMP WITH TIME ZONE,
  is_waste BOOLEAN NOT NULL DEFAULT FALSE,
  waste_quantity DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT uk_order_items_order_client_uuid UNIQUE (order_id, client_uuid),
  CONSTRAINT fk_order_items_order_id FOREIGN KEY (order_id)
      REFERENCES orders (id) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT fk_order_items_product_id FOREIGN KEY (product_id)
      REFERENCES products (id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_order_items_cancelled_by FOREIGN KEY (cancelled_by_user_id)
      REFERENCES users (id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_order_items_authorized_by FOREIGN KEY (authorized_by_user_id)
      REFERENCES users (id) ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TABLE item_modifiers (
  id INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  order_item_id INT NOT NULL,
  modifier_name VARCHAR(100) NOT NULL,
  additional_cost DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
  sync_status VARCHAR(20) NOT NULL,
  CONSTRAINT fk_item_modifiers_order_item_id FOREIGN KEY (order_item_id)
      REFERENCES order_items (id) ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE INDEX idx_tables_sector_id ON "tables" (sector_id);
CREATE INDEX idx_orders_table_id ON orders (table_id);
CREATE INDEX idx_orders_user_id ON orders (user_id);
CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_order_items_order_id ON order_items (order_id);
CREATE INDEX idx_order_items_status ON order_items (status);
```

> `ddl-auto=update` crea estas tablas automáticamente. El DDL anterior es el contrato de referencia para revisión de `@database` y para verificar el resultado en H2.

### 2.9 Repositorios requeridos

| Repositorio | Métodos mínimos |
| :--- | :--- |
| `SectorRepository` | `findByName`, `existsByName`, `findAllByOrderByNameAsc` |
| `DiningTableRepository` | `findBySectorId`, `findByStatus`, `findByIsActive`, `findByNumberIdentifier`, `existsByNumberIdentifier`, `findBySectorIdAndIsActiveTrue`, `findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) |
| `CustomerOrderRepository` | `findByClientUuid`, `findByTableIdAndStatusIn`, `existsByTableIdAndStatusIn`, `countByUserIdAndStatusIn`, `findByStatus`, `findByUserId`, `findAllByOrderByCreatedAtDesc` |
| `OrderItemRepository` | `findByOrderId`, `findByOrderIdAndClientUuid`, `findByOrderIdAndStatus` |
| `ItemModifierRepository` | `findByOrderItemId`, `deleteByOrderItemId` |

### 2.10 Entidades legacy a eliminar

Se eliminan del código (decisión ratificada, §11.1):

| Archivo | Acción |
| :--- | :--- |
| `model/Comanda.java` | Eliminar |
| `model/DetalleComanda.java` | Eliminar |
| `model/Mesa.java` | Eliminar |
| `model/ComandaMesa.java` | Eliminar |
| `model/keys/ComandaMesaId.java` | Eliminar |
| `repository/ComandaRepository.java` | Eliminar |
| `repository/DetalleComandaRepository.java` | Eliminar |
| `repository/MesaRepository.java` | Eliminar |
| `repository/ComandaMesaRepository.java` | Eliminar |

Las tablas físicas `comandas`, `detalles_comanda`, `mesas`, `comanda_mesas` quedan huérfanas en bases H2 existentes (Hibernate no las borra con `ddl-auto=update`). No se ejecuta `DROP` automático; se documenta como limpieza manual opcional para `@database` (§11.1).

---

## 3. Enumeraciones y serialización JSON

### 3.1 Catálogo de estados

**Decisión ratificada:** los estados se persisten y serializan como códigos en **inglés, mayúsculas**; la etiqueta en español se expone aparte en el campo `statusLabel` de cada response.

| Enum Java | Código JSON | Etiqueta español (`statusLabel`) | Columna |
| :--- | :--- | :--- | :--- |
| `TableStatus` | `AVAILABLE` | Disponible | `tables.status` |
| `TableStatus` | `RESERVED` | Reservada | `tables.status` |
| `TableStatus` | `OCCUPIED` | Ocupada | `tables.status` |
| `TableStatus` | `TO_BILL` | Por cobrar | `tables.status` |
| `OrderStatus` | `OPEN` | Abierta | `orders.status` |
| `OrderStatus` | `SENT` | Enviada | `orders.status` |
| `OrderStatus` | `PREBILL` | Precuenta | `orders.status` |
| `OrderStatus` | `PAID` | Cobrada | `orders.status` |
| `OrderStatus` | `CANCELLED` | Anulada | `orders.status` |
| `ItemStatus` | `PENDING` | Pendiente | `order_items.status` |
| `ItemStatus` | `PREPARING` | En Preparación | `order_items.status` |
| `ItemStatus` | `READY` | Listo para Servir | `order_items.status` |
| `ItemStatus` | `DELIVERED` | Entregado | `order_items.status` |
| `ItemStatus` | `CANCELLED` | Anulado | `order_items.status` |

### 3.2 Implementación exigida

```java
public enum OrderStatus {
    OPEN("Abierta"),
    SENT("Enviada"),
    PREBILL("Precuenta"),
    PAID("Cobrada"),
    CANCELLED("Anulada");

    private final String label;

    OrderStatus(String label) { this.label = label; }

    /** Código persistido y serializado (nombre del enum, en inglés). */
    @JsonValue
    public String getCode() { return name(); }

    /** Etiqueta funcional en español; no se persiste. */
    public String getLabel() { return label; }

    /** Deserialización estricta: solo acepta el código exacto en mayúsculas. */
    @JsonCreator
    public static OrderStatus fromCode(String code) {
        for (OrderStatus value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Estado de comanda inválido: " + code);
    }
}
```

Reglas obligatorias:

1. `@Enumerated(EnumType.STRING)` en la entidad, con `@Column(length = 20, nullable = false)`.
2. `@JsonValue` sobre el nombre del enum → el JSON siempre contiene `"OPEN"`, nunca `"Abierta"` ni `0`.
3. `@JsonCreator` estricto (sin `toUpperCase()`, sin `trim()`): valores en minúsculas o con espacios se rechazan.
4. **Rechazo de valores inválidos:**
   * En cuerpo JSON → `HttpMessageNotReadableException` → `GlobalExceptionHandler` responde **400** `{"error": "Cuerpo de la solicitud inválido"}`.
   * En query param o path (`?status=foo`) → `MethodArgumentTypeMismatchException` → **400** `{"error": "Parámetro de la solicitud inválido"}`.
   * En body de `POST /api/orders/sync` el conflicto se reporta como `VALIDATION_ERROR` dentro de `conflicts` (§6.4), sin abortar el lote completo.
5. `statusLabel` se calcula en el `from(...)` del response DTO; nunca se acepta como entrada.
6. `destination_area` **no** se convierte a enum: se mantiene `String` con valores `Cocina`/`Barra`, coherente con `Product.destinationArea` de M2 (§11.7).

### 3.3 Clases y paquetes

| Clase | Paquete | Notas |
| :--- | :--- | :--- |
| `TableStatus` | `com.simesa.backend.model.enums` | Nuevo paquete `enums` |
| `OrderStatus` | `com.simesa.backend.model.enums` | — |
| `ItemStatus` | `com.simesa.backend.model.enums` | — |
| `Sector`, `DiningTable`, `CustomerOrder`, `OrderItem`, `ItemModifier` | `com.simesa.backend.model` | Extienden `Auditable`. `CustomerOrder` mapea la tabla `orders` (§11.16) |

---

## 4. Contrato REST

### 4.1 Reglas transversales

1. **Prefijo:** todos los endpoints bajo `/api`. Autenticación `Bearer <JWT>` obligatoria (excepto login, ya existente).
2. **Autoridad Spring:** el claim `role` del JWT se traduce en la autoridad `ROLE_<rol>`. Por tanto `@PreAuthorize("hasAuthority('ROLE_admin')")`, `'ROLE_waiter'`, `'ROLE_kitchen'`, `'ROLE_cashier'`. **Nunca** `hasRole('admin')` sin prefijo (produce `ROLE_ROLE_admin`).
3. **Formato JSON:** `camelCase` estricto. Fechas `OffsetDateTime` en ISO-8601 UTC (ej. `"2026-11-27T14:03:00Z"`).
4. **Errores:** cuerpo uniforme `{"error": "mensaje en español"}` (contrato §1 de `GlobalExceptionHandler`). Se añade a `ApiException` la fábrica `forbidden(String)` → `HttpStatus.FORBIDDEN` (403).
5. **Códigos de éxito:** `201 Created` en altas nuevas; `200 OK` en consultas, actualizaciones, borrados y replays idempotentes.
6. **Idempotencia de alta:** si el `clientUuid` enviado ya existe, el endpoint devuelve **200** con el recurso existente en lugar de crear un duplicado (replay de cola offline).
7. **Sin paginación** en M3, coherente con M1/M2. Los listados se ordenan de forma determinista (ver cada endpoint).

### 4.2 Sectores — `/api/sectors`

#### 4.2.1 `GET /api/sectors`
* **Roles:** `admin`, `waiter`, `kitchen`, `cashier`.
* **Query params:** ninguno.
* **Response 200:** `SectorResponse[]` ordenado por `name` ascendente.

| Campo | Tipo | Descripción |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `name` | `string` | Nombre del sector |
| `tablesCount` | `number` | Cantidad de mesas del sector (incluye inactivas) |
| `createdAt` | `string` | ISO-8601 UTC |
| `updatedAt` | `string` | ISO-8601 UTC |

#### 4.2.2 `GET /api/sectors/{id}`
* **Roles:** los cuatro.
* **Response 200:** `SectorResponse`.
* **Errores:** `404` `{"error": "Sector no encontrado"}`.

#### 4.2.3 `POST /api/sectors`
* **Roles:** `admin`.
* **Request `SectorRequest`:**

| Campo | Tipo | Validación | Mensaje de error |
| :--- | :--- | :--- | :--- |
| `name` | `string` | `@NotBlank`, `@Size(max = 100)` | `"El nombre del sector es obligatorio"` |

* **Response 201:** `SectorResponse`.
* **Errores:** `400` validación; `409` `{"error": "Ya existe un sector con ese nombre"}`.

#### 4.2.4 `PUT /api/sectors/{id}`
* **Roles:** `admin`. **Request:** `SectorRequest`.
* **Response 200:** `SectorResponse`.
* **Errores:** `404`; `409` nombre duplicado.

#### 4.2.5 `DELETE /api/sectors/{id}`
* **Roles:** `admin`.
* **Semántica:** borrado físico. `sectors` no tiene `is_active` en el diccionario §5.1, por lo que no aplica soft delete.
* **Response 200:** `{"message": "Sector eliminado correctamente"}`.
* **Errores:** `404`; `409` `{"error": "No se puede eliminar el sector: tiene mesas asociadas"}`.

### 4.3 Mesas — `/api/tables`

#### 4.3.1 `GET /api/tables`
* **Roles:** los cuatro.
* **Query params (todos opcionales):**

| Param | Tipo | Semántica |
| :--- | :--- | :--- |
| `sectorId` | `number` | Filtra por sector |
| `status` | `string` (enum) | `AVAILABLE` \| `RESERVED` \| `OCCUPIED` \| `TO_BILL` |
| `isActive` | `boolean` | `true` solo activas, `false` solo inactivas, omitido = todas |

* **Response 200:** `TableResponse[]` ordenado por `sectorName`, luego `numberIdentifier` (orden natural de cadena).
* **Errores:** `400` si `status` no es un código válido.

| Campo | Tipo | Descripción |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `sectorId` | `number` | FK |
| `sectorName` | `string` | Nombre del sector |
| `numberIdentifier` | `string` | Ej. `M-01` |
| `capacity` | `number` | Comensales recomendados |
| `status` | `string` | Código inglés |
| `statusLabel` | `string` | Etiqueta español |
| `isActive` | `boolean` | Habilitación física |
| `activeOrderId` | `number \| null` | Comanda `OPEN`/`SENT` asociada, o `null` |
| `createdAt` / `updatedAt` | `string` | ISO-8601 UTC |

#### 4.3.2 `GET /api/tables/{id}`
* **Roles:** los cuatro. **Response 200:** `TableResponse`. **Errores:** `404` `"Mesa no encontrada"`.

#### 4.3.3 `POST /api/tables`
* **Roles:** `admin`.
* **Request `TableRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `sectorId` | `number` | `@NotNull` | `"El sector es obligatorio"` |
| `numberIdentifier` | `string` | `@NotBlank`, `@Size(max = 30)` | `"El identificador de la mesa es obligatorio"` |
| `capacity` | `number` | `@Min(1)`, opcional (default 4) | `"La capacidad debe ser mayor o igual a 1"` |
| `status` | `string` | opcional, default `AVAILABLE` | — |
| `isActive` | `boolean` | opcional, default `true` | — |

* **Response 201:** `TableResponse`.
* **Errores:** `400`; `404` `"Sector no encontrado"`; `409` `"Ya existe una mesa con ese identificador"`.

#### 4.3.4 `PUT /api/tables/{id}`
* **Roles:** `admin`. **Request:** `TableRequest` (mismos campos; `status` se acepta pero se recomienda usar `PATCH /status`).
* **Response 200:** `TableResponse`.
* **Errores:** `404`; `409` identificador duplicado.

#### 4.3.5 `DELETE /api/tables/{id}`
* **Roles:** `admin`.
* **Semántica:** **soft delete** → `is_active = false`. Nunca borrado físico (las comandas históricas referencian la mesa con `ON DELETE RESTRICT`).
* **Response 200:** `{"message": "Mesa desactivada correctamente"}`.
* **Errores:** `404`; `409` `{"error": "No se puede desactivar la mesa: tiene una comanda activa"}`.

#### 4.3.6 `PATCH /api/tables/{id}/status`
* **Roles:** `admin`, `waiter`, `cashier`. **Ratificación hardening RBAC (27-11-2026, RF-12):** `admin` y `waiter` aplican todas las transiciones de §7.1; `cashier` solo puede **liberar** la mesa tras el cobro (`OCCUPIED→AVAILABLE`, `TO_BILL→AVAILABLE`); si intenta el ciclo `AVAILABLE↔RESERVED` u otra transición no-liberación → **403** `"El cajero solo puede liberar la mesa (transición a AVAILABLE)"` (guardia en `TableService.patchStatus`; el `@PreAuthorize` del controlador se mantiene como defensa en profundidad).
* **Request `TableStatusRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `status` | `string` (enum) | `@NotNull` | `"El estado de la mesa es obligatorio"` |

* **Response 200:** `TableResponse`.
* **Reglas:** §7.1.
* **Errores:**
  * `400` estado inválido.
  * `404` mesa no encontrada.
  * `409` `"No se puede cambiar el estado de una mesa con comanda activa a AVAILABLE"`.
  * `409` `"La mesa ya se encuentra en estado OCCUPIED"` (transición al mismo estado).
  * `409` `"La mesa está inactiva"`.
  * `403` `"El cajero solo puede liberar la mesa (transición a AVAILABLE)"` (solo `cashier`, hardening RF-12 27-11-2026).

### 4.4 Comandas — `/api/orders`

#### 4.4.1 `POST /api/orders` (apertura, RF-13)
* **Roles:** `admin`, `waiter`.
* **Request `OrderRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `clientUuid` | `string (UUID)` | opcional; si falta, el servidor genera `UUID.randomUUID()` | `"El identificador offline no es un UUID válido"` |
| `tableId` | `number` | `@NotNull` | `"La mesa es obligatoria"` |
| `userId` | `number` | opcional; default = usuario autenticado. Solo `admin` puede asignar otro | `"No puede asignar la comanda a otro mesonero"` (403) |
| `dinersCount` | `number` | `@Min(1)`, opcional (default 1) | `"El número de comensales debe ser mayor o igual a 1"` |
| `clientName` | `string` | opcional, `@Size(max = 150)` | `"El nombre del cliente no puede exceder 150 caracteres"` |
| `clientTaxId` | `string` | opcional, `@Size(max = 30)` | `"La identificación fiscal no puede exceder 30 caracteres"` |

* **Response 201:** `OrderResponse` (con `items: []`). **200** si `clientUuid` ya existía **y la comanda existente pertenece a la misma mesa y al mismo `userId`** (replay legítimo de la cola offline).
* **Reglas aplicadas, en este orden:**
  1. Si `clientUuid` ya existe: comparar `table_id` y `user_id` con los del request.
     * Coinciden ambos ⇒ **200** con la comanda existente (replay, no se escribe nada).
     * No coinciden ⇒ **409** `"El identificador offline ya pertenece a otra comanda"` (no se expone el recurso ajeno).
  2. La mesa existe → `404` `"Mesa no encontrada"`.
  3. `table.isActive == true` → `409` `"La mesa está inactiva"`.
  4. `table.status == AVAILABLE` → `409` `"La mesa no está disponible: estado actual <CODE>"` (RF-12).
  5. No existe comanda `OPEN`/`SENT` para la mesa → `409` `"La mesa ya tiene una comanda activa"` (RN-06).
  6. Se crea la comanda con `status = OPEN` y se actualiza la mesa a `OCCUPIED` en la misma transacción, con bloqueo pesimista sobre la fila de la mesa.
* **Errores adicionales:** `403` si `waiter` intenta abrir a nombre de otro usuario; `409` por `clientUuid` ajeno.

#### 4.4.2 `GET /api/orders`
* **Roles:** los cuatro.
* **Query params:** `status` (enum), `tableId`, `userId` (todos opcionales y combinables con AND).
* **Response 200:** `OrderResponse[]` ordenado por `createdAt` descendente.
* **Errores:** `400` enum inválido.

#### 4.4.3 `GET /api/orders/{id}`
* **Roles:** los cuatro. **Response 200:** `OrderResponse` con `items[]` y modificadores.
* **Errores:** `404` `"Comanda no encontrada"`.

#### 4.4.4 `GET /api/orders/active?tableId={id}`
* **Roles:** los cuatro.
* **Response 200:** `OrderResponse` de la comanda `OPEN`/`SENT` de la mesa.
* **Errores:** `400` si falta `tableId`; `404` `"No hay comanda activa para la mesa indicada"`.

#### 4.4.5 `PATCH /api/orders/{id}/status`
* **Roles:** `admin`, `waiter` (solo `OPEN→SENT` y anulación), `cashier` (solo `→PREBILL`, `PREBILL→OPEN`, `PREBILL→PAID`).
* **Request `OrderStatusUpdateRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `status` | `string` (enum) | `@NotNull` | `"El estado de la comanda es obligatorio"` |
| `reason` | `string` | `@Size(max = 255)`; obligatorio si `status = CANCELLED` | `"El motivo de anulación es obligatorio"` |

* **Response 200:** `OrderResponse`.
* **Reglas:** §7.2. Custodia RN-04 aplicada salvo para `admin`.
* **Errores:** `400`; `403` `"No tiene permiso para modificar esta comanda"`; `404`; `409` transición inválida (§7.2); `409` RN-01 `"No se puede generar la precuenta: existen ítems pendientes o en preparación"`.

#### 4.4.6 `POST /api/orders/{id}/items` (RF-16)
* **Roles:** `admin`, `waiter`.
* **Request `OrderItemRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `clientUuid` | `string (UUID)` | opcional; generado si falta | — |
| `productId` | `number` | `@NotNull` | `"El producto es obligatorio"` |
| `quantity` | `number` | `@NotNull`, `@Min(1)` | `"La cantidad debe ser mayor o igual a 1"` |
| `unitPrice` | `number` | opcional; si falta se toma `product.basePrice` | `"El precio unitario no puede ser negativo"` |
| `destinationArea` | `string` | opcional; si falta se toma `product.destinationArea` | — |
| `notes` | `string` | opcional, `@Size(max = 255)` | `"Las notas no pueden exceder 255 caracteres"` |
| `modifiers` | `array` | opcional, máx. 20 elementos | — |
| `modifiers[].modifierName` | `string` | `@NotBlank`, `@Size(max = 100)` | `"El nombre del modificador es obligatorio"` |
| `modifiers[].additionalCost` | `number` | `@DecimalMin("0.0")`, default 0 | `"El costo adicional no puede ser negativo"` |

* **Response 201:** `OrderItemResponse`. **200** si `(orderId, clientUuid)` ya existía (replay).
* **Reglas aplicadas, en este orden:**
  1. Custodia RN-04 → `403` `"No tiene permiso para modificar esta comanda"`.
  2. Comanda en estado editable (`OPEN` o `SENT`) → `409` `"La comanda no admite modificaciones en estado <CODE>"`.
  3. Producto existe → `404` `"Producto no encontrado"`.
  4. Producto activo → `409` `"El producto está inactivo"`.
  5. **RN-05 online:** disponibilidad dinámica (misma lógica de `ProductService.isProductAvailable(productId, quantity)`) → `409` `"Stock insuficiente para el producto <nombre>"` (§11.9).
* **Errores adicionales:** `400` validación.

#### 4.4.7 `PATCH /api/orders/{id}/items/{itemId}`
* **Roles:** `admin`, `waiter`.
* **Request `OrderItemUpdateRequest`** (todos opcionales; al menos uno obligatorio):

| Campo | Tipo | Semántica |
| :--- | :--- | :--- |
| `quantity` | `number` | Nueva cantidad `>= 1`. Si es menor que la actual ⇒ disminución (RF-17) |
| `notes` | `string` | Reemplaza las notas (`max 255`) |
| `modifiers` | `array` | Reemplaza la lista completa de modificadores |
| `status` | `string` (enum) | Solo `DELIVERED` o `CANCELLED` en M3 (§7.3) |
| `reason` | `string` | Obligatorio en disminución o anulación de ítem `PREPARING`/`READY`/`DELIVERED` |
| `authorizedByUserId` | `number` | Obligatorio en esos mismos casos; debe ser un usuario `admin` activo |

* **Response 200:** `OrderItemResponse`.
* **Errores:** `400` `"Debe indicar al menos un campo a modificar"`; `400` `"El motivo es obligatorio para anular o disminuir un ítem en preparación o listo"`; `400` `"La autorización debe corresponder a un administrador activo"`; `403` custodia; `404`; `409` ítem ya `CANCELLED` / comanda no editable.

#### 4.4.8 `DELETE /api/orders/{id}/items/{itemId}`
* **Roles:** `admin`, `waiter`.
* **Query params:** `reason` (obligatorio si el ítem está `PREPARING`/`READY`/`DELIVERED`), `authorizedByUserId` (obligatorio en ese mismo caso).
* **Semántica:** anulación total del ítem → `status = CANCELLED`, `cancelled_by_user_id` = usuario autenticado, `cancelled_at` = ahora UTC. Si el estado previo era `PREPARING`/`READY`/`DELIVERED`: `authorized_by_user_id`, `cancellation_reason`, `is_waste = true`, `waste_quantity = quantity` (§11.6).
* **Response 200:** `OrderItemResponse` con `status = CANCELLED`.
* **Errores:** `400` motivo/autorización faltante o inválida; `403`; `404`; `409` `"El ítem ya está anulado"`.

### 4.5 Reglas comunes a toda mutación de comanda

#### 4.5.1 Resolución del usuario autenticado

El `JwtAuthenticationFilter` deja en el `SecurityContext` el **username** (no el id). Los servicios reciben el `userId` resuelto por el controlador con `UserRepository.findByUsername(...)`, igual que `InventoryAdjustmentController.obtenerUsuarioAutenticadoId()`. Si el usuario no existe: `404` `"Usuario autenticado no encontrado"`.

#### 4.5.2 Custodia de comanda (RN-04, RF-14)

| Situación | Resultado |
| :--- | :--- |
| Rol `admin` | Permitido siempre |
| Rol `waiter` y `order.userId == usuario autenticado` | Permitido |
| Rol `waiter` y `order.userId != usuario autenticado` | **403** `{"error": "No tiene permiso para modificar esta comanda"}` |
| Rol `cashier` | Permitido solo en `→PREBILL`, `PREBILL→OPEN`, `PREBILL→PAID` |
| Rol `kitchen` | Sin permiso de mutación en M3 (sus transiciones llegan en M4) |

La verificación se centraliza en `OrderService.assertCustody(Order order, Integer userId, String role)` para evitar divergencias entre endpoints.

#### 4.5.3 Estados editables de la comanda

Solo `OPEN` y `SENT` admiten alta/modificación/anulación de ítems, traslado y fusión. `PREBILL`, `PAID` y `CANCELLED` son **no editables** → `409` `"La comanda no admite modificaciones en estado <CODE>"`.

#### 4.5.4 Snapshot de precio y área

`order_items.unit_price` y `order_items.destination_area` se copian del producto en el momento del alta y **no se recalculan** si el producto cambia después (integridad histórica). El cliente puede enviar `unitPrice` explícito solo si es `>= 0`; en caso de promoción aplicada, el frontend envía el precio final y el backend lo respeta.

#### 4.5.5 Campos calculados en la respuesta

No se persisten; se calculan al serializar:

| Campo | Fórmula |
| :--- | :--- |
| `OrderItemResponse.lineTotal` | `quantity * (unitPrice + Σ modifiers.additionalCost)` |
| `OrderResponse.subtotal` | `Σ lineTotal` de ítems con `status != CANCELLED` |
| `OrderResponse.itemsCount` | Cantidad de ítems con `status != CANCELLED` |

### 4.6 Traslado y fusión (RF-15)

#### 4.6.1 `POST /api/orders/{id}/transfer`

Mueve la comanda `{id}` a otra mesa y libera la mesa origen.

* **Roles:** `admin`, `waiter` (con custodia RN-04 sobre la comanda origen).
* **Request `OrderTransferRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `targetTableId` | `number` | `@NotNull` | `"La mesa destino es obligatoria"` |
| `targetUserId` | `number` | opcional; solo `admin` (reasignación de mesonero) | `"Solo un administrador puede reasignar la comanda"` (403) |

* **Response 200:** `OrderResponse` con el nuevo `tableId`.
* **Reglas:**
  1. Comanda en estado editable (§4.5.3) → `409` si no.
  2. Mesa destino existe y está activa → `404` / `409` `"La mesa destino está inactiva"`.
  3. Mesa destino `AVAILABLE` → `409` `"La mesa destino no está disponible: estado actual <CODE>"`.
  4. Mesa destino sin comanda activa → `409` `"La mesa destino ya tiene una comanda activa"`.
  5. `targetTableId == tableId` → `400` `"La mesa destino debe ser distinta a la mesa origen"`.
  6. Transacción única: comanda apunta a destino, destino pasa a `OCCUPIED`, origen pasa a `AVAILABLE`.
* **Errores:** `403`; `404`; `409`.

#### 4.6.2 `POST /api/orders/{id}/merge`

Fusiona la comanda origen dentro de la comanda destino `{id}`.

* **Roles:** `admin`, `waiter` (custodia RN-04 sobre **ambas** comandas; `admin` exento).
* **Request `OrderMergeRequest`:**

| Campo | Tipo | Validación | Mensaje |
| :--- | :--- | :--- | :--- |
| `sourceOrderId` | `number` | `@NotNull` | `"La comanda origen es obligatoria"` |

* **Response 200:** `OrderResponse` de la comanda destino, con los ítems consolidados.
* **Reglas:**
  1. Ambas comandas en estado editable → `409` si no.
  2. `sourceOrderId != {id}` → `400` `"No se puede fusionar una comanda consigo misma"`.
  3. Las mesas deben ser distintas → `409` `"Las comandas pertenecen a la misma mesa"`.
  4. Los ítems del origen se reasignan al destino conservando `clientUuid`, `status`, `unitPrice` y modificadores. Si un `clientUuid` de ítem ya existe en el destino → `409` `"Conflicto de ítems duplicados al fusionar"`.
  5. El origen pasa a `CANCELLED` con `cancellation_reason` interno `"Fusión en comanda <id>"`; su mesa pasa a `AVAILABLE`; el destino conserva `OCCUPIED`.
  6. `diners_count` del destino = suma de ambos.
* **Errores:** `400`; `403`; `404`; `409`.

### 4.7 Sincronización offline — `POST /api/orders/sync`

* **Roles:** `admin`, `waiter`.
* **Request/Response y semántica:** ver §6 (contrato completo, idempotencia, conflictos y límites).
* **Códigos:** `200` con `OrderSyncResponse`; `400` lote vacío, lote excedido o JSON inválido; `403` si un `userId` del lote no corresponde al usuario autenticado y el rol no es `admin`.

### 4.8 DTOs de respuesta

#### 4.8.1 `OrderResponse`

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `clientUuid` | `string` | UUID de origen (idempotencia) |
| `tableId` | `number` | FK |
| `tableNumberIdentifier` | `string` | Ej. `M-01` |
| `userId` | `number` | Mesonero custodio |
| `userFullName` | `string` | Nombre del mesonero |
| `dinersCount` | `number` | — |
| `clientName` | `string \| null` | — |
| `clientTaxId` | `string \| null` | — |
| `status` | `string` | Código inglés |
| `statusLabel` | `string` | Etiqueta español |
| `items` | `OrderItemResponse[]` | Ordenados por `id` ascendente |
| `subtotal` | `number` | Calculado (§4.5.5) |
| `itemsCount` | `number` | Calculado |
| `syncStatus` | `string` | `PENDING` \| `SYNCED` \| `CONFLICT` |
| `createdAt` / `updatedAt` | `string` | ISO-8601 UTC |

#### 4.8.2 `OrderItemResponse`

| Campo | Tipo | Notas |
| :--- | :--- | :--- |
| `id` | `number` | PK |
| `clientUuid` | `string` | UUID de origen |
| `orderId` | `number` | FK |
| `productId` | `number` | FK |
| `productName` | `string` | Nombre actual del producto |
| `quantity` | `number` | — |
| `unitPrice` | `number` | Snapshot |
| `lineTotal` | `number` | Calculado |
| `status` | `string` | Código inglés |
| `statusLabel` | `string` | Etiqueta español |
| `destinationArea` | `string` | `Cocina` \| `Barra` |
| `notes` | `string \| null` | — |
| `modifiers` | `ModifierResponse[]` | `{id, modifierName, additionalCost}` |
| `cancelledByUserId` | `number \| null` | — |
| `authorizedByUserId` | `number \| null` | — |
| `cancellationReason` | `string \| null` | — |
| `cancelledAt` | `string \| null` | ISO-8601 UTC |
| `isWaste` | `boolean` | — |
| `wasteQuantity` | `number` | — |
| `createdAt` / `updatedAt` | `string` | ISO-8601 UTC |

#### 4.8.3 Catálogo de errores de M3

| HTTP | Mensaje (español) | Origen |
| :--- | :--- | :--- |
| 400 | `Cuerpo de la solicitud inválido` | Enum/JSON inválido (`GlobalExceptionHandler`) |
| 400 | `Parámetro de la solicitud inválido` | Enum inválido en query param |
| 400 | `El motivo es obligatorio para anular o disminuir un ítem en preparación o listo` | RF-17 |
| 400 | `La autorización debe corresponder a un administrador activo` | RF-17 |
| 403 | `No tiene permiso para modificar esta comanda` | RN-04 |
| 403 | `Solo un administrador puede reasignar la comanda` | RF-15 |
| 404 | `Sector no encontrado` / `Mesa no encontrada` / `Comanda no encontrada` / `Producto no encontrado` | Búsqueda |
| 409 | `La mesa ya tiene una comanda activa` | RN-06 |
| 409 | `La mesa no está disponible: estado actual <CODE>` | RF-12 |
| 409 | `La mesa está inactiva` | RF-12 |
| 409 | `Stock insuficiente para el producto <nombre>` | RN-05 |
| 409 | `La comanda no admite modificaciones en estado <CODE>` | Estado no editable |
| 409 | `Transición de estado no permitida: <ORIGEN> → <DESTINO>` | §7 |
| 409 | `No se puede generar la precuenta: existen ítems pendientes o en preparación` | RN-01 |
| 409 | `El ítem ya está anulado` | Idempotencia de anulación |

---

## 5. Matriz de permisos por rol

**Nota de autoridad Spring:** el `JwtAuthenticationFilter` convierte el claim `role` en la autoridad `ROLE_<rol>`; por eso las anotaciones usan `hasAuthority('ROLE_admin')`, `hasAuthority('ROLE_waiter')`, `hasAuthority('ROLE_kitchen')` y `hasAuthority('ROLE_cashier')`. `hasRole('admin')` **no** se usa (añadiría el prefijo `ROLE_` otra vez y denegaría todo).

| Endpoint | admin | waiter | kitchen | cashier |
| :--- | :---: | :---: | :---: | :---: |
| `GET /api/sectors`, `GET /api/sectors/{id}` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/sectors` | ✅ | ❌ | ❌ | ❌ |
| `GET /api/tables`, `GET /api/tables/{id}` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/tables` | ✅ | ❌ | ❌ | ❌ |
| `PATCH /api/tables/{id}/status` | ✅ | ✅ | ❌ | ✅ (solo liberación: `OCCUPIED`/`TO_BILL` → `AVAILABLE`; `AVAILABLE↔RESERVED` → `403`) |
| `POST /api/orders` | ✅ | ✅ (solo a su nombre) | ❌ | ❌ |
| `GET /api/orders`, `GET /api/orders/{id}`, `GET /api/orders/active` | ✅ | ✅ | ✅ | ✅ |
| `PATCH /api/orders/{id}/status` | ✅ | ✅ (`OPEN→SENT`, `CANCELLED` con custodia) | ❌ | ✅ (`→PREBILL`, `PREBILL→OPEN`, `PREBILL→PAID`) |
| `POST /api/orders/{id}/items` | ✅ | ✅ (custodia) | ❌ | ❌ |
| `PATCH /api/orders/{id}/items/{itemId}` | ✅ | ✅ (custodia) | ❌ | ❌ |
| `DELETE /api/orders/{id}/items/{itemId}` | ✅ | ✅ (custodia) | ❌ | ❌ |
| `POST /api/orders/{id}/transfer` | ✅ | ✅ (custodia) | ❌ | ❌ |
| `POST /api/orders/{id}/merge` | ✅ | ✅ (custodia de ambas) | ❌ | ❌ |
| `POST /api/orders/sync` | ✅ | ✅ | ❌ | ❌ |

**Reglas complementarias:**

1. Un `waiter` autenticado **nunca** puede crear ni modificar comandas de otro mesonero (RN-04), aunque la matriz lo marque con ✅; la restricción se aplica en el servicio (§4.5.2).
2. `kitchen` recibe acceso de **lectura** a comandas e ítems para poder preparar el KDS de M4; sus transiciones `PENDING→PREPARING→READY` se habilitarán en M4 sobre `PATCH /api/orders/{id}/items/{itemId}`.
3. `cashier` no crea comandas ni ítems; solo avanza a precuenta y cobro (RF-21..RF-24).
4. Toda denegación por rol devuelve `403` con cuerpo `{"error": "..."}` (gestionado por `RestAccessDeniedHandler`); toda denegación por custodia devuelve `403` con el mensaje de §4.5.2.

---

## 6. Semántica de sincronización offline

### 6.1 Objetivo

Permitir que una tablet sin red capture comandas completas y las envíe al reconectar, sin duplicar registros y con una resolución de conflictos **determinista** basada en `updatedAt` UTC (RNF-01, RNF-09, CH-M03-08).

### 6.2 Payload del lote — `OrderSyncRequest`

```json
{
  "deviceId": "tablet-salon-01",
  "orders": [
    {
      "clientUuid": "8f14e45f-ceea-467f-a1c1-1b0c9d3f2a10",
      "tableId": 5,
      "userId": 3,
      "dinersCount": 2,
      "clientName": "María Pérez",
      "clientTaxId": "V-12345678",
      "status": "SENT",
      "updatedAt": "2026-11-27T14:03:00Z",
      "items": [
        {
          "clientUuid": "1c383cd3-0f2b-4c2a-9d3e-5a6b7c8d9e0f",
          "productId": 12,
          "quantity": 2,
          "unitPrice": 5.50,
          "status": "PENDING",
          "destinationArea": "Cocina",
          "notes": "Sin cebolla",
          "updatedAt": "2026-11-27T14:02:30Z",
          "modifiers": [
            { "modifierName": "Extra queso cheddar", "additionalCost": 1.00 }
          ]
        }
      ]
    }
  ]
}
```

| Campo | Tipo | Obligatorio | Validación |
| :--- | :--- | :---: | :--- |
| `deviceId` | `string` | No | `@Size(max = 50)`; informativo para trazabilidad |
| `orders` | `array` | Sí | `@NotEmpty`, `@Size(max = 50)` |
| `orders[].clientUuid` | `UUID` | Sí | Clave de idempotencia |
| `orders[].tableId` | `number` | Sí | Debe existir |
| `orders[].userId` | `number` | Sí | Debe existir y coincidir con el autenticado salvo `admin` |
| `orders[].dinersCount` | `number` | No (default 1) | `>= 1` |
| `orders[].clientName` | `string` | No | `max 150` |
| `orders[].clientTaxId` | `string` | No | `max 30` |
| `orders[].status` | `string` | Sí | Al **crear**: solo `OPEN` \| `SENT` (§6.3.1). Al **actualizar**: cualquier transición válida de §7.2 según el rol |
| `orders[].updatedAt` | `string` | Sí | ISO-8601 con offset; se normaliza a UTC |
| `orders[].items` | `array` | No | `@Size(max = 200)` |
| `items[].clientUuid` | `UUID` | Sí | Único dentro de la comanda |
| `items[].productId` | `number` | Sí | Debe existir |
| `items[].quantity` | `number` | Sí | `>= 1` |
| `items[].unitPrice` | `number` | No | Si falta, se toma `product.basePrice` |
| `items[].status` | `string` | No (default `PENDING`) | Al **crear**: solo `PENDING` o `CANCELLED` (§6.3.1). Al **actualizar**: `DELIVERED` o `CANCELLED` |
| `items[].destinationArea` | `string` | No | Default `product.destinationArea` |
| `items[].notes` | `string` | No | `max 255` |
| `items[].updatedAt` | `string` | No | Si falta, se usa `orders[].updatedAt` |
| `items[].modifiers` | `array` | No | `max 20`; `modifierName` obligatorio |

### 6.3 Algoritmo de aplicación (idempotencia y `updatedAt`)

Se procesa **cada comanda del arreglo en el orden recibido**, dentro de su propia transacción (`REQUIRES_NEW`), de forma que el fallo de una no revierte las demás.

```
para cada orderPayload del lote:
    1. validar campos obligatorios y referencias (mesa, usuario, productos)
       → si falla: conflicto VALIDATION_ERROR / NOT_FOUND, no se escribe nada de esa comanda
    2. server = customerOrderRepository.findByClientUuid(payload.clientUuid)
    3. si server == null:
          3.1 validar RF-12 y RN-06 sobre la mesa
              → si falla: conflicto TABLE_OCCUPIED / TABLE_NOT_AVAILABLE
          3.2 validar estados permitidos en creación (§6.3.1)
              → si falla: VALIDATION_ERROR / INVALID_TRANSITION, sin escribir nada
          3.3 crear comanda + ítems + modificadores, estado = payload.status (OPEN o SENT)
          3.4 marcar sync_status = SYNCED, mesa = OCCUPIED
          3.5 applied += clientUuid
    4. si server != null:
          4.1 si payload.updatedAt > server.updatedAt  → aplicar (LWW del cliente)
              - validar transición de cabecera contra §7.2 CON EL ROL AUTENTICADO
                → si no permitida: INVALID_TRANSITION / CUSTODY_DENIED, sin escribir nada
              - validar transición de cada ítem contra §7.3 (M3: solo →DELIVERED y →CANCELLED)
              - actualizar cabecera (comensales, cliente) y estado según §7
              - upsert de ítems por (orderId, clientUuid)
              - ítems del servidor ausentes en el payload NO se borran (evita pérdida de datos)
              - applied += clientUuid
          4.2 si payload.updatedAt <= server.updatedAt → conflicto SERVER_NEWER (o STALE si son iguales)
              - no se escribe nada; se devuelve el estado del servidor en serverOrders
```

#### 6.3.1 Restricciones de estado en la sincronización

El lote offline **no** es un mecanismo para saltarse el flujo de negocio. Se aplican estas restricciones, y su incumplimiento deja la comanda completa sin escribir (atomicidad por comanda):

| Operación | Campo | Valores permitidos | Valor prohibido ⇒ conflicto |
| :--- | :--- | :--- | :--- |
| **Crear** comanda | `orders[].status` | `OPEN`, `SENT` | `PREBILL`, `PAID`, `CANCELLED` ⇒ `VALIDATION_ERROR` `"Estado no permitido en creación offline: <CODE>"` |
| **Crear** ítem | `items[].status` | `PENDING`, `CANCELLED` | `PREPARING`, `READY`, `DELIVERED` ⇒ `INVALID_TRANSITION` `"Transición reservada al Módulo 4"` |
| **Actualizar** cabecera | `orders[].status` | Transiciones de §7.2 **según el rol autenticado** | Transición no permitida ⇒ `INVALID_TRANSITION`; comanda de otro mesonero ⇒ `CUSTODY_DENIED` |
| **Actualizar** ítem | `items[].status` | `DELIVERED`, `CANCELLED` (M3, §7.3) | `PREPARING`, `READY` ⇒ `INVALID_TRANSITION` `"Transición reservada al Módulo 4"` |

**Justificación:** un `waiter` offline podría declarar su comanda como `PAID` o marcar ítems como `READY`, saltándose RN-01 (consumo antes de cobro), la autorización de caja de M5 y las transiciones reservadas a `kitchen` en M4. El backend es la autoridad y rechaza esos estados aunque el cliente los envíe. La validación de rol usa el rol del **token autenticado**, nunca el `userId` del payload.

**Reglas de determinismo:**

1. Comparación estricta de instantes en UTC: `payload.updatedAt.isAfter(server.updatedAt)`.
2. **Empate ⇒ gana el servidor** (`payload.updatedAt == server.updatedAt` ⇒ conflicto `STALE`, sin escritura). Así el resultado no depende del orden de llegada ni del reloj del dispositivo.
3. La reejecución del mismo lote produce **el mismo resultado** (idempotencia): la primera vez aplica, las siguientes devuelven `STALE` con el estado del servidor.
4. Nunca se crean duplicados: `client_uuid` es `UNIQUE` y se consulta antes de insertar; una violación de unicidad se traduce en `409` de integridad y el cliente reintenta.
5. El estado aplicado se valida contra la matriz de transiciones (§7.2); una transición ilegal desde el estado del servidor produce conflicto `INVALID_TRANSITION` en lugar de sobrescribir.
6. El `updatedAt` del cliente **no se persiste**: al aplicar un cambio, `Auditable` sella `updated_at` con el reloj del servidor (UTC). El valor del cliente solo interviene en la comparación del paso 4.1/4.2. Consecuencia práctica: un reloj de dispositivo adelantado puede forzar una aplicación (LWW a su favor) una sola vez; a partir de ahí el `updatedAt` del servidor es posterior y los replays quedan en `STALE`. Se documenta como riesgo aceptado del modo offline (RNF-01) y se mitiga con la sincronización de reloj del dispositivo en la PWA (Fase 3.2).

### 6.4 Respuesta — `OrderSyncResponse`

```json
{
  "applied": ["8f14e45f-ceea-467f-a1c1-1b0c9d3f2a10"],
  "conflicts": [
    {
      "clientUuid": "2b3c4d5e-6f70-4819-9a2b-3c4d5e6f7081",
      "itemClientUuid": null,
      "type": "SERVER_NEWER",
      "message": "La comanda fue modificada en el servidor después del cambio local",
      "serverUpdatedAt": "2026-11-27T14:10:00Z"
    }
  ],
  "serverOrders": [ { "...OrderResponse..." } ],
  "stockAlerts": [
    { "orderClientUuid": "8f14e45f-...", "productId": 12, "productName": "Pasta Carbonara",
      "required": 2.0, "available": 1.0, "message": "Stock insuficiente: se aceptó la comanda offline" }
  ]
}
```

| Campo | Tipo | Semántica |
| :--- | :--- | :--- |
| `applied` | `string[]` | `clientUuid` de las comandas efectivamente creadas o actualizadas |
| `conflicts` | `object[]` | Conflictos detectados; una entrada por comanda o por ítem |
| `conflicts[].clientUuid` | `string` | Comanda afectada |
| `conflicts[].itemClientUuid` | `string \| null` | Ítem afectado, si aplica |
| `conflicts[].type` | `string` | `SERVER_NEWER` \| `STALE` \| `INVALID_TRANSITION` \| `VALIDATION_ERROR` \| `NOT_FOUND` \| `TABLE_OCCUPIED` \| `TABLE_NOT_AVAILABLE` \| `CUSTODY_DENIED` |
| `conflicts[].message` | `string` | Mensaje en español para mostrar al usuario |
| `conflicts[].serverUpdatedAt` | `string \| null` | `updatedAt` del servidor, para que el cliente decida |
| `serverOrders` | `OrderResponse[]` | Estado del servidor de **todas** las comandas cuyo `clientUuid` apareció en el lote |
| `stockAlerts` | `object[]` | Alertas RN-05 generadas por ítems aceptados sin stock suficiente |

**Catálogo de mensajes de conflicto:**

| `type` | Mensaje |
| :--- | :--- |
| `SERVER_NEWER` | `La comanda fue modificada en el servidor después del cambio local` |
| `STALE` | `El cambio local es idéntico o anterior al del servidor; no se aplicó` |
| `INVALID_TRANSITION` | `Transición de estado no permitida: <ORIGEN> → <DESTINO>` · `Transición reservada al Módulo 4` |
| `VALIDATION_ERROR` | `<mensaje de validación del campo>` · `Estado no permitido en creación offline: <CODE>` |
| `NOT_FOUND` | `Mesa, usuario o producto no encontrado` |
| `TABLE_OCCUPIED` | `La mesa ya tiene una comanda activa` |
| `TABLE_NOT_AVAILABLE` | `La mesa no está disponible: estado actual <CODE>` |
| `CUSTODY_DENIED` | `No tiene permiso para modificar esta comanda` |

### 6.5 RN-05 en modo offline

1. **Online (`POST /api/orders/{id}/items`):** si la disponibilidad dinámica falla ⇒ **409**, no se crea el ítem (RN-05, comportamiento estricto).
2. **Offline (`POST /api/orders/sync`):** el ítem **se acepta siempre**, se registra la comanda y se añade una entrada en `stockAlerts`. No se bloquea el lote.
3. M3 **no descuenta stock**: la deducción por receta corresponde a M4 (CH-M02-09, hoy pendiente). Por tanto el saldo negativo lo producirá M4; M3 solo deja la alerta y la evidencia (§11.9).
4. Los ítems aceptados con alerta quedan con `sync_status = SYNCED`; la alerta no se persiste como entidad propia en M3 (se recalcula con `stockAlerts` en cada respuesta).

### 6.6 Límites del lote

| Límite | Valor | Error al exceder |
| :--- | :--- | :--- |
| Comandas por lote | 50 | `400` `"El lote de sincronización excede el máximo de 50 comandas"` |
| Ítems por comanda | 200 | `400` `"La comanda excede el máximo de 200 ítems"` |
| Modificadores por ítem | 20 | `400` `"El ítem excede el máximo de 20 modificadores"` |
| Tamaño del cuerpo HTTP | 2 MB (configurable) | `400` |

Un lote vacío (`orders: []`) ⇒ `400` `"El lote de sincronización no puede estar vacío"`.

---

## 7. Reglas de transición de estados

### 7.1 Mesa (`TableStatus`)

| Origen | Destino | Disparador | ¿Manual? | Efecto |
| :--- | :--- | :--- | :---: | :--- |
| `AVAILABLE` | `RESERVED` | `PATCH /api/tables/{id}/status` | Sí | Marca reserva manual (`admin`/`waiter`; `cashier` → `403`, hardening RF-12) |
| `RESERVED` | `AVAILABLE` | `PATCH /api/tables/{id}/status` | Sí | Cancela la reserva manual (`admin`/`waiter`; `cashier` → `403`, hardening RF-12) |
| `AVAILABLE` | `OCCUPIED` | `POST /api/orders` | No | Apertura de comanda (RF-13) |
| `RESERVED` | `OCCUPIED` | `POST /api/orders` | No | **Prohibido** (RF-12 estricto, §11.4): primero debe pasar a `AVAILABLE` |
| `OCCUPIED` | `TO_BILL` | `PATCH /api/orders/{id}/status` → `PREBILL` | No | Precuenta (M5 lo reutilizará) |
| `TO_BILL` | `OCCUPIED` | `PATCH /api/orders/{id}/status` → `OPEN` | No | Reversión de precuenta |
| `TO_BILL` | `AVAILABLE` | `PATCH /api/orders/{id}/status` → `PAID`/`CANCELLED` | No | Cobro o anulación de la comanda |
| `OCCUPIED` | `AVAILABLE` | `PATCH /api/orders/{id}/status` → `CANCELLED`; `transfer`; `merge` | No | Liberación de la mesa |
| `OCCUPIED` / `TO_BILL` | `AVAILABLE` | `PATCH /api/tables/{id}/status` | Sí | Liberación tras el cobro (`admin`/`waiter`/`cashier`); **Prohibido** si existe comanda activa → `409` |

Transiciones inválidas → `409` `"Transición de estado no permitida: <ORIGEN> → <DESTINO>"`.
Mismo estado → `409` `"La mesa ya se encuentra en estado <CODE>"`.
Mesa inactiva → cualquier cambio ⇒ `409` `"La mesa está inactiva"`.

### 7.2 Comanda (`OrderStatus`)

| Origen | Destino | Roles autorizados | Requisitos |
| :--- | :--- | :--- | :--- |
| `OPEN` | `SENT` | `waiter` (custodio), `admin` | Debe tener al menos un ítem no anulado |
| `OPEN` | `PREBILL` | `cashier`, `admin` | RN-01 cumplida |
| `OPEN` | `CANCELLED` | `waiter` (custodio), `admin` | `reason` obligatorio |
| `SENT` | `PREBILL` | `cashier`, `admin` | RN-01 cumplida |
| `SENT` | `CANCELLED` | `waiter` (custodio), `admin` | `reason` obligatorio |
| `PREBILL` | `OPEN` | `cashier`, `admin` | Reversión de precuenta; libera la mesa a `OCCUPIED` |
| `PREBILL` | `PAID` | `cashier`, `admin` | RN-01 cumplida. En M5 se ejecutará dentro de la transacción de cobro |
| `PREBILL` | `CANCELLED` | `admin` | `reason` obligatorio |
| `PAID` | — | — | Estado terminal: cualquier cambio ⇒ `409` `"No se puede modificar una comanda cobrada"` |
| `CANCELLED` | — | — | Estado terminal: cualquier cambio ⇒ `409` `"No se puede modificar una comanda anulada"` |

**RN-01 (consumo antes de cobro):** `PREBILL` y `PAID` exigen que **ningún** ítem esté en `PENDING` o `PREPARING`. Si los hay ⇒ `409` `"No se puede generar la precuenta: existen ítems pendientes o en preparación"`. (En `PAID` el mensaje es `"No se puede cobrar: existen ítems pendientes o en preparación"`.)

**Efectos colaterales por transición:**

| Transición | Efecto en mesa |
| :--- | :--- |
| `OPEN→SENT` | `OCCUPIED` (sin cambio) |
| `→PREBILL` | `OCCUPIED` → `TO_BILL` |
| `PREBILL→OPEN` | `TO_BILL` → `OCCUPIED` |
| `→PAID` | `TO_BILL` → `AVAILABLE` |
| `→CANCELLED` | `AVAILABLE` |

### 7.3 Ítem (`ItemStatus`) — alcance M3

| Origen | Destino | Quién | Requisitos |
| :--- | :--- | :--- | :--- |
| `PENDING` | `CANCELLED` | `waiter` (custodio), `admin` | **Libre**: sin motivo ni autorización (RF-17) |
| `PREPARING` | `CANCELLED` | `admin` (autoriza) + `waiter` ejecuta | `reason` + `authorizedByUserId` (admin activo) + merma |
| `READY` | `CANCELLED` | `admin` + `waiter` | `reason` + `authorizedByUserId` + merma |
| `DELIVERED` | `CANCELLED` | `admin` | `reason` + `authorizedByUserId` (puede ser el mismo admin) + merma |
| `READY` | `DELIVERED` | `waiter` (custodio), `admin` | Entrega en sala |
| `PENDING` | `PREPARING` | `kitchen` (M4) | **Reservado**: en M3 ⇒ `409` `"Transición reservada al Módulo 4"` |
| `PREPARING` | `READY` | `kitchen` (M4) | **Reservado**: en M3 ⇒ `409` |
| `CANCELLED` | — | — | Terminal ⇒ `409` `"El ítem ya está anulado"` |

**Disminución de cantidad (`PATCH` con `quantity` menor):**

| Estado del ítem | Requisitos | Registro |
| :--- | :--- | :--- |
| `PENDING` | Ninguno (libre) | `quantity` reducida; sin merma |
| `PREPARING` / `READY` / `DELIVERED` | `reason` + `authorizedByUserId` admin activo | `quantity` reducida; `is_waste = true`; `waste_quantity += (cantidad anterior - nueva)`; `cancelled_at = ahora`; `cancelled_by_user_id`, `authorized_by_user_id`, `cancellation_reason` actualizados |

**Aumento de cantidad** (`quantity` mayor): siempre libre, sin autorización, en comanda editable. No genera merma.

### 7.4 Validación de estado en la entidad

* `@Enumerated(EnumType.STRING)` en `DiningTable`, `Order` y `OrderItem`.
* Los servicios comparan con el enum, **nunca** con literales de cadena (`"Abierta"`, `"OPEN"`), para que un cambio de código no rompa la lógica de forma silenciosa.
* El método `OrderService.applyStatusTransition(Order, OrderStatus, Integer userId, String role, String reason)` concentra la matriz de §7.2 y es el único punto donde se escribe `order.setStatus(...)`.
* Los ítems anulados no participan en `subtotal` ni en `itemsCount` (§4.5.5).

---

## 8. Cambios requeridos en `AuthService` y `DevDataSeeder`

### 8.1 `AuthService` (RF-05, CH-M01-05)

**Motivo:** hoy depende de `ComandaRepository` y de los literales `"Abierta"` / `"Enviada"`. Al eliminar la entidad legacy `Comanda`, la compilación se rompe y el conteo quedaría con estados inexistentes.

**Cambios exigidos:**

| Elemento | Antes | Después |
| :--- | :--- | :--- |
| Dependencia inyectada | `ComandaRepository comandaRepository` | `OrderRepository orderRepository` |
| Cálculo en `session(...)` | `findByMesoneroIdUsuarioAndEstadoComanda(...,"Abierta").size() + (...,"Enviada").size()` | `orderRepository.countByUserIdAndStatusIn(userId, List.of(OrderStatus.OPEN, OrderStatus.SENT))` |
| Cálculo en `canUserLogout(...)` | `countByMesoneroIdUsuarioAndEstadoComandaIn(userId, List.of("Abierta","Enviada"))` | `orderRepository.countByUserIdAndStatusIn(userId, List.of(OrderStatus.OPEN, OrderStatus.SENT))` |
| Contrato de respuesta | `SessionResponse(user, openOrders)` | **Sin cambios** (`openOrders` sigue siendo `long`) |
| Mensaje 409 | `"No se puede cerrar sesión: el usuario tiene N comandas abientes/Enviada(s)"` | `"No se puede cerrar sesión: el usuario tiene N comandas abiertas o enviadas"` |

**Notas:**

1. `openOrders` cuenta únicamente comandas `OPEN` y `SENT`; **no** cuenta `PREBILL` (la precuenta ya está en manos de caja), `PAID` ni `CANCELLED`.
2. El endpoint `GET /api/auth/session` y `POST /api/auth/logout` no cambian de ruta ni de forma de respuesta: el frontend de M1 no se ve afectado.
3. Se corrige de paso la errata `"abientes"` del mensaje actual (§11.10).
4. `AuthController` no requiere cambios.

### 8.2 `DevDataSeeder`

**Objetivo:** disponer de sectores y mesas de ejemplo para operar el módulo sin pasos manuales, de forma **idempotente** (reiniciar la aplicación no duplica datos).

**Datos mínimos exigidos:**

| Sector | Mesas |
| :--- | :--- |
| `Salón Principal` | `M-01` (4), `M-02` (4), `M-03` (2), `M-04` (6) |
| `Terraza` | `T-01` (4), `T-02` (2) |
| `VIP` | `V-01` (8) |

**Reglas de implementación:**

1. Se ejecuta en el mismo `CommandLineRunner` existente, **después** de crear el rol `admin` y el usuario `admin`.
2. Idempotencia por clave natural: `sectorRepository.findByName(nombre).orElseGet(() -> save(...))` y `tableRepository.findByNumberIdentifier(codigo).orElseGet(() -> save(...))`.
3. Todas las mesas se crean con `status = AVAILABLE`, `isActive = true` y la capacidad indicada.
4. No se crean comandas de ejemplo (evita bloquear mesas y romper RN-06 en desarrollo).
5. Log final: `DevDataSeeder: 3 sectores y 7 mesas de ejemplo listos`.
6. Si el usuario `waiter` de pruebas no existe, **opcionalmente** puede sembrarse (`mesonero / mesonero123`, rol `waiter`) para pruebas manuales; no es obligatorio y no debe duplicarse si ya existe.

### 8.3 `data.sql`

No requiere cambios para M3: la semilla de roles y del usuario `admin` sigue siendo válida. Las mesas se siembran en `DevDataSeeder` (Java) para poder usar los repositorios y respetar `Auditable`.

---

## 9. Plan de pruebas exigido a @qa

### 9.1 Pruebas de servicio (unitarias con Mockito, patrón de M2)

#### `SectorServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| S-01 | Listar sectores | Orden por nombre; `tablesCount` correcto |
| S-02 | Obtener sector inexistente | `ApiException` 404 `"Sector no encontrado"` |
| S-03 | Crear con nombre duplicado | 409 `"Ya existe un sector con ese nombre"` |
| S-04 | Crear con nombre en blanco | 400 (Bean Validation) |
| S-05 | Eliminar sector con mesas | 409 `"No se puede eliminar el sector: tiene mesas asociadas"` |
| S-06 | Eliminar sector sin mesas | Borra y devuelve `MessageResponse` |

#### `TableServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| T-01 | Filtros combinados `sectorId` + `status` + `isActive` | Solo mesas que cumplen los tres |
| T-02 | `activeOrderId` | `null` si no hay comanda activa; id si hay `OPEN`/`SENT` |
| T-03 | Crear mesa con identificador duplicado | 409 `"Ya existe una mesa con ese identificador"` |
| T-04 | Crear mesa con sector inexistente | 404 `"Sector no encontrado"` |
| T-05 | `DELETE` con comanda activa | 409 y la mesa sigue `isActive = true` |
| T-06 | `DELETE` sin comanda activa | `isActive = false` (soft delete), la fila permanece |
| T-07 | `PATCH status` `AVAILABLE→RESERVED` | 200, estado persistido |
| T-08 | `PATCH status` `OCCUPIED→AVAILABLE` con comanda activa | 409 |
| T-09 | `PATCH status` a estado inválido (`"foo"`) | 400 |
| T-10 | `PATCH status` sobre mesa inactiva | 409 `"La mesa está inactiva"` |

#### `OrderServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| O-01 | Apertura válida | Comanda `OPEN`, mesa `OCCUPIED`, `clientUuid` generado si falta |
| O-02 | Apertura con `clientUuid` existente | Replay: devuelve la comanda existente, **no** crea otra |
| O-03 | **RN-06**: mesa con comanda `OPEN`/`SENT` | 409 `"La mesa ya tiene una comanda activa"` |
| O-04 | **RF-12**: mesa `OCCUPIED` | 409 `"La mesa no está disponible: estado actual OCCUPIED"` |
| O-05 | **RF-12**: mesa `RESERVED` | 409 (no se abre sin pasar antes a `AVAILABLE`) |
| O-06 | Mesa inactiva | 409 `"La mesa está inactiva"` |
| O-07 | `waiter` abre a nombre de otro `userId` | 403 |
| O-08 | `admin` abre a nombre de otro `userId` | 201 con el `userId` indicado |
| O-09 | `GET /active` sin comanda | 404 `"No hay comanda activa para la mesa indicada"` |
| O-10 | **RN-04**: `waiter` ajeno añade ítem | 403 `"No tiene permiso para modificar esta comanda"` |
| O-11 | **RN-04**: `admin` añade ítem a comanda ajena | 201 |
| O-12 | Añadir ítem con `quantity = 0` | 400 |
| O-13 | Añadir ítem a comanda `PREBILL` | 409 `"La comanda no admite modificaciones en estado PREBILL"` |
| O-14 | Añadir ítem sin `unitPrice` | Se toma `product.basePrice` |
| O-15 | Añadir ítem copia `destinationArea` del producto | Snapshot correcto |
| O-16 | Añadir ítem con 3 modificadores | `lineTotal = quantity * (unitPrice + Σ costs)` |
| O-17 | **RN-05 online**: producto compuesto sin insumos | 409 `"Stock insuficiente para el producto <nombre>"` |
| O-18 | **RN-05 online**: producto simple con `stockCurrent = 0` | 409 |
| O-19 | Añadir ítem con `clientUuid` repetido en la misma comanda | 200 con el ítem existente (idempotente) |
| O-20 | **RF-17 libre**: anular ítem `PENDING` sin motivo | 200, `status = CANCELLED`, `isWaste = false` |
| O-21 | **RF-17 restringido**: anular ítem `PREPARING` sin `reason` | 400 |
| O-22 | **RF-17 restringido**: anular ítem `PREPARING` con `reason` y `authorizedByUserId` de un `waiter` | 400 `"La autorización debe corresponder a un administrador activo"` |
| O-23 | **RF-17 restringido**: anular ítem `PREPARING` con `reason` + admin activo | 200, `isWaste = true`, `wasteQuantity = quantity` |
| O-24 | Disminuir `quantity` de ítem `READY` | `quantity` reducida, `wasteQuantity` incrementado en la diferencia |
| O-25 | Aumentar `quantity` de ítem `READY` | Permitido sin autorización, sin merma |
| O-26 | Anular ítem ya `CANCELLED` | 409 `"El ítem ya está anulado"` |
| O-27 | `PATCH items` sin ningún campo | 400 `"Debe indicar al menos un campo a modificar"` |
| O-28 | **RN-01**: `OPEN→PREBILL` con ítem `PENDING` | 409 `"No se puede generar la precuenta: existen ítems pendientes o en preparación"` |
| O-29 | `OPEN→SENT` sin ítems | 409 (debe tener al menos un ítem no anulado) |
| O-30 | `OPEN→SENT` con ítems | 200, mesa sigue `OCCUPIED` |
| O-31 | `SENT→PREBILL` con todos los ítems `READY`/`DELIVERED`/`CANCELLED` | 200, mesa `TO_BILL` |
| O-32 | `PREBILL→OPEN` | 200, mesa `OCCUPIED` |
| O-33 | `PREBILL→PAID` | 200, mesa `AVAILABLE` |
| O-34 | `PAID→OPEN` | 409 `"No se puede modificar una comanda cobrada"` |
| O-35 | `CANCELLED→OPEN` | 409 `"No se puede modificar una comanda anulada"` |
| O-36 | `OPEN→CANCELLED` sin `reason` | 400 `"El motivo de anulación es obligatorio"` |
| O-37 | `cashier` intenta `OPEN→SENT` | 403 |
| O-38 | `waiter` intenta `OPEN→PREBILL` | 403 |
| O-39 | **Transfer** válido | Comanda en destino, destino `OCCUPIED`, origen `AVAILABLE` |
| O-40 | **Transfer** a mesa `OCCUPIED` | 409 `"La mesa destino no está disponible: estado actual OCCUPIED"` |
| O-41 | **Transfer** a la misma mesa | 400 |
| O-42 | **Transfer** con `targetUserId` por `waiter` | 403 |
| O-43 | **Merge** válido | Ítems consolidados, origen `CANCELLED`, mesa origen `AVAILABLE`, `dinersCount` sumado |
| O-44 | **Merge** consigo misma | 400 |
| O-45 | **Merge** con `clientUuid` de ítem duplicado | 409 `"Conflicto de ítems duplicados al fusionar"` |
| O-46 | **Merge** por `waiter` sin custodia del origen | 403 |
| O-47 | `subtotal` ignora ítems `CANCELLED` | Cálculo correcto |
| O-48 | Aislamiento transaccional en `merge`/`transfer` | Ante excepción, ni mesa ni comanda cambian (rollback) |
| O-49 | Replay con `clientUuid` existente de **otra mesa u otro usuario** | 409 `"El identificador offline ya pertenece a otra comanda"`; no se devuelve el recurso ajeno |

#### `OrderSyncServiceTest`

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| Y-01 | Lote con comanda nueva | `applied` contiene el `clientUuid`; comanda y ítems creados |
| Y-02 | **Idempotencia**: reenviar el mismo lote | `applied` vacío, `conflicts[0].type = STALE`, sin duplicados en BD |
| Y-03 | **Conflicto**: `payload.updatedAt` anterior al servidor | `SERVER_NEWER`, `serverOrders` con el estado del servidor, sin escritura |
| Y-04 | **Empate** de `updatedAt` | `STALE` y gana el servidor |
| Y-05 | `payload.updatedAt` posterior | Se aplica (LWW del cliente) |
| Y-06 | Ítem nuevo en payload sobre comanda existente | Se inserta; los ítems del servidor ausentes en el payload se conservan |
| Y-07 | `tableId` inexistente | `NOT_FOUND`, nada escrito para esa comanda |
| Y-08 | Mesa con comanda activa (creación) | `TABLE_OCCUPIED` |
| Y-09 | Transición ilegal en payload (`PAID→OPEN`) | `INVALID_TRANSITION` |
| Y-10 | `userId` de otro mesonero, rol `waiter` | `CUSTODY_DENIED` |
| Y-11 | Lote de 51 comandas | 400 `"El lote de sincronización excede el máximo de 50 comandas"` |
| Y-12 | Lote vacío | 400 `"El lote de sincronización no puede estar vacío"` |
| Y-13 | **RN-05 offline**: producto sin stock | Comanda aplicada + entrada en `stockAlerts`, sin bloqueo |
| Y-14 | Lote mixto (1 válida, 1 en conflicto) | La válida se aplica; la otra solo reporta conflicto (transacciones independientes) |
| Y-15 | `updatedAt` sin offset (`"2026-11-27T14:03:00"`) | Se interpreta como UTC y se normaliza |
| Y-16 | Modificadores en ítem sincronizado | Persistidos y devueltos en `serverOrders` |
| Y-17 | **Crear** comanda con `status = PAID` | `VALIDATION_ERROR` `"Estado no permitido en creación offline: PAID"`, sin escritura |
| Y-18 | **Crear** ítem con `status = READY` | `INVALID_TRANSITION` `"Transición reservada al Módulo 4"`, sin escritura de la comanda |
| Y-19 | `waiter` intenta `→PREBILL` por sync sobre comanda existente | `INVALID_TRANSITION` (o `CUSTODY_DENIED` si la comanda es ajena); el estado del servidor no cambia |

### 9.2 Pruebas de controlador (Mockito puro, patrón real del proyecto)

**Patrón obligatorio (igual que `ProductControllerTest` de M2):** JUnit 5 + Mockito puro con `@ExtendWith(MockitoExtension.class)`, `@Mock` del servicio y `@InjectMocks` del controlador. **No** se usa `@WebMvcTest`, ni `MockMvc`, ni `@WithMockUser`, ni filtros de seguridad: el controlador se instancia directamente y se invoca el método, verificando el **contrato a nivel de controlador** (valores devueltos, `ResponseEntity`, delegación de argumentos y propagación de `ApiException` con su `HttpStatus`).

```java
@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    @Mock private OrderService orderService;
    @Mock private UserRepository userRepository;
    @InjectMocks private OrderController controller;

    @Test
    void abrirComanda_devuelve201() {
        when(orderService.openOrder(any(), eq(3), eq("waiter"))).thenReturn(response);
        ResponseEntity<OrderResponse> result = controller.createOrder(request);
        assertEquals(HttpStatus.CREATED, result.getStatusCode());
    }
}
```

| Clase | Casos obligatorios |
| :--- | :--- |
| `SectorControllerTest` | `201` en POST, `200` en GET/PUT/DELETE; delegación correcta de `id` y `request`; propagación de `404` y `409` como `ApiException` con su estado |
| `TableControllerTest` | Paso correcto de los tres query params (`sectorId`, `status`, `isActive`); `201` en POST; `DELETE` devuelve `MessageResponse`; propagación de `409` con comanda activa; `PATCH status` delega `id` y estado |
| `OrderControllerTest` | `201` apertura y `200` replay; `409` mesa ocupada y `409` `clientUuid` ajeno; `409` stock insuficiente; `404` en `/active` sin comanda; `201`/`200` ítems; `200` anulación; `400` motivo faltante; verificación de que el `userId` se resuelve del `SecurityContext` y no del cuerpo |
| `OrderSyncControllerTest` | `200` con estructura `applied/conflicts/serverOrders/stockAlerts`; `400` lote vacío y lote > 50; verificación de que un conflicto de negocio **no** se traduce en `500` |
| `AuthControllerTest` (regresión) | `GET /api/auth/session` devuelve `openOrders` contando `OPEN`+`SENT`; `POST /api/auth/logout` con comanda `OPEN` ⇒ `ApiException` 409; sin comandas ⇒ 200 |

**Formato de aserción:** comparación de objetos/estado (`assertEquals`, `assertThrows`) y `verify(...)` sobre las llamadas al servicio. No se usa `jsonPath` porque no hay `MockMvc`.

**RBAC:** la verificación de `@PreAuthorize` (403 por rol) **no** se prueba aquí; es responsabilidad de la auditoría de `@security` y de la matriz de §5, ya que sin contexto de seguridad las anotaciones no se evalúan. La denegación por **custodia** (RN-04), que vive en el servicio, sí se prueba en §9.1 (O-10, O-11).

### 9.3 Pruebas de integración (contexto Spring + H2 en memoria)

| # | Caso | Resultado esperado |
| :--- | :--- | :--- |
| I-01 | Arranque del contexto con las 5 entidades nuevas | `ddl-auto=update` crea `"tables"` citada y no colisiona con `INFORMATION_SCHEMA` |
| I-02 | `DevDataSeeder` ejecutado dos veces | 3 sectores y 7 mesas, sin duplicados |
| I-03 | Eliminar producto referenciado por `order_items` | `DataIntegrityViolationException` → 409 |
| I-04 | Eliminar comanda con ítems (prueba de repositorio) | `ON DELETE CASCADE` borra ítems y modificadores |
| I-05 | `client_uuid` duplicado a nivel BD | Restricción `UNIQUE` se cumple (violación → 409) |
| I-06 | `updated_at` de una comanda tras `PATCH` | Estrictamente mayor que el anterior y en UTC |

### 9.4 Criterios de cierre de la fase

1. `mvn test` en verde, con las 106 pruebas previas **sin regresiones** (en especial `AuthService` y cualquier prueba que use `ComandaRepository`).
2. Cobertura de las 8 filas de §1.2 con al menos una prueba por endpoint.
3. `403` por custodia, `409` por mesa ocupada, `409` por stock insuficiente, idempotencia y conflictos de sync **obligatoriamente** probados (son los cinco riesgos señalados por el usuario).
4. Sin dependencias externas nuevas ni llamadas a CDN (`AGENTS.md`).

---

## 10. Checklist de avance backend

### 10.1 Modelo y enumeraciones

- [ ] Crear `model/enums/{TableStatus,OrderStatus,ItemStatus}` con `@JsonValue`, `@JsonCreator` estricto y `getLabel()`.
- [ ] Crear `model/Sector` (`sectors`) extendiendo `Auditable`.
- [ ] Crear `model/DiningTable` mapeada a `` `tables` `` (identificador citado) extendiendo `Auditable`.
- [ ] Crear `model/CustomerOrder` (`orders`) con `client_uuid` UUID `UNIQUE` y FKs RESTRICT. **No** nombrarla `Order` (§11.16).
- [ ] Crear `model/OrderItem` (`order_items`) con columnas de anulación/merma y `UNIQUE (order_id, client_uuid)`.
- [ ] Crear `model/ItemModifier` (`item_modifiers`) con FK CASCADE.
- [ ] Crear `SectorRepository`, `DiningTableRepository`, `CustomerOrderRepository`, `OrderItemRepository`, `ItemModifierRepository`.
- [ ] Verificar en H2 que la tabla se crea como `"tables"` y que `SELECT * FROM "tables"` funciona.

### 10.2 Sectores y mesas

- [ ] `SectorService` + `SectorController` (`GET`, `GET/{id}`, `POST`, `PUT/{id}`, `DELETE/{id}`).
- [ ] `TableService` + `TableController` (`GET` con filtros, `GET/{id}`, `POST`, `PUT/{id}`, `DELETE/{id}` soft delete, `PATCH/{id}/status`).
- [ ] Validación de unicidad de `name` y `numberIdentifier` con mensajes en español.
- [ ] `403` para roles no autorizados vía `@PreAuthorize` con `ROLE_*`.

### 10.3 Comandas

- [ ] `OrderService.openOrder` con bloqueo pesimista y RN-06 / RF-12, incluido el replay seguro (`clientUuid` de otra mesa/usuario ⇒ 409).
- [ ] `OrderService.assertCustody(CustomerOrder order, Integer userId, String role)` (RN-04) reutilizado en todas las mutaciones.
- [ ] `OrderService.addItem` con snapshot de precio/área y RN-05 online.
- [ ] `OrderService.updateItem` (cantidad, notas, modificadores, `DELIVERED`, `CANCELLED`) con RF-17.
- [ ] `OrderService.cancelItem` (DELETE) con motivo/autorización/merma.
- [ ] `OrderService.applyStatusTransition` con la matriz de §7.2 y RN-01.
- [ ] `OrderService.transferOrder` y `mergeOrders` con liberación de mesa origen.
- [ ] `OrderController` con los 9 endpoints de §4.4, §4.6 y §4.7.
- [ ] Totales calculados (`subtotal`, `itemsCount`, `lineTotal`) y `statusLabel` en todas las respuestas.

### 10.4 Sincronización

- [ ] `OrderSyncService.sync(OrderSyncRequest, Integer userId, String role)`.
- [ ] Restricciones de estado en creación (§6.3.1): `OPEN`/`SENT` en cabecera, `PENDING`/`CANCELLED` en ítems.
- [ ] Validación de transiciones de actualización contra §7.2/§7.3 **con el rol autenticado**.
- [ ] Idempotencia por `client_uuid` (comanda e ítem) y upsert por `(orderId, clientUuid)`.
- [ ] Resolución por `updatedAt` con empate a favor del servidor.
- [ ] `applied`, `conflicts`, `serverOrders`, `stockAlerts` en la respuesta.
- [ ] Límites 50/200/20 con `400` y mensajes en español.
- [ ] `RN-05` offline: aceptar y alertar, sin bloquear.

### 10.5 Integración con módulos existentes

- [ ] Eliminar las 9 clases legacy listadas en §2.10.
- [ ] Migrar `AuthService` a `CustomerOrderRepository` (`OPEN` + `SENT`) y corregir el mensaje 409.
- [ ] Ajustar `FacturaVenta` / `FacturaVentaRepository` al tipo `Order` (§11.1) **sin** implementar lógica de M5.
- [ ] Ampliar `DevDataSeeder` con 3 sectores y 7 mesas idempotentes.
- [ ] Añadir `ApiException.forbidden(String)`.

### 10.6 Calidad

- [ ] `SectorServiceTest`, `TableServiceTest`, `OrderServiceTest`, `OrderSyncServiceTest`.
- [ ] `SectorControllerTest`, `TableControllerTest`, `OrderControllerTest`, `OrderSyncControllerTest`.
- [ ] Regresión de `AuthService` y de las 106 pruebas existentes.
- [ ] Revisión de `@auditor` (arquitectura y estándares) y `@security` (autorización y datos personales).

---

## 11. Decisiones y desviaciones

Cada punto resuelve una contradicción o vacío detectado entre los documentos existentes y el código real.

### 11.1 Eliminación de entidades legacy y dependencia de `FacturaVenta` (M5)

**Contradicción:** la decisión ratificada ordena eliminar `Comanda`, `DetalleComanda`, `ComandaMesa`, `Mesa` y sus repositorios, y a la vez «no tocar `FacturaVenta`/`PagoFactura`». Pero `FacturaVenta` declara `@OneToOne private Comanda comanda;` y `FacturaVentaRepository` declara `findByComandaIdComanda(Integer)`. Al borrar `Comanda`, **el backend no compila**.

**Resolución (cirugía mínima, sin lógica de M5):**

1. En `FacturaVenta`, cambiar el tipo del atributo de `Comanda` a `Order`, **conservando el nombre de columna** `id_comanda` y la unicidad, para no alterar el esquema físico:
   ```java
   @OneToOne(fetch = FetchType.LAZY)
   @JoinColumn(name = "id_comanda", nullable = false, unique = true)
   private Order order;
   ```
   (Se renombra el atributo a `order`; si se prefiere conservar `comanda`, el mapeo es igualmente válido. Lo relevante es el **tipo**.)
2. En `FacturaVentaRepository`, cambiar `findByComandaIdComanda` por `findByOrderId`.
3. **No** se implementa nada más de M5: ni cálculo de IGTF, ni correlativos, ni precuenta fiscal. `PagoFactura` no se modifica (no referencia `Comanda`).

**Justificación:** la alternativa (mantener `Comanda` como entidad zombi) perpetúa dos modelos de datos paralelos para la misma realidad y viola el diccionario §5. La cirugía descrita es de compilación, no funcional, y deja M5 intacto en alcance.

**Acción requerida:** `@supervisor` debe confirmar esta excepción mínima a la regla «no tocar M5» antes de que `@backend` la ejecute.

### 11.2 `tables` es identificador reservado

**Contradicción:** el diccionario §5.2 fija el nombre `tables`, que colisiona con `INFORMATION_SCHEMA.TABLES` en H2.

**Resolución:** mapear con identificador citado (`` `tables` `` en la anotación → `"tables"` en el SQL). Detalle en §2.2. No se renombra la tabla porque el diccionario es la fuente de verdad.

### 11.3 `sectors` hereda campos de auditoría

**Vacío:** el diccionario §5.1 define `sectors` solo con `id` y `name`.

**Resolución:** `Sector` extiende `Auditable` (`created_at`, `updated_at`, `sync_status`) por uniformidad con CH-M01-02 y con el resto de entidades del proyecto. No se añade `is_active` (no está en el diccionario) ⇒ `DELETE` es físico (§4.2.5).

### 11.4 RF-12 se interpreta de forma estricta: `RESERVED` no abre comanda

**Ambigüedad:** RF-12 ordena «bloqueo de apertura a mesas no disponibles», pero operativamente un cliente con reserva debería poder ocupar su mesa.

**Resolución:** como las reservas están **fuera de alcance** (§11.11), no existe forma de validar que quien abre la mesa es el titular de la reserva. Se adopta la lectura estricta: **solo `AVAILABLE` abre comanda**. Para ocupar una mesa reservada, el mesonero debe primero `PATCH /api/tables/{id}/status` a `AVAILABLE`. Se documenta como pendiente para la fase de reservas.

### 11.5 RN-06 no se implementa como restricción DDL

**Limitación técnica:** H2 no soporta índices únicos parciales (`WHERE status IN ('OPEN','SENT')`), y un `UNIQUE (table_id)` total impediría el histórico de comandas por mesa.

**Resolución:** RN-06 se garantiza en `OrderService` con `existsByTableIdAndStatusIn` + `@Lock(PESSIMISTIC_WRITE)` sobre la fila de la mesa dentro de la misma transacción. Es determinista y suficiente para una única instancia de backend (despliegue LAN). Se documenta para que, si en el futuro se migra a PostgreSQL, se añada el índice parcial.

### 11.6 Columnas de anulación y merma en `order_items`

**Vacío:** RF-17 exige motivo, autorización del administrador y registro de merma, pero el diccionario §5.4 no tiene dónde guardarlos.

**Resolución:** se añaden seis columnas (§2.6): `cancelled_by_user_id`, `authorized_by_user_id`, `cancellation_reason`, `cancelled_at`, `is_waste`, `waste_quantity`.

**Limitación declarada:** al no existir aún deducción de stock (CH-M02-09 pendiente, §11.9), la merma **no** puede materializarse como fila en `inventory_adjustments` (requiere `supply_id` y cantidades por insumo de la receta). M3 registra la evidencia en el ítem y **M4** la convertirá en ajustes negativos con motivo `Merma`. Si se requiriera trazabilidad de múltiples disminuciones sucesivas sobre el mismo ítem, M4 deberá añadir la tabla `order_item_cancellations`; en M3 se conserva el último evento más el acumulado `waste_quantity`.

### 11.7 `destination_area` permanece como `String`

**Decisión:** no se introduce un enum para `Cocina`/`Barra` porque `Product.destinationArea` ya es `String` en M2 y el contrato §2 lo expone así. Introducir un enum solo en M3 crearía dos representaciones del mismo dato. La parametrización formal de áreas es CH-M04-01 (M4).

### 11.8 Semántica de `sync_status` en M3

**Ambigüedad:** `Auditable` documenta `PENDING`, `SYNCED`, `CONFLICT`, pero siempre inicializa en `PENDING`, incluso para registros creados online.

**Resolución:** `sync_status` describe el estado del registro **en el servidor** respecto al cliente. En M3:

| Origen | `sync_status` asignado |
| :--- | :--- |
| Alta/edición vía API online | `SYNCED` |
| Comanda aceptada vía `POST /api/orders/sync` | `SYNCED` |
| Conflicto detectado en sync | El registro del servidor **no cambia**; el conflicto se reporta en la respuesta |

No se modifica `Auditable` (para no romper M1/M2); los servicios de M3 asignan el valor explícitamente. `CONFLICT` queda reservado para la reconciliación de M6.

### 11.9 Deducción de stock diferida a M4

**Contradicción aparente:** RN-05 habla de «no se permite vender si el inventario no cubre la receta», lo que sugiere descontar al vender; CH-M02-09 (deducción al pasar a `PREPARING`) sigue **pendiente**.

**Resolución:** M3 **valida** disponibilidad (online, bloqueante) y **alerta** (offline, no bloqueante), pero **no descuenta** stock. La deducción pertenece a M4/CH-M02-09 y es la que puede producir saldos negativos transitorios. Consecuencia: el saldo negativo mencionado en RN-05 se materializará en M4; M3 deja la evidencia (`stockAlerts`) y el ítem aceptado.

### 11.10 Errata en el mensaje de `AuthService`

El mensaje actual dice `"comandas abientes/Enviada(s)"`. Se corrige a `"comandas abiertas o enviadas"` (§8.1). Es un cambio de texto visible en la API; se documenta para que `@qa` actualice la aserción si existe.

### 11.11 Reservas fuera de alcance

La tabla `reservations` del diccionario §2.4 **no** se implementa en esta fase. Solo se permite marcar una mesa como `RESERVED` manualmente (`PATCH /api/tables/{id}/status`). Queda pendiente: CRUD de reservas, validación de vigencia, conversión reserva→comanda y liberación automática por tiempo. Se registrará como ítem de una fase posterior, sin crear RF nuevos.

### 11.12 Estados en inglés frente al diccionario en español

**Contradicción:** el diccionario §5.2–§5.4 define los defaults y valores de estado en español (`'Disponible'`, `'Abierta'`, `'Pendiente'`).

**Resolución (ratificada por el usuario):** la base de datos y el JSON usan códigos en inglés; el diccionario se actualiza (§12) con una nota de equivalencia y una columna de etiqueta. No queda ninguna capa que persista español.

### 11.13 `DELETE /api/tables/{id}` es soft delete; `DELETE /api/sectors/{id}` es físico

**Justificación:** las mesas son referenciadas por comandas históricas (`ON DELETE RESTRICT`), por lo que el borrado físico rompería la integridad y la trazabilidad. Los sectores no tienen `is_active` en el diccionario y solo se pueden borrar si no tienen mesas, de modo que el borrado físico es seguro.

### 11.14 Observaciones detectadas (no bloqueantes, para `@auditor`)

1. `data.sql` inserta `sync_status = 'ACTIVE'`, valor fuera del conjunto documentado en `Auditable` (`PENDING`/`SYNCED`/`CONFLICT`). Conviene normalizarlo.
2. `ProductRepository.findByIsCompositeAndIsActiveTrue(Boolean isComposite, Boolean isActive)` recibe dos parámetros pero el nombre derivado solo usa uno; el método no se invoca hoy. Candidato a limpieza en M2.
3. `SecurityConfig` lista métodos CORS sin `PATCH`, que M3 necesita. **Acción requerida:** añadir `"PATCH"` a `configuration.setAllowedMethods(...)` (§11.15).

### 11.15 CORS debe admitir `PATCH`

`PATCH /api/tables/{id}/status`, `PATCH /api/orders/{id}/status` y `PATCH /api/orders/{id}/items/{itemId}` fallarían en el preflight desde la PWA. Se debe añadir `PATCH` a `allowedMethods` en `SecurityConfig`. No se amplía el alcance: es un ajuste obligatorio para que los endpoints de §4 sean utilizables.

---

## 12. Documentos actualizados

| Documento | Cambio aplicado |
| :--- | :--- |
| `docs/specs/MODULO3_BACKEND_SPEC.md` | **Nuevo.** Este documento |
| `docs/specs/diccionario_datos.md` | §5.2, §5.3, §5.4: defaults y valores de estado en inglés con nota de equivalencia español; §5.4: columnas nuevas de anulación/merma y `client_uuid`; §5.2: nota del identificador citado `"tables"`; §7: RN-01/RN-06 redactadas con códigos |
| `docs/specs/FRONTEND_BACKEND_CONTRACT.md` | §2: propiedades `camelCase` de M3 (`status` en inglés, `statusLabel`, `clientUuid`, `sectorId`, `tableId`, `dinersCount`, `unitPrice`, `lineTotal`, `additionalCost`, `subtotal`, `syncStatus`); nueva §6 con el resumen de endpoints de M3 |
| `docs/specs/checklist.md` | Módulo 3: nota de estado «Fase 3.1 backend especificada / frontend pendiente» con enlace a este documento. Las casillas **no** se marcan hasta cerrar la fase completa |
| `docs/specs/plan_desarrollo.md` | Módulo 3: nota de alcance de la Fase 3.1 (solo backend) y remisión a este documento |
| `docs/specs/especificacion_general.md` | §2.4: nota de implementación que remite a la equivalencia de estados (`diccionario_datos.md` §5.6) y aclara que `reservations` queda fuera de la Fase 3.1 |

---

## 13. Resumen del contrato resultante

| Método | Ruta | Rol mínimo | Propósito |
| :--- | :--- | :--- | :--- |
| GET | `/api/sectors` | autenticado | Listar sectores |
| GET | `/api/sectors/{id}` | autenticado | Obtener sector |
| POST | `/api/sectors` | `admin` | Crear sector |
| PUT | `/api/sectors/{id}` | `admin` | Actualizar sector |
| DELETE | `/api/sectors/{id}` | `admin` | Borrar sector (409 si tiene mesas) |
| GET | `/api/tables` | autenticado | Listar mesas (`sectorId`, `status`, `isActive`) |
| GET | `/api/tables/{id}` | autenticado | Obtener mesa |
| POST | `/api/tables` | `admin` | Crear mesa |
| PUT | `/api/tables/{id}` | `admin` | Actualizar mesa |
| DELETE | `/api/tables/{id}` | `admin` | Desactivar mesa (soft delete) |
| PATCH | `/api/tables/{id}/status` | `admin`/`waiter`/`cashier` | Cambiar estado de mesa (`cashier`: solo liberación → `AVAILABLE`, hardening RF-12) |
| POST | `/api/orders` | `admin`/`waiter` | Abrir comanda (RF-13, RN-06, RF-12) |
| GET | `/api/orders` | autenticado | Listar comandas (`status`, `tableId`, `userId`) |
| GET | `/api/orders/{id}` | autenticado | Obtener comanda con ítems |
| GET | `/api/orders/active` | autenticado | Comanda activa por `tableId` |
| PATCH | `/api/orders/{id}/status` | `admin`/`waiter`/`cashier` | Transición de estado de comanda |
| POST | `/api/orders/{id}/items` | `admin`/`waiter` | Añadir ítem (RN-04, RN-05) |
| PATCH | `/api/orders/{id}/items/{itemId}` | `admin`/`waiter` | Modificar/disminuir/anular ítem (RF-17) |
| DELETE | `/api/orders/{id}/items/{itemId}` | `admin`/`waiter` | Anular ítem con motivo/autorización |
| POST | `/api/orders/{id}/transfer` | `admin`/`waiter` | Trasladar comanda de mesa |
| POST | `/api/orders/{id}/merge` | `admin`/`waiter` | Fusionar comandas |
| POST | `/api/orders/sync` | `admin`/`waiter` | Sincronizar lote offline (idempotente) |

