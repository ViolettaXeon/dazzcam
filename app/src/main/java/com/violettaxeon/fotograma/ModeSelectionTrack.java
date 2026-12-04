package com.violettaxeon.fotograma;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;

/** The shared selection indicator painted behind the modes in scroll coordinates. */
final class ModeSelectionTrack extends LinearLayout {
    private final GradientDrawable lens;
    private final ValueAnimator movement = new ValueAnimator();
    private final int horizontalInset;
    private final int verticalInset;
    private View selected;
    private View preview;
    private float previewCenter;
    private float center = Float.NaN;
    private float destination = Float.NaN;

    ModeSelectionTrack(Context context) {
        super(context);
        setWillNotDraw(false);
        horizontalInset = CaptureUi.dp(context, 3);
        verticalInset = CaptureUi.dp(context, 3);
        lens = CaptureUi.materialContainer(context, true, false);

        movement.setDuration(220);
        movement.setInterpolator(new android.view.animation.PathInterpolator(.2f, 0f, 0f, 1f));
        movement.addUpdateListener(animation -> {
            center = (Float) animation.getAnimatedValue();
            invalidate();
        });
    }

    static GradientDrawable rail(Context context) {
        return CaptureUi.rounded(context, CaptureUi.surface(context), android.graphics.Color.TRANSPARENT, 24);
    }

    void select(View button) {
        if (selected == button) return;
        selected = button;
        positionLens(true);
    }

    void preview(View button, float viewportCenter) {
        movement.cancel();
        preview = button;
        previewCenter = viewportCenter;
        invalidate();
    }

    void finishPreview() {
        if (preview == null) return;
        center = previewCenter;
        destination = Float.NaN;
        preview = null;
        positionLens(true);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        positionLens(false);
    }

    private void positionLens(boolean animate) {
        if (selected == null || selected.getWidth() == 0) return;
        float next = selected.getLeft() + selected.getWidth() / 2f;
        if (next == destination) return;
        movement.cancel();
        destination = next;
        if (animate && !Float.isNaN(center) && isShown() && ValueAnimator.areAnimatorsEnabled()) {
            movement.setFloatValues(center, next);
            movement.start();
        } else {
            center = next;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        View button = preview != null ? preview : selected;
        float lensCenter = preview != null ? previewCenter : center;
        if (button == null || Float.isNaN(lensCenter)) return;
        int width = button.getWidth() - 2 * horizontalInset;
        int top = button.getTop() + verticalInset;
        int bottom = button.getBottom() - verticalInset;
        if (width <= 0 || top >= bottom) return;
        int left = Math.round(lensCenter - width / 2f);
        lens.setBounds(left, top, left + width, bottom);
        lens.draw(canvas);
    }

    @Override
    protected void onDetachedFromWindow() {
        movement.cancel();
        center = destination;
        super.onDetachedFromWindow();
    }
}
