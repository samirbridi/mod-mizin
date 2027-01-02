package com.modmizin;

import android.graphics.PixelFormat;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * As telas do MOD Mizin abertas por cima da divisão. A atividade é translúcida (mas desenha tudo), então o Android mantém
 * os apps de trás funcionando e a volta é imediata, sem reabrir nada. Esquecida aberta, deixa os apps descansarem.
 */
public final class Sobre extends MainActivity {
    private static final long DESCANSO = 5 * 60000;
    /** Há uma divisão por baixo. */
    static boolean viva;
    private static Sobre eu;
    /** Já está atrás: pedir de novo a cada troca de apps só faria a barra esperar pelo sistema. */
    private static boolean atras;
    private final Handler h = new Handler(Looper.getMainLooper());

    /** A divisão voltou para a frente. */
    static void fecha() {
        viva = false;
        if (eu == null || atras) return;
        atras = true;
        eu.h.removeCallbacksAndMessages(null);
        eu.setTranslucent(true);
        eu.moveTaskToBack(true);
    }

    @Override
    protected void onCreate(Bundle b) {
        eu = this;
        atras = false;
        getWindow().setFormat(PixelFormat.OPAQUE);
        super.onCreate(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        viva = true;
        atras = false;
        h.removeCallbacksAndMessages(null);
        h.postDelayed(() -> setTranslucent(false), DESCANSO);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (eu == this) eu = null;
        super.onDestroy();
    }
}
