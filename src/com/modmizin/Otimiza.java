package com.modmizin;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.util.Log;

import com.modmizin.wm.Desfaz;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Deixa os apps compilados, para abrirem mais rápido. O Android faz isso sozinho, mas só com o aparelho carregando e parado, e a
 * box nunca diz que está carregando: os apps instalados por fora ficam para sempre na forma mais lenta. Medido na box em
 * 2027-01-01, a frio: Waze de 5,3 s para 2,0 s, YouTube de 3,1 s para 1,2 s.
 * É o comando do próprio Android e vale até a próxima atualização do app. Desfazer: "cmd package compile --reset PACOTE", que fica anotado para a remoção do MOD.
 */
final class Otimiza {
    /** Minutos com a barra no ar antes de começar: ao ligar, a box já está ocupada abrindo tudo. */
    private static final int ESPERA = 4;
    private static final int QUENTE = 58;
    /** "pacote situação" de cada app; o 13, o 14 e o 15 escrevem do mesmo jeito esta parte. */
    private static final String LE = "le() { dumpsys package dexopt 2>/dev/null | awk '/^ *\\[[a-zA-Z0-9_.]+\\]$/{p=$1; gsub(/[][]/,\"\",p)} "
            + "/\\[status=/{match($0,/status=[a-z-]+/); s=substr($0,RSTART+7,RLENGTH-7); if(!(p in r)||s~/^speed|^everything/) r[p]=s} END{for(p in r) print p, r[p]}'; }; ";
    private static final Set<String> TENTADOS = new LinkedHashSet<>();
    private static int minutos;
    private static boolean pronto, ocupado;

    private Otimiza() { }

    /** Um app foi instalado ou atualizado. */
    static void denovo() { pronto = false; TENTADOS.clear(); }

    /** Chamado a cada minuto: no máximo um app por vez, e só com a box fria. */
    static void passo(Context c) {
        if (++minutos < ESPERA || pronto || ocupado || !Motor.get(c).pronto() || Desempenho.primeira("quiet-therm-step", "quiet-therm-usr", "quiet-therm", "skin-therm-usr", "skin-therm") >= QUENTE) return;
        StringBuilder l = new StringBuilder();
        for (String p : apps(c)) if (!TENTADOS.contains(p)) l.append(' ').append(p);
        if (l.length() == 0) { pronto = true; return; }
        ocupado = true;
        // pelo uso de cada app, que é rápido e ocupa pouco; quem ainda não tem uso registrado é compilado inteiro
        Motor.get(c).shell(LE + "t=\"$(le)\"; for p in" + l + "; do case \"$(echo \"$t\" | grep \"^$p \")\" in *' speed'*|*' everything'*|'') continue;; esac; "
                + "[ $p = " + c.getPackageName() + " ] || echo \"cmd package compile --reset $p\" >> " + Desfaz.APPS + "; cmd package compile -m speed-profile -f $p >/dev/null 2>&1; case \"$(le | grep \"^$p \")\" in *' speed'*) ;; *) cmd package compile -m speed -f $p >/dev/null 2>&1;; esac; "
                + "echo $p; break; done", s -> {
            ocupado = false;
            String p = s.trim();
            if (p.isEmpty()) { pronto = true; return; }
            if (p.matches("[\\w.]+")) TENTADOS.add(p); else pronto = true;
            Log.i("ModMotor", "compilado " + p);
        });
    }

    /** Os apps que o dono abre, mais este. A projeção do celular e os programas da box ficam como estão. */
    private static Set<String> apps(Context c) {
        Set<String> r = new LinkedHashSet<>();
        r.add(c.getPackageName());
        r.addAll(Paineis.get(c).visiveis());
        for (String cat : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER})
            for (ResolveInfo i : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = i.activityInfo.packageName;
                boolean fabrica = (i.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (!fabrica || p.startsWith("com.google.android.")) r.add(p);
            }
        r.removeIf(p -> p.equals("net.easyconn") || p.startsWith("com.suding.") || p.startsWith("com.sd."));
        return r;
    }
}
