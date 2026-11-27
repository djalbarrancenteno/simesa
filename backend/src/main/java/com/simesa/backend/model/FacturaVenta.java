package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "facturas_venta")
public class FacturaVenta extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_factura")
    private Integer idFactura;

    @Column(name = "numero_control", nullable = false, unique = true, length = 30)
    private String numeroControl;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_comanda", nullable = false, unique = true)
    private CustomerOrder order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cajero", nullable = false)
    private User cajero;

    @Column(name = "fecha_emision")
    private LocalDateTime fechaEmision;

    @Column(name = "cliente_rif", length = 20)
    private String clienteRif;

    @Column(name = "cliente_nombre", length = 150)
    private String clienteNombre;

    @Column(name = "tasa_cambio_bcv", precision = 12, scale = 4)
    private BigDecimal tasaCambioBcv;

    @Column(name = "subtotal_usd", precision = 12, scale = 2)
    private BigDecimal subtotalUsd;

    @Column(name = "monto_iva_usd", precision = 12, scale = 2)
    private BigDecimal montoIvaUsd;

    @Column(name = "base_igtf_usd", precision = 12, scale = 2)
    private BigDecimal baseIgtfUsd;

    @Column(name = "monto_igtf_usd", precision = 12, scale = 2)
    private BigDecimal montoIgtfUsd;

    @Column(name = "total_final_bs", precision = 14, scale = 2)
    private BigDecimal totalFinalBs;

    public FacturaVenta() {}

    public Integer getIdFactura() { return idFactura; }
    public void setIdFactura(Integer idFactura) { this.idFactura = idFactura; }

    public String getNumeroControl() { return numeroControl; }
    public void setNumeroControl(String numeroControl) { this.numeroControl = numeroControl; }

    public CustomerOrder getOrder() {
        return order;
    }

    public void setOrder(CustomerOrder order) {
        this.order = order;
    }

    public User getCajero() { return cajero; }
    public void setCajero(User cajero) { this.cajero = cajero; }

    public LocalDateTime getFechaEmision() { return fechaEmision; }
    public void setFechaEmision(LocalDateTime fechaEmision) { this.fechaEmision = fechaEmision; }

    public String getClienteRif() { return clienteRif; }
    public void setClienteRif(String clienteRif) { this.clienteRif = clienteRif; }

    public String getClienteNombre() { return clienteNombre; }
    public void setClienteNombre(String clienteNombre) { this.clienteNombre = clienteNombre; }

    public BigDecimal getTasaCambioBcv() { return tasaCambioBcv; }
    public void setTasaCambioBcv(BigDecimal tasaCambioBcv) { this.tasaCambioBcv = tasaCambioBcv; }

    public BigDecimal getSubtotalUsd() { return subtotalUsd; }
    public void setSubtotalUsd(BigDecimal subtotalUsd) { this.subtotalUsd = subtotalUsd; }

    public BigDecimal getMontoIvaUsd() { return montoIvaUsd; }
    public void setMontoIvaUsd(BigDecimal montoIvaUsd) { this.montoIvaUsd = montoIvaUsd; }

    public BigDecimal getBaseIgtfUsd() { return baseIgtfUsd; }
    public void setBaseIgtfUsd(BigDecimal baseIgtfUsd) { this.baseIgtfUsd = baseIgtfUsd; }

    public BigDecimal getMontoIgtfUsd() { return montoIgtfUsd; }
    public void setMontoIgtfUsd(BigDecimal montoIgtfUsd) { this.montoIgtfUsd = montoIgtfUsd; }

    public BigDecimal getTotalFinalBs() { return totalFinalBs; }
    public void setTotalFinalBs(BigDecimal totalFinalBs) { this.totalFinalBs = totalFinalBs; }
}
