# Uzaktan Kumanda

Telefondan Windows bilgisayarı kontrol et: tek tuşla site aç, videoyu durdur, fare ve klavye olarak kullan.

## Kurulum

**Bilgisayar (Windows 10/11, 64 bit)**

1. `UzaktanKumanda.exe` dosyasını kalıcı bir klasöre koy ve çalıştır. Windows "bilinmeyen yayıncı" uyarısı gösterebilir, çünkü program ücretli bir sertifikayla imzalı değil.
2. Güvenlik duvarı sorarsa **özel ağlar** için izin ver.
3. Tarayıcıda QR kodu ve eşleştirme kodunu gösteren bir sayfa açılır. Tekrar görmek için saatin yanındaki simgeye tıklayıp **Telefonu bağla**'yı seç. Otomatik başlatma ve kod değiştirme de oradadır.

**Telefon: web sayfası (iPhone ve Android, kurulum gerekmez)**

1. Telefon aynı Wi-Fi ağındayken QR kodu okut. iPhone'da Safari'yi kullan.
2. Paylaş düğmesinden (Android'de tarayıcı menüsünden) **Ana Ekrana Ekle**'yi seç.
3. Ana ekrandaki **Kumanda** simgesini aç ve kodu yaz. Kod bir kez sorulur.

Modem bilgisayara yeni bir IP adresi verirse ana ekrandaki simge açılmaz. Bunu önlemek için modem ayarlarından bilgisayara sabit IP ayır (DHCP rezervasyonu).

**Telefon: Android uygulaması (Android 8 ve üstü)**

`UzaktanKumanda.apk` dosyasını kur, listeden bilgisayarını seç ve kodu yaz. Web sayfasından farkı: telefonun ses tuşları bilgisayarın sesini değiştirir ve IP adresi değişince bilgisayarı kendisi bulur.

## Kullanım

| Yer | Ne yapar |
|---|---|
| Alttaki çubuk | Her ekranda: geri sar, oynat/durdur, ileri sar, sesi kapat, ses - / + |
| Telefonun ses tuşları (yalnızca Android uygulaması) | Bağlıyken bilgisayarın sesini değiştirir |
| Siteler | Dokununca bilgisayarda açar. `+` ile eklenir, uzun basınca düzenlenir veya silinir |
| Fare | Dokun: sol tık. İki parmakla dokun: sağ tık. İki parmakla sürükle: kaydır. Çift dokun ve sürükle: taşı/seç |
| Klavye | Türkçe karakter ve emoji dahil metin yazar |
| Bilgisayar | Pencereler, parça değiştirme, kilit, uyku, kapatma |

## Bağlanmıyorsa

- Uygulamada bilgisayar listede çıkmıyorsa IP adresini elle yaz (simgeye tıkla, "Telefonu bağla").
- Windows'ta ağ "Genel" olarak ayarlıysa güvenlik duvarı bağlantıyı engeller. Ayarlar > Ağ ve İnternet > bağlantının özellikleri > **Özel ağ** seç.
- Misafir Wi-Fi ağları cihazların birbirini görmesini çoğu zaman engeller.

## Sınırlar

- Yönetici olarak çalışan pencereler, Windows'un onay ekranı ve kilit ekranı kontrol edilemez.
- Uyuyan veya kapalı bilgisayar telefondan açılamaz.
- Ev dışından kullanmak için modemde port **açma**. Bunun yerine iki cihaza da Tailscale gibi bir VPN kur ve uygulamaya bilgisayarın VPN adresini yaz.

## Güvenlik

Eşleştirme kodunu bilen kişi bilgisayarı kontrol edebilir; kodu paylaşma. Bağlantı, koddan türetilen anahtarla AES-256-GCM ile şifrelenir; kod ağ üzerinden gönderilmez. Web sayfası da aynı şifrelemeyi kullanır, ancak sayfanın kendisi `http` ile açılır; bu yüzden yalnızca güvendiğin ağda kullan. Site açma komutu yalnızca `http`/`https` adreslerini kabul eder.

## Geliştirme

- `pc/`: Windows programı (Go, dış kütüphane yok), telefon sayfası `pc/web/` içinde
- `android/`: Android uygulaması (Java, dış kütüphane yok), `android/derle.sh` ile derlenir
- `main` dalına her gönderimde GitHub Actions ikisini de derler (Actions > son çalışma > Artifacts). `v1.0.1` gibi bir etiket Releases sayfasında sürüm yayınlar.
- Güncellemelerin eski APK'nın üzerine kurulabilmesi için depoya `IMZA_B64` ve `IMZA_SIFRE` gizli değerleri eklenmeli. Eklenmezse her derleme farklı imzalanır ve önce eski uygulamayı kaldırmak gerekir.
- `pc/winres` değişirse: `cd pc && x86_64-w64-mingw32-windres -O coff -i winres/uygulama.rc -o kaynak_windows_amd64.syso`
