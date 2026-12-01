package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Random;

final class FilmPhoto {
    private static final int MAX_EDGE = 2400;

    private FilmPhoto() {}

    enum Filter {
        ORIGINAL("Original"), FILM("16 mm"), MONO("Blanco y negro"), COOL("Luz fría");

        final String label;

        Filter(String label) {
            this.label = label;
        }
    }

    static void develop(File source, File destination, Filter filter) throws IOException {
        Bitmap photo = readUpright(source);
        try {
            if (filter != Filter.ORIGINAL) {
                applyEffect(photo, filter, new Random());
            }
            try (OutputStream output = new FileOutputStream(destination)) {
                if (!photo.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                    throw new IOException("JPEG encoding failed");
                }
            }
        } finally {
            photo.recycle();
        }
    }

    private static Bitmap readUpright(File source) throws IOException {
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
        options.inSampleSize = Integer.highestOneBit(Math.max(1, edge / MAX_EDGE));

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
        if (decodedEdge > MAX_EDGE) {
            float scale = MAX_EDGE / (float) decodedEdge;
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

    private static void applyEffect(Bitmap image, Filter filter, Random random) {
        int width = image.getWidth();
        int height = image.getHeight();
        boolean mono = filter == Filter.MONO;
        boolean warm = filter == Filter.FILM;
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

    private static float tone(float value) {
        return 0.80f * value + 0.20f * value * value * (3f - 2f * value);
    }

    private static int channel(float value) {
        return Math.round(255f * Math.max(0f, Math.min(1f, value)));
    }

}
