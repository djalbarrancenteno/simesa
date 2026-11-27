package com.simesa.backend.model;

import com.simesa.backend.model.keys.RecetaProductoId;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "recetas_producto")
public class RecetaProducto extends Auditable {

    @EmbeddedId
    private RecetaProductoId id = new RecetaProductoId();

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("idProducto")
    @JoinColumn(name = "id_producto")
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("idInsumo")
    @JoinColumn(name = "id_insumo")
    private Insumo insumo;

    @Column(name = "cantidad_requerida", precision = 12, scale = 3, nullable = false)
    private BigDecimal cantidadRequerida;

    public RecetaProducto() {}

    public RecetaProductoId getId() { return id; }
    public void setId(RecetaProductoId id) { this.id = id; }

    public Producto getProducto() { return producto; }
    public void setProducto(Producto producto) { this.producto = producto; }

    public Insumo getInsumo() { return insumo; }
    public void setInsumo(Insumo insumo) { this.insumo = insumo; }

    public BigDecimal getCantidadRequerida() { return cantidadRequerida; }
    public void setCantidadRequerida(BigDecimal cantidadRequerida) { this.cantidadRequerida = cantidadRequerida; }
}
