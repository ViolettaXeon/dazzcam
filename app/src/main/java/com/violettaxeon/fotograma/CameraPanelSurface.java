package com.violettaxeon.fotograma;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

final class CameraPanelSurface extends FrameLayout {
    static final long OPEN_DURATION_MS = 230;
    private View scrollContent;
    private Runnable dismiss;
    private float downX, downY;
    private boolean swipeEligible;

    CameraPanelSurface(Context context, View content, boolean overPreview) {
        super(context);
        setVisibility(GONE);
        setBackground(CaptureUi.materialContainer(context, false, true));
        setClipToOutline(true);
        addView(content, new LayoutParams(-1, overPreview ? -1 : -2));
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

    static android.view.animation.Interpolator revealInterpolator() {
        return new android.view.animation.PathInterpolator(.18f, .7f, .25f, 1f);
    }

    void revealFromBottom() {
        animate().cancel();
        setVisibility(VISIBLE);
        setAlpha(1f);
        setTranslationY(0f);
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        setAlpha(0f);
        setTranslationY(CaptureUi.dp(getContext(), 48));
        animate().alpha(1f).translationY(0).setDuration(OPEN_DURATION_MS)
                .setInterpolator(revealInterpolator()).start();
    }

    void slideAway() {
        slideAway(() -> {});
    }

    void slideAway(Runnable onHidden) {
        if (getVisibility() != VISIBLE || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
            conceal();
            onHidden.run();
            return;
        }
        animate().cancel();
        animate().alpha(0f).translationY(Math.max(getTranslationY(), CaptureUi.dp(getContext(), 48)))
                .setDuration(170).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    conceal();
                    onHidden.run();
                }).start();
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
}
