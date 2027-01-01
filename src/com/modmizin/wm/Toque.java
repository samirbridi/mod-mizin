package com.modmizin.wm;

import android.graphics.Rect;
import android.hardware.input.InputManager;
import android.hardware.input.InputManagerGlobal;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.InputEvent;
import android.view.InputEventReceiver;
import android.view.InputMonitor;
import android.view.MotionEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Observa os toques sem segurá-los: tudo chega ao app normalmente. Um toque simples num app de TV com o vídeo ocupando o
 * espaço todo vira "T pkg x y", que abre o controle na tela. Nas listas, onde o toque já serve para navegar, não faz nada.
 * Só existe enquanto há um app de TV à vista.
 */
final class Toque extends InputEventReceiver {
    private static final long SEGURAR = 400;
    private static final int FOLGA = 24;
    /** O vídeo "ocupa tudo" quando encosta nos dois lados ou em cima e embaixo; filmes largos deixam faixas. */
    private static final float CHEIO = 0.9f;
    private static final Pattern VISTA = Pattern.compile("^( *)(\\S+)\\{\\S+ (.).{5}(.)\\S* \\S+ (-?\\d+),(-?\\d+)-(-?\\d+),(-?\\d+)");
    private static final class Area { String pkg; Rect r; }
    private static List<Area> areas = new ArrayList<>();
    private static Toque eu;
    private static InputMonitor monitor;

    private float x, y;
    private String alvo;
    private boolean simples;
    private FutureTask<Boolean> cheio;

    private Toque(InputMonitor m) { super(m.getInputChannel(), Looper.getMainLooper()); }

    /** "pkg;l;t;r;b[TAB...]" = apps de TV à vista; vazio = nenhum. Sempre na linha principal. */
    static void areas(String s) {
        List<Area> l = new ArrayList<>();
        try {
            if (!s.isEmpty()) for (String k : s.split("\t")) {
                String[] f = k.split(";");
                Area a = new Area();
                a.pkg = f[0];
                a.r = new Rect(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]));
                l.add(a);
            }
            if (!l.isEmpty() && eu == null) {
                monitor = Build.VERSION.SDK_INT >= 34 ? InputManagerGlobal.getInstance().monitorGestureInput("ModToque", 0)
                        : InputManager.getInstance().monitorGestureInput("ModToque", 0);
                eu = new Toque(monitor);
            } else if (l.isEmpty() && eu != null) {
                eu.dispose();
                monitor.dispose();
                eu = null;
            }
        } catch (Throwable e) { // sem a permissão, continua valendo o botão da barra lateral
            ModWm.out("E T " + e);
        }
        areas = l;
    }

    @Override public void onInputEvent(InputEvent e) {
        try {
            if (e instanceof MotionEvent) trata((MotionEvent) e);
        } catch (Throwable t) {
            ModWm.out("E T " + t);
        } finally {
            finishInputEvent(e, false);
        }
    }

    private void trata(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x = e.getRawX();
                y = e.getRawY();
                simples = true;
                cheio = null;
                // perguntado já na descida do dedo: o toque que põe o vídeo em tela cheia não pode contar
                final int px = (int) x, py = (int) y;
                for (Area a : areas) if (a.r.contains(px, py)) {
                    alvo = a.pkg;
                    cheio = new FutureTask<>(() -> video(a, px, py));
                    new Thread(cheio).start();
                    break;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                simples = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getRawX() - x, e.getRawY() - y) > FOLGA) simples = false;
                break;
            case MotionEvent.ACTION_UP:
                if (!simples || cheio == null || e.getEventTime() - e.getDownTime() > SEGURAR) break;
                final FutureTask<Boolean> q = cheio;
                final String volta = alvo + " " + (int) x + " " + (int) y;
                new Thread(() -> {
                    try {
                        if (q.get() && !coberto()) ModWm.out("T " + volta);
                    } catch (Exception t) { ModWm.out("E T " + t); }
                }).start();
                break;
            default:
                break;
        }
    }

    /** Teclado ou notificações por cima? */
    private static boolean coberto() {
        String s = ModWm.roda("dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|InsetsSource .*type=(ITYPE_IME|ime) '");
        return s.contains("visible=true") || s.contains("NotificationShade");
    }

    /** O mesmo que "dumpsys activity pkg", sem abrir outro programa. */
    private static BufferedReader estrutura(String pkg) throws Exception {
        IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "activity");
        ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe();
        b.dumpAsync(p[1].getFileDescriptor(), new String[]{pkg});
        p[1].close();
        return new BufferedReader(new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(p[0])));
    }

    /** A tela aberta do app tem um vídeo visível ocupando o espaço todo, e o dedo não caiu num botão do app por cima dele? */
    private static boolean video(Area a, int px, int py) throws Exception {
        boolean achou = false, botao = false, naTela = false;
        int[] ex = new int[256], ey = new int[256]; // canto de cada nível, na janela do app
        int w = 0, h = 0, oculta = -1;
        try (BufferedReader in = estrutura(a.pkg)) { for (String l; (l = in.readLine()) != null; ) {
            if (l.startsWith("  ACTIVITY ")) { naTela = false; w = 0; oculta = -1; }
            else if (l.startsWith("      mResumed=")) naTela = l.contains("mResumed=true");
            if (!naTela) continue;
            Matcher m = VISTA.matcher(l);
            if (!m.find()) continue;
            int nivel = m.group(1).length();
            if (oculta >= 0 && nivel > oculta) continue; // dentro de algo escondido
            oculta = -1;
            if (!"V".equals(m.group(3))) { oculta = nivel; continue; }
            int vw = Integer.parseInt(m.group(7)) - Integer.parseInt(m.group(5)), vh = Integer.parseInt(m.group(8)) - Integer.parseInt(m.group(6));
            int n2 = Math.min(nivel / 2, 255), vx = Integer.parseInt(m.group(5)), vy = Integer.parseInt(m.group(6));
            ex[n2] = vx + (w == 0 || n2 == 0 ? 0 : ex[n2 - 1]);
            ey[n2] = vy + (w == 0 || n2 == 0 ? 0 : ey[n2 - 1]);
            if (w == 0) { w = Math.max(1, vw); h = Math.max(1, vh); continue; } // a primeira é a janela inteira
            if ("C".equals(m.group(4)) && (long) vw * vh < (long) w * h / 2) {
                float k = (float) w / a.r.width(), tx = (px - a.r.left) * k, ty = (py - a.r.top) * k;
                botao |= tx >= ex[n2] && tx < ex[n2] + vw && ty >= ey[n2] && ty < ey[n2] + vh;
            }
            String n = m.group(2);
            // o Flutter e o Kodi desenham a tela toda numa superfície dessas, também nos menus
            if ((n.contains("TextureView") || n.contains("SurfaceView")) && !n.contains("Flutter") && !n.contains("kodi")
                    && vw > 0 && vh > 0 && (vw >= w * CHEIO || vh >= h * CHEIO)) {
                achou = true;
                botao = false; // o que veio antes está atrás do vídeo
            }
        } }
        return achou && !botao;
    }
}
