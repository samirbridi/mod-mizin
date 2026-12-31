package com.modmizin;

import android.content.Context;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

/**
 * Cada carro pede uma resolução, mas a ROM mantém a densidade 238 e ainda a redefine ao conectar: numa tela de
 * 1920x984 tudo sai 33% maior. Aqui a densidade acompanha a tela, para caber sempre a mesma área.
 */
final class Tela {
    /** Área do desenho em dp: uma tela de 1920x984 fica a 160 dpi e as outras acompanham. */
    private static final float LARGURA = 1920, ALTURA = 984;
    private static long janela;
    private static int vezes;

    private Tela() { }

    static DisplayMetrics real(Context c) {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        return m;
    }

    static int ideal(DisplayMetrics m) {
        int w = Math.max(m.widthPixels, m.heightPixels), h = Math.min(m.widthPixels, m.heightPixels);
        return Math.max(100, Math.min(480, Math.round(160 * Math.min(w / LARGURA, h / ALTURA))));
    }

    static void ajusta(Context c) {
        DisplayMetrics m = real(c);
        int d = ideal(m);
        if (Math.abs(d - m.densityDpi) < 2) return;
        // se a ROM insistir em outro valor, não disputa com ela sem parar
        long agora = SystemClock.elapsedRealtime();
        if (agora - janela > 60000) { janela = agora; vezes = 0; }
        if (++vezes <= 5) Motor.get(c).shell("wm density " + d, null);
    }

    /** Muda quando a tela muda de tamanho ou de densidade. */
    static String chave(Context c) {
        DisplayMetrics m = real(c);
        return m.widthPixels + "x" + m.heightPixels + "@" + m.densityDpi + "/" + topo(c);
    }

    /** O Android já reserva o espaço da barra lateral (ajuste ModLeftRail)? Se a box recusar o ajuste, as telas do MOD abrem esse espaço sozinhas. */
    static boolean recuo(Context c) {
        int id = c.getResources().getIdentifier("waterfall_display_left_edge_size", "dimen", "android");
        return id > 0 && c.getResources().getDimensionPixelSize(id) > 0;
    }

    /** Altura da barra de status: 1 px com o ajuste ModTopo ({@link Motor}), 24 dp sem ele. As janelas livres só podem começar abaixo dela. */
    static int topo(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height_default", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : Mod.dp(c, 24);
    }
}
