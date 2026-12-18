// The soundtrack: one looping track for normal waves and one for the Salmon.

// Seconds. The boss track's first 13.6 seconds are an intro that plays once.
const TRACKS = {
  waves: { file: 'assets/MusicWaves.m4a', length: 60, loopStart: 0 },
  boss: { file: 'assets/MusicBoss.m4a', length: 1339015 / 44100, loopStart: 600576 / 44100 },
};

const context = new AudioContext();
const volume = context.createGain();
volume.connect(context.destination);
const buffers = {};
let current = null, source = null;

for (const [name, track] of Object.entries(TRACKS)) {
  fetch(track.file).then(r => r.arrayBuffer()).then(data => context.decodeAudioData(data)).then(buffer => {
    buffers[name] = buffer;
    if (current === name) start(); // the game asked for it before it had loaded
  }).catch(error => console.warn('No music:', name, error)); // the game then runs silently
}

function start() {
  const buffer = buffers[current], track = TRACKS[current];
  if (!buffer) return;
  // AAC files start with 2112 empty samples. Some browsers cut them off and some don't; skipping them keeps the loop clean.
  const lead = buffer.duration > track.length + 0.03 ? 2112 / 44100 : 0;
  source = context.createBufferSource();
  source.buffer = buffer;
  source.loop = true;
  source.loopStart = lead + track.loopStart;
  source.loopEnd = Math.min(buffer.duration, lead + track.length);
  source.connect(volume);
  source.start(0, lead);
}

export const music = {
  /** Switches to a track, from its start. Does nothing if that track is already on. */
  play(name) {
    if (name === current) return;
    this.stop();
    current = name;
    start();
  },
  stop() { source?.stop(); source = null; current = null; },
  /** Browsers only allow sound after a tap, so this has to run inside a tap the first time. */
  resume() { if (context.state !== 'running') context.resume().catch(() => {}); },
  pause() { context.suspend().catch(() => {}); },
  mute(muted) { volume.gain.value = muted ? 0 : 1; },
  get state() { return { context: context.state, current, loaded: Object.keys(buffers), playing: source !== null }; },
};
