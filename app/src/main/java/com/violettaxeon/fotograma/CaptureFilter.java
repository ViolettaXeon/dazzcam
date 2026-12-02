package com.violettaxeon.fotograma;

enum CaptureFilter {
    ORIGINAL("Original"), FILM("16 mm"), MONO("Blanco y negro"), COOL("Luz fría"),
    LOW_EXPOSURE("Baja exposición"), HOGA("HOGA"), CCD_R("CCD R"), CLASSIC_U("Classic U"),
    INST_C("Inst C"), CPM35("CPM35"), DQS("DQS"), GRF("GRF"), D_SLIDE("D Slide"),
    FXN_R("FXN R"), S_CLASSIC("S Classic"), S_67("S 67"), FILM_135NE("135NE"),
    FQS_R("FQS R"), CT2F("CT2F"), D_CLASSIC("D Classic"), GRD_R("GRD R"),
    D_FUNS("DFuns"), D_HALF("D Half"), NT16("NT16"), IR("IR"), D3D("D3D"),
    GOLF("Golf"), INST_SQC("Inst SQC"), VHS("VHS", true), EIGHT_MM("8 mm", true),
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
