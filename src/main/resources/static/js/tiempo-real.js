/* =====================================================
   Tiempo real: escucha los avisos del servidor (WebSocket/STOMP)
   y recarga solo la parte de la página que cambió.
   ===================================================== */

/**
 * Se conecta al servidor y escucha los canales indicados.
 * @param {string[]} canales  ej. ['/topic/cocina']
 * @param {function(string, string)} alRecibir  (canal, mensaje)
 */
function escucharCambios(canales, alRecibir) {
    if (typeof StompJs === 'undefined') {
        console.warn('Sin librería STOMP (¿sin internet?). Se usará solo el refresco periódico.');
        return;
    }
    const protocolo = location.protocol === 'https:' ? 'wss://' : 'ws://';
    const cliente = new StompJs.Client({
        brokerURL: protocolo + location.host + '/ws',
        reconnectDelay: 3000   // si se corta, reintenta cada 3 s
    });
    cliente.onConnect = () => {
        marcarConexion(true);
        canales.forEach(canal => cliente.subscribe(canal, msg => alRecibir(canal, msg.body)));
    };
    cliente.onWebSocketClose = () => marcarConexion(false);
    cliente.activate();
}

/**
 * Pide al servidor un pedazo de HTML y lo pone dentro del contenedor.
 * Si la sesión expiró, recarga la página completa (irá al login).
 */
function refrescar(selector, url) {
    const contenedor = document.querySelector(selector);
    if (!contenedor) return Promise.resolve();
    return fetch(url, { credentials: 'same-origin' })
        .then(r => {
            if (!r.ok || r.redirected) { location.reload(); return null; }
            return r.text();
        })
        .then(html => {
            if (html === null) return;
            // Lo que ya estaba en pantalla, para resaltar solo lo nuevo o lo que cambió
            const antes = new Set([...contenedor.querySelectorAll('[data-clave]')].map(e => e.dataset.clave));
            contenedor.innerHTML = html;
            if (antes.size) {
                contenedor.querySelectorAll('[data-clave]').forEach(e => {
                    if (!antes.has(e.dataset.clave)) e.classList.add('recien');
                });
            }
            if (window.mejorar) window.mejorar(contenedor);
        })
        .catch(() => { /* sin conexión: se intentará en el próximo aviso */ });
}

/** Refresco de respaldo cada cierto tiempo, por si se pierde algún aviso. */
function refrescarCada(segundos, selector, url) {
    setInterval(() => refrescar(selector, url), segundos * 1000);
}

/**
 * Aviso de sonido FUERTE para la cocina (y para el mozo cuando hay platos listos):
 * una campanita de mostrador: tin, tin, tin, tin (dos veces), que se escucha aunque haya bulla.
 * Los navegadores solo permiten sonido después de tocar la pantalla una vez.
 */
let audioCtx = null;
let salidaAudio = null;
function prepararAudio() {
    if (!audioCtx && (window.AudioContext || window.webkitAudioContext)) {
        audioCtx = new (window.AudioContext || window.webkitAudioContext)();
        // Compresor + volumen alto: suena fuerte sin distorsionar
        const compresor = audioCtx.createDynamicsCompressor();
        compresor.threshold.value = -18;
        compresor.knee.value = 6;
        compresor.ratio.value = 8;
        compresor.attack.value = 0.002;
        compresor.release.value = 0.15;
        salidaAudio = audioCtx.createGain();
        salidaAudio.gain.value = 1.0;
        salidaAudio.connect(compresor).connect(audioCtx.destination);
    }
    if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
}
document.addEventListener('click', prepararAudio);
document.addEventListener('touchstart', prepararAudio, { passive: true });

/**
 * Un "tin" de campana de mostrador: tono agudo con los armónicos de una campana
 * de metal (no son múltiplos exactos, por eso suena a campana y no a pitido).
 */
function tin(ctx, destino, frecuencia, inicio, volumen) {
    // [multiplicador, peso, duración]: el tono principal dura más, los agudos se apagan rápido
    [[1, 1, 1.4], [2.76, 0.45, 0.7], [5.40, 0.22, 0.4], [8.93, 0.1, 0.25]].forEach(([mult, peso, dura]) => {
        const osc = ctx.createOscillator();
        const vol = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(frecuencia * mult, inicio);
        vol.gain.setValueAtTime(0.0001, inicio);
        vol.gain.exponentialRampToValueAtTime(volumen * peso, inicio + 0.004);
        vol.gain.exponentialRampToValueAtTime(0.0001, inicio + dura);
        osc.connect(vol).connect(destino);
        osc.start(inicio);
        osc.stop(inicio + dura + 0.05);
    });
}

/** Campana de pedido nuevo: tin, tin, tin, tin… y otra vez, para que se oiga aunque haya bulla. */
function campanaTinTin(ctx, destino, t) {
    [0, 0.3, 0.6, 0.9, 1.6, 1.9, 2.2, 2.5].forEach(d => tin(ctx, destino, 1760, t + d, 0.9));
}

function sonarAviso() {
    prepararAudio();
    if (!audioCtx) return;
    campanaTinTin(audioCtx, salidaAudio, audioCtx.currentTime + 0.02);
    if (navigator.vibrate) navigator.vibrate([120, 180, 120, 180, 120, 180, 120]);
}

/**
 * Aviso de DEMORA (un pedido pasó a rojo): distinto a la campana de pedido nuevo,
 * son tres pitidos graves que bajan, como "¡ojo, ojo, ojo!".
 */
function sonarDemora() {
    prepararAudio();
    if (!audioCtx) return;
    const t = audioCtx.currentTime + 0.02;
    [[784, 0], [659, 0.28], [523, 0.56]].forEach(([f, d]) => {
        const osc = audioCtx.createOscillator();
        const vol = audioCtx.createGain();
        osc.type = 'square';
        osc.frequency.setValueAtTime(f, t + d);
        vol.gain.setValueAtTime(0.0001, t + d);
        vol.gain.exponentialRampToValueAtTime(0.35, t + d + 0.015);
        vol.gain.setValueAtTime(0.35, t + d + 0.16);
        vol.gain.exponentialRampToValueAtTime(0.0001, t + d + 0.22);
        osc.connect(vol).connect(salidaAudio);
        osc.start(t + d);
        osc.stop(t + d + 0.25);
    });
    if (navigator.vibrate) navigator.vibrate([150, 80, 150, 80, 150]);
}

/** Indicador "En vivo" (verde) o "Reconectando" (gris). */
function marcarConexion(conectado) {
    const indicador = document.getElementById('en-vivo');
    if (!indicador) return;
    indicador.classList.toggle('conectado', conectado);
    indicador.textContent = conectado ? 'En vivo' : 'Reconectando…';
    indicador.title = conectado
        ? 'Los cambios aparecen al instante'
        : 'Sin conexión en vivo: la pantalla se actualiza cada minuto';
}
