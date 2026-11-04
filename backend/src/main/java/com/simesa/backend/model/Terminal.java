package com.simesa.backend.model;

import jakarta.persistence.*;

@Entity
@Table(name = "terminales")
public class Terminal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_terminal")
    private Integer idTerminal;

    @Column(name = "nombre_dispositivo", nullable = false, length = 80)
    private String nombreDispositivo;

    @Column(name = "area_operativa", length = 20)
    private String areaOperativa;

    @Column(name = "metodo_recepcion", length = 20)
    private String metodoRecepcion;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    public Terminal() {}

    public Integer getIdTerminal() { return idTerminal; }
    public void setIdTerminal(Integer idTerminal) { this.idTerminal = idTerminal; }

    public String getNombreDispositivo() { return nombreDispositivo; }
    public void setNombreDispositivo(String nombreDispositivo) { this.nombreDispositivo = nombreDispositivo; }

    public String getAreaOperativa() { return areaOperativa; }
    public void setAreaOperativa(String areaOperativa) { this.areaOperativa = areaOperativa; }

    public String getMetodoRecepcion() { return metodoRecepcion; }
    public void setMetodoRecepcion(String metodoRecepcion) { this.metodoRecepcion = metodoRecepcion; }

    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }
}
