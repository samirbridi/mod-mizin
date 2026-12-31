package com.modmizin.wm;

/** Guarda como a box estava antes do MOD e devolve tudo, pelo botão da Central ou quando o app é desinstalado. */
public final class Desfaz {
    private static final String PKG = "com.modmizin", ANTES = "/data/local/tmp/modmizin.antes";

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

    public static final String DEVOLVE = "for o in ModLeftRail ModTopo1 ModTopo2 ModLegenda1 ModLegenda2 ModLegenda3; do "
            + "cmd overlay disable --user 0 com.android.shell:$o; done; "
            + "[ -f " + ANTES + " ] && sh " + ANTES + "; rm -f " + ANTES + "; "
            + "setprop persist.modmizin.topo ''; setprop persist.modmizin.legenda ''";

    /** Pelo botão: desinstala, devolve e abre a tela inicial da box. O app sai primeiro, senão ele refaz os ajustes; por isso roda solto. */
    public static final String REMOVE = "setsid sh -c '" + ("pm uninstall " + PKG + "; sleep 1; " + DEVOLVE).replace("'", "'\\''")
            + "; am start -a android.intent.action.MAIN -c android.intent.category.HOME' >/dev/null 2>&1 </dev/null &";

    /**
     * Quando o app some, o motor confere se foi desinstalado e, se foi, devolve tudo. Ao desligar a box o app também some:
     * por isso exige o gerenciador de pacotes respondendo e nenhum desligamento em curso.
     */
    static void vigia() {
        String some = "[ -z \"$(getprop sys.powerctl)\" ] && pm path android >/dev/null 2>&1 && ! pm path " + PKG + " >/dev/null 2>&1";
        String s = "sleep 6; " + some + " && sleep 4 && " + some + " && { " + DEVOLVE + "; }";
        try { new ProcessBuilder("/system/bin/setsid", "/system/bin/sh", "-c", s).redirectErrorStream(true)
                .redirectOutput(new java.io.File("/dev/null")).redirectInput(new java.io.File("/dev/null")).start(); }
        catch (Exception ignored) { }
    }
}
