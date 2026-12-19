// The rules of the game, with no drawing in here. Positions are in game pixels: (0, 0) is the top-left corner
// and y grows downwards. The tuning numbers match the Java enums EnemyType and BulletType.

export const BULLETS = {
  // image, on-screen height, side of the square that counts as a hit, px per second, hearts taken, spins
  koi:        { image: 'PlayerBullet',     height: 46, hitSize: 32, speed: 1400, damage: 1, spins: false },
  lionfish:   { image: 'LionfishBullet',   height: 46, hitSize: 22, speed: 440, damage: 1, spins: false },
  pufferfish: { image: 'PufferfishBullet', height: 50, hitSize: 22, speed: 400, damage: 1, spins: true },
  swordfish:  { image: 'SwordfishBullet',  height: 54, hitSize: 36, speed: 430, damage: 2, spins: false },
};

export const ENEMIES = {
  // fireDelay: seconds between shots. spread: degrees between bullets fired together.
  // spawnTime: seconds the entrance lasts; harmless until then. A cop spends it as a school of tadpoles, which can be shot.
  pistol:  { sprites: 'Pistol',  height: 250, health: 3,  speed: 100, fireDelay: 4, shots: 1, spread: 0,  bullet: BULLETS.lionfish,   score: 100, spawnTime: 1.8 },
  shotgun: { sprites: 'Shotgun', height: 250, health: 4,  speed: 80,  fireDelay: 5, shots: 3, spread: 16, bullet: BULLETS.pufferfish, score: 100, spawnTime: 1.8 },
  salmon:  { sprites: 'Boss',    height: 360, health: 25, speed: 70,  fireDelay: 3, shots: 2, spread: 7,  bullet: BULLETS.swordfish,  score: 500, spawnTime: 2.4 },
};

export const PLAYER_HEIGHT = 250;
export const MAX_HEALTH = 5;
export const TADPOLE_SCORE = 10; // for each one popped; the cop still comes, only a little weaker
export const SCHOOL = 6; // tadpoles in a school. The last one can't be popped, because it becomes the cop
const TADPOLE_HIT_SIZE = 200; // about the circle the school swims in
export const GATHERED = 0.55; // the part of spawnTime spent swimming out; the rest is spent circling
const MAX_SPEED = 400;
const ACCELERATION = 2500;
const FRICTION = 0.88; // velocity kept per 1/60 s when the stick is released
const FIRE_DELAY = 0.25;
const FIRST_WAVE_COPS = 6;
const BOSS_EVERY = 5;
const BOSS_ESCORT = 2;
const SPAWN_GAP = 1.5;
const SAFE_TIME = 1.5;

const clamp = (value, low, high) => Math.min(Math.max(value, low), high);
const random = (low, high) => low + Math.random() * (high - low);
/** Do two squares, given by centre and side, overlap? */
const touching = (a, sizeA, b, sizeB) =>
  Math.abs(a.x - b.x) < (sizeA + sizeB) / 2 && Math.abs(a.y - b.y) < (sizeA + sizeB) / 2;
const isDead = e => e.health <= 0;
/** Seconds an explosion lasts. */
export const explosionTime = type => type === ENEMIES.salmon ? 1.6 : 0.7;
export const hasSpawned = e => e.age >= e.type.spawnTime;
export const isTadpole = e => e.path !== undefined && !hasSpawned(e);

/** Where something is on a curved way from a coral to open water. progress goes from 0 to 1. */
export function onPath({ from, to, bend = 170 }, progress) {
  const t = progress * progress * (3 - 2 * progress); // starts and ends gently
  const bendX = (from.x + to.x) / 2, bendY = (from.y + to.y) / 2 - bend;
  const mix = (a, b, c) => (1 - t) ** 2 * a + 2 * t * (1 - t) * b + t * t * c;
  return { x: mix(from.x, bendX, to.x), y: mix(from.y, bendY, to.y) };
}

export class World {
  // What the thumbs are doing. The stick is -1...1 on each axis and at most 1 long.
  stickX = 0; stickY = 0; firing = false;
  vx = 0; vy = 0;
  aimX = 0; aimY = -1; // direction the fish last moved in; shots go this way
  facing = 'Up';
  fireCooldown = 0;
  score = 0;
  health = MAX_HEALTH;
  safeFor = 0; // seconds of safety left after the last hit
  enemies = []; bullets = []; enemyBullets = []; toSpawn = [];
  spawnCooldown = 0;
  explosions = []; // where cops just died; only for show

  /** corals: the points the tadpoles swim out of. The page knows where the background shows them. */
  constructor(width, height, firstWave = 1, corals = [{ x: 0, y: height * 0.8 }, { x: width, y: height * 0.6 }]) {
    this.corals = corals;
    this.width = width;
    this.height = height;
    this.wave = firstWave;
    this.x = width / 2; // the fish, by its centre
    this.y = height - PLAYER_HEIGHT / 2;
    this.startWave();
  }

  get isOver() { return this.health <= 0; }
  get isBossWave() { return this.wave % BOSS_EVERY === 0; }
  /** True while the Salmon makes his entrance. He comes first in his wave, so he is the only enemy then. */
  get bossEntering() {
    const first = this.enemies[0];
    return first !== undefined && first.type === ENEMIES.salmon && !hasSpawned(first);
  }

  /** Moves the whole game forward by dt seconds. */
  update(dt) {
    if (this.isOver) return;
    for (const boom of this.explosions) boom.age += dt; // even while the Salmon enters
    this.explosions = this.explosions.filter(boom => boom.age < explosionTime(boom.type));
    if (this.bossEntering) { this.enemies[0].age += dt; return; } // everything else stands still

    this.movePlayer(dt);
    this.spawnNext(dt);
    for (const b of [...this.bullets, ...this.enemyBullets]) { b.x += b.vx * dt; b.y += b.vy * dt; b.age += dt; }
    for (const e of this.enemies) this.moveEnemy(e, dt);

    for (const b of this.bullets) {
      const hit = this.enemies.find(e => !isDead(e) && !(isTadpole(e) && e.popped === SCHOOL - 1) && touching(b, b.type.hitSize, e, isTadpole(e) ? TADPOLE_HIT_SIZE : e.type.height));
      if (!hit) continue;
      if (isTadpole(hit)) { // pops one of the school. Only the first costs the cop a health, or waves would be too easy
        hit.popped += 1;
        if (hit.popped === 1) hit.health -= 1;
        this.score += TADPOLE_SCORE;
        this.explosions.push({ type: hit.type, x: b.x, y: b.y, age: 0, tadpole: true, score: TADPOLE_SCORE });
      } else {
        hit.health -= b.type.damage;
        if (isDead(hit)) {
          this.score += hit.type.score;
          this.explosions.push({ type: hit.type, x: hit.x, y: hit.y, facing: hit.facing, age: 0, tadpole: false, score: hit.type.score });
        }
      }
      b.used = true;
    }

    this.safeFor -= dt;
    const body = PLAYER_HEIGHT * 2 / 5; // without the gun, tail and empty corners of the sprite
    for (const b of this.enemyBullets) {
      if (touching(b, b.type.hitSize, this, body)) { b.used = true; this.hurtPlayer(b.type.damage); }
    }
    for (const e of this.enemies) {
      if (!isDead(e) && hasSpawned(e) && touching(e, e.type.height * 14 / 25, this, body)) this.hurtPlayer(1);
    }

    const flying = b => !b.used && b.x >= -100 && b.y >= -100 && b.x <= this.width + 100 && b.y <= this.height + 100;
    this.bullets = this.bullets.filter(flying);
    this.enemyBullets = this.enemyBullets.filter(flying);
    this.enemies = this.enemies.filter(e => !isDead(e));

    if (!this.isOver && !this.enemies.length && !this.toSpawn.length) { this.wave += 1; this.startWave(); }
  }

  movePlayer(dt) {
    const push = Math.min(1, Math.hypot(this.stickX, this.stickY));
    if (push > 0) {
      // Head for the stick's direction and speed. The Java version adds speed on each axis instead,
      // but with a stick that would leave the fish drifting sideways after every turn.
      const dx = this.stickX * MAX_SPEED - this.vx, dy = this.stickY * MAX_SPEED - this.vy;
      const gap = Math.hypot(dx, dy);
      const step = gap === 0 ? 0 : Math.min(1, ACCELERATION * dt / gap);
      this.vx += dx * step;
      this.vy += dy * step;
      this.aimX = this.stickX / push;
      this.aimY = this.stickY / push;
      this.facing = Math.abs(this.stickX) > Math.abs(this.stickY)
        ? (this.stickX < 0 ? 'Left' : 'Right') : (this.stickY < 0 ? 'Up' : 'Down');
    } else {
      const drag = FRICTION ** (dt * 60);
      this.vx = Math.abs(this.vx * drag) < 1 ? 0 : this.vx * drag;
      this.vy = Math.abs(this.vy * drag) < 1 ? 0 : this.vy * drag;
    }

    const half = PLAYER_HEIGHT / 2;
    const x = this.x + this.vx * dt, y = this.y + this.vy * dt;
    this.x = clamp(x, half, this.width - half);
    this.y = clamp(y, half, this.height - half);
    if (this.x !== x) this.vx = 0;
    if (this.y !== y) this.vy = 0;

    this.fireCooldown -= dt;
    if (this.firing && this.fireCooldown <= 0) {
      this.bullets.push(shot(BULLETS.koi, this.x, this.y, this.aimX, this.aimY));
      this.fireCooldown = FIRE_DELAY;
    }
  }

  moveEnemy(e, dt) {
    e.age += dt;
    if (!hasSpawned(e)) { if (e.path) Object.assign(e, onPath(e.path, Math.min(1, e.age / e.type.spawnTime / GATHERED))); return; }

    // Straight towards the fish
    const dx = this.x - e.x, dy = this.y - e.y, distance = Math.hypot(dx, dy);
    if (distance >= 1) {
      e.x += dx / distance * e.type.speed * dt;
      e.y += dy / distance * e.type.speed * dt;
      e.facing = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 'Right' : 'Left') : (dy > 0 ? 'Down' : 'Up');
    }

    e.fireCooldown -= dt;
    if (e.fireCooldown > 0) return;
    e.fireCooldown = e.type.fireDelay;
    const aim = Math.atan2(this.y - e.y, this.x - e.x);
    const muzzle = e.type.height * 0.4; // start at the gun, not inside the body
    for (let i = 0; i < e.type.shots; i++) {
      // Fan the bullets out around the aim: with 3 shots, i gives -1, 0, 1 times the spread
      const angle = aim + (i - (e.type.shots - 1) / 2) * e.type.spread * Math.PI / 180;
      this.enemyBullets.push(shot(e.type.bullet, e.x + Math.cos(aim) * muzzle, e.y + Math.sin(aim) * muzzle,
        Math.cos(angle), Math.sin(angle)));
    }
  }

  hurtPlayer(hearts) {
    if (this.safeFor > 0) return;
    this.health = Math.max(0, this.health - hearts);
    this.safeFor = SAFE_TIME;
  }

  /** Decides who comes in this wave. They appear one by one in spawnNext. */
  startWave() {
    const cops = this.isBossWave ? BOSS_ESCORT : FIRST_WAVE_COPS + this.wave - 1; // one more cop each wave
    this.toSpawn = this.isBossWave ? [ENEMIES.salmon] : [];
    for (let i = 0; i < cops; i++) this.toSpawn.push(Math.random() < 0.5 ? ENEMIES.pistol : ENEMIES.shotgun);
  }

  /** Every SPAWN_GAP seconds, the next enemy of the wave sets off for a random spot away from the fish. */
  spawnNext(dt) {
    this.spawnCooldown -= dt;
    if (!this.toSpawn.length || this.spawnCooldown > 0) return;
    const type = this.toSpawn.shift();
    this.spawnCooldown = SPAWN_GAP;

    // Keeps the Salmon clear of the black film bars, and the cops in open water, where no thumb hides them
    const salmon = type === ENEMIES.salmon;
    const edgeX = salmon ? type.height * 0.85 : this.width * 0.2, edgeY = type.height * (salmon ? 0.85 : 0.5);
    let x, y;
    for (let tries = 0; tries < 50; tries++) { // on a crowded screen, give up looking after 50 spots
      x = random(edgeX, this.width - edgeX);
      y = random(edgeY, salmon ? this.height - edgeY : this.height * 0.75);
      if (Math.hypot(x - this.x, y - this.y) >= this.width / 4
        && this.enemies.map(e => isTadpole(e) ? e.path.to : e).every(e => Math.hypot(x - e.x, y - e.y) >= 250)) break;
    }
    const enemy = { type, x, y, health: type.health, popped: 0, age: 0, facing: 'Down' };
    if (!salmon) { // out of the nearest coral
      const far = coral => Math.hypot(coral.x - x, coral.y - y);
      const from = this.corals.reduce((best, coral) => far(coral) < far(best) ? coral : best);
      enemy.path = { from, to: { x, y } };
      enemy.x = from.x;
      enemy.y = from.y;
    }
    // At least a second of warning, then random so the cops don't all fire together
    enemy.fireCooldown = random(1, 1 + type.fireDelay);
    this.enemies.push(enemy);
  }
}

const shot = (type, x, y, dirX, dirY) => ({ type, x, y, age: 0, used: false, vx: dirX * type.speed, vy: dirY * type.speed });

/** Puts a run into a best-first top 10. place is its index, or -1 if it missed. On a tie the older run stays ahead. */
export function addRun(runs, run) {
  const worse = runs.findIndex(r => r.score < run.score);
  const place = worse === -1 ? runs.length : worse;
  if (place >= 10) return { runs, place: -1 };
  return { runs: runs.toSpliced(place, 0, run).slice(0, 10), place };
}
