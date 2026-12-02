package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

final class Panorama {
    private Panorama() {}

    static void stitch(List<File> images, File destination, CaptureFilter filter) throws IOException {
        Bitmap[] photos = new Bitmap[images.size()];
        Bitmap result = null;
        try {
            int[] x = new int[photos.length], y = new int[photos.length];
            int left = 0, top = 0, right = 0, bottom = Integer.MAX_VALUE;
            for (int i = 0; i < photos.length; i++) {
                photos[i] = BitmapFactory.decodeFile(images.get(i).getAbsolutePath());
                if (photos[i] == null) throw new IOException("No se pudo leer una toma");
                if (i > 0) {
                    int[] offset = match(photos[i - 1], photos[i]);
                    x[i] = x[i - 1] + offset[0];
                    y[i] = y[i - 1] + offset[1];
                }
                top = Math.max(top, y[i]);
                bottom = Math.min(bottom, y[i] + photos[i].getHeight());
                right = x[i] + photos[i].getWidth();
            }
            if (bottom - top < photos[0].getHeight() / 2 || right <= left) {
                throw new IOException("Alineación panorámica insuficiente");
            }
            result = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int i = 0; i < photos.length; i++) {
                int start = i == 0 ? 0 : seam(x[i - 1] + photos[i - 1].getWidth(), x[i]);
                int end = i == photos.length - 1 ? right : seam(x[i] + photos[i].getWidth(), x[i + 1]);
                Rect source = new Rect(start - x[i], top - y[i], end - x[i], bottom - y[i]);
                canvas.drawBitmap(photos[i], source, new Rect(start, 0, end, bottom - top), paint);
            }
            Bitmap filtered = FilmPhoto.applyFilter(result, filter);
            if (filtered != result) {
                result.recycle();
                result = filtered;
            }
            try (var stream = new FileOutputStream(destination)) {
                if (!result.compress(Bitmap.CompressFormat.JPEG, 94, stream)) {
                    throw new IOException("No se pudo guardar la panorámica");
                }
            }
        } finally {
            if (result != null) result.recycle();
            for (Bitmap photo : photos) if (photo != null) photo.recycle();
        }
    }

    private static int seam(int rightEdge, int nextLeft) {
        return (rightEdge + nextLeft) / 2;
    }

    // Search a modest vertical offset and a horizontal overlap using downsampled luminance.
    private static int[] match(Bitmap first, Bitmap second) throws IOException {
        int w = Math.min(first.getWidth(), second.getWidth());
        int h = Math.min(first.getHeight(), second.getHeight());
        int step = Math.max(1, w / 100), columns = w / step, rows = h / step;
        if (columns < 20 || rows < 20
                || Math.abs(first.getWidth() - second.getWidth()) > step
                || Math.abs(first.getHeight() - second.getHeight()) > step) {
            throw new IOException("Conserva la orientación durante la panorámica");
        }
        int[][] a = luminance(first, columns, rows, step), b = luminance(second, columns, rows, step);
        double best = Double.POSITIVE_INFINITY;
        int bestX = columns * 2 / 3, bestY = 0;
        int dyLimit = Math.max(1, rows / 12);
        for (int dx = columns / 3; dx <= columns * 4 / 5; dx++) {
            for (int dy = -dyLimit; dy <= dyLimit; dy++) {
                long error = 0;
                int count = 0;
                for (int y = Math.max(0, dy) + 1; y < Math.min(rows, rows + dy) - 1; y += 2) {
                    for (int x = dx + 1; x < columns - 1; x += 2) {
                        int gradientA = a[y][x + 1] - a[y][x - 1];
                        int gradientB = b[y - dy][x - dx + 1] - b[y - dy][x - dx - 1];
                        error += Math.abs(a[y][x] - b[y - dy][x - dx])
                                + Math.abs(gradientA - gradientB);
                        count++;
                    }
                }
                double score = error / (double) count + 0.025 * Math.abs(dx - columns * 2 / 3);
                if (score < best) {
                    best = score;
                    bestX = dx;
                    bestY = dy;
                }
            }
        }
        if (best > 58) throw new IOException("No se encontró suficiente solapamiento");
        return new int[]{bestX * step, bestY * step};
    }

    private static int[][] luminance(Bitmap bitmap, int columns, int rows, int step) {
        int[][] values = new int[rows][columns];
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < columns; x++) {
                int pixel = bitmap.getPixel(x * step, y * step);
                values[y][x] = ((pixel >>> 16 & 255) * 54 + (pixel >>> 8 & 255) * 183
                        + (pixel & 255) * 19) >> 8;
            }
        }
        return values;
    }
}
