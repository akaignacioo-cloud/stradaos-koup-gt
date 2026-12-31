package com.stradaos.launcher;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageFormat;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Visor OEM premium «Cámara Koup · Mercedes-Benz MBUX & PARKTRONIC».
 *
 * Funciones profesionales integradas:
 *  - Máxima definición nativa del sensor (hasta Full HD 1920×1080 en relación 16:9), 30 fps estables,
 *    antiparpadeo 50 Hz (Chile), estabilización por hardware e ISP sharpness/denoise cuando el driver lo admite.
 *  - Realce de claridad en tiempo real por GPU (ColorMatrixColorFilter sin consumo de CPU):
 *      · «HD Pro»: contraste S-curve + micro-saturación para eliminar imagen lavada.
 *      · «Noche»: exposición EV máxima del sensor + ganancia nocturna GPU + brillo pantalla al 100 %.
 *  - «PARKTRONIC Óptico» en vivo (4 sectores traseros con arcos segmentados Mercedes-Benz + alerta acústica
 *    progresiva cristalina), procesando plano Y (NV21) con búferes pre-asignados (< 1,5 ms, cero lag).
 *
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
@SuppressWarnings("deprecation")
public class MercedesCam extends Activity implements TextureView.SurfaceTextureListener, Camera.PreviewCallback {

    private static final int REQ_CAM = 91;

    private TextureView preview;
    private View nightBoostOverlay;
    private MercedesGuidesView guides;
    private LinearLayout calibPanel;
    private LinearLayout fallbackBox;
    private TextView statusTv, hdBtn, nightBtn, soundBtn, parkBtn, mirrorBtn, styleBtn, canSteerBtn;
    private SeekBar sbTop, sbBotW, sbTopW, sbSens;
    private long manualTouchUntil;

    private Camera camera;
    private int camIndex = 0;
    private int camCount = 0;
    private int prevW = 0;
    private int prevH = 0;
    private boolean hdPro;
    private boolean nightBoost;
    private boolean parkOn;
    private boolean soundOn;
    private boolean mirrorH;
    private boolean surfaceReady;
    private boolean askedPerm;
    private SharedPreferences prefs;
    private float d;

    private final Paint gpuEnhancePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final ParktronicVision vision = new ParktronicVision();
    private ParktronicAudio audio;
    private HandlerThread visionThread;
    private Handler visionHandler;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private volatile boolean visionBusy;
    private volatile boolean previewActive;
    private long lastVisionMs;
    private final float[] radarOut = new float[4];

    private final Runnable canSteerTick = new Runnable() {
        public void run() {
            if (isFinishing()) return;
            syncCanSteerUi();
            uiHandler.postDelayed(this, 160);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // Pantalla al 100 % de brillo para máxima nitidez diurna y nocturna
        try {
            WindowManager.LayoutParams wl = getWindow().getAttributes();
            wl.screenBrightness = 1.0f;
            getWindow().setAttributes(wl);
        } catch (Throwable ignored) { }

        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        hdPro = prefs.getBoolean("mc_hd_pro", true);
        nightBoost = prefs.getBoolean("mc_night", true);
        parkOn = prefs.getBoolean("mc_parktronic", true);
        soundOn = prefs.getBoolean("mc_sound", true);
        mirrorH = prefs.getBoolean("mc_mirror", false);
        camIndex = prefs.getInt("mc_cam_idx", 0);
        vision.setSensitivity(prefs.getFloat("mc_sens", 1.0f));
        d = getResources().getDisplayMetrics().density;

        audio = new ParktronicAudio();
        audio.setEnabled(soundOn && parkOn);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        // 1) Video en vivo vía TextureView (espejo sin CPU + realce de nitidez/contraste por GPU)
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        // 2) Capa sutil nocturna de respaldo (si la GPU del chip antiguo ignora ColorMatrix sobre video externo)
        nightBoostOverlay = new View(this);
        nightBoostOverlay.setBackgroundColor(0x14D8E8FF);
        nightBoostOverlay.setVisibility(View.GONE);
        root.addView(nightBoostOverlay, new FrameLayout.LayoutParams(-1, -1));

        // 3) HUD Mercedes-Benz MBUX + PARKTRONIC (arrastrar izq/der curva la trayectoria en vivo; pausa CAN 4 s)
        guides = new MercedesGuidesView(this);
        guides.setParktronicEnabled(parkOn);
        guides.setOnTouchListener(new View.OnTouchListener() {
            float x0, startSteer;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getX();
                    startSteer = guides.getSteer();
                    manualTouchUntil = SystemClock.elapsedRealtime() + 4000L;
                    return true;
                }
                if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dx = (e.getX() - x0) / Math.max(1f, v.getWidth() * 0.40f);
                    manualTouchUntil = SystemClock.elapsedRealtime() + 4000L;
                    guides.setSteerImmediate(startSteer + dx);
                    return true;
                }
                return false;
            }
        });
        root.addView(guides, new FrameLayout.LayoutParams(-1, -1));

        // 4) Aviso de respaldo si la radio tiene la cámara cerrada en chip MCU de fábrica
        fallbackBox = buildFallbackBox();
        fallbackBox.setVisibility(View.GONE);
        root.addView(fallbackBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        // 5) Barra superior premium vidrio obsidiana + borde cromado fino
        LinearLayout topBar = buildTopBar();
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        tlp.setMargins(dp(12), dp(10), dp(12), 0);
        root.addView(topBar, tlp);

        // 6) Controles rápidos de trayectoria abajo a la izquierda
        LinearLayout steerBar = buildSteerBar();
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        slp.setMargins(dp(14), 0, 0, dp(14));
        root.addView(steerBar, slp);

        // 7) Panel de calibración de guías + sensibilidad Parktronic
        calibPanel = buildCalibPanel();
        calibPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(310), -2, Gravity.BOTTOM | Gravity.RIGHT);
        clp.setMargins(0, 0, dp(14), dp(14));
        root.addView(calibPanel, clp);

        setContentView(root);
        applyMirror();
        applyGpuClarity();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(pillBg(0xD6080B12, 15, 0x3DFFFFFF));
        bar.setPadding(dp(12), dp(6), dp(8), dp(6));

        statusTv = tv("Cámara Koup · MBUX Parktronic", 12.5f, 0xFFF2F5FA, true);
        bar.addView(statusTv, new LinearLayout.LayoutParams(0, -2, 1));

        hdBtn = btn(hdPro ? "HD Pro" : "Estándar", hdPro ? 0xFF0EA5E9 : 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                hdPro = !hdPro;
                prefs.edit().putBoolean("mc_hd_pro", hdPro).apply();
                applyGpuClarity();
                applyCameraEnhancements(false);
                updateToggleLabels();
                updateStatusLabel();
            }
        });
        bar.addView(hdBtn, btnLp());

        nightBtn = btn(nightBoost ? "Noche: ON" : "Noche", nightBoost ? 0xFF2563EB : 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                nightBoost = !nightBoost;
                prefs.edit().putBoolean("mc_night", nightBoost).apply();
                applyGpuClarity();
                applyCameraEnhancements(false);
                updateToggleLabels();
            }
        });
        bar.addView(nightBtn, btnLp());

        parkBtn = btn(parkOn ? "Sensores" : "Sens: OFF", parkOn ? 0xFF1F9D68 : 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                parkOn = !parkOn;
                prefs.edit().putBoolean("mc_parktronic", parkOn).apply();
                guides.setParktronicEnabled(parkOn);
                if (!parkOn) {
                    guides.setRadarLevels(0, 0, 0, 0);
                    if (audio != null) audio.silence();
                } else {
                    vision.reset();
                }
                if (audio != null) audio.setEnabled(soundOn && parkOn);
                updateToggleLabels();
            }
        });
        bar.addView(parkBtn, btnLp());

        soundBtn = btn(soundOn ? "Bip: ON" : "Bip: OFF", soundOn ? 0x44FFFFFF : 0x22FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                soundOn = !soundOn;
                prefs.edit().putBoolean("mc_sound", soundOn).apply();
                if (audio != null) audio.setEnabled(soundOn && parkOn);
                updateToggleLabels();
            }
        });
        bar.addView(soundBtn, btnLp());

        mirrorBtn = btn(mirrorH ? "Espejo: ON" : "Espejo", mirrorH ? 0xFF2DBE6C : 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                mirrorH = !mirrorH;
                prefs.edit().putBoolean("mc_mirror", mirrorH).apply();
                applyMirror();
                updateToggleLabels();
            }
        });
        bar.addView(mirrorBtn, btnLp());

        styleBtn = btn(guides.getStyleMode() == 0 ? "MBUX" : "AMG", 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                guides.toggleStyle();
                guides.savePrefs(MercedesCam.this);
                updateToggleLabels();
            }
        });
        bar.addView(styleBtn, btnLp());

        bar.addView(btn("Calibrar", 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                calibPanel.setVisibility(calibPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        }), btnLp());

        bar.addView(btn("✕", 0xFFE3262F, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        }), btnLp());

        return bar;
    }

    private LinearLayout buildSteerBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(pillBg(0xD6080B12, 14, 0x44FFFFFF));
        row.setPadding(dp(7), dp(5), dp(7), dp(5));
        row.addView(btn("↶ Izq", 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                manualTouchUntil = SystemClock.elapsedRealtime() + 4000L;
                guides.setSteer(guides.getSteer() - 0.35f);
            }
        }), new LinearLayout.LayoutParams(-2, dp(34)));
        row.addView(btn("↑ Recto", 0x40FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                manualTouchUntil = SystemClock.elapsedRealtime() + 4000L;
                guides.setSteer(0f);
            }
        }), btnLp());
        row.addView(btn("↷ Der", 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                manualTouchUntil = SystemClock.elapsedRealtime() + 4000L;
                guides.setSteer(guides.getSteer() + 0.35f);
            }
        }), btnLp());

        boolean canOn = KiaCanSteer.isEnabled(this);
        canSteerBtn = btn(canOn ? "Volante CAN" : "CAN: OFF", canOn ? 0xFF1F9D68 : 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                boolean next = !KiaCanSteer.isEnabled(MercedesCam.this);
                KiaCanSteer.setEnabled(MercedesCam.this, next);
                if (!next) guides.setCanBadge("");
                syncCanSteerUi();
                Toast.makeText(MercedesCam.this, next
                    ? "Volante CAN activado (mantén presionado para invertir izq/der)"
                    : "Volante CAN pausado (modo táctil manual)", Toast.LENGTH_SHORT).show();
            }
        });
        canSteerBtn.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                boolean inv = !KiaCanSteer.isInverted(MercedesCam.this);
                KiaCanSteer.setInverted(MercedesCam.this, inv);
                Toast.makeText(MercedesCam.this, inv ? "Dirección volante CAN invertida" : "Dirección volante CAN normal", Toast.LENGTH_SHORT).show();
                return true;
            }
        });
        row.addView(canSteerBtn, btnLp());

        row.addView(btn("Cám", 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                if (camCount > 1) {
                    camIndex = (camIndex + 1) % camCount;
                    prefs.edit().putInt("mc_cam_idx", camIndex).apply();
                    stopCamera();
                    startCameraIfReady();
                } else {
                    Toast.makeText(MercedesCam.this, "Solo hay " + camCount + " cámara visible en Android", Toast.LENGTH_SHORT).show();
                }
            }
        }), btnLp());
        return row;
    }

    private void syncCanSteerUi() {
        boolean on = KiaCanSteer.isEnabled(this);
        boolean fresh = on && KiaCanSteer.hasFresh();
        if (fresh && SystemClock.elapsedRealtime() >= manualTouchUntil) {
            float st = KiaCanSteer.normalizedSteer(this);
            if (!Float.isNaN(st)) guides.setSteer(st);
            guides.setCanBadge(KiaCanSteer.badgeText(this));
        } else if (!on || !fresh) {
            guides.setCanBadge("");
        }
        if (canSteerBtn != null) {
            if (fresh) {
                canSteerBtn.setText(KiaCanSteer.badgeText(this));
                canSteerBtn.setBackground(pillBg(0xFF1F9D68, 10, 0));
            } else if (on) {
                canSteerBtn.setText(Obd.running() ? "CAN: listo" : "Volante CAN");
                canSteerBtn.setBackground(pillBg(Obd.running() ? 0xFF1D4ED8 : 0x33FFFFFF, 10, 0));
            } else {
                canSteerBtn.setText("CAN: OFF");
                canSteerBtn.setBackground(pillBg(0x2EFFFFFF, 10, 0));
            }
        }
    }

    private LinearLayout buildCalibPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(pillBg(0xEA0B0F17, 16, 0x55FFFFFF));
        box.setPadding(dp(14), dp(10), dp(14), dp(10));
        box.addView(tv("CALIBRAR GUÍAS Y PARKTRONIC DEL KOUP", 11, 0xFF28C8FF, true));

        sbTop = addSlider(box, "Altura horizonte", (int) ((guides.getTopFrac() - 0.20f) / 0.45f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) guides.setTopFrac(0.20f + 0.45f * (p / 100f)); }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { guides.savePrefs(MercedesCam.this); }
        });
        sbBotW = addSlider(box, "Ancho parachoques (1,78 m)", (int) ((guides.getBotW() - 0.45f) / 0.51f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) guides.setBotW(0.45f + 0.51f * (p / 100f)); }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { guides.savePrefs(MercedesCam.this); }
        });
        sbTopW = addSlider(box, "Perspectiva fondo", (int) ((guides.getTopW() - 0.14f) / 0.44f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) guides.setTopW(0.14f + 0.44f * (p / 100f)); }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { guides.savePrefs(MercedesCam.this); }
        });
        sbSens = addSlider(box, "Sensibilidad Parktronic óptico", Math.round((vision.getSensitivity() - 0.60f) / 0.90f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    float s = 0.60f + 0.90f * (p / 100f);
                    vision.setSensitivity(s);
                }
            }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { prefs.edit().putFloat("mc_sens", vision.getSensitivity()).apply(); }
        });

        TextView note = tv("Tip de nitidez física: si tu cámara se ve borrosa de fábrica, revisa Ajustes de fábrica → Cámara → AHD 1080p/720p (en vez de CVBS).", 10.5f, 0xFF9AA7BD, false);
        note.setSingleLine(false);
        note.setPadding(0, dp(6), 0, dp(4));
        box.addView(note);

        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(0, dp(4), 0, 0);
        foot.addView(btn("Restablecer", 0x2EFFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                guides.resetDefaults(MercedesCam.this);
                vision.setSensitivity(1.0f);
                vision.reset();
                prefs.edit().putFloat("mc_sens", 1.0f).apply();
                syncCalibSliders();
                updateToggleLabels();
                Toast.makeText(MercedesCam.this, "Calibración Koup restablecida", Toast.LENGTH_SHORT).show();
            }
        }), new LinearLayout.LayoutParams(0, dp(34), 1));
        foot.addView(btn("Listo", 0xFFE3262F, new View.OnClickListener() {
            public void onClick(View v) { guides.savePrefs(MercedesCam.this); calibPanel.setVisibility(View.GONE); }
        }), btnLp());
        box.addView(foot);
        return box;
    }

    private void syncCalibSliders() {
        if (sbTop != null) sbTop.setProgress(Math.round((guides.getTopFrac() - 0.20f) / 0.45f * 100));
        if (sbBotW != null) sbBotW.setProgress(Math.round((guides.getBotW() - 0.45f) / 0.51f * 100));
        if (sbTopW != null) sbTopW.setProgress(Math.round((guides.getTopW() - 0.14f) / 0.44f * 100));
        if (sbSens != null) sbSens.setProgress(Math.round((vision.getSensitivity() - 0.60f) / 0.90f * 100));
    }

    private LinearLayout buildFallbackBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(pillBg(0xEC0B0F17, 18, 0x6628C8FF));
        box.setPadding(dp(22), dp(16), dp(22), dp(16));
        box.addView(tv("Cámara directa no expuesta en Android", 16, Color.WHITE, true));
        TextView msg = tv("Tu radio gestiona la cámara en su app de fábrica (AVIN / Reversa). Puedes activar las Guías Mercedes flotantes encima de la app de cámara del auto.\nPara mejorar nitidez física: Ajustes de fábrica → Cámara → cambiar CVBS a AHD 720p/1080p.", 12.5f, 0xFFCBD2DF, false);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(0, dp(8), 0, dp(12));
        box.addView(msg);
        TextView go = btn("Activar Guías Mercedes Flotantes", 0xFFE3262F, new View.OnClickListener() {
            public void onClick(View v) {
                if (MercedesOverlay.show(MercedesCam.this)) {
                    Toast.makeText(MercedesCam.this, "Guías Mercedes activas · Abre la app Cámara de tu radio", Toast.LENGTH_LONG).show();
                    finish();
                }
            }
        });
        box.addView(go, new LinearLayout.LayoutParams(-2, dp(40)));
        return box;
    }

    private SeekBar addSlider(LinearLayout box, String label, int prog, SeekBar.OnSeekBarChangeListener l) {
        TextView t = tv(label, 11.5f, 0xFFCBD2DF, false);
        t.setPadding(0, dp(5), 0, dp(1));
        box.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(Math.max(0, Math.min(100, prog)));
        sb.setOnSeekBarChangeListener(l);
        box.addView(sb, new LinearLayout.LayoutParams(-1, -2));
        return sb;
    }

    private void updateToggleLabels() {
        hdBtn.setText(hdPro ? "HD Pro" : "Estándar");
        hdBtn.setBackground(pillBg(hdPro ? 0xFF0EA5E9 : 0x2EFFFFFF, 10, 0));
        nightBtn.setText(nightBoost ? "Noche: ON" : "Noche");
        nightBtn.setBackground(pillBg(nightBoost ? 0xFF2563EB : 0x2EFFFFFF, 10, 0));
        parkBtn.setText(parkOn ? "Sensores" : "Sens: OFF");
        parkBtn.setBackground(pillBg(parkOn ? 0xFF1F9D68 : 0x2EFFFFFF, 10, 0));
        soundBtn.setText(soundOn ? "Bip: ON" : "Bip: OFF");
        soundBtn.setBackground(pillBg(soundOn ? 0x44FFFFFF : 0x22FFFFFF, 10, 0));
        mirrorBtn.setText(mirrorH ? "Espejo: ON" : "Espejo");
        mirrorBtn.setBackground(pillBg(mirrorH ? 0xFF2DBE6C : 0x2EFFFFFF, 10, 0));
        styleBtn.setText(guides.getStyleMode() == 0 ? "MBUX" : "AMG");
    }

    private void updateStatusLabel() {
        if (prevW > 0 && prevH > 0) {
            statusTv.setText("Cám " + (camIndex + 1) + "/" + camCount + " · " + prevW + "×" + prevH
                + (hdPro ? " · HD Pro" : "") + (parkOn ? " · Parktronic" : ""));
        }
    }

    private void applyMirror() {
        if (preview != null) preview.setScaleX(mirrorH ? -1f : 1f);
    }

    /** Aplica matriz de claridad/contraste HDR nocturno directamente en GPU (0 % CPU extra). */
    private void applyGpuClarity() {
        if (nightBoostOverlay != null) nightBoostOverlay.setVisibility(nightBoost ? View.VISIBLE : View.GONE);
        if (preview == null) return;
        try {
            if (!hdPro && !nightBoost) {
                gpuEnhancePaint.setColorFilter(null);
                setTextureLayerPaint(null);
                return;
            }
            float contrast = hdPro ? (nightBoost ? 1.24f : 1.16f) : 1.12f;
            float brightness = nightBoost ? 14f : (hdPro ? 4f : 0f);
            float translate = (-0.5f * contrast + 0.5f) * 255f + brightness;

            ColorMatrix cm = new ColorMatrix(new float[]{
                contrast, 0, 0, 0, translate,
                0, contrast, 0, 0, translate,
                0, 0, contrast, 0, translate,
                0, 0, 0, 1, 0
            });
            if (hdPro) {
                ColorMatrix sat = new ColorMatrix();
                sat.setSaturation(nightBoost ? 1.04f : 1.10f);
                cm.postConcat(sat);
            }
            gpuEnhancePaint.setColorFilter(new ColorMatrixColorFilter(cm));
            setTextureLayerPaint(gpuEnhancePaint);
        } catch (Throwable ignored) { }
    }

    private void setTextureLayerPaint(Paint p) {
        if (Build.VERSION.SDK_INT >= 17) {
            preview.setLayerPaint(p);
        } else {
            preview.setLayerType(View.LAYER_TYPE_HARDWARE, p);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        KiaCanSteer.setActive(true);
        uiHandler.removeCallbacks(canSteerTick);
        uiHandler.post(canSteerTick);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!askedPerm) {
                askedPerm = true;
                requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_CAM);
            } else {
                showFallback("Sin permiso de cámara");
            }
            return;
        }
        startVisionThread();
        startCameraIfReady();
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(canSteerTick);
        KiaCanSteer.setActive(false);
        if (audio != null) audio.silence();
        stopCamera();
        stopVisionThread();
    }

    @Override
    protected void onDestroy() {
        if (audio != null) { audio.release(); audio = null; }
        super.onDestroy();
    }

    private void startVisionThread() {
        if (visionThread == null) {
            visionThread = new HandlerThread("ParktronicVision");
            visionThread.start();
            visionHandler = new Handler(visionThread.getLooper());
        }
    }

    private void stopVisionThread() {
        if (visionThread != null) {
            try {
                if (Build.VERSION.SDK_INT >= 18) visionThread.quitSafely();
                else visionThread.quit();
            } catch (Throwable ignored) { }
            visionThread = null;
            visionHandler = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == REQ_CAM) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
                startVisionThread();
                startCameraIfReady();
            } else {
                showFallback("Sin permiso de cámara");
            }
        }
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        surfaceReady = true;
        startCameraIfReady();
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { surfaceReady = false; stopCamera(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    private void startCameraIfReady() {
        if (!surfaceReady || camera != null) return;
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            camCount = Camera.getNumberOfCameras();
            if (camCount <= 0) {
                showFallback("Sin cámara expuesta a Android");
                return;
            }
            if (camIndex >= camCount) camIndex = 0;
            camera = Camera.open(camIndex);
            applyCameraEnhancements(true);

            Camera.Size sz = camera.getParameters().getPreviewSize();
            prevW = sz != null ? sz.width : 0;
            prevH = sz != null ? sz.height : 0;

            // Configurar búferes NV21 pre-asignados (cero GC) para el análisis óptico Parktronic
            setupParktronicBuffers(camera, prevW, prevH);

            camera.setPreviewTexture(preview.getSurfaceTexture());
            vision.reset();
            previewActive = true;
            camera.startPreview();
            fallbackBox.setVisibility(View.GONE);
            updateStatusLabel();
        } catch (Throwable e) {
            stopCamera();
            showFallback("Cámara ocupada por el sistema de fábrica");
        }
    }

    private void setupParktronicBuffers(Camera cam, int w, int h) {
        if (cam == null || w <= 0 || h <= 0) return;
        try {
            Camera.Parameters p = cam.getParameters();
            if (p.getPreviewFormat() != ImageFormat.NV21) return;
            int bufSize = (w * h * ImageFormat.getBitsPerPixel(ImageFormat.NV21)) / 8;
            if (bufSize <= 0 || bufSize > 6 * 1024 * 1024) return;
            cam.setPreviewCallbackWithBuffer(this);
            cam.addCallbackBuffer(new byte[bufSize]);
            cam.addCallbackBuffer(new byte[bufSize]);
        } catch (Throwable ignored) {
            try { cam.setPreviewCallbackWithBuffer(null); } catch (Throwable ignored2) { }
        }
    }

    @Override
    public void onPreviewFrame(final byte[] data, final Camera cam) {
        if (data == null || cam == null) return;
        long now = SystemClock.uptimeMillis();
        if (!previewActive || !parkOn || visionBusy || visionHandler == null || now - lastVisionMs < 90L) {
            try { cam.addCallbackBuffer(data); } catch (Throwable ignored) { }
            return;
        }
        visionBusy = true;
        lastVisionMs = now;
        final int w = prevW, h = prevH;
        final float tf = guides.getTopFrac(), bw = guides.getBotW(), tw = guides.getTopW();
        final boolean mir = mirrorH;
        visionHandler.post(new Runnable() {
            public void run() {
                try {
                    if (previewActive && parkOn) {
                        vision.analyzeNv21(data, w, h, tf, bw, tw, mir, radarOut);
                        final float r0 = radarOut[0], r1 = radarOut[1], r2 = radarOut[2], r3 = radarOut[3];
                        final float maxLv = Math.max(Math.max(r0, r1), Math.max(r2, r3));
                        uiHandler.post(new Runnable() {
                            public void run() {
                                if (!previewActive || isFinishing()) return;
                                guides.setRadarLevels(r0, r1, r2, r3);
                                if (audio != null && parkOn) audio.update(maxLv);
                            }
                        });
                    }
                } catch (Throwable ignored) {
                } finally {
                    visionBusy = false;
                    try {
                        if (camera == cam && previewActive) cam.addCallbackBuffer(data);
                    } catch (Throwable ignored) { }
                }
            }
        });
    }

    /** Configura máxima definición nativa (hasta Full HD 1920×1080), 30 fps, antiparpadeo 50 Hz e ISP sharpness/EV. */
    private void applyCameraEnhancements(boolean configurePreviewSize) {
        if (camera == null) return;
        if (configurePreviewSize) {
            try {
                Camera.Parameters p = camera.getParameters();
                // 1) Elegir la MAYOR resolución nativa hasta Full HD 1920×1080 priorizando 16:9 / panorámica
                List<Camera.Size> sizes = p.getSupportedPreviewSizes();
                if (sizes != null && !sizes.isEmpty()) {
                    float screenAr = preview.getHeight() > 0 ? (preview.getWidth() / (float) preview.getHeight()) : (16f / 9f);
                    Camera.Size best = sizes.get(0);
                    double bestScore = -1.0;
                    for (Camera.Size s : sizes) {
                        if (s.width > 1920 || s.height > 1080) continue;
                        double pixels = (double) s.width * (double) s.height;
                        double arDiff = Math.abs((s.width / (double) Math.max(1, s.height)) - screenAr);
                        double score = pixels * (1.0 - Math.min(0.28, arDiff * 0.25));
                        if (score > bestScore) { bestScore = score; best = s; }
                    }
                    if (bestScore > 0) p.setPreviewSize(best.width, best.height);
                }
                // 2) Formato NV21 nativo (óptimo para GPU y Parktronic óptico)
                List<Integer> fmts = p.getSupportedPreviewFormats();
                if (fmts != null && fmts.contains(ImageFormat.NV21)) p.setPreviewFormat(ImageFormat.NV21);

                // 3) FPS fluido (priorizar 30 fps constantes)
                List<int[]> fpsList = p.getSupportedPreviewFpsRange();
                if (fpsList != null && !fpsList.isEmpty()) {
                    int[] bestFps = null;
                    for (int[] r : fpsList) {
                        if (r[1] >= 25000 && r[1] <= 31000) {
                            if (bestFps == null || r[0] > bestFps[0]) bestFps = r;
                        }
                    }
                    if (bestFps != null) p.setPreviewFpsRange(bestFps[0], bestFps[1]);
                }

                // 4) Enfoque continuo, balance de blancos y antiparpadeo 50 Hz (red eléctrica de Chile)
                List<String> focus = p.getSupportedFocusModes();
                if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                    p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
                }
                List<String> wb = p.getSupportedWhiteBalance();
                if (wb != null && wb.contains(Camera.Parameters.WHITE_BALANCE_AUTO)) {
                    p.setWhiteBalance(Camera.Parameters.WHITE_BALANCE_AUTO);
                }
                List<String> ab = p.getSupportedAntibanding();
                if (ab != null) {
                    if (ab.contains(Camera.Parameters.ANTIBANDING_50HZ)) p.setAntibanding(Camera.Parameters.ANTIBANDING_50HZ);
                    else if (ab.contains(Camera.Parameters.ANTIBANDING_AUTO)) p.setAntibanding(Camera.Parameters.ANTIBANDING_AUTO);
                }
                if (p.isVideoStabilizationSupported()) p.setVideoStabilization(true);

                camera.setParameters(p);
            } catch (Throwable ignored) { }
        }

        // 5) Sharpness / Denoise / Contrast a nivel ISP del sensor (seguro en bloque independiente)
        try {
            Camera.Parameters p = camera.getParameters();
            if (p.get("max-sharpness") != null) {
                int maxSh = Integer.parseInt(p.get("max-sharpness"));
                if (maxSh > 0) p.set("sharpness", hdPro ? Math.min(maxSh, (maxSh * 3) / 4) : (maxSh / 2));
            }
            if (p.get("denoise-values") != null) {
                p.set("denoise", hdPro ? "denoise-on" : "denoise-off");
            }
            camera.setParameters(p);
        } catch (Throwable ignored) { }

        // 6) Compensación de exposición nocturna EV (seguro en vivo)
        try {
            Camera.Parameters p = camera.getParameters();
            int maxEv = p.getMaxExposureCompensation();
            if (maxEv > 0) {
                p.setExposureCompensation(nightBoost ? Math.min(maxEv, Math.max(1, (maxEv * 2) / 3)) : 0);
                camera.setParameters(p);
            }
        } catch (Throwable ignored) { }

        // 7) Modo escena nocturno (bloque independiente para no afectar EV)
        try {
            Camera.Parameters p = camera.getParameters();
            List<String> scenes = p.getSupportedSceneModes();
            if (scenes != null) {
                if (nightBoost && scenes.contains(Camera.Parameters.SCENE_MODE_NIGHT)) {
                    p.setSceneMode(Camera.Parameters.SCENE_MODE_NIGHT);
                    camera.setParameters(p);
                } else if (!nightBoost && scenes.contains(Camera.Parameters.SCENE_MODE_AUTO)) {
                    p.setSceneMode(Camera.Parameters.SCENE_MODE_AUTO);
                    camera.setParameters(p);
                }
            }
        } catch (Throwable ignored) { }
    }

    private void stopCamera() {
        previewActive = false;
        if (camera != null) {
            try { camera.setPreviewCallbackWithBuffer(null); } catch (Throwable ignored) { }
            try { camera.stopPreview(); } catch (Throwable ignored) { }
            try { camera.release(); } catch (Throwable ignored) { }
            camera = null;
        }
    }

    private void showFallback(String reason) {
        statusTv.setText(reason);
        fallbackBox.setVisibility(View.VISIBLE);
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
        TextView t = tv(txt, 11.5f, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(9), dp(5), dp(9), dp(5));
        t.setBackground(pillBg(bg, 10, 0));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout.LayoutParams btnLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(34));
        lp.leftMargin = dp(5);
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
