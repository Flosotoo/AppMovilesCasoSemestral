package com.example.teqmed.data.remote

import com.example.teqmed.data.remote.dto.ResolucionRequestDto
import com.example.teqmed.data.remote.dto.TrasladoRemotoDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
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

    @POST("api/traslados")
    suspend fun guardarTraslado(@Body traslado: TrasladoRemotoDto): TrasladoRemotoDto

    @PUT("api/traslados/{id}")
    suspend fun actualizarTraslado(@Path("id") id: String, @Body traslado: TrasladoRemotoDto): TrasladoRemotoDto

    @PATCH("api/traslados/{id}/resolucion")
    suspend fun resolverTraslado(@Path("id") id: String, @Body req: ResolucionRequestDto): TrasladoRemotoDto

    @DELETE("api/traslados/{id}")
    suspend fun eliminarTraslado(@Path("id") id: String): Response<Unit>
}
