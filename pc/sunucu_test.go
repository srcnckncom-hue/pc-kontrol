package main

import (
	"net/http/httptest"
	"testing"
)

func TestGuvenliAdres(t *testing.T) {
	for _, u := range []string{"https://r10.net", "http://192.168.1.1/a?b=ç"} {
		if _, ok := guvenliAdres(u); !ok {
			t.Error("reddedildi:", u)
		}
	}
	for _, u := range []string{"", "calc.exe", `C:\Windows\System32\calc.exe`, "file:///c:/x.exe", "javascript:alert(1)", "ms-settings:", "https://", `\\sunucu\x.exe`} {
		if _, ok := guvenliAdres(u); ok {
			t.Error("kabul edildi:", u)
		}
	}
}

func TestKodBicimi(t *testing.T) {
	k := yeniKod()
	if len(k) != 10 || string(anahtarTuret(k)) != string(anahtarTuret(k[:5]+"-"+k[5:])) {
		t.Error("kod", k)
	}
}

func TestKurulumSayfasiGizli(t *testing.T) {
	w := yeniWeb(nil, "ABCDEFGHJK")
	dene := func(uzak, host, bilet string) int {
		r := httptest.NewRequest("GET", "/kur?b="+bilet, nil)
		r.RemoteAddr, r.Host = uzak, host
		y := httptest.NewRecorder()
		w.kur(y, r)
		return y.Code
	}
	if k := dene("127.0.0.1:5", "127.0.0.1:8765", w.bilet); k != 200 {
		t.Error("yerel istek:", k)
	}
	for _, d := range [][3]string{
		{"192.168.1.5:5", "127.0.0.1:8765", w.bilet},
		{"127.0.0.1:5", "kotu.example:8765", w.bilet},
		{"127.0.0.1:5", "127.0.0.1:8765", ""},
	} {
		if k := dene(d[0], d[1], d[2]); k != 404 {
			t.Error("açılmamalıydı:", d, k)
		}
	}
}
