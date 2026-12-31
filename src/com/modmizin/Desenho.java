package com.modmizin;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;


/** Fundos do Início: a Estrada, desenhada na hora em qualquer tamanho de tela (medidas em dp), e as fotos que vêm no app. */
final class Desenho {
    static final String ESTRADA = "estrada", FOTO = "foto";
    /** Chave e nome de cada fundo pronto. */
    static final String[][] FUNDOS = {{ESTRADA, "Estrada"}, {"garagem", "Garagem"}, {"cidade", "Cidade"}, {"sol", "Sol rosa"},
            {"transito", "Fim de tarde"}, {"estudio", "Luz azul"}, {"amanhecer", "Amanhecer"}, {"neblina", "Neblina"}, {"curva", "Curva"}};

    private Desenho() { }

    /** Foto do app para este fundo ("f_" inteira, "m_" miniatura), ou 0 se ele for desenhado. */
    static int foto(Context c, String tipo, String qual) { return c.getResources().getIdentifier(tipo + qual, "drawable", c.getPackageName()); }

    /** O que precisa ser lido antes de o Android liberar os dados do usuário. */
    static SharedPreferences sp(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("base", Context.MODE_PRIVATE);
    }

    private static Paint tinta(int cor) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setColor(cor);
        return p;
    }

    private static Paint linha(int cor, float larga) {
        Paint p = tinta(cor);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(larga);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Paint degrade(float x0, float y0, float x1, float y1, int[] cores, float[] onde) {
        Paint p = tinta(0xFF000000);
        p.setShader(new LinearGradient(x0, y0, x1, y1, cores, onde, Shader.TileMode.CLAMP));
        return p;
    }

    // ---------------------------------------------------------------- fundos

    /** Fundo do Início em w x h pixels. A coluna da esquerda fica livre para o relógio e os botões. */
    static Bitmap fundo(String qual, boolean noite, int w, int h, float dens) {
        Bitmap m = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(m);
        c.scale(dens, dens);
        estrada(c, noite, w / dens, h / dens);
        return m;
    }

    private static void estrada(Canvas c, boolean noite, float w, float h) {
        float hz = Math.round(h * .54f), vx = w * .645f, l = h - hz;
        int linha = noite ? 0xFFF6E3C4 : 0xFFFFFFFF;
        c.drawRect(0, 0, w, hz + 2, degrade(0, 0, 0, hz, noite ? new int[]{0xFF070B12, 0xFF13233A, 0xFFD98A4B} : new int[]{0xFF8FB7D0, 0xFFC9DDE6, 0xFFFBE7C8}, new float[]{0, .66f, 1}));
        if (noite) for (int i = 1; i < 64; i++) {
            Paint e = tinta(0xFFFFFFFF);
            e.setAlpha(Math.round(255 * (.25f + (i % 4) * .13f)));
            c.drawCircle(i * 397 % w, i * 211 % (hz * .62f), 1 + (i % 3) * .5f, e);
        }
        Path m = new Path();
        m.moveTo(0, hz); m.lineTo(0, hz - 70);
        m.cubicTo(w * .1f, hz - 150, w * .17f, hz - 96, w * .25f, hz - 128);
        m.cubicTo(w * .33f, hz - 160, w * .4f, hz - 60, w * .5f, hz - 92);
        m.cubicTo(w * .6f, hz - 124, w * .66f, hz - 36, w * .74f, hz - 84);
        m.cubicTo(w * .82f, hz - 132, w * .88f, hz - 190, w, hz - 116);
        m.lineTo(w, hz); m.close();
        c.drawPath(m, tinta(noite ? 0xFF0F1A28 : 0xFF8FA9B5));
        m = new Path();
        m.moveTo(0, hz); m.lineTo(0, hz - 26);
        m.cubicTo(w * .2f, hz - 74, w * .36f, hz - 20, w * .52f, hz - 30);
        m.cubicTo(w * .68f, hz - 40, w * .8f, hz - 16, w * .88f, hz - 58);
        m.cubicTo(w * .96f, hz - 100, w * .97f, hz - 52, w, hz - 44);
        m.lineTo(w, hz); m.close();
        c.drawPath(m, tinta(noite ? 0xFF0A121C : 0xFF6F8C97));
        c.drawRect(0, hz, w, h, tinta(noite ? 0xFF0B1016 : 0xFFA9B49F));
        m = new Path();
        m.moveTo(vx - 7, hz); m.lineTo(vx + 7, hz); m.lineTo(vx + l * 1.6f, h); m.lineTo(vx - l * 1.6f, h); m.close();
        c.drawPath(m, tinta(noite ? 0xFF151B22 : 0xFF59646B));
        Paint borda = linha(linha, 4);
        borda.setAlpha(128);
        c.drawLine(vx - 6, hz, vx - l * 1.5f, h, borda);
        c.drawLine(vx + 6, hz, vx + l * 1.5f, h, borda);
        Paint faixa = tinta(linha);
        faixa.setAlpha(217);
        float u = l / 453;
        for (float[] f : new float[][]{{12, 20}, {30, 46}, {66, 100}, {142, 212}, {300, 440}}) {
            float a = f[0] * u, b = f[1] * u;
            m = new Path();
            m.moveTo(vx - a * .012f, hz + a); m.lineTo(vx + a * .012f, hz + a); m.lineTo(vx + b * .012f, hz + b); m.lineTo(vx - b * .012f, hz + b); m.close();
            c.drawPath(m, faixa);
        }
        if (noite) for (float[] f : new float[][]{{210, 5, .95f, 0}, {250, 3, .6f, 0}, {180, 2, .6f, 1}, {-210, 5, .9f, 2}, {-255, 3, .5f, 2}, {-178, 2, .6f, 3}}) {
            Paint p = linha(new int[]{0xFFE5392F, 0xFFFF7A4D, 0xFFFFF1CF, 0xFFF0B45A}[(int) f[3]], f[1]);
            p.setAlpha(Math.round(255 * f[2]));
            m = new Path();
            m.moveTo(vx + f[0] * .06f, hz + 4);
            m.quadTo(vx + f[0] * .36f, hz + l * .34f, vx + f[0] * 1.7f, h);
            c.drawPath(m, p);
        }
        // clareia ou escurece o lado do relógio
        int v = noite ? 0x0A0D11 : 0xDDE2E6;
        c.drawRect(0, 0, 1010, h, degrade(0, 0, 1010, 0, new int[]{0xE6000000 | v, 0xD0000000 | v, v}, new float[]{.2f, .5f, 1}));
    }

    /** O lado direito do fundo, onde está o desenho, em w x h pixels. */
    static Bitmap miniatura(Context x, String qual, boolean noite, int w, int h) {
        int id = foto(x, "m_", qual);
        if (id != 0) return BitmapFactory.decodeResource(x.getResources(), id);
        Bitmap m = fundo(qual, noite, Math.max(w, h * 1832 / 984), h, h / 984f), r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(r).drawBitmap(m, w - m.getWidth(), 0, null);
        m.recycle();
        return r;
    }
}
