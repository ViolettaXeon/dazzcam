package com.violettaxeon.fotograma;

enum CaptureFilter {
    ORIGINAL("Original", 0, new FilterRecipe(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    ANGELCORE("angelcore", R.drawable.filter_icon_angelcore, new FilterRecipe(-31, 0, -100, 0, -50, -27, 0, 16, 0, 31, 34, 0, 0, 0, -39)),
    VINTAGE("vintage", R.drawable.filter_icon_vintage, new FilterRecipe(-50, 50, -50, -40, -30, 25, -50, 30, 25, -30, 10, 10, 0, 0, 5)),
    WARM_GLOW("warm glow", R.drawable.filter_icon_warm_glow, new FilterRecipe(0, 0, 25, -24, -19, 39, -5, 42, -13, 46, 19, 0, 0, 0, 0)),
    NINETIES_VIBES("90’s vibes", R.drawable.filter_icon_nineties_vibes, new FilterRecipe(-22, 0, -33, 64, -20, 0, 0, 49, 10, 0, 0, 0, 0, 0, 0)),
    WEBCAM("webcam", R.drawable.filter_icon_webcam, new FilterRecipe(20, 50, 0, -22, 55, 0, 20, 0, 0, -100, -100, 0, 100, 0, -100)),
    LOVE("love", R.drawable.filter_icon_love, new FilterRecipe(-33, 65, -48, -5, -3, 16, 0, 0, 0, 16, 0, 0, 0, 0, 0, 14)),
    AESTHETIC("aesthetic", R.drawable.filter_icon_aesthetic, new FilterRecipe(30, -21, -25, 21, -26, -41, -25, 6, 8, 7, 7, 100, 20, 75, 0)),
    COTTAGE_CORE("cottagecore", R.drawable.filter_icon_cottage_core, new FilterRecipe(-18, 0, 92, 21, -36, -25, 0, 39, 38, 0, 42, 0, 0, 38, 0)),
    OLD_VHS("vhs cam", R.drawable.filter_icon_old_vhs, new FilterRecipe(0, 0, -100, 0, 0, -50, 0, -31, 18, 29, 18, 100, 0, 0, 0)),
    DAYDREAM("daydream", R.drawable.filter_icon_daydream, new FilterRecipe(-26, 83, -74, 12, 0, 100, -100, 100, 53, 22, 15, 0, 0, 12, 0)),
    SOFT_FILTER("soft filter", R.drawable.filter_icon_soft_filter, new FilterRecipe(-15, 100, 100, 0, -36, -26, 0, 30, 33, 26, 100, 0, 0, 0, 0)),
    PASTEL("pastel", R.drawable.filter_icon_pastel, new FilterRecipe(0, 0, -60, 80, -50, 0, 0, 20, 30, 0, 0, 0, 0, 0, 0)),
    SOFT_AESTHETIC("soft aesthetic", R.drawable.filter_icon_soft_aesthetic, new FilterRecipe(-15, 100, 100, 0, -36, -26, -30, 30, 33, 26, 100, 0, 0, 0, 0)),
    JAPANCORE("japancore", R.drawable.filter_icon_japancore, new FilterRecipe(0, 0, -100, 35, -28, 22, 0, 9, 0, 0, 0, 28, 0, 0, 0)),
    NOSTALGIC_NIGHTS("nostalgic nights", R.drawable.filter_icon_nostalgic_nights, new FilterRecipe(-59, 9, 100, -17, 18, 100, 35, 26, -57, -100, -30, 10, 100, 0, 30)),
    LEONIDA("leonida", R.drawable.filter_icon_leonida, new FilterRecipe(-34, 0, -72, 40, 23, 0, -25, 23, -12, 11, 26, 47, 5, 5, 21)),
    TWILIGHT_RECIPE("twilight", R.drawable.filter_icon_twilight_recipe, new FilterRecipe(-100, 100, 100, 0, -70, -87, -20, 0, -38, -100, -60, 0, 0, 0, 100)),

    // These four palette references supply colors rather than adjustment values.
    NEW_MOON("new moon", R.drawable.filter_icon_new_moon, new FilterRecipe(-12, 20, -21, 17, 2, 5, 11, 8, -14, 59, -13, 0, 7, 0, 15)),
    ECLIPSE("eclipse", R.drawable.filter_icon_eclipse, new FilterRecipe(-14, 8, -17, -14, 27, -11, 26, -51, -10, 6, 14, 0, 25, 0, 28)),
    BREAKING_DAWN_1("breaking dawn 1", R.drawable.filter_icon_breaking_dawn_1, new FilterRecipe(9, 22, -20, 26, -14, 15, -7, 16, 11, 76, 18, 0, 4, 0, 7)),
    BREAKING_DAWN_2("breaking dawn 2", R.drawable.filter_icon_breaking_dawn_2, new FilterRecipe(-8, 14, -11, -12, 29, 2, 23, 8, 1, 9, 47, 0, 16, 0, 17)),

    PARADISE("paradise", R.drawable.filter_icon_paradise, FilmLook.PARADISE),
    LUST_FOR_LIFE("lust for life", R.drawable.filter_icon_lust_for_life, FilmLook.LUST_FOR_LIFE),

    CHERRY_COCA_COLA("Cherry Coca-Cola",
            new FilterRecipe(-100, 55, -100, 15, 30, -60, -40, -10, 50, 45, 100, 0, 100, 100, 0)),
    LOW_EXPOSURE("Low Exposure",
            new FilterRecipe(-68, 31, -100, 21, 12, -30, -33, -24, 100, 29, 24, 25, 78, 0, 36));

    final String label;
    final int icon;
    final FilterRecipe recipe;
    final FilmLook look;
    final boolean videoOnly;

    CaptureFilter(String label, int icon, FilterRecipe recipe) {
        this(label, icon, recipe, false);
    }

    CaptureFilter(String label, FilterRecipe recipe) {
        this(label, 0, recipe, true);
    }

    private CaptureFilter(String label, int icon, FilterRecipe recipe, boolean videoOnly) {
        this.label = label;
        this.icon = icon;
        this.recipe = recipe;
        this.videoOnly = videoOnly;
        this.look = null;
    }

    CaptureFilter(String label, int icon, FilmLook look) {
        this.label = label;
        this.icon = icon;
        this.recipe = null;
        this.look = look;
        this.videoOnly = false;
    }

    boolean supportsVideo() {
        return this == ORIGINAL || videoOnly || look != null;
    }

    static CaptureFilter fromName(String name) {
        if ("MIAMI_RETRO".equals(name)) return LEONIDA;
        for (CaptureFilter filter : values()) {
            if (filter.name().equals(name)) return filter;
        }
        return ORIGINAL;
    }
}
