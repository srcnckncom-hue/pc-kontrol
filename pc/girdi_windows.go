package main

import (
	"log"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"time"
	"unicode/utf16"
	"unsafe"
)

var (
	powrprof      = syscall.NewLazyDLL("powrprof.dll")
	pSendInput    = user32.NewProc("SendInput")
	pLock         = user32.NewProc("LockWorkStation")
	pAllowFg      = user32.NewProc("AllowSetForegroundWindow")
	ole32         = syscall.NewLazyDLL("ole32.dll")
	pCoInit       = ole32.NewProc("CoInitializeEx")
	pCoUninit     = ole32.NewProc("CoUninitialize")
	pShellExecute = shell32.NewProc("ShellExecuteW")
	pLookupPriv   = advapi32.NewProc("LookupPrivilegeValueW")
	pAdjustPriv   = advapi32.NewProc("AdjustTokenPrivileges")
	pSetSuspend   = powrprof.NewProc("SetSuspendState")
)

// Win32 INPUT yapısının 64 bit düzeni (40 bayt).
type fareGirdi struct {
	tur   uint32
	_     uint32
	dx    int32
	dy    int32
	veri  uint32
	bayrk uint32
	zaman uint32
	_     uint32
	ek    uintptr
}
type tusGirdi struct {
	tur   uint32
	_     uint32
	vk    uint16
	scan  uint16
	bayrk uint32
	zaman uint32
	_     uint32
	ek    uintptr
	_     [8]byte
}

const (
	tusYukari  = 0x2
	tusUnicode = 0x4
	tusUzun    = 0x1
)

var tuslar = map[string]uint16{
	"ctrl": 0x11, "alt": 0x12, "shift": 0x10, "win": 0x5B,
	"enter": 0x0D, "esc": 0x1B, "tab": 0x09, "back": 0x08, "space": 0x20, "del": 0x2E,
	"home": 0x24, "end": 0x23, "pgup": 0x21, "pgdn": 0x22,
	"left": 0x25, "up": 0x26, "right": 0x27, "down": 0x28,
	"mute": 0xAD, "voldown": 0xAE, "volup": 0xAF,
	"next": 0xB0, "prev": 0xB1, "stop": 0xB2, "play": 0xB3,
	"f4": 0x73, "f5": 0x74, "f11": 0x7A,
}
var uzunTus = map[uint16]bool{0x5B: true, 0x2E: true, 0x24: true, 0x23: true, 0x21: true, 0x22: true,
	0x25: true, 0x26: true, 0x27: true, 0x28: true, 0xAD: true, 0xAE: true, 0xAF: true,
	0xB0: true, 0xB1: true, 0xB2: true, 0xB3: true}

func vkBul(ad string) (uint16, bool) {
	if v, ok := tuslar[ad]; ok {
		return v, true
	}
	if len(ad) == 1 && (ad[0] >= 'a' && ad[0] <= 'z' || ad[0] >= '0' && ad[0] <= '9') {
		return uint16(strings.ToUpper(ad)[0]), true
	}
	return 0, false
}

type windowsGirdi struct {
	mu     sync.Mutex
	basili map[string]bool
}

func tus(vk uint16, yukari bool) tusGirdi {
	t := tusGirdi{tur: 1, vk: vk}
	if uzunTus[vk] {
		t.bayrk |= tusUzun
	}
	if yukari {
		t.bayrk |= tusYukari
	}
	return t
}

func tusGonder(g []tusGirdi) {
	if len(g) == 0 {
		return
	}
	n, _, err := pSendInput.Call(uintptr(len(g)), uintptr(unsafe.Pointer(&g[0])), unsafe.Sizeof(g[0]))
	if int(n) != len(g) {
		log.Println("tuş gönderilemedi:", err)
	}
}

func fareGonder(g ...fareGirdi) {
	n, _, err := pSendInput.Call(uintptr(len(g)), uintptr(unsafe.Pointer(&g[0])), unsafe.Sizeof(g[0]))
	if int(n) != len(g) {
		log.Println("fare gönderilemedi:", err)
	}
}

// kombinasyon: "ctrl+shift+tab" gibi
func kombinasyon(s string) {
	var vks []uint16
	for _, p := range strings.Split(s, "+") {
		vk, ok := vkBul(p)
		if !ok || len(vks) >= 5 {
			return
		}
		vks = append(vks, vk)
	}
	var g []tusGirdi
	for _, vk := range vks {
		g = append(g, tus(vk, false))
	}
	for i := len(vks) - 1; i >= 0; i-- {
		g = append(g, tus(vks[i], true))
	}
	tusGonder(g)
}

func yaziYaz(s string) {
	s = strings.ReplaceAll(s, "\r\n", "\n")
	var g []tusGirdi
	for _, r := range s {
		switch r {
		case '\n':
			g = append(g, tus(0x0D, false), tus(0x0D, true))
		case '\t':
			g = append(g, tus(0x09, false), tus(0x09, true))
		default:
			for _, u := range utf16.Encode([]rune{r}) {
				g = append(g, tusGirdi{tur: 1, scan: u, bayrk: tusUnicode},
					tusGirdi{tur: 1, scan: u, bayrk: tusUnicode | tusYukari})
			}
		}
		if len(g) > 60 {
			tusGonder(g)
			g = g[:0]
			time.Sleep(5 * time.Millisecond)
		}
	}
	tusGonder(g)
}

var fareTus = map[string][2]uint32{"sol": {0x2, 0x4}, "sag": {0x8, 0x10}, "orta": {0x20, 0x40}}

func (w *windowsGirdi) fareTusu(b, a string) {
	f, ok := fareTus[b]
	if !ok {
		return
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	switch a {
	case "bas":
		w.basili[b] = true
		fareGonder(fareGirdi{bayrk: f[0]})
	case "birak":
		delete(w.basili, b)
		fareGonder(fareGirdi{bayrk: f[1]})
	case "tik":
		fareGonder(fareGirdi{bayrk: f[0]}, fareGirdi{bayrk: f[1]})
	}
}

func (w *windowsGirdi) birak() {
	w.mu.Lock()
	defer w.mu.Unlock()
	for b := range w.basili {
		fareGonder(fareGirdi{bayrk: fareTus[b][1]})
		delete(w.basili, b)
	}
}

func adresAc(ham string) {
	u, ok := guvenliAdres(ham)
	if !ok {
		return
	}
	// Windows arka plandaki programların pencereyi öne getirmesini engeller.
	// Kısa bir Alt basışı bu izni verir; aradaki boş tuş (0xE8) menünün açılmasını önler.
	tusGonder([]tusGirdi{tus(0x12, false), tus(0xE8, false), tus(0xE8, true), tus(0x12, true)})
	pAllowFg.Call(0xFFFFFFFF)
	go func() {
		runtime.LockOSThread()
		defer runtime.UnlockOSThread()
		if r, _, _ := pCoInit.Call(0, 0x2|0x4); int32(r) >= 0 {
			defer pCoUninit.Call()
		}
		p, err := syscall.UTF16PtrFromString(u)
		if err != nil {
			return
		}
		if r, _, err := pShellExecute.Call(0, u16("open"), uintptr(unsafe.Pointer(p)), 0, 0, 1); r <= 32 {
			log.Println("adres açılamadı:", err)
		}
	}()
}

// kapatmaYetkisi, uyku çağrısının istediği SeShutdownPrivilege yetkisini açar.
func kapatmaYetkisi() {
	surec, _ := syscall.GetCurrentProcess()
	var t syscall.Token
	if syscall.OpenProcessToken(surec, 0x20|0x8, &t) != nil {
		return
	}
	defer t.Close()
	var tp struct {
		adet  uint32
		dusuk uint32
		yuk   int32
		nit   uint32
	}
	tp.adet, tp.nit = 1, 2
	if r, _, _ := pLookupPriv.Call(0, u16("SeShutdownPrivilege"), uintptr(unsafe.Pointer(&tp.dusuk))); r != 0 {
		pAdjustPriv.Call(uintptr(t), 0, uintptr(unsafe.Pointer(&tp)), 0, 0, 0)
	}
}

func shutdownCalistir(arg ...string) {
	c := exec.Command(filepath.Join(os.Getenv("SystemRoot"), "System32", "shutdown.exe"), arg...)
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	if err := c.Run(); err != nil {
		log.Println("shutdown:", err)
	}
}

func sinirla(v, en int) int { return max(-en, min(en, v)) }

func (w *windowsGirdi) uygula(k komut) {
	switch k.T {
	case "fare":
		fareGonder(fareGirdi{dx: int32(sinirla(k.X, 5000)), dy: int32(sinirla(k.Y, 5000)), bayrk: 0x1})
	case "teker":
		fareGonder(fareGirdi{veri: uint32(int32(sinirla(k.Y, 5000))), bayrk: 0x800})
	case "dugme":
		w.fareTusu(k.B, k.A)
	case "tus":
		kombinasyon(k.K)
	case "yazi":
		yaziYaz(k.S)
	case "ac":
		adresAc(k.U)
	case "pc":
		switch k.A {
		case "kilitle":
			pLock.Call()
		case "uyku":
			go func() { // önce telefona yanıt gidebilsin
				time.Sleep(500 * time.Millisecond)
				kapatmaYetkisi()
				pSetSuspend.Call(0, 0, 0)
			}()
		case "kapat":
			go shutdownCalistir("/s", "/t", "30")
		case "iptal":
			go shutdownCalistir("/a")
		}
	}
}
