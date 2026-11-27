# Diccionario de Datos del Sistema PWA de Restaurantes (SIMESA)

**Estándar de Referencia:** IEEE 830 / IEEE 1016 / ISO/IEC/IEEE 29148  
**Versión:** 1.0  
**Fecha:** Noviembre 2026  
**Documento Base:** Especificación Técnica Consolidada (`docs/specs/especificacion_general.md`) y Plan de Desarrollo (`docs/specs/plan_desarrollo.md`).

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
  - `reason`: `VARCHAR(100)` | **NOT NULL** | Motivo formal del ajuste (`Vencimiento`, `Rotura`, `Consumo Interno`, `Conteo Físico`).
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

### 5.2 Tabla `tables`
- **Propósito:** Representa cada mesa física del salón con su capacidad de comensales y estado operativo en tiempo real.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la mesa.
  - `sector_id`: `INTEGER` | **FK, NOT NULL** | Sector al que pertenece la mesa (`sectors.id`).
  - `number_identifier`: `VARCHAR(30)` | **NOT NULL** | Número o código identificador visible de la mesa (ej. `M-01`, `T-12`).
  - `capacity`: `INTEGER` | **NOT NULL, DEFAULT 4** | Capacidad máxima recomendada de comensales.
  - `status`: `VARCHAR(30)` | **NOT NULL, DEFAULT 'Disponible'** | Estado operativo actual (`Disponible`, `Reservada`, `Ocupada`, `Por cobrar`).
  - `is_active`: `BOOLEAN` | **NOT NULL, DEFAULT TRUE** | Estado de habilitación física de la mesa.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
- **Relaciones (FK):**
  - `sector_id` → `sectors(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 5.3 Tabla `orders`
- **Propósito:** Almacena la comanda o cuenta activa asociada a una mesa, registrando al mesonero responsable, comensales y datos fiscales opcionales del cliente.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental de la comanda.
  - `table_id`: `INTEGER` | **FK, NOT NULL** | Mesa asociada (`tables.id`). Según RN-06, una mesa solo admite una comanda activa simultánea.
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Mesonero creador y custodio de la comanda (`users.id`) conforme a RN-04.
  - `diners_count`: `INTEGER` | **NOT NULL, DEFAULT 1** | Número de comensales atendidos en la cuenta.
  - `client_name`: `VARCHAR(150)` | **NULL** | Nombre o razón social del cliente para facturación.
  - `client_tax_id`: `VARCHAR(30)` | **NULL** | Cédula o RIF del cliente para facturación.
  - `status`: `VARCHAR(30)` | **NOT NULL, DEFAULT 'Abierta'** | Estado de la comanda (`Abierta`, `Enviada`, `Precuenta`, `Cobrada`, `Anulada`).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Fecha y hora UTC de apertura de la comanda.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
- **Relaciones (FK):**
  - `table_id` → `tables(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`
  - `user_id` → `users(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 5.4 Tabla `order_items`
- **Propósito:** Almacena cada producto o plato específico solicitado dentro de una comanda, con su estado de preparación en KDS y precio unitario vigente.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del ítem de comanda.
  - `order_id`: `INTEGER` | **FK, NOT NULL** | Comanda a la que pertenece (`orders.id`).
  - `product_id`: `INTEGER` | **FK, NOT NULL** | Producto solicitado (`products.id`).
  - `quantity`: `INTEGER` | **NOT NULL, DEFAULT 1** | Cantidad solicitada del producto.
  - `unit_price`: `DECIMAL(12,2)` | **NOT NULL** | Precio unitario al momento de la orden (incluyendo promociones aplicadas).
  - `status`: `VARCHAR(30)` | **NOT NULL, DEFAULT 'Pendiente'** | Estado de despacho KDS (`Pendiente`, `En Preparación`, `Listo para Servir`, `Entregado`, `Anulado`).
  - `destination_area`: `VARCHAR(30)` | **NOT NULL** | Área de preparación asignada (`Cocina`, `Barra`).
  - `notes`: `VARCHAR(255)` | **NULL** | Observaciones o requerimientos especiales del plato (ej. `Sin cebolla`, `Término medio`).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de emisión del ítem.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
- **Relaciones (FK):**
  - `order_id` → `orders(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`
  - `product_id` → `products(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 5.5 Tabla `item_modifiers`
- **Propósito:** Registra modificaciones o agregados opcionales sobre un ítem de comanda (ej. extras, sustituciones de guarnición) con su posible costo adicional.
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único del modificador.
  - `order_item_id`: `INTEGER` | **FK, NOT NULL** | Ítem de comanda asociado (`order_items.id`).
  - `modifier_name`: `VARCHAR(100)` | **NOT NULL** | Nombre del modificador o extra (ej. `Extra Queso Cheddar`).
  - `additional_cost`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Costo adicional sumado al precio unitario del ítem.
- **Relaciones (FK):**
  - `order_item_id` → `order_items(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`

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
  - `status`: `VARCHAR(30)` | **NOT NULL, DEFAULT 'Abierto'** | Estado del turno (`Abierto`, `Cerrado`).
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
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
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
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
- **Relaciones (FK):**
  - `invoice_id` → `invoices(id)` | `ON DELETE CASCADE` / `ON UPDATE CASCADE`

### 6.4 Tabla `payments`
- **Propósito:** Registra los pagos parciales o totales asociados a una factura, soportando esquemas de pagos mixtos y múltiples divisas (RF-23).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único autoincremental del pago.
  - `invoice_id`: `INTEGER` | **FK, NOT NULL** | Factura liquidada (`invoices.id`).
  - `payment_method`: `VARCHAR(50)` | **NOT NULL** | Método de pago (`Efectivo LCU`, `Efectivo Divisa`, `Tarjeta Débito`, `Tarjeta Crédito`, `Transferencia`, `Pago Móvil`).
  - `amount_paid_lcu`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Monto pagado expresado en moneda base (LCU).
  - `amount_paid_fc`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Monto pagado expresado en divisa extranjera (FC).
  - `reference_number`: `VARCHAR(100)` | **NULL** | Número de referencia de transacción bancaria o pago móvil.
  - `change_given_lcu`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Vuelto entregado en moneda base (LCU).
  - `change_given_fc`: `DECIMAL(12,2)` | **NOT NULL, DEFAULT 0.00** | Vuelto entregado en divisa (FC).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC del procesamiento del pago.
  - `updated_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la última modificación del registro, fundamental para soportar la sincronización offline determinista por marcas de tiempo (RNF-01, RNF-09). Actualizada automáticamente ante cambios.
- **Relaciones (FK):**
  - `invoice_id` → `invoices(id)` | `ON DELETE RESTRICT` / `ON UPDATE CASCADE`

### 6.5 Tabla `void_invoices`
- **Propósito:** Registra la anulación formal de facturas emitidas, autorizada por el Administrador, especificando la justificación y la acción sobre el inventario (RF-35, RN-07).
- **Columnas:**
  - `id`: `SERIAL` / `INTEGER` | **PK, NOT NULL** | Identificador único del registro de anulación.
  - `invoice_id`: `INTEGER` | **FK, NOT NULL** | Factura anulada (`invoices.id`).
  - `user_id`: `INTEGER` | **FK, NOT NULL** | Administrador autorizador (`users.id`).
  - `reason`: `TEXT` | **NOT NULL** | Justificación detallada de la anulación en español.
  - `inventory_action`: `VARCHAR(30)` | **NOT NULL** | Acción ejecutada sobre el stock (`reintegrate` para devolver al inventario o `waste` para registrar como merma).
  - `created_at`: `TIMESTAMP WITH TIME ZONE` | **NOT NULL, DEFAULT CURRENT_TIMESTAMP** | Marca de tiempo UTC de la anulación.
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

---

## 7. Restricciones de Integridad y Reglas de Negocio Relacionales

1. **Integridad Referencial Estricta (`ON DELETE / ON UPDATE`):**
   - Las relaciones maestras críticas (como `roles` en `users`, `categories` en `products`, y `suppliers` en `purchase_invoices`) utilizan `ON DELETE RESTRICT` para evitar la eliminación accidental de registros con dependencias activas.
   - Las relaciones dependientes transaccionales (como `order_items` respecto a `orders`, o `invoice_details` respecto a `invoices`) emplean `ON DELETE CASCADE` para garantizar la limpieza lógica de detalles al eliminar cabeceras.

2. **Validaciones de Negocio a Nivel Relacional:**
   - **RN-01:** La aplicación validará que no existan registros en `order_items` con estado `Pendiente` o `En Preparación` antes de permitir cambiar el estado de la `orders` a `Cobrada` o generar su `invoices`.
   - **RN-02:** El cálculo de `igtf_amount` en la tabla `invoices` se aplicará exclusivamente sobre los montos liquidados en métodos de pago de divisas en efectivo.
   - **RN-03:** El campo `sequential_number` de la tabla `invoices` cuenta con restricción `UNIQUE` para garantizar la correlatividad estricta sin duplicados.
   - **RN-06:** La relación uno a uno lógica entre una mesa activa (`tables`) y su comanda abierta (`orders`) es garantizada por el modelo operativo donde `orders.status` permanece como `Abierta` o `Enviada` hasta su cobro o anulación.
   - **RN-08:** Todo proceso de inserción en `invoices` y `payments` exige la existencia de un registro previo en `cash_shifts` con `status = 'Abierto'` para el cajero en sesión.
