package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "pagos_factura")
public class PagoFactura extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Integer idPago;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_factura", nullable = false)
    private FacturaVenta facturaVenta;

    @Column(name = "metodo_pago", length = 30)
    private String metodoPago;

    @Column(name = "moneda", length = 10)
    private String moneda;

    @Column(name = "monto_original", precision = 14, scale = 2)
    private BigDecimal montoOriginal;

    @Column(name = "equivalente_usd", precision = 12, scale = 2)
    private BigDecimal equivalenteUsd;

    @Column(name = "referencia_bancaria", length = 60)
    private String referenciaBancaria;

    public PagoFactura() {}

    public Integer getIdPago() { return idPago; }
    public void setIdPago(Integer idPago) { this.idPago = idPago; }

    public FacturaVenta getFacturaVenta() { return facturaVenta; }
    public void setFacturaVenta(FacturaVenta facturaVenta) { this.facturaVenta = facturaVenta; }

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public String getMoneda() { return moneda; }
    public void setMoneda(String moneda) { this.moneda = moneda; }

    public BigDecimal getMontoOriginal() { return montoOriginal; }
    public void setMontoOriginal(BigDecimal montoOriginal) { this.montoOriginal = montoOriginal; }

    public BigDecimal getEquivalenteUsd() { return equivalenteUsd; }
    public void setEquivalenteUsd(BigDecimal equivalenteUsd) { this.equivalenteUsd = equivalenteUsd; }

    public String getReferenciaBancaria() { return referenciaBancaria; }
    public void setReferenciaBancaria(String referenciaBancaria) { this.referenciaBancaria = referenciaBancaria; }
}
