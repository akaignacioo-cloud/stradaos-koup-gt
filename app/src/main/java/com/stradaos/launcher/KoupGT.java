package com.stradaos.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * Tema exclusivo gratuito «Koup GT» estilo Android Auto Coolwalk + Escenario Interactivo con Hotspots
 * para el Kia Cerato Koup 2015 (Nu 2.0L MPI G4NA · 6MT).
 *
 * Estética premium inspirada en cabinas OEM modernas (Android Auto Coolwalk + MPH-OS):
 *  - Fondo grafito/azul noche profundo que se adapta sutilmente a modo claro/oscuro.
 *  - Tarjetas redondeadas (20 dp) en vidrio oscuro mate con borde fino metálico.
 *  - HotspotCarStage: escenario de estudio de concesionario con luz cenital azul zafiro bajo el
 *    Kia Cerato Koup plateado y 4 puntos interactivos con líneas guía luminosas (MOTOR, CLIMA,
 *    ADMISIÓN y CARGA/NEUMÁTICOS) que muestran datos OBD-II en vivo o ficha real del manual al tocarlos.
 *
 * Optimización de pantalla: fondo y escenario del auto se pre-renderizan una sola vez en Bitmap
 * cacheado (RGB_565 / ARGB_8888), logrando 60 fps con cero alocaciones en onDraw. Compatible API 16+.
 */
final class KoupGT {
    private KoupGT() { }

    static final String ID = "koup_gt";
    static final int KIA_RED = 0xFFD93842;       // alerta sobria (solo RPM corte / peligro)
    static final int AA_BLUE = 0xFF5A8DEE;       // azul pizarra Android Auto calmado (solo estado activo sutil)
    static final int AA_CYAN = 0xFF9CB4D4;       // plata-hielo neutro de alta gama
    static final int AA_MINT = 0xFF4ADE80;       // verde sutil solo para indicador GPS / OBD OK
    static final int PLATINUM = 0xFFE6EAF0;      // blanco platino cepillado
    static final int TITANIUM = 0xFF8C96A6;      // gris titanio neutro
    static final int SILVER_HL = 0xFFD8DEE8;

    static int base(boolean light) { return light ? 0xFFECEFF4 : 0xFF0A0C10; }
    static int cardTop(boolean light) { return light ? 0xF5FFFFFF : 0xF2151820; }
    static int cardBot(boolean light) { return light ? 0xEDF4F6FA : 0xF2101319; }
    static int glass(boolean light) { return light ? 0xEEFFFFFF : 0xE014171F; }
    static int glassEdge(boolean light) { return light ? 0x1E000000 : 0x22FFFFFF; }
    static int pill(boolean light) { return light ? 0xF0F3F5F9 : 0xF0181C25; }
    static int pillEdge(boolean light) { return light ? 0x1F000000 : 0x28FFFFFF; }
    static int pillIcon(boolean light) { return light ? 0xFF1A1E28 : 0xFFEAEFF6; }
    static int soft(boolean light) { return light ? 0x10000000 : 0x16FFFFFF; }
    static float mapAlpha(boolean light) { return light ? 0.94f : 0.92f; }

    /** Fondo Android Auto Coolwalk neutro de alta gama (obsidiana mate + brillo platino muy sutil). */
    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float big = Math.max(w, h);

        // Variación ambiental ultra-sutil según hora del día (siempre en espectro neutro de lujo)
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int ambCol = (hour >= 6 && hour < 10) ? 0xFFB8C4D4
            : (hour >= 17 && hour < 20) ? 0xFF9BA8BE
            : 0xFF8FA0B8;

        p.setShader(new LinearGradient(0, 0, w * 0.25f, h,
            light
                ? new int[]{0xFFF5F7FA, 0xFFECEFF4, 0xFFE2E6EE}
                : new int[]{0xFF0E1117, 0xFF0A0C10, 0xFF07090C},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Halo cenital platino muy discreto detrás del Cerato Koup (cero neón saturado)
        p.setShader(new RadialGradient(w * 0.36f, h * 0.48f, big * 0.50f,
            new int[]{Aurora.a(ambCol, light ? 0.08f : 0.10f), Aurora.a(ambCol, light ? 0.02f : 0.03f), 0},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Destello superior metálico suave
        p.setShader(new RadialGradient(w * 0.88f, h * 0.12f, big * 0.36f,
            new int[]{Aurora.a(PLATINUM, light ? 0.05f : 0.045f), 0},
            new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    /** Tarjeta Coolwalk redondeada en grafito oscuro mate con borde fino platino. */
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
            this.accent = accent != 0 ? accent : PLATINUM;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(this.sw);
            topLine.setStyle(Paint.Style.STROKE);
            topLine.setStrokeWidth(Math.max(1.2f, this.sw * 1.25f));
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
                    new int[]{0, Aurora.a(SILVER_HL, light ? 0.35f : 0.32f), Aurora.a(PLATINUM, light ? 0.55f : 0.48f), Aurora.a(SILVER_HL, light ? 0.35f : 0.32f), 0},
                    new float[]{0f, 0.28f, 0.5f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            }
        }

        @Override public void draw(Canvas c) {
            c.drawRoundRect(rf, rad, rad, fill);
            c.drawRoundRect(rf, rad, rad, stroke);
            if (accentTop) {
                float inset = Math.max(rad, rf.width() * 0.16f);
                c.drawLine(rf.left + inset, rf.top + sw * 0.8f, rf.right - inset, rf.top + sw * 0.8f, topLine);
            }
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Callback al tocar uno de los 4 puntos interactivos del auto (0=Motor, 1=Clima, 2=Admisión, 3=Carga/Ruedas, -1=Auto). */
    interface HotspotListener {
        void onHotspotTap(int index);
    }

    /**
     * Escenario de estudio automotriz de alta gama (estética Mercedes MBUX / Porsche PCM / Android Auto):
     * Kia Cerato Koup plateado protagonista sobre luz cenital neutra platino y 4 puntos monocromáticos
     * elegantes (MOTOR, CLIMA, ADMISIÓN, CARGA) con líneas guía finas en plata cepillada.
     */
    static final class HotspotCarStage extends View {
        private final Bitmap car;
        private final boolean light;
        private final float s;
        private Bitmap composed;
        private HotspotListener listener;
        private int selected = 0;

        private final String[] titles = {"MOTOR", "CLIMA", "ADMISIÓN", "CARGA"};
        private final String[] values = {"Nu 2.0 · 4,0L", "—° exterior", "SIM2K-241", "32 psi · 12,6V"};

        private final RectF[] pillRects = {new RectF(), new RectF(), new RectF(), new RectF()};
        private final float[] anchorX = new float[4];
        private final float[] anchorY = new float[4];

        private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pDot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pVal = new Paint(Paint.ANTI_ALIAS_FLAG);

        HotspotCarStage(Context c, Bitmap car, boolean light, float scale) {
            super(c);
            this.car = car;
            this.light = light;
            this.s = scale > 0 ? scale : 1f;
            pLine.setStyle(Paint.Style.STROKE);
            pLine.setStrokeWidth(Math.max(1.2f, 1.15f * s));
            pLine.setStrokeCap(Paint.Cap.ROUND);
            pDot.setStyle(Paint.Style.FILL);
            pBg.setStyle(Paint.Style.FILL);
            pBorder.setStyle(Paint.Style.STROKE);
            pBorder.setStrokeWidth(Math.max(1.1f, 1.1f * s));
            pTitle.setTypeface(Typeface.DEFAULT_BOLD);
            pVal.setTypeface(Typeface.DEFAULT_BOLD);
        }

        void setHotspotListener(HotspotListener l) { this.listener = l; }

        void setTelemetry(String motorVal, String climaVal, String admVal, String cargaVal) {
            boolean changed = false;
            if (motorVal != null && !motorVal.equals(values[0])) { values[0] = motorVal; changed = true; }
            if (climaVal != null && !climaVal.equals(values[1])) { values[1] = climaVal; changed = true; }
            if (admVal != null && !admVal.equals(values[2])) { values[2] = admVal; changed = true; }
            if (cargaVal != null && !cargaVal.equals(values[3])) { values[3] = cargaVal; changed = true; }
            if (changed) invalidate();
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
            float k = Math.min(w * 0.82f / Math.max(1, src.width()), h * 0.60f / Math.max(1, src.height()));
            float cw = src.width() * k, ch = src.height() * k;
            float left = (w - cw) / 2f;
            float top = h * 0.53f - ch * 0.50f;
            float groundY = top + ch * 0.90f;

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            // 1) Foco de piso de estudio neutro en platino/pizarra suave (aspecto concesionario premium)
            p.setShader(new RadialGradient(w * 0.5f, groundY + ch * 0.04f, cw * 0.68f,
                new int[]{
                    light ? 0x1E64748B : 0x3894A3B8,
                    light ? 0x0A64748B : 0x16475569,
                    0
                },
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.26f, w * 0.5f, groundY + ch * 0.04f);
            c.drawCircle(w * 0.5f, groundY + ch * 0.04f, cw * 0.68f, p);
            c.restore();

            // 2) Sombra de contacto realista debajo de las ruedas
            p.setShader(new RadialGradient(w * 0.5f, groundY + ch * 0.02f, cw * 0.50f,
                new int[]{light ? 0x62000000 : 0xDC000000, light ? 0x20000000 : 0x68000000, 0},
                new float[]{0f, 0.60f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.14f, w * 0.5f, groundY + ch * 0.02f);
            c.drawCircle(w * 0.5f, groundY + ch * 0.02f, cw * 0.50f, p);
            c.restore();

            // 3) Kia Cerato Koup plateado nítido al centro
            p.setShader(null);
            c.drawBitmap(car, src, new RectF(left, top, left + cw, top + ch), p);

            // Coordenadas precisas sobre el Cerato Koup
            anchorX[0] = left + cw * 0.27f; anchorY[0] = top + ch * 0.44f;
            anchorX[1] = left + cw * 0.58f; anchorY[1] = top + ch * 0.15f;
            anchorX[2] = left + cw * 0.16f; anchorY[2] = top + ch * 0.68f;
            anchorX[3] = left + cw * 0.56f; anchorY[3] = top + ch * 0.72f;

            float pw = Math.max(106 * s, Math.min(w * 0.34f, 148 * s));
            float ph = Math.max(36 * s, Math.min(h * 0.162f, 44 * s));
            float padX = Math.max(10 * s, w * 0.03f);
            float topY = Math.max(4 * s, h * 0.03f);
            float botY = h - ph - Math.max(4 * s, h * 0.03f);

            pillRects[0].set(padX, topY, padX + pw, topY + ph);
            pillRects[1].set(w - padX - pw, topY, w - padX, topY + ph);
            pillRects[2].set(padX, botY, padX + pw, botY + ph);
            pillRects[3].set(w - padX - pw, botY, w - padX, botY + ph);
        }

        @Override protected void onDraw(Canvas c) {
            if (composed != null && !composed.isRecycled()) c.drawBitmap(composed, 0, 0, null);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            float rad = 11 * s;
            float dotR = Math.max(3.4f, 3.8f * s);
            pTitle.setTextSize(Math.max(8.5f, 9.0f * s));
            pVal.setTextSize(Math.max(10.5f, 11.2f * s));

            for (int i = 0; i < 4; i++) {
                RectF r = pillRects[i];
                if (r.width() <= 0) continue;
                boolean act = (i == selected);

                // Línea guía sobria en plata cepillada
                float lx = r.centerX();
                float ly = (i < 2) ? r.bottom : r.top;
                pLine.setColor(act
                    ? (light ? 0xAA1F2937 : 0xCCDEE6F2)
                    : (light ? 0x3D334155 : 0x42B4C0D2));
                c.drawLine(lx, ly, anchorX[i], anchorY[i], pLine);

                // Punto luminoso platino (sin saturación neón)
                pDot.setColor(act
                    ? (light ? 0x381E293B : 0x44FFFFFF)
                    : (light ? 0x22334155 : 0x24DCE4F0));
                c.drawCircle(anchorX[i], anchorY[i], dotR * (act ? 2.1f : 1.65f), pDot);
                pDot.setColor(act ? (light ? 0xFF1E293B : 0xFFFFFFFF) : (light ? 0xFF64748B : 0xFFD0D8E4));
                c.drawCircle(anchorX[i], anchorY[i], dotR, pDot);

                // Cápsula de vidrio ahumado neutro de alta gama
                if (act) {
                    pBg.setColor(light ? 0xF01F2937 : 0xE6222834);
                    pBorder.setColor(light ? 0xCC334155 : 0x99DDE4F0);
                } else {
                    pBg.setColor(light ? 0xE8FFFFFF : 0xCC12161F);
                    pBorder.setColor(light ? 0x22000000 : 0x28FFFFFF);
                }
                c.drawRoundRect(r, rad, rad, pBg);
                c.drawRoundRect(r, rad, rad, pBorder);

                float tx = r.left + 10 * s;
                pTitle.setColor(act ? 0xFFB8C4D6 : (light ? 0xFF64748B : 0xFF8A94A6));
                pVal.setColor(act ? 0xFFFFFFFF : (light ? 0xFF141824 : 0xFFEDF1F7));
                c.drawText(titles[i], tx, r.top + r.height() * 0.40f, pTitle);
                c.drawText(values[i], tx, r.top + r.height() * 0.80f, pVal);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float x = e.getX(), y = e.getY();
                int hit = -1;
                for (int i = 0; i < 4; i++) {
                    RectF r = pillRects[i];
                    float dx = x - anchorX[i], dy = y - anchorY[i];
                    if (r.contains(x, y) || (dx * dx + dy * dy) <= (28 * s) * (28 * s)) {
                        hit = i;
                        break;
                    }
                }
                if (hit >= 0) {
                    selected = hit;
                    invalidate();
                    if (listener != null) listener.onHotspotTap(hit);
                    return true;
                }
                if (listener != null) listener.onHotspotTap(-1);
                return true;
            }
            return super.onTouchEvent(e);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (composed != null) { composed.recycle(); composed = null; }
        }
    }

    /** Escenario simple de compatibilidad (mantenido para vistas compactas). */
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
            try { composed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); } catch (Throwable e) { return; }
            Canvas c = new Canvas(composed);
            Rect src = Cobalto.trim(car);
            float k = Math.min(w * 0.92f / Math.max(1, src.width()), h * 0.84f / Math.max(1, src.height()));
            float cw = src.width() * k, ch = src.height() * k;
            float left = (w - cw) / 2f, top = (h - ch) / 2f, groundY = top + ch * 0.92f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setShader(new RadialGradient(w / 2f, groundY, cw * 0.56f,
                new int[]{Aurora.a(0xFF94A3B8, light ? 0.14f : 0.28f), 0}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.save(); c.scale(1f, 0.24f, w / 2f, groundY); c.drawCircle(w / 2f, groundY, cw * 0.56f, p); c.restore();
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

        private void card(Canvas c, float l, float t, float rt, float b, float rad, boolean accentTop) {
            rr(c, l, t, rt, b, rad, glass(light));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.8f));
            p.setColor(glassEdge(light));
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
            if (accentTop) {
                p.setColor(Aurora.a(PLATINUM, 0.55f));
                p.setStrokeWidth(Math.max(1.2f, s));
                c.drawLine(l + (rt - l) * 0.16f, t + s * 0.8f, rt - (rt - l) * 0.16f, t + s * 0.8f, p);
            }
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (bg == null || bg.getWidth() != w || bg.getHeight() != h) {
                if (bg != null) bg.recycle();
                try {
                    bg = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
                    paint(new Canvas(bg), w, h, light, PLATINUM);
                } catch (Throwable ignored) { bg = null; }
            }
            if (bg != null) c.drawBitmap(bg, 0, 0, null);
            else c.drawColor(base(light));

            float pad = w * 0.03f;
            float rad = Math.max(4f, w * 0.025f);
            // Barra lateral izquierda Android Auto
            float railW = w * 0.095f;
            card(c, pad, pad, pad + railW, h - pad, rad, false);
            // Tarjeta grande izquierda (Mi Koup con puntos)
            float lx = pad + railW + pad * 0.8f;
            float lw = (w - lx - pad * 1.8f) * 0.58f;
            card(c, lx, pad, lx + lw, h - pad, rad, true);
            // Halo platino sutil y silueta Koup
            rr(c, lx + lw * 0.18f, h * 0.36f, lx + lw * 0.82f, h * 0.64f, rad, Aurora.a(PLATINUM, 0.18f));
            // 2 tarjetas derechas (Navegación + Música)
            float rx = lx + lw + pad * 0.8f;
            float rw = w - pad - rx;
            float midY = h * 0.50f;
            card(c, rx, pad, rx + rw, midY - pad * 0.4f, rad, false);
            card(c, rx, midY + pad * 0.4f, rx + rw, h - pad, rad, false);
            // Botones Google Maps / Waze en miniatura neutra
            rr(c, rx + rw * 0.08f, midY - pad * 2.2f, rx + rw * 0.48f, midY - pad * 0.9f, rad * 0.5f, 0xFF283244);
            rr(c, rx + rw * 0.52f, midY - pad * 2.2f, rx + rw * 0.92f, midY - pad * 0.9f, rad * 0.5f, 0xFF1F2430);

            if (selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(2f, 2f * s));
                p.setColor(PLATINUM);
                r.set(s, s, w - s, h - s);
                c.drawRoundRect(r, rad, rad, p);
            }
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (bg != null) { bg.recycle(); bg = null; }
        }
    }

    /**
     * Estima la marcha actual (1ª..6ª o N) de la caja manual M6CF3 del Kia Cerato Koup 2015 (Nu 2.0L MPI,
     * neumáticos 215/45R17) a partir de RPM y velocidad reales del escáner OBD-II.
     */
    static String estimateGear6MT(float rpm, float kmh) {
        if (Float.isNaN(rpm) || rpm < 600f) return "—";
        if (Float.isNaN(kmh) || kmh < 4f) return "N";
        float ratio = (kmh * 1000f) / rpm; // km/h por cada 1000 rpm
        if (ratio < 11.2f) return "1ª";
        if (ratio < 17.2f) return "2ª";
        if (ratio < 23.5f) return "3ª";
        if (ratio < 29.8f) return "4ª";
        if (ratio < 35.5f) return "5ª";
        return "6ª";
    }

    /**
     * Barra Shift Light 6MT de 10 LEDs progresivos calibrada al motor Nu 2.0L MPI (G4NA, corte ~6.750 rpm):
     *  - < 3.800 rpm: LEDs apagados (discreto, sin distraer en ciudad).
     *  - 3.800–5.199 rpm: Cian / Esmeralda (zona alegre).
     *  - 5.200–5.899 rpm: Ámbar deportivo (preparar cambio).
     *  - 5.900–6.200+ rpm: Rojo Kia pulsante + aviso «CAMBIO ↑» (y beep opcional).
     * Cero alocaciones en onDraw. Compatible API 16+.
     */
    static final class ShiftLightBar extends View {
        private final boolean light;
        private final float s;
        private final Paint pLed = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        private boolean live;
        private float rpm;
        private float speedKmh;
        private int shiftRpm = 6200;
        private boolean beepOn = true;
        private long lastBeepMs;

        ShiftLightBar(Context c, boolean light, float scale) {
            super(c);
            this.light = light;
            this.s = scale > 0 ? scale : 1f;
            pLed.setStyle(Paint.Style.FILL);
            pGlow.setStyle(Paint.Style.FILL);
            pBg.setStyle(Paint.Style.FILL);
            pTxt.setTypeface(Typeface.DEFAULT_BOLD);
            reloadPrefs(c);
        }

        void reloadPrefs(Context c) {
            try {
                android.content.SharedPreferences p = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
                shiftRpm = p.getInt("koup_shift_rpm", 6200);
                beepOn = p.getBoolean("koup_shift_beep", true);
            } catch (Throwable ignored) { }
        }

        void update(boolean isLive, float rpmVal, float kmhVal) {
            boolean ch = (live != isLive)
                || (Math.abs(rpm - (Float.isNaN(rpmVal) ? 0f : rpmVal)) >= 15f)
                || (Math.abs(speedKmh - (Float.isNaN(kmhVal) ? 0f : kmhVal)) >= 0.8f);
            this.live = isLive;
            this.rpm = Float.isNaN(rpmVal) ? 0f : rpmVal;
            this.speedKmh = Float.isNaN(kmhVal) ? 0f : kmhVal;
            if (live && beepOn && rpm >= shiftRpm) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - lastBeepMs > 1800L) {
                    lastBeepMs = now;
                    try {
                        android.media.ToneGenerator tg = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 65);
                        tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 110);
                        final android.media.ToneGenerator ftg = tg;
                        postDelayed(new Runnable() { public void run() { try { ftg.release(); } catch (Throwable ignored) { } } }, 220);
                    } catch (Throwable ignored) { }
                }
            }
            if (ch || (live && rpm >= shiftRpm)) invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cy = h * 0.5f;
            float leftPad = 6 * s;
            float rightZone = Math.min(w * 0.34f, 124 * s);
            float ledAreaW = Math.max(40 * s, w - leftPad - rightZone - 10 * s);
            int leds = 10;
            float gap = Math.max(3f, 4f * s);
            float ledW = (ledAreaW - gap * (leds - 1)) / leds;
            float ledH = Math.max(5f, Math.min(h * 0.44f, 7.5f * s));
            float rad = ledH * 0.5f;

            // Cuántos LEDs encender entre 3.500 rpm y shiftRpm
            int litCount = 0;
            boolean flashShift = false;
            if (live && rpm >= 3500f) {
                float span = Math.max(600f, shiftRpm - 3500f);
                float frac = (rpm - 3500f) / span;
                if (frac >= 1.0f) {
                    litCount = leds;
                    flashShift = ((android.os.SystemClock.uptimeMillis() / 140L) % 2L) == 0L;
                } else {
                    litCount = Math.max(1, Math.min(leds, (int) Math.ceil(frac * leds)));
                }
            }

            for (int i = 0; i < leds; i++) {
                float lx = leftPad + i * (ledW + gap);
                rf.set(lx, cy - ledH * 0.5f, lx + ledW, cy + ledH * 0.5f);
                boolean lit = i < litCount;
                if (lit) {
                    int col;
                    if (flashShift) col = 0xFFE1323E;
                    else if (i < 4) col = 0xFFD8E0EC;       // platino cepillado
                    else if (i < 7) col = 0xFFD6A85C;       // champán / ámbar sobrio
                    else col = KIA_RED;
                    pGlow.setColor((col & 0x00FFFFFF) | 0x36000000);
                    c.drawRoundRect(lx - 1.2f * s, rf.top - 1.2f * s, lx + ledW + 1.2f * s, rf.bottom + 1.2f * s, rad + s, rad + s, pGlow);
                    pLed.setColor(col);
                } else {
                    pLed.setColor(light ? 0x16000000 : 0x1AFFFFFF);
                }
                c.drawRoundRect(rf, rad, rad, pLed);
            }

            // Cápsula derecha: Marcha 6MT + RPM en vivo en tono platino sobrio
            float rx = leftPad + ledAreaW + 8 * s;
            rf.set(rx, 1.5f * s, w - 4 * s, h - 1.5f * s);
            boolean alert = live && rpm >= shiftRpm;
            pBg.setColor(alert ? KIA_RED : (live ? (light ? 0x14000000 : 0xFF1A1F2A) : (light ? 0x0D000000 : 0x12FFFFFF)));
            c.drawRoundRect(rf, 7 * s, 7 * s, pBg);

            pTxt.setTextSize(Math.max(8.5f, 9.6f * s));
            pTxt.setTextAlign(Paint.Align.CENTER);
            String label;
            if (alert) {
                pTxt.setColor(0xFFFFFFFF);
                label = "CAMBIO ↑ " + Math.round(rpm);
            } else if (live) {
                pTxt.setColor(PLATINUM);
                String gear = estimateGear6MT(rpm, speedKmh);
                label = gear + " · " + Math.round(rpm) + " rpm";
            } else {
                pTxt.setColor(light ? 0xFF6B778C : TITANIUM);
                label = "OBD 6MT";
            }
            c.drawText(label, rf.centerX(), rf.centerY() + pTxt.getTextSize() * 0.35f, pTxt);

            if (live && rpm >= shiftRpm) postInvalidateDelayed(120);
        }
    }

    // ───────────────────────── Android Auto 2026/2027 Material 3 Expressive ─────────────────────────

    /** Fondo opaco estilo Android Auto 2026/2027 (cero mezcla alfa/overdraw en GPUs de radios Android). */
    static android.graphics.drawable.GradientDrawable aaFloatBg(boolean light, float radDp, float s) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(light ? 0xFFF4F7FC : 0xFF141820);
        g.setCornerRadius(radDp * s);
        g.setStroke(Math.max(1, Math.round(s)), light ? 0x22000000 : 0x26FFFFFF);
        return g;
    }

    /** Extrae un color semilla suave de la carátula para teñir la tarjeta de música al estilo Material 3 Expressive. */
    static int extractMediaSeed(Bitmap art) {
        final int DEFAULT_TEAL = 0xFF1A4E5E; // tono oceánico elegante estilo Android Auto 2026
        if (art == null || art.isRecycled()) return DEFAULT_TEAL;
        int w = art.getWidth(), h = art.getHeight();
        if (w <= 0 || h <= 0) return DEFAULT_TEAL;
        long rSum = 0, gSum = 0, bSum = 0, cnt = 0;
        int stepX = Math.max(1, w / 8), stepY = Math.max(1, h / 8);
        for (int y = stepY / 2; y < h; y += stepY) {
            for (int x = stepX / 2; x < w; x += stepX) {
                int px = art.getPixel(x, y);
                int r = (px >> 16) & 0xFF, g = (px >> 8) & 0xFF, b = px & 0xFF;
                int lum = (r * 3 + g * 6 + b) / 10;
                if (lum < 26 || lum > 235) continue;
                rSum += r; gSum += g; bSum += b; cnt++;
            }
        }
        if (cnt == 0) return DEFAULT_TEAL;
        int r = (int) (rSum / cnt), g = (int) (gSum / cnt), b = (int) (bSum / cnt);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Color de acento brillante para el botón cápsula Play/Pausa de Material 3 Expressive. */
    static int mediaPillAccent(int seed, boolean light) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(seed, hsv);
        if (hsv[1] < 0.18f) {
            hsv[0] = 192f;
            hsv[1] = 0.56f;
        } else {
            hsv[1] = Math.max(0.45f, Math.min(0.72f, hsv[1] * 1.15f));
        }
        hsv[2] = light ? 0.36f : 0.90f;
        return android.graphics.Color.HSVToColor(hsv);
    }

    /** Tarjeta flotante de Música Material 3 Expressive con degradado dinámico de carátula (100 % opaca para 60 fps). */
    static final class MediaExpressiveBg extends android.graphics.drawable.Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final boolean light;
        private final float rad, sw;
        private int seed = 0xFF1A4E5E;

        MediaExpressiveBg(boolean light, float rad, float sw) {
            this.light = light;
            this.rad = rad;
            this.sw = Math.max(1f, sw);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(this.sw);
        }

        void setSeed(int color) {
            if (color == 0) color = 0xFF1A4E5E;
            if (seed == color) return;
            seed = color;
            rebuildShader();
            invalidateSelf();
        }

        private int shade(int c, float lumFactor) {
            float[] hsv = new float[3];
            android.graphics.Color.colorToHSV(c, hsv);
            if (light) {
                hsv[1] = Math.min(0.24f, hsv[1] * 0.42f);
                hsv[2] = Math.min(0.98f, 0.86f + lumFactor * 0.12f);
            } else {
                hsv[1] = Math.min(0.62f, Math.max(0.24f, hsv[1] * 0.85f));
                hsv[2] = Math.max(0.11f, Math.min(0.36f, lumFactor));
            }
            return 0xFF000000 | (android.graphics.Color.HSVToColor(hsv) & 0x00FFFFFF);
        }

        private void rebuildShader() {
            if (rf.width() <= 0 || rf.height() <= 0) return;
            int cTop = shade(seed, light ? 0.35f : 0.33f);
            int cBot = shade(seed, light ? 0.85f : 0.15f);
            fill.setShader(new LinearGradient(rf.left, rf.top, rf.right * 0.35f, rf.bottom, cTop, cBot, Shader.TileMode.CLAMP));
            stroke.setColor(light ? 0x22000000 : 0x2CFFFFFF);
        }

        @Override protected void onBoundsChange(Rect b) {
            float half = sw * 0.5f;
            rf.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            rebuildShader();
        }

        @Override public void draw(Canvas c) {
            c.drawRoundRect(rf, rad, rad, fill);
            c.drawRoundRect(rf, rad, rad, stroke);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /**
     * Barra de progreso ondulada auténtica de Android Auto 16–18.3 (Material 3 Expressive «Wavy Seek Bar»).
     * v2.66: cero bucles de redibujo en segundo plano (solo repinta cuando avanza la canción 1 vez/s → 0 % lag).
     */
    static final class WavyProgressView extends View {
        private final float s;
        private final Paint pWave = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pThumb = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        private float progress = 0.35f;
        private boolean playing = false;
        private boolean hasProgress = false;
        private int accent = 0xFF58D8EE;
        private int trackCol = 0x48FFFFFF;

        WavyProgressView(Context c, float scale, boolean light) {
            super(c);
            this.s = scale > 0 ? scale : 1f;
            pWave.setStyle(Paint.Style.STROKE);
            pWave.setStrokeCap(Paint.Cap.ROUND);
            pWave.setStrokeJoin(Paint.Join.ROUND);
            pWave.setStrokeWidth(Math.max(2.2f, 2.6f * s));
            pTrack.setStyle(Paint.Style.STROKE);
            pTrack.setStrokeCap(Paint.Cap.ROUND);
            pTrack.setStrokeWidth(Math.max(2.0f, 2.3f * s));
            pThumb.setStyle(Paint.Style.FILL);
            trackCol = light ? 0x30000000 : 0x48FFFFFF;
            pTrack.setColor(trackCol);
            pWave.setColor(accent);
            pThumb.setColor(accent);
        }

        void setAccent(int color) {
            if (accent == color) return;
            accent = color;
            pWave.setColor(accent);
            pThumb.setColor(accent);
            invalidate();
        }

        void setState(float frac, boolean isPlaying) {
            boolean nextHas = frac >= 0f;
            float nextProg = nextHas ? Math.max(0f, Math.min(1f, frac)) : 0.32f;
            if (hasProgress == nextHas && playing == isPlaying && Math.abs(progress - nextProg) < 0.004f) return;
            hasProgress = nextHas;
            progress = nextProg;
            playing = isPlaying;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float pad = 4f * s;
            float cy = h * 0.5f;
            float usable = Math.max(1f, w - 2f * pad);
            float activeEnd = pad + usable * (hasProgress ? progress : (playing ? 0.38f : 0f));

            // Tramo restante recto y discreto
            if (activeEnd < w - pad) {
                c.drawLine(Math.max(pad, activeEnd + 4f * s), cy, w - pad, cy, pTrack);
            }

            // Tramo reproducido con onda sinusoidal Material 3 Expressive (sin postInvalidateDelayed: 0 lag)
            if (activeEnd > pad + 2f * s) {
                float amp = playing ? Math.min(h * 0.34f, 3.2f * s) : 0f;
                float waveLen = Math.max(14f, 18f * s);
                float phase = playing ? (progress * 18f) : 0f;
                path.rewind();
                float step = Math.max(3f, 3.5f * s);
                boolean first = true;
                for (float x = pad; x <= activeEnd; x += step) {
                    float y = cy + (amp > 0f ? (float) Math.sin(((x - pad) / waveLen) * Math.PI * 2.0 - phase) * amp : 0f);
                    if (first) { path.moveTo(x, y); first = false; }
                    else path.lineTo(x, y);
                }
                float endY = cy + (amp > 0f ? (float) Math.sin(((activeEnd - pad) / waveLen) * Math.PI * 2.0 - phase) * amp : 0f);
                path.lineTo(activeEnd, endY);
                c.drawPath(path, pWave);
                c.drawCircle(activeEnd, endY, Math.max(3.2f, 3.8f * s), pThumb);
            }
        }
    }

    /**
     * Escenario compacto de concesionario para mostrar el Kia Cerato Koup 2.0 2015 plateado
     * directamente en la tarjeta flotante superior derecha de Android Auto (cero alocaciones en onDraw).
     */
    static final class MiniCarStage extends View {
        private final Bitmap car;
        private final boolean light;
        private Bitmap composed;

        MiniCarStage(Context c, Bitmap car, boolean light) {
            super(c);
            this.car = car;
            this.light = light;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (composed != null) { composed.recycle(); composed = null; }
            if (w <= 0 || h <= 0 || car == null || car.isRecycled()) return;
            try { composed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); } catch (Throwable e) { return; }
            Canvas c = new Canvas(composed);
            Rect src = Cobalto.trim(car);
            float k = Math.min((w * 0.94f) / Math.max(1, src.width()), (h * 0.88f) / Math.max(1, src.height()));
            float cw = src.width() * k, ch = src.height() * k;
            float left = (w - cw) * 0.5f;
            float top = (h - ch) * 0.48f;
            float groundY = top + ch * 0.89f;

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            // Halo de piso de estudio platino suave
            p.setShader(new RadialGradient(w * 0.5f, groundY + ch * 0.04f, cw * 0.62f,
                new int[]{light ? 0x1E64748B : 0x3E94A3B8, light ? 0x0A64748B : 0x14475569, 0},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.24f, w * 0.5f, groundY + ch * 0.04f);
            c.drawCircle(w * 0.5f, groundY + ch * 0.04f, cw * 0.62f, p);
            c.restore();

            // Sombra de contacto realista debajo de los neumáticos
            p.setShader(new RadialGradient(w * 0.5f, groundY + ch * 0.02f, cw * 0.48f,
                new int[]{light ? 0x55000000 : 0xCC000000, light ? 0x18000000 : 0x55000000, 0},
                new float[]{0f, 0.60f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.14f, w * 0.5f, groundY + ch * 0.02f);
            c.drawCircle(w * 0.5f, groundY + ch * 0.02f, cw * 0.48f, p);
            c.restore();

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
}
