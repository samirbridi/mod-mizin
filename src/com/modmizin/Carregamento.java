package com.modmizin;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.os.UserManager;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;


/**
 * Tela de carregamento, por cima de tudo, do início do Android até o Início estar no lugar (barra lateral, motor, topo).
 * A duração do último boot fica no armazenamento que pode ser lido antes de o Android liberar os dados do usuário.
 */
@SuppressLint("ViewConstructor")
final class Carregamento extends View {
    /** Tempo máximo depois de liberado e no total: a tela nunca pode prender a box. */
    private static final long LIMITE = 25000, LIMITE_TOTAL = 90000;
    private static final int W = 1920, H = 984, ENCHE = 350, SOME = 350, FIRME = 400;
    private static Carregamento eu;

    private final boolean previa;
    /** Pixels por medida do desenho: cabe inteiro em qualquer proporção de tela. */
    private final float k;
    private final Paint letra = new Paint(Paint.ANTI_ALIAS_FLAG), traco = Marca.traco();
    private final String versao;
    private final long inicio = SystemClock.uptimeMillis(), previsto;
    private long liberado, certo, fim;
    private boolean ligado;
    private float noFim;

    static SharedPreferences sp(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("carregamento", Context.MODE_PRIVATE);
    }

    static boolean visivel() { return eu != null; }

    static void mostra(Context c, boolean previa) {
        if (eu != null || !Settings.canDrawOverlays(c)) return;
        c = c.getApplicationContext();
        try {
            Carregamento v = new Carregamento(c, previa);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT);
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            p.setFitInsetsTypes(0);
            p.setTitle("ModCarregamento");
            c.getSystemService(WindowManager.class).addView(v, p);
            eu = v;
            Lateral.esconde();
            v.post(v::confere);
        } catch (Exception | OutOfMemoryError e) {
            Log.w("ModCarrega", e.toString());
        }
    }

    private Carregamento(Context c, boolean previa) {
        super(c);
        this.previa = previa;
        versao = Marca.versao(c);
        previsto = previa ? 3000 : sp(c).getLong("duracao", 15000);
        DisplayMetrics d = Tela.real(c);
        k = Math.min(d.widthPixels / (float) W, d.heightPixels / (float) H);
    }

    // ---------------------------------------------------------------- quando termina

    private void confere() {
        if (eu != this || fim > 0) return;
        long agora = SystemClock.uptimeMillis();
        if (previa) {
            if (agora - inicio >= previsto) { termina(); return; }
        } else {
            if (!ligado) ligado = "1".equals(Caixa.prop("sys.boot_completed"));
            if (liberado == 0 && getContext().getSystemService(UserManager.class).isUserUnlocked()) liberado = agora;
            boolean ok = liberado > 0 && noLugar();
            if (!ok) certo = 0;
            else if (certo == 0) certo = agora;
            boolean demorou = liberado > 0 && agora - liberado > LIMITE || agora - inicio > LIMITE_TOTAL;
            if (ok && agora - certo >= FIRME || demorou) {
                Log.i("ModCarrega", (ok ? "pronto" : "limite") + " em " + (agora - inicio) + " ms, liberado em " + (liberado - inicio));
                if (ok) sp(getContext()).edit().putLong("duracao", Math.max(5000, Math.min(40000, (previsto + agora - inicio) / 2))).apply();
                termina();
                return;
            }
        }
        postDelayed(this::confere, 150);
    }

    /** Barra lateral montada, recuo dela aplicado e topo do Android escondido (ou o motor já desistiu dele). */
    private boolean noLugar() {
        Motor m = Motor.get(getContext());
        return Lateral.montada() && m.pronto() && (m.ajustado() || Tela.recuo(getContext()) && dimen("status_bar_height_default") <= 1);
    }

    private int dimen(String n) {
        int id = getResources().getIdentifier(n, "dimen", "android");
        return id == 0 ? 0 : getResources().getDimensionPixelSize(id);
    }

    private void termina() {
        if (fim > 0) return;
        noFim = avanco();
        fim = SystemClock.uptimeMillis();
        int pausa = ENCHE + 150;
        postDelayed(() -> {
            Lateral.revela(SOME);
            animate().alpha(0).setDuration(SOME).withEndAction(this::tira);
        }, pausa);
        // se a animação não rodar, a tela sai mesmo assim
        postDelayed(this::tira, pausa + SOME + 1500);
    }

    private void tira() {
        if (eu != this) return;
        eu = null;
        Lateral.revela(0);
        try { getContext().getSystemService(WindowManager.class).removeViewImmediate(this); } catch (Exception ignored) { }
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP && (previa || liberado > 0 && SystemClock.uptimeMillis() - liberado > 3000)) termina();
        return true;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getWindowInsetsController() != null) getWindowInsetsController().hide(WindowInsets.Type.statusBars());
    }

    // ---------------------------------------------------------------- desenho

    /** De 0 a 1: chega a 0,9 no tempo do último boot e depois só avança devagar, até o fim de verdade. */
    private float avanco() {
        long agora = SystemClock.uptimeMillis();
        if (fim > 0) return noFim + (1 - noFim) * suave((agora - fim) / (float) ENCHE);
        float x = (agora - inicio) / (float) previsto;
        return x < 1 ? .9f * x : .9f + .08f * (1 - (float) Math.exp(1 - x));
    }

    /** O que falta de verdade, não uma sequência ensaiada (só a prévia segue o relógio). */
    private String etapa(float p) {
        if (fim > 0) return "Tudo pronto";
        if (previa) return p < .25f ? "Ligando o Android" : p < .5f ? "Liberando seus dados" : p < .75f ? "Preparando a multitarefa" : "Ajustando a tela";
        if (liberado == 0) return ligado ? "Liberando seus dados" : "Ligando o Android";
        return Motor.get(getContext()).pronto() ? "Ajustando a tela" : "Preparando a multitarefa";
    }

    /** Estimativa pelas últimas vezes que a box ligou. */
    private String falta() {
        if (fim > 0) return "";
        long s = (previsto - (SystemClock.uptimeMillis() - inicio) + 999) / 1000;
        return s > 0 ? "cerca de " + s + " s" : "só mais um instante";
    }

    private void barra(Canvas c, float x, float y, float larga, float p) {
        letra.setColor(0xFF39424A);
        c.drawRoundRect(x, y, x + larga, y + 6, 3, 3, letra);
        letra.setColor(0xFFF0B45A);
        c.drawRoundRect(x, y, x + larga * Math.max(.011f, p), y + 6, 3, 3, letra);
    }

    private static float suave(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    @Override
    protected void onDraw(Canvas c) {
        float p = avanco();
        c.drawColor(0xFF000000);
        c.save();
        c.translate((getWidth() - W * k) / 2, (getHeight() - H * k) / 2);
        c.scale(k, k);
        c.save();
        c.translate((W - Marca.LARGURA) / 2, 250);
        Marca.desenha(c, traco, p);
        c.restore();
        letra.setTextAlign(Paint.Align.CENTER);
        letra.setTypeface(Typeface.DEFAULT);
        letra.setTextSize(30);
        letra.setColor(Marca.TEXTO);
        c.drawText(versao, W / 2f, 420, letra);
        letra.setTextSize(28);
        letra.setColor(0xFF93A0AA);
        c.drawText(Marca.HOBBY, W / 2f, 790, letra);
        c.drawText(Marca.RISCO, W / 2f, 834, letra);
        barra(c, 600, 540, 720, p);
        letra.setTypeface(Typeface.DEFAULT);
        letra.setLetterSpacing(0);
        letra.setTextSize(32);
        letra.setTextAlign(Paint.Align.LEFT);
        letra.setColor(0xFFC3CCD3);
        c.drawText(etapa(p), 600, 600, letra);
        letra.setTextAlign(Paint.Align.RIGHT);
        letra.setColor(0xFFF0B45A);
        letra.setFontFeatureSettings("tnum");
        c.drawText(falta(), 1320, 600, letra);
        letra.setFontFeatureSettings(null);
        c.restore();
        // 30 quadros por segundo bastam e deixam a CPU livre para o Android terminar de ligar
        postInvalidateDelayed(28);
    }
}
