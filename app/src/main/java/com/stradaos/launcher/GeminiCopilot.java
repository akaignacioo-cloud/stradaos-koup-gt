package com.stradaos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Copiloto de voz «Gemini · Koup GT» para Kia Cerato Koup 2015 (Nu 2.0L MPI G4NA · 6MT).
 *
 * Funciona de dos maneras complementarias:
 *  1. Con tu clave gratuita de Gemini API (aistudio.google.com/apikey): chat de voz nativo en cabina oscura
 *     usando Google Gemini Interactions API (v1/interactions, modelo gemini-helium), reconocimiento de voz
 *     en español y lectura hablada por los parlantes del auto (TextToSpeech).
 *  2. Sin clave API (desde el minuto 1): acceso en 1 toque a la app oficial de Google Gemini (Gemini Live)
 *     o a gemini.google.com/app directo en el navegador de la radio.
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas ni dependencias externas.
 */
public class GeminiCopilot extends Activity {

    private static final String PREF_KEY = "gemini_api_key";
    private static final String PREF_SPEAK = "gemini_speak";
    private static final String API_URL = "https://generativelanguage.googleapis.com/v1/interactions";
    private static final String MODEL = "gemini-helium";
    private static final int REQ_AUDIO = 92;
    private static final int REQ_SPEECH = 93;

    private static final String SYSTEM_PROMPT =
        "Eres Gemini, el copiloto de voz de un Kia Cerato Koup 2015 en Chile "
        + "(motor Nu 2.0L MPI G4NA, caja manual 6MT M6CF3, computador Continental SIM2K-241). "
        + "Datos reales del manual: aceite motor 4,0 L 5W-20 o 5W-30 API SM+/ACEA A5, caja 6MT 1,9-2,0 L GL-4 75W-85, "
        + "refrigerante 6,0 L, frenos/embrague DOT-3/4, neumáticos 215/45R17 a 32 psi en frío, torque pernos 88-107 Nm, bencina 93-97 RON (50 L). "
        + "Responde siempre en español claro y natural, en máximo 3 frases cortas y directas sin asteriscos ni listas largas, "
        + "pensado para escucharse mientras se conduce.";

    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private float d;

    private ScrollView chatScroll;
    private LinearLayout chatBox;
    private LinearLayout setupCard;
    private TextView statusTv, speakBtn, micBtn;
    private EditText inputEt;

    private TextToSpeech tts;
    private boolean ttsReady;
    private boolean speakOut;
    private boolean busy;
    private boolean listening;
    private boolean askedAudioPerm;
    private SpeechRecognizer recognizer;
    private String prevInteractionId;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);

        Net.init(getApplicationContext());
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        speakOut = prefs.getBoolean(PREF_SPEAK, true);
        d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0A0D14);
        root.setPadding(dp(14), dp(10), dp(14), dp(10));

        // 1) Barra superior Gemini
        root.addView(buildTopBar(), new LinearLayout.LayoutParams(-1, -2));

        // 2) Chips rápidos para 1 toque (sin escribir)
        root.addView(buildQuickPrompts(), lpMargin(0, dp(8), 0, dp(6)));

        // 3) Área principal de conversación + tarjeta de bienvenida si aún no hay clave API
        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatBox = new LinearLayout(this);
        chatBox.setOrientation(LinearLayout.VERTICAL);
        chatBox.setPadding(dp(2), dp(4), dp(2), dp(10));
        chatScroll.addView(chatBox, new ScrollView.LayoutParams(-1, -2));
        root.addView(chatScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        setupCard = buildSetupCard();
        chatBox.addView(setupCard, lpMargin(0, dp(4), 0, dp(10)));

        // 4) Barra inferior: botón grande de voz + campo de texto + enviar
        root.addView(buildBottomBar(), lpMargin(0, dp(8), 0, 0));

        setContentView(root);
        initTts();
        refreshKeyState();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(pillBg(0xFF131926, 14, 0x554DA3FF));
        bar.setPadding(dp(12), dp(7), dp(10), dp(7));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(tv("✦ Gemini · Copiloto Koup GT", 15, Color.WHITE, true));
        statusTv = tv("Listo para hablar", 11.5f, 0xFF8AB4F8, false);
        titleCol.addView(statusTv);
        bar.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        bar.addView(btn("App Gemini", 0xFF2563EB, new View.OnClickListener() {
            public void onClick(View v) { openOfficialGeminiApp(GeminiCopilot.this, true); }
        }), btnLp());

        bar.addView(btn("Web", 0x334DA3FF, new View.OnClickListener() {
            public void onClick(View v) { openGeminiWeb(GeminiCopilot.this); }
        }), btnLp());

        speakBtn = btn(speakOut ? "Voz: ON" : "Voz: OFF", speakOut ? 0xFF2DBE6C : 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                speakOut = !speakOut;
                prefs.edit().putBoolean(PREF_SPEAK, speakOut).apply();
                if (!speakOut) stopSpeaking();
                speakBtn.setText(speakOut ? "Voz: ON" : "Voz: OFF");
                speakBtn.setBackground(pillBg(speakOut ? 0xFF2DBE6C : 0x33FFFFFF, 10, 0));
            }
        });
        bar.addView(speakBtn, btnLp());

        bar.addView(btn("Clave API", 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) { showApiKeyDialog(); }
        }), btnLp());

        bar.addView(btn("Nueva", 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                prevInteractionId = null;
                stopSpeaking();
                chatBox.removeAllViews();
                chatBox.addView(setupCard, lpMargin(0, dp(4), 0, dp(10)));
                refreshKeyState();
                addBubble(false, "Conversación nueva iniciada. ¿En qué te ayudo en el Koup?");
            }
        }), btnLp());

        bar.addView(btn("✕", 0xFFE3262F, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        }), btnLp());

        return bar;
    }

    private LinearLayout buildQuickPrompts() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final String[][] chips = {
            {"Aceite y 32 psi", "¿Qué aceite, cantidad y presión de neumáticos lleva mi Kia Cerato Koup 2015?"},
            {"Antes de viajar", "Dame un checklist súper rápido de 3 cosas que revisar en mi Koup antes de salir a carretera."},
            {"Luz Check Engine", "Si se prende el Check Engine en mi Cerato Koup 2.0, ¿qué hago primero?"},
            {"Dato del viaje", "Cuéntame un dato interesante y corto de autos para el camino."}
        };
        for (int i = 0; i < chips.length; i++) {
            final String prompt = chips[i][1];
            TextView c = tv(chips[i][0], 11.5f, 0xFFD9E6FF, true);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(10), dp(6), dp(10), dp(6));
            c.setBackground(pillBg(0xFF172033, 12, 0x444DA3FF));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { sendToGemini(prompt); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = dp(6);
            row.addView(c, lp);
        }
        return row;
    }

    private LinearLayout buildSetupCard() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(pillBg(0xFF121826, 16, 0x664DA3FF));
        box.setPadding(dp(16), dp(14), dp(16), dp(14));

        box.addView(tv("✦ HABLA CON GOOGLE GEMINI EN TU CERATO KOUP", 13.5f, 0xFF8AB4F8, true));
        TextView info = tv(
            "Puedes usar Gemini ahora mismo de dos formas:\n"
            + "• Directo con tu cuenta Google (sin clave): toca «Abrir App Gemini» (para Gemini Live por voz) o «Abrir Gemini Web».\n"
            + "• Copiloto de voz integrado aquí mismo (con datos de tu Koup 2015): pega una clave gratuita de aistudio.google.com/apikey en «Configurar Clave API».",
            12.5f, 0xFFD5DCE8, false);
        info.setSingleLine(false);
        info.setPadding(0, dp(6), 0, dp(12));
        box.addView(info);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView bApp = btn("Abrir App Gemini (Live)", 0xFF2563EB, new View.OnClickListener() {
            public void onClick(View v) { openOfficialGeminiApp(GeminiCopilot.this, true); }
        });
        row.addView(bApp, new LinearLayout.LayoutParams(-2, dp(38)));

        TextView bWeb = btn("Abrir Gemini Web", 0xFF1F2A40, new View.OnClickListener() {
            public void onClick(View v) { openGeminiWeb(GeminiCopilot.this); }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, dp(38));
        wlp.leftMargin = dp(8);
        row.addView(bWeb, wlp);

        TextView bKey = btn("Configurar Clave API", 0xFFE3262F, new View.OnClickListener() {
            public void onClick(View v) { showApiKeyDialog(); }
        });
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-2, dp(38));
        klp.leftMargin = dp(8);
        row.addView(bKey, klp);

        box.addView(row);
        return box;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(pillBg(0xFF131926, 16, 0x55FFFFFF));
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));

        micBtn = btn("● Hablar", 0xFF2563EB, new View.OnClickListener() {
            public void onClick(View v) { startVoiceCapture(); }
        });
        bar.addView(micBtn, new LinearLayout.LayoutParams(-2, dp(44)));

        inputEt = new EditText(this);
        inputEt.setHint("Pregúntale algo a Gemini…");
        inputEt.setHintTextColor(0xFF7D8799);
        inputEt.setTextColor(Color.WHITE);
        inputEt.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * d);
        inputEt.setSingleLine(true);
        inputEt.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inputEt.setBackgroundColor(Color.TRANSPARENT);
        inputEt.setPadding(dp(12), dp(6), dp(10), dp(6));
        inputEt.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_UP)) {
                    submitInput();
                    return true;
                }
                return false;
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(44), 1);
        elp.leftMargin = dp(6);
        bar.addView(inputEt, elp);

        TextView sendBtn = btn("Enviar", 0xFFE3262F, new View.OnClickListener() {
            public void onClick(View v) { submitInput(); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, dp(44));
        slp.leftMargin = dp(6);
        bar.addView(sendBtn, slp);

        return bar;
    }

    private void refreshKeyState() {
        String key = getApiKey();
        boolean hasKey = key.length() > 10;
        setupCard.setVisibility(hasKey ? View.GONE : View.VISIBLE);
        statusTv.setText(hasKey ? "Gemini activo (" + MODEL + ") · Toca Hablar" : "Sin clave API · Usa App Gemini, Web o pega tu clave gratis");
        if (hasKey && chatBox.getChildCount() <= 1) {
            addBubble(false, "Hola, soy Gemini, tu copiloto del Kia Cerato Koup. Toca «Hablar» y dime qué necesitas.");
        }
    }

    private String getApiKey() {
        String k = prefs.getString(PREF_KEY, "");
        return k == null ? "" : k.trim();
    }

    private void submitInput() {
        String q = inputEt.getText().toString().trim();
        if (q.length() == 0) return;
        inputEt.setText("");
        sendToGemini(q);
    }

    private void startVoiceCapture() {
        stopSpeaking();
        if (busy) {
            Toast.makeText(this, "Gemini está respondiendo…", Toast.LENGTH_SHORT).show();
            return;
        }
        // Si no hay clave API configurada, ofrecer hablar directo en la App oficial de Google Gemini
        if (getApiKey().length() <= 10) {
            if (openOfficialGeminiApp(this, false)) return;
            Toast.makeText(this, "Pega tu clave gratuita de Gemini API o instala la app Google Gemini", Toast.LENGTH_LONG).show();
            showApiKeyDialog();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (!askedAudioPerm) {
                askedAudioPerm = true;
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            } else {
                Toast.makeText(this, "Activa el permiso de micrófono en Ajustes de Android", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (listening) {
            stopRecognizer();
            return;
        }
        // Usar SpeechRecognizer directo (sin ventana molesta) y caer a RecognizerIntent si la radio no lo soporta
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            startInlineSpeech();
        } else {
            startIntentSpeech();
        }
    }

    private void startInlineSpeech() {
        stopRecognizer();
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle params) { setListeningUi(true, "Escuchando… habla ahora"); }
                public void onBeginningOfSpeech() { setListeningUi(true, "Te escucho…"); }
                public void onRmsChanged(float rmsdB) { }
                public void onBufferReceived(byte[] buffer) { }
                public void onEndOfSpeech() { setListeningUi(false, "Procesando voz…"); }
                public void onError(int error) {
                    setListeningUi(false, "No te pude escuchar (" + error + "). Intenta de nuevo");
                    stopRecognizer();
                    if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        startIntentSpeech();
                    }
                }
                public void onResults(Bundle results) {
                    setListeningUi(false, "Listo");
                    ArrayList<String> list = results != null ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                    stopRecognizer();
                    if (list != null && !list.isEmpty() && list.get(0) != null && list.get(0).trim().length() > 0) {
                        sendToGemini(list.get(0).trim());
                    } else {
                        statusTv.setText("No entendí la frase. Toca Hablar de nuevo");
                    }
                }
                public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> list = partialResults != null ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                    if (list != null && !list.isEmpty()) statusTv.setText("«" + list.get(0) + "»");
                }
                public void onEvent(int eventType, Bundle params) { }
            });
            Intent intent = buildSpeechIntent();
            setListeningUi(true, "Preparando micrófono…");
            recognizer.startListening(intent);
        } catch (Throwable e) {
            stopRecognizer();
            startIntentSpeech();
        }
    }

    private void startIntentSpeech() {
        try {
            startActivityForResult(buildSpeechIntent(), REQ_SPEECH);
        } catch (Throwable e) {
            Toast.makeText(this, "Esta radio no tiene reconocimiento de voz de Google instalado. Puedes escribir abajo o abrir Gemini Web.", Toast.LENGTH_LONG).show();
        }
    }

    private Intent buildSpeechIntent() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CL");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-CL");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla con Gemini…");
        return i;
    }

    private void setListeningUi(boolean on, String msg) {
        listening = on;
        statusTv.setText(msg);
        micBtn.setText(on ? "■ Escuchando" : "● Hablar");
        micBtn.setBackground(pillBg(on ? 0xFFE3262F : 0xFF2563EB, 10, 0));
    }

    private void stopRecognizer() {
        listening = false;
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Throwable ignored) { }
            try { recognizer.destroy(); } catch (Throwable ignored) { }
            recognizer = null;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SPEECH && res == RESULT_OK && data != null) {
            ArrayList<String> list = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (list != null && !list.isEmpty() && list.get(0) != null && list.get(0).trim().length() > 0) {
                sendToGemini(list.get(0).trim());
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == REQ_AUDIO && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            startVoiceCapture();
        } else if (req == REQ_AUDIO) {
            Toast.makeText(this, "Sin permiso de micrófono. Puedes escribir a Gemini abajo.", Toast.LENGTH_SHORT).show();
        }
    }

    private void sendToGemini(final String userText) {
        final String apiKey = getApiKey();
        if (apiKey.length() <= 10) {
            showApiKeyDialog();
            return;
        }
        if (busy) return;
        stopSpeaking();
        busy = true;
        addBubble(true, userText);
        statusTv.setText("Gemini está pensando…");

        final String prevId = prevInteractionId;
        new Thread(new Runnable() {
            public void run() {
                String replyText = null;
                String newId = null;
                String errMsg = null;
                try {
                    JSONObject body = new JSONObject();
                    body.put("model", MODEL);
                    body.put("system_instruction", SYSTEM_PROMPT);
                    body.put("input", userText);
                    if (prevId != null && prevId.length() > 0) {
                        body.put("previous_interaction_id", prevId);
                    }
                    JSONObject genCfg = new JSONObject();
                    genCfg.put("max_output_tokens", 350);
                    body.put("generation_config", genCfg);

                    String resp = postJson(API_URL, apiKey, body.toString());
                    JSONObject json = new JSONObject(resp);
                    newId = json.optString("id", null);
                    replyText = extractInteractionText(json);
                    if (replyText == null || replyText.trim().length() == 0) {
                        errMsg = "Gemini no devolvió texto. Intenta reformular tu pregunta.";
                    }
                } catch (Throwable e) {
                    String m = e.getMessage();
                    errMsg = "Error conectando con Gemini" + (m != null && m.length() > 0 ? ": " + m : "");
                }

                final String fReply = replyText;
                final String fId = newId;
                final String fErr = errMsg;
                ui.post(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        busy = false;
                        if (fErr != null) {
                            statusTv.setText("Sin conexión o clave inválida");
                            addBubble(false, fErr);
                        } else {
                            if (fId != null && fId.length() > 0) prevInteractionId = fId;
                            statusTv.setText("Gemini (" + MODEL + ") · Toca Hablar para seguir");
                            addBubble(false, fReply);
                            if (speakOut) speak(fReply);
                        }
                    }
                });
            }
        }).start();
    }

    private static String postJson(String url, String apiKey, String jsonBody) throws Exception {
        try {
            return postJsonOnce(url, apiKey, jsonBody, false);
        } catch (javax.net.ssl.SSLException e) {
            if (!Net.own()) throw e;
            return postJsonOnce(url, apiKey, jsonBody, true);
        }
    }

    private static String postJsonOnce(String url, String apiKey, String jsonBody, boolean systemSsl) throws Exception {
        HttpURLConnection c = Net.open(url, 25000, systemSsl);
        try {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            c.setRequestProperty("x-goog-api-key", apiKey);
            byte[] payload = jsonBody.getBytes("UTF-8");
            c.setFixedLengthStreamingMode(payload.length);
            OutputStream os = c.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();

            int code = c.getResponseCode();
            InputStream in = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
            String body = readStream(in);
            if (code < 200 || code >= 300) {
                String shortErr = parseApiError(body);
                throw new Exception("HTTP " + code + (shortErr.length() > 0 ? " (" + shortErr + ")" : ""));
            }
            return body;
        } finally {
            c.disconnect();
        }
    }

    private static String readStream(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return new String(out.toByteArray(), "UTF-8");
    }

    private static String parseApiError(String body) {
        try {
            JSONObject o = new JSONObject(body);
            JSONObject err = o.optJSONObject("error");
            if (err != null) {
                String m = err.optString("message", "");
                if (m.length() > 140) m = m.substring(0, 140) + "…";
                return m;
            }
        } catch (Throwable ignored) { }
        return "";
    }

    /** Extrae el texto final de los bloques model_output del esquema Interactions API (v1). */
    private static String extractInteractionText(JSONObject json) {
        JSONArray steps = json.optJSONArray("steps");
        if (steps == null) return null;
        StringBuilder lastRun = new StringBuilder();
        boolean inTrailingModel = false;
        for (int i = 0; i < steps.length(); i++) {
            JSONObject st = steps.optJSONObject(i);
            if (st == null) continue;
            if ("model_output".equals(st.optString("type"))) {
                if (!inTrailingModel) {
                    lastRun.setLength(0);
                    inTrailingModel = true;
                }
                JSONArray content = st.optJSONArray("content");
                if (content != null) {
                    for (int j = 0; j < content.length(); j++) {
                        JSONObject item = content.optJSONObject(j);
                        if (item != null && "text".equals(item.optString("type"))) {
                            String t = item.optString("text", "");
                            if (t.length() > 0) {
                                if (lastRun.length() > 0) lastRun.append("\n");
                                lastRun.append(t);
                            }
                        }
                    }
                }
            } else {
                inTrailingModel = false;
            }
        }
        return lastRun.toString().trim();
    }

    private void addBubble(boolean user, String text) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(user ? Gravity.RIGHT : Gravity.LEFT);

        TextView b = tv(text, 14, Color.WHITE, false);
        b.setSingleLine(false);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setBackground(pillBg(user ? 0xFF1F3B6D : 0xFF161C29, 14, user ? 0x774DA3FF : 0x33FFFFFF));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        if (user) blp.leftMargin = dp(80); else blp.rightMargin = dp(80);
        wrap.addView(b, blp);

        chatBox.addView(wrap, lpMargin(0, dp(4), 0, dp(6)));
        chatScroll.post(new Runnable() {
            public void run() { chatScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private void showApiKeyDialog() {
        final EditText et = new EditText(this);
        et.setHint("AIzaSy...");
        et.setText(getApiKey());
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        et.setSingleLine(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(6));
        TextView hint = tv("Obtén tu clave gratis en aistudio.google.com/apikey y pégala aquí. Se guarda solo en tu radio.", 12.5f, 0xFFCBD2DF, false);
        hint.setSingleLine(false);
        hint.setPadding(0, 0, 0, dp(8));
        box.addView(hint);
        box.addView(et);

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Clave API de Google Gemini")
            .setView(box)
            .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    prefs.edit().putString(PREF_KEY, et.getText().toString().trim()).apply();
                    prevInteractionId = null;
                    refreshKeyState();
                    Toast.makeText(GeminiCopilot.this, getApiKey().length() > 10 ? "Clave Gemini guardada" : "Clave borrada", Toast.LENGTH_SHORT).show();
                }
            })
            .setNeutralButton("Crear clave gratis", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    openUrl(GeminiCopilot.this, "https://aistudio.google.com/apikey");
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Intenta abrir la app oficial de Google Gemini (o asistente de voz Google). */
    static boolean openOfficialGeminiApp(Activity act, boolean fallbackWeb) {
        PackageManager pm = act.getPackageManager();
        String[] pkgs = {
            "com.google.android.apps.bard",
            "com.google.android.apps.googleassistant"
        };
        for (String pkg : pkgs) {
            try {
                Intent i = pm.getLaunchIntentForPackage(pkg);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(i);
                    return true;
                }
            } catch (Throwable ignored) { }
        }
        try {
            Intent v = new Intent(Intent.ACTION_VOICE_COMMAND);
            v.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (v.resolveActivity(pm) != null) {
                act.startActivity(v);
                return true;
            }
        } catch (Throwable ignored) { }
        if (fallbackWeb) {
            Toast.makeText(act, "App Gemini no instalada · Abriendo Gemini en el navegador", Toast.LENGTH_SHORT).show();
            openGeminiWeb(act);
            return true;
        }
        return false;
    }

    static void openGeminiWeb(Activity act) {
        openUrl(act, "https://gemini.google.com/app");
    }

    private static void openUrl(Activity act, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(act, "No se encontró navegador instalado en la radio", Toast.LENGTH_SHORT).show();
        }
    }

    private void initTts() {
        try {
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                public void onInit(int status) {
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        Locale cl = new Locale("es", "CL");
                        int r = tts.setLanguage(cl);
                        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts.setLanguage(new Locale("es", "ES"));
                        }
                        ttsReady = true;
                    }
                }
            });
        } catch (Throwable ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void speak(String raw) {
        if (!ttsReady || tts == null || raw == null) return;
        String clean = raw.replace("*", "").replace("#", "").replace("`", "").trim();
        if (clean.length() == 0) return;
        try {
            if (Build.VERSION.SDK_INT >= 21) {
                tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "gemini_koup");
            } else {
                tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null);
            }
        } catch (Throwable ignored) { }
    }

    private void stopSpeaking() {
        if (tts != null) {
            try { tts.stop(); } catch (Throwable ignored) { }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopRecognizer();
    }

    @Override
    protected void onDestroy() {
        stopRecognizer();
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Throwable ignored) { }
            tts = null;
        }
        super.onDestroy();
    }

    private TextView tv(String txt, float sp, int col, boolean bold) {
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextColor(col);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * d);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView btn(String txt, int bg, View.OnClickListener l) {
        TextView t = tv(txt, 12.5f, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(11), dp(6), dp(11), dp(6));
        t.setBackground(pillBg(bg, 10, 0));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout.LayoutParams btnLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.leftMargin = dp(6);
        return lp;
    }

    private LinearLayout.LayoutParams lpMargin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private GradientDrawable pillBg(int col, float rad, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(rad * d);
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    private int dp(float v) { return Math.round(v * d); }
}
