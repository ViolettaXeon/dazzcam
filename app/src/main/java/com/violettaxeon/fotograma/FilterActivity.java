package com.violettaxeon.fotograma;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

public final class FilterActivity extends ComponentActivity {
    static final String EXTRA_FILTER = "selected_filter";
    static final String EXTRA_VIDEO = "video_filters";
    private static final int GAP = 12;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(CaptureUi.base(this));
        CaptureUi.fitSystemBars(screen, 16);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(CaptureUi.control(this, getString(R.string.filter_back), view -> finish()));
        TextView title = CaptureUi.label(this, getString(R.string.filter_title), 29, CaptureUi.text(this));
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ViewCompat.setAccessibilityHeading(title, true);
        LinearLayout.LayoutParams titleLayout = new LinearLayout.LayoutParams(0, -2, 1);
        titleLayout.setMarginStart(dp(14));
        header.addView(title, titleLayout);
        screen.addView(header, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(20), 0, dp(8));
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        boolean video = getIntent().getBooleanExtra(EXTRA_VIDEO, false);
        TextView section = CaptureUi.label(this, getString(video ? R.string.filter_video_section
                : R.string.filter_photo_section),
                13, CaptureUi.muted(this));
        section.setGravity(Gravity.START);
        section.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        section.setLetterSpacing(0.12f);
        ViewCompat.setAccessibilityHeading(section, true);
        LinearLayout.LayoutParams sectionLayout = new LinearLayout.LayoutParams(-1, -2);
        sectionLayout.bottomMargin = dp(GAP);
        content.addView(section, sectionLayout);

        int columns = getResources().getConfiguration().screenWidthDp >= 580 ? 3 : 2;
        CaptureFilter current = CaptureFilter.fromName(getIntent().getStringExtra(EXTRA_FILTER), video);
        CaptureFilter[] filters = java.util.Arrays.stream(CaptureFilter.values())
                .filter(filter -> filter.availableIn(video)).toArray(CaptureFilter[]::new);
        for (int start = 0; start < filters.length; start += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            LinearLayout.LayoutParams rowLayout = new LinearLayout.LayoutParams(-1, -2);
            rowLayout.bottomMargin = dp(GAP);
            content.addView(row, rowLayout);
            for (int index = start; index < start + columns; index++) {
                LinearLayout.LayoutParams tileLayout = new LinearLayout.LayoutParams(0, -1, 1);
                if (index > start) {
                    tileLayout.setMarginStart(dp(GAP));
                }
                if (index < filters.length) {
                    CaptureFilter filter = filters[index];
                    row.addView(createTile(filter, filter == current), tileLayout);
                } else {
                    row.addView(new View(this), tileLayout);
                }
            }
        }
        setContentView(screen);
    }

    private View createTile(CaptureFilter filter, boolean selected) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(10), dp(10), dp(10), dp(13));
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.accent(this), 0x30)),
                CaptureUi.rounded(this, selected ? CaptureUi.selected(this) : CaptureUi.surface(this),
                        selected ? CaptureUi.accent(this) : CaptureUi.outline(this), 23), null));
        tile.setFocusable(true);
        tile.setSelected(selected);
        tile.setContentDescription(filter.label);
        ViewCompat.setAccessibilityDelegate(tile, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });

        FilterCameraArt art = new FilterCameraArt(this, filter);
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(art, new LinearLayout.LayoutParams(-1, dp(88)));

        TextView label = CaptureUi.label(this, filter.label, 15, CaptureUi.text(this));
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(label, new LinearLayout.LayoutParams(-1, -2));

        TextView marker = CaptureUi.label(this, selected ? "✓" : "", 16,
                selected ? CaptureUi.base(this) : CaptureUi.accent(this));
        marker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        marker.setBackground(CaptureUi.rounded(this, selected ? CaptureUi.accent(this) : Color.TRANSPARENT,
                selected ? CaptureUi.accent(this) : CaptureUi.outline(this), 20));
        LinearLayout.LayoutParams markerLayout = new LinearLayout.LayoutParams(dp(26), dp(26));
        markerLayout.topMargin = dp(10);
        tile.addView(marker, markerLayout);

        tile.setOnClickListener(view -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_FILTER, filter.name()));
            finish();
        });
        return tile;
    }

    private int dp(int value) {
        return CaptureUi.dp(this, value);
    }
}
