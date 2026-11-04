package com.simesa.backend.model.keys;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class ComandaMesaId implements Serializable {

    @Column(name = "id_comanda")
    private Integer idComanda;

    @Column(name = "id_mesa")
    private Integer idMesa;

    public ComandaMesaId() {}

    public ComandaMesaId(Integer idComanda, Integer idMesa) {
        this.idComanda = idComanda;
        this.idMesa = idMesa;
    }

    public Integer getIdComanda() { return idComanda; }
    public void setIdComanda(Integer idComanda) { this.idComanda = idComanda; }

    public Integer getIdMesa() { return idMesa; }
    public void setIdMesa(Integer idMesa) { this.idMesa = idMesa; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ComandaMesaId that = (ComandaMesaId) o;
        return Objects.equals(idComanda, that.idComanda) && Objects.equals(idMesa, that.idMesa);
    }

    @Override
    public int hashCode() {
        return Objects.hash(idComanda, idMesa);
    }
}
