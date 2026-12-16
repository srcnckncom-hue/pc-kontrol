package main

import (
	"fmt"
	"strings"
)

// qrSVG, en çok 53 baytlık metin için QR kodu çizer (sürüm 3, hata düzeyi L, maske 0).
func qrSVG(metin string) string {
	const n, veriN, hataN = 29, 55, 15
	if len(metin) > 53 {
		return ""
	}
	// veri: kip 0100 + 8 bit uzunluk + baytlar + dolgu
	d := make([]byte, 0, veriN+hataN)
	onceki := byte(4)
	for _, b := range append([]byte{byte(len(metin))}, metin...) {
		d = append(d, onceki<<4|b>>4)
		onceki = b & 15
	}
	d = append(d, onceki<<4)
	for i := 0; len(d) < veriN; i++ {
		d = append(d, []byte{0xEC, 0x11}[i%2])
	}
	// Reed-Solomon
	carp := func(a, b byte) (r byte) {
		for ; b > 0; b >>= 1 {
			if b&1 == 1 {
				r ^= a
			}
			tasan := a&0x80 != 0
			a <<= 1
			if tasan {
				a ^= 0x1D
			}
		}
		return
	}
	uretec := make([]byte, hataN)
	uretec[hataN-1] = 1
	kok := byte(1)
	for i := 0; i < hataN; i++ {
		for j := range uretec {
			uretec[j] = carp(uretec[j], kok)
			if j+1 < hataN {
				uretec[j] ^= uretec[j+1]
			}
		}
		kok = carp(kok, 2)
	}
	kalan := make([]byte, hataN)
	for _, b := range d {
		f := b ^ kalan[0]
		copy(kalan, kalan[1:])
		kalan[hataN-1] = 0
		for j := range kalan {
			kalan[j] ^= carp(uretec[j], f)
		}
	}
	d = append(d, kalan...)

	var m, sabit [n][n]bool // [y][x]
	koy := func(x, y int, s bool) {
		if x >= 0 && y >= 0 && x < n && y < n {
			m[y][x], sabit[y][x] = s, true
		}
	}
	mutlak := func(a int) int { return max(a, -a) }
	for i := 0; i < n; i++ {
		koy(6, i, i%2 == 0)
		koy(i, 6, i%2 == 0)
	}
	for _, k := range [][2]int{{3, 3}, {n - 4, 3}, {3, n - 4}} {
		for dy := -4; dy <= 4; dy++ {
			for dx := -4; dx <= 4; dx++ {
				u := max(mutlak(dx), mutlak(dy))
				koy(k[0]+dx, k[1]+dy, u != 2 && u != 4)
			}
		}
	}
	for dy := -2; dy <= 2; dy++ {
		for dx := -2; dx <= 2; dx++ {
			koy(22+dx, 22+dy, max(mutlak(dx), mutlak(dy)) != 1)
		}
	}
	// biçim bilgisi: L düzeyi (01), maske 000
	f := 1 << 3
	r := f
	for i := 0; i < 10; i++ {
		r = r<<1 ^ (r>>9)*0x537
	}
	bicim := (f<<10 | r) ^ 0x5412
	bit := func(i int) bool { return bicim>>i&1 == 1 }
	for i := 0; i <= 5; i++ {
		koy(8, i, bit(i))
	}
	koy(8, 7, bit(6))
	koy(8, 8, bit(7))
	koy(7, 8, bit(8))
	for i := 9; i < 15; i++ {
		koy(14-i, 8, bit(i))
	}
	for i := 0; i < 8; i++ {
		koy(n-1-i, 8, bit(i))
	}
	for i := 8; i < 15; i++ {
		koy(8, n-15+i, bit(i))
	}
	koy(8, n-8, true)

	i := 0
	for sag := n - 1; sag >= 1; sag -= 2 {
		if sag == 6 {
			sag = 5
		}
		for v := 0; v < n; v++ {
			for j := 0; j < 2; j++ {
				x, y := sag-j, v
				if (sag+1)&2 == 0 {
					y = n - 1 - v
				}
				if sabit[y][x] {
					continue
				}
				if i < len(d)*8 {
					m[y][x] = d[i/8]>>(7-i%8)&1 == 1
					i++
				}
				m[y][x] = m[y][x] != ((x+y)%2 == 0)
			}
		}
	}
	var p strings.Builder
	for y := range m {
		for x := range m[y] {
			if m[y][x] {
				fmt.Fprintf(&p, "M%d,%dh1v1h-1z", x+4, y+4)
			}
		}
	}
	return fmt.Sprintf(`<svg viewBox="0 0 %d %d" shape-rendering="crispEdges" role="img" aria-label="QR kod"><rect width="100%%" height="100%%" fill="#fff"/><path d="%s"/></svg>`, n+8, n+8, p.String())
}
