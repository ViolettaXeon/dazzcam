package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import java.util.EnumMap;
import java.util.function.Consumer;

final class FilterPanel extends LinearLayout {
    private final ScrollView scroll;
    private final HeaderGesture gestureHeader;
    private final android.widget.EditText search;
    private final LinearLayout content;
    private final Consumer<CaptureFilter> selection;
    private final int columns;
    private CaptureFilter current;
    private boolean selectable = true;
    private boolean expanded;
    private boolean video;
    private final EnumMap<CaptureFilter, View> tiles = new EnumMap<>(CaptureFilter.class);

    FilterPanel(Context context, Runnable back, Runnable resize, Consumer<CaptureFilter> selection) {
        super(context);
        this.selection = selection;
        setVisibility(GONE);
        setOrientation(VERTICAL);
        setPadding(dp(10), dp(5), dp(10), dp(8));
        setBackground(CaptureUi.materialContainer(context, false, true));

        gestureHeader = new HeaderGesture(context, resize);
        addView(gestureHeader, new LayoutParams(-1, -2));

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        var previous = CaptureUi.navigation(context, R.drawable.camera_back,
                context.getText(R.string.camera_options_back), back);
        header.addView(previous, new LayoutParams(dp(48), dp(48)));
        var title = CaptureUi.label(context, context.getString(R.string.filter_title), 18, CaptureUi.text(context));
        title.setGravity(Gravity.START);
        title.setTypeface(android.graphics.Typeface.create(title.getResources().getFont(R.font.roboto_flex), 700, false));
        ViewCompat.setAccessibilityHeading(title, true);
        var titleLayout = new LayoutParams(0, -2, 1f);
        titleLayout.setMarginStart(dp(10));
        header.addView(title, titleLayout);
        gestureHeader.addView(header, new LayoutParams(-1, -2));

        search = new android.widget.EditText(context);
        search.setSingleLine();
        search.setHint("Buscar filtros");
        search.setVisibility(GONE);
        addView(search, new LayoutParams(-1, -2));

        scroll = new ScrollView(context);
        scroll.setPadding(0, dp(5), 0, dp(2));
        scroll.setClipToPadding(false);
        addView(scroll, new LayoutParams(-1, dp(180)));
        content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        columns = getResources().getConfiguration().screenWidthDp > 540 ? 4 : 3;
        rebuildSections("");
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                rebuildSections(text.toString().trim().toLowerCase(java.util.Locale.ROOT));
                scroll.scrollTo(0, 0);
            }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
    }

    private final class HeaderGesture extends LinearLayout {
        private final int slop;
        private float downX, downY;
        private boolean dragging;

        HeaderGesture(Context context, Runnable resize) {
            super(context);
            setOrientation(VERTICAL);
            slop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
            setFocusable(true);
            setContentDescription("Ampliar filtros");
            setOnClickListener(view -> resize.run());

            var gripArea = new android.widget.FrameLayout(context);
            View grip = new View(context);
            grip.setBackground(CaptureUi.rounded(context, CaptureUi.muted(context), Color.TRANSPARENT, 4));
            gripArea.addView(grip, new android.widget.FrameLayout.LayoutParams(dp(36), dp(4), Gravity.CENTER));
            addView(gripArea, new LayoutParams(-1, dp(30)));
        }

        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN -> {
                    downX = event.getRawX();
                    downY = event.getRawY();
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                case android.view.MotionEvent.ACTION_MOVE -> {
                    if (isDrag(event)) {
                        dragging = true;
                        return true;
                    }
                }
                case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                        getParent().requestDisallowInterceptTouchEvent(false);
                default -> { }
            }
            return false;
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            float dy = event.getRawY() - downY;
            View movingPanel = expanded ? FilterPanel.this : (View) FilterPanel.this.getParent();
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_MOVE -> {
                    dragging |= isDrag(event);
                    if (dragging) {
                        float direction = expanded ? 1f : -1f;
                        movingPanel.animate().cancel();
                        movingPanel.setTranslationY(direction
                                * Math.min(dp(30), Math.max(0f, direction * dy) * .45f));
                    }
                }
                case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    getParent().requestDisallowInterceptTouchEvent(false);
                    boolean tap = !dragging && Math.abs(dy) <= slop
                            && Math.abs(event.getRawX() - downX) <= slop;
                    boolean resize = event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                            && (tap || dragging && (expanded ? dy : -dy) >= dp(28));
                    dragging = false;
                    if (resize) performClick();
                    else movingPanel.animate().translationY(0f).setDuration(180)
                            .setInterpolator(CameraPanelSurface.revealInterpolator()).start();
                }
                default -> { }
            }
            return true;
        }

        private boolean isDrag(android.view.MotionEvent event) {
            float dy = event.getRawY() - downY;
            return (expanded ? dy : -dy) > Math.max(slop, Math.abs(event.getRawX() - downX));
        }
    }

    ScrollView scrollContent() {
        return scroll;
    }

    void setExpansionProgress(float progress) {
        search.setAlpha(progress);
        scroll.setTranslationY(-search.getHeight() * (1f - progress));
    }

    void resetMotion() {
        animate().cancel();
        setTranslationX(0f);
        setTranslationY(0f);
        setClipBounds(null);
        setExpansionProgress(1f);
    }

    void setExpanded(boolean expanded) {
        this.expanded = expanded;
        gestureHeader.setContentDescription(expanded ? "Reducir filtros" : "Ampliar filtros");
        search.setVisibility(expanded ? VISIBLE : GONE);
        if (!expanded) search.setText("");
        if (expanded) scroll.setLayoutParams(new LayoutParams(-1, 0, 1f));
        else scroll.setLayoutParams(new LayoutParams(-1, dp(180)));
    }

    void fitHeight(int screenHeight) {
        if (expanded) return;
        int height = Math.max(dp(76), Math.min(dp(300), screenHeight * 43 / 100 - dp(55)));
        var layout = scroll.getLayoutParams();
        if (layout.height == height) return;
        layout.height = height;
        scroll.setLayoutParams(layout);
    }

    void show(CaptureFilter filter, boolean video) {
        if (this.video != video) {
            this.video = video;
            rebuildSections(search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT));
        }
        update(filter, true);
        scroll.scrollTo(0, 0);
        setVisibility(VISIBLE);
    }

    void update(CaptureFilter photo, boolean canSelect) {
        current = photo;
        selectable = canSelect;
        updateTiles(tiles, photo, canSelect);
    }

    private void rebuildSections(String query) {
        content.removeAllViews();
        tiles.clear();
        Context context = getContext();
        addSection(video ? R.string.filter_video_section : R.string.filter_photo_section, query, false);
        addSection(R.string.filter_lana_section, query, true);
        if (tiles.isEmpty()) {
            content.addView(CaptureUi.label(context, "No hay filtros con ese nombre", 14, CaptureUi.muted(context)));
        }
        updateTiles(tiles, current, selectable);
    }

    private void addSection(int title, String query, boolean shared) {
        Context context = getContext();
        String label = context.getString(title);
        boolean matchesSection = label.toLowerCase(java.util.Locale.ROOT).contains(query);
        CaptureFilter[] filters = java.util.Arrays.stream(CaptureFilter.values())
                .filter(filter -> shared ? filter.look != null
                        : filter.look == null && (video ? filter.supportsVideo() : !filter.videoOnly))
                .filter(filter -> matchesSection || filter.label.toLowerCase(java.util.Locale.ROOT).contains(query))
                .toArray(CaptureFilter[]::new);
        if (filters.length == 0) return;

        var section = CaptureUi.label(context, label, 13, CaptureUi.accent(context));
        section.setGravity(Gravity.START);
        section.setTypeface(android.graphics.Typeface.create(section.getResources().getFont(R.font.roboto_flex), 700, false));
        section.setPadding(dp(4), dp(9), 0, dp(6));
        ViewCompat.setAccessibilityHeading(section, true);
        content.addView(section, new LayoutParams(-1, -2));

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
                    View tile = tile(filter, () -> selection.accept(filter));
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
        View art;
        if (filter.icon == 0) {
            art = new FilterCameraArt(context, filter);
        } else {
            var icon = new ImageView(context);
            icon.setImageResource(filter.icon);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(0, dp(4), 0, dp(4));
            art = icon;
        }
        art.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(art, new LayoutParams(-1, dp(48)));
        TextView label = CaptureUi.label(context, filter.label, 12, CaptureUi.text(context));
        label.setTypeface(android.graphics.Typeface.create(label.getResources().getFont(R.font.roboto_flex), 700, false));
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(label, new LayoutParams(-1, -2));
        tile.setOnClickListener(view -> onClick.run());
        CaptureUi.pressMotion(tile);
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
