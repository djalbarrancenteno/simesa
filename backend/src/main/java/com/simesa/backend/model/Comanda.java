package com.simesa.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "comandas")
public class Comanda extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comanda")
    private Integer idComanda;

    @Column(name = "uuid_offline", unique = true)
    private UUID uuidOffline;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_mesonero", nullable = false)
    private User mesonero;

    @Column(name = "fecha_apertura", nullable = false)
    private LocalDateTime fechaApertura;

    @Column(name = "num_comensales")
    private Integer numComensales;

    @Column(name = "estado_comanda", length = 20)
    private String estadoComanda;

    public Comanda() {}

    public Integer getIdComanda() { return idComanda; }
    public void setIdComanda(Integer idComanda) { this.idComanda = idComanda; }

    public UUID getUuidOffline() { return uuidOffline; }
    public void setUuidOffline(UUID uuidOffline) { this.uuidOffline = uuidOffline; }

    public User getMesonero() { return mesonero; }
    public void setMesonero(User mesonero) { this.mesonero = mesonero; }

    public LocalDateTime getFechaApertura() { return fechaApertura; }
    public void setFechaApertura(LocalDateTime fechaApertura) { this.fechaApertura = fechaApertura; }

    public Integer getNumComensales() { return numComensales; }
    public void setNumComensales(Integer numComensales) { this.numComensales = numComensales; }

    public String getEstadoComanda() { return estadoComanda; }
    public void setEstadoComanda(String estadoComanda) { this.estadoComanda = estadoComanda; }
}
