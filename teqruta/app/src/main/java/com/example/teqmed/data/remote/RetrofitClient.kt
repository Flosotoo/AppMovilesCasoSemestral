package com.example.teqmed.data.remote

import com.example.teqmed.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Proveedor centralizado de clientes HTTP Retrofit para:
 * 1. API Externa publica de tipo de cambio (https://open.er-api.com/)
 * 2. Microservicios propios Spring Boot (puertos 8081, 8082, 8083)
 *
 * El host de los microservicios viene de BuildConfig.API_HOST, que se define en build.gradle.kts.
 * Por defecto es 10.0.2.2 (emulador). Para un telefono fisico se compila con
 * -Pteqruta.apiHost=<IP del PC>, sin tocar el codigo.
 */
object RetrofitClient {

    const val BASE_URL_TIPO_CAMBIO = "https://open.er-api.com/"
    val BASE_URL_USUARIOS = "http://${BuildConfig.API_HOST}:8081/"
    val BASE_URL_MAESTROS = "http://${BuildConfig.API_HOST}:8082/"
    val BASE_URL_TRASLADOS = "http://${BuildConfig.API_HOST}:8083/"

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    fun <T> crearServicio(baseUrl: String, clazz: Class<T>): T {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(clazz)
    }

    val tipoCambioService: TipoCambioRetrofitService by lazy {
        crearServicio(BASE_URL_TIPO_CAMBIO, TipoCambioRetrofitService::class.java)
    }

    val usuariosApi: UsuariosApiService by lazy {
        crearServicio(BASE_URL_USUARIOS, UsuariosApiService::class.java)
    }

    val maestrosApi: MaestrosApiService by lazy {
        crearServicio(BASE_URL_MAESTROS, MaestrosApiService::class.java)
    }

    val trasladosApi: TrasladosApiService by lazy {
        crearServicio(BASE_URL_TRASLADOS, TrasladosApiService::class.java)
    }
}
