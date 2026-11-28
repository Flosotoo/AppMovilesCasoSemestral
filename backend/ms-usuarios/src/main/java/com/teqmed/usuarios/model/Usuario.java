package com.teqmed.usuarios.model;

import jakarta.persistence.*;

/** Cuenta de usuario corporativa TEQMED SpA (EP01: RF-01, RF-34, RF-35). */
@Entity
@Table(name = "usuarios_teqruta")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String rut;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "hash_clave", nullable = false)
    private String hashClave;

    @Column(name = "rol_id", nullable = false)
    private Long rolId;

    private boolean activo = true;
    private boolean primerAcceso = true;
    private boolean consentimientoUbicacion = false;
    private long actualizadoEn = System.currentTimeMillis();

    public Usuario() {}

    public Usuario(String rut, String nombre, String email, String hashClave, Long rolId,
                   boolean activo, boolean primerAcceso, boolean consentimientoUbicacion) {
        this.rut = rut;
        this.nombre = nombre;
        this.email = email;
        this.hashClave = hashClave;
        this.rolId = rolId;
        this.activo = activo;
        this.primerAcceso = primerAcceso;
        this.consentimientoUbicacion = consentimientoUbicacion;
        this.actualizadoEn = System.currentTimeMillis();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRut() { return rut; }
    public void setRut(String rut) { this.rut = rut; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getHashClave() { return hashClave; }
    public void setHashClave(String hashClave) { this.hashClave = hashClave; }
    public Long getRolId() { return rolId; }
    public void setRolId(Long rolId) { this.rolId = rolId; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public boolean isPrimerAcceso() { return primerAcceso; }
    public void setPrimerAcceso(boolean primerAcceso) { this.primerAcceso = primerAcceso; }
    public boolean isConsentimientoUbicacion() { return consentimientoUbicacion; }
    public void setConsentimientoUbicacion(boolean c) { this.consentimientoUbicacion = c; }
    public long getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(long t) { this.actualizadoEn = t; }
}
