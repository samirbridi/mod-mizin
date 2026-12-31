package com.modmizin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** O nome MOD MIZIN em letras de traço único (100 de altura) e os avisos que aparecem junto dele. */
final class Marca {
    static final int AMBAR = 0xFFF0B45A, CLARO = 0xFFF2F5F7, APAGADO = 0xFF39424A, TEXTO = 0xFFC3CCD3;
    static final float LARGURA = 780;
    static final String HOBBY = "Feito por hobby, só para boxes Carlinkit. Não é um produto da Carlinkit nem tem autorização dela.";
    static final String RISCO = "Use por sua conta e risco. O autor não se responsabiliza por danos ao equipamento.";
    private static final Path MOD = new Path(), MIZIN = new Path();

    static {
        float x = m(MOD, 0) + 34;
        MOD.addOval(x, 0, x + 100, 100, Path.Direction.CW);
        x += 134;
        MOD.moveTo(x, 0); MOD.lineTo(x, 100); MOD.lineTo(x + 24, 100);
        MOD.cubicTo(x + 88, 100, x + 88, 0, x + 24, 0); MOD.close();
        x = m(MIZIN, x + 72 + 84) + 38;
        x = i(MIZIN, x) + 34;
        MIZIN.moveTo(x, 0); MIZIN.lineTo(x + 70, 0); MIZIN.lineTo(x, 100); MIZIN.lineTo(x + 70, 100);
        x = i(MIZIN, x + 70 + 34) + 38;
        MIZIN.moveTo(x, 100); MIZIN.lineTo(x, 0); MIZIN.lineTo(x + 74, 100); MIZIN.lineTo(x + 74, 0);
    }

    private Marca() { }

    private static float m(Path p, float x) {
        p.moveTo(x, 100); p.lineTo(x, 0); p.lineTo(x + 42, 62); p.lineTo(x + 84, 0); p.lineTo(x + 84, 100);
        return x + 84;
    }

    private static float i(Path p, float x) { p.moveTo(x, 0); p.lineTo(x, 100); return x; }

    static Paint traco() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(10);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    /** Desenha o nome a partir de 0,0. O que passa de {@code aceso} (0 a 1) fica apagado. */
    static void desenha(Canvas c, Paint p, float aceso) {
        if (aceso < 1) nome(c, p, APAGADO, APAGADO);
        c.save();
        c.clipRect(-10, -10, (LARGURA + 20) * aceso - 10, 110);
        nome(c, p, CLARO, AMBAR);
        c.restore();
    }

    private static void nome(Canvas c, Paint p, int a, int b) {
        p.setColor(a);
        c.drawPath(MOD, p);
        p.setColor(b);
        c.drawPath(MIZIN, p);
    }

    static String versao(Context c) {
        try { return "Versão " + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return ""; }
    }

    /** O nome aceso, na altura da própria View. */
    static View view(Context c) {
        Paint p = traco();
        View v = new View(c) {
            @Override protected void onDraw(Canvas k) {
                float e = Math.min(getHeight() / 120f, getWidth() / (LARGURA + 20));
                k.translate((getWidth() - LARGURA * e) / 2, 10 * e);
                k.scale(e, e);
                desenha(k, p, 1);
            }
        };
        v.setContentDescription("MOD Mizin");
        return v;
    }
}
