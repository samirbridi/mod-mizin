package com.modmizin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.telephony.SignalStrength;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.view.View;

/** Wi-Fi e sinal do chip embaixo do relógio. Só redesenha quando um nível muda. */
final class Sinais extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ConnectivityManager redes;
    private final WifiManager wifi;
    private final TelephonyManager tel;
    private final int cor;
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

    Sinais(Context c, int cor) {
        super(c);
        this.cor = cor;
        redes = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        wifi = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        tel = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
    }

    private void le(int rssi) {
        int n = rssi == Integer.MIN_VALUE ? -1 : Math.max(0, Math.min(4, wifi.calculateSignalLevel(rssi) * 4 / Math.max(1, wifi.getMaxSignalLevel())));
        post(() -> { if (n != nivelWifi) { nivelWifi = n; diz(); } });
    }

    private void diz() {
        setContentDescription((nivelWifi < 0 ? "Sem Wi-Fi" : "Wi-Fi " + nivelWifi + " de 4") + (nivelChip < 0 ? "" : ", sinal " + nivelChip + " de 4"));
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try { redes.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), rede); } catch (Exception ignored) { }
        try { tel.registerTelephonyCallback(getContext().getMainExecutor(), chip); } catch (Exception ignored) { }
    }

    @Override protected void onDetachedFromWindow() {
        try { redes.unregisterNetworkCallback(rede); } catch (Exception ignored) { }
        try { tel.unregisterTelephonyCallback(chip); } catch (Exception ignored) { }
        super.onDetachedFromWindow();
    }

    private void tinta(boolean forte) {
        p.setColor(cor);
        p.setAlpha(forte ? 255 : 80);
    }

    @Override protected void onDraw(Canvas g) {
        float d = getResources().getDisplayMetrics().density, base = getHeight() / 2f + 9 * d;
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
        if (nivelChip < 0) return;
        for (int i = 0; i < 4; i++) {
            float l = getWidth() / 2f + (7 + 6 * i) * d;
            tinta(nivelChip > i);
            g.drawRoundRect(l, base - (5 + 4 * i) * d, l + 4 * d, base + d, d, d, p);
        }
    }
}
