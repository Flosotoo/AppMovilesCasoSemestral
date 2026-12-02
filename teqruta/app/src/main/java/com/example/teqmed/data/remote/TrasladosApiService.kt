package com.example.teqmed.data.remote

import com.example.teqmed.data.remote.dto.ResolucionRequestDto
import com.example.teqmed.data.remote.dto.TrasladoRemotoDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** Contrato Retrofit para ms-traslados (:8083 - EP02 a EP06). */
interface TrasladosApiService {
    @GET("api/traslados")
    suspend fun listarTraslados(
        @Query("tecnicoId") tecnicoId: Long? = null,
        @Query("estado") estado: String? = null
    ): List<TrasladoRemotoDto>

    /** Correccion del tecnico sobre un traslado OBSERVADO (vuelve a FINALIZADO). */
    @PUT("api/traslados/{id}/correccion")
    suspend fun corregirTraslado(@Path("id") id: String, @Body traslado: TrasladoRemotoDto): TrasladoRemotoDto

    @GET("api/traslados/{id}")
    suspend fun obtenerTraslado(@Path("id") id: String): TrasladoRemotoDto

    @POST("api/traslados")
    suspend fun guardarTraslado(@Body traslado: TrasladoRemotoDto): TrasladoRemotoDto

    @PUT("api/traslados/{id}")
    suspend fun actualizarTraslado(@Path("id") id: String, @Body traslado: TrasladoRemotoDto): TrasladoRemotoDto

    @PATCH("api/traslados/{id}/resolucion")
    suspend fun resolverTraslado(@Path("id") id: String, @Body req: ResolucionRequestDto): TrasladoRemotoDto
}
