package com.modmizin;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** A foto que a pessoa escolhe para o fundo. Fica só dentro do app, reduzida ao tamanho da tela. */
final class Foto {
    static final int PEDIDO = 402;

    private Foto() { }

    static File arquivo(Context c) { return new File(c.getFilesDir(), "fundo.jpg"); }

    static void pede(Activity a) {
        try { a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PEDIDO); }
        catch (ActivityNotFoundException e) { Toast.makeText(a, "Não há app para escolher fotos", Toast.LENGTH_SHORT).show(); }
    }

    static void chegou(Activity a, int q, int res, Intent d, Runnable pronto) {
        if (q != PEDIDO || res != Activity.RESULT_OK || d == null || d.getData() == null) return;
        Uri u = d.getData();
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream i = a.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(i, null, o); }
                int s = 1;
                while (Math.max(o.outWidth, o.outHeight) / s > 2560) s *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = s;
                Bitmap b;
                try (InputStream i = a.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(i, null, o); }
                if (b == null) throw new IllegalStateException("imagem ilegível");
                try (FileOutputStream f = new FileOutputStream(arquivo(a))) { b.compress(Bitmap.CompressFormat.JPEG, 90, f); }
                b.recycle();
                Mod.sp(a).edit().putString("fundo", Desenho.FOTO).apply();
                h.post(pronto);
            } catch (Exception | OutOfMemoryError e) {
                h.post(() -> Toast.makeText(a, "Não consegui abrir essa imagem", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }
}
