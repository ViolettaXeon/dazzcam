package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

@OptIn(markerClass = ExperimentalCamera2Interop.class)
final class FocusExposureControl extends LinearLayout {
    private final SeekBar slider;
    private final TextView value;
    private final ImageButton lock;
    private final Runnable dismiss = this::hide;
    private Camera camera;
    private boolean locked;
    private boolean lockPending;
    private boolean canLock;
    private int lowerIndex;
    private float step;
    private ListenableFuture<Integer> latestExposure;

    FocusExposureControl(Context context, Runnable exposureChanged) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(0, dp(4), 0, dp(3));
        setBackground(CaptureUi.rounded(context, CaptureUi.withAlpha(CaptureUi.base(context), 224),
                CaptureUi.withAlpha(CaptureUi.outline(context), 180), 20));
        setClickable(true);
        setVisibility(GONE);

        value = CaptureUi.label(context, "", 11, CaptureUi.text(context));
        addView(value, new LayoutParams(-1, dp(20)));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, new LayoutParams(-2, -2));
        FrameLayout rail = new FrameLayout(context);
        rail.setClipChildren(false);
        row.addView(rail, new LayoutParams(dp(46), dp(100)));

        slider = new SeekBar(context);
        slider.setRotation(-90f);
        slider.setProgressTintList(ColorStateList.valueOf(CaptureUi.accent(context)));
        slider.setThumbTintList(ColorStateList.valueOf(CaptureUi.accent(context)));
        rail.addView(slider, new FrameLayout.LayoutParams(dp(100), dp(46), Gravity.CENTER));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean user) {
                int index = lowerIndex + progress;
                showValue(index);
                if (user && camera != null && !locked && !lockPending) {
                    latestExposure = camera.getCameraControl().setExposureCompensationIndex(index);
                    latestExposure.addListener(exposureChanged, ContextCompat.getMainExecutor(context));
                }
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                removeCallbacks(dismiss);
            }

            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                dismissLater();
            }
        });

        lock = new ImageButton(context);
        lock.setPadding(dp(12), dp(12), dp(12), dp(12));
        lock.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        lock.setBackgroundColor(Color.TRANSPARENT);
        lock.setOnClickListener(view -> toggleLock());
        row.addView(lock, new LayoutParams(dp(48), dp(48)));
    }

    boolean isLocked() {
        return locked || lockPending;
    }

    void showAt(Camera active, float x, float y) {
        var info = active.getCameraInfo();
        var exposure = info.getExposureState();
        var interop = Camera2CameraControl.from(active.getCameraControl());
        Integer aeMode = interop.getCaptureRequestOptions().getCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE);
        if (!exposure.isExposureCompensationSupported()
                || Integer.valueOf(CaptureRequest.CONTROL_AE_MODE_OFF).equals(aeMode)) {
            hide();
            return;
        }
        if (active != camera) {
            reset();
            camera = active;
        }
        var details = Camera2CameraInfo.from(info);
        canLock = Boolean.TRUE.equals(details.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE));
        var range = exposure.getExposureCompensationRange();
        lowerIndex = range.getLower();
        step = exposure.getExposureCompensationStep().floatValue();
        slider.setMax(range.getUpper() - lowerIndex);
        slider.setProgress(range.clamp(exposure.getExposureCompensationIndex()) - lowerIndex);
        showValue(lowerIndex + slider.getProgress());
        updateLock();
        position(x, y);
        setVisibility(VISIBLE);
        dismissLater();
    }

    private void position(float x, float y) {
        if (!(getParent() instanceof ViewGroup parent)) return;
        int width = dp(94), height = dp(127), gap = dp(35);
        float left = x + gap + width <= parent.getWidth() ? x + gap : x - gap - width;
        setTranslationX(Math.max(0, Math.min(parent.getWidth() - width, left)));
        setTranslationY(Math.max(0, Math.min(parent.getHeight() - height, y - height / 2f)));
    }

    private void toggleLock() {
        Camera active = camera;
        if (active == null || !canLock || lockPending) return;
        boolean target = !locked;
        lockPending = true;
        removeCallbacks(dismiss);
        updateLock();
        var pending = latestExposure;
        if (target && pending != null) {
            pending.addListener(() -> {
                if (active != camera) return;
                try {
                    pending.get();
                    requestLock(active, true);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    finishLock(false, "No se pudo ajustar la exposición");
                } catch (ExecutionException | CancellationException error) {
                    finishLock(false, "No se pudo ajustar la exposición");
                }
            }, ContextCompat.getMainExecutor(getContext()));
        } else {
            requestLock(active, target);
        }
    }

    private void requestLock(Camera active, boolean target) {
        var request = new CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, target).build();
        var applied = Camera2CameraControl.from(active.getCameraControl()).addCaptureRequestOptions(request);
        applied.addListener(() -> {
            if (active != camera) return;
            try {
                applied.get();
                locked = target;
                finishLock(true, "");
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                finishLock(false, "No se pudo cambiar el bloqueo de exposición");
            } catch (ExecutionException | CancellationException error) {
                finishLock(false, "No se pudo cambiar el bloqueo de exposición");
            }
        }, ContextCompat.getMainExecutor(getContext()));
    }

    private void finishLock(boolean success, String message) {
        lockPending = false;
        updateLock();
        dismissLater();
        if (!success && isShown()) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }

    private void updateLock() {
        lock.setImageResource(locked ? R.drawable.exposure_lock : R.drawable.exposure_unlock);
        lock.setImageTintList(ColorStateList.valueOf(locked ? CaptureUi.accent(getContext()) : CaptureUi.text(getContext())));
        lock.setContentDescription(!canLock ? "El lente no permite bloquear la exposición"
                : locked ? "Desbloquear exposición" : "Bloquear exposición");
        lock.setEnabled(canLock && !lockPending);
        lock.setAlpha(lock.isEnabled() ? 1f : 0.4f);
        slider.setEnabled(!locked && !lockPending);
    }

    private void showValue(int index) {
        String label = String.format(java.util.Locale.getDefault(), "%+.1f EV", index * step);
        value.setText(label);
        slider.setContentDescription("Compensación de exposición · " + label);
    }

    void hide() {
        removeCallbacks(dismiss);
        setVisibility(GONE);
    }

    void reset() {
        hide();
        camera = null;
        latestExposure = null;
        locked = false;
        lockPending = false;
    }

    private void dismissLater() {
        removeCallbacks(dismiss);
        if (!locked && !lockPending && isShown()) postDelayed(dismiss, 5000);
    }

    private int dp(int value) {
        return CaptureUi.dp(getContext(), value);
    }
}
