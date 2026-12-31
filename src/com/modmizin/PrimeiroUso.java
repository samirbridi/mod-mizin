package com.modmizin;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.modmizin.wm.Desfaz;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * O ícone do app. Na primeira vez mostra a box, o fundo e os apps; nada muda na box até "Ligar o MOD". Antes disso a tela
 * inicial e a de abertura ficam desativadas, para o Android nem as oferecer.
 */
public final class PrimeiroUso extends Activity {
    private static final Mod.Tema T = Mod.NOITE;
    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout raiz;
    private int passo = 1;
    private boolean ligando;
    private List<String> escolhidos;

    /** A densidade de fábrica foi feita para outra tela e deixa tudo grande demais: aqui vale a do MOD. */
    @Override
    protected void attachBaseContext(Context b) {
        super.attachBaseContext(b);
        Configuration c = new Configuration();
        c.densityDpi = Tela.ideal(Tela.real(b));
        applyOverrideConfiguration(c);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Mod.ativo(this)) { entra(); return; }
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(T.bg);
        raiz.setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setContentView(raiz);
        passo = aceito() ? 1 : 0;
        if (b != null) passo = b.getInt("passo", passo);
        mostra();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("passo", passo); }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy(); }

    @Override
    public void onBackPressed() {
        if (ligando) return;
        if (passo > 1) { passo--; mostra(); } else finish();
    }

    @Override
    protected void onActivityResult(int q, int res, Intent d) {
        super.onActivityResult(q, res, d);
        Foto.chegou(this, q, res, d, this::mostra);
    }

    private void entra() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    // ---------------------------------------------------------------- peças

    private int dp(float v) { return Mod.dp(this, v); }
    private TextView txt(CharSequence s, float tam, int cor, int peso) { return Mod.texto(this, s, tam, cor, peso); }

    private LinearLayout.LayoutParams lp(int w, int alt, float peso, int esq, int topo) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, alt > 0 ? dp(alt) : alt, peso);
        p.leftMargin = dp(esq);
        p.topMargin = dp(topo);
        return p;
    }

    private TextView botao(String s, boolean forte, View.OnClickListener c) {
        TextView b = txt(s, 30, forte ? T.on : T.fg, forte ? 600 : 500);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(forte ? 64 : 48), 0, dp(forte ? 64 : 48), 0);
        b.setBackground(Mod.toque(this, forte ? T.acc : T.chip, 24));
        b.setOnClickListener(c);
        return b;
    }

    private void mostra() {
        raiz.removeAllViews();
        if (passo == 0) { raiz.addView(aviso(), -1, -1); return; }
        LinearLayout c = Mod.coluna(this);
        c.setPadding(dp(112), dp(72), dp(112), dp(60));
        c.setFocusableInTouchMode(true);
        c.addView(txt("MOD Mizin · passo " + passo + " de 3", 26, T.acc, 400));
        c.addView(txt(titulo(), 62, T.fg, 400), lp(-2, -2, 0, 0, 14));
        c.addView(passo == 1 ? box() : passo == 2 ? fundos() : apps(), lp(-1, 0, 1, 0, 38));
        LinearLayout p = Mod.linha(this);
        p.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        if (passo == 1) {
            boolean pode = pode();
            p.addView(botao(pode ? "Agora não" : "Fechar", !pode, v -> finish()), lp(-2, 88, 0, 0, 0));
            if (pode) p.addView(botao("Continuar", true, v -> { passo = 2; mostra(); }), lp(-2, 88, 0, 24, 0));
        } else if (passo == 2) {
            p.addView(botao("Voltar", false, v -> onBackPressed()), lp(-2, 88, 0, 0, 0));
            p.addView(botao("Continuar", true, v -> { passo = 3; mostra(); }), lp(-2, 88, 0, 24, 0));
        } else {
            p.addView(botao("Voltar", false, v -> onBackPressed()), lp(-2, 88, 0, 0, 0));
            p.addView(botao("Ligar o MOD", true, v -> liga()), lp(-2, 88, 0, 24, 0));
        }
        c.addView(p, lp(-1, 88, 0, 0, 32));
        raiz.addView(c, -1, -1);
        c.requestFocus();
    }

    // ---------------------------------------------------------------- aviso

    /** O aceite vale para a versão lida: se o texto mudar, subir o número faz o app perguntar de novo. */
    private static final int AVISO = 1;

    private boolean aceito() { return Mod.sp(this).getInt("aviso_aceito", 0) >= AVISO; }

    private View aviso() {
        LinearLayout c = Mod.coluna(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(112), dp(130), dp(112), dp(60));
        c.setFocusableInTouchMode(true);
        c.addView(Marca.view(this), lp(-1, 150, 0, 0, 0));
        c.addView(txt(Marca.versao(this), 30, T.mut, 400), lp(-2, -2, 0, 0, 26));
        c.addView(frase(Marca.HOBBY, T.fg), lp(1240, -2, 0, 0, 64));
        c.addView(frase("Você usa este MOD por sua conta e risco. O autor não se responsabiliza por nenhum dano ao equipamento, perda de dados ou de garantia. Ao continuar, você assume essas consequências.", T.mut), lp(1240, -2, 0, 0, 28));
        c.addView(new View(this), lp(-1, 0, 1, 0, 0));
        LinearLayout p = Mod.linha(this);
        p.setGravity(Gravity.CENTER);
        p.addView(botao("Sair", false, v -> finish()), lp(-2, 88, 0, 0, 0));
        p.addView(botao("Li e aceito", true, v -> { Mod.sp(this).edit().putInt("aviso_aceito", AVISO).apply(); passo = 1; mostra(); }), lp(-2, 88, 0, 24, 0));
        c.addView(p, lp(-1, 88, 0, 0, 0));
        return c;
    }

    private TextView frase(String s, int cor) {
        TextView v = txt(s, 32, cor, 400);
        v.setGravity(Gravity.CENTER);
        v.setLineSpacing(0, 1.3f);
        return v;
    }

    private boolean pode() { return Caixa.divisao() && !Caixa.oraDrive(this); }

    private String titulo() {
        if (passo == 2) return "Escolha o fundo";
        if (passo == 3) return "Escolha os apps da barra";
        if (Caixa.oraDrive(this)) return "Já existe outra versão nesta box";
        if (!Caixa.divisao()) return "Ainda não testado neste Android";
        return Caixa.carlinkit(this) ? "Sua box é compatível" : "Não reconheci esta box";
    }

    // ---------------------------------------------------------------- passo 1

    private View box() {
        LinearLayout l = new LinearLayout(this);
        LinearLayout e = Mod.coluna(this);
        e.setBackground(Mod.caixa(this, T.card, 28));
        e.setPadding(dp(44), dp(20), dp(44), dp(30));
        DisplayMetrics m = Tela.real(this);
        dado(e, "Processador", Caixa.processador());
        dado(e, "Sistema", "Android " + Build.VERSION.RELEASE);
        dado(e, "Tela do carro", m.widthPixels + " × " + m.heightPixels);
        dado(e, "Espaço livre", Environment.getDataDirectory().getUsableSpace() / 1000000000L + " GB");
        TextView n = txt(Caixa.oraDrive(this) ? "As duas disputariam a tela inicial e a barra lateral. Remova a outra antes de usar esta."
                : !Caixa.divisao() ? "Esta versão do MOD só foi testada no Android 13. Nada foi alterado na sua box."
                : !Caixa.carlinkit(this) ? "Não achei os apps da Carlinkit aqui. Você pode tentar: se a box não liberar o acesso, nada muda."
                : "O sistema original não é alterado. Para voltar ao que era, basta remover o MOD.", 26, T.mut, 400);
        n.setLineSpacing(0, 1.25f);
        e.addView(n, lp(-1, -2, 0, 0, 34));
        l.addView(e, lp(0, -1, 1, 0, 0));
        LinearLayout d = Mod.coluna(this);
        d.setPadding(0, dp(4), 0, 0);
        boolean on = pode();
        String nao = "Não vai ligar";
        item(d, "Tela inicial e barra lateral", on ? "Vai ligar" : nao, on);
        item(d, "Até 3 apps na mesma tela", on ? "Vai ligar" : nao, on);
        item(d, "Tela de abertura", on ? "Vai ligar" : nao, on);
        boolean v = on && Caixa.velocidade();
        item(d, "Mais velocidade", v ? "Testado neste processador. Você liga na Central." : on ? "Ainda não testado neste processador. Fica desligado." : nao, v);
        l.addView(d, lp(0, -1, 1, 48, 0));
        return l;
    }

    private void dado(LinearLayout c, String a, String b) {
        LinearLayout l = Mod.linha(this);
        l.addView(txt(a, 30, T.mut, 400), lp(0, -2, 1, 0, 0));
        l.addView(txt(b, 30, T.fg, 500));
        c.addView(l, lp(-1, 84, 0, 0, 0));
        View v = new View(this);
        v.setBackgroundColor(0xFF2A3641);
        c.addView(v, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
    }

    private void item(LinearLayout c, String a, String b, boolean on) {
        LinearLayout l = Mod.linha(this);
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Mod.caixa(this, on ? T.acc : T.chip, 26));
        if (on) f.addView(Mod.icone(this, R.drawable.i_ok, T.on, 30), new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        l.addView(f, lp(52, 52, 0, 0, 0));
        LinearLayout x = Mod.coluna(this);
        x.addView(txt(a, 30, T.fg, 500));
        x.addView(txt(b, 24, T.mut, 400), lp(-2, -2, 0, 0, 6));
        l.addView(x, lp(0, -2, 1, 22, 0));
        c.addView(l, lp(-1, 92, 0, 0, 0));
    }

    // ---------------------------------------------------------------- passo 2

    private View fundos() {
        LinearLayout g = Mod.coluna(this), l = null;
        String on = Mod.sp(this).getString("fundo", Desenho.ESTRADA);
        int n = 0;
        for (String[] k : Desenho.FUNDOS) {
            ImageView v = quadro();
            v.setImageBitmap(Desenho.miniatura(this, k[0], true, dp(320), dp(192)));
            if (n % 5 == 0) g.addView(l = new LinearLayout(this), lp(-1, 0, 1, 0, n > 0 ? 24 : 0));
            l.addView(opcao(v, k[1], k[0].equals(on), () -> { Mod.sp(this).edit().putString("fundo", k[0]).apply(); mostra(); }), lp(0, -1, 1, n++ % 5 > 0 ? 24 : 0, 0));
        }
        boolean tem = Foto.arquivo(this).exists();
        ImageView v = quadro();
        if (tem) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            v.setImageBitmap(BitmapFactory.decodeFile(Foto.arquivo(this).getAbsolutePath(), o));
        } else {
            v.setBackgroundColor(T.card);
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            v.setPadding(0, dp(64), 0, dp(64));
            v.setImageResource(R.drawable.i_image);
            v.setImageTintList(android.content.res.ColorStateList.valueOf(T.mut));
        }
        l.addView(opcao(v, tem ? "Trocar a sua foto" : "Uma foto sua", Desenho.FOTO.equals(on), () -> Foto.pede(this)), lp(0, -1, 1, 24, 0));
        return g;
    }

    private ImageView quadro() {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View x, Outline u) { u.setRoundRect(0, 0, x.getWidth(), x.getHeight(), dp(28)); }
        });
        v.setClipToOutline(true);
        return v;
    }

    private View opcao(ImageView v, String nome, boolean on, Runnable toque) {
        LinearLayout c = Mod.coluna(this);
        FrameLayout f = new FrameLayout(this);
        f.addView(v, -1, -1);
        if (on) {
            GradientDrawable g = Mod.caixa(this, Color.TRANSPARENT, 28);
            g.setStroke(dp(6), T.acc);
            f.setForeground(g);
        }
        c.addView(f, lp(-1, 0, 1, 0, 0));
        TextView n = txt(nome, 26, on ? T.acc : T.fg, 500);
        c.addView(n, lp(-2, -2, 0, 0, 12));
        c.setContentDescription(nome + (on ? ", escolhido" : ""));
        c.setOnClickListener(x -> toque.run());
        return c;
    }

    // ---------------------------------------------------------------- passo 3

    private View apps() {
        PackageManager pm = getPackageManager();
        Map<String, String> m = new LinkedHashMap<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (!r.activityInfo.packageName.equals(getPackageName())) m.putIfAbsent(r.activityInfo.packageName, r.loadLabel(pm).toString());
        if (escolhidos == null) escolhidos = Mod.fixos(this);
        List<String> l = new ArrayList<>(m.keySet());
        // os já escolhidos primeiro, para a pessoa ver o que vem marcado
        Collections.sort(l, Comparator.comparing((String p) -> !escolhidos.contains(p)).thenComparing(p -> m.get(p).toLowerCase(Locale.ROOT)));
        LinearLayout c = Mod.coluna(this);
        TextView n = txt("", 26, T.mut, 400);
        c.addView(n);
        Runnable conta = () -> n.setText(escolhidos.size() + " de 6 escolhidos. Dá para mudar depois: segure o dedo no app, na tela Apps.");
        conta.run();
        GridLayout g = new GridLayout(this);
        g.setColumnCount(8);
        for (int i = 0; i < l.size(); i++) {
            String p = l.get(i);
            LinearLayout b = Mod.coluna(this);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(8), 0, dp(8), 0);
            b.addView(Mod.iconeApp(this, p, 76));
            TextView t = txt(m.get(p), 22, T.fg, 500);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER);
            b.addView(t, lp(-1, -2, 0, 0, 12));
            Runnable pinta = () -> {
                boolean on = escolhidos.contains(p);
                GradientDrawable q = Mod.caixa(this, on ? T.card : Color.TRANSPARENT, 22);
                if (on) q.setStroke(dp(4), T.acc);
                b.setBackground(q);
                b.setContentDescription(m.get(p) + (on ? ", escolhido" : ""));
            };
            pinta.run();
            b.setOnClickListener(v -> {
                if (escolhidos.contains(p)) escolhidos.remove(p);
                else if (escolhidos.size() < 6) escolhidos.add(p);
                else { Toast.makeText(this, "A barra já tem seis apps", Toast.LENGTH_SHORT).show(); return; }
                pinta.run();
                conta.run();
            });
            GridLayout.LayoutParams q = new GridLayout.LayoutParams(GridLayout.spec(i / 8), GridLayout.spec(i % 8, 1f));
            q.width = 0;
            q.height = dp(160);
            q.setMargins(dp(6), dp(6), dp(6), dp(6));
            g.addView(b, q);
        }
        ScrollView s = new ScrollView(this);
        s.addView(g, -1, -2);
        c.addView(s, lp(-1, 0, 1, 0, 24));
        return c;
    }

    // ---------------------------------------------------------------- ligar

    private void aviso(String titulo, String texto, boolean botoes) {
        raiz.removeAllViews();
        LinearLayout c = Mod.coluna(this);
        c.setGravity(Gravity.CENTER);
        c.addView(txt(titulo, 56, T.fg, 400), lp(-2, -2, 0, 0, 0));
        TextView x = txt(texto, 28, T.mut, 400);
        x.setGravity(Gravity.CENTER);
        x.setLineSpacing(0, 1.3f);
        c.addView(x, lp(1100, -2, 0, 0, 24));
        if (botoes) {
            LinearLayout l = Mod.linha(this);
            l.addView(botao("Fechar", false, v -> finish()), lp(-2, 88, 0, 0, 0));
            l.addView(botao("Tentar de novo", true, v -> liga()), lp(-2, 88, 0, 24, 0));
            c.addView(l, lp(-2, 88, 0, 0, 48));
        }
        raiz.addView(c, -1, -1);
    }

    private void liga() {
        if (ligando) return;
        ligando = true;
        Mod.fixos(this, escolhidos);
        aviso("Ligando o MOD", "Pedindo acesso à sua box. Pode levar até um minuto.", false);
        Motor m = Motor.get(this);
        m.tenta();
        h.post(new Runnable() {
            @Override public void run() {
                if (m.pronto()) { prepara(m); return; }
                if (m.desistiu()) {
                    ligando = false;
                    aviso("Esta box não liberou o acesso", "Nada foi alterado. Reinicie a box e tente de novo. Se continuar assim, este modelo ainda não é compatível.", true);
                    return;
                }
                h.postDelayed(this, 400);
            }
        });
    }

    /** Primeiro guarda como a box estava; só depois muda alguma coisa. */
    private void prepara(Motor m) {
        m.shell(Desfaz.GUARDA + " && echo guardado", r -> {
            if (!r.contains("guardado")) {
                ligando = false;
                aviso("Não consegui guardar os ajustes de fábrica", "Sem essa cópia o MOD não liga. Nada foi alterado.", true);
                return;
            }
            Desenho.sp(this).edit().putBoolean("ativo", true).commit();
            for (Class<?> k : new Class<?>[]{MainActivity.class, Carrega.class})
                getPackageManager().setComponentEnabledSetting(new ComponentName(this, k), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            String p = getPackageName();
            m.shell("appops set " + p + " SYSTEM_ALERT_WINDOW allow; appops set " + p + " GET_USAGE_STATS allow; "
                    + "cmd package set-home-activity " + p + "/.MainActivity; sleep 1", x -> {
                m.ajustes();
                // dá tempo de a barra e o recuo dela entrarem antes de mostrar a tela inicial
                startService(new Intent(this, Lateral.class));
                h.postDelayed(this::entra, 1500);
            });
        });
    }
}
