package main

import (
	"encoding/json"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
)

const baslik = "Uzaktan Kumanda"

type ayar struct {
	Kod string `json:"kod"`
}

func ayarYolu() string {
	d, err := os.UserConfigDir()
	if err != nil {
		d = "."
	}
	return filepath.Join(d, "UzaktanKumanda", "ayar.json")
}

func ayarOku() (a ayar, yeni bool) {
	if b, err := os.ReadFile(ayarYolu()); err == nil && json.Unmarshal(b, &a) == nil && len(a.Kod) == 10 {
		return a, false
	}
	a.Kod = yeniKod()
	ayarYaz(a)
	return a, true
}

func ayarYaz(a ayar) {
	b, _ := json.Marshal(a)
	os.MkdirAll(filepath.Dir(ayarYolu()), 0o700)
	if err := os.WriteFile(ayarYolu(), b, 0o600); err != nil {
		mesaj("Ayar kaydedilemedi: "+err.Error(), mbUyari)
	}
}

func bilgi(a ayar, w *web) {
	if w != nil { // kod ve QR, bu bilgisayarın tarayıcısında açılır
		adresAc(w.kurAdres())
		return
	}
	ad, _ := os.Hostname()
	mesaj(fmt.Sprintf("Telefondaki uygulamaya bu bilgileri gir:\n\nEşleştirme kodu:  %s-%s\n\nBilgisayar:  %s\nIP adresi:  %s\n\n"+
		"Telefon ve bilgisayar aynı Wi-Fi ağında olmalı. Program saatin yanındaki simgede çalışmaya devam eder.",
		a.Kod[:5], a.Kod[5:], ad, strings.Join(adresler(), ",  ")), mbBilgi)
}

func otoDeger() string {
	exe, err := os.Executable()
	if err != nil {
		return ""
	}
	return `"` + exe + `"`
}

func main() {
	l, err := net.Listen("tcp4", fmt.Sprintf(":%d", kapi))
	if err != nil {
		mesaj("Program zaten açık olabilir. Saatin yanındaki simgelere bak.\n\n"+err.Error(), mbUyari)
		return
	}
	a, yeni := ayarOku()
	girdi := &windowsGirdi{basili: map[string]bool{}}
	var bagli atomic.Int32
	t := &tepsi{}
	t.ipucu = func() string {
		if bagli.Load() > 0 {
			return baslik + " - telefon bağlı"
		}
		return baslik + " - telefon bekleniyor"
	}
	s := yeniSunucu(a.Kod, girdi, func(n int) {
		bagli.Store(int32(n))
		t.guncelle()
	})
	w := yeniWeb(s, a.Kod)
	wl, err := net.Listen("tcp4", fmt.Sprintf(":%d", webKapi))
	if err != nil {
		w = nil
		mesaj("Web sayfası açılamadı, yalnızca Android uygulaması kullanılabilir.\n\n"+err.Error(), mbUyari)
	}
	t.menu = func() []menuOge {
		oto := otoDeger() != "" && strings.EqualFold(kayitOku(), otoDeger())
		return []menuOge{
			{ad: "Telefonu bağla (QR ve kod)", is: func() { go bilgi(a, w) }},
			{ad: "Windows açılınca başlat", isaret: oto, is: func() {
				v := otoDeger()
				if oto {
					v = ""
				}
				if err := kayitYaz(v); err != nil {
					mesaj("Ayarlanamadı: "+err.Error(), mbUyari)
				}
			}},
			{ad: "Kodu değiştir", is: func() {
				if mesaj("Kod değişsin mi? Bağlı telefonların bağlantısı kesilir ve yeni kodu girmen gerekir.", mbEvetHayir|mbSoru) == idEvet {
					a.Kod = yeniKod()
					ayarYaz(a)
					s.kodDegistir(a.Kod)
					if w != nil {
						w.kodAyarla(a.Kod)
					}
					go bilgi(a, w)
				}
			}},
			{},
			{ad: "Çıkış", is: t.kapat},
		}
	}
	if err := t.calistir(func() {
		go s.dinle(l)
		if w != nil {
			go w.sun(wl)
		}
		if p, err := net.ListenPacket("udp4", fmt.Sprintf(":%d", kesifKapi)); err == nil {
			go s.kesif(p)
		}
		if yeni {
			go bilgi(a, w)
		}
	}); err != nil {
		mesaj("Başlatılamadı: "+err.Error(), mbUyari)
	}
	girdi.birak()
}
