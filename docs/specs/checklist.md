# Especificación Técnica: Checklist de Desarrollo - RestaurantePWA

Este documento presenta el checklist detallado de desarrollo estructurado por fases y requerimientos basados en el estándar IEEE 830, el documento de requisitos aprobado y las especificaciones técnicas del sistema **RestaurantePWA** (incluyendo turnos de caja, notas de anulación, IGTF selectivo, reservas y sincronización offline).

Los elementos están clasificados según la metodología **MoSCoW** (Must Have, Should Have, Could Have) y agrupados por módulos funcionales.

---

## Estructura de Fases del Proyecto

- **Fase 1:** Núcleo de Infraestructura, Seguridad, Autenticación y Base de Datos Local/Remota.
- **Fase 2:** Módulo de Catálogo, Menú, Inventario de Insumos y Recetas.
- **Fase 3:** Gestión de Mesas, Reservas y Captura de Comandas (Modo Online y Offline PWA).
- **Fase 4:** Despacho a Cocina/Barra (KDS y Cola de Impresión).
- **Fase 5:** Módulo de Caja, Turnos, Pagos Mixtos, IGTF Selectivo y Facturación/Anulaciones.
- **Fase 6:** Administración de Compras, Proveedores, Reportes, Exportaciones y Parametrización.

---

## Módulo 1: Infraestructura, Seguridad y Autenticación (Fase 1)

- [x] **CH-M01-01 (Must Have):** Configurar arquitectura base PWA (Service Workers, Web App Manifest, soporte HTTPS/TLS 1.3 y almacenamiento IndexedDB en cliente) [RF-01, RNF-01, RNF-05, RNF-07]. **Adicional:** Configurar Vite y Spring Boot para que escuchen en 0.0.0.0, habiliten HTTPS local (o proxy seguro para Service Workers en LAN) y verifiquen que index.html no tenga enlaces externos. Toda dependencia debe instalarse localmente en node_modules; está prohibido cargar recursos desde CDNs externos.
- [x] **CH-M01-02 (Must Have):** Implementar modelo de base de datos relacional central y esquema local offline con control de sincronización por estampas de tiempo UTC [RNF-01, RNF-09, RNF-10].
- [x] **CH-M01-03 (Must Have):** Desarrollar servicio de autenticación con contraseñas cifradas mediante hash unidireccional con sal (bcrypt / Argon2) y emisión de tokens JWT (expiración de 12 horas) [RF-01, RNF-04, RNF-05].
- [x] **CH-M01-04 (Must Have):** Implementar Control de Acceso Basado en Roles (RBAC) para restringir vistas y operaciones según perfil (Administrador, Mesonero, Cocina/Barra, Cajero) [RF-02].
- [x] **CH-M01-05 (Must Have):** Desarrollar interfaz y lógica de gestión de cuentas de usuario y control explícito de cierre de sesión con validación de comandas abiertas [RF-03, RF-05].
- [x] **CH-M01-06 (Should Have):** Desarrollar módulo de registro, autorización y baja de terminales y dispositivos asignados por área operativa [RF-04].
- [x] **CH-M01-07 (Must Have):** Implementar respaldos automáticos incrementales y copias completas diarias para garantizar RPO < 1 hora y RTO < 15 minutos [RNF-10].

---

## Módulo 2: Catálogo, Menú, Inventario de Insumos y Recetas (Fase 2)

- [x] **CH-M02-01 (Must Have):** Implementar la administración de categorías del menú (crear, consultar, modificar, activar/desactivar) [RF-06].
- [x] **CH-M02-02 (Must Have):** Desarrollar el registro y gestión de productos simples de venta directa con precio base y existencia inicial [RF-07].
- [x] **CH-M02-03 (Must Have):** Desarrollar la administración de productos compuestos (recetas) con desglose de insumos, cantidades y unidades de medida base [RF-08].
- [x] **CH-M02-04 (Must Have):** Implementar control dinámico de disponibilidad para inhabilitar visualmente productos agotados o sin insumos suficientes en comandas [RF-09, RN-05].
- [x] **CH-M02-05 (Could Have):** Desarrollar configuración de tarifas y promociones programadas por porcentaje o precio fijo con vigencia temporal [RF-10].
- [ ] **CH-M02-06 (Must Have):** Desarrollar administración de insumos y materias primas con unidades de base, unidad de compra y factor de conversión.
- [x] **CH-M02-07 (Should Have):** Implementar registro de proveedores comerciales y directorio fiscal (RIF, razón social, contacto) [RF-26].
- [x] **CH-M02-08 (Must Have):** Implementar registro de facturas de compra y entrada de inventario con actualización automática del costo promedio ponderado [RF-27].
- [ ] **CH-M02-09 (Must Have):** Desarrollar deducción automática de existencias al pasar pedidos a En Preparación o confirmación directa [RF-28]. **Nota:** la deducción al pasar a `PREPARING` (compuestos por receta, simples directos) queda especificada en la Fase 4.1 (`docs/specs/MODULO4_BACKEND_SPEC.md` §4.4.3/§6.2); el disparador alterno «confirmación directa sin cocina» se declara diferido (§11.10 de esa especificación). La casilla no se marca hasta cerrar y validar esa fase.
- [x] **CH-M02-10 (Should Have):** Desarrollar ajustes manuales de inventario y registro obligatorio de mermas con motivos formales y auditoría [RF-29].

---

## Módulo 3: Gestión de Mesas, Reservas y Captura de Comandas (Fase 3)

> **Estado de la Fase 3.1 (solo backend):** especificada en `docs/specs/MODULO3_BACKEND_SPEC.md`. Las casillas de este módulo **no se marcan** hasta completar también la Fase 3.2 (frontend PWA: mapa de mesas, IndexedDB y cola de sincronización). Alcance diferido: reservas formales (`reservations`) fuera de esta fase; KDS y deducción de stock en M4; precuenta fiscal y cobro en M5.

- [ ] **CH-M03-01 (Must Have):** Implementar administración y distribución física de mesas (número, sector/ambiente, capacidad, estado operativo) [RF-11]. **Backend (Fase 3.1):** `GET/POST/PUT/DELETE /api/sectors` y `/api/tables`, `PATCH /api/tables/{id}/status`.
- [ ] **CH-M03-02 (Must Have):** Desarrollar ciclo de estados de mesa (Disponible, Reservada, Ocupada, Por cobrar) con bloqueo de apertura a mesas no disponibles [RF-12]. **Backend (Fase 3.1):** estados `AVAILABLE`, `RESERVED`, `OCCUPIED`, `TO_BILL`; bloqueo en `POST /api/orders`.
- [ ] **CH-M03-03 (Must Have):** Desarrollar apertura y asignación de comanda asociada a mesas, número de comensales e identificación de cliente [RF-13]. **Backend (Fase 3.1):** `POST /api/orders` con `clientUuid` idempotente.
- [ ] **CH-M03-04 (Must Have):** Implementar control de acceso y custodia de comandas para restringir adiciones al mesonero creador o administrador [RF-14, RN-04]. **Backend (Fase 3.1):** validación de custodia con respuesta 403.
- [ ] **CH-M03-05 (Should Have):** Desarrollar reasignación, traslado o fusión de comandas entre mesas con liberación de origen [RF-15]. **Backend (Fase 3.1):** `POST /api/orders/{id}/transfer` y `/merge`.
- [ ] **CH-M03-06 (Must Have):** Implementar adición de ítems a la comanda con cantidades, notas de preparación y guarniciones/modificadores [RF-16]. **Backend (Fase 3.1):** `POST /api/orders/{id}/items` con `item_modifiers`.
- [ ] **CH-M03-07 (Must Have):** Desarrollar anulación o disminución de ítems con validación de estado previo (libre antes de enviar, requiere autorización y motivo si está en preparación/listo, con registro de merma) [RF-17]. **Backend (Fase 3.1):** `PATCH`/`DELETE /api/orders/{id}/items/{itemId}` con `authorizedByUserId`, `reason` e `isWaste`.
- [ ] **CH-M03-08 (Must Have):** Implementar captura de comandas y operación local en modo offline (IndexedDB) con sincronización asíncrona robusta y resolución de conflictos por timestamp [RNF-01, RNF-09]. **Backend (Fase 3.1):** `POST /api/orders/sync` con idempotencia por `clientUuid` y resolución por `updatedAt` UTC. **Pendiente:** IndexedDB y cola offline en el cliente.

---

## Módulo 4: Despacho a Cocina y Barra - KDS (Fase 4)

> **Estado de la Fase 4.1 (solo backend):** especificada en `docs/specs/MODULO4_BACKEND_SPEC.md`. Las casillas de este módulo **no se marcan** hasta completar también la Fase 4.2 (frontend PWA: pantallas KDS por área, botones de cocina y notificación visual en sala). Alcance diferido: cola de impresión térmica fuera de esta fase (solo pantalla KDS, ver §11.1 de la especificación); la notificación «instantánea» se sirve como endpoint consultable por polling (§11.17); precuenta fiscal y cobro en M5.

- [ ] **CH-M04-01 (Should Have):** Desarrollar parametrización de áreas de preparación (Cocina general / Barra) y asociación con categorías del menú [RF-18]. **Backend (Fase 4.1):** `GET/POST/PUT/DELETE /api/preparation-areas` (tabla `preparation_areas` con semilla `Cocina`/`Barra`) y `destinationArea` opcional en categorías como valor por defecto del producto.
- [ ] **CH-M04-02 (Must Have):** Implementar transmisión y emisión de comandas a despacho con división automática por destino y reserva temporal de insumos [RF-19]. **Backend (Fase 4.1):** la transmisión es la transición `OPEN→SENT` de `PATCH /api/orders/{id}/status`, que valida stock, crea filas en `supply_reservations` y sella `sentAt`; la «división por destino» es el snapshot `destinationArea` de cada ítem + el filtro `?area=` del KDS.
- [ ] **CH-M04-03 (Must Have):** Desarrollar pantallas KDS y colas de preparación cronológicas para actualización de estados (En Preparación, Listo para Servir) con notificación visual en sala [RF-20]. **Backend (Fase 4.1):** `GET /api/kds/queue?area=` (FIFO por `sentAt`), `GET /api/kds/notifications` (fuente de la notificación en sala) y transiciones `PENDING→PREPARING→READY` por `ROLE_kitchen` en `PATCH /api/orders/{id}/items/{itemId}`, con deducción de existencias al `PREPARING` (RF-28). **Pendiente:** pantallas KDS, cronómetro y notificación visual en la PWA (Fase 4.2).

---

## Módulo 5: Turnos de Caja, Pagos Mixtos, IGTF y Facturación (Fase 5)

> **Estado de la Fase 5.1 (solo backend):** especificada en `docs/specs/MODULO5_BACKEND_SPEC.md`. Las casillas de este módulo **no se marcan** hasta completar también la Fase 5.2 (frontend PWA: pantalla de caja, precuenta, cobro mixto con IGTF, arqueo e impresión por servicios estándar del navegador/servidor). Alcance diferido: reportes y balance de caja consolidado y exportación .CSV/.XLSX en M6 (RF-32/RF-33); parametrización UI completa en M6 (CH-M06-01/02; en 5.1 solo el CRUD mínimo de `system_config`); cola de impresión térmica (diferida desde M4 §11.1). Decisiones ratificadas por el usuario (27-11-2026): modelo del IGTF verificado contra el diagrama de secuencia (cobrado en Bs aparte de los pagos registrados, arqueo con `+igtfAmount`); nota de anulación con correlativo propio `ANU-%06d` emitida en 5.1; sello de la tasa de cambio (`invoices.exchange_rate`) en cada factura. Nota de regresión: `PATCH /api/orders/{id}/status` a `PAID` queda derogado (el cobro es `POST /api/orders/{id}/payments`); único caso de prueba previo afectado: O-33 de M3.

- [ ] **CH-M05-01 (Must Have):** Desarrollar apertura, arqueo y cierre de turnos de caja con control de fondo inicial en moneda local/divisas y cálculo de sobrantes/faltantes [RF-34, RN-08]. **Backend (Fase 5.1):** `POST/GET /api/cash-shifts`, `GET /api/cash-shifts/active`, `GET /api/cash-shifts/{id}` y `POST /api/cash-shifts/{id}/close` con acta de arqueo (spec §4.2/§6.4).
- [ ] **CH-M05-02 (Must Have):** Implementar generación y emisión de precuenta detallada con subtotales, impuestos y cambio de estado de mesa a Por cobrar [RF-21]. **Backend (Fase 5.1):** `POST /api/orders/{id}/prebill` idempotente (reusa la transición `→PREBILL` de M3; equivalentes FC y datos de la empresa, spec §4.3).
- [ ] **CH-M05-03 (Must Have):** Desarrollar motor de liquidación multimoneda, cálculo de base imponible, IVA y recargo IGTF aplicable exclusivamente sobre pagos en divisas [RF-22, RN-02]. **Backend (Fase 5.1):** motor de liquidación del spec §6.2/§6.3 (subtotal → IVA → total → IGTF sobre `CASH_FC` cobrado en Bs aparte → vuelto) con `GET/PUT /api/system-config` (§4.7).
- [ ] **CH-M05-04 (Must Have):** Implementar registro de cobros con métodos mixtos (efectivo local/divisas, tarjetas, transferencias, pago móvil), validación de referencias y cálculo/registro exacto de vuelto entregado [RF-23]. **Backend (Fase 5.1):** `POST /api/orders/{id}/payments` (spec §4.4): coherencia por método, `referenceNumber` obligatorio en electrónicos, cobertura y vuelto en el último pago en efectivo.
- [ ] **CH-M05-05 (Must Have):** Implementar emisión de comprobante administrativo de venta con correlativo único consecutivo, datos fiscales, cierre de comanda y liberación de mesa [RF-24, RN-03, RN-06, RN-07]. **Backend (Fase 5.1):** efecto atómico del cobro (spec §4.4.4): factura `FAC-%06d` con `exchangeRate` sellada + detalles + pagos + comanda `PAID` + mesa `AVAILABLE`; consulta en `GET /api/invoices` (§4.5).
- [ ] **CH-M05-06 (Must Have):** Implementar emisión exclusiva por administrador de comprobantes de anulación / notas de ajuste con motivo, reversión de caja y opción de reintegración a inventario o merma [RF-35]. **Backend (Fase 5.1):** `POST /api/invoices/{id}/void` (spec §4.6), solo admin, con nota `ANU-%06d` (ratificada por el usuario), `REINTEGRATE`/`WASTE` y reversión de ingresos del turno (§6.5).

---

## Módulo 6: Parametrización, Reportes y Exportación (Fase 6)

> **Estado del Módulo 6 (Fases 6.1 y 6.2, cerrado el 27-11-2026):** el backend de CH-M06-01..04 se cerró en la Fase 6.1 (tag `checkpoint-module6-backend`). La Fase 6.2 cerró la UI PWA: vista de Reportes y Exportación (`#/reportes`, admin), panel de Configuración con carga/previsualización del logotipo (`#/configuracion`, admin), clientes API (`api/reports.ts`, `api/exports.ts`, `api/systemConfig.ts` + `apiFetchRaw`) y pruebas de integración Vitest contra el backend real levantado en `0.0.0.0:8080`. Cierre verificado: `npx tsc --noEmit` 0 errores, `npm run build` OK, `npx vitest run` 100 % verde (127 tests: 107 previas + 20 nuevas). Tag de cierre: `checkpoint-module6-ok`.

- [x] **CH-M06-01 (Must Have):** Desarrollar parametrización de identidad del establecimiento (razón social, RIF, dirección, logo) [RF-30].
- [x] **CH-M06-02 (Must Have):** Implementar configuración de tasas de cambio vigentes, alícuotas de IVA y porcentajes de recargo IGTF [RF-31].
- [x] **CH-M06-03 (Should Have):** Desarrollar generación de reportes operativos y balance de caja consolidados con filtros por fecha, cajero y turno [RF-32].
- [x] **CH-M06-04 (Should Have):** Implementar exportación de datos transaccionales (ventas, compras, anulaciones) a formatos estándar abiertos (.CSV y .XLSX) para auditoría externa [RF-33].

---

## Módulo 7: Reservas Formales (Fase 7)

> **Estado de la Fase 7.2 (solo frontend):** implementada el 27-11-2026 — libro de reservas (#/reservas), integración en el salón (indicador de reserva + Sentar reserva) y pruebas de integración Vitest contra el backend real. Sistema funcional completo (Fases 7.1 + 7.2).

- [x] **Reservas formales (alcance diferido de M3 §11.11, sin código CH propio):** CRUD `/api/reservations` con vigencia futura (RN-R1), mesa reservable (RN-R2), múltiples reservas activas por mesa (RN-R3), auto-liberación perezosa con gracia de 15 minutos (RN-R4), cancelación lógica (RN-R5), conversión reserva→comanda reutilizando el flujo de comandas M3 (RN-R6), edición restringida (RN-R7) y RBAC (RN-R8). Incluye los pendientes del Módulo 6: CORS `Content-Disposition` y hardening del logotipo H-03 (magic bytes PNG/JPG/WEBP + `X-Content-Type-Options: nosniff`).

---
## Resumen de Cobertura MoSCoW

| Prioridad | Cantidad de Ítems del Checklist | Porcentaje Estimado |
| :--- | :--- | :--- |
| **Must Have (Alta)** | 35 | ~78% |
| **Should Have (Media)** | 9 | ~20% |
| **Could Have (Baja)** | 1 | ~2% |
| **Total** | **45** | **100%** |
