package com.rosticeria.pos.seguridad

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Gestor de licenciamiento criptográfico offline basado en Hardware Fingerprint.
 * Utiliza HMAC-SHA256 simétrico para validar licencias perpetuas y temporales
 * directamente en la tableta sin necesidad de conexión a internet.
 */
object GestorLicencia {

    // Clave secreta maestra compartida con el activador web independiente
    private const val MASTER_SECRET_KEY = "ROSTICERIA_POS_MASTER_KEY_2026_SECURE_V1"

    data class EstadoLicencia(
        val activada: Boolean,
        val hardwareId: String,
        val tipo: String,
        val fechaExpiracion: String?,
        val mensaje: String,
        val diasRestantes: Long? = null
    )

    data class ResultadoValidacion(
        val valida: Boolean,
        val tipo: String = "",
        val fechaExpiracion: String? = null,
        val mensaje: String = "",
        val diasRestantes: Long? = null
    )

    /**
     * Genera la huella única de hardware (Hardware Fingerprint) para el dispositivo.
     * Formato resultante: RPOS-XXXX-XXXX-XXXX-XXXX (16 hex chars agrupados en 4).
     */
    @SuppressLint("HardwareIds")
    fun obtenerHardwareId(context: Context): String {
        return try {
            val androidId = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID
            ) ?: "UNKNOWN_DEVICE"

            val rawData = StringBuilder().apply {
                append(androidId)
                append("|").append(Build.BRAND ?: "")
                append("|").append(Build.MANUFACTURER ?: "")
                append("|").append(Build.MODEL ?: "")
                append("|").append(Build.HARDWARE ?: "")
                append("|").append(Build.DEVICE ?: "")
                append("|").append(Build.BOARD ?: "")
                append("|").append(Build.PRODUCT ?: "")
            }.toString()

            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(rawData.toByteArray(Charsets.UTF_8))
            val hexCompleto = hashBytes.joinToString("") { "%02X".format(it) }

            // Tomar los primeros 16 caracteres hexadecimales
            val parte16 = hexCompleto.substring(0, 16)
            val b1 = parte16.substring(0, 4)
            val b2 = parte16.substring(4, 8)
            val b3 = parte16.substring(8, 12)
            val b4 = parte16.substring(12, 16)

            "PPOS-$b1-$b2-$b3-$b4"
        } catch (e: Exception) {
            "PPOS-0000-0000-0000-0000"
        }
    }

    /**
     * Valida criptográficamente un código de activación contra un Hardware ID.
     */
    fun validarClave(clave: String, hardwareIdEsperado: String): ResultadoValidacion {
        val claveLimpia = clave.trim().uppercase()
        val partes = claveLimpia.split("-")

        if (partes.size != 6 || (partes[0] != "RPOS" && partes[0] != "PPOS")) {
            return ResultadoValidacion(
                valida = false,
                mensaje = "Formato de código inválido. Debe ser PPOS-[TIPO/FECHA]-XXXX-XXXX-XXXX-XXXX."
            )
        }

        val tagTipo = partes[1]
        val firmaIngresada = "${partes[2]}${partes[3]}${partes[4]}${partes[5]}"

        // Reconstruir el payload firmado: [TAG]|[HARDWARE_ID]
        // Soportar firmas generadas tanto con prefijo PPOS- como con RPOS-
        val hwSufijo = hardwareIdEsperado.removePrefix("RPOS-").removePrefix("PPOS-")
        val payloadsPosibles = listOf(
            "$tagTipo|$hardwareIdEsperado",
            "$tagTipo|PPOS-$hwSufijo",
            "$tagTipo|RPOS-$hwSufijo"
        )

        var esValida = false
        for (payload in payloadsPosibles) {
            val firmaCalculada = try {
                val keySpec = SecretKeySpec(MASTER_SECRET_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256")
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(keySpec)
                val hashBytes = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
                val hex = hashBytes.joinToString("") { "%02X".format(it) }
                hex.substring(0, 16)
            } catch (e: Exception) {
                null
            }
            if (firmaCalculada != null && firmaCalculada.equals(firmaIngresada, ignoreCase = true)) {
                esValida = true
                break
            }
        }

        if (!esValida) {
            return ResultadoValidacion(
                valida = false,
                mensaje = "Código no válido para este dispositivo o alterado."
            )
        }

        // Si es perpetua
        if (tagTipo == "PERM") {
            return ResultadoValidacion(
                valida = true,
                tipo = "PERPETUA",
                fechaExpiracion = null,
                mensaje = "Licencia Perpetua autorizada exitosamente."
            )
        }

        // Si es temporal (formato YYYYMMDD)
        return try {
            val sdf = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
            sdf.isLenient = false
            val fechaVencimiento = sdf.parse(tagTipo)
                ?: return ResultadoValidacion(valida = false, mensaje = "Fecha de expiración ilegible.")

            // Ajustar al fin del día de vencimiento (23:59:59)
            val cal = java.util.Calendar.getInstance()
            cal.time = fechaVencimiento
            cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
            cal.set(java.util.Calendar.MINUTE, 59)
            cal.set(java.util.Calendar.SECOND, 59)
            val limiteTimestamp = cal.timeInMillis

            val ahora = System.currentTimeMillis()
            if (ahora > limiteTimestamp) {
                val formatoLegible = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(fechaVencimiento)
                return ResultadoValidacion(
                    valida = false,
                    tipo = "TEMPORAL",
                    fechaExpiracion = formatoLegible,
                    mensaje = "Esta licencia expiró el $formatoLegible. Por favor contacte al administrador."
                )
            }

            val diasRestantes = ((limiteTimestamp - ahora) / (1000 * 60 * 60 * 24)).coerceAtLeast(0)
            val formatoLegible = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(fechaVencimiento)

            ResultadoValidacion(
                valida = true,
                tipo = "TEMPORAL",
                fechaExpiracion = formatoLegible,
                diasRestantes = diasRestantes,
                mensaje = "Licencia temporal válida hasta el $formatoLegible ($diasRestantes días restantes)."
            )
        } catch (e: Exception) {
            ResultadoValidacion(valida = false, mensaje = "Etiqueta de fecha no válida en la clave.")
        }
    }

    /**
     * Consulta el estado de la licencia guardada en la base de datos local SQLite.
     */
    fun obtenerEstado(context: Context, db: SQLiteDatabase): EstadoLicencia {
        val hwid = obtenerHardwareId(context)

        var activa = false
        var clave = ""
        var tipo = ""
        var expiracion: String? = null
        var ultimoReloj = 0L

        try {
            val cursor = db.rawQuery(
                "SELECT clave, valor FROM configuracion WHERE clave LIKE 'licencia_%'",
                null
            )
            while (cursor.moveToNext()) {
                val k = cursor.getString(0)
                val v = cursor.getString(1)
                when (k) {
                    "licencia_activa" -> activa = (v == "1")
                    "licencia_clave" -> clave = v
                    "licencia_tipo" -> tipo = v
                    "licencia_expiracion" -> expiracion = v.ifBlank { null }
                    "licencia_ultimo_reloj" -> ultimoReloj = v.toLongOrNull() ?: 0L
                }
            }
            cursor.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (!activa || clave.isBlank()) {
            return EstadoLicencia(
                activada = false,
                hardwareId = hwid,
                tipo = "SIN_ACTIVAR",
                fechaExpiracion = null,
                mensaje = "El sistema requiere activación por licencia."
            )
        }

        // Anti-tampering de fecha: si el reloj del sistema se retrasó respecto al último registro
        val ahora = System.currentTimeMillis()
        if (ultimoReloj > 0 && ahora < (ultimoReloj - 86400000L)) { // Margen de 24h por zonas horarias
            return EstadoLicencia(
                activada = false,
                hardwareId = hwid,
                tipo = tipo,
                fechaExpiracion = expiracion,
                mensaje = "Inconsistencia en la fecha del sistema detectada. Verifique la hora de la tableta."
            )
        }

        // Actualizar último reloj visto
        actualizarUltimoReloj(db, ahora)

        // Revalidar criptográficamente la clave almacenada con el hardware ID actual
        val validacion = validarClave(clave, hwid)
        if (!validacion.valida) {
            return EstadoLicencia(
                activada = false,
                hardwareId = hwid,
                tipo = tipo,
                fechaExpiracion = expiracion,
                mensaje = validacion.mensaje
            )
        }

        return EstadoLicencia(
            activada = true,
            hardwareId = hwid,
            tipo = validacion.tipo,
            fechaExpiracion = validacion.fechaExpiracion,
            diasRestantes = validacion.diasRestantes,
            mensaje = validacion.mensaje
        )
    }

    /**
     * Guarda la clave de activación en SQLite si es válida.
     */
    fun activar(context: Context, db: SQLiteDatabase, clave: String): Pair<Boolean, String> {
        val hwid = obtenerHardwareId(context)
        val validacion = validarClave(clave, hwid)

        if (!validacion.valida) {
            return Pair(false, validacion.mensaje)
        }

        val formatoHora = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val fechaActivacion = formatoHora.format(Date())

        val configs = mapOf(
            "licencia_activa" to "1",
            "licencia_clave" to clave.trim().uppercase(),
            "licencia_tipo" to validacion.tipo,
            "licencia_expiracion" to (validacion.fechaExpiracion ?: ""),
            "licencia_hwid" to hwid,
            "licencia_fecha_activacion" to fechaActivacion,
            "licencia_ultimo_reloj" to System.currentTimeMillis().toString()
        )

        db.beginTransaction()
        try {
            for ((k, v) in configs) {
                val cv = ContentValues().apply {
                    put("clave", k)
                    put("valor", v)
                }
                db.insertWithOnConflict(
                    "configuracion",
                    null,
                    cv,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            return Pair(false, "Error al guardar la licencia: ${e.message}")
        } finally {
            db.endTransaction()
        }

        return Pair(true, "¡Activación completada con éxito!")
    }

    /**
     * Desactiva la licencia actual en la base de datos (para soporte o cambio de clave).
     */
    fun desactivar(db: SQLiteDatabase): Boolean {
        return try {
            val cv = ContentValues().apply {
                put("clave", "licencia_activa")
                put("valor", "0")
            }
            db.insertWithOnConflict("configuracion", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun actualizarUltimoReloj(db: SQLiteDatabase, timestamp: Long) {
        try {
            val cv = ContentValues().apply {
                put("clave", "licencia_ultimo_reloj")
                put("valor", timestamp.toString())
            }
            db.insertWithOnConflict("configuracion", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            // Ignorar errores no críticos
        }
    }
}
