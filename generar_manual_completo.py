# -*- coding: utf-8 -*-
"""
generar_manual_completo.py
Generador del Manual de Usuario Oficial en HTML y compilación a PDF de alta resolución
utilizando Google Chrome Headless con paginación exacta de 15 páginas, capturas
optimizadas sin fondo negro excesivo y tipografía clara y legible.
"""

import os
import base64
import subprocess
from PIL import Image

BRAIN_DIR = r"C:\Users\sdk\.gemini\antigravity-ide\brain\f8c2f7b7-9339-4660-a12f-f3d7ff9c61fd"
OUTPUT_HTML = r"c:\Users\sdk\Pictures\rosticeria_pos\manual_usuario.html"
OUTPUT_PDF = r"c:\Users\sdk\Pictures\rosticeria_pos\Manual_de_Usuario_Rosticeria_POS.pdf"
CHROME_PATH = r"C:\Program Files\Google\Chrome\Application\chrome.exe"

def ensure_cropped_modals():
    """Genera versiones recortadas de los modales para eliminar el fondo negro circundante."""
    crops = {
        "crop_modificadores.png": ("tablet_modal_modificadores_opened_verified.png", (335, 90, 1005, 710)),
        "crop_cobro.png": ("tablet_modal_cobro_multimodal.png", (300, 60, 1040, 740)),
        "crop_apertura.png": ("tablet_modal_apertura_turno.png", (335, 175, 1005, 620)),
        "crop_cierre.png": ("tablet_modal_cierre_ciego.png", (335, 180, 1005, 615)),
        "crop_gasto.png": ("tablet_modal_registro_gasto.png", (335, 160, 1005, 635)),
        "crop_ajuste.png": ("tablet_corte_ajustar_modal.png", (335, 155, 1005, 645)),
        "crop_anular.png": ("tablet_modal_anular_venta.png", (335, 215, 1005, 580)),
        "crop_producto.png": ("tablet_modal_producto.png", (335, 105, 1005, 690)),
        "crop_activacion.png": ("tablet_pantalla_activacion.png", (245, 20, 1095, 765)),
        "crop_teclado_pin.png": ("tablet_toast_inferior_izq.png", (810, 100, 1315, 740)),
        "crop_toast_inactividad.png": ("tablet_bloqueo_inactividad.png", (15, 695, 486, 775)),
    }
    for out_name, (src_name, box) in crops.items():
        src_path = os.path.join(BRAIN_DIR, src_name)
        out_path = os.path.join(BRAIN_DIR, out_name)
        if os.path.exists(src_path):
            im = Image.open(src_path)
            cropped = im.crop(box)
            cropped.save(out_path, "PNG")

def b64_img(filename):
    path = os.path.join(BRAIN_DIR, filename)
    if not os.path.exists(path):
        print(f"Advertencia: No existe {path}")
        return ""
    with open(path, "rb") as f:
        data = f.read()
    return f"data:image/png;base64,{base64.b64encode(data).decode('utf-8')}"

def main():
    print("Asegurando recortes nítidos de modales e interfaces...")
    ensure_cropped_modals()

    print("Cargando capturas en Base64...")
    img_act = b64_img("crop_activacion.png")
    img_pin = b64_img("crop_teclado_pin.png")
    img_bloq = b64_img("crop_toast_inactividad.png")
    img_pos = b64_img("tablet_pos_cart_notes.png")
    img_pos_full = b64_img("tablet_pantalla_rosticeria.png")
    img_mod = b64_img("crop_modificadores.png")
    img_apertura = b64_img("crop_apertura.png")
    img_cobro = b64_img("crop_cobro.png")
    img_cierre = b64_img("crop_cierre.png")
    img_gasto = b64_img("crop_gasto.png")
    img_corte = b64_img("tablet_corte_consolidado.png")
    img_ajuste = b64_img("crop_ajuste.png")
    img_anular = b64_img("crop_anular.png")
    img_cat = b64_img("tablet_pantalla_catalogo.png")
    img_prod = b64_img("crop_producto.png")
    img_usr = b64_img("tablet_pantalla_usuarios.png")
    img_cfg1 = b64_img("tablet_pantalla_ajustes.png")
    img_cfg2 = b64_img("tablet_ajustes_licencia_export.png")

    print("Generando estructura HTML con marcos claros y modales maximizados...")

    html = f"""<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8">
<title>Manual de Usuario — Rosticería POS</title>
<style>
  @import url('https://fonts.googleapis.com/css2?family=Outfit:wght@400;600;700;800;900&family=Inter:wght@400;500;600;700&family=JetBrains+Mono:wght@500;700&display=swap');

  @page {{
    size: letter portrait;
    margin: 10mm 12mm 10mm 12mm;
  }}

  * {{
    box-sizing: border-box;
    margin: 0;
    padding: 0;
  }}

  body {{
    font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
    color: #1e293b;
    background-color: #ffffff;
    line-height: 1.48;
    font-size: 13px;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }}

  /* CONTENEDOR DE PÁGINA EXACTA */
  .pagina {{
    page-break-after: always;
    height: 258mm;
    max-height: 258mm;
    position: relative;
    overflow: hidden;
    display: flex;
    flex-direction: column;
    justify-content: flex-start;
  }}
  .pagina:last-child {{
    page-break-after: avoid;
  }}

  /* PORTADA */
  .portada {{
    height: 258mm;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    padding: 22mm 18mm 20mm 18mm;
    background: linear-gradient(145deg, #130f0c 0%, #221711 50%, #17110e 100%);
    color: #ffffff;
    border-radius: 12px;
    position: relative;
    overflow: hidden;
    border: 3px solid #ea580c;
  }}

  .portada::before {{
    content: "";
    position: absolute;
    top: -100px;
    right: -100px;
    width: 400px;
    height: 400px;
    background: radial-gradient(circle, rgba(245, 158, 11, 0.25) 0%, rgba(234, 88, 12, 0.08) 70%, transparent 100%);
    border-radius: 50%;
  }}

  .portada-badge {{
    display: inline-block;
    background: rgba(245, 158, 11, 0.18);
    border: 1.5px solid #f59e0b;
    color: #f59e0b;
    padding: 6px 18px;
    border-radius: 30px;
    font-size: 12px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 2px;
    margin-bottom: 24px;
  }}

  .portada-logo {{
    font-size: 64px;
    line-height: 1;
    margin-bottom: 12px;
  }}

  .portada-titulo-negocio {{
    font-family: 'Outfit', sans-serif;
    font-size: 44px;
    font-weight: 900;
    letter-spacing: -0.5px;
    color: #f59e0b;
    margin-bottom: 6px;
    text-shadow: 0 2px 12px rgba(245, 158, 11, 0.35);
  }}

  .portada-sublema {{
    font-size: 15px;
    color: #e5e7eb;
    font-style: italic;
    margin-bottom: 40px;
  }}

  .portada-titulo-manual {{
    font-family: 'Outfit', sans-serif;
    font-size: 34px;
    font-weight: 800;
    line-height: 1.2;
    color: #ffffff;
    border-left: 6px solid #ea580c;
    padding-left: 18px;
    margin-bottom: 18px;
  }}

  .portada-desc {{
    font-size: 14.5px;
    color: #d1d5db;
    max-width: 600px;
    line-height: 1.65;
  }}

  .portada-footer {{
    border-top: 1px solid rgba(255, 255, 255, 0.2);
    padding-top: 18px;
    display: flex;
    justify-content: space-between;
    align-items: flex-end;
    font-size: 12px;
    color: #9ca3af;
  }}

  .portada-footer strong {{
    color: #f3f4f6;
    display: block;
    font-size: 13.5px;
    margin-bottom: 3px;
  }}

  /* ENCABEZADOS Y TEXTOS */
  h1.capitulo-titulo {{
    font-family: 'Outfit', sans-serif;
    font-size: 21px;
    font-weight: 800;
    color: #0f172a;
    border-bottom: 2.5px solid #f59e0b;
    padding-bottom: 5px;
    margin-bottom: 10px;
    display: flex;
    align-items: center;
    gap: 10px;
  }}

  h2.seccion-subtitulo {{
    font-family: 'Outfit', sans-serif;
    font-size: 15.5px;
    font-weight: 700;
    color: #ea580c;
    margin-top: 10px;
    margin-bottom: 6px;
  }}

  p {{
    margin-bottom: 8px;
    color: #334155;
    text-align: justify;
    font-size: 13px;
    line-height: 1.48;
  }}

  /* BADGES & PILLS */
  .badge-cap {{
    background: #1e293b;
    color: #f59e0b;
    font-size: 11px;
    font-weight: 800;
    padding: 3px 8px;
    border-radius: 5px;
    letter-spacing: 0.5px;
  }}

  /* CAJAS DE INFORMACIÓN */
  .caja-destacada {{
    background: #fffbeb;
    border-left: 4px solid #f59e0b;
    padding: 9px 14px;
    border-radius: 0 8px 8px 0;
    margin: 8px 0;
    font-size: 12.5px;
    line-height: 1.45;
  }}
  .caja-destacada strong {{ color: #92400e; }}

  .caja-alerta {{
    background: #fef2f2;
    border-left: 4px solid #ef4444;
    padding: 9px 14px;
    border-radius: 0 8px 8px 0;
    margin: 8px 0;
    font-size: 12.5px;
    line-height: 1.45;
  }}
  .caja-alerta strong {{ color: #991b1b; }}

  .caja-pro-tip {{
    background: #ecfdf5;
    border-left: 4px solid #10b981;
    padding: 9px 14px;
    border-radius: 0 8px 8px 0;
    margin: 8px 0;
    font-size: 12.5px;
    line-height: 1.45;
  }}
  .caja-pro-tip strong {{ color: #065f46; }}

  /* PASOS NUMERADOS */
  .lista-pasos {{
    list-style: none;
    counter-reset: paso;
    margin: 8px 0;
  }}

  .lista-pasos li {{
    position: relative;
    padding-left: 32px;
    margin-bottom: 8px;
    font-size: 12.5px;
    line-height: 1.45;
    color: #334155;
  }}

  .lista-pasos li::before {{
    counter-increment: paso;
    content: counter(paso);
    position: absolute;
    left: 0;
    top: 1px;
    width: 22px;
    height: 22px;
    background: #ea580c;
    color: #ffffff;
    font-weight: 700;
    font-size: 11.5px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    font-family: 'Outfit', sans-serif;
  }}

  /* TABLAS EDITORIALES */
  table.tabla-manual {{
    width: 100%;
    border-collapse: collapse;
    margin: 8px 0;
    font-size: 12px;
  }}

  table.tabla-manual th {{
    background: #1e293b;
    color: #f59e0b;
    padding: 7px 10px;
    text-align: left;
    font-weight: 700;
    border: 1px solid #334155;
  }}

  table.tabla-manual td {{
    padding: 6px 10px;
    border: 1px solid #e2e8f0;
    color: #334155;
  }}

  table.tabla-manual tr:nth-child(even) td {{
    background: #f8fafc;
  }}

  /* NUEVOS MARCOS CLAROS Y ELEGANTES (MOCKUPS SIN FONDO NEGRO) */
  .marco-captura {{
    background: #ffffff;
    border-radius: 10px;
    padding: 6px;
    margin: 8px auto;
    border: 1.5px solid #e2e8f0;
    box-shadow: 0 3px 12px rgba(0, 0, 0, 0.06);
    display: flex;
    flex-direction: column;
    align-items: center;
    width: fit-content;
    max-width: 100%;
  }}

  .marco-captura img {{
    max-width: 100%;
    height: auto;
    display: block;
    border-radius: 6px;
    border: 1px solid #cbd5e1;
    background: transparent;
  }}

  .captura-pie {{
    font-size: 11px;
    color: #475569;
    text-align: center;
    margin-top: 5px;
    font-weight: 500;
    width: 100%;
  }}

  .captura-pie strong {{
    color: #ea580c;
  }}

  /* GRID 2 COLUMNAS */
  .grid-2 {{
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 16px;
    align-items: center;
    margin: 8px 0;
  }}

  /* ÍNDICE */
  .indice-contenedor {{
    background: #f8fafc;
    border: 1px solid #e2e8f0;
    border-radius: 10px;
    padding: 12px 18px;
    margin: 10px 0 14px 0;
  }}

  .indice-fila {{
    display: flex;
    justify-content: space-between;
    align-items: center;
    padding: 5.5px 0;
    border-bottom: 1px dotted #cbd5e1;
    font-size: 12.5px;
  }}

  .indice-fila:last-child {{
    border-bottom: none;
  }}

  .indice-num {{
    font-weight: 700;
    color: #ea580c;
    margin-right: 8px;
    font-size: 13px;
  }}

  .indice-titulo {{
    color: #1e293b;
    font-weight: 600;
  }}

  .codigo-inline {{
    font-family: 'JetBrains Mono', monospace;
    background: #f1f5f9;
    padding: 1.5px 5px;
    border-radius: 4px;
    font-size: 11px;
    color: #b45309;
    border: 1px solid #e2e8f0;
  }}

  /* HEADER Y FOOTER DE PÁGINA IMPRESA */
  .header-pagina {{
    display: flex;
    justify-content: space-between;
    align-items: center;
    font-size: 10.5px;
    color: #64748b;
    border-bottom: 1px solid #e2e8f0;
    padding-bottom: 4px;
    margin-bottom: 10px;
    text-transform: uppercase;
    letter-spacing: 0.8px;
  }}

  .header-pagina span.marca {{
    color: #ea580c;
    font-weight: 700;
  }}

  .footer-pagina {{
    margin-top: auto;
    padding-top: 6px;
    display: flex;
    justify-content: space-between;
    align-items: center;
    font-size: 10.5px;
    color: #64748b;
    border-top: 1px solid #e2e8f0;
  }}
</style>
</head>
<body>

  <!-- PÁGINA 1: PORTADA EJECUTIVA -->
  <div class="pagina">
    <div class="portada">
      <div>
        <div class="portada-badge">Documento Oficial &bull; Versión 2.0 Enterprise</div>
        <div class="portada-logo">🍗</div>
        <div class="portada-titulo-negocio">ROSTICERÍA POS</div>
        <div class="portada-sublema">"Sistema de Punto de Venta Especializado y Control Operativo"</div>
        
        <div class="portada-titulo-manual">
          MANUAL DE USUARIO<br>
          Y GUÍA DE OPERACIÓN
        </div>
        <p class="portada-desc">
          Guía integral paso a paso para personal de mostrador, cajeros, supervisores y propietarios. 
          Incluye control de acceso seguro, ventas táctiles, notas de cocina, cierres ciegos, cortes consolidados, 
          auditoría financiera, gestión de inventario y activación criptográfica 100% offline.
        </p>
      </div>

      <div class="portada-footer">
        <div>
          <strong>SISTEMA POS TÁCTIL PARA ROSTICERÍAS</strong>
          Terminal Táctil POS &bull; Arquitectura 100% Fuera de Línea
        </div>
        <div style="text-align: right;">
          <strong>Edición 2026</strong>
          Documentación Operativa y de Soporte
        </div>
      </div>
    </div>
  </div>

  <!-- PÁGINA 2: ÍNDICE Y FILOSOFÍA -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Manual de Usuario &bull; Rosticería POS</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">ÍNDICE</span> Contenido General del Manual</h1>
    
    <div class="indice-contenedor">
      <div class="indice-fila"><div><span class="indice-num">01.</span> <span class="indice-titulo">Introducción y Arquitectura Fuera de Línea (Offline)</span></div><span>Pág. 3</span></div>
      <div class="indice-fila"><div><span class="indice-num">02.</span> <span class="indice-titulo">Activación del Sistema y Registro de Terminal</span></div><span>Pág. 4</span></div>
      <div class="indice-fila"><div><span class="indice-num">03.</span> <span class="indice-titulo">Control de Acceso por PIN y Bloqueo por Inactividad</span></div><span>Pág. 5</span></div>
      <div class="indice-fila"><div><span class="indice-num">04.</span> <span class="indice-titulo">Gestión de Turnos: Apertura y Cierre Ciego de Gaveta</span></div><span>Pág. 6</span></div>
      <div class="indice-fila"><div><span class="indice-num">05.</span> <span class="indice-titulo">Punto de Venta Mostrador: Catálogo, Carrito y Modificadores</span></div><span>Pág. 7</span></div>
      <div class="indice-fila"><div><span class="indice-num">06.</span> <span class="indice-titulo">Cobro Multimodal (Efectivo, Tarjeta, Transferencia) y Tickets</span></div><span>Pág. 8</span></div>
      <div class="indice-fila"><div><span class="indice-num">07.</span> <span class="indice-titulo">Control de Gastos y Salidas de Efectivo</span></div><span>Pág. 9</span></div>
      <div class="indice-fila"><div><span class="indice-num">08.</span> <span class="indice-titulo">Auditoría, Cortes de Turno y Corte Consolidado Diario</span></div><span>Pág. 10</span></div>
      <div class="indice-fila"><div><span class="indice-num">09.</span> <span class="indice-titulo">Ajuste de Cortes y Anulación de Ventas con Motivo</span></div><span>Pág. 11</span></div>
      <div class="indice-fila"><div><span class="indice-num">10.</span> <span class="indice-titulo">Administración del Catálogo de Productos y Precios</span></div><span>Pág. 12</span></div>
      <div class="indice-fila"><div><span class="indice-num">11.</span> <span class="indice-titulo">Gestión de Usuarios, Roles y Seguridad</span></div><span>Pág. 13</span></div>
      <div class="indice-fila"><div><span class="indice-num">12.</span> <span class="indice-titulo">Configuración de Impresoras Térmicas ESC/POS (Bluetooth / Red)</span></div><span>Pág. 14</span></div>
      <div class="indice-fila"><div><span class="indice-num">13.</span> <span class="indice-titulo">Exportación de Respaldos CSV y Checklist de Operación Diaria</span></div><span>Pág. 15</span></div>
    </div>

    <h2 class="seccion-subtitulo">Filosofía y Misión del Sistema</h2>
    <p>
      El sistema <strong>Rosticería POS</strong> ha sido concebido desde sus cimientos para satisfacer las exigencias de alta velocidad, 
      rudeza y precisión características de una pollería rosticería tradicional. El software elimina por completo la necesidad 
      de conexión a internet, servidores en la nube o pagos de suscripciones recurrentes, garantizando que el mostrador 
      <strong>nunca se detenga</strong> incluso ante apagones de red, fallas de proveedores o zonas sin cobertura celular.
    </p>

    <div class="caja-pro-tip">
      <strong>💡 Principio de Continuidad Operativa:</strong> Todos los datos de ventas, turnos, inventario y configuración 
      se almacenan de forma local en la tableta en un motor SQLite transaccional de alto rendimiento con respaldo criptográfico.
    </div>

    <div class="caja-destacada" style="margin-top: 10px;">
      <strong>🛡️ Seguridad Financiera Integrada:</strong> Desde la apertura con fondo inicial hasta el corte ciego de gaveta y la 
      auditoría gerencial, cada peso queda respaldado con doble validación matemática para proteger las finanzas de su negocio.
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 2</span>
    </div>
  </div>

  <!-- PÁGINA 3: INTRODUCCIÓN Y ARQUITECTURA -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 1 &bull; Arquitectura y Operación</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 01</span> Introducción y Arquitectura Offline</h1>

    <p>
      La aplicación funciona como un sistema autónomo dentro del ecosistema Android nativo. Mediante un puente bidireccional 
      ultrarrápido entre Javascript y Kotlin, la pantalla táctil reacciona instantáneamente a las pulsaciones de los operadores, 
      ofreciendo una experiencia fluida de 60 fotogramas por segundo libre de demoras.
    </p>

    <h2 class="seccion-subtitulo">Características Esenciales de la Plataforma</h2>
    <table class="tabla-manual">
      <thead>
        <tr>
          <th style="width: 28%;">Pilar Técnico</th>
          <th>Descripción y Beneficio para la Rosticería</th>
        </tr>
      </thead>
      <tbody>
        <tr>
          <td><strong>100% Fuera de Línea</strong></td>
          <td>Cero dependencia de la nube. Si se corta el internet, las ventas, cobros e impresiones continúan operando con normalidad.</td>
        </tr>
        <tr>
          <td><strong>Base de Datos SQLite</strong></td>
          <td>Motor relacional embebido con soporte de integridad transaccional ACID. Ni un solo centavo de venta se extravía.</td>
        </tr>
        <tr>
          <td><strong>Impresión Dual ESC/POS</strong></td>
          <td>Compatibilidad nativa con impresoras térmicas por <strong>Bluetooth inalámbrico</strong> (58/80mm) y <strong>Red Ethernet/WiFi</strong> (puerto RAW 9100).</td>
        </tr>
        <tr>
          <td><strong>Paleta Rosticera</strong></td>
          <td>Interfaz con colores temáticos de pollo dorado (#f59e0b), fuego (#ea580c) y carbón (#130f0c), evitando la fatiga visual.</td>
        </tr>
        <tr>
          <td><strong>Anti-Fraude Ciego</strong></td>
          <td>El cajero nunca visualiza el total vendido al hacer su corte; está forzado a contar físicamente el dinero de la gaveta.</td>
        </tr>
      </tbody>
    </table>

    <h2 class="seccion-subtitulo">Topología de Conexión en Mostrador</h2>
    <div class="marco-captura" style="max-width: 530px;">
      <img src="{img_pos_full}" alt="Interfaz POS Mostrador">
      <div class="captura-pie"><strong>Fig. 1.1:</strong> Interfaz visual de mostrador operando de forma autónoma en la tableta.</div>
    </div>

    <div class="caja-destacada">
      <strong>🍗 Flujo de Venta Típico:</strong> El cliente pide su orden &rarr; El cajero toca los productos en la tableta &rarr; 
      Selecciona notas de preparación (ej. <em>"Bien dorado, Salsa verde aparte"</em>) &rarr; Presiona Cobrar &rarr; 
      El sistema calcula el cambio &rarr; Se expide el ticket térmico automáticamente.
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 3</span>
    </div>
  </div>

  <!-- PÁGINA 4: ACTIVACIÓN Y LICENCIAMIENTO OFFLINE -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 2 &bull; Licenciamiento y Activación</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 02</span> Activación del Sistema y Registro de Terminal</h1>

    <p>
      Para garantizar un funcionamiento seguro, legal y sin interrupciones, el sistema cuenta con un mecanismo de 
      licenciamiento autónomo. Al inicializarse por primera vez en su negocio, la aplicación genera un código de 
      identificación único e inmutable (<strong>Hardware ID</strong>) asignado específicamente a su terminal de venta.
    </p>

    <div class="grid-2">
      <div>
        <h2 class="seccion-subtitulo">Paso a Paso para Activar la Terminal</h2>
        <ul class="lista-pasos">
          <li><strong>Identificación del Dispositivo:</strong> Encienda la terminal e inicie la aplicación. Si el sistema no se encuentra activado, se mostrará de forma automática la pantalla de <em>Activación Requerida</em>.</li>
          <li><strong>Copiar Hardware ID:</strong> Toque el botón <em>📋 Copiar ID</em> para guardar el código en el portapapeles.</li>
          <li><strong>Solicitar Código al Proveedor:</strong> Proporcione este identificador a su proveedor o distribuidor autorizado de <strong>Rosticería POS</strong> para la asignación de su clave de uso.</li>
          <li><strong>Ingresar y Desbloquear:</strong> Pegue o digite el código recibido en el campo <em>Código de Activación</em> y presione el botón verde <em>🔓 Activar Sistema</em>. La aplicación se habilitará inmediatamente para operar.</li>
        </ul>

        <div class="caja-pro-tip" style="margin-top: 10px;">
          <strong>💡 Activación 100% Fuera de Línea:</strong> El proceso de validación no requiere internet, red WiFi ni datos celulares. Se procesa instantáneamente de forma local en la terminal.
        </div>
      </div>

      <div>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_act}" alt="Pantalla de Activación">
          <div class="captura-pie"><strong>Fig. 2.1:</strong> Solicitud de activación y captura de licencia en la terminal.</div>
        </div>

        <div class="caja-destacada" style="margin-top: 10px;">
          <strong>🛡️ Continuidad Operativa:</strong> Su licencia garantiza el funcionamiento autónomo en su mostrador. Puede consultar la vigencia en cualquier momento en <strong>Ajustes &rarr; Licencia</strong>.
        </div>
      </div>
    </div>

    <h2 class="seccion-subtitulo" style="margin-top: 10px;">Consulta de Vigencia y Renovaciones</h2>
    <p>
      El administrador puede consultar el estado de la licencia, los días de vigencia restantes o ingresar una nueva clave 
      de renovación en cualquier momento desde la pestaña <strong>Ajustes</strong> &rarr; sección <em>Licencia del Sistema</em>, 
      asegurando que el mostrador mantenga su operatividad permanente sin interrupción.
    </p>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 4</span>
    </div>
  </div>

  <!-- PÁGINA 5: CONTROL DE ACCESO POR PIN -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 3 &bull; Seguridad y Acceso</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 03</span> Control de Acceso por PIN y Bloqueos</h1>

    <p>
      Conforme a los estándares de rapidez en cajas (RF-34 y RF-39), el personal <strong>no pierde tiempo seleccionando su usuario</strong>. 
      Simplemente teclea su PIN de 4 dígitos en la matriz táctil grande y el sistema reconoce de inmediato su identidad y permisos.
    </p>

    <div class="grid-2">
      <div>
        <div class="marco-captura" style="max-width: 250px;">
          <img src="{img_pin}" alt="Teclado PIN">
          <div class="captura-pie"><strong>Fig. 3.1:</strong> Matriz táctil de 4 dígitos con acceso instantáneo.</div>
        </div>
        <div class="caja-destacada" style="margin-top: 8px;">
          <strong>👥 Roles del Sistema:</strong><br>
          &bull; <strong>Cajero:</strong> Mostrador, Gastos y Cierre Ciego.<br>
          &bull; <strong>Administrador:</strong> Acceso total, Auditoría, Precios y Ajustes.
        </div>
      </div>

      <div>
        <h2 class="seccion-subtitulo">Operación del Teclado Táctil</h2>
        <ul class="lista-pasos">
          <li><strong>Digitar PIN:</strong> Presione los 4 dígitos correspondientes a su clave.</li>
          <li><strong>Indicador Ámbar:</strong> Las esferas superiores se iluminan conforme digita.</li>
          <li><strong>Corrección Rápida:</strong> Presione <strong>⌫</strong> para borrar o <strong>C</strong> para limpiar.</li>
          <li><strong>Reconocimiento:</strong> Al teclear el 4to dígito correcto, la sesión abre al instante.</li>
        </ul>

        <h2 class="seccion-subtitulo">Bloqueo Preventivo y por Inactividad (RF-43)</h2>
        <p style="font-size: 12.5px; margin-bottom: 6px;">
          <strong>1. 5 Intentos Fallidos:</strong> Bloquea el teclado 30s con cronómetro regresivo.<br>
          <strong>2. Inactividad (3 minutos):</strong> Cierra sesión automáticamente con un toast inferior izquierdo.
        </p>

        <div class="marco-captura" style="max-width: 270px;">
          <img src="{img_bloq}" alt="Bloqueo Inactividad">
          <div class="captura-pie"><strong>Fig. 3.2:</strong> Notificación de bloqueo automático por inactividad.</div>
        </div>
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 5</span>
    </div>
  </div>

  <!-- PÁGINA 6: GESTIÓN DE TURNOS -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 4 &bull; Gestión de Turnos</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 04</span> Turnos de Caja: Apertura y Cierre Ciego</h1>

    <p>
      Ninguna venta puede registrarse sin antes haber aperturado un turno formal de caja con su fondo inicial para cambio. Al 
      finalizar el turno, el cajero realiza un <strong>corte ciego estricto</strong>.
    </p>

    <div class="grid-2">
      <div>
        <h2 class="seccion-subtitulo">1. Apertura con Fondo Inicial (RF-01)</h2>
        <ul class="lista-pasos">
          <li>Pulse el botón verde <em>Iniciar Turno</em> o la insignia roja <em>TURNO CERRADO</em>.</li>
          <li>Seleccione un monto sugerido (<span class="codigo-inline">$200</span>, <span class="codigo-inline">$500</span>, <span class="codigo-inline">$1000</span>) o escriba el monto exacto para cambio.</li>
          <li>Toque <em>Iniciar Turno</em>. La insignia cambiará a verde: <strong>TURNO ABIERTO</strong>.</li>
        </ul>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_apertura}" alt="Apertura Turno">
          <div class="captura-pie"><strong>Fig. 4.1:</strong> Modal de captura rápida de fondo inicial de caja.</div>
        </div>
      </div>

      <div>
        <h2 class="seccion-subtitulo">2. Cierre Ciego de Gaveta (RF-21, RF-22)</h2>
        <ul class="lista-pasos">
          <li>El cajero ingresa a la pestaña <strong>Corte</strong> y pulsa <em>🔒 Cerrar Turno</em>.</li>
          <li>Cuenta físicamente todo el dinero en su gaveta (billetes y monedas) y digita el total.</li>
          <li>El sistema <strong>NO le muestra al cajero</strong> si le sobra o le falta dinero. Guarda a ciegas y cierra sesión.</li>
        </ul>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_cierre}" alt="Cierre Ciego">
          <div class="captura-pie"><strong>Fig. 4.2:</strong> Modal de Cierre Ciego sin revelar balances del sistema.</div>
        </div>
      </div>
    </div>

    <div class="caja-alerta" style="margin-top: 10px;">
      <strong>⚠️ Regla de Oro en Turnos:</strong> El cajero no debe registrar cobros de su turno en un turno ajeno. Si un cajero releva a otro, el 
      turno saliente debe cerrarse y el cajero entrante debe abrir su propio turno con su respectivo fondo de cambio.
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 6</span>
    </div>
  </div>

  <!-- PÁGINA 7: MOSTRADOR Y MODIFICADORES -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 5 &bull; Punto de Venta y Mostrador</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 05</span> Mostrador, Carrito y Modificadores</h1>

    <p>
      La pantalla de Mostrador es el corazón operativo. Está dividida de forma ergonómica: a la izquierda, la cuadrícula de 
      categorías y productos con precios grandes; a la derecha, la orden en curso con cálculo en vivo.
    </p>

    <div class="marco-captura" style="max-width: 550px;">
      <img src="{img_pos}" alt="Mostrador POS">
      <div class="captura-pie"><strong>Fig. 5.1:</strong> Mostrador táctil con categorías, tarjetas de productos y carrito con badge de notas.</div>
    </div>

    <div class="grid-2" style="margin-top: 8px;">
      <div>
        <h2 class="seccion-subtitulo">Modificadores y Notas de Preparación (RF-05)</h2>
        <p style="font-size: 12.5px;">Cada partida del carrito cuenta con el botón <em>📝 Opciones / Notas</em>:</p>
        <ul class="lista-pasos">
          <li><strong>Chips Rápidos:</strong> Toque opciones predefinidas de rosticería:<br>
            &bull; 🍗 <em>Bien dorado</em> / 🍗 <em>Término medio</em><br>
            &bull; 🥣 <em>Salsa verde aparte</em> / 🥣 <em>Salsa roja aparte</em><br>
            &bull; 🧅 <em>Sin cebolla</em> &bull; 🍗 <em>Pechuga y ala</em><br>
            &bull; 🥡 <em>Para llevar</em> / 🍽️ <em>Para comer aquí</em>
          </li>
          <li><strong>Notas Libres:</strong> Ingrese indicaciones (ej. <em>"bien caliente"</em>).</li>
          <li><strong>Guardar:</strong> Aparece un badge dorado y se imprime en el ticket.</li>
        </ul>
      </div>

      <div>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_mod}" alt="Modificadores">
          <div class="captura-pie"><strong>Fig. 5.2:</strong> Modal de modificadores rápidos de cocina en alta resolución.</div>
        </div>
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 7</span>
    </div>
  </div>

  <!-- PÁGINA 8: COBRO MULTIMODAL -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 6 &bull; Cobro y Facturación</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 06</span> Cobro Multimodal y Tickets Térmicos</h1>

    <p>
      Al tocar el botón verde <strong>COBRAR $XX.XX</strong>, se despliega el modal interactivo de cobro multimodal con cálculo instantáneo de cambio.
    </p>

    <div class="grid-2">
      <div>
        <div class="marco-captura" style="max-width: 330px;">
          <img src="{img_cobro}" alt="Cobro Multimodal">
          <div class="captura-pie"><strong>Fig. 6.1:</strong> Modal de Cobro Multimodal con cálculo automático de cambio.</div>
        </div>
        <div class="caja-destacada" style="margin-top: 10px;">
          <strong>🖨️ Modo Sin Impresora (Offline):</strong> Si la impresora no tiene papel o está apagada, el sistema guarda la venta en la base de datos y emite aviso sin trabar la fila de clientes.
        </div>
      </div>

      <div>
        <h2 class="seccion-subtitulo">Métodos de Pago Soportados</h2>
        <ul class="lista-pasos">
          <li><strong>💵 Efectivo:</strong> Muestra botones sugeridos de billetes calculados automáticamente (ej. si son $80, muestra $80 exacto, $100, $200 y $500). Calcula el <strong>cambio exacto</strong> en verde brillante.</li>
          <li><strong>💳 Tarjeta:</strong> Registra cobros con terminal bancaria o clip. El cambio se fija en $0.00.</li>
          <li><strong>📱 Transferencia:</strong> Registra pagos por SPEI o QR sin generar cambio en efectivo.</li>
          <li><strong>Confirmar e Imprimir:</strong> Guarda la venta en SQLite, descuenta el stock y manda la orden a la impresora térmica vinculada.</li>
        </ul>

        <h2 class="seccion-subtitulo">Estructura del Ticket Impreso ESC/POS</h2>
        <p style="font-size: 12.5px;">
          Optimizado para 58mm y 80mm: cabecera del negocio, folio consecutivo, desglose de piezas con modificadores/notas, método de pago, cambio y mensaje al pie.
        </p>
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 8</span>
    </div>
  </div>

  <!-- PÁGINA 9: CONTROL DE GASTOS -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 7 &bull; Control de Gastos</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 07</span> Control de Gastos y Salidas de Caja</h1>

    <p>
      En toda rosticería ocurren desembolsos de efectivo sobre la marcha: compra de carbón, verduras, bolsas, gas o gasolina. Si 
      no se registran en el POS, al final del turno habrá un faltante de dinero inexplicable.
    </p>

    <div class="grid-2">
      <div>
        <h2 class="seccion-subtitulo">Registro de Gasto Rápido (RF-16, RF-17)</h2>
        <ul class="lista-pasos">
          <li>En la barra de Corte, pulse <em>💸 Registrar Gasto</em>.</li>
          <li><strong>Motivo o Concepto:</strong> Especifique con claridad el destino (ej. <em>"Gasolina moto"</em> o <em>"Bolsas 10kg"</em>).</li>
          <li><strong>Monto Pagado ($):</strong> Ingrese el importe exacto sustraído de la gaveta de efectivo.</li>
          <li>Presione <strong>Guardar Gasto</strong>.</li>
        </ul>

        <div class="caja-pro-tip" style="margin-top: 10px;">
          <strong>💡 Impacto Contable:</strong> El gasto se descuenta en tiempo real del <strong>Efectivo Esperado</strong> del turno activo.
        </div>
      </div>

      <div>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_gasto}" alt="Registro Gasto">
          <div class="captura-pie"><strong>Fig. 7.1:</strong> Modal de captura de salidas y compras menores de caja.</div>
        </div>
      </div>
    </div>

    <h2 class="seccion-subtitulo" style="margin-top: 12px;">Auditoría y Corrección de Gastos por Admin (RF-18, RF-25)</h2>
    <p>
      Exclusivamente el usuario con rol de <strong>Administrador</strong> tiene la facultad de auditar los gastos de cualquier turno desde la tabla inferior:
    </p>
    <div class="grid-2" style="margin-top: 6px;">
      <div class="caja-destacada">
        <strong>✏️ Editar Gasto:</strong> Permite corregir errores tipográficos en el concepto o rectificar el importe capturado sin perder el historial.
      </div>
      <div class="caja-alerta">
        <strong>🗑️ Eliminar Gasto:</strong> Si un gasto fue duplicado o capturado por error, el administrador puede borrarlo, restituyendo de inmediato el balance en caja.
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 9</span>
    </div>
  </div>

  <!-- PÁGINA 10: AUDITORÍA Y CORTES -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 8 &bull; Auditoría y Cortes</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 08</span> Auditoría, Cortes y Corte Consolidado</h1>

    <p>
      El módulo de <strong>Auditoría de Turnos</strong> es la herramienta de control financiero para los dueños y supervisores. Permite evaluar 
      turno por turno o consultar la jornada completa consolidada en tiempo real.
    </p>

    <div class="marco-captura" style="max-width: 540px;">
      <img src="{img_corte}" alt="Auditoría Cortes">
      <div class="captura-pie"><strong>Fig. 8.1:</strong> Vista de Auditoría con opción de Corte Consolidado Diario seleccionado.</div>
    </div>

    <h2 class="seccion-subtitulo">Interpretación de las Métricas Financieras</h2>
    <table class="tabla-manual">
      <thead>
        <tr>
          <th>Indicador</th>
          <th>Fórmula / Origen</th>
          <th>Significado Operativo</th>
        </tr>
      </thead>
      <tbody>
        <tr>
          <td><strong>Fondo Apertura</strong></td>
          <td>Monto capturado al abrir el turno</td>
          <td>Efectivo base que se entregó al cajero para dar cambio.</td>
        </tr>
        <tr>
          <td><strong>Ventas Efectivo</strong></td>
          <td>Sumatoria de tickets pagados en efectivo</td>
          <td>Dinero que debió ingresar físicamente a la gaveta por ventas.</td>
        </tr>
        <tr>
          <td><strong>Gastos del Turno</strong></td>
          <td>Sumatoria de salidas registradas</td>
          <td>Dinero que salió de la gaveta para compras o pagos de emergencia.</td>
        </tr>
        <tr>
          <td><strong>Efectivo Esperado</strong></td>
          <td><span class="codigo-inline">Apertura + Ventas Efec. - Gastos</span></td>
          <td>La cantidad exacta de dinero que DEBE existir en la gaveta física.</td>
        </tr>
        <tr>
          <td><strong>Efectivo Contado</strong></td>
          <td>Conteo ciego capturado por el cajero</td>
          <td>El dinero que el cajero declaró tener al cerrar su turno.</td>
        </tr>
        <tr>
          <td><strong>Diferencia</strong></td>
          <td><span class="codigo-inline">Efectivo Contado - Esperado</span></td>
          <td><strong>$0.00:</strong> Cuadre perfecto. | <span style="color:#059669; font-weight:700;">+Positivo (Verde):</span> Sobrante. | <span style="color:#dc2626; font-weight:700;">-Negativo (Rojo):</span> Faltante de dinero.</td>
        </tr>
      </tbody>
    </table>

    <div class="caja-destacada" style="margin-top: 8px;">
      <strong>⭐ Corte Consolidado del Día (RF-38):</strong> Al elegir <em>⭐ CORTE CONSOLIDADO DEL DÍA</em>, el sistema suma todos los turnos de hoy. 
      Al tocar <em>🖨️ Imprimir Corte</em>, se expide el ticket maestro diario para liquidación general.
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 10</span>
    </div>
  </div>

  <!-- PÁGINA 11: AJUSTES Y ANULACIONES -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 9 &bull; Corrección y Anulaciones</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 09</span> Ajuste de Cortes y Anulación con Motivo</h1>

    <p>
      El sistema contempla imprevistos y errores humanos, ofreciendo herramientas exclusivas para el Administrador para corregir 
      datos sin perder la trazabilidad de auditoría.
    </p>

    <div class="grid-2">
      <div>
        <h2 class="seccion-subtitulo">1. Ajustar Valores de Corte (RF-25)</h2>
        <p style="font-size: 12px; margin-bottom: 4px;">Si un cajero se equivocó al teclear su fondo inicial o contó billetes de más/menos:</p>
        <ul class="lista-pasos">
          <li>Seleccione el turno cerrado en el desplegable.</li>
          <li>Toque el botón <em>✏️ Ajustar Corte</em>.</li>
          <li>Corrija el <strong>Fondo de Apertura</strong> o el <strong>Efectivo Contado</strong>.</li>
          <li>Al tocar <em>Actualizar Corte</em>, la diferencia se recalcula al instante.</li>
        </ul>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_ajuste}" alt="Ajuste Corte">
          <div class="captura-pie"><strong>Fig. 9.1:</strong> Ajuste de fondos y conteos para Admin.</div>
        </div>
      </div>

      <div>
        <h2 class="seccion-subtitulo">2. Anulación con Motivo Obligatorio (RF-14)</h2>
        <p style="font-size: 12px; margin-bottom: 4px;">Si un cliente desiste de su compra o se cobró una orden equivocada:</p>
        <ul class="lista-pasos">
          <li>En la tabla de ventas, busque el folio y pulse <strong>Anular</strong>.</li>
          <li>El modal exigirá escribir obligatoriamente el <strong>Motivo de la Anulación</strong>.</li>
          <li>Al confirmar, la venta se marca <strong>ANULADA (rojo)</strong>, el dinero se descuenta del balance y el stock se devuelve al inventario.</li>
        </ul>
        <div class="marco-captura" style="max-width: 320px;">
          <img src="{img_anular}" alt="Anular Venta">
          <div class="captura-pie"><strong>Fig. 9.2:</strong> Captura obligatoria de motivo de anulación.</div>
        </div>
      </div>
    </div>

    <div class="caja-alerta" style="margin-top: 8px;">
      <strong>⚠️ Registro Imborrable:</strong> Los folios anulados nunca se eliminan físicamente de la base de datos; permanecen en el historial 
      con su sello de cancelación y motivo para prevenir fraudes internos.
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 11</span>
    </div>
  </div>

  <!-- PÁGINA 12: CATÁLOGO DE PRODUCTOS -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 10 &bull; Catálogo de Productos</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 10</span> Catálogo de Productos y Precios</h1>

    <p>
      El menú de la rosticería puede gestionarse de forma autónoma desde la pestaña <strong>Catálogo</strong> (exclusiva para Administrador). 
      Permite ajustar precios cuando sube el pollo o dar de alta guarniciones.
    </p>

    <div class="marco-captura" style="max-width: 530px;">
      <img src="{img_cat}" alt="Catálogo Productos">
      <div class="captura-pie"><strong>Fig. 10.1:</strong> Listado maestro de productos con categorías, precios y switches de disponibilidad.</div>
    </div>

    <div class="grid-2" style="margin-top: 8px;">
      <div>
        <h2 class="seccion-subtitulo">Alta y Edición de Productos</h2>
        <ul class="lista-pasos">
          <li>Pulse el botón <em>+ Nuevo Producto</em> o el botón <em>Editar</em> en cualquier partida.</li>
          <li><strong>Nombre:</strong> Especifique la denominación clara (ej. <em>"Paquete Familiar 2 Pollos"</em>).</li>
          <li><strong>Categoría:</strong> Asigne a Pollos, Combos, Complementos, Salsas o Bebidas.</li>
          <li><strong>Precio ($):</strong> Ingrese el precio al público.</li>
          <li><strong>Disponible:</strong> Active o desactive la casilla.</li>
        </ul>
      </div>

      <div>
        <div class="marco-captura" style="max-width: 310px;">
          <img src="{img_prod}" alt="Formulario Producto">
          <div class="captura-pie"><strong>Fig. 10.2:</strong> Formulario de alta y edición rápida de productos.</div>
        </div>
        <div class="caja-pro-tip" style="margin-top: 6px;">
          <strong>💡 Productos Agotados:</strong> Desmarque la casilla <em>Disponible</em> para ocultar un producto agotado sin borrarlo del catálogo.
        </div>
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 12</span>
    </div>
  </div>

  <!-- PÁGINA 13: GESTIÓN DE USUARIOS -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 11 &bull; Usuarios y Roles</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 11</span> Gestión de Usuarios y Permisos</h1>

    <p>
      Para mantener la seguridad y el control de responsabilidades en la caja, el sistema permite registrar a cada cajero y 
      supervisor con un PIN único intransferible de 4 dígitos.
    </p>

    <div class="marco-captura" style="max-width: 530px;">
      <img src="{img_usr}" alt="Gestión Usuarios">
      <div class="captura-pie"><strong>Fig. 11.1:</strong> Módulo de administración de personal y roles de acceso.</div>
    </div>

    <h2 class="seccion-subtitulo">Matriz de Permisos por Rol</h2>
    <table class="tabla-manual">
      <thead>
        <tr>
          <th>Módulo / Función del Sistema</th>
          <th style="text-align: center; width: 22%;">Cajero</th>
          <th style="text-align: center; width: 22%;">Administrador</th>
        </tr>
      </thead>
      <tbody>
        <tr>
          <td>Ventas en Mostrador y Cobro Multimodal</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
        <tr>
          <td>Apertura de Turno y Cierre Ciego de Gaveta</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
        <tr>
          <td>Registro de Gastos del Turno</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
        <tr>
          <td>Ver Auditoría de Diferencias y Totales de Cortes</td>
          <td style="text-align: center; color: #dc2626; font-weight: 700;">✖ NO</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
        <tr>
          <td>Ajustar Valores de Cortes y Anular Ventas</td>
          <td style="text-align: center; color: #dc2626; font-weight: 700;">✖ NO</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
        <tr>
          <td>Modificar Precios y Catálogo de Productos</td>
          <td style="text-align: center; color: #dc2626; font-weight: 700;">✖ NO</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
        <tr>
          <td>Configurar Impresoras, Negocio y Exportar CSV</td>
          <td style="text-align: center; color: #dc2626; font-weight: 700;">✖ NO</td>
          <td style="text-align: center; color: #059669; font-weight: 700;">✔ SÍ</td>
        </tr>
      </tbody>
    </table>

    <div class="caja-destacada" style="margin-top: 8px;">
      <strong>🔒 Alta de Nuevo Colaborador:</strong> Pulse <em>+ Nuevo Usuario</em>, asigne el nombre, rol y digite un PIN de 4 dígitos único. Si un 
      colaborador deja el puesto, cámbielo a <strong>INACTIVO</strong> para revocar el acceso de inmediato sin borrar sus ventas históricas.
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 13</span>
    </div>
  </div>

  <!-- PÁGINA 14: CONFIGURACIÓN E IMPRESORAS -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 12 &bull; Configuración e Impresoras</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 12</span> Impresoras Térmicas y Negocio</h1>

    <p>
      El sistema integra compatibilidad directa con protocolos térmicos ESC/POS sin requerir drivers externos.
    </p>

    <div class="marco-captura" style="max-width: 530px;">
      <img src="{img_cfg1}" alt="Ajustes e Impresoras">
      <div class="captura-pie"><strong>Fig. 12.1:</strong> Ajustes de cabecera de ticket y selector de conexión Bluetooth o Red Ethernet.</div>
    </div>

    <h2 class="seccion-subtitulo">Vinculación Paso a Paso de Impresora Bluetooth</h2>
    <ul class="lista-pasos">
      <li><strong>Emparejar en Android:</strong> Encienda la impresora Bluetooth y emparéjela en Ajustes de Bluetooth de Android (PIN habitual: 0000 o 1234).</li>
      <li><strong>Seleccionar en la App:</strong> Ingrese a la pestaña <strong>Ajustes</strong> del POS y pulse <em>🔄 Buscar</em>.</li>
      <li><strong>Elegir Dispositivo:</strong> Seleccione su modelo en la lista desplegable (ej. <em>D1 [DC:0D:51:E6:E7:25]</em>).</li>
      <li><strong>Ancho de Rollo:</strong> Elija <strong>58 mm</strong> (portátil) u <strong>80 mm</strong> (mostrador).</li>
      <li><strong>Probar Conexión:</strong> Pulse <em>🖨️ Probar Conexión de Impresora</em> para imprimir un ticket de prueba y pulse <strong>Guardar Configuración</strong>.</li>
    </ul>

    <div class="grid-2" style="margin-top: 8px;">
      <div class="caja-pro-tip">
        <strong>🌐 Soporte para Impresoras de Red:</strong> Si prefiere conectar una impresora Ethernet con cable, cambie el Tipo de Conexión a <em>WiFi / Red Local</em> e ingrese la IP de la impresora (ej. 192.168.1.200) y puerto 9100.
      </div>
      <div class="caja-destacada">
        <strong>🧾 Personalización de Ticket:</strong> Modifique en tiempo real el Nombre del Negocio, Dirección, Teléfono y Mensaje al Pie sin reiniciar la aplicación.
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 14</span>
    </div>
  </div>

  <!-- PÁGINA 15: RESPALDOS Y CHECKLIST DIARIO -->
  <div class="pagina">
    <div class="header-pagina">
      <span>Capítulo 13 &bull; Respaldos y Operación</span>
      <span class="marca">Rosticería POS</span>
    </div>

    <h1 class="capitulo-titulo"><span class="badge-cap">CAP. 13</span> Exportación CSV y Checklist Diario</h1>

    <p>
      Para análisis contable en Excel o respaldos externos, el sistema permite exportar en formato CSV estándar (RF-44).
    </p>

    <div class="marco-captura" style="max-width: 530px;">
      <img src="{img_cfg2}" alt="Exportación CSV y Licencia">
      <div class="captura-pie"><strong>Fig. 13.1:</strong> Módulo de exportación masiva a CSV y estatus de licencia de la terminal.</div>
    </div>

    <h2 class="seccion-subtitulo">Archivos CSV Generados en Memoria (Descargas/RosticeriaPOS)</h2>
    <p style="font-size: 12.5px; margin-bottom: 8px;">
      &bull; <strong>Ventas_AAAAMMDD_HHMMSS.csv:</strong> Detalle de folios, fechas, cajero, método de pago, subtotal, total y estado.<br>
      &bull; <strong>Gastos_AAAAMMDD_HHMMSS.csv:</strong> Detalle de salidas de dinero, fecha, motivo y monto.<br>
      &bull; <strong>Cortes_AAAAMMDD_HHMMSS.csv:</strong> Historial de turnos con montos de apertura, conteos ciegos y diferencias.
    </p>

    <h2 class="seccion-subtitulo">Checklist Rápido de Operación Diaria</h2>
    <div style="display: flex; flex-direction: column; gap: 8px; margin-top: 6px;">
      <div class="caja-pro-tip">
        <strong>🌅 AL ABRIR:</strong> 1. Encender impresora y verificar rollo de papel. 2. Digitar PIN de cajero en turno e ingresar fondo inicial en <em>Iniciar Turno</em>. 3. Confirmar que la insignia indique 🟢 <strong>TURNO ABIERTO</strong>.
      </div>
      <div class="caja-destacada">
        <strong>🍗 EN EL DÍA:</strong> 1. Cobrar órdenes agregando notas rápidas de preparación (ej. <em>Bien dorado</em>). 2. Registrar salidas menores de dinero en <em>💸 Registrar Gasto</em> de inmediato.
      </div>
      <div class="caja-alerta">
        <strong>🌙 AL CIERRE:</strong> 1. Cajero va a <strong>Corte &rarr; Cerrar Turno</strong>, cuenta el dinero físico y captura el total a ciegas. 2. Administrador revisa en <strong>Auditoría de Cortes</strong>. 3. Selecciona <strong>⭐ CORTE CONSOLIDADO DEL DÍA</strong> y presiona <em>🖨️ Imprimir Corte</em>.
      </div>
    </div>

    <div class="footer-pagina">
      <span>Rosticería POS &bull; Manual de Usuario v2.0</span>
      <span>Página 15</span>
    </div>
  </div>

</body>
</html>
"""

    with open(OUTPUT_HTML, "w", encoding="utf-8") as f:
        f.write(html)
    print(f"HTML generado exitosamente en: {OUTPUT_HTML}")

    print("Compilando a PDF con Google Chrome headless...")
    cmd = [
        CHROME_PATH,
        "--headless=new",
        "--disable-gpu",
        "--no-sandbox",
        "--print-to-pdf=" + OUTPUT_PDF,
        "--no-pdf-header-footer",
        OUTPUT_HTML
    ]

    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode == 0:
        size_kb = os.path.getsize(OUTPUT_PDF) / 1024
        print(f"¡ÉXITO! PDF del Manual de Usuario generado en: {OUTPUT_PDF} ({size_kb:.1f} KB)")
    else:
        print(f"Error al compilar PDF: {res.stderr}")

if __name__ == "__main__":
    main()
