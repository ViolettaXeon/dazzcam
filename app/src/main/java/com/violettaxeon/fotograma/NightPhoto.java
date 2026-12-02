package com.violettaxeon.fotograma;

import android.graphics.Bitmap;

final class NightPhoto {
    private NightPhoto() {}

    static void enhance(Bitmap photo) {
        int width = photo.getWidth();
        int height = photo.getHeight();
        int[] previous = new int[width];
        int[] row = new int[width];
        int[] next = new int[width];
        int[] output = new int[width];
        int[] tone = shadowCurve();
        photo.getPixels(row, 0, width, 0, 0, width, 1);
        System.arraycopy(row, 0, previous, 0, width);
        for (int y = 0; y < height; y++) {
            if (y + 1 < height) {
                photo.getPixels(next, 0, width, 0, y + 1, width, 1);
            } else {
                System.arraycopy(row, 0, next, 0, width);
            }
            for (int x = 0; x < width; x++) {
                int center = row[x];
                int luma = luminance(center);
                // Use nearby pixels of similar luminance to reduce noise without blurring edges.
                int left = similarPixel(row[Math.max(0, x - 1)], center, luma);
                int right = similarPixel(row[Math.min(width - 1, x + 1)], center, luma);
                int above = similarPixel(previous[x], center, luma);
                int below = similarPixel(next[x], center, luma);
                int red = tone[averageChannel(center, left, right, above, below, 16)];
                int green = tone[averageChannel(center, left, right, above, below, 8)];
                int blue = tone[averageChannel(center, left, right, above, below, 0)];
                output[x] = 0xff000000 | red << 16 | green << 8 | blue;
            }
            photo.setPixels(output, 0, width, 0, y, width, 1);
            int[] available = previous;
            previous = row;
            row = next;
            next = available;
        }
    }

    private static int[] shadowCurve() {
        int[] tone = new int[256];
        for (int value = 0; value < tone.length; value++) {
            float highlightHeadroom = 1f - value / 255f;
            tone[value] = Math.round(value + 0.9f * value * highlightHeadroom * highlightHeadroom);
        }
        return tone;
    }

    private static int luminance(int color) {
        return (54 * (color >>> 16 & 255) + 183 * (color >>> 8 & 255) + 19 * (color & 255)) >> 8;
    }

    private static int similarPixel(int neighbor, int center, int centerLuma) {
        return Math.abs(luminance(neighbor) - centerLuma) <= 14 ? neighbor : center;
    }

    private static int averageChannel(int center, int left, int right, int above, int below, int shift) {
        return (4 * (center >>> shift & 255) + (left >>> shift & 255) + (right >>> shift & 255)
                + (above >>> shift & 255) + (below >>> shift & 255) + 4) / 8;
    }
}
