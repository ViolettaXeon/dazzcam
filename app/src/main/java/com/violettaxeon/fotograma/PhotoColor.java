package com.violettaxeon.fotograma;

import android.graphics.Bitmap;

record PhotoColor(int kelvin, int tint) {
    static final int MIN_KELVIN = 2500;
    static final int MAX_KELVIN = 9500;
    static final int KELVIN_STEP = 50;
    static final int TINT_LIMIT = 50;
    static final PhotoColor NEUTRAL = new PhotoColor(6500, 0);

    PhotoColor {
        kelvin = Math.max(MIN_KELVIN, Math.min(MAX_KELVIN, kelvin));
        tint = Math.max(-TINT_LIMIT, Math.min(TINT_LIMIT, tint));
    }

    float[] matrix() {
        // This is a creative correction on rendered RGB, centered on a neutral adjustment at 6500 K.
        double warmth = Math.log(kelvin / (double) NEUTRAL.kelvin);
        double magenta = tint / (double) TINT_LIMIT;
        double red = Math.exp(.39 * warmth + .12 * magenta);
        double green = Math.exp(-.22 * magenta);
        double blue = Math.exp(-.60 * warmth + .12 * magenta);
        double brightness = .2126 * red + .7152 * green + .0722 * blue;
        return new float[]{
                (float) (red / brightness), 0, 0, 0, 0,
                0, (float) (green / brightness), 0, 0, 0,
                0, 0, (float) (blue / brightness), 0, 0,
                0, 0, 0, 1, 0
        };
    }

    void apply(Bitmap photo) {
        if (equals(NEUTRAL)) return;
        float[] matrix = matrix();
        int[] red = table(matrix[0]), green = table(matrix[6]), blue = table(matrix[12]);
        int width = photo.getWidth();
        int[] pixels = new int[width];
        for (int y = 0; y < photo.getHeight(); y++) {
            photo.getPixels(pixels, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = pixels[x];
                pixels[x] = (pixel & 0xff000000) | red[pixel >>> 16 & 255] << 16
                        | green[pixel >>> 8 & 255] << 8 | blue[pixel & 255];
            }
            photo.setPixels(pixels, 0, width, 0, y, width, 1);
        }
    }

    private static int[] table(float gain) {
        int[] values = new int[256];
        for (int i = 0; i < values.length; i++) values[i] = Math.min(255, Math.round(i * gain));
        return values;
    }
}
