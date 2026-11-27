package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ajustes_inventario")
public class AjusteInventario extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ajuste")
    private Integer idAjuste;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_insumo", nullable = false)
    private Insumo insumo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_admin", nullable = false)
    private User usuarioAdmin;

    @Column(name = "tipo_motivo", length = 40)
    private String tipoMotivo;

    @Column(name = "cantidad_ajustada", precision = 12, scale = 3)
    private BigDecimal cantidadAjustada;

    @Column(name = "fecha_hora")
    private LocalDateTime fechaHora;

    public AjusteInventario() {}

    public Integer getIdAjuste() { return idAjuste; }
    public void setIdAjuste(Integer idAjuste) { this.idAjuste = idAjuste; }

    public Insumo getInsumo() { return insumo; }
    public void setInsumo(Insumo insumo) { this.insumo = insumo; }

    public User getUsuarioAdmin() { return usuarioAdmin; }
    public void setUsuarioAdmin(User usuarioAdmin) { this.usuarioAdmin = usuarioAdmin; }

    public String getTipoMotivo() { return tipoMotivo; }
    public void setTipoMotivo(String tipoMotivo) { this.tipoMotivo = tipoMotivo; }

    public BigDecimal getCantidadAjustada() { return cantidadAjustada; }
    public void setCantidadAjustada(BigDecimal cantidadAjustada) { this.cantidadAjustada = cantidadAjustada; }

    public LocalDateTime getFechaHora() { return fechaHora; }
    public void setFechaHora(LocalDateTime fechaHora) { this.fechaHora = fechaHora; }
}
