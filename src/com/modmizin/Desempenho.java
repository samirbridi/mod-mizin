package com.modmizin;

import android.content.Context;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Map;

/**
 * Perfil da CPU. Só muda valores em /sys (voltam ao de fábrica a cada boot), por isso é reaplicado ao iniciar.
 * O controle térmico do kernel continua ligado: acima do limite ele mesmo baixa a velocidade.
 */
final class Desempenho {
    static final String FRIO = "frio", RAPIDO = "rapido";
    static final int RAPIDO_T0 = 65, RAPIDO_T1 = 68, RAPIDO_MIN = 1401600, RAPIDO_MAX = 1958400;
    static final int FRIO_T0 = 50, FRIO_T1 = 53, FRIO_MIN = 1113600, FRIO_MAX = 1804800;

    private static final int MORNO = 62, MORNO_MAX = 1747200, CHIP_QUENTE = 88;
    private static final String[] CHIP = {"cpuss-0-usr", "cpu-1-0-usr", "cpu-1-1-usr", "cpu-1-2-usr", "cpu-1-3-usr"};
    private static final Map<String, File> ZONAS = new HashMap<>();
    private static int teto;

    private Desempenho() { }

    static String perfil(Context c) { return Mod.sp(c).getString("perfil", FRIO); }

    static void perfil(Context c, String p) {
        Mod.sp(c).edit().putString("perfil", p).remove("perf_alerta").apply();
        aplica(c);
    }

    /**
     * Ao instalar apps, o serviço de desempenho da Qualcomm solta o teto por instantes até 2,2 GHz, ponto que já reiniciou
     * esta box. O nível 2 do limitador térmico trava os núcleos grandes em 1,96 GHz e resiste a isso; o kernel pode zerá-lo
     * depois de uma redução por calor, por isso é conferido a cada minuto.
     */
    static void trava(Context c) {
        if (!Caixa.velocidade()) return;
        Motor.get(c).shell("for d in /sys/class/thermal/cooling_device*; do if [ \"$(cat $d/type)\" = thermal-cpufreq-4 ] && [ \"$(cat $d/cur_state)\" -lt 2 ]; then "
                + "echo 2 > $d/cur_state; fi; done", null);
        calor(c, true);
    }

    /**
     * Acima de 65 °C na placa o kernel derruba os núcleos rápidos direto para 1,11 GHz. Para não chegar lá, o teto cai para
     * 1,75 GHz com a placa em 62 °C ou o chip em 88 °C, e volta a 1,96 GHz com a placa abaixo de 59 °C e o chip abaixo de 78 °C.
     * Conferido a cada 15 s: com carga total o chip sobe bem antes da placa (95 °C em 71 s, medido em 2026-12-30).
     */
    static void calor(Context c, boolean repete) {
        if (!RAPIDO.equals(perfil(c)) || !Caixa.velocidade()) return;
        int p = temp("quiet-therm-step"), k = -1, m = teto;
        for (String z : CHIP) k = Math.max(k, temp(z));
        if (p >= MORNO || k >= CHIP_QUENTE) m = MORNO_MAX;
        else if (p >= 0 && k >= 0 && p < MORNO - 3 && k < CHIP_QUENTE - 10) m = RAPIDO_MAX;
        if (m == 0 || m == teto && !repete) return;
        teto = m;
        Motor.get(c).shell("for i in 4 5 6 7; do echo " + m + " > /sys/devices/system/cpu/cpu$i/cpufreq/scaling_max_freq; done", null);
    }

    /** O piso do perfil rápido evita o sobe e desce entre 1,11 e 1,96 GHz, que aparecia como engasgo ao tocar na tela. */
    static void aplica(Context c) {
        if (!Caixa.velocidade()) return;
        boolean r = RAPIDO.equals(perfil(c));
        teto = r ? RAPIDO_MAX : 0;
        int t0 = (r ? RAPIDO_T0 : FRIO_T0) * 1000, t1 = (r ? RAPIDO_T1 : FRIO_T1) * 1000, mn = r ? RAPIDO_MIN : FRIO_MIN, mx = r ? RAPIDO_MAX : FRIO_MAX;
        Motor.get(c).shell("for z in /sys/class/thermal/thermal_zone*; do if [ \"$(cat $z/type)\" = quiet-therm-step ]; then "
                + "echo " + t1 + " > $z/trip_point_1_temp; echo " + t0 + " > $z/trip_point_0_temp; fi; done; "
                + "for i in 4 5 6 7; do echo " + mx + " > /sys/devices/system/cpu/cpu$i/cpufreq/scaling_max_freq; "
                + "echo " + mn + " > /sys/devices/system/cpu/cpu$i/cpufreq/scaling_min_freq; done", x -> trava(c));
    }

    /** No boot: se a box caiu por calor, travamento ou watchdog com o perfil rápido, volta ao frio sozinha. */
    static void inicia(Context c) {
        int boot = Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        Motor.get(c).shell("getprop ro.boot.bootreason; getprop sys.boot.reason", s -> {
            boolean ruim = s.matches("(?i).*(thermal|panic|watchdog|wdog|wdt).*");
            if (ruim && RAPIDO.equals(perfil(c)) && boot != Mod.sp(c).getInt("perf_boot", -1))
                Mod.sp(c).edit().putString("perfil", FRIO).putString("perf_alerta", s.split("\t")[0]).apply();
            Mod.sp(c).edit().putInt("perf_boot", boot).apply();
            aplica(c);
        });
    }

    static synchronized int temp(String tipo) {
        if (ZONAS.isEmpty()) {
            File[] zs = new File("/sys/class/thermal").listFiles();
            if (zs != null) for (File z : zs) if (z.getName().startsWith("thermal_zone")) ZONAS.put(String.valueOf(le(new File(z, "type"))), new File(z, "temp"));
        }
        try { return Math.round(Integer.parseInt(le(ZONAS.get(tipo)).trim()) / 1000f); } catch (Exception e) { return -1; }
    }

    /** O primeiro sensor que existir: os nomes mudam de um processador para outro. */
    static int primeira(String... l) {
        for (String z : l) { int t = temp(z); if (t > 0) return t; }
        return -1;
    }

    static int mhz() {
        try { return Integer.parseInt(le(new File("/sys/devices/system/cpu/cpu4/cpufreq/scaling_cur_freq")).trim()) / 1000; }
        catch (Exception e) { return -1; }
    }

    private static String le(File f) {
        try (BufferedReader b = new BufferedReader(new FileReader(f))) { return b.readLine(); } catch (Exception e) { return null; }
    }
}
