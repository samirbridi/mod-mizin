package com.modmizin;

import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.UserManager;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Mantém vivo o motor de janelas ({@link com.modmizin.wm.ModWm}) e conversa com ele. */
final class Motor {
    static final class Tarefa {
        int id, modo, tipo;
        String pkg;
        boolean visivel;
        Rect r;
    }

    /**
     * Ajustes de recurso do Android ("alvo recurso tipo valor"), reversíveis com "cmd overlay disable --user 0 com.android.shell:NOME1".
     * Legenda: deixa transparentes as cores dos botões minimizar e fechar das janelas livres. Só as cores: trocar os desenhos
     * derruba o SystemUI. Topo: barra de status com 1 px (o arrasto do topo ainda abre as notificações) e os ícones dela fora da tela.
     */
    private static final boolean NOVO = android.os.Build.VERSION.SDK_INT >= 34;
    /** Medidas que, do Android 14 em diante, só o motor consegue registrar. */
    private static final List<String> MEDIDAS = new ArrayList<>();
    private static final String LEGENDA = NOVO ? ajuste("ModLegenda", "legenda",
            "com.android.systemui color/decor_button_dark_color 0x1c 0x00000000",
            "com.android.systemui color/decor_button_light_color 0x1c 0x00000000")
            : ajuste("ModLegenda", "legenda",
            "com.android.systemui color/decor_caption_title_color 0x1c 0x00000000",
            "com.android.systemui color/decor_button_dark_color 0x1c 0x00000000",
            "com.android.systemui color/decor_button_light_color 0x1c 0x00000000");
    private static final String TOPO = ajuste("ModTopo", "topo",
            "android dimen/status_bar_height_default 0x05 0x00000100",
            "com.android.systemui dimen/status_bar_padding_top 0x05 0x00002801");

    /** Recuo dos apps para a barra lateral, em pixels: a barra não muda de tamanho com a densidade dos apps. */
    void recuo() {
        int px = Mod.dp(c, Mod.RAIL_DP);
        String n = "ModRecuo" + px, v = String.format("0x%06x00", px), e = "com.android.shell:" + n;
        if (NOVO) manda("F " + n + " android dimen/waterfall_display_left_edge_size " + v);
        shell("cmd overlay list | grep -q '\\[x\\] " + e + "$' || { "
                + (NOVO ? "" : "cmd overlay fabricate --target android --name " + n + " android:dimen/waterfall_display_left_edge_size 0x05 " + v + "; ")
                + "cmd overlay enable --user 0 " + e + "; }; "
                + "for o in $(cmd overlay list | grep -oE '\\[x\\] com.android.shell:Mod(LeftRail|Recuo[0-9]+)$' | cut -c5-); do [ $o = " + e + " ] || cmd overlay disable --user 0 $o; done", null);
    }

    private static String fabrica(String nome, String alvo, String recurso, String tipo, String valor) {
        if (NOVO && "0x05".equals(tipo)) { MEDIDAS.add("F " + nome + " " + alvo + " " + recurso + " " + valor); return ""; }
        return "cmd overlay fabricate --target " + alvo + " --name " + nome + " " + alvo + ":" + recurso + " " + tipo + " " + valor + "; ";
    }

    /** Aplica, observa por alguns segundos e, se o SystemUI ou o system_server reiniciar, desfaz e não tenta mais. */
    private static String ajuste(String nome, String chave, String... itens) {
        StringBuilder poe = new StringBuilder(), tira = new StringBuilder();
        for (int i = 0; i < itens.length; i++) {
            String[] f = itens[i].split(" ");
            String o = "com.android.shell:" + nome + (i + 1);
            poe.append(fabrica(nome + (i + 1), f[0], f[1], f[2], f[3])).append("cmd overlay enable --user 0 ").append(o).append("; ");
            tira.append("cmd overlay disable --user 0 ").append(o).append("; ");
        }
        return "while [ -z \"$(pidof com.android.systemui)\" ]; do sleep 0.3; done; [ \"$(getprop persist.modmizin." + chave + ")\" = 0 ] && { echo desligado; exit; }; "
                + "[ $(cmd overlay list | grep -c '\\[x\\] com.android.shell:" + nome + "[0-9]$') = " + itens.length + " ] && { echo ok; exit; }; "
                + "v() { echo $(pidof com.android.systemui) $(pidof system_server); }; p=$(v); " + poe
                + "for i in 1 2 3 4 5 6; do sleep 1; [ \"$(v)\" = \"$p\" ] || { setprop persist.modmizin." + chave + " 0; "
                + "for k in 1 2 3 4 5 6 7 8; do " + tira + "sleep 3; done; echo desfeito; exit; }; done; echo aplicado";
    }

    /** O Android só grava estas permissões no disco até 30 min depois: "write-settings" grava já, porque no carro a energia cai sem aviso. */
    static String permissoes(Context c) {
        String p = c.getPackageName();
        return "appops set " + p + " SYSTEM_ALERT_WINDOW allow; appops set " + p + " GET_USAGE_STATS allow; appops write-settings; ";
    }

    private static Motor eu;
    private final Context c;
    private final Handler tela = new Handler(Looper.getMainLooper());
    private final Handler escrita;
    private final Map<Integer, Consumer<String>> esperas = new HashMap<>();
    private final List<String> fila = new ArrayList<>();
    private AdbLocal saida;
    private volatile boolean pronto, ajustado, foi;
    private volatile long nasceu = android.os.SystemClock.elapsedRealtime();
    private int seq, falhas;
    private boolean parado;
    Consumer<List<Tarefa>> ouvinte;
    Runnable ligou;

    private Motor(Context c) {
        this.c = c.getApplicationContext();
        HandlerThread t = new HandlerThread("motor-escrita");
        t.start();
        escrita = new Handler(t.getLooper());
        liga();
    }

    static synchronized Motor get(Context c) {
        if (eu == null) eu = new Motor(c);
        return eu;
    }

    boolean pronto() { return pronto; }
    /** Esta box não deu acesso: o app segue como uma tela inicial comum. */
    boolean desistiu() { return !foi && android.os.SystemClock.elapsedRealtime() - nasceu > 40000; }
    /** Novo pedido de acesso, depois de ter desistido. */
    void tenta() {
        if (pronto) return;
        nasceu = android.os.SystemClock.elapsedRealtime();
        falhas = 0;
        if (parado) { parado = false; liga(); }
    }

    /** Os ajustes de recurso já foram aplicados (ou desfeitos). */
    boolean ajustado() { return ajustado; }

    private void liga() {
        new Thread(() -> {
            long inicio = System.currentTimeMillis();
            AdbLocal adb = null;
            try {
                // O app_process da Suding dorme 25 s antes de abrir uma classe; o debuggerd só interrompe esse sono. Ao ligar a box
                // ele demora a chegar lá: espera o sono começar, porque um aviso antes da hora se perde.
                // Quando o app some, o adbd manda um SIGHUP: sem o "trap" o motor morreria antes de devolver os ajustes (Desfaz.vigia).
                AdbLocal o = adb = new AdbLocal("(p=$$; n=0; while [ $n -lt 300 ] && [ -d /proc/$p ]; do case \"$(cat /proc/$p/wchan)\" in "
                        + "*nanosleep*) debuggerd -b $p; break;; esac; n=$((n+1)); sleep 0.1; done) >/dev/null 2>&1 & export CLASSPATH='" + c.getApplicationInfo().sourceDir
                        + "'; trap '' HUP; exec app_process /system/bin com.modmizin.wm.ModWm 2>&1");
                BufferedReader r = new BufferedReader(new InputStreamReader(adb.saida, StandardCharsets.UTF_8));
                String s;
                while ((s = r.readLine()) != null) {
                    if (s.startsWith("OK")) {
                        falhas = 0;
                        Log.i("ModMotor", "pronto em " + (System.currentTimeMillis() - inicio) + " ms");
                        escrita.post(() -> {
                            saida = o;
                            pronto = foi = true;
                            for (String f : fila) escreve(f);
                            fila.clear();
                            escreve(toques);
                            escreve("Q");
                        });
                        tela.post(() -> {
                            if (Mod.ativo(c)) ajustes();
                            if (ligou != null) ligou.run();
                        });
                    } else {
                        final String l = s;
                        tela.post(() -> recebe(l));
                    }
                }
            } catch (Exception e) {
                Log.w("ModMotor", e.toString());
                if (adb == null) religaAdb(c, falhas);
            }
            if (adb != null) adb.close();
            pronto = false;
            escrita.post(() -> saida = null);
            if (System.currentTimeMillis() - inicio > 60000) falhas = 0;
            // ao ligar, o adbd parado volta em instantes: as primeiras tentativas são rápidas
            tela.post(() -> {
                // sem o primeiro uso terminado e sem acesso, não fica insistindo
                if (!Mod.ativo(c) && desistiu()) { parado = true; return; }
                tela.postDelayed(this::liga, ++falhas <= 4 ? 400 : Math.min(15000L, 1500L * (falhas - 3)));
            });
        }, "motor").start();
    }

    /** O que o MOD muda na aparência do Android. Ao ligar, vem antes mesmo de os dados serem liberados: o Início já nasce no lugar. */
    void ajustes() {
        shell(portaria(rede(c)), null);
        for (String m : MEDIDAS) manda(m);
        recuo();
                            try { manda("W " + c.getPackageManager().getApplicationInfo(Mod.WAZE, 0).uid + " " + Mod.WAZE); }
                            catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        // o topo primeiro: a tela de abertura espera por ele
        shell(TOPO, x -> {
            Log.i("ModMotor", "topo " + x);
            ajustado = true;
            if (Caixa.divisao()) shell(LEGENDA, y -> Log.i("ModMotor", "legenda " + y));
        });
    }

    // ---------------------------------------------------------------- acesso

    private static final String DENTRO = "tcp:localhost:5555", FORA = "tcp:5555";

    /** Acesso técnico pela rede, desligado de fábrica: nesta ROM quem alcança essa porta controla a box, sem senha. */
    static boolean rede(Context c) { return Desenho.sp(c).getBoolean("adb_rede", false); }

    void rede(boolean on) {
        Desenho.sp(c).edit().putBoolean("adb_rede", on).apply();
        // o motor cai junto e volta sozinho, já na porta certa
        shell("setprop service.adb.listen_addrs " + (on ? FORA : DENTRO) + "; " + portaria(on) + "; setprop ctl.restart adbd", null);
    }

    /** Se a porta não estiver restrita ao lado de dentro (versão do adbd sem isso, ou aberta por outra pessoa), barra o que vem da rede. */
    private static String portaria(boolean on) {
        String r = " INPUT ! -i lo -p tcp --dport 5555 -j DROP";
        return "for t in iptables ip6tables; do while $t -D" + r + " 2>/dev/null; do :; done; "
                + (on ? "" : "[ \"$(getprop service.adb.listen_addrs)\" = " + DENTRO + " ] || $t -I" + r + "; ") + "done";
    }

    /**
     * O motor fala com o adbd da própria box, que no modo carro fica parado. Aqui ele é ligado atendendo só o lado de dentro
     * (127.0.0.1), sem mexer no USB, que nessa hora pertence à projeção. Nada disso sobrevive a um reinício.
     */
    private static void religaAdb(Context c, int vez) {
        boolean antigo = vez % 8 == 6;
        if (vez % 8 == 0 || antigo) {
            roda("service.adb.listen_addrs", antigo ? "" : rede(c) ? FORA : DENTRO);
            if (antigo) roda("service.adb.tcp.port", "5555");
            roda("ctl.restart", "adbd");
        } else roda("ctl.start", "adbd");
    }

    private static void roda(String nome, String valor) {
        try {
            Process p = new ProcessBuilder("/system/bin/setprop", nome, valor).redirectErrorStream(true).start();
            String r = new BufferedReader(new InputStreamReader(p.getInputStream())).readLine();
            Log.i("ModMotor", nome + "=" + valor + ": " + p.waitFor() + (r == null ? "" : " " + r));
        } catch (Exception e) {
            Log.w("ModMotor", nome + ": " + e);
        }
    }

    private void escreve(String s) {
        try {
            saida.escreve((s + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            pronto = false;
        }
    }

    void manda(String s) {
        escrita.post(() -> {
            if (pronto && saida != null) { escreve(s); return; }
            if (s.startsWith("P ")) fila.removeIf(f -> f.charAt(0) == s.charAt(0));
            fila.add(s);
        });
    }

    /** Linha "T" em vigor; um motor novo a recebe ao ligar. */
    private String toques = "T";

    void toques(String s) {
        escrita.post(() -> {
            toques = s;
            if (pronto && saida != null) escreve(s);
        });
    }

    void shell(String cmd, Consumer<String> volta) {
        int id = ++seq;
        if (volta != null) esperas.put(id, volta);
        manda("X " + id + " " + cmd);
    }

    private void recebe(String s) {
        if (s.startsWith("S ")) {
            List<Tarefa> l = new ArrayList<>();
            for (String k : s.substring(2).split("\t")) {
                String[] f = k.split(";");
                if (f.length < 9) continue;
                Tarefa t = new Tarefa();
                t.id = Integer.parseInt(f[0]);
                t.pkg = f[1];
                t.modo = Integer.parseInt(f[2]);
                t.tipo = Integer.parseInt(f[3]);
                t.visivel = "1".equals(f[4]);
                t.r = new Rect(Integer.parseInt(f[5]), Integer.parseInt(f[6]), Integer.parseInt(f[7]), Integer.parseInt(f[8]));
                l.add(t);
            }
            if (ouvinte != null) ouvinte.accept(l);
        } else if (s.startsWith("T ")) {
            String[] f = s.split(" ");
            if (c.getSystemService(UserManager.class).isUserUnlocked()) Controle.toque(c, f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]));
        } else if (s.startsWith("V ")) {
            // antes de o Android liberar os dados não há painéis
            if (c.getSystemService(UserManager.class).isUserUnlocked()) Paineis.get(c).raiz(s.substring(2).trim());
        } else if (s.startsWith("X ")) {
            int sp = s.indexOf(' ', 2);
            Consumer<String> v = esperas.remove(Integer.parseInt(sp < 0 ? s.substring(2) : s.substring(2, sp)));
            if (v != null) v.accept(sp < 0 ? "" : s.substring(sp + 1));
        } else {
            Log.w("ModMotor", s);
        }
    }
}
