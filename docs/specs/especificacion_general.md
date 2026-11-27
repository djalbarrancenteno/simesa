# Especificación Técnica Consolidada del Sistema PWA de Restaurantes (SIMESA)

**Estándar de Referencia:** IEEE 830 / ISO/IEC/IEEE 29148  
**Versión:** 2.0  
**Fecha:** Noviembre 2026  

---

## 1. Objetivo de la Funcionalidad y Ámbito del Sistema

El sistema **SIMESA (Sistema Integral de Mesas, Salón y Almacén)** es una Aplicación Web Progresiva (PWA) diseñada para la gestión integral de restaurantes, abarcando desde la atención en sala y captura de comandas por mesoneros en dispositivos móviles, el despacho automatizado en cocina/barra (KDS), el control estricto de inventario por recetas e insumos, hasta la facturación multimoneda, control de cajas, compras y generación de reportes operativos.

### 1.1 Estructura Oficial de 6 Módulos del Sistema
- **Módulo 1:** Infraestructura, Seguridad, Autenticación y Base de Datos Local/Remota (Fase 1).
- **Módulo 2:** Catálogo, Menú, Inventario de Insumos y Recetas (Fase 2).
- **Módulo 3:** Gestión de Mesas, Reservas y Captura de Comandas (Modo Online y Offline PWA) (Fase 3).
- **Módulo 4:** Despacho a Cocina/Barra (KDS y Cola de Impresión) (Fase 4).
- **Módulo 5:** Turnos de Caja, Pagos Mixtos, IGTF Selectivo y Facturación/Anulaciones (Fase 5).
- **Módulo 6:** Parametrización, Reportes y Exportación (Fase 6).

---

## 2. Entidades y Datos Necesarios (Modelo de Datos / ER)

A partir del modelo relacional y entidad-relación del sistema, las entidades principales y sus atributos clave son:

### 2.1 Usuarios y Seguridad (`users`, `roles`, `terminals`)
- **`roles`**: `id`, `name` (Administrador, Mesonero, Cocina/Barra, Cajero), `description`.
- **`users`**: `id`, `username`, `password_hash` (bcrypt/Argon2), `full_name`, `role_id` (FK), `is_active`, `created_at`.
- **`terminals`**: `id`, `code`, `name`, `area_type` (Sala, Cocina, Barra, Caja), `is_authorized`.

### 2.2 Catálogo y Menú (`categories`, `products`, `recipes`, `promotions`)
- **`categories`**: `id`, `name`, `description`, `is_active`.
- **`products`**: `id`, `name`, `category_id` (FK), `description`, `base_price`, `is_composite` (booleano), `is_active`, `stock_current` (para productos simples).
- **`recipes`**: `id`, `product_id` (FK prod compuesto), `ingredient_id` (FK supply), `quantity`, `unit_measure`.
- **`promotions`**: `id`, `target_type` (product/category), `target_id`, `discount_type` (% o precio fijo), `start_date`, `end_date`, `days_of_week`, `time_start`, `time_end`.

### 2.3 Inventario y Compras (`supplies`, `suppliers`, `purchase_invoices`, `purchase_details`, `inventory_adjustments`)
- **`supplies`**: `id`, `code`, `name`, `unit_base` (g, ml, und), `unit_purchase`, `conversion_factor`, `unit_cost`, `stock_current`, `min_stock`.
- **`suppliers`**: `id`, `tax_id` (RIF/Cédula), `name`, `phone`, `email`, `address`, `is_active`.
- **`purchase_invoices`**: `id`, `supplier_id` (FK), `invoice_number`, `emission_date`, `total_amount`, `user_id` (FK).
- **`purchase_details`**: `id`, `invoice_id` (FK), `supply_id` (FK), `quantity_purchased`, `unit_cost`.
- **`inventory_adjustments`**: `id`, `supply_id` (FK), `user_id` (FK), `adjustment_type` (positive/negative), `quantity`, `reason` (vencimiento, rotura, consumo interno, conteo), `created_at`.

### 2.4 Salón, Mesas, Reservas y Comandas (`sectors`, `tables`, `reservations`, `orders`, `order_items`, `item_modifiers`)
- **`sectors`**: `id`, `name` (Salón Principal, Terraza, VIP).
- **`tables`**: `id`, `sector_id` (FK), `number_identifier`, `capacity`, `status` (Disponible, Reservada, Ocupada, Por cobrar), `is_active`.
- **`reservations`**: `id`, `table_id` (FK), `client_name`, `client_phone`, `reservation_time`, `status` (Activa, Cumplida, Cancelada).
- **`orders`**: `id`, `table_id` (FK), `user_id` (FK - Mesonero), `diners_count`, `client_name`, `client_tax_id`, `status` (Abierta, Enviada, Precuenta, Cobrada, Anulada), `created_at`.
- **`order_items`**: `id`, `order_id` (FK), `product_id` (FK), `quantity`, `unit_price`, `status` (Pendiente, En Preparación, Listo para Servir, Entregado, Anulado), `notes`, `destination_area` (Cocina, Barra).
- **`item_modifiers`**: `id`, `order_item_id` (FK), `modifier_name`, `additional_cost`.

> **Nota de implementación (Módulo 3):** los estados de `tables`, `orders` y `order_items` se persisten y serializan como **códigos en inglés en mayúsculas** (`AVAILABLE`, `RESERVED`, `OCCUPIED`, `TO_BILL` / `OPEN`, `SENT`, `PREBILL`, `PAID`, `CANCELLED` / `PENDING`, `PREPARING`, `READY`, `DELIVERED`, `CANCELLED`), con la etiqueta en español expuesta en `statusLabel`. La tabla de equivalencia y las reglas de serialización están en `docs/specs/diccionario_datos.md` §5.6, y el contrato de backend en `docs/specs/MODULO3_BACKEND_SPEC.md`. La entidad `reservations` queda fuera del alcance de la Fase 3.1.

### 2.5 Facturación, Pagos, IGTF y Caja (`cash_shifts`, `invoices`, `invoice_details`, `payments`, `void_invoices`, `system_config`)
- **`cash_shifts`**: `id`, `user_id` (FK Cajero), `opened_at`, `closed_at`, `initial_cash_lcu`, `initial_cash_fc`, `final_counted_cash`, `status` (Abierto, Cerrado).
- **`invoices`**: `id`, `order_id` (FK), `cash_shift_id` (FK), `sequential_number` (único consecutivo), `emission_date`, `subtotal`, `tax_amount` (IVA), `igtf_amount`, `total_amount`, `client_name`, `client_tax_id`.
- **`invoice_details`**: `id`, `invoice_id` (FK), `product_name`, `quantity`, `unit_price`, `subtotal`.
- **`payments`**: `id`, `invoice_id` (FK), `payment_method` (Efectivo LCU, Efectivo Divisa, Tarjeta Débito/Crédito, Transferencia, Pago Móvil), `amount_paid_lcu`, `amount_paid_fc`, `reference_number`, `change_given_lcu`, `change_given_fc`.
- **`void_invoices`**: `id`, `invoice_id` (FK), `user_id` (FK Administrador), `reason`, `inventory_action` (reintegrar o merma), `created_at`.
- **`system_config`**: `id`, `company_name`, `company_tax_id`, `address`, `phone`, `logo_path`, `exchange_rate`, `iva_percentage`, `igtf_percentage`.

---

## 3. Reglas de Negocio y Validaciones

1. **RN-01 (Política de consumo antes de cobro):** Ninguna comanda podrá liquidarse si mantiene ítems en estado *Pendiente* o *En Preparación*. Todos los ítems deben estar en *Listo para Servir* (o *Entregado*) o formalmente anulados.
2. **RN-02 (Cálculo de IGTF Selectivo):** El recargo por IGTF se calcula exclusivamente sobre la fracción del pago efectuada en divisas en efectivo, transferencias extranjeras o criptoactivos, excluyendo bolívares.
3. **RN-03 (Correlatividad de Comprobantes):** La numeración de facturas y notas de anulación debe ser estrictamente consecutiva, cronológica y continua, sin saltos ni duplicados.
4. **RN-04 (Custodia de Comanda):** Una comanda en curso solo puede ser modificada por el mesonero que la abrió o por el Administrador.
5. **RN-05 (Consistencia de Stock y Offline):** En línea, no se permite vender si el inventario no cubre la receta. Excepcionalmente, en sincronización offline, se permiten saldos negativos transitorios que generan alertas de quiebre de stock.
6. **RN-06 (Unicidad de Cuenta por Mesa):** Cada mesa física admite una única comanda activa simultánea.
7. **RN-07 (Inalterabilidad Post-Cierre):** Las facturas emitidas son inmutables; no se pueden editar ni eliminar físicamente. Las reversiones requieren notas de anulación autorizadas por el Administrador.
8. **RN-08 (Turno de Caja Obligatorio):** Todo cobro y emisión de factura exige que el cajero tenga un turno de caja formalmente abierto y activo.

---

## 4. Criterios de Aceptación y Flujos de Pantallas

### 4.1 Pantalla de Inicio y Autenticación (`1.PantallaLogin.png`)
- **Objetivo:** Controlar el acceso al sistema mediante credenciales, cifrado y selección de rol/terminal.
- **Flujo paso a paso:**
  1. El usuario ingresa a la PWA y visualiza el formulario de login.
  2. Introduce su `username` y `password`.
  3. El sistema valida contra la base de datos usando `bcrypt`/`Argon2`.
  4. Si las credenciales son correctas, se genera un token JWT (expiración de 12 horas) y se redirige al usuario a su vista correspondiente según su rol (Mesonero -> Mapa de Mesas; Cocina -> KDS; Cajero -> Caja; Administrador -> Panel de Control).
  5. Ante datos incorrectos, se muestra mensaje de error sin revelar detalles de existencia del usuario.

### 4.2 Pantalla de Atención y Mesas (`2-1.PantallaAtencion-Mesas.png`)
- **Objetivo:** Gestionar el salón, sectores, reservas, estados de mesas y apertura de comandas (modo online y offline).
- **Flujo paso a paso:**
  1. El mesonero visualiza el mapa de mesas agrupadas por sector (Salón, Terraza, VIP) con indicadores de color según estado (*Disponible*: verde, *Reservada*: amarillo, *Ocupada*: rojo, *Por cobrar*: azul).
  2. Selecciona una mesa disponible, indica el número de comensales y opcionalmente el cliente.
  3. El sistema abre la comanda y cambia el estado de la mesa a *Ocupada*.
  4. El mesonero agrega productos del menú, especificando cantidades y notas especiales.
  5. Al confirmar, el sistema reserva stock y transmite los ítems a cocina/barra (soportando operación offline con IndexedDB).

### 4.3 Pantalla de Cocina / KDS (`2-2.PantallaCocina.png`)
- **Objetivo:** Mostrar en tiempo real los pedidos pendientes para su preparación en cocina o barra.
- **Flujo paso a paso:**
  1. El cocinero visualiza la cola cronológica de órdenes con sus ítems, modificadores y tiempo transcurrido.
  2. Al iniciar la preparación, presiona el botón para cambiar el estado del ítem a *En Preparación* (en este momento el sistema deduce automáticamente los insumos del inventario según la receta).
  3. Al terminar la preparación, presiona el botón para marcar el ítem como *Listo para Servir*.
  4. La interfaz del mesonero recibe la notificación visual instantánea.

### 4.4 Pantalla de Facturación y Caja (`2-3.PantallaFacturacion.png`)
- **Objetivo:** Gestionar turnos de caja, precuentas, cobros multimoneda, pagos mixtos con IGTF y emisión de comprobantes.
- **Flujo paso a paso:**
  1. El cajero abre su turno de caja registrando el fondo inicial en moneda local y divisas.
  2. El cajero o mesonero selecciona una mesa en estado *Ocupada* y solicita la emisión de la **precuenta**.
  3. El sistema calcula subtotales, IVA y total en moneda base y divisas según la tasa de cambio vigente, cambiando el estado de la mesa a *Por cobrar*.
  4. El cajero selecciona la comanda para procesar el cobro, verificando que tenga un turno de caja activo.
  5. Ingresa los montos por cada método de pago (efectivo LCU, divisas, tarjeta, pago móvil). Si hay pago en divisa en efectivo, el sistema calcula automáticamente el IGTF selectivo.
  6. Si el pago excede el total, el sistema calcula el vuelto exacto indicando denominación y moneda.
  7. Al confirmar, se genera el número correlativo de factura único, se liberan las mesas a *Disponible* y se imprime el comprobante.

### 4.5 Pantalla de Inventario y Almacén (`2-4.PantallaInventario.png`)
- **Objetivo:** Consultar y ajustar existencias de insumos, compras a proveedores y recetas.
- **Flujo paso a paso:**
  1. El administrador visualiza la lista de insumos con su stock actual, unidad base y costo unitario.
  2. El sistema resalta visualmente los insumos cuyo stock está por debajo del mínimo configurado.
  3. El administrador puede registrar facturas de compra de proveedores para incrementar el inventario y actualizar el costo promedio ponderado, o realizar ajustes manuales por mermas con motivo formal.

### 4.6 Pantalla de Configuración y Parámetros (`2-5.PantallaConfiguracion.png`)
- **Objetivo:** Administrar los parámetros generales del sistema (empresa, tasas de cambio, alícuotas fiscales, usuarios, terminales, respaldos).
- **Flujo paso a paso:**
  1. El administrador accede al módulo de configuración.
  2. Modifica la tasa de cambio oficial, porcentajes de IVA o IGTF, o datos fiscales del restaurante.
  3. Registra o edita usuarios, roles y terminales autorizados.
  4. Guarda los cambios, aplicándose de forma inmediata en las transacciones subsiguientes.

---

## 5. Checklist de Avance por los 6 Módulos Oficiales

### Módulo 1: Infraestructura, Seguridad y Autenticación (Fase 1)
- [ ] **CH-M01-01 (Must Have):** Configurar arquitectura base PWA (Service Workers, Web App Manifest, soporte HTTPS/TLS 1.3 y almacenamiento IndexedDB en cliente) [RF-01, RNF-01, RNF-05, RNF-07].
- [ ] **CH-M01-02 (Must Have):** Implementar modelo de base de datos relacional central y esquema local offline con control de sincronización por estampas de tiempo UTC [RNF-01, RNF-09, RNF-10].
- [ ] **CH-M01-03 (Must Have):** Desarrollar servicio de autenticación con contraseñas cifradas mediante hash unidireccional con sal (bcrypt / Argon2) y emisión de tokens JWT (expiración de 12 horas) [RF-01, RNF-04, RNF-05].
- [ ] **CH-M01-04 (Must Have):** Implementar Control de Acceso Basado en Roles (RBAC) para restringir vistas y operaciones según perfil (Administrador, Mesonero, Cocina/Barra, Cajero) [RF-02].
- [ ] **CH-M01-05 (Must Have):** Desarrollar interfaz y lógica de gestión de cuentas de usuario y control explícito de cierre de sesión con validación de comandas abiertas [RF-03, RF-05].
- [ ] **CH-M01-06 (Should Have):** Desarrollar módulo de registro, autorización y baja de terminales y dispositivos asignados por área operativa [RF-04].
- [ ] **CH-M01-07 (Must Have):** Implementar respaldos automáticos incrementales y copias completas diarias para garantizar RPO < 1 hora y RTO < 15 minutos [RNF-10].

### Módulo 2: Catálogo, Menú, Inventario de Insumos y Recetas (Fase 2)
- [ ] **CH-M02-01 (Must Have):** Implementar la administración de categorías del menú (crear, consultar, modificar, activar/desactivar) [RF-06].
- [ ] **CH-M02-02 (Must Have):** Desarrollar el registro y gestión de productos simples de venta directa con precio base y existencia inicial [RF-07].
- [ ] **CH-M02-03 (Must Have):** Desarrollar la administración de productos compuestos (recetas) con desglose de insumos, cantidades y unidades de medida base [RF-08].
- [ ] **CH-M02-04 (Must Have):** Implementar control dinámico de disponibilidad para inhabilitar visualmente productos agotados o sin insumos suficientes en comandas [RF-09, RN-05].
- [ ] **CH-M02-05 (Could Have):** Desarrollar configuración de tarifas y promociones programadas por porcentaje o precio fijo con vigencia temporal [RF-10].
- [ ] **CH-M02-06 (Must Have):** Desarrollar administración de insumos y materias primas con unidades de base, unidad de compra y factor de conversión [RF-25].
- [ ] **CH-M02-07 (Should Have):** Implementar registro de proveedores comerciales y directorio fiscal (RIF, razón social, contacto) [RF-26].
- [ ] **CH-M02-08 (Must Have):** Implementar registro de facturas de compra y entrada de inventario con actualización automática del costo promedio ponderado [RF-27].
- [ ] **CH-M02-09 (Must Have):** Desarrollar deducción automática de existencias al pasar pedidos a "En Preparación" o confirmación directa [RF-28].
- [ ] **CH-M02-10 (Should Have):** Desarrollar ajustes manuales de inventario y registro obligatorio de mermas con motivos formales y auditoría [RF-29].

### Módulo 3: Gestión de Mesas, Reservas y Captura de Comandas (Fase 3)
- [ ] **CH-M03-01 (Must Have):** Implementar administración y distribución física de mesas (número, sector/ambiente, capacidad, estado operativo) [RF-11].
- [ ] **CH-M03-02 (Must Have):** Desarrollar ciclo de estados de mesa (Disponible, Reservada, Ocupada, Por cobrar) con bloqueo de apertura a mesas no disponibles [RF-12].
- [ ] **CH-M03-03 (Must Have):** Desarrollar apertura y asignación de comanda asociada a mesas, número de comensales e identificación de cliente [RF-13].
- [ ] **CH-M03-04 (Must Have):** Implementar control de acceso y custodia de comandas para restringir adiciones al mesonero creador o administrador [RF-14, RN-04].
- [ ] **CH-M03-05 (Should Have):** Desarrollar reasignación, traslado o fusión de comandas entre mesas con liberación de origen [RF-15].
- [ ] **CH-M03-06 (Must Have):** Implementar adición de ítems a la comanda con cantidades, notas de preparación y guarniciones/modificadores [RF-16].
- [ ] **CH-M03-07 (Must Have):** Desarrollar anulación o disminución de ítems con validación de estado previo (libre antes de enviar, requiere autorización y motivo si está en preparación/listo, con registro de merma) [RF-17].
- [ ] **CH-M03-08 (Must Have):** Implementar captura de comandas y operación local en modo offline (IndexedDB) con sincronización asíncrona robusta y resolución de conflictos por timestamp [RNF-01, RNF-09].

### Módulo 4: Despacho a Cocina y Barra - KDS (Fase 4)
- [ ] **CH-M04-01 (Should Have):** Desarrollar parametrización de áreas de preparación (Cocina general / Barra) y asociación con categorías del menú [RF-18].
- [ ] **CH-M04-02 (Must Have):** Implementar transmisión y emisión de comandas a despacho con división automática por destino y reserva temporal de insumos [RF-19].
- [ ] **CH-M04-03 (Must Have):** Desarrollar pantallas KDS y colas de preparación cronológicas para actualización de estados ("En Preparación", "Listo para Servir") con notificación visual en sala [RF-20].

### Módulo 5: Turnos de Caja, Pagos Mixtos, IGTF y Facturación (Fase 5)
- [ ] **CH-M05-01 (Must Have):** Desarrollar apertura, arqueo y cierre de turnos de caja con control de fondo inicial en moneda local/divisas y cálculo de sobrantes/faltantes [RF-34, RN-08].
- [ ] **CH-M05-02 (Must Have):** Implementar generación y emisión de precuenta detallada con subtotales, impuestos y cambio de estado de mesa a "Por cobrar" [RF-21].
- [ ] **CH-M05-03 (Must Have):** Desarrollar motor de liquidación multimoneda, cálculo de base imponible, IVA y recargo IGTF aplicable exclusivamente sobre pagos en divisas [RF-22, RN-02].
- [ ] **CH-M05-04 (Must Have):** Implementar registro de cobros con métodos mixtos (efectivo local/divisas, tarjetas, transferencias, pago móvil), validación de referencias y cálculo/registro exacto de vuelto entregado [RF-23].
- [ ] **CH-M05-05 (Must Have):** Implementar emisión de comprobante administrativo de venta con correlativo único consecutivo, datos fiscales, cierre de comanda y liberación de mesa [RF-24, RN-03, RN-06, RN-07].
- [ ] **CH-M05-06 (Must Have):** Implementar emisión exclusiva por administrador de comprobantes de anulación / notas de ajuste con motivo, reversión de caja y opción de reintegración a inventario o merma [RF-35].

### Módulo 6: Parametrización, Reportes y Exportación (Fase 6)
- [ ] **CH-M06-01 (Must Have):** Desarrollar parametrización de identidad del establecimiento (razón social, RIF, dirección, logo) [RF-30].
- [ ] **CH-M06-02 (Must Have):** Implementar configuración de tasas de cambio vigentes, alícuotas de IVA y porcentajes de recargo IGTF [RF-31].
- [ ] **CH-M06-03 (Should Have):** Desarrollar generación de reportes operativos y balance de caja consolidados con filtros por fecha, cajero y turno [RF-32].
- [ ] **CH-M06-04 (Should Have):** Implementar exportación de datos transaccionales (ventas, compras, anulaciones) a formatos estándar abiertos (.CSV y .XLSX) para auditoría externa [RF-33].
