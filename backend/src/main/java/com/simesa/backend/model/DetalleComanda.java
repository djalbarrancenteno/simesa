package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "detalles_comanda")
public class DetalleComanda extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_comanda")
    private Integer idDetalleComanda;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_comanda", nullable = false)
    private Comanda comanda;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario_usd", precision = 10, scale = 2)
    private BigDecimal precioUnitarioUsd;

    @Column(name = "notas_preparacion", columnDefinition = "TEXT")
    private String notasPreparacion;

    @Column(name = "estado_preparacion", length = 25)
    private String estadoPreparacion;

    @Column(name = "hora_emision_kds")
    private LocalDateTime horaEmisionKds;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_admin_anulacion")
    private User adminAnulacion;

    @Column(name = "motivo_anulacion", length = 150)
    private String motivoAnulacion;

    public DetalleComanda() {}

    public Integer getIdDetalleComanda() { return idDetalleComanda; }
    public void setIdDetalleComanda(Integer idDetalleComanda) { this.idDetalleComanda = idDetalleComanda; }

    public Comanda getComanda() { return comanda; }
    public void setComanda(Comanda comanda) { this.comanda = comanda; }

    public Producto getProducto() { return producto; }
    public void setProducto(Producto producto) { this.producto = producto; }

    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }

    public BigDecimal getPrecioUnitarioUsd() { return precioUnitarioUsd; }
    public void setPrecioUnitarioUsd(BigDecimal precioUnitarioUsd) { this.precioUnitarioUsd = precioUnitarioUsd; }

    public String getNotasPreparacion() { return notasPreparacion; }
    public void setNotasPreparacion(String notasPreparacion) { this.notasPreparacion = notasPreparacion; }

    public String getEstadoPreparacion() { return estadoPreparacion; }
    public void setEstadoPreparacion(String estadoPreparacion) { this.estadoPreparacion = estadoPreparacion; }

    public LocalDateTime getHoraEmisionKds() { return horaEmisionKds; }
    public void setHoraEmisionKds(LocalDateTime horaEmisionKds) { this.horaEmisionKds = horaEmisionKds; }

    public User getAdminAnulacion() { return adminAnulacion; }
    public void setAdminAnulacion(User adminAnulacion) { this.adminAnulacion = adminAnulacion; }

    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
}
