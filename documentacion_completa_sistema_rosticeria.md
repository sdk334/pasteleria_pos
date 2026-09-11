# Sistema POS para Rosticería — Documentación Completa

**Plataforma:** Tablet Android 8" (gama económica, 2-3 GB RAM)
**Tecnología:** Kotlin nativo (Jetpack Compose + Room)
**Idioma:** Interfaz y código fuente completamente en español
**Alcance:** Catálogo, cobro, multiusuario con roles, corte de caja e impresión térmica

Este documento consolida los requerimientos, la arquitectura, el modelo de datos y los flujos operativos del sistema. Es la referencia única para el desarrollo.

---

## Índice

1. Requerimientos Funcionales
2. Requerimientos No Funcionales
3. Fuera de alcance (v1)
4. Arquitectura del sistema
5. Modelo de datos
6. Flujos operativos
7. Impresión térmica (detalle técnico)
8. Supuestos adoptados (pendientes que se resolvieron con un valor por defecto)

---

## 1. Requerimientos Funcionales

### 1.1 Catálogo de productos

| ID | Requerimiento |
|----|----------------|
| RF-01 | El sistema debe permitir dar de alta, editar y desactivar productos (nombre, precio, categoría). |
| RF-02 | El sistema debe permitir organizar productos por categorías (ej. Pollos, Extras, Bebidas, Combos). |
| RF-03 | El sistema debe permitir marcar un producto como "no disponible" temporalmente sin eliminarlo del catálogo. |
| RF-04 | El sistema debe mostrar el catálogo como una cuadrícula de botones grandes, optimizada para pantalla táctil. |
| RF-05 | El sistema debe permitir modificadores simples opcionales por producto (ej. tipo de salsa, con/sin algo). |

### 1.2 Módulo de cobro

| ID | Requerimiento |
|----|----------------|
| RF-06 | El sistema debe permitir agregar productos a un carrito de venta tocando los botones del catálogo. |
| RF-07 | El sistema debe permitir modificar la cantidad de cada producto en el carrito antes de cobrar. |
| RF-08 | El sistema debe permitir eliminar productos del carrito antes de finalizar la venta. |
| RF-09 | El sistema debe calcular automáticamente el subtotal y el total de la venta. |
| RF-10 | El sistema debe permitir seleccionar el método de pago: efectivo, tarjeta o transferencia. |
| RF-11 | Si el método de pago es efectivo, el sistema debe calcular el cambio a partir del monto recibido. |
| RF-12 | El sistema debe registrar cada venta con fecha, hora, productos, total y método de pago. |
| RF-13 | El sistema debe permitir cancelar una venta en curso antes de confirmarla. |
| RF-14 | El sistema debe permitir cancelar/anular una venta ya registrada, dejando constancia de la anulación (no debe borrarse del historial). |
| RF-15 | Al confirmar el cobro, el sistema debe generar e imprimir automáticamente el ticket de venta. |

### 1.3 Corte de caja

**Cajero — captura ciega (sin ver cálculos ni totales):**

| ID | Requerimiento |
|----|----------------|
| RF-16 | El sistema debe permitir a cada cajero abrir su propio turno de caja de forma individual (no compartido con otros cajeros), capturando un monto inicial en efectivo. |
| RF-17 | El sistema no debe permitir registrar ventas si no hay un turno de caja abierto. |
| RF-18 | El cajero debe poder registrar los gastos que pagó durante el día (motivo y monto), sin ver totales acumulados de venta ni de caja. Una vez capturado, el gasto no puede ser editado ni eliminado por el cajero; solo el Administrador puede corregirlo o eliminarlo. |
| RF-19 | El sistema debe acumular automáticamente, en segundo plano, el total vendido por cada método de pago durante el turno (sin mostrarlo al cajero). |
| RF-20 | El sistema debe calcular, en segundo plano, el efectivo esperado en caja: apertura + ventas en efectivo − gastos (sin mostrarlo al cajero). |
| RF-21 | Al cerrar su turno, el cajero únicamente debe capturar el efectivo que tiene físicamente en caja; el sistema no debe mostrarle el efectivo esperado, la diferencia, ni ningún desglose de ventas en ese momento. |

**Administrador — visualización y edición del corte:**

| ID | Requerimiento |
|----|----------------|
| RF-22 | El sistema debe calcular automáticamente la diferencia entre el efectivo esperado y el efectivo contado (sobrante/faltante), visible únicamente para el rol Administrador. |
| RF-23 | Al iniciar sesión, el Administrador debe poder ver el corte completo de cualquier turno: ventas totales, desglose por método de pago, gastos registrados, efectivo esperado, efectivo contado y diferencia. |
| RF-24 | El sistema debe permitir imprimir el resumen del corte de caja (disponible solo para el Administrador). |
| RF-25 | El Administrador debe poder modificar cualquier valor del corte (ej. corregir un monto de efectivo o gasto capturado incorrectamente por el cajero); el sistema debe guardar únicamente el valor final modificado, sin conservar el historial de versiones anteriores. |
| RF-26 | El sistema debe permitir al Administrador consultar cortes de días anteriores (fecha, totales, diferencia). |

### 1.4 Impresión

| ID | Requerimiento |
|----|----------------|
| RF-27 | El sistema debe soportar impresión térmica vía Bluetooth (protocolo ESC/POS). |
| RF-28 | El sistema debe soportar impresión térmica vía red local (WiFi, socket TCP al puerto de la impresora). |
| RF-29 | El sistema debe permitir configurar y guardar los datos de conexión de la impresora (dirección MAC o IP). |
| RF-30 | Si la impresión falla, el sistema debe notificar al usuario y permitir reintentar sin duplicar el registro de la venta. |
| RF-31 | El sistema debe permitir reimprimir un ticket de una venta ya registrada. |
| RF-45 | El sistema debe permitir seleccionar y probar la conexión con la impresora térmica desde una pantalla de configuración, antes de operar en el mostrador. |
| RF-46 | El ticket impreso debe generarse en el ancho estándar de papel térmico configurado (58 mm o 80 mm, seleccionable). |

### 1.5 General / Configuración

| ID | Requerimiento |
|----|----------------|
| RF-32 | El sistema debe permitir configurar los datos del negocio que aparecen en el ticket (nombre, dirección, teléfono). |
| RF-33 | El sistema debe funcionar completamente sin conexión a internet (excepto impresión en red, que solo requiere red local). |
| RF-34 | El acceso al sistema debe abrirse únicamente digitando el PIN (sin selección previa de usuario); el sistema debe identificar automáticamente al usuario a partir del PIN ingresado, dado que cada PIN es único. |

### 1.6 Multiusuario y roles

| ID | Requerimiento |
|----|----------------|
| RF-35 | El sistema debe permitir dar de alta, editar y desactivar usuarios, cada uno con nombre, PIN único y rol asignado (Cajero o Administrador). |
| RF-36 | El sistema debe restringir el acceso a funciones según el rol del usuario autenticado (ej. solo Administrador puede editar catálogo, anular ventas o ver cortes de otros usuarios/días anteriores). |
| RF-37 | Cada venta y movimiento de caja registrado debe quedar asociado al usuario que lo realizó, de forma automática según el PIN con el que inició sesión. |
| RF-38 | El sistema debe permitir al Administrador generar el corte de caja tanto por turno/usuario individual como de forma consolidada (todos los turnos del día). |
| RF-39 | Si se digita un PIN que no corresponde a ningún usuario activo, el sistema debe rechazar el acceso sin indicar si el error fue el PIN o el usuario (para no dar pistas a intentos no autorizados). |
| RF-40 | La sesión iniciada con el PIN debe mantenerse activa hasta que el usuario cierre su turno de caja o bloquee manualmente la app. |
| RF-41 | El sistema debe asignar un folio consecutivo único a cada venta, usado para trazabilidad y para impresión en el ticket. |
| RF-42 | Si la app se cierra de forma inesperada o la tablet se apaga con un turno de caja abierto, el sistema debe reanudar automáticamente ese turno al reabrir la app, sin perder los movimientos ya registrados. |
| RF-43 | El sistema debe bloquear la sesión automáticamente tras un periodo de inactividad configurable, solicitando el PIN nuevamente para continuar. |
| RF-44 | El Administrador debe poder exportar manualmente la información de ventas, gastos y cortes a un archivo (CSV/Excel) para respaldo fuera de la tablet. |

---

## 2. Requerimientos No Funcionales

| ID | Categoría | Requerimiento |
|----|-----------|----------------|
| RNF-01 | Rendimiento | El sistema debe responder a una interacción táctil (agregar producto, calcular total) en menos de 300 ms en el hardware objetivo (tablet 2-3 GB RAM). |
| RNF-02 | Rendimiento | El registro de una venta completa (guardado en base de datos) no debe tomar más de 1 segundo. |
| RNF-03 | Disponibilidad | El sistema debe operar de forma 100% funcional sin conexión a internet, dependiendo únicamente de almacenamiento local. |
| RNF-04 | Confiabilidad | Ninguna venta confirmada debe perderse ante un cierre inesperado de la app o corte de energía (persistencia inmediata en base de datos local). |
| RNF-05 | Usabilidad | La interfaz debe operarse completamente con los dedos, con elementos táctiles de tamaño mínimo recomendado (48dp), sin necesidad de teclado físico. |
| RNF-06 | Usabilidad | El flujo de cobro (desde seleccionar productos hasta imprimir ticket) no debe requerir más de 3 pantallas/pasos. |
| RNF-07 | Compatibilidad | El sistema debe funcionar en Android 12 o superior, incluyendo variantes "Go edition". |
| RNF-08 | Compatibilidad | El sistema debe operar correctamente en tablets con 2 GB de RAM y almacenamiento reducido (32 GB). |
| RNF-09 | Portabilidad | El módulo de impresión debe estar desacoplado del módulo de cobro (interfaz común), permitiendo agregar otros medios de conexión a futuro sin modificar la lógica de negocio. |
| RNF-10 | Integridad de datos | Los cortes de caja cerrados deben ser editables únicamente por el rol Administrador; el rol Cajero no debe tener forma de modificar un corte ya cerrado bajo ninguna circunstancia. |
| RNF-11 | Seguridad | El acceso a funciones sensibles (cancelar ventas, editar catálogo, cerrar caja) debe requerir el PIN/usuario configurado. |
| RNF-12 | Mantenibilidad | El código debe seguir una arquitectura por capas (UI - ViewModel - Repositorio - Base de datos) para facilitar cambios futuros sin romper otros módulos. |
| RNF-13 | Escalabilidad | El modelo de datos debe permitir agregar en el futuro más métodos de pago, sucursales o usuarios sin rediseñar la base de datos existente. |
| RNF-14 | Consumo de recursos | La app no debe exceder un uso de batería y memoria que impida operar la tablet durante una jornada completa (10-12 horas) sin recarga. |
| RNF-15 | Recuperación ante fallos | Si la impresora no responde, el sistema debe permitir continuar operando (la venta ya debe estar guardada antes de intentar imprimir). |
| RNF-16 | Seguridad | Los PIN de usuario deben almacenarse cifrados/hasheados en la base de datos local, nunca en texto plano. |
| RNF-17 | Seguridad | El sistema debe limitar los intentos fallidos consecutivos de PIN (ej. bloqueo temporal tras 5 intentos) para dificultar ataques de fuerza bruta sobre un PIN corto. |
| RNF-18 | Localización | Toda la interfaz de usuario (textos, botones, mensajes de error, tickets impresos) debe estar completamente en español. |
| RNF-19 | Mantenibilidad | El código fuente completo (nombres de variables, funciones, clases, comentarios) debe redactarse en español para facilitar el mantenimiento por el equipo de desarrollo local. |
| RNF-20 | Portabilidad de datos | El archivo de exportación (CSV/Excel) debe generarse en un formato abierto, legible por herramientas de oficina comunes, y guardarse en un almacenamiento accesible desde fuera de la app (ej. carpeta de descargas de la tablet). |
| RNF-21 | Compatibilidad de impresión | El sistema debe generar los tickets siguiendo el estándar ESC/POS, compatible con la mayoría de impresoras térmicas comerciales de 58 mm y 80 mm. |

---

## 3. Fuera de alcance (v1)

- Control de inventario o mermas
- Manejo de múltiples sucursales o sincronización en la nube
- Procesamiento de pagos con tarjeta integrado (solo se registra como método, no se procesa)
- Reportes analíticos avanzados (más allá del corte diario y consolidado)
- Recuperación de PIN vía correo/SMS u otro medio remoto (el restablecimiento de PIN olvidado debe hacerlo el Administrador manualmente)

---

## 4. Arquitectura del sistema

El sistema se construye en capas, siguiendo el patrón usado en apps Android modernas (RNF-12), adaptado con nombres en español:

```
┌───────────────────────────────────────────────────────┐
│  CAPA DE PRESENTACIÓN (UI)                             │
│  Jetpack Compose — Pantallas táctiles                  │
│  PantallaAcceso, PantallaCobro, PantallaTurno,         │
│  PantallaCorte, PantallaCatalogo, PantallaConfiguracion │
└───────────────────────────────────────────────────────┘
                        │
                        ▼
┌───────────────────────────────────────────────────────┐
│  CAPA DE VISTA-MODELO (ViewModel)                      │
│  Un ViewModel por pantalla. Mantiene el estado en      │
│  memoria y decide qué puede ver/hacer el usuario según │
│  su rol (Cajero / Administrador).                      │
└───────────────────────────────────────────────────────┘
                        │
                        ▼
┌───────────────────────────────────────────────────────┐
│  CAPA DE DOMINIO (Repositorios)                        │
│  Contiene TODAS las reglas de negocio:                 │
│  - Validar turno abierto antes de vender (RF-17)       │
│  - Impedir que el cajero edite un gasto (RF-18)        │
│  - Calcular efectivo esperado y diferencia (RF-20,22)  │
│  - Restringir visibilidad del corte por rol (RF-23)    │
│  RepositorioUsuario, RepositorioProducto,               │
│  RepositorioTurno, RepositorioVenta,                    │
│  RepositorioGasto, RepositorioCorte                     │
└───────────────────────────────────────────────────────┘
                 │                        │
                 ▼                        ▼
┌─────────────────────────┐   ┌───────────────────────────┐
│  CAPA DE DATOS           │   │  MÓDULO DE IMPRESIÓN       │
│  Room (SQLite local)     │   │  Interfaz común de         │
│  Entidades + DAOs +      │   │  impresión, con dos        │
│  Base de datos           │   │  implementaciones:         │
│  (persistencia offline)  │   │  - Impresión por Bluetooth │
│                          │   │  - Impresión por WiFi/TCP  │
│                          │   │  Protocolo: ESC/POS         │
└─────────────────────────┘   └───────────────────────────┘
```

**Módulos transversales** (usados por varias capas, no exclusivos de una sola):

| Módulo | Responsabilidad |
|--------|------------------|
| Módulo de Seguridad | Hash y verificación de PIN, control de intentos fallidos, bloqueo por inactividad (RNF-16, RNF-17, RF-43). |
| Módulo de Exportación | Genera los archivos CSV de respaldo a partir de los repositorios (RF-44, RNF-20). |
| Módulo de Sesión | Mantiene en memoria quién inició sesión y su rol, para que ViewModels y Repositorios lo consulten sin repetir lógica (RF-36, RF-37, RF-40). |

**Justificación de la separación:**

- La lógica de "quién puede ver qué" (roles) vive en el Repositorio, **no en la pantalla**. Esto evita que alguien elimine un botón de la UI y aun así pueda acceder a la función por otro camino — la restricción real está en la capa que toca la base de datos.
- El Módulo de Impresión está aislado detrás de una interfaz común para que cambiar de Bluetooth a WiFi (o agregar otro tipo de impresora a futuro) no obligue a tocar el módulo de cobro (RNF-09).
- Toda la persistencia es local (Room), sin llamadas a servidores externos, cumpliendo el requisito de operación 100% offline (RNF-03).

---

## 5. Modelo de datos

### 5.1 Diagrama conceptual de relaciones

```
Usuario (1) ──────< (N) Turno
Turno   (1) ──────< (N) Venta
Turno   (1) ──────< (N) Gasto
Turno   (1) ──────  (1) Corte      [se genera al cerrar el turno]
Venta   (1) ──────< (N) DetalleVenta
Producto(1) ──────< (N) DetalleVenta
Usuario (1) ──────< (N) Gasto      [como creador del gasto]
```

### 5.2 Diccionario de entidades

**Usuario**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| nombre | texto | Nombre del cajero o administrador |
| pinHash | texto | PIN cifrado/hasheado (RNF-16) |
| rol | enumerado | `CAJERO` o `ADMINISTRADOR` |
| activo | booleano | Permite desactivar sin borrar historial |

**Producto**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| nombre | texto | Ej. "Pollo entero" |
| categoria | texto | Ej. "Pollos", "Extras" |
| precio | decimal | Precio vigente |
| disponible | booleano | Oculta del catálogo sin borrar |

**Turno**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| usuarioId | referencia → Usuario | Cajero dueño del turno |
| fechaApertura | fecha/hora | Momento de apertura |
| fechaCierre | fecha/hora (opcional) | Vacío mientras está abierto |
| montoApertura | decimal | Efectivo con el que abrió caja |
| efectivoContado | decimal (opcional) | Declarado por el cajero al cerrar |
| estado | enumerado | `ABIERTO` o `CERRADO` |

**Venta**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| folio | consecutivo único | Impreso en el ticket (RF-41) |
| turnoId | referencia → Turno | Turno en el que se realizó |
| fecha | fecha/hora | Momento de la venta |
| total | decimal | Total cobrado |
| metodoPago | enumerado | `EFECTIVO`, `TARJETA`, `TRANSFERENCIA` |
| anulada | booleano | Cancelación sin borrar el registro |

**DetalleVenta**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| ventaId | referencia → Venta | Venta a la que pertenece |
| productoId | referencia → Producto | Producto vendido |
| cantidad | entero | Unidades vendidas |
| precioUnitario | decimal | Precio copiado al momento de la venta |

**Gasto**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| turnoId | referencia → Turno | Turno en el que se registró |
| motivo | texto | Ej. "Compra de gas" |
| monto | decimal | Monto del gasto |
| fecha | fecha/hora | Momento del registro |
| creadoPorUsuarioId | referencia → Usuario | Cajero que lo capturó |
| modificadoPorAdministrador | booleano | Si un Admin corrigió el valor |

**Corte**

| Campo | Tipo | Descripción |
|-------|------|-------------|
| id | identificador | Llave primaria |
| turnoId | referencia → Turno (única) | Un turno, un corte máximo |
| totalVentasEfectivo | decimal | Suma de ventas en efectivo |
| totalVentasTarjeta | decimal | Suma de ventas con tarjeta |
| totalVentasTransferencia | decimal | Suma de ventas por transferencia |
| totalGastos | decimal | Suma de gastos del turno |
| efectivoEsperado | decimal | Apertura + ventas efectivo − gastos |
| efectivoContado | decimal | Declarado por el cajero |
| diferencia | decimal | esperado − contado |
| generadoEn | fecha/hora | Momento del cálculo |

### 5.3 Visibilidad por rol

| Entidad / Dato | Cajero | Administrador |
|-----------------|--------|----------------|
| Producto | Solo lectura para vender | Lectura y edición |
| Venta / DetalleVenta | Crear y cobrar | Crear, cobrar, anular, ver todas |
| Turno | Abre y cierra el suyo (captura ciega) | Ve todos, abiertos y cerrados |
| Gasto | Crear (sin editar/eliminar después) | Crear, editar, eliminar cualquiera |
| Corte | Sin acceso | Ver, generar y modificar |
| Exportación CSV | Sin acceso | Exportar ventas, gastos y cortes |

---

## 6. Flujos operativos

### 6.1 Inicio de sesión

1. La app muestra un teclado numérico para digitar el PIN (sin pedir nombre de usuario).
2. El sistema busca si el PIN corresponde a un usuario activo.
3. Si coincide, se abre la sesión con el rol de ese usuario (Cajero o Administrador) y se registra en el Módulo de Sesión.
4. Si no coincide, se muestra un mensaje genérico de error (RF-39), sin indicar si el problema fue el PIN o que no existe ese usuario.
5. Tras 5 intentos fallidos consecutivos, el acceso se bloquea temporalmente (RNF-17).

### 6.2 Apertura de turno (Cajero)

1. El Cajero inicia sesión con su PIN.
2. Si no tiene un turno abierto, el sistema le pide capturar el monto inicial de efectivo.
3. Se crea el registro de Turno en estado `ABIERTO`, asociado a ese Cajero.
4. El sistema habilita el módulo de cobro (antes de esto, cualquier intento de vender se bloquea — RF-17).

### 6.3 Cobro (venta)

1. El Cajero selecciona productos desde la cuadrícula del catálogo.
2. Ajusta cantidades o elimina productos del carrito.
3. El sistema calcula el subtotal y total en tiempo real.
4. El Cajero selecciona el método de pago.
5. Si es efectivo, captura el monto recibido; el sistema calcula el cambio.
6. Al confirmar, el sistema:
   - Genera un folio consecutivo.
   - Guarda la Venta y su DetalleVenta.
   - Envía el ticket a la impresora térmica configurada.
7. Si la impresión falla, la venta ya quedó guardada; se ofrece reintentar la impresión sin duplicar el registro (RF-30).

### 6.4 Registro de gasto (Cajero)

1. Desde una pantalla simple, el Cajero captura motivo y monto del gasto.
2. El sistema guarda el gasto asociado a su turno actual, sin mostrarle ningún total acumulado.
3. El gasto queda fijo: el Cajero ya no puede editarlo ni eliminarlo.

### 6.5 Cierre de turno (Cajero) — captura ciega

1. El Cajero elige "Cerrar turno".
2. El sistema únicamente le pide capturar el efectivo que tiene físicamente en la caja.
3. El sistema cambia el estado del Turno a `CERRADO` y guarda ese valor.
4. En ningún momento se le muestra al Cajero el total de ventas, el efectivo esperado ni la diferencia.
5. En segundo plano (sin mostrarlo), el sistema ya tiene disponible todo lo necesario para que el Administrador genere el Corte.

### 6.6 Corte de caja (Administrador)

1. El Administrador inicia sesión con su PIN.
2. Selecciona un turno cerrado (propio o de cualquier cajero) para revisar.
3. El sistema calcula y muestra: ventas por método de pago, gastos, efectivo esperado, efectivo contado y diferencia.
4. El Administrador puede corregir cualquier valor si detecta un error; el sistema sobrescribe el dato (sin conservar historial de versiones).
5. El Administrador puede imprimir el resumen del corte.
6. El Administrador puede consultar cortes de días anteriores o generar un consolidado de todos los turnos del día.

### 6.7 Impresión de ticket (venta o corte)

1. El sistema arma el contenido del ticket según la plantilla correspondiente (ver sección 7.3).
2. Se envía al método de conexión configurado (Bluetooth o WiFi).
3. Si la impresora no responde:
   - El dato ya guardado (venta o corte) no se pierde.
   - Se notifica el error al usuario.
   - Se ofrece reintentar la impresión.
4. Cualquier ticket ya impreso puede reimprimirse después desde el historial (RF-31), sin generar un nuevo folio.

### 6.8 Exportación de respaldo (Administrador)

1. El Administrador entra a la pantalla de exportación.
2. Selecciona el rango de fechas a exportar.
3. El sistema genera los archivos CSV (ventas, gastos, cortes) y los guarda en una carpeta accesible de la tablet.
4. El Administrador puede mover ese archivo a otro dispositivo (USB, correo, nube) por fuera de la app.

### 6.9 Bloqueo por inactividad

1. Si no hay interacción táctil durante el tiempo configurado, el sistema bloquea la sesión activa.
2. Se solicita el PIN nuevamente para continuar donde se quedó (el carrito en curso, si existía, se conserva).

### 6.10 Reanudación tras cierre inesperado

1. Si la app se cierra o la tablet se apaga con un turno `ABIERTO`, al reabrir la app el sistema detecta ese turno.
2. Se reanuda automáticamente sin pedir abrir un turno nuevo, y sin perder ventas o gastos ya registrados.

---

## 7. Impresión térmica (detalle técnico)

### 7.1 Protocolo

- Estándar **ESC/POS**, compatible con la gran mayoría de impresoras térmicas comerciales de 58 mm y 80 mm (RF-46, RNF-21).
- El contenido del ticket se arma como una secuencia de comandos de texto, corte de papel y, opcionalmente, apertura de cajón de dinero si la impresora lo soporta.

### 7.2 Medios de conexión soportados

| Medio | Cuándo usarlo | Cómo se localiza la impresora |
|-------|----------------|-------------------------------|
| Bluetooth | Impresora física en el mismo mostrador | Dirección MAC, emparejada una sola vez desde Configuración |
| WiFi / red local | Impresora en otra parte del local, o si se prefiere sin cables | Dirección IP fija de la impresora + puerto (normalmente 9100) |

El módulo de impresión (capa de arquitectura, sección 4) expone una sola interfaz común, de modo que el módulo de cobro no necesita saber cuál de los dos medios está en uso.

### 7.3 Contenido de los tickets

**Ticket de venta:**

- Encabezado: nombre del negocio, dirección y teléfono (configurables — RF-32).
- Folio consecutivo, fecha y hora.
- Nombre del Cajero que realizó la venta.
- Detalle: cantidad, nombre del producto, precio unitario, subtotal por línea.
- Total de la venta.
- Método de pago; si es efectivo, monto recibido y cambio.
- Pie de página: mensaje de agradecimiento configurable.

**Resumen de corte (solo lo imprime el Administrador):**

- Datos del turno: cajero, fecha de apertura y cierre.
- Monto de apertura.
- Total de ventas por método de pago (efectivo, tarjeta, transferencia).
- Total de gastos registrados.
- Efectivo esperado, efectivo contado y diferencia.
- Nombre del Administrador que generó el corte y fecha/hora de generación.

### 7.4 Manejo de errores de impresión

1. La venta o el corte **siempre se guardan primero** en la base de datos local; la impresión es un paso posterior e independiente (RNF-15).
2. Si la impresora no responde (apagada, sin papel, fuera de rango Bluetooth, IP inalcanzable), el sistema muestra un aviso claro y ofrece "Reintentar impresión".
3. Reintentar nunca genera un folio nuevo ni duplica el registro de venta; solo reenvía el mismo contenido a la impresora.
4. Existe una opción manual de "Reimprimir" disponible desde el historial de ventas y desde el historial de cortes, para cualquier ticket ya emitido anteriormente.

---

## 8. Supuestos adoptados

Estos puntos no estaban definidos y se resolvieron con un valor por defecto razonable. Están marcados aquí para que se confirmen o se ajusten antes de codificar:

| Punto | Supuesto adoptado | Alternativa si se requiere cambiar |
|-------|---------------------|--------------------------------------|
| Formato del folio (RF-41) | Consecutivo **global**, nunca se reinicia (ni por día ni por turno) | Podría reiniciarse cada día o cada turno si se prefiere |
| Contenido del ticket de venta | Ver sección 7.3 | Se puede quitar o agregar campos (ej. datos fiscales) |
| Tiempo de inactividad (RF-43) | 3 minutos sin interacción táctil | Configurable por el Administrador desde ajustes |
| Estructura de exportación (RF-44) | Tres archivos CSV separados (ventas, gastos, cortes) por rango de fechas | Podría ser un solo archivo consolidado con pestañas si se usa Excel en vez de CSV |
| Ancho de papel térmico (RF-46) | Seleccionable entre 58 mm y 80 mm desde Configuración | — |

---

*Documento único de referencia para el desarrollo del sistema. Cualquier cambio a un requerimiento, flujo o regla de negocio debe reflejarse aquí antes de modificar el código.*
