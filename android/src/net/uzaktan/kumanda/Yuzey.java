package net.uzaktan.kumanda;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.TextView;

/** Dokunmatik fare yüzeyi. */
final class Yuzey extends TextView {
    interface Olay {
        void hareket(float dx, float dy);
        void kaydir(float birim);
        void dugme(String dugme, String eylem);
    }

    private final Olay olay;
    private final float yogunluk, esik;
    float hiz = 1f;

    private float sonX, sonY, basX, basY, sonDokunusX, sonDokunusY;
    private long basZaman, sonDokunus;
    private int enCokParmak;
    private boolean oynadi, surukleAday, surukluyor, atla;

    Yuzey(Context c, Olay o) {
        super(c);
        olay = o;
        yogunluk = c.getResources().getDisplayMetrics().density;
        esik = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    private static float ort(MotionEvent e, boolean x) {
        float t = 0;
        for (int i = 0; i < e.getPointerCount(); i++) t += x ? e.getX(i) : e.getY(i);
        return t / e.getPointerCount();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = ort(e, true), y = ort(e, false);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                basX = sonX = x; basY = sonY = y;
                basZaman = e.getEventTime();
                enCokParmak = 1;
                oynadi = false; atla = false;
                surukleAday = basZaman - sonDokunus < 280
                        && Math.hypot(x - sonDokunusX, y - sonDokunusY) < 48 * yogunluk;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                enCokParmak = Math.max(enCokParmak, e.getPointerCount());
                atla = true;
                break;
            case MotionEvent.ACTION_POINTER_UP:
                atla = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (atla) { // parmak sayısı değişti: ortalama sıçramasın
                    if (!oynadi) { basX = x; basY = y; }
                    sonX = x; sonY = y;
                    atla = false;
                    break;
                }
                if (!oynadi) {
                    if (Math.hypot(x - basX, y - basY) < esik) break;
                    oynadi = true;
                    sonX = x; sonY = y;
                    if (surukleAday && enCokParmak == 1) {
                        surukluyor = true;
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        olay.dugme("sol", "bas");
                    }
                    break;
                }
                float dx = (x - sonX) / yogunluk, dy = (y - sonY) / yogunluk;
                sonX = x; sonY = y;
                if (e.getPointerCount() >= 2) olay.kaydir(dy * 5f);
                else if (enCokParmak == 1) olay.hareket(dx * 1.8f * hiz, dy * 1.8f * hiz);
                break;
            case MotionEvent.ACTION_UP:
                if (surukluyor) {
                    surukluyor = false;
                    olay.dugme("sol", "birak");
                } else if (!oynadi && e.getEventTime() - basZaman < 350) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    olay.dugme(enCokParmak >= 2 ? "sag" : "sol", "tik");
                    if (enCokParmak == 1) {
                        sonDokunus = e.getEventTime();
                        sonDokunusX = basX; sonDokunusY = basY;
                    }
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                if (surukluyor) { surukluyor = false; olay.dugme("sol", "birak"); }
                break;
        }
        return true;
    }
}
