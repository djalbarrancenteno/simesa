package com.simesa.backend.dto;

/**
 * Respuesta del cierre/arqueo de turno de caja ({@code MODULO5_BACKEND_SPEC.md §4.2.7}).
 * <p>
 * Es una {@link CashShiftResponse} con {@code status = CLOSED} y los campos del acta
 * poblados ({@code finalCountedCash}, {@code expectedCashLcu}, {@code expectedCashFc},
 * {@code difference}, {@code differenceLabel}, {@code summary}, {@code closedAt});
 * la forma JSON es id�ntica a la de la respuesta de turno. El acta es inmutable:
 * un re-cierre responde 409 y esta representaci�n nunca se re-emite modificada.
 */
public record CashShiftCloseResponse(
        Integer id,
        Integer userId,
        String userFullName,
        java.time.OffsetDateTime openedAt,
        java.time.OffsetDateTime closedAt,
        java.math.BigDecimal initialCashLcu,
        java.math.BigDecimal initialCashFc,
        java.math.BigDecimal finalCountedCash,
        com.simesa.backend.model.enums.CashShiftStatus status,
        String statusLabel,
        java.math.BigDecimal expectedCashLcu,
        java.math.BigDecimal expectedCashFc,
        java.math.BigDecimal difference,
        String differenceLabel,
        CashShiftSummaryResponse summary,
        java.time.OffsetDateTime createdAt,
        java.time.OffsetDateTime updatedAt) {

    /** Construye el acta a partir de la respuesta de turno ya calculada por el servicio. */
    public static CashShiftCloseResponse of(CashShiftResponse response) {
        return new CashShiftCloseResponse(
                response.id(),
                response.userId(),
                response.userFullName(),
                response.openedAt(),
                response.closedAt(),
                response.initialCashLcu(),
                response.initialCashFc(),
                response.finalCountedCash(),
                response.status(),
                response.statusLabel(),
                response.expectedCashLcu(),
                response.expectedCashFc(),
                response.difference(),
                response.differenceLabel(),
                response.summary(),
                response.createdAt(),
                response.updatedAt());
    }
}
