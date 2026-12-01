package com.violettaxeon.fotograma;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.location.Location;
import android.location.LocationManager;
import android.util.Rational;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Camera;
import androidx.camera.core.DynamicRange;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ViewPort;
import androidx.camera.extensions.ExtensionMode;
import androidx.camera.extensions.ExtensionsManager;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Recorder;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CameraActivity extends ComponentActivity {
    private static final String TAG = "Fotograma";
    private static final String WELCOME_SEEN = "welcome_seen";
    private static final ExecutorService PHOTO_WORKER = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String> cameraPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    openCamera();
                } else {
                    showPermissionAction();
                }
            });
    private final ActivityResultLauncher<Intent> filterPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), this::applyFilterSelection);

    private PrivateLibrary library;
    private PreviewView viewfinder;
    private TextView shutter;
    private TextView status;
    private enum Mode {
        PORTRAIT("Retrato"), VIDEO("Video"), PHOTO("Foto"), PRO("Pro"), PANORAMA("Panorámica");

        final String label;
        Mode(String label) { this.label = label; }
    }

    private Mode captureMode = Mode.PHOTO;
    private final java.util.EnumMap<Mode, TextView> modeButtons = new java.util.EnumMap<>(Mode.class);
    private final ProControls pro = new ProControls();
    private TextView moreButton;
    private TextView modeAction;
    private boolean recordingPaused;
    private boolean pausePending;
    private int portraitStrength = 100;
    private LinearLayout cameraIndicators;
    private HorizontalScrollView modeScroll;
    private Mode centeredMode;
    private TextView proButton;
    private TextView liveButton;
    private View quickPanel;
    private LiquidGlassBackdrop glassBackdrop;
    private Camera camera;
    private Location recentLocation;
    private CancellationSignal locationRequest;
    private ExtensionsManager extensions;
    private boolean hdrAvailable;
    private boolean hdrActive;
    private boolean videoHdrAvailable;
    private boolean videoHdrActive;
    private boolean portraitActive;
    private final java.util.LinkedHashMap<String, Quality> qualities = new java.util.LinkedHashMap<>();
    private static final String AUTO_QUALITY = "Automática";
    private final ActivityResultLauncher<Intent> settings = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), this::settingsReturned);
    private final ActivityResultLauncher<String> locationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) refreshLocation();
                else if (status != null) status.setText("Ubicación desactivada por permiso");
            });
    private TextView filterButton;
    private TextView gallery;
    private TextView switchLens;
    private TextView permissionButton;
    private ViewfinderGuides guides;
    private ProcessCameraProvider provider;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private VideoCapture<Recorder> liveCapture;
    private LiveShot liveShot;
    private final java.util.ArrayList<File> panoramaFrames = new java.util.ArrayList<>();
    private Recording recording;
    private CaptureFilter filter = CaptureFilter.FILM;
    private CaptureFilter videoFilter = CaptureFilter.ORIGINAL;
    private HandlerThread videoEffectsThread;
    private VideoLook videoLook;
    private boolean videoEffectFailed;
    private boolean opening;
    private boolean front;
    private boolean busy;

    private final ActivityResultLauncher<String> microphonePermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (isVideoMode() && videoCapture != null && !isFinishing()) {
                    recordVideo(granted);
                }
            });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        library = new PrivateLibrary(this);
        if (state != null) {
            captureMode = Mode.valueOf(state.getString("mode_name", Mode.PHOTO.name()));
            front = state.getBoolean("front");
            portraitStrength = state.getInt("portrait_strength", 100);
        }
        var preferences = getPreferences(MODE_PRIVATE);
        filter = CaptureFilter.fromName(preferences.getString("filter", null), false);
        videoFilter = CaptureFilter.fromName(preferences.getString("video_filter", null), true);
        if (preferences.getBoolean(WELCOME_SEEN, false)) {
            startCameraScreen();
        } else {
            setContentView(new WelcomeScreen(this, () -> {
                preferences.edit().putBoolean(WELCOME_SEEN, true).apply();
                startCameraScreen();
            }));
        }
    }

    private void startCameraScreen() {
        buildScreen();
        viewfinder.post(() -> {
            if (hasPermission(Manifest.permission.CAMERA)) {
                openCamera();
            } else if (!getPreferences(MODE_PRIVATE).getBoolean("camera_requested", false)) {
                requestCamera();
            } else {
                showPermissionAction();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (guides != null) {
            guides.resume();
            refreshLocation();
        }
        if (viewfinder != null && viewfinder.isLaidOut() && hasPermission(Manifest.permission.CAMERA)
                && !opening && provider == null) {
            openCamera();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("mode_name", captureMode.name());
        state.putBoolean("front", front);
        state.putInt("portrait_strength", portraitStrength);
    }

    private void buildScreen() {
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(CaptureUi.BASE);
        CaptureUi.fitSystemBars(shell, 10);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER);
        cameraIndicators = new LinearLayout(this);
        cameraIndicators.setGravity(Gravity.CENTER);
        topBar.addView(cameraIndicators, new LinearLayout.LayoutParams(0, -2, 1));
        shell.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        shell.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));

        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(CaptureUi.rounded(this, 0xff192525, Color.TRANSPARENT, 26));
        frame.setClipToOutline(true);
        screen.addView(frame, new LinearLayout.LayoutParams(landscape ? 0 : -1, landscape ? -1 : 0, 1));

        viewfinder = new PreviewView(this);
        viewfinder.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        viewfinder.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        frame.addView(viewfinder, new FrameLayout.LayoutParams(-1, -1));

        guides = new ViewfinderGuides(this);
        configureGuides();
        frame.addView(guides, new FrameLayout.LayoutParams(-1, -1));
        guides.resume();
        viewfinder.setOnTouchListener((view, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_UP) {
                view.performClick();
                focusAt(event.getX(), event.getY());
            }
            return true;
        });

        moreButton = CaptureUi.control(this, "Controles", view -> {
            boolean show = quickPanel.getVisibility() != View.VISIBLE;
            quickPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            moreButton.setSelected(show);
            moreButton.setText(show ? "×" : "⠿");
            moreButton.setContentDescription(show ? "Cerrar controles" : "Abrir controles");
            if (show) {
                quickPanel.setAlpha(0f);
                quickPanel.animate().alpha(1f).setDuration(180).start();
                if (Build.VERSION.SDK_INT >= 33 && glassBackdrop != null) glassBackdrop.refresh();
            }
        });
        moreButton.setBackground(CaptureUi.liquidGlass(this, false, false));

        moreButton.setText("⠿");
        moreButton.setTextSize(20);
        moreButton.setContentDescription("Abrir controles");

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(8), dp(10), dp(8));
        panel.setBackgroundColor(Color.TRANSPARENT);
        filterButton = CaptureUi.control(this, "", view -> {
            hideQuickPanel();
            showFilters();
        });
        panel.addView(filterButton, new LinearLayout.LayoutParams(-1, -2));
        proButton = CaptureUi.control(this, "Controles Pro", view -> {
            hideQuickPanel();
            if (camera != null) pro.show(this, camera, CameraHardware.isMotoG05() && front, () -> pro.apply(camera));
        });
        panel.addView(proButton, new LinearLayout.LayoutParams(-1, -2));
        liveButton = CaptureUi.control(this, "", view -> {
            var prefs = CameraSettingsActivity.preferences(this);
            prefs.edit().putBoolean(CameraSettingsActivity.LIVE,
                    !prefs.getBoolean(CameraSettingsActivity.LIVE, false)).apply();
            hideQuickPanel();
            if (hasPermission(Manifest.permission.CAMERA)) openCamera();
            else updateControls();
        });
        panel.addView(liveButton, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(CaptureUi.control(this, "Configuración", view -> showSettings()),
                new LinearLayout.LayoutParams(-1, -2));
        ScrollView panelScroll = new ScrollView(this);
        panelScroll.addView(panel);
        panelScroll.setBackground(CaptureUi.liquidGlass(this, false, true));
        FrameLayout panelSurface = new FrameLayout(this);
        panelSurface.setBackground(CaptureUi.rounded(this, 0xff192627, Color.TRANSPARENT, 25));
        panelSurface.setClipToOutline(true);
        if (Build.VERSION.SDK_INT >= 33) {
            panelSurface.setBackground(CaptureUi.rounded(this, Color.TRANSPARENT, Color.TRANSPARENT, 25));
            glassBackdrop = new LiquidGlassBackdrop(this, viewfinder);
            panelSurface.addView(glassBackdrop, new FrameLayout.LayoutParams(-1, -1));
        }
        panelSurface.addView(panelScroll, new FrameLayout.LayoutParams(-1, -1));
        quickPanel = panelSurface;
        quickPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(dp(215),
                dp(landscape ? 168 : 200), Gravity.BOTTOM | Gravity.END);
        bottom.setMargins(dp(12), 0, dp(12), dp(12));
        frame.addView(quickPanel, bottom);

        permissionButton = CaptureUi.control(this, "Permitir cámara", view -> requestCamera());
        permissionButton.setVisibility(View.GONE);
        frame.addView(permissionButton, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(dp(8), dp(8), dp(8), 0);
        screen.addView(dock, new LinearLayout.LayoutParams(landscape ? dp(196) : -1, landscape ? -1 : -2));

        FrameLayout controls = new FrameLayout(this);
        int shutterSize = dp(landscape ? 60 : 74);
        dock.addView(controls, new LinearLayout.LayoutParams(-1, shutterSize + dp(12)));
        gallery = CaptureUi.control(this, "▧", view ->
                startActivity(new Intent(this, LibraryActivity.class)));
        gallery.setContentDescription("Biblioteca privada");
        switchLens = CaptureUi.control(this, "⟳", view -> {
            front = !front;
            openCamera();
        });
        switchLens.setContentDescription("Cambiar cámara");
        for (TextView side : new TextView[]{gallery, switchLens}) {
            side.setPadding(0, 0, 0, 0);
            side.setTextSize(25);
            side.setBackground(CaptureUi.rounded(this, 0xff233036, 0xff526363, 28));
        }
        int sideSize = dp(48);
        modeAction = CaptureUi.control(this, "", view -> runModeAction());
        modeAction.setPadding(0, 0, 0, 0);
        modeAction.setTextSize(23);
        controls.addView(modeAction, new FrameLayout.LayoutParams(sideSize, sideSize,
                Gravity.START | Gravity.CENTER_VERTICAL));
        moreButton.setPadding(0, 0, 0, 0);
        controls.addView(moreButton, new FrameLayout.LayoutParams(sideSize, sideSize,
                Gravity.END | Gravity.CENTER_VERTICAL));
        shutter = CaptureUi.control(this, "", view -> capture());
        shutter.setPadding(0, 0, 0, 0);
        controls.addView(shutter, new FrameLayout.LayoutParams(shutterSize, shutterSize, Gravity.CENTER));

        status = CaptureUi.label(this, getString(R.string.camera_loading), 13, CaptureUi.MUTED);
        status.setMinHeight(dp(38));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        dock.addView(status, new LinearLayout.LayoutParams(-1, -2));
        modeScroll = new HorizontalScrollView(this) {
            @Override public void fling(int velocityX) {
                // Settle on a mode when the finger is released.
            }

            @Override public boolean onTouchEvent(android.view.MotionEvent event) {
                boolean handled = super.onTouchEvent(event);
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                    settleMode();
                } else if (event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                    centerMode();
                }
                return handled;
            }
        };
        modeScroll.setHorizontalScrollBarEnabled(false);
        modeScroll.setFillViewport(true);
        LinearLayout modes = new LinearLayout(this);
        modes.setGravity(Gravity.CENTER);
        modeScroll.setBackground(CaptureUi.rounded(this, 0xff182226, 0xff33464a, 26));
        modes.setPadding(dp(8), dp(3), dp(8), dp(3));
        modeScroll.addView(modes);
        for (Mode option : Mode.values()) {
            TextView button = CaptureUi.control(this, option.label, view -> selectMode(option));
            button.setText(option.label.toUpperCase(java.util.Locale.ROOT));
            modeButtons.put(option, button);
            modes.addView(button);
        }
        modeScroll.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) {
                modes.setPadding(Math.max(dp(8), (modeScroll.getWidth() - modeButtons.get(Mode.PORTRAIT).getWidth()) / 2),
                        dp(3), Math.max(dp(8), (modeScroll.getWidth() - modeButtons.get(Mode.PANORAMA).getWidth()) / 2),
                        dp(3));
                centerMode();
            }
        });
        modes.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) centerMode();
        });
        LinearLayout modeDock = new LinearLayout(this);
        modeDock.setGravity(Gravity.CENTER_VERTICAL);
        modeDock.addView(gallery, new LinearLayout.LayoutParams(sideSize, sideSize));
        LinearLayout.LayoutParams strip = new LinearLayout.LayoutParams(0, -2, 1);
        strip.setMarginStart(dp(8));
        strip.setMarginEnd(dp(8));
        modeDock.addView(modeScroll, strip);
        modeDock.addView(switchLens, new LinearLayout.LayoutParams(sideSize, sideSize));
        shell.addView(modeDock, new LinearLayout.LayoutParams(-1, -2));
        setContentView(shell);
        updateControls();
    }

    private void updateControls() {
        boolean ready = !opening && (isVideoMode() ? videoCapture != null : imageCapture != null);
        boolean canChange = !busy && recording == null && !opening;
        for (var entry : modeButtons.entrySet()) {
            boolean selected = entry.getKey() == captureMode;
            TextView button = entry.getValue();
            button.setSelected(selected);
            button.setEnabled(canChange);
            button.setTextColor(selected ? CaptureUi.MINT : CaptureUi.MUTED);
            button.setBackground(selected ? CaptureUi.rounded(this, 0xff344d4c, 0xff597875, 24) : null);
        }
        if (centeredMode != captureMode) {
            centeredMode = captureMode;
            centerMode();
        }
        updateIndicators();
        updateModeAction(canChange);
        proButton.setVisibility(captureMode == Mode.PRO ? View.VISIBLE : View.GONE);
        proButton.setEnabled(canChange && camera != null);
        liveButton.setVisibility(captureMode == Mode.PHOTO ? View.VISIBLE : View.GONE);
        liveButton.setEnabled(canChange);
        liveButton.setText(liveRequested() ? "Live activada" : "Live desactivada");
        if (!canChange) hideQuickPanel();
        moreButton.setEnabled(canChange && panoramaFrames.isEmpty());
        switchLens.setEnabled(canChange && panoramaFrames.isEmpty()
                && (imageCapture != null || videoCapture != null));
        switchLens.setAlpha(switchLens.isEnabled() ? 1f : 0.6f);
        gallery.setEnabled(!busy && recording == null);
        gallery.setAlpha(gallery.isEnabled() ? 1f : 0.6f);
        filterButton.setText("Filtros  ·  " + (isVideoMode() ? videoFilter : filter).label);
        filterButton.setEnabled(canChange);
        shutter.setEnabled(ready && !busy);
        shutter.setText(recording != null ? "■" : isVideoMode() ? "●" : "");
        shutter.setTextSize(25);
        shutter.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        shutter.setTextColor(0xff74232d);
        shutter.setContentDescription(recording != null ? "Detener grabación"
                : isVideoMode() ? "Grabar video" : getString(R.string.capture));
        int fill = recording != null ? 0xfff15d62 : isVideoMode() ? 0xffff9fa4 : 0xfff1f8f5;
        var core = new android.graphics.drawable.InsetDrawable(
                CaptureUi.rounded(this, fill, Color.TRANSPARENT, 64), dp(5));
        shutter.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                CaptureUi.rounded(this, 0xff172023, 0xffc5e0da, 64), core}));
        shutter.setAlpha(shutter.isEnabled() ? 1f : 0.43f);
    }

    private void centerMode() {
        modeScroll.post(() -> {
            TextView current = modeButtons.get(captureMode);
            modeScroll.smoothScrollTo(current.getLeft() + (current.getWidth() - modeScroll.getWidth()) / 2, 0);
        });
    }

    private void settleMode() {
        int center = modeScroll.getScrollX() + modeScroll.getWidth() / 2;
        Mode closest = captureMode;
        int distance = Integer.MAX_VALUE;
        for (var entry : modeButtons.entrySet()) {
            TextView button = entry.getValue();
            int difference = Math.abs(button.getLeft() + button.getWidth() / 2 - center);
            if (difference < distance) {
                closest = entry.getKey();
                distance = difference;
            }
        }
        if (closest != captureMode && modeButtons.get(closest).isEnabled()) selectMode(closest);
        else centerMode();
    }

    private void updateModeAction(boolean canChange) {
        boolean level = CameraSettingsActivity.preferences(this).getBoolean(CameraSettingsActivity.LEVEL, false);
        modeAction.setVisibility(captureMode == Mode.PANORAMA ? View.INVISIBLE : View.VISIBLE);
        modeAction.setEnabled(isVideoMode() ? recording != null && !busy && !pausePending : canChange);
        modeAction.setText(switch (captureMode) {
            case PORTRAIT -> "ƒ";
            case VIDEO -> recordingPaused ? "▶" : "Ⅱ";
            default -> "⊖";
        });
        modeAction.setContentDescription(switch (captureMode) {
            case PORTRAIT -> "Profundidad de desenfoque";
            case VIDEO -> recordingPaused ? "Reanudar grabación" : "Pausar grabación";
            default -> level ? "Desactivar nivelador" : "Activar nivelador";
        });
        boolean highlighted = recordingPaused || ((captureMode == Mode.PHOTO || captureMode == Mode.PRO) && level);
        modeAction.setTextColor(highlighted ? CaptureUi.MINT : CaptureUi.TEXT);
        modeAction.setBackground(CaptureUi.rounded(this, 0xff233036,
                highlighted ? CaptureUi.MINT : 0xff526363, 28));
        modeAction.setAlpha(modeAction.isEnabled() ? 1f : 0.45f);
    }

    private void runModeAction() {
        switch (captureMode) {
            case PHOTO, PRO -> {
                var prefs = CameraSettingsActivity.preferences(this);
                prefs.edit().putBoolean(CameraSettingsActivity.LEVEL,
                        !prefs.getBoolean(CameraSettingsActivity.LEVEL, false)).apply();
                configureGuides();
                updateControls();
            }
            case VIDEO -> {
                if (recording == null || pausePending) return;
                pausePending = true;
                if (recordingPaused) recording.resume();
                else recording.pause();
                updateControls();
            }
            case PORTRAIT -> showPortraitDepth();
            case PANORAMA -> { }
        }
    }

    private void showPortraitDepth() {
        var control = portraitControl();
        var dialog = new android.app.AlertDialog.Builder(this).setTitle("Profundidad de retrato");
        if (control == null) {
            dialog.setMessage(portraitActive ? "Este lente aplica un desenfoque fijo."
                    : "Este lente no admite desenfoque de retrato.")
                    .setPositiveButton("Cerrar", null).show();
            return;
        }
        android.widget.SeekBar strength = new android.widget.SeekBar(this);
        strength.setContentDescription("Intensidad del desenfoque");
        strength.setMax(100);
        strength.setProgress(portraitStrength);
        dialog.setMessage("Ajusta la intensidad del desenfoque de fondo.").setView(strength)
                .setNegativeButton("Cancelar", null).setPositiveButton("Aplicar", (view, which) -> {
                    portraitStrength = strength.getProgress();
                    control.setExtensionStrength(portraitStrength);
                }).show();
    }

    private androidx.camera.extensions.CameraExtensionsControl portraitControl() {
        if (!portraitActive || camera == null || extensions == null
                || !extensions.getCameraExtensionsInfo(camera.getCameraInfo()).isExtensionStrengthAvailable()) {
            return null;
        }
        return extensions.getCameraExtensionsControl(camera.getCameraControl());
    }

    private void updateIndicators() {
        cameraIndicators.removeAllViews();
        var prefs = CameraSettingsActivity.preferences(this);
        int aspect = prefs.getInt(CameraSettingsActivity.ASPECT, 0);
        if (!isVideoMode()) {
            String ratio = captureMode == Mode.PANORAMA ? "4:3" : switch (aspect) {
                case 1 -> "16:9";
                case 2 -> "1:1";
                case 3 -> "▣";
                default -> "4:3";
            };
            addIndicator(ratio, "Proporción de foto " + ratio, false);
        }
        if (!opening && (isVideoMode() ? videoCapture != null : imageCapture != null)) {
            CaptureFilter active = isVideoMode() ? videoFilter : filter;
            if (active != CaptureFilter.ORIGINAL) addIndicator("◈", "Filtro activo: " + active.label, true);
            if (liveCapture != null) addIndicator("◎", "Foto Live activa", true);
            if (hdrActive || videoHdrActive) addIndicator("HDR", "HDR activo", true);
            if (captureMode == Mode.PORTRAIT && portraitActive) addIndicator("ƒ", "Retrato activo", true);
            if (prefs.getInt(CameraSettingsActivity.GRID, 1) != 0)
                addIndicator("#", "Cuadrícula activa", false);
            if (prefs.getBoolean(CameraSettingsActivity.LEVEL, false))
                addIndicator("⊖", "Nivelador activo", false);
        }
    }

    private void addIndicator(String glyph, String description, boolean highlighted) {
        TextView indicator = CaptureUi.label(this, glyph, 12, highlighted ? CaptureUi.MINT : CaptureUi.TEXT);
        indicator.setContentDescription(description);
        indicator.setMinWidth(dp(34));
        indicator.setMinHeight(dp(32));
        cameraIndicators.addView(indicator);
    }

    private boolean isVideoMode() {
        return captureMode == Mode.VIDEO;
    }

    private void selectMode(Mode option) {
        if (captureMode != option) {
            captureMode = option;
            hideQuickPanel();
            clearPanorama();
            if (hasPermission(Manifest.permission.CAMERA)) openCamera();
            else updateControls();
        }
    }

    private void hideQuickPanel() {
        quickPanel.setVisibility(View.GONE);
        moreButton.setSelected(false);
        moreButton.setText("⠿");
        moreButton.setContentDescription("Abrir controles");
    }

    private void configureGuides() {
        var prefs = CameraSettingsActivity.preferences(this);
        guides.configure(prefs.getInt(CameraSettingsActivity.GRID, 1),
                prefs.getBoolean(CameraSettingsActivity.LEVEL, false));
    }

    private boolean liveRequested() {
        return CameraSettingsActivity.preferences(this).getBoolean(CameraSettingsActivity.LIVE, false);
    }

    private void showSettings() {
        hideQuickPanel();
        var choices = new java.util.ArrayList<String>();
        choices.add(AUTO_QUALITY);
        choices.addAll(qualities.keySet());
        settings.launch(new Intent(this, CameraSettingsActivity.class)
                .putExtra("hdr_available", hdrAvailable)
                .putExtra("video_hdr_available", videoHdrAvailable)
                .putExtra("qualities", choices.toArray(new String[0])));
    }

    private void settingsReturned(ActivityResult result) {
        if (result.getResultCode() != RESULT_OK) return;
        configureGuides();
        if (CameraSettingsActivity.preferences(this).getBoolean(CameraSettingsActivity.LOCATION, false)
                && !hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION);
        } else {
            refreshLocation();
        }
        if (hasPermission(Manifest.permission.CAMERA)) openCamera();
    }

    private void focusAt(float x, float y) {
        if (camera == null || opening || (front && CameraHardware.isMotoG05())) return;
        var point = viewfinder.getMeteringPointFactory().createPoint(x, y);
        var focus = new FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF);
        if (captureMode == Mode.PRO && pro.locksFocus()) focus.disableAutoCancel();
        if (camera.getCameraInfo().isFocusMeteringSupported(focus.build())) {
            camera.getCameraControl().startFocusAndMetering(focus.build());
        }
    }

    private void showFilters() {
        Intent intent = new Intent(this, FilterActivity.class)
                .putExtra(FilterActivity.EXTRA_VIDEO, isVideoMode())
                .putExtra(FilterActivity.EXTRA_FILTER, (isVideoMode() ? videoFilter : filter).name());
        filterPicker.launch(intent);
    }

    private void applyFilterSelection(ActivityResult result) {
        if (result.getResultCode() != RESULT_OK || result.getData() == null) {
            return;
        }
        String selected = result.getData().getStringExtra(FilterActivity.EXTRA_FILTER);
        if (isVideoMode()) {
            CaptureFilter choice = CaptureFilter.fromName(selected, true);
            boolean changed = choice != videoFilter;
            videoFilter = choice;
            getPreferences(MODE_PRIVATE).edit().putString("video_filter", choice.name()).apply();
            if (hasPermission(Manifest.permission.CAMERA) && (changed || videoCapture == null)) {
                openCamera();
            } else {
                updateControls();
            }
            return;
        }
        filter = CaptureFilter.fromName(selected, false);
        getPreferences(MODE_PRIVATE).edit().putString("filter", filter.name()).apply();
        status.setText(filter == CaptureFilter.ORIGINAL
                ? "Foto con color original" : "El filtro se aplica al disparar");
        updateControls();
    }

    private boolean hasPermission(String name) {
        return checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCamera() {
        getPreferences(MODE_PRIVATE).edit().putBoolean("camera_requested", true).apply();
        cameraPermission.launch(Manifest.permission.CAMERA);
    }

    private void showPermissionAction() {
        status.setText(R.string.camera_permission);
        permissionButton.setVisibility(View.VISIBLE);
        boolean rationale = shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        permissionButton.setText(rationale ? R.string.allow_camera : R.string.camera_settings);
        permissionButton.setOnClickListener(view -> {
            if (rationale) {
                requestCamera();
            } else {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        updateControls();
    }

    private void openCamera() {
        if (opening || isDestroyed() || isFinishing()) {
            return;
        }
        opening = true;
        camera = null;
        imageCapture = null;
        videoCapture = null;
        liveCapture = null;
        permissionButton.setVisibility(View.GONE);
        status.setText(R.string.camera_loading);
        updateControls();

        var future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (isDestroyed() || isFinishing()) return;
            try {
                provider = future.get();
                if (extensions != null) {
                    finishCameraBinding();
                    return;
                }
                var manager = ExtensionsManager.getInstanceAsync(this, provider);
                manager.addListener(() -> {
                    try {
                        extensions = manager.get();
                    } catch (Exception error) {
                        Log.w(TAG, "Camera extensions unavailable", error);
                    }
                    finishCameraBinding();
                }, ContextCompat.getMainExecutor(this));
            } catch (Exception error) {
                showBindingError(error);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void finishCameraBinding() {
        opening = false;
        if (isDestroyed() || isFinishing()) return;
        try {
            bindCamera();
            updateControls();
        } catch (Exception error) {
            showBindingError(error);
        }
    }

    private void showBindingError(Exception error) {
        opening = false;
        closeVideoLook();
        Log.w(TAG, "Camera binding failed", error);
        status.setText(R.string.camera_error);
        permissionButton.setText(R.string.camera_retry);
        permissionButton.setOnClickListener(view -> openCamera());
        permissionButton.setVisibility(View.VISIBLE);
        updateControls();
    }

    private void bindCamera() throws Exception {
        CameraSelector preferred = front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
        CameraSelector alternate = front ? CameraSelector.DEFAULT_BACK_CAMERA : CameraSelector.DEFAULT_FRONT_CAMERA;
        CameraSelector lens = preferred;
        if (!provider.hasCamera(preferred)) {
            lens = alternate;
            front = !front;
        }
        var cameraInfo = lens.filter(provider.getAvailableCameraInfos()).get(0);
        var videoCapabilities = Recorder.getVideoCapabilities(cameraInfo);
        var supported = videoCapabilities.getSupportedQualities(DynamicRange.SDR);
        videoHdrAvailable = videoCapabilities.getSupportedDynamicRanges().contains(DynamicRange.HLG_10_BIT);
        qualities.clear();
        if (!CameraHardware.isMotoG05() && supported.contains(Quality.UHD)) qualities.put("4K", Quality.UHD);
        if (supported.contains(Quality.FHD)) qualities.put("1080p", Quality.FHD);
        if (supported.contains(Quality.HD)) qualities.put("720p", Quality.HD);
        if (supported.contains(Quality.SD)) qualities.put("480p", Quality.SD);
        hdrAvailable = extensions != null && extensions.isExtensionAvailable(lens, ExtensionMode.HDR);
        var prefs = CameraSettingsActivity.preferences(this);
        boolean live = captureMode == Mode.PHOTO && liveRequested();
        videoHdrActive = isVideoMode() && videoFilter == CaptureFilter.ORIGINAL && videoHdrAvailable
                && prefs.getInt(CameraSettingsActivity.VIDEO_HDR, 0) == 1;
        hdrActive = captureMode == Mode.PHOTO && !live && hdrAvailable
                && prefs.getInt(CameraSettingsActivity.HDR, 0) == 1;
        portraitActive = captureMode == Mode.PORTRAIT && extensions != null
                && extensions.isExtensionAvailable(lens, ExtensionMode.BOKEH);
        if (hdrActive || portraitActive) {
            lens = extensions.getExtensionEnabledCameraSelector(lens,
                    hdrActive ? ExtensionMode.HDR : ExtensionMode.BOKEH);
        }
        int rotation = viewfinder.getDisplay().getRotation();
        Rational aspect = photoAspect(isVideoMode() ? 1 : prefs.getInt(CameraSettingsActivity.ASPECT, 0));
        if (captureMode == Mode.PANORAMA) aspect = photoAspect(0);
        guides.setAspect(aspect == null ? 0 : aspect.floatValue());
        viewfinder.setScaleType(aspect == null ? PreviewView.ScaleType.FILL_CENTER : PreviewView.ScaleType.FIT_CENTER);
        Preview preview = new Preview.Builder().setTargetRotation(rotation).build();
        preview.setSurfaceProvider(viewfinder.getSurfaceProvider());
        UseCaseGroup.Builder cases = new UseCaseGroup.Builder().addUseCase(preview);
        var viewport = aspect == null ? viewfinder.getViewPort() : new ViewPort.Builder(aspect, rotation).build();
        if (viewport != null) cases.setViewPort(viewport);

        provider.unbindAll();
        closeVideoLook();
        videoEffectFailed = false;
        if (isVideoMode()) {
            if (videoFilter != CaptureFilter.ORIGINAL) {
                if (videoEffectsThread == null) {
                    videoEffectsThread = new HandlerThread("Fotograma video effects");
                    videoEffectsThread.start();
                }
                videoLook = new VideoLook(videoFilter, new Handler(videoEffectsThread.getLooper()),
                        this::onVideoEffectError);
                cases.addEffect(videoLook.effect);
            }
            Recorder.Builder recorder = new Recorder.Builder();
            Quality quality = qualities.get(prefs.getString(CameraSettingsActivity.QUALITY, AUTO_QUALITY));
            DynamicRange range = videoHdrActive ? DynamicRange.HLG_10_BIT : DynamicRange.SDR;
            if (quality != null && !videoCapabilities.isQualitySupported(quality, range)) quality = null;
            if (quality == null && CameraHardware.isMotoG05()) {
                for (Quality candidate : new Quality[]{Quality.FHD, Quality.HD, Quality.SD}) {
                    if (videoCapabilities.isQualitySupported(candidate, range)) {
                        quality = candidate;
                        break;
                    }
                }
            }
            if (quality != null) recorder.setQualitySelector(QualitySelector.from(quality));
            var captureBuilder = new VideoCapture.Builder<>(recorder.build())
                    .setTargetRotation(rotation).setDynamicRange(range);
            var thirtyFps = new android.util.Range<>(30, 30);
            if (CameraHardware.isMotoG05() && cameraInfo.getSupportedFrameRateRanges().contains(thirtyFps)) {
                captureBuilder.setTargetFrameRate(thirtyFps);
            }
            VideoCapture<Recorder> capture = captureBuilder.build();
            camera = provider.bindToLifecycle(this, lens, cases.addUseCase(capture).build());
            String videoRange = videoHdrActive ? "HDR HLG" : "SDR";
            String videoQuality = "calidad automática";
            if (quality != null) {
                for (var choice : qualities.entrySet()) {
                    if (choice.getValue().equals(quality)) videoQuality = choice.getKey();
                }
            }
            status.setText(videoRange + " · " + videoQuality);
            videoCapture = capture;
        } else {
            ImageCapture capture = new ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(rotation).build();
            bindPhoto(lens, cases, capture, rotation, live);
            if (captureMode == Mode.PRO) pro.apply(camera);
            var depth = portraitControl();
            if (depth != null) depth.setExtensionStrength(portraitStrength);
            if (captureMode == Mode.PANORAMA) status.setText("Panorámica · toma la primera de tres fotos");
            else if (captureMode == Mode.PORTRAIT) status.setText(portraitActive
                    ? "Retrato · desenfoque de fondo activo" : "Este lente no ofrece desenfoque de retrato");
            else if (hdrActive) status.setText("Foto · HDR activo");
            else if (captureMode == Mode.PHOTO && prefs.getInt(CameraSettingsActivity.HDR, 0) == 1 && !live)
                status.setText("HDR no disponible con este lente");
            else if (!live) status.setText("Listo para disparar");
        }
    }

    private void bindPhoto(CameraSelector lens, UseCaseGroup.Builder cases, ImageCapture capture,
                           int rotation, boolean live) {
        UseCaseGroup photoGroup = cases.addUseCase(capture).build();
        if (live) {
            var recorder = new Recorder.Builder().setQualitySelector(
                    QualitySelector.fromOrderedList(java.util.Arrays.asList(Quality.HD, Quality.SD, Quality.FHD)));
            var motion = VideoCapture.withOutput(recorder.build());
            motion.setTargetRotation(rotation);
            try {
                camera = provider.bindToLifecycle(this, lens, cases.addUseCase(motion).build());
                imageCapture = capture;
                liveCapture = motion;
                status.setText("Foto · Live activa");
                return;
            } catch (IllegalArgumentException error) {
                provider.unbindAll();
                Log.w(TAG, "Live stream combination unavailable", error);
            }
        }
        camera = provider.bindToLifecycle(this, lens, photoGroup);
        imageCapture = capture;
        if (live) status.setText("Live no disponible con este lente");
    }

    private Rational photoAspect(int choice) {
        if (choice == 3) return null;
        int width = choice == 1 ? 16 : choice == 2 ? 1 : 4;
        int height = choice == 1 ? 9 : choice == 2 ? 1 : 3;
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                ? new Rational(width, height) : new Rational(height, width);
    }

    private void onVideoEffectError(VideoLook failedLook, Throwable error) {
        runOnUiThread(() -> {
            if (videoLook != failedLook || isDestroyed()) {
                return;
            }
            Log.w(TAG, "Video effect failed", error);
            videoEffectFailed = true;
            videoCapture = null;
            if (recording != null && !busy) {
                busy = true;
                recording.stop();
            }
            status.setText(R.string.video_effect_error);
            updateControls();
        });
    }

    private void closeVideoLook() {
        if (videoLook != null) {
            videoLook.close();
            videoLook = null;
        }
    }

    private void capture() {
        if (recording != null) {
            busy = true;
            recording.stop();
            status.setText("Guardando video…");
            updateControls();
        } else if (isVideoMode() && videoCapture != null) {
            boolean hasAudio = hasPermission(Manifest.permission.RECORD_AUDIO);
            boolean requested = getPreferences(MODE_PRIVATE).getBoolean("microphone_requested", false);
            if (!hasAudio && !requested) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("microphone_requested", true).apply();
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO);
            } else {
                recordVideo(hasAudio);
            }
        } else if (imageCapture != null) {
            if (liveCapture != null) startLivePhoto();
            else takePhoto(null);
        }
    }

    private void refreshLocation() {
        cancelLocationRequest();
        if (Build.VERSION.SDK_INT < 30
                || !CameraSettingsActivity.preferences(this).getBoolean(CameraSettingsActivity.LOCATION, false)
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) return;
        LocationManager manager = getSystemService(LocationManager.class);
        if (manager == null) return;
        String provider = manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
        if (!manager.isProviderEnabled(provider)) return;
        CancellationSignal request = new CancellationSignal();
        locationRequest = request;
        try {
            manager.getCurrentLocation(provider, request, ContextCompat.getMainExecutor(this), location -> {
                if (locationRequest == request) {
                    recentLocation = location;
                    locationRequest = null;
                }
            });
        } catch (IllegalArgumentException | SecurityException error) {
            cancelLocationRequest();
        }
    }

    private void cancelLocationRequest() {
        if (locationRequest != null) {
            locationRequest.cancel();
            locationRequest = null;
        }
    }

    private Location captureLocation() {
        if (!CameraSettingsActivity.preferences(this).getBoolean(CameraSettingsActivity.LOCATION, false)
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) return null;
        LocationManager manager = getSystemService(LocationManager.class);
        if (manager == null) return null;
        Location newest = recentLocation;
        try {
            for (String provider : manager.getProviders(true)) {
                Location candidate = manager.getLastKnownLocation(provider);
                if (candidate != null && (newest == null || candidate.getTime() > newest.getTime())) {
                    newest = candidate;
                }
            }
        } catch (SecurityException error) {
            return null;
        }
        return newest != null && System.currentTimeMillis() - newest.getTime() < 15 * 60_000L
                ? newest : null;
    }

    private void takePhoto(LiveShot shot) {
        File temporary;
        try {
            temporary = File.createTempFile("capture-", ".jpg", getCacheDir());
        } catch (IOException error) {
            photoFailed(shot);
            return;
        }
        CaptureFilter selected = filter;
        Mode mode = captureMode;
        float contrast = mode == Mode.PRO ? pro.contrast : 0f;
        CaptureMetadata metadata = new CaptureMetadata(selected.label, hdrActive, captureLocation());
        busy = true;
        if (shot == null) status.setText(R.string.processing);
        updateControls();
        imageCapture.takePicture(new ImageCapture.OutputFileOptions.Builder(temporary).build(),
                PHOTO_WORKER, new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(ImageCapture.OutputFileResults result) {
                        storePhoto(temporary, selected, mode, contrast, metadata, shot);
                    }

                    @Override
                    public void onError(ImageCaptureException error) {
                        Log.w(TAG, "Photo capture failed", error);
                        temporary.delete();
                        runOnUiThread(() -> photoFailed(shot));
                    }
                });
    }

    private void storePhoto(File source, CaptureFilter selected, Mode mode, float contrast,
                            CaptureMetadata metadata, LiveShot shot) {
        File pending = null;
        try {
            boolean panorama = mode == Mode.PANORAMA;
            pending = panorama ? File.createTempFile("panorama-", ".jpg", getCacheDir())
                    : shot == null ? library.newCapture(false) : shot.photo;
            FilmPhoto.develop(source, pending, selected, contrast, panorama ? 800 : FilmPhoto.MAX_EDGE);
            metadata.writePhoto(source, pending);
            if (panorama) {
                File frame = pending;
                runOnUiThread(() -> addPanoramaFrame(frame, metadata));
                pending = null;
            } else if (shot == null) {
                library.publish(pending);
                runOnUiThread(() -> finishCapture("Foto guardada en Biblioteca"));
            } else {
                runOnUiThread(() -> {
                    shot.photoDone = true;
                    shot.photoOk = true;
                    finishLivePhoto(shot);
                });
                pending = null;
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Photo processing failed", error);
            runOnUiThread(() -> photoFailed(shot));
        } finally {
            source.delete();
            if (pending != null) pending.delete();
        }
    }

    private void photoFailed(LiveShot shot) {
        if (shot == null) finishCapture("No se pudo guardar la foto");
        else {
            shot.photoDone = true;
            if (!shot.videoDone) shot.recording.stop();
            finishLivePhoto(shot);
        }
    }

    private void addPanoramaFrame(File frame, CaptureMetadata metadata) {
        if (isDestroyed()) {
            frame.delete();
            return;
        }
        panoramaFrames.add(frame);
        int count = panoramaFrames.size();
        if (count < 3) {
            finishCapture("Gira a la derecha y deja un tercio de solape · " + count + "/3");
            return;
        }
        var frames = new java.util.ArrayList<>(panoramaFrames);
        panoramaFrames.clear();
        status.setText("Uniendo panorámica…");
        PHOTO_WORKER.execute(() -> {
            File pending = null;
            String message;
            try {
                pending = library.newCapture(false);
                Panorama.stitch(frames, pending);
                metadata.writePhoto(frames.get(0), pending);
                library.publish(pending);
                message = "Panorámica guardada en Biblioteca";
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Panorama stitching failed", error);
                message = "No se pudieron unir las tomas. Repite con más solape.";
            } finally {
                for (File part : frames) part.delete();
                if (pending != null) pending.delete();
            }
            String result = message;
            runOnUiThread(() -> finishCapture(result));
        });
    }

    private void clearPanorama() {
        for (File frame : panoramaFrames) frame.delete();
        panoramaFrames.clear();
    }

    private static final class LiveShot {
        final File photo;
        final File clip;
        Recording recording;
        boolean photoStarted;
        boolean photoDone;
        boolean photoOk;
        boolean videoDone;
        boolean videoOk;

        LiveShot(File photo) {
            this.photo = photo;
            clip = PrivateLibrary.liveCompanion(photo);
        }
    }

    private void startLivePhoto() {
        try {
            LiveShot shot = new LiveShot(library.newCapture(false));
            var options = new FileOutputOptions.Builder(shot.clip).setDurationLimitMillis(3000)
                    .setLocation(captureLocation()).build();
            shot.recording = liveCapture.getOutput().prepareRecording(this, options)
                    .start(ContextCompat.getMainExecutor(this), event -> {
                        if (event instanceof VideoRecordEvent.Start) {
                            viewfinder.postDelayed(() -> {
                                if (liveShot != shot || shot.videoDone || shot.photoDone || isDestroyed()) return;
                                shot.photoStarted = true;
                                takePhoto(shot);
                            }, 1200);
                        } else if (event instanceof VideoRecordEvent.Finalize result) {
                            shot.videoDone = true;
                            shot.videoOk = shot.clip.length() > 0 && (!result.hasError()
                                    || result.getError() == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED);
                            if (!shot.photoStarted) shot.photoDone = true;
                            finishLivePhoto(shot);
                        }
                    });
            liveShot = shot;
            busy = true;
            status.setText("Live · mantén el encuadre");
            updateControls();
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Live photo could not start", error);
            finishCapture("No se pudo iniciar Live");
        }
    }

    private void finishLivePhoto(LiveShot shot) {
        if (!shot.photoDone || !shot.videoDone) return;
        liveShot = null;
        File companion = null;
        String message = "No se pudo guardar la foto Live";
        try {
            if (shot.photoOk) {
                if (shot.videoOk) companion = library.publish(shot.clip);
                library.publish(shot.photo);
                message = shot.videoOk ? "Foto Live guardada en Biblioteca"
                        : "Foto guardada · el clip Live no se pudo guardar";
            }
        } catch (IOException error) {
            if (companion != null) companion.delete();
            Log.w(TAG, "Live photo could not be published", error);
        } finally {
            shot.photo.delete();
            shot.clip.delete();
        }
        finishCapture(message);
    }

    private void recordVideo(boolean audio) {
        File pending = null;
        try {
            pending = library.newCapture(true);
            File target = pending;
            CaptureFilter selected = videoFilter;
            boolean hdr = videoHdrActive;
            var prepared = videoCapture.getOutput().prepareRecording(this,
                    new FileOutputOptions.Builder(target).setLocation(captureLocation()).build());
            if (audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                prepared = prepared.withAudioEnabled();
            }
            recording = prepared.start(ContextCompat.getMainExecutor(this), event -> {
                if (event instanceof VideoRecordEvent.Pause || event instanceof VideoRecordEvent.Resume) {
                    recordingPaused = event instanceof VideoRecordEvent.Pause;
                    pausePending = false;
                    if (!busy) status.setText(recordingPaused ? "Grabación pausada" : "Grabando…");
                    updateControls();
                } else if (event instanceof VideoRecordEvent.Finalize result) {
                    recording = null;
                    recordingPaused = false;
                    pausePending = false;
                    if (videoEffectFailed) {
                        target.delete();
                        finishCapture(getString(R.string.video_effect_error));
                        return;
                    }
                    String message = "Video guardado en Biblioteca";
                    try {
                        boolean interruptedWithData = result.getError()
                                == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
                                && result.getRecordingStats().getRecordedDurationNanos() > 0;
                        if ((result.hasError() && !interruptedWithData) || target.length() == 0) {
                            throw new IOException("Recording failed: " + result.getError(), result.getCause());
                        }
                        File info = CaptureMetadata.videoInfo(target);
                        try {
                            java.nio.file.Files.write(info.toPath(), ("Filtro: " + selected.label
                                    + "\nHDR: " + (hdr ? "HLG de 10 bits" : "desactivado")
                                    + "\nISO y exposición por fotograma no disponibles")
                                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            library.publish(target);
                        } catch (IOException error) {
                            info.delete();
                            throw error;
                        }
                    } catch (IOException error) {
                        Log.w(TAG, "Video could not be saved", error);
                        target.delete();
                        message = "No se pudo guardar el video";
                    }
                    finishCapture(message);
                }
            });
            status.setText(audio ? "Grabando…" : "Grabando sin audio…");
            updateControls();
        } catch (IOException | RuntimeException error) {
            if (pending != null) {
                pending.delete();
            }
            Log.w(TAG, "Recording could not start", error);
            finishCapture("No se pudo iniciar el video");
        }
    }

    private void finishCapture(String message) {
        busy = false;
        if (!isDestroyed()) {
            status.setText(message);
            updateControls();
        }
    }

    private int dp(int value) {
        return CaptureUi.dp(this, value);
    }

    @Override
    protected void onStop() {
        if (recording != null && !busy) {
            busy = true;
            recording.stop();
            status.setText("Guardando video…");
            updateControls();
        }
        if (liveShot != null && !liveShot.videoDone) {
            if (!liveShot.photoStarted) liveShot.photoDone = true;
            liveShot.recording.stop();
        }
        cancelLocationRequest();
        if (guides != null) guides.pause();
        if (quickPanel != null) hideQuickPanel();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        clearPanorama();
        closeVideoLook();
        if (videoEffectsThread != null) {
            videoEffectsThread.quitSafely();
        }
        super.onDestroy();
    }
}
