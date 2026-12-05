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
        Drawable icon = resource == 0 ? new TextMark(context, symbol, color) : context.getDrawable(resource);
        var background = CaptureUi.rounded(context,
                CaptureUi.withAlpha(active ? CaptureUi.selected(context) : CaptureUi.base(context), 0xdd),
                CaptureUi.withAlpha(active ? CaptureUi.accent(context) : CaptureUi.outline(context), 0xae),
                28);
        var layers = resource == 0 ? centeredLayers(background, icon, size, size)
                : centeredIcon(background, icon, iconSize);
        layers.setBounds(0, 0, size, size);
        return layers;
    }

    static LayerDrawable centeredIcon(Drawable background, Drawable icon, int size) {
        int width = icon.getIntrinsicWidth(), height = icon.getIntrinsicHeight();
        int edge = Math.max(width, height);
        return centeredLayers(background, icon, Math.max(1, size * width / edge),
                Math.max(1, size * height / edge));
    }

    private static LayerDrawable centeredLayers(Drawable background, Drawable icon, int width, int height) {
        var layers = new LayerDrawable(new Drawable[]{background, icon});
        layers.setLayerGravity(1, Gravity.CENTER);
        layers.setLayerSize(1, width, height);
        return layers;
    }

    private static final class TextMark extends Drawable {
        private final String symbol;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        TextMark(Context context, String symbol, int color) {
            this.symbol = symbol;
            paint.setColor(color);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create(context.getResources().getFont(R.font.roboto_flex), 500, false));
        }

        @Override
        public void draw(Canvas canvas) {
            var bounds = getBounds();
            String[] lines = symbol.split("\\n", 2);
            if (lines.length == 2) {
                paint.setTextSize(bounds.height() * 0.25f);
                canvas.drawText(lines[0], bounds.exactCenterX(), bounds.exactCenterY(), paint);
                paint.setTextSize(bounds.height() * 0.19f);
                canvas.drawText(lines[1], bounds.exactCenterX(), bounds.exactCenterY() + bounds.height() * 0.21f, paint);
                return;
            }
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
