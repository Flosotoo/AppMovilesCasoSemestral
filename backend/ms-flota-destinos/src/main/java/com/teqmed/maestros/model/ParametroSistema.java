package com.teqmed.maestros.model;

import jakarta.persistence.*;

/** Parametro tarifario o de auditoria vigente en TEQMED SpA (EP03/EP07: RF-16, RF-32). */
@Entity
@Table(name = "parametros_teqruta")
public class ParametroSistema {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String tipo;

    @Column(nullable = false)
    private double valor;

    @Column(name = "fuente_referencia")
    private String fuenteReferencia = "";

    @Column(name = "fecha_actualizacion")
    private long fechaActualizacion = System.currentTimeMillis();

    public ParametroSistema() {}

    public ParametroSistema(String tipo, double valor, String fuenteReferencia) {
        this.tipo = tipo;
        this.valor = valor;
        this.fuenteReferencia = fuenteReferencia;
        this.fechaActualizacion = System.currentTimeMillis();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTipo() { return tipo; }
    public void setTipo(String t) { this.tipo = t; }
    public double getValor() { return valor; }
    public void setValor(double v) { this.valor = v; }
    public String getFuenteReferencia() { return fuenteReferencia; }
    public void setFuenteReferencia(String f) { this.fuenteReferencia = f; }
    public long getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(long t) { this.fechaActualizacion = t; }
}
