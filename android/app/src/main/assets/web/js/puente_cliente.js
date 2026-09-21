/**
 * puente_cliente.js — Wrapper con Promises para invocar los métodos nativos de Kotlin
 * expuestos en window.PuenteAndroid con fallback para pruebas locales.
 */
const Puente = {
    estaDisponible() {
        return typeof window.PuenteAndroid !== 'undefined';
    },

    invocar(metodo, ...args) {
        return new Promise((resolve, reject) => {
            try {
                if (this.estaDisponible() && typeof window.PuenteAndroid[metodo] === 'function') {
                    console.log(`[Puente] Invocando: ${metodo}`, JSON.stringify(args));
                    const resultadoStr = window.PuenteAndroid[metodo](...args);
                    console.log(`[Puente] Retorno de ${metodo}:`, resultadoStr);
                    try {
                        const json = JSON.parse(resultadoStr);
                        resolve(json);
                    } catch (e) {
                        resolve(resultadoStr);
                    }
                } else {
                    console.warn(`[Puente Mock] ${metodo} invocado sin entorno nativo Android. Disponible: ${this.estaDisponible()}`);
                    resolve(this.mockRespuesta(metodo, args));
                }
            } catch (err) {
                console.error(`[Puente] Error en llamada a ${metodo}:`, err);
                reject(err);
            }
        });
    },

    mockRespuesta(metodo, args) {
        if (metodo === 'autenticarPin') {
            const pin = args[0];
            if (pin === '1234') return { exito: true, usuario: { id: 1, nombre: 'Administrador', rol: 'ADMINISTRADOR' } };
            if (pin === '0000') return { exito: true, usuario: { id: 2, nombre: 'Cajero Demo', rol: 'CAJERO' } };
            return { exito: false, mensaje: 'PIN no válido' };
        }
        if (metodo === 'obtenerProductos') return [];
        if (metodo === 'obtenerTurnoActivo') return { existe: false };
        if (metodo === 'obtenerListaTurnos' || metodo === 'obtenerListaTurnosDia') return [];
        if (metodo === 'obtenerCorteTurno' || metodo === 'obtenerCorteConsolidadoDia') {
            return {
                exito: true,
                esConsolidado: metodo === 'obtenerCorteConsolidadoDia',
                cajero: 'Cajero Mock',
                apertura: '2026-09-19 08:00:00',
                cierre: 'En curso',
                estado: 'ABIERTO',
                montoApertura: 500,
                ventasEfectivo: 350,
                ventasTarjeta: 120,
                ventasTransferencia: 0,
                totalVentas: 470,
                totalGastos: 50,
                cantidadGastos: 1,
                cantidadVentas: 2,
                efectivoEsperado: 800,
                efectivoContado: 800,
                diferencia: 0,
                flujoNetoEfectivo: 300
            };
        }
        if (metodo === 'modificarValoresCorte') {
            return { exito: true, mensaje: 'Valores actualizados (Mock)' };
        }
        if (metodo === 'obtenerConfiguracion') return { negocio_nombre: 'Rosticería Mock' };
        if (metodo === 'obtenerHardwareId') return 'RPOS-MOCK-1234-ABCD-5678';
        if (metodo === 'obtenerEstadoLicencia') {
            const guardada = localStorage.getItem('pos_licencia_mock');
            if (guardada) return JSON.parse(guardada);
            return {
                activada: true,
                hardwareId: 'RPOS-MOCK-1234-ABCD-5678',
                tipo: 'PERPETUA',
                fechaExpiracion: null,
                mensaje: 'Licencia activa (Modo Mock)'
            };
        }
        if (metodo === 'activarLicencia') {
            const clave = args[0];
            if (clave && clave.startsWith('RPOS-')) {
                const estado = {
                    activada: true,
                    hardwareId: 'RPOS-MOCK-1234-ABCD-5678',
                    tipo: clave.includes('PERM') ? 'PERPETUA' : 'TEMPORAL',
                    fechaExpiracion: clave.includes('PERM') ? null : '2026-12-31',
                    mensaje: '¡Activación mock exitosa!'
                };
                localStorage.setItem('pos_licencia_mock', JSON.stringify(estado));
                return { exito: true, mensaje: '¡Activación exitosa!', tipo: estado.tipo };
            }
            return { exito: false, mensaje: 'Código mock inválido (debe iniciar con RPOS-)' };
        }
        if (metodo === 'desactivarLicencia') {
            localStorage.removeItem('pos_licencia_mock');
            return { exito: true, mensaje: 'Licencia mock desactivada' };
        }
        return { exito: true, mensaje: 'OK (Modo Prueba)' };
    }
};
