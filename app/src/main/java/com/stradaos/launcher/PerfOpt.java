package com.stradaos.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * Optimización automática y configurable para pantallas Android de carro (especialmente unidades con 1–2 GB RAM,
 * SoC Allwinner/MTK/Unisoc y GPUs modestas). Compatible con Android 4.1+ (API 16).
 *
 * Modos ("perf_mode"):
 *  - "auto": activa modo fluido automáticamente en pantallas con <= 2,3 GB RAM, heap <= 128 MB, low-RAM o <= 4 núcleos.
 *  - "smooth": fuerza modo fluido (RGB_565 en fondos/teselas base, cadencia adaptable, blur ligero, menos overdraw).
 *  - "quality": calidad máxima (ARGB_8888, 30–60 fps completos).
 */
final class PerfOpt {
    private PerfOpt() { }

    static final String MODE_AUTO = "auto";
    static final String MODE_SMOOTH = "smooth";
    static final String MODE_QUALITY = "quality";

    /** true cuando conviene priorizar fluidez y ahorro de RAM/GPU. */
    static volatile boolean lowPerf = false;
    /** true cuando la pantalla fue detectada como modesta en hardware. */
    static volatile boolean detectedModest = false;
    /** RAM total estimada en MB (0 si no se pudo leer). */
    static volatile int totalRamMb = 0;
    /** Núcleos de CPU disponibles. */
    static volatile int cpuCores = 0;

    static void init(Context ctx, SharedPreferences prefs) {
        detectHardware(ctx);
        apply(prefs);
    }

    static void apply(SharedPreferences prefs) {
        String m = prefs != null ? prefs.getString("perf_mode", MODE_AUTO) : MODE_AUTO;
        if (MODE_SMOOTH.equals(m)) lowPerf = true;
        else if (MODE_QUALITY.equals(m)) lowPerf = false;
        else lowPerf = detectedModest;
    }

    private static void detectHardware(Context ctx) {
        boolean modest = Build.VERSION.SDK_INT < 21;
        int cores = 1;
        try { cores = Runtime.getRuntime().availableProcessors(); } catch (Throwable ignored) { }
        cpuCores = cores;
        if (cores <= 4) modest = true;

        long maxHeapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L);
        if (maxHeapMb > 0 && maxHeapMb <= 140) modest = true;

        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                if (Build.VERSION.SDK_INT >= 19 && am.isLowRamDevice()) modest = true;
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (mi.totalMem > 0) {
                    int mb = (int) (mi.totalMem / (1024L * 1024L));
                    totalRamMb = mb;
                    if (mb <= 2350) modest = true;
                }
            }
        } catch (Throwable ignored) { }
        detectedModest = modest;
    }

    /** Intervalo entre fotogramas del mapa en vivo (ms): 45 ms (~22 fps) en modo fluido, 33 ms (~30 fps) en calidad. */
    static int mapFrameMs() { return lowPerf ? 45 : 33; }

    /** Intervalo mínimo de refresco de la aguja del velocímetro (ms): 33 ms en modo fluido, 16 ms en calidad. */
    static int gaugeFrameMs() { return lowPerf ? 33 : 16; }

    /** Libera cachés pesadas del launcher antes de abrir Android Auto (ZLink/TLink/HUR) para máxima fluidez. */
    static void boostForAndroidAuto(Context ctx) {
        try { LiveMapView.trimMemory(80); } catch (Throwable ignored) { }
        try { CarPhoto.clearCache(); } catch (Throwable ignored) { }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                // Liberar apps espejo en conflicto que suelen competir por el USB / RAM con Android Auto
                String[] hogs = {"net.easyconn", "com.carbit.carlink", "com.carbit.link", "com.paplink.carlink"};
                for (String pkg : hogs) {
                    try { am.killBackgroundProcesses(pkg); } catch (Throwable ignored) { }
                }
            }
        } catch (Throwable ignored) { }
    }

    /** Resumen legible para Ajustes -> Sistema. */
    static String summary(SharedPreferences prefs) {
        String m = prefs.getString("perf_mode", MODE_AUTO);
        String hw = totalRamMb > 0
            ? (String.format(java.util.Locale.US, "%.1f GB RAM", totalRamMb / 1024f) + " · " + cpuCores + " núcleos")
            : (cpuCores + " núcleos");
        if (MODE_SMOOTH.equals(m)) return "Fluido activado (" + hw + ")";
        if (MODE_QUALITY.equals(m)) return "Máxima calidad (" + hw + ")";
        return (lowPerf ? "Auto → Fluido" : "Auto → Calidad") + " (" + hw + ")";
    }
}
