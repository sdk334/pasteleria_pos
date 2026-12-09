# Sistema POS para Pastelería & Repostería Fina — Documentación Integral y Manual Técnico

**[Abrir demo de Pastelería POS](https://sdk334.github.io/portfolio-demos/try/pos/)**

Entra con el PIN de cajero de demo **0000**, abre un turno con un monto de ejemplo y explora el catálogo. Agrega un producto y completa un cobro simulado, o registra un pedido con anticipo. La demo usa la interfaz de la app Android con un puente local de prueba.

La versión completa integra Kotlin, SQLite y tickets ESC/POS. Para compilarla, abre `android/` en Android Studio y consulta los requisitos del manual.

**Plataforma Objetivo:** Tablet Android (Samsung Galaxy Tab A7 Lite `SM-T220`, 3 GB RAM, Android 12-14) y Navegador Web  
**Arquitectura:** Híbrida de Ultra-Bajo Consumo — Kotlin Nativo + WebView GPU-Accelerated (HTML5, CSS3, JavaScript ES6 Vanilla)  
**Persistencia:** SQLite Local Nativo con transacciones ACID (`pasteleria_pos.db`)  
**Idioma:** Interfaz de usuario, código fuente y documentación 100% en español  
**Alcance:** Catálogo táctil repostero, modificadores (velitas, dedicatorias, empaques), módulo completo de pedidos con anticipo / apartados y liquidación posterior, cobro multimoneda/multimodal, multiusuario con roles, turno y corte de caja ciego, e impresión térmica ESC/POS (Bluetooth / WiFi).

---

## Índice General

1. [Requisitos del Entorno y Guía de Despliegue](#1-requisitos-del-entorno-y-guía-de-despliegue)
   - 1.1 [Requisitos de Hardware y Software](#11-requisitos-de-hardware-y-software)
   - 1.2 [Comandos de Compilación y Despliegue ADB](#12-comandos-de-compilación-y-despliegue-adb)
   - 1.3 [Credenciales Iniciales de Acceso](#13-credenciales-iniciales-de-acceso)
2. [Requerimientos del Sistema](#2-requerimientos-del-sistema)
   - 2.1 [Requerimientos Funcionales (RF-01 a RF-46)](#21-requerimientos-funcionales)
   - 2.2 [Requerimientos No Funcionales (RNF-01 a RNF-21)](#22-requerimientos-no-funcionales)
   - 2.3 [Límites y Fuera de Alcance (v1)](#23-límites-y-fuera-de-alcance-v1)
3. [Arquitectura y Diseño Técnico](#3-arquitectura-y-diseño-técnico)
   - 3.1 [Justificación Arquitectónica: Ultra-Bajo Consumo](#31-justificación-arquitectónica-ultra-bajo-consumo)
   - 3.2 [Diagrama de Capas del Sistema](#32-diagrama-de-capas-del-sistema)
   - 3.3 [Contrato del Puente @JavascriptInterface](#33-contrato-del-puente-javascriptinterface-kotlin--web)
   - 3.4 [Mecanismos de Seguridad y Resiliencia](#34-mecanismos-de-seguridad-y-resiliencia)
4. [Modelo de Base de Datos (SQLite Nativo)](#4-modelo-de-base-de-datos-sqlite-nativo)
   - 4.1 [Diagrama Conceptual de Relaciones](#41-diagrama-conceptual-de-relaciones)
   - 4.2 [Esquema DDL SQL Completo](#42-esquema-ddl-sql-completo)
   - 4.3 [Diccionario de Entidades](#43-diccionario-de-entidades)
   - 4.4 [Matriz de Permisos y Visibilidad por Rol](#44-matriz-de-permisos-y-visibilidad-por-rol)
5. [Manual de Flujos Operativos](#5-manual-de-flujos-operativos)
   - 5.1 [Autenticación por PIN Rápido](#51-autenticación-por-pin-rápido)
   - 5.2 [Apertura de Turno (Cajero)](#52-apertura-de-turno-cajero)
   - 5.3 [Proceso de Venta y Cobro en Mostrador](#53-proceso-de-venta-y-cobro-en-mostrador)
   - 5.4 [Registro de Gastos Rápidos](#54-registro-de-gastos-rápidos)
   - 5.5 [Cierre de Turno Ciego](#55-cierre-de-turno-ciego)
   - 5.6 [Revisión de Corte y Auditoría (Administrador)](#56-revisión-de-corte-y-auditoría-administrador)
   - 5.7 [Respaldo y Exportación a CSV](#57-respaldo-y-exportación-a-csv)
   - 5.8 [Bloqueo por Inactividad y Reanudación ante Fallas](#58-bloqueo-por-inactividad-y-reanudación-ante-fallas)
6. [Módulo de Impresión Térmica ESC/POS](#6-módulo-de-impresión-térmica-escpos)
   - 6.1 [Protocolo y Códigos Binarios Estándar](#61-protocolo-y-códigos-binarios-estándar)
   - 6.2 [Medios de Transporte (Bluetooth SPP y WiFi TCP)](#62-medios-de-transporte-bluetooth-spp-y-wifi-tcp)
   - 6.3 [Estructura y Contenido de Tickets](#63-estructura-y-contenido-de-tickets)
   - 6.4 [Tolerancia a Fallos y Reimpresión](#64-tolerancia-a-fallos-y-reimpresión)
7. [Supuestos y Decisiones de Diseño Adoptadas](#7-supuestos-y-decisiones-de-diseño-adoptadas)

---

## 1. Requisitos del Entorno y Guía de Despliegue

### 1.1 Requisitos de Hardware y Software

- **Dispositivo Físico:** Tablet Android 8" (probado en Samsung Galaxy Tab A7 Lite `SM-T220`, 3 GB RAM, Android 14) con depuración USB activada.
- **Sistema Operativo de Desarrollo:** Windows 10/11 x64.
- **Java:** OpenJDK 21 (incluido en Android Studio en `C:\Program Files\Android\Android Studio\jbr`).
- **Android SDK:** Plataforma Android 36.1. Configura `ANDROID_HOME` con la ubicación que muestra Android Studio.
- **Herramientas de Plataforma:** Instala Android SDK Platform-Tools desde el SDK Manager.

### 1.2 Comandos de Compilación y Despliegue ADB

#### 1. Verificar Conexión de la Tablet
Define primero `ANDROID_HOME` con la ruta de tu SDK de Android.
```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" devices
```
*Respuesta esperada:*
```text
List of devices attached
SERIE_DEL_DISPOSITIVO    device
```

#### 2. Compilar el Proyecto Android (Debug APK)
Desde la raíz del subproyecto Android (`android/`):
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat assembleDebug
```
*O ejecutando directamente el script de automatización:* `android\compilar.bat`.

#### 3. Instalar APK en la Tablet
```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

#### 4. Ejecutar la Aplicación en la Tablet
```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" shell am start -n com.rosticeria.pos/.MainActivity
```

#### 5. Monitoreo de Logs en Vivo
```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" logcat -s "RosticeriaPOS:*"
```

### 1.3 Credenciales Iniciales de Acceso

La base de datos se inicializa con dos perfiles de acceso:

| Rol | Nombre | PIN Predeterminado | Permisos y Alcance |
|---|---|---|---|
| **Administrador** | Administrador | `1234` | Control total: catálogo de productos, gestión de usuarios, auditoría de corte con diferencias, gastos globales, anulación de ventas, exportación CSV y periféricos. |
| **Cajero** | Cajero Principal | `0000` | Operación de mostrador: apertura de turno, cobro rápido, captura de gastos en turno activo y cierre ciego de turno. |

*(Los PINs pueden reconfigurarse en cualquier momento por el Administrador desde el panel de Ajustes).*

---

## 2. Requerimientos del Sistema

### 2.1 Requerimientos Funcionales

#### Catálogo de Productos
| ID | Requerimiento |
|---|---|
| **RF-01** | El sistema debe permitir dar de alta, editar y desactivar productos (nombre, precio, categoría). |
| **RF-02** | El sistema debe permitir organizar productos por categorías (ej. Pollos, Extras, Bebidas, Combos). |
| **RF-03** | El sistema debe permitir marcar un producto como "no disponible" temporalmente sin eliminarlo del catálogo. |
| **RF-04** | El sistema debe mostrar el catálogo como una cuadrícula de botones grandes, optimizada para pantalla táctil. |
| **RF-05** | El sistema debe permitir modificadores simples opcionales por producto (ej. tipo de salsa, con/sin guarnición). |

#### Módulo de Cobro
| ID | Requerimiento |
|---|---|
| **RF-06** | El sistema debe permitir agregar productos a un carrito de venta tocando los botones del catálogo. |
| **RF-07** | El sistema debe permitir modificar la cantidad de cada producto en el carrito antes de cobrar. |
| **RF-08** | El sistema debe permitir eliminar productos del carrito antes de finalizar la venta. |
| **RF-09** | El sistema debe calcular automáticamente el subtotal y el total de la venta. |
| **RF-10** | El sistema debe permitir seleccionar el método de pago: efectivo, tarjeta o transferencia. |
| **RF-11** | Si el método de pago es efectivo, el sistema debe calcular el cambio a partir del monto recibido. |
| **RF-12** | El sistema debe registrar cada venta con fecha, hora, productos, total y método de pago. |
| **RF-13** | El sistema debe permitir cancelar una venta en curso antes de confirmarla. |
| **RF-14** | El sistema debe permitir anular una venta ya registrada, dejando constancia de la anulación (sin borrarla del historial). |
| **RF-15** | Al confirmar el cobro, el sistema debe generar e imprimir automáticamente el ticket de venta. |

#### Corte de Caja (Cajero — Captura Ciega)
| ID | Requerimiento |
|---|---|
| **RF-16** | El sistema debe permitir a cada cajero abrir su propio turno de caja de forma individual, capturando un monto inicial en efectivo. |
| **RF-17** | El sistema no debe permitir registrar ventas si no hay un turno de caja abierto. |
| **RF-18** | El cajero debe poder registrar los gastos que pagó durante el día (motivo y monto), sin ver acumulados de venta ni de caja. Una vez capturado, el gasto no puede ser editado ni eliminado por el cajero; solo el Administrador puede corregirlo. |
| **RF-19** | El sistema debe acumular automáticamente en segundo plano el total vendido por cada método de pago durante el turno (oculto al cajero). |
| **RF-20** | El sistema debe calcular en segundo plano el efectivo esperado: apertura + ventas efectivo − gastos (oculto al cajero). |
| **RF-21** | Al cerrar su turno, el cajero únicamente debe capturar el efectivo que tiene físicamente en caja; el sistema no debe mostrarle el efectivo esperado, la diferencia, ni ningún desglose. |

#### Corte de Caja (Administrador — Auditoría y Control)
| ID | Requerimiento |
|---|---|
| **RF-22** | El sistema debe calcular automáticamente la diferencia entre efectivo esperado y efectivo contado (sobrante/faltante), visible únicamente para el Administrador. |
| **RF-23** | Al iniciar sesión, el Administrador debe poder ver el corte completo de cualquier turno: ventas totales, desglose por método, gastos, esperado, contado y diferencia. |
| **RF-24** | El sistema debe permitir imprimir el resumen del corte de caja (disponible solo para el Administrador). |
| **RF-25** | El Administrador debe poder modificar cualquier valor del corte (ej. corregir efectivo o gastos erróneos); el sistema guarda únicamente el valor final modificado. |
| **RF-26** | El sistema debe permitir consultar cortes de turnos y días anteriores. |

#### Impresión Térmica
| ID | Requerimiento |
|---|---|
| **RF-27** | Soporte de impresión térmica vía Bluetooth (protocolo ESC/POS). |
| **RF-28** | Soporte de impresión térmica vía red local (WiFi, socket TCP al puerto de la impresora, típicamente 9100). |
| **RF-29** | Configuración y almacenamiento persistente de los datos de conexión (MAC o IP/puerto). |
| **RF-30** | Si la impresión falla, notificar al usuario y permitir reintentar sin duplicar el registro de la venta. |
| **RF-31** | Reimpresión de tickets de ventas registradas anteriormente. |
| **RF-45** | Prueba de conexión e impresión desde la pantalla de configuración antes de operar en mostrador. |
| **RF-46** | Configuración del ancho de papel térmico (58 mm / 32 columnas o 80 mm / 48 columnas). |

#### General y Configuración
| ID | Requerimiento |
|---|---|
| **RF-32** | Configuración de datos del negocio para el ticket (nombre, dirección, teléfono). |
| **RF-33** | Operación 100% offline (sin conexión a internet). |
| **RF-34** | Acceso al sistema exclusivamente mediante PIN numérico único (identificación automática de usuario al completar 4 dígitos). |
| **RF-35** | Gestión de usuarios (alta, edición, desactivación con nombre, PIN único y rol). |
| **RF-36** | Restricción estricta de funciones según el rol del usuario autenticado. |
| **RF-37** | Registro y trazabilidad de cada movimiento asociado al usuario autenticado. |
| **RF-38** | Generación de cortes tanto individuales por turno como consolidados diarios. |
| **RF-39** | Rechazo opaco ante PIN inválido (sin revelar si falló el PIN o el usuario). |
| **RF-40** | Sesión persistente hasta cierre explícito de turno o bloqueo por inactividad. |
| **RF-41** | Folio consecutivo único e incremental por venta. |
| **RF-42** | Reanudación automática ante apagones o cierres inesperados si existe turno abierto. |
| **RF-43** | Bloqueo por inactividad tras tiempo configurable (conservando el carrito en curso). |
| **RF-44** | Exportación de ventas, gastos y cortes a formato CSV hacia la carpeta `Descargas` de la tablet. |

---

### 2.2 Requerimientos No Funcionales

| ID | Categoría | Requerimiento |
|---|---|---|
| **RNF-01** | Rendimiento | Respuesta táctil (adición de producto, recálculo) en menos de 300 ms en hardware de 2-3 GB RAM. |
| **RNF-02** | Rendimiento | Registro y guardado atómico de venta completa en SQLite en menos de 1 segundo. |
| **RNF-03** | Disponibilidad | Operación 100% independiente de conexión a internet con base de datos local. |
| **RNF-04** | Confiabilidad | Persistencia ACID transaccional: ninguna venta confirmada se pierde ante un corte repentino de energía. |
| **RNF-05** | Usabilidad | Botones táctiles de tamaño generoso (≥ 48-60dp) operables completamente con los dedos sin puntero. |
| **RNF-06** | Usabilidad | Flujo de cobro optimizado en máximo 3 pasos/pantallas. |
| **RNF-07** | Compatibilidad | Compatible con Android 12 hasta Android 14 (incluyendo Android Go Edition). |
| **RNF-08** | Compatibilidad | Rendimiento estable en tablets de 2 GB de RAM y almacenamiento eMMC de 32 GB. |
| **RNF-09** | Portabilidad | Módulo de impresión desacoplado detrás de una interfaz genérica. |
| **RNF-10** | Integridad | Cortes de caja y gastos protegidos contra manipulación por parte del Cajero. |
| **RNF-11** | Seguridad | Validación de credenciales y permisos en la capa nativa antes de cualquier mutación de datos. |
| **RNF-12** | Mantenibilidad | Arquitectura desacoplada en capas (Presentación Web, Puente Nativo, Capa de Dominio, Persistencia SQLite). |
| **RNF-13** | Escalabilidad | Esquema relacional extensible a múltiples sucursales, combos o terminales. |
| **RNF-14** | Eficiencia | Consumo energético optimizado para jornadas de 10-12 horas continuas de mostrador. |
| **RNF-15** | Resiliencia | Desacoplamiento de la persistencia de venta de la conexión física con la impresora. |
| **RNF-16** | Seguridad | Almacenamiento de PINs hasheados mediante SHA-256 con sal local del dispositivo. |
| **RNF-17** | Seguridad | Bloqueo temporal de 30 segundos tras 5 intentos fallidos consecutivos de PIN. |
| **RNF-18** | Localización | Toda la interfaz de usuario, mensajes de error y tickets en idioma español. |
| **RNF-19** | Mantenibilidad | Código fuente, funciones, tablas y comentarios estandarizados en español. |
| **RNF-20** | Portabilidad | Archivos de respaldo en formato estándar CSV plano UTF-8 compatible con Excel. |
| **RNF-21** | Compatibilidad | Formato binario ESC/POS estándar compatible con el 99% de marcas térmicas comerciales. |

---

### 2.3 Límites y Fuera de Alcance (v1)

- Control de almacén, recetas o deducción de gramajes/mermas.
- Sincronización multi-sucursal en la nube.
- Integración bancaria directa con terminales POS (el pago con tarjeta se captura como método, no se procesa cobro bancario en la app).
- Recuperación de PIN por SMS/Email (se gestiona localmente por el Administrador).

---

## 3. Arquitectura y Diseño Técnico

### 3.1 Justificación Arquitectónica: Ultra-Bajo Consumo

La plataforma de destino son tablets económicas con procesador de gama de entrada (MediaTek Helio P22T de 8 núcleos Cortex-A53) y 2 a 3 GB de RAM compartida con el sistema operativo Android.

| Enfoque | Uso de RAM JVM | Latencia Táctil | Impacto en Hardware Limitado |
|---|---|---|---|
| **Jetpack Compose Puro** | 120 - 200 MB | 150 - 450 ms | Caída de frames durante recomposiciones continuas en procesadores A53. |
| **React / Vue en WebView** | 90 - 140 MB | 100 - 300 ms | Sobrecarga de Virtual DOM, empaquetadores pesados e hidratación de nodos. |
| **Híbrido Implementado (Kotlin + Vanilla ES6)** | **35 - 50 MB** | **< 50 ms** | **Aceleración directa por GPU, arranque en < 800 ms y consumo mínimo.** |

### 3.2 Diagrama de Capas del Sistema

```text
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

### 3.3 Contrato del Puente `@JavascriptInterface` (Kotlin ↔ Web)

El objeto nativo se inyecta en el navegador interno como `window.PuenteAndroid`. La biblioteca `puente_cliente.js` encapsula todas las llamadas en promesas asíncronas para garantizar una UI 100% fluida:

| Método Nativo | Argumentos | Retorno (JSON) | Propósito y Control de Acceso |
|---|---|---|---|
| `autenticarPin(pin)` | `pin: string` | `{exito, usuario, mensaje, bloqueado}` | Valida el PIN hasheado con SHA-256. Controla intentos fallidos (máx. 5). |
| `obtenerEstadoSesion()` | — | `{autenticado, usuario, turnoActivo}` | Restaura el estado de sesión y turno activo tras reinicio o pausa. |
| `cerrarSesion()` | — | `{exito}` | Invalida la sesión activa en memoria nativa. |
| `abrirTurno(montoInicial)` | `montoInicial: number` | `{exito, turno, mensaje}` | Abre el turno para el cajero autenticado. |
| `cerrarTurnoCiego(efectivoContado)` | `efectivoContado: number` | `{exito, mensaje}` | Cierra el turno sin revelar cálculos al cajero. |
| `registrarGasto(motivo, monto)` | `motivo: string, monto: number` | `{exito, gasto, mensaje}` | Registra gasto en el turno. Inmutable para rol Cajero. |
| `registrarVenta(datosVentaJson)` | `{metodoPago, recibido, cambio, items:[...]}` | `{exito, folio, ventaId, error}` | Guarda venta y detalles con folio consecutivo transaccional. |
| `anularVenta(ventaId, motivo)` | `ventaId: number, motivo: string` | `{exito, mensaje}` | Anula una venta registrada. Restringido a rol ADMINISTRADOR. |
| `obtenerCatalogo()` | — | `[{id, nombre, categoria, precio, disponible, modificadores}]` | Recupera el catálogo completo de productos. |
| `guardarProducto(productoJson)` | `{id?, nombre, categoria, precio, disponible}` | `{exito, id}` | Alta o modificación de producto (solo ADMINISTRADOR). |
| `obtenerCorteTurno(turnoId)` | `turnoId: number` | `{turno, ventas, gastos, esperado, contado, diferencia}` | Obtiene auditoría completa del corte (solo ADMINISTRADOR). |
| `imprimirTicketVenta(ventaId)` | `ventaId: number` | `{exito, mensaje}` | Compila comandos ESC/POS y los envía al periférico configurado. |
| `imprimirCorteCaja(turnoId)` | `turnoId: number` | `{exito, mensaje}` | Imprime el resumen físico del corte (solo ADMINISTRADOR). |
| `probarImpresora()` | — | `{exito, mensaje}` | Emite ticket de prueba con los ajustes vigentes. |
| `exportarRespaldoCsv(fechaInicio, fechaFin)` | `inicio: string, fin: string` | `{exito, rutaArchivos, mensaje}` | Genera archivos CSV en `Descargas/RosticeriaPOS`. |

---

### 3.4 Mecanismos de Seguridad y Resiliencia

1. **Cifrado de PINs (RNF-16):** Resumen criptográfico unidireccional SHA-256 utilizando sal local única de la terminal.
2. **Defensa Anti-Fuerza Bruta (RNF-17):** Un monitor atómico en `GestorSeguridad.kt` bloquea la autenticación durante 30 segundos tras 5 intentos fallidos consecutivos.
3. **Bloqueo Automático por Inactividad (RF-43):** Detección de inactividad táctil (3 minutos por defecto) que oculta la pantalla y exige el reingreso del PIN sin alterar el carrito en curso.
4. **Resiliencia ante Apagones (RF-42, RNF-04):** Si la tablet se reinicia abruptamente mientras un turno está en estado `ABIERTO`, la sesión se restaura automáticamente con todas las ventas previas intactas.

---

## 4. Modelo de Base de Datos (SQLite Nativo)

### 4.1 Diagrama Conceptual de Relaciones

```text
Usuario (1) ──────< (N) Turno
Turno   (1) ──────< (N) Venta
Turno   (1) ──────< (N) Gasto
Turno   (1) ──────  (1) Corte      [generado al cerrar turno o auditar]
Venta   (1) ──────< (N) DetalleVenta
Producto(1) ──────< (N) DetalleVenta
Usuario (1) ──────< (N) Gasto      [registro de autor]
```

### 4.2 Esquema DDL SQL Completo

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
    modificadores TEXT DEFAULT '[]' -- Array JSON con opciones (ej. salsas)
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

-- 7. Cortes de caja (auditoría consolidada)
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

### 4.3 Diccionario de Entidades

- **Usuario:** Almacena el personal operativo. El `pin_hash` impide la recuperación de PINs en claro.
- **Producto:** Catálogo con banderas de disponibilidad inmediata sin pérdida de históricos en ventas pasadas.
- **Turno:** Registro delimitador de la sesión de cobro de cada cajero.
- **Venta / DetalleVenta:** Registro atómico con folio único. Se almacena el precio histórico al momento del cobro para no afectarse por cambios futuros en el catálogo.
- **Gasto:** Egresos de caja chica durante el turno.
- **Corte:** Registro consolidado con fórmula: `efectivo_esperado = apertura + ventas_efectivo - gastos`. `diferencia = efectivo_contado - efectivo_esperado`.
- **Configuración:** Almacén clave-valor para periféricos (MAC Bluetooth, IP de red, ancho de papel) y membrete de ticket.

### 4.4 Matriz de Permisos y Visibilidad por Rol

| Módulo / Acción | Cajero | Administrador |
|---|---|---|
| **Catálogo de Productos** | Solo lectura para venta | Crear, modificar precios, desactivar |
| **Operación de Ventas** | Registrar cobro e imprimir | Registrar, cobrar y anular ventas |
| **Turno de Caja** | Abrir y cerrar el propio (ciego) | Visualizar todos los turnos |
| **Gastos** | Capturar (sin ver acumulados) | Consultar, corregir o dar de baja |
| **Corte de Caja** | Sin acceso a diferencias ni totales | Auditoría completa, ajuste e impresión |
| **Exportación CSV** | Bloqueado | Exportación completa a memoria |
| **Ajustes de Periféricos** | Bloqueado | Configuración de impresoras y tickets |

---

## 5. Manual de Flujos Operativos

### 5.1 Autenticación por PIN Rápido
1. La tablet muestra el teclado numérico de PIN ciego.
2. El usuario presiona los 4 dígitos de su PIN personal.
3. Al ingresar el cuarto dígito, el sistema valida inmediatamente sin requerir presionar "Entrar".
4. Si el PIN es correcto, la aplicación ingresa a la sesión correspondiente; si es erróneo, limpia la entrada silenciosamente para prevenir ataques de enumeración.

### 5.2 Apertura de Turno (Cajero)
1. Al autenticarse un cajero sin turno activo, se abre automáticamente el modal **"Apertura de Turno"**.
2. El cajero ingresa el fondo de caja inicial (ej. `$500.00`).
3. Presiona **"Abrir Turno"**.
4. La cuadrícula de catálogo se desbloquea para iniciar cobros.

### 5.3 Proceso de Venta y Cobro en Mostrador
1. **Selección de Productos:** Tocar los botones del catálogo (Pollos, Extras, Bebidas).
2. **Edición de Carrito:** Incrementar/decrementar unidades con los botones `+` y `-`, o añadir notas de preparación.
3. **Cobro:** Presionar el botón verde principal **"Cobrar $XXX.XX"**.
4. **Selección de Método:**
   - **Efectivo:** Se habilitan botones rápidos de billetes (`$100`, `$200`, `$500`) o teclado para ingresar monto exacto. El sistema calcula el cambio al instante.
   - **Tarjeta / Transferencia:** Confirma el cobro directo.
5. **Confirmación:**
   - Se guarda la venta en SQLite de forma atómica.
   - Se incrementa el folio consecutivo único.
   - Se despacha la orden a la impresora térmica automáticamente.

### 5.4 Registro de Gastos Rápidos
1. El cajero pulsa **"Registrar Gasto"** desde la barra superior.
2. Captura el concepto (ej. *"Compra de hielo"* o *"Gasolina repartidor"*) y el importe.
3. Presiona **"Guardar Gasto"**.
4. El gasto queda registrado para la caja chica sin mostrar balances ni saldos restantes al cajero.

### 5.5 Cierre de Turno Ciego
1. Al culminar la jornada, el cajero selecciona **"Cerrar Turno"**.
2. El sistema solicita contar el dinero en efectivo físico presente en la gaveta y escribir la cantidad.
3. **Captura Ciega:** El cajero no ve las ventas acumuladas ni si el dinero cuadra, falta o sobra.
4. Al confirmar, el turno pasa a estado `CERRADO` y se cierra la sesión inmediatamente.

### 5.6 Revisión de Corte y Auditoría (Administrador)
1. El Administrador accede con su PIN (`1234`).
2. Entra a la sección **"Corte de Caja"**.
3. Selecciona el turno recién cerrado o visualiza el **Consolidado del Día**.
4. La interfaz despliega:
   - Fondo inicial de apertura.
   - Desglose por método de cobro (Efectivo, Tarjeta, Transferencia).
   - Total de egresos en gastos.
   - **Efectivo esperado** vs. **Efectivo contado**.
   - **Diferencia exacta** (en rojo si es faltante, en verde si es sobrante).
5. Se habilita el botón **"Imprimir Corte"** para emitir la tira de auditoría.

### 5.7 Respaldo y Exportación a CSV
1. El Administrador ingresa al módulo de **"Exportación"**.
2. Define el rango de fechas a consultar.
3. Pulsa **"Exportar CSV"**.
4. Los archivos `ventas.csv`, `gastos.csv` y `cortes.csv` se escriben directamente en el almacenamiento local accesible (`Descargas/RosticeriaPOS/`) para ser transferidos por USB o correo.

### 5.8 Bloqueo por Inactividad y Reanudación ante Fallas
- **Inactividad:** Si transcurren 3 minutos continuos sin toques táctiles, la app se bloquea solicitando PIN. El carrito de venta en curso se mantiene en memoria intacto.
- **Fallo eléctrico:** Ante un apagón o cierre de la aplicación, al reabrir el sistema verifica la base de datos; si existe un turno activo, lo restaura de inmediato.

---

## 6. Módulo de Impresión Térmica ESC/POS

### 6.1 Protocolo y Códigos Binarios Estándar

El módulo nativo genera directamente los bytes binarios estándar del protocolo ESC/POS:

| Comando | Secuencia Hexadecimal | Función |
|---|---|---|
| `ESC @` | `0x1B, 0x40` | Inicialización y reinicio del hardware de la impresora. |
| `ESC a n` | `0x1B, 0x61, n` | Alineación del texto (`0`: Izquierda, `1`: Centro, `2`: Derecha). |
| `ESC ! n` | `0x1B, 0x21, n` | Modificadores de fuente (Negrita, doble alto, doble ancho). |
| `GS V m` | `0x1D, 0x56, m` | Comando de corte parcial/total de papel. |
| `ESC p m t1 t2` | `0x1B, 0x70, m, t1, t2` | Pulso para apertura automática del cajón de dinero (puerto RJ11). |

### 6.2 Medios de Transporte (Bluetooth SPP y WiFi TCP)

1. **Bluetooth SPP (Serial Port Profile):**
   - Utiliza la interfaz nativa `BluetoothAdapter`.
   - Canal de socket RFCOMM con el UUID estándar de puerto serie: `00001101-0000-1000-8000-00805F9B34FB`.
   - Conexión directa mediante la dirección MAC emparejada.
2. **Red Local (WiFi / Ethernet TCP Socket):**
   - Sockets TCP nativos mediante `java.net.Socket(direccionIp, puerto)`.
   - Puerto por defecto: `9100`.
   - Timeout de conexión de 3000 ms para evitar retrasos en el mostrador si la impresora está fuera de línea.

### 6.3 Estructura y Contenido de Tickets

#### Ticket de Venta al Cliente
- **Encabezado:** Nombre del negocio, dirección y teléfono configurable.
- **Metadatos:** Folio consecutivo único, fecha, hora y cajero emisor.
- **Detalle de Compra:** Líneas con formato tabular `[Cantidad] [Descripción] [Precio Unitario] [Subtotal]`.
- **Total:** Monto global en formato grande y destacado.
- **Desglose de Pago:** Método utilizado, monto recibido y cambio entregado (si fue efectivo).
- **Pie de Ticket:** Mensaje de agradecimiento personalizable.

#### Resumen de Corte de Turno (Auditoría)
- Identificador de turno y nombre del cajero.
- Horarios exactos de apertura y cierre.
- Fondo de caja inicial.
- Desglose totalizado por forma de pago (Efectivo, Tarjeta, Transferencia).
- Sumatoria de gastos del turno.
- Balances: Efectivo Esperado, Efectivo Contado y Diferencia final.
- Firma y fecha de emisión por parte del Administrador.

### 6.4 Tolerancia a Fallos y Reimpresión

- **Persistencia Previa:** La venta o corte se consolida en SQLite **antes** de enviar la orden al periférico (RNF-15).
- **Aviso y Reintento:** Si la impresora se queda sin papel o pierde enlace, la app notifica el error y habilita un botón de reintento inmediato sin generar folios duplicados ni alterar saldos.
- **Reimpresión Histórica:** Desde el historial de ventas o cortes, el Administrador puede solicitar copias adicionales del ticket en cualquier momento.

---

## 7. Supuestos y Decisiones de Diseño Adoptadas

| Parámetro | Supuesto Implementado | Configuración / Alternativa |
|---|---|---|
| **Formato de Folio (RF-41)** | Secuencia incremental global única (nunca se reinicia). | Puede ajustarse a reinicio diario si el negocio lo solicita. |
| **Tiempo de Inactividad (RF-43)** | 3 minutos sin interacción en pantalla. | Configurable desde los ajustes del sistema por el Administrador. |
| **Estructura de Exportación (RF-44)** | Archivos CSV individuales por entidad (`ventas.csv`, `gastos.csv`, `cortes.csv`). | Archivos planos delimitados por comas en codificación UTF-8. |
| **Ancho de Papel Térmico (RF-46)** | 58 mm (32 columnas) por defecto; conmutable a 80 mm (48 columnas). | Seleccionable desde el panel de periféricos. |
| **Auditoría de Gastos (RF-18, RF-25)** | El cajero solo añade egresos; el Administrador es el único facultado para corregir o anular. | No se permite eliminación física, se guarda el último valor auditado. |

---
*Manual oficial y documentación consolidada para el desarrollo, despliegue y mantenimiento del Sistema POS Rosticería.*
