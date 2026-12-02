package com.violettaxeon.fotograma;

import android.app.AlertDialog;
import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;

import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntFunction;

@androidx.annotation.OptIn(markerClass = ExperimentalCamera2Interop.class)
final class ProControls {
    private int iso;
    private int shutter = 50;
    private int ev;
    private int whiteBalance = CaptureRequest.CONTROL_AWB_MODE_AUTO;
    private boolean lockFocus;
    float contrast;

    void show(Context context, Camera camera, boolean fixedFocus, Runnable apply) {
        var info = Camera2CameraInfo.from(camera.getCameraInfo());
        var isoRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
        var time = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        int[] capabilities = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        boolean manual = isoRange != null && time != null && capabilities != null
                && Arrays.stream(capabilities).anyMatch(value ->
                value == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR);
        ScrollView scroll = new ScrollView(context);
        LinearLayout fields = new LinearLayout(context);
        fields.setOrientation(LinearLayout.VERTICAL);
        int pad = CaptureUi.dp(context, 20);
        fields.setPadding(pad, 0, pad, pad);
        scroll.addView(fields);
        SeekBar isoControl = null, timeControl = null;
        if (manual) {
            isoControl = slider(fields, isoRange.getUpper() - isoRange.getLower() + 1,
                    iso == 0 ? 0 : isoRange.clamp(iso) - isoRange.getLower() + 1,
                    value -> value == 0 ? "ISO automático" : "ISO " + (isoRange.getLower() + value - 1));
            timeControl = slider(fields, 100, shutter, value -> String.format(Locale.ROOT,
                    "Obturación manual · %.1f ms", exposureTime(time, value) / 1_000_000.0));
        } else {
            fields.addView(CaptureUi.label(context, "ISO y obturación manuales no disponibles", 14, CaptureUi.muted(context)));
        }
        var exposure = camera.getCameraInfo().getExposureState();
        var range = exposure.getExposureCompensationRange();
        SeekBar exposureControl = slider(fields, range.getUpper() - range.getLower(),
                range.clamp(ev) - range.getLower(),
                value -> String.format(Locale.ROOT, "Exposición automática · %+.1f EV",
                        (value + range.getLower()) * exposure.getExposureCompensationStep().floatValue()));
        exposureControl.setEnabled(exposure.isExposureCompensationSupported());
        SeekBar contrastControl = slider(fields, 100, Math.round(contrast * 50) + 50,
                value -> "Contraste · " + (value * 2 - 100));
        int[] modes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        var values = new ArrayList<Integer>();
        var labels = new ArrayList<String>();
        values.add(CaptureRequest.CONTROL_AWB_MODE_AUTO);
        labels.add("Balance de blancos automático");
        if (modes != null) {
            for (int value : modes) {
                String label = switch (value) {
                    case CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT -> "Luz de día";
                    case CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "Nublado";
                    case CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT -> "Tungsteno";
                    case CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT -> "Fluorescente";
                    case CaptureRequest.CONTROL_AWB_MODE_SHADE -> "Sombra";
                    default -> null;
                };
                if (label != null) {
                    values.add(value);
                    labels.add(label);
                }
            }
        }
        Spinner wb = new Spinner(context);
        wb.setContentDescription("Balance de blancos");
        wb.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, labels));
        wb.setSelection(Math.max(0, values.indexOf(whiteBalance)));
        fields.addView(wb);
        CheckBox focus = new CheckBox(context);
        Float minimumFocus = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
        boolean canFocus = !fixedFocus && (minimumFocus == null || minimumFocus > 0f);
        focus.setText(canFocus ? "Bloquear enfoque automático después de tocar el visor"
                : "Este lente tiene enfoque fijo");
        focus.setEnabled(canFocus);
        focus.setTextColor(CaptureUi.text(context));
        focus.setChecked(canFocus && lockFocus);
        fields.addView(focus);

        SeekBar isoSlider = isoControl;
        SeekBar timeSlider = timeControl;
        new AlertDialog.Builder(context).setTitle("Controles Pro").setView(scroll)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Aplicar", (dialog, which) -> {
                    iso = isoSlider == null || isoSlider.getProgress() == 0 ? 0
                            : isoRange.getLower() + isoSlider.getProgress() - 1;
                    shutter = timeSlider == null ? 50 : timeSlider.getProgress();
                    ev = range.getLower() + exposureControl.getProgress();
                    contrast = (contrastControl.getProgress() - 50) / 50f;
                    whiteBalance = values.get(wb.getSelectedItemPosition());
                    lockFocus = focus.isChecked();
                    apply.run();
                }).show();
    }

    boolean locksFocus() {
        return lockFocus;
    }

    void apply(Camera camera) {
        var info = Camera2CameraInfo.from(camera.getCameraInfo());
        var options = new CaptureRequestOptions.Builder();
        int[] wb = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        if (wb != null && Arrays.stream(wb).anyMatch(value -> value == whiteBalance)) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, whiteBalance);
        }
        var isoRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
        var time = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        int[] capabilities = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if (iso > 0 && isoRange != null && time != null && capabilities != null
                && Arrays.stream(capabilities).anyMatch(value ->
                value == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            options.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, isoRange.clamp(iso));
            options.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureTime(time, shutter));
        } else {
            var exposure = camera.getCameraInfo().getExposureState();
            if (exposure.isExposureCompensationSupported()) {
                camera.getCameraControl().setExposureCompensationIndex(
                        exposure.getExposureCompensationRange().clamp(ev));
            }
        }
        Camera2CameraControl.from(camera.getCameraControl()).setCaptureRequestOptions(options.build());
        if (!lockFocus) camera.getCameraControl().cancelFocusAndMetering();
    }

    private static long exposureTime(android.util.Range<Long> time, int progress) {
        long low = time.getLower(), high = Math.min(time.getUpper(), 250_000_000L);
        return time.clamp(Math.round(low * Math.pow((double) Math.max(low, high) / low, progress / 100.0)));
    }

    private static SeekBar slider(LinearLayout parent, int max, int progress, IntFunction<String> name) {
        Context context = parent.getContext();
        var label = CaptureUi.label(context, name.apply(progress), 14, CaptureUi.text(context));
        parent.addView(label);
        SeekBar bar = new SeekBar(context);
        bar.setMax(max);
        bar.setProgress(progress);
        bar.setMinimumHeight(CaptureUi.dp(context, 44));
        bar.setContentDescription(name.apply(progress));
        parent.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int value, boolean user) {
                label.setText(name.apply(value));
                view.setContentDescription(label.getText());
            }
            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) {}
        });
        return bar;
    }
}
