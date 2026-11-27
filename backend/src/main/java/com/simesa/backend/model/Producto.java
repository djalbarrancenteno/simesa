package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "productos")
public class Producto extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    private Integer idProducto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_categoria", nullable = false)
    private Categoria categoria;

    @Column(name = "nombre", nullable = false, length = 120)
    private String nombre;

    @Column(name = "tipo_producto", length = 20)
    private String tipoProducto;

    @Column(name = "precio_base_usd", precision = 10, scale = 2)
    private BigDecimal precioBaseUsd;

    @Column(name = "stock_directo", precision = 10, scale = 2)
    private BigDecimal stockDirecto;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    public Producto() {}

    public Integer getIdProducto() { return idProducto; }
    public void setIdProducto(Integer idProducto) { this.idProducto = idProducto; }

    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getTipoProducto() { return tipoProducto; }
    public void setTipoProducto(String tipoProducto) { this.tipoProducto = tipoProducto; }

    public BigDecimal getPrecioBaseUsd() { return precioBaseUsd; }
    public void setPrecioBaseUsd(BigDecimal precioBaseUsd) { this.precioBaseUsd = precioBaseUsd; }

    public BigDecimal getStockDirecto() { return stockDirecto; }
    public void setStockDirecto(BigDecimal stockDirecto) { this.stockDirecto = stockDirecto; }

    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }
}
