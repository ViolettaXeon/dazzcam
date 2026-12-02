package com.violettaxeon.fotograma;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.util.Range;

import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

@OptIn(markerClass = ExperimentalCamera2Interop.class)
final class ProControls {
    enum Control {
        FOCUS("Enfoque", "AF"), WB("Balance de blancos", "WB"),
        SHUTTER("Obturación", "S"), ISO("Sensibilidad ISO", "ISO"),
        EXPOSURE("Exposición", "EV"), CONTRAST("Contraste", "◐"),
        TEMPERATURE("Temperatura", "K"), TINT("Tinte", "");

        final String title;
        final String mark;

        Control(String title, String mark) {
            this.title = title;
            this.mark = mark;
        }

        boolean isColorAxis() { return this == TEMPERATURE || this == TINT; }
    }

    record Scale(int max, int value, IntFunction<String> label, String hint) {
        String current() { return label.apply(value); }
    }

    private record WhiteBalance(int mode, String label, String mark) {}
    private static final WhiteBalance AUTO = new WhiteBalance(CaptureRequest.CONTROL_AWB_MODE_AUTO, "Automático", "A");
    private static final List<WhiteBalance> PRESETS = List.of(AUTO,
            new WhiteBalance(CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT, "Incandescente", "◉"),
            new WhiteBalance(CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT, "Luz diurna", "☀"),
            new WhiteBalance(CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT, "Fluorescente", "▰"),
            new WhiteBalance(CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT, "Nublado", "☁"));

    private int iso;
    private long shutter;
    private int ev;
    private int whiteBalance = AUTO.mode();
    private int focus;
    private boolean focusSupported;
    private float focusDistance;
    private Range<Integer> isoRange;
    private Range<Long> timeRange;
    private List<WhiteBalance> whiteBalances = List.of(AUTO);
    float contrast;
    PhotoColor photoColor = PhotoColor.NEUTRAL;

    void bind(Camera camera, boolean fixedFocus) {
        var info = Camera2CameraInfo.from(camera.getCameraInfo());
        int[] capabilities = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        boolean manual = includes(capabilities, CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR);
        isoRange = manual ? info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) : null;
        timeRange = manual ? info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) : null;
        Float nearest = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
        focusSupported = !fixedFocus && (nearest == null || nearest > 0f);
        int[] afModes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
        focusDistance = focusSupported && nearest != null && includes(afModes, CaptureRequest.CONTROL_AF_MODE_OFF)
                ? nearest : 0f;

        int[] modes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        var supported = new ArrayList<WhiteBalance>();
        for (var preset : PRESETS) {
            if (includes(modes, preset.mode())) supported.add(preset);
        }
        whiteBalances = supported.isEmpty() ? List.of(AUTO) : List.copyOf(supported);
        apply(camera, false);
        applyExposure(camera);
    }

    Scale scale(Control control, Camera camera, boolean exposureLocked) {
        return switch (control) {
            case FOCUS -> !focusSupported ? unavailable("Este lente tiene enfoque fijo.")
                    : new Scale(focusDistance > 0f ? 102 : 1, effectiveFocus(), this::focusLabel,
                    "AF bloqueado conserva el enfoque después de tocar el visor.");
            case WB -> new Scale(whiteBalances.size() - 1, whiteBalanceIndex(),
                    index -> whiteBalances.get(index).label(), "");
            case TEMPERATURE -> new Scale((PhotoColor.MAX_KELVIN - PhotoColor.MIN_KELVIN) / PhotoColor.KELVIN_STEP,
                    (photoColor.kelvin() - PhotoColor.MIN_KELVIN) / PhotoColor.KELVIN_STEP,
                    index -> kelvinAt(index) + " K", "6500 K es el ajuste neutro.");
            case TINT -> new Scale(PhotoColor.TINT_LIMIT * 2, photoColor.tint() + PhotoColor.TINT_LIMIT,
                    index -> String.format(Locale.getDefault(), "%+d", index - PhotoColor.TINT_LIMIT), "");
            case ISO -> !manualSupported() ? unavailable("Este lente no ofrece ISO manual.")
                    : new Scale(isoRange.getUpper() - isoRange.getLower() + 1,
                    iso == 0 ? 0 : isoRange.clamp(iso) - isoRange.getLower() + 1,
                    value -> value == 0 ? "Auto" : String.valueOf(isoRange.getLower() + value - 1),
                    "ISO y obturación pasan juntos de automático a manual.");
            case SHUTTER -> !manualSupported() ? unavailable("Este lente no ofrece obturación manual.")
                    : new Scale(101, shutter == 0 ? 0 : shutterIndex(), value -> value == 0 ? "Auto"
                    : shutterLabel(timeAt(value)), "ISO y obturación pasan juntos de automático a manual.");
            case EXPOSURE -> exposureScale(camera, exposureLocked);
            case CONTRAST -> new Scale(100, Math.round(contrast * 50) + 50,
                    value -> String.format(Locale.getDefault(), "%+d", value * 2 - 100),
                    "Se aplica al guardar la foto.");
        };
    }

    List<String> marks(Control control) {
        if (control == Control.TEMPERATURE) return List.of("Frío", "Cálido");
        if (control == Control.TINT) return List.of("Verde", "Magenta");
        if (control != Control.WB) return List.of();
        var marks = new ArrayList<String>();
        for (var preset : whiteBalances) marks.add(preset.mark());
        return marks;
    }

    void change(Control control, int value, Camera camera, boolean exposureLocked) {
        switch (control) {
            case TEMPERATURE -> {
                photoColor = new PhotoColor(kelvinAt(value), photoColor.tint());
                return;
            }
            case TINT -> {
                photoColor = new PhotoColor(photoColor.kelvin(), value - PhotoColor.TINT_LIMIT);
                return;
            }
            case CONTRAST -> {
                contrast = (value - 50) / 50f;
                return;
            }
            case EXPOSURE -> {
                var range = camera.getCameraInfo().getExposureState().getExposureCompensationRange();
                ev = range.getLower() + value;
                applyExposure(camera);
                return;
            }
            case FOCUS -> {
                focus = value;
                camera.getCameraControl().cancelFocusAndMetering();
            }
            case WB -> whiteBalance = whiteBalances.get(value).mode();
            case ISO, SHUTTER -> {
                if (value == 0) {
                    iso = 0;
                    shutter = 0;
                } else {
                    if (iso == 0) iso = isoRange.clamp(100);
                    if (shutter == 0) shutter = timeRange.clamp(16_666_667L);
                    if (control == Control.ISO) iso = isoRange.getLower() + value - 1;
                    else shutter = timeAt(value);
                }
            }
        }
        apply(camera, exposureLocked);
        if ((control == Control.ISO || control == Control.SHUTTER) && value == 0) applyExposure(camera);
    }

    private static int kelvinAt(int index) {
        return PhotoColor.MIN_KELVIN + index * PhotoColor.KELVIN_STEP;
    }

    boolean locksFocus() { return effectiveFocus() == 1; }
    boolean usesManualFocus() { return effectiveFocus() >= 2; }

    private boolean manualSupported() { return isoRange != null && timeRange != null; }
    boolean usesManualExposure() { return manualSupported() && iso > 0 && shutter > 0; }

    private int effectiveFocus() {
        if (!focusSupported) return 0;
        return Math.min(focus, focusDistance > 0f ? 102 : 1);
    }

    private String focusLabel(int value) {
        if (value == 0) return "AF";
        if (value == 1) return "AF bloqueado";
        if (value == 2) return "∞";
        float meters = 1f / (focusDistance * (value - 2) / 100f);
        return String.format(Locale.getDefault(), "%.2f m", meters);
    }

    private int whiteBalanceIndex() {
        for (int i = 0; i < whiteBalances.size(); i++) {
            if (whiteBalances.get(i).mode() == whiteBalance) return i;
        }
        return 0;
    }

    private Scale exposureScale(Camera camera, boolean locked) {
        var state = camera.getCameraInfo().getExposureState();
        if (usesManualExposure()) return unavailable("Vuelve a ISO y obturación automáticos para ajustar EV.");
        if (!state.isExposureCompensationSupported()) return unavailable("Este lente no ofrece compensación EV.");
        var range = state.getExposureCompensationRange();
        float step = state.getExposureCompensationStep().floatValue();
        IntFunction<String> label = value -> String.format(Locale.getDefault(), "%+.1f EV",
                (range.getLower() + value) * step);
        int value = range.clamp(state.getExposureCompensationIndex()) - range.getLower();
        if (locked) return new Scale(0, 0, ignored -> label.apply(value),
                "Toca el visor y abre el candado para ajustar EV.");
        return new Scale(range.getUpper() - range.getLower(), value, label, "");
    }

    void rememberExposure(Camera camera) {
        var state = camera.getCameraInfo().getExposureState();
        if (!usesManualExposure() && state.isExposureCompensationSupported()) {
            ev = state.getExposureCompensationIndex();
        }
    }

    private void applyExposure(Camera camera) {
        var state = camera.getCameraInfo().getExposureState();
        if (!usesManualExposure() && state.isExposureCompensationSupported()) {
            camera.getCameraControl().setExposureCompensationIndex(state.getExposureCompensationRange().clamp(ev));
        }
    }

    private void apply(Camera camera, boolean locked) {
        var options = new CaptureRequestOptions.Builder();
        options.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE,
                whiteBalances.get(whiteBalanceIndex()).mode());
        if (usesManualExposure()) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            options.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, isoRange.clamp(iso));
            options.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, timeRange.clamp(shutter));
        } else if (locked) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true);
        }
        if (usesManualFocus()) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
            options.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, focusDistance * (focus - 2) / 100f);
        }
        Camera2CameraControl.from(camera.getCameraControl()).setCaptureRequestOptions(options.build());
    }

    private long timeAt(int value) {
        long low = timeRange.getLower(), high = Math.max(low, Math.min(timeRange.getUpper(), 1_000_000_000L));
        return timeRange.clamp(Math.round(low * Math.pow(high / (double) low, (value - 1) / 100.0)));
    }

    private int shutterIndex() {
        long low = timeAt(1), high = timeAt(101);
        if (low == high) return 1;
        return Math.max(1, Math.min(101, 1 + (int) Math.round(
                Math.log(timeRange.clamp(shutter) / (double) low) / Math.log(high / (double) low) * 100)));
    }

    private static String shutterLabel(long nanos) {
        return nanos < 1_000_000_000L
                ? "1/" + Math.round(1_000_000_000d / nanos) + " s"
                : String.format(Locale.getDefault(), "%.1f s", nanos / 1_000_000_000d);
    }

    private static Scale unavailable(String hint) {
        return new Scale(0, 0, ignored -> "No disponible", hint);
    }

    private static boolean includes(int[] values, int target) {
        return values != null && Arrays.stream(values).anyMatch(value -> value == target);
    }
}
