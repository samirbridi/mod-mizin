package com.modmizin.wm;

import android.app.ActivityOptions;
import android.app.ActivityTaskManager;
import android.app.ActivityTaskManager.RootTaskInfo;
import android.app.IActivityTaskManager;
import android.app.TaskStackListener;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Rect;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.window.WindowContainerTransaction;
import android.window.WindowOrganizer;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Motor de janelas do MOD Mizin. Roda fora do app (app_process, root) e só conversa pela entrada e
 * saída padrão com o processo que o abriu; quando o launcher fecha, a entrada acaba e ele sai.
 *
 * Entrada:  P modo;pkg;l;t;r;b;folga;intentUri[TAB...]   posiciona tudo numa única transação (1º = principal)
 *           O modo;pkg;l;t;r;b;folga;intentUri     abre por cima, sem tirar nada de trás
 *           T pkg;l;t;r;b[TAB...]                  apps do lado que trocam com um toque simples (vazio = nenhum)
 *           I intentUri                            abre um intent (ex.: rota no Waze)
 *           R pkg        fecha a tarefa            K codigo   tecla (4 = voltar)
 *           X id comando roda um comando de shell  Q          pede o estado
 * Saída:    S id;pkg;modo;tipo;visivel;l;t;r;b[TAB...]   tarefas, da frente para o fundo
 *           T pkg hora   toque simples num app do lado, sem mais toques depois
 *           X id texto | E erro | OK pronto
 */
public final class ModWm {
    /** Recuos que só o app recebe: topo como "climate bar" (conta como barra de status) e lados como recorte de tela. */
    private static final int[] TOPO = {20}, ESQ = {11}, DIR = {13};
    /**
     * PAINEL (multijanela) não tem legenda nem alças do Android, mas o SystemUI só posiciona janelas livres. Por isso cada
     * mudança passa por FREEFORM, espera o SystemUI pôr a janela no lugar e então vira PAINEL, que conserva a posição.
     */
    private static final int PAINEL = 6, FREEFORM = 5, FULLSCREEN = 1, STANDARD = 1;
    private static final int[] LEGENDA = {2};
    /** Largura a partir da qual os apps usam o desenho de tablet. */
    private static final int LARGURA = 600;
    private static final long ASSENTA = 180, PASSO = 60;
    private static IActivityTaskManager atm;
    private static Handler h;
    private static String last = "";
    private static final Runnable STATE = () -> state(false);

    public static void main(String[] a) throws Exception {
        Looper.prepareMainLooper();
        atm = ActivityTaskManager.getService();
        HandlerThread ht = new HandlerThread("modwm");
        ht.start();
        h = new Handler(ht.getLooper());
        // noutra versão do Android esta parte pode faltar; os comandos de shell continuam valendo
        try { atm.registerTaskStackListener(new TaskStackListener() {
            @Override public void onTaskStackChanged() { poke(60); }
            @Override public void onTaskFocusChanged(int id, boolean f) { poke(60); }
        }); } catch (Throwable e) { out("E tarefas " + e); }
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            try {
                BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
                String s;
                while ((s = in.readLine()) != null) {
                    final String line = s;
                    if (line.startsWith("X ")) new Thread(() -> shell(line)).start();
                    else if (line.startsWith("T")) main.post(() -> Toque.areas(line.length() > 2 ? line.substring(2) : ""));
                    else h.post(() -> run(line));
                }
            } catch (Throwable ignored) { }
            Desfaz.vigia();
            System.exit(0);
        }, "entrada").start();
        out("OK pronto");
        Looper.loop();
    }

    private static void poke(long ms) {
        h.removeCallbacks(STATE);
        h.postDelayed(STATE, ms);
    }

    static synchronized void out(String s) {
        System.out.println(s);
        System.out.flush();
    }

    private static void run(String s) {
        try {
            String arg = s.length() > 2 ? s.substring(2) : "";
            switch (s.isEmpty() ? ' ' : s.charAt(0)) {
                case 'P': place(arg, false); poke(120); break;
                case 'O': place(arg, true); poke(120); break;
                case 'I': start(Intent.parseUri(arg, 0), null); poke(120); break;
                case 'R': { RootTaskInfo t = find(arg); if (t != null) atm.removeTask(t.taskId); poke(120); break; }
                case 'K': tecla(Integer.parseInt(arg.trim())); break;
                case 'Q': state(true); break;
                default: break;
            }
        } catch (Throwable t) {
            out("E " + s.charAt(0) + " " + t);
        }
    }

    private static final class Item {
        String pkg, uri;
        boolean inteira;
        Rect r;
        int folga;
        /** Desde quando a janela livre está visível; o SystemUI não posiciona janela escondida. */
        long visivel;
    }

    private static void place(String arg, boolean porCima) throws Exception {
        List<Item> itens = new ArrayList<>();
        List<String> stay = new ArrayList<>();
        for (String k : arg.split("\t")) {
            String[] f = k.split(";", 8);
            if (f.length < 8) { out("E P campos " + f.length); continue; }
            Item i = new Item();
            i.inteira = Integer.parseInt(f[0]) == FULLSCREEN;
            i.pkg = f[1];
            i.r = new Rect(Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5]));
            i.folga = Integer.parseInt(f[6]);
            i.uri = f[7];
            itens.add(i);
            stay.add(i.pkg);
        }
        WindowContainerTransaction t = new WindowContainerTransaction();
        boolean any = false;
        // quem saiu da divisão vai para trás do Início: deixa de desenhar e de gastar processador
        if (!porCima) for (RootTaskInfo k : atm.getAllRootTaskInfos())
            if (k.displayId == 0 && k.visible && k.getActivityType() == STANDARD && own(k) && !stay.contains(owner(k)) && !"com.modmizin".equals(owner(k))) {
                t.reorder(k.token, false);
                any = true;
            }
        List<Item> novos = new ArrayList<>(), mudam = new ArrayList<>();
        for (int n = itens.size() - 1; n >= 0; n--) {
            Item i = itens.get(n);
            RootTaskInfo k = find(i.pkg);
            if (k == null) { novos.add(i); continue; }
            if (i.inteira) {
                t.setWindowingMode(k.token, FULLSCREEN);
                t.setBounds(k.token, null);
                t.setSmallestScreenWidthDp(k.token, 0);
            } else if (k.getWindowingMode() != PAINEL || !i.r.equals(k.bounds)) {
                poe(t, k, i, FREEFORM);
                mudam.add(i);
            }
            // já no lugar: só vem para a frente, sem o app perceber mudança nenhuma
            t.reorder(k.token, true);
            any = true;
        }
        if (any) new WindowOrganizer().applyTransaction(t);
        final int mine = ++round;
        tentativas = 0;
        if (!mudam.isEmpty()) h.postDelayed(() -> assenta(mudam, mine, 80), PASSO);
        itens.removeIf(i -> i.inteira);
        h.postDelayed(() -> revisa(itens, mine), 900);
        for (Item i : novos) {
            start(Intent.parseUri(i.uri, 0), i.inteira ? null : i.r);
            if (!i.inteira) late(i, mine, 60);
        }
        if (porCima) for (Item i : itens) {
            Intent n = Intent.parseUri(i.uri, 0);
            if (!novos.contains(i) && !Intent.ACTION_MAIN.equals(n.getAction())) start(n, null);
        }
    }

    private static int round;

    /** A menor largura vai fixa em todos os painéis: é a mudança dela que faz apps como o Spotify se recriarem ao trocar de tamanho. */
    private static void poe(WindowContainerTransaction t, RootTaskInfo k, Item i, int modo) {
        t.setWindowingMode(k.token, modo);
        t.setBounds(k.token, i.r);
        t.setSmallestScreenWidthDp(k.token, LARGURA);
    }

    /** Segundo passo: quando o SystemUI já pôs a janela no lugar, tira a legenda e dá o respiro do app. */
    private static void assenta(List<Item> l, int mine, int left) {
        if (mine != round) return;
        List<Item> falta = new ArrayList<>(), foi = new ArrayList<>();
        try {
            WindowContainerTransaction t = new WindowContainerTransaction();
            long agora = SystemClock.uptimeMillis();
            for (Item i : l) {
                RootTaskInfo k = find(i.pkg);
                if (k == null) continue;
                if (!k.isVisible) i.visivel = 0;
                else if (i.visivel == 0) i.visivel = agora;
                if (left > 0 && (i.visivel == 0 || agora - i.visivel < ASSENTA)) { falta.add(i); continue; }
                foi.add(i);
                poe(t, k, i, PAINEL);
                t.removeInsetsProvider(k.token, LEGENDA);
                if (i.folga <= 0) continue;
                Rect r = i.r;
                t.addRectInsetsProvider(k.token, new Rect(r.left, r.top, r.right, r.top + i.folga), TOPO);
                if (r.width() > r.height()) {
                    t.addRectInsetsProvider(k.token, new Rect(r.left, r.top, r.left + i.folga, r.bottom), ESQ);
                    t.addRectInsetsProvider(k.token, new Rect(r.right - i.folga, r.top, r.right, r.bottom), DIR);
                } else {
                    // estreito, o próprio Waze já deixa margem dos lados
                    t.removeInsetsProvider(k.token, ESQ);
                    t.removeInsetsProvider(k.token, DIR);
                }
            }
            if (!foi.isEmpty()) new WindowOrganizer().applyTransaction(t);
        } catch (Throwable e) { out("E assenta " + e); }
        if (!falta.isEmpty()) h.postDelayed(() -> assenta(falta, mine, left - 1), PASSO);
        if (!foi.isEmpty()) { poke(60); h.postDelayed(() -> revisa(foi, mine), 250); }
    }

    /** Compara o lugar pedido com o lugar em que a janela foi mesmo desenhada (e se não ficou escondida, "x"); se o SystemUI se atrasou, refaz. */
    private static void revisa(List<Item> l, int mine) {
        if (mine != round) return;
        new Thread(() -> {
            String s = "\t" + roda("dumpsys SurfaceFlinger | awk '/^\\+ .*\\(Task=/{n=$0} n!=\"\"&&/pos=\\(/{match(n,/Task=[0-9]+/); k=substr(n,RSTART+5,RLENGTH-5); "
                    + "match($0,/pos=\\([^)]*\\)/); print k, substr($0,RSTART+5,RLENGTH-6) (/flags=0x[0-9a-f]*[13579bdf][ ,]/?\"x\":\"\"); n=\"\"}'") + "\t";
            h.post(() -> {
                if (mine != round) return;
                try {
                    List<Item> fora = new ArrayList<>();
                    WindowContainerTransaction t = new WindowContainerTransaction();
                    for (Item i : l) {
                        RootTaskInfo k = find(i.pkg);
                        if (k == null || !k.isVisible || !s.contains("\t" + k.taskId + " ") || s.contains("\t" + k.taskId + " " + i.r.left + "," + i.r.top + "\t")) continue;
                        poe(t, k, i, FREEFORM);
                        i.visivel = 0;
                        fora.add(i);
                    }
                    if (fora.isEmpty() || ++tentativas > 6) return;
                    out("E revisa " + s.trim());
                    new WindowOrganizer().applyTransaction(t);
                    h.postDelayed(() -> assenta(fora, mine, 80), ASSENTA);
                } catch (Throwable e) { out("E revisa " + e); }
            });
        }).start();
    }

    private static int tentativas;

    /** App que ainda estava fechado: assim que a tarefa existir, acerta o tamanho. */
    private static void late(Item i, int mine, int left) {
        h.postDelayed(() -> {
            if (mine != round) return;
            try {
                RootTaskInfo k = find(i.pkg);
                if (k == null) { if (left > 0) late(i, mine, left - 1); return; }
                WindowContainerTransaction t = new WindowContainerTransaction();
                poe(t, k, i, FREEFORM);
                new WindowOrganizer().applyTransaction(t);
                List<Item> l = new ArrayList<>();
                l.add(i);
                h.postDelayed(() -> assenta(l, mine, 80), PASSO);
            } catch (Throwable e) { out("E late " + e); }
        }, 50);
    }

    /** O toque só vale se não era digitação nem a cortina de notificações. */
    static void tocou(String pkg, long hora) {
        new Thread(() -> {
            // "dumpsys input_method" diria o mesmo, mas leva quase um segundo
            String s = roda("dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|InsetsSource type=ITYPE_IME'");
            if (!s.contains("visible=true") && !s.contains("NotificationShade")) out("T " + pkg + " " + hora);
        }).start();
    }

    private static volatile int vez;

    /**
     * Na tela principal, alguns apps respondem ao Voltar com uma pergunta de saída (o Waze: "quer desligar?"). Se surge uma
     * janela nova do mesmo app por cima da que tinha o foco, a pergunta é cancelada e o MOD Mizin recebe "V pkg".
     */
    private static void tecla(int k) throws Exception {
        int n = ++vez;
        if (k != 4) { key(k); return; }
        new Thread(() -> {
            try {
                String antes = roda(JANELAS), foco = foco();
                key(4);
                for (int i = 0; i < 5 && n == vez; i++) {
                    Thread.sleep(80);
                    String f = foco();
                    int a = f.indexOf(' '), b = f.indexOf('/');
                    if (a < 0 || b < 0 || f.equals(foco) || antes.contains(f.substring(0, a))) continue;
                    if (foco.indexOf(' ') < 0 || !foco.endsWith(f.substring(a)) || !roda(JANELAS).contains(foco.substring(0, foco.indexOf(' ')))) return;
                    key(4);
                    out("V " + f.substring(a + 1, b));
                    return;
                }
            } catch (Exception e) { out("E K " + e); }
        }).start();
    }

    private static final String JANELAS = "dumpsys window windows 2>/dev/null | grep -oE 'Window #[0-9]+ Window.[0-9a-f]+'";

    /** Janela com o foco: "identificador pacote/tela". */
    private static String foco() {
        return roda("dumpsys window displays 2>/dev/null | grep -m1 mCurrentFocus | sed -nE 's/.*Window.([0-9a-f]+) u0 ([^}]*).*/\\1 \\2/p'").trim();
    }

    private static void start(Intent i, Rect r) throws Exception {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Bundle b = null;
        if (r != null) {
            b = ActivityOptions.makeBasic().setLaunchBounds(r).toBundle();
            b.putInt("android.activity.windowingMode", FREEFORM);
        }
        int res = atm.startActivityAsUser(null, "com.android.shell", null, i, null, null, null, 0, 0, null, b, 0);
        if (res < 0) out("E start " + res + " " + i.getComponent());
    }

    private static String pkg(ComponentName c) { return c == null ? "" : c.getPackageName(); }

    private static boolean own(RootTaskInfo t) {
        return t.childTaskIds == null || t.childTaskIds.length == 0 || t.childTaskIds[0] == t.taskId;
    }

    private static String owner(RootTaskInfo t) {
        if (t.baseIntent != null && t.baseIntent.getComponent() != null) return pkg(t.baseIntent.getComponent());
        return t.realActivity != null ? pkg(t.realActivity) : pkg(t.baseActivity);
    }

    private static RootTaskInfo find(String p) throws Exception {
        for (RootTaskInfo t : atm.getAllRootTaskInfos())
            if (t.displayId == 0 && t.getActivityType() == STANDARD && own(t)
                    && (p.equals(owner(t)) || p.equals(pkg(t.baseActivity)))) return t;
        return null;
    }

    private static void state(boolean force) {
        try {
            StringBuilder sb = new StringBuilder("S ");
            for (RootTaskInfo t : atm.getAllRootTaskInfos()) {
                if (t.displayId != 0 || t.topActivity == null) continue;
                if (sb.length() > 2) sb.append('\t');
                Rect b = t.bounds == null ? new Rect() : t.bounds;
                sb.append(t.taskId).append(';').append(owner(t)).append(';').append(t.getWindowingMode()).append(';')
                        .append(t.getActivityType()).append(';').append(t.visible ? 1 : 0).append(';')
                        .append(b.left).append(';').append(b.top).append(';').append(b.right).append(';').append(b.bottom);
            }
            String s = sb.toString();
            if (force || !s.equals(last)) out(s);
            last = s;
        } catch (Throwable t) {
            out("E S " + t);
        }
    }

    private static void key(int code) {
        long now = SystemClock.uptimeMillis();
        for (int act : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
            InputManager.getInstance().injectInputEvent(new KeyEvent(now, now, act, code, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), 0);
    }

    private static void shell(String s) {
        int sp = s.indexOf(' ', 2);
        out("X " + s.substring(2, sp) + " " + roda(s.substring(sp + 1)));
    }

    private static String roda(String cmd) {
        StringBuilder o = new StringBuilder();
        try {
            Process p = new ProcessBuilder("/system/bin/sh", "-c", cmd).redirectErrorStream(true).start();
            p.getOutputStream().close();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String l;
            while ((l = r.readLine()) != null) o.append(o.length() > 0 ? "\t" : "").append(l);
            p.waitFor();
        } catch (Throwable t) {
            o.append(t);
        }
        return o.toString();
    }
}
