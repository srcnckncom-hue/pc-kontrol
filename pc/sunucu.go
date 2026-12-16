package main

import (
	"encoding/json"
	"errors"
	"net"
	"net/url"
	"os"
	"sync"
	"time"
)

// uygula, çözülmüş bir komutu işletim sistemine aktarır.
type uygulayici interface {
	uygula(k komut)
	birak() // bağlantı koparsa basılı kalan fare tuşlarını bırak
}

type sunucu struct {
	mu         sync.Mutex
	ana        []byte
	baglanti   map[net.Conn]bool
	uyg        uygulayici
	degisti    func(bagli int)
	dogrulu    int
	bilgisayar string
}

func yeniSunucu(kod string, u uygulayici, degisti func(int)) *sunucu {
	ad, _ := os.Hostname()
	return &sunucu{ana: anahtarTuret(kod), baglanti: map[net.Conn]bool{}, uyg: u, degisti: degisti, bilgisayar: ad}
}

// kodDegistir anahtarı yeniler ve açık bağlantıları keser.
func (s *sunucu) kodDegistir(kod string) {
	ana := anahtarTuret(kod)
	s.mu.Lock()
	defer s.mu.Unlock()
	s.ana = ana
	for c := range s.baglanti {
		c.Close()
	}
}

func (s *sunucu) dinle(l net.Listener) {
	for {
		c, err := l.Accept()
		if err != nil {
			if errors.Is(err, net.ErrClosed) {
				return
			}
			time.Sleep(200 * time.Millisecond)
			continue
		}
		s.kabul(c)
	}
}

// kabul, yeni bir bağlantıyı (uygulama veya web sayfası) hizmete alır.
func (s *sunucu) kabul(c net.Conn) {
	s.mu.Lock()
	dolu := len(s.baglanti) >= 8
	if !dolu {
		s.baglanti[c] = true
	}
	ana := s.ana
	s.mu.Unlock()
	if dolu {
		c.Close()
		return
	}
	go s.hizmet(c, ana)
}

func (s *sunucu) say(d int) {
	s.mu.Lock()
	s.dogrulu += d
	n := s.dogrulu
	s.mu.Unlock()
	s.degisti(n)
}

func (s *sunucu) hizmet(c net.Conn, ana []byte) {
	defer func() {
		c.Close()
		s.mu.Lock()
		delete(s.baglanti, c)
		s.mu.Unlock()
	}()
	c.SetDeadline(time.Now().Add(5 * time.Second))
	o, err := elSikis(c, ana)
	if err != nil {
		return
	}
	// İlk çerçeve çözülemezse kod yanlıştır; hiçbir komut çalıştırılmaz.
	ilk, err := o.oku()
	if err != nil {
		return
	}
	var k komut
	if json.Unmarshal(ilk, &k) != nil || k.T != "selam" {
		return
	}
	if o.yaz(map[string]string{"t": "tamam", "ad": s.bilgisayar}) != nil {
		return
	}
	s.say(1)
	defer s.say(-1)
	defer s.uyg.birak()
	for {
		c.SetReadDeadline(time.Now().Add(15 * time.Second))
		b, err := o.oku()
		if err != nil {
			return
		}
		var k komut
		if json.Unmarshal(b, &k) != nil {
			continue
		}
		if k.T == "ping" {
			if o.yaz(map[string]string{"t": "pong"}) != nil {
				return
			}
			continue
		}
		s.uyg.uygula(k)
	}
}

// kesif, aynı ağdaki telefonun "bilgisayar nerede?" sorusunu yanıtlar.
func (s *sunucu) kesif(p net.PacketConn) {
	b := make([]byte, 64)
	for {
		n, kim, err := p.ReadFrom(b)
		if errors.Is(err, net.ErrClosed) {
			return
		}
		if err != nil {
			time.Sleep(50 * time.Millisecond)
			continue
		}
		if string(b[:n]) == kesifSoru {
			j, _ := json.Marshal(map[string]any{"ad": s.bilgisayar, "kapi": kapi})
			p.WriteTo(j, kim)
		}
	}
}

// guvenliAdres yalnızca http/https adreslerini kabul eder; dosya veya program açılamaz.
func guvenliAdres(ham string) (string, bool) {
	u, err := url.Parse(ham)
	if err != nil || (u.Scheme != "http" && u.Scheme != "https") || u.Host == "" || len(ham) > 4000 {
		return "", false
	}
	return u.String(), true
}

func adresler() []string {
	var out []string
	if c, err := net.Dial("udp4", "8.8.8.8:53"); err == nil { // paket gönderilmez, yalnızca ana ağ kartı bulunur
		out = append(out, c.LocalAddr().(*net.UDPAddr).IP.String())
		c.Close()
	}
	as, _ := net.InterfaceAddrs()
	for _, a := range as {
		n, ok := a.(*net.IPNet)
		if !ok || n.IP.To4() == nil || n.IP.IsLoopback() || n.IP.IsLinkLocalUnicast() {
			continue
		}
		if ip := n.IP.String(); len(out) == 0 || ip != out[0] {
			out = append(out, ip)
		}
	}
	return out
}
