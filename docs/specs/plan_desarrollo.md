# Plan de Desarrollo Detallado - Sistema PWA de Restaurantes (SIMESA)

**Estándar de Referencia:** IEEE 830 / ISO/IEC/IEEE 29148  
**Versión:** 2.0  
**Fecha:** Noviembre 2026  
**Documento Fuente:** Especificación General Consolidada (`docs/specs/especificacion_general.md`), Checklist (`docs/specs/checklist.md`) y Requisitos IEEE (`docs/requerimentos/RestaurantePWA_Especificacion_Requisitos_IEEE.docx`).

---

## 1. Introducción y Objetivo del Plan

El presente documento establece el **Plan de Desarrollo Detallado por Módulos** para la implementación del sistema **SIMESA (Sistema Integral de Mesas, Salón y Almacén)**. Este plan desglosa la construcción del software en fases modulares estrictamente alineadas con los Requisitos Funcionales (RF), Requerimientos No Funcionales (RNF), Reglas de Negocio (RN), flujos de pantallas, el modelo de datos consolidado y los códigos de checklist oficial (`CH-M01-01` al `CH-M06-04`), garantizando que no se introduzcan funcionalidades fuera del alcance aprobado.

---

## 2. Estructura de Módulos de Desarrollo (6 Módulos Oficiales)

El desarrollo del sistema se organiza en **6 módulos funcionales**, estructurados en función de su criticidad operativa (esquema MoSCoW) y dependencias técnicas:

---

### Módulo 1: Infraestructura, Seguridad y Autenticación (Fase 1)
- **Objetivo:** Configurar la arquitectura base PWA, bases de datos local/remota, seguridad de acceso, cifrado de credenciales, control RBAC y respaldos automáticos.
- **Alcance y Componentes (Checklist CH-M01-01 a CH-M01-07):**
  - **CH-M01-01 (Must Have):** Configuración de arquitectura base PWA (Service Workers, Web App Manifest, HTTPS/TLS 1.3 y IndexedDB) [RF-01, RNF-01, RNF-05, RNF-07].
  - **CH-M01-02 (Must Have):** Modelo de base de datos relacional central y esquema local offline con sincronización por estampas de tiempo UTC [RNF-01, RNF-09, RNF-10].
  - **CH-M01-03 (Must Have):** Servicio de autenticación con contraseñas hasheadas (`bcrypt` / `Argon2`) y emisión de tokens JWT (expiración de 12 horas) [RF-01, RNF-04, RNF-05].
  - **CH-M01-04 (Must Have):** Control de Acceso Basado en Roles (RBAC) para perfiles (Administrador, Mesonero, Cocina/Barra, Cajero) [RF-02].
  - **CH-M01-05 (Must Have):** Gestión de cuentas de usuario y control explícito de cierre de sesión con validación de comandas abiertas [RF-03, RF-05].
  - **CH-M01-06 (Should Have):** Registro, autorización y baja de terminales y dispositivos asignados por área operativa [RF-04].
  - **CH-M01-07 (Must Have):** Respaldos automáticos incrementales y copias completas diarias para garantizar RPO < 1 hora y RTO < 15 minutos [RNF-10].
- **Reglas de Negocio Asociadas:** RN-04.
- **Pantallas de Referencia:** `1.PantallaLogin.png`.

---

### Módulo 2: Catálogo, Menú, Inventario de Insumos y Recetas (Fase 2)
- **Objetivo:** Administrar el catálogo de productos, recetas compuestas, control de disponibilidad por stock, insumos, compras a proveedores y mermas.
- **Alcance y Componentes (Checklist CH-M02-01 a CH-M02-10):**
  - **CH-M02-01 (Must Have):** Administración de categorías del menú (crear, consultar, modificar, activar/desactivar) [RF-06].
  - **CH-M02-02 (Must Have):** Registro y gestión de productos simples de venta directa con precio base y existencia inicial [RF-07].
  - **CH-M02-03 (Must Have):** Administración de productos compuestos (recetas) con desglose de insumos, cantidades y unidades de medida base [RF-08].
  - **CH-M02-04 (Must Have):** Control dinámico de disponibilidad para inhabilitar visualmente productos agotados o sin insumos suficientes en comandas [RF-09, RN-05].
  - **CH-M02-05 (Could Have):** Configuración de tarifas y promociones programadas por porcentaje o precio fijo con vigencia temporal [RF-10].
  - **CH-M02-06 (Must Have):** Administración de insumos y materias primas con unidades de base, unidad de compra y factor de conversión [RF-25].
  - **CH-M02-07 (Should Have):** Registro de proveedores comerciales y directorio fiscal (RIF, razón social, contacto) [RF-26].
  - **CH-M02-08 (Must Have):** Registro de facturas de compra y entrada de inventario con actualización automática del costo promedio ponderado [RF-27].
  - **CH-M02-09 (Must Have):** Deducción automática de existencias al pasar pedidos a "En Preparación" o confirmación directa [RF-28].
  - **CH-M02-10 (Should Have):** Ajustes manuales de inventario y registro obligatorio de mermas con motivos formales y auditoría [RF-29].
- **Reglas de Negocio Asociadas:** RN-05.
- **Pantallas de Referencia:** `2-4.PantallaInventario.png`.

---

### Módulo 3: Gestión de Mesas, Reservas y Captura de Comandas (Fase 3)
- **Objetivo:** Proveer la interfaz para la gestión del salón, reservas, estados de mesas, apertura de comandas, adición de ítems y operación offline robusta.
- **Alcance y Componentes (Checklist CH-M03-01 a CH-M03-08):**
  - **CH-M03-01 (Must Have):** Administración y distribución física de mesas (número, sector/ambiente, capacidad, estado operativo) [RF-11].
  - **CH-M03-02 (Must Have):** Ciclo de estados de mesa (Disponible, Reservada, Ocupada, Por cobrar) con bloqueo de apertura a mesas no disponibles [RF-12].
  - **CH-M03-03 (Must Have):** Apertura y asignación de comanda asociada a mesas, número de comensales e identificación de cliente [RF-13].
  - **CH-M03-04 (Must Have):** Control de acceso y custodia de comandas para restringir adiciones al mesonero creador o administrador [RF-14, RN-04].
  - **CH-M03-05 (Should Have):** Reasignación, traslado o fusión de comandas entre mesas con liberación de origen [RF-15].
  - **CH-M03-06 (Must Have):** Adición de ítems a la comanda con cantidades, notas de preparación y guarniciones/modificadores [RF-16].
  - **CH-M03-07 (Must Have):** Anulación o disminución de ítems con validación de estado previo (libre antes de enviar, requiere autorización y motivo si está en preparación/listo, con registro de merma) [RF-17].
  - **CH-M03-08 (Must Have):** Captura de comandas y operación local en modo offline (IndexedDB) con sincronización asíncrona robusta y resolución de conflictos por timestamp [RNF-01, RNF-09].
- **Reglas de Negocio Asociadas:** RN-01, RN-04, RN-05, RN-06.
- **Pantallas de Referencia:** `2-1.PantallaAtencion-Mesas.png`.
- **Nota de alcance Fase 3.1 (solo backend):** la especificación técnica de backend de este módulo está en `docs/specs/MODULO3_BACKEND_SPEC.md`. La fase 3.1 cubre entidades, enumeraciones, contrato REST, custodia (RN-04), unicidad de cuenta por mesa (RN-06), anulación con autorización y merma (RF-17) y sincronización offline idempotente por `clientUuid` con resolución por `updatedAt` UTC. Quedan para la Fase 3.2 el mapa de mesas, IndexedDB y la cola de sincronización en la PWA; para M4 el KDS y la deducción de stock por receta; para M5 la precuenta fiscal y el cobro. Las reservas formales (`reservations`) quedan fuera de alcance y solo se admite marcar una mesa como `RESERVED` manualmente.

---

### Módulo 4: Despacho a Cocina y Barra - KDS (Fase 4)
- **Objetivo:** Automatizar la recepción, transmisión y seguimiento de comandas en áreas de preparación (Cocina / Barra) mediante pantallas KDS.
- **Alcance y Componentes (Checklist CH-M04-01 a CH-M04-03):**
  - **CH-M04-01 (Should Have):** Parametrización de áreas de preparación (Cocina general / Barra) y asociación con categorías del menú [RF-18].
  - **CH-M04-02 (Must Have):** Transmisión y emisión de comandas a despacho con división automática por destino y reserva temporal de insumos [RF-19].
  - **CH-M04-03 (Must Have):** Pantallas KDS y colas de preparación cronológicas para actualización de estados ("En Preparación", "Listo para Servir") con notificación visual en sala [RF-20].
- **Reglas de Negocio Asociadas:** RN-01.
- **Pantallas de Referencia:** `2-2.PantallaCocina.png`.

---

### Módulo 5: Turnos de Caja, Pagos Mixtos, IGTF y Facturación (Fase 5)
- **Objetivo:** Gestionar turnos de caja, precuentas, motor de liquidación multimoneda, cálculo de IVA e IGTF selectivo, pagos mixtos, vueltos y emisión de comprobantes/anulaciones.
- **Alcance y Componentes (Checklist CH-M05-01 a CH-M05-06):**
  - **CH-M05-01 (Must Have):** Apertura, arqueo y cierre de turnos de caja con control de fondo inicial en moneda local/divisas y cálculo de sobrantes/faltantes [RF-34, RN-08].
  - **CH-M05-02 (Must Have):** Generación y emisión de precuenta detallada con subtotales, impuestos y cambio de estado de mesa a "Por cobrar" [RF-21].
  - **CH-M05-03 (Must Have):** Motor de liquidación multimoneda, cálculo de base imponible, IVA y recargo IGTF aplicable exclusivamente sobre pagos en divisas [RF-22, RN-02].
  - **CH-M05-04 (Must Have):** Registro de cobros con métodos mixtos (efectivo local/divisas, tarjetas, transferencias, pago móvil), validación de referencias y cálculo/registro exacto de vuelto entregado [RF-23].
  - **CH-M05-05 (Must Have):** Emisión de comprobante administrativo de venta con correlativo único consecutivo, datos fiscales, cierre de comanda y liberación de mesa [RF-24, RN-03, RN-06, RN-07].
  - **CH-M05-06 (Must Have):** Emisión exclusiva por administrador de comprobantes de anulación / notas de ajuste con motivo, reversión de caja y opción de reintegración a inventario o merma [RF-35].
- **Reglas de Negocio Asociadas:** RN-01, RN-02, RN-03, RN-07, RN-08.
- **Pantallas de Referencia:** `2-3.PantallaFacturacion.png`.

---

### Módulo 6: Parametrización, Reportes y Exportación (Fase 6)
- **Objetivo:** Administrar los parámetros corporativos y fiscales, tipos de cambio, reportes operativos consolidados y exportación de datos transaccionales para auditoría.
- **Alcance y Componentes (Checklist CH-M06-01 a CH-M06-04):**
  - **CH-M06-01 (Must Have):** Parametrización de identidad del establecimiento (razón social, RIF, dirección, logo) [RF-30].
  - **CH-M06-02 (Must Have):** Configuración de tasas de cambio vigentes, alícuotas de IVA y porcentajes de recargo IGTF [RF-31].
  - **CH-M06-03 (Should Have):** Generación de reportes operativos y balance de caja consolidados con filtros por fecha, cajero y turno [RF-32].
  - **CH-M06-04 (Should Have):** Exportación de datos transaccionales (ventas, compras, anulaciones) a formatos estándar abiertos (.CSV y .XLSX) para auditoría externa [RF-33].
- **Reglas de Negocio Asociadas:** RN-02, RN-03, RN-07, RN-08.
- **Pantallas de Referencia:** `2-5.PantallaConfiguracion.png`.

---

## 3. Planificación de Fases y Criterios de Validación

Para asegurar el control de calidad riguroso exigido por las reglas del proyecto, cada módulo seguirá el flujo de validación cruzada:
1. **Desarrollo y Pruebas Unitarias** (`@qa`).
2. **Auditoría de Arquitectura y Estándares** (`@auditor`).
3. **Revisión de Seguridad y Credenciales** (`@security`).

---

## 4. Checklist Maestro de Desarrollo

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
