package com.rosticeria.pos.impresion

import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

object ImpresoraRed {

    fun imprimir(ip: String, puerto: Int, datos: ByteArray): Boolean {
        return imprimirConResultado(ip, puerto, datos).exito
    }

    fun imprimirConResultado(ip: String, puerto: Int, datos: ByteArray): ResultadoImpresion {
        if (ip.isBlank() || puerto <= 0) {
            return ResultadoImpresion(false, "Dirección IP o puerto no válidos.")
        }

        var socket: Socket? = null
        var stream: OutputStream? = null

        return try {
            socket = Socket()
            socket.connect(InetSocketAddress(ip, puerto), 3000) // 3 segundos timeout
            stream = socket.getOutputStream()
            stream.write(datos)
            stream.flush()
            Thread.sleep(100)
            ResultadoImpresion(true, "Ticket enviado correctamente a $ip:$puerto")
        } catch (e: Exception) {
            val msg = e.message ?: ""
            val esSinPapel = msg.contains("paper", true) || msg.contains("papel", true)
            if (esSinPapel) {
                ResultadoImpresion(false, "⚠️ ¡La impresora de red se quedó sin papel! Coloque un nuevo rollo.", sinPapel = true)
            } else {
                ResultadoImpresion(false, "No se pudo comunicar con la impresora de red ($ip:$puerto): $msg")
            }
        } finally {
            try { stream?.close() } catch (_: Exception) {}
            try { socket?.close() } catch (_: Exception) {}
        }
    }
}
