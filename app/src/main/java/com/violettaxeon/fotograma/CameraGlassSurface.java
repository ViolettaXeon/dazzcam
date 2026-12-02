package com.violettaxeon.fotograma;

import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;

import androidx.camera.view.PreviewView;

final class CameraGlassSurface extends FrameLayout {
    private final View backdrop;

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

    void conceal() {
        animate().cancel();
        setVisibility(GONE);
    }

    void setLens(float left, float top, float width, float height) {
        if (Build.VERSION.SDK_INT >= 33 && backdrop instanceof LiquidGlassBackdrop glass) {
            glass.setLens(left, top, width, height);
        }
    }
}
