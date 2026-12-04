package com.violettaxeon.fotograma;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import androidx.activity.ComponentActivity;
import androidx.camera.view.PreviewView;
import androidx.lifecycle.Observer;

final class StartupSplash extends FrameLayout {
    private static final long INTRO_MS = 780;
    private static final long CAMERA_TIMEOUT_MS = 1700;
    private final ComponentActivity activity;
    private final Runnable onFinished;
    private final PreviewView camera;
    private final Observer<PreviewView.StreamState> cameraState = state -> {
        if (state == PreviewView.StreamState.STREAMING) markReady();
    };
    private final Runnable timeout = this::markReady;
    private final ValueAnimator drawing;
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

        var logo = new DrawingLogo(activity);
        int size = CaptureUi.dp(activity, 192);
        addView(logo, new LayoutParams(size, size, Gravity.CENTER));

        drawing = ValueAnimator.ofFloat(0f, 1f);
        drawing.setDuration(INTRO_MS);
        drawing.setInterpolator(new PathInterpolator(.32f, 0f, .32f, 1f));
        drawing.addUpdateListener(animator -> {
            logo.progress = (float) animator.getAnimatedValue();
            logo.invalidate();
        });
        drawing.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                introFinished = true;
                exitIfReady();
            }
        });
        post(drawing::start);
    }

    private static final class DrawingLogo extends View {
        private final Bitmap bitmap;
        private final Paint art = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint mask = new Paint();
        private final Matrix transform = new Matrix();
        private final RectF bounds = new RectF();
        private final LinearGradient leadingEdge = new LinearGradient(0, 0, 1, -1,
                Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        private float progress;

        DrawingLogo(Context context) {
            super(context);
            bitmap = BitmapFactory.decodeResource(getResources(), R.drawable.fotograma_splash_art);
            mask.setShader(leadingEdge);
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (progress == 0f) return;
            float size = getWidth();
            bounds.set(0f, 0f, size, getHeight());
            if (progress == 1f) {
                canvas.drawBitmap(bitmap, null, bounds, art);
                return;
            }
            float edge = size * (.1f + .8f * progress);
            float feather = size * .045f;
            transform.setScale(feather, feather);
            transform.postTranslate(edge, size - edge);
            leadingEdge.setLocalMatrix(transform);
            int layer = canvas.saveLayer(bounds, null);
            canvas.drawBitmap(bitmap, null, bounds, art);
            canvas.drawRect(bounds, mask);
            canvas.restoreToCount(layer);
        }
    }

    private void markReady() {
        ready = true;
        exitIfReady();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(timeout);
        drawing.removeAllListeners();
        drawing.cancel();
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
