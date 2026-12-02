package com.violettaxeon.fotograma;

import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.os.SystemClock;

final class LiveLightMeter extends CameraCaptureSession.CaptureCallback {
    // ISO 640 at 1/60 s is the boundary for recording the motion clip in Auto.
    private static final double MAX_ISO_SECONDS = 640.0 / 60;
    private volatile long lastBrightFrameMs = -1;

    @Override
    public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request,
                                   TotalCaptureResult result) {
        Integer ae = result.get(CaptureResult.CONTROL_AE_STATE);
        if (ae != null && (ae == CaptureResult.CONTROL_AE_STATE_SEARCHING
                || ae == CaptureResult.CONTROL_AE_STATE_PRECAPTURE)) return;
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long nanos = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        boolean bright = iso != null && nanos != null && iso > 0 && nanos > 0
                && iso * (nanos / 1_000_000_000.0) <= MAX_ISO_SECONDS
                && (ae == null || ae != CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED);
        lastBrightFrameMs = bright ? SystemClock.elapsedRealtime() : -1;
    }

    boolean hasEnoughLight() {
        long sample = lastBrightFrameMs;
        return sample >= 0 && SystemClock.elapsedRealtime() - sample < 750;
    }
}
