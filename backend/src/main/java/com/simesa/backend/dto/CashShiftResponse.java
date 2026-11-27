package com.simesa.backend.dto;

import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.enums.CashShiftStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

/**
 * Respuesta de turno de caja ({@code MODULO5_BACKEND_SPEC.md §4.2.6}).
 * <p>
 * {@code status} viaja como c�digo ingl�s ({@code OPEN}/{@code CLOSED}) y
 * {@code statusLabel} como etiqueta espa�ol, calculada en {@code from(...)} y nunca
 * aceptada como entrada. {@code expectedCashLcu}, {@code expectedCashFc},
 * {@code difference} y {@code differenceLabel} solo se exponen cuando el turno est�
 * {@code CLOSED} (acta del arqueo, {@code §6.4}); {@code difference} positivo es
 * sobrante, negativo faltante y cero cuadrado.
 */
public record CashShiftResponse(
        Integer id,
        Integer userId,
        String userFullName,
        OffsetDateTime openedAt,
        OffsetDateTime closedAt,
        BigDecimal initialCashLcu,
        BigDecimal initialCashFc,
        BigDecimal finalCountedCash,
        CashShiftStatus status,
        String statusLabel,
        BigDecimal expectedCashLcu,
        BigDecimal expectedCashFc,
        BigDecimal difference,
        String differenceLabel,
        CashShiftSummaryResponse summary,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** F�brica b�sica sin resumen de cobros ({@code summary = null}). */
    public static CashShiftResponse from(CashShift shift) {
        return from(shift, null, null, null);
    }

    /** F�brica con resumen y valores del acta calculados por el servicio (cuando aplica). */
    public static CashShiftResponse from(CashShift shift, CashShiftSummaryResponse summary,
                                         BigDecimal expectedCashLcu, BigDecimal expectedCashFc) {
        BigDecimal difference = null;
        String differenceLabel = null;
        if (shift.getStatus() == CashShiftStatus.CLOSED
                && shift.getFinalCountedCash() != null
                && expectedCashLcu != null) {
            difference = shift.getFinalCountedCash().subtract(expectedCashLcu).setScale(2, RoundingMode.HALF_UP);
            differenceLabel = differenceLabel(difference);
        }
        return new CashShiftResponse(
                shift.getId(),
                shift.getUser() != null ? shift.getUser().getId() : null,
                shift.getUser() != null ? shift.getUser().getFullName() : null,
                shift.getOpenedAt(),
                shift.getClosedAt(),
                shift.getInitialCashLcu(),
                shift.getInitialCashFc(),
                shift.getFinalCountedCash(),
                shift.getStatus(),
                shift.getStatus() != null ? shift.getStatus().getLabel() : null,
                shift.getStatus() == CashShiftStatus.CLOSED ? expectedCashLcu : null,
                shift.getStatus() == CashShiftStatus.CLOSED ? expectedCashFc : null,
                difference,
                differenceLabel,
                summary,
                shift.getCreatedAt(),
                shift.getUpdatedAt());
    }

    /** Etiqueta de la diferencia del arqueo: Sobrante / Faltante / Cuadrado ({@code §6.4}). */
    public static String differenceLabel(BigDecimal difference) {
        int comparison = difference.compareTo(BigDecimal.ZERO);
        if (comparison > 0) {
            return "Sobrante";
        }
        if (comparison < 0) {
            return "Faltante";
        }
        return "Cuadrado";
    }
}
