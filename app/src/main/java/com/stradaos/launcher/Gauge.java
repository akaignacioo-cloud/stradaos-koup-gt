package com.stradaos.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * Velocímetro analógico (2.20, diseño de Andrés): aro, marcas con números, relleno del color de acento que crece con
 * la velocidad y se apaga al frenar, y aguja. La aguja no salta entre lecturas del GPS (una por segundo): se mueve
 * fotograma a fotograma hacia la velocidad nueva con una curva suave, así que nunca da tirones. Solo dibuja mientras
 * se mueve; quieta no gasta batería ni procesador. Funciona desde Android 4.1 (postInvalidateOnAnimation es API 16).
 */
public class Gauge extends View {

    private static final float START = 150f, SWEEP = 240f;   // de las 8 a las 4 del reloj
    private static final float TAU = 0.42f;                  // segundos: cuanto más alto, más suave

    private final float k;                 // escala del lienzo de StradaOS (px por unidad)
    private int accent, ring, soft;
    private float max = 200, step = 20;
    private String unit = "km/h";
    private boolean number = true, ok = false, small = false;
    private float target = 0, val = 0;
    private long last = 0;

    private final Paint pRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pNum = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBig = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pUnit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pNeedle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix rot = new Matrix();
    /** Cuentarrevoluciones chico al lado (solo con RPM del escáner y la opción encendida). */
    private final Tach tach = new Tach();

    // Caché del dial estático (aro, pista vacía, marcas y números) + gradiente reutilizable: evita alocaciones a 60 fps
    private android.graphics.Bitmap dialCache;
    private String dialKey = "";
    private SweepGradient cachedSg;
    private float cachedSgSweep = -1f, cachedSgCx = -1f, cachedSgCy = -1f;
    private int cachedSgAccent = 0;

    public Gauge(Context c, float scale) {
        super(c);
        k = scale;
        for (Paint p : new Paint[]{pRing, pFill, pEdge, pTick, pNeedle, pGlow}) p.setStyle(Paint.Style.STROKE);
        pRing.setStrokeCap(Paint.Cap.ROUND);
        pEdge.setStrokeCap(Paint.Cap.BUTT);
        pNeedle.setStrokeCap(Paint.Cap.ROUND);
        pGlow.setStrokeCap(Paint.Cap.ROUND);
        pNum.setTextAlign(Paint.Align.CENTER);
        pBig.setTextAlign(Paint.Align.CENTER);
        pBig.setTypeface(Typeface.DEFAULT_BOLD);
        pUnit.setTextAlign(Paint.Align.CENTER);
        setColors(0xFFE5332A, Color.WHITE, 0xFFB8BEC8);
    }

    public void setColors(int accent, int ring, int soft) {
        this.accent = accent;
        this.ring = ring;
        this.soft = soft;
        dialKey = "";
        invalidate();
    }

    /** Escala y unidad: 0–200 km/h (marcas cada 20) o 0–120 mph (cada 20). */
    public void setUnit(boolean mph) {
        unit = mph ? "mph" : "km/h";
        max = mph ? 120 : 200;
        step = 20;
        dialKey = "";
        invalidate();
    }

    /** Mixto: con el número grande en el centro. Analógico: solo la aguja. */
    public void setNumber(boolean show) { number = show; invalidate(); }

    /** Versión chica (sobre el mapa): menos números y trazos más finos. */
    public void setSmall(boolean v) { small = v; dialKey = ""; invalidate(); }

    private boolean compact;
    /** Pegado arriba, sin la prolongación del aro (tarjeta del vehículo, 2.20.1). */
    public void setCompact(boolean v) { compact = v; dialKey = ""; invalidate(); }

    private void scheduleNextFrame() {
        if (PerfOpt.lowPerf) postInvalidateDelayed(PerfOpt.gaugeFrameMs());
        else postInvalidateOnAnimation();
    }

    /** RPM del escáner para el cuentarrevoluciones chico; NaN lo esconde. */
    public void setRpm(float rpm) { if (tach.set(rpm)) scheduleNextFrame(); }

    /** Velocidad ya en la unidad elegida. Sin GPS la aguja vuelve a cero y el número muestra «--». */
    public void setSpeed(float v, boolean hasFix) {
        ok = hasFix;
        float t = hasFix ? Math.max(0, Math.min(max * 1.05f, v)) : 0;
        if (t == target) { if (!hasFix) invalidate(); return; }
        target = t;
        if (last == 0) last = SystemClock.uptimeMillis() - 16;
        scheduleNextFrame();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (dialCache != null) { dialCache.recycle(); dialCache = null; dialKey = ""; }
        cachedSg = null;
    }

    private void ensureDialCache(int W, int H, float cx, float cy, float r) {
        String key = W + "x" + H + ":" + Math.round(cx) + ":" + Math.round(cy) + ":" + Math.round(r * 10)
            + ":" + ring + ":" + soft + ":" + max + ":" + small + ":" + compact;
        if (dialCache != null && !dialCache.isRecycled() && key.equals(dialKey)) return;
        if (dialCache != null) { dialCache.recycle(); dialCache = null; }
        if (W <= 0 || H <= 0) return;
        try {
            dialCache = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas dc = new Canvas(dialCache);
            drawStaticDial(dc, cx, cy, r);
            dialKey = key;
        } catch (Throwable e) {
            dialCache = null;
            dialKey = "";
        }
    }

    private void drawStaticDial(Canvas c, float cx, float cy, float r) {
        // aro exterior (abierto abajo)
        pRing.setColor(ring);
        pRing.setStrokeWidth(Math.max(1.5f, r * 0.03f));
        rect.set(cx - r, cy - r, cx + r, cy + r);
        if (compact) c.drawArc(rect, START, SWEEP, false, pRing);
        else c.drawArc(rect, START - 22, SWEEP + 44, false, pRing);

        // pista vacía muy tenue para que se vea el recorrido
        float rb = r * 0.77f, bw = r * 0.30f;
        rect.set(cx - rb, cy - rb, cx + rb, cy + rb);
        pFill.setStrokeWidth(bw);
        pFill.setShader(null);
        pFill.setColor((ring & 0x00FFFFFF) | 0x10000000);
        c.drawArc(rect, START, SWEEP, false, pFill);

        // marcas y números (precalculados una sola vez)
        int n = Math.round(max / (step / 2));
        float labelEvery = small ? step * 2 : step;
        pNum.setColor(soft);
        pNum.setTextSize(r * (small ? 0.15f : 0.11f));
        for (int i = 0; i <= n; i++) {
            float v = i * step / 2;
            boolean major = i % 2 == 0;
            double a = Math.toRadians(START + SWEEP * v / max);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            float r1 = r * (major ? 0.80f : 0.86f), r2 = r * 0.92f;
            pTick.setColor((ring & 0x00FFFFFF) | (major ? 0xB0000000 : 0x55000000));
            pTick.setStrokeWidth(Math.max(1f, r * (major ? 0.018f : 0.010f)));
            c.drawLine(cx + cs * r1, cy + sn * r1, cx + cs * r2, cy + sn * r2, pTick);
            if (major && (v % labelEvery == 0 || v == max)) {
                float rl = r * 0.64f;
                float ty = cy + sn * rl - (pNum.ascent() + pNum.descent()) / 2f;
                c.drawText(String.valueOf(Math.round(v)), cx + cs * rl, ty, pNum);
            }
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        // ── animación: acercamiento exponencial, independiente de los fotogramas por segundo ──
        long now = SystemClock.uptimeMillis();
        if (last != 0) {
            float dt = Math.min(0.1f, Math.max(0f, (now - last) / 1000f));
            val += (target - val) * (1f - (float) Math.exp(-dt / TAU));
            if (Math.abs(target - val) < 0.04f) { val = target; last = 0; }
            else { last = now; scheduleNextFrame(); }
        }

        if (tach.step()) scheduleNextFrame();
        float W = getWidth(), h = getHeight(), w = W;
        float tr = 0, tchX = 0, tchY = 0, off = 0;
        boolean side = false;
        if (tach.visible()) {
            side = W > h * 1.3f;
            if (side) { tr = Math.min(h * 0.34f, W * 0.16f); off = tr * 2.3f; }
            else { tr = Math.min(W, h) * 0.19f; off = tr * 1.7f; tchX = tr * 1.02f; tchY = h - tr * 1.02f; }
            w = W - off;
        }
        float r, cx = off + w / 2f, cy;
        if (compact) {
            r = Math.min(w / 2f * 0.97f, (h - 2) / 1.56f);
            cy = r * 1.03f + 1;
        } else {
            r = Math.min(w, h) / 2f * 0.96f;
            cy = h / 2f + r * 0.04f;
        }
        float frac = Math.max(0, Math.min(1, val / max));
        float sweepNow = SWEEP * frac;

        // relleno activo detrás de las marcas
        if (sweepNow > 0.6f) {
            float rb = r * 0.77f, bw = r * 0.30f;
            rect.set(cx - rb, cy - rb, cx + rb, cy + rb);
            pFill.setStrokeWidth(bw);
            if (cachedSg == null || cachedSgAccent != accent || Math.abs(sweepNow - cachedSgSweep) >= 0.8f
                    || Math.abs(cx - cachedSgCx) > 0.5f || Math.abs(cy - cachedSgCy) > 0.5f) {
                float f = sweepNow / 360f;
                int a0 = (accent & 0x00FFFFFF) | 0x10000000, a1 = (accent & 0x00FFFFFF) | 0x80000000, a2 = (accent & 0x00FFFFFF) | 0xF2000000;
                cachedSg = new SweepGradient(cx, cy, new int[]{a0, a1, a2, a2}, new float[]{0f, f * 0.55f, f, 1f});
                rot.setRotate(START, cx, cy);
                cachedSg.setLocalMatrix(rot);
                cachedSgSweep = sweepNow;
                cachedSgCx = cx;
                cachedSgCy = cy;
                cachedSgAccent = accent;
            }
            pFill.setColor(0xFF000000);
            pFill.setShader(cachedSg);
            c.drawArc(rect, START, sweepNow, false, pFill);
            pFill.setShader(null);
            // borde exterior encendido
            float re = r * 0.925f;
            rect.set(cx - re, cy - re, cx + re, cy + re);
            pEdge.setColor(accent);
            pEdge.setStrokeWidth(Math.max(1.5f, r * 0.022f));
            c.drawArc(rect, START, sweepNow, false, pEdge);
        }

        // dial estático desde caché (1 drawBitmap en vez de 25 trazos + trigonometría cada cuadro)
        ensureDialCache((int) W, (int) h, cx, cy, r);
        if (dialCache != null && !dialCache.isRecycled()) c.drawBitmap(dialCache, 0, 0, null);
        else drawStaticDial(c, cx, cy, r);

        // aguja con brillo
        double na = Math.toRadians(START + sweepNow);
        float ncs = (float) Math.cos(na), nsn = (float) Math.sin(na);
        float n1 = number ? r * 0.50f : r * 0.06f, n2 = r * 0.97f;
        pGlow.setColor((accent & 0x00FFFFFF) | 0x66000000);
        pGlow.setStrokeWidth(r * 0.08f);
        c.drawLine(cx + ncs * n1, cy + nsn * n1, cx + ncs * n2, cy + nsn * n2, pGlow);
        pNeedle.setColor(ring);
        pNeedle.setStrokeWidth(Math.max(2f, r * 0.028f));
        c.drawLine(cx + ncs * n1, cy + nsn * n1, cx + ncs * n2, cy + nsn * n2, pNeedle);

        // centro: número grande (mixto) y la unidad
        pUnit.setColor(accent);
        pUnit.setTextSize(r * (small ? 0.16f : 0.12f));
        if (number) {
            pBig.setColor(ring);
            pBig.setTextSize(r * (small ? 0.46f : 0.40f));
            String s = ok ? String.valueOf(Math.round(val < 1.5f && target == 0 ? 0 : val)) : "--";
            c.drawText(s, cx, cy + r * (small ? 0.16f : 0.14f), pBig);
            c.drawText(unit, cx, cy - r * (small ? 0.24f : 0.26f), pUnit);
        } else {
            c.drawText(unit, cx, cy + r * 0.30f, pUnit);
            pBig.setColor(ring);
            c.drawCircle(cx, cy, r * 0.06f, pBig);
        }
        if (tach.visible()) {
            if (side) { tchX = tr * 1.1f; tchY = Math.min(h - tr * 1.05f, cy + r * 0.2f); }
            tach.draw(c, tchX, tchY, tr, accent, ring, soft);
        }
    }
}
