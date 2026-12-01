package com.violettaxeon.fotograma;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.ViewPort;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CameraActivity extends ComponentActivity {
    private static final String TAG = "Fotograma";
    private final ExecutorService photoWorker = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    openCamera();
                } else {
                    showPermissionAction();
                }
            });
    private PreviewView viewfinder;
    private Button shutter;
    private TextView status;
    private ImageCapture imageCapture;
    private boolean openingCamera;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        if (hasCameraPermission()) {
            openCamera();
        } else {
            showPermissionAction();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasCameraPermission() && imageCapture == null && !openingCamera) {
            openCamera();
        }
    }

    private void buildScreen() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setGravity(Gravity.CENTER_HORIZONTAL);
        screen.setBackgroundColor(Color.rgb(24, 22, 18));
        ViewCompat.setOnApplyWindowInsetsListener(screen, (view, windowInsets) -> {
            var bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left + dp(20), bars.top + dp(14),
                    bars.right + dp(20), bars.bottom + dp(16));
            return windowInsets;
        });

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(Color.rgb(255, 235, 211));
        title.setTextSize(32);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        screen.addView(title);

        TextView mode = new TextView(this);
        mode.setText(R.string.mode);
        mode.setTextColor(Color.rgb(255, 173, 112));
        mode.setTextSize(14);
        LinearLayout.LayoutParams modeLayout = new LinearLayout.LayoutParams(-2, -2);
        modeLayout.bottomMargin = dp(16);
        screen.addView(mode, modeLayout);

        viewfinder = new PreviewView(this);
        viewfinder.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        viewfinder.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        viewfinder.setBackgroundColor(Color.BLACK);
        screen.addView(viewfinder, new LinearLayout.LayoutParams(-1, 0, 1));

        status = new TextView(this);
        status.setTextColor(Color.rgb(223, 204, 184));
        status.setGravity(Gravity.CENTER);
        status.setMinHeight(dp(48));
        status.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        screen.addView(status, new LinearLayout.LayoutParams(-1, -2));

        shutter = new Button(this);
        shutter.setAllCaps(false);
        shutter.setTextColor(Color.rgb(31, 21, 15));
        shutter.setMinHeight(dp(52));
        shutter.setPadding(dp(24), dp(10), dp(24), dp(10));
        GradientDrawable button = new GradientDrawable();
        button.setColor(Color.rgb(255, 173, 112));
        button.setCornerRadius(dp(26));
        shutter.setBackground(button);
        screen.addView(shutter);
        setContentView(screen);
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void showPermissionAction() {
        status.setText(R.string.camera_permission);
        boolean requested = getPreferences(MODE_PRIVATE).getBoolean("camera_requested", false);
        if (requested && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            setAction(R.string.camera_settings, () -> startActivity(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        } else {
            setAction(R.string.allow_camera, () -> {
                getPreferences(MODE_PRIVATE).edit().putBoolean("camera_requested", true).apply();
                permission.launch(Manifest.permission.CAMERA);
            });
        }
    }

    private void openCamera() {
        openingCamera = true;
        shutter.setText(R.string.capture);
        shutter.setEnabled(false);
        status.setText(R.string.camera_loading);
        if (viewfinder.isLaidOut()) {
            bindCamera();
        } else {
            viewfinder.addOnLayoutChangeListener(new android.view.View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(android.view.View view, int left, int top, int right,
                                           int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (right > left && bottom > top) {
                        view.removeOnLayoutChangeListener(this);
                        bindCamera();
                    }
                }
            });
        }
    }

    private void bindCamera() {
        var future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            openingCamera = false;
            if (isDestroyed() || isFinishing()) {
                return;
            }
            try {
                ProcessCameraProvider provider = future.get();
                CameraSelector lens = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                        ? CameraSelector.DEFAULT_BACK_CAMERA : CameraSelector.DEFAULT_FRONT_CAMERA;
                ViewPort viewport = viewfinder.getViewPort();
                if (viewport == null) {
                    throw new IllegalStateException("Viewfinder has no viewport");
                }
                int rotation = viewfinder.getDisplay() == null
                        ? Surface.ROTATION_0 : viewfinder.getDisplay().getRotation();
                Preview preview = new Preview.Builder().setTargetRotation(rotation).build();
                preview.setSurfaceProvider(viewfinder.getSurfaceProvider());
                ImageCapture capture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setTargetRotation(rotation)
                        .build();
                provider.bindToLifecycle(this, lens, new UseCaseGroup.Builder()
                        .setViewPort(viewport)
                        .addUseCase(preview)
                        .addUseCase(capture)
                        .build());
                imageCapture = capture;
                status.setText(R.string.ready);
                setAction(R.string.capture, this::takePhoto);
            } catch (Exception error) {
                Log.w(TAG, "Camera binding failed", error);
                status.setText(R.string.camera_error);
                setAction(R.string.camera_retry, this::openCamera);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void takePhoto() {
        File temporary;
        try {
            temporary = File.createTempFile("capture-", ".jpg", getCacheDir());
        } catch (IOException error) {
            Log.w(TAG, "Temporary capture could not be created", error);
            status.setText(R.string.save_error);
            return;
        }
        shutter.setEnabled(false);
        status.setText(R.string.processing);
        imageCapture.takePicture(new ImageCapture.OutputFileOptions.Builder(temporary).build(),
                ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(ImageCapture.OutputFileResults result) {
                        if (isDestroyed()) {
                            temporary.delete();
                            return;
                        }
                        photoWorker.execute(() -> {
                            int message = R.string.saved;
                            try {
                                FilmPhoto.develop(getContentResolver(), temporary);
                            } catch (IOException | RuntimeException error) {
                                Log.w(TAG, "Film photo could not be saved", error);
                                message = R.string.save_error;
                            } finally {
                                temporary.delete();
                            }
                            int outcome = message;
                            runOnUiThread(() -> finishCapture(outcome));
                        });
                    }

                    @Override
                    public void onError(ImageCaptureException error) {
                        Log.w(TAG, "Camera capture failed", error);
                        temporary.delete();
                        finishCapture(R.string.save_error);
                    }
                });
    }

    private void finishCapture(int message) {
        if (!isDestroyed()) {
            status.setText(message);
            shutter.setEnabled(true);
        }
    }

    private void setAction(int label, Runnable action) {
        shutter.setText(label);
        shutter.setOnClickListener(view -> action.run());
        shutter.setEnabled(true);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        photoWorker.shutdown();
        super.onDestroy();
    }
}
