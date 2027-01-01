package com.modmizin;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;

import com.modmizin.wm.Desfaz;
import android.view.WindowManager;

/**
 * Os apps ficam no tamanho normal da box. Só as telas e a barra lateral do MOD são menores: elas têm escala própria, que
 * acompanha a tela para caber sempre a mesma área.
 */
final class Tela {
    /** Área do desenho em dp: uma tela de 1920x984 fica a 160 dpi e as outras acompanham. */
    private static final float LARGURA = 1920, ALTURA = 984;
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

    /** Pixels por dp no desenho do MOD, qualquer que seja a densidade dos apps. */
    static float escala(Context c) { return ideal(real(c)) / 160f; }

    /** Até a 0.5 a redução valia para a box inteira: devolve, uma vez, a densidade que a box tinha antes do MOD. */
    static void normal(Context c) {
        if (Mod.sp(c).getBoolean("densidade_normal", false)) return;
        Motor.get(c).shell("d=$(grep -m1 '^wm density' " + Desfaz.ANTES + "); [ -n \"$d\" ] || ! wm density | grep -q 'Override density: " + ideal(real(c)) + "$' || d='wm density reset'; eval \"$d\"; echo feito",
                r -> { if (r.contains("feito")) Mod.sp(c).edit().putBoolean("densidade_normal", true).apply(); });
    }

    /** Muda quando a tela muda de tamanho ou de densidade. */
    static String chave(Context c) {
        DisplayMetrics m = real(c);
        return m.widthPixels + "x" + m.heightPixels + "@" + m.densityDpi + "/" + topo(c);
    }

    /** Faz a tela que o app enxerga ser o espaço dele, e não a tela toda (ALWAYS_SANDBOX_DISPLAY_APIS, do próprio Android). */
    private static final String ENCAIXE = "185004937";

    /**
     * Apps de TV e de vídeo medem a tela inteira e, com a barra lateral ou a divisão, sobram para fora do lado direito e embaixo.
     * O Android guarda a escolha por app e fecha o app ao mudá-la, por isso só entra quem ainda não tem.
     * Desfazer: "am compat reset 185004937 PACOTE".
     */
    static void encaixa(Context c) {
        java.util.Set<String> l = new java.util.TreeSet<>();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i, 0)) {
            String p = r.activityInfo.packageName;
            boolean fabrica = (r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            // a projeção do celular e os programas da box ficam como estão
            if (p.equals(c.getPackageName()) || p.equals("net.easyconn") || fabrica && !p.startsWith("com.google.android.")) continue;
            l.add(p);
        }
        if (!l.isEmpty()) Motor.get(c).shell("o=\"$(dumpsys platform_compat | grep 'ChangeId(" + ENCAIXE + ";')\"; [ -n \"$o\" ] && for p in " + String.join(" ", l)
                + "; do case \"$o\" in *\"{$p=true\"*|*\" $p=true\"*) ;; *) am compat enable " + ENCAIXE + " $p >/dev/null 2>&1; echo \"am compat reset " + ENCAIXE + " $p\" >> " + Desfaz.APPS + "; echo $p;; esac; done",
                s -> { if (!s.trim().isEmpty()) Log.i("ModMotor", "encaixe " + s.replace('\t', ' ')); });
    }

    /** O Android já reserva o espaço da barra lateral (ajuste de Motor.recuo)? Se a box recusar o ajuste, as telas do MOD abrem esse espaço sozinhas. */
    static boolean recuo(Context c) {
        int id = c.getResources().getIdentifier("waterfall_display_left_edge_size", "dimen", "android");
        return id > 0 && c.getResources().getDimensionPixelSize(id) > 0;
    }

    /** Altura da barra de status: 1 px com o ajuste ModTopo ({@link Motor}), 24 dp sem ele. As janelas livres só podem começar abaixo dela. */
    static int topo(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height_default", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24, c.getResources().getDisplayMetrics()));
    }
}
