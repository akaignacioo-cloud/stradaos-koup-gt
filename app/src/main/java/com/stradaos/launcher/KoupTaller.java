package com.stradaos.launcher;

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

import java.util.Locale;

/**
 * Panel offline «Taller Koup» para el Kia Cerato Koup 2015 (Nu 2.0L MPI G4NA · 6MT · SIM2K-241).
 *
 * Incluye 4 pestañas táctiles 100 % sin internet con datos verificados del Manual del Propietario:
 *  0. Ficha y Fluidos (aceites, capacidades, neumáticos 215/45R17 @ 32 psi, torque pernos 88–107 N·m).
 *  1. Fusibles Interior (Smart Junction Box, págs. 7-62 a 7-65).
 *  2. Fusibles Motor Nu 2.0 (Caja motor y subcaja PCB, págs. 7-66 a 7-70).
 *  3. OBD-II & Códigos Kia (estado del escáner, recomendación ELM327 y 19 códigos críticos G4NA con fusibles).
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
final class KoupTaller {
    private KoupTaller() { }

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
    }

    // ── Datos oficiales del manual Kia Cerato Koup 2015 (2.0 MPI 6MT) ──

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

    // {código, amperaje, página manual, componentes protegidos, códigos DTC relacionados}
    private static final String[][] FUSES_INTERIOR = {
        {"MEMORIA (I-01)", "7,5A", "Pág. 7-64", "Puerto OBD-II (Pin 16 alimentación), tablero de instrumentos, BCM, TPMS, módulo A/C, fotosensor.", "U0100 · U0155 · B1603"},
        {"MDPS (I-02)", "7,5A", "Pág. 7-64", "Módulo de dirección eléctrica asistida EPS / MDPS y modos Flex Steer.", "C1604 · C1259 · C1290 · U0131"},
        {"INTERRUPTOR FRENO (I-03)", "10A", "Pág. 7-65", "Interruptor del pedal de freno (crítico para ESC, Control Crucero y corte de acelerador).", "P0504 · C1513"},
        {"ENC1 / IG1 (I-04)", "20A", "Pág. 7-64", "Alimentación contacto hacia caja de fusibles del motor (ECU 3, ABS 3).", "U0121 · P0562"},
        {"INICIO / START (I-05)", "7,5A", "Pág. 7-65", "Relé de arranque, ECM, módulo llave Smart / inmovilizador.", "P0615"},
        {"AIRBAG / SRS (I-06)", "15A", "Pág. 7-65", "Módulo de control SRS Airbags y pretensores de cinturones.", "B1102 · B1346"},
        {"A/A Climatizador (I-07)", "7,5A", "Pág. 7-63", "Módulo de control FATC / climatizador, ionizador y relé del ventilador.", "B1208 · B1242"},
        {"MÓDULO 1 (I-08)", "10A", "Pág. 7-63", "BCM, llave Smart, audio/navegación y espejos exteriores.", "B1603 · U1112"},
        {"MÓDULO 3 (I-09)", "7,5A", "Pág. 7-64", "Tablero de instrumentos (alimentación bajo contacto).", "U0155"},
        {"PDM 1 Smart Key (I-10)", "20A", "Pág. 7-65", "Módulo de potencia llave inteligente / botón Start-Stop.", "P1690"},
    };

    private static final String[][] FUSES_ENGINE = {
        {"ECU 4 · PCB (E-01)", "15A", "Pág. 7-70", "PCM Continental SIM2K-241 y etapa de potencia del cuerpo de aceleración electrónico (ETC).", "P2101 · P2106 · P2110 · P2118 · P0605"},
        {"ECU 2 · PCB (E-02)", "10A", "Pág. 7-70", "Alimentación lógica principal PCM SIM2K-241 (Nu 2.0 MPI).", "U0100 · P0562"},
        {"SENSOR 2 · PCB (E-03)", "10A", "Pág. 7-70", "Sondas O2 (arriba/abajo), solenoide admisión variable VIS, válvulas OCV 1/2 (CVVT), purga EVAP y relé C/FAN HI.", "P0135 · P0141 · P0076 · P0011 · P0014 · P0444"},
        {"SENSOR 1 · PCB (E-04)", "10A", "Pág. 7-70", "Sensores de posición de árbol de levas CMP 1 y 2 (admisión y escape Nu 2.0 MPI).", "P0340 · P0341 · P0365 · P0366"},
        {"INYECTOR · PCB (E-05)", "10A", "Pág. 7-70", "Inyectores riel MPI 1-4, relé bomba de combustible y relé compresor A/A.", "P0201 · P0202 · P0203 · P0204 · P0230"},
        {"Bobina ENC 1 · PCB (E-06)", "20A", "Pág. 7-70", "Bobinas de encendido individuales COP 1-4 y condensador antiparasitario.", "P0300 · P0301-P0304 · P0351-P0354"},
        {"BOMBA COMBUSTIBLE (E-07)", "15A", "Pág. 7-70", "Relé PCB N°3 de la bomba eléctrica de bencina en el estanque.", "P0230 · P0171"},
        {"COMP A/A · PCB (E-08)", "10A", "Pág. 7-70", "Relé PCB N°2 del embrague del compresor de aire acondicionado.", "P0645"},
        {"ABS 3 / ESC (E-09)", "10A", "Pág. 7-67", "Módulo de control ABS / ESC y sensor de guiñada.", "C1102 · C1200 · C1513 · U0121"},
        {"B/UP LAMP 6MT (E-10)", "10A", "Pág. 7-67", "Interruptor de luz de marcha atrás en caja manual 6MT M6CF3.", "B1620"},
    };

    // {código, gravedad (3=grave,2=revisar,1=leve), título, qué revisar primero + fusible}
    private static final String[][] KIA_DTCS = {
        {"P2101", "3", "Actuador mariposa electrónica (ETC)", "Revisa hollín en mariposa (motor apagado), fusible ECU 4 (15A, pág. 7-70) y conector de 6 pines."},
        {"P2138", "3", "Correlación sensores pedal acelerador (APP1/APP2)", "Revisa humedad/pines en conector del pedal. Si usas módulo PedalBox, desconéctalo para probar directo. Fusibles ECU 4 (15A) / ECU 2 (10A)."},
        {"P0335", "3", "Sensor posición cigüeñal (CKP) — típico G4NA en caliente", "Provoca caída del tacómetro a 0 o falla al arrancar en caliente. Revisar sensor CKP trasero del bloque (usar repuesto Kia OEM)."},
        {"P0300", "3", "Fallas de encendido múltiples cilindros (Misfire)", "Si Check Engine parpadea, no exigir el motor. Revisa bujías, fusible Bobina ENC 1 (20A), INYECTOR (10A) y BOMBA (15A)."},
        {"P0507", "2", "Ralentí más alto de lo esperado (> 800 rpm caliente)", "El Nu 2.0 regula ralentí con la mariposa ETC. Revisa fugas de vacío/PCV y haz reaprendizaje ETC en caliente (> 80 °C)."},
        {"P0504", "2", "Interruptor pedal de freno A/B", "Muy común en Kia YD: apaga Control Crucero y enciende ESC. Revisa fusible INTERRUPTOR FRENO (10A, pág. 7-65) y goma tope del pedal."},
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
        final AlertDialog[] ref = new AlertDialog[1];
        final int[] curTab = {0};

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Main.BG);
        int pad = px(16, s);
        root.setPadding(pad, px(14, s), pad, px(14, s));

        // ── Encabezado ──
        LinearLayout head = new LinearLayout(ctx);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(tv(ctx, s, "Taller Koup · Kia Cerato Koup 2015", 20, Main.TEXT, true));
        titleCol.addView(tv(ctx, s, "Nu 2.0 MPI (G4NA) · 6MT · SIM2K-241 · 100 % sin internet", 12, Main.MUTED, false));
        head.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        TextView maintBtn = pillBtn(ctx, s, "Mantenimientos", Main.BTN, Main.TEXT);
        maintBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openMaintSettings();
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, px(36, s));
        mlp.rightMargin = px(8, s);
        head.addView(maintBtn, mlp);

        TextView closeBtn = pillBtn(ctx, s, "✕", Main.BTN, Main.TEXT);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
            }
        });
        head.addView(closeBtn, new LinearLayout.LayoutParams(px(42, s), px(36, s)));
        root.addView(head);

        // ── Barra de 5 pestañas táctiles ──
        final String[] tabNames = {"Ficha y Fluidos", "Fusibles Int.", "Fusibles Motor", "OBD-II Kia", "Gemini / Cám"};
        final TextView[] tabViews = new TextView[tabNames.length];
        LinearLayout tabBar = new LinearLayout(ctx);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(-1, -2);
        tblp.topMargin = px(12, s);
        tblp.bottomMargin = px(10, s);

        // Buscador rápido (visible en Fusibles y OBD-II)
        final EditText search = new EditText(ctx);
        search.setHint("Buscar fusible, componente o código (ej. OBD, SENSOR 2, P2101…)");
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

        final Runnable render = new Runnable() {
            public void run() {
                for (int i = 0; i < tabViews.length; i++) {
                    boolean active = i == curTab[0];
                    tabViews[i].setBackground(round(active ? Main.RED : Main.BTN, 10, s, 0));
                    tabViews[i].setTextColor(active ? Color.WHITE : Main.SOFT);
                }
                search.setVisibility((curTab[0] == 0 || curTab[0] == 4) ? View.GONE : View.VISIBLE);
                String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.US) : "";
                content.removeAllViews();
                if (curTab[0] == 0) renderSpecs(ctx, s, content);
                else if (curTab[0] == 1) renderFuses(ctx, s, content, "Caja interior (lado conductor · págs. 7-62 a 7-65)", FUSES_INTERIOR, q);
                else if (curTab[0] == 2) renderFuses(ctx, s, content, "Caja motor y subcaja PCB Nu 2.0 MPI (págs. 7-66 a 7-70)", FUSES_ENGINE, q);
                else if (curTab[0] == 3) renderObd(ctx, s, content, q, ref, host);
                else renderCamAndAa(ctx, s, content, ref, host);
                scroll.scrollTo(0, 0);
            }
        };

        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            TextView tb = tv(ctx, s, tabNames[i], 12.5f, Main.SOFT, true);
            tb.setGravity(Gravity.CENTER);
            tb.setPadding(px(6, s), px(9, s), px(6, s), px(9, s));
            tb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (curTab[0] != idx) {
                        curTab[0] = idx;
                        search.setText("");
                        render.run();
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

        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(-1, px(360, s));
        root.addView(scroll, sclp);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) { }
            public void onTextChanged(CharSequence cs, int a, int b, int c) { render.run(); }
            public void afterTextChanged(Editable ed) { }
        });

        render.run();

        AlertDialog d = new TB(ctx, dlgTheme).raw().setView(root).create();
        ref[0] = d;
        d.show();
        try {
            android.view.Window w = d.getWindow();
            if (w != null) {
                int dw = ctx.getResources().getDisplayMetrics().widthPixels;
                int dh = ctx.getResources().getDisplayMetrics().heightPixels;
                w.setLayout((int) (dw * 0.92f), Math.min((int) (dh * 0.90f), ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        } catch (Throwable ignored) { }
    }

    private static void renderSpecs(Context ctx, float s, LinearLayout out) {
        for (String[] row : SPECS) {
            LinearLayout card = cardBox(ctx, s, 0);
            card.addView(tv(ctx, s, row[0].toUpperCase(Locale.US), 11, Main.RED, true));
            TextView val = tv(ctx, s, row[1], 14, Main.TEXT, false);
            val.setSingleLine(false);
            val.setPadding(0, px(3, s), 0, 0);
            card.addView(val);
            out.addView(card, cardLp(s));
        }
    }

    private static void renderFuses(Context ctx, float s, LinearLayout out, String subtitle, String[][] list, String q) {
        TextView sub = tv(ctx, s, subtitle, 12, Main.MUTED, false);
        sub.setPadding(px(2, s), 0, 0, px(8, s));
        out.addView(sub);
        int shown = 0;
        for (String[] f : list) {
            if (q.length() > 0 && !matches(q, f)) continue;
            shown++;
            LinearLayout card = cardBox(ctx, s, 0);
            LinearLayout top = new LinearLayout(ctx);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = tv(ctx, s, f[0], 14, Main.TEXT, true);
            top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            TextView amp = tv(ctx, s, f[1], 12, Color.WHITE, true);
            amp.setPadding(px(8, s), px(2, s), px(8, s), px(2, s));
            amp.setBackground(round(ampColor(f[1]), 8, s, 0));
            top.addView(amp);
            TextView pg = tv(ctx, s, "  " + f[2], 11, Main.MUTED, false);
            top.addView(pg);
            card.addView(top);

            TextView desc = tv(ctx, s, f[3], 13, Main.SOFT, false);
            desc.setSingleLine(false);
            desc.setPadding(0, px(4, s), 0, 0);
            card.addView(desc);

            if (f[4].length() > 0) {
                TextView dtc = tv(ctx, s, "Códigos asociados: " + f[4], 11.5f, Main.RED, true);
                dtc.setSingleLine(false);
                dtc.setPadding(0, px(4, s), 0, 0);
                card.addView(dtc);
            }
            out.addView(card, cardLp(s));
        }
        if (shown == 0) {
            out.addView(tv(ctx, s, "No se encontraron fusibles con «" + q + "».", 13, Main.MUTED, false));
        }
    }

    private static void renderObd(Context ctx, float s, LinearLayout out, String q, final AlertDialog[] ref, final Host host) {
        // Tarjeta de estado OBD-II y accesos directos
        LinearLayout statusCard = cardBox(ctx, s, Main.RED);
        boolean live = Obd.running() && Obd.status == Obd.LIVE;
        statusCard.addView(tv(ctx, s, live ? "ESCÁNER OBD-II CONECTADO EN VIVO" : "ESCÁNER OBD-II LISTO PARA TU ADAPTADOR ELM327", 12, live ? 0xFF2DBE6C : Main.RED, true));
        String info = live
            ? "Refrigerante: " + Obd.COOLANT.full() + "  ·  Batería: " + Obd.VOLT.full() + "  ·  RPM: " + Obd.RPM.full()
            : "Cuando compres tu adaptador ELM327 Bluetooth clásico (recomendado: Vgate vLinker MC+ BT o OBDLink MX+; evitar BLE-only), vincúlalo en Android y actívalo aquí para leer sensores y códigos Kia en vivo.";
        TextView desc = tv(ctx, s, info, 12.5f, Main.SOFT, false);
        desc.setSingleLine(false);
        desc.setPadding(0, px(4, s), 0, px(8, s));
        statusCard.addView(desc);

        LinearLayout btns = new LinearLayout(ctx);
        TextView bPanel = pillBtn(ctx, s, live ? "Abrir Panel OBD" : "Configurar Escáner OBD-II", Main.RED, Color.WHITE);
        bPanel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) {
                    if (Obd.running()) host.openObdPanel();
                    else host.openObdSettings();
                }
            }
        });
        btns.addView(bPanel, new LinearLayout.LayoutParams(-2, px(36, s)));
        if (Obd.running()) {
            TextView bCfg = pillBtn(ctx, s, "Ajustes OBD", Main.BTN, Main.TEXT);
            bCfg.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                    if (host != null) host.openObdSettings();
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, px(36, s));
            clp.leftMargin = px(8, s);
            btns.addView(bCfg, clp);
        }
        statusCard.addView(btns);
        out.addView(statusCard, cardLp(s));

        TextView hdr = tv(ctx, s, "GUÍA RÁPIDA DE CÓDIGOS KIA CERATO KOUP (NU 2.0 MPI)", 11.5f, Main.MUTED, true);
        hdr.setPadding(px(2, s), px(6, s), 0, px(6, s));
        out.addView(hdr);

        int shown = 0;
        for (String[] d : KIA_DTCS) {
            if (q.length() > 0 && !matches(q, d)) continue;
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

            TextView adv = tv(ctx, s, d[3], 12.5f, Main.SOFT, false);
            adv.setSingleLine(false);
            adv.setPadding(0, px(3, s), 0, 0);
            card.addView(adv);
            out.addView(card, cardLp(s));
        }
        if (shown == 0) {
            out.addView(tv(ctx, s, "Sin coincidencias para «" + q + "».", 13, Main.MUTED, false));
        }
    }

    private static void renderCamAndAa(final Context ctx, float s, LinearLayout out, final AlertDialog[] ref, final Host host) {
        // 0) Copiloto Google Gemini Voz + YouTube + CarPlay
        LinearLayout gemCard = cardBox(ctx, s, 0xFF4DA3FF);
        gemCard.addView(tv(ctx, s, "✦ GOOGLE GEMINI VOZ · YOUTUBE · CARPLAY", 12, 0xFF4DA3FF, true));
        TextView gdesc = tv(ctx, s, "Habla con Google Gemini en español (app oficial Gemini Live, Gemini Web o copiloto de voz integrado con datos de tu Cerato Koup), abre YouTube sin tirones o entra a CarPlay liberando RAM.", 12.5f, Main.SOFT, false);
        gdesc.setSingleLine(false);
        gdesc.setPadding(0, px(4, s), 0, px(10, s));
        gemCard.addView(gdesc);

        LinearLayout gBtns = new LinearLayout(ctx);
        TextView bGem = pillBtn(ctx, s, "✦ Hablar con Gemini", 0xFF2563EB, Color.WHITE);
        bGem.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openGemini();
            }
        });
        gBtns.addView(bGem, new LinearLayout.LayoutParams(-2, px(38, s)));

        TextView bYt = pillBtn(ctx, s, "▶ YouTube (Boost)", 0xFFE3262F, Color.WHITE);
        bYt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openYouTube();
            }
        });
        LinearLayout.LayoutParams ylp = new LinearLayout.LayoutParams(-2, px(38, s));
        ylp.leftMargin = px(8, s);
        gBtns.addView(bYt, ylp);

        TextView bCp = pillBtn(ctx, s, "CarPlay (Boost)", 0xFF1F9D68, Color.WHITE);
        bCp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openCarPlayBoosted();
            }
        });
        LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(-2, px(38, s));
        cplp.leftMargin = px(8, s);
        gBtns.addView(bCp, cplp);

        gemCard.addView(gBtns);
        out.addView(gemCard, cardLp(s));

        // 1) Cámara de Retroceso con Guías estilo Mercedes-Benz + Parktronic
        LinearLayout camCard = cardBox(ctx, s, 0xFF28C8FF);
        camCard.addView(tv(ctx, s, "CÁMARA FULL HD PRO · GUÍAS MERCEDES MBUX & PARKTRONIC", 12, 0xFF28C8FF, true));
        TextView cdesc = tv(ctx, s, "Máxima definición del sensor (hasta 1080p, 30 fps, antiparpadeo 50 Hz y realce GPU HD Pro / Noche), guías luminosas MBUX/AMG calibradas al Koup (1,78 m) y sensores PARKTRONIC ópticos de 4 zonas con alerta acústica progresiva.", 12.5f, Main.SOFT, false);
        cdesc.setSingleLine(false);
        cdesc.setPadding(0, px(4, s), 0, px(10, s));
        camCard.addView(cdesc);

        LinearLayout camBtns = new LinearLayout(ctx);
        TextView bCam = pillBtn(ctx, s, "Abrir Cámara Mercedes", Main.RED, Color.WHITE);
        bCam.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openMercedesCam();
            }
        });
        camBtns.addView(bCam, new LinearLayout.LayoutParams(-2, px(38, s)));

        final boolean ovOn = MercedesOverlay.isShowing();
        TextView bOv = pillBtn(ctx, s, ovOn ? "Quitar Guías Flotantes" : "Guías sobre cámara de fábrica", ovOn ? 0xFF2DBE6C : Main.BTN, ovOn ? Color.WHITE : Main.TEXT);
        bOv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openFactoryCamWithGuides();
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-2, px(38, s));
        olp.leftMargin = px(8, s);
        camBtns.addView(bOv, olp);
        camCard.addView(camBtns);

        TextView cnote = tv(ctx, s, "Consejo real de calidad: si tu cámara se ve borrosa de noche, entra al menú de fábrica de la radio (Ajustes de coche → Reversa) y revisa si soporta señal AHD 720p/1080p en vez de CVBS. Si la radio corta Android por chip MCU al poner R, las guías automáticas al girar el volante requieren caja CANBUS compatible con Kia YD.", 11.5f, Main.MUTED, false);
        cnote.setSingleLine(false);
        cnote.setPadding(0, px(8, s), 0, 0);
        camCard.addView(cnote);
        out.addView(camCard, cardLp(s));

        // 2) Optimizar CarPlay y Android Auto en esta pantalla
        LinearLayout aaCard = cardBox(ctx, s, Main.RED);
        aaCard.addView(tv(ctx, s, "OPTIMIZAR PANTALLA DE CARPLAY Y ANDROID AUTO", 12, Main.RED, true));
        TextView adesc = tv(ctx, s, "Al abrir CarPlay o Android Auto desde StradaOS Koup GT, se limpian cachés del mapa/fotos y se cierran apps espejo en conflicto (EasyConnection/CarbitLink) para darle el máximo de RAM libre a ZLink / TLink / CarLink.", 12.5f, Main.SOFT, false);
        adesc.setSingleLine(false);
        adesc.setPadding(0, px(4, s), 0, px(10, s));
        aaCard.addView(adesc);

        TextView bAa = pillBtn(ctx, s, "Abrir Android Auto (Boost RAM)", Main.RED, Color.WHITE);
        bAa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openAndroidAutoBoosted();
            }
        });
        aaCard.addView(bAa, new LinearLayout.LayoutParams(-2, px(38, s)));

        TextView atips = tv(ctx, s, "Consejos rápidos para cero cortes:\n"
            + "1) En CarPlay inalámbrico, activa «Rendimiento de pantalla → Fluido» en Ajustes de StradaOS para evitar calentamiento.\n"
            + "2) En Android Auto (celular): Ajustes → Android Auto → toca 10 veces «Versión» → Resolución → 720p o 1080p, y Batería → Sin restricciones.\n"
            + "3) Si usas cable USB, usa un cable corto (<= 1 m) de datos de buena calidad.", 11.5f, Main.MUTED, false);
        atips.setSingleLine(false);
        atips.setPadding(0, px(8, s), 0, 0);
        aaCard.addView(atips);
        out.addView(aaCard, cardLp(s));

        // 3) Protector Anti-Corte para Tidal y Música (evita silencios a los 5 minutos / 2-3 canciones)
        LinearLayout tiCard = cardBox(ctx, s, 0xFF34D399);
        tiCard.addView(tv(ctx, s, "ANTI-CORTE TIDAL Y MÚSICA (SIN SILENCIOS A LOS 5 MIN)", 12, 0xFF34D399, true));
        TextView tdesc = tv(ctx, s, "Mantiene el Wi-Fi en alto rendimiento y CPU activa mientras suena Tidal, libera RAM del mapa automáticamente para que Android no cierre Tidal en segundo plano y reanuda la música si se corta sola.", 12.5f, Main.SOFT, false);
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
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                if (host != null) host.openTidalBoosted();
            }
        });
        LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(-2, px(38, s));
        tlp2.leftMargin = px(8, s);
        tBtns.addView(bTidal, tlp2);

        TextView bBat = pillBtn(ctx, s, "Sin ahorro batería", Main.BTN, Main.TEXT);
        bBat.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (ref[0] != null) try { ref[0].dismiss(); } catch (Throwable ignored) { }
                AudioGuard.openTidalBatterySettings(ctx);
            }
        });
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(-2, px(38, s));
        blp2.leftMargin = px(8, s);
        tBtns.addView(bBat, blp2);
        tiCard.addView(tBtns);

        TextView ttips = tv(ctx, s, "2 ajustes rápidos dentro de Tidal para 0 cortes en auto:\n"
            + "1) En Tidal → Ajustes → Calidad de audio → Wi-Fi: cambia de «Máxima (FLAC 24-bit)» a «Alta (320 kbps)» (usa 70 % menos RAM y datos; se escucha igual en parlantes del auto y no se corta al 3er tema).\n"
            + "2) En tu radio: Ajustes → Aplicaciones → Tidal → Batería → «Sin restricciones» (o toca el botón «Sin ahorro batería» arriba).", 11.5f, Main.MUTED, false);
        ttips.setSingleLine(false);
        ttips.setPadding(0, px(8, s), 0, 0);
        tiCard.addView(ttips);
        out.addView(tiCard, cardLp(s));
    }

    private static boolean matches(String q, String[] fields) {
        for (String s : fields) {
            if (s != null && s.toLowerCase(Locale.US).contains(q)) return true;
        }
        return false;
    }

    private static int ampColor(String amp) {
        if (amp.startsWith("7,5")) return 0xFF8C5A2B;  // café 7.5A
        if (amp.startsWith("10")) return 0xFFD92D20;   // rojo 10A
        if (amp.startsWith("15")) return 0xFF2563EB;   // azul 15A
        if (amp.startsWith("20")) return 0xFFCA8A04;   // amarillo 20A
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

    private static TextView pillBtn(Context ctx, float s, String text, int bg, int fg) {
        TextView t = tv(ctx, s, text, 13, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(12, s), 0, px(12, s), 0);
        t.setBackground(round(bg, 10, s, 0));
        return t;
    }

    private static TextView tv(Context ctx, float s, String text, float size, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s * Main.FONT);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static GradientDrawable round(int color, float r, float s, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(r * s);
        if (stroke != 0) d.setStroke(Math.max(1, px(1, s)), stroke);
        return d;
    }

    private static int px(float v, float s) { return Math.round(v * s); }
}
