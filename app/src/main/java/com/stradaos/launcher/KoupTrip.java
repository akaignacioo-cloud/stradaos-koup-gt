package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.Locale;

/**
 * Computador de viaje GPS, caché de clima sin conexión y memoria de última canción para StradaOS Koup GT.
 *
 * Funciones:
 *  - Viajes GPS: distancia del viaje (km), velocidad máxima, velocidad promedio y tiempo en movimiento
 *    (guardado automáticamente en SharedPreferences para sobrevivir reinicios de la radio).
 *  - Clima offline: recuerda la última temperatura, descripción e ícono obtenidos para mostrar clima
 *    inmediatamente al encender el auto antes de tener Wi-Fi.
 *  - Última canción: recuerda título, artista y fuente (Tidal / Spotify / BT) para que el reproductor
 *    nunca arranque vacío al encender el vehículo.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupTrip {
    private KoupTrip() { }

    private static float distKm;
    private static float maxKmh;
    private static long movingMs;
    private static long lastTickMs;
    private static long lastSaveMs;
    private static boolean loaded;

    private static String cachedWxTemp;
    private static String cachedWxDesc;
    private static String cachedWxIcon;

    private static String lastTrackTitle;
    private static String lastTrackArtist;
    private static String lastTrackSource;

    static void init(Context ctx) {
        if (loaded || ctx == null) return;
        loaded = true;
        SharedPreferences p = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        distKm = p.getFloat("kt_dist_km", 0f);
        maxKmh = p.getFloat("kt_max_kmh", 0f);
        movingMs = p.getLong("kt_mov_ms", 0L);
        cachedWxTemp = p.getString("kt_wx_temp", null);
        cachedWxDesc = p.getString("kt_wx_desc", null);
        cachedWxIcon = p.getString("kt_wx_icon", "cloud");
        lastTrackTitle = p.getString("kt_trk_title", null);
        lastTrackArtist = p.getString("kt_trk_artist", null);
        lastTrackSource = p.getString("kt_trk_src", null);
    }

    /** Alimentar desde Main.setGps / showSpeed con la velocidad real en km/h. */
    static void onSpeedSample(Context ctx, boolean valid, float kmh) {
        if (!loaded && ctx != null) init(ctx);
        long now = SystemClock.elapsedRealtime();
        if (!valid || kmh < 0f || kmh > 280f) {
            lastTickMs = now;
            return;
        }
        if (lastTickMs > 0L) {
            long dt = now - lastTickMs;
            if (dt > 0L && dt <= 10000L && kmh >= 3.0f) {
                distKm += kmh * (dt / 3600000f);
                movingMs += dt;
                if (kmh > maxKmh) maxKmh = kmh;
                if (ctx != null && (now - lastSaveMs) >= 15000L) {
                    lastSaveMs = now;
                    saveTrip(ctx);
                }
            }
        }
        lastTickMs = now;
    }

    static void resetTrip(Context ctx) {
        distKm = 0f;
        maxKmh = 0f;
        movingMs = 0L;
        lastTickMs = 0L;
        if (ctx != null) saveTrip(ctx);
    }

    private static void saveTrip(Context ctx) {
        ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
            .putFloat("kt_dist_km", distKm)
            .putFloat("kt_max_kmh", maxKmh)
            .putLong("kt_mov_ms", movingMs)
            .apply();
    }

    static float getDistKm() { return distKm; }
    static float getMaxKmh() { return maxKmh; }
    static long getMovingSec() { return movingMs / 1000L; }

    static float getAvgKmh() {
        if (movingMs < 5000L || distKm <= 0.01f) return 0f;
        return distKm / (movingMs / 3600000f);
    }

    static String fmtDist() {
        return String.format(Locale.US, "%.1f km", distKm);
    }

    static String fmtTime() {
        long sec = movingMs / 1000L;
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        if (h > 0) return h + "h " + (m < 10 ? "0" : "") + m + "m";
        return m + " min";
    }

    // ── Clima sin conexión (caché persistente) ──

    static void saveWeather(Context ctx, String temp, String desc, String icon) {
        if (temp == null || temp.length() == 0) return;
        if (temp.equals(cachedWxTemp) && (desc == null || desc.equals(cachedWxDesc))) return;
        cachedWxTemp = temp;
        cachedWxDesc = desc != null ? desc : "Clima";
        cachedWxIcon = icon != null ? icon : "cloud";
        if (ctx != null) {
            ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                .putString("kt_wx_temp", cachedWxTemp)
                .putString("kt_wx_desc", cachedWxDesc)
                .putString("kt_wx_icon", cachedWxIcon)
                .apply();
        }
    }

    static String wxTemp() { return cachedWxTemp; }
    static String wxDesc() { return cachedWxDesc; }
    static String wxIcon() { return cachedWxIcon != null ? cachedWxIcon : "cloud"; }

    // ── Última canción reproducida (memoria persistente) ──

    static void saveTrack(Context ctx, String title, String artist, String source) {
        if (title == null || title.trim().length() == 0) return;
        String t = title.trim();
        String a = artist != null ? artist.trim() : "";
        String s = source != null ? source.trim() : "";
        if (t.equals(lastTrackTitle) && a.equals(lastTrackArtist) && s.equals(lastTrackSource)) return;
        lastTrackTitle = t;
        lastTrackArtist = a;
        lastTrackSource = s;
        if (ctx != null) {
            ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                .putString("kt_trk_title", lastTrackTitle)
                .putString("kt_trk_artist", lastTrackArtist)
                .putString("kt_trk_src", lastTrackSource)
                .apply();
        }
    }

    static String lastTitle() { return lastTrackTitle; }
    static String lastArtist() { return lastTrackArtist; }
    static String lastSource() { return lastTrackSource; }
}
