package com.example.teqmed.data.remote.dto

import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.local.VehiculoEntity
import com.google.gson.annotations.SerializedName

data class EstadoRequestDto(
    @SerializedName("activo") val activo: Boolean,
    // Hora en que se hizo el cambio en el telefono (puede ser antes de tener conexion)
    @SerializedName("actualizadoEn") val actualizadoEn: Long = System.currentTimeMillis()
)

data class LoginRequestDto(
    @SerializedName("email") val email: String,
    @SerializedName("clave") val clave: String
)

/** Registro desde el login: la cuenta nace como TECNICO inactiva (la activa un administrador). */
data class RegistroRequestDto(
    @SerializedName("rut") val rut: String,
    @SerializedName("nombre") val nombre: String,
    @SerializedName("email") val email: String,
    @SerializedName("clave") val clave: String
)

/** Recuperacion de clave: el RUT y el correo deben ser de la misma cuenta. */
data class RecuperarClaveRequestDto(
    @SerializedName("rut") val rut: String,
    @SerializedName("email") val email: String,
    @SerializedName("claveNueva") val claveNueva: String
)

/** Modificacion de perfil: claveNueva vacia = no cambia la clave. */
data class PerfilRequestDto(
    @SerializedName("nombre") val nombre: String,
    @SerializedName("email") val email: String,
    @SerializedName("claveActual") val claveActual: String,
    @SerializedName("claveNueva") val claveNueva: String
)

data class LoginResponseDto(
    @SerializedName("id") val id: Long,
    @SerializedName("rut") val rut: String,
    @SerializedName("nombre") val nombre: String,
    @SerializedName("email") val email: String,
    @SerializedName("rolId") val rolId: Long,
    @SerializedName("rolCodigo") val rolCodigo: String,
    @SerializedName("consentimientoUbicacion") val consentimientoUbicacion: Boolean
)

data class UsuarioDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("rut") val rut: String,
    @SerializedName("nombre") val nombre: String,
    @SerializedName("email") val email: String,
    // Solo viaja al crear la cuenta; el servidor nunca la devuelve
    @SerializedName("hashClave") val hashClave: String? = null,
    @SerializedName("rolId") val rolId: Long,
    @SerializedName("activo") val activo: Boolean = true,
    @SerializedName("primerAcceso") val primerAcceso: Boolean = true,
    @SerializedName("consentimientoUbicacion") val consentimientoUbicacion: Boolean = false,
    @SerializedName("actualizadoEn") val actualizadoEn: Long = System.currentTimeMillis()
)

fun UsuarioEntity.toDto(): UsuarioDto = UsuarioDto(
    id = if (id == 0L) null else id,
    rut = rut,
    nombre = nombre,
    email = email,
    hashClave = hashClave,
    rolId = rolId,
    activo = activo,
    primerAcceso = primerAcceso,
    consentimientoUbicacion = consentimientoUbicacion,
    actualizadoEn = actualizadoEn
)

fun UsuarioDto.toEntity(): UsuarioEntity = UsuarioEntity(
    id = id ?: 0L,
    rut = rut,
    nombre = nombre,
    email = email,
    hashClave = hashClave ?: "",
    rolId = rolId,
    activo = activo,
    primerAcceso = primerAcceso,
    consentimientoUbicacion = consentimientoUbicacion,
    actualizadoEn = actualizadoEn
)

data class VehiculoDto(
    @SerializedName("patente") val patente: String,
    @SerializedName("marca") val marca: String,
    @SerializedName("modelo") val modelo: String,
    @SerializedName("propiedad") val propiedad: String,
    @SerializedName("tipoCombustible") val tipoCombustible: String,
    @SerializedName("rendimientoKmL") val rendimientoKmL: Double,
    @SerializedName("activo") val activo: Boolean = true,
    @SerializedName("actualizadoEn") val actualizadoEn: Long = System.currentTimeMillis()
)

fun VehiculoEntity.toDto(): VehiculoDto = VehiculoDto(
    patente = patente,
    marca = marca,
    modelo = modelo,
    propiedad = propiedad,
    tipoCombustible = tipoCombustible,
    rendimientoKmL = rendimientoKmL,
    activo = activo,
    actualizadoEn = actualizadoEn
)

fun VehiculoDto.toEntity(): VehiculoEntity = VehiculoEntity(
    patente = patente,
    marca = marca,
    modelo = modelo,
    propiedad = propiedad,
    tipoCombustible = tipoCombustible,
    rendimientoKmL = rendimientoKmL,
    activo = activo,
    actualizadoEn = actualizadoEn
)

data class DestinoDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("nombreInstitucion") val nombreInstitucion: String,
    @SerializedName("nombreCliente") val nombreCliente: String,
    @SerializedName("tipoRecinto") val tipoRecinto: String,
    @SerializedName("comuna") val comuna: String,
    @SerializedName("distanciaOficialKm") val distanciaOficialKm: Double,
    @SerializedName("montoPeajeEstandar") val montoPeajeEstandar: Int = 0,
    @SerializedName("activo") val activo: Boolean = true,
    @SerializedName("actualizadoEn") val actualizadoEn: Long = System.currentTimeMillis()
)

fun DestinoEntity.toDto(): DestinoDto = DestinoDto(
    id = if (id == 0L) null else id,
    nombreInstitucion = nombreInstitucion,
    nombreCliente = nombreCliente,
    tipoRecinto = tipoRecinto,
    comuna = comuna,
    distanciaOficialKm = distanciaOficialKm,
    montoPeajeEstandar = montoPeajeEstandar,
    activo = activo,
    actualizadoEn = actualizadoEn
)

fun DestinoDto.toEntity(): DestinoEntity = DestinoEntity(
    id = id ?: 0L,
    nombreInstitucion = nombreInstitucion,
    nombreCliente = nombreCliente,
    tipoRecinto = tipoRecinto,
    comuna = comuna,
    distanciaOficialKm = distanciaOficialKm,
    montoPeajeEstandar = montoPeajeEstandar,
    activo = activo,
    actualizadoEn = actualizadoEn
)

data class ParametroRequestDto(
    @SerializedName("valor") val valor: Double,
    @SerializedName("fuenteReferencia") val fuenteReferencia: String,
    @SerializedName("fechaActualizacion") val fechaActualizacion: Long = System.currentTimeMillis()
)

data class ParametroDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("tipo") val tipo: String,
    @SerializedName("valor") val valor: Double,
    @SerializedName("fuenteReferencia") val fuenteReferencia: String = "",
    @SerializedName("fechaActualizacion") val fechaActualizacion: Long = System.currentTimeMillis()
)

fun ParametroDto.toEntity(): ParametroSistemaEntity = ParametroSistemaEntity(
    id = id ?: 0L,
    tipo = tipo,
    valor = valor,
    fuenteReferencia = fuenteReferencia,
    fechaActualizacion = fechaActualizacion
)

data class PeajeRemotoDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("monto") val monto: Int,
    @SerializedName("fotoUri") val fotoUri: String = "",
    @SerializedName("timestampFoto") val timestampFoto: Long = System.currentTimeMillis(),
    @SerializedName("fotoBase64") val fotoBase64: String? = null
)

data class TrasladoRemotoDto(
    @SerializedName("id") val id: String,
    @SerializedName("tecnicoId") val tecnicoId: Long,
    @SerializedName("vehiculoPatente") val vehiculoPatente: String,
    @SerializedName("destinoId") val destinoId: Long,
    @SerializedName("sentido") val sentido: String = "IDA",
    @SerializedName("timestampInicio") val timestampInicio: Long,
    @SerializedName("timestampFin") val timestampFin: Long? = null,
    @SerializedName("odometroInicial") val odometroInicial: Double,
    @SerializedName("odometroFinal") val odometroFinal: Double? = null,
    @SerializedName("latitudInicio") val latitudInicio: Double? = null,
    @SerializedName("longitudInicio") val longitudInicio: Double? = null,
    @SerializedName("timestampGpsInicio") val timestampGpsInicio: Long? = null,
    @SerializedName("latitudFin") val latitudFin: Double? = null,
    @SerializedName("longitudFin") val longitudFin: Double? = null,
    @SerializedName("timestampGpsFin") val timestampGpsFin: Long? = null,
    @SerializedName("montoPeajes") val montoPeajes: Int = 0,
    @SerializedName("fotoPeajeUri") val fotoPeajeUri: String? = null,
    @SerializedName("timestampFotoPeaje") val timestampFotoPeaje: Long? = null,
    @SerializedName("costoTotal") val costoTotal: Double? = null,
    @SerializedName("precioLitroAplicado") val precioLitroAplicado: Double? = null,
    @SerializedName("tarifaKmAplicada") val tarifaKmAplicada: Double? = null,
    @SerializedName("porcentajeDesviacion") val porcentajeDesviacion: Double? = null,
    @SerializedName("desviacionDetectada") val desviacionDetectada: Boolean = false,
    @SerializedName("estado") val estado: String = "EN_CURSO",
    @SerializedName("jefeResolucionId") val jefeResolucionId: Long? = null,
    @SerializedName("decisionResolucion") val decisionResolucion: String? = null,
    @SerializedName("comentarioResolucion") val comentarioResolucion: String? = null,
    @SerializedName("timestampResolucion") val timestampResolucion: Long? = null,
    @SerializedName("peajes") val peajes: List<PeajeRemotoDto> = emptyList()
)

data class ResolucionRequestDto(
    @SerializedName("jefeResolucionId") val jefeResolucionId: Long,
    @SerializedName("decisionResolucion") val decisionResolucion: String,
    @SerializedName("comentarioResolucion") val comentarioResolucion: String,
    // Hora en que el jefe resolvio en su telefono, aunque llegue despues al servidor
    @SerializedName("timestampResolucion") val timestampResolucion: Long? = null
)

/** Traslado que viene del servidor: queda SINCRONIZADO porque ya esta en ms-traslados. */
fun TrasladoRemotoDto.toEntity(): TrasladoEntity = TrasladoEntity(
    id = id,
    tecnicoId = tecnicoId,
    vehiculoPatente = vehiculoPatente,
    destinoId = destinoId,
    sentido = sentido,
    timestampInicio = timestampInicio,
    timestampFin = timestampFin,
    odometroInicial = odometroInicial,
    odometroFinal = odometroFinal,
    latitudInicio = latitudInicio,
    longitudInicio = longitudInicio,
    timestampGpsInicio = timestampGpsInicio,
    latitudFin = latitudFin,
    longitudFin = longitudFin,
    timestampGpsFin = timestampGpsFin,
    montoPeajes = montoPeajes,
    fotoPeajeUri = fotoPeajeUri,
    timestampFotoPeaje = timestampFotoPeaje,
    costoTotal = costoTotal,
    precioLitroAplicado = precioLitroAplicado,
    tarifaKmAplicada = tarifaKmAplicada,
    porcentajeDesviacion = porcentajeDesviacion,
    desviacionDetectada = desviacionDetectada,
    estado = estado,
    estadoSincronizacion = "SINCRONIZADO",
    jefeResolucionId = jefeResolucionId,
    decisionResolucion = decisionResolucion,
    comentarioResolucion = comentarioResolucion,
    timestampResolucion = timestampResolucion
)

fun TrasladoEntity.toRemoteDto(peajes: List<PeajeEntity> = emptyList()): TrasladoRemotoDto = TrasladoRemotoDto(
    id = id,
    tecnicoId = tecnicoId,
    vehiculoPatente = vehiculoPatente,
    destinoId = destinoId,
    sentido = sentido,
    timestampInicio = timestampInicio,
    timestampFin = timestampFin,
    odometroInicial = odometroInicial,
    odometroFinal = odometroFinal,
    latitudInicio = latitudInicio,
    longitudInicio = longitudInicio,
    timestampGpsInicio = timestampGpsInicio,
    latitudFin = latitudFin,
    longitudFin = longitudFin,
    timestampGpsFin = timestampGpsFin,
    montoPeajes = montoPeajes,
    fotoPeajeUri = fotoPeajeUri,
    timestampFotoPeaje = timestampFotoPeaje,
    costoTotal = costoTotal,
    precioLitroAplicado = precioLitroAplicado,
    tarifaKmAplicada = tarifaKmAplicada,
    porcentajeDesviacion = porcentajeDesviacion,
    desviacionDetectada = desviacionDetectada,
    estado = estado,
    jefeResolucionId = jefeResolucionId,
    decisionResolucion = decisionResolucion,
    comentarioResolucion = comentarioResolucion,
    timestampResolucion = timestampResolucion,
    peajes = peajes.map { PeajeRemotoDto(monto = it.monto, fotoUri = it.fotoUri, timestampFoto = it.timestampFoto, fotoBase64 = it.fotoBase64) }
)
