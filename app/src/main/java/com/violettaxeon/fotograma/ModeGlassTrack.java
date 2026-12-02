package com.violettaxeon.fotograma;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;

/** A shared glass selection indicator painted behind the modes in scroll coordinates. */
final class ModeGlassTrack extends LinearLayout {
    private final GradientDrawable lens;
    private final ValueAnimator movement = new ValueAnimator();
    private final int horizontalInset;
    private final int verticalInset;
    private View selected;
    private float center = Float.NaN;
    private float destination = Float.NaN;

    ModeGlassTrack(Context context) {
        super(context);
        setWillNotDraw(false);
        horizontalInset = CaptureUi.dp(context, 3);
        verticalInset = CaptureUi.dp(context, 3);
        int reflection = CaptureUi.text(context);
        int tint = CaptureUi.selected(context);
        lens = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{
                CaptureUi.withAlpha(reflection, 0x73),
                CaptureUi.withAlpha(tint, 0xc2),
                CaptureUi.withAlpha(CaptureUi.raised(context), 0xc9),
                CaptureUi.withAlpha(CaptureUi.accent(context), 0x6a)
        });
        lens.setCornerRadius(CaptureUi.dp(context, 22));
        lens.setStroke(CaptureUi.dp(context, 1), CaptureUi.withAlpha(reflection, 0x96));

        movement.setDuration(220);
        movement.setInterpolator(new DecelerateInterpolator());
        movement.addUpdateListener(animation -> {
            center = (Float) animation.getAnimatedValue();
            invalidate();
        });
    }

    static GradientDrawable rail(Context context) {
        int reflection = CaptureUi.text(context);
        var rail = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                CaptureUi.withAlpha(reflection, 0x4a),
                CaptureUi.withAlpha(CaptureUi.surface(context), 0xac),
                CaptureUi.withAlpha(CaptureUi.base(context), 0xb5),
                CaptureUi.withAlpha(CaptureUi.raised(context), 0xbf)
        });
        rail.setCornerRadius(CaptureUi.dp(context, 22));
        rail.setStroke(CaptureUi.dp(context, 1), CaptureUi.withAlpha(reflection, 0x66));
        return rail;
    }

    void select(View button) {
        if (selected == button) return;
        selected = button;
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
        if (selected == null || Float.isNaN(center)) return;
        int width = selected.getWidth() - 2 * horizontalInset;
        int top = selected.getTop() + verticalInset;
        int bottom = selected.getBottom() - verticalInset;
        if (width <= 0 || top >= bottom) return;
        int left = Math.round(center - width / 2f);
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
