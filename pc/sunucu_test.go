package main

import "testing"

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
