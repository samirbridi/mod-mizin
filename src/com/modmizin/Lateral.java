package com.modmizin;

import android.app.Service;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Barra lateral fixa: relógio, apps, Voltar, Início, divisão e Central. Fica sobre todos os apps. */
public class Lateral extends Service {
    private static final Set<String> FORA = new HashSet<>(Arrays.asList("com.modmizin", "com.android.launcher3",
            "com.android.systemui", "com.sd.factoryconfig", "com.carsyso.main", "com.suding.ota", "com.android.packageinstaller",
            "com.suding.apkinstaller", "com.android.settings", "com.suding.settings"));

    private WindowManager wm;
    private LinearLayout barra, apps;
    private TextView relogio;
    private Sinais sinais;
    private View menu;
    private String desenho = "", tamanho = "";
    private final Map<String, View> marcas = new HashMap<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable muda = this::atualiza;
    private int minutos;
    private static Lateral eu;

    /** Cópias da barra nas telas do MOD ({@link Espelho}). */
    static final Set<View> ESPELHOS = Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** A barra, se estiver à vista. */
    static View barra() { return montada() && eu.barra.getVisibility() == View.VISIBLE ? eu.barra : null; }

    static boolean montada() { return eu != null && eu.barra != null; }

    /** A barra fica acima da tela de carregamento, então sai enquanto ela estiver aberta. */
    static void esconde() { if (montada()) eu.barra.setVisibility(View.INVISIBLE); }

    static void revela(int ms) {
        if (!montada() || eu.barra.getVisibility() == View.VISIBLE) return;
        eu.barra.setVisibility(View.VISIBLE);
        eu.barra.setAlpha(ms > 0 ? 0 : 1);
        if (ms > 0) eu.barra.animate().alpha(1).setDuration(ms);
    }

    private final Runnable tique = new Runnable() {
        @Override public void run() {
            atualiza();
            if (++minutos % (Clima.ligado(Lateral.this) ? 10 : 60) == 0) Luz.posicao(Lateral.this);
            Clima.confere(Lateral.this);
            Luz.confere(Lateral.this);
            Desempenho.trava(Lateral.this);
            h.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 50);
        }
    };

    private final Runnable calor = new Runnable() {
        @Override public void run() {
            Desempenho.calor(Lateral.this, false);
            h.postDelayed(this, 15000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        if (!Mod.ativo(this) || !Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        if (barra == null) {
            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            prepara();
            Paineis.get(this);
            Mod.ouvir(muda);
            monta();
            h.post(tique);
        }
        return START_STICKY;
    }

    /** Ajustes do Android que a divisão precisa. Todos voltam atrás com "settings delete" / "setprop". */
    private void prepara() {
        Motor m = Motor.get(this);
        if (Mod.inicioPendente(this)) m.shell("cmd package set-home-activity com.modmizin/.MainActivity",
                r -> h.postDelayed(() -> Mod.inicioGravado(this), 20000));
        m.shell("settings put global enable_freeform_support 1; settings put global force_resizable_activities 1; "
                + "setprop persist.wm.debug.caption_on_shell true; "
                + "cmd notification allow_listener com.modmizin/com.modmizin.Midia; "
                // ao mudar o launcher padrao a ROM guarda aqui a primeira tela inicial do pacote, que e a de carregamento
                + "pm disable-user --user 0 com.sd.ball >/dev/null 2>&1; case $(getprop persist.vendor.launcher.select) in com.modmizin/*Carrega) setprop persist.vendor.launcher.select com.modmizin/com.modmizin.MainActivity;; esac", null);
        Tela.normal(this);
        Desempenho.inicia(this);
        h.removeCallbacks(calor);
        h.postDelayed(calor, 15000);
        Rede.vigia(this);
        Luz.posicao(this);
        Tela.encaixa(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addDataScheme("package");
        registerReceiver(novoApp, f);
    }

    private final BroadcastReceiver novoApp = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { Controle.esquece(); Tela.encaixa(c); }
    };

    @Override
    public void onDestroy() {
        try { unregisterReceiver(novoApp); } catch (IllegalArgumentException ignored) { }
        h.removeCallbacksAndMessages(null);
        Mod.parar(muda);
        fechaMenu();
        Controle.fecha();
        if (barra != null) try { wm.removeView(barra); } catch (Exception ignored) { }
        barra = null;
        if (eu == this) eu = null;
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (barra == null) return;
        desenho = "";
        String novo = Tela.chave(this);
        if (!novo.equals(tamanho)) {
            tamanho = novo;
            fechaMenu();
            wm.updateViewLayout(barra, lp(Mod.dp(this, Mod.RAIL_DP), ViewGroup.LayoutParams.MATCH_PARENT));
            Motor.get(this).recuo();
            Paineis.get(this).refaz();
        }
        atualiza();
    }

    private WindowManager.LayoutParams lp(int w, int alt) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, alt, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setFitInsetsTypes(0);
        return p;
    }

    private void monta() {
        tamanho = Tela.chave(this);
        barra = Mod.coluna(this);
        barra.setGravity(Gravity.CENTER_HORIZONTAL);
        if (Carregamento.visivel()) barra.setVisibility(View.INVISIBLE);
        barra.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); // as teclas são do app: nada aqui aparece "selecionado"
        wm.addView(barra, lp(Mod.dp(this, Mod.RAIL_DP), ViewGroup.LayoutParams.MATCH_PARENT));
        eu = this;
        atualiza();
    }

    private void atualiza() {
        if (barra == null) return;
        List<String> l = lista();
        boolean tv = Paineis.get(this).tv() != null;
        String novo = l + "|" + Luz.noite(this) + "|" + Sinais.altura(this) + tv;
        if (!novo.equals(desenho)) { desenho = novo; pinta(l); }
        sinais.diz();
        relogio.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        Mod.Tema t = Mod.tema(this);
        Paineis p = Paineis.get(this);
        for (Map.Entry<String, View> e : marcas.entrySet()) {
            int i = p.posicao(e.getKey());
            View v = e.getValue();
            v.setVisibility(i < 0 ? View.INVISIBLE : View.VISIBLE);
            v.setBackground(Mod.caixa(this, i == 0 ? t.acc : t.mut, 3));
            ViewGroup.LayoutParams q = v.getLayoutParams();
            int w = Mod.dp(this, i == 0 ? 46 : i == 1 ? 26 : 10); // grande, médio e pequeno, como na tela
            if (q.width != w) { q.width = w; v.setLayoutParams(q); }
        }
        barra.post(() -> { for (View v : ESPELHOS) v.invalidate(); });
    }

    private void pinta(List<String> l) {
        Mod.Tema t = Mod.tema(this);
        barra.removeAllViews();
        marcas.clear();
        barra.setBackgroundColor(t.rail);
        barra.setPadding(0, Mod.dp(this, 20), 0, Mod.dp(this, 16));
        relogio = Mod.texto(this, "", 26, t.fg, 600);
        relogio.setGravity(Gravity.CENTER);
        relogio.setFontFeatureSettings("tnum");
        barra.addView(relogio, new LinearLayout.LayoutParams(-1, -2));
        sinais = new Sinais(this, t.fg, t.noite ? 0xFFF0B45A : 0xFFC77700, t.mut);
        barra.addView(sinais, new LinearLayout.LayoutParams(-1, Mod.dp(this, Sinais.altura(this))));
        apps = Mod.coluna(this);
        apps.setGravity(Gravity.CENTER);
        for (String pkg : l) {
            LinearLayout b = Mod.coluna(this);
            b.setGravity(Gravity.CENTER);
            ImageView ic = Mod.iconeApp(this, pkg, 56);
            b.addView(ic);
            View m = new View(this);
            LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(Mod.dp(this, 14), Mod.dp(this, 5));
            q.topMargin = Mod.dp(this, 7);
            b.addView(m, q);
            marcas.put(pkg, m);
            b.setBackground(Mod.toque(this, 0, 18));
            b.setContentDescription(Mod.nome(this, pkg));
            b.setOnClickListener(v -> { fechaMenu(); Paineis.get(this).toque(pkg); });
            apps.addView(b, new LinearLayout.LayoutParams(Mod.dp(this, 76), Mod.dp(this, vao(l.size()))));
        }
        barra.addView(apps, new LinearLayout.LayoutParams(-1, 0, 1));
        if (Paineis.get(this).tv() != null) botao(R.drawable.i_controle, "Controle da TV", t, v -> Controle.alterna(this));
        botao(R.drawable.i_back, "Voltar", t, v -> Paineis.get(this).volta());
        botao(R.drawable.i_home, "Início", t, v -> tela("home"));
        if (!Paineis.get(this).basico()) botao(R.drawable.i_split, "Quantos apps na tela", t, v -> menu());
        botao(R.drawable.i_tune, "Central", t, v -> tela("central"));
    }

    private void botao(int res, String nome, Mod.Tema t, View.OnClickListener c) {
        LinearLayout b = Mod.linha(this);
        b.setGravity(Gravity.CENTER);
        b.addView(Mod.icone(this, res, t.fg, 30));
        b.setBackground(Mod.toque(this, 0, 18));
        b.setContentDescription(nome);
        b.setOnClickListener(v -> { if (res != R.drawable.i_split) fechaMenu(); c.onClick(v); });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Mod.dp(this, 72), Mod.dp(this, 62));
        p.topMargin = Mod.dp(this, 6);
        barra.addView(b, p);
    }

    private void tela(String qual) { MainActivity.abre(this, qual); }

    private void fechaMenu() {
        if (menu != null) try { wm.removeView(menu); } catch (Exception ignored) { }
        menu = null;
    }

    private void menu() {
        if (menu != null) { fechaMenu(); return; }
        Mod.Tema t = Mod.tema(this);
        Paineis p = Paineis.get(this);
        LinearLayout m = Mod.linha(this);
        m.setBackground(Mod.caixa(this, t.noite ? 0xFF26313B : 0xFFC9D2D8, 26));
        int e = Mod.dp(this, 12);
        m.setPadding(e, e, e, e);
        for (int k = 1; k <= 3; k++) {
            final int q = k;
            boolean on = p.quantos() == k;
            opcao(m, k + (k == 1 ? " app" : " apps"), on ? t.acc : t.card, on ? t.on : t.fg, v -> { fechaMenu(); p.quantidade(q); });
        }
        if (p.dividido()) opcao(m, "Salvar no Início", t.card, t.fg, v -> {
            fechaMenu();
            List<List<String>> l = Mod.combos(this);
            List<String> n = p.visiveis();
            l.remove(n);
            l.add(0, n);
            Mod.combos(this, l.subList(0, Math.min(3, l.size())));
            Mod.avisa();
            Toast.makeText(this, "Combinação salva na tela inicial", Toast.LENGTH_SHORT).show();
        });
        m.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_OUTSIDE) h.postDelayed(this::fechaMenu, 150);
            return false;
        });
        WindowManager.LayoutParams q = lp(-2, -2);
        q.gravity = Gravity.BOTTOM | Gravity.LEFT;
        q.x = Mod.dp(this, Mod.RAIL_DP + 14);
        q.y = Mod.dp(this, 20);
        m.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        wm.addView(m, q);
        menu = m;
    }

    private void opcao(LinearLayout m, String s, int cor, int fg, View.OnClickListener c) {
        TextView b = Mod.texto(this, s, 25, fg, 600);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.create(Typeface.SANS_SERIF, 600, false));
        b.setPadding(Mod.dp(this, 26), 0, Mod.dp(this, 26), 0);
        b.setBackground(Mod.toque(this, cor, 18));
        b.setOnClickListener(c);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, Mod.dp(this, 72));
        if (m.getChildCount() > 0) p.leftMargin = Mod.dp(this, 10);
        m.addView(b, p);
    }

    /** Quantos ícones cabem entre o relógio e os botões de baixo, para nenhum ficar cortado numa tela baixa. */
    private int lugares() { return Math.max(2, Math.min(6, livre() / 78)); }

    private int livre() {
        return Math.round(Tela.real(this).heightPixels / Tela.escala(this)) - 36 - 36 - Sinais.altura(this) - (Paineis.get(this).tv() == null ? 4 : 5) * 68;
    }

    /** Altura de cada ícone em dp: 84, ou um pouco menos quando a tela é baixa. */
    private int vao(int quantos) { return Math.max(72, Math.min(84, livre() / Math.max(1, quantos))); }

    /** Fixados primeiro (não mudam de lugar) e, no espaço que sobra, os usados há pouco. */
    private List<String> lista() {
        final int max = lugares();
        List<String> r = Mod.fixos(this);
        if (r.size() > max) r = new ArrayList<>(r.subList(0, max));
        for (String p : Paineis.get(this).visiveis()) if (r.size() < max && !r.contains(p)) r.add(p);
        try {
            UsageStatsManager u = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            long n = System.currentTimeMillis();
            Map<String, Long> m = new HashMap<>();
            for (UsageStats x : u.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, n - 12 * 3600000L, n))
                m.merge(x.getPackageName(), x.getLastTimeUsed(), Math::max);
            List<String> o = new ArrayList<>(m.keySet());
            Collections.sort(o, (a, b) -> Long.compare(m.get(b), m.get(a)));
            int extra = 0;
            for (String p : o) {
                if (r.size() >= max || extra >= 2) break;
                if (m.get(p) > n - 12 * 3600000L && !r.contains(p) && !FORA.contains(p) && Mod.abre(this, p)) { r.add(p); extra++; }
            }
        } catch (Exception ignored) { }
        return r;
    }
}
