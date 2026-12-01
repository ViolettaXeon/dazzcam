package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Original camera illustrations drawn at the size of the filter cards. */
final class FilterCameraArt extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final FilmPhoto.Filter filter;

    FilterCameraArt(Context context, FilmPhoto.Filter filter) {
        super(context);
        this.filter = filter;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth() / 144f, getHeight() / 88f);
        if (scale <= 0) {
            return;
        }
        int saved = canvas.save();
        canvas.translate((getWidth() - 144f * scale) / 2f, (getHeight() - 88f * scale) / 2f);
        canvas.scale(scale, scale);
        paint.setColor(0x60080b0d);
        canvas.drawOval(16, 72, 128, 81, paint);
        switch (filter) {
            case ORIGINAL -> drawPhone(canvas);
            case FILM -> drawFilmCamera(canvas);
            case MONO -> drawCompact(canvas, false);
            case COOL -> drawCompact(canvas, true);
            case LOW_EXPOSURE -> drawLowExposureCamera(canvas);
        }
        canvas.restoreToCount(saved);
    }

    private void drawPhone(Canvas canvas) {
        gradient(canvas, 47, 7, 97, 77, 12, 0xffd0d9d7, 0xff444d51);
        gradient(canvas, 50, 9, 95, 74, 10, 0xff566567, 0xff20292b);
        rounded(canvas, 55, 14, 78, 44, 7, 0xff819292);
        lens(canvas, 62.5f, 22.5f, 5.5f, 0xff648591);
        lens(canvas, 70.5f, 35, 5.5f, 0xff648591);
        circle(canvas, 71.5f, 21, 2f, 0xfffaf2cf);
        rounded(canvas, 65, 65, 80, 67, 1, 0xff899697);
    }

    private void drawFilmCamera(Canvas canvas) {
        circle(canvas, 54, 27, 15, 0xff746757);
        circle(canvas, 78, 23, 14, 0xff9b8b72);
        circle(canvas, 54, 27, 10, 0xff332d2a);
        circle(canvas, 78, 23, 9, 0xff42382d);
        gradient(canvas, 35, 29, 101, 69, 10, 0xffaa9271, 0xff44362f);
        rounded(canvas, 38, 38, 96, 59, 4, 0xff343138);
        rounded(canvas, 94, 35, 116, 61, 6, 0xff343539);
        gradient(canvas, 107, 33, 123, 63, 5, 0xff746b63, 0xff1c1a1d);
        rounded(canvas, 60, 66, 79, 78, 5, 0xff615344);
        rounded(canvas, 46, 44, 71, 50, 2, 0xffd5ad73);
        circle(canvas, 83, 48, 3.5f, 0xffec9469);
    }

    private void drawLowExposureCamera(Canvas canvas) {
        gradient(canvas, 21, 23, 123, 73, 10, 0xff736153, 0xff252024);
        rounded(canvas, 26, 36, 118, 68, 6, 0xff30292a);
        rounded(canvas, 37, 19, 54, 25, 3, 0xffab8e76);
        rounded(canvas, 92, 28, 110, 35, 2, 0xffb58d63);
        lens(canvas, 69, 52, 21, 0xffc59a64);
        circle(canvas, 105, 46, 2.5f, 0xffe6ac73);
    }

    private void drawCompact(Canvas canvas, boolean cool) {
        gradient(canvas, 21, 22, 123, 73, 10,
                cool ? 0xff9ccbd0 : 0xffbdc5c6, cool ? 0xff27575e : 0xff3b4449);
        rounded(canvas, 26, 36, 118, 68, 6, cool ? 0xff315c65 : 0xff2c3339);
        rounded(canvas, 30, 39, 48, 63, 4, cool ? 0xff5d8991 : 0xff444d55);
        rounded(canvas, 35, 18, 51, 24, 3, 0xff727d82);
        rounded(canvas, 91, 27, 109, 35, 2, cool ? 0xffbfe4e4 : 0xffe0e2d9);
        rounded(canvas, 111, 27, 116, 35, 2, 0xff253239);
        lens(canvas, 75, 53, 21, cool ? 0xff629cb9 : 0xff777e91);
    }

    private void lens(Canvas canvas, float x, float y, float radius, int reflectedColor) {
        circle(canvas, x, y, radius, 0xff141d23);
        circle(canvas, x, y, radius * 0.83f, 0xff728288);
        circle(canvas, x, y, radius * 0.71f, 0xff1c252e);
        paint.setShader(new RadialGradient(x - radius * 0.18f, y - radius * 0.24f,
                radius * 0.68f, reflectedColor, 0xff0b141c, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, radius * 0.55f, paint);
        paint.setShader(null);
        circle(canvas, x - radius * 0.22f, y - radius * 0.23f, radius * 0.12f, 0xabcde5ed);
    }

    private void gradient(Canvas canvas, float left, float top, float right, float bottom,
                          float radius, int light, int dark) {
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(left, top, right, bottom, light, dark, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        paint.setShader(null);
    }

    private void rounded(Canvas canvas, float left, float top, float right, float bottom,
                         float radius, int color) {
        paint.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
    }

    private void circle(Canvas canvas, float x, float y, float radius, int color) {
        paint.setColor(color);
        canvas.drawCircle(x, y, radius, paint);
    }
}
