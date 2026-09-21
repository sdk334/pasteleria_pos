package com.rosticeria.pos.impresion

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Generador de secuencias ESC/POS para tickets de venta y cortes de caja (RF-46, RNF-21).
 * Soporta papel de 58 mm (32 columnas) y 80 mm (48 columnas).
 */
object ImpresoraEscPos {

    private val CHARSET = Charset.forName("CP437")

    // Comandos ESC/POS estándar
    private val ESC_INICIAR = byteArrayOf(0x1B, 0x40)
    private val ESC_CENTRO = byteArrayOf(0x1B, 0x61, 0x01)
    private val ESC_IZQ = byteArrayOf(0x1B, 0x61, 0x00)
    private val ESC_DER = byteArrayOf(0x1B, 0x61, 0x02)
    private val ESC_NEGRITA_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val ESC_NEGRITA_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val ESC_DOBLE_ALTO_ON = byteArrayOf(0x1B, 0x21, 0x10)
    private val ESC_DOBLE_OFF = byteArrayOf(0x1B, 0x21, 0x00)
    private val GS_CORTE = byteArrayOf(0x1D, 0x56, 0x41, 0x10) // Corte completo
    private val ESC_CAJON = byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()) // Pulso RJ11

    /**
     * Resuelve el número de columnas efectivas.
     * Si recibe 58 (mm) o <= 32 -> 32 columnas.
     * Si recibe 80 (mm) o >= 48 -> 48 columnas.
     */
    fun resolverColumnas(anchoOColumnas: Int): Int {
        return if (anchoOColumnas >= 75 || anchoOColumnas == 48) 48 else 32
    }

    fun normalizarTexto(texto: String): String {
        if (texto.isEmpty()) return ""
        val limpio = texto
            .replace("¡", "")
            .replace("¿", "")
            .replace('ñ', 'n')
            .replace('Ñ', 'N')
            .replace('°', ' ')
            .replace('º', ' ')
            .replace('ª', ' ')
        return java.text.Normalizer.normalize(limpio, java.text.Normalizer.Form.NFD)
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
    }

    private fun escribir(out: ByteArrayOutputStream, texto: String) {
        out.write(normalizarTexto(texto).toByteArray(CHARSET))
    }

    private fun separador(char: Char, len: Int): String {
        return char.toString().repeat(len) + "\n"
    }

    private fun dividirTexto(texto: String, maxLongitud: Int): List<String> {
        val limpio = texto.trim()
        if (limpio.isEmpty()) return emptyList()
        if (limpio.length <= maxLongitud) return listOf(limpio)

        val palabras = limpio.split("\\s+".toRegex()).filter { it.isNotBlank() }
        val lineas = mutableListOf<String>()
        var lineaActual = StringBuilder()

        for (palabra in palabras) {
            if (lineaActual.isEmpty()) {
                if (palabra.length <= maxLongitud) {
                    lineaActual.append(palabra)
                } else {
                    var resto = palabra
                    while (resto.length > maxLongitud) {
                        lineas.add(resto.substring(0, maxLongitud))
                        resto = resto.substring(maxLongitud)
                    }
                    if (resto.isNotEmpty()) lineaActual.append(resto)
                }
            } else if (lineaActual.length + 1 + palabra.length <= maxLongitud) {
                lineaActual.append(" ").append(palabra)
            } else {
                lineas.add(lineaActual.toString())
                lineaActual = StringBuilder()
                if (palabra.length <= maxLongitud) {
                    lineaActual.append(palabra)
                } else {
                    var resto = palabra
                    while (resto.length > maxLongitud) {
                        lineas.add(resto.substring(0, maxLongitud))
                        resto = resto.substring(maxLongitud)
                    }
                    if (resto.isNotEmpty()) lineaActual.append(resto)
                }
            }
        }
        if (lineaActual.isNotEmpty()) {
            lineas.add(lineaActual.toString())
        }
        return lineas
    }

    /**
     * Divide el nombre del producto en líneas:
     * - La primera línea tiene hasta maxLinea1 caracteres (para dejar espacio al total/subtotal).
     * - Las siguientes líneas (sangradas bajo la descripción) tienen hasta maxLineasResto caracteres.
     */
    private fun dividirNombreProducto(nombre: String, maxLinea1: Int, maxLineasResto: Int): List<String> {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return listOf("")
        val palabras = limpio.split("\\s+".toRegex()).filter { it.isNotBlank() }.toMutableList()
        if (palabras.isEmpty()) return listOf("")

        var idx = 0
        var linea1 = StringBuilder()

        while (idx < palabras.size) {
            val p = palabras[idx]
            if (linea1.isEmpty()) {
                if (p.length <= maxLinea1) {
                    linea1.append(p)
                    idx++
                } else {
                    linea1.append(p.substring(0, maxLinea1))
                    palabras[idx] = p.substring(maxLinea1)
                    break
                }
            } else if (linea1.length + 1 + p.length <= maxLinea1) {
                linea1.append(" ").append(p)
                idx++
            } else {
                break
            }
        }

        val lineas = mutableListOf(linea1.toString())
        var lineaActual = StringBuilder()

        while (idx < palabras.size) {
            val p = palabras[idx]
            if (lineaActual.isEmpty()) {
                if (p.length <= maxLineasResto) {
                    lineaActual.append(p)
                    idx++
                } else {
                    lineas.add(p.substring(0, maxLineasResto))
                    palabras[idx] = p.substring(maxLineasResto)
                }
            } else if (lineaActual.length + 1 + p.length <= maxLineasResto) {
                lineaActual.append(" ").append(p)
                idx++
            } else {
                lineas.add(lineaActual.toString())
                lineaActual = StringBuilder()
            }
        }

        if (lineaActual.isNotEmpty()) {
            lineas.add(lineaActual.toString())
        }

        return lineas
    }

    private fun filaClaveValor(etiqueta: String, valor: String, cols: Int): String {
        val esp = cols - etiqueta.length
        return if (esp >= valor.length + 1) {
            etiqueta + valor.padStart(esp) + "\n"
        } else {
            etiqueta + "\n" + valor.padStart(cols) + "\n"
        }
    }

    fun generarTicketVenta(
        nombreNegocio: String,
        direccion: String,
        telefono: String,
        mensajePie: String,
        mensajeAdicional: String = "",
        folio: Long,
        fecha: String,
        cajero: String,
        items: List<FilaItem>,
        total: Double,
        metodoPago: String,
        recibido: Double,
        cambio: Double,
        anchoColumnas: Int = 32
    ): ByteArray {
        val cols = resolverColumnas(anchoColumnas)
        val out = ByteArrayOutputStream()

        out.write(ESC_INICIAR)
        out.write(ESC_CAJON) // Abrir cajón si está conectado

        // Encabezado
        out.write(ESC_CENTRO)
        out.write(ESC_DOBLE_ALTO_ON)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "$nombreNegocio\n")
        out.write(ESC_DOBLE_OFF)
        out.write(ESC_NEGRITA_OFF)

        if (direccion.isNotBlank()) {
            for (linea in dividirTexto(direccion, cols)) {
                escribir(out, "$linea\n")
            }
        }
        if (telefono.isNotBlank()) {
            escribir(out, "TEL: $telefono\n")
        }

        escribir(out, separador('=', cols))

        // Info Venta
        out.write(ESC_IZQ)
        escribir(out, "FOLIO: #$folio\n")
        escribir(out, "FECHA: $fecha\n")
        if (cajero.isNotBlank()) {
            val etiqueta = "LE ATENDIO: "
            val cajeroTrim = if (cajero.length > (cols - etiqueta.length)) {
                cajero.substring(0, cols - etiqueta.length)
            } else {
                cajero
            }
            escribir(out, "$etiqueta$cajeroTrim\n")
        }
        escribir(out, separador('-', cols))

        // Cabecera artículos
        out.write(ESC_NEGRITA_ON)
        if (cols == 32) {
            // CANT (5) + DESCRIPCION (18) + TOTAL (9) = 32
            escribir(out, "CANT DESCRIPCION           TOTAL\n")
        } else {
            // CANT (5) + DESCRIPCION (23) + PRECIO (10) + TOTAL (10) = 48
            escribir(out, "CANT DESCRIPCION                PRECIO     TOTAL\n")
        }
        out.write(ESC_NEGRITA_OFF)

        // Detalle artículos
        for (item in items) {
            val cantStr = item.cantidad.toString().padEnd(5)
            val subtotalStr = "$%.2f".format(item.subtotal)

            if (cols == 32) {
                // 58mm: 5 cant + 18 desc + 9 total = 32
                val totalStr = subtotalStr.padStart(9)
                val lineasDesc = dividirNombreProducto(item.nombre, maxLinea1 = 18, maxLineasResto = 26)
                val primerDesc = (lineasDesc.getOrNull(0) ?: item.nombre.take(18)).padEnd(18)
                escribir(out, "$cantStr$primerDesc$totalStr\n")

                // Líneas extra de descripción sangradas
                for (i in 1 until lineasDesc.size) {
                    escribir(out, "     ${lineasDesc[i]}\n")
                }

                // Si compró más de 1 unidad, mostrar precio unitario abajo
                if (item.cantidad > 1) {
                    escribir(out, "     (${item.cantidad} x $%.2f)\n".format(item.precioUnitario))
                }
            } else {
                // 80mm: 5 cant + 23 desc + 10 precio + 10 total = 48
                val precioStr = "$%.2f".format(item.precioUnitario).padStart(10)
                val totalStr = subtotalStr.padStart(10)
                val lineasDesc = dividirNombreProducto(item.nombre, maxLinea1 = 23, maxLineasResto = 43)
                val primerDesc = (lineasDesc.getOrNull(0) ?: item.nombre.take(23)).padEnd(23)
                escribir(out, "$cantStr$primerDesc$precioStr$totalStr\n")

                for (i in 1 until lineasDesc.size) {
                    escribir(out, "     ${lineasDesc[i]}\n")
                }
            }

            // Notas del producto si las hay
            if (!item.notas.isNullOrBlank()) {
                val maxNota = if (cols == 32) 24 else 40
                for (lineaNota in dividirTexto(item.notas, maxNota)) {
                    escribir(out, "     * $lineaNota\n")
                }
            }
        }

        escribir(out, separador('=', cols))

        // Totales
        out.write(ESC_DER)
        out.write(ESC_DOBLE_ALTO_ON)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "TOTAL: $%.2f\n".format(total))
        out.write(ESC_DOBLE_OFF)
        out.write(ESC_NEGRITA_OFF)

        out.write(ESC_IZQ)
        escribir(out, filaClaveValor("METODO DE PAGO:", metodoPago, cols))
        if (metodoPago.equals("EFECTIVO", ignoreCase = true)) {
            escribir(out, filaClaveValor("RECIBIDO:", "$%.2f".format(recibido), cols))
            escribir(out, filaClaveValor("CAMBIO:", "$%.2f".format(cambio), cols))
        }

        escribir(out, separador('-', cols))

        // Mensaje de pie
        out.write(ESC_CENTRO)
        if (mensajeAdicional.isNotBlank()) {
            for (linea in dividirTexto(mensajeAdicional, cols)) {
                escribir(out, "$linea\n")
            }
        }
        if (mensajePie.isNotBlank()) {
            for (linea in dividirTexto(mensajePie, cols)) {
                escribir(out, "$linea\n")
            }
            escribir(out, "\n\n\n\n")
        } else {
            escribir(out, "\n\n\n")
        }
        out.write(GS_CORTE)

        return out.toByteArray()
    }

    fun generarTicketCorte(
        nombreNegocio: String,
        turnoId: Long,
        cajero: String,
        apertura: String,
        cierre: String,
        montoInicial: Double,
        ventasEfectivo: Double,
        ventasTarjeta: Double,
        ventasTransf: Double,
        gastos: Double,
        esperado: Double,
        contado: Double,
        diferencia: Double,
        adminGenerador: String,
        anchoColumnas: Int = 32
    ): ByteArray {
        val cols = resolverColumnas(anchoColumnas)
        val out = ByteArrayOutputStream()

        out.write(ESC_INICIAR)
        out.write(ESC_CENTRO)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "$nombreNegocio\n")
        out.write(ESC_DOBLE_ALTO_ON)
        escribir(out, "CORTE DE CAJA\n")
        out.write(ESC_DOBLE_OFF)
        out.write(ESC_NEGRITA_OFF)

        escribir(out, separador('=', cols))
        out.write(ESC_IZQ)
        escribir(out, "CAJERO: $cajero\n")
        escribir(out, "APERTURA: $apertura\n")
        escribir(out, "CIERRE: $cierre\n")
        escribir(out, separador('-', cols))

        escribir(out, filaClaveValor("FONDO APERTURA:", "$%.2f".format(montoInicial), cols))
        escribir(out, filaClaveValor("VENTAS EFECTIVO:", "$%.2f".format(ventasEfectivo), cols))
        escribir(out, filaClaveValor("VENTAS TARJETA:", "$%.2f".format(ventasTarjeta), cols))
        escribir(out, filaClaveValor("VENTAS TRANSF:", "$%.2f".format(ventasTransf), cols))
        escribir(out, filaClaveValor("TOTAL GASTOS:", "$%.2f".format(gastos), cols))
        escribir(out, separador('-', cols))

        out.write(ESC_NEGRITA_ON)
        escribir(out, filaClaveValor("EFECTIVO ESPERADO:", "$%.2f".format(esperado), cols))
        escribir(out, filaClaveValor("EFECTIVO CONTADO:", "$%.2f".format(contado), cols))
        val difStr = when {
            diferencia > 0.005 -> "+$%.2f (SOBRANTE)".format(diferencia)
            diferencia < -0.005 -> "$%.2f (FALTANTE)".format(diferencia)
            else -> "$0.00 (EXACTO)"
        }
        escribir(out, filaClaveValor("DIFERENCIA:", difStr, cols))
        out.write(ESC_NEGRITA_OFF)

        escribir(out, separador('=', cols))
        out.write(ESC_CENTRO)
        escribir(out, "AUDITADO POR: $adminGenerador\n")
        escribir(out, "DOCUMENTO DE CONTROL INTERNO\n\n\n\n")
        out.write(GS_CORTE)

        return out.toByteArray()
    }

    fun generarTicketPedido(
        nombreNegocio: String,
        direccion: String,
        telefono: String,
        mensajePie: String,
        mensajeAdicional: String = "",
        folio: Long,
        fechaCreacion: String,
        fechaEntrega: String,
        clienteNombre: String,
        clienteTelefono: String,
        cajero: String,
        items: List<FilaItem>,
        total: Double,
        anticipo: Double,
        saldoPendiente: Double,
        metodoPagoAnticipo: String,
        notasPedido: String = "",
        anchoColumnas: Int = 32
    ): ByteArray {
        val cols = resolverColumnas(anchoColumnas)
        val out = ByteArrayOutputStream()

        out.write(ESC_INICIAR)
        out.write(ESC_CAJON)

        // Encabezado
        out.write(ESC_CENTRO)
        out.write(ESC_DOBLE_ALTO_ON)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "$nombreNegocio\n")
        out.write(ESC_DOBLE_OFF)
        escribir(out, "*** COMPROBANTE DE APARTADO ***\n")
        out.write(ESC_NEGRITA_OFF)

        if (direccion.isNotBlank()) {
            for (linea in dividirTexto(direccion, cols)) {
                escribir(out, "$linea\n")
            }
        }
        if (telefono.isNotBlank()) {
            escribir(out, "TEL: $telefono\n")
        }

        escribir(out, separador('=', cols))

        // Info Pedido
        out.write(ESC_IZQ)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "FOLIO PEDIDO: #PED-$folio\n")
        out.write(ESC_NEGRITA_OFF)
        escribir(out, "FECHA PEDIDO: $fechaCreacion\n")
        if (cajero.isNotBlank()) {
            escribir(out, "LE ATENDIO: $cajero\n")
        }

        escribir(out, separador('-', cols))
        out.write(ESC_NEGRITA_ON)
        escribir(out, "DATOS DE ENTREGA:\n")
        out.write(ESC_NEGRITA_OFF)
        escribir(out, "CLIENTE: $clienteNombre\n")
        if (clienteTelefono.isNotBlank()) {
            escribir(out, "TELEFONO: $clienteTelefono\n")
        }

        out.write(ESC_DOBLE_ALTO_ON)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "ENTREGA: $fechaEntrega\n")
        out.write(ESC_DOBLE_OFF)
        out.write(ESC_NEGRITA_OFF)

        if (notasPedido.isNotBlank()) {
            escribir(out, separador('-', cols))
            out.write(ESC_NEGRITA_ON)
            escribir(out, "DEDICATORIA / NOTAS:\n")
            out.write(ESC_NEGRITA_OFF)
            for (linea in dividirTexto(notasPedido, cols)) {
                escribir(out, "  $linea\n")
            }
        }

        escribir(out, separador('-', cols))

        // Artículos
        out.write(ESC_NEGRITA_ON)
        if (cols == 32) {
            escribir(out, "CANT DESCRIPCION           TOTAL\n")
        } else {
            escribir(out, "CANT DESCRIPCION                PRECIO     TOTAL\n")
        }
        out.write(ESC_NEGRITA_OFF)

        for (item in items) {
            val cantStr = item.cantidad.toString().padEnd(5)
            val subtotalStr = "$%.2f".format(item.subtotal)

            if (cols == 32) {
                val totalStr = subtotalStr.padStart(9)
                val lineasDesc = dividirNombreProducto(item.nombre, maxLinea1 = 18, maxLineasResto = 26)
                val primerDesc = (lineasDesc.getOrNull(0) ?: item.nombre.take(18)).padEnd(18)
                escribir(out, "$cantStr$primerDesc$totalStr\n")
                for (i in 1 until lineasDesc.size) {
                    escribir(out, "     ${lineasDesc[i]}\n")
                }
                if (item.cantidad > 1) {
                    escribir(out, "     (${item.cantidad} x $%.2f)\n".format(item.precioUnitario))
                }
            } else {
                val precioStr = "$%.2f".format(item.precioUnitario).padStart(10)
                val totalStr = subtotalStr.padStart(10)
                val lineasDesc = dividirNombreProducto(item.nombre, maxLinea1 = 23, maxLineasResto = 43)
                val primerDesc = (lineasDesc.getOrNull(0) ?: item.nombre.take(23)).padEnd(23)
                escribir(out, "$cantStr$primerDesc$precioStr$totalStr\n")
                for (i in 1 until lineasDesc.size) {
                    escribir(out, "     ${lineasDesc[i]}\n")
                }
            }

            if (!item.notas.isNullOrBlank()) {
                val maxNota = if (cols == 32) 24 else 40
                for (lineaNota in dividirTexto(item.notas, maxNota)) {
                    escribir(out, "     * $lineaNota\n")
                }
            }
        }

        escribir(out, separador('=', cols))

        // Totales y Saldo
        escribir(out, filaClaveValor("TOTAL ORDEN:", "$%.2f".format(total), cols))
        escribir(out, filaClaveValor("ANTICIPO ($metodoPagoAnticipo):", "$%.2f".format(anticipo), cols))

        escribir(out, separador('-', cols))
        out.write(ESC_DOBLE_ALTO_ON)
        out.write(ESC_NEGRITA_ON)
        escribir(out, filaClaveValor("SALDO PENDIENTE:", "$%.2f".format(saldoPendiente), cols))
        out.write(ESC_DOBLE_OFF)
        out.write(ESC_NEGRITA_OFF)

        escribir(out, separador('=', cols))
        out.write(ESC_CENTRO)
        escribir(out, "Presente este comprobante al recoger su pedido.\n")
        if (mensajePie.isNotBlank()) {
            escribir(out, "$mensajePie\n")
        }
        if (mensajeAdicional.isNotBlank()) {
            escribir(out, "$mensajeAdicional\n")
        }
        escribir(out, "\n\n\n\n")
        out.write(GS_CORTE)

        return out.toByteArray()
    }

    fun generarTicketLiquidacionPedido(
        nombreNegocio: String,
        direccion: String,
        telefono: String,
        folio: Long,
        fecha: String,
        clienteNombre: String,
        cajero: String,
        montoLiquidado: Double,
        metodoPago: String,
        saldoRestante: Double,
        anchoColumnas: Int = 32
    ): ByteArray {
        val cols = resolverColumnas(anchoColumnas)
        val out = ByteArrayOutputStream()

        out.write(ESC_INICIAR)
        out.write(ESC_CAJON)

        out.write(ESC_CENTRO)
        out.write(ESC_DOBLE_ALTO_ON)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "$nombreNegocio\n")
        out.write(ESC_DOBLE_OFF)
        escribir(out, "*** LIQUIDACION DE PEDIDO ***\n")
        out.write(ESC_NEGRITA_OFF)

        if (direccion.isNotBlank()) escribir(out, "$direccion\n")
        if (telefono.isNotBlank()) escribir(out, "TEL: $telefono\n")

        escribir(out, separador('=', cols))
        out.write(ESC_IZQ)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "FOLIO PEDIDO: #PED-$folio\n")
        out.write(ESC_NEGRITA_OFF)
        escribir(out, "FECHA COBRO: $fecha\n")
        escribir(out, "CLIENTE: $clienteNombre\n")
        if (cajero.isNotBlank()) escribir(out, "LE ATENDIO: $cajero\n")

        escribir(out, separador('-', cols))
        out.write(ESC_NEGRITA_ON)
        escribir(out, filaClaveValor("PAGO / LIQUIDACION:", "$%.2f".format(montoLiquidado), cols))
        escribir(out, filaClaveValor("METODO DE PAGO:", metodoPago, cols))
        escribir(out, filaClaveValor("SALDO RESTANTE:", "$%.2f".format(saldoRestante), cols))
        out.write(ESC_NEGRITA_OFF)

        escribir(out, separador('=', cols))
        out.write(ESC_CENTRO)
        if (saldoRestante <= 0.01) {
            out.write(ESC_NEGRITA_ON)
            escribir(out, "PEDIDO TOTALMENTE LIQUIDADO\n")
            escribir(out, "¡GRACIAS POR SU PREFERENCIA!\n")
            out.write(ESC_NEGRITA_OFF)
        } else {
            escribir(out, "Abono registrado exitosamente.\n")
        }
        escribir(out, "\n\n\n\n")
        out.write(GS_CORTE)

        return out.toByteArray()
    }

    fun generarTicketCorteConsolidado(
        nombreNegocio: String,
        fecha: String,
        totalTurnos: Int,
        montoInicialTotal: Double,
        ventasEfectivo: Double,
        ventasTarjeta: Double,
        ventasTransf: Double,
        gastos: Double,
        esperado: Double,
        contado: Double,
        diferencia: Double,
        adminGenerador: String,
        anchoColumnas: Int = 32
    ): ByteArray {
        val cols = resolverColumnas(anchoColumnas)
        val out = ByteArrayOutputStream()

        out.write(ESC_INICIAR)
        out.write(ESC_CENTRO)
        out.write(ESC_NEGRITA_ON)
        escribir(out, "$nombreNegocio\n")
        out.write(ESC_DOBLE_ALTO_ON)
        escribir(out, "CORTE CONSOLIDADO\n")
        out.write(ESC_DOBLE_OFF)
        out.write(ESC_NEGRITA_OFF)

        escribir(out, separador('=', cols))
        out.write(ESC_IZQ)
        escribir(out, "FECHA: $fecha\n")
        escribir(out, "TURNOS INCLUIDOS: $totalTurnos\n")
        escribir(out, separador('-', cols))

        escribir(out, filaClaveValor("TOTAL APERTURAS:", "$%.2f".format(montoInicialTotal), cols))
        escribir(out, filaClaveValor("VENTAS EFECTIVO:", "$%.2f".format(ventasEfectivo), cols))
        escribir(out, filaClaveValor("VENTAS TARJETA:", "$%.2f".format(ventasTarjeta), cols))
        escribir(out, filaClaveValor("VENTAS TRANSF:", "$%.2f".format(ventasTransf), cols))
        val totalVentas = ventasEfectivo + ventasTarjeta + ventasTransf
        escribir(out, filaClaveValor("VENTAS TOTALES:", "$%.2f".format(totalVentas), cols))
        escribir(out, filaClaveValor("TOTAL GASTOS:", "$%.2f".format(gastos), cols))
        escribir(out, separador('-', cols))

        out.write(ESC_NEGRITA_ON)
        escribir(out, filaClaveValor("EFECTIVO ESPERADO:", "$%.2f".format(esperado), cols))
        escribir(out, filaClaveValor("EFECTIVO CONTADO:", "$%.2f".format(contado), cols))
        val difStr = when {
            diferencia > 0.005 -> "+$%.2f (SOBRANTE)".format(diferencia)
            diferencia < -0.005 -> "$%.2f (FALTANTE)".format(diferencia)
            else -> "$0.00 (EXACTO)"
        }
        escribir(out, filaClaveValor("DIFERENCIA TOTAL:", difStr, cols))
        out.write(ESC_NEGRITA_OFF)

        escribir(out, separador('=', cols))
        out.write(ESC_CENTRO)
        escribir(out, "AUDITADO POR: $adminGenerador\n")
        escribir(out, "CONTROL GENERAL DEL DIA\n\n\n\n")
        out.write(GS_CORTE)

        return out.toByteArray()
    }

    data class FilaItem(
        val cantidad: Int,
        val nombre: String,
        val precioUnitario: Double,
        val subtotal: Double,
        val notas: String? = null
    )
}
