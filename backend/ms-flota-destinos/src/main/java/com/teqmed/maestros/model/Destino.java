package com.teqmed.maestros.model;

import jakarta.persistence.*;

/** Recinto clinico con distancia oficial tabulada desde Concepcion (EP07: RF-31, RN03). */
@Entity
@Table(name = "destinos_teqruta")
public class Destino {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nombre_institucion", nullable = false)
    private String nombreInstitucion;

    @Column(name = "nombre_cliente", nullable = false)
    private String nombreCliente;

    @Column(name = "tipo_recinto", nullable = false)
    private String tipoRecinto;

    @Column(nullable = false)
    private String comuna;

    @Column(name = "distancia_oficial_km", nullable = false)
    private double distanciaOficialKm;

    @Column(name = "monto_peaje_estandar")
    private int montoPeajeEstandar = 0;

    private boolean activo = true;
    private long actualizadoEn = System.currentTimeMillis();

    public Destino() {}

    public Destino(String nombreInstitucion, String nombreCliente, String tipoRecinto, String comuna, double distanciaOficialKm, int montoPeajeEstandar, boolean activo) {
        this.nombreInstitucion = nombreInstitucion;
        this.nombreCliente = nombreCliente;
        this.tipoRecinto = tipoRecinto;
        this.comuna = comuna;
        this.distanciaOficialKm = distanciaOficialKm;
        this.montoPeajeEstandar = montoPeajeEstandar;
        this.activo = activo;
        this.actualizadoEn = System.currentTimeMillis();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombreInstitucion() { return nombreInstitucion; }
    public void setNombreInstitucion(String n) { this.nombreInstitucion = n; }
    public String getNombreCliente() { return nombreCliente; }
    public void setNombreCliente(String n) { this.nombreCliente = n; }
    public String getTipoRecinto() { return tipoRecinto; }
    public void setTipoRecinto(String t) { this.tipoRecinto = t; }
    public String getComuna() { return comuna; }
    public void setComuna(String c) { this.comuna = c; }
    public double getDistanciaOficialKm() { return distanciaOficialKm; }
    public void setDistanciaOficialKm(double d) { this.distanciaOficialKm = d; }
    public int getMontoPeajeEstandar() { return montoPeajeEstandar; }
    public void setMontoPeajeEstandar(int m) { this.montoPeajeEstandar = m; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean a) { this.activo = a; }
    public long getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(long t) { this.actualizadoEn = t; }
}
