"use strict";
const $ = (id) => document.getElementById(id);
const metin = new TextEncoder(), cozucu = new TextDecoder();

// ---------- kayıt (tarayıcı izin vermezse yalnızca bellekte tutulur)
const bellek = {};
const kayit = {
  al(a) { try { return localStorage.getItem(a) ?? bellek[a] ?? null; } catch { return bellek[a] ?? null; } },
  koy(a, d) { bellek[a] = d; try { localStorage.setItem(a, d); } catch { /* bellekte kalır */ } },
};
const onalti = (b) => [...b].map((x) => x.toString(16).padStart(2, "0")).join("");
const onaltiOku = (s) => Uint8Array.from(s.match(/../g), (x) => parseInt(x, 16));

let bildirimZaman;
function bildir(m) {
  $("bildirim").textContent = m; $("bildirim").classList.add("ac");
  clearTimeout(bildirimZaman); bildirimZaman = setTimeout(() => $("bildirim").classList.remove("ac"), 1800);
}
function durum(alt, renk, ad) {
  $("baslik").textContent = ad || kayit.al("pc") || "Bilgisayar";
  $("alt").textContent = alt; $("nokta").style.background = `var(--${renk})`;
}

// ---------- bağlantı
let ws = null, oturum = null, deneme = 0, yeniden = 0, sonYanit = 0;
const nonce = (yon, n) => { const b = new Uint8Array(12); b[0] = yon; new DataView(b.buffer).setUint32(8, n); return b; };

function cerceve(nesne) {
  const s = oturum.g.sifrele(nonce(1, oturum.giden++), metin.encode(JSON.stringify(nesne)));
  const b = new Uint8Array(4 + s.length);
  new DataView(b.buffer).setUint32(0, s.length); b.set(s, 4);
  ws.send(b);
}
function kes() {
  clearTimeout(yeniden);
  const e = ws; ws = null; oturum = null;
  if (e) e.close();
}
function baglan() {
  kes();
  const k = kayit.al("anahtar");
  if (!k) { durum("Kod girilmedi, dokun", "soluk"); return; }
  if (document.hidden) return;
  if (!deneme) durum("Bağlanıyor…", "vurgu");
  const s = new WebSocket(`ws://${location.host}/ws`);
  s.binaryType = "arraybuffer"; ws = s;
  const bizim = crypto.getRandomValues(new Uint8Array(16));
  let yanit = false;
  const sure = setTimeout(() => { if (s === ws && !(oturum && oturum.tamam)) s.close(); }, 6000);
  s.onopen = () => { const b = new Uint8Array(20); b.set(metin.encode("UKM1")); b.set(bizim, 4); s.send(b); };
  s.onmessage = (e) => {
    if (s !== ws) return;
    const d = new Uint8Array(e.data);
    if (!oturum) {
      yanit = true;
      const m = new Uint8Array(38); m.set(metin.encode("oturum")); m.set(bizim, 6); m.set(d, 22);
      oturum = { g: new Kripto.Gcm(Kripto.hmac(onaltiOku(k), m)), giden: 0, gelen: 0, tamam: false };
      cerceve({ t: "selam" });
      return;
    }
    let j;
    try { j = JSON.parse(cozucu.decode(oturum.g.coz(nonce(2, oturum.gelen++), d.subarray(4)))); } catch { s.close(); return; }
    sonYanit = Date.now();
    if (j.t === "tamam") {
      oturum.tamam = true; deneme = 0;
      kayit.koy("pc", j.ad);
      durum("Bağlı", "yesil", j.ad);
    }
  };
  s.onclose = () => {
    clearTimeout(sure);
    if (s !== ws) return;
    const reddedildi = yanit && oturum && !oturum.tamam;
    ws = null; oturum = null;
    if (reddedildi) { durum("Kod kabul edilmedi. Düzeltmek için dokun", "kirmizi"); return; }
    durum("Ulaşılamıyor, yeniden deneniyor", "kirmizi");
    deneme++;
    yeniden = setTimeout(baglan, Math.min(4000, 400 * deneme));
  };
}
setInterval(() => {
  if (!oturum || !oturum.tamam) return;
  if (Date.now() - sonYanit > 9000) { const s = ws; s.onclose && s.onclose(); s.close(); return; }
  cerceve({ t: "ping" });
}, 3000);
// Telefon kilitlenince bağlantı ölür; sayfaya dönünce hemen yenile.
document.addEventListener("visibilitychange", () => { deneme = 0; if (document.hidden) kes(); else baglan(); });

const bagli = () => !!(oturum && oturum.tamam && ws.readyState === 1);
let hx = 0, hy = 0, ht = 0, kare = 0;
function hareketGonder() {
  const x = Math.trunc(hx), y = Math.trunc(hy), t = Math.trunc(ht);
  if (!bagli()) { hx = hy = ht = 0; return; }
  if (x || y) { hx -= x; hy -= y; cerceve({ t: "fare", x, y }); }
  if (Math.abs(t) >= 10) { ht -= t; cerceve({ t: "teker", y: t }); }
}
function hareketKur() { if (!kare) kare = requestAnimationFrame(() => { kare = 0; hareketGonder(); }); }
function gonder(n) {
  if (!bagli()) { bildir("Bilgisayara bağlı değil"); return false; }
  hareketGonder(); // tıklama, kendinden önceki hareketten sonra gitsin
  cerceve(n);
  return true;
}
const tus = (k) => gonder({ t: "tus", k });

// ---------- düğmeler
document.querySelectorAll("[data-k]").forEach((b) => b.addEventListener("click", () => tus(b.dataset.k)));
document.querySelectorAll("[data-r]").forEach((b) => { // basılı tutunca yineler
  let z, uzun;
  const dur = () => { clearInterval(z); z = 0; };
  b.addEventListener("pointerdown", () => {
    dur(); uzun = false;
    z = setTimeout(() => { uzun = true; z = setInterval(() => { if (!bagli() || document.hidden) dur(); else tus(b.dataset.r); }, 90); }, 420);
  });
  ["pointerup", "pointercancel", "pointerleave"].forEach((o) => b.addEventListener(o, dur));
  b.addEventListener("click", () => { if (!uzun) tus(b.dataset.r); uzun = false; });
});
document.querySelectorAll("[data-b]").forEach((b) => {
  let basili = false;
  const birak = () => { if (basili) { basili = false; if (bagli()) gonder({ t: "dugme", b: b.dataset.b, a: "birak" }); } };
  b.addEventListener("pointerdown", (e) => { b.setPointerCapture(e.pointerId); basili = gonder({ t: "dugme", b: b.dataset.b, a: "bas" }); });
  b.addEventListener("pointerup", birak); b.addEventListener("pointercancel", birak);
});
document.querySelectorAll("[data-pc]").forEach((b) => b.addEventListener("click", () => {
  const a = b.dataset.pc, yap = () => gonder({ t: "pc", a });
  if (!b.dataset.m) { yap(); return; }
  if (!bagli()) { bildir("Bilgisayara bağlı değil"); return; }
  $("onayBaslik").textContent = $("onayTamam").textContent = b.textContent;
  $("onayMetin").textContent = b.dataset.m;
  $("onayTamam").onclick = yap;
  $("dOnay").showModal();
}));
document.querySelectorAll("[data-kapat]").forEach((b) => b.addEventListener("click", () => b.closest("dialog").close()));
document.addEventListener("contextmenu", (e) => { if (!e.target.matches("input,textarea")) e.preventDefault(); });
document.addEventListener("gesturestart", (e) => e.preventDefault()); // iPhone yakınlaştırma

function sekme(n) {
  for (let i = 0; i < 4; i++) $("s" + i).hidden = i !== n;
  document.querySelectorAll("nav button").forEach((b) => b.toggleAttribute("aria-current", +b.dataset.s === n));
  if (document.activeElement) document.activeElement.blur();
}
document.querySelectorAll("nav button").forEach((b) => b.addEventListener("click", () => sekme(+b.dataset.s)));

// ---------- dokunmatik fare
{
  const y = $("yuzey");
  let sx, sy, bx, by, bz, sonT = 0, tx = 0, ty = 0, enCok = 0, oynadi, aday, suruk = false, atla, iptal;
  let hiz = () => (+kayit.al("hiz") || 100) / 100;
  const ort = (e) => { let a = 0, b = 0; for (const t of e.touches) { a += t.clientX; b += t.clientY; } return [a / e.touches.length, b / e.touches.length]; };
  y.addEventListener("touchstart", (e) => {
    e.preventDefault();
    const [x, z] = ort(e);
    if (e.touches.length === 1) {
      bx = sx = x; by = sy = z; bz = e.timeStamp; enCok = 1; oynadi = atla = iptal = false;
      aday = bz - sonT < 280 && Math.hypot(x - tx, z - ty) < 48;
    } else { enCok = Math.max(enCok, e.touches.length); atla = true; }
  }, { passive: false });
  y.addEventListener("touchmove", (e) => {
    e.preventDefault();
    const [x, z] = ort(e);
    if (atla) { if (!oynadi) { bx = x; by = z; } sx = x; sy = z; atla = false; return; } // parmak sayısı değişti
    if (!oynadi) {
      if (Math.hypot(x - bx, z - by) < 8) return;
      oynadi = true; sx = x; sy = z;
      if (aday && enCok === 1) suruk = gonder({ t: "dugme", b: "sol", a: "bas" });
      return;
    }
    const dx = x - sx, dy = z - sy; sx = x; sy = z;
    if (e.touches.length >= 2) ht += dy * 5;
    else if (enCok === 1) { hx += dx * 1.8 * hiz(); hy += dy * 1.8 * hiz(); }
    hareketKur();
  }, { passive: false });
  const bitir = (e) => {
    if (e.type === "touchcancel") iptal = true;
    if (e.cancelable) e.preventDefault();
    if (e.touches.length) { atla = true; return; }
    if (suruk) { suruk = false; if (bagli()) gonder({ t: "dugme", b: "sol", a: "birak" }); return; }
    if (iptal || oynadi || e.timeStamp - bz > 350) return;
    gonder({ t: "dugme", b: enCok >= 2 ? "sag" : "sol", a: "tik" });
    if (enCok === 1) { sonT = e.timeStamp; tx = bx; ty = by; }
  };
  y.addEventListener("touchend", bitir, { passive: false });
  y.addEventListener("touchcancel", bitir);
}

// ---------- klavye
function yaziGonder(enter) {
  const a = $("metin");
  if (!bagli()) { bildir("Bilgisayara bağlı değil"); return; }
  const h = [...a.value]; // emojiyi ortadan bölmez
  for (let i = 0; i < h.length; i += 1000) gonder({ t: "yazi", s: h.slice(i, i + 1000).join("") });
  if (enter) tus("enter");
  a.value = "";
}
$("yaz").onclick = () => yaziGonder(false);
$("yazEnter").onclick = () => yaziGonder(true);

// ---------- siteler
const RENK = ["#4a78d0", "#c65a48", "#3c9069", "#9463bd", "#a87a22", "#3388a5"];
const adresMi = (s) => /^https?:\/\/\S+$/i.test(s) || /^[^\s/:]+\.[^\s/:.]{2,}(:\d+)?([/?#]\S*)?$/.test(s) || /^\d+\.\d+\.\d+\.\d+(:\d+)?(\/\S*)?$/.test(s);
const tamAdres = (s) => (/^https?:\/\//i.test(s) ? s : "https://" + s);
function siteListesi() {
  try { const l = JSON.parse(kayit.al("siteler")); if (Array.isArray(l)) return l; } catch { /* varsayılan */ }
  return [{ ad: "R10", u: "https://www.r10.net" }, { ad: "YouTube", u: "https://www.youtube.com" }, { ad: "Google", u: "https://www.google.com" }];
}
function kutu(harf, ad, renk) {
  const b = document.createElement("button"), i = document.createElement("i"), s = document.createElement("span");
  i.textContent = harf; i.style.background = renk; s.textContent = ad; b.append(i, s);
  return b;
}
function siteCiz() {
  const k = $("siteler"); k.replaceChildren();
  siteListesi().forEach((o, n) => {
    const b = kutu([...o.ad][0] || "?", o.ad, RENK[n % RENK.length]);
    let z, uzun = false;
    const dur = () => clearTimeout(z);
    b.addEventListener("pointerdown", () => { uzun = false; z = setTimeout(() => { uzun = true; siteDuzenle(n); }, 550); });
    ["pointerup", "pointercancel", "pointerleave"].forEach((e) => b.addEventListener(e, dur));
    b.addEventListener("click", () => { if (!uzun) gonder({ t: "ac", u: o.u }); uzun = false; });
    k.append(b);
  });
  const e = kutu("+", "Site ekle", "#39414a"); e.addEventListener("click", () => siteDuzenle(-1)); k.append(e);
}
function siteDuzenle(n) {
  const l = siteListesi(), o = l[n] || { ad: "", u: "" };
  $("siteBaslik").textContent = n < 0 ? "Site ekle" : "Siteyi düzenle";
  $("siteU").value = o.u; $("siteAd").value = o.ad; $("siteHata").textContent = ""; $("siteSil").hidden = n < 0;
  const bitir = () => { kayit.koy("siteler", JSON.stringify(l)); siteCiz(); $("dSite").close(); };
  $("siteSil").onclick = () => { l.splice(n, 1); bitir(); };
  $("siteKaydet").onclick = (e) => {
    e.preventDefault();
    const u = $("siteU").value.trim();
    if (!adresMi(u)) { $("siteHata").textContent = "Adres geçersiz. Örnek: youtube.com"; return; }
    const ad = $("siteAd").value.trim() || u.replace(/^https?:\/\//i, "").replace(/^www\./, "").replace(/[/.].*$/, "");
    l[n < 0 ? l.length : n] = { ad, u: tamAdres(u) };
    bitir();
  };
  $("dSite").showModal();
}
$("ara").addEventListener("submit", (e) => {
  e.preventDefault();
  const a = e.target.querySelector("input"), m = a.value.trim();
  if (m && gonder({ t: "ac", u: adresMi(m) ? tamAdres(m) : "https://www.google.com/search?q=" + encodeURIComponent(m) })) { a.value = ""; a.blur(); }
});

// ---------- ayarlar
const anaEkran = navigator.standalone === true || matchMedia("(display-mode: standalone)").matches;
function ayarAc() {
  $("ekle").hidden = anaEkran || !("standalone" in navigator); // yalnızca iPhone/iPad Safari'de
  $("kod").value = ""; $("ayarHata").textContent = "";
  $("kod").placeholder = kayit.al("anahtar") ? "Değişmediyse boş bırak" : "ABCDE-FGHJK";
  $("hiz").value = kayit.al("hiz") || 100;
  $("dAyar").showModal();
}
$("ust").onclick = ayarAc;
$("hiz").oninput = () => kayit.koy("hiz", $("hiz").value);
$("baglan").onclick = async (e) => {
  e.preventDefault();
  const k = $("kod").value.replace(/[\s-]/g, "").toUpperCase(), b = $("baglan");
  if (k || !kayit.al("anahtar")) {
    if (k.length !== 10) { $("ayarHata").textContent = "Kod 10 karakter olmalı."; return; }
    b.disabled = true; b.textContent = "Hazırlanıyor…";
    const a = await Kripto.pbkdf2(metin.encode(k), metin.encode("uzaktan-kumanda-v1"), 200000);
    kayit.koy("anahtar", onalti(a));
    b.disabled = false; b.textContent = "Bağlan";
  }
  $("dAyar").close(); deneme = 0; baglan();
};

siteCiz(); sekme(0); baglan();
if (!kayit.al("anahtar")) ayarAc();
