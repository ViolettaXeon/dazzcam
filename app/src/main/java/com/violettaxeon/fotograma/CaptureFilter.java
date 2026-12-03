package com.violettaxeon.fotograma;

enum CaptureFilter {
    ORIGINAL("Original", new FilterRecipe(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    ANGELCORE("Angelcore", new FilterRecipe(-31, 0, -100, 0, -50, -27, 0, 16, 0, 31, 34, 0, 0, 0, -39)),
    VINTAGE("Vintage", new FilterRecipe(-50, 50, -50, -40, -30, 25, -50, 30, 25, -30, 10, 10, 0, 0, 5)),
    WARM_GLOW("Warm Glow", new FilterRecipe(0, 0, 25, -24, -19, 39, -5, 42, -13, 46, 19, 0, 0, 0, 0)),
    NINETIES_VIBES("90’s Vibes", new FilterRecipe(-22, 0, -33, 64, -20, 0, 0, 49, 10, 0, 0, 0, 0, 0, 0)),
    WEBCAM("Webcam", new FilterRecipe(20, 50, 0, -22, 55, 0, 20, 0, 0, -100, -100, 0, 100, 0, -100)),
    LOVE("Love", new FilterRecipe(-33, 65, -48, -5, -3, 16, 0, 0, 0, 16, 0, 0, 0, 0, 0, 14)),
    AESTHETIC("Aesthetic", new FilterRecipe(30, -21, -25, 21, -26, -41, -25, 6, 8, 7, 7, 100, 20, 75, 0)),
    COTTAGE_CORE("Cottage Core", new FilterRecipe(-18, 0, 92, 21, -36, -25, 0, 39, 38, 0, 42, 0, 0, 38, 0)),
    OLD_VHS("Old VHS Camera", new FilterRecipe(0, 0, -100, 0, 0, -50, 0, -31, 18, 29, 18, 100, 0, 0, 0)),
    DAYDREAM("Daydream", new FilterRecipe(-26, 83, -74, 12, 0, 100, -100, 100, 53, 22, 15, 0, 0, 12, 0)),
    SOFT_FILTER("Soft Filter", new FilterRecipe(-15, 100, 100, 0, -36, -26, 0, 30, 33, 26, 100, 0, 0, 0, 0)),
    PASTEL("Pastel", new FilterRecipe(0, 0, -60, 80, -50, 0, 0, 20, 30, 0, 0, 0, 0, 0, 0)),
    SOFT_AESTHETIC("Soft Aesthetic", new FilterRecipe(-15, 100, 100, 0, -36, -26, -30, 30, 33, 26, 100, 0, 0, 0, 0)),
    JAPANCORE("Japancore Aesthetic", new FilterRecipe(0, 0, -100, 35, -28, 22, 0, 9, 0, 0, 0, 28, 0, 0, 0)),
    NOSTALGIC_NIGHTS("Nostalgic Nights", new FilterRecipe(-59, 9, 100, -17, 18, 100, 35, 26, -57, -100, -30, 10, 100, 0, 30)),
    TWILIGHT_RECIPE("Twilight Filter", new FilterRecipe(-100, 100, 100, 0, -70, -87, -20, 0, -38, -100, -60, 0, 0, 0, 100)),

    // These four palette references supply colors rather than adjustment values.
    NEW_MOON("New Moon", new FilterRecipe(-12, 20, -21, 17, 2, 5, 11, 8, -14, 59, -13, 0, 7, 0, 15)),
    ECLIPSE("Eclipse", new FilterRecipe(-14, 8, -17, -14, 27, -11, 26, -51, -10, 6, 14, 0, 25, 0, 28)),
    BREAKING_DAWN_1("Breaking Dawn · Parte 1", new FilterRecipe(9, 22, -20, 26, -14, 15, -7, 16, 11, 76, 18, 0, 4, 0, 7)),
    BREAKING_DAWN_2("Breaking Dawn · Parte 2", new FilterRecipe(-8, 14, -11, -12, 29, 2, 23, 8, 1, 9, 47, 0, 16, 0, 17));

    final String label;
    final FilterRecipe recipe;

    CaptureFilter(String label, FilterRecipe recipe) {
        this.label = label;
        this.recipe = recipe;
    }

    static CaptureFilter fromName(String name) {
        for (CaptureFilter filter : values()) {
            if (filter.name().equals(name)) return filter;
        }
        return ORIGINAL;
    }
}
