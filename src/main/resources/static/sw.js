'use strict';
/*
 * Service worker for the Tally Report PWA.
 *  - App shell: pre-cached with fresh copies; served network first (4 s), the cached copy offline. Network first
 *    keeps the page and its scripts from the same release; the page also checks that (BUILD in app.js).
 *  - Page navigations: network first, fall back to the cached shell.
 *  - GET /api/**: network first, fall back to the last copy (read reports offline).
 *  - POST/PUT/DELETE: network only — the app tells the user when offline.
 *  - Google Fonts: cache first.
 * Bump VERSION on every release so clients pick up the new shell.
 */
const VERSION = 'v18';
const SHELL = `sclad-shell-${VERSION}`;
const API = `sclad-api-${VERSION}`;
const FONTS = 'sclad-fonts';

const SHELL_FILES = [
    '/', '/index.html', '/css/material.css', '/css/sheet.css', '/js/i18n.js', '/js/people.js', '/js/photos.js', '/js/calc.js', '/js/admin.js', '/js/outbox.js', '/js/transfer.js', '/js/theme.js', '/js/mail.js', '/js/guide.js',
    '/js/sheet-i18n.js', '/js/barcode.js', '/js/sheet.js', '/js/sheet-load.js', '/js/app.js',
    '/manifest.webmanifest', '/icons/icon-192.png', '/icons/icon-512.png', '/icons/favicon-32.png',
    '/flags/he.svg', '/flags/en.svg', '/flags/ru.svg'
];

self.addEventListener('install', e => {
    // cache: 'reload' — never fill the new cache from the browser's HTTP cache (could be the previous release)
    e.waitUntil(caches.open(SHELL)
        .then(c => c.addAll(SHELL_FILES.map(u => new Request(u, {cache: 'reload'}))))
        .then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
    e.waitUntil(
        caches.keys()
            .then(keys => Promise.all(keys.filter(k => ![SHELL, API, FONTS].includes(k)).map(k => caches.delete(k))))
            .then(() => self.clients.claim()));
});

self.addEventListener('fetch', e => {
    const req = e.request;
    const url = new URL(req.url);

    if (url.origin === 'https://fonts.googleapis.com' || url.origin === 'https://fonts.gstatic.com') {
        e.respondWith(cacheFirst(req, FONTS));
        return;
    }
    if (url.origin !== self.location.origin || req.method !== 'GET') return;          // writes: network only
    if (url.pathname.startsWith('/actuator') || url.pathname.startsWith('/swagger')
        || url.pathname.startsWith('/v3/api-docs')) return;

    if (url.pathname.startsWith('/api/auth/') || url.pathname.startsWith('/api/v1/users')) return; // never cache auth / users
    if (url.pathname.startsWith('/api/')) {
        e.respondWith(networkFirst(req, API));
    } else if (req.mode === 'navigate') {
        e.respondWith(fetch(req, {cache: 'no-cache'}).catch(() => caches.match('/index.html')));
    } else {
        e.respondWith(networkFirst(req, SHELL, 4000));
    }
});

async function cacheFirst(req, name) {
    const hit = await caches.match(req);
    if (hit) return hit;
    const res = await fetch(req);
    if (res.ok || res.type === 'opaque') (await caches.open(name)).put(req, res.clone());
    return res;
}

/** Network first; the cached copy when offline, on an error, or (timeoutMs) when the network is too slow. */
async function networkFirst(req, name, timeoutMs = 0) {
    const cache = await caches.open(name);
    try {
        const network = fetch(req, {cache: 'no-cache'});
        const res = timeoutMs
            ? await Promise.race([network, new Promise((_, no) => setTimeout(() => no(new Error('slow')), timeoutMs))])
            : await network;
        if (res.ok) cache.put(req, res.clone());
        return res;
    } catch (err) {
        const hit = await cache.match(req);
        if (hit) return hit;
        throw err;
    }
}


self.addEventListener('message', e => {
    if (e.data === 'skipWaiting') self.skipWaiting();
    if (e.data === 'clearApi') caches.delete(API);   // on sign-out: no reports left on the device
});
