package com.violettaxeon.fotograma;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.Window;

import androidx.camera.core.ImageCapture;

final class SelfieFlash extends View implements ImageCapture.ScreenFlash {
    private final Window window;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path frame = new Path();
    private Float previousBrightness;

    SelfieFlash(Window window) {
        super(window.getContext());
        this.window = window;
        paint.setColor(Color.WHITE);
        setVisibility(GONE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setLighting(boolean enabled) {
        if (enabled == (previousBrightness != null)) return;
        var attributes = window.getAttributes();
        if (enabled) {
            previousBrightness = attributes.screenBrightness;
            attributes.screenBrightness = 1f;
        } else {
            attributes.screenBrightness = previousBrightness;
            previousBrightness = null;
        }
        window.setAttributes(attributes);
        setVisibility(enabled ? VISIBLE : GONE);
    }

    @Override public void apply(long expirationTimeMillis, ImageCapture.ScreenFlashListener listener) {
        // The frame is already illuminated while the photographer composes the shot.
        listener.onCompleted();
    }

    @Override public void clear() {
        // Lighting stays on until the user switches it off or leaves the front camera.
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        frame.reset();
        frame.setFillType(Path.FillType.EVEN_ODD);
        frame.addRect(0, 0, width, height, Path.Direction.CW);
        float horizontal = width * .085f, vertical = height * .10f;
        float corner = Math.min(width, height) * .25f;
        frame.addRoundRect(new RectF(horizontal, vertical, width - horizontal, height - vertical),
                corner, corner, Path.Direction.CW);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawPath(frame, paint);
    }
}
