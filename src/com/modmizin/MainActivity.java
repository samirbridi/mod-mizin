package com.modmizin;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** MOD Mizin: Início (modelo A, dia e noite), Apps, Central e Aparência. */
public class MainActivity extends Activity {
    private static final String INICIO = "home", APPS = "apps", CENTRAL = "central", VISUAL = "visual";

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable muda = this::sincroniza;
    private ImageView fundo;
    private View veu, capa;
    private FrameLayout corpo;
    private String aba = INICIO, fundoAtual = "";
    /** Telas por onde se passou, para o Voltar. */
    private final ArrayDeque<String> antes = new ArrayDeque<>();
    private Mod.Tema t;
    private String desenhado = "", chaveApps = "";
    private View vistaApps;
    // vistas do Início que mudam sem redesenhar a tela
    private TextView hora, data, faixa, artista;
    private ImageView capaDisco, playIc;
    private Object arteAtual;
    private Runnable vivo;

    private final Runnable tique = new Runnable() {
        @Override public void run() {
            relogio();
            if (vivo != null) vivo.run();
            h.postDelayed(this, CENTRAL.equals(aba) ? 3000 : 60000 - System.currentTimeMillis() % 60000 + 50);
        }
    };

    /** Abre uma tela do MOD Mizin. Com a divisão por baixo usa {@link Sobre}, que não para os apps. */
    static void abre(Context c, String qual) {
        Paineis p = Paineis.get(c);
        boolean deLa = p.naFrente();
        p.sai();
        if (deLa) Sobre.viva = true;
        c.startActivity(new Intent(c, Sobre.viva ? Sobre.class : MainActivity.class).putExtra("open_tab", qual).putExtra("nova", deLa)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    private boolean base() { return !(this instanceof Sobre); }

    @Override
    public void onTopResumedActivityChanged(boolean topo) {
        super.onTopResumedActivityChanged(topo);
        if (topo && base()) Sobre.viva = false;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        raiz = new FrameLayout(this);
        fundo = new ImageView(this);
        fundo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        raiz.addView(fundo, -1, -1);
        veu = new View(this);
        raiz.addView(veu, -1, -1);
        corpo = new FrameLayout(this);
        raiz.addView(corpo, -1, -1);
        capa = new View(this);
        capa.setVisibility(View.GONE);
        raiz.addView(capa, -1, -1);
        raiz.addView(new Espelho(this), -2, -1);
        setContentView(raiz);
        // ocupa também a faixa da barra lateral, que o Android reserva como borda de tela; depois do setContentView, que repõe o valor do tema
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowManager.LayoutParams p = getWindow().getAttributes();
            p.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(p);
            getWindow().getDecorView().setOnApplyWindowInsetsListener((v, i) -> v.onApplyWindowInsets(new android.view.WindowInsets.Builder(i)
                    .setInsets(android.view.WindowInsets.Type.displayCutout(), android.graphics.Insets.NONE).setDisplayCutout(null).build()));
        }
        aba(getIntent());
        Mod.ouvir(muda);
        if (base()) lateral();
        mostra();
        if (base()) rotaAoLigar(getIntent());
    }

    /** Liga a barra. Se o Android perdeu a permissão dela (energia cortada antes de gravar), pede de novo pelo motor. */
    private void lateral() {
        if (Settings.canDrawOverlays(this)) { startService(new Intent(this, Lateral.class)); return; }
        if (Mod.ativo(this)) Motor.get(this).shell(Motor.permissoes(this), r -> {
            if (Settings.canDrawOverlays(this)) startService(new Intent(this, Lateral.class));
        });
    }

    @Override
    protected void onDestroy() {
        Mod.parar(muda);
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        // o app do CarPlay responde ao Voltar chamando o Início: fica na tela em que ele foi aberto
        if (base() && i.hasCategory(Intent.CATEGORY_HOME) && android.os.SystemClock.uptimeMillis() - Paineis.tecla < 1200) {
            Paineis.tecla = 0;
            if (Sobre.viva) startActivity(new Intent(this, Sobre.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            return;
        }
        String era = aba;
        if (!aba(i) && i.hasCategory(Intent.CATEGORY_HOME)) { aba = INICIO; antes.clear(); }
        else if (i.getBooleanExtra("nova", false)) antes.clear();
        else if (!era.equals(aba)) lembra(era);
        if (!era.equals(aba)) mostra();
        if (base()) rotaAoLigar(i);
    }

    private boolean aba(Intent i) {
        String s = i == null ? null : i.getStringExtra("open_tab");
        if (s == null) return false;
        i.removeExtra("open_tab");
        aba = APPS.equals(s) || CENTRAL.equals(s) || VISUAL.equals(s) ? s : INICIO;
        return true;
    }

    private FrameLayout raiz;

    /** O controle da TV tira o Android do modo de toque: sem isto, a tela inicial voltava com um item "selecionado". */
    private void semSelecao() {
        raiz.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        View f = getCurrentFocus();
        if (f != null) f.clearFocus();
    }

    /** Quem usa teclas ou o botão giratório do carro continua podendo andar pela tela. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_TAB)
            raiz.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
        semSelecao();
        Midia.ouvinte = this::musica;
        Midia.liga(this);
        h.removeCallbacks(tique);
        h.post(tique);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(tique);
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (!assinatura().equals(desenhado)) mostra();
    }

    @Override
    public void onBackPressed() {
        if (!antes.isEmpty()) aba = antes.pop();
        else if (!base()) { Paineis.get(this).retoma(); return; }
        else if (INICIO.equals(aba)) return;
        else aba = INICIO;
        mostra();
    }

    private void lembra(String era) {
        antes.remove(aba);
        antes.remove(era);
        antes.push(era);
    }

    /** Divisão entrou ou saiu, virou noite, combinação salva: só redesenha se for preciso. */
    private void sincroniza() {
        boolean d = base() && Paineis.get(this).dividido();
        if (d) capa.setBackgroundColor(Mod.tema(this).rail);
        capa.setVisibility(d ? View.VISIBLE : View.GONE);
        if (!assinatura().equals(desenhado)) mostra();
    }

    /** O que muda o desenho da tela atual; se for igual, não há motivo para refazê-la. */
    private String assinatura() {
        return aba + Tela.recuo(this) + Luz.noite(this) + Tela.chave(this) + getResources().getDisplayMetrics().densityDpi + (INICIO.equals(aba) ? Mod.combos(this) + Mod.sp(this).getString("fundo", "") : "");
    }

    private void vai(String qual) { String era = aba; aba = qual; lembra(era); mostra(); }
    private int dp(float v) { return Mod.dp(this, v); }
    private TextView txt(CharSequence s, float tam, int cor, int peso) { return Mod.texto(this, s, tam, cor, peso); }

    private LinearLayout.LayoutParams lp(int w, int alt, float peso, int esq, int topo) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, alt > 0 ? dp(alt) : alt, peso);
        p.leftMargin = dp(esq);
        p.topMargin = dp(topo);
        return p;
    }

    private void mostra() {
        t = Mod.tema(this);
        desenhado = assinatura();
        hora = data = faixa = artista = null;
        capaDisco = playIc = null;
        vivo = null;
        corpo.removeAllViews();
        boolean dentro = Build.VERSION.SDK_INT >= 30 || !Tela.recuo(this);
        corpo.setPadding(dentro ? dp(Mod.RAIL_DP) : 0, 0, 0, 0);
        int esq = dentro && Tela.recuo(this) ? dp(Mod.RAIL_DP) : 0;
        for (View v : new View[]{fundo, veu}) {
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (p.leftMargin != esq) { p.leftMargin = esq; v.setLayoutParams(p); }
        }
        // fora do Início as telas são escuras à noite e claras de dia, sem foto atrás
        boolean foto = INICIO.equals(aba) || VISUAL.equals(aba);
        fundo(foto);
        boolean escuro = t.noite || foto && sobreFoto();
        corpo.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | (escuro ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR));
        getWindow().getDecorView().setBackgroundColor(t.bg);
        View v = APPS.equals(aba) ? apps() : CENTRAL.equals(aba) ? central() : VISUAL.equals(aba) ? visual() : inicio();
        corpo.addView(v, -1, -1);
        relogio();
        musica();
        h.removeCallbacks(tique);
        h.post(tique);
    }

    // ---------------------------------------------------------------- fundo

    private void fundo(boolean foto) {
        fundo.setVisibility(foto ? View.VISIBLE : View.GONE);
        veu.setVisibility(foto ? View.VISIBLE : View.GONE);
        if (!foto) return;
        String f = qual();
        // sobre foto o relógio precisa de contraste; os desenhos já vêm com esse espaço livre
        GradientDrawable g = new GradientDrawable();
        g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        // some logo depois da coluna do relógio: o resto da foto aparece com as cores originais
        g.setColors(new int[]{0xCC0A0D11, 0x8C0A0D11, 0x000A0D11}, new float[]{0, .26f, .46f});
        veu.setBackground(sobreFoto() ? g : null);
        android.util.DisplayMetrics m = Tela.real(this);
        int larga = m.widthPixels - dp(Mod.RAIL_DP);
        String nome = f + t.noite + larga + "x" + m.heightPixels + "@" + dp(100);
        if (Desenho.FOTO.equals(f)) nome = f + Foto.arquivo(this).lastModified();
        int id = Desenho.foto(this, "f_", f);
        if (id != 0) nome = f;
        if (nome.equals(fundoAtual)) return;
        fundoAtual = nome;
        Bitmap b = Desenho.FOTO.equals(f) ? BitmapFactory.decodeFile(Foto.arquivo(this).getAbsolutePath()) : id != 0 ? BitmapFactory.decodeResource(getResources(), id) : null;
        fundo.setImageBitmap(b != null ? b : Desenho.fundo(f, t.noite, larga, m.heightPixels, Tela.escala(this)));
    }

    private String qual() { return Mod.sp(this).getString("fundo", Desenho.ESTRADA); }
    private boolean sobreFoto() { return Desenho.FOTO.equals(qual()) ? Foto.arquivo(this).exists() : Desenho.foto(this, "f_", qual()) != 0; }


    // ---------------------------------------------------------------- Início

    private View inicio() {
        FrameLayout f = new FrameLayout(this);
        LinearLayout col = Mod.coluna(this);
        col.setPadding(dp(48), dp(34), 0, dp(36));
        f.addView(col, new FrameLayout.LayoutParams(dp(688), -1));
        Mod.Tema k = sobreFoto() ? Mod.NOITE : t;
        hora = txt("", 140, k.clock, k.noite ? 300 : 500);
        hora.setLetterSpacing(-0.02f);
        hora.setFontFeatureSettings("tnum");
        col.addView(hora);
        data = txt("", 28, k.sub, 400);
        col.addView(data, lp(-2, -2, 0, 0, 8));
        col.addView(destino(R.drawable.i_search, "Para onde?", v -> rota("?q=")), lp(-1, 82, 0, 0, 30));
        LinearLayout l = Mod.linha(this);
        l.addView(destino(R.drawable.i_home, "Casa", v -> rota("?favorite=home&navigate=yes")), lp(0, 82, 1, 0, 0));
        l.addView(destino(R.drawable.i_work, "Trabalho", v -> rota("?favorite=work&navigate=yes")), lp(0, 82, 1, 14, 0));
        col.addView(l, lp(-1, -2, 0, 0, 14));
        col.addView(new View(this), lp(-1, 0, 1, 0, 0));
        col.addView(tocador(), lp(-1, 148, 0, 0, 0));
        LinearLayout c = Mod.linha(this);
        int n = 0;
        for (List<String> ps : Mod.combos(this)) c.addView(combo(ps), lp(0, 100, 1, n++ > 0 ? 12 : 0, 0));
        LinearLayout a = cartao(22);
        a.setGravity(Gravity.CENTER);
        a.addView(Mod.icone(this, R.drawable.i_apps, t.fg, 32));
        TextView at = txt("Apps", 24, t.fg, 500);
        a.addView(at, lp(-2, -2, 0, 10, 0));
        a.setOnClickListener(v -> vai(APPS));
        c.addView(a, lp(0, 100, 1, n > 0 ? 12 : 0, 0));
        col.addView(c, lp(-1, -2, 0, 0, 14));
        return f;
    }

    private LinearLayout cartao(int raio) {
        LinearLayout l = Mod.linha(this);
        l.setBackground(Mod.toque(this, t.card, raio));
        l.setClickable(true);
        return l;
    }

    private View destino(int res, String s, View.OnClickListener c) {
        LinearLayout l = cartao(22);
        l.setPadding(dp(26), 0, dp(16), 0);
        l.addView(Mod.icone(this, res, t.acc, 32));
        l.addView(txt(s, 28, t.fg, 500), lp(-2, -2, 0, 18, 0));
        l.setOnClickListener(c);
        return l;
    }

    private View combo(List<String> ps) {
        LinearLayout l = cartao(22);
        l.setGravity(Gravity.CENTER);
        int tam = ps.size() > 2 ? 40 : 52, i = 0;
        List<String> nomes = new ArrayList<>();
        for (String p : ps) {
            nomes.add(Mod.nome(this, p));
            l.addView(Mod.iconeApp(this, p, tam), lp(tam, tam, 0, i++ > 0 ? 6 : 0, 0));
        }
        l.setContentDescription("Abrir " + TextUtils.join(", ", nomes));
        l.setOnClickListener(v -> Paineis.get(this).combo(ps));
        l.setOnLongClickListener(v -> {
            dialogo().setTitle(TextUtils.join(" + ", nomes)).setItems(new String[]{"Remover do Início"}, (d, w) -> {
                List<List<String>> r = Mod.combos(this);
                r.remove(ps);
                Mod.combos(this, r);
                mostra();
            }).setNegativeButton("Cancelar", null).show();
            return true;
        });
        return l;
    }

    private void rota(String q) {
        if (!Mod.abre(this, Mod.WAZE)) {
            if (Mod.abre(this, Mod.MAPS)) Paineis.get(this).toque(Mod.MAPS);
            else Toast.makeText(this, "Instale o Waze ou o Google Maps", Toast.LENGTH_SHORT).show();
            return;
        }
        Paineis.get(this).pedido(Mod.WAZE, new Intent(Intent.ACTION_VIEW, Uri.parse("waze://" + q)).setPackage(Mod.WAZE));
    }

    private View tocador() {
        LinearLayout l = cartao(26);
        l.setPadding(dp(20), 0, dp(20), 0);
        capaDisco = new ImageView(this);
        capaDisco.setBackground(Mod.caixa(this, 0xFF2A5B4C, 16));
        capaDisco.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(16)); }
        });
        capaDisco.setClipToOutline(true);
        capaDisco.setScaleType(ImageView.ScaleType.CENTER_CROP);
        arteAtual = null;
        l.addView(capaDisco, lp(88, 88, 0, 0, 0));
        LinearLayout c = Mod.coluna(this);
        faixa = txt("", 24, t.fg, 600);
        faixa.setSingleLine(true);
        faixa.setEllipsize(TextUtils.TruncateAt.END);
        artista = txt("", 22, t.mut, 400);
        artista.setSingleLine(true);
        artista.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(faixa);
        c.addView(artista, lp(-2, -2, 0, 0, 6));
        l.addView(c, lp(0, -2, 1, 16, 0));
        l.addView(botaoMidia(R.drawable.i_prev, "Faixa anterior", 68, t.chip, t.fg, KeyEvent.KEYCODE_MEDIA_PREVIOUS), lp(68, 68, 0, 12, 0));
        FrameLayout p = botaoMidia(R.drawable.i_play, "Tocar ou pausar", 80, t.acc, t.on, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        playIc = (ImageView) p.getChildAt(0);
        l.addView(p, lp(80, 80, 0, 10, 0));
        l.addView(botaoMidia(R.drawable.i_next, "Próxima faixa", 68, t.chip, t.fg, KeyEvent.KEYCODE_MEDIA_NEXT), lp(68, 68, 0, 10, 0));
        l.setOnClickListener(v -> {
            String tem = Midia.sessao() != null && Mod.abre(this, Midia.sessao().getPackageName()) ? Midia.sessao().getPackageName() : Mod.algum(this, Mod.MUSICA);
            if (tem == null) vai(APPS); else Paineis.get(this).toque(tem);
        });
        return l;
    }

    private FrameLayout botaoMidia(int res, String nome, int tam, int cor, int fg, int tecla) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Mod.toque(this, cor, tam / 2f));
        ImageView i = Mod.icone(this, res, fg, tam);
        f.addView(i, new FrameLayout.LayoutParams(dp(tam * .42f), dp(tam * .42f), Gravity.CENTER));
        f.setContentDescription(nome);
        f.setOnClickListener(v -> Midia.tecla(this, tecla));
        return f;
    }

    private void musica() {
        if (faixa == null) return;
        MediaController m = Midia.sessao();
        MediaMetadata d = m == null ? null : m.getMetadata();
        CharSequence a = d == null ? null : d.getDescription().getTitle(), b = d == null ? null : d.getDescription().getSubtitle();
        String app = Mod.algum(this, Mod.MUSICA);
        faixa.setText(a == null ? "Nada tocando" : a);
        artista.setText(b == null ? (a == null ? (app == null ? "Toque para escolher um app" : "Toque para abrir") : "") : b);
        playIc.setImageResource(Midia.tocando() ? R.drawable.i_pause : R.drawable.i_play);
        Bitmap arte = d == null ? null : d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (arte == null && d != null) arte = d.getBitmap(MediaMetadata.METADATA_KEY_ART);
        Object chave = arte == null ? "nota" : arte;
        if (chave.equals(arteAtual)) return;
        arteAtual = chave;
        int p = arte == null ? dp(24) : 0;
        capaDisco.setPadding(p, p, p, p);
        capaDisco.setImageTintList(arte == null ? android.content.res.ColorStateList.valueOf(0xFFCFE9DF) : null);
        if (arte == null) capaDisco.setImageResource(R.drawable.i_note); else capaDisco.setImageBitmap(arte);
    }

    private void relogio() {
        if (hora == null) return;
        Date d = new Date();
        hora.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(d));
        String s = new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "BR")).format(d);
        data.setText(s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1));
    }

    // ---------------------------------------------------------------- Apps

    private LinearLayout pagina(String titulo) {
        LinearLayout c = Mod.coluna(this);
        c.setPadding(dp(40), dp(34), dp(40), dp(30));
        LinearLayout l = Mod.linha(this);
        l.addView(txt(titulo, 46, t.fg, 600), lp(0, -2, 1, 0, 0));
        c.addView(l, lp(-1, 64, 0, 0, 0));
        return c;
    }

    private View pilula(int res, String s, View.OnClickListener c) {
        LinearLayout l = cartao(20);
        l.setPadding(dp(20), 0, dp(24), 0);
        l.addView(Mod.icone(this, res, t.acc, 28));
        l.addView(txt(s, 23, t.fg, 500), lp(-2, -2, 0, 12, 0));
        l.setOnClickListener(c);
        l.setLayoutParams(lp(-2, 60, 0, 12, 0));
        return l;
    }

    private View apps() {
        PackageManager pm = getPackageManager();
        Map<String, ResolveInfo> m = new LinkedHashMap<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (!r.activityInfo.packageName.equals(getPackageName())) m.putIfAbsent(r.activityInfo.packageName, r);
        String chave = t.noite + Tela.chave(this) + m.keySet() + Mod.fixos(this);
        if (vistaApps != null && chave.equals(chaveApps)) return vistaApps;
        chaveApps = chave;
        Mod.esqueceDesenhos();
        LinearLayout c = pagina("Apps");
        ScrollView s = new ScrollView(this);
        GridLayout g = new GridLayout(this);
        g.setColumnCount(8);
        List<String> fixos = Mod.fixos(this);
        List<ResolveInfo> l = new ArrayList<>(m.values());
        Map<ResolveInfo, String> nomes = new LinkedHashMap<>();
        for (ResolveInfo r : l) nomes.put(r, r.loadLabel(pm).toString());
        Collections.sort(l, Comparator.comparing(r -> nomes.get(r).toLowerCase(Locale.ROOT)));
        for (int i = 0; i < l.size(); i++) {
            ResolveInfo r = l.get(i);
            String pkg = r.activityInfo.packageName, nome = nomes.get(r);
            LinearLayout b = Mod.coluna(this);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(6), 0, dp(6), 0);
            b.setBackground(Mod.toque(this, 0, 22));
            ImageView ic = new ImageView(this);
            ic.setImageDrawable(r.loadIcon(pm));
            b.addView(ic, lp(76, 76, 0, 0, 0));
            TextView n = txt(nome, 21, t.fg, 500);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            n.setGravity(Gravity.CENTER);
            b.addView(n, lp(-1, -2, 0, 0, 12));
            b.setOnClickListener(v -> Paineis.get(this).sozinho(pkg));
            b.setOnLongClickListener(v -> { opcoes(pkg, nome, fixos.contains(pkg)); return true; });
            GridLayout.LayoutParams q = new GridLayout.LayoutParams(GridLayout.spec(i / 8), GridLayout.spec(i % 8, 1f));
            q.width = 0;
            q.height = dp(158);
            g.addView(b, q);
        }
        s.addView(g, -1, -2);
        c.addView(s, lp(-1, 0, 1, 0, 18));
        vistaApps = c;
        return c;
    }

    private AlertDialog.Builder dialogo() {
        // o aviso comum do Android fica pequeno demais para ler dirigindo
        android.view.ContextThemeWrapper w = new android.view.ContextThemeWrapper(this, t.noite ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
        Configuration c = new Configuration();
        c.densityDpi = Math.round(160 * Tela.escala(this) * 1.7f);
        w.applyOverrideConfiguration(c);
        return new AlertDialog.Builder(w);
    }

    private void opcoes(String pkg, String nome, boolean fixo) {
        dialogo().setTitle(nome).setItems(new String[]{"Abrir na divisão", fixo ? "Tirar da barra lateral" : "Fixar na barra lateral"}, (d, w) -> {
            if (w == 0) { Paineis.get(this).toque(pkg); return; }
            List<String> f = Mod.fixos(this);
            if (fixo) f.remove(pkg); else if (f.size() < 6) f.add(pkg);
            else { Toast.makeText(this, "A barra já tem seis apps fixos", Toast.LENGTH_SHORT).show(); return; }
            Mod.fixos(this, f);
            Mod.avisa();
            mostra();
        }).setNegativeButton("Cancelar", null).show();
    }

    // ---------------------------------------------------------------- Central

    private View central() {
        LinearLayout c = pagina("Central");
        LinearLayout topo = (LinearLayout) c.getChildAt(0);
        if (Caixa.tem(this, "com.suding.speedplay")) topo.addView(pilula(R.drawable.i_phone, "CarPlay e Android Auto", v -> Paineis.get(this).sozinho("com.suding.speedplay")));
        topo.addView(pilula(R.drawable.i_box, "Instalar APK", v -> {
            for (String p : new String[]{"com.suding.apkinstaller", "com.google.android.documentsui", "com.android.documentsui"})
                if (Mod.abre(this, p)) { Paineis.get(this).sozinho(p); return; }
        }));
        topo.addView(pilula(R.drawable.i_gear, "Ajustes do Android", v -> ajustes(Settings.ACTION_SETTINGS)));
        topo.addView(pilula(R.drawable.i_x, "Remover o MOD", v -> remove()));
        LinearLayout l = new LinearLayout(this);
        l.addView(conexoes(), lp(0, -1, 1, 0, 0));
        l.addView(tela(), lp(0, -1, 1, 28, 0));
        l.addView(desempenho(), lp(0, -1, 1, 28, 0));
        c.addView(l, lp(-1, 0, 1, 0, 22));
        return c;
    }

    private LinearLayout secao(String s) {
        LinearLayout c = Mod.coluna(this);
        c.addView(txt(s, 28, t.sub, 500));
        return c;
    }

    private void ajustes(String acao) {
        Paineis.get(this).sobre(new Intent(acao));
    }

    /** Cartão com chave. A chave liga e desliga; o resto do cartão abre os detalhes. */
    private void chave(LinearLayout sec, int res, String nome, String desc, boolean on, Consumer<Boolean> troca, Runnable detalhe) {
        LinearLayout l = cartao(24);
        l.setPadding(dp(26), 0, dp(14), 0);
        ImageView ic = Mod.icone(this, res, on ? t.acc : t.mut, 36);
        l.addView(ic);
        LinearLayout x = Mod.coluna(this);
        x.addView(txt(nome, 28, t.fg, 600));
        TextView d = txt(desc, 21, t.mut, 400);
        x.addView(d, lp(-2, -2, 0, 0, 6));
        l.addView(x, lp(0, -2, 1, 20, 0));
        FrameLayout alvo = new FrameLayout(this);
        FrameLayout s = new FrameLayout(this);
        View bola = new View(this);
        s.addView(bola);
        alvo.addView(s, new FrameLayout.LayoutParams(dp(76), dp(44), Gravity.CENTER));
        boolean[] v = {on};
        Runnable pinta = () -> {
            s.setBackground(Mod.caixa(this, v[0] ? t.acc : t.noite ? 0xFF3A4650 : 0xFFB6C1C8, 22));
            bola.setBackground(Mod.caixa(this, v[0] ? t.on : t.noite ? 0xFFC6D0D7 : 0xFFFFFFFF, 17));
            FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER_VERTICAL | (v[0] ? Gravity.RIGHT : Gravity.LEFT));
            q.leftMargin = q.rightMargin = dp(5);
            bola.setLayoutParams(q);
            ic.setImageTintList(android.content.res.ColorStateList.valueOf(v[0] ? t.acc : t.mut));
            alvo.setContentDescription(nome + (v[0] ? ", ligado" : ", desligado"));
        };
        pinta.run();
        View.OnClickListener muda = z -> { v[0] = !v[0]; pinta.run(); troca.accept(v[0]); };
        alvo.setOnClickListener(muda);
        l.addView(alvo, new LinearLayout.LayoutParams(dp(100), -1));
        l.setOnClickListener(detalhe == null ? muda : z -> detalhe.run());
        sec.addView(l, lp(-1, 0, 1, 0, 16));
    }

    private View conexoes() {
        LinearLayout s = secao("Conexões");
        Motor m = Motor.get(this);
        WifiManager w = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        BluetoothAdapter b = BluetoothAdapter.getDefaultAdapter();
        chave(s, R.drawable.i_wifi, "Wi-Fi", "Toque para escolher a rede", w != null && w.isWifiEnabled(),
                on -> m.shell("svc wifi " + (on ? "enable" : "disable"), null), () -> ajustes(Settings.ACTION_WIFI_SETTINGS));
        chave(s, R.drawable.i_bt, "Bluetooth", "Toque para ver aparelhos", b != null && b.isEnabled(),
                on -> m.shell("svc bluetooth " + (on ? "enable" : "disable"), null), () -> ajustes(Settings.ACTION_BLUETOOTH_SETTINGS));
        chave(s, R.drawable.i_lock, "Acesso técnico", "ADB pela rede, sem senha", Motor.rede(this), on -> {
            if (!on) { m.rede(false); return; }
            dialogo().setTitle("Abrir o acesso pela rede?").setMessage("Quem estiver na mesma rede Wi-Fi vai poder controlar a box, sem senha. Use só para manutenção e desligue depois.")
                    .setPositiveButton("Abrir", (d, z) -> m.rede(true)).setNegativeButton("Cancelar", null).setOnDismissListener(d -> mostra()).show();
        }, null);
        String nav = Mod.sp(this).getString("autonav_pkg", ""), mapa = Mod.algum(this, Mod.NAVEGACAO);
        if (mapa != null) chave(s, R.drawable.i_nav, "Rota ao ligar", "Abre o " + Mod.nome(this, mapa) + " sozinho", !nav.isEmpty(), on -> {
            int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
            Mod.sp(this).edit().putString("autonav_pkg", on ? mapa : "").putInt("autonav_last_boot_count", boot).apply();
        }, null);
        return s;
    }

    private View tela() {
        LinearLayout s = secao("Tela");
        LinearLayout m = Mod.coluna(this);
        m.setGravity(Gravity.CENTER_VERTICAL);
        m.setBackground(Mod.caixa(this, t.card, 24));
        m.setPadding(dp(28), 0, dp(28), 0);
        m.addView(txt("Aparência", 28, t.fg, 600));
        m.addView(modos(), lp(-1, 76, 0, 0, 20));
        s.addView(m, lp(-1, 0, 1, 0, 16));
        boolean clima = Clima.ligado(this);
        chave(s, R.drawable.i_sun, "Temperatura na barra", clima && !Clima.temPosicao(this) ? "Esperando a localização da box" : "Região aproximada, por Open-Meteo.com",
                clima, on -> Clima.ligado(this, on), null);

        LinearLayout f = cartao(24);
        f.setPadding(dp(28), 0, dp(20), 0);
        f.addView(Mod.icone(this, R.drawable.i_image, t.acc, 36));
        LinearLayout x = Mod.coluna(this);
        x.addView(txt("Fundo da tela inicial", 28, t.fg, 600));
        x.addView(txt("Fotos prontas, uma foto sua e a tela ao ligar", 21, t.mut, 400), lp(-2, -2, 0, 0, 6));
        f.addView(x, lp(0, -2, 1, 20, 0));
        f.setOnClickListener(z -> vai(VISUAL));
        s.addView(f, lp(-1, 0, 1, 0, 16));
        return s;
    }

    private LinearLayout opcoesLado(String[] nomes, int on, Consumer<Integer> c) {
        LinearLayout l = Mod.linha(this);
        for (int i = 0; i < nomes.length; i++) {
            final int k = i;
            TextView b = txt(nomes[i], 25, i == on ? t.on : t.fg, 600);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Mod.toque(this, i == on ? t.acc : t.chip, 20));
            b.setOnClickListener(v -> c.accept(k));
            l.addView(b, lp(0, -1, 1, i > 0 ? 10 : 0, 0));
        }
        return l;
    }

    private View modos() {
        String[] m = {Luz.DIA, Luz.NOITE, Luz.AUTO};
        int on = Luz.modo(this).equals(Luz.DIA) ? 0 : Luz.modo(this).equals(Luz.NOITE) ? 1 : 2;
        return opcoesLado(new String[]{"Dia", "Noite", "Auto"}, on, i -> { Luz.modo(this, m[i]); mostra(); });
    }

    private View desempenho() {
        LinearLayout s = secao("Desempenho");
        LinearLayout c = Mod.coluna(this);
        c.setBackground(Mod.caixa(this, t.card, 24));
        c.setPadding(dp(28), dp(28), dp(28), dp(28));
        boolean r = Desempenho.RAPIDO.equals(Desempenho.perfil(this));
        boolean testado = Caixa.velocidade();
        if (testado) c.addView(opcoesLado(new String[]{"Frio", "Rápido"}, r ? 1 : 0, i -> { Desempenho.perfil(this, i == 1 ? Desempenho.RAPIDO : Desempenho.FRIO); mostra(); }), lp(-1, 76, 0, 0, 0));
        int lim = r ? Desempenho.RAPIDO_T0 : Desempenho.FRIO_T0;
        TextView placa = medida(c, "Placa", testado ? "Acima de " + lim + " °C a box reduz a velocidade" : "Temperatura por dentro da box");
        TextView chip = medida(c, "Processador", testado ? "Limite do chip: 105 °C" : "Temperatura do chip");
        TextView vel = medida(c, "Velocidade agora", r ? "De 1,40 a 1,96 GHz" : "Ajuste de fábrica");
        c.addView(new View(this), lp(-1, 0, 1, 0, 0));
        TextView nota = txt("", 23, t.noite ? 0xFFFFD79C : 0xFF6B3E00, 500);
        nota.setLineSpacing(0, 1.2f);
        nota.setPadding(dp(22), dp(18), dp(22), dp(18));
        nota.setBackground(Mod.caixa(this, t.noite ? 0xFF3A2C18 : 0xFFFFE6BF, 20));
        c.addView(nota);
        vivo = () -> {
            int q = Desempenho.primeira("quiet-therm-step", "quiet-therm-usr", "quiet-therm", "skin-therm-usr", "skin-therm"), k = Desempenho.primeira("cpuss-0-usr", "cpuss-0", "cpu-1-0-usr", "cpu-1-0"), z = Desempenho.mhz();
            placa.setText(q < 0 ? "–" : q + " °C");
            chip.setText(k < 0 ? "–" : k + " °C");
            vel.setText(z < 0 ? "–" : String.format(new Locale("pt", "BR"), "%.2f GHz", z / 1000f));
            String al = Mod.sp(this).getString("perf_alerta", "");
            nota.setText(!al.isEmpty() ? "A box reiniciou sozinha e voltou ao modo Frio." : "Velocidade reduzida pelo calor. Melhore a ventilação da box.");
            if (!testado) nota.setText("O modo mais rápido ainda não foi testado neste processador, por isso não aparece aqui.");
            nota.setVisibility(!testado || !al.isEmpty() || q >= lim ? View.VISIBLE : View.GONE);
        };
        s.addView(c, lp(-1, 0, 1, 0, 16));
        return s;
    }

    private TextView medida(LinearLayout c, String nome, String desc) {
        LinearLayout l = Mod.linha(this);
        l.addView(txt(nome, 26, t.sub, 400), lp(0, -2, 1, 0, 0));
        TextView v = txt("", 42, t.fg, 600);
        v.setFontFeatureSettings("tnum");
        l.addView(v);
        c.addView(l, lp(-1, -2, 0, 0, 26));
        c.addView(txt(desc, 21, t.mut, 400), lp(-2, -2, 0, 0, 4));
        return v;
    }

    // ---------------------------------------------------------------- Aparência

    private View visual() {
        FrameLayout f = new FrameLayout(this);
        LinearLayout c = Mod.coluna(this);
        c.setBackgroundColor(t.bg);
        c.setPadding(dp(32), dp(34), dp(32), dp(24));
        f.addView(c, new FrameLayout.LayoutParams(dp(540), -1));
        LinearLayout tit = Mod.linha(this);
        FrameLayout volta = new FrameLayout(this);
        volta.addView(Mod.icone(this, R.drawable.i_back, t.fg, 32), new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        volta.setBackground(Mod.toque(this, 0, 18));
        volta.setContentDescription("Voltar para a Central");
        volta.setOnClickListener(v -> onBackPressed());
        tit.addView(volta, lp(60, 60, 0, -14, 0));
        tit.addView(txt("Aparência", 42, t.fg, 600), lp(-2, -2, 0, 8, 0));
        c.addView(tit);
        c.addView(modos(), lp(-1, 72, 0, 0, 18));
        c.addView(txt("Fundo", 25, t.fg, 600), lp(-2, -2, 0, 0, 22));
        LinearLayout r = null;
        for (int i = 0; i < 12; i++) {
            if (i % 3 == 0) c.addView(r = Mod.linha(this), lp(-1, 92, 0, 0, 12));
            int n = Desenho.FUNDOS.length;
            r.addView(i > n ? new View(this) : miniatura(i < n ? Desenho.FUNDOS[i] : new String[]{Desenho.FOTO, "Sua foto"}), lp(0, 92, 1, i % 3 > 0 ? 12 : 0, 0));
        }
        c.addView(txt("Tela ao ligar", 25, t.fg, 600), lp(-2, -2, 0, 0, 24));
        c.addView(linhaToque(R.drawable.i_play, "Ver como fica", v -> Carregamento.mostra(this, true)), lp(-1, 68, 0, 0, 12));
        c.addView(linhaToque(R.drawable.i_star, "Sobre o MOD Mizin", v -> dialogo().setTitle("MOD Mizin · " + Marca.versao(this))
                .setMessage(Marca.HOBBY + "\n\n" + Marca.RISCO).setPositiveButton("Fechar", null).show()), lp(-1, 68, 0, 0, 12));
        c.addView(new View(this), lp(-1, 0, 1, 0, 0));
        return f;
    }

    private View linhaToque(int res, String s, View.OnClickListener k) {
        LinearLayout m = cartao(20);
        m.setPadding(dp(24), 0, dp(24), 0);
        m.addView(Mod.icone(this, res, t.acc, 28));
        m.addView(txt(s, 24, t.fg, 500), lp(-2, -2, 0, 16, 0));
        m.setOnClickListener(k);
        return m;
    }

    private void remove() {
        dialogo().setTitle("Remover o MOD Mizin?").setMessage("A box volta à tela inicial e aos ajustes que tinha antes. Seus outros apps ficam como estão.")
                .setPositiveButton("Remover", (d, w) -> {
                    if (Motor.get(this).pronto()) Motor.get(this).shell(com.modmizin.wm.Desfaz.REMOVE, null);
                    else Toast.makeText(this, "Aguarde um instante e tente de novo", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Cancelar", null).show();
    }

    private View miniatura(String[] k) {
        FrameLayout b = new FrameLayout(this);
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        boolean foto = Desenho.FOTO.equals(k[0]), tem = foto && Foto.arquivo(this).exists();
        if (!foto) v.setImageBitmap(Desenho.miniatura(this, k[0], t.noite, dp(152), dp(92)));
        else if (tem) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 8;
            v.setImageBitmap(BitmapFactory.decodeFile(Foto.arquivo(this).getAbsolutePath(), o));
        } else v.setBackgroundColor(t.chip);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View x, Outline u) { u.setRoundRect(0, 0, x.getWidth(), x.getHeight(), dp(20)); }
        });
        v.setClipToOutline(true);
        b.addView(v, -1, -1);
        boolean vazia = foto && !tem;
        TextView n = txt(k[1], 19, vazia ? t.fg : 0xFFFFFFFF, 600);
        if (!vazia) n.setShadowLayer(dp(4), 0, 0, 0xFF000000);
        b.addView(n, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        n.setPadding(0, 0, 0, dp(10));
        if (k[0].equals(qual())) {
            GradientDrawable g = Mod.caixa(this, Color.TRANSPARENT, 20);
            g.setStroke(dp(5), t.acc);
            b.setForeground(g);
        }
        b.setContentDescription(k[1]);
        b.setOnClickListener(x -> {
            // tocar de novo na foto troca a imagem
            if (foto && (!tem || Desenho.FOTO.equals(qual()))) { Foto.pede(this); return; }
            Mod.sp(this).edit().putString("fundo", k[0]).apply();
            mostra();
        });
        return b;
    }

    @Override
    protected void onActivityResult(int q, int res, Intent d) {
        super.onActivityResult(q, res, d);
        Foto.chegou(this, q, res, d, () -> { fundoAtual = ""; mostra(); });
    }

    // ---------------------------------------------------------------- ao ligar

    private void rotaAoLigar(Intent i) {
        String nav = Mod.sp(this).getString("autonav_pkg", "");
        if (nav.isEmpty() || !Mod.abre(this, nav)) return;
        int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        if (boot == Mod.sp(this).getInt("autonav_last_boot_count", -1)) return;
        Mod.sp(this).edit().putInt("autonav_last_boot_count", boot).apply();
        h.postDelayed(() -> { if (Paineis.get(this).posicao(nav) != 0) Paineis.get(this).toque(nav); }, 500);
    }
}
