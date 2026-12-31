package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Guías de estacionamiento estilo Mercedes-Benz (MBUX / NTG) calibrables para el Kia Cerato Koup 2015 (ancho 1,78 m).
 *
 * Características:
 *  - Bandas de trayectoria curvas (izquierda / recto / derecha) con proyección en perspectiva realista.
 *  - Zonas progresivas de distancia:
 *      · 0,0 – 0,5 m: zona crítica roja con línea doble de parachoques y sombreado de advertencia.
 *      · 0,5 – 1,2 m: zona de precaución ámbar Mercedes.
 *      · 1,2 – 2,5 m: zona de aproximación cian-azul / verde Mercedes + guía central punteada.
 *  - Doble contorno oscuro tras cada línea para máxima nitidez tanto de noche como con sol directo.
 *  - Cero alocaciones de objetos en onDraw (reutiliza Path y Paint). Compatible con Android 4.1+ (API 16).
 */
public class MercedesGuidesView extends View {

    private float topFrac = 0.38f;   // altura del horizonte de las guías (0.20 .. 0.65)
    private float botW = 0.78f;      // ancho en la parte inferior (parachoques, 0.45 .. 0.96)
    private float topW = 0.30f;      // ancho en el extremo lejano (perspectiva, 0.14 .. 0.55)
    private float yOff = 0.0f;       // ajuste vertical fino (-0.12 .. +0.12)
    private float steer = 0.0f;      // curvatura (-1.0 izquierda .. 0.0 recto .. +1.0 derecha)
    private int style = 0;           // 0 = Mercedes MBUX (Rojo/Ámbar/Cian), 1 = Mercedes AMG (Rojo/Ámbar/Plata)

    private final Paint pShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCenter = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTxtBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path pathL = new Path();
    private final Path pathR = new Path();
    private final Path pathC = new Path();
    private final Path pathDanger = new Path();
    private final RectF tagRect = new RectF();
    private final float[] pt = new float[2];
    private float cachedDashUnit = -1f;

    public MercedesGuidesView(Context c) {
        super(c);
        pShadow.setStyle(Paint.Style.STROKE);
        pShadow.setStrokeCap(Paint.Cap.ROUND);
        pShadow.setStrokeJoin(Paint.Join.ROUND);
        pShadow.setColor(0xB8000000);

        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeCap(Paint.Cap.ROUND);
        pLine.setStrokeJoin(Paint.Join.ROUND);

        pFill.setStyle(Paint.Style.FILL);

        pCenter.setStyle(Paint.Style.STROKE);
        pCenter.setStrokeCap(Paint.Cap.ROUND);
        pCenter.setColor(0xAAFFFFFF);

        pTxtBg.setStyle(Paint.Style.FILL);
        pTxtBg.setColor(0xB50B0E14);

        pTxt.setColor(0xFFF5F7FA);
        pTxt.setTextAlign(Paint.Align.CENTER);
        pTxt.setTypeface(Typeface.DEFAULT_BOLD);

        loadPrefs(c);
    }

    public void loadPrefs(Context c) {
        SharedPreferences p = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        topFrac = clamp(p.getFloat("mc_top", 0.38f), 0.20f, 0.65f);
        botW = clamp(p.getFloat("mc_bot_w", 0.78f), 0.45f, 0.96f);
        topW = clamp(p.getFloat("mc_top_w", 0.30f), 0.14f, 0.58f);
        yOff = clamp(p.getFloat("mc_y_off", 0.0f), -0.12f, 0.12f);
        style = p.getInt("mc_style", 0);
        invalidate();
    }

    public void savePrefs(Context c) {
        c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
            .putFloat("mc_top", topFrac)
            .putFloat("mc_bot_w", botW)
            .putFloat("mc_top_w", topW)
            .putFloat("mc_y_off", yOff)
            .putInt("mc_style", style)
            .apply();
    }

    public void resetDefaults(Context c) {
        topFrac = 0.38f; botW = 0.78f; topW = 0.30f; yOff = 0.0f; steer = 0.0f; style = 0;
        savePrefs(c);
        invalidate();
    }

    public void setSteer(float v) {
        steer = clamp(v, -1f, 1f);
        invalidate();
    }

    public float getSteer() { return steer; }
    public float getTopFrac() { return topFrac; }
    public float getBotW() { return botW; }
    public float getTopW() { return topW; }
    public float getYOff() { return yOff; }
    public int getStyleMode() { return style; }

    public void setTopFrac(float v) { topFrac = clamp(v, 0.20f, 0.65f); invalidate(); }
    public void setBotW(float v) { botW = clamp(v, 0.45f, 0.96f); invalidate(); }
    public void setTopW(float v) { topW = clamp(v, 0.14f, 0.58f); invalidate(); }
    public void setYOff(float v) { yOff = clamp(v, -0.12f, 0.12f); invalidate(); }
    public void toggleStyle() { style = (style + 1) % 2; invalidate(); }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    /**
     * Calcula un punto (x, y) en la proyección en perspectiva:
     *  t = 0.0 (abajo, borde del parachoques) hasta t = 1.0 (arriba, ~2,5 m detrás del Koup).
     *  side = -1.0 (rueda izquierda), 0.0 (centro), +1.0 (rueda derecha).
     */
    private void project(float w, float h, float t, float side, float[] out) {
        float yBot = h * (0.94f + yOff);
        float yTop = h * (topFrac + yOff);
        // Perspectiva no lineal (compresión hacia el horizonte, como cámara gran angular automotriz)
        float tp = (float) Math.pow(t, 0.78);
        float y = yBot + (yTop - yBot) * tp;
        float halfW = (botW + (topW - botW) * tp) * w * 0.5f;
        // Curvatura cuadrática estilo trayectoria real de dirección Mercedes
        float bend = steer * w * 0.26f * (t * t);
        // Compresión sutil de la rueda interior al girar
        float innerAdj = side * steer > 0 ? 0.96f : 1.02f;
        out[0] = w * 0.5f + bend + side * halfW * innerAdj;
        out[1] = y;
    }

    @Override
    protected void onDraw(Canvas c) {
        int wi = getWidth(), hi = getHeight();
        if (wi <= 0 || hi <= 0) return;
        float w = wi, h = hi;
        float unit = Math.min(w, h);
        float sw = Math.max(3f, unit * 0.0115f);
        float shw = sw + Math.max(3f, unit * 0.009f);

        int colRed = 0xFFFF2B38;
        int colAmber = 0xFFFFB020;
        int colFar = style == 0 ? 0xFF28C8FF : 0xFFE6ECF5; // MBUX cian o AMG plata cristal

        // 1) Alfombra translúcida de zona crítica roja (0.0 .. 0.24 = 0,5 m del parachoques)
        pathDanger.reset();
        project(w, h, 0.00f, -1f, pt); pathDanger.moveTo(pt[0], pt[1]);
        project(w, h, 0.24f, -1f, pt); pathDanger.lineTo(pt[0], pt[1]);
        project(w, h, 0.24f, +1f, pt); pathDanger.lineTo(pt[0], pt[1]);
        project(w, h, 0.00f, +1f, pt); pathDanger.lineTo(pt[0], pt[1]);
        pathDanger.close();
        pFill.setColor(0x2EFA1E2E);
        c.drawPath(pathDanger, pFill);

        // 2) Alfombra muy sutil de trayectoria completa (efecto proyector Mercedes)
        pathDanger.reset();
        project(w, h, 0.24f, -1f, pt); pathDanger.moveTo(pt[0], pt[1]);
        for (int i = 3; i <= 10; i++) {
            project(w, h, i / 10f, -1f, pt); pathDanger.lineTo(pt[0], pt[1]);
        }
        for (int i = 10; i >= 3; i--) {
            project(w, h, i / 10f, +1f, pt); pathDanger.lineTo(pt[0], pt[1]);
        }
        project(w, h, 0.24f, +1f, pt); pathDanger.lineTo(pt[0], pt[1]);
        pathDanger.close();
        pFill.setColor((colFar & 0x00FFFFFF) | 0x14000000);
        c.drawPath(pathDanger, pFill);

        // 3) Guía central punteada (alineación rápida para cajones estrechos)
        pathC.reset();
        for (int i = 0; i <= 12; i++) {
            project(w, h, i / 12f, 0f, pt);
            if (i == 0) pathC.moveTo(pt[0], pt[1]); else pathC.lineTo(pt[0], pt[1]);
        }
        pCenter.setStrokeWidth(Math.max(1.8f, sw * 0.42f));
        if (cachedDashUnit != unit) {
            cachedDashUnit = unit;
            pCenter.setPathEffect(new DashPathEffect(new float[]{unit * 0.022f, unit * 0.022f}, 0));
        }
        c.drawPath(pathC, pCenter);

        // 4) Tramos izquierdo y derecho en 3 segmentos de color (Rojo -> Ámbar -> Cian/Plata)
        drawRailSegment(c, w, h, 0.00f, 0.24f, colRed, sw, shw);
        drawRailSegment(c, w, h, 0.26f, 0.56f, colAmber, sw, shw);
        drawRailSegment(c, w, h, 0.58f, 1.00f, colFar, sw, shw);

        // 5) Barras transversales de distancia estilo Mercedes (0,5 m roja completa, 1,0 m ámbar marcas, 2,0 m cierre)
        drawCrossBar(c, w, h, 0.24f, 1.0f, colRed, sw * 0.92f, shw * 0.92f, "0.5 m");
        drawCrossTicks(c, w, h, 0.56f, 0.28f, colAmber, sw * 0.85f, shw * 0.85f, "1.0 m");
        drawCrossTicks(c, w, h, 1.00f, 0.34f, colFar, sw * 0.80f, shw * 0.80f, "2.0 m");

        // 6) Curva proyectada fija de referencia exterior cuando se dobla el volante (doble línea Mercedes: fija + dinámica)
        if (Math.abs(steer) > 0.06f) {
            float saved = steer;
            steer = 0f;
            pLine.setStrokeWidth(Math.max(1.6f, sw * 0.38f));
            pLine.setColor(0x55FFFFFF);
            buildRail(w, h, 0.0f, 1.0f, -1f, pathL);
            buildRail(w, h, 0.0f, 1.0f, +1f, pathR);
            c.drawPath(pathL, pLine);
            c.drawPath(pathR, pLine);
            steer = saved;
        }
    }

    private void buildRail(float w, float h, float t0, float t1, float side, Path out) {
        out.reset();
        int steps = 10;
        for (int i = 0; i <= steps; i++) {
            float t = t0 + (t1 - t0) * (i / (float) steps);
            project(w, h, t, side, pt);
            if (i == 0) out.moveTo(pt[0], pt[1]); else out.lineTo(pt[0], pt[1]);
        }
    }

    private void drawRailSegment(Canvas c, float w, float h, float t0, float t1, int color, float sw, float shw) {
        buildRail(w, h, t0, t1, -1f, pathL);
        buildRail(w, h, t0, t1, +1f, pathR);
        pShadow.setStrokeWidth(shw);
        c.drawPath(pathL, pShadow);
        c.drawPath(pathR, pShadow);
        pLine.setStrokeWidth(sw);
        pLine.setColor(color);
        c.drawPath(pathL, pLine);
        c.drawPath(pathR, pLine);
    }

    private void drawCrossBar(Canvas c, float w, float h, float t, float span, int color, float sw, float shw, String label) {
        project(w, h, t, -span, pt);
        float x1 = pt[0], y1 = pt[1];
        project(w, h, t, +span, pt);
        float x2 = pt[0], y2 = pt[1];
        pShadow.setStrokeWidth(shw);
        c.drawLine(x1, y1, x2, y2, pShadow);
        pLine.setStrokeWidth(sw);
        pLine.setColor(color);
        c.drawLine(x1, y1, x2, y2, pLine);
        drawTag(c, w, h, x2, y2, label, color);
    }

    private void drawCrossTicks(Canvas c, float w, float h, float t, float inset, int color, float sw, float shw, String label) {
        project(w, h, t, -1f, pt); float lx1 = pt[0], ly1 = pt[1];
        project(w, h, t, -1f + inset * 2f, pt); float lx2 = pt[0], ly2 = pt[1];
        project(w, h, t, +1f, pt); float rx1 = pt[0], ry1 = pt[1];
        project(w, h, t, +1f - inset * 2f, pt); float rx2 = pt[0], ry2 = pt[1];
        pShadow.setStrokeWidth(shw);
        c.drawLine(lx1, ly1, lx2, ly2, pShadow);
        c.drawLine(rx1, ry1, rx2, ry2, pShadow);
        pLine.setStrokeWidth(sw);
        pLine.setColor(color);
        c.drawLine(lx1, ly1, lx2, ly2, pLine);
        c.drawLine(rx1, ry1, rx2, ry2, pLine);
        drawTag(c, w, h, rx1, ry1, label, color);
    }

    private void drawTag(Canvas c, float w, float h, float x, float y, String label, int color) {
        float ts = Math.max(12f, Math.min(w, h) * 0.028f);
        pTxt.setTextSize(ts);
        float tw = pTxt.measureText(label) + ts * 1.1f;
        float th = ts * 1.55f;
        float cx = Math.min(w - tw * 0.6f, x + tw * 0.65f);
        tagRect.set(cx - tw * 0.5f, y - th * 0.5f, cx + tw * 0.5f, y + th * 0.5f);
        c.drawRoundRect(tagRect, th * 0.4f, th * 0.4f, pTxtBg);
        pTxt.setColor(color);
        Paint.FontMetrics fm = pTxt.getFontMetrics();
        c.drawText(label, cx, y - (fm.ascent + fm.descent) * 0.5f, pTxt);
    }
}
