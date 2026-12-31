package com.modmizin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.telephony.SignalStrength;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;
import android.view.View;

/** Embaixo do relógio: Wi-Fi, sinal do chip com o tipo de rede e a temperatura do lugar. Só redesenha quando algo muda. */
final class Sinais extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ConnectivityManager redes;
    private final WifiManager wifi;
    private final TelephonyManager tel;
    private final int cor, corSol, corNuvem;
    private final Typeface negrito = Typeface.create(Typeface.SANS_SERIF, 700, false), forte = Typeface.create(Typeface.SANS_SERIF, 600, false);
    /** "2G" a "5G", ou vazio quando o Android não diz. */
    private String tipo = "";
    /** Níveis de 0 a 4; -1 = sem Wi-Fi ou sem chip. */
    private int nivelWifi = -1, nivelChip = -1;

    private final ConnectivityManager.NetworkCallback rede = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities k) { le(k.getSignalStrength()); }
        @Override public void onLost(Network n) { le(Integer.MIN_VALUE); }
    };

    private final class Chip extends TelephonyCallback implements TelephonyCallback.SignalStrengthsListener {
        @Override public void onSignalStrengthsChanged(SignalStrength s) {
            int n = tel.getSimState() == TelephonyManager.SIM_STATE_READY ? s.getLevel() : -1;
            if (n != nivelChip) { nivelChip = n; diz(); }
        }
    }
    private final Chip chip = new Chip();

    /** Separado do sinal: se um Android recusar este aviso, as barrinhas continuam. */
    private final class Tipo extends TelephonyCallback implements TelephonyCallback.DisplayInfoListener {
        @Override public void onDisplayInfoChanged(TelephonyDisplayInfo i) {
            String n = nome(i.getNetworkType(), i.getOverrideNetworkType());
            if (!n.equals(tipo)) { tipo = n; diz(); }
        }
    }
    private final Tipo rat = new Tipo();

    static String nome(int rede, int extra) {
        if (extra == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA || extra == 4 || extra == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED) return "5G";
        switch (rede) {
            case TelephonyManager.NETWORK_TYPE_NR: return "5G";
            case TelephonyManager.NETWORK_TYPE_LTE: case 19: return "4G";
            case TelephonyManager.NETWORK_TYPE_GSM: case TelephonyManager.NETWORK_TYPE_GPRS: case TelephonyManager.NETWORK_TYPE_EDGE:
            case TelephonyManager.NETWORK_TYPE_CDMA: case TelephonyManager.NETWORK_TYPE_1xRTT: case TelephonyManager.NETWORK_TYPE_IDEN: return "2G";
            case TelephonyManager.NETWORK_TYPE_UNKNOWN: case TelephonyManager.NETWORK_TYPE_IWLAN: return "";
            default: return "3G";
        }
    }

    /** Altura em dp: a linha do sinal, o tipo de rede se houver chip e a temperatura se estiver ligada. */
    static int altura(Context c) {
        TelephonyManager t = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
        return 30 + (t != null && t.getSimState() == TelephonyManager.SIM_STATE_READY ? 20 : 0) + (Clima.ligado(c) ? 30 : 0);
    }

    Sinais(Context c, int cor, int corSol, int corNuvem) {
        super(c);
        this.cor = cor;
        this.corSol = corSol;
        this.corNuvem = corNuvem;
        redes = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        wifi = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        tel = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
    }

    private void le(int rssi) {
        int n = rssi == Integer.MIN_VALUE ? -1 : Math.max(0, Math.min(4, wifi.calculateSignalLevel(rssi) * 4 / Math.max(1, wifi.getMaxSignalLevel())));
        post(() -> { if (n != nivelWifi) { nivelWifi = n; diz(); } });
    }

    void diz() {
        String g = Clima.graus(getContext());
        setContentDescription((nivelWifi < 0 ? "Sem Wi-Fi" : "Wi-Fi " + nivelWifi + " de 4")
                + (nivelChip < 0 ? "" : ", " + (tipo.isEmpty() ? "" : tipo + ", ") + "sinal " + nivelChip + " de 4") + (g == null ? "" : ", " + g + " lá fora"));
        invalidate();
        post(() -> { for (View v : Lateral.ESPELHOS) v.invalidate(); });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try { redes.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), rede); } catch (Exception ignored) { }
        try { tel.registerTelephonyCallback(getContext().getMainExecutor(), chip); } catch (Exception ignored) { }
        try { tel.registerTelephonyCallback(getContext().getMainExecutor(), rat); } catch (Exception e) { android.util.Log.i("ModMotor", "tipo de rede: " + e); }
    }

    @Override protected void onDetachedFromWindow() {
        try { redes.unregisterNetworkCallback(rede); } catch (Exception ignored) { }
        try { tel.unregisterTelephonyCallback(chip); } catch (Exception ignored) { }
        try { tel.unregisterTelephonyCallback(rat); } catch (Exception ignored) { }
        super.onDetachedFromWindow();
    }

    private void tinta(boolean forte) {
        p.setColor(cor);
        p.setAlpha(forte ? 255 : 80);
    }

    @Override protected void onDraw(Canvas g) {
        float d = getResources().getDisplayMetrics().density, base = 24 * d;
        float x = getWidth() / 2f - (nivelChip < 0 ? 0 : 14 * d);
        p.setStrokeWidth(2.6f * d);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 1; i <= 3; i++) {
            float r = 6 * i * d;
            tinta(nivelWifi > i);
            p.setStyle(Paint.Style.STROKE);
            g.drawArc(x - r, base - r, x + r, base + r, 227, 86, false, p);
        }
        tinta(nivelWifi >= 0);
        p.setStyle(Paint.Style.FILL);
        g.drawCircle(x, base - d, 2.4f * d, p);
        String g1 = Clima.graus(getContext());
        if (g1 != null) clima(g, g1, getHeight() - 15 * d, d);
        if (nivelChip < 0) return;
        if (!tipo.isEmpty()) texto(g, tipo, getWidth() / 2f + 18 * d, base + 19 * d, 16 * d, negrito);
        for (int i = 0; i < 4; i++) {
            float l = getWidth() / 2f + (7 + 6 * i) * d;
            tinta(nivelChip > i);
            g.drawRoundRect(l, base - (5 + 4 * i) * d, l + 4 * d, base + d, d, d, p);
        }
    }

    private void texto(Canvas g, String s, float x, float y, float tam, Typeface f) {
        tinta(true);
        p.setTypeface(f);
        p.setTextSize(tam);
        p.setTextAlign(Paint.Align.CENTER);
        g.drawText(s, x, y, p);
    }

    /** Desenho do céu e graus, centrados juntos na barra. */
    private void clima(Canvas g, String s, float y, float d) {
        p.setTypeface(forte);
        p.setTextSize(23 * d);
        float w = p.measureText(s), x = (getWidth() - w - 26 * d) / 2 + 11 * d;
        texto(g, s, x + 15 * d + w / 2, y + 8 * d, 23 * d, forte);
        int k = Clima.ceu(getContext());
        p.setColor(k == Clima.SOL || k == Clima.LUA ? corSol : corNuvem);
        p.setStrokeWidth(2.2f * d);
        if (k == Clima.SOL) {
            g.drawCircle(x, y, 5.2f * d, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float c = (float) Math.cos(a) * d, e = (float) Math.sin(a) * d;
                g.drawLine(x + 8.2f * c, y + 8.2f * e, x + 10.7f * c, y + 10.7f * e, p);
            }
            return;
        }
        Path f = new Path();
        if (k == Clima.LUA) {
            Path corte = new Path();
            f.addCircle(x, y, 9 * d, Path.Direction.CW);
            corte.addCircle(x + 4.5f * d, y - 3.5f * d, 7.6f * d, Path.Direction.CW);
            f.op(corte, Path.Op.DIFFERENCE);
            g.drawPath(f, p);
            return;
        }
        float o = k == Clima.NUVEM ? y + 1 * d : y - 3 * d;
        f.addCircle(x - 5.5f * d, o + 1.5f * d, 5.3f * d, Path.Direction.CW);
        f.addCircle(x + 0.5f * d, o - 2 * d, 6.6f * d, Path.Direction.CW);
        f.addCircle(x + 6.2f * d, o + 2.2f * d, 4.6f * d, Path.Direction.CW);
        f.addRect(x - 5.5f * d, o, x + 6.2f * d, o + 6.8f * d, Path.Direction.CW);
        g.drawPath(f, p);
        tinta(true);
        p.setStrokeWidth(2 * d);
        for (int i = -1; i <= 1 && k != Clima.NUVEM; i++) {
            if (k == Clima.NEVE) g.drawCircle(x + 5 * i * d, y + 9 * d, 1.5f * d, p);
            else g.drawLine(x + 5 * i * d, y + 7 * d, x + (5 * i - 1.6f) * d, y + 11 * d, p);
        }
    }
}
