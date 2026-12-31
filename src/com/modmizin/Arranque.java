package com.modmizin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/**
 * Ao ligar, a ROM abre o launcher da Suding antes de o Android liberar os apps comuns e não chama mais o launcher
 * padrão. Aqui o MOD Mizin assume uma única vez por boot.
 */
public class Arranque extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { assume(c); }

    static void assume(Context c) {
        if (!Mod.ativo(c)) return;
        Mod.telas(c);
        int boot = Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        if (boot == Mod.sp(c).getInt("boot_assumido", -1)) return;
        Mod.sp(c).edit().putInt("boot_assumido", boot).apply();
        c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }
}
