package com.example.teqmed.data.remote

import com.example.teqmed.data.remote.dto.EstadoRequestDto
import com.example.teqmed.data.remote.dto.LoginRequestDto
import com.example.teqmed.data.remote.dto.LoginResponseDto
import com.example.teqmed.data.remote.dto.PerfilRequestDto
import com.example.teqmed.data.remote.dto.RecuperarClaveRequestDto
import com.example.teqmed.data.remote.dto.RegistroRequestDto
import com.example.teqmed.data.remote.dto.UsuarioDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** Contrato Retrofit para ms-usuarios (:8081 - EP01). */
interface UsuariosApiService {
    @POST("api/auth/login")
    suspend fun login(@Body req: LoginRequestDto): Response<LoginResponseDto>

    @POST("api/auth/registro")
    suspend fun registrar(@Body req: RegistroRequestDto): Response<UsuarioDto>

    @POST("api/auth/recuperar")
    suspend fun recuperarClave(@Body req: RecuperarClaveRequestDto): Response<UsuarioDto>

    @PUT("api/usuarios/{id}/perfil")
    suspend fun actualizarPerfil(@Path("id") id: Long, @Body req: PerfilRequestDto): Response<UsuarioDto>

    @GET("api/usuarios")
    suspend fun listarUsuarios(): List<UsuarioDto>

    @POST("api/usuarios")
    suspend fun crearUsuario(@Body usuario: UsuarioDto): UsuarioDto

    @PUT("api/usuarios/{id}")
    suspend fun editarUsuario(@Path("id") id: Long, @Body usuario: UsuarioDto): UsuarioDto

    @PATCH("api/usuarios/{id}/estado")
    suspend fun cambiarEstado(@Path("id") id: Long, @Body req: EstadoRequestDto): UsuarioDto
}
