package com.simesa.backend.model;

import jakarta.persistence.*;

@Entity
@Table(name = "mesas")
public class Mesa extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_mesa")
    private Integer idMesa;

    @Column(name = "numero_identificador", nullable = false, unique = true, length = 20)
    private String numeroIdentificador;

    @Column(name = "sector", length = 50)
    private String sector;

    @Column(name = "capacidad", nullable = false)
    private Integer capacidad;

    @Column(name = "estado_uso", length = 20)
    private String estadoUso;

    @Column(name = "activa", nullable = false)
    private Boolean activa = true;

    public Mesa() {}

    public Integer getIdMesa() { return idMesa; }
    public void setIdMesa(Integer idMesa) { this.idMesa = idMesa; }

    public String getNumeroIdentificador() { return numeroIdentificador; }
    public void setNumeroIdentificador(String numeroIdentificador) { this.numeroIdentificador = numeroIdentificador; }

    public String getSector() { return sector; }
    public void setSector(String sector) { this.sector = sector; }

    public Integer getCapacidad() { return capacidad; }
    public void setCapacidad(Integer capacidad) { this.capacidad = capacidad; }

    public String getEstadoUso() { return estadoUso; }
    public void setEstadoUso(String estadoUso) { this.estadoUso = estadoUso; }

    public Boolean getActiva() { return activa; }
    public void setActiva(Boolean activa) { this.activa = activa; }
}
