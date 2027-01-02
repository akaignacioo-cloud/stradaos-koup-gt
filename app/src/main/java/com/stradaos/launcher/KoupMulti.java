package com.stradaos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Motor de Multiventana Real (2 y 3 aplicaciones simultáneas en pantalla) + Grilla estilo Android Auto
 * para el tema Koup GT.
 *
 * Cómo funciona según la versión de Android de la pantalla del auto:
 *  - Android 9+ (API 28+) con «Ventanas de forma libre» habilitadas: usa {@link MapWin} para abrir
 *    2 apps lado a lado (ej. Google Maps 60 % + Tidal 40 %) o hasta 3 apps simultáneas (Mapa a la izq.,
 *    Música arriba-der. y YouTube/Caruspex abajo-der.) respetando las barras del sistema.
 *  - Si en Android 9+ las ventanas libres están desactivadas, ofrece un acceso en 1 toque a
 *    Opciones de desarrollador + «Probar de todas formas».
 *  - En Android 7–8 (API 24–27): guía clara para usar la Pantalla Dividida nativa de Android.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupMulti {
    private KoupMulti() { }

    private static final Handler UI = new Handler(Looper.getMainLooper());

    static final String[] NAV_MAPS = {"com.google.android.apps.maps", "app.organicmaps", "com.pimpinpumpkin.vela"};
    static final String[] NAV_WAZE = {"com.waze", "com.google.android.apps.maps"};
    static final String[] MUS_TIDAL = {AudioGuard.PKG_TIDAL, "com.spotify.music", "com.metrolist.music", "com.maxrave.simpmusic"};
    static final String[] MUS_SPOTIFY = {"com.spotify.music", AudioGuard.PKG_TIDAL, "com.metrolist.music"};

    static boolean canFreeform(Context c) {
        if (!MapWin.possible()) return false;
        SharedPreferences p = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        return MapWin.supported(c) || p.getBoolean("map_win_force", false);
    }

    static String statusSummary(Context c) {
        if (!MapWin.possible()) {
            return Build.VERSION.SDK_INT >= 24
                ? "Android " + Build.VERSION.RELEASE + " · Usa Pantalla Dividida nativa o la grilla integrada"
                : "Android " + Build.VERSION.RELEASE + " · Multitarea integrada dentro de Koup GT";
        }
        return canFreeform(c)
            ? "Multiventana libre lista (2 o 3 apps a la vez en pantalla)"
            : "Android " + Build.VERSION.RELEASE + " · Toca un combo para activar Ventanas Libres";
    }

    /** Abre 2 aplicaciones lado a lado (splitPct % izquierda / resto derecha). */
    static void launchPair(final Activity a, String[] leftCandidates, String[] rightCandidates, final int splitPct, final int dlgTheme) {
        final String left = KoupSuite.findInstalled(a, leftCandidates);
        final String right = KoupSuite.findInstalled(a, rightCandidates);
        if (left == null && right == null) {
            Toast.makeText(a, "Instala primero esas apps (Maps/Waze, Tidal/Spotify o YouTube)", Toast.LENGTH_LONG).show();
            return;
        }
        if (left == null || right == null) {
            String only = left != null ? left : right;
            Toast.makeText(a, "Solo está instalada una de las dos apps · Abriéndola", Toast.LENGTH_SHORT).show();
            launchFull(a, only);
            return;
        }
        launchPairPkgs(a, left, right, splitPct, dlgTheme);
    }

    static void launchPairPkgs(final Activity a, final String leftPkg, final String rightPkg, final int splitPct, final int dlgTheme) {
        if (!MapWin.possible()) {
            showLegacySplitHelp(a, leftPkg, dlgTheme);
            return;
        }
        if (!canFreeform(a)) {
            showEnableFreeformDialog(a, dlgTheme, new Runnable() {
                public void run() { launchPairPkgs(a, leftPkg, rightPkg, splitPct, dlgTheme); }
            });
            return;
        }
        PerfOpt.boostForAndroidAuto(a);
        AudioGuard.armForMusicLaunch(a);

        Rect area = usableRect(a);
        int gap = Math.round(6 * a.getResources().getDisplayMetrics().density);
        int splitX = area.left + Math.round(area.width() * (Math.max(35, Math.min(70, splitPct)) / 100f));
        final Rect rLeft = new Rect(area.left, area.top, splitX - gap / 2, area.bottom);
        final Rect rRight = new Rect(splitX + gap / 2, area.top, area.right, area.bottom);

        int form = MapWin.FREE;
        String err1 = MapWin.open(a, leftPkg, rLeft, form);
        if (err1 != null) {
            Toast.makeText(a, "No se pudo abrir ventana izquierda: " + err1, Toast.LENGTH_SHORT).show();
            return;
        }
        UI.postDelayed(new Runnable() {
            public void run() {
                String err2 = MapWin.open(a, rightPkg, rRight, MapWin.FREE);
                if (err2 != null) Toast.makeText(a, "Ventana derecha: " + err2, Toast.LENGTH_SHORT).show();
            }
        }, 380);
    }

    /** Abre 3 aplicaciones simultáneas: izquierda 52 % (Navegación), derecha arriba (Música), derecha abajo (Video / Diagnóstico). */
    static void launchTriple(final Activity a, String[] leftC, String[] topRC, String[] botRC, final int dlgTheme) {
        final String p1 = KoupSuite.findInstalled(a, leftC);
        final String p2 = KoupSuite.findInstalled(a, topRC);
        final String p3 = KoupSuite.findInstalled(a, botRC);
        if (p1 == null || p2 == null || p3 == null) {
            Toast.makeText(a, "Falta alguna de las 3 apps instaladas · Probando modo 2 ventanas", Toast.LENGTH_SHORT).show();
            launchPair(a, leftC, topRC, 58, dlgTheme);
            return;
        }
        if (!MapWin.possible()) {
            showLegacySplitHelp(a, p1, dlgTheme);
            return;
        }
        if (!canFreeform(a)) {
            showEnableFreeformDialog(a, dlgTheme, new Runnable() {
                public void run() { launchTriple(a, new String[]{p1}, new String[]{p2}, new String[]{p3}, dlgTheme); }
            });
            return;
        }
        PerfOpt.boostForAndroidAuto(a);
        AudioGuard.armForMusicLaunch(a);

        Rect area = usableRect(a);
        int gap = Math.round(6 * a.getResources().getDisplayMetrics().density);
        int splitX = area.left + Math.round(area.width() * 0.52f);
        int midY = area.top + area.height() / 2;

        final Rect r1 = new Rect(area.left, area.top, splitX - gap / 2, area.bottom);
        final Rect r2 = new Rect(splitX + gap / 2, area.top, area.right, midY - gap / 2);
        final Rect r3 = new Rect(splitX + gap / 2, midY + gap / 2, area.right, area.bottom);

        MapWin.open(a, p1, r1, MapWin.FREE);
        UI.postDelayed(new Runnable() { public void run() { MapWin.open(a, p2, r2, MapWin.FREE); } }, 360);
        UI.postDelayed(new Runnable() { public void run() { MapWin.open(a, p3, r3, MapWin.FREE); } }, 760);
    }

    /** Selector personalizado: permite al usuario elegir cualquier App Izquierda y cualquier App Derecha. */
    static void pickCustomPair(final Activity a, final int dlgTheme) {
        final List<String> names = new ArrayList<String>();
        final List<String> pkgs = new ArrayList<String>();
        try {
            PackageManager pm = a.getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
            Collections.sort(list, new Comparator<ResolveInfo>() {
                public int compare(ResolveInfo r1, ResolveInfo r2) {
                    String s1 = String.valueOf(r1.loadLabel(pm));
                    String s2 = String.valueOf(r2.loadLabel(pm));
                    return s1.compareToIgnoreCase(s2);
                }
            });
            String myPkg = a.getPackageName();
            for (ResolveInfo ri : list) {
                String p = ri.activityInfo != null ? ri.activityInfo.packageName : null;
                if (p == null || p.equals(myPkg) || pkgs.contains(p)) continue;
                names.add(String.valueOf(ri.loadLabel(pm)));
                pkgs.add(p);
            }
        } catch (Throwable ignored) { }

        if (pkgs.size() < 2) {
            Toast.makeText(a, "No hay suficientes apps instaladas para pantalla dividida", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] arr = names.toArray(new String[0]);
        AlertDialog d1 = new AlertDialog.Builder(a, dlgTheme)
            .setTitle("1/2 · Elige app IZQUIERDA (60 %)")
            .setItems(arr, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    final String leftPkg = pkgs.get(w);
                    final String leftName = names.get(w);
                    AlertDialog d2 = new AlertDialog.Builder(a, dlgTheme)
                        .setTitle("2/2 · App DERECHA junto a " + leftName)
                        .setItems(arr, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d2, int w2) {
                                final String rightPkg = pkgs.get(w2);
                                a.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                                    .putString("km_custom_l", leftPkg)
                                    .putString("km_custom_r", rightPkg)
                                    .putString("km_custom_lbl", leftName + " + " + names.get(w2))
                                    .apply();
                                launchPairPkgs(a, leftPkg, rightPkg, 58, dlgTheme);
                            }
                        }).create();
                    Dlg.track(d2);
                    d2.show();
                }
            }).create();
        Dlg.track(d1);
        d1.show();
    }

    static void launchSavedCustomOrPick(Activity a, int dlgTheme) {
        SharedPreferences p = a.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        String l = p.getString("km_custom_l", "");
        String r = p.getString("km_custom_r", "");
        if (l.length() > 0 && r.length() > 0 && KoupSuite.findInstalled(a, new String[]{l}) != null && KoupSuite.findInstalled(a, new String[]{r}) != null) {
            launchPairPkgs(a, l, r, 58, dlgTheme);
        } else {
            pickCustomPair(a, dlgTheme);
        }
    }

    private static Rect usableRect(Activity a) {
        Point z = new Point();
        if (Build.VERSION.SDK_INT >= 17) a.getWindowManager().getDefaultDisplay().getRealSize(z);
        else a.getWindowManager().getDefaultDisplay().getSize(z);
        Rect bars = MapWin.bars(a.getWindow().getDecorView());
        int m = Math.round(6 * a.getResources().getDisplayMetrics().density);
        int l = Math.max(m, bars.left + m);
        int t = Math.max(m, bars.top + m);
        int r = Math.min(z.x - m, z.x - bars.right - m);
        int b = Math.min(z.y - m, z.y - bars.bottom - m);
        return new Rect(l, t, Math.max(l + 200, r), Math.max(t + 160, b));
    }

    private static void launchFull(Context c, String pkg) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); }
        } catch (Throwable ignored) { }
    }

    private static void showEnableFreeformDialog(final Activity a, int dlgTheme, final Runnable retry) {
        AlertDialog d = new AlertDialog.Builder(a, dlgTheme)
            .setTitle("Activar Multiventana (2 o 3 apps a la vez)")
            .setMessage("Tu pantalla tiene Android " + Build.VERSION.RELEASE + " y admite abrir varias apps a la vez en ventanas libres. Solo se enciende una vez:\n\n"
                + "1. Entra a Ajustes de la pantalla → Acerca de → toca 7 veces «Número de compilación».\n"
                + "2. Abre «Opciones de desarrollador».\n"
                + "3. Enciende «Habilitar ventanas de forma libre» y «Forzar ajuste de tamaño de actividades».\n"
                + "4. Reinicia la pantalla.")
            .setPositiveButton("Opciones de desarrollador", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                    catch (Throwable t) {
                        try { a.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) { }
                    }
                }
            })
            .setNeutralButton("Probar ahora", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    a.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean("map_win_force", true).apply();
                    if (retry != null) retry.run();
                }
            })
            .setNegativeButton("Cerrar", null)
            .create();
        Dlg.track(d);
        d.show();
    }

    private static void showLegacySplitHelp(final Activity a, final String firstPkg, int dlgTheme) {
        AlertDialog d = new AlertDialog.Builder(a, dlgTheme)
            .setTitle("Pantalla dividida en Android " + Build.VERSION.RELEASE)
            .setMessage("Las ventanas libres múltiples (3 apps flotantes) requieren Android 9 o superior.\n\n"
                + "En esta radio igualmente puedes:\n"
                + "• Usar el modo «Multi» de Koup GT (mapa, velocidad, música y tus apps todos visibles juntos sin tirones).\n"
                + "• O abrir 2 apps usando el botón de Recientes (▢) de tu radio → icono de Pantalla Dividida.")
            .setPositiveButton("Abrir primera app", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { launchFull(a, firstPkg); }
            })
            .setNegativeButton("Cerrar", null)
            .create();
        Dlg.track(d);
        d.show();
    }

    /** Diálogo elegante de Multiventana rápida desde la barra lateral Coolwalk. */
    static void showDialog(final Activity a, final float s, final int dlgTheme) {
        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Main.BG);
        int pad = px(16, s);
        root.setPadding(pad, px(14, s), pad, px(14, s));

        LinearLayout hdr = new LinearLayout(a);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = new LinearLayout(a);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(tv(a, s, "MULTIVENTANA · VARIAS APPS EN PANTALLA", 15f, Main.TEXT, true));
        tc.addView(tv(a, s, statusSummary(a), 11.2f, KoupGT.TITANIUM, false));
        hdr.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = pillBtn(a, s, "✕", Main.BTN, Main.TEXT);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } } });
        hdr.addView(close, new LinearLayout.LayoutParams(px(38, s), px(34, s)));
        root.addView(hdr);

        ScrollView scroll = new ScrollView(a);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, px(12, s), 0, px(4, s));
        scroll.addView(body);

        addComboRow(a, s, body, "Google Maps + Tidal", "60 % Navegación · 40 % Música Hi-Fi", new View.OnClickListener() {
            public void onClick(View v) { dismiss(ref); launchPair(a, NAV_MAPS, MUS_TIDAL, 60, dlgTheme); }
        });
        addComboRow(a, s, body, "Waze + Tidal / Spotify", "60 % Alertas Waze · 40 % Reproductor", new View.OnClickListener() {
            public void onClick(View v) { dismiss(ref); launchPair(a, NAV_WAZE, MUS_TIDAL, 60, dlgTheme); }
        });
        addComboRow(a, s, body, "Google Maps + YouTube (estacionado)", "55 % Mapa · 45 % Video", new View.OnClickListener() {
            public void onClick(View v) { dismiss(ref); launchPair(a, NAV_MAPS, KoupSuite.PKGS_OPEN_YOUTUBE, 55, dlgTheme); }
        });
        addComboRow(a, s, body, "3 Apps a la vez (Maps + Música + Video)", "Requiere Android 9+ con Ventanas Libres", new View.OnClickListener() {
            public void onClick(View v) { dismiss(ref); launchTriple(a, NAV_MAPS, MUS_TIDAL, KoupSuite.PKGS_OPEN_YOUTUBE, dlgTheme); }
        });

        String customLbl = a.getSharedPreferences("launcher", Context.MODE_PRIVATE).getString("km_custom_lbl", "Elegir 2 apps cualquiera…");
        addComboRow(a, s, body, "Combo personalizado (" + customLbl + ")", "Mantén presionado para cambiar las 2 apps", new View.OnClickListener() {
            public void onClick(View v) { dismiss(ref); launchSavedCustomOrPick(a, dlgTheme); }
        }, new View.OnLongClickListener() {
            public boolean onLongClick(View v) { dismiss(ref); pickCustomPair(a, dlgTheme); return true; }
        });

        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        AlertDialog d = new AlertDialog.Builder(a, dlgTheme).setView(root).create();
        ref[0] = d;
        Dlg.track(d);
        d.show();
    }

    private static void dismiss(AlertDialog[] ref) {
        if (ref != null && ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
    }

    private static void addComboRow(Context ctx, float s, LinearLayout out, String title, String sub, View.OnClickListener click) {
        addComboRow(ctx, s, out, title, sub, click, null);
    }

    private static void addComboRow(Context ctx, float s, LinearLayout out, String title, String sub, View.OnClickListener click, View.OnLongClickListener longClick) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(14, s), px(11, s), px(14, s), px(11, s));
        c.setBackground(round(Main.CARD, 13, s, Main.LIGHT ? 0x1A000000 : 0x26FFFFFF));
        c.addView(tv(ctx, s, title, 13.5f, Main.TEXT, true));
        TextView st = tv(ctx, s, sub, 11.5f, Main.MUTED, false);
        st.setPadding(0, px(2, s), 0, 0);
        c.addView(st);
        c.setOnClickListener(click);
        if (longClick != null) c.setOnLongClickListener(longClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = px(8, s);
        out.addView(c, lp);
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
