"use strict";
// Sayfa http ile açıldığı için tarayıcının hazır şifreleme işlevleri (crypto.subtle) kapalıdır.
// Bu yüzden SHA-256, HMAC, PBKDF2 ve AES-256-GCM burada yazılıdır. Doğruluğu Go tarafına karşı sınanır.
const Kripto = (() => {
  const K = new Uint32Array(64), H0 = new Uint32Array(8);
  { // asal sayıların kök kesirlerinden sabitler
    let n = 0;
    const kesir = (x) => ((x - Math.floor(x)) * 4294967296) >>> 0;
    for (let p = 2; n < 64; p++) {
      let asal = true;
      for (let d = 2; d * d <= p; d++) if (p % d === 0) { asal = false; break; }
      if (!asal) continue;
      if (n < 8) H0[n] = kesir(Math.sqrt(p));
      K[n++] = kesir(Math.cbrt(p));
    }
  }
  const W = new Uint32Array(64);
  function sikistir(h, blok) { // blok: 16 adet uint32
    for (let i = 0; i < 16; i++) W[i] = blok[i];
    for (let i = 16; i < 64; i++) {
      const a = W[i - 15], b = W[i - 2];
      W[i] = (W[i - 16] + W[i - 7] + ((a >>> 7 | a << 25) ^ (a >>> 18 | a << 14) ^ a >>> 3)
        + ((b >>> 17 | b << 15) ^ (b >>> 19 | b << 13) ^ b >>> 10)) | 0;
    }
    let a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], k = h[7];
    for (let i = 0; i < 64; i++) {
      const t1 = (k + ((e >>> 6 | e << 26) ^ (e >>> 11 | e << 21) ^ (e >>> 25 | e << 7)) + (e & f ^ ~e & g) + K[i] + W[i]) | 0;
      const t2 = (((a >>> 2 | a << 30) ^ (a >>> 13 | a << 19) ^ (a >>> 22 | a << 10)) + (a & b ^ a & c ^ b & c)) | 0;
      k = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
    }
    h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += k;
  }
  const kelime = (b) => {
    const v = new DataView(b.buffer, b.byteOffset, b.length), w = new Uint32Array(b.length / 4);
    for (let i = 0; i < w.length; i++) w[i] = v.getUint32(i * 4);
    return w;
  };
  const bayt = (w) => {
    const b = new Uint8Array(w.length * 4), v = new DataView(b.buffer);
    w.forEach((x, i) => v.setUint32(i * 4, x));
    return b;
  };
  function sha(durum, onceki, m) { // durum: başlangıç, onceki: daha önce işlenen bayt sayısı
    const h = durum.slice(), n = Math.ceil((m.length + 9) / 64) * 64, d = new Uint8Array(n);
    d.set(m); d[m.length] = 0x80;
    const v = new DataView(d.buffer), bit = (onceki + m.length) * 8;
    v.setUint32(n - 8, Math.floor(bit / 4294967296)); v.setUint32(n - 4, bit >>> 0);
    const w = kelime(d);
    for (let i = 0; i < w.length; i += 16) sikistir(h, w.subarray(i, i + 16));
    return h;
  }
  function hmacHazir(k) {
    const b = new Uint8Array(64);
    b.set(k.length > 64 ? bayt(sha(H0, 0, k)) : k);
    const ic = H0.slice(), dis = H0.slice();
    sikistir(ic, kelime(b.map((x) => x ^ 0x36)));
    sikistir(dis, kelime(b.map((x) => x ^ 0x5c)));
    return { ic, dis };
  }
  const hmacW = (o, m) => sha(o.dis, 64, bayt(sha(o.ic, 64, m)));
  const hmac = (k, m) => bayt(hmacW(hmacHazir(k), m));

  async function pbkdf2(parola, tuz, tekrar) { // 32 bayt, tek blok
    const o = hmacHazir(parola), m = new Uint8Array(tuz.length + 4);
    m.set(tuz); m[m.length - 1] = 1;
    const u = hmacW(o, m), t = u.slice(), b = new Uint32Array(16), h = new Uint32Array(8);
    b[8] = 0x80000000; b[15] = 768;
    for (let i = 1; i < tekrar; i++) {
      b.set(u); h.set(o.ic); sikistir(h, b);
      b.set(h); h.set(o.dis); sikistir(h, b);
      u.set(h);
      for (let j = 0; j < 8; j++) t[j] ^= u[j];
      if (i % 10000 === 0) await new Promise((r) => setTimeout(r)); // ekran donmasın
    }
    return bayt(t);
  }

  const S = new Uint8Array(256);
  { // AES S kutusu
    let p = 1, q = 1;
    do {
      p ^= p << 1 ^ (p & 0x80 ? 0x11b : 0); p &= 255;
      q ^= q << 1; q ^= q << 2; q ^= q << 4; q &= 255; if (q & 0x80) q ^= 0x09;
      const d = (x, n) => (x << n | x >>> (8 - n)) & 255;
      S[p] = q ^ d(q, 1) ^ d(q, 2) ^ d(q, 3) ^ d(q, 4) ^ 0x63;
    } while (p !== 1);
    S[0] = 0x63;
  }
  const iki = (x) => (x << 1 ^ (x & 0x80 ? 0x1b : 0)) & 255;
  function aesAnahtar(k) {
    const w = new Uint8Array(240);
    w.set(k);
    let r = 1;
    for (let i = 32; i < 240; i += 4) {
      let t = [w[i - 4], w[i - 3], w[i - 2], w[i - 1]];
      if (i % 32 === 0) { t = [S[t[1]] ^ r, S[t[2]], S[t[3]], S[t[0]]]; r = iki(r); }
      else if (i % 32 === 16) t = t.map((x) => S[x]);
      for (let j = 0; j < 4; j++) w[i + j] = w[i - 32 + j] ^ t[j];
    }
    return w;
  }
  function aesBlok(w, g) {
    let s = new Uint8Array(16);
    for (let i = 0; i < 16; i++) s[i] = g[i] ^ w[i];
    for (let r = 1; r <= 14; r++) {
      const n = new Uint8Array(16);
      for (let c = 0; c < 4; c++) {
        const a = S[s[4 * c]], b = S[s[(4 * c + 5) % 16]], d = S[s[(4 * c + 10) % 16]], e = S[s[(4 * c + 15) % 16]];
        if (r < 14) {
          n[4 * c] = iki(a) ^ iki(b) ^ b ^ d ^ e;
          n[4 * c + 1] = a ^ iki(b) ^ iki(d) ^ d ^ e;
          n[4 * c + 2] = a ^ b ^ iki(d) ^ iki(e) ^ e;
          n[4 * c + 3] = iki(a) ^ a ^ b ^ d ^ iki(e);
        } else { n[4 * c] = a; n[4 * c + 1] = b; n[4 * c + 2] = d; n[4 * c + 3] = e; }
      }
      for (let i = 0; i < 16; i++) n[i] ^= w[16 * r + i];
      s = n;
    }
    return s;
  }
  function carp(x, h) { // GF(2^128)
    const z = new Uint32Array(4), v = h.slice();
    for (let i = 0; i < 128; i++) {
      if (x[i >>> 5] >>> (31 - (i & 31)) & 1) for (let j = 0; j < 4; j++) z[j] ^= v[j];
      const son = v[3] & 1;
      v[3] = v[3] >>> 1 | v[2] << 31; v[2] = v[2] >>> 1 | v[1] << 31; v[1] = v[1] >>> 1 | v[0] << 31; v[0] >>>= 1;
      if (son) v[0] ^= 0xe1000000;
    }
    return z;
  }
  class Gcm {
    constructor(k) { this.w = aesAnahtar(k); this.h = kelime(aesBlok(this.w, new Uint8Array(16))); }
    ctr(nonce, m) {
      const c = new Uint8Array(16), v = new DataView(c.buffer), o = new Uint8Array(m.length);
      c.set(nonce);
      for (let i = 0, s = 2; i < m.length; i += 16, s++) {
        v.setUint32(12, s);
        const a = aesBlok(this.w, c);
        for (let j = i; j < Math.min(i + 16, m.length); j++) o[j] = m[j] ^ a[j - i];
      }
      return o;
    }
    etiket(nonce, s) {
      const d = new Uint8Array(Math.ceil(s.length / 16) * 16 + 16);
      d.set(s); new DataView(d.buffer).setUint32(d.length - 4, s.length * 8);
      const w = kelime(d);
      let y = new Uint32Array(4);
      for (let i = 0; i < w.length; i += 4) {
        for (let j = 0; j < 4; j++) y[j] ^= w[i + j];
        y = carp(y, this.h);
      }
      const c = new Uint8Array(16); c.set(nonce); c[15] = 1;
      const a = aesBlok(this.w, c);
      return bayt(y).map((x, i) => x ^ a[i]);
    }
    sifrele(nonce, m) {
      const s = this.ctr(nonce, m), o = new Uint8Array(s.length + 16);
      o.set(s); o.set(this.etiket(nonce, s), s.length);
      return o;
    }
    coz(nonce, d) {
      const s = d.subarray(0, d.length - 16), e = d.subarray(d.length - 16), b = this.etiket(nonce, s);
      let f = 0;
      for (let i = 0; i < 16; i++) f |= e[i] ^ b[i];
      if (f) throw new Error("doğrulanamadı");
      return this.ctr(nonce, s);
    }
  }
  return { hmac, pbkdf2, Gcm };
})();
