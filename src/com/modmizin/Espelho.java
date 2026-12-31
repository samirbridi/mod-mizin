package com.modmizin;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

/**
 * Cópia da barra lateral dentro do Início, no mesmo lugar. As Configurações do Android escondem toda janela sobreposta, e a
 * barra é uma: sem esta cópia a pessoa ficaria ali sem Voltar nem Início. O desenho e os toques são os da própria barra.
 */
final class Espelho extends View {
    private Bitmap copia;

    Espelho(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Lateral.ESPELHOS.add(this);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Mod.dp(getContext(), Mod.RAIL_DP), MeasureSpec.getSize(h));
    }

    @Override
    protected void onDraw(Canvas c) {
        View b = Lateral.barra();
        if (b == null || b.getWidth() == 0 || b.getHeight() == 0) return;
        if (copia == null || copia.getWidth() != b.getWidth() || copia.getHeight() != b.getHeight())
            copia = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        // desenha fora da tela: as duas janelas não podem dividir o mesmo desenho acelerado
        b.draw(new Canvas(copia));
        c.drawBitmap(copia, 0, 0, null);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        View b = Lateral.barra();
        return b != null && b.dispatchTouchEvent(e);
    }
}
