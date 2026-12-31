package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

/**
 * HUD premium estilo Mercedes-Benz MBUX / AMG PARKTRONIC calibrado para Kia Cerato Koup 2015 (ancho 1,78 m).
 *
 * Acabado OEM de lujo:
 *  - Bandas de trayectoria curvas con triple capa (sombra antirreflejo + halo luminoso MBUX + núcleo nítido)
 *    y animación fluida del ángulo de giro (interpolación suave 60 fps sin saltos bruscos).
 *  - Zonas progresivas de distancia: 0,5 m roja crítica (alfombra + barra doble), 1,0 m ámbar, 2,0 m cian/plata.
 *  - Panel lateral izquierdo «PARKTRONIC» estilo Mercedes-Benz: silueta superior del Cerato Koup con luces
 *    traseras LED rojas y 4 sectores de arcos segmentados en 5 niveles (amarillo -> naranja -> rojo pulsante)
 *    alimentados en vivo por ParktronicVision.
 *  - Cero alocaciones en onDraw (reutiliza Path, Paint y RectF). Compatible con Android 4.1+ (API 16).
 */
public class MercedesGuidesView extends View {

    private float topFrac = 0.38f;     // altura horizonte (0.20 .. 0.65)
    private float botW = 0.78f;        // ancho parachoques (0.45 .. 0.96)
    private float topW = 0.30f;        // perspectiva fondo (0.14 .. 0.58)
    private float yOff = 0.0f;         // ajuste vertical fino (-0.12 .. +0.12)
    private float targetSteer = 0.0f;  // curvatura objetivo (-1.0 .. +1.0)
    private float steer = 0.0f;        // curvatura animada suavemente
    private int style = 0;             // 0 = Mercedes MBUX (Cian), 1 = Mercedes AMG (Plata cristal)
    private boolean parktronicOn = true;

    // 4 sectores traseros Parktronic: 0=Izq-Ext, 1=Izq-Cen, 2=Der-Cen, 3=Der-Ext (0.0 .. 1.0)
    private final float[] radar = new float[4];
    private final float[] radarDraw = new float[4];

    private final Paint pShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCore = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCenter = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTxtBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pArc = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path pathL = new Path();
    private final Path pathR = new Path();
    private final Path pathC = new Path();
    private final Path pathPoly = new Path();
    private final Path carBody = new Path();
    private final Path carGlass = new Path();
    private final RectF tagRect = new RectF();
    private final RectF panelRect = new RectF();
    private final RectF arcRect = new RectF();
    private final float[] pt = new float[2];
    private float cachedDashUnit = -1f;

    public MercedesGuidesView(Context c) {
        super(c);
        initStroke(pShadow, 0xCC000000);
        initStroke(pGlow, 0x4428C8FF);
        initStroke(pLine, 0xFFFFFFFF);
        initStroke(pCore, 0xAAFFFFFF);

        pFill.setStyle(Paint.Style.FILL);

        pCenter.setStyle(Paint.Style.STROKE);
        pCenter.setStrokeCap(Paint.Cap.ROUND);
        pCenter.setColor(0x99FFFFFF);

        pTxtBg.setStyle(Paint.Style.FILL);
        pTxtBg.setColor(0xCC090D14);

        pTxt.setColor(0xFFF5F7FA);
        pTxt.setTextAlign(Paint.Align.CENTER);
        pTxt.setTypeface(Typeface.DEFAULT_BOLD);

        pArc.setStyle(Paint.Style.STROKE);
        pArc.setStrokeCap(Paint.Cap.BUTT);

        loadPrefs(c);
    }

    private static void initStroke(Paint p, int col) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(col);
    }

    public void loadPrefs(Context c) {
        SharedPreferences p = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        topFrac = clamp(p.getFloat("mc_top", 0.38f), 0.20f, 0.65f);
        botW = clamp(p.getFloat("mc_bot_w", 0.78f), 0.45f, 0.96f);
        topW = clamp(p.getFloat("mc_top_w", 0.30f), 0.14f, 0.58f);
        yOff = clamp(p.getFloat("mc_y_off", 0.0f), -0.12f, 0.12f);
        style = p.getInt("mc_style", 0);
        parktronicOn = p.getBoolean("mc_parktronic", true);
        invalidate();
    }

    public void savePrefs(Context c) {
        c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
            .putFloat("mc_top", topFrac)
            .putFloat("mc_bot_w", botW)
            .putFloat("mc_top_w", topW)
            .putFloat("mc_y_off", yOff)
            .putInt("mc_style", style)
            .putBoolean("mc_parktronic", parktronicOn)
            .apply();
    }

    public void resetDefaults(Context c) {
        topFrac = 0.38f; botW = 0.78f; topW = 0.30f; yOff = 0.0f;
        targetSteer = 0.0f; steer = 0.0f; style = 0; parktronicOn = true;
        savePrefs(c);
        invalidate();
    }

    public void setSteer(float v) {
        targetSteer = clamp(v, -1f, 1f);
        kickAnim();
    }

    public void setSteerImmediate(float v) {
        targetSteer = clamp(v, -1f, 1f);
        steer = targetSteer;
        invalidate();
    }

    public void setParktronicEnabled(boolean on) {
        parktronicOn = on;
        invalidate();
    }

    public boolean isParktronicEnabled() { return parktronicOn; }

    public void setRadarLevels(float l0, float l1, float l2, float l3) {
        radar[0] = clamp(l0, 0f, 1f);
        radar[1] = clamp(l1, 0f, 1f);
        radar[2] = clamp(l2, 0f, 1f);
        radar[3] = clamp(l3, 0f, 1f);
        invalidate();
    }

    private String canBadge = "";

    public void setCanBadge(String badge) {
        String next = badge != null ? badge : "";
        if (!next.equals(canBadge)) {
            canBadge = next;
            invalidate();
        }
    }

    public float getSteer() { return targetSteer; }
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

    private void kickAnim() {
        if (Build.VERSION.SDK_INT >= 16) postInvalidateOnAnimation();
        else postInvalidateDelayed(16);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    private void project(float w, float h, float t, float side, float[] out) {
        float yBot = h * (0.94f + yOff);
        float yTop = h * (topFrac + yOff);
        float tp = (float) Math.pow(t, 0.78);
        float y = yBot + (yTop - yBot) * tp;
        float halfW = (botW + (topW - botW) * tp) * w * 0.5f;
        float bend = steer * w * 0.26f * (t * t);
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
        boolean needAnim = false;

        // Interpolación fluida de la dirección (efecto Mercedes MBUX)
        float ds = targetSteer - steer;
        if (Math.abs(ds) > 0.004f) {
            steer += ds * 0.26f;
            needAnim = true;
        } else {
            steer = targetSteer;
        }

        // Suavizado fluido de las 4 barras Parktronic
        float maxRadar = 0f;
        for (int i = 0; i < 4; i++) {
            float dr = radar[i] - radarDraw[i];
            if (Math.abs(dr) > 0.008f) {
                radarDraw[i] += dr * 0.30f;
                needAnim = true;
            } else {
                radarDraw[i] = radar[i];
            }
            if (radarDraw[i] > maxRadar) maxRadar = radarDraw[i];
        }
        if (parktronicOn && maxRadar >= 0.78f) needAnim = true; // pulso suave en zona crítica roja

        float sw = Math.max(3.2f, unit * 0.011f);
        float glowW = sw * 2.15f;
        float shw = sw + Math.max(3.5f, unit * 0.009f);

        int colRed = 0xFFFF263B;
        int colAmber = 0xFFFFB224;
        int colFar = style == 0 ? 0xFF28C8FF : 0xFFE6EEF8;

        // 1) Alfombra translúcida de zona crítica roja (0,0 .. 0,5 m)
        pathPoly.reset();
        project(w, h, 0.00f, -1f, pt); pathPoly.moveTo(pt[0], pt[1]);
        project(w, h, 0.24f, -1f, pt); pathPoly.lineTo(pt[0], pt[1]);
        project(w, h, 0.24f, +1f, pt); pathPoly.lineTo(pt[0], pt[1]);
        project(w, h, 0.00f, +1f, pt); pathPoly.lineTo(pt[0], pt[1]);
        pathPoly.close();
        pFill.setColor(maxRadar >= 0.80f ? 0x44FF1E32 : 0x26FA1E2E);
        c.drawPath(pathPoly, pFill);

        // 2) Alfombra sutil de proyección completa
        pathPoly.reset();
        project(w, h, 0.24f, -1f, pt); pathPoly.moveTo(pt[0], pt[1]);
        for (int i = 3; i <= 10; i++) { project(w, h, i / 10f, -1f, pt); pathPoly.lineTo(pt[0], pt[1]); }
        for (int i = 10; i >= 3; i--) { project(w, h, i / 10f, +1f, pt); pathPoly.lineTo(pt[0], pt[1]); }
        project(w, h, 0.24f, +1f, pt); pathPoly.lineTo(pt[0], pt[1]);
        pathPoly.close();
        pFill.setColor((colFar & 0x00FFFFFF) | 0x12000000);
        c.drawPath(pathPoly, pFill);

        // 3) Guía central punteada de precisión
        pathC.reset();
        for (int i = 0; i <= 12; i++) {
            project(w, h, i / 12f, 0f, pt);
            if (i == 0) pathC.moveTo(pt[0], pt[1]); else pathC.lineTo(pt[0], pt[1]);
        }
        pCenter.setStrokeWidth(Math.max(1.8f, sw * 0.36f));
        if (cachedDashUnit != unit) {
            cachedDashUnit = unit;
            pCenter.setPathEffect(new DashPathEffect(new float[]{unit * 0.020f, unit * 0.020f}, 0));
        }
        c.drawPath(pathC, pCenter);

        // 4) Líneas rectas fijas fantasma (doble línea Mercedes cuando se gira el volante)
        if (Math.abs(steer) > 0.05f) {
            float saved = steer;
            steer = 0f;
            pLine.setStrokeWidth(Math.max(1.6f, sw * 0.34f));
            pLine.setColor(0x4CFFFFFF);
            buildRail(w, h, 0.0f, 1.0f, -1f, pathL);
            buildRail(w, h, 0.0f, 1.0f, +1f, pathR);
            c.drawPath(pathL, pLine);
            c.drawPath(pathR, pLine);
            steer = saved;
        }

        // 5) Rieles luminosos MBUX en 3 zonas con adelgazamiento por perspectiva
        drawRailSegment(c, w, h, 0.00f, 0.24f, colRed, sw * 1.08f, glowW * 1.05f, shw * 1.05f);
        drawRailSegment(c, w, h, 0.26f, 0.56f, colAmber, sw * 0.94f, glowW * 0.92f, shw * 0.92f);
        drawRailSegment(c, w, h, 0.58f, 1.00f, colFar, sw * 0.80f, glowW * 0.80f, shw * 0.80f);

        // 6) Marcas transversales de distancia con cápsulas oscuras con borde cromado
        drawCrossBar(c, w, h, 0.24f, 1.0f, colRed, sw * 0.92f, glowW * 0.9f, shw * 0.92f, "0.5 m");
        drawCrossTicks(c, w, h, 0.56f, 0.28f, colAmber, sw * 0.82f, glowW * 0.8f, shw * 0.82f, "1.0 m");
        drawCrossTicks(c, w, h, 1.00f, 0.34f, colFar, sw * 0.74f, glowW * 0.7f, shw * 0.74f, "2.0 m");

        // 7) Arcos de alerta activa sobre el parachoques (estilo MBUX cuando un sector detecta obstáculo cercano)
        if (parktronicOn && maxRadar >= 0.45f) {
            drawGroundSectorAlerts(c, w, h, sw);
        }

        // 8) Panel lateral izquierdo Mercedes-Benz PARKTRONIC (auto vista superior + 4 arcos segmentados)
        if (parktronicOn && w >= h * 1.15f) {
            drawParktronicHud(c, w, h, unit, maxRadar);
        }

        // 9) Cápsula inferior central con ángulo de volante en vivo desde Bus CAN Kia (0x2B0 / MDPS)
        if (canBadge.length() > 0) {
            float ts = Math.max(11f, unit * 0.024f);
            pTxt.setTextSize(ts);
            float tw = pTxt.measureText(canBadge) + ts * 1.6f;
            float th = ts * 1.75f;
            float bx = (w - tw) * 0.5f;
            float by = h - th - Math.max(10f, unit * 0.024f);
            tagRect.set(bx, by, bx + tw, by + th);
            c.drawRoundRect(tagRect, th * 0.45f, th * 0.45f, pTxtBg);
            pLine.setStrokeWidth(Math.max(1.5f, unit * 0.0032f));
            pLine.setColor(0xDD34D399);
            c.drawRoundRect(tagRect, th * 0.45f, th * 0.45f, pLine);
            pTxt.setColor(0xFF86EFAC);
            c.drawText(canBadge, tagRect.centerX(), tagRect.centerY() + ts * 0.36f, pTxt);
        }

        if (needAnim) kickAnim();
    }

    private void drawGroundSectorAlerts(Canvas c, float w, float h, float sw) {
        for (int i = 0; i < 4; i++) {
            float lv = radarDraw[i];
            if (lv < 0.45f) continue;
            float s0 = -1.0f + i * 0.5f + 0.04f;
            float s1 = -1.0f + (i + 1) * 0.5f - 0.04f;
            int col = sectorColor(lv);
            project(w, h, 0.05f, s0, pt); float x0 = pt[0], y0 = pt[1];
            project(w, h, 0.05f, s1, pt); float x1 = pt[0], y1 = pt[1];
            pGlow.setColor((col & 0x00FFFFFF) | 0x66000000);
            pGlow.setStrokeWidth(sw * 3.0f);
            c.drawLine(x0, y0, x1, y1, pGlow);
            pLine.setColor(col);
            pLine.setStrokeWidth(sw * 1.25f);
            c.drawLine(x0, y0, x1, y1, pLine);
        }
    }

    private void drawParktronicHud(Canvas c, float w, float h, float unit, float maxRadar) {
        float pw = Math.max(unit * 0.25f, Math.min(w * 0.165f, unit * 0.30f));
        float ph = unit * 0.56f;
        float px = unit * 0.028f;
        float py = (h - ph) * 0.48f;
        float rad = unit * 0.028f;

        panelRect.set(px, py, px + pw, py + ph);
        // Fondo vidrio oscuro obsidiana
        pFill.setColor(0xD4080B12);
        c.drawRoundRect(panelRect, rad, rad, pFill);

        // Borde metálico cromado (o rojo pulsante en alerta crítica)
        float pulse = maxRadar >= 0.80f ? (0.55f + 0.45f * (float) Math.sin(SystemClock.uptimeMillis() * 0.015)) : 1f;
        int borderCol = maxRadar >= 0.80f
            ? ((((int) (0xCC * pulse)) << 24) | 0xFF263B)
            : maxRadar >= 0.55f ? 0x99FFB224 : 0x3DFFFFFF;
        pLine.setStrokeWidth(Math.max(1.5f, unit * 0.003f));
        pLine.setColor(borderCol);
        c.drawRoundRect(panelRect, rad, rad, pLine);

        float cx = px + pw * 0.5f;

        // Encabezado PARKTRONIC estilo MBUX
        pTxt.setColor(0xFFE9EEF7);
        pTxt.setTextSize(Math.max(10f, pw * 0.105f));
        c.drawText("PARKTRONIC", cx, py + ph * 0.095f, pTxt);
        pTxt.setColor(0xFF7D93B2);
        pTxt.setTextSize(Math.max(8f, pw * 0.072f));
        c.drawText("ÓPTICO · KOUP", cx, py + ph * 0.148f, pTxt);

        // Silueta superior elegante del Kia Cerato Koup
        float carW = pw * 0.46f;
        float carH = ph * 0.36f;
        float carTop = py + ph * 0.185f;
        float carBot = carTop + carH;
        drawCarSilhouette(c, cx, carTop, carW, carH);

        // 4 sectores traseros de arcos segmentados estilo Mercedes-Benz (5 barras concéntricas por sector)
        float originY = carBot - carH * 0.06f;
        float baseR = carW * 0.50f;
        float stepR = ph * 0.036f;
        float arcStroke = Math.max(2.6f, stepR * 0.56f);
        pArc.setStrokeWidth(arcStroke);

        // Ángulos Android Canvas (90° = directo hacia abajo detrás del parachoques)
        // 4 sectores de izquierda (142°) a derecha (38°): 26° por sector con separación limpia
        final float[] startAng = {118f, 92f, 66f, 40f};
        final float sweepAng = 22f;

        for (int sec = 0; sec < 4; sec++) {
            float lv = radarDraw[sec];
            int activeBars = levelToBars(lv); // 0..5 (5 = muy cerca, 1 = lejos)
            for (int ring = 0; ring < 5; ring++) {
                // ring 0 = más cercano al parachoques (rojo), ring 4 = más lejano (amarillo)
                float r = baseR + ring * stepR;
                arcRect.set(cx - r, originY - r, cx + r, originY + r);
                // Se encienden de afuera hacia adentro (como Mercedes Parktronic real: primero lejos, luego hasta rojo pegado al auto)
                int thresholdFromOuter = 5 - ring; // ring 4 -> 1 barra, ring 0 -> 5 barras
                boolean lit = activeBars >= thresholdFromOuter;
                if (lit) {
                    int col = ring <= 1 ? 0xFFFF263B : ring == 2 ? 0xFFFF8A1E : 0xFFFFD23F;
                    if (ring <= 1 && maxRadar >= 0.80f) {
                        int a = (int) (175 + 80 * pulse);
                        col = (a << 24) | (col & 0x00FFFFFF);
                    }
                    pArc.setColor(col);
                } else {
                    pArc.setColor(0x22DCE6F7);
                }
                c.drawArc(arcRect, startAng[sec], sweepAng, false, pArc);
            }
        }

        // Cápsula inferior de estado de proximidad
        String stLabel;
        int stBg, stTxt;
        if (maxRadar >= 0.82f) {
            stLabel = "¡ALTO! < 0.5 m";
            stBg = 0xCCFF263B; stTxt = 0xFFFFFFFF;
        } else if (maxRadar >= 0.60f) {
            stLabel = "CERCA ~0.9 m";
            stBg = 0xCCFF8A1E; stTxt = 0xFF0A0D14;
        } else if (maxRadar >= 0.36f) {
            stLabel = "ATENCIÓN ~1.5 m";
            stBg = 0xBBFFD23F; stTxt = 0xFF0A0D14;
        } else {
            stLabel = "DESPEJADO";
            stBg = 0x2634D399; stTxt = 0xFF86EFAC;
        }
        float pillH = ph * 0.115f;
        tagRect.set(px + pw * 0.08f, py + ph - pillH - ph * 0.045f, px + pw * 0.92f, py + ph - ph * 0.045f);
        pFill.setColor(stBg);
        c.drawRoundRect(tagRect, pillH * 0.45f, pillH * 0.45f, pFill);
        pTxt.setColor(stTxt);
        pTxt.setTextSize(Math.max(9.5f, pw * 0.088f));
        c.drawText(stLabel, cx, tagRect.centerY() + pTxt.getTextSize() * 0.35f, pTxt);
    }

    private void drawCarSilhouette(Canvas c, float cx, float top, float cw, float ch) {
        float hw = cw * 0.5f;
        float bot = top + ch;

        // Carrocería plateada estilizada Cerato Koup
        carBody.reset();
        carBody.moveTo(cx - hw * 0.68f, top);
        carBody.quadTo(cx, top - ch * 0.05f, cx + hw * 0.68f, top);
        carBody.quadTo(cx + hw * 1.02f, top + ch * 0.10f, cx + hw, top + ch * 0.28f);
        carBody.lineTo(cx + hw * 0.96f, bot - ch * 0.14f);
        carBody.quadTo(cx + hw * 0.94f, bot, cx + hw * 0.64f, bot);
        carBody.lineTo(cx - hw * 0.64f, bot);
        carBody.quadTo(cx - hw * 0.94f, bot, cx - hw * 0.96f, bot - ch * 0.14f);
        carBody.lineTo(cx - hw, top + ch * 0.28f);
        carBody.quadTo(cx - hw * 1.02f, top + ch * 0.10f, cx - hw * 0.68f, top);
        carBody.close();

        pFill.setColor(0xFFC5CEDD);
        c.drawPath(carBody, pFill);
        pLine.setColor(0x88FFFFFF);
        pLine.setStrokeWidth(Math.max(1.2f, cw * 0.025f));
        c.drawPath(carBody, pLine);

        // Espejos laterales
        float my = top + ch * 0.30f;
        pFill.setColor(0xFFD6DFEC);
        tagRect.set(cx - hw * 1.18f, my, cx - hw * 0.95f, my + ch * 0.07f);
        c.drawRoundRect(tagRect, 3f, 3f, pFill);
        tagRect.set(cx + hw * 0.95f, my, cx + hw * 1.18f, my + ch * 0.07f);
        c.drawRoundRect(tagRect, 3f, 3f, pFill);

        // Parabrisas + techo panorámico oscuro + luneta trasera
        carGlass.reset();
        carGlass.moveTo(cx - hw * 0.66f, top + ch * 0.28f);
        carGlass.lineTo(cx + hw * 0.66f, top + ch * 0.28f);
        carGlass.lineTo(cx + hw * 0.56f, bot - ch * 0.18f);
        carGlass.lineTo(cx - hw * 0.56f, bot - ch * 0.18f);
        carGlass.close();
        pFill.setColor(0xFF151C28);
        c.drawPath(carGlass, pFill);

        // Focos traseros LED rojo Kia Koup
        pLine.setColor(0xFFE3262F);
        pLine.setStrokeWidth(Math.max(2.2f, ch * 0.032f));
        c.drawLine(cx - hw * 0.78f, bot - ch * 0.03f, cx - hw * 0.34f, bot - ch * 0.03f, pLine);
        c.drawLine(cx + hw * 0.34f, bot - ch * 0.03f, cx + hw * 0.78f, bot - ch * 0.03f, pLine);
    }

    private static int levelToBars(float lv) {
        if (lv >= 0.84f) return 5;
        if (lv >= 0.68f) return 4;
        if (lv >= 0.52f) return 3;
        if (lv >= 0.36f) return 2;
        if (lv >= 0.24f) return 1;
        return 0;
    }

    private static int sectorColor(float lv) {
        if (lv >= 0.80f) return 0xFFFF263B;
        if (lv >= 0.58f) return 0xFFFF8A1E;
        return 0xFFFFD23F;
    }

    private void buildRail(float w, float h, float t0, float t1, float side, Path out) {
        out.reset();
        int steps = 12;
        for (int i = 0; i <= steps; i++) {
            float t = t0 + (t1 - t0) * (i / (float) steps);
            project(w, h, t, side, pt);
            if (i == 0) out.moveTo(pt[0], pt[1]); else out.lineTo(pt[0], pt[1]);
        }
    }

    private void drawRailSegment(Canvas c, float w, float h, float t0, float t1, int color, float sw, float glowW, float shw) {
        buildRail(w, h, t0, t1, -1f, pathL);
        buildRail(w, h, t0, t1, +1f, pathR);
        // 1) Halo luminoso exterior MBUX
        pGlow.setStrokeWidth(glowW);
        pGlow.setColor((color & 0x00FFFFFF) | 0x3E000000);
        c.drawPath(pathL, pGlow);
        c.drawPath(pathR, pGlow);
        // 2) Sombra antirreflejo
        pShadow.setStrokeWidth(shw);
        c.drawPath(pathL, pShadow);
        c.drawPath(pathR, pShadow);
        // 3) Núcleo de color saturado
        pLine.setStrokeWidth(sw);
        pLine.setColor(color);
        c.drawPath(pathL, pLine);
        c.drawPath(pathR, pLine);
        // 4) Brillo especular fino en el centro (acabado cristal OEM)
        pCore.setStrokeWidth(Math.max(1.2f, sw * 0.24f));
        pCore.setColor(0x66FFFFFF);
        c.drawPath(pathL, pCore);
        c.drawPath(pathR, pCore);
    }

    private void drawCrossBar(Canvas c, float w, float h, float t, float span, int color, float sw, float glowW, float shw, String label) {
        project(w, h, t, -span, pt);
        float x1 = pt[0], y1 = pt[1];
        project(w, h, t, +span, pt);
        float x2 = pt[0], y2 = pt[1];
        pGlow.setStrokeWidth(glowW);
        pGlow.setColor((color & 0x00FFFFFF) | 0x38000000);
        c.drawLine(x1, y1, x2, y2, pGlow);
        pShadow.setStrokeWidth(shw);
        c.drawLine(x1, y1, x2, y2, pShadow);
        pLine.setStrokeWidth(sw);
        pLine.setColor(color);
        c.drawLine(x1, y1, x2, y2, pLine);
        drawTag(c, w, h, x2, y2, label, color);
    }

    private void drawCrossTicks(Canvas c, float w, float h, float t, float inset, int color, float sw, float glowW, float shw, String label) {
        project(w, h, t, -1f, pt); float lx1 = pt[0], ly1 = pt[1];
        project(w, h, t, -1f + inset, pt); float lx2 = pt[0], ly2 = pt[1];
        project(w, h, t, 1f - inset, pt); float rx1 = pt[0], ry1 = pt[1];
        project(w, h, t, 1f, pt); float rx2 = pt[0], ry2 = pt[1];
        pGlow.setStrokeWidth(glowW);
        pGlow.setColor((color & 0x00FFFFFF) | 0x32000000);
        c.drawLine(lx1, ly1, lx2, ly2, pGlow);
        c.drawLine(rx1, ry1, rx2, ry2, pGlow);
        pShadow.setStrokeWidth(shw);
        c.drawLine(lx1, ly1, lx2, ly2, pShadow);
        c.drawLine(rx1, ry1, rx2, ry2, pShadow);
        pLine.setStrokeWidth(sw);
        pLine.setColor(color);
        c.drawLine(lx1, ly1, lx2, ly2, pLine);
        c.drawLine(rx1, ry1, rx2, ry2, pLine);
        drawTag(c, w, h, rx2, ry2, label, color);
    }

    private void drawTag(Canvas c, float w, float h, float anchorX, float anchorY, String text, int accent) {
        float unit = Math.min(w, h);
        float ts = Math.max(11f, unit * 0.025f);
        pTxt.setTextSize(ts);
        pTxt.setColor(0xFFF5F7FA);
        float tw = pTxt.measureText(text) + ts * 1.15f;
        float th = ts * 1.62f;
        float rx = Math.min(w - tw - 8f, anchorX + ts * 0.55f);
        float ry = anchorY - th * 0.5f;
        tagRect.set(rx, ry, rx + tw, ry + th);
        c.drawRoundRect(tagRect, th * 0.34f, th * 0.34f, pTxtBg);
        pLine.setStrokeWidth(Math.max(1.4f, unit * 0.003f));
        pLine.setColor((accent & 0x00FFFFFF) | 0xCC000000);
        c.drawRoundRect(tagRect, th * 0.34f, th * 0.34f, pLine);
        c.drawText(text, tagRect.centerX(), tagRect.centerY() + ts * 0.36f, pTxt);
    }
}
