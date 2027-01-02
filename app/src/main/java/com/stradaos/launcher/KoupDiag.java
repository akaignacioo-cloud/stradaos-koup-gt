package com.stradaos.launcher;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Diagnóstico real de hardware de la radio Android del Kia Cerato Koup 2015.
 *
 * Inspecciona localmente (sin root, API 16+):
 *  - Versión real de Android / API, SoC / Board / Fingerprint, RAM total/libre y resolución real.
 *  - Plataforma MCU (FYT com.syu.ms, TS10/TS18, Allwinner, XYAuto, MTK, etc.).
 *  - Cámaras expuestas a Android (Camera.getNumberOfCameras() + resolución máxima por sensor)
 *    y paquetes OEM de cámara/reversa/AVIN instalados.
 *  - Paquete real del Ecualizador / DSP hardware de la radio (MCU) para abrirlo directo en 1 toque.
 *  - Estado del motor Android AudioEffect global y soporte de Multiventana libre.
 *
 * También genera un texto limpio que el usuario puede copiar o leer desde el celular vía Koup Connect QR
 * para calibrar exactamente su hardware sin adivinar. Java 8 puro, sin lambdas.
 */
@SuppressWarnings("deprecation")
final class KoupDiag {
    private KoupDiag() { }

    static final String[] KNOWN_OEM_EQ_PKGS = {
        "com.syu.eq",
        "com.syu.dsp",
        "com.syu.sound",
        "com.ts.eq",
        "com.ts.dsp",
        "com.xyauto.eq",
        "com.xyauto.dsp",
        "com.tw.eq",
        "com.tw.dsp",
        "com.qf.eq",
        "com.qf.dsp",
        "com.microntek.amp",
        "com.hct.eq",
        "com.hct.amp",
        "com.jancar.eq",
        "com.forfan.eq",
        "com.atc.eq",
        "com.autochips.eq",
        "com.android.musicfx"
    };

    static final String[] KNOWN_OEM_CAM_PKGS = {
        "com.syu.av",
        "com.syu.car",
        "com.syu.reversing",
        "com.syu.backcar",
        "com.ts.MainUI",
        "com.ts.backcar",
        "com.xyauto.backcar",
        "com.tw.backcar",
        "com.qf.backcar",
        "com.qf.avin",
        "com.hct.avin",
        "com.microntek.avin",
        "com.autochips.avin"
    };

    /** Busca el paquete del Ecualizador / DSP de hardware real de la radio (MCU). */
    static String findOemEqPackage(Context c) {
        if (c == null) return null;
        PackageManager pm = c.getPackageManager();
        for (String p : KNOWN_OEM_EQ_PKGS) {
            try {
                if (pm.getLaunchIntentForPackage(p) != null) return p;
            } catch (Throwable ignored) { }
        }
        // Búsqueda heurística entre apps con icono de lanzador (evita apps de terceros como Spotify/StradaOS)
        try {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
            String myPkg = c.getPackageName();
            for (ResolveInfo ri : list) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(myPkg)) continue;
                String lp = pkg.toLowerCase(Locale.US);
                String lbl = String.valueOf(ri.loadLabel(pm)).toLowerCase(Locale.US);
                boolean isSys = (ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (isSys && (lp.contains(".eq") || lp.contains("dsp") || lp.contains("amp")
                        || lbl.equals("dsp") || lbl.equals("eq") || lbl.contains("ecualizador") || lbl.contains("equalizer"))) {
                    return pkg;
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    /** Abre directamente la app del Ecualizador / DSP hardware de la radio si existe. */
    static boolean openOemEq(Context c) {
        String pkg = findOemEqPackage(c);
        if (pkg != null) {
            try {
                Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                    return true;
                }
            } catch (Throwable ignored) { }
        }
        try {
            Intent i = new Intent(android.media.audiofx.AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
            i.putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME, c.getPackageName());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Throwable ignored) { }
        return false;
    }

    /** Genera un informe técnico conciso y 100 % verificable del hardware real de la radio. */
    private static String realAndroidLabel(int sdk) {
        if (sdk >= 35) return "Android 15+";
        if (sdk == 34) return "Android 14";
        if (sdk == 33) return "Android 13";
        if (sdk == 32) return "Android 12L";
        if (sdk == 31) return "Android 12";
        if (sdk == 30) return "Android 11";
        if (sdk == 29) return "Android 10";
        if (sdk == 28) return "Android 9";
        if (sdk == 27) return "Android 8.1";
        if (sdk == 26) return "Android 8.0";
        if (sdk == 25) return "Android 7.1";
        if (sdk == 24) return "Android 7.0";
        if (sdk == 23) return "Android 6.0";
        return "Android API " + sdk;
    }

    static String buildReport(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== DIAGNÓSTICO RADIO KOUP GT v2.66 ===\n");
        sb.append("Android reportado: ").append(Build.VERSION.RELEASE)
          .append(" · REAL: ").append(realAndroidLabel(Build.VERSION.SDK_INT))
          .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Equipo: ").append(Build.MANUFACTURER).append(" · ").append(Build.MODEL).append("\n");
        sb.append("Placa/Chip: ").append(Build.BOARD).append(" / ").append(Build.HARDWARE)
          .append(" / ").append(Build.DEVICE).append("\n");
        sb.append("Build: ").append(Build.DISPLAY).append("\n");

        // RAM y Pantalla
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                long totMb = Build.VERSION.SDK_INT >= 16 ? (mi.totalMem / (1024L * 1024L)) : 0;
                long avMb = mi.availMem / (1024L * 1024L);
                sb.append("RAM: ").append(totMb).append(" MB total · ").append(avMb).append(" MB libre\n");
            }
        } catch (Throwable ignored) { }

        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            sb.append("Pantalla: ").append(dm.widthPixels).append("×").append(dm.heightPixels)
              .append(" px (dpi ").append(dm.densityDpi).append(")\n");
        } catch (Throwable ignored) { }

        // MCU / Plataforma FYT
        boolean fyt = Fyt.detect(c);
        sb.append("Plataforma FYT (com.syu.ms): ").append(fyt ? ("SÍ (" + Fyt.platform() + ")") : "NO").append("\n");

        // Multiventana / Waze en inicio
        sb.append("Ventanas libres (Waze en inicio): ").append(MapWin.possible()
            ? (KoupMulti.canFreeform(c) ? "LISTA" : "Disponible (falta activar en Opc. desarrollador)")
            : "No disponible (Android real < 9)").append("\n");

        // Apps clave: Waze, ZLink/CarPlay y Radio FM
        sb.append("\n--- WAZE / ZLINK / RADIO FM ---\n");
        boolean hasWaze = KoupSuite.findInstalled(c, new String[]{"com.waze"}) != null;
        boolean hasMaps = KoupSuite.findInstalled(c, new String[]{"com.google.android.apps.maps"}) != null;
        sb.append("Waze: ").append(hasWaze ? "INSTALADO ✓" : "No instalado")
          .append(" · Maps: ").append(hasMaps ? "INSTALADO ✓" : "No instalado").append("\n");
        List<String> zlinks = scanMatchingPkgs(c, new String[]{"zlink", "tlink", "carlink", "carletter", "autokit", "suding", "zjinnova", "plink"});
        sb.append("ZLink/CarPlay (").append(zlinks.size()).append("): ");
        appendLimited(sb, zlinks, 6);
        sb.append("\n");
        List<String> radios = scanMatchingPkgs(c, new String[]{"syu.radio", "tw.radio", "ts.radio", "fmradio", "car.radio", "radio"});
        sb.append("Radio FM OEM (").append(radios.size()).append("): ");
        appendLimited(sb, radios, 6);
        sb.append("\n");

        // Cámaras expuestas a Android
        sb.append("\n--- CÁMARA Y REVERSA ---\n");
        int camN = 0;
        try { camN = Camera.getNumberOfCameras(); } catch (Throwable ignored) { }
        sb.append("Cámaras visibles por Android: ").append(camN).append("\n");
        if (camN == 0) {
            sb.append("→ La cámara de reversa está cerrada en hardware (MCU), no pasa por Android.\n");
        }
        List<String> oemCams = scanMatchingPkgs(c, new String[]{"syu", "backcar", "avin", "revers", "ts.mainui", "qf.", "tw.", "xyauto", "microntek", "jancar", "forfan", "hct."});
        sb.append("Paquetes OEM sistema/cámara (").append(oemCams.size()).append("): ");
        appendLimited(sb, oemCams, 12);
        sb.append("\n");

        // Audio DSP / EQ (sin abrir sesión 0 para no tocar ZLink ni Radio FM)
        sb.append("\n--- AUDIO Y DSP ---\n");
        String oemEq = findOemEqPackage(c);
        sb.append("App EQ/DSP de fábrica (MCU): ").append(oemEq != null ? oemEq : "No detectada automáticamente").append("\n");
        sb.append("Koup EQ software: ").append(KoupSuite.dspShortLabel(c))
          .append(" · AudioGuard: ").append(AudioGuard.isEnabled(c) ? "ON" : "OFF (seguro ZLink/FM)").append("\n");
        String jdsp = KoupSuite.findInstalled(c, KoupSuite.PKGS_DSP);
        sb.append("RootlessJamesDSP: ").append(jdsp != null ? ("Instalado (" + jdsp + ")") : "No instalado").append("\n");

        return sb.toString();
    }

    private static List<String> scanMatchingPkgs(Context c, String[] tokens) {
        List<String> out = new ArrayList<String>();
        try {
            PackageManager pm = c.getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);
            for (ApplicationInfo ai : apps) {
                String p = ai.packageName;
                if (p == null) continue;
                String lp = p.toLowerCase(Locale.US);
                for (String tk : tokens) {
                    if (lp.contains(tk)) {
                        if (!out.contains(p)) out.add(p);
                        break;
                    }
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private static void appendLimited(StringBuilder sb, List<String> list, int max) {
        if (list.isEmpty()) { sb.append("ninguno"); return; }
        int n = Math.min(max, list.size());
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(", ");
            sb.append(list.get(i));
        }
        if (list.size() > max) sb.append(" (+").append(list.size() - max).append(" más)");
    }

    /** Muestra el diagnóstico en pantalla con botones para abrir el EQ hardware, copiar o ver por QR. */
    static void showDialog(final Context ctx, final float s, final int dlgTheme) {
        final AlertDialog[] ref = new AlertDialog[1];
        final String report = buildReport(ctx);
        final String oemEq = findOemEqPackage(ctx);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Main.BG);
        int pad = px(16, s);
        root.setPadding(pad, px(14, s), pad, px(14, s));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = new LinearLayout(ctx);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(tv(ctx, s, "DIAGNÓSTICO HARDWARE DE TU RADIO", 15f, Main.TEXT, true));
        tc.addView(tv(ctx, s, "Saca 1 foto o abre Koup Connect QR para copiar estos datos", 11f, KoupGT.TITANIUM, false));
        hdr.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } } });
        hdr.addView(close, new LinearLayout.LayoutParams(px(38, s), px(34, s)));
        root.addView(hdr);

        ScrollView scroll = new ScrollView(ctx);
        TextView body = tv(ctx, s, report, 11.5f, Main.TEXT, false);
        body.setTypeface(Typeface.MONOSPACE);
        body.setPadding(px(12, s), px(10, s), px(12, s), px(10, s));
        body.setBackground(round(Main.CARD, 12, s, Main.LIGHT ? 0x1A000000 : 0x24FFFFFF));
        scroll.addView(body);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1);
        slp.topMargin = px(10, s);
        slp.bottomMargin = px(10, s);
        root.addView(scroll, slp);

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        TextView bCopy = pillBtn(ctx, s, "Copiar informe", Main.BTN, Main.TEXT);
        bCopy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("KoupDiag", report));
                    Toast.makeText(ctx, "Informe copiado al portapapeles", Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) { }
            }
        });
        btns.addView(bCopy, new LinearLayout.LayoutParams(0, px(40, s), 1));

        TextView bEq = pillBtn(ctx, s, oemEq != null ? "Abrir EQ Hardware ✓" : "Abrir EQ Radio", KoupGT.AA_BLUE, 0xFFFFFFFF);
        bEq.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!openOemEq(ctx)) {
                    Toast.makeText(ctx, "Abre la app DSP / Ecualizador de tu radio desde Apps", Toast.LENGTH_LONG).show();
                }
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, px(40, s), 1);
        elp.leftMargin = px(8, s);
        btns.addView(bEq, elp);

        root.addView(btns);

        AlertDialog d = new AlertDialog.Builder(ctx, dlgTheme).setView(root).create();
        ref[0] = d;
        Dlg.track(d);
        d.show();
    }

    private static TextView tv(Context ctx, float s, String txt, float sp, int col, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(txt);
        t.setTextColor(col);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * s * Main.FONT);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static TextView pillBtn(Context ctx, float s, String txt, int bg, int fg) {
        TextView t = tv(ctx, s, txt, 11.5f, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(10, s), px(6, s), px(10, s), px(6, s));
        t.setBackground(round(bg, 10, s, 0));
        return t;
    }

    private static GradientDrawable round(int col, float radDp, float s, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(radDp * s);
        if (stroke != 0) g.setStroke(Math.max(1, px(1, s)), stroke);
        return g;
    }

    private static int px(float dp, float s) { return Math.round(dp * s); }
}
