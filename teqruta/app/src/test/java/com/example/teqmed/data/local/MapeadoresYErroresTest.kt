package com.example.teqmed.data.local

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import com.example.teqmed.data.error.MapeadorErroresRoom
import com.example.teqmed.data.error.ejecutarEnRoom
import com.example.teqmed.domain.error.ErrorDominio
import com.example.teqmed.domain.error.aErrorDominio
import com.example.teqmed.domain.error.ejecutarSeguro
import com.example.teqmed.domain.error.mensajeParaUsuario
import com.example.teqmed.domain.model.*
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mapeo Room <-> dominio y jerarquia de errores del sistema. */
class MapeadoresYErroresTest {

    @Test
    fun rolYUsuario_idaYVuelta() {
        val rol = Mapeadores.toDomain(RolEntity(2, "JEFE", "Jefe"), setOf(CodigoPermiso.VALIDAR_TRASLADO))
        assertEquals(CodigoRol.JEFE, rol.codigo)
        assertEquals(CodigoRol.TECNICO, Mapeadores.toDomain(RolEntity(9, "DESCONOCIDO", "X")).codigo)

        val entidad = UsuarioEntity(5, "1-9", "Ana", "a@t.cl", "hash", rolId = 2, consentimientoUbicacion = true)
        val usuario = Mapeadores.toDomain(entidad, rol)
        assertEquals("Ana", usuario.nombre)
        assertTrue(usuario.consentimientoUbicacion)
        val vuelta = Mapeadores.toEntity(usuario, "hash")
        assertEquals(entidad.copy(actualizadoEn = vuelta.actualizadoEn), vuelta)
    }

    @Test
    fun maestros_idaYVueltaYValoresDesconocidos() {
        val v = VehiculoEntity("AB12", "Toyota", "Yaris", "PARTICULAR", "DIESEL", 14.0, actualizadoEn = 7)
        val vd = Mapeadores.toDomain(v)
        assertEquals(PropiedadVehiculo.PARTICULAR, vd.propiedad)
        assertEquals(v, Mapeadores.toEntity(vd))
        val raro = Mapeadores.toDomain(v.copy(propiedad = "?", tipoCombustible = "?"))
        assertEquals(PropiedadVehiculo.EMPRESA, raro.propiedad)
        assertEquals(TipoCombustible.GASOLINA_95, raro.tipoCombustible)

        val d = DestinoEntity(1, "Hospital", "Cliente", "CLINICA", "Talca", 30.0, 1500, actualizadoEn = 7)
        val dd = Mapeadores.toDomain(d)
        assertEquals(TipoCliente.CLINICA, dd.tipoRecinto)
        assertEquals(d, Mapeadores.toEntity(dd))
        assertEquals(TipoCliente.HOSPITAL, Mapeadores.toDomain(d.copy(tipoRecinto = "?")).tipoRecinto)

        val p = ParametroSistemaEntity(3, "PRECIO_LITRO_DIESEL", 1100.0, "CNE", 7)
        val pd = Mapeadores.toDomain(p)
        assertEquals(TipoParametro.PRECIO_LITRO_DIESEL, pd.tipo)
        assertEquals(p, Mapeadores.toEntity(pd))
        assertEquals(TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE, Mapeadores.toDomain(p.copy(tipo = "?")).tipo)
    }

    @Test
    fun trasladoCompleto_conservaGpsFotoYResolucion() {
        val entidad = TrasladoEntity(
            id = "t-1", tecnicoId = 3, vehiculoPatente = "AB12", destinoId = 1, sentido = "RETORNO",
            timestampInicio = 100, timestampFin = 200, odometroInicial = 10.0, odometroFinal = 40.0,
            latitudInicio = -36.8, longitudInicio = -73.0, timestampGpsInicio = 101,
            latitudFin = -35.4, longitudFin = -71.6, timestampGpsFin = 201,
            montoPeajes = 1500, fotoPeajeUri = "content://f", timestampFotoPeaje = 150,
            costoTotal = 5000.0, precioLitroAplicado = 1300.0, tarifaKmAplicada = 100.0,
            porcentajeDesviacion = 2.0, desviacionDetectada = false,
            estado = "OBSERVADO", estadoSincronizacion = "SINCRONIZADO",
            jefeResolucionId = 2, decisionResolucion = "OBSERVADO", comentarioResolucion = "Revisar", timestampResolucion = 300
        )
        val t = Mapeadores.toDomain(entidad)
        assertEquals(SentidoTraslado.RETORNO, t.sentido)
        assertEquals(MomentoCaptura.INICIO, t.ubicacionInicio!!.momento)
        assertEquals(201L, t.ubicacionFin!!.timestampCaptura)
        assertEquals("content://f", t.evidenciaPeaje!!.fotoUriLocal)
        assertEquals(DecisionValidacion.OBSERVADO, t.resolucion!!.decision)
        assertEquals(EstadoTraslado.OBSERVADO, t.estado)

        assertEquals(entidad, Mapeadores.toEntity(t))
    }

    @Test
    fun trasladoEnCurso_sinDatosOpcionalesYConValoresDesconocidos() {
        val entidad = TrasladoEntity(
            id = "t-2", tecnicoId = 3, vehiculoPatente = "AB12", destinoId = 1, sentido = "?",
            timestampInicio = 100, odometroInicial = 10.0, estado = "?", estadoSincronizacion = "?",
            jefeResolucionId = 2, decisionResolucion = "?"
        )
        val t = Mapeadores.toDomain(entidad)
        assertNull(t.ubicacionInicio)
        assertNull(t.ubicacionFin)
        assertNull(t.evidenciaPeaje)
        assertEquals(SentidoTraslado.IDA, t.sentido)
        assertEquals(EstadoTraslado.EN_CURSO, t.estado)
        assertEquals(EstadoSincronizacion.PENDIENTE_OFFLINE, t.estadoSincronizacion)
        assertEquals(DecisionValidacion.VALIDADO, t.resolucion!!.decision)
        assertNull(Mapeadores.toDomain(entidad.copy(decisionResolucion = null)).resolucion)
        // Foto sin hora propia ni de cierre: usa la hora de inicio
        assertEquals(100L, Mapeadores.toDomain(entidad.copy(fotoPeajeUri = "f")).evidenciaPeaje!!.timestampCaptura)
    }

    @Test
    fun errores_tienenMensajeParaElUsuarioYSeClasifican() {
        val errores: List<ErrorDominio> = listOf(
            ErrorDominio.Negocio.DatosIncompletos("km"),
            ErrorDominio.Negocio.RendimientoInvalido("AB12"),
            ErrorDominio.Negocio.OdometroInconsistente(100.0, 90.0),
            ErrorDominio.Negocio.EvidenciaPeajeFaltante,
            ErrorDominio.Negocio.DistanciaOficialNoDefinida("Hospital"),
            ErrorDominio.Negocio.TarifasNoVigentes,
            ErrorDominio.Negocio.CostoInvalido(0.0),
            ErrorDominio.Negocio.TransicionNoPermitida("VALIDADO", "cerrar"),
            ErrorDominio.Sesion.CredencialesInvalidas,
            ErrorDominio.Sesion.UsuarioInactivo("Ana"),
            ErrorDominio.Sesion.PermisoDenegado("ADMIN"),
            ErrorDominio.Sesion.SesionExpirada,
            ErrorDominio.Datos.RegistroNoEncontrado("vehiculo"),
            ErrorDominio.Datos.ClaveDuplicada("AB12"),
            ErrorDominio.Datos.FalloEscritura(null),
            ErrorDominio.Datos.FalloLectura(null),
            ErrorDominio.Recurso.PermisoUbicacionDenegado,
            ErrorDominio.Recurso.UbicacionNoDisponible,
            ErrorDominio.Recurso.PermisoCamaraDenegado,
            ErrorDominio.Recurso.FotoNoGuardada,
            ErrorDominio.Sincronizacion.SinConexion,
            ErrorDominio.Sincronizacion.FalloEnvio(3),
            ErrorDominio.Inesperado(null)
        )
        errores.forEach { assertTrue(it.mensajeUsuario.isNotBlank()) }
        // Polimorfismo: solo estos dos sobrescriben esRecuperable
        assertEquals(2, errores.count { !it.esRecuperable })
        assertTrue(ErrorDominio.Negocio.OdometroInconsistente(100.0, 90.0).mensajeUsuario.contains("100"))
    }

    @Test
    fun puentesDeResultYMapeadorDeRoom() {
        val propio = ErrorDominio.Sesion.SesionExpirada
        assertEquals(propio, propio.aErrorDominio())
        assertTrue(IllegalStateException("x").aErrorDominio() is ErrorDominio.Inesperado)
        assertTrue(RuntimeException().mensajeParaUsuario().isNotBlank())

        assertEquals(5, ejecutarSeguro { 5 }.getOrThrow())
        assertTrue(ejecutarSeguro<Int> { error("boom") }.exceptionOrNull() is ErrorDominio.Inesperado)

        assertEquals(propio, MapeadorErroresRoom.mapear(propio))
        assertEquals(ErrorDominio.Datos.ClaveDuplicada("AB12"), MapeadorErroresRoom.mapear(mockk<SQLiteConstraintException>(), "AB12"))
        assertTrue(MapeadorErroresRoom.mapear(mockk<SQLiteException>()) is ErrorDominio.Datos.FalloEscritura)
        assertTrue(MapeadorErroresRoom.mapear(RuntimeException()) is ErrorDominio.Inesperado)

        assertEquals("ok", ejecutarEnRoom { "ok" }.getOrThrow())
        assertNotNull(ejecutarEnRoom<String>("AB12") { throw RuntimeException() }.exceptionOrNull())
        assertFalse(ejecutarEnRoom<String> { throw RuntimeException() }.isSuccess)
    }
}
