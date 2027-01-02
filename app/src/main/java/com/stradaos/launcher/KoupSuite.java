package com.stradaos.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Suite Open-Source ($0) auditada en GitHub + Ecualizador DSP nativo integrado para la cabina del
 * Kia Cerato Koup 2015.
 *
 *  1) Motor Audio DSP nativo sin root (Equalizer + BassBoost sobre mezcla global de salida):
 *     4 perfiles listos para el Koup (Flat, Koup GT Cabina, Bajos Pro, Vocal/Gemini) + acceso directo
 *     a RootlessJamesDSP si el usuario desea ecualización paramétrica AutoEq avanzada.
 *  2) Catálogo verificado de apps open-source top en GitHub (CarLink, Open Headunit, Gearslip,
 *     RootlessJamesDSP, Metrolist, SimpMusic, SmartTube, Caruspex, AndrOBD, Organic Maps, Vela, Home Assistant):
 *     detecta automáticamente cuáles ya están instaladas («Abrir ✓») y solo enlaza a github.com oficial.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupSuite {
    private KoupSuite() { }

    static final int DSP_OFF = 0;
    static final int DSP_KOUP = 1;
    static final int DSP_BASS = 2;
    static final int DSP_VOCAL = 3;

    static final String[] DSP_NAMES = {"Apagado (Flat)", "Koup GT Cabina", "Bajos Pro", "Vocal / Gemini"};
    static final String[] DSP_DESCS = {
        "Sin ecualización adicional (audio directo de la radio).",
        "Calibrado para 6 parlantes del Cerato Koup 2015: graves firmes, voces claras y brillo suave.",
        "Refuerzo profundo de graves (+BassBoost) para música electrónica, urbana y rock.",
        "Realce de frecuencias vocales para podcasts, llamadas y respuestas de Google Gemini."
    };

    static final String[] PKGS_OPEN_AA_CP = {
        "com.fenyx.carlink",
        "com.andrerinas.headunitrevived",
        "com.shihab.diplay",
        "com.shihab.diauto",
        "com.twinksoftware.gearslip"
    };

    static final String[] PKGS_OPEN_YTMUSIC = {
        "com.metrolist.music",
        "com.maxrave.simpmusic",
        "com.dd3boh.outertune",
        "com.google.android.apps.youtube.music"
    };

    static final String[] PKGS_OPEN_YOUTUBE = {
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
        "org.schabi.newpipe",
        "com.google.android.youtube",
        "com.google.android.youtube.tv"
    };

    static final String[] PKGS_DSP = {
        "me.timschneeberger.rootlessjamesdsp",
        "james.dsp"
    };

    static final String[] PKGS_CARUSPEX = {
        "com.caruspex.app",
        "dev.caruspex.caruspex",
        "com.senseiissei.caruspex",
        "com.fr3ts0n.ecu.gui.androbd"
    };

    private static final class Entry {
        final String cat, name, badge, desc, url;
        final String[] pkgs;
        Entry(String cat, String name, String badge, String desc, String url, String... pkgs) {
            this.cat = cat; this.name = name; this.badge = badge;
            this.desc = desc; this.url = url; this.pkgs = pkgs;
        }
    }

    private static final Entry[] CATALOG = {
        new Entry("CarPlay / AA Libre", "CarLink (CarPlay + AA)", "Sin dongle",
            "Reemplazo libre de ZLink para radios Android 7.1+: une CarPlay y Android Auto en una sola app, aprende botones del volante.",
            "https://github.com/F-e-n-y-x/CarLink/releases", "com.fenyx.carlink", "com.shihab.diplay", "com.shihab.diauto"),
        new Entry("CarPlay / AA Libre", "Open Headunit", "4.1k ★",
            "Receptor open-source de Android Auto y Apple CarPlay (USB e inalámbrico) súper activo.",
            "https://github.com/andreknieriem/open-headunit/releases", "com.andrerinas.headunitrevived"),
        new Entry("Audio DSP", "RootlessJamesDSP", "Sin root",
            "Procesador DSP de audio de nivel audiófilo (ecualizador paramétrico AutoEq, bajos y espacialidad) sin root.",
            "https://github.com/timschneeb/RootlessJamesDSP/releases", "me.timschneeberger.rootlessjamesdsp", "james.dsp"),
        new Entry("Música y Video", "Metrolist (YT Music)", "17k ★",
            "Cliente liviano y sin anuncios de YouTube Music con letras sincronizadas, descargas offline y Android Auto.",
            "https://github.com/MetrolistGroup/Metrolist/releases", "com.metrolist.music"),
        new Entry("Música y Video", "SimpMusic", "15k ★",
            "Reproductor libre de música con SponsorBlock, letras en vivo y muy bajo consumo de RAM.",
            "https://github.com/maxrave-dev/SimpMusic/releases", "com.maxrave.simpmusic"),
        new Entry("Música y Video", "SmartTube (YouTube)", "37k ★",
            "YouTube liviano sin anuncios optimizado para pantallas horizontales (consume mucho menos RAM que YouTube oficial).",
            "https://github.com/yuliskov/SmartTube/releases", "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta"),
        new Entry("Diagnóstico UDS", "Caruspex (Multi-Módulo)", "Rust · MIT",
            "Escáner gratuito para ELM327 que lee OBD-II + módulos UDS (ABS, Airbag, BCM), salud 0–100 y reporte PDF.",
            "https://github.com/SenseiIssei/Caruspex/releases", "com.caruspex.app", "dev.caruspex.caruspex", "com.senseiissei.caruspex"),
        new Entry("Diagnóstico UDS", "AndrOBD", "2.2k ★",
            "Escáner OBD-II clásico de código abierto con soporte ELM327 Bluetooth, USB y Wi-Fi.",
            "https://github.com/fr3ts0n/AndrOBD/releases", "com.fr3ts0n.ecu.gui.androbd"),
        new Entry("Mapas Offline", "Organic Maps", "16.5k ★",
            "Mapas 100 % sin internet para Chile (cordillera, sur, túneles), rapidísimo y sin rastreo.",
            "https://github.com/organicmaps/organicmaps/releases", "app.organicmaps", "app.comaps.fdroid"),
        new Entry("Mapas Offline", "Vela Maps", "3.2k ★",
            "Navegación con tráfico y lugares sin cuenta de Google ni Play Services (ideal para radios con poca RAM).",
            "https://github.com/PimpinPumpkin/Vela/releases", "com.pimpinpumpkin.vela"),
        new Entry("Domótica", "Home Assistant", "4.1k ★",
            "Controla portón eléctrico, luces y cámaras de tu casa desde la radio o Android Auto.",
            "https://github.com/home-assistant/android/releases", "io.homeassistant.companion.android", "com.renanespinar.homecar")
    };

    // ───────────────────────── Audio DSP Nativo (Equalizer + BassBoost) ─────────────────────────

    private static Equalizer eq;
    private static BassBoost bass;
    private static Object loudness; // android.media.audiofx.LoudnessEnhancer (API 19+)
    private static boolean dspHalOk = true;

    static int getDspPreset(Context c) {
        try { return c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("koup_dsp_preset", DSP_OFF); }
        catch (Throwable t) { return DSP_OFF; }
    }

    static String dspShortLabel(Context c) {
        int p = getDspPreset(c);
        if (p == DSP_KOUP) return "Koup GT";
        if (p == DSP_BASS) return "Bajos Pro";
        if (p == DSP_VOCAL) return "Vocal";
        return "Flat";
    }

    /** Aplica el perfil DSP guardado solo si no es Flat (nunca toca sesión 0 cuando está apagado para no interferir con ZLink/Radio). */
    static synchronized void applySavedDsp(Context c) {
        int preset = getDspPreset(c);
        if (preset == DSP_OFF) return;
        applyDspPreset(c, preset, false);
    }

    static synchronized boolean applyDspPreset(Context c, int preset, boolean save) {
        if (preset < DSP_OFF || preset > DSP_VOCAL) preset = DSP_OFF;
        if (save && c != null) {
            try { c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putInt("koup_dsp_preset", preset).apply(); }
            catch (Throwable ignored) { }
        }
        if (preset == DSP_OFF) {
            releaseDsp();
            return true;
        }
        try {
            if (eq == null) eq = new Equalizer(0, 0);
            short bands = eq.getNumberOfBands();
            short[] range = eq.getBandLevelRange();
            short minLvl = range != null && range.length >= 2 ? range[0] : -1200;
            short maxLvl = range != null && range.length >= 2 ? range[1] : 1200;

            // Curvas notables pero limpias en milibelios (5 bandas típicas: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz)
            int[] curve;
            short bassStrength;
            int loudGainMb;
            if (preset == DSP_KOUP) {
                curve = new int[]{480, 220, -100, 300, 420};
                bassStrength = 520;
                loudGainMb = 250;
            } else if (preset == DSP_BASS) {
                curve = new int[]{780, 420, -140, 200, 360};
                bassStrength = 780;
                loudGainMb = 380;
            } else {
                // DSP_VOCAL
                curve = new int[]{-220, 140, 520, 420, 140};
                bassStrength = 0;
                loudGainMb = 300;
            }
            for (short b = 0; b < bands; b++) {
                int idx = bands <= 1 ? 0 : Math.min(curve.length - 1, (b * (curve.length - 1)) / (bands - 1));
                int val = Math.max(minLvl, Math.min(maxLvl, curve[idx]));
                eq.setBandLevel(b, (short) val);
            }
            eq.setEnabled(true);

            try {
                if (bass == null) bass = new BassBoost(0, 0);
                if (bass.getStrengthSupported()) bass.setStrength(bassStrength);
                bass.setEnabled(bassStrength > 0);
            } catch (Throwable ignored) { }

            if (android.os.Build.VERSION.SDK_INT >= 19) {
                try {
                    if (loudness == null) loudness = new android.media.audiofx.LoudnessEnhancer(0);
                    android.media.audiofx.LoudnessEnhancer le = (android.media.audiofx.LoudnessEnhancer) loudness;
                    le.setTargetGain(loudGainMb);
                    le.setEnabled(loudGainMb > 0);
                } catch (Throwable ignored) { }
            }

            dspHalOk = true;
            return true;
        } catch (Throwable t) {
            dspHalOk = false;
            releaseDsp();
            return false;
        }
    }

    static synchronized void releaseDsp() {
        try { if (eq != null) { eq.setEnabled(false); eq.release(); } } catch (Throwable ignored) { }
        try { if (bass != null) { bass.setEnabled(false); bass.release(); } } catch (Throwable ignored) { }
        if (android.os.Build.VERSION.SDK_INT >= 19 && loudness != null) {
            try {
                android.media.audiofx.LoudnessEnhancer le = (android.media.audiofx.LoudnessEnhancer) loudness;
                le.setEnabled(false);
                le.release();
            } catch (Throwable ignored) { }
        }
        eq = null;
        bass = null;
        loudness = null;
    }

    // ───────────────────────── Detección y Lanzamiento Seguro ─────────────────────────

    static String findInstalled(Context c, String[] pkgs) {
        if (c == null || pkgs == null) return null;
        PackageManager pm = c.getPackageManager();
        for (String p : pkgs) {
            if (p == null || p.length() == 0) continue;
            try {
                if (pm.getLaunchIntentForPackage(p) != null) return p;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    static boolean launchFirst(Context c, String[] pkgs) {
        String found = findInstalled(c, pkgs);
        if (found == null) return false;
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(found);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
                return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    static void openUrl(Context c, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(c, "Abre en Chrome: " + url, Toast.LENGTH_LONG).show();
        }
    }

    // ───────────────────────── Diálogos Premium DSP y Suite GitHub ─────────────────────────

    static void showDspDialog(final Context ctx, final float s, final int dlgTheme) {
        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Main.BG);
        int pad = px(16, s);
        root.setPadding(pad, px(14, s), pad, px(14, s));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = new LinearLayout(ctx);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(tv(ctx, s, "AUDIO DSP · CABINA CERATO KOUP 2015", 15.5f, Main.TEXT, true));
        tc.addView(tv(ctx, s, "Ecualizador nativo integrado + soporte RootlessJamesDSP (sin root)", 11.5f, Main.MUTED, false));
        hdr.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } } });
        hdr.addView(close, new LinearLayout.LayoutParams(px(38, s), px(34, s)));
        root.addView(hdr);

        final int[] active = {getDspPreset(ctx)};
        final TextView[] btns = new TextView[DSP_NAMES.length];
        final TextView descTv = tv(ctx, s, DSP_DESCS[active[0]], 12.5f, Main.SOFT, false);
        descTv.setSingleLine(false);
        descTv.setPadding(0, px(8, s), 0, px(10, s));

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.topMargin = px(12, s);
        for (int i = 0; i < DSP_NAMES.length; i++) {
            final int idx = i;
            TextView b = pillBtn(ctx, s, DSP_NAMES[i], idx == active[0] ? KoupGT.AA_BLUE : Main.BTN, idx == active[0] ? Color.WHITE : Main.TEXT);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    active[0] = idx;
                    boolean ok = applyDspPreset(ctx, idx, true);
                    for (int k = 0; k < btns.length; k++) {
                        boolean a = k == idx;
                        btns[k].setBackground(round(a ? KoupGT.AA_BLUE : Main.BTN, 10, s, 0));
                        btns[k].setTextColor(a ? Color.WHITE : Main.TEXT);
                    }
                    descTv.setText(ok
                        ? DSP_DESCS[idx]
                        : "Esta radio restringe el ecualizador global de Android. Usa el ecualizador DSP de fábrica o instala RootlessJamesDSP abajo.");
                    Toast.makeText(ctx, ok ? ("Audio DSP: " + DSP_NAMES[idx]) : "Radio bloqueó EQ global · Prueba RootlessJamesDSP", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, px(42, s), 1);
            if (i > 0) blp.leftMargin = px(6, s);
            grid.addView(b, blp);
            btns[i] = b;
        }
        root.addView(grid, glp);
        root.addView(descTv);

        // Tarjeta RootlessJamesDSP + Ecualizador Hardware MCU de la radio
        final String oemEq = KoupDiag.findOemEqPackage(ctx);
        TextView note = tv(ctx, s, oemEq != null
            ? ("Tip real: tu radio tiene chip DSP de fábrica (" + oemEq + "). Para notar el mayor cambio real en Tidal, ajusta el Ecualizador Hardware abajo o instala RootlessJamesDSP.")
            : "Tip real: muchas radios Android saltan el EQ software en Tidal/Spotify. Si no notas diferencia, abre el Ecualizador de fábrica de la radio o instala RootlessJamesDSP.",
            11f, KoupGT.TITANIUM, false);
        note.setSingleLine(false);
        note.setPadding(0, 0, 0, px(10, s));
        root.addView(note);

        LinearLayout ext = new LinearLayout(ctx);
        ext.setOrientation(LinearLayout.HORIZONTAL);
        final String jdsp = findInstalled(ctx, PKGS_DSP);
        TextView bJdsp = pillBtn(ctx, s, jdsp != null ? "Abrir RootlessJamesDSP ✓" : "RootlessJamesDSP (GitHub)", jdsp != null ? 0xFF1F9D68 : 0xFF232B3A, Color.WHITE);
        bJdsp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (jdsp != null) launchFirst(ctx, PKGS_DSP);
                else openUrl(ctx, "https://github.com/timschneeb/RootlessJamesDSP/releases");
            }
        });
        ext.addView(bJdsp, new LinearLayout.LayoutParams(0, px(40, s), 1));

        TextView bSys = pillBtn(ctx, s, oemEq != null ? "EQ Hardware Radio ✓" : "Ecualizador de fábrica", oemEq != null ? KoupGT.AA_BLUE : Main.BTN, oemEq != null ? Color.WHITE : Main.TEXT);
        bSys.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (!KoupDiag.openOemEq(ctx)) {
                    Toast.makeText(ctx, "Abre la app DSP / EQ de tu radio desde Apps", Toast.LENGTH_SHORT).show();
                }
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, px(40, s), 1);
        slp.leftMargin = px(8, s);
        ext.addView(bSys, slp);
        root.addView(ext);

        TextView bFix = pillBtn(ctx, s, "Liberar Audio (Fix ZLink / Radio FM)", 0xFF1F2735, 0xFF34D399);
        bFix.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                active[0] = DSP_OFF;
                applyDspPreset(ctx, DSP_OFF, true);
                AudioGuard.setEnabled(ctx, false);
                for (int k = 0; k < btns.length; k++) {
                    boolean a = k == DSP_OFF;
                    btns[k].setBackground(round(a ? KoupGT.AA_BLUE : Main.BTN, 10, s, 0));
                    btns[k].setTextColor(a ? Color.WHITE : Main.TEXT);
                }
                descTv.setText("Audio 100 % liberado (EQ global apagado y AudioGuard OFF) · ZLink y Radio FM sin interferencias.");
                Toast.makeText(ctx, "Audio liberado · Sin conflictos con ZLink ni Radio FM", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, px(38, s));
        flp.topMargin = px(8, s);
        root.addView(bFix, flp);

        AlertDialog d = new AlertDialog.Builder(ctx, dlgTheme).setView(root).create();
        ref[0] = d;
        Dlg.track(d);
        d.show();
    }

    static void showSuiteDialog(final Context ctx, final float s, final int dlgTheme) {
        final AlertDialog[] ref = new AlertDialog[1];
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Main.BG);
        int pad = px(16, s);
        root.setPadding(pad, px(12, s), pad, px(12, s));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = new LinearLayout(ctx);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(tv(ctx, s, "SUITE OPEN-SOURCE GITHUB · KOUP 2015 ($0)", 15.5f, Main.TEXT, true));
        tc.addView(tv(ctx, s, "Solo repositorios oficiales auditados en github.com (evita clones o sitios falsos)", 11.2f, KoupGT.AA_CYAN, false));
        hdr.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } } });
        hdr.addView(close, new LinearLayout.LayoutParams(px(38, s), px(34, s)));
        root.addView(hdr);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, px(10, s), 0, px(4, s));
        scroll.addView(list, new FrameLayout.LayoutParams(-1, -2));

        for (final Entry e : CATALOG) {
            final String installed = findInstalled(ctx, e.pkgs);
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(px(12, s), px(10, s), px(12, s), px(10, s));
            card.setBackground(round(Main.CARD, 12, s, installed != null ? 0x5534D399 : (Main.LIGHT ? 0x16000000 : 0x22FFFFFF)));

            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(ctx);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(ctx, s, e.name, 13.5f, Main.TEXT, true));
            TextView b = tv(ctx, s, e.cat + " · " + e.badge, 10f, KoupGT.AA_CYAN, true);
            b.setPadding(px(8, s), 0, 0, 0);
            top.addView(b);
            info.addView(top);
            TextView desc = tv(ctx, s, e.desc, 11.8f, Main.SOFT, false);
            desc.setSingleLine(false);
            desc.setPadding(0, px(3, s), px(8, s), 0);
            info.addView(desc);
            card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

            TextView act = pillBtn(ctx, s, installed != null ? "Abrir ✓" : "GitHub ↗", installed != null ? 0xFF1F9D68 : KoupGT.AA_BLUE, Color.WHITE);
            act.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                    if (installed != null) {
                        if (!launchFirst(ctx, e.pkgs)) openUrl(ctx, e.url);
                    } else {
                        openUrl(ctx, e.url);
                    }
                }
            });
            card.addView(act, new LinearLayout.LayoutParams(px(100, s), px(36, s)));

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.bottomMargin = px(8, s);
            list.addView(card, clp);
        }

        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        AlertDialog d = new AlertDialog.Builder(ctx, dlgTheme).setView(root).create();
        ref[0] = d;
        Dlg.track(d);
        d.show();
        try {
            if (d.getWindow() != null) {
                int sw = ctx.getResources().getDisplayMetrics().widthPixels;
                int sh = ctx.getResources().getDisplayMetrics().heightPixels;
                d.getWindow().setLayout(Math.round(sw * 0.90f), Math.round(sh * 0.88f));
            }
        } catch (Throwable ignored) { }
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
        TextView t = tv(ctx, s, txt, 11.8f, fg, true);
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
