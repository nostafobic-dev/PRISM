/* Incremental SHA-256, FIPS 180-4 section 6.2. A worker keeps file hashing off the UI thread (plain http:// pages
   have no WebCrypto). beta83: rewritten to keep every value an int32 in locals and hash whole blocks in one loop,
   about four times faster than beta82's (no per-block array destructuring or function calls). */
const K = new Int32Array([
  0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
  0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
  0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
  0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
  0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
  0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
  0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
  0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2
]);
class Sha256 {
  constructor() {
    this.h = new Int32Array([0x6a09e667,0xbb67ae85,0x3c6ef372,0xa54ff53a,0x510e527f,0x9b05688c,0x1f83d9ab,0x5be0cd19]);
    this.w = new Int32Array(64);
    this.buffer = new Uint8Array(64);
    this.used = 0;
    this.length = 0;
  }
  /** Hashes every whole 64-byte block of bytes[start, end); integers stay int32 so V8 keeps them unboxed. */
  blocks(p, start, end) {
    const w = this.w, h = this.h;
    let h0 = h[0], h1 = h[1], h2 = h[2], h3 = h[3], h4 = h[4], h5 = h[5], h6 = h[6], h7 = h[7];
    for (let off = start; off + 64 <= end; off += 64) {
      for (let i = 0; i < 16; i++) {
        const j = off + (i << 2);
        w[i] = (p[j] << 24) | (p[j + 1] << 16) | (p[j + 2] << 8) | p[j + 3];
      }
      for (let i = 16; i < 64; i++) {
        const x = w[i - 15], y = w[i - 2];
        const s0 = ((x >>> 7) | (x << 25)) ^ ((x >>> 18) | (x << 14)) ^ (x >>> 3);
        const s1 = ((y >>> 17) | (y << 15)) ^ ((y >>> 19) | (y << 13)) ^ (y >>> 10);
        w[i] = (w[i - 16] + s0 + w[i - 7] + s1) | 0;
      }
      let a = h0, b = h1, c = h2, d = h3, e = h4, f = h5, g = h6, hh = h7;
      for (let i = 0; i < 64; i++) {
        const S1 = ((e >>> 6) | (e << 26)) ^ ((e >>> 11) | (e << 21)) ^ ((e >>> 25) | (e << 7));
        const t1 = (hh + S1 + ((e & f) ^ (~e & g)) + K[i] + w[i]) | 0;
        const S0 = ((a >>> 2) | (a << 30)) ^ ((a >>> 13) | (a << 19)) ^ ((a >>> 22) | (a << 10));
        const t2 = (S0 + ((a & b) ^ (a & c) ^ (b & c))) | 0;
        hh = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      h0 = (h0 + a) | 0; h1 = (h1 + b) | 0; h2 = (h2 + c) | 0; h3 = (h3 + d) | 0;
      h4 = (h4 + e) | 0; h5 = (h5 + f) | 0; h6 = (h6 + g) | 0; h7 = (h7 + hh) | 0;
    }
    h[0] = h0; h[1] = h1; h[2] = h2; h[3] = h3; h[4] = h4; h[5] = h5; h[6] = h6; h[7] = h7;
  }
  update(bytes) {
    this.length += bytes.length;
    let at = 0;
    if (this.used) {
      const taken = Math.min(64 - this.used, bytes.length);
      this.buffer.set(bytes.subarray(0, taken), this.used);
      this.used += taken; at += taken;
      if (this.used === 64) { this.blocks(this.buffer, 0, 64); this.used = 0; }
    }
    const whole = at + ((bytes.length - at) & ~63);
    if (whole > at) { this.blocks(bytes, at, whole); at = whole; }
    if (at < bytes.length) {
      this.buffer.set(bytes.subarray(at), this.used);
      this.used += bytes.length - at;
    }
  }
  hex() {
    const bytes = this.length, pending = this.used;
    const tail = new Uint8Array(pending < 56 ? 64 - pending : 128 - pending);
    tail[0] = 0x80;
    const view = new DataView(tail.buffer);
    view.setUint32(tail.length - 8, Math.floor(bytes / 0x20000000));
    view.setUint32(tail.length - 4, (bytes * 8) >>> 0);
    this.update(tail);
    return Array.from(this.h, v => (v >>> 0).toString(16).padStart(8, "0")).join("");
  }
}
self.onmessage = async ({data}) => {
  try {
    let stream, size = 0;
    if (data.blob instanceof Blob) {
      size = data.blob.size; stream = data.blob.stream();
    } else {
      const url = new URL(data.url, self.location.origin);
      if (url.origin !== self.location.origin || !/^\/api\/received\/[A-Za-z0-9_-]+$/.test(url.pathname) || url.search || url.hash) throw Error("Invalid transfer.");
      const response = await fetch(url, {credentials:"same-origin", cache:"no-store"});
      if (!response.ok || !response.body) throw Error("The host could not read this transfer.");
      size = Number(response.headers.get("Content-Length")) || 0; stream = response.body;
    }
    const hash = new Sha256(), reader = stream.getReader();
    let read = 0, last = 0;
    try {
      for (;;) {
        const next = await reader.read();
        if (next.done) break;
        hash.update(next.value);
        read += next.value.byteLength;
        if (performance.now() - last > 180) {
          self.postMessage({read, size}); last = performance.now();
        }
      }
    } finally { reader.releaseLock(); }
    self.postMessage({hash:hash.hex(), read, size});
  } catch (error) { self.postMessage({error:error.message || "File verification failed."}); }
};
