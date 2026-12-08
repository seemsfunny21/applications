/* Applications PWA — instant offline-first shell.
   The PWAs share a GitHub Pages origin, so caches are strictly namespaced.
   This service worker controls ONLY /applications/. */
const PREFIX = "applications-shell-";
const CACHE = PREFIX + "v64-zelda-images";
const SHELL = ["./", "./index.html", "./manifest.webmanifest",
  "./icon.svg", "./icon-192.png", "./icon-512.png", "./games-hero.svg",
  "./zelda/", "./zelda/style.css?v=20261208-1",
  "./zelda/assets/zelda_map.jpg", "./zelda/assets/inventory_pixel.jpg", "./zelda/assets/scene_zelda.jpg",
  "./zelda/images/chapter-01/1.png",
  "./zelda/images/chapter-01/2.png",
  "./zelda/images/chapter-01/3.png",
  "./zelda/images/chapter-01/4.png",
  "./zelda/images/chapter-01/5.png",
  "./zelda/images/chapter-01/6.png",
  "./zelda/images/chapter-01/7.png",
  "./zelda/images/chapter-01/8.png",
  "./zelda/images/chapter-01/9.png",
  "./zelda/data/battle_system_v1.json", "./zelda/data/dungeon_audit_v1.json",
  "./zelda/data/quest_index_v1.json", "./zelda/data/story_scenes_v1.json",
  "./zelda/data/storybook_v1.json", "./zelda/data/storybook_v2.json",
  "./zelda/data/storybook_v3.json", "./zelda/data/world_map_manifest_v1.json"];

self.addEventListener("install", event => {
  event.waitUntil(
    caches.open(CACHE).then(cache => cache.addAll(SHELL))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", event => {
  event.waitUntil(Promise.all([
    caches.keys().then(names => Promise.all(names
      .filter(name => name.startsWith(PREFIX) && name !== CACHE)
      .map(name => caches.delete(name)))),
    self.clients.claim()
  ]));
});

self.addEventListener("fetch", event => {
  const req = event.request;
  const url = new URL(req.url);
  const scope = new URL(self.registration.scope);
  if (req.method !== "GET" || url.origin !== scope.origin ||
      !url.pathname.startsWith(scope.pathname)) return;

  // Separate the launcher fallback from each nested game's navigation.
  // Never overwrite the launcher with a game's HTML response.
  if(req.mode==="navigate"){
    event.respondWith((async()=>{
      const cache=await caches.open(CACHE);
      const launcher=url.pathname===scope.pathname||
        url.pathname===scope.pathname+"index.html";
      try{
        const response=await fetch(req,{cache:"no-store"});
        if(response.ok&&response.type==="basic"){
          try{await cache.put(launcher?"./index.html":req,response.clone())}catch(_){}
        }
        return response;
      }catch{
        return await cache.match(req)||
          (launcher?await cache.match("./index.html")||await cache.match("./"):null)||
          Response.error();
      }
    })());
    return;
  }
  const network = fetch(req, {cache:"no-cache"}).then(async response => {
    if(response.ok && response.type === "basic") {
      try {
        const cache = await caches.open(CACHE);
        await cache.put(req, response.clone());
      } catch (_) {}
    }
    return response;
  });
  event.waitUntil(network.then(() => {}, () => {}));

  event.respondWith((async () => {
    const cache = await caches.open(CACHE);
    if (req.cache !== "reload" && req.cache !== "no-store") {
      const cached = await cache.match(req, {ignoreSearch:req.mode === "navigate"}) ||
        (req.mode === "navigate" ? await cache.match("./index.html") : null);
      if (cached) return cached;
    }
    try { return await network; }
    catch {
      return await cache.match(req, {ignoreSearch:req.mode === "navigate"}) ||
        (req.mode === "navigate" ? await cache.match("./index.html") : null) ||
        Response.error();
    }
  })());
});
