package com.modmizin.wm;

import android.graphics.Rect;
import android.hardware.input.InputManager;
import android.hardware.input.InputManagerGlobal;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.InputEvent;
import android.view.InputEventReceiver;
import android.view.InputMonitor;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Observa os toques sem segurá-los: tudo chega ao app normalmente. Um toque simples num app do lado, sem mais nenhum
 * toque na tela durante {@link #ESPERA}, vira "T pkg hora". Arrastar, segurar, tocar de novo ou digitar cancela.
 */
final class Toque extends InputEventReceiver {
    private static final long ESPERA = 1500, SEGURAR = 400;
    private static final int FOLGA = 24;
    private static final class Area { String pkg; Rect r; }
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static List<Area> areas = new ArrayList<>();
    private static Toque eu;
    private static InputMonitor monitor;

    private float x, y;
    private long hora;
    private boolean simples;
    private String alvo;
    private final Runnable dispara = () -> { String p = alvo; alvo = null; if (p != null) ModWm.tocou(p, hora); };

    private Toque(InputMonitor m) { super(m.getInputChannel(), Looper.getMainLooper()); }

    /** "pkg;l;t;r;b[TAB...]" = apps do lado; vazio = nenhum. */
    static void areas(String s) {
        List<Area> l = new ArrayList<>();
        try {
            if (!s.isEmpty()) for (String k : s.split("\t")) {
                String[] f = k.split(";");
                Area a = new Area();
                a.pkg = f[0];
                a.r = new Rect(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]));
                l.add(a);
            }
            if (!l.isEmpty() && eu == null) {
                monitor = Build.VERSION.SDK_INT >= 34 ? InputManagerGlobal.getInstance().monitorGestureInput("ModToque", 0)
                        : InputManager.getInstance().monitorGestureInput("ModToque", 0);
                eu = new Toque(monitor);
            }
        } catch (Throwable e) {
            ModWm.out("E T " + e);
        }
        areas = l;
        if (eu != null) eu.cancela();
    }

    private void cancela() {
        alvo = null;
        h.removeCallbacks(dispara);
    }

    @Override public void onInputEvent(InputEvent e) {
        try {
            if (e instanceof MotionEvent) trata((MotionEvent) e);
        } catch (Throwable t) {
            ModWm.out("E T " + t);
        } finally {
            finishInputEvent(e, false);
        }
    }

    private void trata(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cancela();
                x = e.getRawX();
                y = e.getRawY();
                simples = true;
                hora = e.getDownTime();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                simples = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getRawX() - x, e.getRawY() - y) > FOLGA) simples = false;
                break;
            case MotionEvent.ACTION_UP:
                if (!simples || e.getEventTime() - e.getDownTime() > SEGURAR) break;
                for (Area a : areas) if (a.r.contains((int) x, (int) y)) {
                    alvo = a.pkg;
                    h.postDelayed(dispara, ESPERA);
                    break;
                }
                break;
            default:
                break;
        }
    }
}
