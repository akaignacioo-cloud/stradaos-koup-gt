package com.stradaos.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.Locale;

/**
 * Domótica «Casa / Portón» integrada en StradaOS Koup GT:
 *  - Hasta 3 botones de acción rápida (Portón eléctrico, Luces de casa, Rutina Llegando) vía Webhook HTTP/HTTPS
 *    compatible con Home Assistant, Shelly, Tasmota, ESPHome o IFTTT (soporta POST/GET y Bearer Token opcional).
 *  - Acceso directo a Home Assistant Companion / HomeCar si están instalados en la radio.
 *  - Automatización opcional por GPS («Al llegar a casa»): guarda la ubicación de casa en 1 toque y dispara la
 *    acción elegida cuando el Koup entra a menos de 120 m tras haberse alejado > 500 m (con histéresis de 10 min).
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupHome {
    private KoupHome() { }

    static final String[] PKGS_HA = {"io.homeassistant.companion.android", "com.renanespinar.homecar"};
    private static final String[] DEF_NAMES = {"Abrir Portón", "Luces Casa", "Llegando a Casa"};

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static volatile double lastLat = Double.NaN, lastLon = Double.NaN;
    private static volatile boolean wasAway = false;
    private static volatile long lastAutoTriggerMs = 0L;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    static String slotName(Context c, int slot) {
        String n = prefs(c).getString("kh_name_" + slot, "");
        return n.trim().length() > 0 ? n.trim() : DEF_NAMES[Math.max(0, Math.min(2, slot))];
    }

    static String slotUrl(Context c, int slot) {
        return prefs(c).getString("kh_url_" + slot, "").trim();
    }

    static boolean slotIsGet(Context c, int slot) {
        return prefs(c).getBoolean("kh_get_" + slot, false);
    }

    static String token(Context c) {
        return prefs(c).getString("kh_token", "").trim();
    }

    static boolean hasAnyUrl(Context c) {
        return slotUrl(c, 0).length() > 0 || slotUrl(c, 1).length() > 0 || slotUrl(c, 2).length() > 0;
    }

    static boolean autoArriveOn(Context c) {
        return prefs(c).getBoolean("kh_auto_arrive", false) && hasHomeCoords(c);
    }

    static boolean hasHomeCoords(Context c) {
        SharedPreferences p = prefs(c);
        return p.contains("kh_home_lat") && p.contains("kh_home_lon");
    }

    /** Se llama desde el GPS de Main en cada fix válido para evaluar la llegada a casa. */
    static void onLocation(final Context ctx, double lat, double lon) {
        lastLat = lat;
        lastLon = lon;
        if (ctx == null || !autoArriveOn(ctx)) return;
        SharedPreferences p = prefs(ctx);
        double hLat = Double.longBitsToDouble(p.getLong("kh_home_lat", 0L));
        double hLon = Double.longBitsToDouble(p.getLong("kh_home_lon", 0L));
        float[] res = new float[1];
        try {
            Location.distanceBetween(lat, lon, hLat, hLon, res);
        } catch (Throwable t) {
            return;
        }
        float dist = res[0];
        if (dist > 500f) {
            wasAway = true;
            return;
        }
        if (wasAway && dist <= 120f) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastAutoTriggerMs > 600000L) {
                lastAutoTriggerMs = now;
                wasAway = false;
                int slot = slotUrl(ctx, 2).length() > 0 ? 2 : 0;
                if (slotUrl(ctx, slot).length() > 0) {
                    fireSlot(ctx, slot, true);
                }
            }
        }
    }

    /** Acción 1-toque desde la tarjeta principal Coolwalk: dispara el Portón si está configurado, si no abre panel. */
    static void quickTriggerOrDialog(Context ctx, float s, int dlgTheme) {
        if (slotUrl(ctx, 0).length() > 0) {
            fireSlot(ctx, 0, false);
        } else {
            showDialog(ctx, s, dlgTheme);
        }
    }

    /** Ejecuta un webhook de domótica en segundo plano (TLS 1.2 compatible con Android 4.x). */
    static void fireSlot(final Context ctx, final int slot, final boolean fromGps) {
        final String url = slotUrl(ctx, slot);
        final String name = slotName(ctx, slot);
        final boolean isGet = slotIsGet(ctx, slot);
        final String tok = token(ctx);
        if (url.length() == 0) {
            toast(ctx, "Configura primero la URL de «" + name + "»");
            return;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            toast(ctx, "La URL debe empezar con http:// o https://");
            return;
        }
        toast(ctx, (fromGps ? "Llegando a casa · " : "") + "Activando " + name + "…");
        new Thread(new Runnable() {
            public void run() {
                HttpURLConnection c = null;
                try {
                    Net.init(ctx.getApplicationContext());
                    c = Net.open(url, 6000);
                    c.setRequestMethod(isGet ? "GET" : "POST");
                    if (tok.length() > 0) c.setRequestProperty("Authorization", "Bearer " + tok);
                    if (!isGet) {
                        c.setDoOutput(true);
                        c.setRequestProperty("Content-Type", "application/json");
                        byte[] body = ("{\"source\":\"stradaos_koup_gt\",\"slot\":" + slot + "}").getBytes("UTF-8");
                        OutputStream os = c.getOutputStream();
                        os.write(body);
                        os.flush();
                        os.close();
                    }
                    int code = c.getResponseCode();
                    if (code >= 200 && code < 300) {
                        toast(ctx, name + " activado ✓");
                    } else {
                        toast(ctx, name + ": respuesta HTTP " + code);
                    }
                } catch (Throwable t) {
                    toast(ctx, "Sin conexión con " + name + " (revisa Wi-Fi / URL)");
                } finally {
                    if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
                }
            }
        }, "KoupHomeHook").start();
    }

    static void showDialog(final Context ctx, final float s, final int dlgTheme) {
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
        tc.addView(tv(ctx, s, "CASA Y PORTÓN · DOMÓTICA KOUP GT", 15.5f, Main.TEXT, true));
        tc.addView(tv(ctx, s, "Home Assistant Webhooks · Shelly / ESPHome / IFTTT · Auto-llegada GPS", 11.2f, KoupGT.AA_CYAN, false));
        hdr.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } } });
        hdr.addView(close, new LinearLayout.LayoutParams(px(38, s), px(34, s)));
        root.addView(hdr);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, px(10, s), 0, px(4, s));
        scroll.addView(body, new FrameLayout.LayoutParams(-1, -2));

        // 1) Botones rápidos de disparo en 1 toque
        LinearLayout quickRow = new LinearLayout(ctx);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] cols = {0xFF1F9D68, 0xFF2563EB, 0xFFD97706};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            boolean ok = slotUrl(ctx, i).length() > 0;
            TextView b = pillBtn(ctx, s, slotName(ctx, i), ok ? cols[i] : Main.BTN, ok ? Color.WHITE : Main.MUTED);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { fireSlot(ctx, idx, false); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(44, s), 1);
            if (i > 0) lp.leftMargin = px(8, s);
            quickRow.addView(b, lp);
        }
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, -2);
        qlp.bottomMargin = px(10, s);
        body.addView(quickRow, qlp);

        // 2) Acceso rápido a Home Assistant app + Auto-llegada GPS
        LinearLayout haBox = cardBox(ctx, s, 0xFF28C8FF);
        haBox.addView(tv(ctx, s, "AUTOMATIZACIÓN AL LLEGAR A CASA (GPS 120 m)", 11.5f, KoupGT.AA_CYAN, true));
        final TextView gpsInfo = tv(ctx, s, homeCoordsLabel(ctx), 12f, Main.SOFT, false);
        gpsInfo.setSingleLine(false);
        gpsInfo.setPadding(0, px(4, s), 0, px(8, s));
        haBox.addView(gpsInfo);

        LinearLayout haBtns = new LinearLayout(ctx);
        final TextView bSetHome = pillBtn(ctx, s, "Guardar ubicación actual", KoupGT.AA_BLUE, Color.WHITE);
        bSetHome.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (Double.isNaN(lastLat) || Double.isNaN(lastLon)) {
                    toast(ctx, "Esperando señal GPS válida en la pantalla…");
                    return;
                }
                prefs(ctx).edit()
                    .putLong("kh_home_lat", Double.doubleToRawLongBits(lastLat))
                    .putLong("kh_home_lon", Double.doubleToRawLongBits(lastLon))
                    .apply();
                gpsInfo.setText(homeCoordsLabel(ctx));
                toast(ctx, "Ubicación de Casa guardada ✓");
            }
        });
        haBtns.addView(bSetHome, new LinearLayout.LayoutParams(-2, px(36, s)));

        final boolean autoOn = autoArriveOn(ctx);
        final TextView bAuto = pillBtn(ctx, s, autoOn ? "Auto-llegada: ON" : "Auto-llegada: OFF", autoOn ? 0xFF1F9D68 : Main.BTN, autoOn ? Color.WHITE : Main.TEXT);
        bAuto.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!hasHomeCoords(ctx)) {
                    toast(ctx, "Primero guarda la ubicación de tu casa estando ahí");
                    return;
                }
                boolean next = !prefs(ctx).getBoolean("kh_auto_arrive", false);
                prefs(ctx).edit().putBoolean("kh_auto_arrive", next).apply();
                bAuto.setText(next ? "Auto-llegada: ON" : "Auto-llegada: OFF");
                bAuto.setBackground(round(next ? 0xFF1F9D68 : Main.BTN, 10, s, 0));
                bAuto.setTextColor(next ? Color.WHITE : Main.TEXT);
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, px(36, s));
        alp.leftMargin = px(8, s);
        haBtns.addView(bAuto, alp);

        final String haPkg = KoupSuite.findInstalled(ctx, PKGS_HA);
        TextView bHa = pillBtn(ctx, s, haPkg != null ? "Abrir Home Assistant ✓" : "GitHub Home Assistant ↗", Main.BTN, Main.TEXT);
        bHa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (haPkg != null) KoupSuite.launchFirst(ctx, PKGS_HA);
                else KoupSuite.openUrl(ctx, "https://github.com/home-assistant/android/releases");
            }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, px(36, s));
        hlp.leftMargin = px(8, s);
        haBtns.addView(bHa, hlp);
        haBox.addView(haBtns);
        body.addView(haBox, cardLp(s));

        // 3) Configuración de URLs Webhook (3 botones + token opcional)
        LinearLayout cfg = cardBox(ctx, s, 0);
        cfg.addView(tv(ctx, s, "CONFIGURAR WEBHOOKS (HOME ASSISTANT / SHELLY / IFTTT)", 11.5f, KoupGT.AA_CYAN, true));
        final EditText[] nameEds = new EditText[3];
        final EditText[] urlEds = new EditText[3];
        final boolean[] isGet = {slotIsGet(ctx, 0), slotIsGet(ctx, 1), slotIsGet(ctx, 2)};

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout r = new LinearLayout(ctx);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = px(8, s);

            nameEds[i] = input(ctx, s, "Nombre botón " + (i + 1), slotName(ctx, i), false);
            urlEds[i] = input(ctx, s, "https://.../api/webhook/porton", slotUrl(ctx, i), false);
            final TextView mBtn = pillBtn(ctx, s, isGet[i] ? "GET" : "POST", Main.BTN, KoupGT.AA_CYAN);
            mBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    isGet[idx] = !isGet[idx];
                    mBtn.setText(isGet[idx] ? "GET" : "POST");
                }
            });

            r.addView(nameEds[i], new LinearLayout.LayoutParams(px(145, s), -2));
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, -2, 1);
            ulp.leftMargin = px(6, s);
            r.addView(urlEds[i], ulp);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(px(58, s), px(36, s));
            mlp.leftMargin = px(6, s);
            r.addView(mBtn, mlp);
            cfg.addView(r, rlp);
        }

        final EditText tokEd = input(ctx, s, "Token Bearer opcional (solo si tu API lo pide)", token(ctx), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = px(8, s);
        cfg.addView(tokEd, tlp);

        TextView bSave = pillBtn(ctx, s, "Guardar configuración Casa / Portón", 0xFF1F9D68, Color.WHITE);
        bSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SharedPreferences.Editor ed = prefs(ctx).edit();
                for (int i = 0; i < 3; i++) {
                    ed.putString("kh_name_" + i, nameEds[i].getText().toString().trim());
                    ed.putString("kh_url_" + i, urlEds[i].getText().toString().trim());
                    ed.putBoolean("kh_get_" + i, isGet[i]);
                }
                ed.putString("kh_token", tokEd.getText().toString().trim());
                ed.apply();
                toast(ctx, "Botones Casa / Portón guardados ✓");
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, px(38, s));
        slp.topMargin = px(10, s);
        cfg.addView(bSave, slp);
        body.addView(cfg, cardLp(s));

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

    private static String homeCoordsLabel(Context ctx) {
        if (!hasHomeCoords(ctx)) {
            return "Aún no guardas tu casa. Cuando llegues, toca «Guardar ubicación actual» para activar la apertura automática al acercarte.";
        }
        SharedPreferences p = prefs(ctx);
        double lat = Double.longBitsToDouble(p.getLong("kh_home_lat", 0L));
        double lon = Double.longBitsToDouble(p.getLong("kh_home_lon", 0L));
        return String.format(Locale.US, "Casa guardada (%.4f, %.4f). Se dispara al entrar a 120 m tras alejarte > 500 m.", lat, lon);
    }

    private static void toast(final Context c, final String msg) {
        UI.post(new Runnable() {
            public void run() {
                try { Toast.makeText(c.getApplicationContext(), msg, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
            }
        });
    }

    private static EditText input(Context ctx, float s, String hint, String val, boolean secret) {
        EditText e = new EditText(ctx);
        e.setHint(hint);
        e.setText(val);
        e.setSingleLine(true);
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX, 12.2f * s * Main.FONT);
        e.setTextColor(Main.TEXT);
        e.setHintTextColor(Main.MUTED);
        e.setPadding(px(10, s), px(7, s), px(10, s), px(7, s));
        e.setBackground(round(Main.INNER, 9, s, Main.LIGHT ? 0x1A000000 : 0x24FFFFFF));
        return e;
    }

    private static LinearLayout cardBox(Context ctx, float s, int strokeAccent) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(12, s), px(10, s), px(12, s), px(10, s));
        int st = strokeAccent != 0 ? ((strokeAccent & 0x00FFFFFF) | 0x66000000) : (Main.LIGHT ? 0x16000000 : 0x1FFFFFFF);
        c.setBackground(round(Main.CARD, 12, s, st));
        return c;
    }

    private static LinearLayout.LayoutParams cardLp(float s) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = px(8, s);
        return lp;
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
