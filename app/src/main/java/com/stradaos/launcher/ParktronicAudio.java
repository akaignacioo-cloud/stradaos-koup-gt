package com.stradaos.launcher;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;

/**
 * Generador acústico refinado estilo Mercedes-Benz PARKTRONIC.
 *
 * Sintetiza un tono cristalino de doble armónico (1480 Hz + 2960 Hz con envolvente suave sin clics)
 * precargado en un búfer PCM estático diminuto (~4,8 KB) para sonar fluido sin usar CPU ni alocar memoria.
 * Acelera la cadencia según el nivel de proximidad máximo (0,35 -> lento, 0,60 -> medio, 0,85+ -> continuo).
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
@SuppressWarnings("deprecation")
final class ParktronicAudio {

    private static final int SAMPLE_RATE = 22050;
    private static final int CHIME_MS = 58;

    private AudioTrack track;
    private boolean enabled = true;
    private long lastBeepMs;

    ParktronicAudio() {
        try {
            int samples = (SAMPLE_RATE * CHIME_MS) / 1000;
            short[] pcm = new short[samples];
            double twoPi = 2.0 * Math.PI;
            int attack = samples / 7;
            int release = samples / 3;
            for (int i = 0; i < samples; i++) {
                double t = i / (double) SAMPLE_RATE;
                double env = 1.0;
                if (i < attack) env = i / (double) attack;
                else if (i > samples - release) env = (samples - i) / (double) release;
                // Tono Mercedes Parktronic limpio: fundamental 1480 Hz + armónico cristalino sutil 2960 Hz
                double wave = 0.82 * Math.sin(twoPi * 1480.0 * t) + 0.18 * Math.sin(twoPi * 2960.0 * t);
                pcm[i] = (short) (wave * env * 11500.0);
            }
            int bufBytes = samples * 2;
            track = new AudioTrack(
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufBytes,
                AudioTrack.MODE_STATIC);
            if (track.getState() == AudioTrack.STATE_INITIALIZED) {
                track.write(pcm, 0, samples);
            } else {
                track.release();
                track = null;
            }
        } catch (Throwable e) {
            track = null;
        }
    }

    void setEnabled(boolean on) {
        enabled = on;
        if (!on) silence();
    }

    boolean isEnabled() { return enabled; }

    /** Actualiza el ritmo acústico según el nivel máximo de alerta (0.0 .. 1.0). */
    void update(float maxLevel) {
        if (!enabled || track == null || maxLevel < 0.36f) return;
        long intervalMs;
        if (maxLevel >= 0.88f) intervalMs = 95L;
        else if (maxLevel >= 0.72f) intervalMs = 175L;
        else if (maxLevel >= 0.54f) intervalMs = 340L;
        else intervalMs = 660L;

        long now = SystemClock.uptimeMillis();
        if (now - lastBeepMs >= intervalMs) {
            lastBeepMs = now;
            playOnce();
        }
    }

    private void playOnce() {
        if (track == null) return;
        try {
            track.stop();
            track.reloadStaticData();
            track.play();
        } catch (Throwable ignored) { }
    }

    void silence() {
        if (track != null) {
            try { track.stop(); } catch (Throwable ignored) { }
        }
    }

    void release() {
        if (track != null) {
            try { track.stop(); } catch (Throwable ignored) { }
            try { track.release(); } catch (Throwable ignored) { }
            track = null;
        }
    }
}
