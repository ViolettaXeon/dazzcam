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
                                       int backgroundBlur) throws IOException {
        Bitmap photo = readUpright(source, maxEdge);
        try {
            if (enhanceNight) NightPhoto.enhance(photo);
            var portrait = backgroundBlur > 0 ? PortraitPhoto.blurBackground(photo, backgroundBlur)
                    : PortraitPhoto.Result.SKIPPED;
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
                    Bitmap framed = addInstantFrame(photo);
                    photo.recycle();
                    photo = framed;
                }
                case HOGA -> applyVintage(photo, new VintageLook(0.23f, 0.020f, 0.92f,
                        1.08f, 0.93f, 0.96f, 0.13f, 0.43f, 0f), random);
                case CPM35 -> applyVintage(photo, new VintageLook(0.09f, 0.026f, 0.88f,
                        0.98f, 1.03f, 1.04f, 0.073f, 0.13f, 0f), random);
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
