package com.rosticeria.pos.seguridad

import java.security.MessageDigest

/**
 * Gestor de seguridad para autenticación de usuarios por PIN ciego (RF-34, RF-39, RNF-16, RNF-17).
 * Cifra con SHA-256 + Salt y gestiona bloqueo tras 5 intentos fallidos consecutivos.
 */
object GestorSeguridad {
    private const val SAL_SISTEMA = "ROSTICERIA_POS_SALT_V1_2026"
    private var intentosFallidos = 0
    private var tiempoBloqueoHasta = 0L
    private const val MAX_INTENTOS = 5
    private const val SEGUNDOS_BLOQUEO = 30L

    fun generarHashPin(pin: String): String {
        val entrada = "$SAL_SISTEMA:$pin"
        val bytes = MessageDigest.getInstance("SHA-256").digest(entrada.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun verificarBloqueo(): Long {
        val ahora = System.currentTimeMillis()
        if (ahora < tiempoBloqueoHasta) {
            return (tiempoBloqueoHasta - ahora) / 1000
        }
        return 0L
    }

    @Synchronized
    fun registrarFallo(): Long {
        intentosFallidos++
        if (intentosFallidos >= MAX_INTENTOS) {
            tiempoBloqueoHasta = System.currentTimeMillis() + (SEGUNDOS_BLOQUEO * 1000)
            intentosFallidos = 0
            return SEGUNDOS_BLOQUEO
        }
        return 0L
    }

    @Synchronized
    fun resetearFallos() {
        intentosFallidos = 0
        tiempoBloqueoHasta = 0L
    }
}
