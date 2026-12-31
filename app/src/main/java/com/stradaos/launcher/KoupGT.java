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
    static final int KIA_RED = 0xFFE3262F;
    static final int AA_BLUE = 0xFF1DA1F2;
    static final int AA_CYAN = 0xFF28C8FF;
    static final int AA_MINT = 0xFF34D399;
    static final int SILVER_HL = 0xFFDCE5F2;

    static int base(boolean light) { return light ? 0xFFE8ECF3 : 0xFF070A10; }
    static int cardTop(boolean light) { return light ? 0xF2FFFFFF : 0xF2121824; }
    static int cardBot(boolean light) { return light ? 0xE6F1F5FB : 0xF20C1018; }
    static int glass(boolean light) { return light ? 0xEBFFFFFF : 0xDC131925; }
    static int glassEdge(boolean light) { return light ? 0x26000000 : 0x26FFFFFF; }
    static int pill(boolean light) { return light ? 0xEEF4F7FC : 0xF00F141F; }
    static int pillEdge(boolean light) { return light ? 0x26000000 : 0x33FFFFFF; }
    static int pillIcon(boolean light) { return light ? 0xFF1A1E28 : 0xFFEEF2F8; }
    static int soft(boolean light) { return light ? 0x12000000 : 0x18FFFFFF; }
    static float mapAlpha(boolean light) { return light ? 0.94f : 0.92f; }

    /** Pinta el fondo Android Auto Coolwalk oscuro con reflejo ambiental dinámico según hora del día. */
    static void paint(Canvas c, float w, float h, boolean light, int accent) {
        int ac = accent != 0 ? accent : AA_CYAN;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float big = Math.max(w, h);

        // Tono ambiental sutil según hora del día (amanecer cálido, mediodía cristal, noche zafiro profundo)
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int ambCol = (hour >= 6 && hour < 10) ? 0xFF38BDF8
            : (hour >= 17 && hour < 20) ? 0xFF6366F1
            : 0xFF1E6BFF;

        p.setShader(new LinearGradient(0, 0, w * 0.25f, h,
            light
                ? new int[]{0xFFF4F7FB, 0xFFE9EEF6, 0xFFDDE4F0}
                : new int[]{0xFF0D1320, 0xFF080B12, 0xFF05070C},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Luz ambiental zafiro suave detrás del escenario del Koup (izquierda-centro)
        p.setShader(new RadialGradient(w * 0.36f, h * 0.48f, big * 0.52f,
            new int[]{Aurora.a(ambCol, light ? 0.12f : 0.20f), Aurora.a(ambCol, light ? 0.04f : 0.06f), 0},
            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Acento sutil en esquina superior derecha
        p.setShader(new RadialGradient(w * 0.88f, h * 0.14f, big * 0.38f,
            new int[]{Aurora.a(ac, light ? 0.08f : 0.10f), 0},
            new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    /** Tarjeta Coolwalk redondeada en vidrio oscuro mate con borde fino cromado. */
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
            this.accent = accent != 0 ? accent : AA_CYAN;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(this.sw);
            topLine.setStyle(Paint.Style.STROKE);
            topLine.setStrokeWidth(Math.max(1.5f, this.sw * 1.5f));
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
                topLine.setShader(new LinearGradient(rf.left + w * 0.12f, rf.top, rf.right - w * 0.12f, rf.top,
                    new int[]{0, Aurora.a(accent, light ? 0.55f : 0.72f), Aurora.a(SILVER_HL, light ? 0.45f : 0.35f), Aurora.a(accent, light ? 0.55f : 0.72f), 0},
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

    /** Callback al tocar uno de los 4 puntos interactivos del auto (0=Motor, 1=Clima, 2=Admisión, 3=Carga/Ruedas, -1=Auto). */
    interface HotspotListener {
        void onHotspotTap(int index);
    }

    /**
     * Escenario interactivo de estudio (estilo MPH-OS / showroom premium):
     * Muestra el Kia Cerato Koup plateado grande sobre una plataforma con foco azul zafiro
     * y 4 puntos interactivos luminosos con líneas guía hacia sus tarjetas flotantes:
     *   0 = MOTOR (capó · refrigerante / Nu 2.0)
     *   1 = CLIMA (techo · temperatura exterior / caché offline)
     *   2 = ADMISIÓN (frontal · mariposa / RPM / SIM2K-241)
     *   3 = CARGA (rueda/batería · voltaje / 32 psi)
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
        private final int[] colors = {0xFF28C8FF, 0xFF60A5FA, 0xFF34D399, 0xFFF59E0B};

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
            pLine.setStrokeWidth(Math.max(1.4f, 1.35f * s));
            pLine.setStrokeCap(Paint.Cap.ROUND);
            pDot.setStyle(Paint.Style.FILL);
            pBg.setStyle(Paint.Style.FILL);
            pBorder.setStyle(Paint.Style.STROKE);
            pBorder.setStrokeWidth(Math.max(1.2f, 1.2f * s));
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
            // Auto grande y protagonista al centro (dejando margen limpio arriba y abajo para los 4 callouts)
            float k = Math.min(w * 0.80f / Math.max(1, src.width()), h * 0.58f / Math.max(1, src.height()));
            float cw = src.width() * k, ch = src.height() * k;
            float left = (w - cw) / 2f;
            float top = h * 0.53f - ch * 0.50f;
            float groundY = top + ch * 0.90f;

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            // 1) Foco cenital azul zafiro de estudio automotriz (como Foto 1)
            p.setShader(new RadialGradient(w * 0.5f, groundY + ch * 0.04f, cw * 0.66f,
                new int[]{
                    light ? 0x261E6BFF : 0x521B5CE6,
                    light ? 0x0F1E6BFF : 0x24123C9E,
                    0
                },
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.28f, w * 0.5f, groundY + ch * 0.04f);
            c.drawCircle(w * 0.5f, groundY + ch * 0.04f, cw * 0.66f, p);
            c.restore();

            // 2) Sombra de contacto realista debajo de las 4 ruedas
            p.setShader(new RadialGradient(w * 0.5f, groundY + ch * 0.02f, cw * 0.50f,
                new int[]{light ? 0x66000000 : 0xD9000000, light ? 0x24000000 : 0x66000000, 0},
                new float[]{0f, 0.60f, 1f}, Shader.TileMode.CLAMP));
            c.save();
            c.scale(1f, 0.14f, w * 0.5f, groundY + ch * 0.02f);
            c.drawCircle(w * 0.5f, groundY + ch * 0.02f, cw * 0.50f, p);
            c.restore();

            // 3) Kia Cerato Koup plateado recortado con máxima nitidez
            p.setShader(null);
            c.drawBitmap(car, src, new RectF(left, top, left + cw, top + ch), p);

            // Coordenadas precisas de los 4 puntos sobre el Cerato Koup (vista 3/4 delantera izquierda)
            // 0 = Motor (capó), 1 = Clima (techo), 2 = Admisión (parrilla frontal), 3 = Carga/Neumático (rueda delantera)
            anchorX[0] = left + cw * 0.27f; anchorY[0] = top + ch * 0.44f;
            anchorX[1] = left + cw * 0.58f; anchorY[1] = top + ch * 0.15f;
            anchorX[2] = left + cw * 0.16f; anchorY[2] = top + ch * 0.68f;
            anchorX[3] = left + cw * 0.56f; anchorY[3] = top + ch * 0.72f;

            // Posiciones limpias de las 4 cápsulas flotantes (2 arriba, 2 abajo) sin tapar la silueta del auto
            float pw = Math.max(106 * s, Math.min(w * 0.34f, 148 * s));
            float ph = Math.max(36 * s, Math.min(h * 0.165f, 44 * s));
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

            float rad = 10 * s;
            float dotR = Math.max(3.6f, 4.0f * s);
            pTitle.setTextSize(Math.max(8.5f, 9.2f * s));
            pVal.setTextSize(Math.max(10.5f, 11.2f * s));

            for (int i = 0; i < 4; i++) {
                RectF r = pillRects[i];
                if (r.width() <= 0) continue;
                boolean act = (i == selected);
                int col = colors[i];

                // Línea guía desde la cápsula hasta el punto sobre el auto
                float lx = (i == 0 || i == 2) ? r.centerX() : r.centerX();
                float ly = (i < 2) ? r.bottom : r.top;
                pLine.setColor(act ? ((col & 0x00FFFFFF) | 0xDD000000) : (light ? 0x5522304A : 0x55A7C4F2));
                c.drawLine(lx, ly, anchorX[i], anchorY[i], pLine);

                // Punto luminoso con halo sobre la pieza del auto
                pDot.setColor((col & 0x00FFFFFF) | (act ? 0x55000000 : 0x33000000));
                c.drawCircle(anchorX[i], anchorY[i], dotR * (act ? 2.1f : 1.7f), pDot);
                pDot.setColor(act ? col : 0xFFEBF3FF);
                c.drawCircle(anchorX[i], anchorY[i], dotR, pDot);

                // Cápsula flotante estilo MPH-OS (activa destacada en azul/cian, demás vidrio oscuro)
                if (act) {
                    pBg.setColor(light ? 0xEB1D4ED8 : 0xDC1356B8);
                    pBorder.setColor((col & 0x00FFFFFF) | 0xEE000000);
                } else {
                    pBg.setColor(light ? 0xE8FFFFFF : 0xCC0D1320);
                    pBorder.setColor(light ? 0x26000000 : 0x33FFFFFF);
                }
                c.drawRoundRect(r, rad, rad, pBg);
                c.drawRoundRect(r, rad, rad, pBorder);

                float tx = r.left + 9 * s;
                pTitle.setColor(act ? 0xFFD9EEFF : (light ? 0xFF5A6578 : 0xFF8AA0BE));
                pVal.setColor(act ? 0xFFFFFFFF : (light ? 0xFF141824 : 0xFFF3F6FB));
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
                new int[]{Aurora.a(0xFF1B5CE6, light ? 0.16f : 0.36f), 0}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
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
                p.setColor(AA_CYAN);
                p.setStrokeWidth(Math.max(1.4f, s * 1.1f));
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
                    paint(new Canvas(bg), w, h, light, AA_CYAN);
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
            // Foco azul y silueta Koup
            rr(c, lx + lw * 0.18f, h * 0.36f, lx + lw * 0.82f, h * 0.64f, rad, Aurora.a(AA_BLUE, 0.35f));
            // 2 tarjetas derechas (Navegación + Música)
            float rx = lx + lw + pad * 0.8f;
            float rw = w - pad - rx;
            float midY = h * 0.50f;
            card(c, rx, pad, rx + rw, midY - pad * 0.4f, rad, false);
            card(c, rx, midY + pad * 0.4f, rx + rw, h - pad, rad, false);
            // Botones Google Maps / Waze en miniatura
            rr(c, rx + rw * 0.08f, midY - pad * 2.2f, rx + rw * 0.48f, midY - pad * 0.9f, rad * 0.5f, AA_BLUE);
            rr(c, rx + rw * 0.52f, midY - pad * 2.2f, rx + rw * 0.92f, midY - pad * 0.9f, rad * 0.5f, AA_CYAN);

            if (selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(2f, 2f * s));
                p.setColor(AA_CYAN);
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
                    if (flashShift) col = 0xFFFF1E2E;
                    else if (i < 4) col = AA_MINT;
                    else if (i < 7) col = 0xFFF59E0B;
                    else col = KIA_RED;
                    pGlow.setColor((col & 0x00FFFFFF) | 0x44000000);
                    c.drawRoundRect(lx - 1.5f * s, rf.top - 1.5f * s, lx + ledW + 1.5f * s, rf.bottom + 1.5f * s, rad + s, rad + s, pGlow);
                    pLed.setColor(col);
                } else {
                    pLed.setColor(light ? 0x1A000000 : 0x1FFFFFFF);
                }
                c.drawRoundRect(rf, rad, rad, pLed);
            }

            // Cápsula derecha: Marcha 6MT + RPM en vivo (o estado OBD discreto)
            float rx = leftPad + ledAreaW + 8 * s;
            rf.set(rx, 1.5f * s, w - 4 * s, h - 1.5f * s);
            boolean alert = live && rpm >= shiftRpm;
            pBg.setColor(alert ? KIA_RED : (live ? (light ? 0x14000000 : 0xFF0A1220) : (light ? 0x0D000000 : 0x14FFFFFF)));
            c.drawRoundRect(rf, 7 * s, 7 * s, pBg);

            pTxt.setTextSize(Math.max(8.5f, 9.6f * s));
            pTxt.setTextAlign(Paint.Align.CENTER);
            String label;
            if (alert) {
                pTxt.setColor(0xFFFFFFFF);
                label = "CAMBIO ↑ " + Math.round(rpm);
            } else if (live) {
                pTxt.setColor(AA_CYAN);
                String gear = estimateGear6MT(rpm, speedKmh);
                label = gear + " · " + Math.round(rpm) + " rpm";
            } else {
                pTxt.setColor(light ? 0xFF6B778C : 0xFF7B8CA8);
                label = "SHIFT 6MT · OBD";
            }
            c.drawText(label, rf.centerX(), rf.centerY() + pTxt.getTextSize() * 0.35f, pTxt);

            if (live && rpm >= shiftRpm) postInvalidateDelayed(120);
        }
    }
}
