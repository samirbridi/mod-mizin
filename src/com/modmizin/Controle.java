package com.modmizin;

import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.HashMap;
import java.util.Map;

/**
 * Controle remoto na tela. Os apps feitos para TV ignoram o toque durante o vídeo: linha do tempo, legenda e idioma só abrem
 * com as teclas do controle. Aparece com um toque no vídeo ou pelo botão da barra lateral, que só existe com um app de TV à
 * vista, e some sozinho ou com outro toque no vídeo.
 */
final class Controle {
    private static final long SOME = 12000, SEGURA = 420, REPETE = 130;
    private static final int BOTAO = 82, VAO = 8;
    private static final Map<String, Boolean> TV = new HashMap<>();
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static final Runnable SAI = Controle::fecha;
    private static View painel;
    /** Onde o controle está, ou estava ao fechar. */
    private static Rect area = new Rect();
    private static long fechou;

    private Controle() { }

    static boolean deTv(Context c, String pkg) {
        return TV.computeIfAbsent(pkg, p -> c.getPackageManager().getLeanbackLaunchIntentForPackage(p) != null);
    }

    static void esquece() { TV.clear(); }

    static void alterna(Context c) { if (painel != null) fecha(); else abre(c); }

    /** Toque no vídeo. O mesmo toque também chega aqui quando é num botão do controle ou na barra lateral: aí não conta. */
    static void toque(Context c, String pkg, int x, int y) {
        if (x < Mod.dp(c, Mod.RAIL_DP)) return;
        if (painel != null) area = area();
        // o aviso do toque no X chega logo depois de o controle fechar
        if ((painel != null || SystemClock.uptimeMillis() - fechou < 700) && area.contains(x, y)) return;
        boolean outro = Paineis.get(c).tv() == null || !pkg.equals(Paineis.get(c).tv().pkg);
        Paineis.get(c).tvTocado(pkg);
        if (painel == null) abre(c); else if (!outro) fecha();
    }

    static void fecha() {
        h.removeCallbacksAndMessages(null);
        if (painel != null) {
            area = area();
            fechou = SystemClock.uptimeMillis();
        }
        if (painel != null) try { gerente(painel.getContext()).removeView(painel); } catch (Exception ignored) { }
        painel = null;
    }

    private static Rect area() {
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) painel.getLayoutParams();
        return new Rect(p.x, p.y, p.x + p.width, p.y + p.height);
    }

    /** O app de TV saiu ou mudou de lugar. */
    static void confere(Context c) {
        if (painel == null) return;
        Motor.Tarefa t = Paineis.get(c).tv();
        if (t == null) fecha();
        else gerente(c).updateViewLayout(painel, lugar(c, t.r));
    }

    private static WindowManager gerente(Context c) { return (WindowManager) c.getSystemService(Context.WINDOW_SERVICE); }

    /** À esquerda do app e um pouco acima do meio: embaixo ficam a linha do tempo e as opções, à direita as listas. */
    private static WindowManager.LayoutParams lugar(Context c, Rect r) {
        int lado = Mod.dp(c, 3 * BOTAO + 4 * VAO + 8), m = Mod.dp(c, 12);
        int y = r.top + Math.max(m, (r.height() - lado) / 2 - Mod.dp(c, 90));
        // aberto por fora do painel, o app ocupa a tela inteira e passa por baixo da barra lateral
        return Paineis.lp(Math.max(r.left, Mod.dp(c, Mod.RAIL_DP)) + m, y, lado, lado);
    }

    private static void abre(Context c) {
        Motor.Tarefa a = Paineis.get(c).tv();
        if (a == null) return;
        Mod.Tema t = Mod.tema(c);
        LinearLayout v = Mod.coluna(c);
        v.setGravity(Gravity.CENTER);
        v.setBackground(Mod.caixa(c, t.noite ? 0xE626313B : 0xE6C9D2D8, 30));
        linha(c, v, texto(c, t, "Menu", KeyEvent.KEYCODE_MENU), seta(c, t, "Para cima", 0, KeyEvent.KEYCODE_DPAD_UP), fechar(c, t));
        linha(c, v, seta(c, t, "Para a esquerda", 270, KeyEvent.KEYCODE_DPAD_LEFT), texto(c, t, "OK", KeyEvent.KEYCODE_DPAD_CENTER),
                seta(c, t, "Para a direita", 90, KeyEvent.KEYCODE_DPAD_RIGHT));
        linha(c, v, icone(c, t, R.drawable.i_back, "Voltar", KeyEvent.KEYCODE_BACK), seta(c, t, "Para baixo", 180, KeyEvent.KEYCODE_DPAD_DOWN),
                icone(c, t, R.drawable.i_toca, "Tocar ou pausar", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        v.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); // as teclas são do app: nada aqui aparece "selecionado"
        gerente(c).addView(v, lugar(c, a.r));
        painel = v;
        h.postDelayed(SAI, SOME);
    }

    private static void linha(Context c, LinearLayout v, View... bs) {
        LinearLayout l = Mod.linha(c);
        for (View b : bs) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Mod.dp(c, BOTAO), Mod.dp(c, BOTAO));
            p.setMargins(Mod.dp(c, VAO / 2f), Mod.dp(c, VAO / 2f), Mod.dp(c, VAO / 2f), Mod.dp(c, VAO / 2f));
            l.addView(b, p);
        }
        v.addView(l);
    }

    private static View texto(Context c, Mod.Tema t, String s, int tecla) {
        boolean ok = tecla == KeyEvent.KEYCODE_DPAD_CENTER;
        LinearLayout b = caixa(c, s, ok ? t.acc : 0, tecla);
        b.addView(Mod.texto(c, s, ok ? 28 : 22, ok ? t.on : t.fg, 600));
        return b;
    }

    private static View seta(Context c, Mod.Tema t, String nome, int giro, int tecla) {
        LinearLayout b = caixa(c, nome, t.card, tecla);
        ImageView i = Mod.icone(c, R.drawable.i_seta, t.fg, 40);
        i.setRotation(giro);
        b.addView(i);
        return b;
    }

    private static View icone(Context c, Mod.Tema t, int res, String nome, int tecla) {
        LinearLayout b = caixa(c, nome, 0, tecla);
        b.addView(Mod.icone(c, res, t.fg, 32));
        return b;
    }

    private static View fechar(Context c, Mod.Tema t) {
        View b = icone(c, t, R.drawable.i_x, "Fechar o controle", 0);
        b.setOnTouchListener(null);
        b.setOnClickListener(v -> fecha());
        return b;
    }

    /** As setas repetem enquanto seguradas, para avançar no filme. */
    private static LinearLayout caixa(Context c, String nome, int cor, int tecla) {
        LinearLayout b = Mod.linha(c);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Mod.toque(c, cor, 22));
        b.setContentDescription(nome);
        boolean repete = tecla >= KeyEvent.KEYCODE_DPAD_UP && tecla <= KeyEvent.KEYCODE_DPAD_RIGHT;
        Runnable manda = new Runnable() {
            @Override public void run() {
                Motor.Tarefa a = Paineis.get(c).tv();
                if (a == null) { fecha(); return; }
                Motor.get(c).manda("C " + tecla + " " + a.pkg);
                if (repete) h.postDelayed(this, REPETE);
            }
        };
        b.setOnTouchListener((v, e) -> {
            int q = e.getActionMasked();
            if (q == MotionEvent.ACTION_DOWN) {
                h.removeCallbacks(SAI);
                v.setPressed(true);
                manda.run();
                h.removeCallbacks(manda);
                if (repete) h.postDelayed(manda, SEGURA);
            } else if (q == MotionEvent.ACTION_UP || q == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                h.removeCallbacks(manda);
                h.removeCallbacks(SAI);
                h.postDelayed(SAI, SOME);
            }
            return true;
        });
        return b;
    }
}
