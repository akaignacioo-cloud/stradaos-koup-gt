package com.stradaos.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.widget.Toast;

/**
 * Protector «Anti-Corte Tidal / Música» para radios Android (evita silencios tras 2–3 canciones / ~5 min).
 *
 * Qué hace activamente en segundo plano:
 *  1. Mantiene Wi-Fi en alto rendimiento (WIFI_MODE_FULL_HIGH_PERF) y CPU sin modo suspensión (PARTIAL_WAKE_LOCK)
 *     mientras la música está sonando, evitando que Android corte el socket de streaming de Tidal a los 5 min.
 *  2. Vigila la memoria libre: si la radio baja de ~220 MB libres mientras suena música, libera cachés del mapa
 *     y foto del launcher para que Android no cierre Tidal (com.aspiro.tidal) por falta de RAM.
 *  3. Auto-reanudación inteligente (1 solo intento por corte inesperado): si la música llevaba >= 12 s sonando y
 *     se corta sin que el usuario haya presionado Pausa, libera RAM y envía KEYCODE_MEDIA_PLAY tras ~4,5 s.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class AudioGuard {
    private AudioGuard() { }

    static final String PKG_TIDAL = "com.aspiro.tidal";
    static final String PREF_ENABLED = "audio_guard_on";

    private static final Handler h = new Handler(Looper.getMainLooper());
    private static Context appCtx;
    private static boolean running;
    private static boolean enabled = true;

    private static WifiManager.WifiLock wifiLock;
    private static PowerManager.WakeLock wakeLock;

    private static long playStartMs;
    private static long silentSinceMs;
    private static long userPausedUntilMs;
    private static long lastRescueMs;
    private static long lastTrimMs;
    private static long boostUntilMs;
    private static boolean armedForDrop;
    private static boolean rescuedThisDrop;

    private static final Runnable tick = new Runnable() {
        public void run() {
            if (!running || appCtx == null) return;
            try { step(); } catch (Throwable ignored) { }
            h.postDelayed(this, 3000L);
        }
    };

    static void start(Context ctx) {
        if (ctx == null) return;
        appCtx = ctx.getApplicationContext();
        SharedPreferences p = appCtx.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        enabled = p.getBoolean(PREF_ENABLED, true);
        if (!running) {
            running = true;
            h.removeCallbacks(tick);
            h.postDelayed(tick, 3000L);
        }
    }

    static void stop() {
        running = false;
        h.removeCallbacks(tick);
        releaseLocks();
    }

    static boolean isEnabled(Context ctx) {
        if (ctx == null) return enabled;
        return ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, true);
    }

    static void setEnabled(Context ctx, boolean on) {
        enabled = on;
        if (ctx != null) {
            ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, on).apply();
        }
        if (!on) {
            armedForDrop = false;
            releaseLocks();
        }
    }

    /** Llamar cuando el usuario toca Pausa/Play manualmente en StradaOS para nunca pelear contra una pausa voluntaria. */
    static void notifyUserMediaToggle() {
        userPausedUntilMs = SystemClock.uptimeMillis() + 20000L;
        armedForDrop = false;
        rescuedThisDrop = false;
        playStartMs = 0L;
    }

    /** Activa protección inmediata durante 3 minutos al lanzar Tidal / música para proteger el arranque del stream. */
    static void armForMusicLaunch(Context ctx) {
        if (ctx != null) start(ctx);
        if (!enabled) return;
        boostUntilMs = SystemClock.uptimeMillis() + 180000L;
        acquireLocks();
        trimLauncherMemory();
    }

    private static void step() {
        if (!enabled) {
            releaseLocks();
            return;
        }
        AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        long now = SystemClock.uptimeMillis();
        boolean active = false;
        try { active = am.isMusicActive(); } catch (Throwable ignored) { }

        if (active) {
            silentSinceMs = 0L;
            rescuedThisDrop = false;
            if (playStartMs == 0L) playStartMs = now;
            if (now - playStartMs >= 12000L && now >= userPausedUntilMs) {
                armedForDrop = true;
            }
            acquireLocks();
            maybeTrimLowRam(now);
            return;
        }

        // Música no activa en este tick
        playStartMs = 0L;
        if (silentSinceMs == 0L) silentSinceMs = now;

        // Si estaba sonando continuamente y se cayó de la nada (sin que el usuario tocara Pausa)
        if (armedForDrop && !rescuedThisDrop && now >= userPausedUntilMs
            && (now - silentSinceMs) >= 4500L && (now - lastRescueMs) >= 35000L) {
            rescuedThisDrop = true;
            armedForDrop = false;
            lastRescueMs = now;
            acquireLocks();
            trimLauncherMemory();
            sendMediaPlay(am);
            try {
                Toast.makeText(appCtx, "Anti-corte: reanudando música…", Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) { }
            return;
        }

        // Soltar bloqueos tras 2 min en silencio real (ahorra recursos cuando está estacionado sin música)
        if (now > boostUntilMs && (now - silentSinceMs) > 120000L) {
            releaseLocks();
        }
    }

    private static void maybeTrimLowRam(long now) {
        if (now - lastTrimMs < 60000L) return;
        try {
            ActivityManager act = (ActivityManager) appCtx.getSystemService(Context.ACTIVITY_SERVICE);
            if (act == null) return;
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            act.getMemoryInfo(mi);
            long availMb = mi.availMem / (1024L * 1024L);
            if (mi.lowMemory || availMb < 240L) {
                lastTrimMs = now;
                trimLauncherMemory();
            }
        } catch (Throwable ignored) { }
    }

    static void trimLauncherMemory() {
        try { LiveMapView.trimMemory(60); } catch (Throwable ignored) { }
        try { CarPhoto.clearCache(); } catch (Throwable ignored) { }
    }

    @SuppressWarnings("deprecation")
    private static void acquireLocks() {
        if (appCtx == null) return;
        try {
            if (wifiLock == null) {
                WifiManager wm = (WifiManager) appCtx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    int mode = Build.VERSION.SDK_INT >= 29
                        ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                        : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                    wifiLock = wm.createWifiLock(mode, "stradaos:tidal_wifi");
                    wifiLock.setReferenceCounted(false);
                }
            }
            if (wifiLock != null && !wifiLock.isHeld()) wifiLock.acquire();
        } catch (Throwable ignored) { }

        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stradaos:tidal_cpu");
                    wakeLock.setReferenceCounted(false);
                }
            }
            if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
        } catch (Throwable ignored) { }
    }

    private static void releaseLocks() {
        try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (Throwable ignored) { }
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Throwable ignored) { }
    }

    private static void sendMediaPlay(AudioManager am) {
        try {
            long t = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0);
            KeyEvent up = new KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0);
            if (Build.VERSION.SDK_INT >= 19) {
                am.dispatchMediaKeyEvent(down);
                am.dispatchMediaKeyEvent(up);
            } else {
                Intent i1 = new Intent(Intent.ACTION_MEDIA_BUTTON);
                i1.putExtra(Intent.EXTRA_KEY_EVENT, down);
                appCtx.sendOrderedBroadcast(i1, null);
                Intent i2 = new Intent(Intent.ACTION_MEDIA_BUTTON);
                i2.putExtra(Intent.EXTRA_KEY_EVENT, up);
                appCtx.sendOrderedBroadcast(i2, null);
            }
        } catch (Throwable ignored) { }
    }

    /** Abre directamente los ajustes de batería / app de Tidal para dejarla «Sin restricciones». */
    static void openTidalBatterySettings(Context ctx) {
        if (ctx == null) return;
        // 1) Si Tidal está instalado en la radio, abrir su ficha directa (Batería -> Sin restricciones)
        try {
            ctx.getPackageManager().getPackageInfo(PKG_TIDAL, 0);
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + PKG_TIDAL));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            Toast.makeText(ctx, "Toca «Batería» → «Sin restricciones» para que Android no cierre Tidal", Toast.LENGTH_LONG).show();
            return;
        } catch (Throwable ignored) { }

        // 2) Si Tidal no está instalado o falla, abrir la lista global de optimización de batería
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                Intent b = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                b.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(b);
                Toast.makeText(ctx, "Busca Tidal (o tu app de CarPlay) y déjala en «No optimizar»", Toast.LENGTH_LONG).show();
                return;
            } catch (Throwable ignored) { }
        }
        try {
            Intent s = new Intent(Settings.ACTION_SETTINGS);
            s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(s);
        } catch (Throwable ignored) { }
    }
}
