package com.simesa.backend.service;

import com.simesa.backend.dto.InventoryAdjustmentRequest;
import com.simesa.backend.dto.InventoryAdjustmentResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.InventoryAdjustment;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.InventoryAdjustmentRepository;
import com.simesa.backend.repository.SupplyRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ajustes manuales de inventario y mermas con auditoría (CH-M02-10, RF-29).
 * Todo el ajuste se ejecuta en una sola transacción.
 */
@Service
public class InventoryAdjustmentService {

    private final InventoryAdjustmentRepository adjustmentRepository;
    private final SupplyRepository supplyRepository;
    private final UserRepository userRepository;

    public InventoryAdjustmentService(InventoryAdjustmentRepository adjustmentRepository,
                                      SupplyRepository supplyRepository,
                                      UserRepository userRepository) {
        this.adjustmentRepository = adjustmentRepository;
        this.supplyRepository = supplyRepository;
        this.userRepository = userRepository;
    }

    /**
     * Registra un ajuste de inventario (RF-29).
     * <ul>
     *   <li>{@code positive}: adiciona {@code quantity} al stock del insumo.</li>
     *   <li>{@code negative}: descuenta {@code quantity} del stock; requiere
     *       {@code supply.stock_current >= quantity}, de lo contrario 400.</li>
     * </ul>
     * El usuario responsable se toma del contexto de seguridad (auditoría).
     *
     * @param userId id del administrador responsable del ajuste (desde contexto de seguridad)
     */
    @Transactional
    public InventoryAdjustmentResponse createInventoryAdjustment(InventoryAdjustmentRequest request,
                                                                 Integer userId) {
        Supply supply = supplyRepository.findById(request.supplyId())
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado"));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));

        String adjustmentType = request.adjustmentType();
        if (!"positive".equals(adjustmentType) && !"negative".equals(adjustmentType)) {
            throw ApiException.badRequest("Tipo de ajuste inválido: debe ser 'positive' o 'negative'");
        }

        BigDecimal quantity = request.quantity();
        BigDecimal stockActual = supply.getStockCurrent() == null ? BigDecimal.ZERO : supply.getStockCurrent();

        if ("negative".equals(adjustmentType)) {
            if (stockActual.compareTo(quantity) < 0) {
                throw ApiException.badRequest("Stock insuficiente para la merma");
            }
        }

        BigDecimal nuevoStock = "positive".equals(adjustmentType)
                ? stockActual.add(quantity)
                : stockActual.subtract(quantity);
        supply.setStockCurrent(nuevoStock);
        supplyRepository.save(supply);

        InventoryAdjustment adjustment = new InventoryAdjustment();
        adjustment.setSupply(supply);
        adjustment.setUser(user);
        adjustment.setAdjustmentType(adjustmentType);
        adjustment.setQuantity(quantity);
        adjustment.setReason(request.reason());
        InventoryAdjustment saved = adjustmentRepository.saveAndFlush(adjustment);

        return InventoryAdjustmentResponse.from(saved, supply.getName(), user.getFullName());
    }

    /** Listar ajustes de inventario con filtros opcionales. */
    @Transactional(readOnly = true)
    public List<InventoryAdjustmentResponse> listInventoryAdjustments(Integer supplyId,
                                                                      String adjustmentType,
                                                                      Integer userId,
                                                                      LocalDate fromDate,
                                                                      LocalDate toDate) {
        List<InventoryAdjustment> adjustments = adjustmentRepository.findAll().stream()
                .filter(a -> supplyId == null || a.getSupply().getId().equals(supplyId))
                .filter(a -> adjustmentType == null || a.getAdjustmentType().equalsIgnoreCase(adjustmentType))
                .filter(a -> userId == null || a.getUser().getId().equals(userId))
                .filter(a -> fromDate == null || !a.getCreatedAt().toLocalDate().isBefore(fromDate))
                .filter(a -> toDate == null || !a.getCreatedAt().toLocalDate().isAfter(toDate))
                .toList();
        return adjustments.stream()
                .map(a -> InventoryAdjustmentResponse.from(
                        a,
                        a.getSupply().getName(),
                        a.getUser().getFullName()))
                .toList();
    }

    /** Obtener ajuste de inventario por id (404 si no existe). */
    @Transactional(readOnly = true)
    public InventoryAdjustmentResponse getInventoryAdjustment(Integer id) {
        InventoryAdjustment adjustment = adjustmentRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Ajuste de inventario no encontrado"));
        return InventoryAdjustmentResponse.from(
                adjustment,
                adjustment.getSupply().getName(),
                adjustment.getUser().getFullName());
    }
}
