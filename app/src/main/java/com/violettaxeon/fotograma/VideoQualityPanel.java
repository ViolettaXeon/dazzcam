package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.camera.video.Quality;
import androidx.core.view.ViewCompat;

import java.util.List;
import java.util.Set;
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
    private record Glyph(String name, int normal, int selected) {}
    private record Choice(ImageButton button, Glyph glyph) {}

    private final Choice[] dynamicRange;
    private final Choice[] resolutions;
    private final Choice[] frameRates;
    private final TextView status;

    VideoQualityPanel(Context context, Runnable back, IntConsumer hdr, IntConsumer resolution,
                      IntConsumer rate) {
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
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setPadding(dp(10), 0, 0, 0);
        ViewCompat.setAccessibilityHeading(title, true);
        header.addView(title, new LayoutParams(0, -2, 1f));
        addView(header, new LayoutParams(-1, -2));

        dynamicRange = row("HDR", List.of(
                new Glyph("No · SDR", R.drawable.glyph_video_sdr, R.drawable.glyph_video_sdr_on),
                new Glyph("HLG", R.drawable.glyph_video_hlg, R.drawable.glyph_video_hlg_on)), hdr);
        resolutions = row("Resolución", List.of(
                new Glyph("SD", R.drawable.glyph_video_sd, R.drawable.glyph_video_sd_on),
                new Glyph("HD", R.drawable.glyph_video_hd, R.drawable.glyph_video_hd_on),
                new Glyph("FHD", R.drawable.glyph_video_fhd, R.drawable.glyph_video_fhd_on)), resolution);
        frameRates = row("FPS", List.of(
                new Glyph("24", R.drawable.glyph_video_24, R.drawable.glyph_video_24_on),
                new Glyph("30", R.drawable.glyph_video_30, R.drawable.glyph_video_30_on),
                new Glyph("60", R.drawable.glyph_video_60, R.drawable.glyph_video_60_on)),
                index -> rate.accept(FRAME_RATES.get(index)));
        status = CaptureUi.label(context, "", 11, CaptureUi.muted(context));
        status.setGravity(Gravity.START);
        status.setPadding(dp(4), dp(3), dp(4), 0);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(status, new LayoutParams(-1, -2));
    }

    void update(boolean enabled, boolean hdrSupported, boolean hdr, Set<Quality> sizes, Quality size,
                Set<Integer> rates, int rate) {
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
        status.setText(enabled ? (rate > 0 ? "" : "FPS automáticos con esta configuración.")
                : "Ajustando cámara…");
        status.setVisibility(status.length() == 0 ? GONE : VISIBLE);
    }

    private Choice[] row(String name, List<Glyph> glyphs, IntConsumer choose) {
        Context context = getContext();
        LinearLayout group = new LinearLayout(context);
        group.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = CaptureUi.label(context, name, 12, CaptureUi.muted(context));
        heading.setGravity(Gravity.START);
        heading.setPadding(dp(4), 0, dp(4), 0);
        group.addView(heading, new LayoutParams(dp(72), -2));
        Choice[] buttons = new Choice[glyphs.size()];
        for (int i = 0; i < buttons.length; i++) {
            int index = i;
            Glyph glyph = glyphs.get(i);
            var button = new ImageButton(context);
            button.setOnClickListener(view -> {
                if (!view.isSelected()) choose.accept(index);
            });
            button.setContentDescription(name + " · " + glyph.name());
            button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            button.setPadding(dp(5), dp(6), dp(5), dp(6));
            CaptureUi.pressMotion(button);
            buttons[i] = new Choice(button, glyph);
            var item = new LayoutParams(0, dp(48), 1f);
            item.setMarginStart(dp(4));
            group.addView(button, item);
        }
        var layout = new LayoutParams(-1, -2);
        layout.topMargin = dp(2);
        addView(group, layout);
        return buttons;
    }

    private void style(Choice choice, boolean enabled, boolean supported, boolean selected) {
        ImageButton button = choice.button();
        Context context = getContext();
        button.setSelected(selected);
        button.setEnabled(enabled && supported);
        button.setAlpha(enabled && supported ? 1f : 0.45f);
        button.setImageResource(selected ? choice.glyph().selected() : choice.glyph().normal());
        button.setBackground(CaptureUi.materialContainer(context, selected, false));
        ViewCompat.setStateDescription(button, supported ? null : "No disponible");
    }

    private int dp(int value) {
        return CaptureUi.dp(getContext(), value);
    }
}
