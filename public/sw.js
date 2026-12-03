const VERSION = "brief-v19";
const SHELL_CACHE = VERSION + "-shell";
const API_CACHE = VERSION + "-api";
const IMG_CACHE = VERSION + "-img";
const SHELL = [
  "/",
  "/styles.css",
  "/app.js",
  "/manifest.webmanifest",
  "/icon-192.png",
  "/icon-512.png",
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(SHELL_CACHE)
      .then((cache) => cache.addAll(SHELL))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(
        keys.filter((key) => !key.startsWith(VERSION)).map((key) => caches.delete(key))
      ))
      .then(() => self.clients.claim())
  );
});

async function networkFirst(request, cacheName, fallbackUrl) {
  const cache = await caches.open(cacheName);
  try {
    const response = await fetch(request);
    if (response && (response.ok || response.type === "opaque")) {
      cache.put(request, response.clone());
    }
    return response;
  } catch (error) {
    const hit = await cache.match(request);
    if (hit) return hit;
    if (fallbackUrl) {
      const fallback = await cache.match(fallbackUrl);
      if (fallback) return fallback;
    }
    return new Response(JSON.stringify({ error: "offline", count: 0, articles: [] }), {
      status: 503,
      headers: { "Content-Type": "application/json; charset=utf-8" },
    });
  }
}

async function cacheFirst(request, cacheName, shouldPut) {
  const cache = await caches.open(cacheName);
  const hit = await cache.match(request);
  if (hit) return hit;
  const response = await fetch(request);
  if (shouldPut && response && (response.ok || response.type === "opaque")) {
    cache.put(request, response.clone());
  }
  return response;
}

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;

  const url = new URL(request.url);

  if (url.origin === location.origin && url.pathname.startsWith("/api/")) {
    if (url.pathname.startsWith("/api/articles") || url.pathname.startsWith("/api/article")) {
      event.respondWith(networkFirst(request, API_CACHE));
    }
    return;
  }

  if (url.origin === location.origin) {
    if (request.mode === "navigate") {
      event.respondWith(networkFirst(request, SHELL_CACHE, "/"));
      return;
    }
    event.respondWith(cacheFirst(request, SHELL_CACHE, false));
    return;
  }

  if (request.destination === "image") {
    event.respondWith(cacheFirst(request, IMG_CACHE, true));
  }
});
