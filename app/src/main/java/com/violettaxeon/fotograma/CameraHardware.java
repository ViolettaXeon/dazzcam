package com.violettaxeon.fotograma;

import android.os.Build;

import java.util.Locale;

final class CameraHardware {
    private CameraHardware() {}

    static boolean isMotoG05() {
        String model = Build.MODEL.toLowerCase(Locale.ROOT).replace(" ", "");
        return "motorola".equalsIgnoreCase(Build.MANUFACTURER)
                && (model.equals("motog05") || model.startsWith("motog05("));
    }
}
