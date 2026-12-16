package main

// Telefonla bilgisayar arasındaki şifreli bağlantı.
//
// Anahtar = PBKDF2(eşleştirme kodu). Her bağlantıda iki taraf da rastgele 16 bayt
// gönderir ve oturum anahtarı bunlardan türetilir; bu yüzden eski bir bağlantının
// kaydı yeniden oynatılamaz. Sonraki her çerçeve AES-256-GCM ile şifrelenir.

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/hmac"
	"crypto/pbkdf2"
	"crypto/rand"
	"crypto/sha256"
	"encoding/binary"
	"encoding/json"
	"errors"
	"io"
	"net"
	"strings"
	"time"
)

const (
	kapi       = 48650 // TCP
	kesifKapi  = 48651 // UDP
	sihir      = "UKM1"
	kesifSoru  = "UKM1?"
	tuz        = "uzaktan-kumanda-v1"
	tekrar     = 200000
	enCokBoyut = 64 * 1024
	alfabe     = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
)

func yeniKod() string {
	b := make([]byte, 10)
	rand.Read(b)
	for i := range b {
		b[i] = alfabe[int(b[i])%len(alfabe)]
	}
	return string(b)
}

func anahtarTuret(kod string) []byte {
	kod = strings.ToUpper(strings.NewReplacer("-", "", " ", "").Replace(kod))
	k, err := pbkdf2.Key(sha256.New, kod, []byte(tuz), tekrar, 32)
	if err != nil {
		panic(err)
	}
	return k
}

type oturum struct {
	c          net.Conn
	gcm        cipher.AEAD
	okunan     uint64
	yazilan    uint64
	gelen, gid byte
}

func nonce(yon byte, sayac uint64) []byte {
	n := make([]byte, 12)
	n[0] = yon
	binary.BigEndian.PutUint64(n[4:], sayac)
	return n
}

// elSikis sunucu tarafının el sıkışmasını yapar.
func elSikis(c net.Conn, ana []byte) (*oturum, error) {
	bas := make([]byte, len(sihir)+16)
	if _, err := io.ReadFull(c, bas); err != nil {
		return nil, err
	}
	if string(bas[:len(sihir)]) != sihir {
		return nil, errors.New("tanınmayan istemci")
	}
	bizim := make([]byte, 16)
	rand.Read(bizim)
	if _, err := c.Write(bizim); err != nil {
		return nil, err
	}
	m := hmac.New(sha256.New, ana)
	m.Write([]byte("oturum"))
	m.Write(bas[len(sihir):])
	m.Write(bizim)
	blok, err := aes.NewCipher(m.Sum(nil))
	if err != nil {
		return nil, err
	}
	g, err := cipher.NewGCM(blok)
	if err != nil {
		return nil, err
	}
	return &oturum{c: c, gcm: g, gelen: 1, gid: 2}, nil
}

func (o *oturum) oku() ([]byte, error) {
	var b [4]byte
	if _, err := io.ReadFull(o.c, b[:]); err != nil {
		return nil, err
	}
	n := binary.BigEndian.Uint32(b[:])
	if n < 16 || n > enCokBoyut {
		return nil, errors.New("geçersiz boyut")
	}
	veri := make([]byte, n)
	if _, err := io.ReadFull(o.c, veri); err != nil {
		return nil, err
	}
	acik, err := o.gcm.Open(nil, nonce(o.gelen, o.okunan), veri, nil)
	o.okunan++
	return acik, err
}

func (o *oturum) yaz(v any) error {
	j, err := json.Marshal(v)
	if err != nil {
		return err
	}
	s := o.gcm.Seal(nil, nonce(o.gid, o.yazilan), j, nil)
	o.yazilan++
	b := binary.BigEndian.AppendUint32(nil, uint32(len(s)))
	o.c.SetWriteDeadline(time.Now().Add(5 * time.Second))
	_, err = o.c.Write(append(b, s...))
	return err
}

type komut struct {
	T  string `json:"t"`
	X  int    `json:"x"`
	Y  int    `json:"y"`
	B  string `json:"b"`
	A  string `json:"a"`
	K  string `json:"k"`
	S  string `json:"s"`
	U  string `json:"u"`
	Ad string `json:"ad"`
}
