package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;

final class CameraShortcutArt {
    private CameraShortcutArt() {}

    static Drawable badge(Context context, int resource, String symbol, boolean active) {
        int size = CaptureUi.dp(context, 50);
        int iconSize = CaptureUi.dp(context, 27);
        int color = active ? CaptureUi.accent(context) : CaptureUi.text(context);
        Drawable icon = resource == 0 ? new TextMark(symbol, color) : context.getDrawable(resource);
        var layers = new LayerDrawable(new Drawable[]{
                CaptureUi.rounded(context,
                        CaptureUi.withAlpha(active ? CaptureUi.selected(context) : CaptureUi.base(context), 0xdd),
                        CaptureUi.withAlpha(active ? CaptureUi.accent(context) : CaptureUi.outline(context), 0xae),
                        28),
                icon
        });
        layers.setLayerGravity(1, Gravity.CENTER);
        if (resource == 0) {
            layers.setLayerSize(1, size, size);
        } else {
            int width = icon.getIntrinsicWidth(), height = icon.getIntrinsicHeight();
            int edge = Math.max(width, height);
            layers.setLayerSize(1, Math.max(1, iconSize * width / edge),
                    Math.max(1, iconSize * height / edge));
        }
        layers.setBounds(0, 0, size, size);
        return layers;
    }

    private static final class TextMark extends Drawable {
        private final String symbol;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        TextMark(String symbol, int color) {
            this.symbol = symbol;
            paint.setColor(color);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }

        @Override
        public void draw(Canvas canvas) {
            var bounds = getBounds();
            paint.setTextSize(bounds.height() * (symbol.length() > 2 ? 0.29f : 0.42f));
            float baseline = bounds.exactCenterY() - (paint.ascent() + paint.descent()) / 2f;
            canvas.drawText(symbol, bounds.exactCenterX(), baseline, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
