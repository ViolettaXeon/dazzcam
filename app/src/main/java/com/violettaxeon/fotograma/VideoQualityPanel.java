package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.camera.video.Quality;
import androidx.core.view.ViewCompat;

import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class VideoQualityPanel extends LinearLayout {
    enum Resolution {
        SD("480p", Quality.SD), HD("720p", Quality.HD), FHD("1080p", Quality.FHD);

        final String preference;
        final Quality quality;

        Resolution(String preference, Quality quality) {
            this.preference = preference;
            this.quality = quality;
        }
    }

    static final List<Integer> FRAME_RATES = List.of(24, 30, 60);

    private final TextView[] dynamicRange;
    private final TextView[] resolutions;
    private final TextView[] frameRates;
    private final MaterialSwitch stabilization;
    private final TextView status;

    VideoQualityPanel(Context context, Runnable back, IntConsumer hdr, IntConsumer resolution,
                      IntConsumer rate, Consumer<Boolean> toggleStabilization) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(10), dp(5), dp(10), dp(8));
        setBackground(CaptureUi.materialContainer(context, false, true));

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(CaptureUi.navigation(context, R.drawable.camera_back,
                context.getText(R.string.camera_options_back), back), new LayoutParams(dp(48), dp(48)));
        var title = CaptureUi.label(context, "Calidad de video", 17, CaptureUi.text(context));
        title.setGravity(Gravity.START);
        title.setTypeface(android.graphics.Typeface.create(title.getResources().getFont(R.font.roboto_flex), 700, false));
        title.setPadding(dp(10), 0, 0, 0);
        ViewCompat.setAccessibilityHeading(title, true);
        header.addView(title, new LayoutParams(0, -2, 1f));
        addView(header, new LayoutParams(-1, -2));

        dynamicRange = row("HDR", List.of(
                "No · SDR",
                "HLG"), hdr);
        resolutions = row("Resolución", List.of(
                "SD",
                "HD",
                "FHD"), resolution);
        frameRates = row("FPS", List.of(
                "24",
                "30",
                "60"),
                index -> rate.accept(FRAME_RATES.get(index)));
        stabilization = new MaterialSwitch(context);
        stabilization.setText("Estabilización digital");
        stabilization.setTextColor(CaptureUi.text(context));
        stabilization.setTextSize(14);
        stabilization.setPadding(dp(4), 0, dp(4), 0);
        stabilization.setMinHeight(dp(48));
        stabilization.setOnClickListener(view -> toggleStabilization.accept(stabilization.isChecked()));
        addView(stabilization, new LayoutParams(-1, -2));

        status = CaptureUi.label(context, "", 11, CaptureUi.muted(context));
        status.setGravity(Gravity.START);
        status.setPadding(dp(4), dp(3), dp(4), 0);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(status, new LayoutParams(-1, -2));
    }

    void update(boolean enabled, boolean hdrSupported, boolean hdr, Set<Quality> sizes, Quality size,
                Set<Integer> rates, int rate, boolean stabilizationSupported, boolean stabilized) {
        style(dynamicRange[0], enabled, true, !hdr);
        style(dynamicRange[1], enabled, hdrSupported, hdr);
        Resolution[] values = Resolution.values();
        for (int i = 0; i < values.length; i++) {
            style(resolutions[i], enabled, sizes.contains(values[i].quality), values[i].quality.equals(size));
        }
        for (int i = 0; i < FRAME_RATES.size(); i++) {
            int fps = FRAME_RATES.get(i);
            style(frameRates[i], enabled, rates.contains(fps), fps == rate);
        }
        stabilization.setChecked(stabilized);
        stabilization.setEnabled(enabled && stabilizationSupported);
        stabilization.setAlpha(enabled && stabilizationSupported ? 1f : 0.45f);
        ViewCompat.setStateDescription(stabilization, stabilizationSupported ? null : "No disponible");

        status.setText(enabled ? (rate > 0 ? "" : "FPS automáticos con esta configuración.")
                : "Ajustando cámara…");
        status.setVisibility(status.length() == 0 ? GONE : VISIBLE);
    }

    private TextView[] row(String name, List<String> glyphs, IntConsumer choose) {
        Context context = getContext();
        LinearLayout group = new LinearLayout(context);
        group.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = CaptureUi.label(context, name, 12, CaptureUi.muted(context));
        heading.setGravity(Gravity.START);
        heading.setPadding(dp(4), 0, dp(4), 0);
        group.addView(heading, new LayoutParams(dp(72), -2));
        TextView[] buttons = new TextView[glyphs.size()];
        for (int i = 0; i < buttons.length; i++) {
            int index = i;
            String glyph = glyphs.get(i);
            var button = CaptureUi.control(context, glyph, view -> {
                if (!view.isSelected()) choose.accept(index);
            });
            button.setContentDescription(name + " · " + glyph);
            button.setTextSize(14);
            button.setPadding(dp(3), 0, dp(3), 0);
            buttons[i] = button;
            var item = new LayoutParams(0, dp(48), 1f);
            item.setMarginStart(dp(4));
            group.addView(button, item);
        }
        var layout = new LayoutParams(-1, -2);
        layout.topMargin = dp(2);
        addView(group, layout);
        return buttons;
    }

    private void style(TextView button, boolean enabled, boolean supported, boolean selected) {
        Context context = getContext();
        button.setSelected(selected);
        button.setEnabled(enabled && supported);
        button.setAlpha(enabled && supported ? 1f : 0.45f);
        button.setTextColor(selected ? CaptureUi.accent(context) : CaptureUi.text(context));
        button.setBackground(CaptureUi.materialContainer(context, selected, false));
        ViewCompat.setStateDescription(button, supported ? null : "No disponible");
    }

    private int dp(int value) {
        return CaptureUi.dp(getContext(), value);
    }
}
