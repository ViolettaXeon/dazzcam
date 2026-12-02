package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import java.util.Arrays;
import java.util.EnumMap;

final class FilterPanel extends LinearLayout {
    interface Selection {
        void choose(CaptureFilter filter, boolean video);
    }

    private final ScrollView scroll;
    private final EnumMap<CaptureFilter, View> videoTiles = new EnumMap<>(CaptureFilter.class);
    private final EnumMap<CaptureFilter, View> photoTiles = new EnumMap<>(CaptureFilter.class);

    FilterPanel(Context context, Runnable back, Selection selection) {
        super(context);
        setVisibility(GONE);
        setOrientation(VERTICAL);
        setPadding(dp(10), dp(5), dp(10), dp(8));
        setBackground(CaptureUi.liquidGlass(context, false, true));

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        var previous = CaptureUi.control(context, "", view -> back.run());
        previous.setContentDescription(context.getString(R.string.camera_options_back));
        previous.setPadding(0, 0, 0, 0);
        previous.setBackground(CameraShortcutArt.centeredIcon(previous.getBackground(),
                context.getDrawable(R.drawable.camera_back), dp(24)));
        header.addView(previous, new LayoutParams(dp(48), dp(48)));
        var title = CaptureUi.label(context, context.getString(R.string.filter_title), 18, CaptureUi.text(context));
        title.setGravity(Gravity.START);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ViewCompat.setAccessibilityHeading(title, true);
        var titleLayout = new LayoutParams(0, -2, 1f);
        titleLayout.setMarginStart(dp(10));
        header.addView(title, titleLayout);
        addView(header, new LayoutParams(-1, -2));

        scroll = new ScrollView(context);
        scroll.setPadding(0, dp(5), 0, dp(2));
        scroll.setClipToPadding(false);
        addView(scroll, new LayoutParams(-1, dp(180)));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        int columns = getResources().getConfiguration().screenWidthDp > 540 ? 4 : 3;
        addSection(content, columns, true, selection, videoTiles);
        addSection(content, columns, false, selection, photoTiles);
    }

    void fitHeight(int screenHeight) {
        int height = Math.max(dp(76), Math.min(dp(300), screenHeight * 43 / 100 - dp(55)));
        var layout = scroll.getLayoutParams();
        if (layout.height == height) return;
        layout.height = height;
        scroll.setLayoutParams(layout);
    }

    void show(CaptureFilter photo, CaptureFilter video) {
        update(photo, video, true);
        scroll.scrollTo(0, 0);
        setVisibility(VISIBLE);
    }

    void update(CaptureFilter photo, CaptureFilter video, boolean canSelect) {
        updateTiles(videoTiles, video, canSelect);
        updateTiles(photoTiles, photo, canSelect);
    }

    private void addSection(LinearLayout content, int columns, boolean video, Selection selection,
                            EnumMap<CaptureFilter, View> tiles) {
        Context context = getContext();
        var section = CaptureUi.label(context, context.getString(video ? R.string.filter_video_section
                : R.string.filter_photo_section), 13, CaptureUi.accent(context));
        section.setGravity(Gravity.START);
        section.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        section.setPadding(dp(4), dp(9), 0, dp(6));
        ViewCompat.setAccessibilityHeading(section, true);
        content.addView(section, new LayoutParams(-1, -2));

        CaptureFilter[] filters = Arrays.stream(CaptureFilter.values())
                .filter(filter -> filter.availableIn(video)).toArray(CaptureFilter[]::new);
        for (int start = 0; start < filters.length; start += columns) {
            LinearLayout row = new LinearLayout(context);
            row.setBaselineAligned(false);
            var rowLayout = new LayoutParams(-1, -2);
            rowLayout.bottomMargin = dp(5);
            content.addView(row, rowLayout);
            for (int column = 0; column < columns; column++) {
                int index = start + column;
                var tileLayout = new LayoutParams(0, -1, 1f);
                if (column > 0) tileLayout.setMarginStart(dp(5));
                if (index < filters.length) {
                    CaptureFilter filter = filters[index];
                    View tile = tile(filter, () -> selection.choose(filter, video));
                    row.addView(tile, tileLayout);
                    tiles.put(filter, tile);
                } else {
                    row.addView(new View(context), tileLayout);
                }
            }
        }
    }

    private View tile(CaptureFilter filter, Runnable onClick) {
        Context context = getContext();
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(4), dp(4), dp(4), dp(5));
        tile.setFocusable(true);
        tile.setContentDescription(filter.label);
        ViewCompat.setAccessibilityDelegate(tile, new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        var art = new FilterCameraArt(context, filter);
        art.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(art, new LayoutParams(-1, dp(48)));
        TextView label = CaptureUi.label(context, filter.label, 12, CaptureUi.text(context));
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(label, new LayoutParams(-1, -2));
        tile.setOnClickListener(view -> onClick.run());
        return tile;
    }

    private void updateTiles(EnumMap<CaptureFilter, View> tiles, CaptureFilter active, boolean canSelect) {
        Context context = getContext();
        for (var entry : tiles.entrySet()) {
            View tile = entry.getValue();
            tile.setEnabled(canSelect);
            tile.setAlpha(canSelect ? 1f : 0.55f);
            boolean selected = entry.getKey() == active;
            if (tile.isSelected() == selected && tile.getBackground() != null) continue;
            tile.setSelected(selected);
            tile.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.accent(context), 0x30)),
                    CaptureUi.rounded(context, selected ? CaptureUi.selected(context) : CaptureUi.raised(context),
                            selected ? CaptureUi.accent(context) : Color.TRANSPARENT, 14), null));
        }
    }

    private int dp(int value) {
        return CaptureUi.dp(getContext(), value);
    }
}
