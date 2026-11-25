/* Автономная оболочка. Данные пациентов и ответы API сюда не попадают. */
const prefix = 'pro-insult-speech-' + self.registration.scope + '-';
const CACHE = prefix + 'v1';
const shell = ['index.html', 'speech.js', 'mobile-speech.js'];
const runtime = 'mobile-asr/vosk-0.0.8.js';
const urls = new Set([...shell, runtime].map(f => new URL(f, self.registration.scope).href));
self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.addAll([...shell, runtime])).then(() => self.skipWaiting()));
});
self.addEventListener('activate', event => {
  event.waitUntil((async () => {
    for (const key of await caches.keys()) {
      if (key.startsWith(prefix) && key !== CACHE) await caches.delete(key);
    }
    await self.clients.claim();
  })());
});
self.addEventListener('fetch', event => {
  if (event.request.method !== 'GET') return;
  const url = new URL(event.request.url);
  url.hash = '';
  if (url.href === self.registration.scope) url.pathname += 'index.html';
  if (!urls.has(url.href)) return;
  event.respondWith((async () => {
    const cache = await caches.open(CACHE);
    const cached = await cache.match(url.href);
    if (url.pathname.endsWith(runtime) && cached) return cached;
    try {
      const response = await fetch(event.request);
      if (response.ok) await cache.put(url.href, response.clone()).catch(() => {});
      return response;
    } catch (error) {
      if (cached) return cached;
      throw error;
    }
  })());
});
