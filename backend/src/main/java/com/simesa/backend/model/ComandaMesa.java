package com.simesa.backend.model;

import com.simesa.backend.model.keys.ComandaMesaId;
import jakarta.persistence.*;

@Entity
@Table(name = "comanda_mesas")
public class ComandaMesa extends Auditable {

    @EmbeddedId
    private ComandaMesaId id = new ComandaMesaId();

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("idComanda")
    @JoinColumn(name = "id_comanda")
    private Comanda comanda;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("idMesa")
    @JoinColumn(name = "id_mesa")
    private Mesa mesa;

    @Column(name = "es_mesa_principal")
    private Boolean esMesaPrincipal;

    public ComandaMesa() {}

    public ComandaMesaId getId() { return id; }
    public void setId(ComandaMesaId id) { this.id = id; }

    public Comanda getComanda() { return comanda; }
    public void setComanda(Comanda comanda) { this.comanda = comanda; }

    public Mesa getMesa() { return mesa; }
    public void setMesa(Mesa mesa) { this.mesa = mesa; }

    public Boolean getEsMesaPrincipal() { return esMesaPrincipal; }
    public void setEsMesaPrincipal(Boolean esMesaPrincipal) { this.esMesaPrincipal = esMesaPrincipal; }
}
