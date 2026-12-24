// QEFTO live screen viewer (decision N-28). Reads the host's frame stream from /api/b/<id>/live and decodes it with
// WebCodecs: H.264 (Annex B) to a canvas, Opus or AAC through Web Audio. Video is held to the sound's clock when
// sound is playing, so lips and words stay together; without sound each frame is drawn as soon as it's decoded.
//
// Frame header (16 bytes, big endian): u8 type · u8 flags · u16 reserved · u32 length · i64 timestamp (µs)

import {t} from "./lang.js";

const VIDEO_META = 1, VIDEO = 2, AUDIO_META = 3, AUDIO = 4, PING = 5, END = 6;
const KEY = 1, HEADER = 16;
/** Sound plays this far behind real time, to ride out Wi-Fi jitter. */
const AUDIO_BUFFER = 0.12;

export function liveSupported() { return "VideoDecoder" in window && "EncodedVideoChunk" in window; }

export class LiveScreen {
  constructor(canvas, {onStatus = () => {}, onEnd = () => {}, onStats = () => {}, onSoundNeeded = () => {}} = {}) {
    this.canvas = canvas;
    this.ctx2d = canvas.getContext("2d", {alpha: false, desynchronized: true});
    this.on = {onStatus, onEnd, onStats, onSoundNeeded};
    this.video = null; this.audio = null; this.audioCtx = null; this.gain = null;
    this.waitKey = true; this.frames = []; this.drawn = 0; this.bytes = 0; this.base = null;
    this.volume = 1; this.muted = false; this.running = false; this.ended = false;
  }

  async start(url) {
    this.url = url; this.running = true; this.ended = false;
    this.statsTimer = setInterval(() => this.stats(), 1000);
    this.loop();
    let tries = 0;
    while (this.running && !this.ended) {
      try {
        this.on.onStatus(tries ? "reconnecting" : "connecting");
        await this.read();
        tries = 0;
      } catch (e) {
        if (!this.running || this.ended) break;
        if (e.status === 401 || e.status === 404 || e.status === 410) { this.finish(e.status === 401 ? t("The host removed you.") : t("The host stopped sharing their screen.")); break; }
      }
      if (!this.running || this.ended) break;
      tries++;
      // The stream dropped (Wi-Fi hiccup): try again with a short backoff.
      await new Promise(r => setTimeout(r, Math.min(4000, 400 * tries)));
    }
  }

  async read() {
    this.abort = new AbortController();
    const response = await fetch(this.url, {cache: "no-store", credentials: "same-origin", signal: this.abort.signal, redirect: "error"});
    if (!response.ok) { const e = Error("stream"); e.status = response.status; throw e; }
    const reader = response.body.getReader();
    let pending = new Uint8Array(0);
    this.waitKey = true;
    for (;;) {
      const {value, done} = await reader.read();
      if (done) return;
      this.bytes += value.byteLength;
      pending = pending.byteLength ? concat(pending, value) : value;
      let offset = 0;
      while (pending.byteLength - offset >= HEADER) {
        const view = new DataView(pending.buffer, pending.byteOffset + offset, HEADER);
        const length = view.getUint32(4);
        if (pending.byteLength - offset < HEADER + length) break;
        const type = view.getUint8(0), flags = view.getUint8(1);
        const time = Number(view.getBigInt64(8));
        const payload = pending.subarray(offset + HEADER, offset + HEADER + length);
        offset += HEADER + length;
        this.handle(type, flags, time, payload);
        if (this.ended) { reader.cancel().catch(() => {}); return; }
      }
      pending = offset ? pending.slice(offset) : pending;
    }
  }

  handle(type, flags, time, payload) {
    switch (type) {
      case VIDEO_META: return this.configureVideo(JSON.parse(text(payload)));
      case VIDEO: return this.decodeVideo((flags & KEY) !== 0, time, payload);
      case AUDIO_META: return this.configureAudio(JSON.parse(text(payload)));
      case AUDIO: return this.decodeAudio(time, payload);
      case PING: return;
      case END: { let reason = ""; try { reason = JSON.parse(text(payload)).reason; } catch {} return this.finish(reason); }
    }
  }

  configureVideo(meta) {
    try { this.video?.close(); } catch {}
    this.canvas.width = meta.width; this.canvas.height = meta.height;
    this.meta = meta;
    this.video = new VideoDecoder({
      output: frame => this.queueFrame(frame),
      error: () => { this.waitKey = true; this.restartVideo(); },
    });
    this.video.configure({codec: meta.codec, optimizeForLatency: true, hardwareAcceleration: "no-preference"});
    this.waitKey = true;
    this.on.onStatus("live");
  }

  restartVideo() { if (this.meta && this.running) setTimeout(() => this.configureVideo(this.meta), 50); }

  decodeVideo(key, time, data) {
    const d = this.video;
    if (!d || d.state !== "configured") return;
    if (this.waitKey && !key) return;
    // Falling behind (slow device): skip to the next key frame instead of building up delay.
    if (!key && d.decodeQueueSize > 6) { this.waitKey = true; return; }
    this.waitKey = false;
    try { d.decode(new EncodedVideoChunk({type: key ? "key" : "delta", timestamp: time, data})); }
    catch { this.waitKey = true; }
  }

  queueFrame(frame) {
    this.frames.push(frame);
    // Never hold more than a few frames: older ones are dropped, newest wins.
    while (this.frames.length > 8) this.frames.shift().close();
  }

  /** Draw loop: the newest frame that's due. Due means now, or, with sound, when the sound reaches it. */
  loop() {
    const tick = () => {
      if (!this.running) return;
      if (this.frames.length) {
        let pick = -1;
        const synced = this.base && this.audioCtx?.state === "running";
        if (!synced) pick = this.frames.length - 1;
        else {
          // Sound is heard outputLatency after it's scheduled; show each frame when its sound is heard.
          const now = this.audioCtx.currentTime - (this.audioCtx.outputLatency || 0);
          for (let i = 0; i < this.frames.length; i++) if (this.at(this.frames[i].timestamp) <= now + 0.008) pick = i;
          // A frame far in the future means the clocks drifted apart: show it rather than freeze.
          if (pick < 0 && this.at(this.frames[0].timestamp) - now > 0.6) pick = 0;
        }
        if (pick >= 0) {
          const frame = this.frames[pick];
          for (let i = 0; i < pick; i++) this.frames[i].close();
          this.frames.splice(0, pick + 1);
          if (frame.displayWidth !== this.canvas.width || frame.displayHeight !== this.canvas.height) {
            this.canvas.width = frame.displayWidth; this.canvas.height = frame.displayHeight;
          }
          this.ctx2d.drawImage(frame, 0, 0, this.canvas.width, this.canvas.height);
          frame.close();
          this.drawn++;
        }
      }
      this.raf = requestAnimationFrame(tick);
    };
    this.raf = requestAnimationFrame(tick);
  }

  at(timestamp) { return this.base.at + (timestamp - this.base.ts) / 1e6; }

  async configureAudio(meta) {
    if (!("AudioDecoder" in window)) return;
    try { this.audio?.close(); } catch {}
    const config = {codec: meta.codec, sampleRate: meta.sampleRate, numberOfChannels: meta.channels};
    if (meta.description) config.description = Uint8Array.from(atob(meta.description), c => c.charCodeAt(0));
    try { if (!(await AudioDecoder.isConfigSupported(config)).supported) return; } catch { return; }
    if (!this.audioCtx) {
      this.audioCtx = new (window.AudioContext || window.webkitAudioContext)({latencyHint: "interactive", sampleRate: meta.sampleRate});
      this.gain = this.audioCtx.createGain(); this.gain.connect(this.audioCtx.destination);
      this.applyVolume();
    }
    this.audio = new AudioDecoder({output: data => this.playAudio(data), error: () => {}});
    this.audio.configure(config);
    this.base = null;
    if (this.audioCtx.state !== "running") this.on.onSoundNeeded(true);
  }

  decodeAudio(time, data) {
    const d = this.audio;
    if (!d || d.state !== "configured" || this.audioCtx?.state !== "running") return;
    try { d.decode(new EncodedAudioChunk({type: "key", timestamp: time, data})); } catch {}
  }

  playAudio(data) {
    const ctx = this.audioCtx;
    if (!ctx || ctx.state !== "running") { data.close(); return; }
    const buffer = ctx.createBuffer(data.numberOfChannels, data.numberOfFrames, data.sampleRate);
    for (let ch = 0; ch < data.numberOfChannels; ch++) {
      try { data.copyTo(buffer.getChannelData(ch), {planeIndex: ch, format: "f32-planar"}); }
      catch { try { data.copyTo(buffer.getChannelData(ch), {planeIndex: ch}); } catch {} }
    }
    const ts = data.timestamp; data.close();
    const now = ctx.currentTime;
    if (!this.base) this.base = {ts, at: now + AUDIO_BUFFER};
    let at = this.at(ts);
    // Ran dry, or drifted too far behind: start a fresh timeline just ahead of now.
    if (at < now + 0.01 || at - now > 0.6) { this.base = {ts, at: now + AUDIO_BUFFER}; at = this.base.at; }
    const source = ctx.createBufferSource();
    source.buffer = buffer; source.connect(this.gain); source.start(at);
  }

  /** Call from a tap: browsers only allow sound after a user gesture. */
  async enableSound() {
    if (!this.audioCtx) return false;
    try { await this.audioCtx.resume(); } catch {}
    const ok = this.audioCtx.state === "running";
    if (ok) { this.base = null; this.on.onSoundNeeded(false); }
    return ok;
  }

  get hasSound() { return !!this.audio; }

  setVolume(volume, muted) { this.volume = volume; this.muted = muted; this.applyVolume(); }
  applyVolume() { if (this.gain) this.gain.gain.value = this.muted ? 0 : this.volume; }

  stats() {
    const fps = this.drawn; const mbps = this.bytes * 8 / 1e6;
    this.drawn = 0; this.bytes = 0;
    this.on.onStats({fps, mbps, width: this.canvas.width, height: this.canvas.height});
  }

  finish(reason) {
    if (this.ended) return;
    this.ended = true;
    this.on.onEnd(reason || t("The host stopped sharing their screen."));
    this.stop();
  }

  stop() {
    this.running = false;
    clearInterval(this.statsTimer);
    cancelAnimationFrame(this.raf);
    try { this.abort?.abort(); } catch {}
    for (const f of this.frames) f.close();
    this.frames = [];
    try { this.video?.close(); } catch {}
    try { this.audio?.close(); } catch {}
    try { this.audioCtx?.close(); } catch {}
    this.video = this.audio = this.audioCtx = null;
  }
}

const decoder = new TextDecoder();
function text(bytes) { return decoder.decode(bytes); }
function concat(a, b) { const out = new Uint8Array(a.byteLength + b.byteLength); out.set(a, 0); out.set(b, a.byteLength); return out; }
