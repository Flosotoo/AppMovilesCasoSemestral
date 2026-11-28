package com.teqmed.maestros.model;

import jakarta.persistence.*;

/** Vehiculo de flota corporativa o particular con rendimiento base (EP07: RF-30, RN01). */
@Entity
@Table(name = "vehiculos_teqruta")
public class Vehiculo {
    @Id
    private String patente;

    @Column(nullable = false)
    private String marca;

    @Column(nullable = false)
    private String modelo;

    @Column(nullable = false)
    private String propiedad;

    @Column(name = "tipo_combustible", nullable = false)
    private String tipoCombustible;

    @Column(name = "rendimiento_km_l", nullable = false)
    private double rendimientoKmL;

    private boolean activo = true;
    private long actualizadoEn = System.currentTimeMillis();

    public Vehiculo() {}

    public Vehiculo(String patente, String marca, String modelo, String propiedad, String tipoCombustible, double rendimientoKmL, boolean activo) {
        this.patente = patente;
        this.marca = marca;
        this.modelo = modelo;
        this.propiedad = propiedad;
        this.tipoCombustible = tipoCombustible;
        this.rendimientoKmL = rendimientoKmL;
        this.activo = activo;
        this.actualizadoEn = System.currentTimeMillis();
    }

    public String getPatente() { return patente; }
    public void setPatente(String p) { this.patente = p; }
    public String getMarca() { return marca; }
    public void setMarca(String m) { this.marca = m; }
    public String getModelo() { return modelo; }
    public void setModelo(String m) { this.modelo = m; }
    public String getPropiedad() { return propiedad; }
    public void setPropiedad(String p) { this.propiedad = p; }
    public String getTipoCombustible() { return tipoCombustible; }
    public void setTipoCombustible(String t) { this.tipoCombustible = t; }
    public double getRendimientoKmL() { return rendimientoKmL; }
    public void setRendimientoKmL(double r) { this.rendimientoKmL = r; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean a) { this.activo = a; }
    public long getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(long t) { this.actualizadoEn = t; }
}
