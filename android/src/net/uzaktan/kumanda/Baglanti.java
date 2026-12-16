package net.uzaktan.kumanda;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Bilgisayara şifreli bağlantı. Koparsa kendiliğinden yeniden bağlanır.
 * Android sınıfı kullanmaz; bu sayede masaüstü Java ile de sınanabilir.
 */
final class Baglanti {
    static final int KAPI = 48650;
    static final int BAGLANIYOR = 0, BAGLI = 1, KOD_YANLIS = 2, ULASILAMIYOR = 3;

    interface Dinleyici {
        /** Ağ iş parçacığından çağrılır. */
        void durum(Baglanti kim, int durum, String ad, String adres);
    }

    private static final Pattern AD = Pattern.compile("\"ad\":\"([^\"\\\\]{1,64})\"");

    private volatile String adres;
    private final String bilinenAd;
    private final byte[] ana;
    private final Dinleyici dinleyici;
    private volatile boolean dur;
    private volatile Socket soket;

    private final Object kilit = new Object();
    private final ArrayDeque<String> sira = new ArrayDeque<String>();
    private float fx, fy, teker;
    private boolean bagli;

    Baglanti(String adres, String bilinenAd, byte[] anahtar, Dinleyici d) {
        this.adres = adres;
        this.bilinenAd = bilinenAd;
        this.ana = anahtar;
        this.dinleyici = d;
    }

    static String kodDuzelt(String kod) {
        return kod.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    /** Yavaştır (bilerek); arka planda çağrılmalı. */
    static byte[] anahtarTuret(String kod) throws Exception {
        PBEKeySpec s = new PBEKeySpec(kodDuzelt(kod).toCharArray(), "uzaktan-kumanda-v1".getBytes("UTF-8"), 200000, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).getEncoded();
    }

    void basla() {
        Thread t = new Thread(new Runnable() {
            @Override public void run() { dongu(); }
        }, "baglanti");
        t.setDaemon(true);
        t.start();
    }

    void kapat() {
        dur = true;
        soketKapat();
        synchronized (kilit) { bagli = false; kilit.notifyAll(); }
    }

    private void soketKapat() {
        final Socket s = soket;
        if (s == null) return;
        // Android ana iş parçacığında ağ işlemine izin vermez.
        new Thread(new Runnable() {
            @Override public void run() {
                try { s.close(); } catch (IOException e) { /* zaten kapalı */ }
            }
        }).start();
    }

    /** Komutu sıraya koyar; bağlı değilse false döner. */
    boolean gonder(String json) {
        synchronized (kilit) {
            if (!bagli) return false;
            hareketiSirayaKoy(); // tıklama, kendinden önceki hareketten sonra gitsin
            if (sira.size() < 500) sira.add(json);
            kilit.notifyAll();
            return true;
        }
    }

    void hareket(float dx, float dy) {
        synchronized (kilit) {
            if (!bagli) return;
            fx += dx; fy += dy;
            kilit.notifyAll();
        }
    }

    void kaydir(float birim) {
        synchronized (kilit) {
            if (!bagli) return;
            teker += birim;
            kilit.notifyAll();
        }
    }

    private void hareketiSirayaKoy() {
        int x = (int) fx, y = (int) fy, t = (int) teker;
        if (x != 0 || y != 0) {
            fx -= x; fy -= y;
            sira.add("{\"t\":\"fare\",\"x\":" + x + ",\"y\":" + y + "}");
        }
        if (Math.abs(t) >= 10) {
            teker -= t;
            sira.add("{\"t\":\"teker\",\"y\":" + t + "}");
        }
    }

    private void bildir(int durum, String ad) {
        if (!dur) dinleyici.durum(this, durum, ad, adres);
    }

    private void dongu() {
        int deneme = 0;
        while (!dur) {
            if (deneme == 0) bildir(BAGLANIYOR, null);
            int sonuc = birBaglanti();
            if (dur) return;
            if (sonuc == KOD_YANLIS) {
                bildir(KOD_YANLIS, null);
                return; // aynı kodla yeniden denemenin anlamı yok
            }
            if (sonuc == BAGLI) { deneme = 0; uyu(300); continue; }
            deneme++;
            bildir(ULASILAMIYOR, null);
            // Modem bilgisayara yeni bir IP vermiş olabilir: adından bul.
            if (bilinenAd != null) {
                for (Map.Entry<String, String> e : Kesif.bul(1200).entrySet()) {
                    if (e.getValue().equals(bilinenAd)) { adres = e.getKey(); break; }
                }
            }
            uyu(Math.min(5000, 500 * deneme));
        }
    }

    private void uyu(long ms) {
        synchronized (kilit) {
            if (dur) return;
            try { kilit.wait(ms); } catch (InterruptedException e) { dur = true; }
        }
    }

    private static byte[] nonce(int yon, long sayac) {
        return ByteBuffer.allocate(12).put((byte) yon).put(new byte[3]).putLong(sayac).array();
    }

    /** BAGLI: bağlandı, sonra koptu. ULASILAMIYOR: hiç bağlanamadı. KOD_YANLIS: bilgisayar kodu reddetti. */
    private int birBaglanti() {
        Socket s = new Socket();
        soket = s;
        boolean yanit = false, dogrulandi = false;
        try {
            s.setTcpNoDelay(true);
            s.connect(new InetSocketAddress(adres, KAPI), 3000);
            s.setSoTimeout(5000);
            final OutputStream cik = s.getOutputStream();
            DataInputStream gir = new DataInputStream(s.getInputStream());

            byte[] bizim = new byte[16], onun = new byte[16];
            new SecureRandom().nextBytes(bizim);
            cik.write(ByteBuffer.allocate(20).put("UKM1".getBytes("UTF-8")).put(bizim).array());
            gir.readFully(onun);
            yanit = true;

            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(ana, "HmacSHA256"));
            m.update("oturum".getBytes("UTF-8"));
            m.update(bizim);
            m.update(onun);
            final SecretKeySpec oturum = new SecretKeySpec(m.doFinal(), "AES");

            final long[] yazilan = {0};
            cerceveYaz(cik, oturum, yazilan, "{\"t\":\"selam\"}");
            long okunan = 0;
            String ilk = cerceveOku(gir, oturum, okunan++);
            dogrulandi = true;
            Matcher ad = AD.matcher(ilk);

            synchronized (kilit) {
                sira.clear();
                fx = fy = teker = 0;
                bagli = !dur;
            }
            bildir(BAGLI, ad.find() ? ad.group(1) : "Bilgisayar");

            final Socket bu = s;
            Thread yazici = new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        yaz(cik, oturum, yazilan, bu);
                    } catch (Exception e) {
                        try { bu.close(); } catch (IOException yok) { /* kapalı */ }
                    }
                }
            }, "yazici");
            yazici.setDaemon(true);
            yazici.start();

            s.setSoTimeout(9000); // 3 sn'de bir ping'e yanıt gelir
            while (!dur) cerceveOku(gir, oturum, okunan++);
        } catch (java.io.EOFException e) {
            if (yanit && !dogrulandi) return KOD_YANLIS;
        } catch (java.net.SocketTimeoutException e) {
            // bilgisayar uyudu veya ağ koptu
        } catch (IOException e) {
            if (yanit && !dogrulandi) return KOD_YANLIS;
        } catch (Exception e) {
            if (yanit && !dogrulandi) return KOD_YANLIS;
        } finally {
            synchronized (kilit) { bagli = false; kilit.notifyAll(); }
            try { s.close(); } catch (IOException e) { /* kapalı */ }
        }
        return dogrulandi ? BAGLI : ULASILAMIYOR;
    }

    private void yaz(OutputStream cik, SecretKeySpec k, long[] sayac, Socket s) throws Exception {
        long sonPing = System.nanoTime();
        while (!dur && !s.isClosed()) {
            String j;
            boolean hareket = false;
            synchronized (kilit) {
                if (sira.isEmpty()) {
                    hareketiSirayaKoy();
                    hareket = !sira.isEmpty();
                }
                if (sira.isEmpty()) {
                    long kalan = 3000 - (System.nanoTime() - sonPing) / 1000000;
                    if (kalan > 0) {
                        if (!bagli) return;
                        kilit.wait(kalan);
                        continue;
                    }
                }
                j = sira.poll();
            }
            if (j == null || System.nanoTime() - sonPing > 3000000000L) {
                sonPing = System.nanoTime();
                cerceveYaz(cik, k, sayac, "{\"t\":\"ping\"}");
            }
            if (j != null) cerceveYaz(cik, k, sayac, j);
            if (hareket) Thread.sleep(7); // hareketleri ~120/sn'de topla
        }
    }

    private static void cerceveYaz(OutputStream cik, SecretKeySpec k, long[] sayac, String j) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, k, new GCMParameterSpec(128, nonce(1, sayac[0]++)));
        byte[] v = c.doFinal(j.getBytes("UTF-8"));
        cik.write(ByteBuffer.allocate(4 + v.length).putInt(v.length).put(v).array());
        cik.flush();
    }

    private static String cerceveOku(DataInputStream gir, SecretKeySpec k, long sayac) throws Exception {
        int n = gir.readInt();
        if (n < 16 || n > 65536) throw new IOException("boyut");
        byte[] v = new byte[n];
        gir.readFully(v);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, nonce(2, sayac)));
        return new String(c.doFinal(v), "UTF-8");
    }
}
