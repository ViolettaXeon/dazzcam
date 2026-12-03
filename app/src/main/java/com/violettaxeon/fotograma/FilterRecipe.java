package com.violettaxeon.fotograma;

record FilterRecipe(int exposure, int brilliance, int highlights, int shadows, int contrast,
                    int brightness, int blackPoint, int saturation, int vibrance, int warmth,
                    int tint, int sharpness, int definition, int noiseReduction, int vignette,
                    int vivid) {
    FilterRecipe(int exposure, int brilliance, int highlights, int shadows, int contrast,
                 int brightness, int blackPoint, int saturation, int vibrance, int warmth,
                 int tint, int sharpness, int definition, int noiseReduction, int vignette) {
        this(exposure, brilliance, highlights, shadows, contrast, brightness, blackPoint,
                saturation, vibrance, warmth, tint, sharpness, definition, noiseReduction, vignette, 0);
    }

    float exposureGain() { return (float) Math.pow(2, exposure / 65.0); }
    float contrastGain() { return 1 + contrast * .007f + vivid * .002f; }
    float saturationGain() { return 1 + saturation * .008f + vivid * .003f; }
    float detail() { return sharpness * .005f + definition * .004f; }
    float smoothing() { return noiseReduction * .007f; }

    float tone(float luma) {
        float y = clamp(luma * exposureGain());
        float dark = 1 - y;
        float lift = shadows * .0035f * dark * dark * y
                + highlights * .003f * y * y + brilliance * .006f * y * dark;
        return clamp((y + lift - .5f) * contrastGain() + .5f
                + brightness * .0025f - blackPoint * .0016f * dark);
    }

    static float clamp(float x) { return Math.max(0, Math.min(1, x)); }

    float redShift() { return warmth * .0011f + tint * .00035f; }
    float greenShift() { return -tint * .0008f; }
    float blueShift() { return -warmth * .0012f + tint * .0004f; }
    float vignetteStrength() { return Math.abs(vignette) * .0065f; }
}
