package com.modmizin.wm;

import android.app.ActivityOptions;
import android.app.ActivityTaskManager;
import android.app.ActivityTaskManager.RootTaskInfo;
import android.app.IActivityTaskManager;
import android.app.IProcessObserver;
import android.app.TaskStackListener;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Rect;
import android.hardware.input.InputManager;
import android.hardware.input.InputManagerGlobal;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.WindowInsets;
import android.window.WindowContainerTransaction;
import android.window.WindowOrganizer;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Motor de janelas do MOD Mizin. Roda fora do app (app_process, root) e só conversa pela entrada e
 * saída padrão com o processo que o abriu; quando o launcher fecha, a entrada acaba e ele sai.
 *
 * Entrada:  P modo;pkg;l;t;r;b;folga;intentUri[TAB...]   posiciona tudo numa única transação (1º = principal)
 *           O modo;pkg;l;t;r;b;folga;intentUri     abre por cima, sem tirar nada de trás
 *           C tecla pkg                            tecla de controle remoto para um app de TV
 *           T pkg;l;t;r;b[TAB...]                  apps de TV à vista, em que o toque no vídeo avisa (vazio = nenhum)
 *           W uid pkg                              app de rota: quando a navegação começa, a janela é medida de novo
 *           I intentUri                            abre um intent (ex.: rota no Waze)
 *           R pkg        fecha a tarefa            K codigo   tecla (4 = voltar)
 *           X id comando roda um comando de shell  Q          pede o estado
 *           F nome alvo recurso valor   registra (sem ligar) uma medida do Android; do 14 em diante o comando "cmd overlay" recusa
 * Saída:    S id;pkg;modo;tipo;visivel;l;t;r;b[TAB...]   tarefas, da frente para o fundo
 *           T pkg x y    toque simples no vídeo de um app de TV
 *           X id texto | E erro | OK pronto
 */
public final class ModWm {
    /** Recuos que só o app recebe: topo como "climate bar" (conta como barra de status) e lados como recorte de tela. */
    private static final int TOPO = 0, ESQ = 1, DIR = 2;
    /**
     * PAINEL (multijanela) não tem legenda nem alças do Android, mas o SystemUI só posiciona janelas livres. Por isso cada
     * mudança passa por FREEFORM, espera o SystemUI pôr a janela no lugar e então vira PAINEL, que conserva a posição.
     */
    private static final int PAINEL = 6, FREEFORM = 5, FULLSCREEN = 1, STANDARD = 1;
    /**
     * Do 14 em diante quem põe a janela no lugar são as transições do Android. O app já abre como PAINEL e muda de tamanho por
     * "resizeTask", que avisa o SystemUI; "startNewTransition", chamado daqui, derruba o SystemUI.
     */
    private static final boolean TRANSICAO = Build.VERSION.SDK_INT >= 34;
    /** Largura a partir da qual os apps usam o desenho de tablet. */
    private static final int LARGURA = 600;
    /**
     * O Spotify se recria inteiro (2 a 3 s de tela preta) quando a largura informada passa de 840 dp, o que acontecia a cada ida e volta
     * da tela cheia. Informando no máximo TETO, ele só estica. Outros apps não precisam, e alguns desenham pela largura informada.
     */
    private static final List<String> SE_RECRIA = List.of("com.spotify.music");
    private static final int TETO = 839;
    private static final long ASSENTA = 90, PASSO = 30;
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
        final Handler principal = new Handler(Looper.getMainLooper());
        // noutra versão do Android esta parte pode faltar; os comandos de shell continuam valendo
        try { atm.registerTaskStackListener(new TaskStackListener() {
            @Override public void onTaskStackChanged() { poke(60); }
            @Override public void onTaskFocusChanged(int id, boolean f) { poke(60); }
        }); } catch (Throwable e) { out("E tarefas " + e); }
        final Runnable vigia = Desfaz.vigia();
        new Thread(() -> {
            try {
                BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
                String s;
                while ((s = in.readLine()) != null) {
                    final String line = s;
                    if (line.startsWith("X ")) new Thread(() -> shell(line)).start();
                    else if (line.startsWith("F ")) medida(line.substring(2)); // aqui mesmo: o comando que liga vem logo atrás
                    else if (line.startsWith("T")) principal.post(() -> Toque.areas(line.length() > 2 ? line.substring(2) : ""));
                    else h.post(() -> run(line));
                }
            } catch (Throwable ignored) { }
            vigia.run();
            System.exit(0);
        }, "entrada").start();
        out("OK pronto");
        Looper.loop();
    }

    /** O mesmo que "cmd overlay fabricate ... 0x05 valor". Se já existe, não refaz: isso piscaria a tela a cada partida. */
    private static void medida(String s) {
        try {
            String[] f = s.split(" ");
            String om = "android.content.om.";
            Object b = Class.forName(om + "FabricatedOverlay$Builder").getConstructor(String.class, String.class, String.class)
                    .newInstance("com.android.shell", f[0], f[1]);
            b.getClass().getMethod("setResourceValue", String.class, int.class, int.class)
                    .invoke(b, f[1] + ":" + f[2], TypedValue.TYPE_INT_DEC, Long.decode(f[3]).intValue());
            Object o = b.getClass().getMethod("build").invoke(b), id = o.getClass().getMethod("getIdentifier").invoke(o);
            Object sv = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "overlay");
            Object m = Class.forName(om + "IOverlayManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, sv);
            Class<?> im = Class.forName(om + "IOverlayManager");
            if (im.getMethod("getOverlayInfoByIdentifier", id.getClass(), int.class).invoke(m, id, 0) != null) return;
            Field c = o.getClass().getDeclaredField("mOverlay");
            c.setAccessible(true);
            Object dentro = c.get(o), e = ((List<?>) dentro.getClass().getField("entries").get(dentro)).get(0);
            e.getClass().getField("dataType").setInt(e, TypedValue.TYPE_DIMENSION);
            Object t = Class.forName(om + "OverlayManagerTransaction$Builder").getConstructor().newInstance();
            t.getClass().getMethod("registerFabricatedOverlay", o.getClass()).invoke(t, o);
            Object tr = t.getClass().getMethod("build").invoke(t);
            im.getMethod("commit", tr.getClass()).invoke(m, tr);
        } catch (Throwable e) { out("E medida " + s + " " + (e.getCause() != null ? e.getCause() : e)); }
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
                case 'W': { String[] f = arg.split(" "); rota(Integer.parseInt(f[0]), f[1]); break; }
                case 'C': { String[] f = arg.split(" "); controle(Integer.parseInt(f[0]), f[1]); break; }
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
        /** Onde foi vista fora do lugar, e desde quando: enquanto isso muda, o Android ainda está movendo. */
        String viu;
        long desde;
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
        if (!porCima && !cobriu && cobre(itens) && !aVista(itens.get(0).pkg)) {
            // tela cheia vinda de trás: primeiro ela cobre tudo; arrumar os outros antes deixaria o que está atrás aparecer até ela se desenhar
            place(arg.split("\t")[0], true);
            final int esta = round;
            h.postDelayed(() -> {
                if (esta != round) return;
                cobriu = true;
                try { place(arg, false); } catch (Throwable e) { out("E P " + e); }
                cobriu = false;
            }, COBRE);
            return;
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
        List<Passo> mede = new ArrayList<>();
        for (int n = itens.size() - 1; n >= 0; n--) {
            Item i = itens.get(n);
            RootTaskInfo k = find(i.pkg);
            if (k == null) { novos.add(i); continue; }
            if (i.inteira && TRANSICAO && k.getWindowingMode() != FULLSCREEN) {
                // cresce primeiro; só depois deixa de ser painel, senão a imagem fica deslocada
                mede.add(() -> atm.resizeTask(k.taskId, null, 0));
                final int esta = round + 1;
                h.postDelayed(() -> { if (esta == round) inteira(k); }, 700);
            } else if (i.inteira) {
                t.setWindowingMode(k.token, FULLSCREEN);
                t.setBounds(k.token, null);
                t.setSmallestScreenWidthDp(k.token, 0);
            } else if (k.getWindowingMode() != PAINEL || !i.r.equals(k.bounds)) {
                if (TRANSICAO) { veste(t, k, i); mede.add(() -> atm.resizeTask(k.taskId, i.r, 0)); }
                else { poe(t, k, i, FREEFORM); mudam.add(i); }
            }
            // já no lugar: só vem para a frente, sem o app perceber mudança nenhuma
            t.reorder(k.token, true);
            any = true;
        }
        if (any) new WindowOrganizer().applyTransaction(t);
        for (Passo p : mede) p.faz();
        final int mine = ++round;
        tentativas = 0;
        if (!mudam.isEmpty()) h.postDelayed(() -> assenta(mudam, mine, 160), PASSO);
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

    private static boolean cobriu;
    /** Tempo para o app em tela cheia se desenhar. No 14 passa dos 700 ms em que ele deixa de ser painel. */
    private static final long COBRE = TRANSICAO ? 900 : 600;

    /** O principal vai ocupar a tela toda, com os outros atrás dele? */
    private static boolean cobre(List<Item> l) {
        for (Item i : l) if (!l.get(0).r.contains(i.r)) return false;
        return !l.isEmpty();
    }

    /** O app aparece na tela agora, sem outro que o cubra? */
    private static boolean aVista(String p) throws Exception {
        List<Rect> antes = new ArrayList<>();
        for (RootTaskInfo k : atm.getAllRootTaskInfos()) {
            if (k.displayId != 0 || !k.visible || !own(k) || "com.modmizin".equals(owner(k))) continue;
            if (k.getActivityType() != STANDARD) return false;
            if (p.equals(owner(k)) || p.equals(pkg(k.baseActivity))) {
                for (Rect r : antes) if (r.contains(k.bounds)) return false;
                return true;
            }
            antes.add(k.bounds);
        }
        return false;
    }

    private interface Passo { void faz() throws Exception; }

    private static void inteira(RootTaskInfo k) {
        WindowContainerTransaction t = new WindowContainerTransaction();
        t.setWindowingMode(k.token, FULLSCREEN);
        t.setBounds(k.token, null);
        t.setSmallestScreenWidthDp(k.token, 0);
        new WindowOrganizer().applyTransaction(t);
    }

    private static int round;

    /** A menor largura vai fixa em todos os painéis: é a mudança dela que faz apps como o Spotify se recriarem ao trocar de tamanho. */
    private static void poe(WindowContainerTransaction t, RootTaskInfo k, Item i, int modo) {
        t.setWindowingMode(k.token, modo);
        if (!TRANSICAO) t.setBounds(k.token, i.r);
        t.setSmallestScreenWidthDp(k.token, LARGURA);
        if (SE_RECRIA.contains(i.pkg)) {
            int d = k.configuration.densityDpi;
            t.setScreenSizeDp(k.token, Math.min(TETO, i.r.width() * 160 / d), i.r.height() * 160 / d);
        }
    }

    /** Vira PAINEL: sem legenda e com o respiro do app. */
    private static void veste(WindowContainerTransaction t, RootTaskInfo k, Item i) {
        poe(t, k, i, PAINEL);
        if (Build.VERSION.SDK_INT == 33) t.removeInsetsProvider(k.token, new int[]{2}); // no 14 a legenda leva o recuo dela embora
        if (i.folga <= 0) return;
        Rect r = i.r;
        recua(t, k, TOPO, new Rect(r.left, r.top, r.right, r.top + i.folga));
        if (r.width() > r.height()) {
            recua(t, k, ESQ, new Rect(r.left, r.top, r.left + i.folga, r.bottom));
            recua(t, k, DIR, new Rect(r.right - i.folga, r.top, r.right, r.bottom));
        } else {
            // estreito, o próprio Waze já deixa margem dos lados
            recua(t, k, ESQ, null);
            recua(t, k, DIR, null);
        }
    }

    private static final Binder DONO = new Binder();

    /** Recuo de um lado do app (null tira). A chamada do Android mudou no 14 e nas revisões do 15. */
    private static void recua(WindowContainerTransaction t, RootTaskInfo k, int lado, Rect r) {
        if (Build.VERSION.SDK_INT == 33) {
            int[] tipo = {new int[]{20, 11, 13}[lado]};
            if (r == null) t.removeInsetsProvider(k.token, tipo); else t.addRectInsetsProvider(k.token, r, tipo);
            return;
        }
        int tipo = lado == TOPO ? WindowInsets.Type.statusBars() : WindowInsets.Type.displayCutout();
        if (r == null) t.removeInsetsSource(k.token, DONO, lado, tipo);
        else poeRecuo(t, k, lado, tipo, r);
    }

    /** Cada revisão do 15 acrescentou um campo a esta chamada: usa a que existir, com o que for novo vazio. */
    private static void poeRecuo(WindowContainerTransaction t, RootTaskInfo k, int lado, int tipo, Rect r) {
        try {
            for (java.lang.reflect.Method m : WindowContainerTransaction.class.getMethods()) {
                if (!"addInsetsSource".equals(m.getName())) continue;
                Class<?>[] p = m.getParameterTypes();
                Object[] v = new Object[p.length];
                Object[] certos = {k.token, DONO, lado, tipo, r};
                for (int i = 0; i < p.length; i++) v[i] = i < certos.length ? certos[i] : p[i] == int.class ? (Object) 0 : p[i] == boolean.class ? (Object) false : null;
                m.invoke(t, v);
                return;
            }
            out("E recuo: chamada ausente");
        } catch (Throwable e) { out("E recuo " + (e.getCause() != null ? e.getCause() : e)); } // sem respiro, mas a divisão abre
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
                veste(t, k, i);
            }
            if (!foi.isEmpty()) new WindowOrganizer().applyTransaction(t);
        } catch (Throwable e) { out("E assenta " + e); }
        if (!falta.isEmpty()) h.postDelayed(() -> assenta(falta, mine, left - 1), PASSO);
        if (!foi.isEmpty()) { poke(60); h.postDelayed(() -> revisa(foi, mine), 250); }
    }

    /** Onde cada tarefa está mesmo desenhada: "id x,y", com "x" no fim se está escondida. O 15 mudou o relatório. */
    private static final String DESENHO = Build.VERSION.SDK_INT >= 35
            ? "dumpsys SurfaceFlinger --frontend | awk '/^ *Layer \\[/{k=\"\"; if(match($0,/\\] Task=[0-9]+#/)) k=substr($0,RSTART+7,RLENGTH-8); next} "
            + "k!=\"\"&&/reason=/{e=/hidden|not reachable/?\"x\":\"\"} "
            + "k!=\"\"&&/bounds=/{a=0; b=0; if(match($0,/tx=[-0-9.]+/)) a=substr($0,RSTART+3,RLENGTH-3); if(match($0,/ty=[-0-9.]+/)) b=substr($0,RSTART+3,RLENGTH-3); "
            + "printf \"%s %d,%d%s\\n\",k,a,b,e; k=\"\"}'"
            : "dumpsys SurfaceFlinger | awk '/^\\+ .*\\(Task=/{n=$0} n!=\"\"&&/pos=\\(/{match(n,/Task=[0-9]+/); k=substr(n,RSTART+5,RLENGTH-5); "
            + "match($0,/pos=\\([^)]*\\)/); print k, substr($0,RSTART+5,RLENGTH-6) (/flags=0x[0-9a-f]*[13579bdf][ ,]/?\"x\":\"\"); n=\"\"}'";

    /** Compara o lugar pedido com o lugar em que a janela foi mesmo desenhada (e se não ficou escondida, "x"); se o SystemUI se atrasou, refaz. */
    private static void revisa(List<Item> l, int mine) {
        if (mine != round) return;
        new Thread(() -> {
            String s = "\t" + roda(DESENHO) + "\t";
            h.post(() -> {
                if (mine != round) return;
                try {
                    List<Item> fora = new ArrayList<>();
                    boolean espera = false;
                    WindowContainerTransaction t = new WindowContainerTransaction();
                    for (Item i : l) {
                        RootTaskInfo k = find(i.pkg);
                        if (k == null || !k.isVisible || !s.contains("\t" + k.taskId + " ") || s.contains("\t" + k.taskId + " " + i.r.left + "," + i.r.top + "\t")) continue;
                        fora.add(i);
                        if (TRANSICAO) {
                            // pedir de novo com a mudança em andamento só aumenta a fila do Android
                            int a = s.indexOf("\t" + k.taskId + " ") + 1;
                            String d = s.substring(a, s.indexOf('\t', a));
                            long agora = SystemClock.uptimeMillis();
                            if (!d.equals(i.viu)) { i.viu = d; i.desde = agora; }
                            espera |= agora - i.desde < (tentativas == 0 ? 900 : 2000);
                            continue;
                        }
                        poe(t, k, i, FREEFORM);
                        i.visivel = 0;
                    }
                    if (espera) { h.postDelayed(() -> revisa(fora, mine), 500); return; }
                    if (fora.isEmpty() || ++tentativas > 6) return;
                    out("E revisa " + s.trim());
                    if (TRANSICAO) {
                        // o lugar só é refeito quando o tamanho muda: encolhe 1 px e volta
                        for (Item i : fora) {
                            RootTaskInfo k = find(i.pkg);
                            i.viu = null;
                            if (k == null) continue;
                            if (s.contains("\t" + k.taskId + " " + i.r.left + "," + i.r.top + "x\t")) { reaparece(k, mine); continue; }
                            if (k.getWindowingMode() != PAINEL) { veste(t, k, i); new WindowOrganizer().applyTransaction(t); }
                            atm.resizeTask(k.taskId, new Rect(i.r.left, i.r.top, i.r.right, i.r.bottom - 1), 0);
                            atm.resizeTask(k.taskId, i.r, 0);
                        }
                        h.postDelayed(() -> revisa(fora, mine), 900);
                        return;
                    }
                    new WindowOrganizer().applyTransaction(t);
                    h.postDelayed(() -> assenta(fora, mine, 160), ASSENTA);
                } catch (Throwable e) { out("E revisa " + e); }
            });
        }).start();
    }

    /** No lugar certo mas escondida: só volta a ser desenhada se sair de vista e entrar de novo. */
    private static void reaparece(RootTaskInfo k, int mine) {
        WindowContainerTransaction t = new WindowContainerTransaction();
        t.reorder(k.token, false);
        new WindowOrganizer().applyTransaction(t);
        h.postDelayed(() -> {
            if (mine != round) return;
            WindowContainerTransaction v = new WindowContainerTransaction();
            v.reorder(k.token, true);
            new WindowOrganizer().applyTransaction(v);
        }, 400);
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
                if (TRANSICAO) {
                    veste(t, k, i);
                    new WindowOrganizer().applyTransaction(t);
                    List<Item> novo = new ArrayList<>();
                    novo.add(i);
                    h.postDelayed(() -> revisa(novo, mine), 1500);
                    return;
                }
                poe(t, k, i, FREEFORM);
                new WindowOrganizer().applyTransaction(t);
                List<Item> l = new ArrayList<>();
                l.add(i);
                h.postDelayed(() -> assenta(l, mine, 160), PASSO);
            } catch (Throwable e) { out("E late " + e); }
        }, 50);
    }

    private static int rotaUid = -1;
    private static boolean emRota;

    /**
     * Ao começar uma rota, às vezes o Waze guarda a altura antiga do mapa e a seta fica escondida atrás da barra do tempo de
     * chegada, até a janela mudar de tamanho. A rota começa junto com o serviço dele em primeiro plano; aí a janela encolhe 1 px e volta.
     */
    private static void rota(int uid, String pkg) throws Exception {
        boolean novo = rotaUid < 0;
        rotaUid = uid;
        if (!novo) return;
        Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "activity");
        Object am = Class.forName("android.app.IActivityManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
        final Runnable v = () -> new Thread(() -> {
            boolean agora = !"0".equals(roda("dumpsys activity services " + pkg + " | grep -c isForeground=true").trim());
            h.post(() -> {
                if (agora && !emRota) h.postDelayed(() -> mede(pkg), 2500);
                emRota = agora;
            });
        }).start();
        Class.forName("android.app.IActivityManager").getMethod("registerProcessObserver", IProcessObserver.class).invoke(am, new IProcessObserver.Stub() {
            public void onForegroundActivitiesChanged(int p, int u, boolean f) { }
            public void onForegroundServicesChanged(int p, int u, int tipos) { if (u == rotaUid) { h.removeCallbacks(v); h.postDelayed(v, 150); } }
            public void onProcessDied(int p, int u) { if (u == rotaUid) { h.removeCallbacks(v); h.postDelayed(v, 150); } }
            public void onProcessStarted(int p, int u, int pu, String pk, String n) { }
        });
    }

    /** Encolhe a janela 1 px e devolve: o app refaz as medidas sem reabrir. */
    private static void mede(String pkg) {
        try {
            RootTaskInfo k = find(pkg);
            if (k == null || !k.isVisible || k.getWindowingMode() != PAINEL) return;
            Rect r = new Rect(k.bounds), menor = new Rect(r.left, r.top, r.right, r.bottom - 1);
            tamanho(k, menor);
            h.postDelayed(() -> {
                try {
                    RootTaskInfo n = find(pkg);
                    if (n != null && menor.equals(n.bounds)) tamanho(n, r);
                } catch (Throwable e) { out("E mede " + e); }
            }, 400);
        } catch (Throwable e) { out("E mede " + e); }
    }

    private static void tamanho(RootTaskInfo k, Rect r) throws Exception {
        if (TRANSICAO) { atm.resizeTask(k.taskId, r, 0); return; }
        WindowContainerTransaction t = new WindowContainerTransaction();
        t.setBounds(k.token, r);
        new WindowOrganizer().applyTransaction(t);
    }

    /** Tecla do controle na tela: vai para o app de TV, mesmo que o último toque tenha sido no app ao lado. */
    private static void controle(int k, String pkg) throws Exception {
        semToque();
        for (RootTaskInfo t : atm.getAllRootTaskInfos()) {
            if (t.displayId != 0 || !t.visible || t.getActivityType() != STANDARD) continue;
            if (pkg.equals(owner(t))) break;
            RootTaskInfo a = find(pkg);
            if (a == null) return;
            atm.getClass().getMethod("setFocusedTask", int.class).invoke(atm, a.taskId);
            h.postDelayed(() -> key(k), 80);
            return;
        }
        h.postDelayed(() -> key(k), 80);
    }

    private static Object janelas;
    private static java.lang.reflect.Method modoToque;

    /** Depois de um toque, o Android gasta a primeira tecla só para mostrar de novo o que está selecionado: sai antes do modo de toque. */
    private static void semToque() {
        try {
            if (modoToque == null) {
                Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "window");
                janelas = Class.forName("android.view.IWindowManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
                for (java.lang.reflect.Method m : Class.forName("android.view.IWindowManager").getMethods())
                    if ("setInTouchMode".equals(m.getName())) modoToque = m;
            }
            // do 14 em diante a chamada leva também o número da tela
            if (modoToque.getParameterTypes().length == 1) modoToque.invoke(janelas, false); else modoToque.invoke(janelas, false, 0);
        } catch (Throwable e) { out("E modo toque " + (e.getCause() != null ? e.getCause() : e)); } // a tecla vai assim mesmo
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
            b.putInt("android.activity.windowingMode", TRANSICAO ? PAINEL : FREEFORM);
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
            // no 14, a tarefa de um app que acabou de fechar ainda fica na lista por um instante, já sem tela nenhuma
            if (t.displayId == 0 && t.getActivityType() == STANDARD && own(t) && (!TRANSICAO || t.topActivity != null)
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
        for (int act : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            KeyEvent e = new KeyEvent(now, now, act, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
            // do 14 em diante o InputManager só existe dentro de um app
            if (Build.VERSION.SDK_INT >= 34) InputManagerGlobal.getInstance().injectInputEvent(e, 0);
            else InputManager.getInstance().injectInputEvent(e, 0);
        }
    }

    private static void shell(String s) {
        int sp = s.indexOf(' ', 2);
        out("X " + s.substring(2, sp) + " " + roda(s.substring(sp + 1)));
    }

    static String roda(String cmd) {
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
