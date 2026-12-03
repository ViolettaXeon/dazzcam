package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

final class FilterCameraArt extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap swatch;
    private final RectF bounds = new RectF();

    FilterCameraArt(Context context, CaptureFilter filter) {
        super(context);
        int size = 64;
        swatch = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[size * size];
        int[] colors = {0xff496776, 0xff7d8e75, 0xffc38b70, 0xffe3c2a2};
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int color = colors[Math.min(3, (x + y / 2) / 24)];
                float light = .45f + .55f * (1f - y / (float) size);
                pixels[y * size + x] = Color.rgb(Math.round(Color.red(color) * light),
                        Math.round(Color.green(color) * light), Math.round(Color.blue(color) * light));
            }
        }
        swatch.setPixels(pixels, 0, size, 0, 0, size, size);
        FilmPhoto.applyFilter(swatch, filter);
        paint.setShader(new android.graphics.BitmapShader(swatch,
                android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        float size = Math.min(w, h) * .85f;
        bounds.set((w - size) / 2, (h - size) / 2, (w + size) / 2, (h + size) / 2);
        var matrix = new android.graphics.Matrix();
        matrix.setScale(size / swatch.getWidth(), size / swatch.getHeight());
        matrix.postTranslate(bounds.left, bounds.top);
        paint.getShader().setLocalMatrix(matrix);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRoundRect(bounds, 7, 7, paint);
    }
}
