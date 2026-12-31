package com.modmizin;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;

/** O que esta box é e o que já foi testado nela. O que não foi testado fica desligado. */
final class Caixa {
    private Caixa() { }

    static String prop(String n) {
        try { return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, n); }
        catch (Exception e) { return ""; }
    }

    static boolean tem(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    static boolean carlinkit(Context c) { return tem(c, "com.suding.speedplay") || tem(c, "com.carsyso.main"); }

    /** Outra versão deste projeto, de uso particular, faz o mesmo papel: as duas juntas disputariam a tela inicial e a barra. */
    static boolean oraDrive(Context c) { return tem(c, "com.carlinkit.oradrive"); }

    static String processador() {
        String p = prop("ro.board.platform");
        if ("sdm660".equals(p)) return "SDM660";
        String s = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : "";
        if (!s.isEmpty() && !Build.UNKNOWN.equals(s)) return s;
        return p.isEmpty() ? Build.HARDWARE : p;
    }

    /** O motor de janelas usa partes internas do Android que mudam a cada versão. A 14 e a 15 foram testadas só em simulador. */
    static boolean divisao() { return Build.VERSION.SDK_INT >= 33 && Build.VERSION.SDK_INT <= 35; }

    /** Os limites de calor e as velocidades foram medidos só no SDM660. */
    static boolean velocidade() {
        return "sdm660".equals(prop("ro.board.platform")) && Desempenho.temp("quiet-therm-step") > 0
                && new File("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq").exists();
    }
}
