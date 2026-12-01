package com.violettaxeon.fotograma;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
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
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Recorder;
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
    private TextView mode;
    private TextView filterButton;
    private TextView gallery;
    private TextView switchLens;
    private TextView permissionButton;
    private View grid;
    private ProcessCameraProvider provider;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private CaptureFilter filter = CaptureFilter.FILM;
    private CaptureFilter videoFilter = CaptureFilter.ORIGINAL;
    private HandlerThread videoEffectsThread;
    private VideoLook videoLook;
    private boolean videoEffectFailed;
    private boolean opening;
    private boolean videoMode;
    private boolean front;
    private boolean busy;

    private final ActivityResultLauncher<String> microphonePermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (videoMode && videoCapture != null && !isFinishing()) {
                    recordVideo(granted);
                }
            });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        library = new PrivateLibrary(this);
        if (state != null) {
            videoMode = state.getBoolean("video");
            front = state.getBoolean("front");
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
        if (viewfinder != null && viewfinder.isLaidOut() && hasPermission(Manifest.permission.CAMERA)
                && !opening && provider == null) {
            openCamera();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("video", videoMode);
        state.putBoolean("front", front);
    }

    private void buildScreen() {
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        screen.setBackgroundColor(CaptureUi.BASE);
        CaptureUi.fitSystemBars(screen, 10);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(CaptureUi.rounded(this, 0xff192525, Color.TRANSPARENT, 26));
        frame.setClipToOutline(true);
        screen.addView(frame, new LinearLayout.LayoutParams(landscape ? 0 : -1, landscape ? -1 : 0, 1));

        viewfinder = new PreviewView(this);
        viewfinder.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        viewfinder.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        frame.addView(viewfinder, new FrameLayout.LayoutParams(-1, -1));

        grid = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                paint.setColor(0x55e9fff5);
                paint.setStrokeWidth(dp(1));
                for (int i = 1; i <= 2; i++) {
                    float x = getWidth() * i / 3f;
                    float y = getHeight() * i / 3f;
                    canvas.drawLine(x, 0, x, getHeight(), paint);
                    canvas.drawLine(0, y, getWidth(), y, paint);
                }
            }
        };
        frame.addView(grid, new FrameLayout.LayoutParams(-1, -1));

        TextView gridButton = CaptureUi.control(this, "Cuadrícula", view -> {
            boolean visible = grid.getVisibility() == View.VISIBLE;
            grid.setVisibility(visible ? View.GONE : View.VISIBLE);
            view.setSelected(!visible);
        });
        gridButton.setSelected(true);
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        top.setMargins(dp(12), dp(12), dp(12), 0);
        frame.addView(gridButton, top);

        filterButton = CaptureUi.control(this, "", view -> showFilters());
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        bottom.setMargins(dp(12), 0, dp(12), dp(12));
        frame.addView(filterButton, bottom);

        permissionButton = CaptureUi.control(this, "Permitir cámara", view -> requestCamera());
        permissionButton.setVisibility(View.GONE);
        frame.addView(permissionButton, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(dp(8), dp(8), dp(8), 0);
        screen.addView(dock, new LinearLayout.LayoutParams(landscape ? dp(196) : -1, landscape ? -1 : -2));

        mode = CaptureUi.control(this, "", view -> {
            videoMode = !videoMode;
            openCamera();
        });
        dock.addView(mode);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        dock.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        gallery = CaptureUi.control(this, "Biblioteca", view ->
                startActivity(new Intent(this, LibraryActivity.class)));
        switchLens = CaptureUi.control(this, "Girar", view -> {
            front = !front;
            openCamera();
        });
        switchLens.setContentDescription("Cambiar cámara");
        shutter = CaptureUi.control(this, "", view -> capture());
        shutter.setPadding(0, 0, 0, 0);
        int shutterSize = dp(landscape ? 60 : 72);
        LinearLayout.LayoutParams shutterLayout = new LinearLayout.LayoutParams(shutterSize, shutterSize);
        shutterLayout.setMargins(dp(8), dp(4), dp(8), dp(4));
        if (landscape) {
            dock.addView(shutter, shutterLayout);
            controls.addView(gallery);
            controls.addView(switchLens);
        } else {
            controls.addView(gallery);
            controls.addView(shutter, shutterLayout);
            controls.addView(switchLens);
        }

        status = CaptureUi.label(this, getString(R.string.camera_loading), 13, CaptureUi.MUTED);
        status.setMinHeight(dp(38));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        dock.addView(status, new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);
        updateControls();
    }

    private void updateControls() {
        boolean ready = !opening && (videoMode ? videoCapture != null : imageCapture != null);
        boolean canChange = !busy && recording == null && !opening;
        mode.setText(videoMode ? "Video  ·  Cambiar a foto" : "Foto  ·  Cambiar a video");
        mode.setEnabled(canChange && hasPermission(Manifest.permission.CAMERA));
        mode.setAlpha(mode.isEnabled() ? 1f : 0.6f);
        switchLens.setEnabled(canChange && (imageCapture != null || videoCapture != null));
        switchLens.setAlpha(switchLens.isEnabled() ? 1f : 0.6f);
        gallery.setEnabled(!busy && recording == null);
        gallery.setAlpha(gallery.isEnabled() ? 1f : 0.6f);
        filterButton.setText("Filtros  ·  " + (videoMode ? videoFilter : filter).label);
        filterButton.setEnabled(canChange);
        shutter.setEnabled(ready && !busy);
        shutter.setText(recording != null ? "■" : videoMode ? "●" : "");
        shutter.setTextSize(25);
        shutter.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        shutter.setTextColor(0xff74232d);
        shutter.setContentDescription(recording != null ? "Detener grabación"
                : videoMode ? "Grabar video" : getString(R.string.capture));
        int fill = recording != null ? 0xffffa8ae : videoMode ? 0xffffd2d4 : CaptureUi.MINT;
        shutter.setBackground(CaptureUi.rounded(this, fill, 0xfff1fffa, 64));
        shutter.setAlpha(shutter.isEnabled() ? 1f : 0.43f);
    }

    private void showFilters() {
        Intent intent = new Intent(this, FilterActivity.class)
                .putExtra(FilterActivity.EXTRA_VIDEO, videoMode)
                .putExtra(FilterActivity.EXTRA_FILTER, (videoMode ? videoFilter : filter).name());
        filterPicker.launch(intent);
    }

    private void applyFilterSelection(ActivityResult result) {
        if (result.getResultCode() != RESULT_OK || result.getData() == null) {
            return;
        }
        String selected = result.getData().getStringExtra(FilterActivity.EXTRA_FILTER);
        if (videoMode) {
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
        imageCapture = null;
        videoCapture = null;
        permissionButton.setVisibility(View.GONE);
        status.setText(R.string.camera_loading);
        updateControls();

        var future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            opening = false;
            if (isDestroyed() || isFinishing()) {
                return;
            }
            try {
                provider = future.get();
                bindCamera();
                status.setText(videoMode ? "Listo para grabar" : "Listo para disparar");
            } catch (Exception error) {
                closeVideoLook();
                Log.w(TAG, "Camera binding failed", error);
                status.setText(R.string.camera_error);
                permissionButton.setText(R.string.camera_retry);
                permissionButton.setOnClickListener(view -> openCamera());
                permissionButton.setVisibility(View.VISIBLE);
            }
            updateControls();
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCamera() throws Exception {
        CameraSelector preferred = front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
        CameraSelector alternate = front ? CameraSelector.DEFAULT_BACK_CAMERA : CameraSelector.DEFAULT_FRONT_CAMERA;
        CameraSelector lens = preferred;
        if (!provider.hasCamera(preferred)) {
            lens = alternate;
            front = !front;
        }
        int rotation = viewfinder.getDisplay().getRotation();
        Preview preview = new Preview.Builder().setTargetRotation(rotation).build();
        preview.setSurfaceProvider(viewfinder.getSurfaceProvider());
        UseCaseGroup.Builder cases = new UseCaseGroup.Builder().addUseCase(preview);
        var viewport = viewfinder.getViewPort();
        if (viewport != null) {
            cases.setViewPort(viewport);
        }

        provider.unbindAll();
        closeVideoLook();
        videoEffectFailed = false;
        if (videoMode) {
            if (videoFilter != CaptureFilter.ORIGINAL) {
                if (videoEffectsThread == null) {
                    videoEffectsThread = new HandlerThread("Fotograma video effects");
                    videoEffectsThread.start();
                }
                videoLook = new VideoLook(videoFilter, new Handler(videoEffectsThread.getLooper()),
                        this::onVideoEffectError);
                cases.addEffect(videoLook.effect);
            }
            VideoCapture<Recorder> capture = VideoCapture.withOutput(new Recorder.Builder().build());
            capture.setTargetRotation(rotation);
            provider.bindToLifecycle(this, lens, cases.addUseCase(capture).build());
            videoCapture = capture;
        } else {
            ImageCapture capture = new ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(rotation).build();
            provider.bindToLifecycle(this, lens, cases.addUseCase(capture).build());
            imageCapture = capture;
        }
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
        } else if (videoMode && videoCapture != null) {
            boolean hasAudio = hasPermission(Manifest.permission.RECORD_AUDIO);
            boolean requested = getPreferences(MODE_PRIVATE).getBoolean("microphone_requested", false);
            if (!hasAudio && !requested) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("microphone_requested", true).apply();
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO);
            } else {
                recordVideo(hasAudio);
            }
        } else if (imageCapture != null) {
            takePhoto();
        }
    }

    private void takePhoto() {
        File temporary;
        try {
            temporary = File.createTempFile("capture-", ".jpg", getCacheDir());
        } catch (IOException error) {
            finishCapture("No se pudo preparar la foto");
            return;
        }
        CaptureFilter selected = filter;
        busy = true;
        status.setText(R.string.processing);
        updateControls();
        imageCapture.takePicture(new ImageCapture.OutputFileOptions.Builder(temporary).build(),
                PHOTO_WORKER, new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(ImageCapture.OutputFileResults result) {
                        storePhoto(temporary, selected);
                    }

                    @Override
                    public void onError(ImageCaptureException error) {
                        Log.w(TAG, "Photo capture failed", error);
                        temporary.delete();
                        runOnUiThread(() -> finishCapture("No se pudo tomar la foto"));
                    }
                });
    }

    private void storePhoto(File source, CaptureFilter selected) {
        File pending = null;
        try {
            pending = library.newCapture(false);
            FilmPhoto.develop(source, pending, selected);
            library.publish(pending);
            runOnUiThread(() -> finishCapture("Foto guardada en Biblioteca"));
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Photo processing failed", error);
            runOnUiThread(() -> finishCapture("No se pudo guardar la foto"));
        } finally {
            source.delete();
            if (pending != null) {
                pending.delete();
            }
        }
    }

    private void recordVideo(boolean audio) {
        File pending = null;
        try {
            pending = library.newCapture(true);
            File target = pending;
            var prepared = videoCapture.getOutput().prepareRecording(this,
                    new FileOutputOptions.Builder(target).build());
            if (audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                prepared = prepared.withAudioEnabled();
            }
            recording = prepared.start(ContextCompat.getMainExecutor(this), event -> {
                if (event instanceof VideoRecordEvent.Finalize result) {
                    recording = null;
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
                        library.publish(target);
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
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        closeVideoLook();
        if (videoEffectsThread != null) {
            videoEffectsThread.quitSafely();
        }
        super.onDestroy();
    }
}
