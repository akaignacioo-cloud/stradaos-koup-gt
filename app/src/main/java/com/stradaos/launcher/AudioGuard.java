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
 * Protector opcional de Wi-Fi/RAM para apps de streaming locales en la radio (desactivado por defecto en v2.66).
 *
 * v2.66 (Fix ZLink + Radio FM):
 *  - Desactivado por defecto para no interferir con ZLink, CarPlay, Android Auto ni la Radio FM del MCU.
 *  - Se eliminó por completo el envío automático de KEYCODE_MEDIA_PLAY, que podía robar el foco de audio
 *    entre ZLink y Radio FM al pausar o cambiar de fuente.
 *  - Si el usuario lo activa manualmente para Tidal instalado en la propia radio, solo mantiene Wi-Fi
 *    en alto rendimiento y libera caché de tiles del mapa si la RAM libre cae bajo 200 MB (sin borrar CarPhoto).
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
    private static boolean enabled = false;

    private static WifiManager.WifiLock wifiLock;
    private static PowerManager.WakeLock wakeLock;

    private static long silentSinceMs;
    private static long lastTrimMs;
    private static long boostUntilMs;

    private static final Runnable tick = new Runnable() {
        public void run() {
            if (!running || appCtx == null) return;
            if (!enabled) {
                running = false;
                releaseLocks();
                return;
            }
            try { step(); } catch (Throwable ignored) { }
            h.postDelayed(this, 8000L);
        }
    };

    static void start(Context ctx) {
        if (ctx == null) return;
        appCtx = ctx.getApplicationContext();
        SharedPreferences p = appCtx.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        enabled = p.getBoolean(PREF_ENABLED, false);
        if (!enabled) {
            stop();
            return;
        }
        if (!running) {
            running = true;
            h.removeCallbacks(tick);
            h.postDelayed(tick, 8000L);
        }
    }

    static void stop() {
        running = false;
        h.removeCallbacks(tick);
        releaseLocks();
    }

    static boolean isEnabled(Context ctx) {
        if (ctx == null) return enabled;
        return ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, false);
    }

    static void setEnabled(Context ctx, boolean on) {
        enabled = on;
        if (ctx != null) {
            ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, on).apply();
        }
        if (on) {
            if (ctx != null) start(ctx);
        } else {
            stop();
        }
    }

    /** Mantenido por compatibilidad con controles multimedia manuales. */
    static void notifyUserMediaToggle() {
        silentSinceMs = 0L;
    }

    /** Solo actúa si el usuario activó explícitamente AudioGuard para apps de música locales. */
    static void armForMusicLaunch(Context ctx) {
        if (ctx == null || !isEnabled(ctx)) return;
        start(ctx);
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
            acquireLocks();
            maybeTrimLowRam(now);
            return;
        }

        if (silentSinceMs == 0L) silentSinceMs = now;

        // Soltar bloqueos tras 90 s en silencio real sin inyectar nunca teclas multimedia a ZLink/Radio FM
        if (now > boostUntilMs && (now - silentSinceMs) > 90000L) {
            releaseLocks();
        }
    }

    private static void maybeTrimLowRam(long now) {
        if (now - lastTrimMs < 90000L) return;
        try {
            ActivityManager act = (ActivityManager) appCtx.getSystemService(Context.ACTIVITY_SERVICE);
            if (act == null) return;
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            act.getMemoryInfo(mi);
            long availMb = mi.availMem / (1024L * 1024L);
            if (mi.lowMemory || availMb < 200L) {
                lastTrimMs = now;
                trimLauncherMemory();
            }
        } catch (Throwable ignored) { }
    }

    static void trimLauncherMemory() {
        try { LiveMapView.trimMemory(60); } catch (Throwable ignored) { }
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
