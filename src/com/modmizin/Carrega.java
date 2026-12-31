package com.modmizin;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;

/**
 * Tela inicial provisória: enquanto o Android ainda não liberou os dados do usuário, ela é escolhida no lugar da de fábrica
 * ("O smartphone está iniciando…", com o papel de parede da ROM). Liberado, sai e o Android abre o Início.
 * Aqui não se pode ler as preferências comuns; o motor não usa nenhuma e já começa a ligar.
 */
public final class Carrega extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable espera = this::confere;
    private int voltas;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!getSystemService(UserManager.class).isUserUnlocked()) {
            Carregamento.mostra(this, false);
            Motor.get(this);
            return;
        }
        // alguém da ROM abriu esta tela com a box já ligada
        inicio();
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing()) confere();
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(espera);
    }

    private void confere() {
        h.removeCallbacks(espera);
        if (getSystemService(UserManager.class).isUserUnlocked()) {
            ComponentName n = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).resolveActivity(getPackageManager());
            if (n != null && !n.getClassName().equals(Carrega.class.getName())) {
                finish();
                overridePendingTransition(0, 0);
                return;
            }
            // nunca prender a box aqui: se o Android insistir nesta tela, abre o Início à força
            if (++voltas > 10) {
                voltas = 0;
                inicio();
            }
        }
        h.postDelayed(espera, 200);
    }

    private void inicio() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    @Override public void onBackPressed() { }
}
