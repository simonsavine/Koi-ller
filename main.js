import { World, ENEMIES, BULLETS, PLAYER_HEIGHT, MAX_HEALTH, hasSpawned, explosionTime, addRun } from './world.js';
import { music } from './music.js';

const $ = id => document.getElementById(id);
const canvas = $('game');
const g = canvas.getContext('2d');

// The Mac version's screen is 1512 x 982. The play area here has the window's shape but the same area,
// so the waves are as crowded as on the Mac. A phone is zoomed out: 1.4 times wider and higher,
// because at the Mac's size the fish and the cops filled too much of the small screen.
const ZOOM_OUT = matchMedia('(pointer: coarse)').matches ? 1.4 : 1;
const PLAY_AREA = 1512 * 982 * ZOOM_OUT ** 2;
const STICK = 56; // radius in screen px

let screen = 'title'; // title, playing, paused or over
let world = null;
let view = { width: 0, height: 0, inset: 0, scale: 1, left: 0, top: 0 };
let lastTime = null;
const thumbs = { move: null, fire: null, centre: { x: 0, y: 0 } };
const keys = new Set();

// Private browsing can refuse storage; the game then just forgets the scores
const calm = matchMedia('(prefers-reduced-motion: reduce)'); // a phone setting for people who get motion sick
const load = (key, fallback) => { try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; } };
const save = (key, value) => { try { localStorage.setItem(key, JSON.stringify(value)); } catch { /* not saved */ } };
let top10 = load('topRuns', []);
let muted = load('muted', false);

// ---- Images

const images = {};
const names = [...Object.values(BULLETS).map(b => b.image), 'SpawnPortal'];
for (const who of ['Player', ...Object.values(ENEMIES).map(e => e.sprites)]) {
  for (const facing of ['Down', 'Up', 'Left', 'Right']) names.push(who + facing);
}
const ready = Promise.all(names.map(async name => {
  images[name] = new Image();
  images[name].src = `assets/${name}.webp`;
  await images[name].decode();
}));

// ---- Screens

function show(next) {
  screen = next;
  document.body.dataset.screen = next;
  if (next === 'paused') music.pause(); else music.resume();
  releaseThumbs();
}

function startRun() {
  layout();
  const shape = Math.max(1, (view.width - 2 * view.inset) / view.height);
  const height = Math.sqrt(PLAY_AREA / shape);
  const firstWave = Number(new URLSearchParams(location.search).get('wave')) || 1; // "?wave=5" goes straight to the Salmon
  world = new World(height * shape, height, Math.max(1, Math.floor(firstWave)));
  show('playing');
  layout();
  updateStatus();
}

function pause() { if (screen === 'playing') show('paused'); }

function endRun() {
  music.stop();
  let place = -1;
  if (world.score > 0) {
    ({ runs: top10, place } = addRun(top10, { score: world.score, wave: world.wave }));
    save('topRuns', top10);
  }
  $('result').textContent = `SCORE ${world.score}   WAVE ${world.wave}`;
  $('runs').replaceChildren(...top10.map((run, i) => {
    const row = document.createElement('li');
    row.classList.toggle('mine', i === place);
    for (const text of [`${i + 1}.`, run.score, `wave ${run.wave}`]) {
      row.append(Object.assign(document.createElement('span'), { textContent: text }));
    }
    return row;
  }));
  $('no-runs').hidden = top10.length > 0;
  show('over');
}

let shown = '';
function updateStatus() {
  const status = `${world.health} hearts, score ${world.score}, wave ${world.wave}`;
  if (status === shown) return; // the page only changes when a number does
  shown = status;
  $('hearts').replaceChildren(...Array.from({ length: MAX_HEALTH }, (_, i) =>
    Object.assign(new Image(), { src: `assets/${i < world.health ? 'Heart' : 'HeartEmpty'}.webp`, alt: '' })));
  $('numbers').textContent = `score: ${world.score}  wave: ${world.wave}`;
  $('status').setAttribute('aria-label', status);
}

function setMuted(next) {
  muted = next;
  save('muted', muted);
  music.mute(muted);
  for (const button of document.querySelectorAll('.mute')) button.textContent = muted ? 'MUSIC OFF' : 'MUSIC ON';
}

// ---- Layout

function layout() {
  const style = getComputedStyle($('hud')); // its padding holds the notch widths, which only CSS can read
  const inset = Math.max(parseFloat(style.paddingLeft), parseFloat(style.paddingRight));
  const width = innerWidth, height = innerHeight;
  const dpr = Math.min(devicePixelRatio, 2); // 3x costs twice the work and looks the same at this size
  const w = Math.round(width * dpr), h = Math.round(height * dpr);
  if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }

  const playWidth = width - 2 * inset;
  // Before the first run there is no world yet, so the title screen uses the size it would have
  const shape = Math.max(1, playWidth / height);
  const worldHeight = world?.height ?? Math.sqrt(PLAY_AREA / shape), worldWidth = world?.width ?? worldHeight * shape;
  const scale = Math.min(playWidth / worldWidth, height / worldHeight);
  view = { width, height, inset, dpr, scale, worldWidth, worldHeight,
    left: (width - worldWidth * scale) / 2, top: (height - worldHeight * scale) / 2 };
  if (height > width && matchMedia('(pointer: coarse)').matches) pause(); // the "turn your phone" page covers the game
}

// ---- Game loop

function frame(now) {
  requestAnimationFrame(frame);
  const dt = Math.min((now - (lastTime ?? now)) / 1000, 0.05); // after a hiccup, move at most 0.05 s
  lastTime = now;
  if (screen === 'playing') {
    const before = world.health;
    world.update(dt);
    if (world.health < before) navigator.vibrate?.(60); // Android only; iPhones don't offer it to web pages
    updateStatus();
    music.play(world.isBossWave ? 'boss' : 'waves');
    if (world.isOver) endRun();
  }
  draw();
}

// ---- Drawing

function draw() {
  g.setTransform(view.dpr, 0, 0, view.dpr, 0, 0);
  g.clearRect(0, 0, view.width, view.height);
  g.save();
  g.translate(view.left, view.top);
  g.scale(view.scale, view.scale);

  const live = screen === 'playing' || screen === 'paused';
  const bigBoom = live && world.explosions.find(boom => boom.type === ENEMIES.salmon);
  if (bigBoom && !calm.matches) { // the Salmon's death shakes the screen
    const shake = 16 * (1 - bigBoom.age / explosionTime(bigBoom.type));
    g.translate(Math.sin(bigBoom.age * 71) * shake, Math.sin(bigBoom.age * 57) * shake);
  }
  if (!world) {
    sprite(images.PlayerUp, view.worldWidth / 2, view.worldHeight - PLAYER_HEIGHT / 2, PLAYER_HEIGHT);
  } else {
    if (live) world.bullets.forEach(drawBullet); // under the fish, so shots appear from its body
    // After a hit the fish blinks: it is skipped for half of every fifth of a second
    const hidden = live && world.safeFor > 0 && !world.bossEntering && world.safeFor % 0.2 < 0.1;
    if (!hidden) sprite(images['Player' + world.facing], world.x, world.y, PLAYER_HEIGHT);
    if (live) { // once the run is over, the cops and bullets leave
      const here = world.enemies.filter(hasSpawned);
      here.forEach(drawEnemy);
      world.explosions.forEach(drawExplosion);
      here.filter(e => e.type === ENEMIES.salmon).forEach(drawHealthBar);
      world.enemyBullets.forEach(drawBullet);
      for (const e of world.enemies) if (!hasSpawned(e)) drawEntrance(e);
    }
  }
  g.restore();
  if (screen === 'playing') drawThumbs();
}

function sprite(image, x, y, height) {
  const width = height * image.width / image.height;
  g.drawImage(image, x - width / 2, y - height / 2, width, height);
}

const drawEnemy = e => sprite(images[e.type.sprites + e.facing], e.x, e.y, e.type.height);

function drawBullet(b) {
  g.save();
  g.translate(b.x, b.y);
  g.rotate(b.type.spins ? b.age * 9 : Math.atan2(b.vy, b.vx)); // the art points right
  if (b.vx < 0 && !b.type.spins) g.scale(1, -1); // flying left: flip it, or it would be upside down
  sprite(images[b.type.image], 0, 0, b.type.height);
  g.restore();
}

/** A dying cop: one blast. The dying Salmon: a big one with four smaller ones going off around it. */
function drawExplosion(boom) {
  const { type, x, y, age } = boom;
  const progress = age / explosionTime(type); // 0 = just died, 1 = gone
  g.save();
  g.globalAlpha = Math.max(0, 1 - progress * 4); // the cop swells and vanishes in the flash
  g.translate(x, y);
  g.scale(1 + progress, 1 + progress);
  sprite(images[type.sprites + boom.facing], 0, 0, type.height);
  g.restore();

  if (type === ENEMIES.salmon) {
    blast(x, y, type.height * 1.5, progress);
    for (let i = 0; i < 4; i++) {
      const angle = i * 2.4, late = (age - 0.2 - i * 0.18) / 0.7;
      if (late > 0 && late < 1) blast(x + Math.cos(angle) * 150, y + Math.sin(angle) * 150, 220, late);
    }
  } else {
    blast(x, y, type.height, progress);
  }

  g.save();
  g.globalAlpha = Math.min(1, 2 - progress * 2);
  g.font = `bold ${type === ENEMIES.salmon ? 72 : 40}px Menlo, monospace`;
  g.textAlign = 'center';
  g.lineJoin = 'round';
  g.lineWidth = 8;
  g.strokeStyle = 'rgb(30 15 10)';
  const top = y - 40 - progress * 90;
  g.strokeText(`+${type.score}`, x, top);
  g.fillStyle = 'yellow';
  g.fillText(`+${type.score}`, x, top);
  g.restore();
}

/** One underwater explosion: a flash, a shock ring, sparks flying out and bubbles rising. progress goes from 0 to 1. */
function blast(x, y, size, progress) {
  const out = 1 - (1 - progress) ** 3; // fast at first, then slowing down, as if pushing through water
  g.save();
  g.translate(x, y);

  const radius = size * (0.15 + 0.45 * out);
  const fire = g.createRadialGradient(0, 0, 0, 0, 0, radius);
  fire.addColorStop(0, 'white');
  fire.addColorStop(0.35, 'rgb(255 225 90)');
  fire.addColorStop(0.85, 'rgb(255 120 20)');
  fire.addColorStop(1, 'rgb(255 120 20 / 0)');
  g.globalAlpha = Math.max(0, Math.min(1, 2.6 - progress * 4.5)); // bright, then gone quickly: half-faded orange looks muddy on blue
  g.fillStyle = fire;
  g.beginPath(); g.arc(0, 0, radius, 0, 2 * Math.PI); g.fill();

  g.globalAlpha = Math.min(1, 2 - progress * 2);
  g.strokeStyle = 'white';
  g.lineWidth = 1 + 14 * (1 - progress);
  g.beginPath(); g.arc(0, 0, size * (0.1 + 0.7 * out), 0, 2 * Math.PI); g.stroke();

  for (let i = 0; i < 22; i++) {
    const angle = i * 2.4, reach = size * (0.45 + i % 5 * 0.12) * out; // 2.4 radians apart looks random
    g.fillStyle = ['rgb(240 90 20)', 'rgb(255 210 60)', 'white'][i % 3];
    g.beginPath(); g.arc(Math.cos(angle) * reach, Math.sin(angle) * reach, (8 + i % 4 * 4) * (1 - progress), 0, 2 * Math.PI); g.fill();
  }

  g.lineWidth = 2;
  for (let i = 0; i < 10; i++) {
    const side = Math.sin(i * 2.4) * size * 0.4;
    g.beginPath(); g.arc(side, size * (0.2 - (0.5 + i % 3 * 0.2) * progress), 4 + i % 4 * 3, 0, 2 * Math.PI); g.stroke();
  }
  g.restore();
}

function drawHealthBar(boss) {
  const left = boss.x - 110, barTop = Math.max(50, boss.y - boss.type.height / 2 - 24);
  g.fillStyle = 'rgb(0 0 0 / .67)';
  g.beginPath(); g.roundRect(left - 3, barTop - 3, 226, 18, 5); g.fill();
  g.fillStyle = 'rgb(230 40 30)';
  g.beginPath(); g.roundRect(left, barTop, 220 * boss.health / boss.type.health, 12, 4); g.fill();
  g.font = 'bold 30px Menlo, monospace';
  g.textAlign = 'center';
  g.lineJoin = 'round';
  g.lineWidth = 6;
  g.strokeStyle = 'rgb(30 15 10)';
  g.strokeText('THE SALMON', boss.x, barTop - 14);
  g.fillStyle = 'white';
  g.fillText('THE SALMON', boss.x, barTop - 14);
}

/** 0 before start, 1 after end, and a straight line in between. */
const ramp = (value, start, end) => Math.max(0, Math.min(1, (value - start) / (end - start)));

function drawGrowing(e, scale, opacity) {
  g.save();
  g.globalAlpha = opacity;
  g.translate(e.x, e.y);
  g.scale(scale, scale);
  g.translate(-e.x, -e.y);
  drawEnemy(e);
  g.restore();
}

function drawEntrance(e) {
  const progress = e.age / e.type.spawnTime; // 0 = just started, 1 = fully here
  if (e.type === ENEMIES.salmon) drawBossEntrance(e, progress); else drawCopEntrance(e, progress);
}

/** A whirlpool opens, the cop grows out of its centre, and the whirlpool closes. */
function drawCopEntrance(e, progress) {
  const open = Math.max(0, Math.sin(Math.PI * Math.min(1, progress * 1.05))); // 0 -> 1 -> 0
  g.save();
  g.globalAlpha = Math.min(1, open * 1.6);
  g.translate(e.x, e.y);
  g.rotate(progress * 9);
  sprite(images.SpawnPortal, 0, 0, e.type.height * 1.25 * open);
  g.restore();

  const arrive = ramp(progress, 0.35, 0.9);
  drawGrowing(e, 0.25 + 0.75 * arrive, arrive);

  g.save();
  g.globalAlpha = 1 - progress;
  g.strokeStyle = 'white';
  g.lineWidth = 2;
  for (let i = 0; i < 14; i++) {
    const angle = i * 2.4; // 2.4 radians apart never lines up, so it looks random
    const distance = e.type.height * (0.2 + 0.6 * progress * (1 + i % 3 * 0.25));
    g.beginPath();
    g.arc(e.x + Math.cos(angle) * distance, e.y + Math.sin(angle) * distance, (5 + i % 4 * 4) / 2, 0, 2 * Math.PI);
    g.stroke();
  }
  g.restore();
}

/** Like a western gunfight: the lights go down, a spotlight closes in and the Salmon's name appears. */
function drawBossEntrance(e, progress) {
  const open = ramp(progress, 0, 0.25);
  const fade = 1 - ramp(progress, 0.85, 1); // everything but the Salmon fades away at the end
  // The whole screen in game pixels, including the strips beside the play area
  const left = -view.left / view.scale, edge = -view.top / view.scale;
  const width = view.width / view.scale, height = view.height / view.scale;

  g.save();
  g.globalAlpha = open * fade;
  const radius = e.type.height * (2.6 - 1.75 * open);
  const light = g.createRadialGradient(e.x, e.y, 0, e.x, e.y, radius);
  light.addColorStop(0, 'rgb(255 190 90 / .22)');
  light.addColorStop(0.97, 'rgb(255 190 90 / .22)');
  light.addColorStop(1, 'rgb(0 0 0 / .73)');
  g.fillStyle = light;
  g.fillRect(left, edge, width, height);

  g.globalAlpha = 1;
  g.fillStyle = 'black';
  const bar = 120 * Math.min(open, fade);
  g.fillRect(left, edge, width, bar);
  g.fillRect(left, edge + height - bar, width, bar);

  g.globalAlpha = ramp(progress, 0.45, 0.6) * fade;
  g.fillStyle = 'rgb(255 140 130)';
  g.font = 'bold 84px Menlo, monospace';
  g.textAlign = 'center';
  g.fillText('THE SALMON', left + width / 2, edge + height - 32);
  g.restore();

  const arrive = ramp(progress, 0.2, 0.45);
  drawGrowing(e, 0.9 + 0.1 * arrive, arrive);
}

function circle(x, y, radius, fill) {
  g.beginPath();
  g.arc(x, y, radius, 0, 2 * Math.PI);
  g.fillStyle = fill;
  g.fill();
  g.stroke();
}

function drawThumbs() {
  if (!matchMedia('(pointer: coarse)').matches) return; // a computer uses the keyboard
  const centre = thumbs.move === null ? { x: view.inset + 90, y: view.height - 90 } : thumbs.centre;
  g.strokeStyle = 'rgb(255 255 255 / .7)';
  g.lineWidth = 2;
  g.globalAlpha = thumbs.move === null ? 0.5 : 1;
  circle(centre.x, centre.y, STICK, 'rgb(0 0 0 / .2)');
  circle(centre.x + world.stickX * STICK, centre.y + world.stickY * STICK, 26, 'rgb(255 255 255 / .5)');
  g.globalAlpha = thumbs.fire === null ? 0.6 : 1;
  const x = view.width - view.inset - 80, y = view.height - 80;
  circle(x, y, 42, 'rgb(0 0 0 / .2)');
  g.translate(x, y);
  g.rotate(-Math.PI / 2);
  sprite(images.PlayerBullet, 0, 0, 15);
  g.globalAlpha = 1;
}

// ---- Thumbs. Left half of the screen: a stick that appears under the thumb. Right half: hold to shoot.

canvas.addEventListener('pointerdown', e => {
  if (screen !== 'playing') return;
  music.resume(); // iPhones can stop the sound after a call; any tap brings it back
  if (e.pointerType === 'mouse' || e.clientX >= innerWidth / 2) {
    if (thumbs.fire === null) { thumbs.fire = e.pointerId; world.firing = true; }
  } else if (thumbs.move === null) {
    thumbs.move = e.pointerId;
    thumbs.centre = { x: e.clientX, y: e.clientY };
  }
});

addEventListener('pointermove', e => {
  if (e.pointerId !== thumbs.move || screen !== 'playing') return;
  let dx = (e.clientX - thumbs.centre.x) / STICK, dy = (e.clientY - thumbs.centre.y) / STICK;
  const push = Math.hypot(dx, dy);
  if (push > 1) { // the stick follows a thumb that slides too far, so turning back is instant
    dx /= push;
    dy /= push;
    thumbs.centre = { x: e.clientX - dx * STICK, y: e.clientY - dy * STICK };
  }
  const still = push < 0.2; // a resting thumb is never perfectly still
  world.stickX = still ? 0 : dx;
  world.stickY = still ? 0 : dy;
});

function release(e) {
  if (e.pointerId === thumbs.move) { thumbs.move = null; if (world) world.stickX = world.stickY = 0; }
  if (e.pointerId === thumbs.fire) { thumbs.fire = null; if (world) world.firing = false; }
}
addEventListener('pointerup', release);
addEventListener('pointercancel', release);
// Stops iPhone Safari's long-press magnifier and double-tap zoom over the game
canvas.addEventListener('touchstart', e => e.preventDefault(), { passive: false });

function releaseThumbs() {
  thumbs.move = thumbs.fire = null;
  keys.clear();
  if (world) { world.stickX = world.stickY = 0; world.firing = false; }
}

// ---- Keyboard, for playing on a computer: same keys as the Java version

function steer() {
  const held = (...codes) => codes.some(code => keys.has(code)) ? 1 : 0;
  const x = held('ArrowRight', 'KeyD') - held('ArrowLeft', 'KeyA'), y = held('ArrowDown', 'KeyS') - held('ArrowUp', 'KeyW');
  const length = Math.hypot(x, y) || 1; // diagonals aren't faster
  world.stickX = x / length;
  world.stickY = y / length;
  world.firing = keys.has('Space');
}
addEventListener('keydown', e => {
  if (e.metaKey || e.ctrlKey || e.altKey) return;
  if (e.code === 'Digit0' && !e.repeat) setMuted(!muted);
  if (e.code === 'Escape' && !e.repeat) { if (screen === 'paused') show('playing'); else pause(); }
  if (screen !== 'playing') return;
  if (e.code === 'Space' || e.code.startsWith('Arrow')) e.preventDefault();
  keys.add(e.code);
  steer();
});
addEventListener('keyup', e => { if (keys.delete(e.code) && screen === 'playing') steer(); });

// ---- Buttons and start

$('play').onclick = $('again').onclick = startRun;
$('resume').onclick = () => { if (innerWidth > innerHeight || !matchMedia('(pointer: coarse)').matches) show('playing'); };
$('pause').onclick = pause;
$('end').onclick = endRun;
for (const button of document.querySelectorAll('.mute')) button.onclick = () => setMuted(!muted);
addEventListener('resize', layout);
addEventListener('blur', pause);
document.addEventListener('visibilitychange', () => { if (document.hidden) { pause(); music.pause(); } });

setMuted(muted);
if (top10.length) $('best').textContent = `BEST ${top10[0].score}`;
layout();
ready.then(() => {
  document.body.dataset.screen = 'title';
  requestAnimationFrame(frame);
}, () => { $('loading').textContent = 'The pictures did not load. Check your connection and reload the page.'; });

// When a new version has arrived, start it right away, but never in the middle of a run
if (navigator.serviceWorker?.controller) {
  navigator.serviceWorker.addEventListener('controllerchange', () => { if (screen === 'title') location.reload(); });
}
// Keeps a copy of the game on the phone, so it also works with no internet
navigator.serviceWorker?.register('sw.js').catch(error => console.warn('No offline copy:', error));
window.koiller = { get world() { return world; }, get screen() { return screen; }, get view() { return view; }, music }; // for the tests
