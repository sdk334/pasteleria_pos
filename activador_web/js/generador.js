/**
 * generador.js — Motor criptográfico y de gestión de licencias
 * Sistema de Activación Rosticería POS
 * 100% Offline, sin dependencias externas.
 */

// Clave maestra simétrica (debe coincidir exactamente con la de GestorLicencia.kt)
const CLAVE_MAESTRA_DEFAULT = "ROSTICERIA_POS_MASTER_KEY_2026_SECURE_V1";

// ----------------------------------------------------
// 1. IMPLEMENTACIÓN CRIPTOGRÁFICA SHA-256 & HMAC-SHA256 PURA
// Funciona en cualquier navegador, incluso abriendo index.html vía file:///
// ----------------------------------------------------
const CryptoHelper = {
    // SHA-256 estándar
    sha256(ascii) {
        function rightRotate(value, amount) {
            return (value >>> amount) | (value << (32 - amount));
        }

        const mathPow = Math.pow;
        let i, j;

        const words = [];
        const asciiBitLength = ascii.length * 8;

        const hash = [
            0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
            0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
        ];

        const k = [
            0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
            0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
            0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
            0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
        ];

        for (i = 0; i < ascii.length; i++) {
            const charCode = ascii.charCodeAt(i);
            words[i >> 2] |= charCode << ((3 - (i % 4)) * 8);
        }

        words[ascii.length >> 2] |= 0x80 << ((3 - (ascii.length % 4)) * 8);
        words[(((ascii.length + 8) >> 6) << 4) + 15] = asciiBitLength;

        const w = new Array(64);

        for (j = 0; j < words.length; j += 16) {
            const h = hash.slice(0);

            for (i = 0; i < 64; i++) {
                if (i < 16) {
                    w[i] = words[j + i] | 0;
                } else {
                    const s0 = rightRotate(w[i - 15], 7) ^ rightRotate(w[i - 15], 18) ^ (w[i - 15] >>> 3);
                    const s1 = rightRotate(w[i - 2], 17) ^ rightRotate(w[i - 2], 19) ^ (w[i - 2] >>> 10);
                    w[i] = (w[i - 16] + s0 + w[i - 7] + s1) | 0;
                }

                const s1 = rightRotate(h[4], 6) ^ rightRotate(h[4], 11) ^ rightRotate(h[4], 25);
                const ch = (h[4] & h[5]) ^ (~h[4] & h[6]);
                const temp1 = (h[7] + s1 + ch + k[i] + w[i]) | 0;
                const s0 = rightRotate(h[0], 2) ^ rightRotate(h[0], 13) ^ rightRotate(h[0], 22);
                const maj = (h[0] & h[1]) ^ (h[0] & h[2]) ^ (h[1] & h[2]);
                const temp2 = (s0 + maj) | 0;

                h[7] = h[6];
                h[6] = h[5];
                h[5] = h[4];
                h[4] = (h[3] + temp1) | 0;
                h[3] = h[2];
                h[2] = h[1];
                h[1] = h[0];
                h[0] = (temp1 + temp2) | 0;
            }

            for (i = 0; i < 8; i++) {
                hash[i] = (hash[i] + h[i]) | 0;
            }
        }

        let hex = '';
        for (i = 0; i < 8; i++) {
            for (j = 3; j >= 0; j--) {
                const b = (hash[i] >> (j * 8)) & 255;
                hex += (b < 16 ? '0' : '') + b.toString(16);
            }
        }
        return hex;
    },

    // Convierte string a bytes UTF-8
    stringToUtf8Bytes(str) {
        const utf8 = [];
        for (let i = 0; i < str.length; i++) {
            let charcode = str.charCodeAt(i);
            if (charcode < 0x80) utf8.push(charcode);
            else if (charcode < 0x800) {
                utf8.push(0xc0 | (charcode >> 6),
                          0x80 | (charcode & 0x3f));
            }
            else if (charcode < 0xd800 || charcode >= 0xe000) {
                utf8.push(0xe0 | (charcode >> 12),
                          0x80 | ((charcode >> 6) & 0x3f),
                          0x80 | (charcode & 0x3f));
            }
            else {
                i++;
                charcode = 0x10000 + (((charcode & 0x3ff) << 10) | (str.charCodeAt(i) & 0x3ff));
                utf8.push(0xf0 | (charcode >> 18),
                          0x80 | ((charcode >> 12) & 0x3f),
                          0x80 | ((charcode >> 6) & 0x3f),
                          0x80 | (charcode & 0x3f));
            }
        }
        return utf8;
    },

    bytesToBinaryString(bytes) {
        let binary = '';
        for (let i = 0; i < bytes.length; i++) {
            binary += String.fromCharCode(bytes[i]);
        }
        return binary;
    },

    hexToBytes(hex) {
        const bytes = [];
        for (let c = 0; c < hex.length; c += 2) {
            bytes.push(parseInt(hex.substr(c, 2), 16));
        }
        return bytes;
    },

    // HMAC-SHA256 estándar conforme a RFC 2104
    hmacSha256(keyStr, messageStr) {
        const blockSize = 64; // 512 bits para SHA-256
        let keyBytes = this.stringToUtf8Bytes(keyStr);

        if (keyBytes.length > blockSize) {
            const keyHex = this.sha256(this.bytesToBinaryString(keyBytes));
            keyBytes = this.hexToBytes(keyHex);
        }

        while (keyBytes.length < blockSize) {
            keyBytes.push(0x00);
        }

        const oKeyPad = new Array(blockSize);
        const iKeyPad = new Array(blockSize);

        for (let i = 0; i < blockSize; i++) {
            oKeyPad[i] = keyBytes[i] ^ 0x5c;
            iKeyPad[i] = keyBytes[i] ^ 0x36;
        }

        const msgBytes = this.stringToUtf8Bytes(messageStr);
        const innerData = this.bytesToBinaryString(iKeyPad.concat(msgBytes));
        const innerHashHex = this.sha256(innerData);
        const innerHashBytes = this.hexToBytes(innerHashHex);

        const outerData = this.bytesToBinaryString(oKeyPad.concat(innerHashBytes));
        return this.sha256(outerData);
    }
};

// ----------------------------------------------------
// 2. GENERADOR DE CLAVES DE ACTIVACIÓN
// ----------------------------------------------------
const GeneradorLicencias = {
    normalizarHardwareId(hwid) {
        if (!hwid) return '';
        let clean = hwid.trim().toUpperCase().replace(/[^A-Z0-9]/g, '');
        let prefix = 'PPOS';
        if (clean.startsWith('PPOS')) {
            clean = clean.substring(4);
            prefix = 'PPOS';
        } else if (clean.startsWith('RPOS')) {
            clean = clean.substring(4);
            prefix = 'RPOS';
        }
        clean = clean.substring(0, 16);
        const bloques = [];
        for (let i = 0; i < clean.length; i += 4) {
            bloques.push(clean.substring(i, i + 4));
        }
        return prefix + '-' + bloques.join('-');
    },

    generarClave(hwid, tipo, fechaExpStr, claveSecreta = CLAVE_MAESTRA_DEFAULT) {
        const hwidNorm = this.normalizarHardwareId(hwid);
        if (!hwidNorm || hwidNorm.length < 19) {
            throw new Error("El ID de Hardware debe contener 16 caracteres alfanuméricos válidos (ej: PPOS-ABCD-1234-EF56-7890).");
        }

        const prefix = hwidNorm.startsWith('RPOS') ? 'RPOS' : 'PPOS';

        let tagTipo = 'PERM';
        let payload = '';

        if (tipo === 'PERPETUA') {
            tagTipo = 'PERM';
            payload = `PERM|${hwidNorm}`;
        } else {
            const limpiaFecha = (fechaExpStr || '').replace(/[^0-9]/g, '');
            if (limpiaFecha.length !== 8) {
                throw new Error("Fecha de expiración inválida. Debe ser AAAA-MM-DD.");
            }
            tagTipo = limpiaFecha;
            payload = `${tagTipo}|${hwidNorm}`;
        }

        const hashCompleto = CryptoHelper.hmacSha256(claveSecreta, payload).toUpperCase();

        const firma16 = hashCompleto.substring(0, 16);
        const b1 = firma16.substring(0, 4);
        const b2 = firma16.substring(4, 8);
        const b3 = firma16.substring(8, 12);
        const b4 = firma16.substring(12, 16);

        const codigoActivacion = `${prefix}-${tagTipo}-${b1}-${b2}-${b3}-${b4}`;

        return {
            codigo: codigoActivacion,
            hardwareId: hwidNorm,
            tipo: tipo,
            expiracion: tipo === 'PERPETUA' ? 'Permanente (Sin Vencimiento)' : fechaExpStr,
            tag: tagTipo,
            fechaGeneracion: new Date().toISOString()
        };
    }
};

// ----------------------------------------------------
// 3. GESTOR DE HISTORIAL LOCAL (localStorage)
// ----------------------------------------------------
const HistorialLicencias = {
    CLAVE_STORAGE: 'rosticeria_pos_historial_licencias_v1',

    obtenerTodos() {
        try {
            const data = localStorage.getItem(this.CLAVE_STORAGE);
            return data ? JSON.parse(data) : [];
        } catch (e) {
            console.error("Error al leer historial:", e);
            return [];
        }
    },

    guardar(licencia) {
        try {
            const lista = this.obtenerTodos();
            lista.unshift({
                id: Date.now(),
                cliente: licencia.cliente || 'Cliente General',
                hardwareId: licencia.hardwareId,
                codigo: licencia.codigo,
                tipo: licencia.tipo,
                expiracion: licencia.expiracion,
                fechaCreacion: new Date().toLocaleDateString('es-MX', {
                    year: 'numeric', month: 'short', day: 'numeric',
                    hour: '2-digit', minute: '2-digit'
                })
            });
            if (lista.length > 100) lista.pop();
            localStorage.setItem(this.CLAVE_STORAGE, JSON.stringify(lista));
        } catch (e) {
            console.error("Error al guardar historial:", e);
        }
    },

    eliminar(id) {
        let lista = this.obtenerTodos();
        lista = lista.filter(item => item.id !== id);
        localStorage.setItem(this.CLAVE_STORAGE, JSON.stringify(lista));
    },

    limpiarTodo() {
        localStorage.removeItem(this.CLAVE_STORAGE);
    }
};

if (typeof document !== 'undefined') {
    document.addEventListener('DOMContentLoaded', () => {
    const inputHwid = document.getElementById('input-hwid');
    const btnPegarHwid = document.getElementById('btn-pegar-hwid');
    const inputCliente = document.getElementById('input-cliente');
    const selectTipo = document.getElementById('select-tipo');
    const contenedorFecha = document.getElementById('contenedor-fecha-exp');
    const inputFechaExp = document.getElementById('input-fecha-exp');
    const btnGenerar = document.getElementById('btn-generar');

    const cardResultado = document.getElementById('card-resultado');
    const txtCodigoGen = document.getElementById('txt-codigo-generado');
    const btnCopiar = document.getElementById('btn-copiar-codigo');
    const btnWhatsapp = document.getElementById('btn-whatsapp');
    const lblResCliente = document.getElementById('res-cliente');
    const lblResHwid = document.getElementById('res-hwid');
    const lblResTipo = document.getElementById('res-tipo');
    const lblResExp = document.getElementById('res-exp');

    const tablaHistorial = document.getElementById('cuerpo-historial');
    const btnLimpiarHistorial = document.getElementById('btn-limpiar-historial');
    const inputBuscarHistorial = document.getElementById('buscar-historial');

    const mañana = new Date();
    mañana.setDate(mañana.getDate() + 30);
    inputFechaExp.value = mañana.toISOString().split('T')[0];

    inputHwid.addEventListener('input', (e) => {
        let raw = e.target.value.toUpperCase();
        let prefix = raw.startsWith('RPOS') ? 'RPOS' : 'PPOS';
        let val = raw.replace(/[^A-Z0-9]/g, '');
        if (val.startsWith('PPOS') || val.startsWith('RPOS')) val = val.substring(4);
        val = val.substring(0, 16);
        const partes = [];
        for (let i = 0; i < val.length; i += 4) {
            partes.push(val.substring(i, i + 4));
        }
        if (partes.length > 0 && partes[0] !== '') {
            e.target.value = prefix + '-' + partes.join('-');
        }
    });

    if (btnPegarHwid && navigator.clipboard) {
        btnPegarHwid.addEventListener('click', async () => {
            try {
                const text = await navigator.clipboard.readText();
                inputHwid.value = GeneradorLicencias.normalizarHardwareId(text);
                mostrarToast("ID pegado desde portapapeles", "info");
            } catch (err) {
                mostrarToast("Permiso denegado para leer portapapeles", "error");
            }
        });
    }

    selectTipo.addEventListener('change', () => {
        const val = selectTipo.value;
        const hoy = new Date();

        if (val === 'PERPETUA') {
            contenedorFecha.style.display = 'none';
        } else if (val === 'DEMO_30') {
            contenedorFecha.style.display = 'block';
            hoy.setDate(hoy.getDate() + 30);
            inputFechaExp.value = hoy.toISOString().split('T')[0];
        } else if (val === 'MESES_3') {
            contenedorFecha.style.display = 'block';
            hoy.setDate(hoy.getDate() + 90);
            inputFechaExp.value = hoy.toISOString().split('T')[0];
        } else if (val === 'MESES_6') {
            contenedorFecha.style.display = 'block';
            hoy.setDate(hoy.getDate() + 180);
            inputFechaExp.value = hoy.toISOString().split('T')[0];
        } else if (val === 'ANIO_1') {
            contenedorFecha.style.display = 'block';
            hoy.setFullYear(hoy.getFullYear() + 1);
            inputFechaExp.value = hoy.toISOString().split('T')[0];
        } else if (val === 'PERSONALIZADA') {
            contenedorFecha.style.display = 'block';
        }
    });

    btnGenerar.addEventListener('click', () => {
        try {
            const rawHwid = inputHwid.value;
            const cliente = inputCliente.value.trim() || 'Cliente General';
            const tipoSeleccionado = selectTipo.value === 'PERPETUA' ? 'PERPETUA' : 'TEMPORAL';
            const fechaExp = inputFechaExp.value;

            const resultado = GeneradorLicencias.generarClave(rawHwid, tipoSeleccionado, fechaExp);
            resultado.cliente = cliente;

            txtCodigoGen.textContent = resultado.codigo;
            lblResCliente.textContent = cliente;
            lblResHwid.textContent = resultado.hardwareId;
            lblResTipo.textContent = resultado.tipo === 'PERPETUA' ? 'Licencia Perpetua' : 'Licencia Temporal';
            lblResExp.textContent = resultado.expiracion;

            const mensajeWa = encodeURIComponent(
                `🍗 *ACTIVACIÓN ROSTICERÍA POS*\n\n` +
                `Estimado(a) *${cliente}*,\n` +
                `Aquí tiene su código de activación para el sistema POS:\n\n` +
                `📌 *ID de Hardware:* \`${resultado.hardwareId}\`\n` +
                `🔑 *Código de Activación:* \`${resultado.codigo}\`\n` +
                `📅 *Vigencia:* ${resultado.expiracion}\n\n` +
                `*Instrucciones:*\n` +
                `1. Abra la app Rosticería POS en su tableta.\n` +
                `2. Pegue el código de activación en la pantalla de activación.\n` +
                `3. Presione el botón verde "Activar Sistema".`
            );
            btnWhatsapp.href = `https://wa.me/?text=${mensajeWa}`;

            cardResultado.classList.remove('oculto');
            cardResultado.scrollIntoView({ behavior: 'smooth' });

            HistorialLicencias.guardar(resultado);
            renderizarHistorial();

            mostrarToast("¡Código de activación generado con éxito!", "exito");
        } catch (err) {
            mostrarToast(err.message, "error");
        }
    });

    btnCopiar.addEventListener('click', () => {
        const codigo = txtCodigoGen.textContent;
        if (!codigo) return;
        navigator.clipboard.writeText(codigo).then(() => {
            mostrarToast("Código copiado al portapapeles", "exito");
            btnCopiar.textContent = "✓ ¡Copiado!";
            setTimeout(() => { btnCopiar.textContent = "📋 Copiar Código"; }, 2000);
        }).catch(() => {
            mostrarToast("No se pudo copiar automáticamente", "error");
        });
    });

    function renderizarHistorial(filtro = '') {
        const lista = HistorialLicencias.obtenerTodos();
        tablaHistorial.innerHTML = '';

        const filtroLimpio = filtro.toLowerCase().trim();
        const filtrados = lista.filter(item => {
            if (!filtroLimpio) return true;
            return (item.cliente || '').toLowerCase().includes(filtroLimpio) ||
                   (item.hardwareId || '').toLowerCase().includes(filtroLimpio) ||
                   (item.codigo || '').toLowerCase().includes(filtroLimpio);
        });

        if (filtrados.length === 0) {
            tablaHistorial.innerHTML = `<tr><td colspan="6" class="sin-datos">No hay licencias generadas aún en el historial local.</td></tr>`;
            return;
        }

        filtrados.forEach(item => {
            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td><strong>${escaparHtml(item.cliente)}</strong></td>
                <td><code class="codigo-mini">${escaparHtml(item.hardwareId)}</code></td>
                <td><code class="codigo-destacado">${escaparHtml(item.codigo)}</code></td>
                <td><span class="badge ${item.tipo === 'PERPETUA' ? 'badge-verde' : 'badge-azul'}">${escaparHtml(item.tipo)}</span></td>
                <td>${escaparHtml(item.expiracion)}</td>
                <td class="acciones-tabla">
                    <button class="btn-mini btn-copiar-fila" title="Copiar código">📋</button>
                    <button class="btn-mini btn-eliminar-fila" title="Eliminar registro">🗑️</button>
                </td>
            `;

            tr.querySelector('.btn-copiar-fila').addEventListener('click', () => {
                navigator.clipboard.writeText(item.codigo);
                mostrarToast(`Código de ${item.cliente} copiado`, "info");
            });

            tr.querySelector('.btn-eliminar-fila').addEventListener('click', () => {
                if (confirm(`¿Eliminar la licencia para "${item.cliente}" del historial local?`)) {
                    HistorialLicencias.eliminar(item.id);
                    renderizarHistorial(inputBuscarHistorial.value);
                }
            });

            tablaHistorial.appendChild(tr);
        });
    }

    if (inputBuscarHistorial) {
        inputBuscarHistorial.addEventListener('input', (e) => {
            renderizarHistorial(e.target.value);
        });
    }

    if (btnLimpiarHistorial) {
        btnLimpiarHistorial.addEventListener('click', () => {
            if (confirm("¿Está seguro de vaciar todo el historial local de licencias? Esta acción no se puede deshacer.")) {
                HistorialLicencias.limpiarTodo();
                renderizarHistorial();
                mostrarToast("Historial vaciado", "info");
            }
        });
    }

    renderizarHistorial();
});
}

function mostrarToast(mensaje, tipo = "info") {
    let contenedor = document.getElementById('contenedor-toast');
    if (!contenedor) {
        contenedor = document.createElement('div');
        contenedor.id = 'contenedor-toast';
        document.body.appendChild(contenedor);
    }
    const toast = document.createElement('div');
    toast.className = `toast toast-${tipo}`;
    toast.textContent = mensaje;
    contenedor.appendChild(toast);
    setTimeout(() => {
        toast.classList.add('visible');
    }, 10);
    setTimeout(() => {
        toast.classList.remove('visible');
        setTimeout(() => toast.remove(), 300);
    }, 3500);
}

function escaparHtml(str) {
    if (!str) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}
