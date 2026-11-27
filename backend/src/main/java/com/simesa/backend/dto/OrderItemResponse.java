package com.simesa.backend.dto;

import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.enums.ItemStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Respuesta de ítem de comanda con total calculado {@code lineTotal} (RF-16, CH-M03-06).
 * <p>
 * {@code lineTotal} = {@code quantity * (unitPrice + Σ additionalCost de los modificadores)}.
 */
public record OrderItemResponse(
        Integer id,
        UUID clientUuid,
        Integer orderId,
        Integer productId,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal,
        ItemStatus status,
        String statusLabel,
        String destinationArea,
        String notes,
        List<ModifierResponse> modifiers,
        Integer cancelledByUserId,
        Integer authorizedByUserId,
        String cancellationReason,
        OffsetDateTime cancelledAt,
        Boolean isWaste,
        BigDecimal wasteQuantity,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static OrderItemResponse from(OrderItem item, List<ItemModifier> modifiers) {
        BigDecimal additionalCost = BigDecimal.ZERO;
        List<ModifierResponse> modifierResponses = new ArrayList<>();
        if (modifiers != null) {
            for (ItemModifier modifier : modifiers) {
                additionalCost = additionalCost.add(modifier.getAdditionalCost() == null
                        ? BigDecimal.ZERO
                        : modifier.getAdditionalCost());
                modifierResponses.add(ModifierResponse.from(modifier));
            }
        }
        BigDecimal unitPrice = item.getUnitPrice() == null ? BigDecimal.ZERO : item.getUnitPrice();
        BigDecimal lineTotal = BigDecimal.valueOf(item.getQuantity()).multiply(unitPrice).add(additionalCost);

        return new OrderItemResponse(
                item.getId(),
                item.getClientUuid(),
                item.getOrder() != null ? item.getOrder().getId() : null,
                item.getProduct() != null ? item.getProduct().getId() : null,
                item.getProduct() != null ? item.getProduct().getName() : null,
                item.getQuantity(),
                item.getUnitPrice(),
                lineTotal,
                item.getStatus(),
                item.getStatus() != null ? item.getStatus().getLabel() : null,
                item.getDestinationArea(),
                item.getNotes(),
                modifierResponses,
                item.getCancelledByUser() != null ? item.getCancelledByUser().getId() : null,
                item.getAuthorizedByUser() != null ? item.getAuthorizedByUser().getId() : null,
                item.getCancellationReason(),
                item.getCancelledAt(),
                item.getIsWaste(),
                item.getWasteQuantity(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
