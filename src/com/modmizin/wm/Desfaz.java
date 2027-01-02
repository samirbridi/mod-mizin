package com.modmizin.wm;

/** Guarda como a box estava antes do MOD e devolve tudo, pelo botão da Central ou quando o app é desinstalado. */
public final class Desfaz {
    private static final String PKG = "com.modmizin";
    /** ANTES: valores encontrados antes do MOD. APPS: o que foi mudado por app, conforme cada um é instalado. */
    public static final String ANTES = "/data/local/tmp/modmizin.antes", APPS = "/data/local/tmp/modmizin.apps";

    private Desfaz() { }

    /** Só na primeira vez: grava os comandos que devolvem cada ajuste ao valor encontrado. */
    public static final String GUARDA = "[ -f " + ANTES + " ] || { "
            + "for k in enable_freeform_support force_resizable_activities captive_portal_mode; do v=$(settings get global $k); "
            + "[ \"$v\" = null ] && echo \"settings delete global $k\" || echo \"settings put global $k '$v'\"; done; "
            + "for k in persist.wm.debug.caption_on_shell persist.vendor.launcher.select; do echo \"setprop $k '$(getprop $k)'\"; done; "
            + "d=$(wm density | sed -n 's/Override density: //p'); echo \"wm density ${d:-reset}\"; "
            + "echo \"cmd uimode night $(cmd uimode night | sed 's/.*: *//')\"; "
            + "pm list packages -e | grep -q '^package:com.sd.ball$' && echo 'pm enable com.sd.ball'; true; "
            + "} > " + ANTES + ".novo && { [ -f " + ANTES + " ] || mv " + ANTES + ".novo " + ANTES + "; }";

    public static final String DEVOLVE = "for o in ModLeftRail $(cmd overlay list | grep -oE 'ModRecuo[0-9]+') ModTopo1 ModTopo2 ModLegenda1 ModLegenda2 ModLegenda3; do "
            + "cmd overlay disable --user 0 com.android.shell:$o; done; "
            + "[ -f " + ANTES + " ] && sh " + ANTES + "; rm -f " + ANTES + "; "
            + "setprop persist.modmizin.topo ''; setprop persist.modmizin.legenda ''; "
            // os apps um a um podem levar alguns minutos: vai por último e solto, e o "mv" deixa só um processo fazer
            + "f=" + APPS + "; mv $f $f.$$ 2>/dev/null && { sort -u $f.$$ | sh; rm -f $f.$$; } >/dev/null 2>&1 &";

    /** Pelo botão: desinstala, devolve e abre a tela inicial da box. O app sai primeiro, senão ele refaz os ajustes; por isso roda solto. */
    public static final String REMOVE = "setsid sh -c '" + ("pm uninstall " + PKG + "; sleep 1; " + DEVOLVE).replace("'", "'\\''")
            + " am start -a android.intent.action.MAIN -c android.intent.category.HOME' >/dev/null 2>&1 </dev/null &";

    /**
     * Quando o app some, o motor confere se foi desinstalado e, se foi, devolve tudo. Ao desligar a box o app também some:
     * por isso exige o gerenciador de pacotes respondendo e nenhum desligamento em curso.
     * Fica pronto desde o início do motor: na desinstalação o APK some antes, e com ele as classes ainda não carregadas.
     */
    static Runnable vigia() {
        String some = "[ -z \"$(getprop sys.powerctl)\" ] && pm path android >/dev/null 2>&1 && ! pm path " + PKG + " >/dev/null 2>&1";
        String s = "sleep 6; " + some + " && sleep 4 && " + some + " && { " + DEVOLVE + " }";
        ProcessBuilder p = new ProcessBuilder("/system/bin/setsid", "/system/bin/sh", "-c", s).redirectErrorStream(true)
                .redirectOutput(new java.io.File("/dev/null")).redirectInput(new java.io.File("/dev/null"));
        return () -> {
            try { p.start(); android.util.Log.i("ModMotor", "vigia"); }
            catch (Throwable e) { android.util.Log.e("ModMotor", "vigia", e); }
        };
    }
}
