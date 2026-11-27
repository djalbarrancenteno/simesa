package com.simesa.backend.controller;

import com.simesa.backend.dto.KdsNotificationResponse;
import com.simesa.backend.dto.KdsQueueOrderResponse;
import com.simesa.backend.service.KdsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador del KDS (RF-19, RF-20, CH-M04-03).
 * <p>
 * Trazabilidad: {@code MODULO4_BACKEND_SPEC.md §4.3}. Solo lectura: las transiciones de
 * cocina pasan por {@code PATCH /api/orders/{id}/items/{itemId}} (§4.4.3). La notificación
 * visual se sirve como endpoint consultable por polling (§11.17).
 */
@RestController
@RequestMapping("/api/kds")
public class KdsController {

    private final KdsService kdsService;

    public KdsController(KdsService kdsService) {
        this.kdsService = kdsService;
    }

    @GetMapping("/queue")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<KdsQueueOrderResponse> getQueue(@RequestParam(required = false) String area) {
        return kdsService.getQueue(area);
    }

    @GetMapping("/notifications")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<KdsNotificationResponse> getNotifications() {
        return kdsService.getNotifications();
    }
}
