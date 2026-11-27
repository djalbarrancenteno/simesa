# Diccionario de Datos del Sistema PWA de Restaurantes (SIMESA)

**Estándar de Referencia:** IEEE 830 / IEEE 1016 / ISO/IEC/IEEE 29148  
**Versión:** 1.3  
**Fecha:** Noviembre 2026  
**Documento Base:** Especificación Técnica Consolidada (`docs/specs/especificacion_general.md`), Plan de Desarrollo (`docs/specs/plan_desarrollo.md`), Especificación de Backend del Módulo 3 (`docs/specs/MODULO3_BACKEND_SPEC.md`) y Especificación de Backend del Módulo 4 (`docs/specs/MODULO4_BACKEND_SPEC.md`).

> **Cambios de la versión 1.1 (Módulo 3):** los estados de `tables`, `orders` y `order_items` se persisten como **códigos en inglés en mayúsculas** (con equivalencia en español documentada en §5.6); `orders` incorpora `client_uuid`; `order_items` incorpora `client_uuid` y las columnas de anulación/merma exigidas por RF-17; se documenta el tratamiento del identificador reservado `tables`.

> **Cambios de la versión 1.2 (Módulo 4):** nuevas tablas `preparation_areas` (§5.7) y `supply_reservations` (§5.8); nuevas columnas `categories.destination_area` (§3.1) y `orders.sent_at` (§5.3); las áreas de preparación se referencian **por nombre** (String) desde categorías, productos e ítems, sin FK (§5.7).

> **Cambios de la versión 1.3 (Módulo 7):** nueva tabla `reservations` (§8.1) con la enumeración `ReservationStatus` (códigos en inglés, patrón §5.6); el alcance diferido del Módulo 3 para reservas formales queda cerrado (ver §7).

---

## 1. Introducción y Convenciones Generales

El presente **Diccionario de Datos** especifica formalmente la arquitectura relacional, entidades, tablas, columnas, tipos de datos SQL, atributos, claves primarias (PK), claves foráneas (FK), relaciones de integridad referencial y restricciones de negocio del sistema **SIMESA (Sistema Integral de Mesas, Salón y Almacén)**.

### 1.1 Convenciones de Nomenclatura
- **Nombres de Tablas:** Sustantivos en plural, en minúsculas y escritos en inglés (ej. `users`, `orders`).
- **Nombres de Columnas:** Minúsculas con separación por guiones bajos (*snake_case*), en inglés (ej. `created_at`, `unit_price`).
- **Tipos de Datos SQL:** Estándar compatible con motores relacionales modernos (PostgreSQL / SQLite).
- **Idioma de Descripciones:** Todo el contenido explicativo, propósitos, reglas y descripciones funcionales se redacta estrictamente en **español**, conforme a las reglas globales del proyecto.

---

## 2. Módulo 1: Autenticación y Seguridad

### 2.1 Tabla `roles`
- **Propósito:** Almacena los perfiles de control de acceso basados en roles (RBAC) del sistema (Administrador, Mesonero, Cocina/Barra, Cajero).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del rol.
  - `name`: `VARCHAR(50)` | **NOT NULL, UNIQUE** | Nombre técnico del rol (ej. `admin`, `waiter`, `kitchen`, `cashier`).
  - `description`: `VARCHAR(255)` | **NULL** | Descripción detallada de las atribuciones operativas del rol en español.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de creación del registro.

### 2.2 Tabla `users`
- **Propósito:** Almacena la credencial y perfil de cada usuario operador del sistema SIMESA.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del usuario.
  - `username`: `VARCHAR(50)` | **NOT NULL, UNIQUE** | Nombre de usuario único para inicio de sesión en el sistema.
  - `password_hash`: `VARCHAR(255)` | **NOT NULL** | Hash criptográfico de la contraseña utilizando el algoritmo `bcrypt` o `Argon2` (RNF-04).
  - `full_name`: `VARCHAR(150)` | **NOT NULL** | Nombre y apellido completo del operador.
  - `role_id`: `INTEGER` | **FK, NOT NULL** | Clave foránea referenciada a `roles(id)`.
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Indicador de estado operativo del usuario (`TRUE` activo, `FALSE` suspendido).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de registro.
- **Relaciones (FK):**
  - `role_id` → `roles(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 2.3 Tabla `terminals`
- **Propósito:** Registra y autoriza los terminales físicos o dispositivos (tablets, PCs, KDS) que operan en las diferentes áreas del restaurante.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del terminal.
  - `code`: `VARCHAR(50)` | **NOT NULL, UNIQUE** | Código único o serial de identificación del dispositivo.
  - `name`: `VARCHAR(100)` | **NOT NULL** | Nombre descriptivo del terminal (ej. `Tablet Salón 01`, `KDS Cocina Principal`).
  - `area_type`: `VARCHAR(30)` | **NOT NULL** | Área operativa asignada (`Sala`, `Cocina`, `Barra`, `Caja`).
  - `is_authorized`: `BOOLEAN` | **NOT NULL, DEFAULT FALSE** | Estado de autorización para operar transacciones en el sistema.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Fecha y hora UTC de registro del terminal.

---

## 3. Módulo 2: Catálogo, Menú y Precios

### 3.1 Tabla `categories`
- **Propósito:** Agrupa lógicamente los productos del menú para su visualización en comandas y reportes (ej. Entradas, Platos Fuertes, Bebidas, Postres).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la categoría.
  - `name`: `VARCHAR(100)` | **NOT NULL, UNIQUE** | Nombre comercial de la categoría.
  - `description`: `VARCHAR(255)` | **NULL** | Descripción opcional de la categoría.
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Estado de visibilidad en el menú (`TRUE` visible, `FALSE` oculto).
  - `destination_area`: `VARCHAR(30)` | **NULL** | Área de preparación de despacho asociada (RF-18, Módulo 4). `NULL` = sin área asignada: los productos de la categoría caen al default `Cocina`. Sirve de valor por defecto del producto cuando la petición no trae `destinationArea` (cadena request → categoría → `Cocina`). Se almacena como cadena libre: **no** se valida contra `preparation_areas` ni existe FK (referencia por nombre, `MODULO4_BACKEND_SPEC.md §11.2/§11.3`).

### 3.2 Tabla `products`
- **Propósito:** Almacena el catálogo de artículos ofertados a los comensales, diferenciando productos simples y compuestos (recetas).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del producto.
  - `category_id`: `INTEGER` | **FK, NOT NULL** | Clave foránea referenciada a `categories(id)`.
  - `name`: `VARCHAR(150)` | **NOT NULL** | Nombre comercial del producto en el menú.
  - `description`: `TEXT` | **NULL** | Descripción de ingredientes o detalles del plato.
  - `base_price`: `DECIMAL(12,2)` | **NOT NULL** | Precio base de venta en moneda base (LCU).
  - `is_composite`: `BOOLEAN` | **NOT NULL, DEFAULT FALSE** | Indica si el producto requiere receta de insumos (`TRUE` es compuesto con receta, `FALSE` es simple).
  - `stock_current`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Existencia actual en inventario directo (aplicable solo a productos simples de venta directa).
  - `destination_area`: `VARCHAR(30)` | **NOT NULL, DEFAULT 'Cocina'` | Área de despacho KDS asignada (`Cocina`, `Barra`).
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Estado de oferta activa en el menú.
- **Relaciones (FK):**
  - `category_id` → `categories(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 3.3 Tabla `recipes`
- **Propósito:** Define la estructura de escandallo o insumos requeridos (materias primas) para la preparación de un producto compuesto.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la línea de receta.
  - `product_id`: `INTEGER` | **FK, NOT NULL** | Producto compuesto asociado (`products.id` donde `is_composite = TRUE`).
  - `supply_id`: `INTEGER` | **FK, NOT NULL** | Insumo de materia prima requerido (`supplies.id`).
  - `quantity`: `DECIMAL(12,4)` | **NOT NULL** | Cantidad requerida del insumo expresada en la unidad base del mismo.
- **Relaciones (FK):**
  - `product_id` → `products(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`
  - `supply_id` → `supplies(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 3.4 Tabla `promotions`
- **Propósito:** Almacena la configuración de tarifas promocionales y descuentos programables por rangos de fecha, días y horas (RF-10).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la promoción.
  - `name`: `VARCHAR(100)` | **NOT NULL** | Nombre descriptivo de la promoción (ej. `Happy Hour Cervecero`).
  - `target_type`: `VARCHAR(30)` | **NOT NULL** | Nivel de aplicación (`product` o `category`).
  - `target_id`: `INTEGER` | **NOT NULL** | ID del producto o categoría al que aplica la promoción.
  - `discount_type`: `VARCHAR(20)` | **NOT NULL** | Tipo de descuento (`percentage` o `fixed_amount`).
  - `discount_value`: `DECIMAL(12,2)` | **NOT NULL** | Valor numérico del descuento (porcentaje o monto fijo).
  - `start_date`: `DATE` | **NOT NULL** | Fecha de inicio de vigencia de la promoción.
  - `end_date`: `DATE` | **NOT NULL** | Fecha de culminación de vigencia de la promoción.
  - `days_of_week`: `VARCHAR(20)` | **NOT NULL** | Días de la semana permitidos (ej. `1,2,3,4,5` para lunes a viernes).
  - `time_start`: `TIME` | **NOT NULL** | Hora de inicio diaria de validez.
  - `time_end`: `TIME` | **NOT NULL** | Hora de culminación diaria de validez.
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Estado de activación general.

---

## 4. Módulo 3 y Módulo 6: Inventario, Compras y Proveedores

### 4.1 Tabla `supplies`
- **Propósito:** Catálogo maestro de materias primas e insumos utilizados para la elaboración de recetas o control directo de almacén.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del insumo.
  - `code`: `VARCHAR(50)` | **NOT NULL, UNIQUE** | Código SKU o referencia interna del insumo.
  - `name`: `VARCHAR(150)` | **NOT NULL** | Nombre descriptivo del insumo (ej. `Pechuga de Pollo`, `Harina de Maíz`).
  - `unit_base`: `VARCHAR(20)` | **NOT NULL** | Unidad base de consumo interno y deducción en receta (`g`, `ml`, `und`).
  - `unit_purchase`: `VARCHAR(20)` | **NOT NULL** | Unidad de adquisición comercial en compras (`kg`, `litros`, `saco`, `bulto`).
  - `conversion_factor`: `DECIMAL(12,4)` | **NOT NULL, DEFAULT 1.0000** | Factor multiplicador para convertir 1 unidad de compra a unidades base (ej. 1 kg = 1000 g, factor = 1000).
  - `unit_cost`: `DECIMAL(12,4)` | **NOT NULL, DEFAULT 0.0000** | Costo promedio ponderado actual por unidad base.
  - `stock_current`: `DECIMAL(12,4)` | **NOT NULL, DEFAULT 0.0000** | Existencia actual acumulada expresada en unidades base.
  - `min_stock`: `DECIMAL(12,4)` | **NOT NULL, DEFAULT 0.0000** | Stock mínimo de seguridad para generación de alertas de quiebre.

### 4.2 Tabla `suppliers`
- **Propósito:** Directorio de proveedores comerciales de materias primas y bienes operativos del restaurante.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del proveedor.
  - `tax_id`: `VARCHAR(30)` | **NOT NULL, UNIQUE** | Número de identificación fiscal (RIF / Cédula / NIT).
  - `name`: `VARCHAR(150)` | **NOT NULL** | Razón social o nombre comercial del proveedor.
  - `phone`: `VARCHAR(50)` | **NULL** | Número telefónico de contacto.
  - `email`: `VARCHAR(100)` | **NULL** | Correo electrónico corporativo.
  - `address`: `TEXT` | **NULL** | Dirección física de ubicación.
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Estado comercial con el proveedor.

### 4.3 Tabla `purchase_invoices`
- **Propósito:** Cabecera de facturas de compra emitidas por proveedores, utilizada para el ingreso formal de inventario y recálculo de costos.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la factura de compra.
  - `supplier_id`: `INTEGER` | **FK, NOT NULL** | Proveedor emisor (`suppliers.id`).
  - `invoice_number`: `VARCHAR(50)` | **NOT NULL** | Número de factura fiscal del proveedor.
  - `emission_date`: `DATE` | **NOT NULL** | Fecha de emisión de la factura de compra.
  - `total_amount`: `DECIMAL(12,2)` | **NOT NULL** | Monto total de la factura de compra.
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Usuario administrador que registró la compra (`users.id`).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Fecha y hora UTC de registro en sistema.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
- **Relaciones (FK):**
  - `supplier_id` → `suppliers(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 4.4 Tabla `purchase_details`
- **Propósito:** Detalle de líneas de insumos adquiridos en una factura de compra.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único de la línea de detalle.
  - `invoice_id`: `INTEGER` | **FK, NOT NULL** | Factura de compra asociada (`purchase_invoices.id`).
  - `supply_id`: `INTEGER` | **FK, NOT NULL** | Insumo adquirido (`supplies.id`).
  - `quantity_purchased`: `DECIMAL(12,4)` | **NOT NULL** | Cantidad adquirida expresada en unidades de compra.
  - `unit_cost`: `DECIMAL(12,4)` | **NOT NULL** | Costo unitario de adquisición por unidad de compra.
- **Relaciones (FK):**
  - `invoice_id` → `purchase_invoices(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`
  - `supply_id` → `supplies(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 4.5 Tabla `inventory_adjustments`
- **Propósito:** Registra ajustes manuales de inventario, mermas, pérdidas, consumos internos o diferencias de conteo físico (RF-29).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del ajuste.
  - `supply_id`: `INTEGER` | **FK, NOT NULL** | Insumo ajustado (`supplies.id`).
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Administrador responsable del ajuste (`users.id`).
  - `adjustment_type`: `VARCHAR(20)` | **NOT NULL** | Tipo de ajuste (`positive` para adición, `negative` para merma/salida).
  - `quantity`: `DECIMAL(12,4)` | **NOT NULL** | Cantidad ajustada expresada en unidades base.
  - `reason`: `VARCHAR(100)` | **NOT NULL** | Motivo formal del ajuste (`Vencimiento`, `Rotura`, `Consumo Interno`, `Conteo Físico`, `Merma`). El motivo `Merma` lo genera el Módulo 4 al materializar la merma de una anulación/disminución post-preparación (RF-17/RF-29, `MODULO4_BACKEND_SPEC.md §4.4.4/§4.4.5`): fila de auditoría pura con `adjustment_type = 'negative'`, **sin** descuento adicional de stock (los insumos ya se dedujeron al pasar el ítem a `PREPARING`), solo para productos compuestos, con `user_id` = administrador autorizador.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC del registro.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
- **Relaciones (FK):**
  - `supply_id` → `supplies(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

---

## 5. Módulo 3 y Módulo 4: Salón, Mesas, Comandas y Cocina (KDS)

### 5.1 Tabla `sectors`
- **Propósito:** Agrupa las mesas del restaurante por zonas físicas del establecimiento (ej. Salón Principal, Terraza, VIP, Barra).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del sector.
  - `name`: `VARCHAR(100)` | **NOT NULL, UNIQUE** | Nombre descriptivo del sector físico.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de creación (heredado de `Auditable`, CH-M01-02).
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación (heredado de `Auditable`).
  - `sync_status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'PENDING'** | Estado de sincronización (`PENDING`, `SYNCED`, `CONFLICT`), heredado de `Auditable`.
- **Nota:** `sectors` no define `is_active`; su baja es física y solo se permite cuando no tiene mesas asociadas (`ON DELETE RESTRICT` desde `tables`).

### 5.2 Tabla `tables`
- **Propósito:** Representa cada mesa física del salón con su capacidad de comensales y estado operativo en tiempo real.
- **Nota de implementación (identificador reservado):** `tables` colisiona con `INFORMATION_SCHEMA.TABLES` en H2. En JPA se declara como `` @Table(name = "`tables`") ``, de modo que Hibernate emita el identificador citado (`"tables"`) según el dialecto. Todo SQL nativo debe escribir `"tables"` entre comillas dobles. **No se renombra la tabla.**
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la mesa.
  - `sector_id`: `INTEGER` | **FK, NOT NULL** | Sector al que pertenece la mesa (`sectors.id`).
  - `number_identifier`: `VARCHAR(30)` | **NOT NULL, UNIQUE** | Número o código identificador visible de la mesa (ej. `M-01`, `T-12`).
  - `capacity`: `INTEGER` | **NOT NULL, DEFAULT 4** | Capacidad máxima recomendada de comensales (`>= 1`).
  - `status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'AVAILABLE'** | Estado operativo actual. Valores: `AVAILABLE` (Disponible), `RESERVED` (Reservada), `OCCUPIED` (Ocupada), `TO_BILL` (Por cobrar). Ver §5.6.
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Estado de habilitación física de la mesa.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de creación (heredado de `Auditable`).
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación, fundamental para la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
  - `sync_status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'PENDING'** | Estado de sincronización, heredado de `Auditable`.
- **Relaciones (FK):**
  - `sector_id` → `sectors(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 5.3 Tabla `orders`
- **Propósito:** Almacena la comanda o cuenta activa asociada a una mesa, registrando al mesonero responsable, comensales y datos fiscales opcionales del cliente.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la comanda.
  - `client_uuid`: `UUID` | **NOT NULL, UNIQUE** | Identificador generado por el cliente (o por el servidor si no se envía). Clave de idempotencia para la sincronización offline (RNF-01, RNF-09). Restricción `uk_orders_client_uuid`.
  - `table_id`: `INTEGER` | **FK, NOT NULL** | Mesa asociada (`"tables".id`). Según RN-06, una mesa solo admite una comanda activa simultánea.
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Mesonero creador y custodio de la comanda (`users.id`) conforme a RN-04.
  - `diners_count`: `INTEGER` | **NOT NULL, DEFAULT 1** | Número de comensales atendidos en la cuenta (`>= 1`).
  - `client_name`: `VARCHAR(150)` | **NULL** | Nombre o razón social del cliente para facturación.
  - `client_tax_id`: `VARCHAR(30)` | **NULL** | Cédula o RIF del cliente para facturación.
  - `status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'OPEN'** | Estado de la comanda. Valores: `OPEN` (Abierta), `SENT` (Enviada), `PREBILL` (Precuenta), `PAID` (Cobrada), `CANCELLED` (Anulada). Ver §5.6.
  - `sent_at`: `TIMESTAMP WITH TIME ZONE` | **NULL** | Sello UTC de la transmisión a despacho (RF-19 «registrando la hora de emisión», Módulo 4). Lo estampa el servidor al aplicar `OPEN→SENT` (online y en la sincronización offline), en la misma transacción que las reservas de insumos. Da el orden FIFO cronológico de la cola KDS; `NULL` si la comanda no ha sido transmitida. Se re-sella al reenviar tras una reversión `PREBILL→OPEN` (FIFO = última transmisión, `MODULO4_BACKEND_SPEC.md §2.4/§11.16`). Índice `idx_orders_sent_at`.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Fecha y hora UTC de apertura de la comanda.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
  - `sync_status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'PENDING'** | Estado de sincronización, heredado de `Auditable`.
- **Relaciones (FK):**
  - `table_id` → `"tables"(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
- **Restricciones de negocio:**
  - RN-06 se garantiza en la capa de servicio (bloqueo pesimista sobre la fila de `tables` + verificación de comandas `OPEN`/`SENT`), porque H2 no soporta índices únicos parciales.

### 5.4 Tabla `order_items`
- **Propósito:** Almacena cada producto o plato específico solicitado dentro de una comanda, con su estado de preparación en KDS y precio unitario vigente.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del ítem de comanda.
  - `client_uuid`: `UUID` | **NOT NULL** | Identificador generado por el cliente (o por el servidor si no se envía) para idempotencia de la sincronización offline. Restricción `uk_order_items_order_client_uuid` sobre (`order_id`, `client_uuid`).
  - `order_id`: `INTEGER` | **FK, NOT NULL** | Comanda a la que pertenece (`orders.id`).
  - `product_id`: `INTEGER` | **FK, NOT NULL** | Producto solicitado (`products.id`).
  - `quantity`: `INTEGER` | **NOT NULL, DEFAULT 1** | Cantidad solicitada del producto (`>= 1`).
  - `unit_price`: `DECIMAL(12,2)` | **NOT NULL** | Precio unitario al momento de la orden (incluyendo promociones aplicadas). Es un *snapshot*: no se recalcula si el producto cambia de precio.
  - `status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'PENDING'** | Estado de despacho KDS. Valores: `PENDING` (Pendiente), `PREPARING` (En Preparación), `READY` (Listo para Servir), `DELIVERED` (Entregado), `CANCELLED` (Anulado). Ver §5.6.
  - `destination_area`: `VARCHAR(30)` | **NOT NULL** | Área de preparación asignada (`Cocina`, `Barra`). *Snapshot* de `products.destination_area`.
  - `notes`: `VARCHAR(255)` | **NULL** | Observaciones o requerimientos especiales del plato (ej. `Sin cebolla`, `Término medio`).
  - `cancelled_by_user_id`: `INTEGER` | **FK, NULL** | Usuario que ejecutó la anulación o disminución (RF-17).
  - `authorized_by_user_id`: `INTEGER` | **FK, NULL** | Administrador que autorizó la anulación/disminución cuando el ítem ya estaba en preparación o listo (RF-17).
  - `cancellation_reason`: `VARCHAR(255)` | **NULL** | Motivo obligatorio de la anulación o disminución en estados `PREPARING`, `READY` o `DELIVERED`.
  - `cancelled_at`: `TIMESTAMP WITH TIME ZONE` | **NULL** | Fecha y hora UTC de la última anulación/disminución.
  - `is_waste`: `BOOLEAN` | **NOT NULL, DEFAULT FALSE** | Indica que la anulación/disminución se registró como merma (RF-17, RF-29).
  - `waste_quantity`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Cantidad acumulada anulada como merma. Desde el Módulo 4 se materializa como fila en `inventory_adjustments` con motivo `Merma` al anular/disminuir un ítem ya preparado (solo productos compuestos; RF-17/RF-29, `MODULO4_BACKEND_SPEC.md §4.4.4/§4.4.5`).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de emisión del ítem.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
  - `sync_status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'PENDING'** | Estado de sincronización, heredado de `Auditable`.
- **Relaciones (FK):**
  - `order_id` → `orders(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`
  - `product_id` → `products(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `cancelled_by_user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `authorized_by_user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 5.5 Tabla `item_modifiers`
- **Propósito:** Registra modificaciones o agregados opcionales sobre un ítem de comanda (ej. extras, sustituciones de guarnición) con su posible costo adicional.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único del modificador.
  - `order_item_id`: `INTEGER` | **FK, NOT NULL** | Ítem de comanda asociado (`order_items.id`).
  - `modifier_name`: `VARCHAR(100)` | **NOT NULL** | Nombre del modificador o extra (ej. `Extra Queso Cheddar`).
  - `additional_cost`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Costo adicional sumado al precio unitario del ítem (`>= 0`).
  - `created_at` / `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` por uniformidad con CH-M01-02.
- **Relaciones (FK):**
  - `order_item_id` → `order_items(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`

### 5.6 Equivalencia de estados (código persistido ↔ etiqueta en español)

Los estados se **persisten y serializan en JSON como códigos en inglés y mayúsculas**. La etiqueta en español es funcional (se expone en el campo `statusLabel` de las respuestas) y **no** se almacena. Esta tabla es la referencia única de equivalencia.

| Entidad | Código persistido | Etiqueta en español | Color de referencia en la PWA |
| :--- | :--- | :--- | :--- |
| `tables.status` | `AVAILABLE` | Disponible | Verde |
| `tables.status` | `RESERVED` | Reservada | Amarillo |
| `tables.status` | `OCCUPIED` | Ocupada | Rojo |
| `tables.status` | `TO_BILL` | Por cobrar | Azul |
| `orders.status` | `OPEN` | Abierta | — |
| `orders.status` | `SENT` | Enviada | — |
| `orders.status` | `PREBILL` | Precuenta | — |
| `orders.status` | `PAID` | Cobrada | — |
| `orders.status` | `CANCELLED` | Anulada | — |
| `order_items.status` | `PENDING` | Pendiente | — |
| `order_items.status` | `PREPARING` | En Preparación | — |
| `order_items.status` | `READY` | Listo para Servir | — |
| `order_items.status` | `DELIVERED` | Entregado | — |
| `order_items.status` | `CANCELLED` | Anulado | — |
| `cash_shifts.status` | `OPEN` | Abierto | — |
| `cash_shifts.status` | `CLOSED` | Cerrado | — |
| `payments.payment_method` | `CASH_LCU` | Efectivo LCU | — |
| `payments.payment_method` | `CASH_FC` | Efectivo Divisa | — |
| `payments.payment_method` | `DEBIT_CARD` | Tarjeta Débito | — |
| `payments.payment_method` | `CREDIT_CARD` | Tarjeta Crédito | — |
| `payments.payment_method` | `TRANSFER` | Transferencia | — |
| `payments.payment_method` | `MOBILE_PAYMENT` | Pago Móvil | — |
| `void_invoices.inventory_action` | `REINTEGRATE` | Reintegrar | — |
| `void_invoices.inventory_action` | `WASTE` | Merma | — |

**Incorporación del Módulo 5:** las filas de `cash_shifts.status`, `payments.payment_method` y `void_invoices.inventory_action` sustituyen los literales en español del diccionario §6.1/§6.4/§6.5 (`MODULO5_BACKEND_SPEC.md §3.1/§11.2/§13`).

**Reglas:**
1. Persistencia: `@Enumerated(EnumType.STRING)` sobre `VARCHAR(20)` en las columnas de M3/M4 y sobre la longitud propia de cada tabla en las columnas del Módulo 5 (`VARCHAR(30)` en `cash_shifts.status`/`void_invoices.inventory_action`, `VARCHAR(50)` en `payments.payment_method`).
2. Serialización JSON: `@JsonValue` devuelve el nombre del enum ⇒ siempre `"OPEN"`, nunca `"Abierta"`.
3. Deserialización: `@JsonCreator` estricto; un valor distinto de los códigos listados produce `400` (cuerpo o query param).
4. Prohibido almacenar etiquetas en español en estas columnas. Cualquier cambio de etiqueta es solo de presentación y no requiere migración.

**Códigos de conflicto de sincronización offline sobre estados de ítem (`OrderSyncApplier`):**

| Código | Literal del mensaje | Alcance |
| :--- | :--- | :--- |
| `INVALID_TRANSITION` | `Transición exclusiva del área de cocina` | Los lotes de sincronización offline **nunca** crean ni avanzan ítems a `PREPARING`/`READY`: esas transiciones son exclusivas del rol cocina/admin en la ruta online `PATCH /api/orders/{id}/items/{itemId}` con la comanda en `SENT` (RF-28, `MODULO4_BACKEND_SPEC.md §6.5/§11.18`). Se mantiene la prohibición M3 de crear ítems `DELIVERED` offline (mismo código). |

### 5.7 Tabla `preparation_areas`
- **Propósito:** Catálogo de áreas de despacho activas para el KDS, administrado por el rol Administrador (RF-18, Módulo 4). Los nombres sembrados (`Cocina`, `Barra`) coinciden deliberadamente con los valores ya usados por `products.destination_area` y `order_items.destination_area`.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del área de preparación.
  - `name`: `VARCHAR(100)` | **NOT NULL, UNIQUE** | Nombre único del área. Restricción `uk_preparation_areas_name`; la unicidad cubre todas las filas, incluidas las inactivas.
  - `description`: `VARCHAR(255)` | **NULL** | Descripción opcional del área.
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Habilitación operativa del área. Bajar `is_active` no oculta ítems en vuelo ni filtra la existencia del área en el KDS (`MODULO4_BACKEND_SPEC.md §11.3`).
  - `created_at` / `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` (RNF-01, RNF-09).
- **Relaciones (FK):** Sin claves foráneas salientes. **No recibe FK entrantes:** `categories.destination_area` y `products.destination_area` la referencian **por nombre** (String), sin FK ni enum que las sustituya (decisión `MODULO4_BACKEND_SPEC.md §11.2`); la integridad se custodia en los endpoints de administración, que devuelven `409` al renombrar o eliminar un área con categorías o productos asociados. Tras un borrado físico, el área puede recrearse con el mismo `name` (los valores históricos de los ítems son snapshots independientes).

### 5.8 Tabla `supply_reservations`
- **Propósito:** Reserva lógica de insumos por ítem de comanda transmitido, entre la transmisión a despacho y la deducción definitiva del inventario (RF-19 «reservando temporalmente los insumos del inventario», Módulo 4).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la reserva.
  - `supply_id`: `INTEGER` | **FK, NOT NULL** | Insumo reservado (`supplies.id`). Índice `idx_supply_reservations_supply_id`.
  - `order_item_id`: `INTEGER` | **FK, NOT NULL** | Ítem de comanda por el que se reserva (`order_items.id`). Índice `idx_supply_reservations_order_item_id`. Restricción `uk_supply_reservations_item_supply` sobre (`order_item_id`, `supply_id`): exactamente una fila por línea de receta de cada ítem.
  - `quantity`: `DECIMAL(12,4)` | **NOT NULL** | Cantidad reservada en unidad base, igual a `recipes.quantity × order_items.quantity` en el momento del cálculo. Solo los productos compuestos generan filas (una por línea de receta con cantidad positiva); los simples se controlan directamente sobre `products.stock_current` y no generan reservas. Un compuesto sin líneas de receta no genera filas ni validaciones (suma vacía).
  - `created_at` / `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` (RNF-01, RNF-09).
- **Relaciones (FK):**
  - `supply_id` → `supplies(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `order_item_id` → `order_items(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`
- **Reglas de negocio (Módulo 4):**
  - «Reserva activa» = fila existente; liberar una reserva es el **borrado físico** de la fila (no hay flag de estado ni soft delete), de modo que el stock reservado activo de un insumo es la suma directa de las cantidades de sus filas (`MODULO4_BACKEND_SPEC.md §2.5/§11.7`).
  - Las reservas se crean al transmitir (`OPEN→SENT`) y al añadir ítems sobre comandas `SENT`; se liberan al pasar el ítem a `PREPARING` (junto con la deducción definitiva), al anularlo desde `PENDING` y al anular la comanda completa.
  - En `PAID` no quedan filas de reserva de la comanda (RN-01 obliga a que todo ítem haya pasado por `PREPARING` o `CANCELLED`).
  - Las comandas creadas o transmitidas **offline** no generan reservas (excepción RN-05 documentada en `MODULO4_BACKEND_SPEC.md §6.5`).
  - Las filas son registro operativo del servidor y nunca se sincronizan al cliente (doctrina `MODULO4_BACKEND_SPEC.md §2.1.3`).

---

## 6. Módulo 5: Facturación, Caja y Pagos

### 6.1 Tabla `cash_shifts`
- **Propósito:** Controla los turnos de caja de los cajeros, registrando la apertura, fondo inicial en moneda base y divisas, arqueo y cierre formal (RN-08).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del turno de caja.
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Cajero responsable del turno (`users.id`).
  - `opened_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Fecha y hora UTC de apertura del turno.
  - `closed_at`: `TIMESTAMP WITH TIME ZONE` | **NULL** | Fecha y hora UTC de cierre y arqueo del turno.
  - `initial_cash_lcu`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Fondo inicial de caja en moneda base (Bolívares / LCU).
  - `initial_cash_fc`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Fondo inicial de caja en divisas (USD/EUR).
  - `final_counted_cash`: `DECIMAL(12,2)` | **NULL** | Efectivo total contado al cierre durante el arqueo.
  - `status`: `VARCHAR(30)` | **NOT NULL, DEFAULT 'OPEN'** | Estado del turno. Valores: `OPEN` (Abierto), `CLOSED` (Cerrado). Se persiste el código en inglés y mayúsculas (enum `CashShiftStatus`); la etiqueta en español es funcional y no se almacena. Ver §5.6 (`MODULO5_BACKEND_SPEC.md §3.1/§11.2`).
  - `created_at` / `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` por uniformidad con CH-M01-02 (RNF-01, RNF-09; `MODULO5_BACKEND_SPEC.md §11.19`). `updated_at` se actualiza automáticamente ante cambios.
- **Relaciones (FK):**
  - `user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 6.2 Tabla `invoices`
- **Propósito:** Almacena la cabecera fiscal y administrativa de las facturas emitidas por el cobro de comandas (RN-03, RN-07).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la factura.
  - `order_id`: `INTEGER` | **FK, NOT NULL** | Comanda liquidada (`orders.id`).
  - `cash_shift_id`: `INTEGER` | **FK, NOT NULL** | Turno de caja activo durante la emisión (`cash_shifts.id`).
  - `sequential_number`: `VARCHAR(50)` | **NOT NULL, UNIQUE** | Número de factura correlativo único y consecutivo (RN-03).
  - `emission_date`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Fecha y hora UTC de emisión fiscal.
  - `subtotal`: `DECIMAL(12,2)` | **NOT NULL** | Monto subtotal antes de impuestos.
  - `tax_amount`: `DECIMAL(12,2)` | **NOT NULL** | Monto correspondiente al IVA aplicable.
  - `igtf_amount`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Monto correspondiente al recargo de IGTF sobre pagos en divisas (RN-02).
  - `total_amount`: `DECIMAL(12,2)` | **NOT NULL** | Monto total general de la factura.
  - `client_name`: `VARCHAR(150)` | **NOT NULL** | Nombre o razón social del facturado.
  - `client_tax_id`: `VARCHAR(30)` | **NOT NULL** | Cédula o RIF del cliente facturado.
  - `exchange_rate`: `DECIMAL(12,4)` | **NOT NULL** | Tasa de cambio (Bs/divisa) sellada en la emisión: snapshot de `system_config.exchange_rate` al cobrar, para auditabilidad de comprobantes inmutables (RN-07/RNF-06) y verificación LCU↔FC perpetua (RF-22). Columna incorporada por decisión ratificada por el usuario, 27-11-2026 (`MODULO5_BACKEND_SPEC.md §11.15/§12.5`, patrón M3 §11.12); no figuraba en el diccionario §6.2 original.
  - `created_at` / `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` por uniformidad con CH-M01-02 (RNF-01, RNF-09; `MODULO5_BACKEND_SPEC.md §11.19`). `updated_at` se actualiza automáticamente ante cambios.
- **Relaciones (FK):**
  - `order_id` → `orders(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `cash_shift_id` → `cash_shifts(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 6.3 Tabla `invoice_details`
- **Propósito:** Detalle de líneas de productos facturados en un comprobante de venta.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único de la línea de factura.
  - `invoice_id`: `INTEGER` | **FK, NOT NULL** | Factura asociada (`invoices.id`).
  - `product_name`: `VARCHAR(150)` | **NOT NULL** | Nombre histórico del producto facturado.
  - `quantity`: `INTEGER` | **NOT NULL** | Cantidad facturada.
  - `unit_price`: `DECIMAL(12,2)` | **NOT NULL** | Precio unitario aplicado.
  - `subtotal`: `DECIMAL(12,2)` | **NOT NULL** | Subtotal de la línea (`quantity * unit_price`).
  - `created_at` / `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` por uniformidad con CH-M01-02 (RNF-01, RNF-09; `MODULO5_BACKEND_SPEC.md §11.19`). La tabla no los listaba originalmente.
- **Relaciones (FK):**
  - `invoice_id` → `invoices(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`

### 6.4 Tabla `payments`
- **Propósito:** Registra los pagos parciales o totales asociados a una factura, soportando esquemas de pagos mixtos y múltiples divisas (RF-23).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del pago.
  - `invoice_id`: `INTEGER` | **FK, NOT NULL** | Factura liquidada (`invoices.id`).
  - `payment_method`: `VARCHAR(50)` | **NOT NULL** | Método de pago. Se persiste el código en inglés y mayúsculas (enum `PaymentMethod`); la etiqueta en español es funcional y no se almacena. Valores: `CASH_LCU` (Efectivo LCU), `CASH_FC` (Efectivo Divisa), `DEBIT_CARD` (Tarjeta Débito), `CREDIT_CARD` (Tarjeta Crédito), `TRANSFER` (Transferencia), `MOBILE_PAYMENT` (Pago Móvil). Ver §5.6 (`MODULO5_BACKEND_SPEC.md §3.1/§11.2`).
  - `amount_paid_lcu`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Monto pagado expresado en moneda base (LCU).
  - `amount_paid_fc`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Monto pagado expresado en divisa extranjera (FC).
  - `reference_number`: `VARCHAR(100)` | **NULL** | Número de referencia de transacción bancaria o pago móvil.
  - `change_given_lcu`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Vuelto entregado en moneda base (LCU).
  - `change_given_fc`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Vuelto entregado en divisa (FC).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC del procesamiento del pago.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
  - `sync_status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'PENDING'** | Estado de sincronización, heredado de `Auditable` por uniformidad con CH-M01-02 (RNF-01, RNF-09; `MODULO5_BACKEND_SPEC.md §11.19`). La tabla no lo listaba originalmente.
- **Relaciones (FK):**
  - `invoice_id` → `invoices(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 6.5 Tabla `void_invoices`
- **Propósito:** Registra la anulación formal de facturas emitidas, autorizada por el Administrador, especificando la justificación y la acción sobre el inventario (RF-35, RN-07).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único del registro de anulación.
  - `invoice_id`: `INTEGER` | **FK, NOT NULL** | Factura anulada (`invoices.id`).
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Administrador autorizador (`users.id`).
  - `reason`: `TEXT` | **NOT NULL** | Justificación detallada de la anulación en español.
  - `inventory_action`: `VARCHAR(30)` | **NOT NULL** | Acción ejecutada sobre el stock. Se persiste el código en inglés y mayúsculas (enum `InventoryAction`); la etiqueta en español es funcional y no se almacena. Valores: `REINTEGRATE` (reintegrar al inventario), `WASTE` (registrar como merma). Ver §5.6 (`MODULO5_BACKEND_SPEC.md §3.1/§11.2`).
  - `sequential_number`: `VARCHAR(50)` | **NOT NULL, UNIQUE** | Número correlativo de la nota de anulación, formato `ANU-%06d` (`ANU-000001`, …): serie propia independiente de `FAC-`, única, consecutiva y sin saltos (RF-35/RN-03), asignada por el servidor con bloqueo pesimista + `UNIQUE` de respaldo (restricción `uk_void_invoices_sequential_number`). Columna incorporada por decisión ratificada por el usuario, 27-11-2026 (`MODULO5_BACKEND_SPEC.md §11.16/§12.3`, patrón M3 §11.12); no figuraba en el diccionario §6.5 original.
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la anulación.
  - `updated_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` por uniformidad con CH-M01-02 (RNF-01, RNF-09; `MODULO5_BACKEND_SPEC.md §11.19`). La tabla no los listaba originalmente.
- **Relaciones (FK):**
  - `invoice_id` → `invoices(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 6.6 Tabla `system_config`
- **Propósito:** Almacena los parámetros globales de configuración del establecimiento, datos fiscales, alícuotas de impuestos y tasas de cambio vigentes (RF-30, RF-31).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único de configuración (fila única).
  - `company_name`: `VARCHAR(150)` | **NOT NULL** | Razón social del establecimiento.
  - `company_tax_id`: `VARCHAR(30)` | **NOT NULL** | RIF o identificación fiscal del establecimiento.
  - `address`: `TEXT` | **NOT NULL** | Dirección fiscal completa.
  - `phone`: `VARCHAR(50)` | **NOT NULL** | Teléfono corporativo.
  - `logo_path`: `VARCHAR(255)` | **NULL** | Ruta de almacenamiento del logotipo institucional.
  - `exchange_rate`: `DECIMAL(12,4)` | **NOT NULL** | Tasa de cambio oficial vigente (Moneda Base por Divisa).
  - `iva_percentage`: `DECIMAL(5,2)` | **NOT NULL, DEFAULT 16.00** | Porcentaje de alícuota general de IVA.
  - `igtf_percentage`: `DECIMAL(5,2)` | **NOT NULL, DEFAULT 3.00** | Porcentaje de alícuota de IGTF sobre divisas.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de última actualización de parámetros.
  - `created_at` / `sync_status` | — | **NOT NULL** | Heredados de `Auditable` por uniformidad con CH-M01-02 (RNF-01, RNF-09; `MODULO5_BACKEND_SPEC.md §11.19`). La tabla no los listaba originalmente.

---

## 7. Restricciones de Integridad y Reglas de Negocio Relacionales

1. **Integridad Referencial Estricta (`ON DELETE / ON UPDATE`):**
   - Las relaciones maestras críticas (como `roles` en `users`, `categories` en `products`, y `suppliers` en `purchase_invoices`) utilizan `ON DELETE RESTRICT` para evitar la eliminación accidental de registros con dependencias activas.
   - Las relaciones dependientes transaccionales (como `order_items` respecto a `orders`, o `invoice_details` respecto a `invoices`) emplean `ON DELETE CASCADE` para garantizar la limpieza lógica de detalles al eliminar cabeceras.

2. **Validaciones de Negocio a Nivel Relacional:**
   - **RN-01:** La aplicación validará que no existan registros en `order_items` con estado `PENDING` o `PREPARING` antes de permitir cambiar el estado de la `orders` a `PREBILL`, `PAID` o generar su `invoices`.
   - **RN-02:** El cálculo de `igtf_amount` en la tabla `invoices` se aplicará exclusivamente sobre los montos liquidados en métodos de pago de divisas en efectivo.
   - **RN-03:** El campo `sequential_number` de la tabla `invoices` cuenta con restricción `UNIQUE` para garantizar la correlatividad estricta sin duplicados.
   - **RN-06:** La relación uno a uno lógica entre una mesa activa (`"tables"`) y su comanda abierta (`orders`) es garantizada por el modelo operativo donde `orders.status` permanece como `OPEN` o `SENT` hasta su cobro o anulación. La verificación se ejecuta en la capa de servicio con bloqueo pesimista sobre la fila de la mesa (H2 no soporta índices únicos parciales).
   - **RN-08:** Todo proceso de inserción en `invoices` y `payments` exige la existencia de un registro previo en `cash_shifts` con `status = 'OPEN'` (Abierto; ver §5.6) para el cajero en sesión.

3. **Alcance diferido del Módulo 3:**
   - La tabla `reservations` descrita en §2.4 **no se implementa** en la Fase 3.1. Solo se admite marcar una mesa como `RESERVED` manualmente mediante `PATCH /api/tables/{id}/status`. El ciclo formal de reservas (vigencia, titular, conversión a comanda, liberación automática) — **Cerrada por el Módulo 7 (Fase 7.1), ver `docs/specs/MODULO7_BACKEND_SPEC.md`**.
   - **Cerrada por el Módulo 4 (Fase 4.1):** la deducción de existencias al pasar un ítem a `PREPARING` ya está implementada (RF-28 / CH-M02-09, `MODULO4_BACKEND_SPEC.md §6.2/§6.3`): productos compuestos por línea de receta (`supply.stock_current -= recipe.quantity × item.quantity`) y productos simples directamente sobre `products.stock_current`. Las reservas temporales de `supply_reservations` (RF-19) se liberan al pasar a `PREPARING` y al anular el ítem o la comanda, y la merma de una anulación/disminución post-preparación se materializa en `inventory_adjustments` con motivo `Merma` (solo compuestos; fila de auditoría sin descuento adicional de stock, RF-17/RF-29).

---

## 8. Módulo 7: Reservas Formales

### 8.1 Tabla `reservations`
- **Propósito:** Registra las reservas formales de mesas a futuro: el ciclo completo (crear, editar, cancelar, convertir en comanda, auto-liberación) diferido desde la Fase 3.1 e implementado por el Módulo 7 (Fase 7.1; `MODULO7_BACKEND_SPEC.md §§2-4`).
- **Columnas:**
  - `id`: `SERIAL` | **PK, NOT NULL** | Identificador único autoincremental de la reserva.
  - `table_id`: `INTEGER` | **FK, NOT NULL** | Mesa reservada (`"tables".id`). Índice `idx_reservations_table_id`.
  - `client_name`: `VARCHAR(150)` | **NOT NULL** | Nombre del cliente que reserva.
  - `client_phone`: `VARCHAR(30)` | **NULL** | Teléfono de contacto.
  - `reservation_time`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL** | Fecha y hora de la reserva en UTC. Índice `idx_reservations_reservation_time`.
  - `status`: `VARCHAR(20)` | **NOT NULL, DEFAULT 'ACTIVE'** | Código en inglés (equivalencias abajo). Índice `idx_reservations_status`.
  - `created_at` / `updated_at` / `sync_status`: heredados de `Auditable` (§1.3) | `sync_status` siempre `SYNCED`: módulo 100 % online (doctrina M4 §2.5).
- **Relaciones (FK):**
  - `table_id` → `"tables"(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
- **Restricciones:** sin restricción `UNIQUE`: se admiten varias reservas `ACTIVE` por la misma mesa a horas distintas (RN-R3).
- **Enumeración `status` (código ↔ etiqueta, patrón §5.6; códigos en inglés, etiquetas solo lectura):**
  - `ACTIVE` = Activa | Estado inicial.
  - `FULFILLED` = Cumplida | Terminal; solo se alcanza por conversión a comanda (RN-R6).
  - `CANCELLED` = Cancelada | Terminal; por cancelación explícita (RN-R5) o auto-liberación (RN-R4).
