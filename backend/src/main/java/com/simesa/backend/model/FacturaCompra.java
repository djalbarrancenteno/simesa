package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "facturas_compra")
public class FacturaCompra extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_compra")
    private Integer idCompra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private Proveedor proveedor;

    @Column(name = "numero_factura_fisica", length = 50)
    private String numeroFacturaFisica;

    @Column(name = "fecha_emision")
    private LocalDate fechaEmision;

    @Column(name = "monto_total_usd", precision = 12, scale = 2)
    private BigDecimal montoTotalUsd;

    public FacturaCompra() {}

    public Integer getIdCompra() { return idCompra; }
    public void setIdCompra(Integer idCompra) { this.idCompra = idCompra; }

    public Proveedor getProveedor() { return proveedor; }
    public void setProveedor(Proveedor proveedor) { this.proveedor = proveedor; }

    public String getNumeroFacturaFisica() { return numeroFacturaFisica; }
    public void setNumeroFacturaFisica(String numeroFacturaFisica) { this.numeroFacturaFisica = numeroFacturaFisica; }

    public LocalDate getFechaEmision() { return fechaEmision; }
    public void setFechaEmision(LocalDate fechaEmision) { this.fechaEmision = fechaEmision; }

    public BigDecimal getMontoTotalUsd() { return montoTotalUsd; }
    public void setMontoTotalUsd(BigDecimal montoTotalUsd) { this.montoTotalUsd = montoTotalUsd; }
}
