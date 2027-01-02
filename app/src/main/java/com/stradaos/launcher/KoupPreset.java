package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Precarga inicial no destructiva para el Kia Cerato Koup 2015 (Nu 2.0L MPI G4NA · 6MT · SIM2K-241).
 *
 * Se ejecuta una sola vez en instalaciones limpias ("koup_seeded_v1"):
 *  - Activa el tema exclusivo gratuito «Koup GT» en modo oscuro con acento rojo Kia GT (#E3262F).
 *  - Copia la foto recortada del Koup plateado (assets/koup_gt_car.png) a car_custom.png si aún no hay foto.
 *  - Precarga los mantenimientos oficiales del Manual del Propietario 2015 (aceite 5W-20/5W-30, caja 6MT 75W-85,
 *    refrigerante 6,0 L, frenos/embrague DOT-3/4, rotación 215/45R17 @ 32 psi, filtro de aire, Revisión Técnica).
 *  - Deja prellenado el modelo del vehículo para el escáner OBD-II.
 *  - Marca setup_done=true para arrancar directo al tablero Koup GT sin bloqueo inicial.
 */
final class KoupPreset {
    private KoupPreset() { }

    static final String ASSET_CAR = "koup_gt_car.png";
    private static final String SEED_KEY = "koup_seeded_v1";
    private static final String AUDIO_FIX_V266 = "koup_audio_fix_v266";

    static void initIfNeeded(Context ctx, SharedPreferences prefs) {
        if (prefs == null) return;
        ensureCarPhoto(ctx);
        // Migración única v2.66: apagar AudioGuard, EQ global sesión 0 y servidor QR en segundo plano
        // para eliminar conflictos de audio con ZLink / Radio FM y reducir consumo de CPU/RAM al encender.
        if (!prefs.getBoolean(AUDIO_FIX_V266, false)) {
            SharedPreferences.Editor fix = prefs.edit();
            fix.putBoolean(AUDIO_FIX_V266, true);
            fix.putBoolean(AudioGuard.PREF_ENABLED, false);
            fix.putInt("koup_dsp_preset", KoupSuite.DSP_OFF);
            fix.putBoolean("kc_enabled", false);
            if (!prefs.contains("koup_map_src")) fix.putString("koup_map_src", "auto");
            if (ctx != null && KoupSuite.findInstalled(ctx, new String[]{"com.waze"}) != null) {
                if (!prefs.contains("nav_app")) fix.putString("nav_app", "com.waze");
            }
            fix.apply();
            KoupSuite.releaseDsp();
            AudioGuard.stop();
        }
        if (prefs.getBoolean(SEED_KEY, false)) return;

        SharedPreferences.Editor e = prefs.edit();
        e.putBoolean(SEED_KEY, true);

        // Arrancar directamente en el tema exclusivo Koup GT (oscuro, rojo Kia GT)
        if (!prefs.contains("premium_theme")) e.putString("premium_theme", KoupGT.ID);
        if (!prefs.contains("theme")) e.putString("theme", "dark");
        if (!prefs.contains("accent")) e.putInt("accent", KoupGT.KIA_RED);

        // Datos del vehículo (editables en Ajustes -> Tu vehículo)
        if (!prefs.contains("car_name")) e.putString("car_name", "Kia Cerato Koup");
        if (!prefs.contains("car_tag")) e.putString("car_tag", "2.0 GT · 6MT");
        if (!prefs.contains("speed_unit")) e.putString("speed_unit", "kmh");
        if (!prefs.contains("maint_unit")) e.putString("maint_unit", "km");
        if (!prefs.contains("speedo")) e.putInt("speedo", 2);           // mixto: aro + número grande
        if (!prefs.contains("oil_interval_km")) e.putFloat("oil_interval_km", 10000f);
        if (!prefs.contains("perf_mode")) e.putString("perf_mode", PerfOpt.MODE_AUTO);
        if (!prefs.contains("auto_update")) e.putBoolean("auto_update", false);
        if (!prefs.contains("setup_done")) e.putBoolean("setup_done", true);

        // Precargar mantenimientos oficiales del manual (solo si la lista está vacía)
        String curMaint = prefs.getString("maint", "[]");
        if (curMaint == null || curMaint.trim().length() <= 2) {
            e.putString("maint", buildDefaultMaintJson());
        }
        e.apply();

        // Perfil de vehículo en preferencias OBD (para diagnóstico/IA cuando se conecte ELM327)
        try {
            SharedPreferences obdPrefs = Obd.prefs(ctx);
            if (obdPrefs.getString("obd_vehicle", "").trim().length() == 0) {
                obdPrefs.edit().putString("obd_vehicle", "Kia Cerato Koup 2015 Nu 2.0 MPI (G4NA) 6MT SIM2K-241").apply();
            }
        } catch (Throwable ignored) { }
    }

    /** Copia assets/koup_gt_car.png a filesDir/car_custom.png si aún no existe foto del vehículo. */
    static void ensureCarPhoto(Context ctx) {
        try {
            File dst = new File(ctx.getFilesDir(), CarPhoto.FILE);
            if (dst.exists() && dst.length() > 1000) return;
            InputStream in = ctx.getAssets().open(ASSET_CAR);
            FileOutputStream os = new FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            os.close();
            in.close();
            CarPhoto.clearCache();
        } catch (Throwable ignored) { }
    }

    private static String buildDefaultMaintJson() {
        long now = System.currentTimeMillis();
        JSONArray arr = new JSONArray();
        // Tareas verificadas según Manual del Propietario Kia Cerato Koup 2015 (Cap. 7 y Cap. 8)
        addTask(arr, "Aceite motor (4,0 L 5W-30 A5)", "oil_barrel", 10000, 12, now);
        addTask(arr, "Rotación y 32 psi (215/45R17)", "tire_repair", 10000, 6, now);
        addTask(arr, "Revisión Técnica (Chile)", "fact_check", 0, 12, now);
        addTask(arr, "Filtro de aire (Nu 2.0 MPI)", "air", 15000, 12, now);
        addTask(arr, "Freno/Embrague (DOT-3/4)", "opacity", 40000, 24, now);
        addTask(arr, "Refrigerante (6,0 L aluminio)", "severe_cold", 40000, 24, now);
        addTask(arr, "Caja manual 6MT (1,9 L 75W-85)", "settings", 60000, 48, now);
        return arr.toString();
    }

    private static void addTask(JSONArray arr, String name, String icon, double km, double mo, long now) {
        try {
            JSONObject o = new JSONObject();
            o.put("n", name);
            o.put("ic", icon);
            o.put("km", km);
            o.put("mo", mo);
            o.put("lkm", 0);
            o.put("ld", now);
            arr.put(o);
        } catch (Throwable ignored) { }
    }
}
