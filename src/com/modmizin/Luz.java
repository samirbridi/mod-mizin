package com.modmizin;

import android.content.Context;
import android.content.res.Configuration;

import java.util.TimeZone;

/** Dia ou noite: fixo pelo usuário ou calculado pela altura do sol na última posição conhecida. */
final class Luz {
    static final String AUTO = "auto", DIA = "dia", NOITE = "noite";
    private static Boolean atual;

    private Luz() { }

    static String modo(Context c) { return Mod.sp(c).getString("modo", AUTO); }

    static void modo(Context c, String m) {
        Mod.sp(c).edit().putString("modo", m).apply();
        confere(c);
    }

    static boolean noite(Context c) {
        if (atual == null) atual = calcula(c);
        return atual;
    }

    /** Recalcula e, se mudou, avisa as telas e passa o modo claro/escuro para os outros apps. */
    static void confere(Context c) {
        boolean n = calcula(c), mudou = atual == null || atual != n;
        atual = n;
        boolean sis = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (sis != n) Motor.get(c).shell("cmd uimode night " + (n ? "yes" : "no"), null);
        if (mudou) Mod.avisa();
    }

    static void posicao(Context c) {
        Motor.get(c).shell("dumpsys location | grep -oE 'last location=Location.[a-z]+ -?[0-9]+[.,][0-9]+,-?[0-9]+[.,][0-9]+' | head -1", s -> {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(-?\\d+)[.,](\\d+),(-?\\d+)[.,](\\d+)").matcher(s);
            if (!m.find()) return;
            // uma casa decimal basta para o pôr do sol; não guardamos o endereço
            float la = Math.round(Float.parseFloat(m.group(1) + "." + m.group(2)) * 10) / 10f;
            float lo = Math.round(Float.parseFloat(m.group(3) + "." + m.group(4)) * 10) / 10f;
            Mod.sp(c).edit().putFloat("lat", la).putFloat("lon", lo).apply();
            confere(c);
            Clima.confere(c);
        });
    }

    private static boolean calcula(Context c) {
        String m = modo(c);
        if (DIA.equals(m)) return false;
        if (NOITE.equals(m)) return true;
        long t = System.currentTimeMillis();
        float lon = Mod.sp(c).getFloat("lon", TimeZone.getDefault().getOffset(t) / 3600000f * 15f);
        return altura(t, Mod.sp(c).getFloat("lat", -15f), lon) < -2;
    }

    /** Altura do sol em graus. */
    static double altura(long ms, double lat, double lon) {
        double n = ms / 86400000.0 + 2440587.5 - 2451545.0;
        double g = Math.toRadians(357.528 + 0.9856003 * n);
        double la = Math.toRadians(280.46 + 0.9856474 * n + 1.915 * Math.sin(g) + 0.02 * Math.sin(2 * g));
        double e = Math.toRadians(23.439), dec = Math.asin(Math.sin(e) * Math.sin(la));
        double ra = Math.atan2(Math.cos(e) * Math.sin(la), Math.cos(la));
        double h = Math.toRadians(280.46061837 + 360.98564736629 * n + lon) - ra, f = Math.toRadians(lat);
        return Math.toDegrees(Math.asin(Math.sin(f) * Math.sin(dec) + Math.cos(f) * Math.cos(dec) * Math.cos(h)));
    }
}
