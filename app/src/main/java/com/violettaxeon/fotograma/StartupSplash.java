package com.violettaxeon.fotograma;

import android.animation.ValueAnimator;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.activity.ComponentActivity;
import androidx.camera.view.PreviewView;
import androidx.lifecycle.Observer;

final class StartupSplash extends FrameLayout {
    private static final long INTRO_MS = 530;
    private static final long CAMERA_TIMEOUT_MS = 1700;
    private final ComponentActivity activity;
    private final Runnable onFinished;
    private final PreviewView camera;
    private final Observer<PreviewView.StreamState> cameraState = state -> {
        if (state == PreviewView.StreamState.STREAMING) markReady();
    };
    private final Runnable timeout = this::markReady;
    private boolean introFinished;
    private boolean ready;
    private boolean exiting;

    static void show(ComponentActivity activity, PreviewView camera, Runnable onFinished) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            onFinished.run();
            return;
        }
        var splash = new StartupSplash(activity, camera, onFinished);
        activity.addContentView(splash, new ViewGroup.LayoutParams(-1, -1));
        if (camera != null) camera.getPreviewStreamState().observe(activity, splash.cameraState);
        if (camera != null) splash.postDelayed(splash.timeout, CAMERA_TIMEOUT_MS);
    }

    private StartupSplash(ComponentActivity activity, PreviewView camera, Runnable onFinished) {
        super(activity);
        this.activity = activity;
        this.camera = camera;
        ready = camera == null;
        this.onFinished = onFinished;
        setBackgroundColor(Color.BLACK);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        var disk = new FrameLayout(activity);
        disk.setBackground(CaptureUi.rounded(activity, activity.getColor(R.color.fotograma_icon_background),
                Color.TRANSPARENT, 100));
        disk.setClipToOutline(true);
        int size = CaptureUi.dp(activity, 152);
        addView(disk, new LayoutParams(size, size, Gravity.CENTER));

        var icon = new ImageView(activity);
        icon.setImageResource(R.drawable.fotograma_icon_art);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        disk.addView(icon, new LayoutParams(-1, -1));
        disk.setScaleX(.92f);
        disk.setScaleY(.92f);
        icon.setAlpha(0f);
        icon.setScaleX(.76f);
        icon.setScaleY(.76f);
        icon.setRotation(-10f);
        var easing = new PathInterpolator(.2f, 0f, .18f, 1f);
        post(() -> {
            disk.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(easing).start();
            icon.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(65)
                    .setDuration(INTRO_MS - 65).setInterpolator(easing)
                    .withEndAction(() -> {
                        introFinished = true;
                        exitIfReady();
                    }).start();
        });
    }

    private void markReady() {
        ready = true;
        exitIfReady();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(timeout);
        if (camera != null) camera.getPreviewStreamState().removeObserver(cameraState);
        super.onDetachedFromWindow();
    }

    private void exitIfReady() {
        if (!introFinished || !ready || exiting || !isAttachedToWindow()) return;
        exiting = true;
        animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (getParent() instanceof ViewGroup parent) parent.removeView(this);
            if (!activity.isFinishing() && !activity.isDestroyed()) onFinished.run();
        }).start();
    }
}
