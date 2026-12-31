package com.stradaos.launcher;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Centro integral «Mi Auto · Kia Cerato Koup 2015» (estilo MPH-OS / cabina OEM) en 6 pestañas táctiles:
 *  0. Mi Koup      — Ficha oficial Nu 2.0L MPI G4NA, aceites, 32 psi, torque 88–107 N·m.
 *  1. Relojes      — Telemetría OBD-II en vivo con barras de progreso (RPM, Refrig., Batería, Carga, Mariposa, Combustible).
 *  2. Viajes       — Computador de viaje GPS (distancia km, vel. máx., vel. promedio, tiempo en marcha + reiniciar).
 *  3. Salud y Serv.— Diagnóstico rápido de salud (batería, temp, RAM libre, Anti-Corte Tidal) y mantenimientos del manual.
 *  4. Diagnóstico  — Buscador unificado de Fusibles Interior, Fusibles Motor Nu 2.0 y 19 códigos Kia G4NA + Escáner OBD.
 *  5. Apps / Cám   — Google Gemini Voz, YouTube, CarPlay, Cámara Mercedes 1080p Parktronic y Anti-Corte Tidal.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupTaller {
    private KoupTaller() { }

    static final int TAB_SPECS = 0;
    static final int TAB_GAUGES = 1;
    static final int TAB_TRIPS = 2;
    static final int TAB_HEALTH = 3;
    static final int TAB_DIAG = 4;
    static final int TAB_APPS = 5;

    interface Host {
        void openObdPanel();
        void openObdSettings();
        void openMaintSettings();
        void openMercedesCam();
        void openFactoryCamWithGuides();
        void openAndroidAutoBoosted();
        void openGemini();
        void openYouTube();
        void openCarPlayBoosted();
        void openTidalBoosted();
        void openDspPanel();
        void openSuitePanel();
        void openHomePanel();
        void openConnectPanel();
    }

    private static final String[][] SPECS = {
        {"Vehículo", "Kia Cerato Koup 2015 (Generación YD)"},
        {"Motor", "Nu 2.0L MPI DOHC 16V (G4NA) · Distribución por cadena"},
        {"Computador (ECU)", "Continental SIM2K-241 (sin módulo TCM 0x7E1 en caja manual)"},
        {"Transmisión", "Manual 6 velocidades (6MT · caja M6CF3)"},
        {"Aceite de motor", "4,0 L (drenado y llenado) · SAE 5W-20 o 5W-30 API SM+ / ILSAC GF-4+ / ACEA A5 (pág. 8-6)"},
        {"Aceite caja manual 6MT", "1,9 a 2,0 L · API GL-4 SAE 75W-85 (pág. 8-6)"},
        {"Refrigerante", "6,0 L · Base etilenglicol para radiador de aluminio (pág. 8-6)"},
        {"Líquido frenos / embrague", "0,7 a 0,8 L · DOT-3 o DOT-4 (depósito compartido, pág. 8-7)"},
        {"Neumáticos OEM", "215/45R17 (llanta 7,0J×17) · Presión 32 psi (2,2 bar) en frío las 4 ruedas (pág. 8-5)"},
        {"Torque pernos de rueda", "88 a 107 N·m (9 a 11 kg·m / 65 a 79 lb·pie, pág. 8-5)"},
        {"Combustible", "Gasolina sin plomo 93–97 RON (óptimo 95+ RON) · Estanque 50 L (pág. 1-3)"},
        {"Pesos y maletero", "Peso en orden de marcha 1.284 kg · PBV 1.760 kg · Maletero 421 L"},
    };

    private static final String[][] FUSES_INTERIOR = {
        {"MEMORIA · Int. (I-01)", "7,5A", "Pág. 7-64", "Puerto OBD-II (Pin 16 alimentación), tablero de instrumentos, BCM, TPMS, módulo A/C, fotosensor.", "U0100 · U0155 · B1603"},
        {"MDPS · Int. (I-02)", "7,5A", "Pág. 7-64", "Módulo de dirección eléctrica asistida EPS / MDPS y modos Flex Steer.", "C1604 · C1259 · C1290 · U0131"},
        {"INT. FRENO · Int. (I-03)", "10A", "Pág. 7-65", "Interruptor del pedal de freno (crítico para ESC, Control Crucero y corte de acelerador).", "P0504 · C1513"},
        {"ENC1 / IG1 · Int. (I-04)", "20A", "Pág. 7-64", "Alimentación contacto hacia caja de fusibles del motor (ECU 3, ABS 3).", "U0121 · P0562"},
        {"INICIO / START · Int. (I-05)", "7,5A", "Pág. 7-65", "Relé de arranque, ECM, módulo llave Smart / inmovilizador.", "P0615"},
        {"AIRBAG / SRS · Int. (I-06)", "15A", "Pág. 7-65", "Módulo de control SRS Airbags y pretensores de cinturones.", "B1102 · B1346"},
        {"A/A Climatizador · Int. (I-07)", "7,5A", "Pág. 7-63", "Módulo de control FATC / climatizador, ionizador y relé del ventilador.", "B1208 · B1242"},
        {"MÓDULO 1 · Int. (I-08)", "10A", "Pág. 7-63", "BCM, llave Smart, audio/navegación y espejos exteriores.", "B1603 · U1112"},
        {"MÓDULO 3 · Int. (I-09)", "7,5A", "Pág. 7-64", "Tablero de instrumentos (alimentación bajo contacto).", "U0155"},
        {"PDM 1 Smart Key · Int. (I-10)", "20A", "Pág. 7-65", "Módulo de potencia llave inteligente / botón Start-Stop.", "P1690"},
    };

    private static final String[][] FUSES_ENGINE = {
        {"ECU 4 · Motor PCB (E-01)", "15A", "Pág. 7-70", "PCM Continental SIM2K-241 y etapa de potencia del cuerpo de aceleración electrónico (ETC).", "P2101 · P2106 · P2110 · P2118 · P0605"},
        {"ECU 2 · Motor PCB (E-02)", "10A", "Pág. 7-70", "Alimentación lógica principal PCM SIM2K-241 (Nu 2.0 MPI).", "U0100 · P0562"},
        {"SENSOR 2 · Motor PCB (E-03)", "10A", "Pág. 7-70", "Sondas O2 (arriba/abajo), solenoide admisión variable VIS, válvulas OCV 1/2 (CVVT), purga EVAP y C/FAN HI.", "P0135 · P0141 · P0076 · P0011 · P0014 · P0444"},
        {"SENSOR 1 · Motor PCB (E-04)", "10A", "Pág. 7-70", "Sensores de posición de árbol de levas CMP 1 y 2 (admisión y escape Nu 2.0 MPI).", "P0340 · P0341 · P0365 · P0366"},
        {"INYECTOR · Motor PCB (E-05)", "10A", "Pág. 7-70", "Inyectores riel MPI 1-4, relé bomba de combustible y relé compresor A/A.", "P0201 · P0202 · P0203 · P0204 · P0230"},
        {"Bobina ENC 1 · Motor PCB (E-06)", "20A", "Pág. 7-70", "Bobinas de encendido individuales COP 1-4 y condensador antiparasitario.", "P0300 · P0301-P0304 · P0351-P0354"},
        {"BOMBA COMBUST. · Motor (E-07)", "15A", "Pág. 7-70", "Relé PCB N°3 de la bomba eléctrica de bencina en el estanque.", "P0230 · P0171"},
        {"COMP A/A · Motor PCB (E-08)", "10A", "Pág. 7-70", "Relé PCB N°2 del embrague del compresor de aire acondicionado.", "P0645"},
        {"ABS 3 / ESC · Motor (E-09)", "10A", "Pág. 7-67", "Módulo de control ABS / ESC y sensor de guiñada.", "C1102 · C1200 · C1513 · U0121"},
        {"B/UP LAMP 6MT · Motor (E-10)", "10A", "Pág. 7-67", "Interruptor de luz de marcha atrás en caja manual 6MT M6CF3.", "B1620"},
    };

    private static final String[][] KIA_DTCS = {
        {"P2101", "3", "Actuador mariposa electrónica (ETC)", "Revisa hollín en mariposa (motor apagado), fusible ECU 4 (15A, pág. 7-70) y conector de 6 pines."},
        {"P2138", "3", "Correlación sensores pedal acelerador (APP1/APP2)", "Revisa humedad/pines en conector del pedal. Si usas PedalBox, desconéctalo para probar directo. Fusibles ECU 4 (15A) / ECU 2 (10A)."},
        {"P0335", "3", "Sensor posición cigüeñal (CKP) — típico G4NA en caliente", "Provoca caída del tacómetro a 0 o falla al arrancar en caliente. Revisar sensor CKP trasero del bloque (usar repuesto Kia OEM)."},
        {"P0300", "3", "Fallas de encendido múltiples cilindros (Misfire)", "Si Check Engine parpadea, no exigir el motor. Revisa bujías, fusible Bobina ENC 1 (20A), INYECTOR (10A) y BOMBA (15A)."},
        {"P0507", "2", "Ralentí más alto de lo esperado (> 800 rpm caliente)", "El Nu 2.0 regula ralentí con la mariposa ETC. Revisa fugas de vacío/PCV y haz reaprendizaje ETC en caliente (> 80 °C)."},
        {"P0504", "2", "Interruptor pedal de freno A/B", "Muy común en Kia YD: apaga Control Crucero y enciende ESC. Revisa fusible INT. FRENO (10A, pág. 7-65) y goma tope del pedal."},
        {"P0135", "2", "Calefactor sonda O2 delantera (B1S1)", "Antes de cambiar sonda: revisa fusible SENSOR 2 (10A, pág. 7-70) y confirma 12 V con contacto ON."},
        {"P0141", "2", "Calefactor sonda O2 trasera (B1S2)", "Comparte alimentación con fusible SENSOR 2 (10A, pág. 7-70). Revisa cable bajo chasis cerca del escape."},
        {"P0076", "2", "Solenoide admisión variable (VIS — Nu 2.0)", "Revisa fusible SENSOR 2 (10A, pág. 7-70) y conector del solenoide VIS detrás del múltiple de admisión."},
        {"P0011", "2", "Variador D-CVVT admisión (OCV 1)", "Revisa nivel y viscosidad aceite (5W-20/5W-30, 4,0 L, pág. 8-6) y fusible SENSOR 2 (10A, pág. 7-70)."},
        {"P0014", "2", "Variador D-CVVT escape (OCV 2)", "Revisa nivel de aceite 5W-20/5W-30, filtro malla de válvula OCV escape y fusible SENSOR 2 (10A, pág. 7-70)."},
        {"P0340", "2", "Sensor árbol de levas admisión (CMP 1)", "Tarda más en arrancar. Revisa fusible SENSOR 1 (10A, pág. 7-70) y conector de 3 pines en tapa de válvulas."},
        {"P0444", "1", "Válvula solenoide purga EVAP abierta", "Revisa fusible SENSOR 2 (10A, pág. 7-70) y resistencia de la válvula (~20–30 Ω)."},
        {"C1102", "1", "Voltaje bajo batería en módulo ABS / ESC", "Frecuente por arranque con batería baja. Medir >= 12,4 V reposo y >= 13,8 V cargando. Fusible ABS 3 (10A, pág. 7-67)."},
        {"C1604", "1", "Subtensión en dirección eléctrica MDPS", "Verifica batería, bornes limpios y fusible interior MDPS (7,5A, pág. 7-64)."},
        {"B1603", "1", "Subtensión/comunicación CAN carrocería (BCM)", "Revisa batería y fusibles interiores MEMORIA (7,5A) y MÓDULO 1 (10A) en págs. 7-63/7-64."},
        {"U1112", "1", "Comunicación LIN sensor de batería (IBS)", "Revisa apriete del borne negativo de la batería y el conector pequeño del sensor IBS. Fusible MEMORIA (7,5A)."},
        {"B1208", "1", "Compuerta mezcla temperatura A/C (FATC)", "Prueba frío/calor a tope y revisa batería + fusible interior A/A (7,5A, pág. 7-63)."},
        {"B1242", "1", "Compuerta distribución aire A/C (FATC)", "Revisa filtro de polen tras la guantera (hojas) y fusible interior A/A (7,5A, pág. 7-63)."},
    };

    static void show(final Context ctx, final float s, final int dlgTheme, final Host host) {
        show(ctx, s, dlgTheme, host, TAB_SPECS);
    }

    static void show(final Context ctx, final float s, final int dlgTheme, final Host host, int initialTab) {
        final AlertDialog[] ref = new AlertDialog[1];
        final int[] curTab = {initialTab < 0 ? 0 : initialTab > 5 ? 0 : initialTab};

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Main.BG);
        int pad = px(16, s);
        root.setPadding(pad, px(12, s), pad, px(12, s));

        // ── Cabecera estilo cabina OEM ──
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(tv(ctx, s, "MI AUTO · KIA CERATO KOUP 2015", 16.5f, Main.TEXT, true));
        titleCol.addView(tv(ctx, s, "Nu 2.0L MPI (G4NA) · 6MT · SIM2K-241 · 100 % sin internet", 11.5f, Main.MUTED, false));
        head.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        TextView closeBtn = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
            }
        });
        head.addView(closeBtn, new LinearLayout.LayoutParams(px(40, s), px(34, s)));
        root.addView(head);

        // ── 6 pestañas táctiles (estilo MPH-OS + Lab I+D) ──
        final String[] tabNames = {"Mi Koup", "Relojes", "Viajes", "Salud", "Diagnóstico", "Apps / I+D"};
        final TextView[] tabViews = new TextView[tabNames.length];
        LinearLayout tabBar = new LinearLayout(ctx);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(-1, -2);
        tblp.topMargin = px(10, s);
        tblp.bottomMargin = px(10, s);

        final EditText search = new EditText(ctx);
        search.setHint("Buscar fusible, componente o código Kia (ej. ECU 4, SENSOR 2, P2101, freno…)");
        search.setSingleLine(true);
        search.setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * s * Main.FONT);
        search.setTextColor(Main.TEXT);
        search.setHintTextColor(Main.MUTED);
        search.setPadding(px(12, s), px(8, s), px(12, s), px(8, s));
        search.setBackground(round(Main.INNER, 10, s, Main.LIGHT ? 0x1A000000 : 0x22FFFFFF));
        search.setVisibility(View.GONE);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.bottomMargin = px(8, s);

        final ScrollView scroll = new ScrollView(ctx);
        final LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = new Runnable() {
            public void run() {
                for (int i = 0; i < tabViews.length; i++) {
                    boolean active = i == curTab[0];
                    tabViews[i].setBackground(round(active ? KoupGT.AA_BLUE : Main.BTN, 10, s, 0));
                    tabViews[i].setTextColor(active ? Color.WHITE : Main.SOFT);
                }
                search.setVisibility(curTab[0] == TAB_DIAG ? View.VISIBLE : View.GONE);
                String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.US) : "";
                content.removeAllViews();
                if (curTab[0] == TAB_SPECS) renderSpecs(ctx, s, content);
                else if (curTab[0] == TAB_GAUGES) renderGauges(ctx, s, content, ref, host, renderRef[0]);
                else if (curTab[0] == TAB_TRIPS) renderTrips(ctx, s, content, renderRef[0]);
                else if (curTab[0] == TAB_HEALTH) renderHealth(ctx, s, content, ref, host);
                else if (curTab[0] == TAB_DIAG) renderDiagAndFuses(ctx, s, content, q, ref, host);
                else renderAppsAndCam(ctx, s, content, ref, host);
                scroll.scrollTo(0, 0);
            }
        };

        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            TextView tb = tv(ctx, s, tabNames[i], 12f, Main.SOFT, true);
            tb.setGravity(Gravity.CENTER);
            tb.setPadding(px(4, s), px(9, s), px(4, s), px(9, s));
            tb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (curTab[0] != idx) {
                        curTab[0] = idx;
                        search.setText("");
                        renderRef[0].run();
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = px(5, s);
            tabBar.addView(tb, lp);
            tabViews[i] = tb;
        }
        root.addView(tabBar, tblp);
        root.addView(search, slp);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) { }
            public void onTextChanged(CharSequence cs, int a, int b, int c) { renderRef[0].run(); }
            public void afterTextChanged(Editable e) { }
        });

        renderRef[0].run();

        final android.os.Handler liveH = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable liveTick = new Runnable() {
            public void run() {
                if (ref[0] == null || !ref[0].isShowing()) return;
                if (curTab[0] == TAB_GAUGES && Obd.running()) {
                    int sy = scroll.getScrollY();
                    content.removeAllViews();
                    renderGauges(ctx, s, content, ref, host, renderRef[0]);
                    scroll.scrollTo(0, sy);
                }
                liveH.postDelayed(this, 600);
            }
        };

        AlertDialog d = new AlertDialog.Builder(ctx, dlgTheme).setView(root).create();
        ref[0] = d;
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface di) { liveH.removeCallbacks(liveTick); }
        });
        d.show();
        liveH.postDelayed(liveTick, 600);
        try {
            if (d.getWindow() != null) {
                int sw = ctx.getResources().getDisplayMetrics().widthPixels;
                int sh = ctx.getResources().getDisplayMetrics().heightPixels;
                d.getWindow().setLayout(Math.round(sw * 0.92f), Math.round(sh * 0.90f));
            }
        } catch (Throwable ignored) { }
    }

    private static void renderSpecs(Context ctx, float s, LinearLayout out) {
        for (String[] row : SPECS) {
            LinearLayout card = cardBox(ctx, s, 0);
            card.addView(tv(ctx, s, row[0].toUpperCase(Locale.US), 10.5f, KoupGT.AA_CYAN, true));
            TextView val = tv(ctx, s, row[1], 13.5f, Main.TEXT, false);
            val.setSingleLine(false);
            val.setPadding(0, px(3, s), 0, 0);
            card.addView(val);
            out.addView(card, cardLp(s));
        }
    }

    /** Pestaña 1: Relojes / Telemetría en vivo + Shift Light 6MT + Botón Modo Demo OBD-II. */
    private static void renderGauges(final Context ctx, float s, LinearLayout out, final AlertDialog[] ref, final Host host, final Runnable refresh) {
        boolean live = Obd.running() && Obd.status == Obd.LIVE;
        boolean demo = Obd.isDemoActive(ctx);
        LinearLayout top = cardBox(ctx, s, live ? KoupGT.AA_MINT : KoupGT.AA_CYAN);
        top.addView(tv(ctx, s, demo
            ? "MODO DEMO OBD-II ACTIVO · SIMULADOR EN VIVO"
            : (live ? "TELEMETRÍA EN VIVO · NU 2.0L G4NA (6MT)" : "RELOJES DE MOTOR · ESPERANDO ADAPTADOR OBD-II"),
            12, live ? KoupGT.AA_MINT : KoupGT.AA_CYAN, true));
        TextView desc = tv(ctx, s, demo
            ? "Simulando motor Nu 2.0L, Shift Light 6MT y volante CAN dinámico en la Cámara Mercedes. Desactívalo cuando conectes tu ELM327 real."
            : (live
                ? "Lecturas en tiempo real desde la ECU Continental SIM2K-241."
                : "Conecta un adaptador ELM327 Bluetooth/USB o activa «Probar Modo Demo» para ver todos los relojes, Shift Light 6MT y guías Mercedes dinámicas ahora mismo."),
            12f, Main.SOFT, false);
        desc.setSingleLine(false);
        desc.setPadding(0, px(4, s), 0, px(8, s));
        top.addView(desc);

        // Barra Shift Light 6MT en vivo
        KoupGT.ShiftLightBar shiftBar = new KoupGT.ShiftLightBar(ctx, Main.LIGHT, s);
        shiftBar.update(live, Obd.RPM.has() ? Obd.RPM.value : Float.NaN, Obd.SPEED.has() ? Obd.SPEED.value : Float.NaN);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, px(24, s));
        slp.bottomMargin = px(8, s);
        top.addView(shiftBar, slp);

        LinearLayout btns = new LinearLayout(ctx);
        TextView bObd = pillBtn(ctx, s, live ? "Abrir Panel Completo OBD" : "Conectar ELM327 Real", KoupGT.AA_BLUE, Color.WHITE);
        bObd.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) { if (Obd.running()) host.openObdPanel(); else host.openObdSettings(); }
            }
        });
        btns.addView(bObd, new LinearLayout.LayoutParams(-2, px(36, s)));

        TextView bDemo = pillBtn(ctx, s, demo ? "Apagar Modo Demo" : "Probar Modo Demo (sin cable)", demo ? KoupGT.KIA_RED : 0xFF1F9D68, Color.WHITE);
        bDemo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Obd.toggleDemoMode(ctx);
                Toast.makeText(ctx, Obd.isDemoActive(ctx)
                    ? "Modo Demo OBD-II activado (prueba relojes, Shift Light y Cámara CAN)"
                    : "Modo Demo detenido", Toast.LENGTH_SHORT).show();
                if (refresh != null) refresh.run();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, px(36, s));
        dlp.leftMargin = px(8, s);
        btns.addView(bDemo, dlp);
        top.addView(btns);
        out.addView(top, cardLp(s));

        addGaugeBar(ctx, s, out, "Temperatura refrigerante", Obd.COOLANT.has() ? Obd.COOLANT.full() : "— °C (óptimo 88–95 °C)",
            Obd.COOLANT.has() ? Obd.COOLANT.value / 120f : 0f, KoupGT.AA_CYAN);
        String gearTxt = (live && Obd.RPM.has()) ? (" · Marcha " + KoupGT.estimateGear6MT(Obd.RPM.value, Obd.SPEED.has() ? Obd.SPEED.value : 0f)) : "";
        addGaugeBar(ctx, s, out, "Revoluciones del motor (RPM)" + gearTxt, Obd.RPM.has() ? Obd.RPM.text() + " rpm" : "— rpm (ralentí ~700 rpm)",
            Obd.RPM.has() ? Obd.RPM.value / 7000f : 0f, KoupGT.KIA_RED);
        addGaugeBar(ctx, s, out, "Carga del motor", Obd.LOAD.has() ? Obd.LOAD.full() : "— %",
            Obd.LOAD.has() ? Obd.LOAD.value / 100f : 0f, 0xFF60A5FA);
        addGaugeBar(ctx, s, out, "Posición mariposa (ETC)", Obd.THROTTLE.has() ? Obd.THROTTLE.full() : "— %",
            Obd.THROTTLE.has() ? Obd.THROTTLE.value / 100f : 0f, KoupGT.AA_MINT);
        addGaugeBar(ctx, s, out, "Voltaje batería / alternador", Obd.VOLT.has() ? Obd.VOLT.full() : "— V (reposo 12,6 V · carga 14,2 V)",
            Obd.VOLT.has() ? Math.max(0f, (Obd.VOLT.value - 10f) / 6f) : 0f, 0xFFF59E0B);
        addGaugeBar(ctx, s, out, "Nivel de combustible", Obd.FUEL.has() ? Obd.FUEL.full() : "— % (estanque 50 L)",
            Obd.FUEL.has() ? Obd.FUEL.value / 100f : 0f, 0xFF38BDF8);
        addGaugeBar(ctx, s, out, "Consumo instantáneo", Obd.CONSUMPTION.has() ? Obd.CONSUMPTION.full() : "— L/100 km",
            Obd.CONSUMPTION.has() ? Obd.CONSUMPTION.value / 25f : 0f, 0xFF2DD4BF);
        addGaugeBar(ctx, s, out, "Aire de admisión (IAT)", Obd.INTAKE.has() ? Obd.INTAKE.full() : "— °C",
            Obd.INTAKE.has() ? Math.max(0f, (Obd.INTAKE.value + 10f) / 90f) : 0f, 0xFFA78BFA);
    }

    private static void addGaugeBar(Context ctx, float s, LinearLayout out, String name, String val, float frac, int col) {
        LinearLayout c = cardBox(ctx, s, 0);
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tv(ctx, s, name, 13, Main.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(tv(ctx, s, val, 13, col, true));
        c.addView(row);

        FrameLayout track = new FrameLayout(ctx);
        track.setBackground(round(Main.INNER, 4, s, 0));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, px(7, s));
        tlp.topMargin = px(7, s);
        float cl = frac < 0f ? 0f : frac > 1f ? 1f : frac;
        if (cl > 0.01f) {
            View bar = new View(ctx);
            bar.setBackground(round(col, 4, s, 0));
            track.addView(bar, new FrameLayout.LayoutParams(Math.max(px(8, s), Math.round(px(420, s) * cl)), -1));
        }
        c.addView(track, tlp);
        out.addView(c, cardLp(s));
    }

    /** Pestaña 2: Computador de Viaje GPS (estilo MPH-OS Trips). */
    private static void renderTrips(final Context ctx, float s, LinearLayout out, final Runnable refresh) {
        LinearLayout card = cardBox(ctx, s, KoupGT.AA_BLUE);
        card.addView(tv(ctx, s, "COMPUTADOR DE VIAJE GPS · KIA CERATO KOUP", 12, KoupGT.AA_CYAN, true));
        TextView sub = tv(ctx, s, "Registra distancia, velocidad máxima, velocidad promedio y tiempo en marcha automáticamente usando el GPS o sensor OBD de la pantalla.", 12f, Main.SOFT, false);
        sub.setSingleLine(false);
        sub.setPadding(0, px(4, s), 0, px(12, s));
        card.addView(sub);

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        addTripTile(ctx, s, grid, KoupTrip.fmtDist(), "DISTANCIA", KoupGT.AA_CYAN, false);
        addTripTile(ctx, s, grid, Math.round(KoupTrip.getMaxKmh()) + " km/h", "VEL. MÁXIMA", KoupGT.KIA_RED, true);
        addTripTile(ctx, s, grid, Math.round(KoupTrip.getAvgKmh()) + " km/h", "VEL. MEDIA", KoupGT.AA_MINT, true);
        addTripTile(ctx, s, grid, KoupTrip.fmtTime(), "EN MARCHA", 0xFFF59E0B, true);
        card.addView(grid, new LinearLayout.LayoutParams(-1, -2));

        TextView reset = pillBtn(ctx, s, "Reiniciar viaje a cero", Main.BTN, Main.TEXT);
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                KoupTrip.resetTrip(ctx);
                Toast.makeText(ctx, "Viaje reiniciado a 0,0 km", Toast.LENGTH_SHORT).show();
                refresh.run();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, px(36, s));
        rlp.topMargin = px(12, s);
        card.addView(reset, rlp);
        out.addView(card, cardLp(s));
    }

    private static void addTripTile(Context ctx, float s, LinearLayout row, String val, String lbl, int col, boolean margin) {
        LinearLayout t = new LinearLayout(ctx);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(Main.INNER, 12, s, 0));
        t.setPadding(px(8, s), px(12, s), px(8, s), px(12, s));
        t.addView(tv(ctx, s, val, 17, col, true));
        TextView lt = tv(ctx, s, lbl, 10, Main.MUTED, true);
        lt.setPadding(0, px(4, s), 0, 0);
        t.addView(lt);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (margin) lp.leftMargin = px(8, s);
        row.addView(t, lp);
    }

    /** Pestaña 3: Salud del Vehículo y Mantenimientos (estilo MPH-OS Health & Service). */
    private static void renderHealth(Context ctx, float s, LinearLayout out, final AlertDialog[] ref, final Host host) {
        // Estado de memoria y sistemas de la pantalla
        long availMb = 0, totalMb = 0;
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                availMb = mi.availMem / (1024L * 1024L);
                totalMb = mi.totalMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) { }

        boolean obdLive = Obd.running() && Obd.status == Obd.LIVE;
        addHealthRow(ctx, s, out, "Motor Nu 2.0L (Refrigerante)",
            obdLive && Obd.COOLANT.has() ? Obd.COOLANT.full() + " · Normal" : "Sin escáner OBD · Rango normal 88–95 °C",
            obdLive ? KoupGT.AA_MINT : Main.MUTED);
        addHealthRow(ctx, s, out, "Sistema eléctrico / Batería",
            obdLive && Obd.VOLT.has() ? Obd.VOLT.full() : "Sin escáner OBD · Óptimo 12,6 V reposo / 14,2 V andando",
            obdLive ? KoupGT.AA_MINT : Main.MUTED);
        addHealthRow(ctx, s, out, "Anti-Corte de Música (Tidal / Spotify)",
            AudioGuard.isEnabled(ctx) ? "ACTIVADO · Wi-Fi alto rendimiento y protección RAM" : "Desactivado",
            AudioGuard.isEnabled(ctx) ? KoupGT.AA_MINT : 0xFFF59E0B);
        addHealthRow(ctx, s, out, "Memoria RAM de la radio Android",
            totalMb > 0 ? (availMb + " MB libres de " + totalMb + " MB · " + PerfOpt.summary(ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE))) : "Optimizada",
            availMb > 300 ? KoupGT.AA_MINT : 0xFFF59E0B);

        LinearLayout svc = cardBox(ctx, s, KoupGT.KIA_RED);
        svc.addView(tv(ctx, s, "SERVICIO Y MANTENIMIENTOS PRECARGADOS DEL MANUAL", 12, KoupGT.KIA_RED, true));
        TextView sd = tv(ctx, s, "Incluye aceite motor (10.000 km / 5W-30), rotación y 32 psi, Revisión Técnica anual, filtro de aire (15.000 km), frenos DOT-4 (40.000 km), refrigerante (40.000 km) y caja manual 6MT (60.000 km).", 12.5f, Main.SOFT, false);
        sd.setSingleLine(false);
        sd.setPadding(0, px(4, s), 0, px(10, s));
        svc.addView(sd);

        TextView bMaint = pillBtn(ctx, s, "Abrir Mantenimientos y Kilometraje", KoupGT.KIA_RED, Color.WHITE);
        bMaint.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openMaintSettings();
            }
        });
        svc.addView(bMaint, new LinearLayout.LayoutParams(-2, px(38, s)));
        out.addView(svc, cardLp(s));
    }

    private static void addHealthRow(Context ctx, float s, LinearLayout out, String title, String status, int dotCol) {
        LinearLayout c = cardBox(ctx, s, 0);
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(ctx);
        dot.setBackground(round(dotCol, 5, s, 0));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(px(10, s), px(10, s));
        dlp.rightMargin = px(10, s);
        row.addView(dot, dlp);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(ctx, s, title, 13.5f, Main.TEXT, true));
        TextView st = tv(ctx, s, status, 12f, Main.SOFT, false);
        st.setSingleLine(false);
        col.addView(st);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(row);
        out.addView(c, cardLp(s));
    }

    /** Pestaña 4: Diagnóstico unificado (OBD-II + 19 códigos Kia + Fusibles Interior y Motor). */
    private static void renderDiagAndFuses(Context ctx, float s, LinearLayout out, String q, final AlertDialog[] ref, final Host host) {
        if (q.length() == 0) {
            LinearLayout statusCard = cardBox(ctx, s, KoupGT.AA_BLUE);
            boolean live = Obd.running() && Obd.status == Obd.LIVE;
            statusCard.addView(tv(ctx, s, live ? "ESCÁNER OBD-II CONECTADO EN VIVO" : "DIAGNÓSTICO KIA CERATO KOUP + FUSIBLES", 12, live ? KoupGT.AA_MINT : KoupGT.AA_CYAN, true));
            TextView desc = tv(ctx, s, "Usa el buscador de arriba para filtrar cualquier código (ej. P2101, P0335) o fusible interior/motor (ej. OBD, freno, bobina, ECU 4).", 12f, Main.SOFT, false);
            desc.setSingleLine(false);
            desc.setPadding(0, px(4, s), 0, px(8, s));
            statusCard.addView(desc);

            LinearLayout diagBtns = new LinearLayout(ctx);
            TextView bPanel = pillBtn(ctx, s, live ? "Abrir Escáner OBD-II" : "Configurar ELM327 Bluetooth", KoupGT.AA_BLUE, Color.WHITE);
            bPanel.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                    if (host != null) { if (Obd.running()) host.openObdPanel(); else host.openObdSettings(); }
                }
            });
            diagBtns.addView(bPanel, new LinearLayout.LayoutParams(-2, px(36, s)));

            final String caruPkg = KoupSuite.findInstalled(ctx, KoupSuite.PKGS_CARUSPEX);
            TextView bCaru = pillBtn(ctx, s, caruPkg != null ? "Abrir Caruspex UDS ✓" : "Caruspex UDS (GitHub ↗)", caruPkg != null ? 0xFF1F9D68 : Main.BTN, caruPkg != null ? Color.WHITE : Main.TEXT);
            bCaru.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                    if (caruPkg != null) KoupSuite.launchFirst(ctx, KoupSuite.PKGS_CARUSPEX);
                    else KoupSuite.openUrl(ctx, "https://github.com/SenseiIssei/Caruspex/releases");
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, px(36, s));
            clp.leftMargin = px(8, s);
            diagBtns.addView(bCaru, clp);
            statusCard.addView(diagBtns);
            out.addView(statusCard, cardLp(s));
        }

        int shown = 0;
        // 1) Códigos DTC Kia
        boolean dtcHdr = false;
        for (String[] d : KIA_DTCS) {
            if (q.length() > 0 && !matches(q, d)) continue;
            if (!dtcHdr) {
                TextView h = tv(ctx, s, "CÓDIGOS DE FALLA KIA NU 2.0 MPI", 11.5f, Main.MUTED, true);
                h.setPadding(px(2, s), px(4, s), 0, px(6, s));
                out.addView(h);
                dtcHdr = true;
            }
            shown++;
            int sev = "3".equals(d[1]) ? ObdDialogs.DANGER : "2".equals(d[1]) ? ObdDialogs.AMBER : 0xFF3E8EDE;
            LinearLayout card = cardBox(ctx, s, sev);
            LinearLayout top = new LinearLayout(ctx);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(ctx, s, d[0], 14, Main.TEXT, true));
            TextView badge = tv(ctx, s, "3".equals(d[1]) ? "GRAVE" : "2".equals(d[1]) ? "REVISAR" : "LEVE", 10.5f, Color.WHITE, true);
            badge.setPadding(px(7, s), px(2, s), px(7, s), px(2, s));
            badge.setBackground(round(sev, 7, s, 0));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.leftMargin = px(8, s);
            top.addView(badge, blp);
            card.addView(top);
            TextView tt = tv(ctx, s, d[2], 13, Main.TEXT, true);
            tt.setSingleLine(false);
            tt.setPadding(0, px(4, s), 0, 0);
            card.addView(tt);
            TextView adv = tv(ctx, s, d[3], 12f, Main.SOFT, false);
            adv.setSingleLine(false);
            adv.setPadding(0, px(3, s), 0, 0);
            card.addView(adv);
            out.addView(card, cardLp(s));
        }

        // 2) Fusibles Interior y Motor
        shown += appendFuses(ctx, s, out, "FUSIBLES INTERIOR (PÁGS. 7-62 A 7-65)", FUSES_INTERIOR, q);
        shown += appendFuses(ctx, s, out, "FUSIBLES MOTOR NU 2.0 (PÁGS. 7-66 A 7-70)", FUSES_ENGINE, q);

        if (shown == 0) {
            out.addView(tv(ctx, s, "Sin resultados para «" + q + "».", 13, Main.MUTED, false));
        }
    }

    private static int appendFuses(Context ctx, float s, LinearLayout out, String header, String[][] list, String q) {
        int shown = 0;
        boolean hdr = false;
        for (String[] f : list) {
            if (q.length() > 0 && !matches(q, f)) continue;
            if (!hdr) {
                TextView h = tv(ctx, s, header, 11.5f, Main.MUTED, true);
                h.setPadding(px(2, s), px(8, s), 0, px(6, s));
                out.addView(h);
                hdr = true;
            }
            shown++;
            LinearLayout card = cardBox(ctx, s, 0);
            LinearLayout top = new LinearLayout(ctx);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(ctx, s, f[0], 13.5f, Main.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
            TextView amp = tv(ctx, s, f[1], 11.5f, Color.WHITE, true);
            amp.setPadding(px(8, s), px(2, s), px(8, s), px(2, s));
            amp.setBackground(round(ampColor(f[1]), 8, s, 0));
            top.addView(amp);
            top.addView(tv(ctx, s, "  " + f[2], 11, Main.MUTED, false));
            card.addView(top);
            TextView desc = tv(ctx, s, f[3], 12.5f, Main.SOFT, false);
            desc.setSingleLine(false);
            desc.setPadding(0, px(4, s), 0, 0);
            card.addView(desc);
            if (f[4].length() > 0) {
                TextView dtc = tv(ctx, s, "Códigos asociados: " + f[4], 11.5f, KoupGT.AA_CYAN, true);
                dtc.setSingleLine(false);
                dtc.setPadding(0, px(4, s), 0, 0);
                card.addView(dtc);
            }
            out.addView(card, cardLp(s));
        }
        return shown;
    }

    /** Pestaña 5: Google Gemini Voz, YouTube, CarPlay, Cámara Mercedes Parktronic y Anti-Corte Tidal. */
    private static void renderAppsAndCam(final Context ctx, final float s, LinearLayout out, final AlertDialog[] ref, final Host host) {
        // 0) Copiloto Google Gemini Voz + YouTube + CarPlay
        LinearLayout gemCard = cardBox(ctx, s, 0xFF4DA3FF);
        gemCard.addView(tv(ctx, s, "✦ GOOGLE GEMINI VOZ · YOUTUBE · CARPLAY", 12, 0xFF4DA3FF, true));
        TextView gdesc = tv(ctx, s, "Habla con Google Gemini en español, abre YouTube sin tirones o entra a CarPlay / Android Auto liberando memoria RAM.", 12.5f, Main.SOFT, false);
        gdesc.setSingleLine(false);
        gdesc.setPadding(0, px(4, s), 0, px(10, s));
        gemCard.addView(gdesc);

        LinearLayout gBtns = new LinearLayout(ctx);
        TextView bGem = pillBtn(ctx, s, "✦ Gemini Voz", 0xFF2563EB, Color.WHITE);
        bGem.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openGemini(); }
        });
        gBtns.addView(bGem, new LinearLayout.LayoutParams(-2, px(38, s)));

        TextView bYt = pillBtn(ctx, s, "▶ YouTube", 0xFFE3262F, Color.WHITE);
        bYt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openYouTube(); }
        });
        LinearLayout.LayoutParams ylp = new LinearLayout.LayoutParams(-2, px(38, s));
        ylp.leftMargin = px(8, s);
        gBtns.addView(bYt, ylp);

        TextView bCp = pillBtn(ctx, s, "CarPlay (Boost)", 0xFF1F9D68, Color.WHITE);
        bCp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openCarPlayBoosted(); }
        });
        LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(-2, px(38, s));
        cplp.leftMargin = px(8, s);
        gBtns.addView(bCp, cplp);

        TextView bAa = pillBtn(ctx, s, "Android Auto", Main.BTN, Main.TEXT);
        bAa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openAndroidAutoBoosted(); }
        });
        LinearLayout.LayoutParams aalp = new LinearLayout.LayoutParams(-2, px(38, s));
        aalp.leftMargin = px(8, s);
        gBtns.addView(bAa, aalp);
        gemCard.addView(gBtns);
        out.addView(gemCard, cardLp(s));

        // 1) Cámara Mercedes MBUX + Parktronic + Volante CAN 0x2B0
        LinearLayout camCard = cardBox(ctx, s, 0xFF28C8FF);
        camCard.addView(tv(ctx, s, "CÁMARA FULL HD PRO · GUÍAS MERCEDES MBUX & VOLANTE CAN", 12, 0xFF28C8FF, true));
        TextView cdesc = tv(ctx, s, "Máxima definición nativa (hasta 1080p, 30 fps, antiparpadeo 50 Hz y realce GPU HD Pro / Noche), sensores PARKTRONIC ópticos de 4 zonas y lectura de ángulo de volante Kia 2015 (CAN SAS11 0x2B0 / MDPS) para curvar las guías en tiempo real.", 12.5f, Main.SOFT, false);
        cdesc.setSingleLine(false);
        cdesc.setPadding(0, px(4, s), 0, px(10, s));
        camCard.addView(cdesc);

        LinearLayout camBtns = new LinearLayout(ctx);
        TextView bCam = pillBtn(ctx, s, "Abrir Cámara Mercedes", Main.RED, Color.WHITE);
        bCam.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openMercedesCam(); }
        });
        camBtns.addView(bCam, new LinearLayout.LayoutParams(-2, px(38, s)));

        final boolean ovOn = MercedesOverlay.isShowing();
        TextView bOv = pillBtn(ctx, s, ovOn ? "Quitar Guías Flotantes" : "Guías sobre cámara de fábrica", ovOn ? 0xFF2DBE6C : Main.BTN, ovOn ? Color.WHITE : Main.TEXT);
        bOv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openFactoryCamWithGuides(); }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, px(38, s));
        olp.leftMargin = px(8, s);
        camBtns.addView(bOv, olp);
        camCard.addView(camBtns);
        out.addView(camCard, cardLp(s));

        // 2) Audio DSP Cabina Koup + Suite Open-Source GitHub ($0)
        LinearLayout dspCard = cardBox(ctx, s, 0xFFA78BFA);
        dspCard.addView(tv(ctx, s, "AUDIO DSP CABINA KOUP & SUITE OPEN-SOURCE GITHUB ($0)", 12, 0xFFA78BFA, true));
        TextView ddesc = tv(ctx, s, "Perfil DSP activo: " + KoupSuite.dspShortLabel(ctx)
            + ". Mejora los 6 parlantes del Koup sin root y abre o descarga desde GitHub oficial: CarLink, Open Headunit, RootlessJamesDSP, Metrolist, SmartTube, Caruspex y Organic Maps.", 12.5f, Main.SOFT, false);
        ddesc.setSingleLine(false);
        ddesc.setPadding(0, px(4, s), 0, px(10, s));
        dspCard.addView(ddesc);

        LinearLayout dBtns = new LinearLayout(ctx);
        TextView bDsp = pillBtn(ctx, s, "Ecualizador DSP (" + KoupSuite.dspShortLabel(ctx) + ")", 0xFF7C3AED, Color.WHITE);
        bDsp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openDspPanel(); }
        });
        dBtns.addView(bDsp, new LinearLayout.LayoutParams(-2, px(38, s)));

        TextView bSuite = pillBtn(ctx, s, "Abrir Suite GitHub ($0)", KoupGT.AA_BLUE, Color.WHITE);
        bSuite.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openSuitePanel(); }
        });
        LinearLayout.LayoutParams sulp = new LinearLayout.LayoutParams(-2, px(38, s));
        sulp.leftMargin = px(8, s);
        dBtns.addView(bSuite, sulp);
        dspCard.addView(dBtns);
        out.addView(dspCard, cardLp(s));

        // 3) Puente Wi-Fi «Koup Connect» + Domótica «Casa / Portón»
        LinearLayout netCard = cardBox(ctx, s, 0xFFF59E0B);
        netCard.addView(tv(ctx, s, "KOUP CONNECT (QR WI-FI) · CASA Y PORTÓN (HOME ASSISTANT)", 12, 0xFFF59E0B, true));
        TextView ndesc = tv(ctx, s, "Escanea el QR con tu celular (sin instalar apps) para enviar direcciones directo a Maps/Waze de la pantalla, o dispara el portón eléctrico y luces de casa en 1 toque o al llegar por GPS.", 12.5f, Main.SOFT, false);
        ndesc.setSingleLine(false);
        ndesc.setPadding(0, px(4, s), 0, px(10, s));
        netCard.addView(ndesc);

        LinearLayout nBtns = new LinearLayout(ctx);
        TextView bQr = pillBtn(ctx, s, "Mostrar QR Koup Connect", 0xFFD97706, Color.WHITE);
        bQr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openConnectPanel(); }
        });
        nBtns.addView(bQr, new LinearLayout.LayoutParams(-2, px(38, s)));

        TextView bGate = pillBtn(ctx, s, "Casa / Portón", 0xFF1F9D68, Color.WHITE);
        bGate.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openHomePanel(); }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, px(38, s));
        glp.leftMargin = px(8, s);
        nBtns.addView(bGate, glp);
        netCard.addView(nBtns);
        out.addView(netCard, cardLp(s));

        // 4) Anti-Corte Tidal y Música
        LinearLayout tiCard = cardBox(ctx, s, 0xFF34D399);
        tiCard.addView(tv(ctx, s, "ANTI-CORTE TIDAL Y MÚSICA (SIN SILENCIOS A LOS 5 MIN)", 12, 0xFF34D399, true));
        TextView tdesc = tv(ctx, s, "Mantiene Wi-Fi en alto rendimiento y CPU activa mientras suena Tidal, libera RAM del mapa automáticamente y reanuda la música si se corta sola.", 12.5f, Main.SOFT, false);
        tdesc.setSingleLine(false);
        tdesc.setPadding(0, px(4, s), 0, px(10, s));
        tiCard.addView(tdesc);

        LinearLayout tBtns = new LinearLayout(ctx);
        final boolean agOn = AudioGuard.isEnabled(ctx);
        final TextView bAg = pillBtn(ctx, s, agOn ? "Anti-Corte: ON" : "Anti-Corte: OFF", agOn ? 0xFF1F9D68 : Main.BTN, agOn ? Color.WHITE : Main.TEXT);
        bAg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean next = !AudioGuard.isEnabled(ctx);
                AudioGuard.setEnabled(ctx, next);
                bAg.setText(next ? "Anti-Corte: ON" : "Anti-Corte: OFF");
                bAg.setBackground(round(next ? 0xFF1F9D68 : Main.BTN, 10, s, 0));
                bAg.setTextColor(next ? Color.WHITE : Main.TEXT);
            }
        });
        tBtns.addView(bAg, new LinearLayout.LayoutParams(-2, px(38, s)));

        TextView bTidal = pillBtn(ctx, s, "Abrir Tidal (Boost)", 0xFF2563EB, Color.WHITE);
        bTidal.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } if (host != null) host.openTidalBoosted(); }
        });
        LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(-2, px(38, s));
        tlp2.leftMargin = px(8, s);
        tBtns.addView(bTidal, tlp2);

        TextView bBat = pillBtn(ctx, s, "Sin ahorro batería", Main.BTN, Main.TEXT);
        bBat.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { } AudioGuard.openTidalBatterySettings(ctx); }
        });
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(-2, px(38, s));
        blp2.leftMargin = px(8, s);
        tBtns.addView(bBat, blp2);
        tiCard.addView(tBtns);
        out.addView(tiCard, cardLp(s));
    }

    private static boolean matches(String q, String[] fields) {
        for (String s : fields) {
            if (s != null && s.toLowerCase(Locale.US).contains(q)) return true;
        }
        return false;
    }

    private static int ampColor(String amp) {
        if (amp.startsWith("7,5")) return 0xFF8C5A2B;
        if (amp.startsWith("10")) return 0xFFD92D20;
        if (amp.startsWith("15")) return 0xFF2563EB;
        if (amp.startsWith("20")) return 0xFFCA8A04;
        return Main.RED;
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
        TextView t = tv(ctx, s, txt, 12, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(12, s), px(6, s), px(12, s), px(6, s));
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
