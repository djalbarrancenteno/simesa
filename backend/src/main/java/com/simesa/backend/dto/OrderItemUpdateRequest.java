package com.simesa.backend.dto;

import com.simesa.backend.model.enums.ItemStatus;

import java.util.List;

/**
 * Solicitud de actualización de ítem de comanda (RF-17, §4.4.7, CH-M03-07).
 * <p>
 * Todos los campos son opcionales; al menos uno debe enviarse o se responde 400
 * {@code "Debe indicar al menos un campo a modificar"}.
 * <p>
 * (Fix auditoría C-1) {@code modifiers} conserva el centinela de presencia del JSON:
 * {@code null} cuando el cliente omite el campo. La normalización previa del constructor
 * compacto ({@code null → List.of()}) destruía el centinela y provocaba dos efectos
 * contractuales vivos: (a) el 400 del cuerpo vacío {@code {}} de §4.4.3 nunca se disparaba
 * ({@code hasAnyField} siempre veía {@code modifiers != null}) y (b) el borrado latente de
 * modificadores en updates parciales — cualquier PATCH que omitiera el campo entraba en la
 * rama de reemplazo de {@code OrderService.updateItem}. Semántica restaurada según
 * M3 §4.4.7: el reemplazo de modificadores solo procede cuando el campo viene presente;
 * {@code null} = no tocar. Una lista vacía explícita {@code []} sí es presencia y reemplaza
 * por vacío. Los demás DTOs de ítem ({@code OrderItemRequest} y compañía) mantienen su
 * semántica de estado completo y no se tocan.
 */
public record OrderItemUpdateRequest(
        Integer quantity,
        String notes,
        List<ModifierRequest> modifiers,
        ItemStatus status,
        String reason,
        Integer authorizedByUserId) {
}
