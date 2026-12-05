package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.ColorMatrixColorFilter;

enum FilmLook {
    // Warm ivory and gold, with muted olive greens and blue shifted toward pool green.
    PARADISE(new float[]{
            .94f, .13f, -.08f, .026f,
            .08f, .85f,  .08f, .026f,
            .01f, .15f,  .69f, .037f
    }),
    // Cherry reds against petrol blue shadows, with slightly faded blacks.
    LUST_FOR_LIFE(new float[]{
            1.15f, -.07f, -.12f, .025f,
            -.08f,  .94f,  .13f, .032f,
            -.09f,  .14f,  .88f, .043f
    });

    private final float[] channels;

    FilmLook(float[] channels) {
        this.channels = channels;
    }

    ColorMatrixColorFilter colorFilter() {
        return new ColorMatrixColorFilter(new float[]{
                channels[0], channels[1], channels[2], 0, 255 * channels[3],
                channels[4], channels[5], channels[6], 0, 255 * channels[7],
                channels[8], channels[9], channels[10], 0, 255 * channels[11],
                0, 0, 0, 1, 0
        });
    }

    float[] glMatrix() {
        return new float[]{
                channels[0], channels[4], channels[8], 0,
                channels[1], channels[5], channels[9], 0,
                channels[2], channels[6], channels[10], 0,
                channels[3], channels[7], channels[11], 1
        };
    }

    void apply(Bitmap photo) {
        var row = new int[photo.getWidth()];
        for (int y = 0; y < photo.getHeight(); y++) {
            photo.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int x = 0; x < row.length; x++) {
                int pixel = row[x];
                int red = pixel >>> 16 & 255;
                int green = pixel >>> 8 & 255;
                int blue = pixel & 255;
                row[x] = (pixel & 0xff000000) | channel(0, red, green, blue) << 16
                        | channel(4, red, green, blue) << 8 | channel(8, red, green, blue);
            }
            photo.setPixels(row, 0, row.length, 0, y, row.length, 1);
        }
    }

    private int channel(int offset, int red, int green, int blue) {
        int value = Math.round(channels[offset] * red + channels[offset + 1] * green
                + channels[offset + 2] * blue + 255 * channels[offset + 3]);
        return Math.max(0, Math.min(255, value));
    }
}
