package com.example.teqmed.data.remote

import com.example.teqmed.data.remote.dto.DestinoDto
import com.example.teqmed.data.remote.dto.EstadoRequestDto
import com.example.teqmed.data.remote.dto.ParametroDto
import com.example.teqmed.data.remote.dto.ParametroRequestDto
import com.example.teqmed.data.remote.dto.VehiculoDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** Contrato Retrofit para ms-flota-destinos (:8082 - EP07). */
interface MaestrosApiService {
    @GET("api/vehiculos")
    suspend fun listarVehiculos(): List<VehiculoDto>

    @POST("api/vehiculos")
    suspend fun crearVehiculo(@Body vehiculo: VehiculoDto): VehiculoDto

    @PUT("api/vehiculos/{patente}")
    suspend fun editarVehiculo(@Path("patente") patente: String, @Body vehiculo: VehiculoDto): VehiculoDto

    @PATCH("api/vehiculos/{patente}/estado")
    suspend fun cambiarEstadoVehiculo(@Path("patente") patente: String, @Body req: EstadoRequestDto): VehiculoDto

    @DELETE("api/vehiculos/{patente}")
    suspend fun eliminarVehiculo(@Path("patente") patente: String): Response<Unit>

    @GET("api/destinos")
    suspend fun listarDestinos(): List<DestinoDto>

    @POST("api/destinos")
    suspend fun crearDestino(@Body destino: DestinoDto): DestinoDto

    @PUT("api/destinos/{id}")
    suspend fun editarDestino(@Path("id") id: Long, @Body destino: DestinoDto): DestinoDto

    @PATCH("api/destinos/{id}/estado")
    suspend fun cambiarEstadoDestino(@Path("id") id: Long, @Body req: EstadoRequestDto): DestinoDto

    @DELETE("api/destinos/{id}")
    suspend fun eliminarDestino(@Path("id") id: Long): Response<Unit>

    @GET("api/parametros")
    suspend fun listarParametros(): List<ParametroDto>

    @PUT("api/parametros/{tipo}")
    suspend fun actualizarParametro(@Path("tipo") tipo: String, @Body req: ParametroRequestDto): ParametroDto
}
