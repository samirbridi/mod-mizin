package com.modmizin;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Até três apps na tela, no estilo do Android Auto. s[0] é o principal; os demais ficam à direita.
 * Os toques são sempre do app. Quem muda os apps de lugar é o ícone na barra lateral: o de um app do lado o leva para o
 * lugar principal; o do principal põe em tela cheia e volta; dois toques seguidos levam qualquer um direto à tela cheia. Com
 * um app só à vista, o ícone de outro o põe no lugar dele. O botão de 1, 2 ou 3 apps diz quantos aparecem.
 */
final class Paineis {
    /** Respiro do Waze, que encosta os botões nas bordas quando está largo. */
    private static final int FOLGA = 12;
    private static final int VAO = 12, MAX = 75, DUPLO = 450;
    /** Largura máxima dos apps do lado: um terço de uma tela comum. */
    private static final int LADO = 640;
    /** Modos de janela do Android usados pelo motor. */
    private static final int INTEIRA = 1, PAINEL = 6;
    /** Apps que ficam com o miolo vazio quando o Android os recria em outro tamanho: são reabertos já no tamanho novo. */
    private static final String FRAGEIS = ",com.global.veloplaytv,";
    /** Menor janela que cada app aceita, em pixels. */
    private static final Map<String, Point> MINIMOS = new HashMap<>();
    private static Paineis eu;

    private final Context c;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<String> s;
    private final Set<String> vistos = new HashSet<>();
    /** Último lugar de cada app frágil: 0 = principal, 1 = lateral inteiro, 2 = meio lateral, 3 = tela cheia. */
    private final Map<String, Integer> lugar = new HashMap<>();
    private FrameLayout alca;
    private View guia;
    private int n, pct;
    private boolean cheio, frente;
    /** App que está sozinho na tela sem fazer parte da divisão (aberto pela tela Apps, por exemplo). */
    private String avulso;
    private long mudou, voltei, quando;
    /** Ícone do último toque. */
    private String ultimo;
    /** App de TV à vista, se houver: o que o controle na tela comanda. */
    private Motor.Tarefa tv;
    /** Com dois apps de TV à vista, o último que foi tocado. */
    private String tvTocado;
    private String toques = "T";
    /** Último toque no Voltar. */
    static long tecla;

    private Paineis(Context x) {
        c = x.getApplicationContext();
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        s = Mod.lista(Mod.sp(c).getString("paineis", ""));
        s.removeIf(p -> !Mod.abre(c, p));
        n = Mod.sp(c).getInt("paineis_n", 2);
        pct = Mod.sp(c).getInt("lado_pct", 0);
        Motor.get(c).ouvinte = this::estado;
        Motor.get(c).ligou = () -> { if (frente) desenha(); };
        Mod.ouvir(() -> { if (frente) desenha(); });
    }

    static synchronized Paineis get(Context c) {
        if (eu == null) eu = new Paineis(c);
        return eu;
    }

    int quantos() { return n; }
    int naTela() { return Math.min(n, s.size()); }
    boolean naFrente() { return frente; }
    Motor.Tarefa tv() { return tv; }
    boolean dividido() { return frente && naTela() > 1; }
    List<String> visiveis() { return new ArrayList<>(s.subList(0, naTela())); }

    /** 0 = principal, 1 ou 2 = lateral, -1 = fora da tela (ou atrás de um app em tela cheia). */
    int posicao(String pkg) {
        int i = s.indexOf(pkg);
        return frente && i >= 0 && i < (cheio ? 1 : naTela()) ? i : -1;
    }

    /** Sem acesso à box, ou num Android em que a divisão não foi testada: um app por vez, do jeito comum. */
    boolean basico() { return !Caixa.divisao() || Motor.get(c).desistiu(); }

    /** O primeiro toque já age na hora; o segundo só completa o caminho até a tela cheia. Nenhum dos dois espera pelo outro. */
    void toque(String pkg) { toque(pkg, SystemClock.uptimeMillis()); }

    /** agora = hora em que o dedo tocou, e não a de quando o aviso chegou aqui. */
    void toque(String pkg, long agora) {
        if (basico()) { simples(pkg); return; }
        boolean duplo = pkg.equals(ultimo) && agora - quando < DUPLO, so = frente ? cheio || naTela() == 1 : avulso != null;
        ultimo = duplo ? null : pkg;
        quando = agora;
        int i = s.indexOf(pkg);
        if (i >= naTela()) i = -1;
        if (!frente && pkg.equals(avulso)) {
            // o próprio app que está sozinho: entra na divisão, no lugar principal
            entra(pkg);
            Collections.swap(s, 0, s.indexOf(pkg));
            cheio = false;
        }
        else if (i < 0 && !so && !duplo) { entra(pkg); cheio = false; }
        else if (i != 0) {
            // se o principal não cabe do lado, trocar os dois o cortaria: o outro abre em tela cheia, e de novo volta à divisão
            cheio = so || duplo || largo(s.get(0));
            int j = s.indexOf(pkg);
            if (j < 0 && s.size() < n) s.add(0, pkg);
            else {
                if (j > 0) s.set(j, s.get(0));
                s.set(0, pkg);
            }
        }
        else cheio = frente && naTela() > 1 && (duplo || !cheio);
        aplica();
    }

    /** Voltar: primeiro dentro do app; quando ele não tem mais para onde voltar, vale a tela anterior ({@link #estado}). */
    void volta() {
        tecla = SystemClock.uptimeMillis();
        voltei = frente ? tecla : 0;
        Motor.get(c).manda("K 4");
    }

    /** O Voltar chegou ao fim do app: tela cheia volta à divisão, divisão volta ao Início. */
    void raiz(String pkg) {
        voltei = 0;
        if (!frente || !s.contains(pkg)) return;
        if (cheio && s.size() > 1 && n > 1) { cheio = false; aplica(); }
        else MainActivity.abre(c, "home");
    }

    /** Um app da divisão vai ser reaberto: por um instante, a falta dele não conta como saída. */
    void segura() { mudou = SystemClock.uptimeMillis(); }

    /** Traz de volta a divisão como estava. */
    void retoma() { if (!basico()) aplica(); }

    private void entra(String pkg) {
        int j = s.indexOf(pkg);
        if (s.size() < n) { s.remove(pkg); s.add(pkg); return; }
        if (j >= 0) s.set(j, s.get(n - 1));
        s.set(n - 1, pkg);
    }

    void quantidade(int k) {
        if (basico()) return;
        n = k;
        cheio = false;
        for (String p : Mod.fixos(c)) if (s.size() < k && !s.contains(p)) s.add(p);
        aplica();
    }

    void combo(List<String> l) {
        if (basico()) { simples(l.get(0)); return; }
        s.removeAll(l);
        s.addAll(0, l);
        n = l.size();
        cheio = false;
        aplica();
    }

    /** Leva o app para o lugar principal e entrega um pedido a ele (ex.: rota no Waze). */
    void pedido(String pkg, Intent i) {
        if (basico()) { comum(i); return; }
        int k = s.indexOf(pkg);
        if (k > 0 && k < naTela()) { s.set(k, s.get(0)); s.set(0, pkg); }
        else if (k != 0) { if (k > 0) s.remove(k); s.add(0, pkg); }
        cheio = false;
        aplica();
        Motor.get(c).manda("I " + i.toUri(Intent.URI_INTENT_SCHEME));
    }

    /** Abre um app sozinho em tela cheia, sem mexer na divisão guardada. */
    void sozinho(String pkg) {
        int k = s.indexOf(pkg);
        if (Sobre.viva && k >= 0 && k < naTela()) {
            s.set(k, s.get(0));
            s.set(0, pkg);
            cheio = naTela() > 1;
            aplica();
            return;
        }
        if (!basico() && reabre(pkg, 3, () -> sozinho(pkg))) return;
        esconde();
        String u = Mod.uri(c, pkg);
        if (basico() || !Motor.get(c).pronto()) simples(pkg);
        // os apps da própria box (projeção do celular) esperam a tela inteira
        else if (u != null) Motor.get(c).manda("O " + item(pkg.startsWith("com.suding.") ? INTEIRA : PAINEL, pkg, tudo(), u));
    }

    /** Abre uma tela de outro app (ex.: Wi-Fi do Android) por cima, sem parar os apps da divisão. */
    void sobre(Intent i) {
        ComponentName n = i.resolveActivity(c.getPackageManager());
        if (n == null) { sozinho("com.android.settings"); return; }
        if (!basico() && Motor.get(c).pronto()) Motor.get(c).manda("O " + item(PAINEL, n.getPackageName(), tudo(), i.toUri(Intent.URI_INTENT_SCHEME)));
        else comum(i);
    }

    /** Sem o motor (primeiros segundos depois de ligar), abre do jeito comum para o toque nunca ficar sem resposta. */
    private void simples(String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) comum(i);
    }

    private void comum(Intent i) {
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }

    /** A tela mudou de tamanho ou de densidade: recalcula os painéis abertos. */
    void refaz() {
        MINIMOS.clear();
        if (!basico() && frente && naTela() > 0) aplica();
    }

    /** Chamado ao ir para o Início: some com a alça na hora, sem esperar o sistema avisar. */
    void sai() { mudou = 0; esconde(); }

    private int[] area() {
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return new int[]{Mod.dp(c, Mod.RAIL_DP), Tela.topo(c), m.widthPixels, m.heightPixels};
    }

    private Rect tudo() { int[] a = area(); return new Rect(a[0], a[1], a[2], a[3]); }

    /** Menor parte do principal, em %, para os apps do lado não passarem de LADO. */
    private int min() {
        int[] a = area();
        int w = a[2] - a[0] - Mod.dp(c, VAO);
        return Math.min(MAX, (int) Math.ceil(100f * (w - Mod.dp(c, LADO)) / w));
    }

    private int limita(int p) { return Math.max(min(), Math.min(MAX, p)); }

    private String item(int modo, String pkg, Rect r, String uri) {
        return modo + ";" + pkg + ";" + r.left + ";" + r.top + ";" + r.right + ";" + r.bottom + ";" + (Mod.WAZE.equals(pkg) ? Mod.dp(c, FOLGA) : 0) + ";" + uri;
    }

    /** Espaço do painel i. */
    private Rect espaco(int i, int p) {
        int[] a = area();
        int g = Mod.dp(c, VAO), t = naTela(), corte = a[0] + Math.round((a[2] - a[0] - g) * p / 100f);
        if (i == 0) return new Rect(a[0], a[1], t == 1 ? a[2] : corte, a[3]);
        int meio = t == 3 ? a[1] + (a[3] - a[1]) / 2 : a[3];
        return i == 1 ? new Rect(corte + g, a[1], a[2], meio) : new Rect(corte + g, meio, a[2], a[3]);
    }

    /** O app exige uma janela maior que a do lado? O Android obedece ao app e a janela passaria da borda da tela. */
    private boolean largo(String pkg) {
        Point m = MINIMOS.computeIfAbsent(pkg, p -> {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(p);
            try {
                ActivityInfo.WindowLayout w = i == null ? null : c.getPackageManager().getActivityInfo(i.getComponent(), 0).windowLayout;
                if (w != null) return new Point(w.minWidth, w.minHeight);
            } catch (Exception ignored) { }
            return new Point();
        });
        Rect r = espaco(1, limita(pct));
        return m.x > r.width() || m.y > r.height();
    }

    /** Um app frágil vai mudar de lugar: fecha-o, e quem chamou o abre de novo em seguida. */
    private boolean reabre(String pkg, int novo, Runnable depois) {
        if (!FRAGEIS.contains("," + pkg + ",")) return false;
        Integer antes = lugar.put(pkg, novo);
        if (antes == null || antes == novo || !Motor.get(c).pronto()) return false;
        segura();
        Motor.get(c).shell("am force-stop " + pkg, x -> depois.run());
        return true;
    }

    private void aplica() {
        int t = naTela();
        if (t > 1 && !cheio && !largo(s.get(0)))
            for (int i = 1; i < t; i++) if (largo(s.get(i))) { Collections.swap(s, 0, i); break; }
        for (int i = 0; i < t; i++) if (reabre(s.get(i), i > 0 ? t - 1 : t == 1 || cheio ? 3 : 0, this::aplica)) return;
        Mod.sp(c).edit().putString("paineis", String.join(",", s)).putInt("paineis_n", n).putInt("lado_pct", pct).apply();
        if (t == 0) return;
        pct = limita(pct);
        StringBuilder b = new StringBuilder("P ");
        for (int i = 0; i < t; i++) {
            String u = Mod.uri(c, s.get(i));
            if (u == null) { s.remove(i); aplica(); return; }
            // atrás de um app em tela cheia, o que não cabe do lado espera no lugar grande: do lado, ele e o motor brigariam pelo tamanho
            boolean inteira = t == 1 || cheio && i == 0;
            if (i > 0) b.append('\t');
            b.append(item(PAINEL, s.get(i), inteira ? tudo() : espaco(cheio && largo(s.get(i)) ? 0 : i, pct), u));
        }
        if (!Motor.get(c).pronto()) simples(s.get(0));
        Motor.get(c).manda(b.toString());
        mudou = SystemClock.uptimeMillis();
        vistos.clear();
        frente = true;
        Sobre.fecha();
        desenha();
        Mod.avisa();
        h.removeCallbacks(confere);
        h.postDelayed(confere, 900);
        h.postDelayed(confere, 4000);
    }

    private final Runnable confere = new Runnable() {
        @Override public void run() { Motor.get(c).manda("Q"); }
    };

    private List<Motor.Tarefa> ultimas = new ArrayList<>();

    /** O controle passa a comandar este app de TV. */
    void tvTocado(String pkg) {
        if (pkg.equals(tvTocado)) return;
        tvTocado = pkg;
        achaTv(ultimas);
    }

    private void achaTv(List<Motor.Tarefa> l) {
        Motor.Tarefa a = null;
        StringBuilder z = new StringBuilder("T");
        List<Rect> antes = new ArrayList<>();
        for (Motor.Tarefa t : l) {
            if (!t.visivel) continue;
            if (t.tipo != 1 || t.pkg.equals(c.getPackageName())) break;
            boolean coberta = false;
            for (Rect r : antes) coberta |= r.contains(t.r);
            if (!coberta && Controle.deTv(c, t.pkg)) {
                if (a == null || t.pkg.equals(tvTocado)) a = t;
                z.append(z.length() == 1 ? ' ' : '\t').append(t.pkg).append(';').append(t.r.left).append(';').append(t.r.top)
                        .append(';').append(t.r.right).append(';').append(t.r.bottom);
            }
            antes.add(t.r);
        }
        boolean mudou = a == null ? tv != null : tv == null || !a.pkg.equals(tv.pkg) || !a.r.equals(tv.r);
        tv = a;
        ultimas = l;
        if (!z.toString().equals(toques)) Motor.get(c).toques(toques = z.toString());
        if (mudou) { Controle.confere(c); Mod.avisa(); }
    }

    private void estado(List<Motor.Tarefa> l) {
        if (basico()) return;
        achaTv(l);
        long dt = SystemClock.uptimeMillis() - mudou;
        Motor.Tarefa topo = null;
        Set<String> agora = new HashSet<>();
        for (Motor.Tarefa t : l) {
            if (!t.visivel) continue;
            if (topo == null) topo = t;
            if (t.tipo == 1) agora.add(t.pkg);
        }
        List<String> v = visiveis();
        boolean meu = topo != null && topo.tipo == 1 && v.contains(topo.pkg) && (v.size() == 1 || topo.modo != INTEIRA);
        if (dt < 850) { for (String p : v) if (agora.contains(p)) vistos.add(p); return; }
        avulso = !meu && topo != null && topo.tipo == 1 && !topo.pkg.equals(c.getPackageName()) ? topo.pkg : null;
        // um app do painel abriu outro (ex.: Waze chamou o Spotify): ele entra no lugar do lateral
        if (topo != null && topo.tipo == 1 && !meu && frente && Mod.abre(c, topo.pkg) && !topo.pkg.equals(c.getPackageName())) {
            entra(topo.pkg);
            cheio = false;
            aplica();
            return;
        }
        if (SystemClock.uptimeMillis() - voltei < 2500 && v.size() > 1) {
            boolean saiu = false;
            for (String p : v) if (vistos.contains(p) && !agora.contains(p)) saiu = true;
            if (saiu) {
                voltei = 0;
                if (cheio) { cheio = false; aplica(); }
                else MainActivity.abre(c, "home");
                return;
            }
        }
        if (meu && !cheio && v.size() > 1) {
            boolean tirou = false;
            for (String p : v) if (vistos.contains(p) && !agora.contains(p)) { s.remove(p); tirou = true; }
            if (tirou) { aplica(); return; }
        }
        for (String p : v) if (agora.contains(p)) vistos.add(p);
        if (meu != frente) {
            frente = meu;
            if (meu) desenha(); else esconde();
            Mod.avisa();
        }
    }

    // ---- a única barra de ajuste

    static WindowManager.LayoutParams lp(int x, int y, int w, int alt) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, alt, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = x;
        p.y = y;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setFitInsetsTypes(0);
        p.windowAnimations = 0;
        return p;
    }

    private void tira(View v) { if (v != null) try { wm.removeViewImmediate(v); } catch (Exception ignored) { } }

    private void esconde() {
        boolean era = frente;
        frente = false;
        limpa();
        if (era) Mod.avisa();
    }

    private void limpa() {
        tira(guia);
        guia = null;
        if (alca != null) alca.setVisibility(View.GONE);
    }

    /** A divisória é uma janela só, reaproveitada: criar e destruir uma a cada troca custa tempo e, no Android 14 e 15, podia travar a barra. */
    private void desenha() {
        if (naTela() > 1 && !cheio) alca();
        else if (alca != null) alca.setVisibility(View.GONE);
    }

    private int meioAlca(int p) { return espaco(0, p).right + Mod.dp(c, VAO) / 2; }

    private void alca() {
        int w = Mod.dp(c, 44), alt = Mod.dp(c, 172);
        Mod.Tema k = Mod.tema(c);
        if (alca != null) {
            int[] a = area();
            WindowManager.LayoutParams p = (WindowManager.LayoutParams) alca.getLayoutParams();
            p.x = meioAlca(pct) - w / 2;
            p.y = (a[1] + a[3] - alt) / 2;
            alca.getChildAt(0).setBackground(Mod.caixa(c, k.acc, 5));
            alca.setVisibility(View.VISIBLE);
            try { wm.updateViewLayout(alca, p); return; }
            catch (Exception e) { alca = null; }
        }
        FrameLayout f = new FrameLayout(c);
        View b = new View(c);
        b.setBackground(Mod.caixa(c, k.acc, 5));
        f.addView(b, new FrameLayout.LayoutParams(Mod.dp(c, 10), Mod.dp(c, 150), Gravity.CENTER));
        f.setContentDescription("Ajustar tamanho");
        int[] a = area().clone();
        WindowManager.LayoutParams p = lp(meioAlca(pct) - w / 2, (a[1] + a[3] - alt) / 2, w, alt);
        final int[] novo = {pct};
        f.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    System.arraycopy(area(), 0, a, 0, a.length);
                    novo[0] = pct;
                    guia = new View(c);
                    guia.setBackgroundColor(Mod.tema(c).acc);
                    wm.addView(guia, lp(meioAlca(pct) - Mod.dp(c, 2), a[1], Mod.dp(c, 4), a[3] - a[1]));
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    novo[0] = limita(Math.round((e.getRawX() - a[0]) * 100f / (a[2] - a[0])));
                    int m = meioAlca(novo[0]);
                    p.x = m - w / 2;
                    WindowManager.LayoutParams q = (WindowManager.LayoutParams) guia.getLayoutParams();
                    q.x = m - Mod.dp(c, 2);
                    wm.updateViewLayout(f, p);
                    wm.updateViewLayout(guia, q);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    tira(guia);
                    guia = null;
                    if (novo[0] != pct) { pct = novo[0]; aplica(); }
                    return true;
                default:
                    return false;
            }
        });
        wm.addView(f, p);
        alca = f;
    }
}
