# Arquitectura y Diseño Técnico — Sistema POS Rosticería
**Plataforma Objetivo:** Tablet Android 14 (Samsung Galaxy Tab A7 Lite SM-T220, 3GB RAM, 800x1340 px)  
**Tecnología:** Híbrida de Ultra-Bajo Consumo — Kotlin Nativo + WebView Vanilla (HTML5, CSS3, JavaScript ES6)  
**Idioma:** Interfaz y código 100% en español  

---

## 1. Justificación Arquitectónica: Por qué Kotlin + HTML/CSS/JS

El requerimiento estipula una tablet de recursos limitados (procesador MediaTek Helio P22T y 2-3 GB de RAM compartida). En este tipo de hardware:
- **Jetpack Compose puro:** Carga un runtime considerable en memoria JVM (120-200 MB de heap) y el recomposition loop genera caídas de frames en procesadores Cortex-A53 bajo interacción continua.
- **Frameworks JS pesados (React/Vue):** Añaden sobrecarga de virtual DOM, hidratación y miles de nodos redundantes en memoria.
- **Solución implementada:** **WebView nativo acelerado por GPU** alojando una interfaz **Vanilla ES6** sin dependencias externas, combinada con un backend en **Kotlin nativo** conectado por `@JavascriptInterface`.
  - **Uso de RAM:** ~35-50 MB totales.
  - **Latencia táctil:** < 50 ms (muy por debajo del límite de 300 ms de RNF-01).
  - **Arranque en frío:** < 800 ms.
  - **Operación:** 100% offline (RNF-03).

---

## 2. Diagrama de Capas del Sistema

```
┌────────────────────────────────────────────────────────────────────────┐
│                   INTERFAZ TÁCTIL (HTML5 + CSS3 + JS)                  │
│  - Catálogo en cuadrícula táctil (botones >= 60dp)                     │
│  - Teclado numérico PIN ciego (detección automática de 4 dígitos)      │
│  - Carrito interactivo y calculadora de cambio de efectivo en vivo     │
│  - Captura ciega de turno y gastos (Cajero)                            │
│  - Paneles administrativos de corte, diferencias y configuración       │
└────────────────────────────────────────────────────────────────────────┘
                                    │
                         puente_cliente.js (Promises)
                                    │
                                    ▼
┌────────────────────────────────────────────────────────────────────────┐
│                     PUENTE NATIVO KOTLIN (@JavascriptInterface)        │
│  InterfazJavascript.kt: Valida roles, serializa JSON, maneja hilos     │
└────────────────────────────────────────────────────────────────────────┘
                 │                              │
                 ▼                              ▼
┌──────────────────────────────────┐  ┌──────────────────────────────────┐
│        CAPA DE DOMINIO           │  │       MÓDULO DE IMPRESIÓN        │
│  Reglas de negocio estrictas:    │  │  - Formateador ESC/POS           │
│  - Bloqueo sin turno abierto     │  │  - Impresora Bluetooth (SPP)     │
│  - Gastos inmutables para cajero │  │  - Impresora WiFi (Socket 9100)  │
│  - Hash de PIN y seguridad       │  │  - Soporte 58mm (32c) y 80mm(48c)│
└──────────────────────────────────┘  └──────────────────────────────────┘
                 │
                 ▼
┌────────────────────────────────────────────────────────────────────────┐
│                      CAPA DE PERSISTENCIA LOCAL                        │
│  BaseDatosHelper.kt (SQLite Nativo con transacciones ACID):            │
│  usuarios, productos, turnos, ventas, detalles_venta, gastos, cortes   │
└────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Modelo Relacional de Base de Datos (SQLite Nativo)

Toda la persistencia se realiza localmente en SQLite mediante transacciones seguras para evitar corrupción ante apagones repentinos (RNF-04).

### 3.1 Esquema de Tablas

```sql
-- 1. Usuarios del sistema
CREATE TABLE usuarios (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL,
    pin_hash TEXT NOT NULL,
    rol TEXT NOT NULL CHECK(rol IN ('CAJERO', 'ADMINISTRADOR')),
    activo INTEGER NOT NULL DEFAULT 1
);

-- 2. Catálogo de productos
CREATE TABLE productos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL,
    categoria TEXT NOT NULL,
    precio REAL NOT NULL,
    disponible INTEGER NOT NULL DEFAULT 1,
    modificadores TEXT DEFAULT '[]' -- JSON con opciones (ej. salsas)
);

-- 3. Turnos de caja (Apertura y Cierre ciego)
CREATE TABLE turnos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    usuario_id INTEGER NOT NULL,
    fecha_apertura TEXT NOT NULL,
    fecha_cierre TEXT,
    monto_apertura REAL NOT NULL,
    efectivo_contado REAL,
    estado TEXT NOT NULL CHECK(estado IN ('ABIERTO', 'CERRADO')),
    FOREIGN KEY(usuario_id) REFERENCES usuarios(id)
);

-- 4. Ventas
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
);

-- 5. Detalle de ventas (ítems individuales)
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
);

-- 6. Gastos de turno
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
);

-- 7. Cortes de caja (generados al cerrar o consolidados)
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
);

-- 8. Configuración del negocio y periféricos
CREATE TABLE configuracion (
    clave TEXT PRIMARY KEY,
    valor TEXT NOT NULL
);
```

---

## 4. Contrato del Puente `@JavascriptInterface` (Kotlin ↔ Web)

El objeto nativo se expone al DOM como `window.PuenteAndroid`. La interfaz cliente `puente_cliente.js` encapsula cada llamada en Promises asíncronas para mantener la UI 100% responsiva y sin bloqueos de renderizado.

| Método Nativo | Parámetros (JSON) | Retorno (JSON) | Descripción |
|---|---|---|---|
| `autenticarPin(pin)` | `pin: string` | `{exito, usuario, mensaje, bloqueado}` | Valida PIN hasheado. Controla intentos fallidos (máx. 5). |
| `obtenerEstadoSesion()` | — | `{autenticado, usuario, turnoActivo}` | Obtiene usuario y turno en curso (resistencia a reinicios). |
| `cerrarSesion()` | — | `{exito}` | Limpia sesión en memoria. |
| `abrirTurno(montoInicial)` | `montoInicial: number` | `{exito, turno, mensaje}` | Abre turno para el cajero autenticado. |
| `cerrarTurnoCiego(efectivoContado)` | `efectivoContado: number` | `{exito, mensaje}` | Cierra turno sin revelar cálculos al cajero. |
| `registrarGasto(motivo, monto)` | `motivo: string, monto: number`| `{exito, gasto, mensaje}` | Guarda gasto en turno activo. Bloqueado a edición para cajero. |
| `registrarVenta(datosVentaJson)` | `{metodoPago, recibido, cambio, items:[...]}` | `{exito, folio, ventaId, error}` | Guarda venta y detalles con folio consecutivo atómico. |
| `anularVenta(ventaId, motivo)` | `ventaId: number, motivo: string` | `{exito, mensaje}` | Anula venta (solo rol ADMINISTRADOR). |
| `obtenerCatalogo()` | — | `[{id, nombre, categoria, precio, disponible, modificadores}]` | Lista productos para cuadrícula. |
| `guardarProducto(productoJson)` | `{id?, nombre, categoria, precio, disponible}` | `{exito, id}` | Alta/edición (solo rol ADMINISTRADOR). |
| `obtenerCorteTurno(turnoId)` | `turnoId: number` | `{turno, ventas, gastos, esperado, contado, diferencia}` | Cálculo completo (solo rol ADMINISTRADOR). |
| `imprimirTicketVenta(ventaId)` | `ventaId: number` | `{exito, mensaje}` | Genera ESC/POS y envía a BT o WiFi. |
| `imprimirCorteCaja(turnoId)` | `turnoId: number` | `{exito, mensaje}` | Imprime resumen de corte (solo rol ADMINISTRADOR). |
| `probarImpresora()` | — | `{exito, mensaje}` | Imprime ticket de prueba con configuración vigente. |
| `exportarRespaldoCsv(fechaInicio, fechaFin)` | `inicio: string, fin: string` | `{exito, rutaArchivos, mensaje}` | Exporta CSV a carpeta Descargas de la tablet. |

---

## 5. Módulo de Impresión Térmica ESC/POS

El generador ESC/POS compila comandos binarios estándar compatibles con impresoras de 58 mm (32 columnas) y 80 mm (48 columnas):
- `ESC @` (0x1B, 0x40): Inicialización de impresora.
- `ESC a n` (0x1B, 0x61, n): Alineación (0=Izq, 1=Centro, 2=Der).
- `ESC ! n` (0x1B, 0x21, n): Formato de texto (doble alto, negrita).
- `GS V m` (0x1D, 0x56, m): Corte de papel parcial/total.
- `ESC p m t1 t2`: Apertura de cajón de dinero (puerto RJ11).

### Transporte:
1. **Bluetooth SPP (Serial Port Profile):** Utiliza `BluetoothAdapter` y socket RFCOMM con el UUID estándar `00001101-0000-1000-8000-00805F9B34FB`. Conexión directa mediante dirección MAC configurada.
2. **Red Local (WiFi / Ethernet):** Utiliza sockets TCP directos `java.net.Socket(ip, 9100)` con timeout de 3 segundos para evitar retrasos de mostrador.
3. **Resiliencia:** Si la impresora se queda sin papel o no responde, la venta permanece segura en la base de datos local y la app presenta un botón inmediato de "Reintentar impresión" sin duplicar la transacción (RNF-15).

---

## 6. Mecanismos de Seguridad y Resiliencia

1. **Almacenamiento de PINs (RNF-16):** Cifrado unidireccional SHA-256 con sal fija local del dispositivo.
2. **Defensa contra fuerza bruta (RNF-17):** Un contador atómico en `GestorSeguridad.kt` bloquea cualquier intento durante 30 segundos tras 5 fallos consecutivos.
3. **Bloqueo por Inactividad (RF-43):** Detección de eventos táctiles en JavaScript que tras 3 minutos sin interacción muestra la pantalla de bloqueo por PIN sin perder el carrito en curso.
4. **Reanudación ante Apagones (RF-42):** Al arrancar la app, se verifica si existe un turno en estado `ABIERTO`. Si existe, se restablece la sesión y el cajero continúa de inmediato.
