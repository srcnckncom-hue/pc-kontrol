# Uzaktan Kumanda

Telefondan Windows bilgisayarı kontrol et: tek tuşla site aç, videoyu durdur, fare ve klavye olarak kullan.

## Kurulum

**Bilgisayar (Windows 10/11, 64 bit)**

1. `UzaktanKumanda.exe` dosyasını kalıcı bir klasöre koy ve çalıştır. Windows "bilinmeyen yayıncı" uyarısı gösterebilir, çünkü program ücretli bir sertifikayla imzalı değil.
2. Güvenlik duvarı sorarsa **özel ağlar** için izin ver.
3. Açılan penceredeki eşleştirme kodunu not al. Program saatin yanındaki simgede çalışır; kodu tekrar görmek, otomatik başlatmak veya kodu değiştirmek için simgeye tıkla.

**Telefon (Android 8 ve üstü)**

1. `UzaktanKumanda.apk` dosyasını telefona aktar, aç ve bilinmeyen kaynaktan kuruluma izin ver.
2. Telefon bilgisayarla aynı Wi-Fi ağındayken uygulamayı aç. Listeden bilgisayarını seç, kodu yaz, **Bağlan**'a dokun.

## Kullanım

| Yer | Ne yapar |
|---|---|
| Alttaki çubuk | Her ekranda: geri sar, oynat/durdur, ileri sar, sesi kapat, ses - / + |
| Telefonun ses tuşları | Bağlıyken bilgisayarın sesini değiştirir |
| Siteler | Dokununca bilgisayarda açar. `+` ile eklenir, uzun basınca düzenlenir veya silinir |
| Fare | Dokun: sol tık. İki parmakla dokun: sağ tık. İki parmakla sürükle: kaydır. Çift dokun ve sürükle: taşı/seç |
| Klavye | Türkçe karakter ve emoji dahil metin yazar |
| Bilgisayar | Pencereler, parça değiştirme, kilit, uyku, kapatma |

## Bağlanmıyorsa

- Bilgisayar listede çıkmıyorsa IP adresini elle yaz (simgeye tıkla, "Kodu ve IP adresini göster").
- Windows'ta ağ "Genel" olarak ayarlıysa güvenlik duvarı bağlantıyı engeller. Ayarlar > Ağ ve İnternet > bağlantının özellikleri > **Özel ağ** seç.
- Misafir Wi-Fi ağları cihazların birbirini görmesini çoğu zaman engeller.

## Sınırlar

- Yönetici olarak çalışan pencereler, Windows'un onay ekranı ve kilit ekranı kontrol edilemez.
- Uyuyan veya kapalı bilgisayar telefondan açılamaz.
- Ev dışından kullanmak için modemde port **açma**. Bunun yerine iki cihaza da Tailscale gibi bir VPN kur ve uygulamaya bilgisayarın VPN adresini yaz.

## Güvenlik

Eşleştirme kodunu bilen kişi bilgisayarı kontrol edebilir; kodu paylaşma. Bağlantı, koddan türetilen anahtarla AES-256-GCM ile şifrelenir; kod ağ üzerinden gönderilmez. Site açma komutu yalnızca `http`/`https` adreslerini kabul eder.

## Geliştirme

- `pc/`: Windows programı (Go, dış kütüphane yok)
- `android/`: Android uygulaması (Java, dış kütüphane yok), `android/derle.sh` ile derlenir
- `main` dalına her gönderimde GitHub Actions ikisini de derler (Actions > son çalışma > Artifacts). `v1.0.1` gibi bir etiket Releases sayfasında sürüm yayınlar.
- Güncellemelerin eski APK'nın üzerine kurulabilmesi için depoya `IMZA_B64` ve `IMZA_SIFRE` gizli değerleri eklenmeli. Eklenmezse her derleme farklı imzalanır ve önce eski uygulamayı kaldırmak gerekir.
- `pc/winres` değişirse: `cd pc && x86_64-w64-mingw32-windres -O coff -i winres/uygulama.rc -o kaynak_windows_amd64.syso`
