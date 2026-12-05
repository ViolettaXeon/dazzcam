package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

final class CameraOptionPanel extends LinearLayout {
    record Option(String value, String label, int glyph, int selectedGlyph, boolean available) {
        Option(String value, String label, int glyph) {
            this(value, label, glyph, glyph, true);
        }

        Option(String label, int glyph) {
            this(label, label, glyph);
        }
    }

    private final TextView title;
    private final TextView value;
    private final HorizontalScrollView scroll;
    private final LinearLayout options;
    private final LinearLayout formatRow;
    private final SeekBar scale;
    private final LinearLayout scaleMarks;
    private final LinearLayout scaleActions;
    private final TextView hint;
    private List<Option> choices;
    private IntSupplier selection;
    private IntFunction<String> scaleValue;
    private boolean dragging;
    private int selected;

    CameraOptionPanel(Context context, Runnable back) {
        this(context, back, false);
    }

    CameraOptionPanel(Context context, Runnable back, boolean compact) {
        super(context);
        setVisibility(GONE);
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(compact ? 4 : 10), dp(12), dp(compact ? 4 : 12));
        GradientDrawable surface = CaptureUi.materialContainer(context, false, true);
        surface.setCornerRadius(dp(24));
        setBackground(surface);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        var returnButton = CaptureUi.navigation(context,
                compact ? R.drawable.camera_controls_close : R.drawable.camera_back,
                context.getText(compact ? R.string.camera_close : R.string.camera_options_back), back);
        header.addView(returnButton, new LayoutParams(dp(48), dp(48)));

        LinearLayout heading = new LinearLayout(context);
        heading.setOrientation(VERTICAL);
        var headingLayout = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        headingLayout.setMarginStart(dp(12));
        header.addView(heading, headingLayout);
        title = CaptureUi.label(context, "", 12, CaptureUi.muted(context));
        title.setGravity(Gravity.START);
        title.setTypeface(android.graphics.Typeface.create(title.getResources().getFont(R.font.roboto_flex), 700, false));
        ViewCompat.setAccessibilityHeading(title, true);
        heading.addView(title);
        value = CaptureUi.label(context, "", compact ? 17 : 24, CaptureUi.text(context));
        value.setGravity(Gravity.START);
        value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        heading.addView(value);
        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        scaleActions = new LinearLayout(context);
        scaleActions.setVisibility(GONE);
        addView(scaleActions, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        formatRow = new LinearLayout(context);
        formatRow.setVisibility(GONE);
        var formatLayout = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        formatLayout.topMargin = dp(8);
        addView(formatRow, formatLayout);

        scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        options = new LinearLayout(context);
        scroll.addView(options);
        var rowLayout = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowLayout.topMargin = dp(10);
        addView(scroll, rowLayout);
        scaleMarks = new LinearLayout(context);
        scaleMarks.setPadding(dp(16), 0, dp(16), 0);
        scaleMarks.setVisibility(GONE);
        scaleMarks.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        addView(scaleMarks, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        scale = new SeekBar(context);
        scale.setPadding(dp(16), 0, dp(16), 0);
        var marker = CaptureUi.rounded(context, CaptureUi.accent(context), Color.TRANSPARENT, 2);
        marker.setSize(dp(3), dp(26));
        scale.setThumb(marker);
        scale.setSplitTrack(false);
        addView(scale, new LayoutParams(LayoutParams.MATCH_PARENT, dp(compact ? 44 : 49)));
        hint = CaptureUi.label(context, "", 12, CaptureUi.muted(context));
        hint.setGravity(Gravity.START);
        hint.setPadding(0, dp(4), 0, 0);
        addView(hint, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    void show(String name, List<Option> choices, IntSupplier selection, IntConsumer apply) {
        Context context = getContext();
        this.choices = choices;
        this.selection = selection;
        formatRow.setVisibility(GONE);
        dragging = false;
        title.setText(name);
        scale.setVisibility(GONE);
        scaleActions.setVisibility(GONE);
        scaleMarks.setVisibility(GONE);
        hint.setVisibility(GONE);
        scroll.setVisibility(VISIBLE);
        options.setBackground(null);
        options.setPadding(0, 0, 0, 0);
        options.removeAllViews();
        for (int i = 0; i < choices.size(); i++) {
            int index = i;
            Option option = choices.get(i);
            TextView button = CaptureUi.control(context, option.label(), view -> {
                if (index != selected) apply.accept(index);
            });
            button.setContentDescription(option.available() ? option.value()
                    : context.getString(R.string.camera_option_unavailable, option.value()));
            button.setTextSize(12);
            button.setMaxLines(1);
            button.setPadding(dp(4), dp(7), dp(4), dp(7));
            button.setMinHeight(dp(58));
            button.setCompoundDrawablePadding(dp(3));
            var buttonLayout = new LayoutParams(dp(60), LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) buttonLayout.setMarginStart(dp(6));
            options.addView(button, buttonLayout);
        }
        refresh(true);
        setVisibility(VISIBLE);
        scroll.scrollTo(0, 0);
        if (selected > 0) {
            View active = options.getChildAt(selected);
            active.post(() -> active.requestRectangleOnScreen(
                    new android.graphics.Rect(0, 0, active.getWidth(), active.getHeight())));
        }
    }

    void showPhotoFormats(PhotoFormat selected, boolean heif, boolean raw,
                          java.util.function.Consumer<PhotoFormat> choose) {
        Context context = getContext();
        formatRow.removeAllViews();
        for (PhotoFormat format : PhotoFormat.values()) {
            boolean active = format == selected;
            boolean available = switch (format) {
                case JPEG -> true;
                case HEIF -> heif;
                case RAW -> raw;
            };
            TextView label = CaptureUi.control(context, format.name(), view -> choose.accept(format));
            label.setSelected(active);
            label.setEnabled(available);
            label.setAlpha(available ? 1f : 0.50f);
            label.setContentDescription(available ? format.name()
                    : context.getString(R.string.camera_option_unavailable, format.name()));
            label.setBackground(CaptureUi.materialContainer(context, active, false));
            var item = new LayoutParams(0, dp(40), 1f);
            if (formatRow.getChildCount() > 0) item.setMarginStart(dp(6));
            formatRow.addView(label, item);
        }
        formatRow.setVisibility(VISIBLE);
    }

    void setHint(String description) {
        hint.setText(description);
        hint.setVisibility(description.isEmpty() ? GONE : VISIBLE);
    }

    void showScale(String name, int maximum, IntSupplier selection, IntFunction<String> display,
                   String description, IntConsumer apply) {
        showScale(name, maximum, selection, display, description, false, apply);
    }

    void showScale(String name, int maximum, IntSupplier selection, IntFunction<String> display,
                   String description, boolean live, IntConsumer apply) {
        this.selection = selection;
        scaleValue = display;
        dragging = false;
        title.setText(name);
        scroll.setVisibility(GONE);
        formatRow.setVisibility(GONE);
        scaleActions.setVisibility(GONE);
        scaleMarks.setVisibility(GONE);
        setHint(description);
        scale.setVisibility(maximum == 0 ? GONE : VISIBLE);
        scale.setContentDescription(name);
        scale.setOnSeekBarChangeListener(null);
        scale.setMax(maximum);
        scale.setProgressDrawable(new RulerTrack(getContext(), maximum));
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                renderValue(scaleValue.apply(progress));
                if (live || !dragging) apply.accept(progress);
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
            }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (bar.getProgress() != selection.getAsInt()) apply.accept(bar.getProgress());
            }
        });
        refresh(true);
        setVisibility(VISIBLE);
    }

    void setScaleActions(List<String> labels, int selected, IntConsumer choose, Runnable reset) {
        Context context = getContext();
        scaleActions.removeAllViews();
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            TextView button = CaptureUi.control(context, labels.get(i), view -> {
                if (index != selected) choose.accept(index);
            });
            button.setSelected(index == selected);
            button.setTextSize(11);
            button.setPadding(dp(2), 0, dp(2), 0);
            button.setTextColor(index == selected ? CaptureUi.accent(context) : CaptureUi.text(context));
            button.setBackground(CaptureUi.materialContainer(context, index == selected, false));
            var layout = new LayoutParams(0, dp(48), 1f);
            layout.setMarginEnd(dp(4));
            scaleActions.addView(button, layout);
        }
        var neutral = CaptureUi.control(context, "↺", view -> reset.run());
        neutral.setContentDescription("Restablecer temperatura y tinte");
        neutral.setPadding(0, 0, 0, 0);
        neutral.setTextSize(19);
        scaleActions.addView(neutral, new LayoutParams(dp(48), dp(48)));
        scaleActions.setVisibility(VISIBLE);
    }

    void setScaleMarks(List<String> marks) {
        scaleMarks.removeAllViews();
        scaleMarks.setVisibility(marks.size() > 1 ? VISIBLE : GONE);
        for (int i = 0; i < marks.size(); i++) {
            var label = CaptureUi.label(getContext(), marks.get(i), 12, CaptureUi.muted(getContext()));
            boolean end = i == marks.size() - 1;
            if (i == 0 || end) label.setGravity(end ? Gravity.END : Gravity.START);
            scaleMarks.addView(label, new LayoutParams(0, LayoutParams.WRAP_CONTENT, i == 0 || end ? 0.5f : 1f));
        }
    }

    void refresh(boolean enabled) {
        if (scroll.getVisibility() == GONE) {
            scale.setEnabled(enabled);
            scale.setAlpha(enabled ? 1f : 0.55f);
            if (!dragging) {
                scale.setProgress(selection.getAsInt());
                renderValue(scaleValue.apply(scale.getProgress()));
            }
            return;
        }
        Context context = getContext();
        selected = Math.max(0, Math.min(selection.getAsInt(), choices.size() - 1));
        renderValue(choices.get(selected).value());
        for (int i = 0; i < choices.size(); i++) {
            TextView button = (TextView) options.getChildAt(i);
            boolean active = i == selected;
            boolean available = enabled && choices.get(i).available();
            button.setEnabled(available);
            button.setAlpha(available ? 1f : 0.55f);
            button.setSelected(active);
            button.setTextColor(active ? CaptureUi.accent(context) : CaptureUi.text(context));
            var option = choices.get(i);
            int resource = active ? option.selectedGlyph() : option.glyph();
            if (resource != 0) {
                var icon = context.getDrawable(resource);
                boolean sizeGlyph = option.glyph() != option.selectedGlyph();
                icon.setBounds(0, 0, dp(sizeGlyph ? 56 : 26), dp(sizeGlyph ? 18 : 26));
                button.setCompoundDrawablesRelative(null, icon, null, null);
            }
            int fill = active ? CaptureUi.selected(context) : CaptureUi.raised(context);
            button.setBackground(new RippleDrawable(
                    android.content.res.ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.accent(context), 0x4a)),
                    CaptureUi.rounded(context, fill, active ? CaptureUi.accent(context) : Color.TRANSPARENT,
                            14), null));
        }
    }

    private void renderValue(String current) {
        if (current.contentEquals(value.getText())) return;
        value.setText(current);
        ViewCompat.setStateDescription(scale, current);
    }

    private int dp(int value) {
        return CaptureUi.dp(getContext(), value);
    }

    private static final class RulerTrack extends Drawable {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int intervals;
        private final int longMark;
        private final int shortMark;

        RulerTrack(Context context, int range) {
            intervals = Math.min(range, 24);
            longMark = CaptureUi.dp(context, 13);
            shortMark = CaptureUi.dp(context, 8);
            line.setColor(CaptureUi.withAlpha(CaptureUi.muted(context), 170));
            line.setStrokeWidth(CaptureUi.dp(context, 1));
            line.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override public void draw(Canvas canvas) {
            if (intervals == 0) return;
            var bounds = getBounds();
            float y = bounds.exactCenterY();
            for (int i = 0; i <= intervals; i++) {
                float x = bounds.left + bounds.width() * i / (float) intervals;
                int length = i == 0 || i == intervals || i % 4 == 0 ? longMark : shortMark;
                canvas.drawLine(x, y - length / 2f, x, y + length / 2f, line);
            }
        }

        @Override public void setAlpha(int alpha) {
            line.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            line.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
