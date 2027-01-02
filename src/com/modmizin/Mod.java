package com.modmizin;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Peças comuns: preferências, cores de dia e de noite, desenho e listas de apps. */
final class Mod {
    static final String WAZE = "com.waze", MAPS = "com.google.android.apps.maps", SPOTIFY = "com.spotify.music",
            YT = "com.google.android.youtube", YT_RV = "app.revanced.android.youtube";
    /** Largura da barra lateral. O recuo do sistema (Motor.recuo) usa o mesmo valor. */
    static final int RAIL_DP = 88;

    static final class Tema {
        final int rail, fg, mut, acc, on, line, card, chip, clock, sub, bg;
        final boolean noite;
        Tema(boolean noite, String... c) {
            this.noite = noite;
            int[] v = new int[c.length];
            for (int i = 0; i < c.length; i++) v[i] = Color.parseColor(c[i]);
            rail = v[0]; fg = v[1]; mut = v[2]; acc = v[3]; on = v[4]; line = v[5];
            card = v[6]; chip = v[7]; clock = v[8]; sub = v[9]; bg = v[10];
        }
    }

    static final Tema NOITE = new Tema(true, "#0A0D11", "#EEF3F6", "#A9B6BF", "#F0B45A", "#10161C", "#1C242C",
            "#18212A", "#27333E", "#F6E3C4", "#C6D0D7", "#0A0D11");
    static final Tema DIA = new Tema(false, "#F4F6F8", "#14212A", "#53636E", "#0E6470", "#FFFFFF", "#C3CCD2",
            "#FFFFFF", "#E3E9EC", "#14212A", "#2F3C45", "#DDE2E6");

    private static final List<Runnable> OUVINTES = new ArrayList<>();

    private Mod() { }

    static void ouvir(Runnable r) { if (!OUVINTES.contains(r)) OUVINTES.add(r); }
    static void parar(Runnable r) { OUVINTES.remove(r); }
    static void avisa() { for (Runnable r : new ArrayList<>(OUVINTES)) r.run(); }

    /** A pessoa já passou pelo primeiro uso. Antes disso o app não muda nada na box. */
    static boolean ativo(Context c) { return Desenho.sp(c).getBoolean("ativo", false); }

    /**
     * Liga as telas iniciais do MOD, se ainda não estiverem ligadas. O Android só grava isso uns 10 s depois, e no carro a
     * energia cai sem aviso: aqui pede para gravar na hora (Android 12 em diante) e, se ainda assim faltar, religa ao iniciar.
     */
    static void telas(Context c) {
        PackageManager pm = c.getPackageManager();
        int modo = PackageManager.DONT_KILL_APP | (Build.VERSION.SDK_INT >= 31 ? PackageManager.SYNCHRONOUS : 0);
        for (Class<?> k : new Class<?>[]{MainActivity.class, Carrega.class}) {
            ComponentName n = new ComponentName(c, k);
            if (pm.getComponentEnabledSetting(n) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) continue;
            Desenho.sp(c).edit().putBoolean("inicio_pendente", true).commit();
            pm.setComponentEnabledSetting(n, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, modo);
        }
    }

    /** A escolha da tela inicial também leva uns 10 s para ir ao disco: até lá fica pendente e é refeita ao iniciar. */
    static boolean inicioPendente(Context c) { return Desenho.sp(c).getBoolean("inicio_pendente", false); }
    static void inicioGravado(Context c) { Desenho.sp(c).edit().remove("inicio_pendente").apply(); }

    static final String[] NAVEGACAO = {WAZE, MAPS}, MUSICA = {SPOTIFY, "com.google.android.apps.youtube.music", "deezer.android.app", "com.amazon.mp3"};

    /** O primeiro da lista que estiver instalado, ou null. */
    static String algum(Context c, String... l) {
        for (String p : l) if (abre(c, p)) return p;
        return null;
    }

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("mod_prefs", Context.MODE_PRIVATE); }
    static Tema tema(Context c) { return Luz.noite(c) ? NOITE : DIA; }

    static int dp(Context c, float v) {
        return Math.round(v * Tela.escala(c));
    }

    static GradientDrawable caixa(Context c, int cor, float raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(c, raio));
        return g;
    }

    /** Fundo que escurece ou clareia sob o dedo. Sem a onda do Android: ela é animada à parte e, numa troca de janelas, podia travar a barra. */
    static Drawable toque(Context c, int cor, float raio) {
        boolean claro = Color.luminance(cor) > 0.4f && Color.alpha(cor) > 128;
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, new LayerDrawable(new Drawable[]{caixa(c, cor, raio), caixa(c, Color.alpha(cor) == 0 ? 0x40808080 : claro ? 0x22000000 : 0x33FFFFFF, raio)}));
        d.addState(new int[0], caixa(c, cor, raio));
        return d;
    }

    static ImageView icone(Context c, int res, int cor, int tam) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(cor));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, tam), dp(c, tam)));
        return v;
    }

    static ImageView iconeApp(Context c, String pkg, int tam) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(desenhoApp(c, pkg));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, tam), dp(c, tam)));
        return v;
    }

    private static final java.util.Map<String, Drawable> DESENHOS = new java.util.HashMap<>();

    static Drawable desenhoApp(Context c, String pkg) {
        Drawable d = DESENHOS.get(pkg);
        if (d == null) {
            try { d = c.getPackageManager().getApplicationIcon(pkg); }
            catch (PackageManager.NameNotFoundException e) { return c.getDrawable(android.R.drawable.sym_def_app_icon); }
            DESENHOS.put(pkg, d);
        }
        // cada vista precisa da própria cópia, mas a imagem decodificada é compartilhada
        return d.getConstantState() == null ? d : d.getConstantState().newDrawable(c.getResources());
    }

    static void esqueceDesenhos() { DESENHOS.clear(); }

    static TextView texto(Context c, CharSequence s, float tam, int cor, int peso) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, tam * Tela.escala(c));
        t.setTextColor(cor);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, peso, false));
        t.setIncludeFontPadding(false);
        return t;
    }

    static LinearLayout linha(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout coluna(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static View vao(Context c, int w, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, w), dp(c, h)));
        return v;
    }

    static String nome(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return pkg.substring(pkg.lastIndexOf('.') + 1); }
    }

    static boolean abre(Context c, String pkg) { return uri(c, pkg) != null; }

    private static final java.util.Map<String, String> ABRE = new java.util.concurrent.ConcurrentHashMap<>();

    /** Como abrir o app. Guardado, porque a barra pergunta isso de todos os ícones a cada toque; "não abre" nunca é guardado. */
    static String uri(Context c, String pkg) {
        String u = ABRE.get(pkg);
        if (u != null) return u;
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return null;
        ABRE.put(pkg, u = i.toUri(Intent.URI_INTENT_SCHEME));
        return u;
    }

    /** Um app foi instalado, atualizado, desligado ou removido. */
    static void esqueceApps() { ABRE.clear(); }

    static String youtube(Context c) { return abre(c, YT_RV) ? YT_RV : YT; }

    static List<String> fixos(Context c) {
        List<String> r = new ArrayList<>();
        String csv = sp(c).getString("fixos", WAZE + "," + algum(c, MUSICA) + "," + youtube(c) + "," + MAPS);
        for (String p : csv.split(",")) if (!p.isEmpty() && abre(c, p) && !r.contains(p)) r.add(p);
        return r;
    }

    static void fixos(Context c, List<String> l) { sp(c).edit().putString("fixos", String.join(",", l)).apply(); }

    /** Combinações da tela inicial: "pkg+pkg[+pkg]", separadas por ponto e vírgula. No máximo três. */
    static List<List<String>> combos(Context c) {
        String y = youtube(c);
        String n = algum(c, NAVEGACAO), u = algum(c, MUSICA);
        String s = sp(c).getString("combos", n + "+" + u + ";" + n + "+" + u + "+" + y + (WAZE.equals(n) ? ";" + MAPS + "+" + u : ""));
        List<List<String>> r = new ArrayList<>();
        for (String k : s.split(";")) {
            List<String> l = new ArrayList<>();
            for (String p : k.split("\\+")) if (!p.isEmpty() && abre(c, p)) l.add(p);
            if (l.size() > 1 && r.size() < 3 && !r.contains(l)) r.add(l);
        }
        return r;
    }

    static void combos(Context c, List<List<String>> l) {
        List<String> r = new ArrayList<>();
        for (List<String> k : l) r.add(String.join("+", k));
        sp(c).edit().putString("combos", String.join(";", r)).apply();
    }

    static List<String> lista(String csv) {
        List<String> r = new ArrayList<>();
        if (csv != null) for (String s : Arrays.asList(csv.split(","))) if (!s.isEmpty()) r.add(s);
        return r;
    }
}
