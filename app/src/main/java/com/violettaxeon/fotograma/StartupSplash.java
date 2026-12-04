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
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

import androidx.activity.ComponentActivity;
import androidx.camera.view.PreviewView;
import androidx.lifecycle.Observer;

final class StartupSplash extends FrameLayout {
    private static final long DRAW_MS = 1180;
    private static final long PULSE_MS = 320;
    private static final long CAMERA_TIMEOUT_MS = 1550;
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
        var configuration = getResources().getConfiguration();
        int available = Math.min(configuration.screenWidthDp, configuration.screenHeightDp);
        int size = CaptureUi.dp(activity, Math.min(272, Math.round(available * .84f)));
        addView(logo, new LayoutParams(size, size, Gravity.CENTER));

        drawing = ValueAnimator.ofFloat(0f, DRAW_MS + PULSE_MS);
        drawing.setDuration(DRAW_MS + PULSE_MS);
        drawing.setInterpolator(new LinearInterpolator());
        drawing.addUpdateListener(animator -> {
            logo.elapsed = (float) animator.getAnimatedValue();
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
        private static final float ART_SIZE = 960f;
        private final Stroke[] strokes;
        private final Paint art = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint mask = new Paint();
        private final Matrix transform = new Matrix();
        private final RectF bounds = new RectF();
        private final LinearGradient leadingEdge = new LinearGradient(0, 0, 0, 1,
                Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        private float elapsed;

        DrawingLogo(Context context) {
            super(context);
            strokes = new Stroke[]{
                    new Stroke(context, R.drawable.splash_stroke_yellow, 286, 180),
                    new Stroke(context, R.drawable.splash_stroke_pink, 179, 263),
                    new Stroke(context, R.drawable.splash_stroke_green, 271, 239),
                    new Stroke(context, R.drawable.splash_stroke_blue, 556, 335),
                    new Stroke(context, R.drawable.splash_stroke_purple, 542, 539),
                    new Stroke(context, R.drawable.splash_stroke_red, 327, 667),
                    new Stroke(context, R.drawable.splash_stroke_white, 203, 247)
            };
            mask.setShader(leadingEdge);
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float drawProgress = Math.min(1f, elapsed / DRAW_MS) * strokes.length;
            float pulse = Math.max(0f, (elapsed - DRAW_MS) / PULSE_MS);
            float beat = (float) Math.sin(Math.PI * pulse);
            float scale = 1f + .065f * beat * beat;
            int saved = canvas.save();
            canvas.scale(scale, scale, getWidth() / 2f, getHeight() / 2f);
            canvas.scale(getWidth() / ART_SIZE, getHeight() / ART_SIZE);
            for (int i = 0; i < strokes.length && i < drawProgress; i++) {
                drawStroke(canvas, strokes[i], Math.min(1f, drawProgress - i));
            }
            canvas.restoreToCount(saved);
        }

        private void drawStroke(Canvas canvas, Stroke stroke, float progress) {
            bounds.set(stroke.x(), stroke.y(), stroke.x() + stroke.art().getWidth(),
                    stroke.y() + stroke.art().getHeight());
            if (progress >= 1f) {
                canvas.drawBitmap(stroke.art(), null, bounds, art);
                return;
            }
            float feather = Math.min(20f, bounds.height() / 5f);
            float eased = progress * progress * (3f - 2f * progress);
            float front = bounds.top - feather + (bounds.height() + feather) * eased;
            transform.setScale(1f, feather);
            transform.postTranslate(0f, front);
            leadingEdge.setLocalMatrix(transform);
            int layer = canvas.saveLayer(bounds, null);
            canvas.drawBitmap(stroke.art(), null, bounds, art);
            canvas.drawRect(bounds, mask);
            canvas.restoreToCount(layer);
        }

        private record Stroke(Bitmap art, int x, int y) {
            Stroke(Context context, int resource, int x, int y) {
                this(BitmapFactory.decodeResource(context.getResources(), resource), x, y);
            }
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
        animate().alpha(0f).setDuration(150).withEndAction(() -> {
            if (getParent() instanceof ViewGroup parent) parent.removeView(this);
            if (!activity.isFinishing() && !activity.isDestroyed()) onFinished.run();
        }).start();
    }
}
