package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.Locale;

/**
 * Lector CAN / UDS de ángulo de volante (SAS_Angle) para Kia Cerato Koup 2015 (plataforma Hyundai/Kia YD)
 * basado en señales verificadas de commaai/opendbc (hyundai_2015_ccan.dbc):
 *
 *  1) Trama CAN pasiva SAS11 (ID 0x2B0, 500 kbps 11-bit, módulo MDPS):
 *     - Bytes 0..1: signed 16-bit little-endian, factor 0,1° (rango típico ±540° tope a tope).
 *  2) Respaldo UDS solo-lectura al módulo MDPS (cabecera 0x7D4 → respuesta 0x7DC, servicio 22 F0 01 / 21 01)
 *     en caso de que el gateway del vehículo aísle las tramas broadcast C-CAN en pines 6/14 del puerto OBD-II.
 *  3) En modo «Demo OBD-II», genera una curva de dirección realista para probar las guías Mercedes dinámicas
 *     en vivo incluso antes de conectar un adaptador ELM327 físico.
 *
 * Seguridad y estabilidad:
 *  - 100 % SOLO LECTURA: jamás envía comandos de escritura al bus CAN ni modifica la dirección eléctrica MDPS.
 *  - Solo consulta cuando {@link #setActive(boolean)} está en true (Cámara Mercedes abierta), agregando 0 ms
 *    de carga durante la conducción normal.
 *  - Si el adaptador ELM327 no admite monitoreo CAN (clones muy básicos), se desactiva automáticamente tras
 *    3 fallos consecutivos para nunca interferir con la lectura OBD-II estándar.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KiaCanSteer {
    private KiaCanSteer() { }

    /** Máximo ángulo de giro considerado 100 % de curvatura en las guías Mercedes (~450°). */
    private static final float MAX_LOCK_DEG = 450f;
    private static final long STALE_MS = 2500L;

    static volatile boolean active = false;
    static volatile float angleDeg = Float.NaN;
    static volatile long updatedAt = 0L;
    static volatile String source = "";
    static volatile boolean supported = true;

    private static int consecutiveFails = 0;
    private static int mode = 0; // 0 = probar SAS11 0x2B0 pasivo, 1 = probar MDPS 0x7D4 UDS

    static void setActive(boolean on) {
        active = on;
        if (on) {
            consecutiveFails = 0;
            supported = true;
            mode = 0;
        }
    }

    static boolean isEnabled(Context c) {
        try { return c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean("koup_can_steer", true); }
        catch (Throwable t) { return true; }
    }

    static void setEnabled(Context c, boolean on) {
        try { c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean("koup_can_steer", on).apply(); }
        catch (Throwable ignored) { }
    }

    static boolean isInverted(Context c) {
        try { return c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean("koup_can_steer_inv", false); }
        catch (Throwable t) { return false; }
    }

    static void setInverted(Context c, boolean inv) {
        try { c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean("koup_can_steer_inv", inv).apply(); }
        catch (Throwable ignored) { }
    }

    /** true si hay una lectura reciente (< 2,5 s) del volante (CAN real o Demo). */
    static boolean hasFresh() {
        return !Float.isNaN(angleDeg) && (SystemClock.elapsedRealtime() - updatedAt) < STALE_MS;
    }

    /** Ángulo normalizado -1.0 (izq) .. +1.0 (der) listo para {@link MercedesGuidesView#setSteer(float)}. */
    static float normalizedSteer(Context c) {
        if (!hasFresh()) return Float.NaN;
        float deg = angleDeg;
        if (c != null && isInverted(c)) deg = -deg;
        float n = deg / MAX_LOCK_DEG;
        return n < -1f ? -1f : n > 1f ? 1f : n;
    }

    /** Etiqueta corta del ángulo para el HUD de MercedesCam (ej. «CAN +24°» o «DEMO -18°»). */
    static String badgeText(Context c) {
        if (!hasFresh()) return "";
        float deg = angleDeg;
        if (c != null && isInverted(c)) deg = -deg;
        int d = Math.round(deg);
        String prefix = "DEMO".equals(source) ? "DEMO " : "CAN ";
        return prefix + (d > 0 ? "+" : "") + d + "°";
    }

    /**
     * Se llama desde el hilo de {@link Obd} únicamente cuando {@link #active} es true (Cámara Mercedes abierta).
     * Nunca lanza excepciones hacia fuera para proteger el ciclo OBD principal.
     */
    static void poll(Elm elm, String addrNow, Context app) {
        if (!active || elm == null || app == null || !isEnabled(app)) return;

        // 1) Modo Demo OBD-II: barrido realista de estacionamiento en S para ver las curvas Mercedes moverse en vivo
        if ("demo".equals(addrNow)) {
            double t = SystemClock.elapsedRealtime() / 1000.0;
            angleDeg = (float) (310.0 * Math.sin(t * 0.72));
            updatedAt = SystemClock.elapsedRealtime();
            source = "DEMO";
            return;
        }

        if (!supported || !elm.can || elm.can29) return;

        try {
            Float deg = null;
            if (mode == 0) {
                deg = readSas11Passive(elm);
                if (deg != null) {
                    source = "SAS11 0x2B0";
                } else {
                    // Intentar UDS MDPS 0x7D4 en la siguiente lectura si el gateway filtra broadcast 0x2B0
                    mode = 1;
                    deg = readMdpsUds(elm);
                    if (deg != null) source = "MDPS 0x7D4";
                }
            } else {
                deg = readMdpsUds(elm);
                if (deg != null) source = "MDPS 0x7D4";
            }

            if (deg != null && !Float.isNaN(deg) && Math.abs(deg) <= 720f) {
                angleDeg = deg;
                updatedAt = SystemClock.elapsedRealtime();
                consecutiveFails = 0;
            } else {
                if (++consecutiveFails >= 3) {
                    supported = false;
                    Obd.log("volante CAN: sin respuesta en 0x2B0 ni 0x7D4 (se mantiene modo táctil)");
                }
            }
        } catch (Throwable t) {
            if (++consecutiveFails >= 3) supported = false;
            Obd.log("volante CAN: " + t.getMessage());
        }
    }

    /** Lee una única trama pasiva SAS11 (ID 0x2B0) mediante filtro ATCRA2B0 + captura corta en Elm. */
    private static Float readSas11Passive(Elm elm) throws java.io.IOException {
        byte[] frame = elm.sniffCanFrame("2B0", 220);
        if (frame == null || frame.length < 2) return null;
        return parseSas11Deg(frame);
    }

    /** Parsea señal SAS_Angle (0|16@1- factor 0.1) según hyundai_2015_ccan.dbc. */
    static float parseSas11Deg(byte[] frame) {
        int raw = (frame[0] & 0xFF) | ((frame[1] & 0xFF) << 8);
        if ((raw & 0x8000) != 0) raw -= 65536; // complemento a 2 (signed 16-bit)
        // Convención Hyundai/Kia SAS11: positivo = izquierda; invertimos signo para que + sea derecha en pantalla
        return -(raw * 0.1f);
    }

    /** Consulta solo-lectura al módulo MDPS (0x7D4 → 0x7DC) servicio 22 F0 01 (Hyundai/Kia YD EPS). */
    private static Float readMdpsUds(Elm elm) throws java.io.IOException {
        OwnPid.Reply r = elm.ask("7D4", "22F001");
        if (r != null && r.data != null && r.data.length >= 2) {
            int raw = ((r.data[0] & 0xFF) << 8) | (r.data[1] & 0xFF);
            if ((raw & 0x8000) != 0) raw -= 65536;
            float deg = -(raw * 0.1f);
            if (Math.abs(deg) <= 720f) return deg;
        }
        return null;
    }
}
