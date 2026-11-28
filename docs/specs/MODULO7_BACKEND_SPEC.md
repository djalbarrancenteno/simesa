# Especificación Técnica Backend — Módulo 7: Reservas Formales (Fase 7.1)

**Estándar:** IEEE 830 / ISO/IEC/IEEE 29148
**Versión:** 1.0 — 27-11-2026
**Estado:** Fase 7.1 (solo backend). El frontend PWA (Fase 7.2) queda fuera de esta fase.
**Documentos base:** `docs/specs/especificacion_general.md` §2.4; `docs/specs/diccionario_datos.md` §1, §5.2, §7; `docs/specs/MODULO3_BACKEND_SPEC.md` (§4.1 comandas, §11.11 reservas fuera de alcance, §11.12 estados en inglés, §11.15 CORS PATCH); `docs/specs/MODULO6_BACKEND_SPEC.md` §12.3 (H-03 pendiente); `docs/specs/FRONTEND_BACKEND_CONTRACT.md`.
**Nota de alcance:** este módulo **no crea RF nuevos** (M3 §11.11: «Se registrará como ítem de una fase posterior, sin crear RF nuevos»). Implementa el ciclo formal de reservas diferido desde la Fase 3.1: CRUD, validación de vigencia, conversión reserva→comanda y liberación automática por tiempo.

## 1. Cobertura de la fase

| Ítem (M3 §11.11 / backlog M6) | Endpoints / reglas que lo cubren | Estado |
| :--- | :--- | :--- |
| CRUD de reservas | `GET/POST/PUT/DELETE /api/reservations`, `GET /api/reservations/{id}` | Fase 7.1 |
| Validación de vigencia | `reservationTime` futuro obligatorio; auto-liberación con gracia de 15 min | Fase 7.1 |
| Conversión reserva→comanda | `POST /api/reservations/{id}/convert` | Fase 7.1 |
| Liberación automática por tiempo | Evaluación perezosa (lazy) en cada operación de `ReservationService` | Fase 7.1 |
| Hardening logotipo H-03 (M6 §12.3) | Magic bytes PNG/JPEG/WEBP + `X-Content-Type-Options: nosniff` | Fase 7.1 |
| CORS `Content-Disposition` (backlog M6) | `setExposedHeaders` en `SecurityConfig` | Fase 7.1 |

## 2. Modelo de datos

### 2.1 Tabla `reservations` (nueva; ratifica `especificacion_general.md` §2.4)

| Columna | Tipo | Restricción | Descripción |
| :--- | :--- | :--- | :--- |
| `id` | `SERIAL` | PK, NOT NULL | Identificador único autoincremental. |
| `table_id` | `INTEGER` | FK, NOT NULL | Mesa reservada (`"tables".id`). `ON DELETE RESTRICT` / `ON UPDATE CASCADE`. Índice `idx_reservations_table_id`. |
| `client_name` | `VARCHAR(150)` | NOT NULL | Nombre del cliente que reserva. |
| `client_phone` | `VARCHAR(30)` | NULL | Teléfono de contacto. |
| `reservation_time` | `TIMESTAMP WITH TIME ZONE` | NOT NULL | Fecha y hora de la reserva en UTC. Índice `idx_reservations_reservation_time`. |
| `status` | `VARCHAR(20)` | NOT NULL, DEFAULT `'ACTIVE'` | Código en inglés (§2.2). Índice `idx_reservations_status`. |
| `created_at` / `updated_at` / `sync_status` | — | heredados de `Auditable` | `sync_status` siempre `SYNCED`: módulo 100 % online (doctrina M4 §2.5). |

Sin restricción `UNIQUE`: se admiten varias reservas activas por la misma mesa a horas distintas (§3 RN-R3).

### 2.2 Enumeración `ReservationStatus` (códigos en inglés, patrón M3 §11.12)

| Código (persistido/JSON) | `statusLabel` (solo lectura) | Transición |
| :--- | :--- | :--- |
| `ACTIVE` | Activa | Estado inicial. |
| `FULFILLED` | Cumplida | Terminal; solo se alcanza por conversión a comanda. |
| `CANCELLED` | Cancelada | Terminal; por cancelación explícita o auto-liberación (RN-R4). |

## 3. Reglas de negocio

- **RN-R1 (vigencia):** en `POST`, `reservationTime` debe ser ≥ hora del servidor (UTC); en `PUT`, no puede quedar en el pasado. Falla → **400** `"La fecha y hora de la reserva debe ser futura"`.
- **RN-R2 (mesa reservable):** solo mesas con `isActive=true`. Si la mesa está `OCCUPIED` o `TO_BILL` → **409** `"La mesa está ocupada: no se puede reservar"`. Mesa `AVAILABLE` pasa a `RESERVED` al crear la reserva; mesa ya `RESERVED` se mantiene.
- **RN-R3 (múltiples reservas activas):** se permiten varias reservas `ACTIVE` por mesa (horas distintas); la mesa solo se libera cuando no queda ninguna `ACTIVE` vigente.
- **RN-R4 (liberación automática):** toda operación de `ReservationService` ejecuta primero la auto-liberación: reservas `ACTIVE` con `reservationTime < now − 15 min` → `CANCELLED`; las mesas que queden sin reservas `ACTIVE` y sigan `RESERVED` → `AVAILABLE`. Gracia: 15 minutos, constante documentada del servicio (sin clave de configuración). Sin scheduler: evaluación perezosa, patrón polling LAN.
- **RN-R5 (cancelación):** `DELETE` es **lógico** → `CANCELLED`; luego aplica RN-R4 a la mesa. Si la reserva no está `ACTIVE` → **409** `"La reserva ya está cerrada"`.
- **RN-R6 (conversión):** solo reservas `ACTIVE`. La mesa debe estar `AVAILABLE` o `RESERVED` (**409** `"La mesa está ocupada: no se puede convertir la reserva"` si `OCCUPIED`/`TO_BILL`). Crea la comanda con la semántica de M3 (custodia = usuario que convierte; `clientUuid` idempotente; comensales y datos de cliente del request, `clientName` por defecto = `client_name` de la reserva), reserva → `FULFILLED`, mesa → `OCCUPIED` (efecto de la creación de comanda M3).
- **RN-R7 (edición restringida):** `PUT` solo sobre reservas `ACTIVE` (409 de RN-R5); puede cambiar mesa, datos de cliente y hora; re-evalúa el estado de la mesa de origen y de la destino según RN-R2/RN-R3.
- **RN-R8 (RBAC):** `GET`: los cuatro roles (el cajero es solo lectura). `POST/PUT/DELETE`: `admin`, `waiter`. `convert`: `admin`, `waiter` (roles de creación de comandas M3). **Nota de ratificación (hardening RBAC 27-11-2026):** el cajero NO crea, edita, cancela ni convierte reservas (RF-12/RN-R8); su acceso al módulo de reservas es read-only.

## 4. Endpoints REST (base `/api/reservations`)

| Método | Ruta | Roles | Notas |
| :--- | :--- | :--- | :--- |
| GET | `/api/reservations?status=&tableId=&from=&to=` | todos | Lista **ASC** por `reservationTime`; filtros combinables AND; ejecuta RN-R4 antes de consultar. `from`/`to` ISO `YYYY-MM-DD` inclusivos en UTC; `from > to` → **400** `"El rango de fechas no es válido"` (patrón M6). |
| GET | `/api/reservations/{id}` | todos | Detalle; **404** `"Reserva no encontrada"`. |
| POST | `/api/reservations` | admin, waiter | **201** + `ReservationResponse`. |
| PUT | `/api/reservations/{id}` | admin, waiter | **200**; 404/409 según RN-R5/RN-R7. |
| DELETE | `/api/reservations/{id}` | admin, waiter | Cancelación lógica; **200** con la reserva cancelada (RN-R5). |
| POST | `/api/reservations/{id}/convert` | admin, waiter | **201** + `OrderResponse` de M3 (la comanda creada). |

### 4.1 DTOs (camelCase)

- `ReservationRequest`: `tableId` (*), `clientName` (*, ≤150), `clientPhone` (opcional, ≤30), `reservationTime` (*, ISO-8601 con zona).
- `ReservationResponse`: `id`, `tableId`, `tableNumberIdentifier` (resuelto, solo lectura), `clientName`, `clientPhone`, `reservationTime`, `status`, `statusLabel`, `createdAt`, `updatedAt`.
- `ConvertReservationRequest`: `clientUuid` (*, UUID v4, idempotencia M3), `dinersCount` (*, ≥1), `clientName` (opcional), `clientTaxId` (opcional).

Errores con cuerpo uniforme `{"error": "mensaje en español"}` (patrón global).

## 5. Pendientes M6 incluidos en este toque

### 5.1 CORS: exponer `Content-Disposition`
En `SecurityConfig.corsConfigurationSource` añadir `configuration.setExposedHeaders(List.of("Content-Disposition"));` para que la PWA pueda leer el nombre de archivo de las exportaciones M6. Sin otros cambios CORS.

### 5.2 Logotipo (H-03, cierra M6 §12.3)
- `POST /api/system-config/logo`: validar **magic bytes** antes de persistir: PNG `89 50 4E 47 0D 0A 1A 0A`; JPEG `FF D8 FF`; WEBP `"RIFF"` + `"WEBP"` en offset 8. Si el contenido no coincide → **400** `"El archivo debe ser una imagen PNG, JPG o WEBP válida"`. El `Content-Type` servido por `GET` se deriva de los magic bytes detectados en el upload (prevalece el contenido sobre el nombre/extensión).
- `GET /api/system-config/logo`: añadir cabecera `X-Content-Type-Options: nosniff`.
- Límite 2 MB y RBAC sin cambios. La aceptación se amplía de PNG/JPG (M6 §4.3.1) a **PNG/JPG/WEBP** (ratificado por el usuario 27-11-2026).

## 6. Seed (DevDataSeeder)

Añadir de forma idempotente (no duplicar si ya existen): 2 reservas `ACTIVE` con `reservation_time` futuro (+2 h y +1 día) sobre mesas existentes y 1 reserva `FULFILLED` de ayer. La mesa de una reserva futura queda `RESERVED` solo si estaba `AVAILABLE`.

## 7. Pruebas unitarias (Mockito)

- `@ExtendWith(MockitoExtension.class)` + `@InjectMocks` sobre `ReservationService`; repositorios mockeados.
- Cobertura mínima: vigencia en pasado (400), creación sobre mesa `AVAILABLE` → `RESERVED`, 409 mesa ocupada, múltiples reservas activas por mesa, cancelación con liberación de mesa, auto-liberación por gracia (reloj/instante fijo), conversión feliz (`FULFILLED` + comanda creada + mesa `OCCUPIED`), conversión de reserva cerrada (409), conversión con mesa ocupada (409), filtros `from > to` (400), y RBAC de `@PreAuthorize` según el patrón de tests existente.
- Regresión: los 440 tests previos deben permanecer 100 % verdes. Objetivo total ≥ 460.

## 8. Documentos actualizados por esta fase

| Documento | Cambio | Responsable |
| :--- | :--- | :--- |
| `docs/specs/MODULO7_BACKEND_SPEC.md` | Creado (transcrito de la decisión del `@supervisor`) | `@backend` |
| `docs/specs/FRONTEND_BACKEND_CONTRACT.md` | Nueva §10 «Contrato del Módulo 7 — Reservas formales (v1.0)»; nota de ampliación WEBP en §9 | `@backend` |
| `docs/specs/checklist.md` | Nueva sección «Módulo 7: Reservas Formales (Fase 7)» con nota de estado de la Fase 7.1; sin códigos CH nuevos (no se crean RF) | `@backend` |
| `docs/specs/diccionario_datos.md` | Nueva sección «8. Módulo 7: Reservas Formales» con §8.1 `reservations` (§2.1/§2.2 de esta spec); nota de §7 (línea de `reservations` no implementada) actualizada a «Cerrada por el Módulo 7 (Fase 7.1)» | `@backend` |

## 9. Decisiones del supervisor

1. **Múltiples reservas activas por mesa:** la realidad operativa lo exige; RN-06 (unicidad de cuenta) aplica a comandas, no a reservas.
2. **Auto-liberación perezosa sin scheduler:** patrón polling LAN (como el KDS M4); evita hilos y complejidad con H2.
3. **Gracia de 15 minutos como constante documentada** del servicio, sin clave de configuración nueva.
4. **`FULFILLED` solo por conversión:** no existe endpoint para marcar «cumplida» manualmente (evita estados huérfanos).
5. **`DELETE` = cancelación lógica** (trazabilidad), consistente con el soft delete de mesas.
6. **WEBP aceptado en el logotipo:** ratificado por el usuario 27-11-2026; extiende el alcance M6 §4.3.1 (PNG/JPG). M6 §12.3 queda cerrado.
7. **Sin RF nuevos** (M3 §11.11): el alcance es exactamente el diferido registrado.

## 10. Criterios de aceptación de la Fase 7.1

- `mvn test` 100 % passing (440 previos + nuevos, objetivo ≥ 460).
- Smoke test del backend en `0.0.0.0:8080` (login + reservas) con el servidor **detenido al finalizar** (base H2 desbloqueada).
- Commit limpio y tag anotado `checkpoint-module7-backend`.