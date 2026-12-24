// 2.1.1 (N-406): this computer's screen on its way to the hub, in the format a phone's own screen has (ScreenFeed.kt):
// H.264 (Annex B) and Opus, made by the browser (WebCodecs). Only while someone watches; a slow Wi-Fi gets fewer pictures,
// never old ones.
//
// Packet header (16 bytes, big endian): u8 type · u8 flags (1: key frame) · u16 reserved · u32 length · i64 time (µs)
import {t} from "./lang.js";

const VIDEO_META = 1, VIDEO = 2, AUDIO_META = 3, AUDIO = 4, KEY = 1, HEADER = 16;
const WIDE = 1920, HIGH = 1080, RATE = 30;
/** Pictures made but not sent yet, at most: past it the next ones are left out. */
const WAITING = 8;
/** One batch on its way. */
const BATCH = 2 * 1024 * 1024;
/** How often everyone gets a whole picture, µs. */
const KEYS = 5_000_000;
const micros = () => Math.round(performance.now() * 1000);

const setup = (codec, width, height) => ({codec, width, height, framerate: RATE, bitrate: Math.round(Math.max(1.5e6, Math.min(8e6, width * height * RATE * .1))),
  latencyMode: "realtime", avc: {format: "annexb"}});
/** The H.264 profile this browser can make of a full screen; null when it can't share one. */
export async function screenCodec() {
  if (!navigator.mediaDevices?.getDisplayMedia || !("VideoEncoder" in window)) return null;
  for (const codec of ["avc1.640028", "avc1.4D0028", "avc1.42E028"]) {
    try { if ((await VideoEncoder.isConfigSupported(setup(codec, WIDE, HIGH))).supported) return codec; } catch { /* the next */ }
  }
  return null;
}
async function soundWorks() {
  if (!("MediaStreamTrackProcessor" in window) || !("AudioEncoder" in window)) return false;
  try { return (await AudioEncoder.isConfigSupported({codec: "opus", sampleRate: 48000, numberOfChannels: 2, bitrate: 128000})).supported; } catch { return false; }
}
const json = data => new TextEncoder().encode(JSON.stringify(data));

export class ScreenShare {
  /** Asks which screen or window; null when the person thought better of it. */
  static async ask(codec) {
    const video = {width: {max: WIDE}, height: {max: HIGH}, frameRate: {max: RATE}};
    // The sound as it is, not cleaned up as a call's would be. This page isn't offered: it would show itself in itself.
    const audio = {echoCancellation: false, noiseSuppression: false, autoGainControl: false};
    const want = sound => navigator.mediaDevices.getDisplayMedia({video, audio: sound ? audio : false, systemAudio: "include", selfBrowserSurface: "exclude", surfaceSwitching: "include"});
    let stream;
    try { stream = await want(true); } catch (error) {
      if (error.name === "NotAllowedError" && !/system/i.test(error.message)) return null;
      // Some computers can't give the sound; the picture alone will do.
      if (error.name === "NotReadableError") stream = await want(false).catch(() => null);
      if (!stream) throw Error(t("This computer didn't let the browser share its screen. Check its screen recording permission, then try again."));
    }
    const track = stream.getAudioTracks()[0], sound = !!track && await soundWorks();
    if (track && !sound) track.stop();
    return new ScreenShare(stream, codec, sound);
  }

  constructor(stream, codec, sound) {
    this.stream = stream; this.codec = codec; this.sound = sound; this.on = false; this.over = false;
    this.queue = []; this.pictures = 0; this.size = ""; this.at = 0; this.keyAt = 0; this.wantKey = true; this.faults = 0;
  }
  /** [post] sends a batch of packets; [end] is told once when it stops by itself, with why when that isn't the person's doing. */
  start(post, end) {
    this.post = post; this.end = end;
    const track = this.stream.getVideoTracks()[0];
    // The browser's own "Stop sharing", or the window is gone.
    track.addEventListener("ended", () => this.quit());
    if ("MediaStreamTrackProcessor" in window) void this.read(track, frame => this.picture(frame)); else this.watch();
    if (this.sound) void this.read(this.stream.getAudioTracks()[0], data => this.hear(data));
  }
  quit(why = "") { if (this.over) return; this.stop(); this.end(why); }
  stop() {
    if (this.over) return; this.over = true;
    for (const track of this.stream.getTracks()) track.stop();
    this.ticks?.terminate(); this.last?.close(); this.last = null; this.queue = [];
    for (const one of [this.encoder, this.voice]) if (one && one.state !== "closed") one.close();
  }
  /** What the hub said: whether anyone watches, and whether someone needs a whole picture to start from. */
  told(on, key) {
    if (on !== this.on) { this.on = on; this.wantKey = true; if (!on) { this.queue = []; this.pictures = 0; } }
    if (on && key) this.key();
  }
  /** A still screen gives no new picture: the last one goes again, whole. */
  key() { this.wantKey = true; if (this.on && this.last) this.encode(this.last); }

  async read(track, take) {
    const reader = new MediaStreamTrackProcessor({track}).readable.getReader();
    try { for (;;) { const {value, done} = await reader.read(); if (done) return; if (this.over) { value.close(); return; } take(value); } } catch { /* the track ended */ }
  }
  /** Without the frames themselves: a hidden player shows the screen and this takes a picture of it at every beat. */
  watch() {
    const video = document.createElement("video"); video.muted = true; video.playsInline = true; video.srcObject = this.stream; void video.play().catch(() => {});
    this.ticks = new Worker(new URL("./tick.js", import.meta.url));
    this.ticks.onmessage = () => { if (this.on && !this.over && video.readyState >= 2 && video.videoWidth) this.picture(new VideoFrame(video, {timestamp: micros()})); };
  }

  picture(frame) {
    this.last?.close(); this.last = frame;
    if (this.on) this.encode(frame);
  }
  encode(frame) {
    // Behind: this one waits as the last, and goes once there's room.
    if (this.pictures >= WAITING || (this.encoder?.state === "configured" && this.encoder.encodeQueueSize > 2)) { this.owed = true; return; }
    this.owed = false;
    // H.264 has even sides only. The window's size may change at any time.
    const width = Math.max(2, frame.displayWidth & ~1), height = Math.max(2, frame.displayHeight & ~1), size = width + "x" + height;
    const time = this.at = Math.max(micros(), this.at + 1);
    try {
      if (this.encoder?.state !== "configured") { this.encoder = this.maker(); this.size = ""; }
      if (this.size !== size) { this.encoder.configure(setup(this.codec, width, height)); this.size = size; this.wantKey = true; this.push(VIDEO_META, 0, 0, json({width, height})); }
      const keyFrame = this.wantKey || time - this.keyAt > KEYS; if (keyFrame) { this.keyAt = time; this.wantKey = false; }
      const now = new VideoFrame(frame, {timestamp: time}); this.encoder.encode(now, {keyFrame}); now.close();
    } catch (error) { this.fault(error); }
  }
  maker() {
    return new VideoEncoder({
      output: chunk => {
        if (this.over || !this.on) return;
        const data = new Uint8Array(chunk.byteLength); chunk.copyTo(data);
        this.pictures++; this.push(VIDEO, chunk.type === "key" ? KEY : 0, chunk.timestamp, data);
      },
      error: error => this.fault(error),
    });
  }
  fault(error) {
    if (this.over) return;
    console.warn("The screen's encoder stopped:", error?.message);
    this.wantKey = true;
    if (++this.faults > 3) this.quit(t("This browser couldn't go on sharing the screen. Try again."));
  }

  hear(data) {
    if (!this.on) { data.close(); return; }
    const rate = data.sampleRate, channels = Math.min(2, data.numberOfChannels), format = rate + "/" + channels;
    try {
      if (this.voice?.state !== "configured" || this.format !== format) {
        if (this.voice && this.voice.state !== "closed") this.voice.close();
        // Its own clock, moved to the page's, which the pictures go by.
        this.ahead = micros() - data.timestamp; this.format = format;
        this.voice = new AudioEncoder({output: chunk => { if (this.over || !this.on) return; const bytes = new Uint8Array(chunk.byteLength); chunk.copyTo(bytes); this.push(AUDIO, 0, chunk.timestamp + this.ahead, bytes); }, error: () => {}});
        this.voice.configure({codec: "opus", sampleRate: rate, numberOfChannels: channels, bitrate: 128000});
        this.push(AUDIO_META, 0, 0, json({rate, channels}));
      }
      this.voice.encode(data);
    } catch { /* the picture goes on without it */ } finally { data.close(); }
  }

  push(type, flags, time, payload) {
    const packet = new Uint8Array(HEADER + payload.byteLength), view = new DataView(packet.buffer);
    view.setUint8(0, type); view.setUint8(1, flags); view.setUint32(4, payload.byteLength); view.setBigInt64(8, BigInt(Math.max(0, Math.round(time)))); packet.set(payload, HEADER);
    this.queue.push(packet); void this.flush();
  }
  /** One batch at a time, each with everything made since the last. */
  async flush() {
    if (this.sending) return; this.sending = true;
    try {
      while (this.queue.length && !this.over) {
        const batch = []; let size = 0;
        while (this.queue.length && (!size || size + this.queue[0].byteLength <= BATCH)) { const next = this.queue.shift(); batch.push(next); size += next.byteLength; }
        const body = new Uint8Array(size); let at = 0; for (const one of batch) { body.set(one, at); at += one.byteLength; }
        await this.post(body);
        this.pictures = Math.max(0, this.pictures - batch.filter(one => one[0] === VIDEO).length);
        if (this.owed && this.on && this.last) this.encode(this.last);
      }
    } catch {
      // The Wi-Fi dropped: what waited is old by now. Starts again with a whole picture, told in full.
      this.queue = []; this.pictures = 0; this.size = ""; this.format = ""; this.wantKey = true;
    } finally { this.sending = false; }
  }
}
