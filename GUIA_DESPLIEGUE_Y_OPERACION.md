# Guía de Despliegue y Operación — Sistema POS Rosticería

Este documento describe el procedimiento de compilación, instalación por ADB y uso operativo de la aplicación POS en la tablet conectada Samsung Galaxy Tab A7 Lite (Android 14).

---

## 1. Requisitos del Entorno

- **Dispositivo:** Tablet Android (Samsung Galaxy Tab A7 Lite `SM-T220`) conectada por cable USB con depuración USB habilitada.
- **Sistema Operativo del PC:** Windows 10/11.
- **Java:** OpenJDK 21 (incluido en Android Studio en `C:\Program Files\Android\Android Studio\jbr`).
- **Android SDK:** Instalado en `C:\Users\sdk\AppData\Local\Android\Sdk`.
- **ADB:** Ubicado en `C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe`.

---

## 2. Comandos de Compilación y Despliegue por ADB

### 2.1 Verificar Tablet Conectada
```powershell
& "C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe" devices
```
Debe responder:
```
List of devices attached
R9JRB091T1J    device
```

### 2.2 Compilar el Proyecto Android (APK Debug)
Desde la raíz del proyecto `c:\Users\sdk\Pictures\rosticeria_pos\android`:
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\sdk\AppData\Local\Android\Sdk"
.\gradlew.bat assembleDebug
```

### 2.3 Instalar APK en la Tablet vía ADB
```powershell
& "C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe" -s R9JRB091T1J install -r app\build\outputs\apk\debug\app-debug.apk
```

### 2.4 Iniciar la Aplicación en la Pantalla de la Tablet
```powershell
& "C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe" -s R9JRB091T1J shell am start -n com.rosticeria.pos/.MainActivity
```

### 2.5 Monitorear Logs en Tiempo Real
```powershell
& "C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe" -s R9JRB091T1J logcat -s "RosticeriaPOS:*"
```

---

## 3. Credenciales Iniciales de Acceso

La base de datos se inicializa automáticamente con dos usuarios de prueba predeterminados:

| Rol | Nombre | PIN por defecto | Funciones habilitadas |
|---|---|---|---|
| **Administrador** | Administrador | `1234` | Catálogo completo, usuarios, corte con diferencias, anulación de ventas, configuración e impresoras. |
| **Cajero** | Cajero Principal | `0000` | Apertura de turno, cobro rápido, captura ciega de gastos y cierre de turno ciego. |

*(Los PINs pueden modificarse en cualquier momento desde el panel de Usuarios por el Administrador).*

---

## 4. Manual de Flujos Operativos

### 4.1 Inicio y Apertura de Turno (Cajero)
1. Al abrir la app, se presenta el teclado táctil numérico de PIN.
2. El cajero ingresa su PIN (`0000`). La app lo reconoce al cuarto dígito automáticamente.
3. Si el cajero no tiene un turno abierto hoy, se abre el modal: **"Apertura de Turno"**.
4. Captura el fondo inicial en caja (ej. `$500.00`) y presiona **"Abrir Turno"**.
5. Se desbloquea la pantalla de ventas lista para cobrar.

### 4.2 Proceso de Venta y Cobro en Mostrador
1. **Seleccionar productos:** Tocar los botones grandes del catálogo (Pollos, Extras, Bebidas).
2. **Ajustar cantidades:** Usar los botones `+` y `-` en el carrito lateral.
3. **Cobrar:** Tocar el botón grande verde **"Cobrar $XXX.XX"**.
4. **Método de pago:** Seleccionar **Efectivo**, **Tarjeta** o **Transferencia**.
   - Si es **Efectivo**, pulsar los botones rápidos de billetes (`$100`, `$200`, `$500`) o digitar la cantidad recibida.
   - El sistema calcula el cambio de inmediato.
5. Tocar **"Confirmar Cobro"**:
   - Se guarda la venta en SQLite de forma atómica.
   - Se genera el folio consecutivo.
   - Se envía automáticamente el ticket a la impresora térmica configurada.

### 4.3 Registro de Gastos Rápidos (Cajero)
1. Desde el menú superior, pulsar el botón **"Registrar Gasto"**.
2. Indicar el motivo (ej. *"Compra de carbón"* o *"Bolsas y papel"*) y el monto.
3. Pulsar **"Guardar Gasto"**.
4. El cajero no ve totales acumulados; el gasto queda registrado para la auditoría del administrador.

### 4.4 Cierre de Turno Ciego (Cajero)
1. Al terminar la jornada, pulsar **"Cerrar Turno"**.
2. La app solicita **únicamente** contar y escribir el dinero en efectivo que hay físicamente en la gaveta.
3. El cajero **no ve** las ventas totales, ni el cálculo esperado, ni si falta o sobra dinero.
4. Al confirmar, el turno pasa a estado `CERRADO` y se cierra la sesión.

### 4.5 Revisión del Corte y Auditoría (Administrador)
1. El Administrador digita su PIN (`1234`).
2. Ingresa a la sección **"Corte de Caja"**.
3. Puede seleccionar cualquier turno cerrado o ver el **Consolidado del Día**.
4. El sistema despliega:
   - Fondo inicial de apertura.
   - Ventas en efectivo, tarjeta y transferencia.
   - Total de gastos registrados.
   - **Efectivo esperado** vs **Efectivo contado**.
   - **Diferencia exacta** (marcada en rojo si hay faltante o verde si hay sobrante).
5. Botón **"Imprimir Corte"** para emitir el resumen físico en la impresora térmica.

### 4.6 Respaldo de Información (CSV)
1. En el panel de Administrador, entrar a **"Exportación"**.
2. Seleccionar el rango de fechas.
3. Pulsar **"Exportar CSV"**. Los archivos de ventas, gastos y cortes se guardan directamente en la carpeta `Descargas/RosticeriaPOS` de la tablet para fácil respaldo en USB o correo.
