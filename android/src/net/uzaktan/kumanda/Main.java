package net.uzaktan.kumanda;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.Map;

public final class Main extends Activity implements Baglanti.Dinleyici, Yuzey.Olay {
    private static final int ZEMIN = 0xFF121417, YUZEY = 0xFF1E2227, YUZEY2 = 0xFF2A3037,
            YAZI = 0xFFECEAE4, SOLUK = 0xFF9BA3AD, VURGU = 0xFFFFB23E, YESIL = 0xFF6BCB8B, KIRMIZI = 0xFFF0806A;
    private static final int[] RENK = {0xFF5B8DEF, 0xFFE0705C, 0xFF4FB286, 0xFFB57EDC, 0xFFD9A441, 0xFF4BA9C8};
    private static final String VARSAYILAN =
            "[{\"ad\":\"R10\",\"u\":\"https://www.r10.net\"},{\"ad\":\"YouTube\",\"u\":\"https://www.youtube.com\"},"
          + "{\"ad\":\"Google\",\"u\":\"https://www.google.com\"}]";

    private final Handler ana = new Handler(Looper.getMainLooper());
    private SharedPreferences kayit;
    private Baglanti baglanti;
    private boolean onde, bagli;
    private AlertDialog ayarPenceresi;

    private View nokta;
    private TextView baslik, altBaslik;
    private LinearLayout siteler;
    private final View[] sayfalar = new View[4];
    private final LinearLayout[] sekmeler = new LinearLayout[4];
    private Yuzey yuzey;

    /** Dokunuşta hafif titreşim veren tıklama. */
    private abstract static class Tik implements View.OnClickListener {
        @Override public final void onClick(View v) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            tikla();
        }
        abstract void tikla();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        kayit = getSharedPreferences("ayar", MODE_PRIVATE);
        setContentView(kur());
        sekmeSec(0);
        if (!ayarli()) ayarAc();
    }

    @Override protected void onStart() {
        super.onStart();
        onde = true;
        baglan();
    }

    @Override protected void onStop() {
        super.onStop();
        onde = false;
        kes();
    }

    // ---------------------------------------------------------------- bağlantı

    private boolean ayarli() {
        return kayit.contains("anahtar") && kayit.contains("adres");
    }

    private void kes() {
        if (baglanti != null) baglanti.kapat();
        baglanti = null;
        bagli = false;
    }

    private void baglan() {
        kes();
        if (!onde) return;
        if (!ayarli()) {
            durumGoster("Bilgisayar eklenmedi", "Eklemek için dokun", SOLUK);
            return;
        }
        baglanti = new Baglanti(kayit.getString("adres", ""), kayit.getString("ad", null),
                onalti(kayit.getString("anahtar", "")), this);
        baglanti.basla();
    }

    @Override public void durum(final Baglanti kim, final int durum, final String ad, final String adres) {
        ana.post(new Runnable() {
            @Override public void run() {
                if (kim != baglanti) return; // eski bağlantıdan kalan haber
                String bilinen = kayit.getString("ad", "Bilgisayar");
                bagli = durum == Baglanti.BAGLI;
                switch (durum) {
                    case Baglanti.BAGLANIYOR:
                        durumGoster(bilinen, "Bağlanıyor…", VURGU);
                        break;
                    case Baglanti.BAGLI:
                        kayit.edit().putString("ad", ad).putString("adres", adres).apply();
                        durumGoster(ad, "Bağlı", YESIL);
                        break;
                    case Baglanti.KOD_YANLIS:
                        durumGoster(bilinen, "Kod kabul edilmedi. Düzeltmek için dokun", KIRMIZI);
                        break;
                    default:
                        durumGoster(bilinen, "Ulaşılamıyor, yeniden deneniyor", KIRMIZI);
                }
            }
        });
    }

    private void durumGoster(String ust, String alt, int renk) {
        baslik.setText(ust);
        altBaslik.setText(alt);
        nokta.setBackground(daire(renk));
    }

    private void gonder(String... ciftler) {
        JSONObject j = new JSONObject();
        try {
            for (int i = 0; i < ciftler.length; i += 2) j.put(ciftler[i], ciftler[i + 1]);
        } catch (JSONException e) {
            return;
        }
        if (baglanti == null || !baglanti.gonder(j.toString())) bildir("Bilgisayara bağlı değil");
    }

    private void tus(String k) { gonder("t", "tus", "k", k); }

    @Override public void hareket(float dx, float dy) { if (baglanti != null) baglanti.hareket(dx, dy); }
    @Override public void kaydir(float birim) { if (baglanti != null) baglanti.kaydir(birim); }
    @Override public void dugme(String d, String eylem) { gonder("t", "dugme", "b", d, "a", eylem); }

    /** Telefonun ses tuşları, bağlıyken bilgisayarın sesini değiştirir. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (bagli && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) tus(k == KeyEvent.KEYCODE_VOLUME_UP ? "volup" : "voldown");
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---------------------------------------------------------------- ekran

    private View kur() {
        LinearLayout kok = dikey();
        kok.setBackgroundColor(ZEMIN);
        kok.setFitsSystemWindows(true);

        LinearLayout ust = yatay();
        ust.setPadding(dp(20), dp(10), dp(8), dp(10));
        ust.setBackground(dokunma(ZEMIN, 0));
        ust.setOnClickListener(new Tik() { @Override void tikla() { ayarAc(); } });
        nokta = new View(this);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(dp(10), dp(10));
        np.rightMargin = dp(14);
        ust.addView(nokta, np);
        LinearLayout ad = dikey();
        baslik = yazi("", 18, YAZI);
        baslik.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        baslik.setSingleLine(true);
        baslik.setEllipsize(TextUtils.TruncateAt.END);
        altBaslik = yazi("", 13, SOLUK);
        ad.addView(baslik);
        ad.addView(altBaslik);
        ust.addView(ad, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView ayar = simge(R.drawable.i_ayar, SOLUK);
        ust.addView(ayar, new LinearLayout.LayoutParams(dp(48), dp(48)));
        kok.addView(ust);

        FrameLayout orta = new FrameLayout(this);
        sayfalar[0] = kaydirma(siteSayfasi());
        sayfalar[1] = fareSayfasi();
        sayfalar[2] = kaydirma(klavyeSayfasi());
        sayfalar[3] = kaydirma(pcSayfasi());
        for (View s : sayfalar) orta.addView(s, new FrameLayout.LayoutParams(-1, -1));
        kok.addView(orta, new LinearLayout.LayoutParams(-1, 0, 1));

        kok.addView(medyaCubugu());

        LinearLayout alt = yatay();
        alt.setPadding(dp(8), dp(4), dp(8), dp(6));
        int[] s = {R.drawable.i_site, R.drawable.i_fare, R.drawable.i_klavye, R.drawable.i_pc};
        String[] a = {"Siteler", "Fare", "Klavye", "Bilgisayar"};
        for (int i = 0; i < 4; i++) {
            final int no = i;
            LinearLayout t = dikey();
            t.setGravity(Gravity.CENTER);
            t.addView(simge(s[i], SOLUK), new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView y = yazi(a[i], 12, SOLUK);
            y.setGravity(Gravity.CENTER);
            y.setSingleLine(true);
            y.setPadding(0, dp(4), 0, 0);
            t.addView(y);
            t.setBackground(dokunma(ZEMIN, 14));
            t.setOnClickListener(new Tik() { @Override void tikla() { sekmeSec(no); } });
            sekmeler[i] = t;
            alt.addView(t, new LinearLayout.LayoutParams(0, dp(58), 1));
        }
        kok.addView(alt);
        return kok;
    }

    private void sekmeSec(int no) {
        for (int i = 0; i < 4; i++) {
            sayfalar[i].setVisibility(i == no ? View.VISIBLE : View.GONE);
            int r = i == no ? VURGU : SOLUK;
            ((ImageView) sekmeler[i].getChildAt(0)).setColorFilter(r);
            ((TextView) sekmeler[i].getChildAt(1)).setTextColor(r);
        }
        if (no != 2) klavyeyiGizle();
    }

    private View medyaCubugu() {
        LinearLayout c = yatay();
        c.setPadding(dp(12), dp(8), dp(12), dp(8));
        int[] s = {R.drawable.i_geri, R.drawable.i_oynat, R.drawable.i_ileri, R.drawable.i_sessiz, R.drawable.i_sesaz, R.drawable.i_sescok};
        String[] k = {"left", "play", "right", "mute", "voldown", "volup"};
        String[] a = {"Geri sar", "Oynat veya durdur", "İleri sar", "Sesi kapat", "Sesi azalt", "Sesi artır"};
        for (int i = 0; i < s.length; i++) {
            boolean ana = i == 1;
            final ImageView v = simge(s[i], ana ? ZEMIN : YAZI);
            v.setContentDescription(a[i]);
            v.setBackground(dokunma(ana ? VURGU : YUZEY, 18));
            if (ana || i == 3) {
                final String tus = k[i];
                v.setOnClickListener(new Tik() { @Override void tikla() { tus(tus); } });
            } else {
                tekrarla(v, k[i]);
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(60), ana ? 1.7f : 1f);
            p.setMargins(dp(3), 0, dp(3), 0);
            c.addView(v, p);
        }
        return c;
    }

    /** Basılı tutuldukça tuşu yineler. */
    private void tekrarla(final View v, final String k) {
        final Runnable r = new Runnable() {
            @Override public void run() {
                if (!bagli || !v.isPressed()) return;
                tus(k);
                ana.postDelayed(this, 110);
            }
        };
        v.setClickable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View w, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    w.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    tus(k);
                    ana.removeCallbacks(r);
                    ana.postDelayed(r, 450);
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    ana.removeCallbacks(r);
                }
                return false;
            }
        });
    }

    /** Kaydırılan sayfadaki tuşlar için: yalnızca uzun basınca yineler, kaydırırken tuş göndermez. */
    private void uzunBasincaTekrarla(final View v, final String k) {
        v.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View w) {
                new Runnable() {
                    @Override public void run() {
                        if (!bagli || !v.isPressed()) return;
                        tus(k);
                        ana.postDelayed(this, 60);
                    }
                }.run();
                return true;
            }
        });
    }

    // --- siteler

    private View siteSayfasi() {
        LinearLayout s = sayfa();
        final EditText ara = alan("Adres yaz veya Google'da ara", false);
        ara.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ara.setImeOptions(EditorInfo.IME_ACTION_GO);
        ara.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
                String m = ara.getText().toString().trim();
                if (m.isEmpty()) return true;
                ac(adresMi(m) ? tamAdres(m) : "https://www.google.com/search?q=" + kodla(m));
                ara.setText("");
                ara.clearFocus();
                klavyeyiGizle();
                return true;
            }
        });
        s.addView(ara, new LinearLayout.LayoutParams(-1, dp(52)));
        siteler = dikey();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        s.addView(siteler, p);
        siteleriCiz();
        s.addView(etiket("Tarayıcı"));
        s.addView(satir(new String[][]{{"Önceki sekme", "ctrl+shift+tab"}, {"Sonraki sekme", "ctrl+tab"}, {"Sekmeyi kapat", "ctrl+w"}}));
        s.addView(satir(new String[][]{{"Sayfada geri", "alt+left"}, {"Tam ekran video", "f"}, {"Pencere değiştir", "alt+tab"}}));
        return s;
    }

    private JSONArray siteListesi() {
        try {
            return new JSONArray(kayit.getString("siteler", VARSAYILAN));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void siteleriCiz() {
        siteler.removeAllViews();
        JSONArray l = siteListesi();
        LinearLayout sira = null;
        int n = l.length();
        for (int i = 0; i < (n / 3 + 1) * 3; i++) {
            if (i % 3 == 0) {
                sira = yatay();
                siteler.addView(sira, new LinearLayout.LayoutParams(-1, dp(112)));
            }
            View v;
            if (i < n) v = siteKutusu(l.optJSONObject(i), i);
            else if (i == n) v = kutu("+", "Site ekle", YUZEY2, SOLUK, new Tik() { @Override void tikla() { siteDuzenle(-1); } });
            else v = new View(this);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            sira.addView(v, p);
        }
    }

    private View siteKutusu(JSONObject o, final int no) {
        final String ad = o == null ? "?" : o.optString("ad", "?"), u = o == null ? "" : o.optString("u");
        View v = kutu(ad.isEmpty() ? "?" : ad.substring(0, ad.offsetByCodePoints(0, 1)), ad, RENK[no % RENK.length], 0xFFFFFFFF,
                new Tik() { @Override void tikla() { ac(u); } });
        v.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View w) { siteDuzenle(no); return true; }
        });
        return v;
    }

    private View kutu(String harf, String ad, int renk, int harfRenk, Tik t) {
        LinearLayout k = dikey();
        k.setGravity(Gravity.CENTER);
        k.setBackground(dokunma(YUZEY, 18));
        TextView h = yazi(harf, 20, harfRenk);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setGravity(Gravity.CENTER);
        h.setBackground(daire(renk));
        k.addView(h, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView a = yazi(ad, 14, YAZI);
        a.setSingleLine(true);
        a.setEllipsize(TextUtils.TruncateAt.END);
        a.setGravity(Gravity.CENTER);
        a.setPadding(dp(6), dp(8), dp(6), 0);
        k.addView(a);
        k.setOnClickListener(t);
        return k;
    }

    private void siteDuzenle(final int no) {
        final JSONArray l = siteListesi();
        JSONObject o = no >= 0 ? l.optJSONObject(no) : null;
        LinearLayout g = dikey();
        g.setPadding(dp(24), dp(12), dp(24), 0);
        final EditText ad = alan("Ad (ör. YouTube)", false), u = alan("Adres (ör. youtube.com)", false);
        ad.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        u.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (o != null) { ad.setText(o.optString("ad")); u.setText(o.optString("u")); }
        g.addView(u, aralik(52));
        g.addView(ad, aralik(52));
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(no < 0 ? "Site ekle" : "Siteyi düzenle").setView(g)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Kaydet", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String adres = u.getText().toString().trim(), isim = ad.getText().toString().trim();
                        if (!adresMi(adres)) { bildir("Adres geçersiz: " + adres); return; }
                        if (isim.isEmpty()) isim = adres.replaceFirst("^https?://", "").replaceFirst("^www\\.", "").replaceFirst("[/.].*$", "");
                        try {
                            l.put(no < 0 ? l.length() : no, new JSONObject().put("ad", isim).put("u", tamAdres(adres)));
                        } catch (JSONException e) { return; }
                        siteKaydet(l);
                    }
                });
        if (no >= 0) b.setNeutralButton("Sil", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { l.remove(no); siteKaydet(l); }
        });
        b.show();
    }

    private void siteKaydet(JSONArray l) {
        kayit.edit().putString("siteler", l.toString()).apply();
        siteleriCiz();
    }

    private void ac(String u) { gonder("t", "ac", "u", u); }

    private static boolean adresMi(String s) {
        return s.matches("(?i)https?://\\S+") || s.matches("[^\\s/:]+\\.[^\\s/:.]{2,}(:\\d+)?([/?#]\\S*)?")
                || s.matches("\\d+\\.\\d+\\.\\d+\\.\\d+(:\\d+)?(/\\S*)?");
    }

    private static String tamAdres(String s) { return s.matches("(?i)https?://.*") ? s : "https://" + s; }

    private static String kodla(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (java.io.UnsupportedEncodingException e) { return ""; }
    }

    // --- fare

    private View fareSayfasi() {
        LinearLayout s = dikey();
        s.setPadding(dp(16), dp(4), dp(16), dp(4));
        yuzey = new Yuzey(this, this);
        yuzey.hiz = kayit.getInt("hiz", 100) / 100f;
        yuzey.setText("Tek dokunuş: sol tık\nİki parmakla dokunuş: sağ tık\nİki parmakla sürükle: kaydır\nÇift dokun ve sürükle: taşı veya seç");
        yuzey.setTextColor(0xFF7C858F);
        yuzey.setTextSize(14);
        yuzey.setLineSpacing(dp(6), 1);
        yuzey.setGravity(Gravity.CENTER);
        yuzey.setBackground(zemin(YUZEY, 22));
        s.addView(yuzey, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout d = yatay();
        d.addView(fareDugmesi("Sol", "sol"), hucre(64));
        d.addView(fareDugmesi("Sağ", "sag"), hucre(64));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(6);
        s.addView(d, p);
        return s;
    }

    private View fareDugmesi(String ad, final String b) {
        TextView v = dugmeGorunum(ad, YUZEY2, YAZI);
        v.setClickable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View w, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    w.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    dugme(b, "bas");
                } else if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && bagli) {
                    dugme(b, "birak");
                }
                return false;
            }
        });
        return v;
    }

    // --- klavye

    private View klavyeSayfasi() {
        LinearLayout s = sayfa();
        final EditText y = alan("Bilgisayara yazılacak metin", true);
        y.setMinLines(3);
        y.setMaxLines(6);
        y.setGravity(Gravity.TOP);
        s.addView(y, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout d = yatay();
        TextView g = dugmeGorunum("Yaz", YUZEY2, YAZI), ge = dugmeGorunum("Yaz ve Enter", VURGU, ZEMIN);
        g.setOnClickListener(new Tik() { @Override void tikla() { yaziGonder(y, false); } });
        ge.setOnClickListener(new Tik() { @Override void tikla() { yaziGonder(y, true); } });
        d.addView(g, hucre(54));
        d.addView(ge, hucre(54));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(6);
        s.addView(d, p);
        s.addView(etiket("Tuşlar"));
        s.addView(satir(new String[][]{{"Esc", "esc"}, {"Tab", "tab"}, {"Sil", "back"}, {"Enter", "enter"}}));
        s.addView(satir(new String[][]{{"←", "left"}, {"↑", "up"}, {"↓", "down"}, {"→", "right"}}));
        s.addView(satir(new String[][]{{"Boşluk", "space"}, {"Sayfa ↑", "pgup"}, {"Sayfa ↓", "pgdn"}, {"Delete", "del"}}));
        s.addView(etiket("Düzenleme"));
        s.addView(satir(new String[][]{{"Tümünü seç", "ctrl+a"}, {"Kopyala", "ctrl+c"}, {"Yapıştır", "ctrl+v"}, {"Geri al", "ctrl+z"}}));
        return s;
    }

    private void yaziGonder(EditText y, boolean enter) {
        if (!bagli) { bildir("Bilgisayara bağlı değil"); return; }
        String m = y.getText().toString();
        for (int i = 0; i < m.length(); ) { // uzun metni parçala, emojiyi ortadan bölme
            int son = Math.min(m.length(), i + 1000);
            if (son < m.length() && Character.isHighSurrogate(m.charAt(son - 1))) son--;
            gonder("t", "yazi", "s", m.substring(i, son));
            i = son;
        }
        if (enter) tus("enter");
        y.setText("");
    }

    // --- bilgisayar

    private View pcSayfasi() {
        LinearLayout s = sayfa();
        s.addView(etiket("Pencereler"));
        s.addView(satir(new String[][]{{"Masaüstü", "win+d"}, {"Pencere değiştir", "alt+tab"}}));
        s.addView(satir(new String[][]{{"Başlat menüsü", "win"}, {"Pencereyi kapat", "alt+f4"}}));
        s.addView(etiket("Müzik ve liste"));
        s.addView(satir(new String[][]{{"Önceki parça", "prev"}, {"Sonraki parça", "next"}}));
        s.addView(etiket("Güç"));
        s.addView(guc("Ekranı kilitle", "kilitle", "Kilitlenen bilgisayar telefondan açılamaz; şifreyi bilgisayarın başında girmen gerekir."));
        s.addView(guc("Uykuya al", "uyku", "Uyuyan bilgisayar telefondan uyandırılamaz."));
        s.addView(guc("Bilgisayarı kapat", "kapat", "Bilgisayar 30 saniye sonra kapanır. Kaydedilmemiş işler kaybolabilir. Bu sürede vazgeçebilirsin."));
        TextView i = dugmeGorunum("Kapatmadan vazgeç", YUZEY, SOLUK);
        i.setOnClickListener(new Tik() { @Override void tikla() { gonder("t", "pc", "a", "iptal"); } });
        s.addView(i, aralik(56));
        return s;
    }

    private View guc(final String ad, final String eylem, final String uyari) {
        TextView v = dugmeGorunum(ad, YUZEY2, YAZI);
        v.setOnClickListener(new Tik() {
            @Override void tikla() {
                if (!bagli) { bildir("Bilgisayara bağlı değil"); return; }
                new AlertDialog.Builder(Main.this).setTitle(ad).setMessage(uyari).setNegativeButton("Vazgeç", null)
                        .setPositiveButton(ad, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { gonder("t", "pc", "a", eylem); }
                        }).show();
            }
        });
        v.setLayoutParams(aralik(56));
        return v;
    }

    // ---------------------------------------------------------------- ayarlar

    private void ayarAc() {
        if (ayarPenceresi != null && ayarPenceresi.isShowing()) return;
        final LinearLayout g = dikey();
        g.setPadding(dp(24), dp(8), dp(24), 0);
        final TextView bilgi = yazi("Bilgisayar aranıyor…", 14, SOLUK);
        g.addView(bilgi);
        final LinearLayout bulunan = dikey();
        g.addView(bulunan);
        final EditText ip = alan("IP adresi (ör. 192.168.1.20)", false);
        ip.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ip.setText(kayit.getString("adres", ""));
        final EditText kod = alan(kayit.contains("anahtar") ? "Yeni kod (değişmediyse boş bırak)" : "Eşleştirme kodu", false);
        kod.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        kod.setFilters(new InputFilter[]{new InputFilter.LengthFilter(14)});
        g.addView(ip, aralik(52));
        g.addView(kod, aralik(52));
        g.addView(etiket("Fare hızı"));
        final SeekBar hiz = new SeekBar(this);
        hiz.setMax(250);
        hiz.setProgress(kayit.getInt("hiz", 100) - 30);
        g.addView(hiz, new LinearLayout.LayoutParams(-1, dp(40)));
        ScrollView k = new ScrollView(this);
        k.addView(g);

        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Bilgisayara bağlan").setView(k)
                .setNegativeButton("Kapat", null).setPositiveButton("Bağlan", null).create();
        ayarPenceresi = d;
        d.show();
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new Tik() {
            @Override void tikla() {
                int h = hiz.getProgress() + 30;
                kayit.edit().putInt("hiz", h).apply();
                yuzey.hiz = h / 100f;
                final String adres = ip.getText().toString().trim();
                final String k = Baglanti.kodDuzelt(kod.getText().toString());
                if (adres.isEmpty()) { ip.setError("IP adresi gerekli"); return; }
                if (k.isEmpty() && kayit.contains("anahtar")) {
                    adresKaydet(adres, null);
                    d.dismiss();
                    return;
                }
                if (k.length() != 10) { kod.setError("Kod 10 karakter olmalı"); return; }
                d.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(false);
                new Thread(new Runnable() {
                    @Override public void run() {
                        String a = null;
                        try { a = onaltiYaz(Baglanti.anahtarTuret(k)); } catch (Exception e) { /* aşağıda bildirilir */ }
                        final String anahtar = a;
                        ana.post(new Runnable() {
                            @Override public void run() {
                                if (isDestroyed()) return;
                                if (anahtar == null) { bildir("Bu telefon gerekli şifrelemeyi desteklemiyor"); return; }
                                adresKaydet(adres, anahtar);
                                d.dismiss();
                            }
                        });
                    }
                }).start();
            }
        });
        new Thread(new Runnable() {
            @Override public void run() {
                final Map<String, String> l = Kesif.bul(2500);
                ana.post(new Runnable() {
                    @Override public void run() {
                        if (!d.isShowing()) return;
                        bilgi.setText(l.isEmpty()
                                ? "Bilgisayar kendiliğinden bulunamadı. Programın açık ve aynı Wi-Fi'de olduğunu kontrol et ya da IP adresini elle yaz."
                                : "Bulunan bilgisayara dokun, sonra kodu yaz:");
                        for (final Map.Entry<String, String> e : l.entrySet()) {
                            TextView t = dugmeGorunum(e.getValue() + "  ·  " + e.getKey(), YUZEY2, YAZI);
                            t.setOnClickListener(new Tik() {
                                @Override void tikla() { ip.setText(e.getKey()); kod.requestFocus(); }
                            });
                            bulunan.addView(t, aralik(48));
                        }
                        if (l.size() == 1 && ip.getText().length() == 0) ip.setText(l.keySet().iterator().next());
                    }
                });
            }
        }).start();
    }

    private void adresKaydet(String adres, String anahtar) {
        SharedPreferences.Editor e = kayit.edit();
        if (!adres.equals(kayit.getString("adres", null)) || anahtar != null) e.remove("ad");
        e.putString("adres", adres);
        if (anahtar != null) e.putString("anahtar", anahtar);
        e.apply();
        baglan();
    }

    private static String onaltiYaz(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }

    private static byte[] onalti(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    // ---------------------------------------------------------------- görünüm yardımcıları

    private int dp(float d) { return Math.round(d * getResources().getDisplayMetrics().density); }

    private LinearLayout dikey() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout yatay() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout sayfa() {
        LinearLayout l = dikey();
        l.setPadding(dp(16), dp(4), dp(16), dp(12));
        l.setFocusableInTouchMode(true); // ilk açılışta klavye kendiliğinden çıkmasın
        return l;
    }

    private ScrollView kaydirma(View v) {
        ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.addView(v);
        return s;
    }

    private TextView yazi(String m, float boy, int renk) {
        TextView t = new TextView(this);
        t.setText(m);
        t.setTextSize(boy);
        t.setTextColor(renk);
        return t;
    }

    private TextView etiket(String m) {
        TextView t = yazi(m, 13, SOLUK);
        t.setPadding(dp(4), dp(18), 0, dp(6));
        return t;
    }

    private EditText alan(String ipucu, boolean cok) {
        EditText e = new EditText(this);
        e.setHint(ipucu);
        e.setHintTextColor(0xFF7C858F);
        e.setTextColor(YAZI);
        e.setTextSize(16);
        e.setBackground(zemin(YUZEY2, 14));
        e.setPadding(dp(16), dp(cok ? 14 : 0), dp(16), dp(cok ? 14 : 0));
        if (cok) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    private TextView dugmeGorunum(String ad, int renk, int yaziRenk) {
        TextView t = yazi(ad, 15, yaziRenk);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setPadding(dp(6), 0, dp(6), 0);
        t.setBackground(dokunma(renk, 14));
        return t;
    }

    private View satir(String[][] d) {
        LinearLayout l = yatay();
        for (String[] x : d) {
            final String k = x[1];
            TextView t = dugmeGorunum(x[0], YUZEY, YAZI);
            if (d.length > 2) t.setTextSize(14);
            t.setOnClickListener(new Tik() { @Override void tikla() { tus(k); } });
            if ("back del left right up down pgup pgdn".contains(k)) uzunBasincaTekrarla(t, k);
            l.addView(t, hucre(54));
        }
        return l;
    }

    private LinearLayout.LayoutParams hucre(int boy) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(boy), 1);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        return p;
    }

    private LinearLayout.LayoutParams aralik(int boy) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(boy));
        p.setMargins(dp(3), dp(5), dp(3), dp(5));
        return p;
    }

    private ImageView simge(int kaynak, int renk) {
        ImageView i = new ImageView(this);
        i.setImageResource(kaynak);
        i.setColorFilter(renk);
        i.setScaleType(ImageView.ScaleType.CENTER);
        return i;
    }

    private GradientDrawable zemin(int renk, int yuvarlak) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(renk);
        g.setCornerRadius(dp(yuvarlak));
        return g;
    }

    private Drawable dokunma(int renk, int yuvarlak) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), zemin(renk, yuvarlak), null);
    }

    private GradientDrawable daire(int renk) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(renk);
        return g;
    }

    private void bildir(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private void klavyeyiGizle() {
        View o = getCurrentFocus();
        if (o != null) ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(o.getWindowToken(), 0);
    }
}
