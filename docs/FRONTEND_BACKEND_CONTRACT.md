# Contrato de Integración Frontend ↔ Backend (SIMESA)

Este documento define las reglas obligatorias de integración entre el frontend (`frontend/src/`) y el backend Spring Boot (`backend/`). Cualquier módulo nuevo o refactorización debe cumplir este contrato antes de ejecutar `tsc`, `vite build` o `vitest`.

---

## 1. Regla de Fuente de Verdad (Source of Truth)

1. **El backend Spring Boot es la fuente de verdad.** Nunca modificar DTOs, controladores ni entidades del backend para adaptarlos al frontend; el frontend se adapta al backend.
2. Antes de escribir `types.ts`, clientes API, almacenes IndexedDB o pruebas Vitest de un módulo, inspeccionar directamente en `backend/src/main/java/...`:
   * Los archivos `*Controller.java` (rutas exactas, parámetros `@RequestParam` / `@PathVariable`, códigos HTTP y métodos).
   * Los archivos `*Request.java` y `*Response.java` / `*Dto.java` (nombres exactos de propiedades, tipos y validaciones `@NotNull` / `@NotBlank`).

---

## 2. Convenciones de Nomenclatura y Serialización JSON

* **Formato JSON:** Siempre `camelCase` estricto en requests, responses, `types.ts` y registros de IndexedDB (`src/db/index.ts`). Queda prohibido usar `snake_case` (`is_active`, `unit_base`, `stock_current`, etc.).
* **Identificadores y fechas:**
  * IDs numéricos (`number` en TypeScript ↔ `Long` en Java).
  * Fechas ISO-8601 (`string`, ej. `"2026-11-26"` para `LocalDate` o timestamp ISO para `Instant`/`LocalDateTime`).
* **Propiedades comunes verificadas del backend:**
  * Estados activos: `isActive: boolean` (en terminales: `authorized: boolean`).
  * Inventario y productos: `stockCurrent`, `minStock`, `basePrice`, `isComposite`, `destinationArea`, `unitBase`, `unitPurchase`, `conversionFactor`, `unitCost`.
  * Facturas de compra: `supplierId`, `invoiceNumber`, `emissionDate`, `totalAmount` (obligatorio en `POST`), `details: [{ supplyId, quantityPurchased, unitCost }]`.
  * Ajustes de inventario: `supplyId`, `userId` (obligatorio), `adjustmentType` (`"positive"` | `"negative"`), `quantity`, `reason`.

---

## 3. Reglas para Pruebas de Integración (Vitest contra Backend Real)

1. **Sin datos asumidos ni IDs fijos:** Cada test que cree o modifique un recurso dependiente (ej. producto con categoría, factura con proveedor e insumo) debe crear previamente sus dependencias vía API usando sufijos únicos (`Date.now()`) para evitar colisiones por restricciones `UNIQUE`.
2. **Validar campos obligatorios del Request DTO:** Si un endpoint requiere `userId` o `totalAmount`, enviarlo explícitamente en el payload de prueba en lugar de depender de endpoints de sesión sin autenticar.
3. **Aislamiento de estado:** En pruebas de filtros (ej. `?available=false`), crear un registro específico que cumpla la condición y verificar que esté presente en la respuesta.

---

## 4. Reglas de TypeScript, Vistas y PowerShell (Entorno Windows)

1. **Strict TypeScript (`noUnusedLocals` / `noUnusedParameters`):**
   * Toda variable o parámetro no utilizado debe eliminarse o prefijarse con `_` (ej. `_region`, `_content`).
   * No duplicar imports de tipos en un mismo archivo.
   * Verificar siempre el orden y tipo exacto de los argumentos al invocar helpers compartidos en `src/router/index.ts`.
2. **Escritura de archivos en Windows PowerShell 5.1:**
   * No usar `Set-Content -Encoding UTF8 -NoNewline` (falla en PS 5.1). Usar siempre:
     `[System.IO.File]::WriteAllText($path, $text, [System.Text.UTF8Encoding]::new($false))`
   * Al aplicar reemplazos masivos con regex en vistas, verificar que el bloque `import` inicial de cada archivo permanezca intacto.

---

## 5. Checklist de Cierre de Módulo (Definition of Done)

Antes de dar por terminado cualquier módulo o hacer commit:
- [ ] `npx tsc --noEmit` devuelve **0 errores**.
- [ ] `npm run build` genera `dist/` sin errores.
- [ ] `npx vitest run` pasa **100% de los tests** contra el backend activo en `localhost:8080`.
- [ ] Cumplimiento estricto de `AGENTS.md` (100% offline/LAN, sin dependencias externas CDN).