package com.violettaxeon.fotograma;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.os.Build;

import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.Camera2Interop;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.CameraInfo;
import androidx.camera.core.ImageCapture;

import java.util.Arrays;
import java.util.Locale;

@OptIn(markerClass = ExperimentalCamera2Interop.class)
final class CameraHardware {
    private CameraHardware() {}

    static boolean isMotoG05() {
        String model = Build.MODEL.toLowerCase(Locale.ROOT).replace(" ", "");
        return "motorola".equalsIgnoreCase(Build.MANUFACTURER)
                && (model.equals("motog05") || model.startsWith("motog05("));
    }

    static boolean supportsHdrScene(CameraInfo info) {
        int[] modes = Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES);
        return modes != null && Arrays.stream(modes)
                .anyMatch(mode -> mode == CaptureRequest.CONTROL_SCENE_MODE_HDR);
    }

    static void enableHdrScene(ImageCapture.Builder capture) {
        capture.setInterop(Camera2Interop.forImageCapture(options -> {
            options.setStillCaptureRequestOption(
                    CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);
            options.setStillCaptureRequestOption(
                    CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_HDR);
        }));
    }
}
