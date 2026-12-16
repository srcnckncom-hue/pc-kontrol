package main

// Saatin yanındaki simge, menü ve ileti kutuları: doğrudan Win32.

import (
	"errors"
	"runtime"
	"sync"
	"syscall"
	"unsafe"
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	shell32  = syscall.NewLazyDLL("shell32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")
	advapi32 = syscall.NewLazyDLL("advapi32.dll")

	pMessageBox       = user32.NewProc("MessageBoxW")
	pRegisterClass    = user32.NewProc("RegisterClassExW")
	pCreateWindow     = user32.NewProc("CreateWindowExW")
	pDestroyWindow    = user32.NewProc("DestroyWindow")
	pDefWindowProc    = user32.NewProc("DefWindowProcW")
	pGetMessage       = user32.NewProc("GetMessageW")
	pTranslateMessage = user32.NewProc("TranslateMessage")
	pDispatchMessage  = user32.NewProc("DispatchMessageW")
	pPostQuit         = user32.NewProc("PostQuitMessage")
	pPostMessage      = user32.NewProc("PostMessageW")
	pRegisterMessage  = user32.NewProc("RegisterWindowMessageW")
	pLoadIcon         = user32.NewProc("LoadIconW")
	pCreateMenu       = user32.NewProc("CreatePopupMenu")
	pAppendMenu       = user32.NewProc("AppendMenuW")
	pTrackMenu        = user32.NewProc("TrackPopupMenu")
	pDestroyMenu      = user32.NewProc("DestroyMenu")
	pSetForeground    = user32.NewProc("SetForegroundWindow")
	pGetCursorPos     = user32.NewProc("GetCursorPos")
	pNotifyIcon       = shell32.NewProc("Shell_NotifyIconW")
	pGetModule        = kernel32.NewProc("GetModuleHandleW")
)

const (
	wmKomutTepsi = 0x8001 // WM_APP+1
	wmIpucu      = 0x8002
	wmDestroy    = 0x0002
	wmClose      = 0x0010
	wmSagBirak   = 0x0205
	wmSolBirak   = 0x0202
	mbEvetHayir  = 0x4
	mbUyari      = 0x30
	mbBilgi      = 0x40
	mbSoru       = 0x20
	idEvet       = 6
)

var sabitler sync.Map

// u16 yalnızca sabit metinler içindir; bellek temizleyicisi silmesin diye saklanır.
func u16(s string) uintptr {
	p, _ := syscall.UTF16PtrFromString(s)
	v, _ := sabitler.LoadOrStore(s, p)
	return uintptr(unsafe.Pointer(v.(*uint16)))
}

func mesaj(m string, tur uintptr) int {
	pm, _ := syscall.UTF16PtrFromString(m)
	pt, _ := syscall.UTF16PtrFromString(baslik)
	r, _, _ := pMessageBox.Call(0, uintptr(unsafe.Pointer(pm)), uintptr(unsafe.Pointer(pt)), tur|0x10000)
	return int(r)
}

type wndClass struct {
	boy, stil                uint32
	proc                     uintptr
	ek1, ek2                 int32
	inst, ikon, imlec, firca uintptr
	menu, ad                 *uint16
	kucukIkon                uintptr
}
type nokta struct{ x, y int32 }
type msgYapi struct {
	hwnd   uintptr
	mesaj  uint32
	wp, lp uintptr
	zaman  uint32
	pt     nokta
	ozel   uint32
}
type notifyIcon struct {
	boy         uint32
	hwnd        uintptr
	id          uint32
	bayrak      uint32
	geriMesaj   uint32
	ikon        uintptr
	ipucu       [128]uint16
	durum       uint32
	durumMaske  uint32
	bilgi       [256]uint16
	surum       uint32
	bilgiBaslik [64]uint16
	bilgiBayrak uint32
	guid        [16]byte
	balonIkon   uintptr
}

type menuOge struct {
	ad     string // boşsa ayırıcı
	isaret bool
	is     func()
}

type tepsi struct {
	hwnd  uintptr
	nid   notifyIcon
	menu  func() []menuOge
	ipucu func() string
}

func (t *tepsi) simge(islem uintptr) {
	t.nid.ipucu = [128]uint16{}
	m, _ := syscall.UTF16FromString(t.ipucu())
	copy(t.nid.ipucu[:127], m)
	pNotifyIcon.Call(islem, uintptr(unsafe.Pointer(&t.nid)))
}

// guncelle herhangi bir iş parçacığından çağrılabilir.
func (t *tepsi) guncelle() {
	if t.hwnd != 0 {
		pPostMessage.Call(t.hwnd, wmIpucu, 0, 0)
	}
}

func (t *tepsi) menuAc() {
	h, _, _ := pCreateMenu.Call()
	defer pDestroyMenu.Call(h)
	ogeler := t.menu()
	for i, o := range ogeler {
		if o.ad == "" {
			pAppendMenu.Call(h, 0x800, 0, 0)
			continue
		}
		var b uintptr
		if o.isaret {
			b = 0x8
		}
		p, _ := syscall.UTF16PtrFromString(o.ad)
		pAppendMenu.Call(h, b, uintptr(i+1), uintptr(unsafe.Pointer(p)))
	}
	var pt nokta
	pGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
	pSetForeground.Call(t.hwnd) // menünün dışına tıklanınca kapanması için gerekli
	r, _, _ := pTrackMenu.Call(h, 0x100|0x2, uintptr(pt.x), uintptr(pt.y), 0, t.hwnd, 0)
	pPostMessage.Call(t.hwnd, 0, 0, 0)
	if r > 0 && int(r) <= len(ogeler) {
		ogeler[r-1].is()
	}
}

// calistir simgeyi ekler ve program kapanana kadar ileti döngüsünü yürütür.
func (t *tepsi) calistir(hazir func()) error {
	runtime.LockOSThread()
	inst, _, _ := pGetModule.Call(0)
	ikon, _, _ := pLoadIcon.Call(inst, 1)
	yenidenMsg, _, _ := pRegisterMessage.Call(u16("TaskbarCreated"))
	ad, _ := syscall.UTF16PtrFromString("UzaktanKumandaPencere")
	wc := wndClass{inst: inst, ikon: ikon, ad: ad}
	wc.boy = uint32(unsafe.Sizeof(wc))
	wc.proc = syscall.NewCallback(func(h, m, wp, lp uintptr) uintptr {
		switch m {
		case wmKomutTepsi:
			if lp == wmSagBirak || lp == wmSolBirak {
				t.menuAc()
			}
			return 0
		case wmIpucu:
			t.simge(1)
			return 0
		case wmClose:
			pDestroyWindow.Call(h)
			return 0
		case wmDestroy:
			t.simge(2)
			pPostQuit.Call(0)
			return 0
		case yenidenMsg: // Gezgin yeniden başladı; simgeyi geri koy
			t.simge(0)
			return 0
		}
		r, _, _ := pDefWindowProc.Call(h, m, wp, lp)
		return r
	})
	if r, _, err := pRegisterClass.Call(uintptr(unsafe.Pointer(&wc))); r == 0 {
		return err
	}
	h, _, err := pCreateWindow.Call(0, uintptr(unsafe.Pointer(ad)), u16(baslik), 0, 0, 0, 0, 0, 0, 0, inst, 0)
	if h == 0 {
		return err
	}
	t.hwnd = h
	t.nid = notifyIcon{hwnd: h, id: 1, bayrak: 1 | 2 | 4, geriMesaj: wmKomutTepsi, ikon: ikon}
	t.nid.boy = uint32(unsafe.Sizeof(t.nid))
	t.simge(0)
	hazir()
	var m msgYapi
	for {
		r, _, err := pGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) == 0 {
			return nil
		}
		if int32(r) < 0 {
			return err
		}
		pTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		pDispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
	}
}

func (t *tepsi) kapat() { pPostMessage.Call(t.hwnd, wmClose, 0, 0) }

// --- "Windows açılınca başlat" kaydı ---

var (
	pRegSet = advapi32.NewProc("RegSetKeyValueW")
	pRegGet = advapi32.NewProc("RegGetValueW")
	pRegDel = advapi32.NewProc("RegDeleteKeyValueW")
)

const (
	hkcu       = uintptr(syscall.HKEY_CURRENT_USER)
	runAnahtar = `Software\Microsoft\Windows\CurrentVersion\Run`
	runAd      = "UzaktanKumanda"
)

func kayitOku() string {
	b := make([]uint16, 1024)
	n := uint32(len(b) * 2)
	r, _, _ := pRegGet.Call(hkcu, u16(runAnahtar), u16(runAd), 0x2, 0, uintptr(unsafe.Pointer(&b[0])), uintptr(unsafe.Pointer(&n)))
	if r != 0 {
		return ""
	}
	return syscall.UTF16ToString(b)
}

func kayitYaz(v string) error {
	if v == "" {
		if r, _, _ := pRegDel.Call(hkcu, u16(runAnahtar), u16(runAd)); r != 0 && r != 2 {
			return syscall.Errno(r)
		}
		return nil
	}
	b, err := syscall.UTF16FromString(v)
	if err != nil {
		return errors.New("geçersiz yol")
	}
	if r, _, _ := pRegSet.Call(hkcu, u16(runAnahtar), u16(runAd), 1, uintptr(unsafe.Pointer(&b[0])), uintptr(len(b)*2)); r != 0 {
		return syscall.Errno(r)
	}
	return nil
}
