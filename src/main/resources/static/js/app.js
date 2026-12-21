/* =====================================================
   La Lola · comportamiento de la interfaz
   Todo usa "delegación de eventos": funciona también en las
   partes de la página que se recargan en tiempo real.
   ===================================================== */
(function () {
    'use strict';

    const URL_ICONOS = document.documentElement.dataset.iconos || '/img/iconos.svg';

    function icono(nombre, clase) {
        return '<svg class="ic ' + (clase || '') + '" aria-hidden="true"><use href="' + URL_ICONOS + '#' + nombre + '"></use></svg>';
    }

    /* ---------- Avisos (toasts) ---------- */
    function contenedorAvisos() {
        let c = document.querySelector('.toasts');
        if (!c) {
            c = document.createElement('div');
            c.className = 'toasts';
            c.setAttribute('role', 'status');
            c.setAttribute('aria-live', 'polite');
            document.body.appendChild(c);
        }
        return c;
    }

    function cerrarAviso(toast) {
        if (!toast || toast.classList.contains('saliendo')) return;
        toast.classList.add('saliendo');
        setTimeout(() => toast.remove(), 260);
    }

    function programarCierre(toast) {
        const ms = toast.classList.contains('toast-error') ? 7000 : 4000;
        toast.style.setProperty('--dura', ms + 'ms');   // la barrita de tiempo dura lo mismo
        let t = setTimeout(() => cerrarAviso(toast), ms);
        toast.addEventListener('mouseenter', () => clearTimeout(t));
        toast.addEventListener('mouseleave', () => {
            toast.classList.add('reanuda');
            t = setTimeout(() => cerrarAviso(toast), 2000);
        });
    }

    /** Muestra un aviso desde JavaScript: aviso('Guardado', 'ok' | 'error') */
    window.aviso = function (texto, tipo) {
        const t = document.createElement('div');
        t.className = 'toast' + (tipo === 'error' ? ' toast-error' : '');
        t.innerHTML = icono(tipo === 'error' ? 'triangle-alert' : 'circle-check')
            + '<span class="toast-texto"></span>'
            + '<button type="button" class="toast-cerrar" aria-label="Cerrar">' + icono('x', 'ic-sm') + '</button>';
        t.querySelector('.toast-texto').textContent = texto;
        contenedorAvisos().appendChild(t);
        programarCierre(t);
    };

    document.addEventListener('click', e => {
        const b = e.target.closest('.toast-cerrar');
        if (b) cerrarAviso(b.closest('.toast'));
    });

    /* ---------- Confirmación propia (data-confirmar en el <form>) ---------- */
    let dialogo = null;
    function pedirConfirmacion(texto, accion) {
        return new Promise(resolver => {
            if (!window.HTMLDialogElement) { resolver(window.confirm(texto)); return; }
            if (!dialogo) {
                dialogo = document.createElement('dialog');
                dialogo.className = 'dialogo';
                dialogo.innerHTML =
                    '<form method="dialog">' +
                    '<div class="dialogo-cuerpo"><div class="dialogo-ic">' + icono('triangle-alert') + '</div>' +
                    '<div><h2>¿Seguro?</h2><p></p></div></div>' +
                    '<div class="dialogo-acciones">' +
                    '<button class="btn btn-sec" value="no">Cancelar</button>' +
                    '<button class="btn" value="si" data-confirma></button>' +
                    '</div></form>';
                document.body.appendChild(dialogo);
            }
            dialogo.querySelector('p').textContent = texto;
            dialogo.querySelector('[data-confirma]').textContent = accion || 'Sí, continuar';
            dialogo.returnValue = '';
            dialogo.onclose = () => resolver(dialogo.returnValue === 'si');
            dialogo.showModal();
        });
    }

    /* ---------- Envío de formularios: confirmación y anti doble toque ---------- */
    document.addEventListener('submit', e => {
        const form = e.target;
        if (e.defaultPrevented || form.method === 'dialog') return;
        const boton = e.submitter;

        if (form.dataset.confirmar && !form.dataset.confirmado) {
            e.preventDefault();
            pedirConfirmacion(form.dataset.confirmar, form.dataset.confirmarAccion).then(ok => {
                if (!ok) return;
                form.dataset.confirmado = '1';
                form.requestSubmit(boton || undefined);
            });
            return;
        }
        if (form.dataset.enviando) { e.preventDefault(); return; }
        form.dataset.enviando = '1';
        if (boton) {
            boton.classList.add('cargando');
            // Se desactiva un instante después, para no perder los datos del botón
            setTimeout(() => { boton.disabled = true; }, 0);
        }
    });

    // Al volver con el botón "atrás", los formularios quedan usables de nuevo
    window.addEventListener('pageshow', () => {
        document.querySelectorAll('form[data-enviando]').forEach(f => {
            delete f.dataset.enviando;
            delete f.dataset.confirmado;
        });
        document.querySelectorAll('.cargando').forEach(b => { b.classList.remove('cargando'); b.disabled = false; });
    });

    /* ---------- Cantidades con + / − (input con data-stepper) ---------- */
    function prepararSteppers(raiz) {
        raiz.querySelectorAll('input[data-stepper]:not([data-listo])').forEach(input => {
            input.dataset.listo = '1';
            const caja = document.createElement('div');
            caja.className = 'stepper' + (input.dataset.stepper === 'ancho' ? ' stepper-ancho' : '');
            input.parentNode.insertBefore(caja, input);
            caja.innerHTML = '<button type="button" data-paso="-1" aria-label="Menos">' + icono('minus') + '</button>';
            caja.appendChild(input);
            caja.insertAdjacentHTML('beforeend', '<button type="button" data-paso="1" aria-label="Más">' + icono('plus') + '</button>');
        });
    }
    document.addEventListener('click', e => {
        const b = e.target.closest('.stepper [data-paso]');
        if (!b) return;
        const input = b.parentNode.querySelector('input');
        const min = input.min !== '' ? Number(input.min) : -Infinity;
        const max = input.max !== '' ? Number(input.max) : Infinity;
        const actual = input.value === '' ? (Number(b.dataset.paso) > 0 ? min - 1 : min + 1) : Number(input.value);
        input.value = Math.min(max, Math.max(min, actual + Number(b.dataset.paso)));
        input.dispatchEvent(new Event('input', { bubbles: true }));
        input.dispatchEvent(new Event('change', { bubbles: true }));
    });

    /* ---------- Reloj y saludo ---------- */
    function actualizarReloj() {
        const ahora = new Date();
        const hh = String(ahora.getHours()).padStart(2, '0');
        const mm = String(ahora.getMinutes()).padStart(2, '0');
        document.querySelectorAll('[data-reloj]').forEach(el => {
            el.innerHTML = hh + '<span class="dos-puntos">:</span>' + mm;
        });
        const h = ahora.getHours();
        const saludo = h < 12 ? 'Buenos días' : (h < 19 ? 'Buenas tardes' : 'Buenas noches');
        document.querySelectorAll('[data-saludo]').forEach(el => { el.textContent = saludo; });
    }

    /* ---------- Mostrar / ocultar contraseña ---------- */
    document.addEventListener('click', e => {
        const b = e.target.closest('[data-ver-clave]');
        if (!b) return;
        const input = b.parentNode.querySelector('input');
        const ver = input.type === 'password';
        input.type = ver ? 'text' : 'password';
        b.innerHTML = icono(ver ? 'eye-off' : 'eye');
        b.setAttribute('aria-label', ver ? 'Ocultar contraseña' : 'Mostrar contraseña');
    });

    /* ---------- Buscador de la carta ---------- */
    const normalizar = t => (t || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '');
    document.addEventListener('input', e => {
        const buscador = e.target.closest('[data-buscar]');
        if (!buscador) return;
        const q = normalizar(buscador.value.trim());
        let visibles = 0;
        document.querySelectorAll('[data-seccion]').forEach(sec => {
            let enSeccion = 0;
            sec.querySelectorAll('[data-producto]').forEach(p => {
                const ok = !q || normalizar(p.dataset.producto).includes(q);
                p.hidden = !ok;
                if (ok) enSeccion++;
            });
            sec.hidden = enSeccion === 0;
            visibles += enSeccion;
        });
        const vacio = document.querySelector('[data-sin-resultados]');
        if (vacio) vacio.hidden = visibles > 0;
    });

    /* ---------- Caja: montos rápidos y vuelto ---------- */
    function actualizarVuelto() {
        const form = document.querySelector('[data-cobro]');
        if (!form) return;
        const saldo = Number(form.dataset.saldo || 0);
        const monto = Number(form.querySelector('[name=monto]').value || 0);
        const elegido = form.querySelector('[name=metodo]:checked') || form.querySelector('[name=metodo]');
        const metodo = elegido ? elegido.value : 'EFECTIVO';
        const caja = form.querySelector('[data-vuelto]');
        const vuelto = monto - saldo;
        if (metodo === 'EFECTIVO' && vuelto > 0.004) {
            caja.hidden = false;
            caja.querySelector('strong').textContent = 'S/ ' + vuelto.toFixed(2);
        } else {
            caja.hidden = true;
        }
    }
    document.addEventListener('click', e => {
        const b = e.target.closest('[data-monto]');
        if (!b) return;
        const input = b.closest('form').querySelector('[name=monto]');
        input.value = Number(b.dataset.monto).toFixed(2);
        actualizarVuelto();
    });
    document.addEventListener('input', e => { if (e.target.closest('[data-cobro]')) actualizarVuelto(); });
    document.addEventListener('change', e => {
        const form = e.target.closest('[data-cobro]');
        if (!form) return;
        // Con Yape, Plin o tarjeta no hay vuelto: el monto no puede pasar de lo que falta
        if (e.target.name === 'metodo' && e.target.value !== 'EFECTIVO') {
            const input = form.querySelector('[name=monto]');
            const saldo = Number(form.dataset.saldo || 0);
            if (Number(input.value) > saldo) input.value = saldo.toFixed(2);
        }
        actualizarVuelto();
    });

    /* ---------- Pestañas (Menú / Otros) ---------- */
    document.addEventListener('click', e => {
        const tab = e.target.closest('[data-pestana]');
        if (!tab) return;
        const grupo = tab.closest('[data-pestanas]');
        grupo.querySelectorAll('[data-pestana]').forEach(t => {
            const activa = t === tab;
            t.classList.toggle('activa', activa);
            t.setAttribute('aria-selected', activa);
            document.getElementById(t.dataset.pestana).hidden = !activa;
        });
        try { sessionStorage.setItem('pestana-pedido', tab.dataset.pestana); } catch (err) { /* sin almacenamiento */ }
    });
    function restaurarPestana() {
        let guardada = null;
        try { guardada = sessionStorage.getItem('pestana-pedido'); } catch (err) { /* sin almacenamiento */ }
        const tab = guardada && document.querySelector('[data-pestana="' + guardada + '"]');
        if (tab) tab.click();
    }

    /* ---------- App en el celular (PWA) ---------- */
    if ('serviceWorker' in navigator && window.isSecureContext) {
        window.addEventListener('load', () => {
            navigator.serviceWorker.register('/sw.js').catch(() => { /* sin service worker: funciona igual */ });
        });
    }
    const yaInstalada = window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
    let pedidoInstalar = null;
    window.addEventListener('beforeinstallprompt', (e) => {
        e.preventDefault();            // en vez del aviso del navegador, mostramos nuestro botón
        pedidoInstalar = e;
        if (yaInstalada) return;
        const lugar = document.querySelector('.topbar-der') || document.querySelector('.login-caja');
        if (!lugar || document.querySelector('[data-instalar]')) return;
        const boton = document.createElement('button');
        boton.type = 'button';
        boton.className = 'btn-instalar';
        boton.dataset.instalar = '';
        boton.title = 'Instalar La Lola en este celular';
        boton.innerHTML = icono('smartphone', 'ic-sm') + '<span>Instalar app</span>';
        if (lugar.matches('.login-caja')) lugar.append(boton); else lugar.prepend(boton);
    });
    document.addEventListener('click', (e) => {
        const boton = e.target.closest('[data-instalar]');
        if (!boton || !pedidoInstalar) return;
        pedidoInstalar.prompt();
        pedidoInstalar.userChoice.finally(() => { pedidoInstalar = null; boton.remove(); });
    });
    window.addEventListener('appinstalled', () => {
        document.querySelectorAll('[data-instalar]').forEach(b => b.remove());
        window.aviso('La Lola quedó instalada en tu pantalla de inicio.');
    });

    /* =====================================================
       Efectos
       ===================================================== */
    const sinMovimiento = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    // Las animaciones de entrada solo al abrir la pantalla (no en cada actualización en vivo)
    setTimeout(() => document.documentElement.classList.remove('inicio-anim'), 1800);

    // Sombra en la barra superior al bajar
    const topbar = document.querySelector('.topbar');
    if (topbar) {
        const sombra = () => topbar.classList.toggle('con-sombra', window.scrollY > 6);
        window.addEventListener('scroll', sombra, { passive: true });
        sombra();
    }

    // Onda al tocar botones, mesas, accesos, pestañas...
    const CON_ONDA = '.btn, .mesa, .acceso, .pestana, .chip, .cuenta, .metodo-caja, .tabbar a, .nav a';
    document.addEventListener('pointerdown', e => {
        if (sinMovimiento || e.button > 0) return;
        const el = e.target.closest(CON_ONDA);
        if (!el || el.disabled) return;
        if (getComputedStyle(el).position === 'static') el.style.position = 'relative';
        let caja = el.querySelector(':scope > .onda-caja');
        if (!caja) {
            caja = document.createElement('span');
            caja.className = 'onda-caja';
            el.appendChild(caja);
        }
        const r = el.getBoundingClientRect();
        const lado = Math.max(r.width, r.height) * 2.2;
        const onda = document.createElement('span');
        onda.className = 'onda';
        onda.style.width = onda.style.height = lado + 'px';
        onda.style.left = (e.clientX - r.left - lado / 2) + 'px';
        onda.style.top = (e.clientY - r.top - lado / 2) + 'px';
        caja.appendChild(onda);
        setTimeout(() => onda.remove(), 650);
    });

    // Los montos grandes cuentan desde cero al abrir la pantalla
    function contar(el) {
        const m = el.textContent.trim().match(/^(\D*?)([\d,]+(?:\.(\d+))?)(.*)$/);
        if (!m) return;
        const [, antes, numero, decimales, despues] = m;
        const final = parseFloat(numero.replace(/,/g, ''));
        if (!isFinite(final) || final === 0) return;
        const dec = decimales ? decimales.length : 0;
        const conComas = numero.includes(',');
        const formato = n => {
            let s = n.toFixed(dec);
            if (conComas) s = s.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
            return antes + s + despues;
        };
        const dura = 900;
        const inicio = performance.now();
        const paso = ahora => {
            const t = Math.min(1, (ahora - inicio) / dura);
            el.textContent = formato(final * (1 - Math.pow(1 - t, 3)));
            if (t < 1) requestAnimationFrame(paso);
        };
        el.textContent = formato(0);
        requestAnimationFrame(paso);
    }

    // Confeti con los colores de La Lola
    function confeti() {
        if (sinMovimiento || !document.body.animate) return;
        const capa = document.createElement('div');
        capa.className = 'confeti';
        const colores = ['#ff914d', '#fca83c', '#e8343f', '#2f8f4e', '#fff2cc', '#3d1f0b'];
        const ancho = window.innerWidth;
        for (let i = 0; i < 90; i++) {
            const p = document.createElement('i');
            const tam = 6 + Math.random() * 7;
            p.style.width = tam + 'px';
            p.style.height = (tam * (Math.random() < .5 ? .45 : 1)) + 'px';
            p.style.left = (Math.random() * ancho) + 'px';
            p.style.background = colores[i % colores.length];
            if (Math.random() < .3) p.style.borderRadius = '50%';
            capa.appendChild(p);
            const deriva = (Math.random() - .5) * 220;
            const giro = (Math.random() - .5) * 1080;
            p.animate([
                { transform: 'translate3d(0, 0, 0) rotate(0deg)', opacity: 1 },
                { transform: `translate3d(${deriva}px, ${window.innerHeight * (0.75 + Math.random() * 0.35)}px, 0) rotate(${giro}deg)`, opacity: 0.9 },
            ], { duration: 1800 + Math.random() * 1400, delay: Math.random() * 350, easing: 'cubic-bezier(.2,.6,.4,1)', fill: 'forwards' });
        }
        document.body.appendChild(capa);
        setTimeout(() => capa.remove(), 3800);
    }
    window.confeti = confeti;

    /* =====================================================
       Elegir con tarjetas en vez de listas desplegables
       <select data-chips="icono">: el select sigue existiendo (oculto) y es el que se envía;
       las tarjetas solo lo manejan. Así toda la lógica que escucha "change" sigue igual.
       ===================================================== */
    function textoOpcion(op) {
        // "Tequeños (4 und.) · quedan 20" -> nombre sin el stock
        return (op.dataset.etiqueta || op.textContent.split(' · ')[0]).trim();
    }
    function detalleOpcion(op) {
        const partes = [];
        const stock = op.dataset.stock;
        if (op.dataset.recargo) partes.push('<span class="op-extra">+ S/ ' + Number(op.dataset.recargo).toFixed(2) + '</span>');
        if (op.dataset.precio) partes.push('<span class="op-precio">S/ ' + Number(op.dataset.precio).toFixed(2) + '</span>');
        // Presas: "(quedan 3)" / "(no hay)" lo pone la página en el texto
        const enTexto = op.textContent.match(/\((quedan \d+|no hay)\)/);
        const quedan = stock !== undefined && stock !== '' ? Number(stock)
            : (enTexto ? (enTexto[1] === 'no hay' ? 0 : Number(enTexto[1].replace(/\D/g, ''))) : null);
        if (quedan !== null && !isNaN(quedan)) {
            if (quedan <= 0) partes.push('<span class="op-stock agotado">Agotado</span>');
            else partes.push('<span class="op-stock' + (quedan <= 5 ? ' pocos' : '') + '">Quedan ' + quedan + '</span>');
        }
        return partes.join('');
    }
    function nombreSinParentesis(op) {
        return textoOpcion(op).replace(/\s*\((quedan \d+|no hay)\)\s*$/, '');
    }

    function construirChips(select) {
        let caja = select._chips;
        if (!caja) {
            caja = document.createElement('div');
            caja.className = 'chips-opciones' + (select.hasAttribute('data-chips-compacto') ? ' compacto' : '');
            caja.setAttribute('role', 'radiogroup');
            const label = select.id && document.querySelector('label[for="' + select.id + '"]');
            if (label) caja.setAttribute('aria-label', label.textContent.trim());
            select.after(caja);
            select.classList.add('select-oculto');
            select.tabIndex = -1;
            select._chips = caja;
            // Si el formulario se envía sin elegir, se marca el grupo
            select.addEventListener('invalid', () => {
                caja.classList.remove('falta'); void caja.offsetWidth; caja.classList.add('falta');
                caja.scrollIntoView({ behavior: 'smooth', block: 'center' });
            });
            // Si la página cambia las opciones (por ejemplo, cuántas presas quedan), se redibuja
            new MutationObserver(() => construirChips(select))
                .observe(select, { subtree: true, childList: true, characterData: true, attributes: true, attributeFilter: ['disabled'] });
        }
        const nombreIcono = select.dataset.chips;
        const grupos = [];
        let actual = { titulo: null, icono: null, opciones: [] };
        grupos.push(actual);
        [...select.children].forEach(hijo => {
            if (hijo.tagName === 'OPTGROUP') {
                actual = { titulo: hijo.label, icono: hijo.dataset.icono || null, opciones: [...hijo.children] };
                grupos.push(actual);
            } else {
                grupos[0].opciones.push(hijo);
            }
        });
        let html = '';
        grupos.forEach(g => {
            const ops = g.opciones.filter(op => op.value !== '' || select.hasAttribute('data-chips-ninguno'));
            if (!ops.length) return;
            if (g.titulo) html += '<div class="chips-titulo">' + g.titulo + '</div>';
            html += '<div class="chips-grilla">';
            ops.forEach(op => {
                const vacio = op.value === '';
                const elegido = op.value === select.value && (select.value !== '' || select.hasAttribute('data-chips-ninguno'));
                html += '<button type="button" role="radio" class="op' + (vacio ? ' op-ninguno' : '')
                    + (elegido ? ' elegido' : '') + '" data-valor="' + op.value.replace(/"/g, '&quot;') + '"'
                    + ' aria-checked="' + elegido + '"' + (op.disabled ? ' disabled' : '') + '>'
                    + '<span class="op-check">' + icono('check', 'ic-sm') + '</span>'
                    + (vacio ? '' : '<span class="op-ic">' + icono(g.icono || nombreIcono || 'utensils', 'ic-sm') + '</span>')
                    + '<span class="op-nombre"></span>'
                    + '<span class="op-detalle">' + (vacio ? '' : detalleOpcion(op)) + '</span>'
                    + '</button>';
            });
            html += '</div>';
        });
        caja.innerHTML = html;
        // Los nombres van como texto (no HTML) para no romper nada con caracteres raros
        const botones = caja.querySelectorAll('.op');
        let i = 0;
        grupos.forEach(g => g.opciones.filter(op => op.value !== '' || select.hasAttribute('data-chips-ninguno')).forEach(op => {
            botones[i++].querySelector('.op-nombre').textContent = op.value === '' ? op.textContent.trim() : nombreSinParentesis(op);
        }));
    }

    function sincronizarChips(select) {
        if (!select._chips || select.hasAttribute('data-contador')) return;
        select._chips.querySelectorAll('.op').forEach(b => {
            const si = b.dataset.valor === select.value && (select.value !== '' || select.hasAttribute('data-chips-ninguno'));
            b.classList.toggle('elegido', si);
            b.setAttribute('aria-checked', si);
        });
    }

    document.addEventListener('click', e => {
        const b = e.target.closest('.chips-opciones:not(.con-contador) .op');
        if (!b || b.disabled) return;
        const select = b.closest('.chips-opciones').previousElementSibling;
        if (!select || select.tagName !== 'SELECT') return;
        // Tocar otra vez lo que ya estaba elegido lo desmarca
        // (solo si la lista permite quedar vacía: "Elige la presa", "Sin menestra"...)
        const yaElegido = b.dataset.valor !== '' && select.value === b.dataset.valor
            && !!select.querySelector('option[value=""]');
        select.value = yaElegido ? '' : b.dataset.valor;
        select.dispatchEvent(new Event('change', { bubbles: true }));
        b.closest('.chips-opciones').classList.remove('falta');
        b.classList.remove('salta'); void b.offsetWidth; b.classList.add('salta');
    });
    // Cualquier cambio en el formulario (también los que hace la página por código) se refleja en las tarjetas
    document.addEventListener('change', e => {
        const form = e.target.form || e.target.closest('form');
        if (form) form.querySelectorAll('select[data-chips]').forEach(sincronizarChips);
    });

    /* ---------- Modo contador (<select data-chips data-contador>) ----------
       Cada toque suma uno (2 sopas, 1 ensalada...). El orden de los toques se respeta:
       la 1.ª entrada tocada va con el 1.º segundo tocado, y así. Se envía como varios campos ocultos. */
    function construirContador(select) {
        const nombre = select.getAttribute('name');
        select.removeAttribute('name');
        select.required = false;
        select._secuencia = [];
        const valores = document.createElement('div');
        valores.className = 'contador-valores';
        valores.hidden = true;
        const caja = document.createElement('div');
        caja.className = 'chips-opciones con-contador';
        const label = select.id && document.querySelector('label[for="' + select.id + '"]');
        if (label) caja.setAttribute('aria-label', label.textContent.trim());
        select.after(caja, valores);
        select.classList.add('select-oculto');
        select.tabIndex = -1;
        select._chips = caja;

        // Con grupos (<optgroup>: Bebidas, Adicionales...) cada grupo lleva su título y su ícono
        const grupos = [{ titulo: null, icono: null, opciones: [] }];
        [...select.children].forEach(hijo => {
            if (hijo.tagName === 'OPTGROUP') grupos.push({ titulo: hijo.label, icono: hijo.dataset.icono || null, opciones: [...hijo.children] });
            else grupos[0].opciones.push(hijo);
        });
        let html = '';
        grupos.forEach(g => {
            const ops = g.opciones.filter(op => op.value !== '');
            if (!ops.length) return;
            if (g.titulo) html += '<div class="chips-titulo">' + g.titulo + '</div>';
            html += '<div class="chips-grilla">';
            ops.forEach(op => {
                html += '<button type="button" class="op" data-valor="' + op.value + '"' + (op.disabled ? ' disabled' : '') + '>'
                    + '<span class="op-cuenta" aria-hidden="true">0</span>'
                    + '<span class="op-ic">' + icono(g.icono || select.dataset.chips || 'utensils', 'ic-sm') + '</span>'
                    + '<span class="op-nombre"></span>'
                    + '<span class="op-detalle">' + detalleOpcion(op) + '</span>'
                    + '<span class="op-menos" role="button" tabindex="-1" aria-label="Quitar uno">' + icono('minus', 'ic-sm') + '</span>'
                    + '</button>';
            });
            html += '</div>';
        });
        caja.innerHTML = html;
        caja.querySelectorAll('.op').forEach(b => {
            b.querySelector('.op-nombre').textContent = textoOpcion(select.querySelector('option[value="' + b.dataset.valor + '"]'));
        });

        function pintar() {
            caja.querySelectorAll('.op').forEach(b => {
                const n = select._secuencia.filter(v => v === b.dataset.valor).length;
                b.classList.toggle('elegido', n > 0);
                b.querySelector('.op-cuenta').textContent = n;
                b.setAttribute('aria-label', b.querySelector('.op-nombre').textContent + (n ? ', ' + n + ' elegidos' : ''));
            });
            valores.innerHTML = '';
            select._secuencia.forEach(v => {
                const i = document.createElement('input');
                i.type = 'hidden'; i.name = nombre; i.value = v;
                valores.appendChild(i);
            });
            select.dispatchEvent(new Event('change', { bubbles: true }));
        }
        caja.addEventListener('click', e => {
            const b = e.target.closest('.op');
            if (!b || b.disabled) return;
            const op = select.querySelector('option[value="' + b.dataset.valor + '"]');
            const actual = select._secuencia.filter(v => v === b.dataset.valor).length;
            if (e.target.closest('.op-menos')) {
                const i = select._secuencia.lastIndexOf(b.dataset.valor);
                if (i >= 0) select._secuencia.splice(i, 1);
            } else {
                const tope = op.dataset.stock !== undefined && op.dataset.stock !== '' ? Number(op.dataset.stock) : 40;
                if (actual >= tope) {
                    window.aviso('Solo quedan ' + tope + ' de ' + textoOpcion(op) + '.', 'error');
                    return;
                }
                select._secuencia.push(b.dataset.valor);
                b.classList.remove('salta'); void b.offsetWidth; b.classList.add('salta');
            }
            caja.classList.remove('falta');
            pintar();
        });
        select._limpiar = () => { select._secuencia = []; pintar(); };
        // Si cambian las opciones (cuántas quedan, agotado), se actualizan las tarjetas sin perder lo contado
        select._redibujar = () => {
            caja.querySelectorAll('.op').forEach(b => {
                const op = select.querySelector('option[value="' + b.dataset.valor + '"]');
                if (!op) return;
                b.disabled = op.disabled;
                b.querySelector('.op-detalle').innerHTML = detalleOpcion(op);
            });
        };
        pintar();
    }

    // Delivery: los botones rápidos ponen el monto y guardan
    document.addEventListener('click', e => {
        const b = e.target.closest('[data-delivery]');
        if (!b) return;
        const form = b.closest('form');
        form.querySelector('[name=monto]').value = Number(b.dataset.delivery).toFixed(2);
        form.requestSubmit();
    });

    function prepararChips(raiz) {
        raiz.querySelectorAll('select[data-chips]').forEach(s => {
            if (s._chips) return;
            if (s.hasAttribute('data-contador')) construirContador(s); else construirChips(s);
        });
    }

    /** Prepara lo que necesita JavaScript dentro de un bloque (también tras recargas en vivo). */
    window.mejorar = function (raiz) {
        prepararSteppers(raiz || document);
        prepararChips(raiz || document);
    };

    /* =====================================================
       Guardar SIN recargar la página
       Todos los formularios POST se envían por detrás. Con la respuesta del servidor
       se actualizan solo las partes que cambian ([data-vivo], o <main> si la pantalla no
       las marca), y la pantalla se queda donde estaba: sin parpadeo ni saltar arriba.
       Si el servidor manda a OTRA pantalla (abrir una mesa, volver a Mesas), se va a ella.
       Un formulario con data-recargar, o dentro de [data-ajax-propio], se maneja aparte.
       ===================================================== */
    const PENDIENTES = 'la-lola-avisos';
    const claveAccion = f => new URL(f.action, location.href).pathname.replace(/\d+/g, '#');
    const regiones = () => {
        const marcadas = [...document.querySelectorAll('[data-vivo][id]')];
        return marcadas.length ? marcadas : [...document.querySelectorAll('main')];
    };
    const enRegion = (el, lista) => lista.some(r => r.contains(el));

    function avisosDe(doc) {
        const lista = [...doc.querySelectorAll('.toasts .toast')].map(t => ({
            texto: (t.querySelector('.toast-texto') || t).textContent.trim(),
            tipo: t.classList.contains('toast-error') ? 'error' : 'ok'
        }));
        const celebrar = !!doc.querySelector('.toasts[data-celebrar="true"]');
        return { lista, celebrar, error: lista.some(a => a.tipo === 'error') };
    }
    function mostrarAvisos(av) {
        av.lista.forEach(a => window.aviso(a.texto, a.tipo));
        if (av.celebrar) setTimeout(confeti, 250);
    }
    function guardarPendientes(av) {
        try { sessionStorage.setItem(PENDIENTES, JSON.stringify(av)); } catch (e) { /* sin guardar */ }
    }

    // Copia de la respuesta lo que muestran las opciones (cuántas quedan, agotado) sin tocar lo elegido
    function claveSelect(s) { return s.id || s.getAttribute('name') || s.getAttribute('aria-label') || null; }
    function sincronizarOpciones(actual, nuevo) {
        if (!nuevo) return;
        actual.querySelectorAll('select').forEach(s => {
            const k = claveSelect(s);
            if (!k) return;
            const otro = [...nuevo.querySelectorAll('select')].find(x => claveSelect(x) === k);
            if (!otro) return;
            otro.querySelectorAll('option').forEach(on => {
                const oa = [...s.querySelectorAll('option')].find(o => o.value === on.value);
                if (!oa) return;
                [...on.attributes].forEach(at => { if (at.name !== 'selected' && oa.getAttribute(at.name) !== at.value) oa.setAttribute(at.name, at.value); });
                [...oa.attributes].forEach(at => { if (at.name !== 'selected' && !on.hasAttribute(at.name)) oa.removeAttribute(at.name); });
                oa.disabled = on.disabled;
                if (oa.textContent !== on.textContent) oa.textContent = on.textContent;
            });
            if (s._redibujar) s._redibujar(); else if (s._chips) construirChips(s);
        });
    }
    // El formulario que se envió queda como lo dejó el servidor (vacío para el siguiente pedido)
    function sincronizarValores(actual, nuevo) {
        if (!nuevo) return;
        const porNombre = (raiz, n) => [...raiz.querySelectorAll('input, textarea')].filter(i => i.name === n);
        actual.querySelectorAll('input, textarea').forEach(i => {
            if (!i.name || ['hidden', 'file', 'submit', 'button'].includes(i.type)) return;
            const iguales = porNombre(actual, i.name);
            if (i.type === 'radio' || i.type === 'checkbox') {
                const otro = porNombre(nuevo, i.name).find(x => x.value === i.value);
                if (otro) i.checked = otro.hasAttribute('checked');
                return;
            }
            const otro = porNombre(nuevo, i.name)[iguales.indexOf(i)];
            if (otro) i.value = i.tagName === 'TEXTAREA' ? otro.textContent : (otro.getAttribute('value') || '');
        });
        actual.querySelectorAll('select').forEach(s => {
            if (s._limpiar) { s._limpiar(); return; }
            const k = claveSelect(s);
            const otro = k && [...nuevo.querySelectorAll('select')].find(x => claveSelect(x) === k);
            if (!otro) return;
            const sel = otro.querySelector('option[selected]');
            s.value = sel ? sel.value : (otro.querySelector('option') || {}).value || '';
            s.dispatchEvent(new Event('change', { bubbles: true }));
        });
        actual.dispatchEvent(new Event('change', { bubbles: true }));
    }
    function formIgual(doc, form) {
        const k = claveAccion(form);
        const mios = [...document.querySelectorAll('form')].filter(f => f.method.toLowerCase() === 'post' && claveAccion(f) === k);
        const suyos = [...doc.querySelectorAll('form')].filter(f => (f.getAttribute('method') || '').toLowerCase() === 'post'
            && new URL(f.getAttribute('action') || '', location.href).pathname.replace(/\d+/g, '#') === k);
        return suyos[mios.indexOf(form)] || suyos[0] || null;
    }

    function aplicar(doc, form) {
        const av = avisosDe(doc);
        const lista = regiones();
        const y = window.scrollY;
        const formEnRegion = enRegion(form, lista);
        const nuevoForm = formEnRegion ? null : formIgual(doc, form);
        // 1. Las partes que cambian
        lista.forEach(r => {
            const nuevo = r.tagName === 'MAIN' ? doc.querySelector('main') : doc.getElementById(r.id);
            if (!nuevo) return;
            const abiertos = new Set([...r.querySelectorAll('details[open][id], details[open][class]')]
                .map(d => d.id || d.className));
            r.innerHTML = nuevo.innerHTML;
            r.querySelectorAll('details').forEach(d => { if (abiertos.has(d.id || d.className)) d.open = true; });
            window.mejorar(r);
            document.dispatchEvent(new CustomEvent('actualizado', { detail: r }));
        });
        if (doc.title) document.title = doc.title;
        // 2. Los formularios que no se reemplazaron: cantidades al día; el enviado, limpio (si salió bien)
        document.querySelectorAll('form').forEach(f => {
            if (f.method.toLowerCase() !== 'post' || enRegion(f, lista)) return;
            sincronizarOpciones(f, formIgual(doc, f));
        });
        if (!formEnRegion && !av.error) {
            sincronizarValores(form, nuevoForm);
            const dlg = form.closest('dialog[open]');
            if (dlg) dlg.close();
        }
        window.scrollTo({ top: y, behavior: 'instant' });
        actualizarVuelto();
        mostrarAvisos(av);
    }

    function terminar(form) {
        delete form.dataset.enviando;
        delete form.dataset.confirmado;
        if (form._boton) { form._boton.disabled = false; form._boton = null; }
        document.querySelectorAll('.cargando').forEach(b => { b.classList.remove('cargando'); b.disabled = false; });
    }

    document.addEventListener('submit', async e => {
        const form = e.target;
        if (e.defaultPrevented || (form.getAttribute('method') || '').toLowerCase() !== 'post') return;
        if (form.hasAttribute('data-recargar') || form.closest('[data-ajax-propio]') || form.target) return;
        const ruta = new URL(form.action, location.href).pathname;
        if (ruta === '/login' || ruta === '/logout') return;
        e.preventDefault();
        form._boton = e.submitter || null;

        const datos = new FormData(form, e.submitter || undefined);
        const conArchivo = [...datos.values()].some(v => v instanceof File && v.name);
        let r;
        try {
            r = await fetch(form.action, {
                method: 'POST', credentials: 'same-origin', cache: 'no-store',
                body: conArchivo ? datos : new URLSearchParams(datos)
            });
        } catch (err) {
            window.aviso('No hay conexión. Revisa el internet e inténtalo otra vez.', 'error');
            terminar(form);
            return;
        }
        try {
            const tipo = r.headers.get('content-type') || '';
            if (!r.ok || !tipo.includes('text/html')) {
                window.aviso('No se pudo completar. Inténtalo otra vez.', 'error');
                return;
            }
            const destino = new URL(r.url);
            const html = await r.text();
            const doc = new DOMParser().parseFromString(html, 'text/html');
            // Otra pantalla (abrir mesa, volver a Mesas, cuenta pagada...): se va a ella con sus avisos
            if (r.redirected && destino.pathname !== location.pathname) {
                guardarPendientes(avisosDe(doc));
                location.assign(destino.pathname + destino.search);
                return;
            }
            aplicar(doc, form);
        } catch (err) {
            location.reload();
        } finally {
            terminar(form);
        }
    });

    /* ---------- Pedidos web por confirmar: aviso en todas las pantallas del mozo ---------- */
    function vigilarPedidosWeb() {
        const header = document.querySelector('[data-web-pendientes="true"]');
        if (!header) return;
        let antes = null, aviso = null;
        const enMesas = location.pathname === '/mozo/mesas' || location.pathname === '/mozo' || location.pathname === '/mozo/';
        async function revisar() {
            try {
                const r = await fetch('/caja/web/pendientes', { cache: 'no-store', credentials: 'same-origin' });
                if (!r.ok || r.redirected) return;
                const n = parseInt(await r.text(), 10) || 0;
                if (antes !== null && n > antes) {
                    if (typeof sonarAviso === 'function') sonarAviso();
                    window.aviso(n === 1 ? 'Llegó un pedido web.' : 'Hay ' + n + ' pedidos web por confirmar.');
                }
                antes = n;
                if (enMesas) return;   // en Mesas ya se ven
                if (n > 0 && !aviso) {
                    aviso = document.createElement('a');
                    aviso.className = 'aviso-web';
                    aviso.href = '/mozo/mesas#pedidos-web';
                    document.body.appendChild(aviso);
                }
                if (aviso) {
                    aviso.hidden = n === 0;
                    aviso.innerHTML = icono('shopping-bag') + '<span></span>';
                    aviso.querySelector('span').textContent = n === 1 ? '1 pedido web por confirmar' : n + ' pedidos web por confirmar';
                }
            } catch (e) { /* sin conexión: se revisa después */ }
        }
        revisar();
        setInterval(revisar, 20000);
    }

    document.addEventListener('DOMContentLoaded', () => {
        vigilarPedidosWeb();
        document.querySelectorAll('.toast').forEach(programarCierre);
        window.mejorar(document);
        actualizarReloj();
        setInterval(actualizarReloj, 15000);
        restaurarPestana();
        actualizarVuelto();
        if (!sinMovimiento) {
            document.querySelectorAll('.recibo-grande strong, .cuenta-total, .comanda-total strong, [data-contar]').forEach(contar);
        }
        const avisos = document.querySelector('.toasts[data-celebrar="true"]');
        if (avisos) setTimeout(confeti, 250);
        // Avisos que vienen de la pantalla anterior (se guardó sin recargar y el servidor mandó aquí)
        try {
            const p = JSON.parse(sessionStorage.getItem(PENDIENTES) || 'null');
            sessionStorage.removeItem(PENDIENTES);
            if (p) mostrarAvisos(p);
        } catch (e) { /* nada */ }
    });
})();
