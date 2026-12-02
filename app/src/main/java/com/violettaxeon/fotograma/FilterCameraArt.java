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
    private final CaptureFilter filter;

    FilterCameraArt(Context context, CaptureFilter filter) {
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
            case CCD_R -> drawRetroBody(canvas, 0xffded9ce, 0xff686460, 0xffaa4054, 0xff849aaf);
            case CLASSIC_U -> drawRetroBody(canvas, 0xff7a847e, 0xff263532, 0xffc9773b, 0xff98aa80);
            case INST_C -> drawInstantCamera(canvas);
            case CPM35 -> drawRetroBody(canvas, 0xffc3b29c, 0xff605545, 0xff475e64, 0xff74869f);
            case HOGA -> drawRetroBody(canvas, 0xffd2c2ae, 0xff9c463e, 0xffd68655, 0xff6e8693);
            case DQS -> drawRetroBody(canvas, 0xffdeb28c, 0xff694f48, 0xffcf6860, 0xffcba78e);
            case GRF -> drawRetroBody(canvas, 0xff686575, 0xff34313c, 0xffb79a9f, 0xff998ba4);
            case D_SLIDE -> drawFilmCard(canvas, 0xffdbcbb7, 0xff93574a, false);
            case FXN_R -> drawRetroBody(canvas, 0xffd4bc88, 0xff615842, 0xffb3ab62, 0xffa29564);
            case S_CLASSIC -> drawRetroBody(canvas, 0xffb4a887, 0xff403b30, 0xffcfb68c, 0xff9e826b);
            case S_67 -> drawRetroBody(canvas, 0xffada577, 0xff525037, 0xffe1c530, 0xff84aca9);
            case FILM_135NE -> drawFilmCard(canvas, 0xff343237, 0xffad804c, true);
            case FQS_R -> drawRetroBody(canvas, 0xffb4c79f, 0xff355f43, 0xffe0be64, 0xff80ab9d);
            case CT2F -> drawRetroBody(canvas, 0xffb0c0ba, 0xff4f6a62, 0xffb9e3bc, 0xff719e92);
            case D_CLASSIC -> drawRetroBody(canvas, 0xff8eaa90, 0xff414e43, 0xffdd9c6e, 0xff9cbc8d);
            case GRD_R -> drawRetroBody(canvas, 0xff879ec2, 0xff354964, 0xff9dbfe5, 0xff90a5db);
            case D_FUNS -> drawRetroBody(canvas, 0xff9bb8d8, 0xff534378, 0xffe5a397, 0xff9c86ca);
            case D_HALF -> drawFilmCard(canvas, 0xff686a78, 0xff95a1c7, false);
            case NT16 -> drawRetroBody(canvas, 0xffa9afb8, 0xff474e68, 0xff7ea4c3, 0xff727fbd);
            case IR -> drawRetroBody(canvas, 0xffe49dad, 0xff742f56, 0xfff1b67d, 0xffbb85aa);
            case D3D -> drawRetroBody(canvas, 0xffe0a87f, 0xff43405d, 0xff79cac5, 0xffcb7891);
            case GOLF -> drawFilmCard(canvas, 0xff435d54, 0xff8ccabd, true);
            case INST_SQC -> drawFilmCard(canvas, 0xffefdbc4, 0xffac6679, false);
            case VHS -> drawCamcorder(canvas, 0xff75828f, 0xff3e5572);
            case EIGHT_MM -> drawCamcorder(canvas, 0xffaa8845, 0xffe1ad51);
            case SLIDE_P -> drawCamcorder(canvas, 0xffb19b86, 0xffd47864);
            case V_FUNS -> drawCamcorder(canvas, 0xff875677, 0xffe98176);
            case V_CLASSIC -> drawCamcorder(canvas, 0xff8b8275, 0xffaab4a2);
        }
        canvas.restoreToCount(saved);
    }

    private void drawFilmCard(Canvas canvas, int paper, int tint, boolean perforated) {
        gradient(canvas, 34, 13, 110, 74, 6, paper, 0xff3e3a40);
        gradient(canvas, 43, 22, 101, 60, 3, tint, 0xff272133);
        circle(canvas, 83, 33, 6, 0xffeec7a0);
        rounded(canvas, 49, 47, 93, 52, 2, tint);
        if (perforated) {
            for (int i = 0; i < 4; i++) {
                rounded(canvas, 36, 21 + i * 12, 41, 27 + i * 12, 1, 0xffb2a694);
                rounded(canvas, 103, 21 + i * 12, 108, 27 + i * 12, 1, 0xffb2a694);
            }
        }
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

    private void drawCamcorder(Canvas canvas, int shell, int accent) {
        rounded(canvas, 32, 16, 74, 32, 6, 0xff263137);
        gradient(canvas, 25, 28, 103, 72, 10, shell, 0xff243034);
        rounded(canvas, 32, 35, 69, 59, 4, 0xff243034);
        rounded(canvas, 37, 40, 64, 44, 2, accent);
        rounded(canvas, 95, 38, 115, 63, 5, 0xff37454c);
        lens(canvas, 109, 50, 13, accent);
        circle(canvas, 79, 39, 3, 0xffed9978);
    }

    private void drawRetroBody(Canvas canvas, int top, int base, int accent, int lensTint) {
        rounded(canvas, 31, 18, 48, 26, 3, top);
        gradient(canvas, 20, 23, 124, 73, 11, top, base);
        rounded(canvas, 24, 39, 119, 69, 6, base);
        rounded(canvas, 30, 43, 48, 60, 4, accent);
        rounded(canvas, 96, 29, 113, 36, 2, 0xffeae3d4);
        lens(canvas, 76, 51, 20, lensTint);
    }

    private void drawInstantCamera(Canvas canvas) {
        gradient(canvas, 33, 14, 111, 75, 16, 0xfffff7e7, 0xffae9f8b);
        rounded(canvas, 38, 40, 106, 68, 7, 0xffddd0bb);
        rounded(canvas, 84, 23, 100, 33, 3, 0xff414751);
        circle(canvas, 49, 34, 5, 0xffbf725a);
        lens(canvas, 73, 48, 18, 0xff967786);
        rounded(canvas, 50, 68, 94, 71, 2, 0xff706356);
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
