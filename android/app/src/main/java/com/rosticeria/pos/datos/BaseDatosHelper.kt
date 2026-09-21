package com.rosticeria.pos.datos

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.rosticeria.pos.seguridad.GestorSeguridad

class BaseDatosHelper(context: Context) : SQLiteOpenHelper(context, NOMBRE_BD, null, VERSION_BD) {

    companion object {
        private const val NOMBRE_BD = "pasteleria_pos.db"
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
            CREATE TABLE IF NOT EXISTS categorias (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL UNIQUE,
                icono TEXT DEFAULT '',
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
                ticket_impreso INTEGER NOT NULL DEFAULT 0,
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

        // Módulo de Pedidos y Apartados para Pastelería
        db.execSQL("""
            CREATE TABLE pedidos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                folio INTEGER UNIQUE,
                cliente_nombre TEXT NOT NULL,
                cliente_telefono TEXT,
                fecha_creacion TEXT NOT NULL,
                fecha_entrega TEXT NOT NULL,
                notas TEXT,
                total REAL NOT NULL,
                anticipo_acumulado REAL NOT NULL DEFAULT 0,
                saldo_pendiente REAL NOT NULL,
                estado TEXT NOT NULL DEFAULT 'PENDIENTE' CHECK(estado IN ('PENDIENTE', 'LISTO', 'LIQUIDADO', 'ENTREGADO', 'CANCELADO')),
                usuario_id INTEGER NOT NULL,
                turno_creacion_id INTEGER,
                fecha_entrega_real TEXT,
                ticket_impreso INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(usuario_id) REFERENCES usuarios(id),
                FOREIGN KEY(turno_creacion_id) REFERENCES turnos(id)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE detalles_pedido (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                pedido_id INTEGER NOT NULL,
                producto_id INTEGER NOT NULL,
                nombre_producto TEXT NOT NULL,
                cantidad INTEGER NOT NULL,
                precio_unitario REAL NOT NULL,
                subtotal REAL NOT NULL,
                notas TEXT,
                FOREIGN KEY(pedido_id) REFERENCES pedidos(id) ON DELETE CASCADE
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE pagos_pedido (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                pedido_id INTEGER NOT NULL,
                turno_id INTEGER NOT NULL,
                usuario_id INTEGER NOT NULL,
                fecha TEXT NOT NULL,
                monto REAL NOT NULL,
                metodo_pago TEXT NOT NULL CHECK(metodo_pago IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
                tipo_pago TEXT NOT NULL DEFAULT 'ANTICIPO' CHECK(tipo_pago IN ('ANTICIPO', 'ABONO', 'LIQUIDACION')),
                notas TEXT,
                FOREIGN KEY(pedido_id) REFERENCES pedidos(id) ON DELETE CASCADE,
                FOREIGN KEY(turno_id) REFERENCES turnos(id),
                FOREIGN KEY(usuario_id) REFERENCES usuarios(id)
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

        // Migración automática: asegurar columna activo en tabla productos y tabla categorias
        try {
            db.execSQL("ALTER TABLE productos ADD COLUMN activo INTEGER NOT NULL DEFAULT 1")
        } catch (e: Exception) {
            // Ya existe la columna
        }
        try {
            db.execSQL("ALTER TABLE ventas ADD COLUMN ticket_impreso INTEGER NOT NULL DEFAULT 0")
        } catch (e: Exception) {
            // Ya existe la columna
        }
        try {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS categorias (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    nombre TEXT NOT NULL UNIQUE,
                    icono TEXT DEFAULT '',
                    activo INTEGER NOT NULL DEFAULT 1
                )
            """.trimIndent())
            db.execSQL("UPDATE categorias SET icono = ''")

            // Asegurar categorías base de pastelería
            val categoriasPasteleria = listOf("Pasteles", "Rebanadas", "Tartas y Pays", "Postres", "Panadería", "Cafetería")
            for (cat in categoriasPasteleria) {
                val cv = ContentValues().apply {
                    put("nombre", cat)
                    put("icono", "")
                    put("activo", 1)
                }
                db.insertWithOnConflict("categorias", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }

            // Desactivar categorías de rosticería obsoletas si existieran
            db.execSQL("UPDATE categorias SET activo = 0 WHERE nombre IN ('Pollos', 'Combos', 'Complementos', 'Salsas')")
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Asegurar tablas del módulo de Pedidos y Apartados de Pastelería
        try {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS pedidos (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    folio INTEGER UNIQUE,
                    cliente_nombre TEXT NOT NULL,
                    cliente_telefono TEXT,
                    fecha_creacion TEXT NOT NULL,
                    fecha_entrega TEXT NOT NULL,
                    notas TEXT,
                    total REAL NOT NULL,
                    anticipo_acumulado REAL NOT NULL DEFAULT 0,
                    saldo_pendiente REAL NOT NULL,
                    estado TEXT NOT NULL DEFAULT 'PENDIENTE' CHECK(estado IN ('PENDIENTE', 'LISTO', 'LIQUIDADO', 'ENTREGADO', 'CANCELADO')),
                    usuario_id INTEGER NOT NULL,
                    turno_creacion_id INTEGER,
                    fecha_entrega_real TEXT,
                    ticket_impreso INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY(usuario_id) REFERENCES usuarios(id),
                    FOREIGN KEY(turno_creacion_id) REFERENCES turnos(id)
                )
            """.trimIndent())

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS detalles_pedido (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    pedido_id INTEGER NOT NULL,
                    producto_id INTEGER NOT NULL,
                    nombre_producto TEXT NOT NULL,
                    cantidad INTEGER NOT NULL,
                    precio_unitario REAL NOT NULL,
                    subtotal REAL NOT NULL,
                    notas TEXT,
                    FOREIGN KEY(pedido_id) REFERENCES pedidos(id) ON DELETE CASCADE
                )
            """.trimIndent())

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS pagos_pedido (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    pedido_id INTEGER NOT NULL,
                    turno_id INTEGER NOT NULL,
                    usuario_id INTEGER NOT NULL,
                    fecha TEXT NOT NULL,
                    monto REAL NOT NULL,
                    metodo_pago TEXT NOT NULL CHECK(metodo_pago IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
                    tipo_pago TEXT NOT NULL DEFAULT 'ANTICIPO' CHECK(tipo_pago IN ('ANTICIPO', 'ABONO', 'LIQUIDACION')),
                    notas TEXT,
                    FOREIGN KEY(pedido_id) REFERENCES pedidos(id) ON DELETE CASCADE,
                    FOREIGN KEY(turno_id) REFERENCES turnos(id),
                    FOREIGN KEY(usuario_id) REFERENCES usuarios(id)
                )
            """.trimIndent())
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Si no hay productos registrados, sembrar productos de muestra de pastelería
        try {
            val cursorProd = db.rawQuery("SELECT COUNT(*) FROM productos WHERE activo = 1", null)
            var cantProd = 0
            if (cursorProd.moveToFirst()) {
                cantProd = cursorProd.getInt(0)
            }
            cursorProd.close()
            if (cantProd == 0) {
                val productosSemilla = listOf(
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
                for (prod in productosSemilla) {
                    val cv = ContentValues().apply {
                        put("nombre", prod.first)
                        put("categoria", prod.second)
                        put("precio", prod.third)
                        put("disponible", 1)
                        put("modificadores", "[]")
                        put("activo", 1)
                    }
                    db.insert("productos", null, cv)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun insertarDatosSemilla(db: SQLiteDatabase) {
        // 1. Usuarios predeterminados (RNF-16: PIN hasheado)
        val hashAdmin = GestorSeguridad.generarHashPin("1234")
        val hashCajero = GestorSeguridad.generarHashPin("0000")

        db.execSQL("INSERT INTO usuarios (nombre, pin_hash, rol, activo) VALUES ('Administrador', '$hashAdmin', 'ADMINISTRADOR', 1)")
        db.execSQL("INSERT INTO usuarios (nombre, pin_hash, rol, activo) VALUES ('Cajero Principal', '$hashCajero', 'CAJERO', 1)")

        // 2. Categorías predeterminadas de pastelería
        val categoriasBase = listOf(
            Pair("Pasteles", ""),
            Pair("Rebanadas", ""),
            Pair("Tartas y Pays", ""),
            Pair("Postres", ""),
            Pair("Panadería", ""),
            Pair("Cafetería", "")
        )
        for (cat in categoriasBase) {
            val cv = ContentValues().apply {
                put("nombre", cat.first)
                put("icono", cat.second)
                put("activo", 1)
            }
            db.insertWithOnConflict("categorias", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }

        // 3. Productos iniciales de pastelería
        val productosSemilla = listOf(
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
        for (prod in productosSemilla) {
            val cv = ContentValues().apply {
                put("nombre", prod.first)
                put("categoria", prod.second)
                put("precio", prod.third)
                put("disponible", 1)
                put("modificadores", "[]")
                put("activo", 1)
            }
            db.insert("productos", null, cv)
        }

        // 4. Configuración predeterminada (RF-32, RF-46)
        val configs = mapOf(
            "negocio_nombre" to "PASTELERÍA DULCE ARTE",
            "negocio_direccion" to "Av. Hidalgo #104, Col. Centro",
            "negocio_telefono" to "Tel: 555-432-8765",
            "negocio_mensaje" to "¡Gracias por endulzar su día con nosotros! Vuelva pronto",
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
