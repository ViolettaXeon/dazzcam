package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Random;

final class VhsPhoto {
    private static final DateTimeFormatter EXIF_TIME =
            DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss", Locale.ROOT);
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd/MM/uuuu  HH:mm", Locale.ROOT);

    private VhsPhoto() {}

    static void finish(Bitmap photo, File source) throws IOException {
        int width = photo.getWidth(), height = photo.getHeight();
        int shortEdge = Math.min(width, height);
        var random = new Random();
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            photo.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                int grain = random.nextInt(13) - 6;
                row[x] = (pixel & 0xff000000)
                        | (channel((pixel >>> 16 & 255) + grain) << 16)
                        | (channel((pixel >>> 8 & 255) + grain) << 8)
                        | channel((pixel & 255) + grain);
            }
            photo.setPixels(row, 0, width, 0, y, width, 1);
        }

        String stamp = STAMP.format(captureTime(source));
        var paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        paint.setTextSize(shortEdge * .035f);
        float margin = shortEdge * .045f;
        float baseline = height - margin - paint.descent();
        var canvas = new Canvas(photo);
        paint.setColor(0xc4000000);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(paint.getTextSize() * .10f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawText(stamp, margin, baseline, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xfff8edde);
        canvas.drawText(stamp, margin, baseline, paint);
    }

    private static LocalDateTime captureTime(File source) throws IOException {
        String original = new ExifInterface(source).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
        if (original != null) {
            try {
                return LocalDateTime.parse(original, EXIF_TIME);
            } catch (DateTimeParseException ignored) {
                // Use the source capture file time when EXIF is malformed or missing.
            }
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(source.lastModified()), ZoneId.systemDefault());
    }

    private static int channel(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
