import { World, ENEMIES, BULLETS, PLAYER_HEIGHT, MAX_HEALTH, hasSpawned, isTadpole, onPath, GATHERED, SCHOOL, explosionTime, addRun } from './world.js';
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

// The corals in Background.webp, in its own pixels: where tadpoles come out, and the box around each [x, y, width, height]
const BACKGROUND = { width: 1536, height: 1024 };
const CORALS = [
  { x: 233, y: 809, box: [153, 706, 163, 195] }, // orange, left
  { x: 77, y: 788, box: [0, 686, 173, 235] },    // pink tubes, left
  { x: 1444, y: 481, box: [1379, 322, 126, 234] }, // purple, on the ledge
  { x: 1298, y: 840, box: [1198, 757, 199, 154] }, // yellow, right
  { x: 1444, y: 747, box: [1359, 645, 177, 184] }, // red, right
];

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
const names = [...Object.values(BULLETS).map(b => b.image), 'Coral'];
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
  // The stylesheet's "center / cover", worked out again here to know where the corals are on the screen
  const cover = Math.max(width / BACKGROUND.width, height / BACKGROUND.height);
  view.background = { scale: cover, left: (width - BACKGROUND.width * cover) / 2, top: (height - BACKGROUND.height * cover) / 2 };
  if (world) {
    world.corals = CORALS.map(({ x, y }) => ({
      x: (view.background.left + x * cover - view.left) / scale, y: (view.background.top + y * cover - view.top) / scale }));
  }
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
  if (world && (screen === 'playing' || screen === 'paused')) drawShakingCorals();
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
      here.forEach(drawEnemyArriving);
      world.explosions.forEach(drawExplosion);
      here.filter(e => e.type === ENEMIES.salmon).forEach(drawHealthBar);
      world.enemyBullets.forEach(drawBullet);
      for (const e of world.enemies) if (!hasSpawned(e)) { if (isTadpole(e)) drawSchool(e); else drawBossEntrance(e, e.age / e.type.spawnTime); }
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

/** A tadpole that was shot: a pop of bubbles. A dying cop: one blast. The dying Salmon: a big one with four smaller ones going off around it. */
function drawExplosion(boom) {
  const { type, x, y, age } = boom;
  const progress = age / explosionTime(type); // 0 = just died, 1 = gone
  if (boom.tadpole) {
    drawBubbleRing(x, y, progress, 70);
    drawPoints(boom, progress);
    return;
  }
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
  drawPoints(boom, progress);
}

function drawPoints({ type, score, x, y }, progress) {
  g.save();
  g.globalAlpha = Math.min(1, 2 - progress * 2);
  g.font = `bold ${type === ENEMIES.salmon ? 72 : 40}px Menlo, monospace`;
  g.textAlign = 'center';
  g.lineJoin = 'round';
  g.lineWidth = 8;
  g.strokeStyle = 'rgb(30 15 10)';
  const top = y - 40 - progress * 90;
  g.strokeText(`+${score}`, x, top);
  g.fillStyle = 'yellow';
  g.fillText(`+${score}`, x, top);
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

/** A little school darts out of the coral, spins together in open water, and closes in until it bursts into a cop. */
function drawSchool(e) {
  const progress = e.age / e.type.spawnTime; // 0 = just started, 1 = a cop
  const { from, to } = e.path;
  if (progress < 0.6) {
    g.save();
    g.globalAlpha = 1 - progress / 0.6;
    g.strokeStyle = 'white';
    g.lineWidth = 4;
    for (let i = 0; i < 10; i++) {
      g.beginPath();
      g.arc(from.x + Math.sin(i * 2.4) * 100, from.y - progress * (200 + i % 4 * 90) + Math.cos(i * 2.4) * 35, 6 + i % 4 * 5, 0, 2 * Math.PI);
      g.stroke();
    }
    g.restore();
  }

  const radius = 115 * (1 - 0.75 * ramp(progress, GATHERED, 1)); // the circle tightens
  for (let i = e.popped; i < SCHOOL; i++) { // the popped ones leave a gap in the circle
    const go = ramp(progress, i * 0.03, GATHERED - 0.15 + i * 0.03); // they leave one after the other
    if (go === 0) continue;
    const turn = i * 2 * Math.PI / SCHOOL + e.age * 8; // its place on the circle
    const path = { from, to: { x: to.x + Math.cos(turn) * radius, y: to.y + Math.sin(turn) * radius }, bend: 170 - i * 35 };
    const here = onPath(path, go), behind = onPath(path, Math.max(0, go - 0.01)), ahead = onPath(path, Math.min(1, go + 0.01));
    const angle = go < 0.9 ? Math.atan2(ahead.y - behind.y, ahead.x - behind.x) : turn + Math.PI / 2;
    g.save();
    g.translate(here.x, here.y);
    g.rotate(angle);
    g.scale(2.8, Math.cos(angle) < 0 ? -2.8 : 2.8); // swimming left: flip it, or it would be upside down
    g.lineCap = g.lineJoin = 'round';
    drawTadpoleBody(e.type === ENEMIES.pistol, e.age + i);
    g.restore();
  }
}

/** The pistol cop's tadpoles: round and dark, big cap, gold aviators, bubblegum. The shotgun cop's: pale and spotted, small cap, forked tail, side fin, donut. */
function drawTadpoleBody(pistol, time) {
  const dark = 'rgb(16 27 51)', body = pistol ? 'rgb(63 106 166)' : 'rgb(143 180 220)', fin = 'rgb(95 143 196)';
  const outline = (color, width) => { g.strokeStyle = color; g.lineWidth = width; g.stroke(); };
  const oval = (x, y, rx, ry, color, line) => {
    g.beginPath(); g.ellipse(x, y, rx, ry, 0, 0, 2 * Math.PI); g.fillStyle = color; g.fill();
    if (line) outline(dark, line);
  };
  const tail = i => [-5 - i * 2.4, Math.sin(time * (pistol ? 22 : 17) - i * 0.8) * i * 0.55];

  if (!pistol) {
    const [x, y] = tail(8);
    for (const side of [-1, 1]) { // the fork
      g.beginPath();
      g.moveTo(x + 2, y); g.quadraticCurveTo(x - 3, y + side * 2, x - 7, y + side * 7); g.quadraticCurveTo(x - 6, y + side * 2, x - 3, y);
      g.closePath(); g.fillStyle = fin; g.fill(); outline(dark, 1.3);
    }
  }
  for (const [color, width] of [[dark, 6], [body, 3]]) { // tail: outline, then inside
    g.beginPath();
    g.moveTo(-5, 0);
    for (let i = 1; i <= 8; i++) g.lineTo(...tail(i));
    outline(color, width);
  }
  oval(0, 0, pistol ? 10 : 9, pistol ? 8 : 7, body, 1.8);
  oval(1, pistol ? 4 : 3.2, 5.5, pistol ? 2.8 : 2.6, pistol ? 'rgb(169 200 232)' : 'rgb(230 239 248)'); // belly

  if (pistol) {
    const gum = 2.6 + Math.max(0, Math.sin(time * 4)) * 3;
    oval(9 + gum * 0.8, 3.4, gum, gum, 'rgb(255 159 192)', 1);
    oval(8.6 + gum * 0.8, 3.4 - gum * 0.4, gum * 0.28, gum * 0.2, 'white');
    for (const [x, rx, ry] of [[6, 3.3, 2.5], [-0.3, 2.6, 2.3]]) { oval(x, -1.6, rx, ry, 'rgb(20 36 44)'); outline('rgb(255 194 60)', 1.1); }
    g.beginPath(); g.moveTo(-3, -2); g.lineTo(-8, -3); g.stroke();
    oval(5, -2.5, 0.9, 0.5, 'rgb(159 208 224)');
  } else {
    for (const [x, y, r] of [[-5.5, -2, 1.7], [-2.2, 0.8, 1.4], [-0.6, -2.6, 1.2]]) oval(x, y, r, r * 0.8, 'rgb(62 102 160)'); // few and big, to show on a phone
    g.save();
    g.translate(-2, 2.5);
    g.rotate(0.5 + Math.sin(time * 11) * 0.25);
    g.beginPath();
    g.moveTo(0, 0); g.quadraticCurveTo(-2, 6, -7, 6.5); g.quadraticCurveTo(-5, 2, -3, -0.5);
    g.closePath(); g.fillStyle = fin; g.fill(); outline(dark, 1.2);
    g.restore();
    oval(4.5, -1.5, 2.7, 2.7, 'white');
    oval(5.3, -1.5, 1.4, 1.4, 'black');
    oval(10.5, 2.6, 3.3, 3.3, 'rgb(232 120 140)', 1.1);
    oval(10.5, 2.6, 1.1, 1.1, 'rgb(122 59 34)');
  }

  g.save(); // cap, peak and badge
  g.translate(-0.5, pistol ? -6.5 : -5.6);
  g.scale(pistol ? 1.35 : 0.85, pistol ? 1.35 : 0.85);
  g.beginPath();
  g.moveTo(-5, 0); g.quadraticCurveTo(-7, -7, 0, -7); g.quadraticCurveTo(7, -7, 5, 0);
  g.closePath(); g.fillStyle = 'rgb(22 38 92)'; g.fill(); outline('rgb(8 15 40)', 1.2);
  g.beginPath(); g.moveTo(3, -0.5); g.lineTo(9, 0.5); g.stroke();
  oval(1.5, -3.2, 1.7, 1.7, 'rgb(255 210 60)');
  g.restore();
}

/** The school bursts: a ring of bubbles with the cop swelling to full size inside. */
function drawEnemyArriving(e) {
  const since = e.age - e.type.spawnTime;
  if (!e.path || since > 0.5) { drawEnemy(e); return; }
  const grown = ramp(since, 0, 0.2);
  drawGrowing(e, 0.6 + 0.4 * grown, 0.4 + 0.6 * grown);
  drawBubbleRing(e.x, e.y, since / 0.5, 170);
}

function drawBubbleRing(x, y, progress, size) {
  const out = 1 - (1 - progress) ** 3;
  g.save();
  g.globalAlpha = 1 - progress;
  g.strokeStyle = 'white';
  g.lineWidth = 3 + 12 * (1 - progress);
  g.beginPath(); g.arc(x, y, size * (0.2 + 0.8 * out), 0, 2 * Math.PI); g.stroke();
  g.lineWidth = 4;
  for (let i = 0; i < 14; i++) {
    g.beginPath(); g.arc(x + Math.cos(i * 2.4) * size * out, y + Math.sin(i * 2.4) * size * out, 6 + i % 3 * 5, 0, 2 * Math.PI); g.stroke();
  }
  g.restore();
}

/** The corals with a tadpole just leaving them shake. Coral.webp is the background with everything else cut away. */
function drawShakingCorals() {
  if (calm.matches) return;
  for (const e of world.enemies) {
    if (!isTadpole(e) || e.age > 0.6) continue;
    const coral = CORALS[world.corals.indexOf(e.path.from)];
    if (!coral) continue;
    const { scale, left, top } = view.background;
    const [x, y, width, height] = coral.box;
    const shake = Math.sin(e.age * 38) * (1 - e.age / 0.6);
    g.save();
    g.translate(left + (x + width / 2) * scale, top + (y + height) * scale); // it bends from its foot
    g.transform(1, 0, shake * 0.06, 1 + Math.abs(shake) * 0.04, 0, 0);
    g.drawImage(images.Coral, x, y, width, height, -width / 2 * scale, -height * scale, width * scale, height * scale);
    g.restore();
  }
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
