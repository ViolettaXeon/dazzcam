package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Random;

final class FilmPhoto {
    static final int MAX_EDGE = 2400;

    private FilmPhoto() {}

    static PortraitPhoto.Result develop(File source, File destination, CaptureFilter filter,
                                       float contrast, int maxEdge, boolean enhanceNight,
                                       int backgroundBlur, PhotoColor photoColor) throws IOException {
        Bitmap photo = readUpright(source, maxEdge);
        try {
            if (enhanceNight) NightPhoto.enhance(photo);
            var portrait = backgroundBlur > 0 ? PortraitPhoto.blurBackground(photo, backgroundBlur)
                    : PortraitPhoto.Result.SKIPPED;
            photoColor.apply(photo);
            Bitmap filtered = applyFilter(photo, filter);
            if (filtered != photo) {
                photo.recycle();
                photo = filtered;
            }
            if (contrast != 0f) applyContrast(photo, contrast);
            try (OutputStream output = new FileOutputStream(destination)) {
                if (!photo.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                    throw new IOException("JPEG encoding failed");
                }
            }
            return portrait;
        } finally {
            photo.recycle();
        }
    }

    // The caller owns the input and any replacement returned by a frame effect.
    static Bitmap applyFilter(Bitmap photo, CaptureFilter filter) {
        Random random = new Random();
        switch (filter) {
            case ORIGINAL -> { }
            default -> throw new IllegalArgumentException("Expected a photo filter");
            case FILM, MONO, COOL -> applyEffect(photo, filter, random);
            case LOW_EXPOSURE -> applyLowExposure(photo, random);
            case CCD_R -> applyVintage(photo, new VintageLook(0.28f, 0.002f, 1.18f,
                    1.04f, 0.98f, 1.04f, 0.020f, 0.19f, 0.09f), random);
            case CLASSIC_U -> applyVintage(photo, new VintageLook(0.19f, 0.021f, 1.08f,
                    1.08f, 1.01f, 0.89f, 0.10f, 0.15f, 0f), random);
            case INST_C -> {
                applyVintage(photo, new VintageLook(-0.11f, 0.055f, 0.78f,
                        1.03f, 0.99f, 0.91f, 0.050f, 0.09f, 0f), random);
                return addInstantFrame(photo);
            }
            case HOGA -> applyVintage(photo, new VintageLook(0.23f, 0.020f, 0.92f,
                    1.08f, 0.93f, 0.96f, 0.13f, 0.43f, 0f), random);
            case CPM35 -> applyVintage(photo, new VintageLook(0.09f, 0.026f, 0.88f,
                    0.98f, 1.03f, 1.04f, 0.073f, 0.13f, 0f), random);
            case IR -> applyInfraredLook(photo, random);
            case D3D -> applyColorSeparation(photo);
            case DQS, GRF, D_SLIDE, FXN_R, S_CLASSIC, S_67, FILM_135NE, FQS_R, CT2F,
                    D_CLASSIC, GRD_R, D_FUNS, D_HALF, NT16, GOLF, INST_SQC -> {
                applyVintage(photo, vintageLook(filter), random);
                return applyFilmLayout(photo, filter);
            }
        }
        return photo;
    }

    private static Bitmap readUpright(File source, int maxEdge) throws IOException {
        String path = source.getAbsolutePath();
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        int edge = Math.max(options.outWidth, options.outHeight);
        if (edge <= 0) {
            throw new IOException("Invalid JPEG dimensions");
        }
        options.inJustDecodeBounds = false;
        options.inMutable = true;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inSampleSize = Integer.highestOneBit(Math.max(1, edge / maxEdge));

        ExifInterface exif = new ExifInterface(path);
        Bitmap sourceBitmap = BitmapFactory.decodeFile(path, options);
        if (sourceBitmap == null) {
            throw new IOException("JPEG decoding failed");
        }

        Matrix transform = new Matrix();
        if (exif.isFlipped()) {
            transform.setScale(-1, 1);
        }
        transform.postRotate(exif.getRotationDegrees());
        int decodedEdge = Math.max(sourceBitmap.getWidth(), sourceBitmap.getHeight());
        if (decodedEdge > maxEdge) {
            float scale = maxEdge / (float) decodedEdge;
            transform.postScale(scale, scale);
        }
        Bitmap upright = Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.getWidth(),
                sourceBitmap.getHeight(), transform, true);
        if (upright != sourceBitmap) {
            sourceBitmap.recycle();
        }
        if (!upright.isMutable()) {
            Bitmap mutable = upright.copy(Bitmap.Config.ARGB_8888, true);
            upright.recycle();
            if (mutable == null) {
                throw new IOException("Unable to allocate editable bitmap");
            }
            return mutable;
        }
        return upright;
    }

    private static void applyEffect(Bitmap image, CaptureFilter filter, Random random) {
        int width = image.getWidth();
        int height = image.getHeight();
        boolean mono = filter == CaptureFilter.MONO;
        boolean warm = filter == CaptureFilter.FILM;
        float redGain = warm ? 1.04f : 0.91f;
        float blueGain = warm ? 0.88f : 1.08f;
        int[] row = new int[width];
        boolean leakOnLeft = random.nextBoolean();
        float leakCenter = 0.22f + random.nextFloat() * 0.56f;
        float leakStrength = 0.06f + random.nextFloat() * 0.09f;
        for (int y = 0; y < height; y++) {
            float fy = (y + 0.5f) / height;
            float dy = 2f * fy - 1f;
            float leakY = Math.max(0f, 1f - 1.6f * Math.abs(fy - leakCenter));
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                float red = ((pixel >>> 16) & 255) / 255f;
                float green = ((pixel >>> 8) & 255) / 255f;
                float blue = (pixel & 255) / 255f;
                float luma = red * 0.2126f + green * 0.7152f + blue * 0.0722f;
                float fx = (x + 0.5f) / width;
                float dx = 2f * fx - 1f;
                float vignette = 1f - 0.21f * Math.min(1f, (dx * dx + dy * dy) / 1.7f);
                float edge = 1f - (leakOnLeft ? fx : 1f - fx);
                float leak = (warm ? leakStrength : 0f) * edge * edge * edge * edge * leakY;
                float grain = (random.nextFloat() - random.nextFloat())
                        * (0.10f + 0.04f * (1f - luma));
                float fade = 0.025f + grain;
                if (mono) {
                    int grey = channel(tone(luma) * vignette + fade);
                    row[x] = 0xff000000 | (grey << 16) | (grey << 8) | grey;
                    continue;
                }
                int r = channel(tone(red * 0.86f + luma * 0.14f) * vignette * redGain + fade + leak);
                int g = channel(tone(green * 0.86f + luma * 0.14f) * vignette * 0.97f + fade + leak * 0.42f);
                int b = channel(tone(blue * 0.86f + luma * 0.14f) * vignette * blueGain + fade + leak * 0.09f);
                row[x] = 0xff000000 | (r << 16) | (g << 8) | b;
            }
            image.setPixels(row, 0, width, 0, y, width, 1);
        }
    }

    private record VintageLook(float contrast, float fade, float saturation,
                               float redGain, float greenGain, float blueGain,
                               float grain, float vignette, float flash) {}

    private static VintageLook vintageLook(CaptureFilter filter) {
        return switch (filter) {
            case DQS -> new VintageLook(.22f, .035f, 1.22f, 1.14f, .97f, .91f, .052f, .24f, .06f);
            case GRF -> new VintageLook(.43f, .009f, .54f, 1.12f, 1.00f, .91f, .076f, .18f, 0f);
            case D_SLIDE -> new VintageLook(.33f, .018f, 1.21f, 1.09f, .99f, .94f, .034f, .09f, 0f);
            case FXN_R -> new VintageLook(.18f, .042f, .89f, 1.12f, 1.045f, .85f, .084f, .24f, 0f);
            case S_CLASSIC -> new VintageLook(.30f, .018f, .27f, 1.13f, 1.04f, .82f, .102f, .20f, 0f);
            case S_67 -> new VintageLook(.08f, .029f, .96f, 1.08f, 1.037f, .93f, .045f, .12f, 0f);
            case FILM_135NE -> new VintageLook(.26f, .047f, .92f, 1.105f, 1.015f, .91f, .090f, .21f, 0f);
            case FQS_R -> new VintageLook(.17f, .033f, 1.14f, .92f, 1.11f, .89f, .081f, .29f, .04f);
            case CT2F -> new VintageLook(.16f, .048f, .76f, 1.02f, 1.063f, .96f, .049f, .09f, .03f);
            case D_CLASSIC -> new VintageLook(.32f, .012f, 1.00f, .96f, 1.073f, .93f, .036f, .16f, 0f);
            case GRD_R -> new VintageLook(.40f, .011f, .75f, .87f, 1.017f, 1.15f, .078f, .22f, 0f);
            case D_FUNS -> new VintageLook(.12f, .028f, 1.27f, .96f, 1.018f, 1.08f, .116f, .31f, .14f);
            case D_HALF -> new VintageLook(.07f, .057f, .86f, .94f, 1.024f, 1.07f, .105f, .17f, 0f);
            case NT16 -> new VintageLook(.21f, .034f, .83f, .91f, .985f, 1.17f, .065f, .21f, 0f);
            case GOLF -> new VintageLook(.23f, .032f, .78f, .88f, 1.067f, 1.02f, .075f, .15f, 0f);
            case INST_SQC -> new VintageLook(-.14f, .071f, .79f, 1.06f, .96f, 1.02f, .052f, .09f, 0f);
            default -> throw new IllegalArgumentException("Expected a vintage photo preset");
        };
    }

    private static Bitmap applyFilmLayout(Bitmap photo, CaptureFilter filter) {
        int width = photo.getWidth(), height = photo.getHeight();
        RectF viewport = switch (filter) {
            case D_SLIDE -> new RectF(.09f, .12f, .91f, .88f);
            case FILM_135NE -> new RectF(.115f, .04f, .885f, .96f);
            case D_HALF -> new RectF(.19f, .06f, .81f, .94f);
            case INST_SQC -> {
                float side = .83f * Math.min(width, height);
                float left = (width - side) / (2f * width), top = (height - side) / (3f * height);
                yield new RectF(left, top, left + side / width, top + side / height);
            }
            case GOLF -> new RectF(.035f, .035f, .49f, .49f);
            default -> null;
        };
        if (viewport == null) return photo;
        Bitmap framed = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(framed);
        canvas.drawColor(switch (filter) {
            case D_SLIDE -> 0xffe7dac2;
            case INST_SQC -> 0xfff5ebdf;
            case GOLF -> 0xff182822;
            default -> 0xff23201c;
        });
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        drawFilmWindow(canvas, photo, viewport, paint);
        if (filter == CaptureFilter.GOLF) {
            viewport.offset(.475f, 0f);
            drawFilmWindow(canvas, photo, viewport, paint);
            viewport.offset(0f, .475f);
            drawFilmWindow(canvas, photo, viewport, paint);
            viewport.offset(-.475f, 0f);
            drawFilmWindow(canvas, photo, viewport, paint);
        } else if (filter == CaptureFilter.FILM_135NE) {
            paint.setColor(0xff9a8064);
            for (int i = 0; i < 8; i++) {
                float y = height * (.055f + i * .119f);
                canvas.drawRoundRect(width * .031f, y, width * .077f, y + height * .041f,
                        width * .008f, width * .008f, paint);
                canvas.drawRoundRect(width * .923f, y, width * .969f, y + height * .041f,
                        width * .008f, width * .008f, paint);
            }
        }
        return framed;
    }

    private static void drawFilmWindow(Canvas canvas, Bitmap photo, RectF normalized, Paint paint) {
        int width = photo.getWidth(), height = photo.getHeight();
        RectF target = new RectF(normalized.left * width, normalized.top * height,
                normalized.right * width, normalized.bottom * height);
        float targetRatio = target.width() / target.height();
        int cropWidth = Math.max(1, Math.min(width, Math.round(height * targetRatio)));
        int cropHeight = Math.max(1, Math.min(height, Math.round(width / targetRatio)));
        int left = (width - cropWidth) / 2, top = (height - cropHeight) / 2;
        canvas.drawBitmap(photo, new android.graphics.Rect(left, top, left + cropWidth, top + cropHeight),
                target, paint);
    }

    private static void applyInfraredLook(Bitmap image, Random random) {
        int width = image.getWidth();
        int[] row = new int[width];
        for (int y = 0; y < image.getHeight(); y++) {
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                float red = (pixel >>> 16 & 255) / 255f;
                float green = (pixel >>> 8 & 255) / 255f;
                float blue = (pixel & 255) / 255f;
                float foliage = Math.max(0f, green - .60f * red - .40f * blue);
                float grain = (random.nextFloat() - random.nextFloat()) * .038f;
                int r = channel(.67f * red + .28f * green + .78f * foliage + grain);
                int g = channel(.45f * red + .38f * green + .16f * blue - .40f * foliage + grain);
                int b = channel(.20f * green + .78f * blue + .44f * foliage + grain);
                row[x] = 0xff000000 | r << 16 | g << 8 | b;
            }
            image.setPixels(row, 0, width, 0, y, width, 1);
        }
    }

    private static void applyColorSeparation(Bitmap image) {
        int width = image.getWidth();
        int shift = Math.max(1, width / 185);
        int[] source = new int[width], output = new int[width];
        for (int y = 0; y < image.getHeight(); y++) {
            image.getPixels(source, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int left = source[Math.max(0, x - shift)], right = source[Math.min(width - 1, x + shift)];
                output[x] = 0xff000000 | (left & 0xff0000) | (source[x] & 0xff00) | (right & 0xff);
            }
            image.setPixels(output, 0, width, 0, y, width, 1);
        }
    }

    private static void applyVintage(Bitmap image, VintageLook look, Random random) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            float dy = 2f * (y + 0.5f) / height - 1f;
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                float red = (pixel >>> 16 & 255) / 255f;
                float green = (pixel >>> 8 & 255) / 255f;
                float blue = (pixel & 255) / 255f;
                float luma = luminance(pixel);
                float dx = 2f * (x + 0.5f) / width - 1f;
                float distance = Math.min(1f, (dx * dx + dy * dy) / 1.6f);
                float light = 1f - look.vignette * distance
                        + look.flash * (1f - distance) * (1f - luma);
                float curved = luma + look.contrast * luma * (1f - luma) * (2f * luma - 1f) * 4f;
                float grain = (random.nextFloat() - random.nextFloat()) * look.grain * (1f - 0.5f * luma);
                float base = curved * light * (1f - look.fade) + look.fade + grain;
                float chroma = look.saturation * light;
                int r = channel((base + (red - luma) * chroma) * look.redGain);
                int g = channel((base + (green - luma) * chroma) * look.greenGain);
                int b = channel((base + (blue - luma) * chroma) * look.blueGain);
                row[x] = 0xff000000 | (r << 16) | (g << 8) | b;
            }
            image.setPixels(row, 0, width, 0, y, width, 1);
        }
    }

    private static Bitmap addInstantFrame(Bitmap photo) {
        int width = photo.getWidth();
        int height = photo.getHeight();
        Bitmap framed = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(framed);
        canvas.drawColor(0xfff3eee3);
        float scale = 0.82f;
        float insetX = (1f - scale) * width / 2f;
        float insetY = (1f - scale) * height / 3f;
        RectF window = new RectF(insetX, insetY, insetX + scale * width, insetY + scale * height);
        canvas.drawBitmap(photo, null, window, new Paint(Paint.FILTER_BITMAP_FLAG));
        return framed;
    }

    private static void applyLowExposure(Bitmap image, Random random) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] previous = new int[width];
        int[] current = new int[width];
        int[] next = new int[width];
        int[] output = new int[width];
        image.getPixels(current, 0, width, 0, 0, width, 1);
        System.arraycopy(current, 0, previous, 0, width);
        for (int y = 0; y < height; y++) {
            if (y + 1 < height) {
                image.getPixels(next, 0, width, 0, y + 1, width, 1);
            } else {
                System.arraycopy(current, 0, next, 0, width);
            }
            for (int x = 0; x < width; x++) {
                int pixel = current[x];
                float luma = luminance(pixel);
                float surrounding = 0.25f * (luminance(previous[x]) + luminance(next[x])
                        + luminance(current[Math.max(0, x - 1)])
                        + luminance(current[Math.min(width - 1, x + 1)]));
                float detail = Math.max(-0.024f, Math.min(0.024f, (luma - surrounding) * 0.18f));

                // Keep reflections bright while darkening the low and middle tones.
                float shadowToe = 0.10f * Math.max(0f, 1f - 4f * luma);
                float gain = 0.56f + luma * (0.34f + 0.10f * luma) - shadowToe;
                float saturation = 0.74f + 0.15f * luma;
                // Shared luminance grain keeps the fine texture visible without adding color noise.
                float grainWeight = 0.060f * Math.min(1f, luma * 5f) * (1f - luma);
                float grain = (random.nextFloat() - random.nextFloat()) * grainWeight;
                float base = luma * gain + detail + grain;
                float chroma = saturation * gain;
                int r = channel(base + ((pixel >>> 16 & 255) / 255f - luma) * chroma);
                int g = channel(base + ((pixel >>> 8 & 255) / 255f - luma) * chroma);
                int b = channel(base + ((pixel & 255) / 255f - luma) * chroma);
                output[x] = 0xff000000 | (r << 16) | (g << 8) | b;
            }
            image.setPixels(output, 0, width, 0, y, width, 1);
            int[] recycled = previous;
            previous = current;
            current = next;
            next = recycled;
        }
    }

    private static float luminance(int pixel) {
        return ((pixel >>> 16 & 255) * 0.2126f + (pixel >>> 8 & 255) * 0.7152f
                + (pixel & 255) * 0.0722f) / 255f;
    }

    private static void applyContrast(Bitmap image, float contrast) {
        int width = image.getWidth();
        int[] row = new int[width];
        float gain = 1f + contrast * 0.45f;
        for (int y = 0; y < image.getHeight(); y++) {
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                float offset = (luminance(pixel) - 0.5f) * (gain - 1f);
                int r = channel((pixel >>> 16 & 255) / 255f + offset);
                int g = channel((pixel >>> 8 & 255) / 255f + offset);
                int b = channel((pixel & 255) / 255f + offset);
                row[x] = 0xff000000 | (r << 16) | (g << 8) | b;
            }
            image.setPixels(row, 0, width, 0, y, width, 1);
        }
    }

    private static float tone(float value) {
        return 0.80f * value + 0.20f * value * value * (3f - 2f * value);
    }

    private static int channel(float value) {
        return Math.round(255f * Math.max(0f, Math.min(1f, value)));
    }

}
