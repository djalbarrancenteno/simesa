package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "detalles_compra")
public class DetalleCompra extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_compra")
    private Integer idDetalleCompra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_compra", nullable = false)
    private FacturaCompra facturaCompra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_insumo", nullable = false)
    private Insumo insumo;

    @Column(name = "cantidad_comprada", precision = 12, scale = 3)
    private BigDecimal cantidadComprada;

    @Column(name = "costo_unitario_usd", precision = 12, scale = 4)
    private BigDecimal costoUnitarioUsd;

    public DetalleCompra() {}

    public Integer getIdDetalleCompra() { return idDetalleCompra; }
    public void setIdDetalleCompra(Integer idDetalleCompra) { this.idDetalleCompra = idDetalleCompra; }

    public FacturaCompra getFacturaCompra() { return facturaCompra; }
    public void setFacturaCompra(FacturaCompra facturaCompra) { this.facturaCompra = facturaCompra; }

    public Insumo getInsumo() { return insumo; }
    public void setInsumo(Insumo insumo) { this.insumo = insumo; }

    public BigDecimal getCantidadComprada() { return cantidadComprada; }
    public void setCantidadComprada(BigDecimal cantidadComprada) { this.cantidadComprada = cantidadComprada; }

    public BigDecimal getCostoUnitarioUsd() { return costoUnitarioUsd; }
    public void setCostoUnitarioUsd(BigDecimal costoUnitarioUsd) { this.costoUnitarioUsd = costoUnitarioUsd; }
}
