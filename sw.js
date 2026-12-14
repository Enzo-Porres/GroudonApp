/* Service worker de Groudon: permite abrir la app sin conexión.
   Toda la app es un único HTML, así que solo se guarda esa página.
   Con red se sirve siempre la última versión; sin red (o si tarda), la guardada.
   El progreso no pasa por aquí: vive en localStorage. */
'use strict';
const CACHE = 'groudon-v1';
const PAGE = './';
const TIMEOUT_MS = 3000;

/** Descarga la página y actualiza la copia guardada. */
async function refresh() {
  const res = await fetch(PAGE, { cache: 'no-cache' });
  if (!res.ok) throw new Error('HTTP ' + res.status);
  await (await caches.open(CACHE)).put(PAGE, res.clone());
  return res;
}

self.addEventListener('install', e => e.waitUntil(refresh().then(() => self.skipWaiting())));

self.addEventListener('activate', e => e.waitUntil((async () => {
  const names = await caches.keys();
  await Promise.all(names.filter(n => n.startsWith('groudon-') && n !== CACHE).map(n => caches.delete(n)));
  await self.clients.claim();
})()));

self.addEventListener('fetch', e => {
  if (e.request.mode !== 'navigate') return;
  const path = new URL(e.request.url).pathname, scope = new URL(self.registration.scope).pathname;
  if (path !== scope && path !== scope + 'index.html') return;      // otras páginas: sin intervenir

  const network = refresh();
  e.waitUntil(network.catch(() => {}));                             // termina de actualizar en segundo plano
  e.respondWith((async () => {
    const saved = await caches.match(PAGE, { cacheName: CACHE });
    if (!saved) return network;
    const slow = new Promise(resolve => setTimeout(resolve, TIMEOUT_MS, saved));
    return Promise.race([network.catch(() => saved), slow]);
  })());
});

// Tocar un aviso trae la app al frente, o la abre si estaba cerrada.
self.addEventListener('notificationclick', e => {
  e.notification.close();
  e.waitUntil((async () => {
    const [open] = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    return open ? open.focus() : self.clients.openWindow(self.registration.scope);
  })());
});
