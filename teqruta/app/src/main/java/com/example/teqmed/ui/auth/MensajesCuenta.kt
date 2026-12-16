package com.example.teqmed.ui.auth

import com.example.teqmed.data.repository.ResultadoCuenta

/** Texto que ve el usuario para cada respuesta de ms-usuarios (registro, recuperacion, perfil). */
fun ResultadoCuenta.mensajeError(): String? = when (this) {
    ResultadoCuenta.OK -> null
    ResultadoCuenta.DUPLICADO -> "El RUT o el correo ya están registrados"
    ResultadoCuenta.DATOS_NO_COINCIDEN -> "El RUT y el correo no coinciden con ninguna cuenta"
    ResultadoCuenta.CLAVE_INCORRECTA -> "La clave actual no es correcta"
    ResultadoCuenta.DATOS_INVALIDOS -> "Revise los datos ingresados"
    ResultadoCuenta.SIN_CONEXION -> "Se necesita conexión con el servidor para esta operación"
}
