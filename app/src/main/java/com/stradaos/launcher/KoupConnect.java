package com.stradaos.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;

/**
 * Puente Wi-Fi «Koup Connect» (sin instalar ninguna app en el celular — funciona con iPhone y Android):
 *  - Servidor HTTP liviano en el puerto local 8765 protegido por PIN de 4 dígitos.
 *  - Genera un código QR estándar ISO/IEC 18004 (Versión 3-L, 29×29) 100 % offline directamente en Java.
 *  - Al escanear con el celular (compartiendo internet o en el mismo Wi-Fi), abre un control remoto web oscuro:
 *      · Enviar cualquier dirección o enlace de Google Maps / Waze directo a la navegación de la pantalla 9".
 *      · Enviar enlaces de YouTube directo a la pantalla (estacionado).
 *      · Control remoto: Play/Pausa, Siguiente/Anterior, Volumen +/-, Cámara Mercedes, Gemini Voz y Portón.
 *      · Telemetría en vivo del Koup (velocidad, RPM, marcha 6MT, refrigerante, batería, viaje GPS).
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupConnect {
    private KoupConnect() { }

    static final int PORT = 8765;

    interface ActionHost {
        void onRemoteNav(String query, String app);
        void onRemoteYoutube(String url);
        void onRemoteCmd(String cmd);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static volatile boolean running;
    private static volatile ServerSocket server;
    private static volatile Context appCtx;
    private static volatile ActionHost actionHost;
    private static volatile float lastSpeedKmh;

    static boolean isEnabled(Context c) {
        try { return c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean("kc_enabled", false); }
        catch (Throwable t) { return false; }
    }

    static void setEnabled(Context c, boolean on) {
        try { c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean("kc_enabled", on).apply(); }
        catch (Throwable ignored) { }
        if (on) start(c, actionHost);
        else stop();
    }

    /** Vincula el contexto sin abrir sockets ni hilos al arrancar (el servidor solo arranca al abrir QR o si el usuario lo dejó ON). */
    static void bind(Context c, ActionHost host) {
        if (c != null) appCtx = c.getApplicationContext();
        if (host != null) actionHost = host;
        if (appCtx != null && isEnabled(appCtx)) start(appCtx, host);
    }

    static String getPin(Context c) {
        SharedPreferences p = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        String pin = p.getString("kc_pin", "");
        if (pin.length() != 4) {
            pin = String.format(Locale.US, "%04d", new SecureRandom().nextInt(10000));
            p.edit().putString("kc_pin", pin).apply();
        }
        return pin;
    }

    static String regeneratePin(Context c) {
        String pin = String.format(Locale.US, "%04d", new SecureRandom().nextInt(10000));
        c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putString("kc_pin", pin).apply();
        return pin;
    }

    static void updateSpeed(float kmh) { lastSpeedKmh = kmh; }

    static boolean isRunning() { return running && server != null && !server.isClosed(); }

    static synchronized void start(Context c, ActionHost host) {
        if (c != null) appCtx = c.getApplicationContext();
        if (host != null) actionHost = host;
        if (appCtx == null || !isEnabled(appCtx)) return;
        if (isRunning()) return;
        running = true;
        Thread t = new Thread(new Runnable() {
            public void run() { serveLoop(); }
        }, "KoupConnectHttp");
        t.setDaemon(true);
        t.start();
    }

    static synchronized void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        server = null;
    }

    private static void serveLoop() {
        try {
            ServerSocket ss = new ServerSocket(PORT);
            server = ss;
            while (running && !ss.isClosed()) {
                final Socket s = ss.accept();
                Thread worker = new Thread(new Runnable() {
                    public void run() { handleClient(s); }
                }, "KoupConnectClient");
                worker.setDaemon(true);
                worker.start();
            }
        } catch (Throwable ignored) {
        } finally {
            running = false;
        }
    }

    private static void handleClient(Socket sock) {
        try {
            sock.setSoTimeout(5000);
            BufferedReader br = new BufferedReader(new InputStreamReader(sock.getInputStream(), "UTF-8"));
            String reqLine = br.readLine();
            if (reqLine == null || reqLine.length() == 0) return;
            String[] parts = reqLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0];
            String fullPath = parts[1];

            int contentLen = 0;
            String headerPin = "";
            String line;
            while ((line = br.readLine()) != null && line.length() > 0) {
                String low = line.toLowerCase(Locale.US);
                if (low.startsWith("content-length:")) {
                    try { contentLen = Integer.parseInt(line.substring(15).trim()); } catch (Throwable ignored) { }
                } else if (low.startsWith("x-koup-pin:")) {
                    headerPin = line.substring(11).trim();
                }
            }

            String body = "";
            if (contentLen > 0 && contentLen <= 8192) {
                char[] buf = new char[contentLen];
                int got = 0;
                while (got < contentLen) {
                    int n = br.read(buf, got, contentLen - got);
                    if (n < 0) break;
                    got += n;
                }
                body = new String(buf, 0, got);
            }

            String path = fullPath;
            String query = "";
            int qIdx = fullPath.indexOf('?');
            if (qIdx >= 0) {
                path = fullPath.substring(0, qIdx);
                query = fullPath.substring(qIdx + 1);
            }
            HashMap<String, String> params = parseParams(query);
            if (body.length() > 0) params.putAll(parseParams(body));

            String expectedPin = appCtx != null ? getPin(appCtx) : "0000";
            String reqPin = headerPin.length() > 0 ? headerPin : (params.containsKey("pin") ? params.get("pin") : "");

            if ("/".equals(path) || "/index.html".equals(path)) {
                sendResp(sock, 200, "text/html; charset=utf-8", buildMobileHtml(reqPin.equals(expectedPin) ? reqPin : ""));
                return;
            }

            if (!expectedPin.equals(reqPin)) {
                sendResp(sock, 403, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"PIN incorrecto\"}");
                return;
            }

            if ("/api/status".equals(path)) {
                sendResp(sock, 200, "application/json; charset=utf-8", buildStatusJson());
                return;
            }

            if ("/api/diag".equals(path)) {
                String rep = appCtx != null ? KoupDiag.buildReport(appCtx) : "Sin contexto";
                sendResp(sock, 200, "text/plain; charset=utf-8", rep);
                return;
            }

            if ("POST".equalsIgnoreCase(method) && "/api/nav".equals(path)) {
                final String dest = params.containsKey("q") ? params.get("q").trim() : "";
                final String app = params.containsKey("app") ? params.get("app").trim() : "maps";
                if (dest.length() == 0) {
                    sendResp(sock, 400, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Escribe una dirección\"}");
                    return;
                }
                UI.post(new Runnable() {
                    public void run() {
                        if (actionHost != null) actionHost.onRemoteNav(dest, app);
                        else fallbackOpenNav(dest, app);
                    }
                });
                sendResp(sock, 200, "application/json; charset=utf-8", "{\"ok\":true,\"msg\":\"Destino enviado al Koup ✓\"}");
                return;
            }

            if ("POST".equalsIgnoreCase(method) && "/api/youtube".equals(path)) {
                final String url = params.containsKey("url") ? params.get("url").trim() : "";
                if (url.length() == 0) {
                    sendResp(sock, 400, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Pega un enlace de YouTube\"}");
                    return;
                }
                UI.post(new Runnable() {
                    public void run() {
                        if (actionHost != null) actionHost.onRemoteYoutube(url);
                        else if (appCtx != null) KoupSuite.openUrl(appCtx, url);
                    }
                });
                sendResp(sock, 200, "application/json; charset=utf-8", "{\"ok\":true,\"msg\":\"Video enviado a la pantalla ✓\"}");
                return;
            }

            if ("POST".equalsIgnoreCase(method) && "/api/cmd".equals(path)) {
                final String cmd = params.containsKey("c") ? params.get("c").trim() : "";
                UI.post(new Runnable() {
                    public void run() {
                        if (actionHost != null) actionHost.onRemoteCmd(cmd);
                        else fallbackCmd(cmd);
                    }
                });
                sendResp(sock, 200, "application/json; charset=utf-8", "{\"ok\":true,\"msg\":\"Comando ejecutado ✓\"}");
                return;
            }

            sendResp(sock, 404, "text/plain; charset=utf-8", "Not Found");
        } catch (Throwable ignored) {
        } finally {
            try { sock.close(); } catch (Throwable ignored) { }
        }
    }

    private static void fallbackOpenNav(String q, String app) {
        if (appCtx == null) return;
        try {
            Uri uri;
            if (q.startsWith("http://") || q.startsWith("https://") || q.startsWith("geo:")) {
                uri = Uri.parse(q);
            } else if ("waze".equals(app)) {
                uri = Uri.parse("https://waze.com/ul?q=" + Uri.encode(q) + "&navigate=yes");
            } else {
                uri = Uri.parse("google.navigation:q=" + Uri.encode(q));
            }
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            if ("waze".equals(app)) i.setPackage("com.waze");
            else if ("maps".equals(app) && !q.startsWith("http")) i.setPackage("com.google.android.apps.maps");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appCtx.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent fb = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)));
                fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                appCtx.startActivity(fb);
            } catch (Throwable ignored) { }
        }
    }

    private static void fallbackCmd(String cmd) {
        if (appCtx == null) return;
        AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
        if ("vol_up".equals(cmd) && am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
        else if ("vol_dn".equals(cmd) && am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
        else if ("gate".equals(cmd)) KoupHome.fireSlot(appCtx, 0, false);
        else if ("play".equals(cmd)) sendMediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        else if ("next".equals(cmd)) sendMediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT);
        else if ("prev".equals(cmd)) sendMediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    static void sendMediaKey(AudioManager am, int keyCode) {
        if (am == null || android.os.Build.VERSION.SDK_INT < 19) return;
        try {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        } catch (Throwable ignored) { }
    }

    private static String buildStatusJson() {
        boolean live = Obd.running() && Obd.status == Obd.LIVE;
        String rpm = (live && Obd.RPM.has()) ? Obd.RPM.text() : "—";
        String gear = (live && Obd.RPM.has()) ? KoupGT.estimateGear6MT(Obd.RPM.value, Obd.SPEED.has() ? Obd.SPEED.value : lastSpeedKmh) : "—";
        String cool = (live && Obd.COOLANT.has()) ? Obd.COOLANT.full() : "—";
        String volt = (live && Obd.VOLT.has()) ? Obd.VOLT.full() : "—";
        String fuel = (live && Obd.FUEL.has()) ? Obd.FUEL.full() : "—";
        String can = KiaCanSteer.hasFresh() ? KiaCanSteer.badgeText(appCtx) : "—";
        return "{"
            + "\"ok\":true,"
            + "\"speed\":" + Math.round(lastSpeedKmh) + ","
            + "\"obd\":" + (live ? "true" : "false") + ","
            + "\"rpm\":\"" + esc(rpm) + "\","
            + "\"gear\":\"" + esc(gear) + "\","
            + "\"coolant\":\"" + esc(cool) + "\","
            + "\"volt\":\"" + esc(volt) + "\","
            + "\"fuel\":\"" + esc(fuel) + "\","
            + "\"can\":\"" + esc(can) + "\","
            + "\"trip\":\"" + esc(KoupTrip.fmtDist()) + "\""
            + "}";
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String buildMobileHtml(String prefillPin) {
        return "<!doctype html><html lang='es'><head><meta charset='utf-8'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>"
            + "<title>Koup Connect · Kia Cerato Koup 2015</title><style>"
            + "body{margin:0;padding:16px;background:#070a10;color:#eef2f8;font-family:-apple-system,system-ui,sans-serif}"
            + ".c{background:#111723;border:1px solid #24314a;border-radius:16px;padding:14px;margin-bottom:12px}"
            + "h1{margin:0 0 2px;font-size:19px;color:#28c8ff}p.s{margin:0 0 10px;font-size:12px;color:#8aa0be}"
            + "input{width:100%;box-sizing:border-box;padding:12px;border-radius:10px;border:1px solid #2c3c5a;background:#0a0f18;color:#fff;font-size:15px;margin-bottom:8px}"
            + ".row{display:flex;gap:8px;flex-wrap:wrap}button{flex:1;min-width:92px;padding:12px 10px;border:0;border-radius:11px;font-weight:700;font-size:14px;color:#fff;background:#1d9bf0}"
            + "button.w{background:#33ccff;color:#06111e}button.r{background:#e3262f}button.g{background:#1f9d68}button.d{background:#1e293b}"
            + ".grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:8px}.tile{background:#0a0f18;border-radius:10px;padding:8px;text-align:center}"
            + ".v{font-size:16px;font-weight:800;color:#34d399}.l{font-size:10px;color:#8aa0be;margin-top:2px}"
            + "#msg{min-height:20px;font-size:13px;color:#34d399;margin:6px 0 0;font-weight:600}"
            + "</style></head><body>"
            + "<div class='c'><h1>Koup Connect</h1><p class='s'>Kia Cerato Koup 2015 · Puente Wi-Fi sin app</p>"
            + "<input id='pin' placeholder='PIN de 4 dígitos de la pantalla' value='" + esc(prefillPin) + "' inputmode='numeric' maxlength='4'>"
            + "<div id='msg'>Listo para controlar la pantalla del Koup</div></div>"
            + "<div class='c'><p class='s'>ENVIAR DESTINO A LA PANTALLA 9\"</p>"
            + "<input id='dest' placeholder='Ej: Costanera Center, Santiago o pega link de Maps/Waze'>"
            + "<div class='row'><button onclick=\"sendNav('maps')\">Google Maps</button>"
            + "<button class='w' onclick=\"sendNav('waze')\">Waze</button></div></div>"
            + "<div class='c'><p class='s'>ENVIAR VIDEO (SOLO ESTACIONADO)</p>"
            + "<input id='yt' placeholder='Pega enlace de YouTube'>"
            + "<div class='row'><button class='r' onclick='sendYt()'>Abrir en YouTube del auto</button></div></div>"
            + "<div class='c'><p class='s'>CONTROL REMOTO RÁPIDO</p>"
            + "<div class='row' style='margin-bottom:8px'>"
            + "<button class='d' onclick=\"cmd('prev')\">⏮</button>"
            + "<button class='g' onclick=\"cmd('play')\">⏯ Play</button>"
            + "<button class='d' onclick=\"cmd('next')\">⏭</button></div>"
            + "<div class='row' style='margin-bottom:8px'>"
            + "<button class='d' onclick=\"cmd('vol_dn')\">Vol -</button>"
            + "<button class='d' onclick=\"cmd('vol_up')\">Vol +</button>"
            + "<button class='g' onclick=\"cmd('gate')\">Portón</button></div>"
            + "<div class='row'><button onclick=\"cmd('gemini')\">✦ Gemini</button>"
            + "<button class='r' onclick=\"cmd('cam')\">Cám Mercedes</button></div></div>"
            + "<div class='c'><p class='s'>TELEMETRÍA EN VIVO DEL KOUP</p><div class='grid'>"
            + "<div class='tile'><div class='v' id='s_spd'>0</div><div class='l'>KM/H</div></div>"
            + "<div class='tile'><div class='v' id='s_rpm'>—</div><div class='l'>RPM / 6MT</div></div>"
            + "<div class='tile'><div class='v' id='s_tmp'>—</div><div class='l'>REFRIG.</div></div>"
            + "<div class='tile'><div class='v' id='s_bat'>—</div><div class='l'>BATERÍA</div></div>"
            + "<div class='tile'><div class='v' id='s_ful'>—</div><div class='l'>BENCINA</div></div>"
            + "<div class='tile'><div class='v' id='s_trp'>0 km</div><div class='l'>VIAJE</div></div>"
            + "</div></div>"
            + "<div class='c'><p class='s'>DIAGNÓSTICO DE HARDWARE DE LA RADIO</p>"
            + "<div class='row' style='margin-bottom:8px'><button class='d' onclick='loadDiag()'>Leer datos de la radio</button>"
            + "<button class='g' onclick='copyDiag()'>Copiar texto</button></div>"
            + "<pre id='diag' style='display:none;white-space:pre-wrap;font-size:11px;background:#0a0f18;padding:10px;border-radius:10px;color:#cbd5e1;margin:0'></pre></div><script>"
            + "function P(){return document.getElementById('pin').value.trim();}"
            + "function M(t,e){var m=document.getElementById('msg');m.style.color=e?'#ff5a65':'#34d399';m.textContent=t;}"
            + "function post(u,d){fetch(u,{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded','X-Koup-Pin':P()},body:d})"
            + ".then(r=>r.json()).then(j=>M(j.ok?j.msg:j.error,!j.ok)).catch(()=>M('Error de red con la radio',1));}"
            + "function sendNav(a){var q=document.getElementById('dest').value.trim();if(!q){M('Escribe una dirección',1);return;}post('/api/nav','app='+a+'&q='+encodeURIComponent(q));}"
            + "function sendYt(){var u=document.getElementById('yt').value.trim();if(!u){M('Pega un enlace',1);return;}post('/api/youtube','url='+encodeURIComponent(u));}"
            + "function cmd(c){post('/api/cmd','c='+encodeURIComponent(c));}"
            + "function loadDiag(){fetch('/api/diag?pin='+P()).then(r=>r.text()).then(t=>{var d=document.getElementById('diag');d.style.display='block';d.textContent=t;M('Diagnóstico cargado ✓');}).catch(()=>M('Error al leer diagnóstico',1));}"
            + "function copyDiag(){var t=document.getElementById('diag').textContent;if(!t){loadDiag();return;}if(navigator.clipboard){navigator.clipboard.writeText(t).then(()=>M('Copiado al portapapeles ✓'));}else{M('Mantén presionado el texto para copiar');}}"
            + "function poll(){var p=P();if(p.length!=4)return;fetch('/api/status?pin='+p).then(r=>r.json()).then(j=>{if(!j.ok)return;"
            + "document.getElementById('s_spd').textContent=j.speed;"
            + "document.getElementById('s_rpm').textContent=j.rpm+(j.gear!='—'?' ('+j.gear+')':'');"
            + "document.getElementById('s_tmp').textContent=j.coolant;"
            + "document.getElementById('s_bat').textContent=j.volt;"
            + "document.getElementById('s_ful').textContent=j.fuel;"
            + "document.getElementById('s_trp').textContent=j.trip;}).catch(()=>{});}"
            + "setInterval(poll,2000);poll();"
            + "</script></body></html>";
    }

    private static void sendResp(Socket s, int code, String ct, String body) throws Exception {
        byte[] b = body.getBytes("UTF-8");
        String st = code == 200 ? "OK" : code == 403 ? "Forbidden" : code == 400 ? "Bad Request" : "Not Found";
        String hdr = "HTTP/1.1 " + code + " " + st + "\r\n"
            + "Content-Type: " + ct + "\r\n"
            + "Content-Length: " + b.length + "\r\n"
            + "Connection: close\r\n\r\n";
        OutputStream os = s.getOutputStream();
        os.write(hdr.getBytes("US-ASCII"));
        os.write(b);
        os.flush();
    }

    private static HashMap<String, String> parseParams(String q) {
        HashMap<String, String> m = new HashMap<String, String>();
        if (q == null || q.length() == 0) return m;
        for (String pair : q.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            try {
                String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                m.put(k, v);
            } catch (Throwable ignored) { }
        }
        return m;
    }

    /** Encuentra la mejor IP IPv4 local (Wi-Fi o Hotspot del celular). */
    static String localIp() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName() != null ? ni.getName().toLowerCase(Locale.US) : "";
                for (InetAddress ia : Collections.list(ni.getInetAddresses())) {
                    if (ia instanceof Inet4Address && !ia.isLoopbackAddress() && ia.isSiteLocalAddress()) {
                        String ip = ia.getHostAddress();
                        if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) return ip;
                        if (fallback == null) fallback = ip;
                    }
                }
            }
        } catch (Throwable ignored) { }
        return fallback != null ? fallback : "192.168.43.1";
    }

    static String connectUrl(Context c) {
        return "http://" + localIp() + ":" + PORT + "/?pin=" + getPin(c);
    }

    /** Diálogo táctil con código QR escaneable, URL, PIN de 4 dígitos y control ON/OFF. */
    static void showDialog(final Context ctx, final float s, final int dlgTheme) {
        if (!isEnabled(ctx)) setEnabled(ctx, true);
        else if (!isRunning()) start(ctx, actionHost);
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
        tc.addView(tv(ctx, s, "KOUP CONNECT · PUENTE WI-FI CON TU CELULAR", 15.5f, Main.TEXT, true));
        tc.addView(tv(ctx, s, "Sin instalar apps en el celular · Envía direcciones de Maps/Waze, YouTube y controla la pantalla", 11.2f, KoupGT.AA_CYAN, false));
        hdr.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } } });
        hdr.addView(close, new LinearLayout.LayoutParams(px(38, s), px(34, s)));
        root.addView(hdr);

        LinearLayout mid = new LinearLayout(ctx);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = px(12, s);

        final ImageView qrImg = new ImageView(ctx);
        int qrPx = px(176, s);
        qrImg.setPadding(px(8, s), px(8, s), px(8, s), px(8, s));
        qrImg.setBackground(round(Color.WHITE, 14, s, 0));
        mid.addView(qrImg, new LinearLayout.LayoutParams(qrPx, qrPx));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(px(16, s), 0, 0, 0);

        final TextView statusTv = tv(ctx, s, "", 12f, KoupGT.AA_MINT, true);
        final TextView urlTv = tv(ctx, s, "", 14.5f, Main.TEXT, true);
        urlTv.setPadding(0, px(6, s), 0, px(4, s));
        final TextView pinTv = tv(ctx, s, "", 18f, 0xFFFFC940, true);
        TextView tip = tv(ctx, s, "1) Conecta esta pantalla al Hotspot de tu celular (o al mismo Wi-Fi).\n2) Escanea el código QR con la cámara del celular.\n3) Escribe cualquier dirección y toca Google Maps o Waze: se abre al instante en tu Koup.", 11.8f, Main.SOFT, false);
        tip.setSingleLine(false);
        tip.setPadding(0, px(8, s), 0, px(10, s));

        info.addView(statusTv);
        info.addView(urlTv);
        info.addView(pinTv);
        info.addView(tip);

        final LinearLayout btns = new LinearLayout(ctx);
        final TextView bToggle = pillBtn(ctx, s, "", 0xFF1F9D68, Color.WHITE);
        final TextView bPin = pillBtn(ctx, s, "Nuevo PIN", Main.BTN, Main.TEXT);
        btns.addView(bToggle, new LinearLayout.LayoutParams(-2, px(36, s)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, px(36, s));
        plp.leftMargin = px(8, s);
        btns.addView(bPin, plp);
        info.addView(btns);
        mid.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(mid, mlp);

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            public void run() {
                boolean on = isEnabled(ctx);
                String ip = localIp();
                String pin = getPin(ctx);
                String fullUrl = "http://" + ip + ":" + PORT + "/?pin=" + pin;
                statusTv.setText(on ? "SERVIDOR ACTIVO EN PUERTO " + PORT : "SERVIDOR PAUSADO");
                statusTv.setTextColor(on ? KoupGT.AA_MINT : 0xFFF59E0B);
                urlTv.setText("http://" + ip + ":" + PORT);
                pinTv.setText("PIN: " + pin);
                bToggle.setText(on ? "Koup Connect: ON" : "Koup Connect: OFF");
                bToggle.setBackground(round(on ? 0xFF1F9D68 : Main.BTN, 10, s, 0));
                bToggle.setTextColor(on ? Color.WHITE : Main.TEXT);
                Bitmap bmp = makeQrBitmap(fullUrl, Math.max(220, qrPx));
                if (bmp != null) qrImg.setImageBitmap(bmp);
            }
        };

        bToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setEnabled(ctx, !isEnabled(ctx));
                refresh[0].run();
            }
        });
        bPin.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                regeneratePin(ctx);
                refresh[0].run();
                Toast.makeText(ctx, "Nuevo PIN generado", Toast.LENGTH_SHORT).show();
            }
        });

        refresh[0].run();
        AlertDialog d = new AlertDialog.Builder(ctx, dlgTheme).setView(root).create();
        ref[0] = d;
        Dlg.track(d);
        d.show();
    }

    // ───────────────────────── Generador QR ISO/IEC 18004 Versión 3-L (29×29) 100 % puro Java ─────────────────────────

    private static final int[] RS15 = {29, 196, 111, 163, 112, 74, 10, 105, 105, 139, 132, 151, 32, 134, 26};
    private static final int FORMAT_L_MASK0 = 0x77C4;

    static Bitmap makeQrBitmap(String text, int sizePx) {
        try {
            boolean[][] m = encodeQrV3L(text);
            int n = m.length;
            int quiet = 4;
            int total = n + quiet * 2;
            int scale = Math.max(4, sizePx / total);
            int side = total * scale;
            int[] pixels = new int[side * side];
            for (int i = 0; i < pixels.length; i++) pixels[i] = Color.WHITE;
            for (int r = 0; r < n; r++) {
                for (int c = 0; c < n; c++) {
                    if (!m[r][c]) continue;
                    int y0 = (r + quiet) * scale;
                    int x0 = (c + quiet) * scale;
                    for (int dy = 0; dy < scale; dy++) {
                        int rowOff = (y0 + dy) * side + x0;
                        for (int dx = 0; dx < scale; dx++) pixels[rowOff + dx] = 0xFF0A0F1A;
                    }
                }
            }
            return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean[][] encodeQrV3L(String text) throws Exception {
        byte[] raw = text.getBytes("UTF-8");
        int len = Math.min(53, raw.length); // Capacidad exacta Versión 3-L en modo Byte = 53 bytes
        int[] data = new int[55];
        int bitPos = 0;
        // Mode = 0100 (Byte), Count = 8 bits
        putBits(data, bitPos, 0x4, 4); bitPos += 4;
        putBits(data, bitPos, len, 8); bitPos += 8;
        for (int i = 0; i < len; i++) { putBits(data, bitPos, raw[i] & 0xFF, 8); bitPos += 8; }
        // Terminator (hasta 4 bits de ceros)
        int term = Math.min(4, 55 * 8 - bitPos);
        bitPos += term;
        if ((bitPos & 7) != 0) bitPos += 8 - (bitPos & 7);
        int byteIdx = bitPos / 8;
        int[] pad = {0xEC, 0x11};
        int pi = 0;
        while (byteIdx < 55) { data[byteIdx++] = pad[pi]; pi ^= 1; }

        int[] ec = rsEncode15(data);
        int[] codewords = new int[70];
        System.arraycopy(data, 0, codewords, 0, 55);
        System.arraycopy(ec, 0, codewords, 55, 15);

        int n = 29;
        boolean[][] mod = new boolean[n][n];
        boolean[][] fn = new boolean[n][n];

        // Finder patterns + separators
        drawFinder(mod, fn, 0, 0);
        drawFinder(mod, fn, 0, n - 7);
        drawFinder(mod, fn, n - 7, 0);
        // Alignment pattern V3 en (22, 22)
        for (int dr = -2; dr <= 2; dr++) {
            for (int dc = -2; dc <= 2; dc++) {
                int r = 22 + dr, c = 22 + dc;
                fn[r][c] = true;
                int dist = Math.max(Math.abs(dr), Math.abs(dc));
                mod[r][c] = (dist == 0 || dist == 2);
            }
        }
        // Timing patterns
        for (int i = 8; i < n - 8; i++) {
            fn[6][i] = true; mod[6][i] = (i % 2 == 0);
            fn[i][6] = true; mod[i][6] = (i % 2 == 0);
        }
        // Dark module fijo + reserva de bits de formato
        fn[4 * 3 + 9][8] = true; mod[4 * 3 + 9][8] = true;
        placeFormat(mod, fn, FORMAT_L_MASK0);

        // Colocación de bits en zigzag + máscara 0: (r + c) % 2 == 0
        int cwBit = 0;
        int totalBits = codewords.length * 8;
        boolean upward = true;
        for (int col = n - 1; col >= 1; col -= 2) {
            if (col == 6) col--;
            for (int step = 0; step < n; step++) {
                int r = upward ? (n - 1 - step) : step;
                for (int dx = 0; dx < 2; dx++) {
                    int c = col - dx;
                    if (fn[r][c]) continue;
                    boolean dark = false;
                    if (cwBit < totalBits) {
                        int b = (codewords[cwBit >> 3] >> (7 - (cwBit & 7))) & 1;
                        dark = (b == 1);
                        cwBit++;
                    }
                    if (((r + c) & 1) == 0) dark = !dark;
                    mod[r][c] = dark;
                }
            }
            upward = !upward;
        }
        return mod;
    }

    private static void putBits(int[] buf, int bitPos, int val, int count) {
        for (int i = 0; i < count; i++) {
            int bit = (val >> (count - 1 - i)) & 1;
            if (bit == 1) {
                int p = bitPos + i;
                buf[p >> 3] |= (1 << (7 - (p & 7)));
            }
        }
    }

    private static int[] rsEncode15(int[] data) {
        int[] rem = new int[15];
        for (int b : data) {
            int factor = b ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, 14);
            rem[14] = 0;
            for (int j = 0; j < 15; j++) rem[j] ^= gfMul(RS15[j], factor);
        }
        return rem;
    }

    private static int gfMul(int a, int b) {
        int r = 0;
        while (b != 0) {
            if ((b & 1) != 0) r ^= a;
            a <<= 1;
            if ((a & 0x100) != 0) a ^= 0x11D;
            b >>= 1;
        }
        return r;
    }

    private static void drawFinder(boolean[][] mod, boolean[][] fn, int top, int left) {
        int n = mod.length;
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = top + dr, c = left + dc;
                if (r < 0 || r >= n || c < 0 || c >= n) continue;
                fn[r][c] = true;
                if (dr == -1 || dr == 7 || dc == -1 || dc == 7) {
                    mod[r][c] = false;
                } else {
                    int d = Math.max(Math.abs(dr - 3), Math.abs(dc - 3));
                    mod[r][c] = (d == 0 || d == 1 || d == 3);
                }
            }
        }
    }

    private static void placeFormat(boolean[][] mod, boolean[][] fn, int fmt) {
        int n = mod.length;
        // Copia 1 alrededor de esquina superior izquierda
        for (int i = 0; i <= 5; i++) { fn[8][i] = true; mod[8][i] = ((fmt >> (14 - i)) & 1) != 0; }
        fn[8][7] = true; mod[8][7] = ((fmt >> 8) & 1) != 0;
        fn[8][8] = true; mod[8][8] = ((fmt >> 7) & 1) != 0;
        fn[7][8] = true; mod[7][8] = ((fmt >> 6) & 1) != 0;
        for (int i = 9; i < 15; i++) { fn[14 - i][8] = true; mod[14 - i][8] = ((fmt >> (14 - i)) & 1) != 0; }
        // Copia 2 abajo-izq y arriba-der
        for (int i = 0; i < 7; i++) { fn[n - 1 - i][8] = true; mod[n - 1 - i][8] = ((fmt >> (14 - i)) & 1) != 0; }
        for (int i = 7; i < 15; i++) { fn[8][n - 15 + i] = true; mod[8][n - 15 + i] = ((fmt >> (14 - i)) & 1) != 0; }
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
