package com.modmizin;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Temperatura do lugar onde a box está, pela internet (Open-Meteo.com, dados CC BY 4.0, gratuito para uso não comercial).
 * Só sai daqui a posição já arredondada por {@link Luz#posicao}, com uns 10 km de folga; nada que identifique a pessoa.
 */
final class Clima {
    static final int SOL = 0, LUA = 1, NUVEM = 2, CHUVA = 3, NEVE = 4;
    private static final long NOVA = 15 * 60000L, VELHA = 2 * 3600000L;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static long tentou = -NOVA;
    private static boolean buscando;

    private Clima() { }

    static boolean ligado(Context c) { return Mod.sp(c).getBoolean("clima", false); }

    static void ligado(Context c, boolean on) {
        SharedPreferences.Editor e = Mod.sp(c).edit().putBoolean("clima", on);
        if (!on) e.remove("clima_quando");
        e.apply();
        Mod.avisa();
        if (on) { Luz.posicao(c); agora(c); }
    }

    static boolean temPosicao(Context c) { return Mod.sp(c).contains("lat"); }

    private static long idade(Context c) {
        long i = System.currentTimeMillis() - Mod.sp(c).getLong("clima_quando", 0);
        return i < 0 ? Long.MAX_VALUE : i; // o relógio da box pode voltar no tempo ao ligar
    }

    /** "24°", ou null quando não há leitura das últimas duas horas. */
    static String graus(Context c) {
        return ligado(c) && idade(c) < VELHA ? Mod.sp(c).getInt("clima_graus", 0) + "°" : null;
    }

    static int ceu(Context c) {
        int k = Mod.sp(c).getInt("clima_ceu", 3);
        if (k <= 1) return Luz.altura(System.currentTimeMillis(), Mod.sp(c).getFloat("lat", 0), Mod.sp(c).getFloat("lon", 0)) > -1 ? SOL : LUA;
        if (k < 51) return NUVEM;
        return k >= 71 && k <= 77 || k == 85 || k == 86 ? NEVE : CHUVA;
    }

    /** A internet acabou de chegar ou a chave foi ligada: não espera o intervalo entre tentativas. */
    static void agora(Context c) { tentou = -NOVA; confere(c); }

    /** Chamado a cada minuto; busca a cada 15 minutos ou quando o carro muda de região. */
    static void confere(Context x) {
        Context c = x.getApplicationContext();
        if (!ligado(c) || !temPosicao(c) || buscando || SystemClock.elapsedRealtime() - tentou < 110000) return;
        float la = Mod.sp(c).getFloat("lat", 0), lo = Mod.sp(c).getFloat("lon", 0);
        if (idade(c) < NOVA && la == Mod.sp(c).getFloat("clima_lat", 999) && lo == Mod.sp(c).getFloat("clima_lon", 999)) return;
        tentou = SystemClock.elapsedRealtime();
        buscando = true;
        new Thread(() -> {
            JSONObject j = null;
            try { j = busca(la, lo); } catch (Exception e) { Log.i("ModMotor", "temperatura: " + e.getClass().getSimpleName()); }
            JSONObject r = j;
            H.post(() -> {
                buscando = false;
                if (r == null || !ligado(c)) return;
                Mod.sp(c).edit().putInt("clima_graus", (int) Math.round(r.optDouble("temperature_2m"))).putInt("clima_ceu", r.optInt("weather_code", 3))
                        .putFloat("clima_lat", la).putFloat("clima_lon", lo).putLong("clima_quando", System.currentTimeMillis()).apply();
                Mod.avisa();
            });
        }, "clima").start();
    }

    private static JSONObject busca(float la, float lo) throws Exception {
        HttpURLConnection u = (HttpURLConnection) new URL(String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&current=temperature_2m,weather_code", la, lo)).openConnection();
        u.setConnectTimeout(10000);
        u.setReadTimeout(10000);
        try (InputStream i = u.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[2048];
            for (int n; (n = i.read(b)) > 0 && o.size() < 65536; ) o.write(b, 0, n);
            JSONObject r = new JSONObject(o.toString("UTF-8")).getJSONObject("current");
            r.getDouble("temperature_2m"); // sem número, vale como falha
            return r;
        } finally { u.disconnect(); }
    }
}
