package com.rosticeria.pos.puente

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Environment
import android.util.Log
import android.webkit.JavascriptInterface
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.rosticeria.pos.MainActivity
import com.rosticeria.pos.datos.BaseDatosHelper
import com.rosticeria.pos.impresion.ImpresoraBluetooth
import com.rosticeria.pos.impresion.ImpresoraEscPos
import com.rosticeria.pos.impresion.ImpresoraRed
import com.rosticeria.pos.impresion.ResultadoImpresion
import com.rosticeria.pos.seguridad.GestorLicencia
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.rosticeria.pos.seguridad.GestorSeguridad
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class InterfazJavascript(
    private val context: Context,
    private val dbHelper: BaseDatosHelper
) {
    private val formatoFecha = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val formatoSoloFecha = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    // Estado en memoria de la sesión activa
    private var usuarioActualId: Long? = null
    private var usuarioActualNombre: String? = null
    private var usuarioActualRol: String? = null

    // ----------------------------------------------------
    // SELECCIÓN NATIVA DE LOGO / IMAGEN
    // ----------------------------------------------------
    @JavascriptInterface
    fun seleccionarImagenLogo() {
        (context as? Activity)?.runOnUiThread {
            (context as? MainActivity)?.abrirSelectorLogoNativo()
        }
    }

    // ----------------------------------------------------
    // AUTENTICACIÓN Y SESIÓN (RF-34, RF-39, RNF-16, RNF-17)
    // ----------------------------------------------------
    @JavascriptInterface
    fun autenticarPin(pin: String): String {
        val respuesta = JSONObject()
        try {
            val pinLimpio = pin.trim()
            android.util.Log.d("RosticeriaPOS", "===> autenticarPin llamado con PIN: '$pinLimpio' (longitud: ${pinLimpio.length})")

            val tiempoBloqueo = GestorSeguridad.verificarBloqueo()
            if (tiempoBloqueo > 0) {
                android.util.Log.w("RosticeriaPOS", "Intento rechazado: Sistema bloqueado por $tiempoBloqueo segundos")
                respuesta.put("exito", false)
                respuesta.put("bloqueado", true)
                respuesta.put("tiempoBloqueo", tiempoBloqueo)
                respuesta.put("mensaje", "Demasiados intentos fallidos. Espere $tiempoBloqueo segundos.")
                return respuesta.toString()
            }

            val pinHash = GestorSeguridad.generarHashPin(pinLimpio)
            android.util.Log.d("RosticeriaPOS", "Hash generado: $pinHash")

            val db = dbHelper.readableDatabase
            val cursor = db.rawQuery(
                "SELECT id, nombre, rol, activo FROM usuarios WHERE pin_hash = ? AND activo = 1",
                arrayOf(pinHash)
            )

            android.util.Log.d("RosticeriaPOS", "Coincidencias encontradas en DB: ${cursor.count}")

            if (cursor.moveToFirst()) {
                GestorSeguridad.resetearFallos()
                val id = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
                val nombre = cursor.getString(cursor.getColumnIndexOrThrow("nombre"))
                val rol = cursor.getString(cursor.getColumnIndexOrThrow("rol"))
                cursor.close()

                usuarioActualId = id
                usuarioActualNombre = nombre
                usuarioActualRol = rol

                val usuarioObj = JSONObject().apply {
                    put("id", id)
                    put("nombre", nombre)
                    put("rol", rol)
                }

                respuesta.put("exito", true)
                respuesta.put("usuario", usuarioObj)
                respuesta.put("mensaje", "Bienvenido, $nombre")
                android.util.Log.i("RosticeriaPOS", "Autenticación EXITOSA para usuario '$nombre' (Rol: $rol, ID: $id)")
            } else {
                cursor.close()
                val bloqueoSegundos = GestorSeguridad.registrarFallo()
                respuesta.put("exito", false)
                respuesta.put("bloqueado", bloqueoSegundos > 0)
                respuesta.put("tiempoBloqueo", bloqueoSegundos)
                respuesta.put("mensaje", "PIN incorrecto o usuario inactivo.")
                android.util.Log.w("RosticeriaPOS", "PIN incorrecto. Fallo registrado. Bloqueo restante: $bloqueoSegundos segundos")
            }
        } catch (e: Exception) {
            android.util.Log.e("RosticeriaPOS", "ERROR GRAVE en autenticarPin: ${e.message}", e)
            respuesta.put("exito", false)
            respuesta.put("mensaje", "Error interno: ${e.message}")
        }
        return respuesta.toString()
    }

    @JavascriptInterface
    fun obtenerSesion(): String {
        val res = JSONObject()
        if (usuarioActualId != null) {
            res.put("autenticado", true)
            res.put("usuario", JSONObject().apply {
                put("id", usuarioActualId)
                put("nombre", usuarioActualNombre)
                put("rol", usuarioActualRol)
            })
            // Verificar si hay turno abierto
            res.put("turnoActivo", JSONObject(obtenerTurnoActivo()))
        } else {
            res.put("autenticado", false)
        }
        return res.toString()
    }

    @JavascriptInterface
    fun cerrarSesion(): String {
        usuarioActualId = null
        usuarioActualNombre = null
        usuarioActualRol = null
        return JSONObject().put("exito", true).toString()
    }

    // ----------------------------------------------------
    // GESTIÓN DE TURNOS (RF-16, RF-17, RF-21, RF-42)
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerTurnoActivo(): String {
        val res = JSONObject()
        val db = dbHelper.readableDatabase
        // El turno de caja es único y compartido en la terminal POS para Administrador y Cajeros
        val cursor = db.rawQuery(
            """
            SELECT t.id, t.usuario_id, t.fecha_apertura, t.monto_apertura, t.estado, u.nombre as cajero, u.rol as cajero_rol
            FROM turnos t
            JOIN usuarios u ON t.usuario_id = u.id
            WHERE t.estado = 'ABIERTO' ORDER BY t.id DESC LIMIT 1
            """.trimIndent(),
            null
        )

        if (cursor.moveToFirst()) {
            val id = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
            val usuarioId = cursor.getLong(cursor.getColumnIndexOrThrow("usuario_id"))
            val fechaAperturaStr = cursor.getString(cursor.getColumnIndexOrThrow("fecha_apertura"))
            val montoApertura = cursor.getDouble(cursor.getColumnIndexOrThrow("monto_apertura"))
            val estado = cursor.getString(cursor.getColumnIndexOrThrow("estado"))
            val cajeroNombre = cursor.getString(cursor.getColumnIndexOrThrow("cajero"))
            val cajeroRol = cursor.getString(cursor.getColumnIndexOrThrow("cajero_rol"))

            var horasAbierto = 0.0
            var masDe24Horas = false
            try {
                val fechaAp = formatoFecha.parse(fechaAperturaStr)
                if (fechaAp != null) {
                    val diffMs = System.currentTimeMillis() - fechaAp.time
                    horasAbierto = diffMs / (1000.0 * 60 * 60)
                    masDe24Horas = horasAbierto >= 24.0
                }
            } catch (e: Exception) {
                Log.e("RosticeriaPOS", "Error calculando horas de turno: ${e.message}")
            }

            res.put("existe", true)
            res.put("id", id)
            res.put("usuarioId", usuarioId)
            res.put("cajeroNombre", cajeroNombre)
            res.put("cajeroRol", cajeroRol)
            res.put("fechaApertura", fechaAperturaStr)
            res.put("montoApertura", montoApertura)
            res.put("estado", estado)
            res.put("horasAbierto", horasAbierto)
            res.put("masDe24Horas", masDe24Horas)
        } else {
            res.put("existe", false)
            res.put("masDe24Horas", false)
            res.put("horasAbierto", 0.0)
        }
        cursor.close()
        return res.toString()
    }

    @JavascriptInterface
    fun abrirTurno(montoApertura: Double): String {
        val res = JSONObject()
        val usuarioId = usuarioActualId ?: return res.put("exito", false).put("mensaje", "No hay sesión activa").toString()

        val db = dbHelper.writableDatabase
        // Validar si ya existe un turno abierto en la caja (sea por admin o cajero)
        val cursor = db.rawQuery("SELECT id FROM turnos WHERE estado = 'ABIERTO' LIMIT 1", null)
        if (cursor.moveToFirst()) {
            cursor.close()
            return res.put("exito", false).put("mensaje", "Ya existe un turno activo en la caja.").toString()
        }
        cursor.close()

        val cv = ContentValues().apply {
            put("usuario_id", usuarioId)
            put("fecha_apertura", formatoFecha.format(Date()))
            put("monto_apertura", montoApertura)
            put("estado", "ABIERTO")
        }
        val turnoId = db.insert("turnos", null, cv)
        res.put("exito", turnoId > 0)
        res.put("turnoId", turnoId)
        res.put("mensaje", "Turno abierto correctamente con fondo de $%.2f".format(montoApertura))
        return res.toString()
    }

    /**
     * Cierre de turno ciego para Cajero (RF-21).
     * El cajero solo captura el efectivo físico. No se le muestra desglose ni diferencias.
     */
    @JavascriptInterface
    fun cerrarTurnoCiego(efectivoContado: Double): String {
        val res = JSONObject()
        val usuarioId = usuarioActualId ?: return res.put("exito", false).put("mensaje", "Sin sesión").toString()

        val db = dbHelper.writableDatabase
        val cursor = db.rawQuery(
            "SELECT id, monto_apertura FROM turnos WHERE estado = 'ABIERTO' ORDER BY id DESC LIMIT 1",
            null
        )
        if (!cursor.moveToFirst()) {
            cursor.close()
            return res.put("exito", false).put("mensaje", "No hay un turno abierto para cerrar.").toString()
        }

        val turnoId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
        val montoApertura = cursor.getDouble(cursor.getColumnIndexOrThrow("monto_apertura"))
        cursor.close()

        val fechaCierre = formatoFecha.format(Date())

        // 1. Cerrar el turno
        val cv = ContentValues().apply {
            put("fecha_cierre", fechaCierre)
            put("efectivo_contado", efectivoContado)
            put("estado", "CERRADO")
        }
        db.update("turnos", cv, "id = ?", arrayOf(turnoId.toString()))

        // 2. Calcular corte en segundo plano (para auditoría del Administrador)
        calcularYGuardarCorteInterno(turnoId, montoApertura, efectivoContado, usuarioId)

        // Limpiar sesión local del cajero
        usuarioActualId = null
        usuarioActualNombre = null
        usuarioActualRol = null

        res.put("exito", true)
        res.put("mensaje", "Turno cerrado exitosamente. Gracias por su jornada.")
        return res.toString()
    }

    /**
     * Cierre de turno administrativo (RF-22 a RF-26).
     * Exclusivo para el Administrador. Permite cerrar el turno activo del cajero con conteo en vivo,
     * registra el corte con auditoría, opcionalmente imprime el ticket de corte y NO cierra la sesión del Administrador.
     */
    @JavascriptInterface
    fun cerrarTurnoAdministrativo(efectivoContado: Double, imprimir: Boolean): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores pueden realizar el cierre administrativo.").toString()
        }
        val adminId = usuarioActualId ?: 1L

        val db = dbHelper.writableDatabase
        val cursor = db.rawQuery(
            """
            SELECT t.id, t.monto_apertura, t.usuario_id, u.nombre as cajero
            FROM turnos t
            JOIN usuarios u ON t.usuario_id = u.id
            WHERE t.estado = 'ABIERTO' ORDER BY t.id DESC LIMIT 1
            """.trimIndent(),
            null
        )
        if (!cursor.moveToFirst()) {
            cursor.close()
            return res.put("exito", false).put("mensaje", "No hay un turno abierto en la caja para cerrar.").toString()
        }

        val turnoId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
        val montoApertura = cursor.getDouble(cursor.getColumnIndexOrThrow("monto_apertura"))
        val cajeroNombre = cursor.getString(cursor.getColumnIndexOrThrow("cajero"))
        cursor.close()

        val fechaCierre = formatoFecha.format(Date())

        // 1. Cerrar el turno en la BD
        val cv = ContentValues().apply {
            put("fecha_cierre", fechaCierre)
            put("efectivo_contado", efectivoContado)
            put("estado", "CERRADO")
        }
        db.update("turnos", cv, "id = ?", arrayOf(turnoId.toString()))

        // 2. Calcular y guardar corte interno para auditoría
        calcularYGuardarCorteInterno(turnoId, montoApertura, efectivoContado, adminId)

        // 3. Opcional: Imprimir ticket de corte térmico en SEGUNDO PLANO (no bloquea ni congela la UI)
        if (imprimir) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val resImpr = ejecutarImpresionCorteConResultado(turnoId)
                    if (!resImpr.exito) {
                        Log.w("RosticeriaPOS", "Aviso al imprimir ticket de corte: ${resImpr.mensaje}")
                    }
                } catch (e: Exception) {
                    Log.e("RosticeriaPOS", "Error en segundo plano imprimiendo corte administrativo: ${e.message}")
                }
            }
        }

        res.put("exito", true)
        res.put("turnoId", turnoId)
        res.put("cajero", cajeroNombre)
        res.put("impreso", imprimir)
        res.put("mensaje", "Turno de $cajeroNombre concluido y auditado exitosamente.")
        return res.toString()
    }

    /**
     * Eliminar turno vacío accidental (0 ventas y 0 gastos).
     * Permite al Administrador descartar jornadas de prueba o abiertas por error para que no ensucien el balance.
     */
    @JavascriptInterface
    fun eliminarTurnoVacio(turnoId: Long): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores pueden eliminar turnos.").toString()
        }

        val db = dbHelper.writableDatabase
        val curT = db.rawQuery("SELECT id, estado FROM turnos WHERE id = ?", arrayOf(turnoId.toString()))
        if (!curT.moveToFirst()) {
            curT.close()
            return res.put("exito", false).put("mensaje", "Turno no encontrado.").toString()
        }
        curT.close()

        // Validar que no tenga ventas
        val curV = db.rawQuery("SELECT COUNT(*) FROM ventas WHERE turno_id = ?", arrayOf(turnoId.toString()))
        var numVentas = 0
        if (curV.moveToFirst()) numVentas = curV.getInt(0)
        curV.close()

        if (numVentas > 0) {
            return res.put("exito", false).put("mensaje", "No se puede eliminar un turno con ventas registradas ($numVentas ventas).").toString()
        }

        // Validar que no tenga gastos
        val curG = db.rawQuery("SELECT COUNT(*) FROM gastos WHERE turno_id = ?", arrayOf(turnoId.toString()))
        var numGastos = 0
        if (curG.moveToFirst()) numGastos = curG.getInt(0)
        curG.close()

        if (numGastos > 0) {
            return res.put("exito", false).put("mensaje", "No se puede eliminar un turno con gastos registrados ($numGastos gastos).").toString()
        }

        db.delete("cortes", "turno_id = ?", arrayOf(turnoId.toString()))
        val filas = db.delete("turnos", "id = ?", arrayOf(turnoId.toString()))

        res.put("exito", filas > 0)
        res.put("mensaje", if (filas > 0) "Turno vacío eliminado correctamente." else "No se pudo eliminar el turno.")
        return res.toString()
    }

    @JavascriptInterface
    fun simularTurno24Horas(): String {
        val db = dbHelper.writableDatabase
        val fechaAyer = formatoFecha.format(Date(System.currentTimeMillis() - 26 * 3600 * 1000L))
        val cv = ContentValues().apply {
            put("fecha_apertura", fechaAyer)
        }
        val filas = db.update("turnos", cv, "estado = 'ABIERTO'", null)
        return JSONObject().put("exito", filas > 0).put("fecha", fechaAyer).toString()
    }

    @JavascriptInterface
    fun restaurarTurnoHoy(): String {
        val db = dbHelper.writableDatabase
        val hoy = formatoFecha.format(Date())
        val cv = ContentValues().apply {
            put("fecha_apertura", hoy)
        }
        val filas = db.update("turnos", cv, "estado = 'ABIERTO'", null)
        return JSONObject().put("exito", filas > 0).put("fecha", hoy).toString()
    }

    private fun calcularYGuardarCorteInterno(turnoId: Long, apertura: Double, contado: Double, usuarioId: Long) {
        val db = dbHelper.writableDatabase

        // Ventas por método de pago (excluyendo anuladas)
        var totalEfectivo = 0.0
        var totalTarjeta = 0.0
        var totalTransferencia = 0.0

        val curVentas = db.rawQuery(
            "SELECT metodo_pago, SUM(total) as suma FROM ventas WHERE turno_id = ? AND anulada = 0 GROUP BY metodo_pago",
            arrayOf(turnoId.toString())
        )
        while (curVentas.moveToNext()) {
            val mp = curVentas.getString(0)
            val suma = curVentas.getDouble(1)
            when (mp) {
                "EFECTIVO" -> totalEfectivo = suma
                "TARJETA" -> totalTarjeta = suma
                "TRANSFERENCIA" -> totalTransferencia = suma
            }
        }
        curVentas.close()

        // Anticipos y liquidaciones de pedidos recibidos durante este turno
        try {
            val curPagos = db.rawQuery(
                "SELECT metodo_pago, SUM(monto) FROM pagos_pedido WHERE turno_id = ? GROUP BY metodo_pago",
                arrayOf(turnoId.toString())
            )
            while (curPagos.moveToNext()) {
                val mp = curPagos.getString(0)
                val suma = curPagos.getDouble(1)
                when (mp) {
                    "EFECTIVO" -> totalEfectivo += suma
                    "TARJETA" -> totalTarjeta += suma
                    "TRANSFERENCIA" -> totalTransferencia += suma
                }
            }
            curPagos.close()
        } catch (e: Exception) {
            // Manejo silencioso en caso de tabla vacía
        }

        // Total gastos
        var totalGastos = 0.0
        val curGastos = db.rawQuery(
            "SELECT SUM(monto) FROM gastos WHERE turno_id = ?",
            arrayOf(turnoId.toString())
        )
        if (curGastos.moveToFirst()) {
            totalGastos = curGastos.getDouble(0)
        }
        curGastos.close()

        val esperado = apertura + totalEfectivo - totalGastos
        val diferencia = contado - esperado

        val cv = ContentValues().apply {
            put("turno_id", turnoId)
            put("total_ventas_efectivo", totalEfectivo)
            put("total_ventas_tarjeta", totalTarjeta)
            put("total_ventas_transferencia", totalTransferencia)
            put("total_gastos", totalGastos)
            put("efectivo_esperado", esperado)
            put("efectivo_contado", contado)
            put("diferencia", diferencia)
            put("generado_en", formatoFecha.format(Date()))
            put("generado_por_usuario_id", usuarioId)
        }
        db.insertWithOnConflict("cortes", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ----------------------------------------------------
    // CATÁLOGO DE PRODUCTOS (RF-01 a RF-05)
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerProductos(): String {
        val lista = JSONArray()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT id, nombre, categoria, precio, disponible, modificadores FROM productos WHERE (activo IS NULL OR activo = 1) ORDER BY categoria ASC, nombre ASC",
            null
        )
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("nombre", cursor.getString(1))
                put("categoria", cursor.getString(2))
                put("precio", cursor.getDouble(3))
                put("disponible", cursor.getInt(4) == 1)
                put("modificadores", cursor.getString(5))
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun guardarProducto(productoJson: String): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores pueden modificar el catálogo.").toString()
        }

        val obj = JSONObject(productoJson)
        val id = if (obj.has("id")) obj.getLong("id") else null
        val nombre = obj.getString("nombre")
        val categoria = obj.getString("categoria")
        val precio = obj.getDouble("precio")
        val disponible = if (obj.optBoolean("disponible", true)) 1 else 0
        val mods = obj.optString("modificadores", "[]")

        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("nombre", nombre)
            put("categoria", categoria)
            put("precio", precio)
            put("disponible", disponible)
            put("modificadores", mods)
            put("activo", 1)
        }

        val guardado = if (id != null && id > 0) {
            db.update("productos", cv, "id = ?", arrayOf(id.toString())) > 0
        } else {
            db.insert("productos", null, cv) > 0
        }

        res.put("exito", guardado)
        res.put("mensaje", "Producto guardado correctamente.")
        return res.toString()
    }

    @JavascriptInterface
    fun cambiarDisponibilidadProducto(productoId: Long, disponible: Boolean): String {
        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply { put("disponible", if (disponible) 1 else 0) }
        val filas = db.update("productos", cv, "id = ?", arrayOf(productoId.toString()))
        return JSONObject().put("exito", filas > 0).toString()
    }

    /**
     * Elimina un producto del catálogo respetando la integridad de las ventas pasadas.
     * Si el producto tiene ventas previas, se marca como inactivo (soft-delete) para que
     * no aparezca en catálogo ni en cobro, pero sus folios, totales y tickets anteriores
     * permanezcan 100% intactos. Si nunca fue vendido, se borra físicamente.
     */
    @JavascriptInterface
    fun eliminarProducto(productoId: Long): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores pueden eliminar productos del catálogo.").toString()
        }

        val db = dbHelper.writableDatabase

        // 1. Obtener nombre del producto
        val curP = db.rawQuery("SELECT nombre FROM productos WHERE id = ?", arrayOf(productoId.toString()))
        if (!curP.moveToFirst()) {
            curP.close()
            return res.put("exito", false).put("mensaje", "El producto no existe o ya fue eliminado.").toString()
        }
        val nombreProd = curP.getString(0)
        curP.close()

        // 2. Comprobar si tiene ventas históricas asociadas en detalles_venta
        val curV = db.rawQuery("SELECT COUNT(*) FROM detalles_venta WHERE producto_id = ?", arrayOf(productoId.toString()))
        var numVentas = 0
        if (curV.moveToFirst()) {
            numVentas = curV.getInt(0)
        }
        curV.close()

        if (numVentas > 0) {
            // Protección de integridad contable y de tickets pasados (Soft delete)
            val cv = ContentValues().apply {
                put("activo", 0)
                put("disponible", 0)
            }
            val filas = db.update("productos", cv, "id = ?", arrayOf(productoId.toString()))
            res.put("exito", filas > 0)
            res.put("mensaje", "Producto \"$nombreProd\" retirado del catálogo. Su historial de ventas anteriores ($numVentas registros) permanece intacto.")
        } else {
            // Si nunca se ha vendido, se elimina de la base de datos
            val filas = db.delete("productos", "id = ?", arrayOf(productoId.toString()))
            res.put("exito", filas > 0)
            res.put("mensaje", "Producto \"$nombreProd\" eliminado correctamente del catálogo.")
        }

        return res.toString()
    }

    // ----------------------------------------------------
    // MÓDULO DE COBRO / VENTAS (RF-06 a RF-15, RF-41)
    // ----------------------------------------------------
    @JavascriptInterface
    fun registrarVenta(datosJson: String): String {
        val res = JSONObject()
        val usuarioId = usuarioActualId ?: return res.put("exito", false).put("mensaje", "Sin sesión activa").toString()

        val db = dbHelper.writableDatabase

        // 1. Validar turno abierto obligatorio en la caja
        val curTurno = db.rawQuery(
            "SELECT id, fecha_apertura FROM turnos WHERE estado = 'ABIERTO' ORDER BY id DESC LIMIT 1",
            null
        )
        if (!curTurno.moveToFirst()) {
            curTurno.close()
            return res.put("exito", false).put("mensaje", "No se pueden registrar ventas sin un turno de caja abierto.").toString()
        }
        val turnoId = curTurno.getLong(0)
        val fechaAperturaStr = curTurno.getString(1)
        curTurno.close()

        // 1.1 Validar límite de 24 horas continuas
        try {
            val fechaAp = formatoFecha.parse(fechaAperturaStr)
            if (fechaAp != null) {
                val diffMs = System.currentTimeMillis() - fechaAp.time
                val horas = diffMs / (1000.0 * 60 * 60)
                if (horas >= 24.0) {
                    return res.put("exito", false)
                        .put("turnoExcedido24h", true)
                        .put("mensaje", "El turno de caja lleva más de 24 horas abierto (desde $fechaAperturaStr). Es obligatorio realizar el cierre de caja para continuar recibiendo órdenes.")
                        .toString()
                }
            }
        } catch (e: Exception) {
            Log.e("RosticeriaPOS", "Error validando duración de turno en venta: ${e.message}")
        }

        val json = JSONObject(datosJson)
        val total = json.getDouble("total")
        val metodoPago = json.getString("metodoPago")
        val montoRecibido = json.optDouble("montoRecibido", total)
        val cambio = json.optDouble("cambio", 0.0)
        val items = json.getJSONArray("items")

        if (items.length() == 0) {
            return res.put("exito", false).put("mensaje", "El carrito está vacío.").toString()
        }

        db.beginTransaction()
        try {
            // 2. Obtener siguiente folio consecutivo atómico (RF-41)
            var folio = 1L
            val curFolio = db.rawQuery("SELECT MAX(folio) FROM ventas", null)
            if (curFolio.moveToFirst() && !curFolio.isNull(0)) {
                folio = curFolio.getLong(0) + 1
            }
            curFolio.close()

            val fecha = formatoFecha.format(Date())

            val cvVenta = ContentValues().apply {
                put("folio", folio)
                put("turno_id", turnoId)
                put("usuario_id", usuarioId)
                put("fecha", fecha)
                put("total", total)
                put("metodo_pago", metodoPago)
                put("monto_recibido", montoRecibido)
                put("cambio", cambio)
                put("anulada", 0)
            }
            val ventaId = db.insert("ventas", null, cvVenta)

            // 3. Guardar detalles
            for (i in 0 until items.length()) {
                val itm = items.getJSONObject(i)
                val cvDet = ContentValues().apply {
                    put("venta_id", ventaId)
                    put("producto_id", itm.getLong("productoId"))
                    put("nombre_producto", itm.getString("nombre"))
                    put("cantidad", itm.getInt("cantidad"))
                    put("precio_unitario", itm.getDouble("precioUnitario"))
                    put("subtotal", itm.getDouble("subtotal"))
                    put("notas", itm.optString("notas", ""))
                }
                db.insert("detalles_venta", null, cvDet)
            }

            db.setTransactionSuccessful()
            res.put("exito", true)
            res.put("folio", folio)
            res.put("ventaId", ventaId)
            // 4. Intentar imprimir el ticket con timeout rápido (RF-15, RNF-15)
            val resImpr = ejecutarImpresionVentaConResultado(ventaId)
            res.put("impreso", resImpr.exito)
            res.put("sinPapel", resImpr.sinPapel)
            res.put("mensajeImpresion", resImpr.mensaje)

            if (resImpr.exito) {
                res.put("mensaje", "Venta registrada con folio #$folio e impresa con éxito.")
            } else {
                res.put("mensaje", "Venta registrada con folio #$folio, pero ocurrió un problema al imprimir: ${resImpr.mensaje}")
            }

        } catch (e: Exception) {
            e.printStackTrace()
            res.put("exito", false)
            res.put("mensaje", "Error al registrar venta: ${e.localizedMessage}")
        } finally {
            db.endTransaction()
        }
        return res.toString()
    }

    @JavascriptInterface
    fun anularVenta(ventaId: Long, motivo: String): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo un Administrador puede anular ventas.").toString()
        }
        val db = dbHelper.writableDatabase

        var turnoIdVenta: Long? = null
        var montoApTurno = 0.0
        var contadoTurno = 0.0
        var estadoTurno = ""
        val curT = db.rawQuery(
            "SELECT t.id, t.monto_apertura, t.efectivo_contado, t.estado FROM turnos t JOIN ventas v ON v.turno_id = t.id WHERE v.id = ?",
            arrayOf(ventaId.toString())
        )
        if (curT.moveToFirst()) {
            turnoIdVenta = curT.getLong(0)
            montoApTurno = curT.getDouble(1)
            contadoTurno = if (curT.isNull(2)) 0.0 else curT.getDouble(2)
            estadoTurno = curT.getString(3)
        }
        curT.close()

        val cv = ContentValues().apply { put("anulada", 1) }
        val f = db.update("ventas", cv, "id = ?", arrayOf(ventaId.toString()))
        if (f > 0 && turnoIdVenta != null && estadoTurno == "CERRADO") {
            val adminId = usuarioActualId ?: 1L
            calcularYGuardarCorteInterno(turnoIdVenta, montoApTurno, contadoTurno, adminId)
        }
        res.put("exito", f > 0)
        res.put("mensaje", if (f > 0) "Venta anulada correctamente." else "No se encontró la venta.")
        return res.toString()
    }

    @JavascriptInterface
    fun obtenerHistorialVentas(turnoId: Long): String {
        val lista = JSONArray()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT v.id, v.folio, v.fecha, v.total, v.metodo_pago, v.anulada, u.nombre as cajero, COALESCE(v.ticket_impreso, 0) as ticket_impreso
            FROM ventas v
            JOIN usuarios u ON v.usuario_id = u.id
            WHERE v.turno_id = ?
            ORDER BY v.id DESC
            """.trimIndent(),
            arrayOf(turnoId.toString())
        )
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("folio", cursor.getLong(1))
                put("fecha", cursor.getString(2))
                put("total", cursor.getDouble(3))
                put("metodoPago", cursor.getString(4))
                put("anulada", cursor.getInt(5) == 1)
                put("cajero", cursor.getString(6))
                put("ticketImpreso", cursor.getInt(7) == 1)
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun obtenerDetalleVenta(ventaId: Long): String {
        val res = JSONObject()
        val db = dbHelper.readableDatabase
        val cur = db.rawQuery(
            """
            SELECT v.id, v.folio, v.fecha, v.total, v.metodo_pago, v.monto_recibido, v.cambio,
                   v.anulada, COALESCE(v.ticket_impreso, 0) as ticket_impreso, u.nombre as cajero, v.turno_id
            FROM ventas v
            JOIN usuarios u ON v.usuario_id = u.id
            WHERE v.id = ?
            """.trimIndent(),
            arrayOf(ventaId.toString())
        )
        if (!cur.moveToFirst()) {
            cur.close()
            return res.put("exito", false).put("mensaje", "Venta no encontrada").toString()
        }
        val objVenta = JSONObject().apply {
            put("id", cur.getLong(0))
            put("folio", cur.getLong(1))
            put("fecha", cur.getString(2))
            put("total", cur.getDouble(3))
            put("metodoPago", cur.getString(4))
            put("montoRecibido", cur.getDouble(5))
            put("cambio", cur.getDouble(6))
            put("anulada", cur.getInt(7) == 1)
            put("ticketImpreso", cur.getInt(8) == 1)
            put("cajero", cur.getString(9))
            put("turnoId", cur.getLong(10))
        }
        cur.close()

        val arrItems = JSONArray()
        val curDet = db.rawQuery(
            "SELECT nombre_producto, cantidad, precio_unitario, subtotal, notas FROM detalles_venta WHERE venta_id = ? ORDER BY id ASC",
            arrayOf(ventaId.toString())
        )
        while (curDet.moveToNext()) {
            arrItems.put(JSONObject().apply {
                put("nombre", curDet.getString(0))
                put("cantidad", curDet.getInt(1))
                put("precioUnitario", curDet.getDouble(2))
                put("subtotal", curDet.getDouble(3))
                put("notas", curDet.getString(4) ?: "")
            })
        }
        curDet.close()
        objVenta.put("items", arrItems)

        val config = JSONObject(obtenerConfiguracion())

        res.put("exito", true)
        res.put("venta", objVenta)
        res.put("negocio", config)
        return res.toString()
    }

    // ----------------------------------------------------
    // PEDIDOS CON ANTICIPO Y APARTADOS (PASTELERÍA)
    // ----------------------------------------------------
    @JavascriptInterface
    fun crearPedidoAnticipo(datosJson: String): String {
        val res = JSONObject()
        val usuarioId = usuarioActualId ?: return res.put("exito", false).put("mensaje", "Sin sesión activa").toString()

        val db = dbHelper.writableDatabase

        val curTurno = db.rawQuery(
            "SELECT id FROM turnos WHERE estado = 'ABIERTO' ORDER BY id DESC LIMIT 1",
            null
        )
        if (!curTurno.moveToFirst()) {
            curTurno.close()
            return res.put("exito", false).put("mensaje", "Se requiere un turno de caja abierto para registrar pedidos y apartados.").toString()
        }
        val turnoId = curTurno.getLong(0)
        curTurno.close()

        val json = JSONObject(datosJson)
        val clienteNombre = json.optString("clienteNombre", "").trim()
        val clienteTelefono = json.optString("clienteTelefono", "").trim()
        val fechaEntrega = json.optString("fechaEntrega", "").trim()
        val notas = json.optString("notas", "").trim()
        val total = json.getDouble("total")
        val montoAnticipo = json.optDouble("montoAnticipo", 0.0)
        val metodoPagoAnticipo = json.optString("metodoPagoAnticipo", "EFECTIVO")
        val items = json.getJSONArray("items")

        if (clienteNombre.isEmpty()) {
            return res.put("exito", false).put("mensaje", "El nombre del cliente es obligatorio para registrar el encargo.").toString()
        }
        if (fechaEntrega.isEmpty()) {
            return res.put("exito", false).put("mensaje", "La fecha y hora de entrega son obligatorias.").toString()
        }
        if (items.length() == 0) {
            return res.put("exito", false).put("mensaje", "El pedido no contiene ningún producto.").toString()
        }

        val saldoPendiente = (total - montoAnticipo).coerceAtLeast(0.0)
        val estadoInicial = if (saldoPendiente <= 0.01) "LIQUIDADO" else "PENDIENTE"

        db.beginTransaction()
        try {
            var folio = 101L
            val curFolio = db.rawQuery("SELECT MAX(folio) FROM pedidos", null)
            if (curFolio.moveToFirst() && !curFolio.isNull(0)) {
                folio = curFolio.getLong(0) + 1
            }
            curFolio.close()

            val fechaCreacion = formatoFecha.format(Date())

            val cvPed = ContentValues().apply {
                put("folio", folio)
                put("cliente_nombre", clienteNombre)
                put("cliente_telefono", clienteTelefono)
                put("fecha_creacion", fechaCreacion)
                put("fecha_entrega", fechaEntrega)
                put("notas", notas)
                put("total", total)
                put("anticipo_acumulado", montoAnticipo)
                put("saldo_pendiente", saldoPendiente)
                put("estado", estadoInicial)
                put("usuario_id", usuarioId)
                put("turno_creacion_id", turnoId)
                put("ticket_impreso", 0)
            }
            val pedidoId = db.insert("pedidos", null, cvPed)

            for (i in 0 until items.length()) {
                val itm = items.getJSONObject(i)
                val cvDet = ContentValues().apply {
                    put("pedido_id", pedidoId)
                    put("producto_id", itm.getLong("productoId"))
                    put("nombre_producto", itm.getString("nombre"))
                    put("cantidad", itm.getInt("cantidad"))
                    put("precio_unitario", itm.getDouble("precioUnitario"))
                    put("subtotal", itm.getDouble("subtotal"))
                    put("notas", itm.optString("notas", ""))
                }
                db.insert("detalles_pedido", null, cvDet)
            }

            if (montoAnticipo > 0.0) {
                val cvPago = ContentValues().apply {
                    put("pedido_id", pedidoId)
                    put("turno_id", turnoId)
                    put("usuario_id", usuarioId)
                    put("fecha", fechaCreacion)
                    put("monto", montoAnticipo)
                    put("metodo_pago", metodoPagoAnticipo)
                    put("tipo_pago", "ANTICIPO")
                    put("notas", "Anticipo inicial")
                }
                db.insert("pagos_pedido", null, cvPago)
            }

            db.setTransactionSuccessful()
            res.put("exito", true)
            res.put("pedidoId", pedidoId)
            res.put("folio", folio)
            res.put("saldoPendiente", saldoPendiente)

            val resImpr = ejecutarImpresionPedidoConResultado(pedidoId)
            res.put("impreso", resImpr.exito)
            res.put("mensajeImpresion", resImpr.mensaje)
            res.put("mensaje", "Apartado registrado exitosamente con folio #PED-$folio. Saldo pendiente: $%.2f".format(saldoPendiente))
        } catch (e: Exception) {
            e.printStackTrace()
            res.put("exito", false)
            res.put("mensaje", "Error al crear pedido: ${e.message}")
        } finally {
            db.endTransaction()
        }
        return res.toString()
    }

    @JavascriptInterface
    fun obtenerPedidos(filtroEstado: String, busqueda: String): String {
        val lista = JSONArray()
        val db = dbHelper.readableDatabase
        val queryBase = StringBuilder("""
            SELECT p.id, p.folio, p.cliente_nombre, p.cliente_telefono, p.fecha_creacion,
                   p.fecha_entrega, p.notas, p.total, p.anticipo_acumulado, p.saldo_pendiente,
                   p.estado, u.nombre as cajero,
                   (SELECT COUNT(*) FROM detalles_pedido WHERE pedido_id = p.id) as cant_items,
                   (SELECT GROUP_CONCAT(cantidad || 'x ' || nombre_producto, ', ') FROM detalles_pedido WHERE pedido_id = p.id) as resumen_items
            FROM pedidos p
            JOIN usuarios u ON p.usuario_id = u.id
            WHERE 1=1
        """.trimIndent())

        val args = mutableListOf<String>()

        when (filtroEstado.uppercase()) {
            "HOY" -> {
                queryBase.append(" AND date(p.fecha_entrega) = date('now', 'localtime')")
            }
            "PENDIENTES" -> {
                queryBase.append(" AND p.saldo_pendiente > 0.01 AND p.estado != 'CANCELADO'")
            }
            "LISTOS" -> {
                queryBase.append(" AND p.estado = 'LISTO'")
            }
            "ENTREGADOS" -> {
                queryBase.append(" AND p.estado = 'ENTREGADO'")
            }
            "CANCELADOS" -> {
                queryBase.append(" AND p.estado = 'CANCELADO'")
            }
            "LIQUIDADOS" -> {
                queryBase.append(" AND p.estado = 'LIQUIDADO'")
            }
        }

        if (busqueda.isNotBlank()) {
            val term = "%${busqueda.trim()}%"
            queryBase.append(" AND (p.cliente_nombre LIKE ? OR p.cliente_telefono LIKE ? OR CAST(p.folio AS TEXT) LIKE ? OR p.notas LIKE ?)")
            args.add(term)
            args.add(term)
            args.add(term)
            args.add(term)
        }

        queryBase.append(" ORDER BY p.fecha_entrega ASC, p.id DESC")

        val cursor = db.rawQuery(queryBase.toString(), if (args.isEmpty()) null else args.toTypedArray())
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("folio", cursor.getLong(1))
                put("clienteNombre", cursor.getString(2))
                put("clienteTelefono", cursor.getString(3) ?: "")
                put("fechaCreacion", cursor.getString(4))
                put("fechaEntrega", cursor.getString(5))
                put("notas", cursor.getString(6) ?: "")
                put("total", cursor.getDouble(7))
                put("anticipoAcumulado", cursor.getDouble(8))
                put("saldoPendiente", cursor.getDouble(9))
                put("estado", cursor.getString(10))
                put("cajero", cursor.getString(11))
                put("cantItems", cursor.getInt(12))
                put("resumenItems", cursor.getString(13) ?: "")
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun obtenerDetallePedido(pedidoId: Long): String {
        val res = JSONObject()
        val db = dbHelper.readableDatabase
        val curP = db.rawQuery("""
            SELECT p.id, p.folio, p.cliente_nombre, p.cliente_telefono, p.fecha_creacion,
                   p.fecha_entrega, p.notas, p.total, p.anticipo_acumulado, p.saldo_pendiente,
                   p.estado, u.nombre as cajero, p.fecha_entrega_real, p.ticket_impreso
            FROM pedidos p
            JOIN usuarios u ON p.usuario_id = u.id
            WHERE p.id = ?
        """.trimIndent(), arrayOf(pedidoId.toString()))

        if (!curP.moveToFirst()) {
            curP.close()
            return res.put("exito", false).put("mensaje", "Pedido no encontrado").toString()
        }

        val objPedido = JSONObject().apply {
            put("id", curP.getLong(0))
            put("folio", curP.getLong(1))
            put("clienteNombre", curP.getString(2))
            put("clienteTelefono", curP.getString(3) ?: "")
            put("fechaCreacion", curP.getString(4))
            put("fechaEntrega", curP.getString(5))
            put("notas", curP.getString(6) ?: "")
            put("total", curP.getDouble(7))
            put("anticipoAcumulado", curP.getDouble(8))
            put("saldoPendiente", curP.getDouble(9))
            put("estado", curP.getString(10))
            put("cajero", curP.getString(11))
            put("fechaEntregaReal", curP.getString(12) ?: "")
            put("ticketImpreso", curP.getInt(13) == 1)
        }
        curP.close()

        val arrItems = JSONArray()
        val curDet = db.rawQuery("""
            SELECT nombre_producto, cantidad, precio_unitario, subtotal, notas
            FROM detalles_pedido
            WHERE pedido_id = ?
            ORDER BY id ASC
        """.trimIndent(), arrayOf(pedidoId.toString()))
        while (curDet.moveToNext()) {
            arrItems.put(JSONObject().apply {
                put("nombre", curDet.getString(0))
                put("cantidad", curDet.getInt(1))
                put("precioUnitario", curDet.getDouble(2))
                put("subtotal", curDet.getDouble(3))
                put("notas", curDet.getString(4) ?: "")
            })
        }
        curDet.close()
        objPedido.put("items", arrItems)

        val arrPagos = JSONArray()
        val curPagos = db.rawQuery("""
            SELECT pg.id, pg.fecha, pg.monto, pg.metodo_pago, pg.tipo_pago, pg.notas, u.nombre as cajero
            FROM pagos_pedido pg
            JOIN usuarios u ON pg.usuario_id = u.id
            WHERE pg.pedido_id = ?
            ORDER BY pg.id ASC
        """.trimIndent(), arrayOf(pedidoId.toString()))
        while (curPagos.moveToNext()) {
            arrPagos.put(JSONObject().apply {
                put("id", curPagos.getLong(0))
                put("fecha", curPagos.getString(1))
                put("monto", curPagos.getDouble(2))
                put("metodoPago", curPagos.getString(3))
                put("tipoPago", curPagos.getString(4))
                put("notas", curPagos.getString(5) ?: "")
                put("cajero", curPagos.getString(6))
            })
        }
        curPagos.close()
        objPedido.put("pagos", arrPagos)

        res.put("exito", true)
        res.put("pedido", objPedido)
        return res.toString()
    }

    @JavascriptInterface
    fun liquidarPedido(datosJson: String): String {
        val res = JSONObject()
        val usuarioId = usuarioActualId ?: return res.put("exito", false).put("mensaje", "Sin sesión activa").toString()

        val db = dbHelper.writableDatabase
        val curTurno = db.rawQuery(
            "SELECT id FROM turnos WHERE estado = 'ABIERTO' ORDER BY id DESC LIMIT 1",
            null
        )
        if (!curTurno.moveToFirst()) {
            curTurno.close()
            return res.put("exito", false).put("mensaje", "Se requiere un turno de caja abierto para registrar pagos.").toString()
        }
        val turnoId = curTurno.getLong(0)
        curTurno.close()

        val json = JSONObject(datosJson)
        val pedidoId = json.getLong("pedidoId")
        val monto = json.getDouble("monto")
        val metodoPago = json.optString("metodoPago", "EFECTIVO")
        val marcarEntregado = json.optBoolean("marcarEntregado", true)
        val notas = json.optString("notas", "Liquidación de pedido").trim()

        if (monto <= 0.0) {
            return res.put("exito", false).put("mensaje", "El monto a cobrar debe ser mayor a 0.").toString()
        }

        db.beginTransaction()
        try {
            val curP = db.rawQuery("SELECT folio, total, anticipo_acumulado, saldo_pendiente, cliente_nombre FROM pedidos WHERE id = ?", arrayOf(pedidoId.toString()))
            if (!curP.moveToFirst()) {
                curP.close()
                return res.put("exito", false).put("mensaje", "Pedido no encontrado.").toString()
            }
            val folio = curP.getLong(0)
            val total = curP.getDouble(1)
            val anticipoActual = curP.getDouble(2)
            val clienteNombre = curP.getString(4)
            curP.close()

            val nuevoAnticipo = anticipoActual + monto
            val nuevoSaldo = (total - nuevoAnticipo).coerceAtLeast(0.0)
            val fechaPago = formatoFecha.format(Date())

            val tipoPago = if (nuevoSaldo <= 0.01) "LIQUIDACION" else "ABONO"
            val nuevoEstado = when {
                nuevoSaldo <= 0.01 && marcarEntregado -> "ENTREGADO"
                nuevoSaldo <= 0.01 -> "LIQUIDADO"
                else -> "PENDIENTE"
            }

            val cvPago = ContentValues().apply {
                put("pedido_id", pedidoId)
                put("turno_id", turnoId)
                put("usuario_id", usuarioId)
                put("fecha", fechaPago)
                put("monto", monto)
                put("metodo_pago", metodoPago)
                put("tipo_pago", tipoPago)
                put("notas", notas)
            }
            val pagoId = db.insert("pagos_pedido", null, cvPago)

            val cvPed = ContentValues().apply {
                put("anticipo_acumulado", nuevoAnticipo)
                put("saldo_pendiente", nuevoSaldo)
                put("estado", nuevoEstado)
                if (nuevoEstado == "ENTREGADO") {
                    put("fecha_entrega_real", fechaPago)
                }
            }
            db.update("pedidos", cvPed, "id = ?", arrayOf(pedidoId.toString()))

            db.setTransactionSuccessful()

            res.put("exito", true)
            res.put("pedidoId", pedidoId)
            res.put("pagoId", pagoId)
            res.put("saldoPendiente", nuevoSaldo)
            res.put("estado", nuevoEstado)

            val resImpr = ejecutarImpresionLiquidacionConResultado(pedidoId, pagoId)
            res.put("impreso", resImpr.exito)
            res.put("mensajeImpresion", resImpr.mensaje)
            res.put("mensaje", if (nuevoSaldo <= 0.01) "Pedido #PED-$folio liquidado con éxito." else "Abono de $%.2f aplicado. Saldo restante: $%.2f".format(monto, nuevoSaldo))
        } catch (e: Exception) {
            e.printStackTrace()
            res.put("exito", false)
            res.put("mensaje", "Error al procesar pago: ${e.message}")
        } finally {
            db.endTransaction()
        }
        return res.toString()
    }

    @JavascriptInterface
    fun cambiarEstadoPedido(pedidoId: Long, nuevoEstado: String): String {
        val res = JSONObject()
        val db = dbHelper.writableDatabase
        try {
            val cv = ContentValues().apply {
                put("estado", nuevoEstado)
                if (nuevoEstado == "ENTREGADO") {
                    put("fecha_entrega_real", formatoFecha.format(Date()))
                }
            }
            val filas = db.update("pedidos", cv, "id = ?", arrayOf(pedidoId.toString()))
            res.put("exito", filas > 0)
            res.put("mensaje", if (filas > 0) "Estado actualizado a $nuevoEstado." else "No se encontró el pedido.")
        } catch (e: Exception) {
            res.put("exito", false).put("mensaje", "Error al cambiar estado: ${e.message}")
        }
        return res.toString()
    }

    @JavascriptInterface
    fun reimprimirTicketPedido(pedidoId: Long): String {
        val res = JSONObject()
        val resImpr = ejecutarImpresionPedidoConResultado(pedidoId)
        res.put("exito", resImpr.exito)
        res.put("mensaje", resImpr.mensaje)
        res.put("sinPapel", resImpr.sinPapel)
        return res.toString()
    }

    // ----------------------------------------------------
    // GASTOS (RF-18, RF-20)
    // ----------------------------------------------------
    @JavascriptInterface
    fun registrarGasto(motivo: String, monto: Double): String {
        val res = JSONObject()
        val usuarioId = usuarioActualId ?: return res.put("exito", false).put("mensaje", "Sin sesión").toString()

        val db = dbHelper.writableDatabase
        val curTurno = db.rawQuery(
            "SELECT id FROM turnos WHERE estado = 'ABIERTO' ORDER BY id DESC LIMIT 1",
            null
        )
        if (!curTurno.moveToFirst()) {
            curTurno.close()
            return res.put("exito", false).put("mensaje", "Se requiere un turno abierto para registrar gastos.").toString()
        }
        val turnoId = curTurno.getLong(0)
        curTurno.close()

        val cv = ContentValues().apply {
            put("turno_id", turnoId)
            put("usuario_id", usuarioId)
            put("motivo", motivo)
            put("monto", monto)
            put("fecha", formatoFecha.format(Date()))
            put("modificado_por_admin", 0)
        }
        val id = db.insert("gastos", null, cv)
        res.put("exito", id > 0)
        res.put("mensaje", "Gasto de $%.2f registrado.".format(monto))
        return res.toString()
    }

    @JavascriptInterface
    fun obtenerGastosTurno(turnoId: Long): String {
        val lista = JSONArray()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT g.id, g.motivo, g.monto, g.fecha, u.nombre as cajero, g.modificado_por_admin FROM gastos g JOIN usuarios u ON g.usuario_id = u.id WHERE g.turno_id = ? ORDER BY g.id DESC",
            arrayOf(turnoId.toString())
        )
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("motivo", cursor.getString(1))
                put("monto", cursor.getDouble(2))
                put("fecha", cursor.getString(3))
                put("cajero", cursor.getString(4))
                put("modificadoPorAdmin", cursor.getInt(5) == 1)
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun modificarGasto(gastoId: Long, motivo: String, monto: Double): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo el Administrador puede modificar gastos (RF-18).").toString()
        }
        val db = dbHelper.writableDatabase

        var turnoIdGasto: Long? = null
        var montoApTurno = 0.0
        var contadoTurno = 0.0
        var estadoTurno = ""
        val curT = db.rawQuery(
            "SELECT t.id, t.monto_apertura, t.efectivo_contado, t.estado FROM turnos t JOIN gastos g ON g.turno_id = t.id WHERE g.id = ?",
            arrayOf(gastoId.toString())
        )
        if (curT.moveToFirst()) {
            turnoIdGasto = curT.getLong(0)
            montoApTurno = curT.getDouble(1)
            contadoTurno = if (curT.isNull(2)) 0.0 else curT.getDouble(2)
            estadoTurno = curT.getString(3)
        }
        curT.close()

        val cv = ContentValues().apply {
            put("motivo", motivo)
            put("monto", monto)
            put("modificado_por_admin", 1)
        }
        val filas = db.update("gastos", cv, "id = ?", arrayOf(gastoId.toString()))
        if (filas > 0 && turnoIdGasto != null && estadoTurno == "CERRADO") {
            val adminId = usuarioActualId ?: 1L
            calcularYGuardarCorteInterno(turnoIdGasto, montoApTurno, contadoTurno, adminId)
        }
        res.put("exito", filas > 0)
        res.put("mensaje", if (filas > 0) "Gasto modificado correctamente." else "No se encontró el gasto.")
        return res.toString()
    }

    @JavascriptInterface
    fun eliminarGasto(gastoId: Long): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo el Administrador puede eliminar gastos (RF-18).").toString()
        }
        val db = dbHelper.writableDatabase

        var turnoIdGasto: Long? = null
        var montoApTurno = 0.0
        var contadoTurno = 0.0
        var estadoTurno = ""
        val curT = db.rawQuery(
            "SELECT t.id, t.monto_apertura, t.efectivo_contado, t.estado FROM turnos t JOIN gastos g ON g.turno_id = t.id WHERE g.id = ?",
            arrayOf(gastoId.toString())
        )
        if (curT.moveToFirst()) {
            turnoIdGasto = curT.getLong(0)
            montoApTurno = curT.getDouble(1)
            contadoTurno = if (curT.isNull(2)) 0.0 else curT.getDouble(2)
            estadoTurno = curT.getString(3)
        }
        curT.close()

        val filas = db.delete("gastos", "id = ?", arrayOf(gastoId.toString()))
        if (filas > 0 && turnoIdGasto != null && estadoTurno == "CERRADO") {
            val adminId = usuarioActualId ?: 1L
            calcularYGuardarCorteInterno(turnoIdGasto, montoApTurno, contadoTurno, adminId)
        }
        res.put("exito", filas > 0)
        res.put("mensaje", if (filas > 0) "Gasto eliminado correctamente." else "No se encontró el gasto.")
        return res.toString()
    }

    // ----------------------------------------------------
    // CORTE DE CAJA (ADMINISTRADOR) (RF-22 a RF-26)
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerCorteTurno(turnoId: Long): String {
        val res = JSONObject()
        if (usuarioActualId == null) {
            return res.put("exito", false).put("mensaje", "Acceso denegado: sin sesión.").toString()
        }

        val db = dbHelper.readableDatabase
        val curTurno = db.rawQuery(
            "SELECT t.id, t.fecha_apertura, t.fecha_cierre, t.monto_apertura, t.efectivo_contado, t.estado, u.nombre as cajero FROM turnos t JOIN usuarios u ON t.usuario_id = u.id WHERE t.id = ?",
            arrayOf(turnoId.toString())
        )
        if (!curTurno.moveToFirst()) {
            curTurno.close()
            return res.put("exito", false).put("mensaje", "Turno no encontrado").toString()
        }

        val cajero = curTurno.getString(curTurno.getColumnIndexOrThrow("cajero"))
        val apertura = curTurno.getString(curTurno.getColumnIndexOrThrow("fecha_apertura"))
        val cierre = curTurno.getString(curTurno.getColumnIndexOrThrow("fecha_cierre")) ?: "En curso"
        val montoInicial = curTurno.getDouble(curTurno.getColumnIndexOrThrow("monto_apertura"))
        val idxContado = curTurno.getColumnIndexOrThrow("efectivo_contado")
        val contado = if (curTurno.isNull(idxContado)) 0.0 else curTurno.getDouble(idxContado)
        val estado = curTurno.getString(curTurno.getColumnIndexOrThrow("estado"))
        curTurno.close()

        // Ventas por método de pago para este turno exclusivo
        var vEf = 0.0
        var vTar = 0.0
        var vTrans = 0.0
        val curVentas = db.rawQuery(
            "SELECT metodo_pago, SUM(total) FROM ventas WHERE turno_id = ? AND anulada = 0 GROUP BY metodo_pago",
            arrayOf(turnoId.toString())
        )
        while (curVentas.moveToNext()) {
            when (curVentas.getString(0)) {
                "EFECTIVO" -> vEf = curVentas.getDouble(1)
                "TARJETA" -> vTar = curVentas.getDouble(1)
                "TRANSFERENCIA" -> vTrans = curVentas.getDouble(1)
            }
        }
        curVentas.close()

        // Anticipos y liquidaciones de pedidos en este turno
        var pEf = 0.0
        var pTar = 0.0
        var pTrans = 0.0
        var cantPagosPedidos = 0
        try {
            val curPagos = db.rawQuery(
                "SELECT metodo_pago, SUM(monto), COUNT(*) FROM pagos_pedido WHERE turno_id = ? GROUP BY metodo_pago",
                arrayOf(turnoId.toString())
            )
            while (curPagos.moveToNext()) {
                val mp = curPagos.getString(0)
                val suma = curPagos.getDouble(1)
                val cant = curPagos.getInt(2)
                cantPagosPedidos += cant
                when (mp) {
                    "EFECTIVO" -> pEf += suma
                    "TARJETA" -> pTar += suma
                    "TRANSFERENCIA" -> pTrans += suma
                }
            }
            curPagos.close()
        } catch (e: Exception) {
            // Silencioso
        }

        val totalEfectivoCaja = vEf + pEf
        val totalTarjetaCaja = vTar + pTar
        val totalTransfCaja = vTrans + pTrans

        // Gastos de este turno exclusivo
        var gastos = 0.0
        val curG = db.rawQuery("SELECT SUM(monto) FROM gastos WHERE turno_id = ?", arrayOf(turnoId.toString()))
        if (curG.moveToFirst() && !curG.isNull(0)) gastos = curG.getDouble(0)
        curG.close()

        // Conteo de transacciones
        var cantVentas = 0
        val curCantV = db.rawQuery("SELECT COUNT(*) FROM ventas WHERE turno_id = ? AND anulada = 0", arrayOf(turnoId.toString()))
        if (curCantV.moveToFirst()) cantVentas = curCantV.getInt(0)
        curCantV.close()

        var cantGastos = 0
        val curCantG = db.rawQuery("SELECT COUNT(*) FROM gastos WHERE turno_id = ?", arrayOf(turnoId.toString()))
        if (curCantG.moveToFirst()) cantGastos = curCantG.getInt(0)
        curCantG.close()

        val esperado = montoInicial + totalEfectivoCaja - gastos
        val diferencia = if (estado == "ABIERTO") 0.0 else (contado - esperado)

        res.put("exito", true)
        res.put("esConsolidado", false)
        res.put("turnoId", turnoId)
        res.put("cajero", cajero)
        res.put("apertura", apertura)
        res.put("cierre", cierre)
        res.put("estado", estado)
        res.put("montoApertura", montoInicial)
        res.put("ventasEfectivo", totalEfectivoCaja)
        res.put("ventasTarjeta", totalTarjetaCaja)
        res.put("ventasTransferencia", totalTransfCaja)
        res.put("pedidosEfectivo", pEf)
        res.put("pedidosTarjeta", pTar)
        res.put("pedidosTransferencia", pTrans)
        res.put("cantPagosPedidos", cantPagosPedidos)
        res.put("totalVentas", (vEf + vTar + vTrans) + (pEf + pTar + pTrans))
        res.put("totalGastos", gastos)
        res.put("cantidadVentas", cantVentas)
        res.put("cantidadGastos", cantGastos)
        res.put("efectivoEsperado", esperado)
        res.put("efectivoContado", contado)
        res.put("diferencia", diferencia)
        return res.toString()
    }

    @JavascriptInterface
    fun modificarValoresCorte(turnoId: Long, nuevoMontoApertura: Double, nuevoEfectivoContado: Double): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores pueden modificar valores del corte (RF-25).").toString()
        }
        if (nuevoMontoApertura < 0 || nuevoEfectivoContado < 0) {
            return res.put("exito", false).put("mensaje", "Los importes no pueden ser negativos.").toString()
        }
        val db = dbHelper.writableDatabase
        val curT = db.rawQuery("SELECT id, estado FROM turnos WHERE id = ?", arrayOf(turnoId.toString()))
        if (!curT.moveToFirst()) {
            curT.close()
            return res.put("exito", false).put("mensaje", "Turno no encontrado.").toString()
        }
        val estado = curT.getString(1)
        curT.close()

        val cv = ContentValues().apply {
            put("monto_apertura", nuevoMontoApertura)
            put("efectivo_contado", nuevoEfectivoContado)
        }
        val f = db.update("turnos", cv, "id = ?", arrayOf(turnoId.toString()))
        if (f > 0) {
            val adminId = usuarioActualId ?: 1L
            if (estado == "CERRADO") {
                calcularYGuardarCorteInterno(turnoId, nuevoMontoApertura, nuevoEfectivoContado, adminId)
            }
            Log.i("RosticeriaPOS", "Corte ajustado para turno #$turnoId por admin #$adminId: apertura=$nuevoMontoApertura, contado=$nuevoEfectivoContado")
            res.put("exito", true)
            res.put("mensaje", "Valores del turno #$turnoId actualizados correctamente.")
        } else {
            res.put("exito", false)
            res.put("mensaje", "No se pudo actualizar el turno.")
        }
        return res.toString()
    }

    @JavascriptInterface
    fun obtenerCorteConsolidadoDia(fechaStr: String): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Acceso denegado: solo Administradores.").toString()
        }

        val fechaFiltro = if (fechaStr.isNotBlank()) fechaStr.trim() else formatoSoloFecha.format(Date())
        val db = dbHelper.readableDatabase

        val curTurnos = db.rawQuery(
            """
            SELECT t.id, t.fecha_apertura, t.fecha_cierre, t.monto_apertura, t.efectivo_contado, t.estado, u.nombre as cajero
            FROM turnos t
            JOIN usuarios u ON t.usuario_id = u.id
            WHERE date(t.fecha_apertura) = ?
            ORDER BY t.id ASC
            """.trimIndent(),
            arrayOf(fechaFiltro)
        )

        var montoInicialTotal = 0.0
        var primerMontoApertura = 0.0
        var contadoTotal = 0.0
        var totalTurnos = 0
        var hayTurnosAbiertos = false

        while (curTurnos.moveToNext()) {
            totalTurnos++
            val montoAp = curTurnos.getDouble(3)
            if (totalTurnos == 1) {
                primerMontoApertura = montoAp
            }
            montoInicialTotal += montoAp
            val estado = curTurnos.getString(5)
            if (estado == "ABIERTO") {
                hayTurnosAbiertos = true
            } else {
                if (!curTurnos.isNull(4)) {
                    contadoTotal += curTurnos.getDouble(4)
                }
            }
        }
        curTurnos.close()

        var vEf = 0.0
        var vTar = 0.0
        var vTrans = 0.0
        val curVentas = db.rawQuery(
            """
            SELECT v.metodo_pago, SUM(v.total)
            FROM ventas v
            WHERE (v.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?)
                   OR (date(v.fecha) = ? AND (v.turno_id IS NULL OR v.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?))))
              AND v.anulada = 0
            GROUP BY v.metodo_pago
            """.trimIndent(),
            arrayOf(fechaFiltro, fechaFiltro, fechaFiltro)
        )
        while (curVentas.moveToNext()) {
            when (curVentas.getString(0)) {
                "EFECTIVO" -> vEf = curVentas.getDouble(1)
                "TARJETA" -> vTar = curVentas.getDouble(1)
                "TRANSFERENCIA" -> vTrans = curVentas.getDouble(1)
            }
        }
        curVentas.close()

        var totalGastos = 0.0
        var cantidadGastos = 0
        val curGastos = db.rawQuery(
            """
            SELECT SUM(g.monto), COUNT(*) FROM gastos g
            WHERE (g.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?)
                   OR (date(g.fecha) = ? AND (g.turno_id IS NULL OR g.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?))))
            """.trimIndent(),
            arrayOf(fechaFiltro, fechaFiltro, fechaFiltro)
        )
        if (curGastos.moveToFirst()) {
            if (!curGastos.isNull(0)) totalGastos = curGastos.getDouble(0)
            if (!curGastos.isNull(1)) cantidadGastos = curGastos.getInt(1)
        }
        curGastos.close()

        var cantidadVentas = 0
        val curCantVentas = db.rawQuery(
            """
            SELECT COUNT(*) FROM ventas v
            WHERE (v.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?)
                   OR (date(v.fecha) = ? AND (v.turno_id IS NULL OR v.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?))))
              AND v.anulada = 0
            """.trimIndent(),
            arrayOf(fechaFiltro, fechaFiltro, fechaFiltro)
        )
        if (curCantVentas.moveToFirst()) {
            cantidadVentas = curCantVentas.getInt(0)
        }
        curCantVentas.close()

        val esperado = montoInicialTotal + vEf - totalGastos
        val diferencia = if (hayTurnosAbiertos) 0.0 else (contadoTotal - esperado)

        res.put("exito", true)
        res.put("esConsolidado", true)
        res.put("fecha", fechaFiltro)
        res.put("totalTurnos", totalTurnos)
        res.put("hayTurnosAbiertos", hayTurnosAbiertos)
        res.put("cajero", "Consolidado ($totalTurnos turnos)")
        res.put("apertura", "$fechaFiltro (Todos los turnos)")
        res.put("cierre", if (hayTurnosAbiertos) "Turnos aún abiertos" else "Cerrados")
        res.put("estado", if (hayTurnosAbiertos) "ABIERTO" else "CERRADO")
        res.put("montoApertura", montoInicialTotal)
        res.put("sumaAperturasTurnos", montoInicialTotal)
        res.put("primerMontoApertura", primerMontoApertura)
        res.put("ventasEfectivo", vEf)
        res.put("ventasTarjeta", vTar)
        res.put("ventasTransferencia", vTrans)
        res.put("totalVentas", vEf + vTar + vTrans)
        res.put("totalGastos", totalGastos)
        res.put("cantidadGastos", cantidadGastos)
        res.put("cantidadVentas", cantidadVentas)
        res.put("efectivoEsperado", esperado)
        res.put("efectivoContado", contadoTotal)
        res.put("diferencia", diferencia)
        res.put("flujoNetoEfectivo", vEf - totalGastos)
        return res.toString()
    }

    @JavascriptInterface
    fun obtenerHistorialVentasDia(fechaStr: String): String {
        val lista = JSONArray()
        val fechaFiltro = if (fechaStr.isNotBlank()) fechaStr.trim() else formatoSoloFecha.format(Date())
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT v.id, v.folio, v.fecha, v.total, v.metodo_pago, v.anulada, u.nombre as cajero, v.turno_id, COALESCE(v.ticket_impreso, 0) as ticket_impreso
            FROM ventas v
            JOIN usuarios u ON v.usuario_id = u.id
            WHERE (v.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?)
                   OR (date(v.fecha) = ? AND (v.turno_id IS NULL OR v.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?))))
            ORDER BY v.id DESC
            """.trimIndent(),
            arrayOf(fechaFiltro, fechaFiltro, fechaFiltro)
        )
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("folio", cursor.getLong(1))
                put("fecha", cursor.getString(2))
                put("total", cursor.getDouble(3))
                put("metodoPago", cursor.getString(4))
                put("anulada", cursor.getInt(5) == 1)
                put("cajero", cursor.getString(6))
                put("turnoId", cursor.getLong(7))
                put("ticketImpreso", cursor.getInt(8) == 1)
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun obtenerGastosDia(fechaStr: String): String {
        val lista = JSONArray()
        val fechaFiltro = if (fechaStr.isNotBlank()) fechaStr.trim() else formatoSoloFecha.format(Date())
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT g.id, g.motivo, g.monto, g.fecha, u.nombre as cajero, g.modificado_por_admin, g.turno_id
            FROM gastos g
            JOIN usuarios u ON g.usuario_id = u.id
            WHERE (g.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?)
                   OR (date(g.fecha) = ? AND (g.turno_id IS NULL OR g.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) = ?))))
            ORDER BY g.id DESC
            """.trimIndent(),
            arrayOf(fechaFiltro, fechaFiltro, fechaFiltro)
        )
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("motivo", cursor.getString(1))
                put("monto", cursor.getDouble(2))
                put("fecha", cursor.getString(3))
                put("cajero", cursor.getString(4))
                put("modificadoPorAdmin", cursor.getInt(5) == 1)
                put("turnoId", cursor.getLong(6))
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun obtenerListaTurnos(): String {
        return obtenerListaTurnosDia("")
    }

    @JavascriptInterface
    fun obtenerListaTurnos(fechaStr: String): String {
        return obtenerListaTurnosDia(fechaStr)
    }

    @JavascriptInterface
    fun obtenerListaTurnosDia(fechaStr: String): String {
        val arr = JSONArray()
        val db = dbHelper.readableDatabase
        val fechaFiltro = if (fechaStr.isNotBlank()) fechaStr.trim() else ""
        val cursor = if (fechaFiltro.isNotEmpty()) {
            db.rawQuery(
                """
                SELECT t.id, u.nombre, t.fecha_apertura, t.fecha_cierre, t.estado, t.monto_apertura,
                       (SELECT COUNT(*) FROM ventas WHERE turno_id = t.id AND anulada = 0) as cant_ventas,
                       (SELECT COUNT(*) FROM gastos WHERE turno_id = t.id) as cant_gastos,
                       t.efectivo_contado
                FROM turnos t
                JOIN usuarios u ON t.usuario_id = u.id
                WHERE date(t.fecha_apertura) = ?
                ORDER BY t.id DESC
                """.trimIndent(),
                arrayOf(fechaFiltro)
            )
        } else {
            db.rawQuery(
                """
                SELECT t.id, u.nombre, t.fecha_apertura, t.fecha_cierre, t.estado, t.monto_apertura,
                       (SELECT COUNT(*) FROM ventas WHERE turno_id = t.id AND anulada = 0) as cant_ventas,
                       (SELECT COUNT(*) FROM gastos WHERE turno_id = t.id) as cant_gastos,
                       t.efectivo_contado
                FROM turnos t
                JOIN usuarios u ON t.usuario_id = u.id
                ORDER BY t.id DESC LIMIT 40
                """.trimIndent(),
                null
            )
        }
        while (cursor.moveToNext()) {
            val cantVentas = cursor.getInt(6)
            val cantGastos = cursor.getInt(7)
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("cajero", cursor.getString(1))
                put("fechaApertura", cursor.getString(2))
                put("fechaCierre", cursor.getString(3) ?: "En curso")
                put("estado", cursor.getString(4))
                put("montoApertura", cursor.getDouble(5))
                put("cantVentas", cantVentas)
                put("cantGastos", cantGastos)
                put("efectivoContado", if (cursor.isNull(8)) JSONObject.NULL else cursor.getDouble(8))
                put("esVacio", cantVentas == 0 && cantGastos == 0)
            }
            arr.put(obj)
        }
        cursor.close()
        return arr.toString()
    }

    // ----------------------------------------------------
    // IMPRESIÓN TÉRMICA ESC/POS (RF-27 a RF-31, RF-45, RF-46)
    // ----------------------------------------------------
    @JavascriptInterface
    fun reimprimirTicketVenta(ventaId: Long): String {
        return try {
            val db = dbHelper.readableDatabase
            val cur = db.rawQuery("SELECT COALESCE(ticket_impreso, 0) FROM ventas WHERE id = ?", arrayOf(ventaId.toString()))
            var yaImpreso = false
            if (cur.moveToFirst()) {
                yaImpreso = cur.getInt(0) == 1
            }
            cur.close()

            if (yaImpreso) {
                return JSONObject()
                    .put("exito", false)
                    .put("yaImpreso", true)
                    .put("mensaje", "Este ticket ya fue emitido físicamente y no puede volver a imprimirse. Puede consultarlo en PDF.")
                    .put("sinPapel", false)
                    .toString()
            }

            val res = ejecutarImpresionVentaConResultado(ventaId)
            JSONObject()
                .put("exito", res.exito)
                .put("mensaje", res.mensaje)
                .put("sinPapel", res.sinPapel)
                .put("yaImpreso", false)
                .toString()
        } catch (e: Exception) {
            JSONObject().put("exito", false).put("mensaje", e.localizedMessage).put("sinPapel", false).put("yaImpreso", false).toString()
        }
    }

    @JavascriptInterface
    fun imprimirCorteCaja(turnoId: Long): String {
        if (usuarioActualRol != "ADMINISTRADOR") {
            return JSONObject().put("exito", false).put("mensaje", "Solo administradores pueden imprimir corte.").toString()
        }
        return try {
            val res = ejecutarImpresionCorteConResultado(turnoId)
            JSONObject()
                .put("exito", res.exito)
                .put("mensaje", res.mensaje)
                .put("sinPapel", res.sinPapel)
                .toString()
        } catch (e: Exception) {
            JSONObject().put("exito", false).put("mensaje", e.localizedMessage).put("sinPapel", false).toString()
        }
    }

    @JavascriptInterface
    fun imprimirCorteConsolidadoDia(fechaStr: String): String {
        if (usuarioActualRol != "ADMINISTRADOR") {
            return JSONObject().put("exito", false).put("mensaje", "Solo administradores pueden imprimir corte consolidado.").toString()
        }
        return try {
            val res = ejecutarImpresionCorteConsolidadoConResultado(fechaStr)
            JSONObject()
                .put("exito", res.exito)
                .put("mensaje", res.mensaje)
                .put("sinPapel", res.sinPapel)
                .toString()
        } catch (e: Exception) {
            JSONObject().put("exito", false).put("mensaje", e.localizedMessage).put("sinPapel", false).toString()
        }
    }

    @JavascriptInterface
    fun obtenerImpresorasBluetooth(): String {
        val array = JSONArray()
        return try {
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bluetoothManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()

            if (adapter == null) {
                return JSONObject()
                    .put("exito", false)
                    .put("mensaje", "La tablet no cuenta con soporte Bluetooth.")
                    .put("dispositivos", array)
                    .toString()
            }

            if (!adapter.isEnabled) {
                return JSONObject()
                    .put("exito", false)
                    .put("mensaje", "El Bluetooth está desactivado. Actívelo en los Ajustes de la tablet.")
                    .put("dispositivos", array)
                    .toString()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    (context as? Activity)?.runOnUiThread {
                        ActivityCompat.requestPermissions(
                            context as Activity,
                            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN),
                            101
                        )
                    }
                    return JSONObject()
                        .put("exito", false)
                        .put("mensaje", "Permiso Bluetooth no concedido en Android.")
                        .put("dispositivos", array)
                        .toString()
                }
            }

            @SuppressLint("MissingPermission")
            val bondedDevices: Set<BluetoothDevice> = adapter.bondedDevices ?: emptySet()

            for (device in bondedDevices) {
                @SuppressLint("MissingPermission")
                val nombre = device.name ?: "Dispositivo Bluetooth"
                val mac = device.address ?: ""
                if (mac.isNotBlank()) {
                    val item = JSONObject().apply {
                        put("nombre", nombre)
                        put("mac", mac)
                    }
                    array.put(item)
                }
            }

            JSONObject()
                .put("exito", true)
                .put("mensaje", if (array.length() > 0) "Impresoras encontradas" else "No se encontraron dispositivos vinculados. Vincule su impresora en Ajustes -> Bluetooth de Android.")
                .put("dispositivos", array)
                .toString()
        } catch (e: SecurityException) {
            Log.e("RosticeriaPOS", "Permiso Bluetooth denegado: ${e.message}")
            JSONObject().put("exito", false).put("mensaje", "Permiso Bluetooth denegado.").put("dispositivos", array).toString()
        } catch (e: Exception) {
            Log.e("RosticeriaPOS", "Error al listar impresoras Bluetooth: ${e.message}", e)
            JSONObject().put("exito", false).put("mensaje", "Error: ${e.localizedMessage}").put("dispositivos", array).toString()
        }
    }

    private fun guardarClaveConfig(clave: String, valor: String) {
        try {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("clave", clave)
                put("valor", valor)
            }
            db.insertWithOnConflict("configuracion", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            Log.e("RosticeriaPOS", "Error actualizando $clave: ${e.message}")
        }
    }

    @JavascriptInterface
    fun guardarPreferenciaAncho(ancho: String): String {
        val anchoInt = ancho.toIntOrNull() ?: 58
        guardarClaveConfig("impresora_ancho", anchoInt.toString())
        return JSONObject().put("exito", true).toString()
    }

    @JavascriptInterface
    fun probarImpresora(): String {
        return probarImpresora("")
    }

    @JavascriptInterface
    fun probarImpresora(macParam: String, anchoParam: String): String {
        val anchoInt = anchoParam.toIntOrNull() ?: 0
        val json = JSONObject().apply {
            put("mac", macParam)
            if (anchoInt > 0) put("ancho", anchoInt)
        }
        return probarImpresora(json.toString())
    }

    @JavascriptInterface
    fun probarImpresora(param: String): String {
        var mac = ""
        var ancho = 0

        val paramTrim = param.trim()
        if (paramTrim.startsWith("{")) {
            try {
                val json = JSONObject(paramTrim)
                mac = json.optString("mac", "").trim()
                ancho = json.optInt("ancho", 0)
            } catch (e: Exception) {
                mac = paramTrim
            }
        } else {
            mac = paramTrim
        }

        val config = JSONObject(obtenerConfiguracion())
        val nombreNegocio = config.optString("negocio_nombre", "PASTELERIA POS")
        val tipo = config.optString("impresora_tipo", "BLUETOOTH")

        if (mac.isBlank()) {
            mac = config.optString("impresora_mac", "").trim()
        } else {
            guardarClaveConfig("impresora_mac", mac)
        }

        if (ancho > 0) {
            guardarClaveConfig("impresora_ancho", ancho.toString())
        } else {
            ancho = config.optInt("impresora_ancho", 58)
        }
        val columnas = ImpresoraEscPos.resolverColumnas(ancho)

        val ip = config.optString("impresora_ip", "192.168.1.200")
        val puerto = config.optInt("impresora_puerto", 9100)

        if (tipo == "BLUETOOTH" && mac.isBlank()) {
            return JSONObject()
                .put("exito", false)
                .put("mensaje", "No hay impresora Bluetooth seleccionada. Elige una en la lista desplegable.")
                .toString()
        }

        val modoPapel = if (columnas == 48) "80mm" else "58mm"
        val itemsPrueba = listOf(
            ImpresoraEscPos.FilaItem(1, "Pastel 3 Leches Vainilla", 320.0, 320.0, "Prueba de impresion exitosa ($modoPapel)")
        )
        val pieAdicional = config.optString("negocio_mensaje_adicional", "")
        val pie = config.optString("negocio_mensaje", "Configuracion validada")
        val bytes = ImpresoraEscPos.generarTicketVenta(
            nombreNegocio, "IMPRESION DE PRUEBA ($modoPapel)", "TEST OK", pie, pieAdicional,
            9999L, formatoFecha.format(Date()), usuarioActualNombre ?: "Admin",
            itemsPrueba, 195.0, "EFECTIVO", 200.0, 5.0, columnas
        )

        val resultado = if (tipo == "BLUETOOTH") {
            ImpresoraBluetooth.imprimirConResultado(mac, bytes)
        } else {
            ImpresoraRed.imprimirConResultado(ip, puerto, bytes)
        }

        return JSONObject()
            .put("exito", resultado.exito)
            .put("mensaje", resultado.mensaje)
            .put("sinPapel", resultado.sinPapel)
            .toString()
    }

    private fun ejecutarImpresionVenta(ventaId: Long): Boolean {
        return ejecutarImpresionVentaConResultado(ventaId).exito
    }

    private fun ejecutarImpresionVentaConResultado(ventaId: Long): ResultadoImpresion {
        val db = dbHelper.readableDatabase
        val curVenta = db.rawQuery(
            """
            SELECT v.folio, v.fecha, v.total, v.metodo_pago, v.monto_recibido, v.cambio, u.nombre as cajero
            FROM ventas v
            JOIN usuarios u ON v.usuario_id = u.id
            WHERE v.id = ?
            """.trimIndent(),
            arrayOf(ventaId.toString())
        )
        if (!curVenta.moveToFirst()) {
            curVenta.close()
            return ResultadoImpresion(false, "Venta no encontrada")
        }

        val folio = curVenta.getLong(0)
        val fecha = curVenta.getString(1)
        val total = curVenta.getDouble(2)
        val metodoPago = curVenta.getString(3)
        val recibido = curVenta.getDouble(4)
        val cambio = curVenta.getDouble(5)
        val cajero = curVenta.getString(6)
        curVenta.close()

        val items = mutableListOf<ImpresoraEscPos.FilaItem>()
        val curDet = db.rawQuery(
            "SELECT cantidad, nombre_producto, precio_unitario, subtotal, notas FROM detalles_venta WHERE venta_id = ?",
            arrayOf(ventaId.toString())
        )
        while (curDet.moveToNext()) {
            items.add(
                ImpresoraEscPos.FilaItem(
                    curDet.getInt(0),
                    curDet.getString(1),
                    curDet.getDouble(2),
                    curDet.getDouble(3),
                    curDet.getString(4)
                )
            )
        }
        curDet.close()

        val config = JSONObject(obtenerConfiguracion())
        val nombreNegocio = config.optString("negocio_nombre", "PASTELERÍA POS")
        val direccion = config.optString("negocio_direccion", "")
        val telefono = config.optString("negocio_telefono", "")
        val pie = config.optString("negocio_mensaje", "¡Gracias por su compra!")
        val pieAdicional = config.optString("negocio_mensaje_adicional", "")
        val tipo = config.optString("impresora_tipo", "BLUETOOTH")
        val mac = config.optString("impresora_mac", "")
        val ip = config.optString("impresora_ip", "")
        val puerto = config.optInt("impresora_puerto", 9100)
        val ancho = config.optInt("impresora_ancho", 58)
        val columnas = ImpresoraEscPos.resolverColumnas(ancho)

        val bytes = ImpresoraEscPos.generarTicketVenta(
            nombreNegocio, direccion, telefono, pie, pieAdicional, folio, fecha, cajero,
            items, total, metodoPago, recibido, cambio, columnas
        )

        val resImpr = if (tipo == "BLUETOOTH") {
            ImpresoraBluetooth.imprimirConResultado(mac, bytes)
        } else {
            ImpresoraRed.imprimirConResultado(ip, puerto, bytes)
        }

        if (resImpr.exito) {
            marcarTicketVentaImpreso(ventaId)
        }

        return resImpr
    }

    private fun marcarTicketVentaImpreso(ventaId: Long) {
        try {
            val dbWrite = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("ticket_impreso", 1)
            }
            dbWrite.update("ventas", cv, "id = ?", arrayOf(ventaId.toString()))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun ejecutarImpresionPedidoConResultado(pedidoId: Long): ResultadoImpresion {
        val db = dbHelper.readableDatabase
        val curPed = db.rawQuery("""
            SELECT p.folio, p.fecha_creacion, p.fecha_entrega, p.cliente_nombre, p.cliente_telefono,
                   p.total, p.anticipo_acumulado, p.saldo_pendiente, p.notas, u.nombre as cajero
            FROM pedidos p
            JOIN usuarios u ON p.usuario_id = u.id
            WHERE p.id = ?
        """.trimIndent(), arrayOf(pedidoId.toString()))

        if (!curPed.moveToFirst()) {
            curPed.close()
            return ResultadoImpresion(false, "Pedido no encontrado")
        }

        val folio = curPed.getLong(0)
        val fechaCreacion = curPed.getString(1)
        val fechaEntrega = curPed.getString(2)
        val clienteNombre = curPed.getString(3)
        val clienteTelefono = curPed.getString(4) ?: ""
        val total = curPed.getDouble(5)
        val anticipo = curPed.getDouble(6)
        val saldoPendiente = curPed.getDouble(7)
        val notas = curPed.getString(8) ?: ""
        val cajero = curPed.getString(9)
        curPed.close()

        var metodoPagoAnticipo = "EFECTIVO"
        val curP = db.rawQuery("SELECT metodo_pago FROM pagos_pedido WHERE pedido_id = ? ORDER BY id ASC LIMIT 1", arrayOf(pedidoId.toString()))
        if (curP.moveToFirst()) {
            metodoPagoAnticipo = curP.getString(0)
        }
        curP.close()

        val items = mutableListOf<ImpresoraEscPos.FilaItem>()
        val curDet = db.rawQuery(
            "SELECT cantidad, nombre_producto, precio_unitario, subtotal, notas FROM detalles_pedido WHERE pedido_id = ?",
            arrayOf(pedidoId.toString())
        )
        while (curDet.moveToNext()) {
            items.add(
                ImpresoraEscPos.FilaItem(
                    curDet.getInt(0),
                    curDet.getString(1),
                    curDet.getDouble(2),
                    curDet.getDouble(3),
                    curDet.getString(4)
                )
            )
        }
        curDet.close()

        val config = JSONObject(obtenerConfiguracion())
        val nombreNegocio = config.optString("negocio_nombre", "PASTELERÍA POS")
        val direccion = config.optString("negocio_direccion", "")
        val telefono = config.optString("negocio_telefono", "")
        val pie = config.optString("negocio_mensaje", "¡Gracias por su preferencia!")
        val pieAdicional = config.optString("negocio_mensaje_adicional", "")
        val tipo = config.optString("impresora_tipo", "BLUETOOTH")
        val mac = config.optString("impresora_mac", "")
        val ip = config.optString("impresora_ip", "")
        val puerto = config.optInt("impresora_puerto", 9100)
        val ancho = config.optInt("impresora_ancho", 58)
        val columnas = ImpresoraEscPos.resolverColumnas(ancho)

        val bytes = ImpresoraEscPos.generarTicketPedido(
            nombreNegocio, direccion, telefono, pie, pieAdicional, folio, fechaCreacion,
            fechaEntrega, clienteNombre, clienteTelefono, cajero, items, total,
            anticipo, saldoPendiente, metodoPagoAnticipo, notas, columnas
        )

        val resImpr = if (tipo == "BLUETOOTH") {
            ImpresoraBluetooth.imprimirConResultado(mac, bytes)
        } else {
            ImpresoraRed.imprimirConResultado(ip, puerto, bytes)
        }

        if (resImpr.exito) {
            try {
                val dbWrite = dbHelper.writableDatabase
                val cv = ContentValues().apply { put("ticket_impreso", 1) }
                dbWrite.update("pedidos", cv, "id = ?", arrayOf(pedidoId.toString()))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return resImpr
    }

    private fun ejecutarImpresionLiquidacionConResultado(pedidoId: Long, pagoId: Long): ResultadoImpresion {
        val db = dbHelper.readableDatabase
        val curPed = db.rawQuery("SELECT folio, cliente_nombre, saldo_pendiente FROM pedidos WHERE id = ?", arrayOf(pedidoId.toString()))
        if (!curPed.moveToFirst()) {
            curPed.close()
            return ResultadoImpresion(false, "Pedido no encontrado")
        }
        val folio = curPed.getLong(0)
        val clienteNombre = curPed.getString(1)
        val saldoRestante = curPed.getDouble(2)
        curPed.close()

        val curPago = db.rawQuery("""
            SELECT pg.fecha, pg.monto, pg.metodo_pago, u.nombre as cajero
            FROM pagos_pedido pg
            JOIN usuarios u ON pg.usuario_id = u.id
            WHERE pg.id = ?
        """.trimIndent(), arrayOf(pagoId.toString()))

        if (!curPago.moveToFirst()) {
            curPago.close()
            return ResultadoImpresion(false, "Pago no encontrado")
        }
        val fecha = curPago.getString(0)
        val montoLiquidado = curPago.getDouble(1)
        val metodoPago = curPago.getString(2)
        val cajero = curPago.getString(3)
        curPago.close()

        val config = JSONObject(obtenerConfiguracion())
        val nombreNegocio = config.optString("negocio_nombre", "PASTELERÍA POS")
        val direccion = config.optString("negocio_direccion", "")
        val telefono = config.optString("negocio_telefono", "")
        val tipo = config.optString("impresora_tipo", "BLUETOOTH")
        val mac = config.optString("impresora_mac", "")
        val ip = config.optString("impresora_ip", "")
        val puerto = config.optInt("impresora_puerto", 9100)
        val ancho = config.optInt("impresora_ancho", 58)
        val columnas = ImpresoraEscPos.resolverColumnas(ancho)

        val bytes = ImpresoraEscPos.generarTicketLiquidacionPedido(
            nombreNegocio, direccion, telefono, folio, fecha, clienteNombre,
            cajero, montoLiquidado, metodoPago, saldoRestante, columnas
        )

        return if (tipo == "BLUETOOTH") {
            ImpresoraBluetooth.imprimirConResultado(mac, bytes)
        } else {
            ImpresoraRed.imprimirConResultado(ip, puerto, bytes)
        }
    }

    private fun ejecutarImpresionCorte(turnoId: Long): Boolean {
        return ejecutarImpresionCorteConResultado(turnoId).exito
    }

    private fun ejecutarImpresionCorteConResultado(turnoId: Long): ResultadoImpresion {
        val corteInfo = JSONObject(obtenerCorteTurno(turnoId))
        if (!corteInfo.optBoolean("exito", false)) {
            return ResultadoImpresion(false, "No se pudo obtener información del turno")
        }

        val config = JSONObject(obtenerConfiguracion())
        val nombreNegocio = config.optString("negocio_nombre", "PASTELERÍA POS")
        val tipo = config.optString("impresora_tipo", "BLUETOOTH")
        val mac = config.optString("impresora_mac", "")
        val ip = config.optString("impresora_ip", "")
        val puerto = config.optInt("impresora_puerto", 9100)
        val ancho = config.optInt("impresora_ancho", 58)
        val columnas = ImpresoraEscPos.resolverColumnas(ancho)

        val bytes = ImpresoraEscPos.generarTicketCorte(
            nombreNegocio,
            turnoId,
            corteInfo.getString("cajero"),
            corteInfo.getString("apertura"),
            corteInfo.getString("cierre"),
            corteInfo.getDouble("montoApertura"),
            corteInfo.getDouble("ventasEfectivo"),
            corteInfo.getDouble("ventasTarjeta"),
            corteInfo.getDouble("ventasTransferencia"),
            corteInfo.getDouble("totalGastos"),
            corteInfo.getDouble("efectivoEsperado"),
            corteInfo.getDouble("efectivoContado"),
            corteInfo.getDouble("diferencia"),
            usuarioActualNombre ?: "Admin",
            columnas
        )

        return if (tipo == "BLUETOOTH") {
            ImpresoraBluetooth.imprimirConResultado(mac, bytes)
        } else {
            ImpresoraRed.imprimirConResultado(ip, puerto, bytes)
        }
    }

    private fun ejecutarImpresionCorteConsolidado(fechaStr: String): Boolean {
        return ejecutarImpresionCorteConsolidadoConResultado(fechaStr).exito
    }

    private fun ejecutarImpresionCorteConsolidadoConResultado(fechaStr: String): ResultadoImpresion {
        val corteInfo = JSONObject(obtenerCorteConsolidadoDia(fechaStr))
        if (!corteInfo.optBoolean("exito", false)) {
            return ResultadoImpresion(false, "No se pudo obtener el consolidado del día")
        }

        val config = JSONObject(obtenerConfiguracion())
        val nombreNegocio = config.optString("negocio_nombre", "ROSTICERÍA")
        val tipo = config.optString("impresora_tipo", "BLUETOOTH")
        val mac = config.optString("impresora_mac", "")
        val ip = config.optString("impresora_ip", "")
        val puerto = config.optInt("impresora_puerto", 9100)
        val ancho = config.optInt("impresora_ancho", 58)
        val columnas = ImpresoraEscPos.resolverColumnas(ancho)

        val bytes = ImpresoraEscPos.generarTicketCorteConsolidado(
            nombreNegocio,
            corteInfo.getString("fecha"),
            corteInfo.getInt("totalTurnos"),
            corteInfo.getDouble("montoApertura"),
            corteInfo.getDouble("ventasEfectivo"),
            corteInfo.getDouble("ventasTarjeta"),
            corteInfo.getDouble("ventasTransferencia"),
            corteInfo.getDouble("totalGastos"),
            corteInfo.getDouble("efectivoEsperado"),
            corteInfo.getDouble("efectivoContado"),
            corteInfo.getDouble("diferencia"),
            usuarioActualNombre ?: "Admin",
            columnas
        )

        return if (tipo == "BLUETOOTH") {
            ImpresoraBluetooth.imprimirConResultado(mac, bytes)
        } else {
            ImpresoraRed.imprimirConResultado(ip, puerto, bytes)
        }
    }

    private fun notificarAlertaPapel(mensaje: String, ventaId: Long? = null) {
        (context as? Activity)?.runOnUiThread {
            val safeMsg = mensaje.replace("'", "\\'")
            val script = if (ventaId != null) {
                "if (typeof window.mostrarAlertaSinPapel === 'function') { window.mostrarAlertaSinPapel('$safeMsg', $ventaId); } else if (typeof window.mostrarNotificacion === 'function') { window.mostrarNotificacion('$safeMsg', 'papel'); }"
            } else {
                "if (typeof window.mostrarNotificacion === 'function') { window.mostrarNotificacion('$safeMsg', 'papel'); }"
            }
            (context as? MainActivity)?.ejecutarJsEnWebView(script)
        }
    }

    private fun notificarAlertaImpresion(mensaje: String, ventaId: Long? = null) {
        (context as? Activity)?.runOnUiThread {
            val safeMsg = mensaje.replace("'", "\\'")
            val script = if (ventaId != null) {
                "if (typeof window.mostrarAlertaImpresion === 'function') { window.mostrarAlertaImpresion('$safeMsg', $ventaId); } else if (typeof window.mostrarNotificacion === 'function') { window.mostrarNotificacion('$safeMsg', 'error'); }"
            } else {
                "if (typeof window.mostrarNotificacion === 'function') { window.mostrarNotificacion('$safeMsg', 'error'); }"
            }
            (context as? MainActivity)?.ejecutarJsEnWebView(script)
        }
    }

    // ----------------------------------------------------
    // CONFIGURACIÓN DEL SISTEMA (RF-32, RF-46)
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerConfiguracion(): String {
        val res = JSONObject()
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT clave, valor FROM configuracion", null)
        while (cursor.moveToNext()) {
            res.put(cursor.getString(0), cursor.getString(1))
        }
        cursor.close()
        return res.toString()
    }

    @JavascriptInterface
    fun guardarConfiguracion(configJson: String): String {
        if (usuarioActualRol != "ADMINISTRADOR") {
            return JSONObject().put("exito", false).put("mensaje", "Solo administradores.").toString()
        }
        val db = dbHelper.writableDatabase
        val obj = JSONObject(configJson)
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.getString(k)
            val cv = ContentValues().apply {
                put("clave", k)
                put("valor", v)
            }
            db.insertWithOnConflict("configuracion", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        }
        return JSONObject().put("exito", true).put("mensaje", "Configuración guardada correctamente.").toString()
    }

    // ----------------------------------------------------
    // GESTIÓN DE USUARIOS (RF-35, RF-36)
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerUsuarios(): String {
        val lista = JSONArray()
        if (usuarioActualRol != "ADMINISTRADOR") return lista.toString()

        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT id, nombre, rol, activo FROM usuarios ORDER BY id ASC", null)
        while (cursor.moveToNext()) {
            val obj = JSONObject().apply {
                put("id", cursor.getLong(0))
                put("nombre", cursor.getString(1))
                put("rol", cursor.getString(2))
                put("activo", cursor.getInt(3) == 1)
            }
            lista.put(obj)
        }
        cursor.close()
        return lista.toString()
    }

    @JavascriptInterface
    fun guardarUsuario(jsonStr: String): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores.").toString()
        }
        val obj = JSONObject(jsonStr)
        val id = if (obj.has("id")) obj.getLong("id") else null
        val nombre = obj.getString("nombre")
        val rol = obj.getString("rol")
        val pin = obj.optString("pin", "")

        val db = dbHelper.writableDatabase
        val cv = ContentValues().apply {
            put("nombre", nombre)
            put("rol", rol)
            if (pin.isNotBlank()) {
                put("pin_hash", GestorSeguridad.generarHashPin(pin))
            }
        }

        val guardado = if (id != null && id > 0) {
            db.update("usuarios", cv, "id = ?", arrayOf(id.toString())) > 0
        } else {
            if (pin.isBlank()) return res.put("exito", false).put("mensaje", "El PIN es obligatorio para nuevos usuarios.").toString()
            cv.put("activo", 1)
            db.insert("usuarios", null, cv) > 0
        }

        res.put("exito", guardado)
        res.put("mensaje", "Usuario guardado exitosamente.")
        return res.toString()
    }

    // ----------------------------------------------------
    // EXPORTACIÓN CSV A MEMORIA DE LA TABLET (RF-44, RNF-20)
    // ----------------------------------------------------
    @JavascriptInterface
    fun exportarCsv(fechaInicio: String, fechaFin: String): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores.").toString()
        }

        try {
            val dirDescargas = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val carpetaApp = File(dirDescargas, "PasteleriaPOS")
            if (!carpetaApp.exists()) carpetaApp.mkdirs()

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val archivoVentas = File(carpetaApp, "Ventas_${timestamp}.csv")
            val archivoGastos = File(carpetaApp, "Gastos_${timestamp}.csv")

            val db = dbHelper.readableDatabase

            // 1. Exportar Ventas
            val fwV = FileWriter(archivoVentas)
            fwV.append("ID,Folio,Fecha,Total,MetodoPago,Anulada,Cajero\n")
            val curV = db.rawQuery(
                "SELECT v.id, v.folio, v.fecha, v.total, v.metodo_pago, v.anulada, u.nombre FROM ventas v JOIN usuarios u ON v.usuario_id = u.id WHERE date(v.fecha) BETWEEN ? AND ? ORDER BY v.id ASC",
                arrayOf(fechaInicio, fechaFin)
            )
            while (curV.moveToNext()) {
                fwV.append("${curV.getLong(0)},${curV.getLong(1)},\"${curV.getString(2)}\",${curV.getDouble(3)},${curV.getString(4)},${curV.getInt(5)},\"${curV.getString(6)}\"\n")
            }
            curV.close()
            fwV.flush()
            fwV.close()

            // 2. Exportar Gastos
            val fwG = FileWriter(archivoGastos)
            fwG.append("ID,TurnoID,Motivo,Monto,Fecha,Cajero\n")
            val curG = db.rawQuery(
                "SELECT g.id, g.turno_id, g.motivo, g.monto, g.fecha, u.nombre FROM gastos g JOIN usuarios u ON g.usuario_id = u.id WHERE date(g.fecha) BETWEEN ? AND ? ORDER BY g.id ASC",
                arrayOf(fechaInicio, fechaFin)
            )
            while (curG.moveToNext()) {
                fwG.append("${curG.getLong(0)},${curG.getLong(1)},\"${curG.getString(2)}\",${curG.getDouble(3)},\"${curG.getString(4)}\",\"${curG.getString(5)}\"\n")
            }
            curG.close()
            fwG.flush()
            fwG.close()

            // 3. Exportar Cortes (RF-44)
            val archivoCortes = File(carpetaApp, "Cortes_${timestamp}.csv")
            val fwC = FileWriter(archivoCortes)
            fwC.append("ID,TurnoID,VentasEfectivo,VentasTarjeta,VentasTransferencia,TotalGastos,EfectivoEsperado,EfectivoContado,Diferencia,GeneradoEn,Usuario\n")
            val curC = db.rawQuery(
                "SELECT c.id, c.turno_id, c.total_ventas_efectivo, c.total_ventas_tarjeta, c.total_ventas_transferencia, c.total_gastos, c.efectivo_esperado, c.efectivo_contado, c.diferencia, c.generado_en, u.nombre FROM cortes c JOIN usuarios u ON c.generado_por_usuario_id = u.id WHERE date(c.generado_en) BETWEEN ? AND ? ORDER BY c.id ASC",
                arrayOf(fechaInicio, fechaFin)
            )
            while (curC.moveToNext()) {
                fwC.append("${curC.getLong(0)},${curC.getLong(1)},${curC.getDouble(2)},${curC.getDouble(3)},${curC.getDouble(4)},${curC.getDouble(5)},${curC.getDouble(6)},${curC.getDouble(7)},${curC.getDouble(8)},\"${curC.getString(9)}\",\"${curC.getString(10)}\"\n")
            }
            curC.close()
            fwC.flush()
            fwC.close()

            res.put("exito", true)
            res.put("rutaArchivos", carpetaApp.absolutePath)
            res.put("mensaje", "3 archivos exportados (Ventas, Gastos, Cortes) en: Descargas/PasteleriaPOS")
        } catch (e: Exception) {
            e.printStackTrace()
            res.put("exito", false)
            res.put("mensaje", "Error exportando CSV: ${e.localizedMessage}")
        }
        return res.toString()
    }

    // ----------------------------------------------------
    // GENERACIÓN Y VISUALIZACIÓN DE CORTE COMPLETO EN PDF
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerDatosCorteCompleto(fechaInicio: String, fechaFin: String, turnoIdFiltro: Long): String {
        val res = JSONObject()
        val db = dbHelper.readableDatabase

        // 1. Configuración del negocio
        val negObj = JSONObject()
        val curCfg = db.rawQuery("SELECT clave, valor FROM configuracion", null)
        while (curCfg.moveToNext()) {
            negObj.put(curCfg.getString(0), curCfg.getString(1))
        }
        curCfg.close()
        res.put("negocio", negObj)

        val whereTurnos: String
        val argsTurnos: Array<String>?
        val whereVentas: String
        val argsVentas: Array<String>
        val whereGastos: String
        val argsGastos: Array<String>

        val fIni = if (fechaInicio.isNotBlank()) fechaInicio.trim() else formatoSoloFecha.format(Date())
        val fFin = if (fechaFin.isNotBlank()) fechaFin.trim() else fIni

        if (turnoIdFiltro > 0) {
            whereTurnos = "WHERE t.id = ?"
            argsTurnos = arrayOf(turnoIdFiltro.toString())
            whereVentas = "WHERE v.turno_id = ?"
            argsVentas = arrayOf(turnoIdFiltro.toString())
            whereGastos = "WHERE g.turno_id = ?"
            argsGastos = arrayOf(turnoIdFiltro.toString())
        } else {
            whereTurnos = "WHERE date(t.fecha_apertura) BETWEEN ? AND ?"
            argsTurnos = arrayOf(fIni, fFin)
            whereVentas = "WHERE (v.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) BETWEEN ? AND ?) OR (date(v.fecha) BETWEEN ? AND ? AND (v.turno_id IS NULL OR v.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) BETWEEN ? AND ?))))"
            argsVentas = arrayOf(fIni, fFin, fIni, fFin, fIni, fFin)
            whereGastos = "WHERE (g.turno_id IN (SELECT id FROM turnos WHERE date(fecha_apertura) BETWEEN ? AND ?) OR (date(g.fecha) BETWEEN ? AND ? AND (g.turno_id IS NULL OR g.turno_id NOT IN (SELECT id FROM turnos WHERE date(fecha_apertura) BETWEEN ? AND ?))))"
            argsGastos = arrayOf(fIni, fFin, fIni, fFin, fIni, fFin)
        }

        // 2. Turnos
        val arrTurnos = JSONArray()
        var montoAperturaTotal = 0.0
        var efectivoContadoTotal = 0.0
        var hayTurnosAbiertos = false
        val curT = db.rawQuery(
            """
            SELECT t.id, t.fecha_apertura, t.fecha_cierre, t.monto_apertura, t.efectivo_contado, t.estado, u.nombre as cajero
            FROM turnos t JOIN usuarios u ON t.usuario_id = u.id
            $whereTurnos ORDER BY t.id ASC
            """.trimIndent(),
            argsTurnos
        )
        while (curT.moveToNext()) {
            val estadoTurno = curT.getString(5)
            if (estadoTurno == "ABIERTO") {
                hayTurnosAbiertos = true
            }
            val tObj = JSONObject().apply {
                put("id", curT.getLong(0))
                put("fechaApertura", curT.getString(1))
                put("fechaCierre", curT.getString(2) ?: "En curso")
                put("montoApertura", curT.getDouble(3))
                put("efectivoContado", if (curT.isNull(4)) JSONObject.NULL else curT.getDouble(4))
                put("estado", estadoTurno)
                put("cajero", curT.getString(6))
            }
            montoAperturaTotal += curT.getDouble(3)
            if (!curT.isNull(4)) {
                efectivoContadoTotal += curT.getDouble(4)
            }
            arrTurnos.put(tObj)
        }
        curT.close()
        res.put("turnos", arrTurnos)
        res.put("hayTurnosAbiertos", hayTurnosAbiertos)

        // 3. Ventas con folios y artículos
        val arrVentas = JSONArray()
        var vEfectivo = 0.0
        var vTarjeta = 0.0
        var vTransf = 0.0
        var vTotal = 0.0
        var vAnuladas = 0.0
        var cantVentasActivas = 0

        val curV = db.rawQuery(
            """
            SELECT v.id, v.folio, v.turno_id, v.fecha, v.total, v.metodo_pago, v.monto_recibido, v.cambio, v.anulada, u.nombre as cajero, COALESCE(v.ticket_impreso, 0) as ticket_impreso
            FROM ventas v JOIN usuarios u ON v.usuario_id = u.id
            $whereVentas ORDER BY v.folio ASC
            """.trimIndent(),
            argsVentas
        )
        while (curV.moveToNext()) {
            val vId = curV.getLong(0)
            val folio = curV.getLong(1)
            val turnoId = curV.getLong(2)
            val fecha = curV.getString(3)
            val total = curV.getDouble(4)
            val metodo = curV.getString(5)
            val recibido = curV.getDouble(6)
            val cambio = curV.getDouble(7)
            val anulada = curV.getInt(8) == 1
            val cajero = curV.getString(9)
            val ticketImpreso = curV.getInt(10) == 1

            if (!anulada) {
                cantVentasActivas++
                vTotal += total
                when (metodo) {
                    "EFECTIVO" -> vEfectivo += total
                    "TARJETA" -> vTarjeta += total
                    "TRANSFERENCIA" -> vTransf += total
                }
            } else {
                vAnuladas += total
            }

            val arrItems = JSONArray()
            val curDet = db.rawQuery(
                "SELECT nombre_producto, cantidad, precio_unitario, subtotal, notas FROM detalles_venta WHERE venta_id = ? ORDER BY id ASC",
                arrayOf(vId.toString())
            )
            while (curDet.moveToNext()) {
                arrItems.put(JSONObject().apply {
                    put("nombre", curDet.getString(0))
                    put("cantidad", curDet.getInt(1))
                    put("precio", curDet.getDouble(2))
                    put("subtotal", curDet.getDouble(3))
                    put("notas", curDet.getString(4) ?: "")
                })
            }
            curDet.close()

            val vObj = JSONObject().apply {
                put("id", vId)
                put("folio", folio)
                put("turnoId", turnoId)
                put("fecha", fecha)
                put("total", total)
                put("metodoPago", metodo)
                put("montoRecibido", recibido)
                put("cambio", cambio)
                put("anulada", anulada)
                put("cajero", cajero)
                put("ticketImpreso", ticketImpreso)
                put("items", arrItems)
            }
            arrVentas.put(vObj)
        }
        curV.close()
        res.put("ventas", arrVentas)

        // 4. Gastos
        val arrGastos = JSONArray()
        var totalGastos = 0.0
        val curG = db.rawQuery(
            """
            SELECT g.id, g.turno_id, g.motivo, g.monto, g.fecha, u.nombre as cajero
            FROM gastos g JOIN usuarios u ON g.usuario_id = u.id
            $whereGastos ORDER BY g.id ASC
            """.trimIndent(),
            argsGastos
        )
        while (curG.moveToNext()) {
            val monto = curG.getDouble(3)
            totalGastos += monto
            arrGastos.put(JSONObject().apply {
                put("id", curG.getLong(0))
                put("turnoId", curG.getLong(1))
                put("motivo", curG.getString(2))
                put("monto", monto)
                put("fecha", curG.getString(4))
                put("cajero", curG.getString(5))
            })
        }
        curG.close()
        res.put("gastos", arrGastos)

        // 5. Resumen Financiero
        val esperado = montoAperturaTotal + vEfectivo - totalGastos
        val diferencia = if (hayTurnosAbiertos || efectivoContadoTotal <= 0.0) 0.0 else (efectivoContadoTotal - esperado)

        val resFin = JSONObject().apply {
            put("montoAperturaTotal", montoAperturaTotal)
            put("totalVentasEfectivo", vEfectivo)
            put("totalVentasTarjeta", vTarjeta)
            put("totalVentasTransferencia", vTransf)
            put("totalVentas", vTotal)
            put("totalVentasAnuladas", vAnuladas)
            put("totalGastos", totalGastos)
            put("efectivoEsperado", esperado)
            put("efectivoContado", efectivoContadoTotal)
            put("diferencia", diferencia)
            put("cantidadVentas", cantVentasActivas)
            put("hayTurnosAbiertos", hayTurnosAbiertos)
        }
        res.put("resumen", resFin)

        res.put("periodo", JSONObject().apply {
            put("fechaInicio", fIni)
            put("fechaFin", fFin)
            put("turnoId", turnoIdFiltro)
            put("fechaEmision", formatoFecha.format(Date()))
        })

        res.put("exito", true)
        return res.toString()
    }

    @JavascriptInterface
    fun imprimirPdfCorte(htmlContent: String, titulo: String): String {
        val activity = context as? Activity ?: return JSONObject().put("exito", false).put("mensaje", "Contexto inválido").toString()
        activity.runOnUiThread {
            try {
                val tempWebView = WebView(context)
                tempWebView.settings.javaScriptEnabled = false
                tempWebView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                        if (printManager != null) {
                            val printAdapter = tempWebView.createPrintDocumentAdapter(titulo)
                            val printAttributes = PrintAttributes.Builder()
                                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                                .build()
                            printManager.print(titulo, printAdapter, printAttributes)
                        }
                    }
                }
                tempWebView.loadDataWithBaseURL("https://appassets.androidplatform.net/assets/web/", htmlContent, "text/html", "UTF-8", null)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return JSONObject().put("exito", true).put("mensaje", "Abriendo visor de impresión / PDF del sistema...").toString()
    }

    @JavascriptInterface
    fun exportarPdfCorte(htmlContent: String, nombreArchivo: String): String {
        return imprimirPdfCorte(htmlContent, nombreArchivo)
    }

    // ----------------------------------------------------
    // SISTEMA DE ACTIVACIÓN Y LICENCIA POR HARDWARE FINGERPRINT
    // ----------------------------------------------------
    @JavascriptInterface
    fun obtenerEstadoLicencia(): String {
        val respuesta = JSONObject()
        try {
            val estado = GestorLicencia.obtenerEstado(context, dbHelper.readableDatabase)
            respuesta.put("activada", estado.activada)
            respuesta.put("hardwareId", estado.hardwareId)
            respuesta.put("tipo", estado.tipo)
            respuesta.put("fechaExpiracion", estado.fechaExpiracion ?: JSONObject.NULL)
            respuesta.put("mensaje", estado.mensaje)
            respuesta.put("diasRestantes", estado.diasRestantes ?: JSONObject.NULL)
        } catch (e: Exception) {
            val hwid = GestorLicencia.obtenerHardwareId(context)
            respuesta.put("activada", false)
            respuesta.put("hardwareId", hwid)
            respuesta.put("tipo", "ERROR")
            respuesta.put("fechaExpiracion", JSONObject.NULL)
            respuesta.put("mensaje", "Error al verificar licencia: ${e.message}")
        }
        return respuesta.toString()
    }

    @JavascriptInterface
    fun obtenerHardwareId(): String {
        return GestorLicencia.obtenerHardwareId(context)
    }

    @JavascriptInterface
    fun activarLicencia(clave: String): String {
        val respuesta = JSONObject()
        try {
            val (exito, mensaje) = GestorLicencia.activar(context, dbHelper.writableDatabase, clave)
            respuesta.put("exito", exito)
            respuesta.put("mensaje", mensaje)
            if (exito) {
                val estado = GestorLicencia.obtenerEstado(context, dbHelper.readableDatabase)
                respuesta.put("tipo", estado.tipo)
                respuesta.put("fechaExpiracion", estado.fechaExpiracion ?: JSONObject.NULL)
                respuesta.put("diasRestantes", estado.diasRestantes ?: JSONObject.NULL)
            }
        } catch (e: Exception) {
            respuesta.put("exito", false)
            respuesta.put("mensaje", "Error en proceso de activación: ${e.message}")
        }
        return respuesta.toString()
    }

    @JavascriptInterface
    fun desactivarLicencia(): String {
        val respuesta = JSONObject()
        try {
            val exito = GestorLicencia.desactivar(dbHelper.writableDatabase)
            respuesta.put("exito", exito)
            respuesta.put("mensaje", if (exito) "Licencia desactivada correctamente." else "No se pudo desactivar la licencia.")
        } catch (e: Exception) {
            respuesta.put("exito", false)
            respuesta.put("mensaje", "Error: ${e.message}")
        }
        return respuesta.toString()
    }

    /**
     * Reinicia la base de datos eliminando todas las ventas, detalles, gastos,
     * turnos, cortes y catálogo de productos, dejando el sistema en cero para
     * arrancar operación limpia. Preserva la configuración del negocio y la licencia.
     */
    @JavascriptInterface
    fun reiniciarBaseDatosCompleta(): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Acceso denegado: solo Administradores pueden reiniciar la base de datos.").toString()
        }

        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            // 1. Eliminar datos operativos y productos
            db.execSQL("DELETE FROM detalles_venta")
            db.execSQL("DELETE FROM ventas")
            db.execSQL("DELETE FROM gastos")
            db.execSQL("DELETE FROM cortes")
            db.execSQL("DELETE FROM turnos")
            db.execSQL("DELETE FROM productos")

            // 2. Resetear autoincrementables
            db.execSQL("DELETE FROM sqlite_sequence WHERE name IN ('detalles_venta', 'ventas', 'gastos', 'cortes', 'turnos', 'productos')")

            // 3. Mantener usuarios base
            val cursor = db.rawQuery("SELECT COUNT(*) FROM usuarios WHERE rol = 'ADMINISTRADOR'", null)
            var adminCount = 0
            if (cursor.moveToFirst()) adminCount = cursor.getInt(0)
            cursor.close()

            if (adminCount == 0) {
                val hashAdmin = com.rosticeria.pos.seguridad.GestorSeguridad.generarHashPin("1234")
                db.execSQL("INSERT INTO usuarios (nombre, pin_hash, rol, activo) VALUES ('Administrador', '$hashAdmin', 'ADMINISTRADOR', 1)")
            }

            db.setTransactionSuccessful()
            res.put("exito", true)
            res.put("mensaje", "Base de datos reiniciada desde cero. Se eliminaron ventas, cortes, turnos y catálogo de productos.")
        } catch (e: Exception) {
            res.put("exito", false)
            res.put("mensaje", "Error al reiniciar la base de datos: ${e.message}")
        } finally {
            db.endTransaction()
        }
        return res.toString()
    }

    /**
     * Devuelve la lista de categorías activas registradas con su conteo de productos asignados.
     */
    @JavascriptInterface
    fun obtenerCategorias(): String {
        val lista = JSONArray()
        val dbW = dbHelper.writableDatabase
        try {
            // Asegurar tabla si no existe
            dbW.execSQL("CREATE TABLE IF NOT EXISTS categorias (id INTEGER PRIMARY KEY AUTOINCREMENT, nombre TEXT NOT NULL UNIQUE, icono TEXT DEFAULT '', activo INTEGER NOT NULL DEFAULT 1)")
            try {
                dbW.execSQL("UPDATE categorias SET icono = ''")
            } catch (_: Exception) {}

            // 1. Asegurar categorías base de pastelería
            val categoriasBase = listOf(
                Pair("Pasteles", ""),
                Pair("Rebanadas", ""),
                Pair("Tartas y Pays", ""),
                Pair("Postres", ""),
                Pair("Panadería", ""),
                Pair("Cafetería", "")
            )
            for (cat in categoriasBase) {
                val curC = dbW.rawQuery("SELECT id, activo FROM categorias WHERE LOWER(nombre) = LOWER(?)", arrayOf(cat.first))
                if (curC.moveToFirst()) {
                    val cid = curC.getLong(0)
                    val cAct = curC.getInt(1)
                    if (cAct == 0) {
                        val cv = ContentValues().apply { put("activo", 1) }
                        dbW.update("categorias", cv, "id = ?", arrayOf(cid.toString()))
                    }
                } else {
                    val cv = ContentValues().apply {
                        put("nombre", cat.first)
                        put("icono", "")
                        put("activo", 1)
                    }
                    dbW.insert("categorias", null, cv)
                }
                curC.close()
            }

            // 2. Asegurar categorías presentes en productos activos
            val curProdCats = dbW.rawQuery("SELECT DISTINCT categoria FROM productos WHERE (activo IS NULL OR activo = 1) AND categoria IS NOT NULL AND TRIM(categoria) != ''", null)
            while (curProdCats.moveToNext()) {
                val nomProdCat = curProdCats.getString(0).trim()
                val curC = dbW.rawQuery("SELECT id, activo FROM categorias WHERE LOWER(nombre) = LOWER(?)", arrayOf(nomProdCat))
                if (curC.moveToFirst()) {
                    val cid = curC.getLong(0)
                    val cAct = curC.getInt(1)
                    if (cAct == 0) {
                        val cv = ContentValues().apply { put("activo", 1) }
                        dbW.update("categorias", cv, "id = ?", arrayOf(cid.toString()))
                    }
                } else {
                    val cv = ContentValues().apply {
                        put("nombre", nomProdCat)
                        put("icono", "")
                        put("activo", 1)
                    }
                    dbW.insert("categorias", null, cv)
                }
                curC.close()
            }
            curProdCats.close()

            val cursor = dbW.rawQuery(
                """
                SELECT c.id, c.nombre, c.icono, COUNT(p.id) as total_productos
                FROM categorias c
                LEFT JOIN productos p ON LOWER(p.categoria) = LOWER(c.nombre) AND (p.activo IS NULL OR p.activo = 1)
                WHERE (c.activo IS NULL OR c.activo = 1)
                GROUP BY c.id, c.nombre, c.icono
                ORDER BY c.id ASC
                """.trimIndent(),
                null
            )
            while (cursor.moveToNext()) {
                val item = JSONObject().apply {
                    put("id", cursor.getLong(0))
                    put("nombre", cursor.getString(1))
                    put("icono", "")
                    put("totalProductos", cursor.getInt(3))
                }
                lista.put(item)
            }
            cursor.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return lista.toString()
    }

    /**
     * Crea una nueva categoría en el catálogo del sistema.
     */
    @JavascriptInterface
    fun crearCategoria(nombre: String, icono: String): String {
        val res = JSONObject()
        val nomLimpio = nombre.trim()
        if (nomLimpio.isBlank()) {
            return res.put("exito", false).put("mensaje", "El nombre de la categoría no puede estar vacío.").toString()
        }
        val ico = ""
        val db = dbHelper.writableDatabase
        try {
            val cursor = db.rawQuery("SELECT id, activo FROM categorias WHERE LOWER(nombre) = LOWER(?)", arrayOf(nomLimpio))
            if (cursor.moveToFirst()) {
                val idExistente = cursor.getLong(0)
                val activoExistente = cursor.getInt(1)
                cursor.close()
                if (activoExistente == 1) {
                    return res.put("exito", false).put("mensaje", "Ya existe una categoría con el nombre \"$nomLimpio\".").toString()
                } else {
                    // Si estaba inactiva, reactivarla y actualizar su icono
                    val cv = ContentValues().apply {
                        put("icono", "")
                        put("activo", 1)
                    }
                    db.update("categorias", cv, "id = ?", arrayOf(idExistente.toString()))
                    return res.put("exito", true).put("mensaje", "Categoría \"$nomLimpio\" reactivada exitosamente.").put("id", idExistente).toString()
                }
            }
            cursor.close()

            val cv = ContentValues().apply {
                put("nombre", nomLimpio)
                put("icono", "")
                put("activo", 1)
            }
            val id = db.insert("categorias", null, cv)
            if (id > 0) {
                res.put("exito", true).put("mensaje", "Categoría \"$nomLimpio\" creada exitosamente.").put("id", id)
            } else {
                res.put("exito", false).put("mensaje", "No se pudo registrar la categoría.")
            }
        } catch (e: Exception) {
            res.put("exito", false).put("mensaje", "Error al crear categoría: ${e.message}")
        }
        return res.toString()
    }

    /**
     * Elimina una categoría si no tiene productos asignados.
     */
    @JavascriptInterface
    fun eliminarCategoria(id: Long): String {
        val res = JSONObject()
        if (usuarioActualRol != "ADMINISTRADOR") {
            return res.put("exito", false).put("mensaje", "Solo administradores pueden eliminar categorías.").toString()
        }
        val db = dbHelper.writableDatabase
        try {
            val curCat = db.rawQuery("SELECT nombre FROM categorias WHERE id = ?", arrayOf(id.toString()))
            if (!curCat.moveToFirst()) {
                curCat.close()
                return res.put("exito", false).put("mensaje", "Categoría no encontrada.").toString()
            }
            val nomCat = curCat.getString(0)
            curCat.close()

            val curProd = db.rawQuery("SELECT COUNT(*) FROM productos WHERE LOWER(categoria) = LOWER(?) AND (activo IS NULL OR activo = 1)", arrayOf(nomCat))
            var prodsCount = 0
            if (curProd.moveToFirst()) prodsCount = curProd.getInt(0)
            curProd.close()

            if (prodsCount > 0) {
                return res.put("exito", false).put("mensaje", "No se puede eliminar la categoría \"$nomCat\" porque tiene $prodsCount producto(s) asignado(s). Primero elimine o cambie de categoría sus productos.").toString()
            }

            db.delete("categorias", "id = ?", arrayOf(id.toString()))
            res.put("exito", true).put("mensaje", "Categoría \"$nomCat\" eliminada correctamente.")
        } catch (e: Exception) {
            res.put("exito", false).put("mensaje", "Error al eliminar categoría: ${e.message}")
        }
        return res.toString()
    }

    /**
     * Actualiza el nombre e icono de una categoría existente y sincroniza sus productos.
     */
    @JavascriptInterface
    fun actualizarCategoria(id: Long, nuevoNombre: String, nuevoIcono: String): String {
        val res = JSONObject()
        val nomLimpio = nuevoNombre.trim()
        if (nomLimpio.isBlank()) {
            return res.put("exito", false).put("mensaje", "El nombre de la categoría no puede estar vacío.").toString()
        }
        val db = dbHelper.writableDatabase
        try {
            val curCat = db.rawQuery("SELECT nombre FROM categorias WHERE id = ?", arrayOf(id.toString()))
            if (!curCat.moveToFirst()) {
                curCat.close()
                return res.put("exito", false).put("mensaje", "Categoría no encontrada.").toString()
            }
            val viejoNombre = curCat.getString(0)
            curCat.close()

            val cv = ContentValues().apply {
                put("nombre", nomLimpio)
                put("icono", if (nuevoIcono.trim().isBlank()) "🏷️" else nuevoIcono.trim())
            }
            db.update("categorias", cv, "id = ?", arrayOf(id.toString()))

            if (!viejoNombre.equals(nomLimpio, ignoreCase = true)) {
                val cvProd = ContentValues().apply {
                    put("categoria", nomLimpio)
                }
                db.update("productos", cvProd, "LOWER(categoria) = LOWER(?)", arrayOf(viejoNombre))
            }

            res.put("exito", true).put("mensaje", "Categoría actualizada correctamente.")
        } catch (e: Exception) {
            res.put("exito", false).put("mensaje", "Error al actualizar categoría: ${e.message}")
        }
        return res.toString()
    }

    /**
     * Restaura los productos de muestra en el catálogo (usado para regresar al estado previo si se solicita).
     */
    @JavascriptInterface
    fun restaurarProductosBase(): String {
        val res = JSONObject()
        val db = dbHelper.writableDatabase
        try {
            val check = db.rawQuery("SELECT COUNT(*) FROM productos WHERE (activo IS NULL OR activo = 1)", null)
            var count = 0
            if (check.moveToFirst()) count = check.getInt(0)
            check.close()
            if (count == 0) {
                val productos = listOf(
                    Triple("Pastel Tres Leches Frutos Rojos", "Pasteles", 340.0),
                    Triple("Pastel Chocolate Trufado Supremo", "Pasteles", 380.0),
                    Triple("Pastel Zanahoria & Nuez con Betún", "Pasteles", 320.0),
                    Triple("Rebanada Cheesecake Fresa", "Rebanadas", 68.0),
                    Triple("Rebanada Red Velvet Clásica", "Rebanadas", 65.0),
                    Triple("Rebanada Ópera Francesa", "Rebanadas", 72.0),
                    Triple("Tarta Artesanal Frutas Frescas", "Tartas y Pays", 290.0),
                    Triple("Pay de Limón Merengado", "Tartas y Pays", 260.0),
                    Triple("Pay de Queso con Zarzamora", "Tartas y Pays", 270.0),
                    Triple("Cupcake Gourmet Vainilla y Fresa", "Postres", 38.0),
                    Triple("Caja de Macarons Surtidos (6 pzas)", "Postres", 145.0),
                    Triple("Flan Napolitano Casero", "Postres", 45.0),
                    Triple("Croissant Mantequilla Almendrado", "Panadería", 42.0),
                    Triple("Rol de Canela con Glaseado Crema", "Panadería", 45.0),
                    Triple("Concha Artesanal Vainilla / Chocolate", "Panadería", 22.0),
                    Triple("Café Capuchino Vainilla (12 oz)", "Cafetería", 55.0),
                    Triple("Café Americano Gourmet (12 oz)", "Cafetería", 36.0),
                    Triple("Frappé Moka & Chantilly", "Cafetería", 68.0)
                )
                for (p in productos) {
                    val cv = ContentValues().apply {
                        put("nombre", p.first)
                        put("categoria", p.second)
                        put("precio", p.third)
                        put("disponible", 1)
                        put("modificadores", "[]")
                        put("activo", 1)
                    }
                    db.insert("productos", null, cv)
                }
                res.put("exito", true).put("mensaje", "Productos base restaurados exitosamente.")
            } else {
                res.put("exito", true).put("mensaje", "El catálogo ya cuenta con productos activos.")
            }
        } catch (e: Exception) {
            res.put("exito", false).put("mensaje", "Error al restaurar productos: ${e.message}")
        }
        return res.toString()
    }
}
