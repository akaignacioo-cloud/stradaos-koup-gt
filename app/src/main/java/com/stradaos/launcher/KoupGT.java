package com.stradaos.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Tema exclusivo gratuito «Koup GT» para Kia Cerato Koup 2015 (Nu 2.0 MPI 6MT).
 *
 * Estética: cabina deportiva oscura en carbono grafito con reflejo rojo Kia GT (o plata metálico en modo claro),
 * tarjetas de vidrio oscuro con borde fino iluminado, foto recortada del vehículo centrada sobre podio con sombra
 * pre-renderizada y acceso inmediato al panel offline «Taller Koup».
 *
 * Optimización de pantalla: el fondo se dibuja una sola vez a media resolución en RGB_565 (mitad de RAM que ARGB_8888)
 * y la foto del auto + su sombra de estudio se componen una sola vez en un Bitmap cacheado en CarStage, logrando
 * cero alocaciones por cuadro. Compatible con Android 4.1+ (API 16).
 */
final class KoupGT {
    private KoupGT() { }

    static final String ID = "koup_gt";
    static final int KIA_RED = 0xFFE3262F;
    static final int KIA_RED_GLOW = 0xFFFF3B45;
    static final int SILVER_HL = 0xFFD9E1EC;

    static int base(boolean light) { return light ? 0xFFE9EDF3 : 0xFF0A0C10; }
    static int cardTop(boolean light) { return light ? 0xEBFFFFFF : 0xD6171B24; }
    static int cardBot(boolean light) { return light ? 0xD8F1F4F9 : 0xCC10131A; }
    static int glass(boolean light) { return light ? 0xE6FFFFFF : 0xCC151922; }
    static int glassEdge(boolean light) { return light ? 0x30000000 : 0x2BFFFFFF; }
    static int pill(boolean light) { return light ? 0xE8F5F7FB : 0xEB12151D; }
    static int pillEdge(boolean light) { return light ? 0x2A000000 : 0x38E3262F; }
    static int pillIcon(boolean light) { return light ? 0xFF1A1E28 : 0xFFEDF0F5; }
    static int soft(boolean light) { return light ? 0x12000000 : 0x1AFFFFFF; }
    static float mapAlpha(boolean light) { return light ? 0.90f : 0.88f; }

    /** Pinta el fondo carbono/plata con luz ambiental del acento y horizonte metálico (una sola vez en Bitmap). */
    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        int ac = accent != 0 ? accent : KIA_RED;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        boolean tall = h > w * 1.05f;
        float big = Math.max(w, h);

        // Base degradada vertical
        p.setShader(new LinearGradient(0, 0, 0, h,
            light
                ? new int[]{0xFFF4F6FA, 0xFFE8ECF3, 0xFFDCE2EC}
                : new int[]{0xFF121620, 0xFF0A0D13, 0xFF06070A},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Resplandor deportivo detrás del escenario central (donde va el Cerato Koup y el velocímetro)
        float cx = w * 0.50f;
        float cy = tall ? h * 0.44f : h * 0.42f;
        p.setShader(new RadialGradient(cx, cy, big * (tall ? 0.56f : 0.42f),
            new int[]{Aurora.a(ac, light ? 0.14f : 0.24f), Aurora.a(ac, light ? 0.05f : 0.08f), 0},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Destello plata sutil desde arriba a la izquierda (armoniza con la pintura plata del Koup)
        p.setShader(new RadialGradient(w * 0.15f, h * 0.08f, big * 0.45f,
            new int[]{Aurora.a(light ? 0xFFFFFFFF : SILVER_HL, light ? 0.45f : 0.09f), 0},
            new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Línea sutil de horizonte deportivo encima de la barra inferior
        float hy = h * (tall ? 0.89f : 0.855f);
        p.setShader(new LinearGradient(w * 0.12f, hy, w * 0.88f, hy,
            new int[]{0, Aurora.a(ac, light ? 0.22f : 0.36f), Aurora.a(light ? 0xFFFFFFFF : SILVER_HL, light ? 0.35f : 0.16f), Aurora.a(ac, light ? 0.22f : 0.36f), 0},
            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, hy - 1.5f, w, hy + 1.5f, p);

        // Textura diagonal fina estilo fibra de carbono (solo en oscuro y omitida en modo ultra-fluido? muy rápida: pocas líneas)
        if (!light && !PerfOpt.lowPerf) {
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(0x07FFFFFF);
            float step = Math.max(10f, w / 46f);
            for (float x = -h; x < w + h; x += step) {
                c.drawLine(x, 0, x + h * 0.65f, h, p);
            }
        }
        p.setShader(null);
    }

    /** Tarjeta vidrio deportivo con degradado vertical sutil, borde fino y línea roja opcional arriba. */
    static final class CardBg extends android.graphics.drawable.Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint topLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final boolean light, accentTop;
        private final float rad, sw;
        private final int accent;

        CardBg(boolean light, float rad, float sw, boolean accentTop, int accent) {
            this.light = light;
            this.rad = rad;
            this.sw = Math.max(1f, sw);
            this.accentTop = accentTop;
            this.accent = accent != 0 ? accent : KIA_RED;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(this.sw);
            topLine.setStyle(Paint.Style.STROKE);
            topLine.setStrokeWidth(Math.max(1.5f, this.sw * 1.7f));
            topLine.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onBoundsChange(Rect b) {
            float half = sw * 0.5f;
            rf.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            fill.setShader(new LinearGradient(0, rf.top, 0, rf.bottom,
                cardTop(light), cardBot(light), Shader.TileMode.CLAMP));
            stroke.setColor(glassEdge(light));
            if (accentTop) {
                float w = rf.width();
                topLine.setShader(new LinearGradient(rf.left + w * 0.14f, rf.top, rf.right - w * 0.14f, rf.top,
                    new int[]{0, Aurora.a(accent, light ? 0.72f : 0.90f), Aurora.a(SILVER_HL, light ? 0.55f : 0.40f), Aurora.a(accent, light ? 0.72f : 0.90f), 0},
                    new float[]{0f, 0.28f, 0.5f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            }
        }

        @Override public void draw(Canvas c) {
            c.drawRoundRect(rf, rad, rad, fill);
            c.drawRoundRect(rf, rad, rad, stroke);
            if (accentTop) {
                float inset = Math.max(rad, rf.width() * 0.14f);
                c.drawLine(rf.left + inset, rf.top + sw * 0.8f, rf.right - inset, rf.top + sw * 0.8f, topLine);
            }
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /**
     * Escenario del auto centrado: compone una sola vez en un Bitmap la silueta recortada del Kia Cerato Koup
     * con su halo deportivo sutil en el suelo y sombra realista de contacto. Cero trabajo de GPU/CPU en onDraw.
     */
    static final class CarStage extends View {
        private final Bitmap car;
        private final boolean light;
        private final int accent;
        private Bitmap composed;

        CarStage(Context c, Bitmap car, boolean light, int accent) {
            super(c);
            this.car = car;
            this.light = light;
            this.accent = accent != 0 ? accent : KIA_RED;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (composed != null) { composed.recycle(); composed = null; }
            if (w <= 0 || h <= 0 || car == null || car.isRecycled()) return;
            try {
                composed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            } catch (Throwable e) {
                return;
            }
            Canvas c = new Canvas(composed);
            Rect src = Cobalto.trim(car);
            float k = Math.min(w * 0.94f / Math.max(1, src.width()), h * 0.86f / Math.max(1, src.height()));
            float cw = src.width() * k, ch = src.height() * k;
            float left = (w - cw) / 2f;
            float top = (h - ch) / 2f - h * 0.02f;
            float groundY = top + ch * 0.93f;

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            // 1) Halo sutil deportivo en el piso del podio
            p.setShader(new RadialGradient(w / 2f, groundY, cw * 0.54f,
                new int[]{Aurora.a(accent, light ? 0.14f : 0.24f), Aurora.a(accent, light ? 0.04f : 0.07f), 0},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.22f, w / 2f, groundY);
            c.drawCircle(w / 2f, groundY, cw * 0.54f, p);
            c.restore();

            // 2) Sombra de contacto realista debajo de los neumáticos
            p.setShader(new RadialGradient(w / 2f, groundY + ch * 0.02f, cw * 0.48f,
                new int[]{light ? 0x70000000 : 0xCC000000, light ? 0x26000000 : 0x55000000, 0},
                new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.13f, w / 2f, groundY + ch * 0.02f);
            c.drawCircle(w / 2f, groundY + ch * 0.02f, cw * 0.48f, p);
            c.restore();

            // 3) Auto recortado y centrado
            p.setShader(null);
            c.drawBitmap(car, src, new RectF(left, top, left + cw, top + ch), p);
        }

        @Override protected void onDraw(Canvas c) {
            if (composed != null && !composed.isRecycled()) c.drawBitmap(composed, 0, 0, null);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (composed != null) { composed.recycle(); composed = null; }
        }
    }

    /** Miniatura de la galería de temas para «Koup GT». */
    static final class Thumb extends View {
        final boolean portrait, light;
        boolean selected;
        private final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private Bitmap bg;

        Thumb(Context c, float s, boolean portrait, boolean light) {
            super(c);
            this.s = s;
            this.portrait = portrait;
            this.light = light;
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, (int) (w * (portrait ? 1.42f : 0.586f)));
        }

        private void rr(Canvas c, float l, float t, float rt, float b, float rad, int color) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(color);
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
        }

        private void card(Canvas c, float l, float t, float rt, float b, float rad, boolean redTop) {
            rr(c, l, t, rt, b, rad, glass(light));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.8f));
            p.setColor(glassEdge(light));
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
            if (redTop) {
                p.setColor(KIA_RED);
                p.setStrokeWidth(Math.max(1.5f, s * 1.4f));
                c.drawLine(l + rad, t + 1f, rt - rad, t + 1f, p);
            }
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = portrait ? w : h, rad = u * 0.06f;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
                    paint(new Canvas(bg), w, h, light, KIA_RED);
                } catch (Throwable e) { bg = null; }
            }
            r.set(0, 0, w, h);
            if (bg != null) {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new android.graphics.BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            } else {
                rr(c, 0, 0, w, h, rad, base(light));
            }
            int text = light ? 0xFF151820 : 0xFFF2F4F8;
            int muted = light ? 0xFF6C7484 : 0xFF8C94A6;
            float pad = w * (portrait ? 0.04f : 0.025f), gap = u * 0.024f, crad = u * 0.045f;
            float top = h * (portrait ? 0.06f : 0.11f);
            float pillH = portrait ? w * 0.085f : h * 0.105f, pillY = h - pad - pillH;
            float bodyB = pillY - gap;

            // Barra superior: hora + pill rojo Taller
            rr(c, pad, pad * 0.8f, pad + w * 0.18f, top - gap * 0.6f, u * 0.02f, Aurora.a(text, 0.85f));
            rr(c, w - pad - w * 0.18f, pad * 0.8f, w - pad - w * 0.06f, top - gap * 0.6f, u * 0.02f, KIA_RED);

            if (!portrait) {
                float cw = w - 2 * pad - 2 * gap;
                float lw = cw * 0.30f, mw = cw * 0.40f, rw = cw * 0.30f;
                float mx = pad + lw + gap, rx = mx + mw + gap;
                // Izquierda: mapa + clima
                float wxH = (bodyB - top - gap) * 0.24f;
                card(c, pad, top, pad + lw, bodyB - wxH - gap, crad, false);
                rr(c, pad + lw * 0.12f, top + (bodyB - top) * 0.32f, pad + lw * 0.88f, top + (bodyB - top) * 0.37f, 2f, Aurora.a(KIA_RED, 0.7f));
                card(c, pad, bodyB - wxH, pad + lw, bodyB, crad, false);
                // Centro: Escenario Koup GT (velocímetro arco rojo + silueta auto + mantenimiento)
                card(c, mx, top, mx + mw, bodyB, crad, true);
                float gx = mx + mw / 2f, gy = top + (bodyB - top) * 0.30f, gr = Math.min(mw * 0.28f, (bodyB - top) * 0.22f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, u * 0.015f));
                p.setColor(Aurora.a(text, 0.22f));
                r.set(gx - gr, gy - gr, gx + gr, gy + gr);
                c.drawArc(r, 150, 240, false, p);
                p.setColor(KIA_RED);
                c.drawArc(r, 150, 150, false, p);
                // Silueta estilizada del auto plata
                float carY = top + (bodyB - top) * 0.65f;
                rr(c, gx - mw * 0.32f, carY - u * 0.045f, gx + mw * 0.32f, carY + u * 0.045f, u * 0.03f, Aurora.a(SILVER_HL, light ? 0.65f : 0.85f));
                rr(c, mx + mw * 0.12f, bodyB - u * 0.065f, mx + mw * 0.88f, bodyB - u * 0.025f, u * 0.015f, Aurora.a(muted, 0.45f));
                // Derecha: música + tarjeta Koup/OBD
                float obdH = (bodyB - top - gap) * 0.30f;
                card(c, rx, top, rx + rw, bodyB - obdH - gap, crad, false);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Aurora.a(KIA_RED, 0.78f));
                c.drawCircle(rx + rw * 0.5f, top + (bodyB - obdH - top) * 0.42f, rw * 0.22f, p);
                card(c, rx, bodyB - obdH, rx + rw, bodyB, crad, false);
            } else {
                float cw = w - 2 * pad, bh = bodyB - top;
                card(c, pad, top, pad + cw, top + bh * 0.32f, crad, false);
                card(c, pad, top + bh * 0.35f, pad + cw, top + bh * 0.72f, crad, true);
                card(c, pad, top + bh * 0.75f, pad + cw * 0.48f, bodyB, crad, false);
                card(c, pad + cw * 0.52f, top + bh * 0.75f, pad + cw, bodyB, crad, false);
            }
            // Barra píldora inferior
            float pw = (w - 2 * pad) * (portrait ? 0.78f : 0.56f), px = (w - pw) / 2f;
            rr(c, px, pillY, px + pw, pillY + pillH, pillH / 2f, pill(light));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.8f));
            p.setColor(pillEdge(light));
            r.set(px, pillY, px + pw, pillY + pillH);
            c.drawRoundRect(r, pillH / 2f, pillH / 2f, p);

            if (selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(2f, s * 2.2f));
                p.setColor(KIA_RED);
                r.set(s, s, w - s, h - s);
                c.drawRoundRect(r, rad, rad, p);
            }
        }
    }
}
