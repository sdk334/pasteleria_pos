package com.rosticeria.pos.datos

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.rosticeria.pos.seguridad.GestorSeguridad

class BaseDatosHelper(context: Context) : SQLiteOpenHelper(context, NOMBRE_BD, null, VERSION_BD) {

    companion object {
        private const val NOMBRE_BD = "rosticeria_pos.db"
        private const val VERSION_BD = 1
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Tablas principales del sistema POS
        db.execSQL("""
            CREATE TABLE usuarios (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL,
                pin_hash TEXT NOT NULL,
                rol TEXT NOT NULL CHECK(rol IN ('CAJERO', 'ADMINISTRADOR')),
                activo INTEGER NOT NULL DEFAULT 1
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE productos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL,
                categoria TEXT NOT NULL,
                precio REAL NOT NULL,
                disponible INTEGER NOT NULL DEFAULT 1,
                modificadores TEXT DEFAULT '[]',
                activo INTEGER NOT NULL DEFAULT 1
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE turnos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                usuario_id INTEGER NOT NULL,
                fecha_apertura TEXT NOT NULL,
                fecha_cierre TEXT,
                monto_apertura REAL NOT NULL,
                efectivo_contado REAL,
                estado TEXT NOT NULL CHECK(estado IN ('ABIERTO', 'CERRADO')),
                FOREIGN KEY(usuario_id) REFERENCES usuarios(id)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE ventas (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                folio INTEGER NOT NULL UNIQUE,
                turno_id INTEGER NOT NULL,
                usuario_id INTEGER NOT NULL,
                fecha TEXT NOT NULL,
                total REAL NOT NULL,
                metodo_pago TEXT NOT NULL CHECK(metodo_pago IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
                monto_recibido REAL,
                cambio REAL,
                anulada INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(turno_id) REFERENCES turnos(id),
                FOREIGN KEY(usuario_id) REFERENCES usuarios(id)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE detalles_venta (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                venta_id INTEGER NOT NULL,
                producto_id INTEGER NOT NULL,
                nombre_producto TEXT NOT NULL,
                cantidad INTEGER NOT NULL,
                precio_unitario REAL NOT NULL,
                subtotal REAL NOT NULL,
                notas TEXT,
                FOREIGN KEY(venta_id) REFERENCES ventas(id),
                FOREIGN KEY(producto_id) REFERENCES productos(id)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE gastos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                turno_id INTEGER NOT NULL,
                usuario_id INTEGER NOT NULL,
                motivo TEXT NOT NULL,
                monto REAL NOT NULL,
                fecha TEXT NOT NULL,
                modificado_por_admin INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(turno_id) REFERENCES turnos(id),
                FOREIGN KEY(usuario_id) REFERENCES usuarios(id)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE cortes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                turno_id INTEGER UNIQUE,
                total_ventas_efectivo REAL NOT NULL,
                total_ventas_tarjeta REAL NOT NULL,
                total_ventas_transferencia REAL NOT NULL,
                total_gastos REAL NOT NULL,
                efectivo_esperado REAL NOT NULL,
                efectivo_contado REAL NOT NULL,
                diferencia REAL NOT NULL,
                generado_en TEXT NOT NULL,
                generado_por_usuario_id INTEGER NOT NULL,
                FOREIGN KEY(turno_id) REFERENCES turnos(id)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE configuracion (
                clave TEXT PRIMARY KEY,
                valor TEXT NOT NULL
            )
        """.trimIndent())

        // Datos iniciales de arranque
        insertarDatosSemilla(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // En futuras versiones de esquema
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        try {
            val cursor = db.rawQuery("SELECT COUNT(*) FROM usuarios", null)
            var count = 0
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0)
            }
            cursor.close()
            if (count == 0) {
                insertarDatosSemilla(db)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Migración automática: asegurar columna activo en tabla productos
        try {
            db.execSQL("ALTER TABLE productos ADD COLUMN activo INTEGER NOT NULL DEFAULT 1")
        } catch (e: Exception) {
            // Ya existe la columna
        }
    }

    private fun insertarDatosSemilla(db: SQLiteDatabase) {
        // 1. Usuarios predeterminados (RNF-16: PIN hasheado)
        val hashAdmin = GestorSeguridad.generarHashPin("1234")
        val hashCajero = GestorSeguridad.generarHashPin("0000")

        db.execSQL("INSERT INTO usuarios (nombre, pin_hash, rol, activo) VALUES ('Administrador', '$hashAdmin', 'ADMINISTRADOR', 1)")
        db.execSQL("INSERT INTO usuarios (nombre, pin_hash, rol, activo) VALUES ('Cajero Principal', '$hashCajero', 'CAJERO', 1)")

        // 2. Catálogo inicial de Rosticería (RF-01, RF-02, RF-04, RF-05)
        val productos = listOf(
            Triple("Pollo Entero Rosticero", "Pollos", 195.0),
            Triple("Medio Pollo Rosticero", "Pollos", 105.0),
            Triple("Cuarto de Pollo", "Pollos", 60.0),
            Triple("Paquete Familiar (2 Pollos + Guarniciones)", "Combos", 440.0),
            Triple("Combo Individual (Medio Pollo + Papas Cambray)", "Combos", 145.0),
            Triple("Papas Cambray con Cebollitas", "Complementos", 45.0),
            Triple("Arroz Rojo Casero (1/2 Litro)", "Complementos", 35.0),
            Triple("Frijoles Charros (1/2 Litro)", "Complementos", 40.0),
            Triple("Espagueti a la Crema (1/2 Litro)", "Complementos", 35.0),
            Triple("Orden de Tortillas (1/2 Kg)", "Complementos", 16.0),
            Triple("Salsa Especial Habanero", "Salsas", 20.0),
            Triple("Salsa Verde Asada", "Salsas", 20.0),
            Triple("Refresco 600 ml", "Bebidas", 25.0),
            Triple("Refresco 2 Litros", "Bebidas", 45.0),
            Triple("Agua Fresca Horchata 1L", "Bebidas", 35.0),
            Triple("Agua Fresca Jamaica 1L", "Bebidas", 35.0)
        )

        for (p in productos) {
            val cv = ContentValues().apply {
                put("nombre", p.first)
                put("categoria", p.second)
                put("precio", p.third)
                put("disponible", 1)
                put("modificadores", "[]")
            }
            db.insert("productos", null, cv)
        }

        // 3. Configuración predeterminada (RF-32, RF-46)
        val configs = mapOf(
            "negocio_nombre" to "ROSTICERÍA LA DORADITA",
            "negocio_direccion" to "Av. Hidalgo #104, Col. Centro",
            "negocio_telefono" to "Tel: 555-432-8765",
            "negocio_mensaje" to "¡Gracias por su compra! Vuelva pronto",
            "impresora_tipo" to "BLUETOOTH",
            "impresora_mac" to "",
            "impresora_ip" to "192.168.1.200",
            "impresora_puerto" to "9100",
            "impresora_ancho" to "58"
        )

        for ((k, v) in configs) {
            val cv = ContentValues().apply {
                put("clave", k)
                put("valor", v)
            }
            db.insert("configuracion", null, cv)
        }
    }
}
