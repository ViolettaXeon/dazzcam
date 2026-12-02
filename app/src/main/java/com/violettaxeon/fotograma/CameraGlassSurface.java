package com.violettaxeon.fotograma;

import android.graphics.Color;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import androidx.camera.view.PreviewView;

final class CameraGlassSurface extends FrameLayout {
    private final View backdrop;
    private View scrollContent;
    private Runnable dismiss;
    private float downX, downY;
    private boolean swipeEligible;

    CameraGlassSurface(PreviewView preview, View content, boolean overPreview) {
        super(preview.getContext());
        setVisibility(GONE);
        setBackground(CaptureUi.rounded(getContext(),
                overPreview && Build.VERSION.SDK_INT < 33 ? CaptureUi.surface(getContext()) : Color.TRANSPARENT,
                Color.TRANSPARENT, 25));
        setClipToOutline(true);
        if (Build.VERSION.SDK_INT >= 33) {
            backdrop = new LiquidGlassBackdrop(getContext(), preview, overPreview);
            // Measure the backdrop after the content so it cannot increase the panel height.
            addView(backdrop, new LayoutParams(0, 0));
        } else {
            backdrop = null;
        }
        addView(content, new LayoutParams(-1, overPreview ? -1 : -2));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        if (backdrop != null) {
            backdrop.measure(MeasureSpec.makeMeasureSpec(getMeasuredWidth(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(getMeasuredHeight(), MeasureSpec.EXACTLY));
        }
    }

    void reveal() {
        if (getVisibility() == VISIBLE) return;
        setVisibility(VISIBLE);
        CaptureUi.enter(this, 12);
    }

    void dismissOnSwipe(View scrollContent, Runnable dismiss) {
        this.scrollContent = scrollContent;
        this.dismiss = dismiss;
    }

    void revealFromBottom() {
        animate().cancel();
        setVisibility(VISIBLE);
        setAlpha(1f);
        setTranslationY(0f);
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        setAlpha(0f);
        setTranslationY(CaptureUi.dp(getContext(), 48));
        animate().alpha(1f).translationY(0).setDuration(230)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    void slideAway() {
        if (getVisibility() != VISIBLE) return;
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            conceal();
            return;
        }
        animate().cancel();
        animate().alpha(0f).translationY(Math.max(getTranslationY(), CaptureUi.dp(getContext(), 48)))
                .setDuration(170).setInterpolator(new DecelerateInterpolator())
                .withEndAction(this::conceal).start();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (dismiss == null) return super.onInterceptTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getRawX();
            downY = event.getRawY();
            swipeEligible = !scrollContent.canScrollVertically(-1);
        }
        if (swipeEligible && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dy = event.getRawY() - downY;
            return dy > ViewConfiguration.get(getContext()).getScaledTouchSlop()
                    && dy > Math.abs(event.getRawX() - downX);
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (dismiss == null || !swipeEligible) return super.onTouchEvent(event);
        float distance = Math.max(0f, event.getRawY() - downY);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE -> {
                animate().cancel();
                setTranslationY(distance);
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swipeEligible = false;
                if (event.getActionMasked() == MotionEvent.ACTION_UP
                        && distance >= CaptureUi.dp(getContext(), 48)) dismiss.run();
                else animate().translationY(0f).setDuration(160)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
        return true;
    }

    void conceal() {
        animate().cancel();
        setVisibility(GONE);
        setTranslationY(0);
        setAlpha(1f);
    }

    void setLens(float left, float top, float width, float height) {
        if (Build.VERSION.SDK_INT >= 33 && backdrop instanceof LiquidGlassBackdrop glass) {
            glass.setLens(left, top, width, height);
        }
    }
}
