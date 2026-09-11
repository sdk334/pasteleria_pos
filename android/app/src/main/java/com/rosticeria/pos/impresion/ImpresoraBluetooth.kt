package com.rosticeria.pos.impresion

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import java.io.IOException
import java.io.OutputStream
import java.util.Timer
import java.util.TimerTask
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

object ImpresoraBluetooth {

    private const val TAG = "ImpresoraBluetooth"

    // UUID estándar para perfil de puerto serie Bluetooth (SPP / Serial Port Profile)
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @SuppressLint("MissingPermission")
    fun imprimir(direccionMac: String, datos: ByteArray): Boolean {
        return imprimirConResultado(direccionMac, datos).exito
    }

    @SuppressLint("MissingPermission")
    fun imprimirConDetalle(direccionMac: String, datos: ByteArray): Pair<Boolean, String> {
        val res = imprimirConResultado(direccionMac, datos)
        return Pair(res.exito, res.mensaje)
    }

    private fun conectarSocketConTimeout(socket: BluetoothSocket, timeoutMs: Long = 2500L) {
        val timer = Timer()
        val canceladoPorTimeout = AtomicBoolean(false)

        timer.schedule(object : TimerTask() {
            override fun run() {
                canceladoPorTimeout.set(true)
                try {
                    socket.close()
                } catch (_: Exception) {}
            }
        }, timeoutMs)

        try {
            socket.connect()
        } catch (e: Exception) {
            if (canceladoPorTimeout.get()) {
                throw IOException("Tiempo de espera agotado (${timeoutMs / 1000.0}s). La impresora no responde o está apagada.")
            } else {
                throw e
            }
        } finally {
            timer.cancel()
        }
    }

    @SuppressLint("MissingPermission")
    fun imprimirConResultado(direccionMac: String, datos: ByteArray): ResultadoImpresion {
        val macLimpia = direccionMac.trim().uppercase()
        if (macLimpia.isBlank()) {
            return ResultadoImpresion(false, "Dirección MAC no especificada. Selecciona una impresora en la lista.")
        }

        val adapter = BluetoothAdapter.getDefaultAdapter()
            ?: return ResultadoImpresion(false, "Esta tablet no cuenta con adaptador Bluetooth.")

        if (!adapter.isEnabled) {
            return ResultadoImpresion(false, "El Bluetooth está desactivado. Actívalo en los Ajustes de la tablet.")
        }

        // Cancelar búsqueda activa de inmediato para no saturar la radiofrecuencia Bluetooth
        try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
        } catch (_: Exception) {}

        val dispositivo: BluetoothDevice = try {
            adapter.getRemoteDevice(macLimpia)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener dispositivo con MAC $macLimpia", e)
            return ResultadoImpresion(false, "Dirección MAC inválida ($macLimpia)")
        }

        val nombreDispositivo = try { dispositivo.name ?: "Impresora Bluetooth" } catch (_: Exception) { "Impresora Bluetooth" }

        var socket: BluetoothSocket? = null
        var stream: OutputStream? = null
        var conectado = false
        var ultimoError: Exception? = null

        // 1. Intento principal: Insecure SPP (estándar rápido de impresoras térmicas POS) con timeout de 2.5s
        try {
            Log.d(TAG, "Conectando Insecure SPP ($SPP_UUID) hacia $macLimpia (timeout 2500ms)")
            socket = dispositivo.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            conectarSocketConTimeout(socket, 2500L)
            conectado = true
            Log.d(TAG, "¡Conectado exitosamente via Insecure SPP!")
        } catch (e1: Exception) {
            ultimoError = e1
            Log.w(TAG, "Intento Insecure SPP falló: ${e1.message}")
            try { socket?.close() } catch (_: Exception) {}
            socket = null

            val msg = e1.message?.lowercase() ?: ""
            val esHostInalcanzable = msg.contains("tiempo de espera") ||
                    msg.contains("timeout") ||
                    msg.contains("host is down") ||
                    msg.contains("closed") ||
                    msg.contains("refused") ||
                    msg.contains("broken pipe")

            // Si el dispositivo está apagado o fuera de alcance, no intentar fallbacks para no demorar
            if (!esHostInalcanzable) {
                try {
                    Log.d(TAG, "Fallback: Conectando vía reflexión createRfcommSocket(1) hacia $macLimpia (timeout 1500ms)")
                    val metodo = dispositivo.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    socket = metodo.invoke(dispositivo, 1) as BluetoothSocket
                    conectarSocketConTimeout(socket, 1500L)
                    conectado = true
                    Log.d(TAG, "¡Conectado exitosamente via puerto 1!")
                } catch (e2: Exception) {
                    ultimoError = e2
                    Log.w(TAG, "Fallback puerto 1 falló: ${e2.message}")
                    try { socket?.close() } catch (_: Exception) {}
                    socket = null
                }
            }
        }

        if (!conectado || socket == null) {
            val detalle = ultimoError?.message ?: "Tiempo de espera agotado"
            val esErrorPapel = detalle.contains("paper", true) || detalle.contains("papel", true)
            if (esErrorPapel) {
                return ResultadoImpresion(false, "⚠️ ¡La impresora se quedó sin papel! Coloque un nuevo rollo térmico.", sinPapel = true)
            }
            return ResultadoImpresion(false, "No se encontró la impresora $nombreDispositivo (verifique que esté encendida y cercana).")
        }

        // Consulta en tiempo real del sensor de papel antes de enviar el ticket
        if (detectarSinPapel(socket)) {
            Log.w(TAG, "Sensor ESC/POS reporta falta de papel en $nombreDispositivo antes de imprimir")
            try { socket.close() } catch (_: Exception) {}
            return ResultadoImpresion(false, "⚠️ ¡La impresora no tiene papel! Coloque un rollo de papel térmico.", sinPapel = true)
        }

        return try {
            stream = socket.outputStream
            stream.write(datos)
            stream.flush()
            Thread.sleep(150) // Pausa de drenaje hacia cabezal

            // Segunda verificación: ¿se acabó el papel durante el avance de línea?
            if (detectarSinPapel(socket)) {
                Log.w(TAG, "Sensor ESC/POS reporta fin de papel durante la impresión en $nombreDispositivo")
                ResultadoImpresion(false, "⚠️ ¡La impresora se quedó sin papel al terminar el ticket!", sinPapel = true)
            } else {
                Log.i(TAG, "Ticket impreso correctamente en $nombreDispositivo (${datos.size} bytes)")
                ResultadoImpresion(true, "¡Ticket impreso correctamente en $nombreDispositivo!")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error escribiendo al cabezal térmico", e)
            val msg = e.message ?: ""
            val esSinPapel = msg.contains("paper", true) || msg.contains("papel", true)
            if (esSinPapel) {
                ResultadoImpresion(false, "⚠️ ¡La impresora se quedó sin papel! Coloque un nuevo rollo.", sinPapel = true)
            } else {
                ResultadoImpresion(false, "Error al transferir datos a $nombreDispositivo: $msg")
            }
        } finally {
            try { stream?.close() } catch (_: Exception) {}
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    /**
     * Consulta el estado del sensor de papel y tapa usando comandos estándar ESC/POS:
     * DLE EOT 4 (0x10, 0x04, 0x04) -> Paper roll sensor status
     * DLE EOT 2 (0x10, 0x04, 0x02) -> Offline cause status
     */
    private fun detectarSinPapel(socket: BluetoothSocket): Boolean {
        return try {
            val out = socket.outputStream
            val input = socket.inputStream

            // Limpiar cualquier byte residual en el canal de entrada
            while (input.available() > 0) {
                input.read()
            }

            // DLE EOT 4: Estado del sensor del rollo de papel
            out.write(byteArrayOf(0x10, 0x04, 0x04))
            out.flush()

            val limite = System.currentTimeMillis() + 150
            while (input.available() == 0 && System.currentTimeMillis() < limite) {
                Thread.sleep(10)
            }

            if (input.available() > 0) {
                val status = input.read()
                Log.d(TAG, "Respuesta sensor papel DLE EOT 4: 0x${Integer.toHexString(status)}")
                // Bit 5 y 6 (0x60): 1 = Paper roll end (sin papel)
                if ((status and 0x60) != 0) {
                    return true
                }
            }

            // DLE EOT 2: Causa de fuera de línea
            out.write(byteArrayOf(0x10, 0x04, 0x02))
            out.flush()

            val limite2 = System.currentTimeMillis() + 150
            while (input.available() == 0 && System.currentTimeMillis() < limite2) {
                Thread.sleep(10)
            }

            if (input.available() > 0) {
                val status2 = input.read()
                Log.d(TAG, "Respuesta offline DLE EOT 2: 0x${Integer.toHexString(status2)}")
                // Bit 5 (0x20): Fin de papel
                // Bit 2 (0x04): Tapa abierta
                if ((status2 and 0x20) != 0 || (status2 and 0x04) != 0) {
                    return true
                }
            }

            false
        } catch (e: Exception) {
            Log.d(TAG, "Verificación DLE EOT no soportada por este firmware: ${e.message}")
            false
        }
    }
}
