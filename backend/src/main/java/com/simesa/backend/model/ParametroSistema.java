package com.simesa.backend.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "parametros_sistema")
public class ParametroSistema {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_parametro")
    private Integer idParametro;

    @Column(name = "rif_empresa", length = 20)
    private String rifEmpresa;

    @Column(name = "razon_social", length = 150)
    private String razonSocial;

    @Column(name = "tasa_bcv_vigente", precision = 12, scale = 4)
    private BigDecimal tasaBcvVigente;

    @Column(name = "alicuota_iva", precision = 5, scale = 2)
    private BigDecimal alicuotaIva;

    @Column(name = "alicuota_igtf", precision = 5, scale = 2)
    private BigDecimal alicuotaIgtf;

    public ParametroSistema() {}

    public Integer getIdParametro() { return idParametro; }
    public void setIdParametro(Integer idParametro) { this.idParametro = idParametro; }

    public String getRifEmpresa() { return rifEmpresa; }
    public void setRifEmpresa(String rifEmpresa) { this.rifEmpresa = rifEmpresa; }

    public String getRazonSocial() { return razonSocial; }
    public void setRazonSocial(String razonSocial) { this.razonSocial = razonSocial; }

    public BigDecimal getTasaBcvVigente() { return tasaBcvVigente; }
    public void setTasaBcvVigente(BigDecimal tasaBcvVigente) { this.tasaBcvVigente = tasaBcvVigente; }

    public BigDecimal getAlicuotaIva() { return alicuotaIva; }
    public void setAlicuotaIva(BigDecimal alicuotaIva) { this.alicuotaIva = alicuotaIva; }

    public BigDecimal getAlicuotaIgtf() { return alicuotaIgtf; }
    public void setAlicuotaIgtf(BigDecimal alicuotaIgtf) { this.alicuotaIgtf = alicuotaIgtf; }
}
