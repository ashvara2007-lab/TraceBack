const CACHE_NAME = "traceback-shell-v6";
const SHELL_ASSETS = [
  "./",
  "./index.html",
  "./offline.html",
  "./manifest.json",
  "./css/style.css",
  "./js/config.js",
  "./js/api.js",
  "./js/auth.js",
  "./js/app.js",
  "./vendor/html5-qrcode.min.js",
  "./vendor/qrcode.min.js",
  "./assets/auth-campus.jpg",
  "./assets/hero-campus.jpg",
  "./icons/favicon.svg",
  "./icons/icon-192.png",
  "./icons/icon-512.png",
  "./icons/icon-maskable-512.png",
  "./icons/apple-touch-icon.png"
];

self.addEventListener("install", event => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then(cache => cache.addAll(SHELL_ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", event => {
  event.waitUntil(
    caches.keys()
      .then(keys => Promise.all(
        keys.filter(key => key !== CACHE_NAME).map(key => caches.delete(key))
      ))
      .then(() => self.clients.claim())
  );
});

function isSensitiveOrApiRequest(request, url) {
  if (request.method !== "GET") return true;
  if (url.origin !== self.location.origin) return true;
  if (url.pathname.includes("/api/")) return true;
  if (request.headers.has("authorization")) return true;
  return false;
}

self.addEventListener("fetch", event => {
  const { request } = event;
  const url = new URL(request.url);

  // Never cache API responses, auth headers, user data, or protected images.
  if (isSensitiveOrApiRequest(request, url)) {
    return;
  }

  if (request.mode === "navigate") {
    event.respondWith(
      fetch(request).catch(() => caches.match("./offline.html"))
    );
    return;
  }

  // Network-first for shell files so UI updates take effect immediately while staying offline-resilient.
  event.respondWith(
    fetch(request)
      .then(response => {
        if (response && response.ok && response.type === "basic") {
          const clone = response.clone();
          caches.open(CACHE_NAME).then(cache => cache.put(request, clone));
        }
        return response;
      })
      .catch(() => caches.match(request))
  );
});
