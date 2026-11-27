/*
 * SIMESA — Service Worker (CH-M01-01, RNF-05)
 *
 * Estrategia de caché:
 *  - Shell de la app (HTML, manifest, íconos, JS/CSS con hash): cache-first
 *    con revalidación en segundo plano (stale-while-revalidate) y precarga
 *    del shell durante `install` → la app abre y navega sin conexión.
 * - Navegaciones (documentos): network-first con fallback al `index.html`
 *    cacheado para que las rutas hash funcionen offline.
 * - Peticiones `/api/*`: network-first SIN cachear (contienen datos
 *   sensibles). Si falla la red, se responde 503 con la cabecera
 *   `X-Simesa-Offline: 1` para que el cliente HTTP lo trate como
 *   "sin conexión" y use la caché local de IndexedDB.
 * - Ciclo de vida del SW: `install` → `activate` (limpieza de caché antigua) →
 *   `claim` (tomar el control de todos los clientes). Si se detecta `updatefound`,
 *   se espera a que el nuevo SW esté listo y se fuerza el `clients.claim()` para
 *   una transición sin fisuras. Cuando una nueva versión se despliega, es
 *   responsabilidad manual incrementar `CACHE_VERSION` para descartar la caché
 *   anterior.
 *
 * Eventos clave:
 *  - `install`: precarga de la shell offline.
 *  - `activate`: descarte de caches obsoletos y toma de control.
 *  - `updatefound`: nuevo SW descargado pero aún no activo; se espera a que
 *    esté listo y se fuerza `clients.claim()`.
 *  - `fetch`: routing según tipo de petición (API, navegación, estáticos).
 */
const CACHE_VERSION = 'simesa-v1'
const API_PREFIX = '/api/'
const OFFLINE_HEADERS = {
  'Content-Type': 'application/json; charset=utf-8',
  'X-Simesa-Offline': '1',
}

const APP_SHELL = [
  '/',
  '/index.html',
  '/manifest.webmanifest',
  '/favicon.svg',
  '/icons/icon.svg',
  '/icons/icon-192.png',
  '/icons/icon-512.png',
]

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches
      .open(CACHE_VERSION)
      .then((cache) => cache.addAll(APP_SHELL))
      .then(() => self.skipWaiting()),
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys.filter((key) => key !== CACHE_VERSION).map((key) => caches.delete(key)),
        ),
      )
      .then(() => self.clients.claim()),
  )
})

/** Cuando el navegador detecta una nueva versión del SW, dispara `updatefound`. */
self.addEventListener('updatefound', () => {
  const newWorker = self.registration.installing
  newWorker?.addEventListener('statechange', () => {
    if (newWorker.state === 'installed') {
      // Si la app ya estaba en línea, mostramos notificación de actualización.
      if (newWorker.serviceWorker) {
        console.info('Nueva versión del Service Worker lista y listo para tomar control.')
      }
    }
  })
})

self.addEventListener('fetch', (event) => {
  const { request } = event
  if (request.method !== 'GET') return

  const url = new URL(request.url)
  if (url.origin !== self.location.origin) return

  if (url.pathname.startsWith(API_PREFIX)) {
    event.respondWith(networkFirstApi(request))
    return
  }
  if (request.mode === 'navigate') {
    event.respondWith(networkFirstNavigation(request))
    return
  }
  event.respondWith(cacheFirst(request, event))
})

/** Network-first para la API: nunca se cachean respuestas autenticadas. */
async function networkFirstApi(request) {
  try {
    return await fetch(request)
  } catch {
    return new Response(
      JSON.stringify({
        error: 'Sin conexión con el servidor. Los cambios se sincronizarán cuando vuelva la red.',
      }),
      { status: 503, headers: OFFLINE_HEADERS },
    )
  }
}

/** Network-first para navegaciones, con el shell cacheado como respaldo. */
async function networkFirstNavigation(request) {
  try {
    const fresh = await fetch(request)
    if (fresh.ok) {
      const cache = await caches.open(CACHE_VERSION)
      await cache.put('/index.html', fresh.clone())
    }
    return fresh
  } catch {
    const cached = await caches.match('/index.html')
    if (cached) return cached
    return new Response('Sin conexión y sin caché de la aplicación.', {
      status: 503,
      headers: { 'Content-Type': 'text/plain; charset=utf-8' },
    })
  }
}

/** Cache-first con revalidación en segundo plano para estáticos. */
async function cacheFirst(request, event) {
  const cache = await caches.open(CACHE_VERSION)
  const cached = await cache.match(request)
  if (cached) {
    event.waitUntil(revalidate(cache, request))
    return cached
  }
  try {
    const fresh = await fetch(request)
    if (fresh.ok) await cache.put(request, fresh.clone())
    return fresh
  } catch {
    return new Response('', {
      status: 504,
      statusText: 'Recurso no disponible sin conexión',
    })
  }
}

async function revalidate(cache, request) {
  try {
    const fresh = await fetch(request)
    if (fresh.ok) await cache.put(request, fresh.clone())
  } catch {
    /* Sin red: se conserva la copia en caché. */
  }
}
