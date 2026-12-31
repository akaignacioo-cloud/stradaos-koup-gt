package com.stradaos.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Superposición flotante transparente de guías estilo Mercedes-Benz encima de la app de cámara de fábrica de la radio.
 *
 * Usa el permiso SYSTEM_ALERT_WINDOW (ya declarado por StradaOS):
 *  - Capa 1 (no bloquea toques): MercedesGuidesView a pantalla completa encima de la imagen de la cámara.
 *  - Capa 2 (barra compacta arriba a la derecha): botones rápidos Izq / Recto / Der / Estilo / Cerrar.
 *
 * Nota técnica honesta: funciona sobre apps Android de cámara/AVIN. Si la radio corta Android por hardware (MCU)
 * al poner reversa, ninguna app Android puede dibujar sobre esa señal de hardware.
 */
final class MercedesOverlay {
    private MercedesOverlay() { }

    private static WindowManager wm;
    private static MercedesGuidesView guidesView;
    private static View controlsView;

    static boolean isShowing() { return guidesView != null; }

    static boolean canOverlay(Context ctx) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return Settings.canDrawOverlays(ctx);
    }

    static void requestPermission(Context ctx) {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            Toast.makeText(ctx, "Activa «Mostrar sobre otras apps» para StradaOS Koup GT y vuelve atrás", Toast.LENGTH_LONG).show();
        } catch (Throwable e) {
            Toast.makeText(ctx, "Activa «Mostrar sobre otras apps» en Ajustes de Android", Toast.LENGTH_LONG).show();
        }
    }

    static boolean show(final Context ctx) {
        if (!canOverlay(ctx)) {
            requestPermission(ctx);
            return false;
        }
        hide();
        final Context app = ctx.getApplicationContext();
        wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return false;

        int type = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        try {
            // Capa 1: Guías Mercedes a pantalla completa (totalmente passthrough para toques)
            guidesView = new MercedesGuidesView(app);
            guidesView.setParktronicEnabled(false);
            WindowManager.LayoutParams glp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            wm.addView(guidesView, glp);

            // Capa 2: Barra compacta táctil arriba a la derecha (Izq / Recto / Der / Estilo / X)
            float d = app.getResources().getDisplayMetrics().density;
            LinearLayout bar = new LinearLayout(app);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xCC0D1017);
            bg.setCornerRadius(14 * d);
            bg.setStroke(Math.max(1, (int) d), 0x66E3262F);
            bar.setBackground(bg);
            int p = (int) (6 * d);
            bar.setPadding(p, p, p, p);

            bar.addView(miniBtn(app, d, "↶", 0x33FFFFFF, new View.OnClickListener() {
                public void onClick(View v) { if (guidesView != null) guidesView.setSteer(guidesView.getSteer() - 0.35f); }
            }));
            bar.addView(miniBtn(app, d, "↑", 0x33FFFFFF, new View.OnClickListener() {
                public void onClick(View v) { if (guidesView != null) guidesView.setSteer(0f); }
            }));
            bar.addView(miniBtn(app, d, "↷", 0x33FFFFFF, new View.OnClickListener() {
                public void onClick(View v) { if (guidesView != null) guidesView.setSteer(guidesView.getSteer() + 0.35f); }
            }));
            bar.addView(miniBtn(app, d, "MB", 0x4428C8FF, new View.OnClickListener() {
                public void onClick(View v) {
                    if (guidesView != null) { guidesView.toggleStyle(); guidesView.savePrefs(app); }
                }
            }));
            bar.addView(miniBtn(app, d, "✕", 0xDDE3262F, new View.OnClickListener() {
                public void onClick(View v) { hide(); }
            }));

            WindowManager.LayoutParams clp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            clp.gravity = Gravity.TOP | Gravity.RIGHT;
            clp.x = (int) (14 * d);
            clp.y = (int) (14 * d);
            controlsView = bar;
            wm.addView(controlsView, clp);
            return true;
        } catch (Throwable e) {
            hide();
            Toast.makeText(ctx, "No se pudo activar la capa flotante de guías", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    static void hide() {
        if (wm != null) {
            if (guidesView != null) { try { wm.removeView(guidesView); } catch (Throwable ignored) { } }
            if (controlsView != null) { try { wm.removeView(controlsView); } catch (Throwable ignored) { } }
        }
        guidesView = null;
        controlsView = null;
    }

    private static TextView miniBtn(Context c, float d, String txt, int bgCol, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(txt);
        t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * d);
        t.setGravity(Gravity.CENTER);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgCol);
        gd.setCornerRadius(9 * d);
        t.setBackground(gd);
        int h = (int) (34 * d), w = (int) (38 * d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = (int) (4 * d);
        t.setLayoutParams(lp);
        t.setOnClickListener(l);
        return t;
    }
}
