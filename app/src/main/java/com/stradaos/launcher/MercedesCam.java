package com.stradaos.launcher;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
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
 * Visor «Cámara Koup · Guías Mercedes» con mejora visual en tiempo real (brillo/noche, contraste,
 * pantalla al 100 % de brillo, espejo horizontal) y guías curvas estilo Mercedes-Benz calibrables.
 *
 * Si la pantalla del auto tiene la cámara de reversa bloqueada en el chip de fábrica (MCU) y no la expone
 * a Android, muestra un aviso claro con acceso en 1 toque a las Guías Mercedes Flotantes sobre la app de fábrica.
 * Compatible con Android 4.1+ (API 16), Java 8 sin lambdas.
 */
@SuppressWarnings("deprecation")
public class MercedesCam extends Activity implements TextureView.SurfaceTextureListener {

    private static final int REQ_CAM = 91;

    private TextureView preview;
    private View nightBoostOverlay;
    private MercedesGuidesView guides;
    private LinearLayout calibPanel;
    private LinearLayout fallbackBox;
    private TextView statusTv, nightBtn, mirrorBtn, styleBtn;
    private SeekBar sbTop, sbBotW, sbTopW;

    private Camera camera;
    private int camIndex = 0;
    private int camCount = 0;
    private boolean nightBoost;
    private boolean mirrorH;
    private boolean surfaceReady;
    private boolean askedPerm;
    private SharedPreferences prefs;
    private float d;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // Subir brillo de pantalla al máximo mientras se usa la cámara de retroceso (mejora visibilidad nocturna)
        try {
            WindowManager.LayoutParams wl = getWindow().getAttributes();
            wl.screenBrightness = 1.0f;
            getWindow().setAttributes(wl);
        } catch (Throwable ignored) { }

        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        nightBoost = prefs.getBoolean("mc_night", true);
        mirrorH = prefs.getBoolean("mc_mirror", false);
        camIndex = prefs.getInt("mc_cam_idx", 0);
        d = getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        // 1) Video en vivo vía TextureView (permite espejo horizontal sin costo de CPU)
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        // 2) Capa sutil de realce nocturno (levanta sombras cuando el sensor no soporta EV alto)
        nightBoostOverlay = new View(this);
        nightBoostOverlay.setBackgroundColor(0x18D8E8FF);
        nightBoostOverlay.setVisibility(View.GONE);
        root.addView(nightBoostOverlay, new FrameLayout.LayoutParams(-1, -1));

        // 3) Guías estilo Mercedes-Benz (arrastrar izquierda/derecha dobla la trayectoria en vivo)
        guides = new MercedesGuidesView(this);
        guides.setOnTouchListener(new View.OnTouchListener() {
            float x0, startSteer;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getX();
                    startSteer = guides.getSteer();
                    return true;
                }
                if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dx = (e.getX() - x0) / Math.max(1f, v.getWidth() * 0.42f);
                    guides.setSteer(startSteer + dx);
                    return true;
                }
                return false;
            }
        });
        root.addView(guides, new FrameLayout.LayoutParams(-1, -1));

        // 4) Aviso de respaldo si la radio no expone la cámara a Android (hardware MCU)
        fallbackBox = buildFallbackBox();
        fallbackBox.setVisibility(View.GONE);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        root.addView(fallbackBox, flp);

        // 5) Barra superior compacta (estado + realce noche + espejo + cambiar cámara + calibrar + cerrar)
        LinearLayout topBar = buildTopBar();
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        tlp.setMargins(dp(12), dp(10), dp(12), 0);
        root.addView(topBar, tlp);

        // 6) Controles rápidos de trayectoria abajo a la izquierda (Izq / Recto / Der)
        LinearLayout steerBar = buildSteerBar();
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
        slp.setMargins(dp(14), 0, 0, dp(14));
        root.addView(steerBar, slp);

        // 7) Panel deslizable de calibración fina (oculto hasta tocar «Calibrar»)
        calibPanel = buildCalibPanel();
        calibPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(300), -2, Gravity.BOTTOM | Gravity.RIGHT);
        clp.setMargins(0, 0, dp(14), dp(14));
        root.addView(calibPanel, clp);

        setContentView(root);
        applyMirror();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(pillBg(0xC80B0E14, 14, 0x44FFFFFF));
        bar.setPadding(dp(12), dp(7), dp(10), dp(7));

        statusTv = tv("Cámara Koup · Guías Mercedes", 13.5f, Color.WHITE, true);
        bar.addView(statusTv, new LinearLayout.LayoutParams(0, -2, 1));

        nightBtn = btn(nightBoost ? "Noche: ON" : "Noche: OFF", nightBoost ? 0xFF2563EB : 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                nightBoost = !nightBoost;
                prefs.edit().putBoolean("mc_night", nightBoost).apply();
                applyCameraEnhancements(false);
                updateToggleLabels();
            }
        });
        bar.addView(nightBtn, btnLp());

        mirrorBtn = btn(mirrorH ? "Espejo: ON" : "Espejo", mirrorH ? 0xFF2DBE6C : 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                mirrorH = !mirrorH;
                prefs.edit().putBoolean("mc_mirror", mirrorH).apply();
                applyMirror();
                updateToggleLabels();
            }
        });
        bar.addView(mirrorBtn, btnLp());

        styleBtn = btn(guides.getStyleMode() == 0 ? "MBUX" : "AMG", 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                guides.toggleStyle();
                guides.savePrefs(MercedesCam.this);
                updateToggleLabels();
            }
        });
        bar.addView(styleBtn, btnLp());

        bar.addView(btn("Cambiar", 0x33FFFFFF, new View.OnClickListener() {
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

        bar.addView(btn("Calibrar", 0x33FFFFFF, new View.OnClickListener() {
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
        row.setBackground(pillBg(0xC80B0E14, 14, 0x55E3262F));
        row.setPadding(dp(8), dp(6), dp(8), dp(6));
        row.addView(btn("↶ Izq", 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) { guides.setSteer(guides.getSteer() - 0.35f); }
        }), new LinearLayout.LayoutParams(-2, dp(36)));
        row.addView(btn("↑ Recto", 0x44FFFFFF, new View.OnClickListener() {
            public void onClick(View v) { guides.setSteer(0f); }
        }), btnLp());
        row.addView(btn("↷ Der", 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) { guides.setSteer(guides.getSteer() + 0.35f); }
        }), btnLp());
        return row;
    }

    private LinearLayout buildCalibPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(pillBg(0xE60D1017, 16, 0x55FFFFFF));
        box.setPadding(dp(14), dp(10), dp(14), dp(10));
        box.addView(tv("CALIBRAR GUÍAS AL PARACHOQUES DEL KOUP", 11, 0xFFE3262F, true));

        sbTop = addSlider(box, "Altura horizonte", (int) ((guides.getTopFrac() - 0.20f) / 0.45f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) guides.setTopFrac(0.20f + 0.45f * (p / 100f)); }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { guides.savePrefs(MercedesCam.this); }
        });
        sbBotW = addSlider(box, "Ancho parachoques", (int) ((guides.getBotW() - 0.45f) / 0.51f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) guides.setBotW(0.45f + 0.51f * (p / 100f)); }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { guides.savePrefs(MercedesCam.this); }
        });
        sbTopW = addSlider(box, "Perspectiva fondo", (int) ((guides.getTopW() - 0.14f) / 0.44f * 100), new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) guides.setTopW(0.14f + 0.44f * (p / 100f)); }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { guides.savePrefs(MercedesCam.this); }
        });

        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(0, dp(6), 0, 0);
        foot.addView(btn("Restablecer Koup", 0x33FFFFFF, new View.OnClickListener() {
            public void onClick(View v) {
                guides.resetDefaults(MercedesCam.this);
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
    }

    private LinearLayout buildFallbackBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(pillBg(0xE60E121B, 18, 0x66E3262F));
        box.setPadding(dp(20), dp(16), dp(20), dp(16));
        box.addView(tv("Cámara directa no expuesta en Android", 16, Color.WHITE, true));
        TextView msg = tv("Tu radio maneja la cámara desde su app de fábrica (AVIN / Reversa). Puedes activar las Guías Mercedes flotantes encima de la app de cámara del auto:", 13, 0xFFCBD2DF, false);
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
        t.setPadding(0, dp(6), 0, dp(2));
        box.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(Math.max(0, Math.min(100, prog)));
        sb.setOnSeekBarChangeListener(l);
        box.addView(sb, new LinearLayout.LayoutParams(-1, -2));
        return sb;
    }

    private void updateToggleLabels() {
        nightBtn.setText(nightBoost ? "Noche: ON" : "Noche: OFF");
        nightBtn.setBackground(pillBg(nightBoost ? 0xFF2563EB : 0x33FFFFFF, 10, 0));
        mirrorBtn.setText(mirrorH ? "Espejo: ON" : "Espejo");
        mirrorBtn.setBackground(pillBg(mirrorH ? 0xFF2DBE6C : 0x33FFFFFF, 10, 0));
        styleBtn.setText(guides.getStyleMode() == 0 ? "MBUX" : "AMG");
    }

    private void applyMirror() {
        if (preview != null) preview.setScaleX(mirrorH ? -1f : 1f);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!askedPerm) {
                askedPerm = true;
                requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_CAM);
            } else {
                showFallback("Sin permiso de cámara");
            }
            return;
        }
        startCameraIfReady();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopCamera();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == REQ_CAM) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startCameraIfReady();
            else showFallback("Sin permiso de cámara");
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
            camera.setPreviewTexture(preview.getSurfaceTexture());
            camera.startPreview();
            fallbackBox.setVisibility(View.GONE);
            Camera.Size sz = camera.getParameters().getPreviewSize();
            statusTv.setText("Cámara " + (camIndex + 1) + "/" + camCount + (sz != null ? " · " + sz.width + "×" + sz.height : "") + " · Guías Mercedes");
        } catch (Throwable e) {
            stopCamera();
            showFallback("Cámara ocupada por el sistema de fábrica");
        }
    }

    /** Aplica resolución HD fluida (antes de startPreview) y realce de exposición nocturna en vivo sin romper drivers Camera1. */
    private void applyCameraEnhancements(boolean configurePreviewSize) {
        if (nightBoostOverlay != null) nightBoostOverlay.setVisibility(nightBoost ? View.VISIBLE : View.GONE);
        if (camera == null) return;
        if (configurePreviewSize) {
            try {
                Camera.Parameters p = camera.getParameters();
                List<Camera.Size> sizes = p.getSupportedPreviewSizes();
                if (sizes != null && !sizes.isEmpty()) {
                    Camera.Size best = sizes.get(0);
                    int bestScore = -1;
                    for (Camera.Size s : sizes) {
                        if (s.width > 1280 || s.height > 720) continue;
                        int score = s.width * s.height;
                        if (score > bestScore) { bestScore = score; best = s; }
                    }
                    if (bestScore > 0) p.setPreviewSize(best.width, best.height);
                }
                List<String> focus = p.getSupportedFocusModes();
                if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                    p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
                }
                camera.setParameters(p);
            } catch (Throwable ignored) { }
        }
        // Exposición EV independiente (segura en vivo)
        try {
            Camera.Parameters p = camera.getParameters();
            int maxEv = p.getMaxExposureCompensation();
            if (maxEv > 0) {
                p.setExposureCompensation(nightBoost ? Math.min(maxEv, Math.max(1, maxEv * 2 / 3)) : 0);
                camera.setParameters(p);
            }
        } catch (Throwable ignored) { }
        // Modo escena independiente (algunos HAL rechazan sceneMode en vivo; no afecta EV)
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
        if (camera != null) {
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

    private GradientDrawable pillBg(int col, float rad, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(col);
        g.setCornerRadius(rad * d);
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    private int dp(float v) { return Math.round(v * d); }
}
