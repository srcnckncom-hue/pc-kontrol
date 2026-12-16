package main

// Telefonun tarayıcısında açılan kumanda sayfası ve onun WebSocket bağlantısı.
// Sayfa açıkça sunulur; komutlar uygulamadaki ile aynı şifreli protokolden geçer (protokol.go).

import (
	"bufio"
	"crypto/rand"
	"crypto/sha1"
	"crypto/subtle"
	"embed"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"errors"
	"fmt"
	"html/template"
	"io"
	"io/fs"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"
)

const webKapi = 8765

//go:embed web
var webDosya embed.FS

type web struct {
	s     *sunucu
	mu    sync.Mutex
	kod   string
	bilet string // kurulum sayfasını yalnızca bu bilgisayar açabilsin
}

func yeniWeb(s *sunucu, kod string) *web {
	b := make([]byte, 16)
	rand.Read(b)
	return &web{s: s, kod: kod, bilet: hex.EncodeToString(b)}
}

func (w *web) kodAyarla(k string) {
	w.mu.Lock()
	w.kod = k
	w.mu.Unlock()
}

func (w *web) kurAdres() string {
	return fmt.Sprintf("http://127.0.0.1:%d/kur?b=%s", webKapi, w.bilet)
}

func (w *web) sun(l net.Listener) {
	kok, _ := fs.Sub(webDosya, "web")
	m := http.NewServeMux()
	m.Handle("GET /", http.FileServerFS(kok))
	m.HandleFunc("GET /ws", w.ws)
	m.HandleFunc("GET /kur", w.kur)
	srv := &http.Server{
		ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 10 * time.Second, WriteTimeout: 20 * time.Second,
		IdleTimeout: 30 * time.Second, MaxHeaderBytes: 16 << 10,
		Handler: http.HandlerFunc(func(y http.ResponseWriter, r *http.Request) {
			h := y.Header()
			h.Set("Content-Security-Policy", "default-src 'self'; connect-src 'self' ws:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
			h.Set("X-Content-Type-Options", "nosniff")
			h.Set("Referrer-Policy", "no-referrer")
			h.Set("Cache-Control", "no-cache")
			m.ServeHTTP(y, r)
		}),
	}
	srv.Serve(l)
}

// --- kurulum sayfası: kod ve QR. Yalnızca bu bilgisayardan ve doğru biletle açılır.

var kurSablon = template.Must(template.New("kur").Parse(`<!DOCTYPE html><html lang="tr"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>Uzaktan Kumanda kurulumu</title><link rel="icon" href="/simge.png"><style>
body{margin:0;background:#121417;color:#eceae4;font:17px/1.55 "Segoe UI",system-ui,sans-serif}
main{max-width:860px;margin:0 auto;padding:40px 24px;display:grid;grid-template-columns:300px 1fr;gap:12px 48px;align-items:start}
h1{grid-column:1/-1;font-size:28px;margin:0 0 12px}svg{width:100%;border-radius:16px;display:block}
.kod{font:700 34px/1.2 Consolas,monospace;letter-spacing:.08em;color:#ffb23e;margin:4px 0 20px}
small,.s{color:#9ba3ad;font-size:15px}ol{padding-left:22px;margin:0 0 20px}li{margin-bottom:8px}b.a{word-break:break-all}
@media(max-width:700px){main{grid-template-columns:1fr}}</style>
<main><h1>Telefonunu bağla</h1><div>{{.QR}}<p class="s">Kamera ile okut ya da tarayıcıya yaz:<br><b class="a">{{.Adres}}</b></p></div>
<div><small>Eşleştirme kodu</small><div class="kod">{{.Kod}}</div>
<ol><li>Telefonu bu bilgisayarla aynı Wi-Fi ağına bağla.</li><li>QR kodu okutup sayfayı aç. iPhone'da Safari'yi kullan.</li>
<li>Paylaş düğmesinden (Android'de tarayıcı menüsünden) <b>Ana Ekrana Ekle</b>'yi seç.</li><li>Ana ekrandaki <b>Kumanda</b> simgesini aç ve kodu yaz.</li></ol>
<p class="s">Sayfa açılmazsa Windows Güvenlik Duvarı'nda bu programa izin ver ve ağını "Özel" yap.{{if .Diger}} Bu bilgisayarın diğer adresleri: {{range .Diger}}<br>{{.}}{{end}}{{end}}</p>
<p class="s">Kodu bilen kişi bu bilgisayarı kontrol edebilir. Kimseyle paylaşma.</p></div></main></html>`))

func (w *web) kur(y http.ResponseWriter, r *http.Request) {
	ip, _, _ := net.SplitHostPort(r.RemoteAddr)
	yerel := net.ParseIP(ip)
	if yerel == nil || !yerel.IsLoopback() || r.Host != fmt.Sprintf("127.0.0.1:%d", webKapi) ||
		subtle.ConstantTimeCompare([]byte(r.URL.Query().Get("b")), []byte(w.bilet)) != 1 {
		http.NotFound(y, r)
		return
	}
	w.mu.Lock()
	kod := w.kod
	w.mu.Unlock()
	var as []string
	for _, a := range adresler() {
		as = append(as, fmt.Sprintf("http://%s:%d", a, webKapi))
	}
	v := map[string]any{"Kod": kod[:5] + "-" + kod[5:], "Adres": "Ağ bağlantısı bulunamadı"}
	if len(as) > 0 {
		v["Adres"], v["Diger"], v["QR"] = as[0], as[1:], template.HTML(qrSVG(as[0]))
	}
	y.Header().Set("Content-Type", "text/html; charset=utf-8")
	y.Header().Set("Cache-Control", "no-store")
	kurSablon.Execute(y, v)
}

// --- WebSocket (RFC 6455), yalnızca gereken kısmı

func (w *web) ws(y http.ResponseWriter, r *http.Request) {
	anahtar := r.Header.Get("Sec-WebSocket-Key")
	// Başka bir sitedeki sayfanın tarayıcı üzerinden bağlanmasını engelle.
	if !strings.EqualFold(r.Header.Get("Upgrade"), "websocket") || anahtar == "" || r.Header.Get("Origin") != "http://"+r.Host {
		http.Error(y, "geçersiz istek", http.StatusBadRequest)
		return
	}
	c, rw, err := http.NewResponseController(y).Hijack()
	if err != nil {
		return
	}
	c.SetDeadline(time.Now().Add(5 * time.Second))
	o := sha1.Sum([]byte(anahtar + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"))
	fmt.Fprintf(c, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: %s\r\n\r\n", base64.StdEncoding.EncodeToString(o[:]))
	w.s.kabul(&wsBaglanti{Conn: c, r: rw.Reader})
}

// wsBaglanti, WebSocket iletilerini düz bir bayt akışı gibi gösterir.
type wsBaglanti struct {
	net.Conn
	r     *bufio.Reader
	kalan uint64
	maske [4]byte
	yer   int
	mu    sync.Mutex
}

func (b *wsBaglanti) Read(p []byte) (int, error) {
	for b.kalan == 0 {
		if err := b.baslik(); err != nil {
			return 0, err
		}
	}
	if uint64(len(p)) > b.kalan {
		p = p[:b.kalan]
	}
	n, err := b.r.Read(p)
	for i := range p[:n] {
		p[i] ^= b.maske[b.yer&3]
		b.yer++
	}
	b.kalan -= uint64(n)
	return n, err
}

func (b *wsBaglanti) baslik() error {
	var h [8]byte
	if _, err := io.ReadFull(b.r, h[:2]); err != nil {
		return err
	}
	kod, n := h[0]&15, uint64(h[1]&127)
	if h[1]&128 == 0 || h[0]&0x70 != 0 {
		return errors.New("bozuk çerçeve")
	}
	switch n {
	case 126:
		if _, err := io.ReadFull(b.r, h[:2]); err != nil {
			return err
		}
		n = uint64(binary.BigEndian.Uint16(h[:]))
	case 127:
		if _, err := io.ReadFull(b.r, h[:8]); err != nil {
			return err
		}
		n = binary.BigEndian.Uint64(h[:])
	}
	if n > enCokBoyut+4 {
		return errors.New("çok büyük")
	}
	if _, err := io.ReadFull(b.r, b.maske[:]); err != nil {
		return err
	}
	b.yer = 0
	switch kod {
	case 0, 2:
		b.kalan = n
		return nil
	case 9, 10: // ping, pong
		if n > 125 {
			return errors.New("bozuk çerçeve")
		}
		v := make([]byte, n)
		if _, err := io.ReadFull(b.r, v); err != nil {
			return err
		}
		if kod == 9 {
			for i := range v {
				v[i] ^= b.maske[i&3]
			}
			return b.cerceve(10, v)
		}
		return nil
	}
	return io.EOF // kapatma veya desteklenmeyen tür
}

func (b *wsBaglanti) cerceve(kod byte, v []byte) error {
	b.mu.Lock()
	defer b.mu.Unlock()
	h := []byte{0x80 | kod}
	if len(v) < 126 {
		h = append(h, byte(len(v)))
	} else {
		h = binary.BigEndian.AppendUint16(append(h, 126), uint16(len(v))) // yazdıklarımız hep kısa
	}
	_, err := b.Conn.Write(append(h, v...))
	return err
}

func (b *wsBaglanti) Write(p []byte) (int, error) {
	if err := b.cerceve(2, p); err != nil {
		return 0, err
	}
	return len(p), nil
}
