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
import androidx.camera.core.ZoomState;
import androidx.camera.extensions.ExtensionMode;
import androidx.camera.extensions.ExtensionsManager;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.core.SessionConfig;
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
import androidx.lifecycle.LiveData;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CameraActivity extends ComponentActivity {
    private static final String TAG = "Fotograma";
    private static final float[] ZOOM_STEPS = {.5f, 1f, 2f, 3f};
    private static final int[] ZOOM_LABELS = {
            R.string.camera_zoom_half, R.string.camera_zoom_one, R.string.camera_zoom_two, R.string.camera_zoom_three
    };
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

    private PrivateLibrary library;
    private SelfieFlash selfieFlash;
    private boolean selfieFlashEnabled, selfieWindowActive;
    private PreviewView viewfinder;
    private LinearLayout zoomBar;
    private final TextView[] zoomButtons = new TextView[ZOOM_STEPS.length];
    private final float[] lensZoom = {1f, 1f};
    private LiveData<ZoomState> zoomState;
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
    private android.widget.ImageButton moreButton, topFlash, topLive, topNight, topSettings;
    private android.widget.ImageButton topExpand, topAspect;
    private TextView topFormat;
    private LinearLayout topBar;
    private boolean topExpanded;
    private String activeVideoQuality = AUTO_QUALITY;
    private int activeVideoFps;
    private Quality activeVideoSize;
    private java.util.Set<Quality> videoSizes = java.util.Set.of();
    private java.util.Set<Integer> videoRates = java.util.Set.of();
    private final androidx.activity.OnBackPressedCallback controlsBack =
            new androidx.activity.OnBackPressedCallback(false) {
                @Override public void handleOnBackPressed() {
                    backFromControls();
                }
            };
    private TextView flashButton, depthButton, timerButton, exposureButton, aspectButton;
    private TextView nightButton, gridButton, levelButton, formatButton;
    private static final String NIGHT = "night_mode";
    private static final String PHOTO_SIZE = "quick_photo_size";
    private static final int[] PHOTO_EDGES = {1200, 1800, FilmPhoto.MAX_EDGE};
    private boolean nightActive;
    private boolean hardwareNight;
    private boolean flashAvailable;
    private int photoFlash = ImageCapture.FLASH_MODE_OFF;
    private int countdown;
    private final Runnable timerTick = this::advanceCountdown;
    private TextView modeAction;
    private boolean recordingPaused;
    private boolean pausePending;
    private int portraitStrength = 100;
    private HorizontalScrollView modeScroll;
    private ModeSelectionTrack modeTrack;
    private Mode draggedMode;
    private Mode centeredMode;
    private LinearLayout proStrip;
    private CameraOptionPanel proScale;
    private ProControls.Control selectedProControl;
    private PhotoColor previewColor = PhotoColor.NEUTRAL;
    private CaptureFilter previewFilter;
    private final java.util.EnumMap<ProControls.Control, TextView> proButtons =
            new java.util.EnumMap<>(ProControls.Control.class);
    private final androidx.activity.OnBackPressedCallback proBack =
            new androidx.activity.OnBackPressedCallback(false) {
                @Override public void handleOnBackPressed() { closeProScale(); }
            };
    private TextView liveButton;
    private CameraPanelSurface quickPanel;
    private LinearLayout quickRows;
    private LinearLayout captureDock;
    private Mode quickRowsMode;
    private LinearLayout modeDock;
    private CameraOptionPanel optionPanel;
    private FilterPanel filterPanel;
    private VideoQualityPanel videoQualityPanel;
    private CameraPanelSurface videoQualitySurface;
    private CameraPanelSurface optionSurface, filterSurface, proSurface;
    private android.app.Dialog expandedFilters;
    private android.animation.ValueAnimator filterExpansion;
    private FrameLayout.LayoutParams compactFilterLayout;
    private boolean collapsingFilters;
    private android.view.OrientationEventListener photoOrientationListener;
    private int photoRotation = android.view.OrientationEventListener.ORIENTATION_UNKNOWN;
    private boolean optionsFromControls;
    private Camera camera;
    private Location recentLocation;
    private CancellationSignal locationRequest;
    private ExtensionsManager extensions;
    private final boolean heifAvailable = PhotoFormat.heifSupported();
    private boolean rawAvailable;
    private boolean fixedFocus;
    private PhotoFormat activePhotoFormat = PhotoFormat.JPEG;
    private boolean hdrAvailable;
    private boolean hdrActive;
    private boolean hdrExtensionActive;
    private boolean videoStabilizationAvailable;
    private boolean videoStabilizationRequested;
    private boolean videoSensorStabilization;
    private boolean videoHdrAvailable;
    private boolean videoHdrActive;
    private boolean hardwarePortrait;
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
    private File thumbnailSource;
    private TextView hdrButton;
    private TextView switchLens;
    private TextView permissionButton;
    private ViewfinderGuides guides;
    private FocusExposureControl focusExposure;
    private ProcessCameraProvider provider;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private VideoCapture<Recorder> liveCapture;
    private LiveLightMeter liveLightMeter;
    private LiveShot liveShot;
    private final java.util.ArrayList<File> panoramaFrames = new java.util.ArrayList<>();
    private Recording recording;
    private CaptureFilter filter = CaptureFilter.ORIGINAL;
    private CaptureFilter videoOnlyFilter;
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
        setTheme(R.style.AppTheme);
        super.onCreate(state);
        getOnBackPressedDispatcher().addCallback(this, controlsBack);
        getOnBackPressedDispatcher().addCallback(this, proBack);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        library = new PrivateLibrary(this);
        if (state != null) {
            captureMode = Mode.valueOf(state.getString("mode_name", Mode.PHOTO.name()));
            front = state.getBoolean("front");
            portraitStrength = state.getInt("portrait_strength", 100);
            topExpanded = state.getBoolean("top_expanded");
            pro.photoColor = new PhotoColor(state.getInt("pro_kelvin", PhotoColor.NEUTRAL.kelvin()),
                    state.getInt("pro_tint", PhotoColor.NEUTRAL.tint()));
        }
        var preferences = getPreferences(MODE_PRIVATE);
        filter = CaptureFilter.fromName(preferences.getString("filter", null));
        CaptureFilter savedVideoFilter = CaptureFilter.fromName(preferences.getString("video_filter", null));
        if (savedVideoFilter.videoOnly) videoOnlyFilter = savedVideoFilter;
        if (preferences.getBoolean(WELCOME_SEEN, false)) {
            startCameraScreen(state == null);
        } else {
            var welcome = new WelcomeScreen(this, () -> {
                preferences.edit().putBoolean(WELCOME_SEEN, true).apply();
                startCameraScreen(false);
            });
            setContentView(welcome);
            if (state == null) StartupSplash.show(this, null, () -> {});
            else CaptureUi.enter(welcome, 8);
        }
    }

    private void startCameraScreen(boolean animateStart) {
        buildScreen();
        boolean hasCamera = hasPermission(Manifest.permission.CAMERA);
        if (animateStart) {
            StartupSplash.show(this, hasCamera ? viewfinder : null, () -> {
                if (!hasCamera) prepareCamera();
            });
        }
        if (hasCamera || !animateStart) viewfinder.post(this::prepareCamera);
    }

    private void prepareCamera() {
        if (hasPermission(Manifest.permission.CAMERA)) {
            openCamera();
        } else if (!getPreferences(MODE_PRIVATE).getBoolean("camera_requested", false)) {
            requestCamera();
        } else {
            showPermissionAction();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (photoOrientationListener == null) {
            photoOrientationListener = new android.view.OrientationEventListener(this) {
                @Override public void onOrientationChanged(int orientation) {
                    if (orientation == ORIENTATION_UNKNOWN) return;
                    int nearest = (4 - (orientation + 45) / 90 % 4) % 4;
                    if (photoRotation != ORIENTATION_UNKNOWN) {
                        int previousAngle = (4 - photoRotation) % 4 * 90;
                        int delta = Math.abs(orientation - previousAngle);
                        if (Math.min(delta, 360 - delta) < 55) return;
                    }
                    photoRotation = nearest;
                }
            };
        }
        photoOrientationListener.enable();
        selfieWindowActive = true;
        updateSelfieLighting();
        if (guides != null) {
            refreshGalleryThumbnail();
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
        state.putBoolean("top_expanded", topExpanded);
        state.putInt("pro_kelvin", pro.photoColor.kelvin());
        state.putInt("pro_tint", pro.photoColor.tint());
    }

    private void buildScreen() {
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(CaptureUi.base(this));
        CaptureUi.fitSystemBars(shell, 10);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        topBar = buildTopBar();
        var headerLayout = new LinearLayout.LayoutParams(-1, -2);
        headerLayout.bottomMargin = dp(6);
        shell.addView(topBar, headerLayout);
        shell.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));

        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(CaptureUi.rounded(this, CaptureUi.surface(this), Color.TRANSPARENT, 26));
        frame.setClipToOutline(true);
        screen.addView(frame, new LinearLayout.LayoutParams(landscape ? 0 : -1, landscape ? -1 : 0, 1));

        viewfinder = new PreviewView(this);
        viewfinder.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        viewfinder.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (previewFilter != null && previewFilter.videoOnly
                    && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) {
                previewFilter = null;
                updateColorPreview();
            }
        });
        viewfinder.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        frame.addView(viewfinder, new FrameLayout.LayoutParams(-1, -1));
        selfieFlash = new SelfieFlash(getWindow());
        frame.addView(selfieFlash, new FrameLayout.LayoutParams(-1, -1));

        guides = new ViewfinderGuides(this);
        configureGuides();
        frame.addView(guides, new FrameLayout.LayoutParams(-1, -1));
        focusExposure = new FocusExposureControl(this, this::updateProExposure);
        frame.addView(focusExposure, new FrameLayout.LayoutParams(dp(94), -2, Gravity.TOP | Gravity.LEFT));
        zoomBar = buildZoomBar();
        var zoomLayout = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        zoomLayout.bottomMargin = dp(10);
        frame.addView(zoomBar, zoomLayout);
        guides.resume();
        var taps = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent event) {
                return true;
            }

            @Override public boolean onSingleTapUp(android.view.MotionEvent event) {
                viewfinder.performClick();
                if (controlsBack.isEnabled()) hideQuickPanel();
                else focusAt(event.getX(), event.getY());
                return true;
            }
        });
        taps.setIsLongpressEnabled(false);
        viewfinder.setOnTouchListener((view, event) -> taps.onTouchEvent(event));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(13), dp(12), dp(10));
        View handle = new View(this);
        handle.setBackground(CaptureUi.rounded(this, CaptureUi.muted(this), Color.TRANSPARENT, 2));
        var handleLayout = new LinearLayout.LayoutParams(dp(34), dp(4));
        handleLayout.gravity = Gravity.CENTER_HORIZONTAL;
        handleLayout.bottomMargin = dp(8);
        panel.addView(handle, handleLayout);
        quickRows = new LinearLayout(this);
        quickRows.setOrientation(LinearLayout.VERTICAL);
        panel.addView(quickRows, new LinearLayout.LayoutParams(-1, -2));
        flashButton = quickControl("⚡", "Flash", this::chooseFlash);
        depthButton = quickControl("ƒ", "Profundidad", this::showPortraitDepth);
        liveButton = quickControl("◎", "Live", this::chooseLive);
        timerButton = quickControl("◷", "Temporizador", this::chooseTimer);
        exposureButton = quickControl("±", "Exposición", this::chooseExposure);
        filterButton = quickControl("◈", "Estilos", this::showFilters);
        aspectButton = quickControl("▣", "Proporción", this::chooseAspect);
        nightButton = quickControl("☾", "Noche", this::toggleNight);
        gridButton = quickControl("#", "Cuadrícula", this::chooseGrid);
        levelButton = quickControl("⊖", "Nivelador", this::toggleLevel);
        formatButton = quickControl("JPEG", "Formato", this::chooseFormat);
        formatButton.setOnLongClickListener(view -> showFormatOnLongPress());
        hdrButton = quickControl("HDR", "HDR", this::chooseHdr);
        ScrollView panelScroll = new ScrollView(this);
        panelScroll.addView(panel);
        panelScroll.setVerticalScrollBarEnabled(false);
        panelScroll.setBackground(CaptureUi.materialContainer(this, false, true));
        quickPanel = new CameraPanelSurface(this, panelScroll, true);
        quickPanel.dismissOnSwipe(panelScroll, this::hideQuickPanel);
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(landscape ? dp(360) : -1,
                -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottom.setMargins(dp(8), dp(8), dp(8), dp(8));
        frame.addView(quickPanel, bottom);

        permissionButton = CaptureUi.control(this, "Permitir cámara", view -> requestCamera());
        permissionButton.setVisibility(View.GONE);
        frame.addView(permissionButton, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        buildProStrip(landscape ? shell : screen);

        LinearLayout dock = new LinearLayout(this);
        captureDock = dock;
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
        switchLens = CaptureUi.control(this, "", view -> {
            front = !front;
            openCamera();
        });
        switchLens.setContentDescription("Cambiar cámara");
        for (TextView side : new TextView[]{gallery, switchLens}) {
            side.setPadding(0, 0, 0, 0);
            side.setTextSize(26);
            side.setBackground(dockButtonBackground(side == gallery ? 14 : 30));
        }
        switchLens.setBackground(CameraShortcutArt.centeredIcon(switchLens.getBackground(),
                getDrawable(R.drawable.camera_switch_lens), dp(33)));
        int screenWidth = getResources().getConfiguration().screenWidthDp;
        int sideSize = dp(screenWidth < 320 ? 52 : 58);
        modeAction = CaptureUi.control(this, "", view -> runModeAction());
        modeAction.setPadding(0, 0, 0, 0);
        modeAction.setTextSize(23);
        int actionSize = dp(56);
        controls.addView(modeAction, new FrameLayout.LayoutParams(actionSize, actionSize,
                Gravity.START | Gravity.CENTER_VERTICAL));
        moreButton = shortcutButton(R.drawable.camera_controls, "Abrir controles", this::toggleQuickPanel);
        moreButton.setPadding(dp(11), dp(11), dp(11), dp(11));
        moreButton.setBackground(CaptureUi.materialContainer(this, false, false));
        controls.addView(moreButton, new FrameLayout.LayoutParams(actionSize, actionSize,
                Gravity.END | Gravity.CENTER_VERTICAL));
        shutter = CaptureUi.control(this, "", view -> capture());
        shutter.setPadding(0, 0, 0, 0);
        controls.addView(shutter, new FrameLayout.LayoutParams(shutterSize, shutterSize, Gravity.CENTER));

        status = CaptureUi.label(this, getString(R.string.camera_loading), 13, CaptureUi.muted(this));
        status.setMinHeight(dp(27));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        dock.addView(status, new LinearLayout.LayoutParams(-1, -2));
        modeScroll = new ModeScroller(this, this::canChangeModes, new ModeScroller.DragListener() {
            @Override public void move() { previewDraggedMode(); }
            @Override public void finish(boolean commit) { finishModeDrag(commit); }
        });
        modeScroll.setHorizontalScrollBarEnabled(false);
        modeScroll.setFillViewport(true);
        modeTrack = new ModeSelectionTrack(this);
        modeTrack.setGravity(Gravity.CENTER);
        modeScroll.setBackground(ModeSelectionTrack.rail(this));
        modeTrack.setPadding(0, dp(2), 0, dp(2));
        modeScroll.setHorizontalFadingEdgeEnabled(true);
        modeScroll.setFadingEdgeLength(dp(10));
        modeScroll.addView(modeTrack);
        for (Mode option : Mode.values()) {
            TextView button = CaptureUi.control(this, option.label, view -> openModeControls(option));
            button.setText(option.label.toUpperCase(java.util.Locale.ROOT));
            button.setMinHeight(dp(40));
            button.setTextSize(11);
            button.setMaxLines(1);
            button.setPadding(dp(2), 0, dp(2), 0);
            button.setAutoSizeTextTypeUniformWithConfiguration(8, 11, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
            button.setLetterSpacing(0.025f);
            button.setBackground(null);
            modeButtons.put(option, button);
            modeTrack.addView(button);
        }
        modeScroll.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int width = r - l;
            if (width != oldR - oldL && width > 0) {
                int slot = Math.max(dp(48), width / 3);
                for (TextView button : modeButtons.values()) {
                    button.setLayoutParams(new LinearLayout.LayoutParams(slot, dp(40)));
                }
                // Half a slot leaves a neighboring mode visible at either end.
                int edge = slot / 2;
                modeTrack.setPadding(edge, dp(2), edge, dp(2));
                centerMode();
            }
        });
        modeTrack.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) centerMode();
        });
        modeDock = new LinearLayout(this);
        modeDock.setGravity(Gravity.CENTER_VERTICAL);
        modeDock.addView(gallery, new LinearLayout.LayoutParams(sideSize, sideSize));
        LinearLayout.LayoutParams strip = new LinearLayout.LayoutParams(0, dp(44), 1);
        strip.setMarginStart(dp(8));
        strip.setMarginEnd(dp(8));
        modeDock.addView(modeScroll, strip);
        modeDock.addView(switchLens, new LinearLayout.LayoutParams(sideSize, sideSize));
        modeDock.setPadding(0, dp(3), 0, 0);
        int modeDockWidth = screenWidth >= 368 ? dp(348) : -1;
        var dockLayout = new LinearLayout.LayoutParams(modeDockWidth, -2);
        dockLayout.gravity = Gravity.CENTER_HORIZONTAL;
        shell.addView(modeDock, dockLayout);
        optionPanel = new CameraOptionPanel(this, this::backFromControls);
        optionSurface = new CameraPanelSurface(this, optionPanel, false);
        int optionWidth = getResources().getConfiguration().screenWidthDp > 450 ? dp(430) : -1;
        var optionLayout = new LinearLayout.LayoutParams(optionWidth, -2);
        optionLayout.gravity = Gravity.CENTER_HORIZONTAL;
        optionLayout.topMargin = dp(4);
        shell.addView(optionSurface, optionLayout);
        videoQualityPanel = new VideoQualityPanel(this, this::backFromControls,
                value -> setVideoOption(CameraSettingsActivity.VIDEO_HDR, value),
                this::setVideoResolution, value -> setVideoOption(CameraSettingsActivity.VIDEO_FPS, value),
                this::setVideoStabilization);
        videoQualitySurface = new CameraPanelSurface(this, videoQualityPanel, false);
        var videoLayout = new LinearLayout.LayoutParams(optionWidth, -2);
        videoLayout.gravity = Gravity.CENTER_HORIZONTAL;
        videoLayout.topMargin = dp(4);
        shell.addView(videoQualitySurface, videoLayout);
        filterPanel = new FilterPanel(this, this::backFromFilters, this::toggleFilterExpansion, this::chooseFilter);
        filterSurface = new CameraPanelSurface(this, filterPanel, false);
        filterSurface.dismissOnSwipe(filterPanel.scrollContent(), this::backFromFilters);
        var filterLayout = new FrameLayout.LayoutParams(landscape ? dp(360) : -1,
                -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        filterLayout.setMargins(dp(8), dp(8), dp(8), dp(8));
        frame.addView(filterSurface, filterLayout);
        frame.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (b - t != oldB - oldT) filterPanel.fitHeight(b - t);
        });
        setContentView(shell);
        CaptureUi.enter(topBar, 6);
        refreshGalleryThumbnail();
        updateControls();
    }

    private void buildProStrip(LinearLayout parent) {
        proStrip = new LinearLayout(this);
        proStrip.setOrientation(LinearLayout.VERTICAL);
        proStrip.setVisibility(View.GONE);
        proScale = new CameraOptionPanel(this, this::closeProScale, true);
        proSurface = new CameraPanelSurface(this, proScale, false);
        proStrip.addView(proSurface, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(2), dp(4), dp(2), 0);
        row.setBackground(CaptureUi.materialContainer(this, false, true));
        for (ProControls.Control control : ProControls.Control.values()) {
            if (control.isColorAxis()) continue;
            TextView button = CaptureUi.control(this, control.mark, view -> {
                if (proButtonSelected(control)) closeProScale();
                else showProScale(control);
            });
            button.setPadding(dp(1), dp(3), dp(1), dp(3));
            button.setMinHeight(dp(54));
            button.setTextSize(10);
            button.setMaxLines(2);
            button.setEllipsize(android.text.TextUtils.TruncateAt.END);
            proButtons.put(control, button);
            var item = new LinearLayout.LayoutParams(0, -1, 1f);
            item.setMarginStart(dp(1));
            item.setMarginEnd(dp(1));
            row.addView(button, item);
        }
        proStrip.addView(row, new LinearLayout.LayoutParams(-1, -2));
        int width = getResources().getConfiguration().screenWidthDp > 560 ? dp(500) : -1;
        var layout = new LinearLayout.LayoutParams(width, -2);
        layout.gravity = Gravity.CENTER_HORIZONTAL;
        layout.topMargin = dp(4);
        parent.addView(proStrip, layout);
    }

    private void showProScale(ProControls.Control control) {
        Camera active = camera;
        if (active == null || captureMode != Mode.PRO || imageCapture == null || opening || busy || countdown > 0) return;
        hideQuickPanel();
        focusExposure.hide();
        selectedProControl = control;
        var slider = pro.scale(control, active, focusExposure.isLocked());
        boolean colorAxis = control.isColorAxis();
        String hint = colorAxis && Build.VERSION.SDK_INT < 31
                ? "El ajuste de color se aplica al guardar." : slider.hint();
        proScale.showScale(control.title, slider.max(),
                () -> pro.scale(control, active, focusExposure.isLocked()).value(),
                slider.label(), hint, colorAxis, value -> {
                    if (camera != active || selectedProControl != control) return;
                    boolean locked = focusExposure.isLocked();
                    if (control == ProControls.Control.EXPOSURE && locked) return;
                    if (value > 0 && (control == ProControls.Control.ISO || control == ProControls.Control.SHUTTER)) {
                        focusExposure.reset();
                        locked = false;
                    }
                    pro.change(control, value, active, locked);
                    if (colorAxis) {
                        updateColorPreview();
                        renderProButtons(true);
                    } else {
                        updateControls();
                    }
                });
        proScale.setScaleMarks(pro.marks(control));
        if (proButtonSelected(ProControls.Control.WB)) {
            var adjustments = List.of(ProControls.Control.WB, ProControls.Control.TEMPERATURE, ProControls.Control.TINT);
            proScale.setScaleActions(List.of("Preajuste", "Temperatura", "Tinte"), adjustments.indexOf(control),
                    index -> showProScale(adjustments.get(index)), () -> {
                        pro.photoColor = PhotoColor.NEUTRAL;
                        updateColorPreview();
                        proScale.refresh(true);
                        renderProButtons(true);
                    });
        }
        proSurface.reveal();
        proBack.setEnabled(true);
        renderProButtons(true);
    }

    private boolean proButtonSelected(ProControls.Control control) {
        return control == selectedProControl || (control == ProControls.Control.WB
                && selectedProControl != null && selectedProControl.isColorAxis());
    }

    private void updateColorPreview() {
        PhotoColor next = captureMode == Mode.PRO ? pro.photoColor : PhotoColor.NEUTRAL;
        CaptureFilter active = activeFilter();
        boolean showFilter = active.videoOnly || (activePhotoFormat != PhotoFormat.RAW && active.look != null);
        CaptureFilter preview = showFilter ? active : CaptureFilter.ORIGINAL;
        if (next.equals(previewColor) && preview == previewFilter) return;
        previewColor = next;
        previewFilter = preview;
        if (Build.VERSION.SDK_INT >= 31) {
            var color = next.equals(PhotoColor.NEUTRAL) ? null
                    : android.graphics.RenderEffect.createColorFilterEffect(
                            new android.graphics.ColorMatrixColorFilter(next.matrix()));
            if (Build.VERSION.SDK_INT >= 33 && preview.videoOnly
                    && viewfinder.getWidth() > 0 && viewfinder.getHeight() > 0) {
                color = VideoRecipePreview.effect(preview.recipe, viewfinder.getWidth(), viewfinder.getHeight());
            }
            if (preview.look != null) {
                var effect = android.graphics.RenderEffect.createColorFilterEffect(preview.look.colorFilter());
                color = color == null ? effect : android.graphics.RenderEffect.createChainEffect(effect, color);
            }
            viewfinder.setRenderEffect(color);
        }
    }

    private void closeProScale() {
        if (selectedProControl == null) return;
        selectedProControl = null;
        proScale.setVisibility(View.GONE);
        proSurface.conceal();
        proBack.setEnabled(false);
        renderProButtons(camera != null && imageCapture != null && !opening && !busy && countdown == 0);
    }

    private void updateProStrip(boolean ready) {
        boolean visible = captureMode == Mode.PRO;
        proStrip.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible || !ready) closeProScale();
        if (visible) renderProButtons(ready);
        if (selectedProControl != null) proScale.refresh(true);
    }

    private void updateProExposure() {
        if (isDestroyed() || captureMode != Mode.PRO || camera == null || imageCapture == null) return;
        pro.rememberExposure(camera);
        updateProStrip(!opening && !busy && countdown == 0);
    }

    private void renderProButtons(boolean ready) {
        for (var entry : proButtons.entrySet()) {
            ProControls.Control control = entry.getKey();
            TextView button = entry.getValue();
            var scale = ready ? pro.scale(control, camera, focusExposure.isLocked()) : null;
            String current = scale == null ? "—" : scale.current();
            String summary = switch (current) {
                case "Automático" -> "Auto";
                case "No disponible" -> "—";
                case "Incandescente" -> "Incand.";
                case "Fluorescente" -> "Fluor.";
                case "AF bloqueado" -> "Bloq.";
                default -> current;
            };
            var text = new android.text.SpannableString(control.mark + "\n" + summary);
            text.setSpan(new android.text.style.RelativeSizeSpan(1.35f), 0, control.mark.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            button.setText(text);
            button.setContentDescription(control.title + " · " + current);
            boolean selected = proButtonSelected(control);
            button.setSelected(selected);
            button.setEnabled(ready);
            button.setAlpha(ready ? 1f : 0.5f);
            button.setTextColor(selected ? CaptureUi.accent(this) : CaptureUi.text(this));
            button.setBackground(CaptureUi.rounded(this, selected ? CaptureUi.selected(this) : Color.TRANSPARENT,
                    selected ? CaptureUi.accent(this) : Color.TRANSPARENT, 14));
        }
    }

    private void updateControls() {
        updateColorPreview();
        updateSelfieLighting();
        boolean ready = !opening && (isVideoMode() ? videoCapture != null : imageCapture != null);
        boolean canChange = canChangeModes();
        for (var entry : modeButtons.entrySet()) {
            boolean selected = entry.getKey() == captureMode;
            TextView button = entry.getValue();
            button.setSelected(selected);
            button.setEnabled(canChange);
            button.setTextColor(entry.getKey() == (draggedMode == null ? captureMode : draggedMode)
                    ? CaptureUi.accent(this) : CaptureUi.muted(this));
        }
        if (centeredMode != captureMode) {
            centeredMode = captureMode;
            modeTrack.select(modeButtons.get(captureMode));
            centerMode();
        }
        updateModeAction(canChange);
        updateQuickPanel(canChange);
        updateProStrip(ready && canChange);
        if (videoQualitySurface.getVisibility() == View.VISIBLE) {
            updateVideoQualityPanel(canChange);
        } else if (filterPanel.getVisibility() == View.VISIBLE && (canChange || opening)) {
            filterPanel.update(activeFilter(), canChange);
        } else if (optionPanel.getVisibility() == View.VISIBLE && (canChange || opening)) {
            optionPanel.refresh(canChange);
        } else if (!canChange) {
            hideQuickPanel();
        }
        updateTopShortcuts(canChange && panoramaFrames.isEmpty());
        switchLens.setEnabled(canChange && panoramaFrames.isEmpty()
                && (imageCapture != null || videoCapture != null));
        switchLens.setAlpha(draggedMode != null ? 0.35f : switchLens.isEnabled() ? 1f : 0.6f);
        gallery.setEnabled(!busy && recording == null && countdown == 0);
        gallery.setAlpha(draggedMode != null ? 0.35f : gallery.isEnabled() ? 1f : 0.6f);

        shutter.setEnabled(ready && !busy);
        shutter.setText(countdown > 0 ? Integer.toString(countdown)
                : recording != null ? "■" : isVideoMode() ? "●" : "");
        shutter.setTextSize(25);
        shutter.setTypeface(android.graphics.Typeface.create(shutter.getResources().getFont(R.font.roboto_flex), 700, false));
        shutter.setTextColor(0xff74232d);
        shutter.setContentDescription(countdown > 0 ? "Cancelar temporizador"
                : recording != null ? "Detener grabación"
                : isVideoMode() ? "Grabar video" : getString(R.string.capture));
        int fill = recording != null ? 0xfff15d62 : isVideoMode() ? 0xffff9fa4 : CaptureUi.text(this);
        var core = new android.graphics.drawable.InsetDrawable(
                CaptureUi.rounded(this, fill, Color.TRANSPARENT, 64), dp(5));
        shutter.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                CaptureUi.rounded(this, CaptureUi.base(this), CaptureUi.muted(this), 64), core}));
        shutter.setAlpha(shutter.isEnabled() ? 1f : 0.43f);
        updateZoomSource();
        updateZoomControls();
    }

    private LinearLayout buildZoomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(2), 0, dp(2), 0);
        bar.setBackground(CaptureUi.rounded(this, CaptureUi.withAlpha(CaptureUi.base(this), 0xc9),
                Color.TRANSPARENT, 25));
        bar.setVisibility(View.GONE);
        for (int i = 0; i < ZOOM_STEPS.length; i++) {
            float ratio = ZOOM_STEPS[i];
            String label = getString(ZOOM_LABELS[i]);
            TextView button = CaptureUi.control(this, label, view -> chooseZoom(ratio));
            button.setPadding(0, 0, 0, 0);
            button.setTextSize(13);
            button.setContentDescription(getString(R.string.camera_zoom_step, label));
            bar.addView(button, new LinearLayout.LayoutParams(dp(48), dp(48)));
            zoomButtons[i] = button;
        }
        return bar;
    }

    private void updateZoomSource() {
        var next = camera == null ? null : camera.getCameraInfo().getZoomState();
        if (zoomState == next) return;
        if (zoomState != null) zoomState.removeObservers(this);
        zoomState = next;
        if (zoomState == null) return;
        zoomState.observe(this, state -> updateZoomControls());
        float previous = lensZoom[front ? 1 : 0];
        ZoomState state = zoomState.getValue();
        if (supportsZoom(state, previous) && Math.abs(state.getZoomRatio() - previous) > .01f) {
            camera.getCameraControl().setZoomRatio(previous);
        }
    }

    private static boolean supportsZoom(ZoomState state, float ratio) {
        return state != null && ratio >= state.getMinZoomRatio() && ratio <= state.getMaxZoomRatio();
    }

    private boolean canZoom() {
        return camera != null && !opening && !busy && countdown == 0 && panoramaFrames.isEmpty()
                && !controlsBack.isEnabled();
    }

    private void chooseZoom(float ratio) {
        if (!canZoom() || zoomState == null || !supportsZoom(zoomState.getValue(), ratio)) return;
        lensZoom[front ? 1 : 0] = ratio;
        camera.getCameraControl().setZoomRatio(ratio);
    }

    private void updateZoomControls() {
        ZoomState state = zoomState == null ? null : zoomState.getValue();
        boolean visible = state != null && !opening && !controlsBack.isEnabled();
        zoomBar.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) return;
        boolean enabled = canZoom();
        for (int i = 0; i < zoomButtons.length; i++) {
            TextView button = zoomButtons[i];
            boolean supported = supportsZoom(state, ZOOM_STEPS[i]);
            boolean selected = supported && Math.abs(state.getZoomRatio() - ZOOM_STEPS[i]) < .01f;
            button.setEnabled(enabled && supported);
            button.setSelected(selected);
            button.setAlpha(supported ? 1f : 0.4f);
            button.setTextColor(selected ? CaptureUi.accent(this) : CaptureUi.text(this));
            button.setBackground(CaptureUi.rounded(this,
                    selected ? CaptureUi.selected(this) : Color.TRANSPARENT, Color.TRANSPARENT, 24));
            androidx.core.view.ViewCompat.setStateDescription(button, supported ? null : "No disponible");
        }
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        topFormat = CaptureUi.control(this, "JPEG", view -> chooseFormat());
        topFormat.setOnLongClickListener(view -> showFormatOnLongPress());
        topFormat.setMinWidth(dp(70));
        topFormat.setPadding(dp(8), 0, dp(8), 0);
        topFormat.setBackground(CaptureUi.materialContainer(this, false, true));
        var formatLayout = new LinearLayout.LayoutParams(dp(70), dp(48));
        formatLayout.setMarginEnd(dp(6));
        bar.addView(topFormat, formatLayout);
        bar.addView(new android.widget.Space(this), new LinearLayout.LayoutParams(0, 0, 1f));

        LinearLayout shortcuts = new LinearLayout(this);
        shortcuts.setGravity(Gravity.CENTER_VERTICAL);
        shortcuts.setPadding(dp(3), 0, dp(3), 0);
        shortcuts.setBackground(CaptureUi.materialContainer(this, false, true));
        shortcuts.setOnClickListener(view -> toggleTopBar());
        int screenWidth = getResources().getConfiguration().screenWidthDp;
        int tile = Math.min(46, Math.max(30, (screenWidth - 104) / 6));

        topExpand = addTopShortcut(shortcuts, R.drawable.camera_expand, "Expandir accesos", this::toggleTopBar, tile);
        topAspect = addTopShortcut(shortcuts, R.drawable.glyph_aspect_43, "Proporción", this::chooseAspect, tile);
        topNight = addTopShortcut(shortcuts, R.drawable.glyph_night_off, "Activar modo Noche", this::toggleNight, tile);
        topFlash = addTopShortcut(shortcuts, R.drawable.glyph_flash_off, "Cambiar Flash", this::cycleQuickFlash, tile);
        topLive = addTopShortcut(shortcuts, R.drawable.glyph_live_off, "Activar Live", this::toggleLive, tile);
        topLive.setOnLongClickListener(view -> {
            chooseLive();
            return true;
        });
        topLive.setTooltipText("Mantén pulsado para elegir el modo Live");
        topSettings = addTopShortcut(shortcuts, R.drawable.camera_settings, "Configuración", this::showSettings, tile);
        renderTopExpansion(false);
        bar.addView(shortcuts, new LinearLayout.LayoutParams(-2, -2));
        return bar;
    }

    private android.widget.ImageButton addTopShortcut(LinearLayout row, int icon, String label,
                                                     Runnable action, int width) {
        var button = shortcutButton(icon, label, action);
        int inset = dp(Math.max(4, (width - 23) / 2));
        button.setPadding(inset, dp(12), inset, dp(12));
        row.addView(button, new LinearLayout.LayoutParams(dp(width), dp(48)));
        return button;
    }

    private void toggleTopBar() {
        if (!topExpand.isEnabled()) return;
        boolean animated = android.animation.ValueAnimator.areAnimatorsEnabled();
        if (animated) {
            android.transition.TransitionManager.endTransitions(topBar);
            var fade = new android.transition.Fade();
            fade.addTarget(topAspect);
            fade.addTarget(topNight);
            var transition = new android.transition.TransitionSet()
                    .setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER)
                    .addTransition(new android.transition.ChangeBounds())
                    .addTransition(fade)
                    .setDuration(240)
                    .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
            android.transition.TransitionManager.beginDelayedTransition(topBar, transition);
        }
        topExpanded = !topExpanded;
        renderTopExpansion(animated);
    }

    private void renderTopExpansion(boolean animated) {
        int visibility = topExpanded ? View.VISIBLE : View.GONE;
        topAspect.setVisibility(visibility);
        topNight.setVisibility(visibility);
        float rotation = topExpanded ? 180f : 0f;
        topExpand.animate().cancel();
        if (animated) {
            topExpand.animate().rotation(rotation).setDuration(240)
                    .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start();
        } else {
            topExpand.setRotation(rotation);
        }
        topExpand.setSelected(topExpanded);
        topExpand.setContentDescription(topExpanded ? "Contraer accesos" : "Expandir accesos");
    }

    private android.widget.ImageButton shortcutButton(int icon, String label, Runnable action) {
        var button = new android.widget.ImageButton(this);
        var selectable = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, selectable, true)) {
            button.setBackgroundResource(selectable.resourceId);
        }
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        button.setImageResource(icon);
        button.setContentDescription(label);
        button.setOnClickListener(view -> action.run());
        CaptureUi.pressMotion(button);
        return button;
    }

    private void toggleQuickPanel() {
        if (controlsBack.isEnabled()) {
            hideQuickPanel();
            return;
        }
        showQuickPanel();
    }

    private void showQuickPanel() {
        closeProScale();
        focusExposure.hide();
        guides.hideFocusMarker();
        captureDock.setVisibility(View.GONE);
        quickPanel.revealFromBottom();
        setControlsOpen(true);
    }

    private void showOptions(String title, List<CameraOptionPanel.Option> options,
                             IntSupplier selection, IntConsumer apply) {
        openOptionPanel();
        optionPanel.show(title, options, selection, apply);
        optionSurface.reveal();
    }

    private void showScale(String title, int maximum, IntSupplier selection, IntFunction<String> value,
                           String hint, IntConsumer apply) {
        openOptionPanel();
        optionPanel.showScale(title, maximum, selection, value, hint, apply);
        optionSurface.reveal();
    }

    private void openOptionPanel() {
        closeProScale();
        if (optionPanel.getVisibility() == View.VISIBLE) return;
        boolean fromControls = quickPanel.getVisibility() == View.VISIBLE;
        hideQuickPanel();
        focusExposure.hide();
        guides.hideFocusMarker();
        optionsFromControls = fromControls;
        modeDock.setVisibility(View.GONE);
        setControlsOpen(true);
    }

    private void backFromControls() {
        boolean backToGrid = optionsFromControls && !opening;
        hideQuickPanel();
        if (backToGrid) showQuickPanel();
    }

    private void setControlsOpen(boolean visible) {
        controlsBack.setEnabled(visible);
        moreButton.setSelected(visible);
        moreButton.setImageResource(visible ? R.drawable.camera_controls_close : R.drawable.camera_controls);
        moreButton.setContentDescription(visible ? "Cerrar controles" : "Abrir controles");
        if (zoomBar != null) updateZoomControls();
    }

    private void updateTopShortcuts(boolean canChange) {
        boolean video = isVideoMode();
        boolean ready = canChange && camera != null;
        boolean videoTorchDuringRecording = video && recording != null && camera != null
                && !busy;
        boolean flashEnabled = (ready || videoTorchDuringRecording)
                && (video ? flashAvailable : photoFlashAvailable());
        boolean flashOn = video ? torchActive() : flashEnabled && flashModeForLens() != ImageCapture.FLASH_MODE_OFF;
        boolean auto = flashOn && !video && flashModeForLens() == ImageCapture.FLASH_MODE_AUTO;
        String flashState = auto ? "automático" : flashOn ? "activado" : "desactivado";
        setTopState(topFlash, auto ? R.drawable.glyph_flash_auto
                : glyphResource("⚡", flashOn), (video ? "Linterna" : front ? "Flash de pantalla" : "Flash") + " · " + flashState, flashEnabled);
        String liveLabel = "Live · " + liveModeLabel();
        if (liveRequested() && liveCapture == null) liveLabel += " · no disponible con este lente";
        setTopState(topLive, glyphResource("◎", liveCapture != null), liveLabel,
                ready && captureMode == Mode.PHOTO);
        setTopState(topNight, glyphResource("☾", nightActive),
                nightActive ? "Desactivar modo Noche" : "Activar modo Noche",
                ready && captureMode == Mode.PHOTO);
        int aspect = CameraSettingsActivity.preferences(this).getInt(CameraSettingsActivity.ASPECT, 0);
        int aspectIcon = switch (aspect) {
            case 1 -> R.drawable.glyph_aspect_169;
            case 2 -> R.drawable.glyph_aspect_11;
            case 3 -> R.drawable.camera_aspect_full;
            default -> R.drawable.glyph_aspect_43;
        };
        setTopState(topAspect, aspectIcon, "Proporción de foto",
                canChange && !video && captureMode != Mode.PANORAMA);
        updateTopFormat(canChange && captureMode != Mode.PANORAMA);
        topExpand.setEnabled(canChange);
        topExpand.setAlpha(canChange ? 1f : 0.45f);
        moreButton.setEnabled(canChange);
        topSettings.setEnabled(canChange);
        moreButton.setAlpha(canChange ? 1f : 0.45f);
        topSettings.setAlpha(canChange ? 1f : 0.45f);
    }

    private void updateTopFormat(boolean enabled) {
        var prefs = CameraSettingsActivity.preferences(this);
        boolean video = isVideoMode();
        String format = video ? "MP4" : activePhotoFormat.name();
        String detail;
        if (video) {
            detail = activeVideoFps > 0 ? activeVideoQuality + " · " + activeVideoFps : activeVideoQuality;
        } else if (captureMode == Mode.PANORAMA || activePhotoFormat == PhotoFormat.RAW) {
            detail = "";
        } else {
            detail = photoResolutionLabel(PHOTO_EDGES[photoSizeIndex(prefs)], photoShortRatio(prefs));
        }
        if (detail.isEmpty()) {
            topFormat.setText(format);
        } else {
            var text = new android.text.SpannableString(format + "\n" + detail);
            text.setSpan(new android.text.style.RelativeSizeSpan(0.78f), format.length() + 1,
                    text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            topFormat.setText(text);
        }
        topFormat.setContentDescription("Formato " + format + (detail.isEmpty() ? "" : " · " + detail));
        topFormat.setEnabled(enabled);
        topFormat.setAlpha(enabled ? 1f : 0.45f);
    }

    private void setTopState(android.widget.ImageButton button, int icon, String label, boolean enabled) {
        button.setImageResource(icon);
        button.setContentDescription(enabled ? label : label + " · no disponible");
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.45f);
    }

    private void cycleQuickFlash() {
        if (isVideoMode()) {
            setTorch(!torchActive());
        } else if (photoFlashAvailable()) {
            if (front) {
                setPhotoFlash(selfieFlashEnabled ? ImageCapture.FLASH_MODE_OFF : ImageCapture.FLASH_MODE_SCREEN);
                return;
            }
            setPhotoFlash(switch (photoFlash) {
                case ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO;
                case ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON;
                default -> ImageCapture.FLASH_MODE_OFF;
            });
        }
    }

    private void setPhotoFlash(int mode) {
        if (!photoFlashAvailable()) return;
        if (front) selfieFlashEnabled = mode == ImageCapture.FLASH_MODE_SCREEN;
        else photoFlash = mode;
        imageCapture.setFlashMode(flashModeForLens());
        updateControls();
    }

    private TextView quickControl(String glyph, String label, Runnable action) {
        TextView button = CaptureUi.control(this, "", view -> action.run());
        button.setPadding(dp(2), dp(5), dp(2), dp(5));
        button.setMinHeight(dp(84));
        styleShortcut(button, glyph, label, label, true, false);
        return button;
    }

    private void addQuickRow(LinearLayout panel, TextView... shortcuts) {
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        for (TextView shortcut : shortcuts) {
            var item = new LinearLayout.LayoutParams(0, -1, 1f);
            item.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(shortcut, item);
        }
        panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void styleShortcut(TextView button, String glyph, String label, String description,
                               boolean available, boolean active) {
        var badge = CameraShortcutArt.badge(this, glyphResource(glyph, active), glyph, active);
        button.setCompoundDrawablesRelative(null, badge, null, null);
        button.setCompoundDrawablePadding(dp(5));
        button.setText(label);
        button.setTextSize(12);
        button.setContentDescription(description);
        button.setEnabled(available);
        button.setAlpha(available ? 1f : 0.44f);
        button.setTextColor(active ? CaptureUi.accent(this) : CaptureUi.text(this));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.accent(this), 0x30)),
                null, CaptureUi.rounded(this, Color.WHITE, Color.TRANSPARENT, 18)));
    }

    private void updateQuickPanel(boolean canChange) {
        if (quickRowsMode != captureMode) {
            quickRowsMode = captureMode;
            for (int i = 0; i < quickRows.getChildCount(); i++) {
                ((LinearLayout) quickRows.getChildAt(i)).removeAllViews();
            }
            quickRows.removeAllViews();
            switch (captureMode) {
                case PHOTO -> {
                    addQuickRow(quickRows, flashButton, liveButton, aspectButton);
                    addQuickRow(quickRows, timerButton, exposureButton, filterButton);
                    addQuickRow(quickRows, nightButton, formatButton, hdrButton);
                    addQuickRow(quickRows, gridButton, levelButton);
                }
                case VIDEO -> {
                    addQuickRow(quickRows, flashButton, exposureButton, formatButton);
                    addQuickRow(quickRows, gridButton, levelButton, filterButton);
                }
                case PORTRAIT -> {
                    addQuickRow(quickRows, flashButton, timerButton, exposureButton);
                    addQuickRow(quickRows, filterButton, depthButton, aspectButton);
                    addQuickRow(quickRows, gridButton, formatButton, levelButton);
                }
                case PRO -> {
                    addQuickRow(quickRows, flashButton, timerButton, aspectButton);
                    addQuickRow(quickRows, filterButton, formatButton, gridButton);
                    addQuickRow(quickRows, levelButton);
                }
                case PANORAMA -> addQuickRow(quickRows, exposureButton, gridButton, filterButton);
            }
        }
        var prefs = CameraSettingsActivity.preferences(this);
        boolean photo = !isVideoMode();
        boolean ready = camera != null && canChange;
        boolean flash = photo ? photoFlashAvailable() : flashAvailable;
        boolean activeFlash = photo ? flash && flashModeForLens() != ImageCapture.FLASH_MODE_OFF : torchActive();
        int timer = prefs.getInt("quick_timer", 0);
        boolean grid = prefs.getInt(CameraSettingsActivity.GRID, 1) != 0;
        boolean level = prefs.getBoolean(CameraSettingsActivity.LEVEL, false);
        String ratio = switch (prefs.getInt(CameraSettingsActivity.ASPECT, 0)) {
            case 1 -> "16:9";
            case 2 -> "1:1";
            case 3 -> "▣";
            default -> "4:3";
        };
        styleShortcut(flashButton, photo && activeFlash && flashModeForLens() == ImageCapture.FLASH_MODE_AUTO ? "flash-auto" : "⚡", photo ? "Flash" : "Linterna", photo ? "Flash" : "Linterna",
                ready && flash, activeFlash);
        styleShortcut(depthButton, "ƒ", "Profundidad", "Desenfoque de retrato",
                ready && captureMode == Mode.PORTRAIT, portraitBlurEnabled());
        styleShortcut(liveButton, "◎", "Live", "Live · " + liveModeLabel(),
                ready && captureMode == Mode.PHOTO, liveCapture != null);
        styleShortcut(timerButton, timer == 0 ? "◷" : timer + " s", "Temporizador", "Temporizador",
                canChange && (captureMode != Mode.PANORAMA), timer != 0);
        boolean exposure = ready && camera.getCameraInfo().getExposureState().isExposureCompensationSupported();
        styleShortcut(exposureButton, "±", "Exposición", "Compensación de exposición",
                exposure, exposure && camera.getCameraInfo().getExposureState().getExposureCompensationIndex() != 0);
        styleShortcut(filterButton, "◈", "Estilos", "Filtros · " + activeFilter().label,
                canChange, activeFilter() != CaptureFilter.ORIGINAL);
        styleShortcut(aspectButton, ratio, "Proporción", "Proporción de foto " + ratio,
                canChange && photo && captureMode != Mode.PANORAMA, false);
        styleShortcut(nightButton, "☾", "Noche", "Modo Noche",
                ready && captureMode == Mode.PHOTO, nightActive);
        styleShortcut(gridButton, gridGlyph(), "Cuadrícula", "Cuadrícula", canChange, grid);
        styleShortcut(levelButton, "⊖", "Nivelador", level ? "Desactivar nivelador" : "Activar nivelador",
                canChange, level);
        styleShortcut(formatButton, photo ? "JPEG" : activeVideoQuality + "\n" + (activeVideoFps > 0 ? activeVideoFps : "AUTO"), "Formato", "Formato de captura",
                canChange && captureMode != Mode.PANORAMA, false);
        styleShortcut(hdrButton, "HDR", "Rango dinámico", "HDR · " + (hdrActive || videoHdrActive ? "activo" : "desactivado"),
                ready && (captureMode == Mode.PHOTO || isVideoMode()), hdrActive || videoHdrActive);
    }

    private android.graphics.drawable.GradientDrawable dockButtonBackground(int cornerRadius) {
        var shape = CaptureUi.materialContainer(this, false, false);
        shape.setCornerRadius(dp(cornerRadius));
        return shape;
    }

    private void refreshGalleryThumbnail() {
        if (gallery == null) return;
        File previous = thumbnailSource;
        PHOTO_WORKER.execute(() -> {
            File[] items = library.list();
            File latest = items.length == 0 ? null : items[0];
            if (java.util.Objects.equals(previous, latest)) return;
            android.graphics.Bitmap image = null;
            if (latest != null) {
                try {
                    var size = new android.util.Size(96, 96);
                    image = PrivateLibrary.isVideo(latest)
                            ? android.media.ThumbnailUtils.createVideoThumbnail(latest, size, null)
                            : android.media.ThumbnailUtils.createImageThumbnail(latest, size, null);
                    image = android.media.ThumbnailUtils.extractThumbnail(image, size.getWidth(),
                            size.getHeight(), android.media.ThumbnailUtils.OPTIONS_RECYCLE_INPUT);
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Gallery thumbnail unavailable", error);
                }
            }
            android.graphics.Bitmap thumbnail = image;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                thumbnailSource = latest;
                if (thumbnail == null) {
                    gallery.setText("▧");
                    gallery.setBackground(dockButtonBackground(14));
                } else {
                    var cropped = androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(
                            getResources(), thumbnail);
                    cropped.setCornerRadius(dp(14));
                    gallery.setBackground(cropped);
                    gallery.setText("");
                }
            });
        });
    }

    private boolean photoFlashAvailable() {
        return imageCapture != null && activePhotoFormat != PhotoFormat.RAW && !nightActive && !hdrActive && liveCapture == null && !hardwarePortrait
                && (front ? captureMode != Mode.PANORAMA : flashAvailable);
    }

    private int flashModeForLens() {
        if (!front) return photoFlash;
        return selfieFlashEnabled ? ImageCapture.FLASH_MODE_SCREEN : ImageCapture.FLASH_MODE_OFF;
    }

    private void updateSelfieLighting() {
        if (selfieFlash != null) {
            selfieFlash.setLighting(selfieWindowActive && front && selfieFlashEnabled && photoFlashAvailable());
        }
    }

    private boolean torchActive() {
        return camera != null && Integer.valueOf(androidx.camera.core.TorchState.ON)
                .equals(camera.getCameraInfo().getTorchState().getValue());
    }

    private void chooseFlash() {
        if (isVideoMode()) {
            if (!flashAvailable || camera == null) return;
            showOptions("Linterna", List.of(
                            new CameraOptionPanel.Option("Desactivada", "No", R.drawable.glyph_flash_off),
                            new CameraOptionPanel.Option("Activada", "Sí", R.drawable.glyph_flash_on)),
                    () -> torchActive() ? 1 : 0, choice -> setTorch(choice == 1));
            return;
        }
        if (!photoFlashAvailable()) return;
        if (front) {
            showOptions("Flash de pantalla", List.of(
                            new CameraOptionPanel.Option("Desactivado", "No", R.drawable.glyph_flash_off),
                            new CameraOptionPanel.Option("Activado", "Sí", R.drawable.glyph_flash_on)),
                    () -> selfieFlashEnabled ? 1 : 0, choice -> setPhotoFlash(choice == 1
                            ? ImageCapture.FLASH_MODE_SCREEN : ImageCapture.FLASH_MODE_OFF));
            return;
        }
        int[] modes = {ImageCapture.FLASH_MODE_OFF, ImageCapture.FLASH_MODE_AUTO, ImageCapture.FLASH_MODE_ON};
        showOptions("Flash", List.of(
                        new CameraOptionPanel.Option("Desactivado", "No", R.drawable.glyph_flash_off),
                        new CameraOptionPanel.Option("Automático", "Auto", R.drawable.glyph_flash_auto),
                        new CameraOptionPanel.Option("Activado", "Sí", R.drawable.glyph_flash_on)),
                () -> photoFlash == modes[2] ? 2 : photoFlash == modes[1] ? 1 : 0,
                choice -> setPhotoFlash(modes[choice]));
    }

    private void setTorch(boolean enabled) {
        if (camera == null || !flashAvailable) return;
        var result = camera.getCameraControl().enableTorch(enabled);
        result.addListener(this::updateControls, ContextCompat.getMainExecutor(this));
    }

    private void toggleLevel() {
        var prefs = CameraSettingsActivity.preferences(this);
        prefs.edit().putBoolean(CameraSettingsActivity.LEVEL,
                !prefs.getBoolean(CameraSettingsActivity.LEVEL, false)).apply();
        configureGuides();
        updateControls();
    }

    private void toggleLive() {
        hideQuickPanel();
        setLiveMode((liveMode() + 1) % 3);
    }

    private void chooseLive() {
        showOptions("Live", List.of(
                        new CameraOptionPanel.Option("Desactivado", "No", R.drawable.glyph_live_off),
                        new CameraOptionPanel.Option("Automático", "Auto", R.drawable.glyph_live_on),
                        new CameraOptionPanel.Option("Siempre activo", "Sí", R.drawable.glyph_live_on)),
                this::liveMode, this::setLiveMode);
    }

    private void setLiveMode(int mode) {
        if (mode == liveMode()) return;
        var prefs = CameraSettingsActivity.preferences(this);
        var editor = prefs.edit().putInt(CameraSettingsActivity.LIVE_MODE, mode);
        if (mode != CameraSettingsActivity.LIVE_OFF) editor.putBoolean(NIGHT, false);
        editor.apply();
        refreshCamera();
    }

    private void toggleNight() {
        hideQuickPanel();
        var prefs = CameraSettingsActivity.preferences(this);
        boolean enabled = !prefs.getBoolean(NIGHT, false);
        var editor = prefs.edit().putBoolean(NIGHT, enabled);
        if (enabled) editor.putInt(CameraSettingsActivity.LIVE_MODE, CameraSettingsActivity.LIVE_OFF);
        editor.apply();
        refreshCamera();
    }

    private void refreshCamera() {
        if (hasPermission(Manifest.permission.CAMERA)) openCamera();
        else updateControls();
    }

    private void chooseTimer() {
        var prefs = CameraSettingsActivity.preferences(this);
        int[] values = {0, 3, 5, 10};
        showOptions("Temporizador", List.of(
                        new CameraOptionPanel.Option("Desactivado", "No", R.drawable.glyph_timer_off),
                        new CameraOptionPanel.Option("3 segundos", "3 s", R.drawable.glyph_timer_3),
                        new CameraOptionPanel.Option("5 segundos", "5 s", R.drawable.glyph_timer_5),
                        new CameraOptionPanel.Option("10 segundos", "10 s", R.drawable.glyph_timer_10)),
                () -> switch (prefs.getInt("quick_timer", 0)) {
                    case 3 -> 1;
                    case 5 -> 2;
                    case 10 -> 3;
                    default -> 0;
                }, value -> {
                    prefs.edit().putInt("quick_timer", values[value]).apply();
                    updateControls();
                });
    }

    private void chooseAspect() {
        var prefs = CameraSettingsActivity.preferences(this);
        showOptions("Proporción", List.of(
                        new CameraOptionPanel.Option("4:3", R.drawable.glyph_aspect_43),
                        new CameraOptionPanel.Option("16:9", R.drawable.glyph_aspect_169),
                        new CameraOptionPanel.Option("1:1", R.drawable.glyph_aspect_11),
                        new CameraOptionPanel.Option("Visor completo", "Completo", R.drawable.camera_aspect_full)),
                () -> prefs.getInt(CameraSettingsActivity.ASPECT, 0), value -> {
                    prefs.edit().putInt(CameraSettingsActivity.ASPECT, value).apply();
                    refreshCamera();
                });
    }

    private void chooseGrid() {
        var prefs = CameraSettingsActivity.preferences(this);
        showOptions("Cuadrícula", List.of(
                        new CameraOptionPanel.Option("Desactivada", "No", R.drawable.glyph_grid_3_off),
                        new CameraOptionPanel.Option("Regla de tercios", "Tercios", R.drawable.glyph_grid_3_on),
                        new CameraOptionPanel.Option("3 × 4", R.drawable.glyph_grid_3_on),
                        new CameraOptionPanel.Option("4 × 4", R.drawable.glyph_grid_4_on)),
                () -> prefs.getInt(CameraSettingsActivity.GRID, 1), value -> {
                    prefs.edit().putInt(CameraSettingsActivity.GRID, value).apply();
                    configureGuides();
                    updateControls();
                });
    }

    private void chooseFormat() {
        if (isVideoMode()) {
            if (videoQualitySurface.getVisibility() != View.VISIBLE) {
                openOptionPanel();
                updateVideoQualityPanel(canChangeModes());
                videoQualitySurface.reveal();
            }
        } else {
            openPhotoSize();
        }
    }

    private boolean showFormatOnLongPress() {
        if (!isVideoMode()) return openPhotoSize();
        chooseFormat();
        return true;
    }

    private void updateVideoQualityPanel(boolean enabled) {
        videoQualityPanel.update(enabled, videoHdrAvailable, videoHdrActive,
                videoSizes, activeVideoSize, videoRates, activeVideoFps,
                videoStabilizationAvailable, videoCapture != null
                        && (videoCapture.isVideoStabilizationEnabled() || videoSensorStabilization));
    }

    private void setVideoOption(String key, int value) {
        if (!isVideoMode() || !canChangeModes()) return;
        CameraSettingsActivity.preferences(this).edit().putInt(key, value).apply();
        refreshCamera();
    }

    private void setVideoStabilization(boolean enabled) {
        if (!isVideoMode() || !canChangeModes() || !videoStabilizationAvailable) return;
        CameraSettingsActivity.preferences(this).edit()
                .putBoolean(CameraSettingsActivity.VIDEO_STABILIZATION, enabled).apply();
        refreshCamera();
    }

    private void setVideoResolution(int index) {
        if (!isVideoMode() || !canChangeModes()) return;
        String quality = VideoQualityPanel.Resolution.values()[index].preference;
        CameraSettingsActivity.preferences(this).edit().putString(CameraSettingsActivity.QUALITY, quality).apply();
        refreshCamera();
    }

    private boolean openPhotoSize() {
        if (isVideoMode() || captureMode == Mode.PANORAMA || opening || busy) return false;
        var prefs = CameraSettingsActivity.preferences(this);
        double ratio = photoShortRatio(prefs);
        showOptions("Formato y resolución", List.of(
                        photoSizeOption(PHOTO_EDGES[0], ratio),
                        photoSizeOption(PHOTO_EDGES[1], ratio),
                        photoSizeOption(PHOTO_EDGES[2], ratio)),
                () -> photoSizeIndex(prefs), value -> {
                    prefs.edit().putInt(PHOTO_SIZE, PHOTO_EDGES[value]).apply();
                    updateControls();
                });
        optionPanel.showPhotoFormats(requestedPhotoFormat(prefs), heifAvailable, rawAvailable
                && (captureMode == Mode.PHOTO || captureMode == Mode.PRO), format -> {
            prefs.edit().putString(CameraSettingsActivity.PHOTO_FORMAT, format.name()).apply();
            hideQuickPanel();
            refreshCamera();
        });
        optionPanel.setHint(activePhotoFormat == PhotoFormat.RAW
                ? "RAW conserva la resolución y los datos del sensor."
                : ratio > 0
                ? "MP aproximados para la proporción actual. Los píxeles indican el límite del lado largo."
                : "El lado largo se limita a los píxeles indicados. Los MP dependen del encuadre.");
        return true;
    }

    private static PhotoFormat requestedPhotoFormat(android.content.SharedPreferences prefs) {
        return PhotoFormat.valueOf(prefs.getString(CameraSettingsActivity.PHOTO_FORMAT, "JPEG"));
    }

    private static int photoSizeIndex(android.content.SharedPreferences prefs) {
        int index = java.util.Arrays.binarySearch(PHOTO_EDGES, prefs.getInt(PHOTO_SIZE, FilmPhoto.MAX_EDGE));
        return index >= 0 ? index : PHOTO_EDGES.length - 1;
    }

    private double photoShortRatio(android.content.SharedPreferences prefs) {
        Rational aspect = photoAspect(prefs.getInt(CameraSettingsActivity.ASPECT, 0));
        if (aspect != null) {
            return Math.min(aspect.doubleValue(), 1 / aspect.doubleValue());
        }
        var resolution = imageCapture == null ? null : imageCapture.getResolutionInfo();
        if (resolution == null) return 0;
        var crop = resolution.getCropRect();
        int shortEdge = Math.min(crop.width(), crop.height());
        int longEdge = Math.max(crop.width(), crop.height());
        return longEdge > 0 ? shortEdge / (double) longEdge : 0;
    }

    private static CameraOptionPanel.Option photoSizeOption(int edge, double ratio) {
        String size = "Hasta " + edge + " px";
        String resolution = ratio > 0 ? photoResolutionLabel(edge, ratio) : "";
        return new CameraOptionPanel.Option(
                resolution.isEmpty() ? size : size + " · " + resolution + " aprox.",
                edge + " px", 0, 0, true);
    }

    private static String photoResolutionLabel(int edge, double ratio) {
        if (ratio <= 0) return edge + " px";
        var formatter = java.text.NumberFormat.getNumberInstance();
        formatter.setMaximumFractionDigits(2);
        return formatter.format(edge * Math.round(edge * ratio) / 1_000_000.0) + " MP";
    }

    private void chooseExposure() {
        if (captureMode == Mode.PRO) {
            showProScale(ProControls.Control.EXPOSURE);
            return;
        }
        Camera active = camera;
        if (active == null) return;
        if (focusExposure.isLocked()) {
            android.widget.Toast.makeText(this, "Toca el visor y abre el candado para ajustar la exposición",
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        var state = active.getCameraInfo().getExposureState();
        if (!state.isExposureCompensationSupported()) return;
        var range = state.getExposureCompensationRange();
        int lower = range.getLower();
        float step = state.getExposureCompensationStep().floatValue();
        showScale("Exposición", range.getUpper() - lower,
                () -> active.getCameraInfo().getExposureState().getExposureCompensationIndex() - lower,
                value -> String.format(java.util.Locale.getDefault(), "%+.1f EV", (value + lower) * step),
                "", value -> {
                    if (active == camera && !focusExposure.isLocked()) {
                        var result = active.getCameraControl().setExposureCompensationIndex(lower + value);
                        result.addListener(this::updateControls, ContextCompat.getMainExecutor(this));
                    }
                });
    }

    private void chooseHdr() {
        if (isVideoMode()) {
            chooseFormat();
            return;
        }
        var prefs = CameraSettingsActivity.preferences(this);
        IntSupplier selection = () -> {
            if (prefs.getInt(CameraSettingsActivity.HDR, 0) != 1) return 0;
            return !hdrAvailable || (!liveRequested() && !prefs.getBoolean(NIGHT, false)) ? 1 : 0;
        };
        String hint = hdrAvailable ? "Activar HDR desactiva Live y Noche."
                : "Este lente no ofrece HDR para esta captura.";
        showScale("HDR de foto", hdrAvailable || selection.getAsInt() == 1 ? 1 : 0,
                selection, value -> {
                    if (!hdrAvailable) return "No disponible";
                    return value == 1 ? "Activado" : "Desactivado";
                }, hint, value -> {
                    if (value == 1 && !hdrAvailable) {
                        updateControls();
                        return;
                    }
                    var editor = prefs.edit().putInt(CameraSettingsActivity.HDR, value);
                    if (value == 1) {
                        editor.putInt(CameraSettingsActivity.LIVE_MODE, CameraSettingsActivity.LIVE_OFF).putBoolean(NIGHT, false);
                    }
                    editor.apply();
                    refreshCamera();
                });
    }

    private void centerMode() {
        modeScroll.post(() -> {
            TextView current = modeButtons.get(captureMode);
            int offset = current.getLeft() + (current.getWidth() - modeScroll.getWidth()) / 2;
            int lastOffset = Math.max(0, modeTrack.getWidth() - modeScroll.getWidth());
            offset = Math.max(0, Math.min(offset, lastOffset));
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                modeScroll.smoothScrollTo(offset, 0);
            } else {
                modeScroll.scrollTo(offset, 0);
            }
        });
    }

    private boolean canChangeModes() {
        return !busy && recording == null && !opening && countdown == 0;
    }

    private void previewDraggedMode() {
        int scroll = modeScroll.getScrollX();
        int lastOffset = modeTrack.getWidth() - modeScroll.getWidth();
        float halfSlot = modeButtons.get(captureMode).getWidth() / 2f;
        float start = modeTrack.getPaddingLeft() + halfSlot;
        float end = modeTrack.getWidth() - modeTrack.getPaddingRight() - halfSlot;
        float progress = lastOffset > 0 ? Math.max(0f, Math.min(1f, scroll / (float) lastOffset)) : 0.5f;
        float target = start + (end - start) * progress;
        Mode nearestMode = captureMode;
        float nearestDistance = Float.POSITIVE_INFINITY;
        for (var entry : modeButtons.entrySet()) {
            View item = entry.getValue();
            float distance = Math.abs(item.getLeft() + item.getWidth() / 2f - target);
            if (distance < nearestDistance) {
                nearestMode = entry.getKey();
                nearestDistance = distance;
            }
        }
        TextView nearest = modeButtons.get(nearestMode);
        if (draggedMode != nearestMode) {
            for (var entry : modeButtons.entrySet()) {
                entry.getValue().setTextColor(entry.getKey() == nearestMode
                        ? CaptureUi.accent(this) : CaptureUi.muted(this));
            }
        }
        draggedMode = nearestMode;
        gallery.setAlpha(0.35f);
        switchLens.setAlpha(0.35f);
        modeTrack.preview(nearest, target);
    }

    private void finishModeDrag(boolean commit) {
        Mode next = draggedMode;
        draggedMode = null;
        if (commit && next != null && next != captureMode) {
            selectMode(next);
        } else {
            updateControls();
            centerMode();
        }
        modeTrack.finishPreview();
    }

    private void updateModeAction(boolean canChange) {
        boolean level = CameraSettingsActivity.preferences(this).getBoolean(CameraSettingsActivity.LEVEL, false);
        modeAction.setVisibility(captureMode == Mode.PANORAMA ? View.INVISIBLE : View.VISIBLE);
        modeAction.setEnabled(switch (captureMode) {
            case VIDEO -> recording != null && !busy && !pausePending;
            case PORTRAIT -> canChange && imageCapture != null;
            default -> canChange;
        });
        int artwork = switch (captureMode) {
            case PORTRAIT -> glyphResource("ƒ", portraitBlurEnabled());
            case PHOTO, PRO -> glyphResource("⊖", level);
            default -> 0;
        };
        modeAction.setText(isVideoMode() ? (recordingPaused ? "▶" : "Ⅱ") : "");
        modeAction.setContentDescription(switch (captureMode) {
            case PORTRAIT -> "Profundidad de desenfoque";
            case VIDEO -> recordingPaused ? "Reanudar grabación" : "Pausar grabación";
            default -> level ? "Desactivar nivelador" : "Activar nivelador";
        });
        boolean highlighted = recordingPaused || ((captureMode == Mode.PHOTO || captureMode == Mode.PRO) && level);
        modeAction.setTextColor(highlighted ? CaptureUi.accent(this) : CaptureUi.text(this));
        var shape = CaptureUi.rounded(this, CaptureUi.raised(this),
                highlighted ? CaptureUi.accent(this) : CaptureUi.outline(this), 28);
        modeAction.setBackground(artwork == 0 ? shape
                : CameraShortcutArt.centeredIcon(shape, getDrawable(artwork), dp(34)));
        modeAction.setAlpha(modeAction.isEnabled() ? 1f : 0.45f);
    }

    private void runModeAction() {
        switch (captureMode) {
            case PHOTO, PRO -> toggleLevel();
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
        if (captureMode != Mode.PORTRAIT || imageCapture == null) return;
        var control = portraitControl();
        showScale("Profundidad de retrato", 100, () -> portraitStrength,
                value -> value == 0 ? "Desactivada" : value + " %",
                control == null ? "Se aplica al guardar si se detecta una persona." : "",
                value -> {
                    portraitStrength = value;
                    if (control != null) control.setExtensionStrength(portraitStrength);
                    updateControls();
                });
    }

    private boolean portraitBlurEnabled() {
        return captureMode == Mode.PORTRAIT && imageCapture != null && portraitStrength > 0;
    }

    private androidx.camera.extensions.CameraExtensionsControl portraitControl() {
        if (!hardwarePortrait || camera == null || extensions == null
                || !extensions.getCameraExtensionsInfo(camera.getCameraInfo()).isExtensionStrengthAvailable()) {
            return null;
        }
        return extensions.getCameraExtensionsControl(camera.getCameraControl());
    }

    private String gridGlyph() {
        return switch (CameraSettingsActivity.preferences(this).getInt(CameraSettingsActivity.GRID, 1)) {
            case 2 -> "3×4";
            case 3 -> "4×4";
            default -> "#";
        };
    }

    private static int glyphResource(String symbol, boolean active) {
        return switch (symbol) {
            case "ƒ" -> active ? R.drawable.glyph_depth_on : R.drawable.glyph_depth_off;
            case "◎" -> active ? R.drawable.glyph_live_on : R.drawable.glyph_live_off;
            case "⚡" -> active ? R.drawable.glyph_flash_on : R.drawable.glyph_flash_off;
            case "flash-auto" -> R.drawable.glyph_flash_auto;
            case "◷" -> R.drawable.glyph_timer_off;
            case "3 s" -> R.drawable.glyph_timer_3;
            case "5 s" -> R.drawable.glyph_timer_5;
            case "10 s" -> R.drawable.glyph_timer_10;
            case "±" -> active ? R.drawable.glyph_exposure_on : R.drawable.glyph_exposure_off;
            case "◈" -> active ? R.drawable.glyph_filter_on : R.drawable.glyph_filter_off;
            case "4:3" -> R.drawable.glyph_aspect_43;
            case "16:9" -> R.drawable.glyph_aspect_169;
            case "1:1" -> R.drawable.glyph_aspect_11;
            case "☾" -> active ? R.drawable.glyph_night_on : R.drawable.glyph_night_off;
            case "#" -> active ? R.drawable.glyph_grid_3_on : R.drawable.glyph_grid_3_off;
            case "4×4" -> R.drawable.glyph_grid_4_on;
            case "⊖" -> active ? R.drawable.glyph_level_on : R.drawable.glyph_level_off;
            default -> 0;
        };
    }

    private boolean isVideoMode() {
        return captureMode == Mode.VIDEO;
    }

    private void openModeControls(Mode option) {
        if (!canChangeModes()) return;
        if (captureMode != option) {
            selectMode(option);
            return;
        }
        if (controlsBack.isEnabled()
                && quickPanel.getVisibility() == View.VISIBLE && !optionsFromControls
                && captureDock.getVisibility() == View.GONE) return;
        hideQuickPanel();
        showQuickPanel();
    }

    private void selectMode(Mode option) {
        if (captureMode != option && canChangeModes()) {
            captureMode = option;
            hideQuickPanel();
            clearPanorama();
            if (hasPermission(Manifest.permission.CAMERA)) openCamera();
            else updateControls();
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                for (View control : new View[]{modeAction, shutter, topFormat}) {
                    control.animate().cancel();
                    control.setTranslationY(dp(6));
                    control.animate().translationY(0f).setDuration(180)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                }
            }
        }
    }

    private void hideQuickPanel() {
        if (!controlsBack.isEnabled()) return;
        quickPanel.slideAway();
        captureDock.setVisibility(View.VISIBLE);
        optionPanel.setVisibility(View.GONE);
        optionSurface.conceal();
        if (expandedFilters != null) {
            expandedFilters.dismiss();
            filterPanel.setVisibility(View.GONE);
            filterSurface.conceal();
        } else {
            filterSurface.slideAway(() -> filterPanel.setVisibility(View.GONE));
        }
        videoQualitySurface.conceal();
        modeDock.setVisibility(View.VISIBLE);
        optionsFromControls = false;
        setControlsOpen(false);
    }

    private void configureGuides() {
        var prefs = CameraSettingsActivity.preferences(this);
        guides.configure(prefs.getInt(CameraSettingsActivity.GRID, 1),
                prefs.getBoolean(CameraSettingsActivity.LEVEL, false));
    }

    private int liveMode() {
        return CameraSettingsActivity.liveMode(CameraSettingsActivity.preferences(this));
    }

    private String liveModeLabel() {
        return switch (liveMode()) {
            case CameraSettingsActivity.LIVE_AUTO -> "Automático";
            case CameraSettingsActivity.LIVE_ALWAYS -> "Siempre activo";
            default -> "Desactivado";
        };
    }

    private boolean liveRequested() {
        return liveMode() != CameraSettingsActivity.LIVE_OFF;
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
        Camera active = camera;
        if (active == null || opening || busy) return;
        if (!guides.containsPreviewPoint(x, y)) return;
        closeProScale();
        var point = viewfinder.getMeteringPointFactory().createPoint(x, y);
        focusExposure.showAt(active, x, y);

        var info = active.getCameraInfo();
        int af = FocusMeteringAction.FLAG_AF;
        int ae = FocusMeteringAction.FLAG_AE;
        boolean autofocus = !(captureMode == Mode.PRO && pro.usesManualFocus())
                && !fixedFocus
                && info.isFocusMeteringSupported(new FocusMeteringAction.Builder(point, af).build());
        boolean lockFocus = autofocus && captureMode == Mode.PRO && pro.locksFocus();
        boolean exposure = !lockFocus && !focusExposure.isLocked()
                && !(captureMode == Mode.PRO && pro.usesManualExposure())
                && info.isFocusMeteringSupported(new FocusMeteringAction.Builder(point, ae).build());
        int flags = (autofocus ? af : 0) | (exposure ? ae : 0);
        if (flags == 0) return;

        var action = new FocusMeteringAction.Builder(point, flags);
        if (lockFocus) action.disableAutoCancel();
        int request = guides.showFocus(x, y);
        var focus = active.getCameraControl().startFocusAndMetering(action.build());
        focus.addListener(() -> {
            if (active != camera || isDestroyed()) return;
            try {
                boolean focused = focus.get().isFocusSuccessful();
                guides.finishFocus(request, !autofocus || focused);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                guides.finishFocus(request, false);
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.CancellationException error) {
                guides.finishFocus(request, false);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void backFromFilters() {
        if (expandedFilters != null) collapseFilters();
        else backFromControls();
    }

    private void toggleFilterExpansion() {
        if (expandedFilters != null) {
            collapseFilters();
            return;
        }
        int[] compactLocation = new int[2];
        filterPanel.getLocationOnScreen(compactLocation);
        int compactWidth = filterPanel.getWidth();
        int compactHeight = filterPanel.getHeight();
        compactFilterLayout = (FrameLayout.LayoutParams) filterPanel.getLayoutParams();
        var surfaceLayout = filterSurface.getLayoutParams();
        int originalHeight = surfaceLayout.height;
        surfaceLayout.height = compactHeight;
        filterSurface.setLayoutParams(surfaceLayout);
        filterSurface.animate().cancel();
        filterSurface.setTranslationY(0f);
        filterSurface.setAlpha(0f);
        filterSurface.removeView(filterPanel);
        filterPanel.resetMotion();
        var full = new FrameLayout(this);
        CaptureUi.fitSystemBars(full, 8);
        filterPanel.setExpanded(true);
        full.addView(filterPanel, new FrameLayout.LayoutParams(-1, -1));
        full.setFocusableInTouchMode(true);
        full.requestFocus();
        var dialog = new android.app.Dialog(this, R.style.AppTheme) {
            @Override public void onBackPressed() {
                collapseFilters();
            }
        };
        expandedFilters = dialog;
        dialog.setContentView(full);
        dialog.setOnDismissListener(ignored -> {
            if (filterExpansion != null) {
                filterExpansion.cancel();
                filterExpansion = null;
            }
            collapsingFilters = false;
            filterPanel.resetMotion();
            full.removeView(filterPanel);
            filterPanel.setExpanded(false);
            filterSurface.addView(filterPanel, compactFilterLayout);
            surfaceLayout.height = originalHeight;
            filterSurface.setLayoutParams(surfaceLayout);
            filterSurface.setAlpha(1f);
            if (filterSurface.getParent() instanceof View parent) filterPanel.fitHeight(parent.getHeight());
            expandedFilters = null;
        });
        dialog.show();
        var window = dialog.getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            window.setLayout(-1, -1);
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setWindowAnimations(0);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                    | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            androidx.core.view.OneShotPreDrawListener.add(full, () -> {
                if (expandedFilters == dialog) animateFilterSize(compactLocation, compactWidth, compactHeight, false);
            });
        }
    }

    private void collapseFilters() {
        if (collapsingFilters) return;
        var dialog = expandedFilters;
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            dialog.dismiss();
            return;
        }
        collapsingFilters = true;
        var focus = dialog.getCurrentFocus();
        if (focus != null) {
            var keyboard = getSystemService(android.view.inputmethod.InputMethodManager.class);
            keyboard.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
        int[] compactLocation = new int[2];
        filterSurface.getLocationOnScreen(compactLocation);
        animateFilterSize(compactLocation, filterSurface.getWidth(), filterSurface.getHeight(), true);
    }

    private void animateFilterSize(int[] compact, int width, int height, boolean collapse) {
        if (filterExpansion != null) filterExpansion.cancel();
        int[] position = new int[2];
        filterPanel.getLocationOnScreen(position);
        float offsetX = filterPanel.getTranslationX();
        float offsetY = filterPanel.getTranslationY();
        float fullX = position[0] - offsetX;
        float fullY = position[1] - offsetY;
        int fullWidth = filterPanel.getWidth();
        int fullHeight = filterPanel.getHeight();
        var clip = new android.graphics.Rect();
        var currentClip = filterPanel.getClipBounds();
        float startOpen = collapse && currentClip != null && fullHeight > height
                ? (currentClip.height() - height) / (float) (fullHeight - height)
                : collapse ? 1f : 0f;
        float startX = collapse ? offsetX : compact[0] - fullX;
        float startY = collapse ? offsetY : compact[1] - fullY;
        float endX = collapse ? compact[0] - fullX : 0f;
        float endY = collapse ? compact[1] - fullY : 0f;
        filterPanel.animate().cancel();
        filterExpansion = android.animation.ValueAnimator.ofFloat(0f, 1f);
        filterExpansion.setDuration(collapse ? 280 : 360);
        filterExpansion.setInterpolator(CameraPanelSurface.revealInterpolator());
        filterExpansion.addUpdateListener(animator -> {
            float fraction = (float) animator.getAnimatedValue();
            float open = startOpen + ((collapse ? 0f : 1f) - startOpen) * fraction;
            filterPanel.setTranslationX(startX + (endX - startX) * fraction);
            filterPanel.setTranslationY(startY + (endY - startY) * fraction);
            clip.set(0, 0, Math.round(width + (fullWidth - width) * open),
                    Math.round(height + (fullHeight - height) * open));
            filterPanel.setClipBounds(clip);
            filterPanel.setExpansionProgress(open);
            if (fraction >= 1f) {
                if (collapse) expandedFilters.dismiss();
                else filterPanel.resetMotion();
            }
        });
        filterExpansion.start();
    }

    private void showFilters() {
        openOptionPanel();
        modeDock.setVisibility(View.VISIBLE);
        captureDock.setVisibility(View.GONE);
        filterPanel.show(activeFilter(), isVideoMode());
        filterSurface.revealFromBottom();
    }

    private CaptureFilter activeFilter() {
        if (!isVideoMode()) return filter;
        if (videoOnlyFilter != null) return videoOnlyFilter;
        return filter.supportsVideo() ? filter : CaptureFilter.ORIGINAL;
    }

    private void chooseFilter(CaptureFilter choice) {
        if (!canChangeModes()) return;
        var settings = getPreferences(MODE_PRIVATE).edit();
        if (choice.videoOnly) {
            videoOnlyFilter = choice;
            settings.putString("video_filter", choice.name());
        } else {
            if (isVideoMode()) {
                videoOnlyFilter = null;
                settings.remove("video_filter");
            }
            filter = choice;
            settings.putString("filter", choice.name());
        }
        settings.apply();
        status.setText(choice == CaptureFilter.ORIGINAL ? "Color original" : "Estilo · " + choice.label);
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
        activeVideoQuality = AUTO_QUALITY;
        activeVideoFps = 0;
        guides.hideFocusMarker();
        focusExposure.reset();
        camera = null;
        imageCapture = null;
        videoCapture = null;
        liveCapture = null;
        liveLightMeter = null;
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
            try {
                bindCamera(true, true);
            } catch (Exception error) {
                if (!hardwareNight && !hardwarePortrait && !hdrExtensionActive) throw error;
                Log.w(TAG, "Camera extension failed, retrying without extensions", error);
                bindCamera(false, true);
            }
            updateControls();
        } catch (Exception error) {
            if (isVideoMode() && videoStabilizationRequested) {
                try {
                    Log.w(TAG, "Video session rejected stabilization; retrying", error);
                    bindCamera(false, true, true, false);
                    updateControls();
                    return;
                } catch (Exception fallbackError) {
                    error.addSuppressed(fallbackError);
                }
            }
            if (hdrActive) {
                try {
                    Log.w(TAG, "Photo HDR failed, retrying in SDR", error);
                    bindCamera(false, false);
                    updateControls();
                    return;
                } catch (Exception fallbackError) {
                    error.addSuppressed(fallbackError);
                }
            }
            showBindingError(error);
        }
    }

    private void showBindingError(Exception error) {
        opening = false;
        hideQuickPanel();
        Log.w(TAG, "Camera binding failed", error);
        status.setText(R.string.camera_error);
        permissionButton.setText(R.string.camera_retry);
        permissionButton.setOnClickListener(view -> openCamera());
        permissionButton.setVisibility(View.VISIBLE);
        updateControls();
    }

    private void bindCamera(boolean allowExtensions, boolean allowPhotoHdr) throws Exception {
        bindCamera(allowExtensions, allowPhotoHdr, true, true);
    }

    private void bindCamera(boolean allowExtensions, boolean allowPhotoHdr, boolean allowRaw, boolean allowStabilization) throws Exception {
        activePhotoFormat = PhotoFormat.JPEG;
        videoStabilizationAvailable = false;
        videoStabilizationRequested = false;
        videoSensorStabilization = false;
        hardwareNight = false;
        hardwarePortrait = false;
        hdrActive = false;
        hdrExtensionActive = false;
        CameraSelector preferred = front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
        CameraSelector alternate = front ? CameraSelector.DEFAULT_BACK_CAMERA : CameraSelector.DEFAULT_FRONT_CAMERA;
        CameraSelector lens = preferred;
        if (!provider.hasCamera(preferred)) {
            lens = alternate;
            front = !front;
        }
        var cameraInfo = lens.filter(provider.getAvailableCameraInfos()).get(0);
        var oppo = CameraHardware.OppoProfile.current();
        boolean moto = CameraHardware.isMotoG05();
        fixedFocus = front && moto || (oppo != null && oppo.fixedFocus(cameraInfo, front));
        var videoCapabilities = Recorder.getVideoCapabilities(cameraInfo);
        var supported = videoCapabilities.getSupportedQualities(DynamicRange.SDR);
        videoHdrAvailable = videoCapabilities.getSupportedDynamicRanges().contains(DynamicRange.HLG_10_BIT);
        qualities.clear();
        if (oppo == null && !moto && supported.contains(Quality.UHD)) qualities.put("4K", Quality.UHD);
        if (supported.contains(Quality.FHD)) qualities.put("1080p", Quality.FHD);
        if (supported.contains(Quality.HD)) qualities.put("720p", Quality.HD);
        if (supported.contains(Quality.SD)) qualities.put("480p", Quality.SD);
        boolean hdrExtensionAvailable = allowExtensions && extensions != null
                && extensions.isExtensionAvailable(lens, ExtensionMode.HDR);
        hdrAvailable = allowPhotoHdr && (hdrExtensionAvailable || CameraHardware.supportsHdrScene(cameraInfo));
        flashAvailable = cameraInfo.hasFlashUnit();
        var prefs = CameraSettingsActivity.preferences(this);
        rawAvailable = allowRaw && ImageCapture.getImageCaptureCapabilities(cameraInfo)
                .getSupportedOutputFormats().contains(ImageCapture.OUTPUT_FORMAT_RAW);
        PhotoFormat requestedFormat = requestedPhotoFormat(prefs);
        boolean raw = requestedFormat == PhotoFormat.RAW && rawAvailable
                && (captureMode == Mode.PHOTO || captureMode == Mode.PRO);
        boolean live = !raw && captureMode == Mode.PHOTO && liveRequested();
        activePhotoFormat = raw ? PhotoFormat.RAW
                : !isVideoMode() && captureMode != Mode.PANORAMA && !live
                    && requestedFormat == PhotoFormat.HEIF && heifAvailable ? PhotoFormat.HEIF : PhotoFormat.JPEG;
        nightActive = !raw && captureMode == Mode.PHOTO && !live && prefs.getBoolean(NIGHT, false);
        hardwareNight = nightActive && allowExtensions && extensions != null
                && extensions.isExtensionAvailable(lens, ExtensionMode.NIGHT);
        videoHdrActive = isVideoMode() && videoHdrAvailable
                && prefs.getInt(CameraSettingsActivity.VIDEO_HDR, 0) == 1;
        hdrActive = !raw && captureMode == Mode.PHOTO && !live && !nightActive && hdrAvailable
                && prefs.getInt(CameraSettingsActivity.HDR, 0) == 1;
        hdrExtensionActive = hdrActive && hdrExtensionAvailable;
        hardwarePortrait = captureMode == Mode.PORTRAIT && allowExtensions && extensions != null
                && extensions.isExtensionAvailable(lens, ExtensionMode.BOKEH);
        if (hdrExtensionActive || hardwarePortrait || hardwareNight) {
            lens = extensions.getExtensionEnabledCameraSelector(lens,
                    hardwareNight ? ExtensionMode.NIGHT : hdrExtensionActive ? ExtensionMode.HDR : ExtensionMode.BOKEH);
        }
        int rotation = viewfinder.getDisplay().getRotation();
        Rational aspect = photoAspect(raw ? 0 : isVideoMode() ? 1 : prefs.getInt(CameraSettingsActivity.ASPECT, 0));
        if (captureMode == Mode.PANORAMA) aspect = photoAspect(0);
        guides.setAspect(aspect == null ? 0 : aspect.floatValue());
        viewfinder.setScaleType(aspect == null ? PreviewView.ScaleType.FILL_CENTER : PreviewView.ScaleType.FIT_CENTER);
        Preview preview = new Preview.Builder().setTargetRotation(rotation).build();
        preview.setSurfaceProvider(viewfinder.getSurfaceProvider());
        UseCaseGroup.Builder cases = new UseCaseGroup.Builder().addUseCase(preview);
        var viewport = aspect == null ? viewfinder.getViewPort() : new ViewPort.Builder(aspect, rotation).build();
        if (!raw && viewport != null) cases.setViewPort(viewport);

        provider.unbindAll();
        if (isVideoMode()) {
            var range = videoHdrActive ? DynamicRange.HLG_10_BIT : DynamicRange.SDR;
            var rangeQualities = videoCapabilities.getSupportedQualities(range);
            videoSizes = oppo == null ? java.util.Set.copyOf(rangeQualities)
                    : rangeQualities.stream().filter(size -> size == Quality.FHD || size == Quality.HD
                            || size == Quality.SD).collect(java.util.stream.Collectors.toUnmodifiableSet());
            Quality quality = qualities.get(prefs.getString(CameraSettingsActivity.QUALITY, AUTO_QUALITY));
            if (quality != null && !videoSizes.contains(quality)) quality = null;
            if (quality == null && (moto || oppo != null)) {
                Quality preferredQuality = oppo == null ? Quality.FHD : oppo.preferredVideoQuality(front);
                Quality alternateQuality = preferredQuality == Quality.FHD ? Quality.HD : Quality.FHD;
                for (Quality candidate : new Quality[]{preferredQuality, alternateQuality, Quality.SD}) {
                    if (videoSizes.contains(candidate)) {
                        quality = candidate;
                        break;
                    }
                }
            }
            boolean nativeStabilization = allowStabilization && videoCapabilities.isStabilizationSupported();
            boolean sensorStabilization = VideoMotion.supported(this);
            boolean stabilize = prefs.getBoolean(CameraSettingsActivity.VIDEO_STABILIZATION, true);
            videoStabilizationAvailable = nativeStabilization || sensorStabilization;
            videoStabilizationRequested = nativeStabilization && stabilize;
            var automatic = newVideoCapture(quality, range, rotation, videoStabilizationRequested);
            SessionConfig automaticSession = videoSession(preview, automatic, viewport, null);
            videoRates = videoFrameRates(cameraInfo, automaticSession);
            if (oppo != null) {
                videoRates = videoRates.contains(30) ? java.util.Set.of(30) : java.util.Set.of();
            }
            boolean motoFallback = videoRates.isEmpty() && moto
                    && cameraInfo.getSupportedFrameRateRanges().contains(new android.util.Range<>(30, 30));
            if (motoFallback) videoRates = java.util.Set.of(30);
            int requested = prefs.getInt(CameraSettingsActivity.VIDEO_FPS, 30);
            activeVideoFps = videoRates.contains(requested) ? requested : videoRates.contains(30) ? 30 : 0;
            VideoCapture<Recorder> capture = automatic;
            if (activeVideoFps > 0) {
                try {
                    var fpsRange = videoExposureRange(cameraInfo, automaticSession, activeVideoFps);
                    // Prefer a variable range so AE can use longer exposures in low light.
                    // The Moto fallback advertises sensor FPS without validating the combined session.
                    if (fpsRange == null && !motoFallback
                            && !(moto && activeVideoFps == 30)) {
                        fpsRange = new android.util.Range<>(activeVideoFps, activeVideoFps);
                    }
                    if (fpsRange == null) activeVideoFps = 0;
                    camera = provider.bindToLifecycle(this, lens, videoSession(preview, capture, viewport, fpsRange));
                } catch (IllegalArgumentException error) {
                    Log.w(TAG, "Video frame rate not supported for this session", error);
                    var available = new java.util.HashSet<>(videoRates);
                    available.remove(activeVideoFps);
                    videoRates = java.util.Set.copyOf(available);
                    activeVideoFps = 0;
                    capture = automatic;
                    provider.unbindAll();
                    camera = provider.bindToLifecycle(this, lens, automaticSession);
                }
            } else {
                camera = provider.bindToLifecycle(this, lens, automaticSession);
            }
            activeVideoSize = capture.getSelectedQuality();
            if (activeVideoSize == null) activeVideoSize = quality;
            activeVideoQuality = AUTO_QUALITY;
            for (var choice : qualities.entrySet()) {
                if (choice.getValue().equals(activeVideoSize)) activeVideoQuality = choice.getKey();
            }
            String videoRange = videoHdrActive ? "HDR HLG" : "SDR";
            String speed = activeVideoFps > 0 ? activeVideoFps + " FPS" : "FPS automáticos";
            videoSensorStabilization = stabilize && sensorStabilization && !capture.isVideoStabilizationEnabled();
            status.setText(videoRange + " · " + activeVideoQuality + " · " + speed
                    + (capture.isVideoStabilizationEnabled() ? " · Estabilizado"
                    : videoSensorStabilization ? " · Estabilización al guardar" : ""));
            videoCapture = capture;
        } else {
            var imageBuilder = new ImageCapture.Builder()
                    .setCaptureMode(nightActive && !hardwareNight ? ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                            : ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(rotation);
            if (hdrActive && !hdrExtensionActive) CameraHardware.enableHdrScene(imageBuilder);
            if (raw) imageBuilder.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW);
            else if (oppo != null && !hardwareNight && !hardwarePortrait && !hdrExtensionActive) {
                imageBuilder.setResolutionSelector(CameraHardware.processedPhotoResolution());
            }
            ImageCapture capture = imageBuilder.build();
            try {
                bindPhoto(lens, cases, preview, capture, raw ? null : viewport, rotation, live);
            } catch (IllegalArgumentException error) {
                if (!raw) throw error;
                Log.w(TAG, "RAW session incompatible", error);
                bindCamera(allowExtensions, allowPhotoHdr, false, allowStabilization);
                return;
            }
            var depth = portraitControl();
            if (hardwarePortrait && depth == null) {
                bindCamera(false, true);
                return;
            }
            if (photoFlashAvailable()) {
                if (front) capture.setScreenFlash(selfieFlash);
                capture.setFlashMode(flashModeForLens());
            }
            if (captureMode == Mode.PRO) pro.bind(camera, fixedFocus);
            if (depth != null) depth.setExtensionStrength(portraitStrength);
            if (captureMode == Mode.PANORAMA) status.setText("Panorámica · toma la primera de tres fotos");
            else if (captureMode == Mode.PORTRAIT) status.setText(hardwarePortrait
                    ? "Retrato" : "Retrato · desenfoque al guardar");
            else if (nightActive) status.setText(hardwareNight
                    ? "Foto · Noche activa" : "Foto · Noche al guardar");
            else if (hdrActive) status.setText("Foto · HDR activo");
            else if (captureMode == Mode.PHOTO && prefs.getInt(CameraSettingsActivity.HDR, 0) == 1 && !live)
                status.setText("HDR no disponible con este lente");
            else if (raw) status.setText("RAW · DNG del sensor");
            else if (!live) status.setText(requestedFormat != activePhotoFormat
                    ? requestedFormat.name() + " no disponible · JPEG" : "Listo para disparar");
        }
    }

    private SessionConfig videoSession(Preview preview, VideoCapture<Recorder> capture, ViewPort viewport,
                                       android.util.Range<Integer> fps) {
        var session = new SessionConfig.Builder(List.of(preview, capture));
        if (viewport != null) session.setViewPort(viewport);
        if (fps != null) session.setFrameRateRange(fps);
        CameraHardware.configureMotionExposure(session, !videoHdrActive, null);
        return session.build();
    }

    private static VideoCapture<Recorder> newVideoCapture(Quality quality, DynamicRange range,
                                                          int rotation, boolean stabilize) {
        Recorder.Builder recorder = new Recorder.Builder();
        if (quality != null) recorder.setQualitySelector(QualitySelector.from(quality));
        var capture = new VideoCapture.Builder<>(recorder.build())
                .setTargetRotation(rotation).setDynamicRange(range).setVideoStabilizationEnabled(stabilize);
        return capture.build();
    }

    private static android.util.Range<Integer> videoExposureRange(androidx.camera.core.CameraInfo info,
                                                                  SessionConfig config, int fps) {
        try {
            android.util.Range<Integer> selected = null;
            int minimum = fps;
            for (var range : info.getSupportedFrameRateRanges(config)) {
                int lower = range.getLower();
                if (range.getUpper() == fps && lower < minimum) {
                    selected = range;
                    minimum = lower;
                }
            }
            return selected;
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot query video exposure range", error);
            return null;
        }
    }

    private static java.util.Set<Integer> videoFrameRates(androidx.camera.core.CameraInfo info,
                                                         SessionConfig config) {
        java.util.Set<android.util.Range<Integer>> supported;
        try {
            supported = info.getSupportedFrameRateRanges(config);
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot query frame rates for this combination", error);
            supported = java.util.Set.of();
        }
        var rates = new java.util.HashSet<Integer>();
        for (var range : supported) {
            int maximum = range.getUpper();
            for (int fps : VideoQualityPanel.FRAME_RATES) {
                if (maximum == fps) rates.add(fps);
            }
        }
        return java.util.Set.copyOf(rates);
    }

    private void bindPhoto(CameraSelector lens, UseCaseGroup.Builder cases, Preview preview,
                           ImageCapture capture, ViewPort viewport, int rotation, boolean live) {
        UseCaseGroup photoGroup = cases.addUseCase(capture).build();
        if (live) {
            var motion = VideoCapture.withOutput(new Recorder.Builder().setQualitySelector(
                    QualitySelector.fromOrderedList(List.of(Quality.HD, Quality.SD, Quality.FHD))).build());
            motion.setTargetRotation(rotation);
            var meter = new LiveLightMeter();
            var liveSession = new SessionConfig.Builder(List.of(preview, capture, motion));
            if (viewport != null) liveSession.setViewPort(viewport);
            CameraHardware.configureMotionExposure(liveSession, true,
                    liveMode() == CameraSettingsActivity.LIVE_AUTO ? meter : null);
            var automatic = liveSession.build();
            var info = lens.filter(provider.getAvailableCameraInfos()).get(0);
            var fpsRange = videoExposureRange(info, automatic, 30);
            if (fpsRange == null) fpsRange = videoExposureRange(info, automatic, 24);
            try {
                if (fpsRange == null) {
                    camera = provider.bindToLifecycle(this, lens, automatic);
                } else {
                    try {
                        camera = provider.bindToLifecycle(this, lens, liveSession.setFrameRateRange(fpsRange).build());
                    } catch (IllegalArgumentException error) {
                        provider.unbindAll();
                        camera = provider.bindToLifecycle(this, lens, automatic);
                    }
                }
                imageCapture = capture;
                liveCapture = motion;
                liveLightMeter = meter;
                status.setText("Foto · Live " + liveModeLabel());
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

    private void capture() {
        hideQuickPanel();
        if (countdown > 0) {
            cancelCountdown();
            status.setText("Temporizador cancelado");
            updateControls();
            return;
        }
        int seconds = CameraSettingsActivity.preferences(this).getInt("quick_timer", 0);
        if (recording == null && seconds > 0 && captureMode != Mode.PANORAMA) {
            countdown = seconds;
            updateControls();
            status.setText("Captura en " + countdown + " s");
            shutter.postDelayed(timerTick, 1000);
            return;
        }
        captureNow();
    }

    private void advanceCountdown() {
        if (countdown == 0 || isDestroyed()) return;
        countdown--;
        updateControls();
        if (countdown == 0) captureNow();
        else {
            status.setText("Captura en " + countdown + " s");
            shutter.postDelayed(timerTick, 1000);
        }
    }

    private void cancelCountdown() {
        countdown = 0;
        if (shutter != null) shutter.removeCallbacks(timerTick);
    }

    private void captureNow() {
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
            if (liveCapture != null && (liveMode() == CameraSettingsActivity.LIVE_ALWAYS
                    || liveLightMeter.hasEnoughLight())) {
                startLivePhoto();
            } else {
                takePhoto(null);
            }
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
        if (captureMode != Mode.PANORAMA && photoRotation >= 0) {
            imageCapture.setTargetRotation(photoRotation);
        }
        if (activePhotoFormat == PhotoFormat.RAW) {
            takeRaw();
            return;
        }
        PhotoFormat format = activePhotoFormat;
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
        PhotoColor photoColor = mode == Mode.PRO ? pro.photoColor : PhotoColor.NEUTRAL;
        boolean enhanceNight = mode == Mode.PHOTO && nightActive && !hardwareNight;
        int backgroundBlur = mode == Mode.PORTRAIT && !hardwarePortrait ? portraitStrength : 0;
        int maxEdge = PHOTO_EDGES[photoSizeIndex(CameraSettingsActivity.preferences(this))];
        CaptureMetadata metadata = new CaptureMetadata(selected.label, hdrActive, captureLocation());
        busy = true;
        if (shot == null) status.setText(R.string.processing);
        updateControls();
        imageCapture.takePicture(new ImageCapture.OutputFileOptions.Builder(temporary).build(),
                PHOTO_WORKER, new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(ImageCapture.OutputFileResults result) {
                        storePhoto(temporary, selected, mode, contrast, maxEdge, enhanceNight, backgroundBlur,
                                photoColor, metadata, shot, format);
                    }

                    @Override
                    public void onError(ImageCaptureException error) {
                        Log.w(TAG, "Photo capture failed", error);
                        temporary.delete();
                        runOnUiThread(() -> photoFailed(shot));
                    }
                });
    }

    private void storePhoto(File source, CaptureFilter selected, Mode mode, float contrast, int maxEdge,
                            boolean enhanceNight, int backgroundBlur, PhotoColor photoColor,
                            CaptureMetadata metadata, LiveShot shot, PhotoFormat format) {
        File pending = null;
        File heif = null;
        try {
            boolean panorama = mode == Mode.PANORAMA;
            pending = panorama ? File.createTempFile("panorama-", ".jpg", getCacheDir())
                    : shot == null ? library.newCapture(false) : shot.photo;
            var portraitResult = FilmPhoto.develop(source, pending, panorama ? CaptureFilter.ORIGINAL : selected,
                    contrast, panorama ? 800 : maxEdge, enhanceNight, backgroundBlur, photoColor);
            metadata.writePhoto(source, pending);
            if (panorama) {
                File frame = pending;
                runOnUiThread(() -> addPanoramaFrame(frame, selected, metadata));
                pending = null;
            } else if (shot == null) {
                if (format == PhotoFormat.HEIF) {
                    heif = library.newPhoto(PhotoFormat.HEIF);
                    try {
                        HeifPhoto.encode(pending, heif);
                    } catch (IOException error) {
                        Log.w(TAG, "HEIF encoder unavailable; preserving JPEG", error);
                        library.publish(pending);
                        runOnUiThread(() -> finishCapture("HEIF no disponible · foto guardada como JPEG"));
                        return;
                    }
                    library.publish(heif);
                } else {
                    library.publish(pending);
                }
                runOnUiThread(() -> finishCapture(switch (portraitResult) {
                    case NO_PERSON -> "Foto guardada · no se detectó una persona";
                    case UNAVAILABLE -> "Foto guardada · no se pudo aplicar el desenfoque";
                    default -> "Foto guardada en Biblioteca";
                }));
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
            if (heif != null) heif.delete();
        }
    }

    private void takeRaw() {
        File pending;
        try {
            pending = library.newPhoto(PhotoFormat.RAW);
        } catch (IOException error) {
            photoFailed(null);
            return;
        }
        busy = true;
        status.setText(R.string.processing);
        updateControls();
        imageCapture.takePicture(new ImageCapture.OutputFileOptions.Builder(pending).build(),
                PHOTO_WORKER, new ImageCapture.OnImageSavedCallback() {
                    @Override public void onImageSaved(ImageCapture.OutputFileResults result) {
                        String message = "DNG guardado en Biblioteca";
                        try {
                            library.publish(pending);
                        } catch (IOException error) {
                            message = "No se pudo guardar el DNG";
                            Log.w(TAG, message, error);
                        } finally {
                            pending.delete();
                        }
                        String outcome = message;
                        runOnUiThread(() -> finishCapture(outcome));
                    }

                    @Override public void onError(ImageCaptureException error) {
                        Log.w(TAG, "RAW capture failed", error);
                        pending.delete();
                        runOnUiThread(() -> photoFailed(null));
                    }
                });
    }

    private void photoFailed(LiveShot shot) {
        if (shot == null) finishCapture("No se pudo guardar la foto");
        else {
            shot.photoDone = true;
            if (!shot.videoDone) shot.recording.stop();
            finishLivePhoto(shot);
        }
    }

    private void addPanoramaFrame(File frame, CaptureFilter selected, CaptureMetadata metadata) {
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
                Panorama.stitch(frames, pending, selected);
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
        VideoMotion activeMotion = null;
        try {
            pending = library.newCapture(true);
            File target = pending;
            boolean hdr = videoHdrActive;
            CaptureFilter selected = activeFilter();
            Location location = captureLocation();
            var prepared = videoCapture.getOutput().prepareRecording(this,
                    new FileOutputOptions.Builder(target).setLocation(location).build());
            boolean withAudio = audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            if (withAudio) {
                prepared = prepared.withAudioEnabled();
            }
            activeMotion = videoSensorStabilization ? VideoMotion.start(getApplicationContext(), front) : null;
            VideoMotion motion = activeMotion;
            recording = prepared.start(ContextCompat.getMainExecutor(this), event -> {
                if (motion != null) {
                    long duration = event.getRecordingStats().getRecordedDurationNanos();
                    if (event instanceof VideoRecordEvent.Start || event instanceof VideoRecordEvent.Resume) {
                        motion.resume(duration);
                    } else if (event instanceof VideoRecordEvent.Pause) {
                        motion.pause(duration);
                    }
                }
                if (event instanceof VideoRecordEvent.Pause || event instanceof VideoRecordEvent.Resume) {
                    recordingPaused = event instanceof VideoRecordEvent.Pause;
                    pausePending = false;
                    if (!busy) status.setText(recordingPaused ? "Grabación pausada" : "Grabando…");
                    updateControls();
                } else if (event instanceof VideoRecordEvent.Finalize result) {
                    var roll = motion == null ? null
                            : new VideoRollEffect(motion.finish(result.getRecordingStats().getRecordedDurationNanos()));
                    if (roll != null && !roll.hasCorrection()) roll = null;
                    recording = null;
                    recordingPaused = false;
                    pausePending = false;
                    boolean interruptedWithData = result.getError()
                            == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
                            && result.getRecordingStats().getRecordedDurationNanos() > 0;
                    if ((result.hasError() && !interruptedWithData) || target.length() == 0) {
                        Log.w(TAG, "Recording failed: " + result.getError(), result.getCause());
                        target.delete();
                        finishCapture("No se pudo guardar el video");
                    } else if (selected == CaptureFilter.ORIGINAL && roll == null) {
                        publishVideo(target, selected, hdr, "Video guardado en Biblioteca");
                    } else {
                        busy = true;
                        if (!isDestroyed()) {
                            status.setText(roll != null ? "Estabilizando video…" : "Aplicando " + selected.label + "…");
                            updateControls();
                        }
                        processVideo(target, selected, roll, hdr, withAudio, location);
                    }
                }
            });
            status.setText(withAudio ? "Grabando…" : "Grabando sin audio…");
            updateControls();
        } catch (IOException | RuntimeException error) {
            if (activeMotion != null) activeMotion.close();
            if (pending != null) {
                pending.delete();
            }
            Log.w(TAG, "Recording could not start", error);
            finishCapture("No se pudo iniciar el video");
        }
    }

    private void processVideo(File original, CaptureFilter selected, VideoRollEffect roll,
                              boolean hdr, boolean audio, Location location) {
        File graded = new File(original.getParentFile(),
                original.getName().replace(".mp4.pending", "-graded.mp4.pending"));
        FilmVideo.export(getApplicationContext(), original, graded, selected, roll, hdr, audio, location, error -> {
            if (error == null && graded.length() > 0
                    && publishVideoFile(graded, selected, hdr && selected == CaptureFilter.ORIGINAL)) {
                original.delete();
                finishCapture(selected == CaptureFilter.ORIGINAL ? "Video estabilizado guardado"
                        : "Video guardado · " + selected.label);
            } else {
                if (error != null) Log.w(TAG, "Video processing failed", error);
                graded.delete();
                if (roll != null && selected != CaptureFilter.ORIGINAL) {
                    processVideo(original, selected, null, hdr, audio, location);
                } else {
                    publishVideo(original, CaptureFilter.ORIGINAL, hdr,
                            "No se pudo procesar el video · original guardado");
                }
            }
        });
    }

    private void publishVideo(File target, CaptureFilter selected, boolean hdr, String message) {
        if (!publishVideoFile(target, selected, hdr)) {
            target.delete();
            message = "No se pudo guardar el video";
        }
        finishCapture(message);
    }

    private boolean publishVideoFile(File target, CaptureFilter selected, boolean hdr) {
        File info = CaptureMetadata.videoInfo(target);
        try {
            java.nio.file.Files.write(info.toPath(), ("Filtro: " + selected.label
                    + "\nHDR: " + (hdr ? "HLG de 10 bits" : "desactivado")
                    + "\nISO y exposición por fotograma no disponibles")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            library.publish(target);
            return true;
        } catch (IOException error) {
            Log.w(TAG, "Video could not be saved", error);
            info.delete();
            return false;
        }
    }

    private void finishCapture(String message) {
        busy = false;
        if (!isDestroyed()) {
            status.setText(message);
            refreshGalleryThumbnail();
            updateControls();
        }
    }

    private int dp(int value) {
        return CaptureUi.dp(this, value);
    }

    @Override
    protected void onPause() {
        photoOrientationListener.disable();
        selfieWindowActive = false;
        updateSelfieLighting();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (countdown > 0) {
            cancelCountdown();
            status.setText("Temporizador cancelado");
            updateControls();
        }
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
        if (focusExposure != null) focusExposure.hide();
        closeProScale();
        if (quickPanel != null) hideQuickPanel();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (expandedFilters != null) expandedFilters.dismiss();
        clearPanorama();
        super.onDestroy();
    }
}
