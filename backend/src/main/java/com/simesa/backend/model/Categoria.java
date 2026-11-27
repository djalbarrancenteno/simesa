package com.simesa.backend.model;

import jakarta.persistence.*;

@Entity
@Table(name = "categorias")
public class Categoria extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_categoria")
    private Integer idCategoria;

    @Column(name = "nombre", nullable = false, length = 80)
    private String nombre;

    @Column(name = "area_despacho", length = 20)
    private String areaDespacho;

    @Column(name = "activa", nullable = false)
    private Boolean activa = true;

    public Categoria() {}

    public Integer getIdCategoria() { return idCategoria; }
    public void setIdCategoria(Integer idCategoria) { this.idCategoria = idCategoria; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getAreaDespacho() { return areaDespacho; }
    public void setAreaDespacho(String areaDespacho) { this.areaDespacho = areaDespacho; }

    public Boolean getActiva() { return activa; }
    public void setActiva(Boolean activa) { this.activa = activa; }
}
