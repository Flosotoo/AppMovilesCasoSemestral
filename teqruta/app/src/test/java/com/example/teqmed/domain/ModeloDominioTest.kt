package com.example.teqmed.domain

import com.example.teqmed.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas de las clases del dominio (comportamiento propio de cada entidad). */
class ModeloDominioTest {

    private val valorizacion = ResultadoValorizacion(
        kilometrosComputados = 30.0, costoCombustibleOReembolso = 3250.0, montoPeaje = 1500,
        costoTotal = 4750.0, precioLitroAplicado = 1300.0, tarifaKmAplicada = 108.3,
        reglaAplicada = "Combustible", desviacion = Desviacion(30.0, 30.0)
    )

    @Test
    fun traslado_recorreSuMaquinaDeEstados() {
        val enCurso = Traslado(id = "t", tecnicoId = 1, vehiculoPatente = "AB", destinoId = 1, timestampInicio = 10, odometroInicial = 100.0)
        assertTrue(enCurso.estaEnCurso())
        assertFalse(enCurso.puedeResolverse())
        assertNull(enCurso.distanciaDeclarada())
        assertTrue(enCurso.estaPendienteDeEnvio())

        val cerrado = enCurso.cerrar(130.0, 1500, EvidenciaPeaje("content://f", 5), null, valorizacion, timestampFin = 20)
        assertEquals(EstadoTraslado.FINALIZADO, cerrado.estado)
        assertEquals(30.0, cerrado.distanciaDeclarada()!!, 0.001)
        assertEquals(4750.0, cerrado.costoTotal!!, 0.001)
        assertEquals(1300.0, cerrado.precioLitroAplicado!!, 0.001)
        assertTrue(cerrado.puedeResolverse())

        val decisiones = mapOf(
            DecisionValidacion.VALIDADO to EstadoTraslado.VALIDADO,
            DecisionValidacion.OBSERVADO to EstadoTraslado.OBSERVADO,
            DecisionValidacion.RECHAZADO to EstadoTraslado.RECHAZADO
        )
        decisiones.forEach { (decision, estado) ->
            assertEquals(estado, cerrado.aplicarResolucion(ResolucionJefatura(2, decision, "motivo")).estado)
        }
        assertFalse(cerrado.marcarSincronizado().estaPendienteDeEnvio())
    }

    @Test
    fun usuarioRolYSesion_respetanPermisosYBajaLogica() {
        val rol = Rol(1, CodigoRol.JEFE, "Jefe", setOf(CodigoPermiso.VALIDAR_TRASLADO))
        val u = Usuario(5, "1-9", "Ana", "a@t.cl", rol)
        assertTrue(rol.concede(CodigoPermiso.VALIDAR_TRASLADO))
        assertTrue(u.estaHabilitado())
        assertTrue(u.puede(CodigoPermiso.VALIDAR_TRASLADO))
        assertFalse(u.puede(CodigoPermiso.ADMIN_USUARIOS))

        val inactivo = u.desactivar()
        assertFalse(inactivo.puede(CodigoPermiso.VALIDAR_TRASLADO))
        assertTrue(inactivo.activar().activo)

        val sesion = SesionActiva.desde(u)
        assertEquals(CodigoRol.JEFE, sesion.rol)
        assertEquals("Ana", sesion.nombreUsuario)
        assertTrue(sesion.puede(CodigoPermiso.VALIDAR_TRASLADO))
        assertEquals("Ana", Permiso(codigo = CodigoPermiso.VER_COSTOS, descripcion = "Ana").descripcion)
    }

    @Test
    fun maestros_destinoVehiculoYParametro() {
        val d = Destino(1, "Hospital", "Cliente", TipoCliente.HOSPITAL, "Talca", 30.0, montoPeajeEstandar = 1500)
        assertTrue(d.tienePeaje())
        assertTrue(d.distanciaValida())
        assertEquals("Hospital - Talca", d.etiqueta())
        assertFalse(d.desactivar().activo)
        assertTrue(d.desactivar().activar().activo)
        assertFalse(d.copy(distanciaOficialKm = 0.0, montoPeajeEstandar = 0).let { it.tienePeaje() || it.distanciaValida() })

        val v = Vehiculo("AB12", "Toyota", "Yaris", PropiedadVehiculo.EMPRESA, TipoCombustible.DIESEL, 14.0)
        assertTrue(v.esDeEmpresa())
        assertTrue(v.rendimientoValido())
        assertEquals("AB12 - Toyota Yaris", v.etiqueta())
        assertFalse(v.desactivar().activo)
        assertTrue(v.desactivar().activar().activo)
        assertFalse(v.copy(propiedad = PropiedadVehiculo.PARTICULAR, rendimientoKmL = 0.0).let { it.esDeEmpresa() || it.rendimientoValido() })

        assertTrue(ParametroSistema(tipo = TipoParametro.PRECIO_LITRO_DIESEL, valor = 1100.0).valorValido())
        assertFalse(ParametroSistema(tipo = TipoParametro.PRECIO_LITRO_DIESEL, valor = 0.0).valorValido())
        assertEquals(10.0, TarifasVigentes(1300.0, 0.0).umbralDesviacionPct, 0.001)
    }

    @Test
    fun tipoParametro_eligeElPrecioSegunCombustible() {
        assertEquals(TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE, TipoParametro.precioPara(TipoCombustible.GASOLINA_93))
        assertEquals(TipoParametro.PRECIO_LITRO_GASOLINA_95, TipoParametro.precioPara(TipoCombustible.GASOLINA_95))
        assertEquals(TipoParametro.PRECIO_LITRO_GASOLINA_97, TipoParametro.precioPara("GASOLINA_97"))
        assertEquals(TipoParametro.PRECIO_LITRO_DIESEL, TipoParametro.precioPara("DIESEL"))
        assertEquals(TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE, TipoParametro.precioPara("OTRO"))
        assertEquals(TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE, TipoParametro.precioPara(null as String?))
    }

    @Test
    fun evidenciasUbicacionYResolucion() {
        val ubi = UbicacionPuntual(-36.8, -73.0, 1, MomentoCaptura.INICIO)
        assertTrue(ubi.esValida())
        assertTrue(ubi.resumen().contains("36"))
        assertFalse(UbicacionPuntual(100.0, 0.0, 1, MomentoCaptura.CIERRE).esValida())
        assertFalse(UbicacionPuntual(0.0, 200.0, 1, MomentoCaptura.CIERRE).esValida())

        assertTrue(EvidenciaPeaje("content://x").existe())
        assertFalse(EvidenciaPeaje("").existe())

        assertFalse(ResolucionJefatura(1, DecisionValidacion.VALIDADO).exigeComentario())
        assertTrue(ResolucionJefatura(1, DecisionValidacion.VALIDADO).esValida())
        assertFalse(ResolucionJefatura(1, DecisionValidacion.RECHAZADO).esValida())
        assertTrue(ResolucionJefatura(1, DecisionValidacion.OBSERVADO, "Revisar").esValida())
    }

    @Test
    fun desviacionResumenYValidacion() {
        assertEquals("Dentro de tolerancia", Desviacion(31.0, 30.0).descripcion())
        assertTrue(Desviacion(45.0, 30.0).descripcion().startsWith("Exceso"))
        assertTrue(Desviacion(10.0, 30.0).esPorDefecto)
        assertTrue(Desviacion(10.0, 30.0).descripcion().startsWith("Defecto"))
        assertEquals(0.0, Desviacion(10.0, 0.0).porcentajeConSigno, 0.001)

        val periodo = FiltroPeriodo(10, 20)
        assertTrue(periodo.esValido())
        assertTrue(periodo.contiene(15))
        assertFalse(FiltroPeriodo(30, 20).esValido())
        val vacio = ResumenCosto(periodo, CriterioAgrupacion.POR_CLIENTE)
        assertTrue(vacio.estaVacio())
        assertEquals(0.0, vacio.costoPromedio(), 0.001)
        val resumen = ResumenCosto(periodo, CriterioAgrupacion.POR_TECNICO, listOf(
            ItemResumenCosto("1", "Ana", 2, 60.0, 8000.0), ItemResumenCosto("2", "Luis", 2, 40.0, 4000.0)
        ))
        assertEquals(12000.0, resumen.costoTotalPeriodo, 0.001)
        assertEquals(3000.0, resumen.costoPromedio(), 0.001)

        assertTrue(ValidacionResult.ok().esValido)
        assertEquals("malo", ValidacionResult.error("malo").mensajeError)

        assertEquals(1500, ItemPeaje(monto = "1500", fotoUri = "f").montoNumerico)
        assertTrue(ItemPeaje(monto = "1500", fotoUri = "f").esValido)
        assertEquals(0, ItemPeaje(monto = "abc").montoNumerico)
        assertEquals("Ida al Recinto", SentidoTraslado.IDA.etiqueta)

        assertEquals(3, valorizacion.desglose().size)
        assertEquals(FuenteTarifa.ONLINE, ResultadoTarifa(1300.0, FuenteTarifa.ONLINE).fuente)
    }
}
