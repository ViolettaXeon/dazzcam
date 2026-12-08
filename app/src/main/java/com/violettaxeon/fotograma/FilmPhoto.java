package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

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
            applyFilter(photo, filter);
            if (contrast != 0f) applyContrast(photo, contrast);
            if (filter == CaptureFilter.OLD_VHS) VhsPhoto.finish(photo, source);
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

    static void applyFilter(Bitmap photo, CaptureFilter filter) {
        if (filter.look != null) filter.look.apply(photo);
        else if (filter != CaptureFilter.ORIGINAL) PhotoRecipe.apply(photo, filter.recipe);
        if (filter == CaptureFilter.MIAMI_RETRO) MiamiColor.apply(photo);
    }

    static Bitmap readUpright(File source, int maxEdge) throws IOException {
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

    private static float luminance(int pixel) {
        return ((pixel >>> 16 & 255) * 0.2126f + (pixel >>> 8 & 255) * 0.7152f
                + (pixel & 255) * 0.0722f) / 255f;
    }

    private static int channel(float value) {
        return Math.round(255f * Math.max(0f, Math.min(1f, value)));
    }

}
