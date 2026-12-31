package com.modmizin;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

/**
 * O Waze que abre sem internet fica em "mapas offline" mesmo depois que ela chega. Isso é comum no carro: o chip pode estar
 * sem crédito e o Wi-Fi do celular só entra depois. Quando a internet passa a funcionar de verdade, o Waze que nasceu sem ela
 * é reaberto uma vez. Depende de captive_portal_mode=1; a ROM vem com 0 e trata qualquer rede como boa.
 */
final class Rede {
    private static boolean ligada, boa;
    /** Início do período sem internet, em segundos desde o boot (a mesma escala de /proc/PID/stat). */
    private static long semDesde;

    private Rede() { }

    static void vigia(Context x) {
        if (ligada) return;
        ligada = true;
        semDesde = SystemClock.elapsedRealtime() / 1000; // um Waze mais antigo que isto já estava em uso
        Context c = x.getApplicationContext();
        Handler h = new Handler(Looper.getMainLooper());
        Motor.get(c).shell("settings put global captive_portal_mode 1", null);
        ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities k) {
                muda(c, k.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
            }
            @Override public void onLost(Network n) { muda(c, false); }
        }, h);
    }

    private static void muda(Context c, boolean b) {
        if (b == boa) return;
        boa = b;
        if (b) Clima.agora(c);
        if (!b) { semDesde = SystemClock.elapsedRealtime() / 1000; return; }
        Paineis p = Paineis.get(c);
        boolean visivel = p.posicao(Mod.WAZE) >= 0;
        if (visivel) p.segura();
        Motor.get(c).shell("p=$(pidof -s " + Mod.WAZE + ") && [ $(($(sed 's/.*) //' /proc/$p/stat | cut -d' ' -f20) / 100)) -ge " + Math.max(0, semDesde - 2)
                + " ] && am force-stop " + Mod.WAZE + " && echo reaberto", r -> {
            if (!r.contains("reaberto")) return;
            Log.i("ModMotor", "internet chegou, Waze reaberto");
            if (visivel) p.retoma();
        });
    }
}
