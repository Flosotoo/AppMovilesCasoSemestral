package com.teqmed.traslados.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

/** Comprobante individual de peaje asociado a un traslado (EP02/EP03: RF-08, RF-13). */
@Entity
@Table(name = "peajes_teqruta")
public class Peaje {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int monto;

    @Column(name = "foto_uri")
    private String fotoUri = "";

    @Column(name = "timestamp_foto")
    private long timestampFoto = System.currentTimeMillis();

    /** Foto del ticket comprimida en JPEG y codificada en Base64, para verla desde otros telefonos. */
    @Lob
    @Column(name = "foto_base64", columnDefinition = "CLOB")
    private String fotoBase64;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "traslado_id", nullable = false)
    @JsonIgnore
    private Traslado traslado;

    public Peaje() {}

    public Peaje(int monto, String fotoUri, long timestampFoto) {
        this.monto = monto;
        this.fotoUri = fotoUri != null ? fotoUri : "";
        this.timestampFoto = timestampFoto > 0 ? timestampFoto : System.currentTimeMillis();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public int getMonto() { return monto; }
    public void setMonto(int m) { this.monto = m; }
    public String getFotoUri() { return fotoUri; }
    public void setFotoUri(String u) { this.fotoUri = u; }
    public String getFotoBase64() { return fotoBase64; }
    public void setFotoBase64(String f) { this.fotoBase64 = f; }
    public long getTimestampFoto() { return timestampFoto; }
    public void setTimestampFoto(long t) { this.timestampFoto = t; }
    public Traslado getTraslado() { return traslado; }
    public void setTraslado(Traslado t) { this.traslado = t; }
}
