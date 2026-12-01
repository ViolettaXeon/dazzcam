package com.violettaxeon.fotograma;

enum CaptureFilter {
    ORIGINAL("Original"), FILM("16 mm"), MONO("Blanco y negro"), COOL("Luz fría"),
    LOW_EXPOSURE("Baja exposición"), HOGA("HOGA"), CCD_R("CCD R"), CLASSIC_U("Classic U"),
    INST_C("Inst C"), CPM35("CPM35"), VHS("VHS", true), EIGHT_MM("8 mm", true),
    SLIDE_P("Slide P", true), V_FUNS("V FunS", true), V_CLASSIC("V Classic", true);

    final String label;
    private final boolean video;

    CaptureFilter(String label) {
        this(label, false);
    }

    CaptureFilter(String label, boolean video) {
        this.label = label;
        this.video = video;
    }

    boolean availableIn(boolean videoMode) {
        return this == ORIGINAL || video == videoMode;
    }

    static CaptureFilter fromName(String name, boolean videoMode) {
        for (CaptureFilter filter : values()) {
            if (filter.name().equals(name) && filter.availableIn(videoMode)) {
                return filter;
            }
        }
        return videoMode ? ORIGINAL : FILM;
    }
}
