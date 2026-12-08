package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.util.Random;

final class MiamiColor {
    // RGB hue centers for Lightroom's red, orange, yellow, green, aqua, blue, purple and magenta.
    private static final int[] HUES = {0, 30, 60, 120, 180, 225, 270, 315, 360};
    private static final int[] HUE_SHIFT = {-10, 8, -31, 13, -15, -21, 18, -18, -10};
    private static final int[] SATURATION = {-22, 39, 16, -33, 10, 37, -21, -16, -22};
    private static final int[] LUMINANCE = {-24, 22, 25, 40, 33, -18, 24, 0, -24};
    private static final float[][] MIX = buildMix();

    private MiamiColor() {}

    private static float[][] buildMix() {
        float[][] mix = new float[360][3];
        int band = 0;
        for (int hue = 0; hue < mix.length; hue++) {
            if (hue == HUES[band + 1]) band++;
            float weight = (hue - HUES[band]) / (float) (HUES[band + 1] - HUES[band]);
            mix[hue][0] = interpolate(HUE_SHIFT, band, weight) * .45f;
            mix[hue][1] = interpolate(SATURATION, band, weight) * .008f;
            mix[hue][2] = interpolate(LUMINANCE, band, weight) * .22f;
        }
        return mix;
    }

    private static float interpolate(int[] values, int band, float weight) {
        return values[band] + (values[band + 1] - values[band]) * weight;
    }

    static void apply(Bitmap image) {
        int width = image.getWidth();
        int[] row = new int[width];
        float[] hsv = new float[3];
        Random grain = new Random();
        for (int y = 0; y < image.getHeight(); y++) {
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                Color.colorToHSV(pixel, hsv);
                float[] mix = MIX[(int) hsv[0] % 360];
                float saturation = hsv[1];
                hsv[0] = (360f + hsv[0] + mix[0]) % 360f;
                hsv[1] = FilterRecipe.clamp(saturation * (1f + mix[1]));
                pixel = Color.HSVToColor(hsv);

                int r = Color.red(pixel), g = Color.green(pixel), b = Color.blue(pixel);
                int noise = grain.nextInt(11) - 5;
                float luma = (.2126f * r + .7152f * g + .0722f * b) / 255f;
                float shadow = 1f - FilterRecipe.clamp(luma * 2.4f);
                float highlight = FilterRecipe.clamp((luma - .32f) * 1.5f);
                float midtone = 1f - shadow - highlight;
                float lift = mix[2] * saturation + noise;
                int red = channel(r + lift + 5f * shadow + 9f * highlight - 2f * midtone);
                int green = channel(g + lift - 3f * shadow + 4f * highlight + 2f * midtone);
                int blue = channel(b + lift + 4f * shadow - 8f * highlight + midtone);
                row[x] = Color.rgb(red, green, blue);
            }
            image.setPixels(row, 0, width, 0, y, width, 1);
        }
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }
}
