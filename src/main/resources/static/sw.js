// §8.5 PWA：只預先快取頁面外框；/api/ 一律走網路、不快取（搜尋結果要即時，也不占手機空間）
const VERSION = 'shell-v1';
const SHELL = ['/offline.html', '/style.css', '/tree.js', '/favicon.svg', '/manifest.webmanifest',
               '/icons/icon-192.png', '/icons/icon-512.png'];

self.addEventListener('install', e => {
    e.waitUntil(caches.open(VERSION).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
    e.waitUntil(caches.keys()
        .then(keys => Promise.all(keys.filter(k => k !== VERSION).map(k => caches.delete(k))))
        .then(() => self.clients.claim()));
});

self.addEventListener('fetch', e => {
    const url = new URL(e.request.url);
    if (e.request.method !== 'GET' || url.origin !== location.origin || url.pathname.startsWith('/api/')) return;

    // 頁面：先走網路，離線時顯示 offline.html
    if (e.request.mode === 'navigate') {
        e.respondWith(fetch(e.request).catch(() => caches.match('/offline.html')));
        return;
    }
    // 外框檔案：先走網路並更新快取，離線時用快取
    if (SHELL.includes(url.pathname)) {
        e.respondWith(fetch(e.request)
            .then(res => { const copy = res.clone(); caches.open(VERSION).then(c => c.put(e.request, copy)); return res; })
            .catch(() => caches.match(e.request)));
    }
});
