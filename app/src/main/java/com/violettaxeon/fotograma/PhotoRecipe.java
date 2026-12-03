package com.violettaxeon.fotograma;

import android.graphics.Bitmap;

final class PhotoRecipe {
    private PhotoRecipe() {}

    static void apply(Bitmap image, FilterRecipe recipe) {
        int w = image.getWidth(), h = image.getHeight();
        int[] previous = new int[w], current = new int[w], next = new int[w], output = new int[w];
        image.getPixels(previous, 0, w, 0, 0, w, 1);
        System.arraycopy(previous, 0, current, 0, w);
        float detail = recipe.detail() - recipe.smoothing();
        float saturation = recipe.saturationGain(), vibrance = recipe.vibrance() * .007f;
        float redShift = recipe.redShift(), greenShift = recipe.greenShift(), blueShift = recipe.blueShift();
        float vignette = recipe.vignetteStrength(), edgeColor = recipe.vignette() < 0 ? 1f : 0f;
        float[] tones = new float[4097];
        for (int i = 0; i < tones.length; i++) tones[i] = recipe.tone(i / 4096f);
        for (int y = 0; y < h; y++) {
            image.getPixels(next, 0, w, 0, Math.min(h - 1, y + 1), w, 1);
            float dy = 2f * (y + .5f) / h - 1f;
            for (int x = 0; x < w; x++) {
                int pixel = current[x];
                int left = current[Math.max(0, x - 1)], right = current[Math.min(w - 1, x + 1)];
                float r = adjusted(pixel, left, right, previous[x], next[x], 16, detail);
                float g = adjusted(pixel, left, right, previous[x], next[x], 8, detail);
                float b = adjusted(pixel, left, right, previous[x], next[x], 0, detail);
                float luma = .2126f * r + .7152f * g + .0722f * b;
                float toned = tones[Math.round(luma * 4096)];
                float chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                float color = saturation + vibrance * (1 - chroma);
                float dx = 2f * (x + .5f) / w - 1f;
                float edge = FilterRecipe.clamp((dx * dx + dy * dy - .25f) / 1.75f);
                float blend = vignette * edge * edge;
                output[x] = 0xff000000
                        | quantize(toned + (r - luma) * color + redShift, blend, edgeColor) << 16
                        | quantize(toned + (g - luma) * color + greenShift, blend, edgeColor) << 8
                        | quantize(toned + (b - luma) * color + blueShift, blend, edgeColor);
            }
            image.setPixels(output, 0, w, 0, y, w, 1);
            int[] reuse = previous;
            previous = current;
            current = next;
            next = reuse;
        }
    }

    private static float adjusted(int center, int left, int right, int top, int bottom,
                                  int shift, float detail) {
        float source = component(center, shift);
        float average = .25f * (component(left, shift) + component(right, shift)
                + component(top, shift) + component(bottom, shift));
        return FilterRecipe.clamp((source + detail * (source - average)) / 255f);
    }

    private static int component(int pixel, int shift) { return pixel >>> shift & 255; }

    private static int quantize(float value, float blend, float edgeColor) {
        return Math.round(255 * FilterRecipe.clamp(value + (edgeColor - value) * blend));
    }
}
