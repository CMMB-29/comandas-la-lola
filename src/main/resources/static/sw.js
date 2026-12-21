/* =====================================================
   La Lola · Service worker
   - Guarda en el celular el diseño (CSS, JS, íconos) para que abra rápido.
   - Las pantallas (HTML) SIEMPRE se piden al servidor: los pedidos y la caja
     tienen que estar al día. Si no hay internet, muestra /offline.html.
   - Al cambiar CSS o JS, sube el número de VERSION para que se renueve.
   ===================================================== */
const VERSION = 'la-lola-v39';
const PRECARGA = [
    '/offline.html',
    '/css/app.css',
    '/js/app.js',
    '/js/tiempo-real.js',
    '/img/iconos.svg',
    '/img/logo.png',
    '/img/favicon.png',
    '/img/app/icono-192.png'
];

self.addEventListener('install', (e) => {
    e.waitUntil(caches.open(VERSION).then((c) => c.addAll(PRECARGA)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (e) => {
    e.waitUntil(
        caches.keys()
            .then((nombres) => Promise.all(nombres.filter((n) => n !== VERSION).map((n) => caches.delete(n))))
            .then(() => self.clients.claim())
    );
});

self.addEventListener('fetch', (e) => {
    const req = e.request;
    if (req.method !== 'GET') return;                       // formularios: siempre al servidor
    const url = new URL(req.url);
    if (url.origin !== location.origin) return;             // fuentes y librerías externas: como siempre

    // Pantallas: red primero; sin conexión, la página de "sin internet"
    if (req.mode === 'navigate') {
        e.respondWith(fetch(req).catch(() => caches.match('/offline.html')));
        return;
    }

    // Diseño: responde con lo guardado y lo actualiza por detrás
    if (/^\/(css|js|img)\//.test(url.pathname)) {
        e.respondWith(
            caches.open(VERSION).then((cache) =>
                cache.match(req).then((guardado) => {
                    const deRed = fetch(req)
                        .then((resp) => {
                            if (resp.ok) cache.put(req, resp.clone());
                            return resp;
                        })
                        .catch(() => guardado);
                    return guardado || deRed;
                })
            )
        );
    }
    // Todo lo demás (fragmentos en vivo, /ws, Excel, respaldos): sin tocar
});
