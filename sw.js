// Keeps a copy of every file on the phone, so the game works with no internet.
// Change the number whenever a file changes: phones then download the new version and play it from the next start.
const CACHE = 'koiller-3';
const FILES = [
  './', 'style.css', 'main.js', 'world.js', 'music.js', 'manifest.webmanifest',
  'assets/Background.webp',
  'assets/BossDown.webp',
  'assets/BossLeft.webp',
  'assets/BossRight.webp',
  'assets/BossUp.webp',
  'assets/Heart.webp',
  'assets/HeartEmpty.webp',
  'assets/LionfishBullet.webp',
  'assets/MusicBoss.m4a',
  'assets/MusicWaves.m4a',
  'assets/PistolDown.webp',
  'assets/PistolLeft.webp',
  'assets/PistolRight.webp',
  'assets/PistolUp.webp',
  'assets/PlayerBullet.webp',
  'assets/PlayerDown.webp',
  'assets/PlayerLeft.webp',
  'assets/PlayerRight.webp',
  'assets/PlayerUp.webp',
  'assets/PufferfishBullet.webp',
  'assets/ShotgunDown.webp',
  'assets/ShotgunLeft.webp',
  'assets/ShotgunRight.webp',
  'assets/ShotgunUp.webp',
  'assets/SpawnPortal.webp',
  'assets/SwordfishBullet.webp',
  'assets/Title.webp',
  'assets/icon-180.png',
  'assets/icon-512.png',
];

self.addEventListener('install', e => e.waitUntil(
  caches.open(CACHE).then(cache => cache.addAll(FILES.map(file => new Request(file, { cache: 'reload' })))).then(() => self.skipWaiting())));

self.addEventListener('activate', e => e.waitUntil(
  caches.keys().then(keys => Promise.all(keys.filter(key => key.startsWith('koiller-') && key !== CACHE).map(key => caches.delete(key))))));

self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET') return;
  e.respondWith(caches.open(CACHE).then(cache => cache.match(e.request, { ignoreSearch: true })).then(hit => hit ?? fetch(e.request)));
});
