// Açık Arttırma service worker'ı.
// Oyun canlı olduğu için hiçbir şey önbellekten oynatılmaz. Tek işi: internet yokken sayfa açılmaya
// çalışılırsa tarayıcının hata ekranı yerine "Bağlantı yok" sayfasını göstermek.
const CACHE = 'acik-arttirma-v1';
const OFFLINE_URL = '/offline.html';

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((c) => c.add(OFFLINE_URL)));
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener('fetch', (event) => {
  const { request } = event;
  // Sadece sayfa açılışları: API, WebSocket ve dosyalar her zamanki gibi ağdan gider.
  if (request.mode !== 'navigate') return;
  event.respondWith(fetch(request).catch(() => caches.match(OFFLINE_URL)));
});
