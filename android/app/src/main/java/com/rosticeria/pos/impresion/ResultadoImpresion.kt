package com.rosticeria.pos.impresion

/**
 * ResultadoImpresion: Encapsula el resultado de un intento de impresión ESC/POS,
 * incluyendo el diagnóstico específico de falta de papel (sinPapel).
 */
data class ResultadoImpresion(
    val exito: Boolean,
    val mensaje: String,
    val sinPapel: Boolean = false
)
