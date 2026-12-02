package com.teqmed.traslados.model;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

/** Registro central de traslado operativo con tarifas congeladas y auditoria GPS (EP02-EP06). */
@Entity
@Table(name = "traslados_teqruta")
public class Traslado {
    @Id
    private String id;

    @Column(name = "tecnico_id", nullable = false)
    private Long tecnicoId;

    @Column(name = "vehiculo_patente", nullable = false)
    private String vehiculoPatente;

    @Column(name = "destino_id", nullable = false)
    private Long destinoId;

    private String sentido = "IDA";
    private long timestampInicio;
    private Long timestampFin;
    private double odometroInicial;
    private Double odometroFinal;

    private Double latitudInicio;
    private Double longitudInicio;
    private Long timestampGpsInicio;
    private Double latitudFin;
    private Double longitudFin;
    private Long timestampGpsFin;

    private int montoPeajes = 0;
    private String fotoPeajeUri;
    private Long timestampFotoPeaje;

    private Double costoTotal;
    private Double precioLitroAplicado;
    private Double tarifaKmAplicada;

    private Double porcentajeDesviacion;
    private boolean desviacionDetectada = false;

    private String estado = "EN_CURSO";

    private Long jefeResolucionId;
    private String decisionResolucion;
    private String comentarioResolucion;
    private Long timestampResolucion;

    @OneToMany(mappedBy = "traslado", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<Peaje> peajes = new ArrayList<>();

    public Traslado() {}

    /** Estados validos de un traslado. */
    public static final List<String> ESTADOS_VALIDOS = List.of("EN_CURSO", "FINALIZADO", "VALIDADO", "OBSERVADO", "RECHAZADO");

    /**
     * Orden del flujo: EN_CURSO (0) -> FINALIZADO (1) -> resuelto por jefatura (2).
     * Sirve para que un envio atrasado no devuelva un traslado a un estado anterior.
     */
    public static int nivelEstado(String estado) {
        if (estado == null) return -1;
        return switch (estado) {
            case "EN_CURSO" -> 0;
            case "FINALIZADO" -> 1;
            case "VALIDADO", "OBSERVADO", "RECHAZADO" -> 2;
            default -> -1;
        };
    }

    public void reemplazarPeajes(List<Peaje> nuevos) {
        this.peajes.clear();
        if (nuevos != null) {
            for (Peaje p : nuevos) {
                Peaje copia = new Peaje(p.getMonto(), p.getFotoUri(), p.getTimestampFoto());
                copia.setFotoBase64(p.getFotoBase64());
                copia.setTraslado(this);
                this.peajes.add(copia);
            }
        }
    }

    public void copiarCamposDesde(Traslado origen) {
        this.tecnicoId = origen.tecnicoId;
        this.vehiculoPatente = origen.vehiculoPatente;
        this.destinoId = origen.destinoId;
        this.sentido = origen.sentido != null ? origen.sentido : "IDA";
        this.timestampInicio = origen.timestampInicio;
        this.timestampFin = origen.timestampFin;
        this.odometroInicial = origen.odometroInicial;
        this.odometroFinal = origen.odometroFinal;
        this.latitudInicio = origen.latitudInicio;
        this.longitudInicio = origen.longitudInicio;
        this.timestampGpsInicio = origen.timestampGpsInicio;
        this.latitudFin = origen.latitudFin;
        this.longitudFin = origen.longitudFin;
        this.timestampGpsFin = origen.timestampGpsFin;
        this.montoPeajes = origen.montoPeajes;
        this.fotoPeajeUri = origen.fotoPeajeUri;
        this.timestampFotoPeaje = origen.timestampFotoPeaje;
        this.costoTotal = origen.costoTotal;
        this.precioLitroAplicado = origen.precioLitroAplicado;
        this.tarifaKmAplicada = origen.tarifaKmAplicada;
        this.porcentajeDesviacion = origen.porcentajeDesviacion;
        this.desviacionDetectada = origen.desviacionDetectada;
        if (origen.estado != null) this.estado = origen.estado;
        if (origen.jefeResolucionId != null) this.jefeResolucionId = origen.jefeResolucionId;
        if (origen.decisionResolucion != null) this.decisionResolucion = origen.decisionResolucion;
        if (origen.comentarioResolucion != null) this.comentarioResolucion = origen.comentarioResolucion;
        if (origen.timestampResolucion != null) this.timestampResolucion = origen.timestampResolucion;
        reemplazarPeajes(origen.peajes);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Long getTecnicoId() { return tecnicoId; }
    public void setTecnicoId(Long v) { this.tecnicoId = v; }
    public String getVehiculoPatente() { return vehiculoPatente; }
    public void setVehiculoPatente(String v) { this.vehiculoPatente = v; }
    public Long getDestinoId() { return destinoId; }
    public void setDestinoId(Long v) { this.destinoId = v; }
    public String getSentido() { return sentido; }
    public void setSentido(String v) { this.sentido = v; }
    public long getTimestampInicio() { return timestampInicio; }
    public void setTimestampInicio(long v) { this.timestampInicio = v; }
    public Long getTimestampFin() { return timestampFin; }
    public void setTimestampFin(Long v) { this.timestampFin = v; }
    public double getOdometroInicial() { return odometroInicial; }
    public void setOdometroInicial(double v) { this.odometroInicial = v; }
    public Double getOdometroFinal() { return odometroFinal; }
    public void setOdometroFinal(Double v) { this.odometroFinal = v; }
    public Double getLatitudInicio() { return latitudInicio; }
    public void setLatitudInicio(Double v) { this.latitudInicio = v; }
    public Double getLongitudInicio() { return longitudInicio; }
    public void setLongitudInicio(Double v) { this.longitudInicio = v; }
    public Long getTimestampGpsInicio() { return timestampGpsInicio; }
    public void setTimestampGpsInicio(Long v) { this.timestampGpsInicio = v; }
    public Double getLatitudFin() { return latitudFin; }
    public void setLatitudFin(Double v) { this.latitudFin = v; }
    public Double getLongitudFin() { return longitudFin; }
    public void setLongitudFin(Double v) { this.longitudFin = v; }
    public Long getTimestampGpsFin() { return timestampGpsFin; }
    public void setTimestampGpsFin(Long v) { this.timestampGpsFin = v; }
    public int getMontoPeajes() { return montoPeajes; }
    public void setMontoPeajes(int v) { this.montoPeajes = v; }
    public String getFotoPeajeUri() { return fotoPeajeUri; }
    public void setFotoPeajeUri(String v) { this.fotoPeajeUri = v; }
    public Long getTimestampFotoPeaje() { return timestampFotoPeaje; }
    public void setTimestampFotoPeaje(Long v) { this.timestampFotoPeaje = v; }
    public Double getCostoTotal() { return costoTotal; }
    public void setCostoTotal(Double v) { this.costoTotal = v; }
    public Double getPrecioLitroAplicado() { return precioLitroAplicado; }
    public void setPrecioLitroAplicado(Double v) { this.precioLitroAplicado = v; }
    public Double getTarifaKmAplicada() { return tarifaKmAplicada; }
    public void setTarifaKmAplicada(Double v) { this.tarifaKmAplicada = v; }
    public Double getPorcentajeDesviacion() { return porcentajeDesviacion; }
    public void setPorcentajeDesviacion(Double v) { this.porcentajeDesviacion = v; }
    public boolean isDesviacionDetectada() { return desviacionDetectada; }
    public void setDesviacionDetectada(boolean v) { this.desviacionDetectada = v; }
    public String getEstado() { return estado; }
    public void setEstado(String v) { this.estado = v; }
    public Long getJefeResolucionId() { return jefeResolucionId; }
    public void setJefeResolucionId(Long v) { this.jefeResolucionId = v; }
    public String getDecisionResolucion() { return decisionResolucion; }
    public void setDecisionResolucion(String v) { this.decisionResolucion = v; }
    public String getComentarioResolucion() { return comentarioResolucion; }
    public void setComentarioResolucion(String v) { this.comentarioResolucion = v; }
    public Long getTimestampResolucion() { return timestampResolucion; }
    public void setTimestampResolucion(Long v) { this.timestampResolucion = v; }
    public List<Peaje> getPeajes() { return peajes; }
    public void setPeajes(List<Peaje> peajes) { this.peajes = peajes != null ? peajes : new ArrayList<>(); }
}
