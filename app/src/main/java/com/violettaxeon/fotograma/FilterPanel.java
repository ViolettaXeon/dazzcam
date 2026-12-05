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
    private final TextView expand;
    private final View handle;
    private final android.widget.EditText search;
    private final LinearLayout content;
    private final Consumer<CaptureFilter> selection;
    private final int columns;
    private CaptureFilter current;
    private boolean selectable = true;
    private boolean expanded;
    private final EnumMap<CaptureFilter, View> photoTiles = new EnumMap<>(CaptureFilter.class);

    FilterPanel(Context context, Runnable back, Runnable resize, Consumer<CaptureFilter> selection) {
        super(context);
        this.selection = selection;
        setVisibility(GONE);
        setOrientation(VERTICAL);
        setPadding(dp(10), dp(5), dp(10), dp(8));
        setBackground(CaptureUi.materialContainer(context, false, true));

        handle = createHandle(resize);
        addView(handle, new LayoutParams(-1, dp(30)));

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
        expand = CaptureUi.control(context, "Ampliar", view -> resize.run());
        header.addView(expand);
        addView(header, new LayoutParams(-1, -2));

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
        addSection("");
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                addSection(text.toString().trim().toLowerCase(java.util.Locale.ROOT));
                scroll.scrollTo(0, 0);
            }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
    }

    private View createHandle(Runnable resize) {
        var target = new android.widget.FrameLayout(getContext());
        var grip = new View(getContext());
        grip.setBackground(CaptureUi.rounded(getContext(), CaptureUi.muted(getContext()),
                Color.TRANSPARENT, 4));
        target.addView(grip, new android.widget.FrameLayout.LayoutParams(dp(36), dp(4), Gravity.CENTER));
        target.setContentDescription("Ampliar filtros");
        target.setFocusable(true);
        target.setOnClickListener(view -> resize.run());
        target.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();

            @Override public boolean onTouch(View view, android.view.MotionEvent event) {
                float direction = expanded ? 1f : -1f;
                switch (event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN -> {
                        downY = event.getRawY();
                        view.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    case android.view.MotionEvent.ACTION_MOVE -> {
                        float distance = Math.max(0f, direction * (event.getRawY() - downY));
                        grip.animate().cancel();
                        grip.setTranslationY(direction * Math.min(dp(10), distance / 4f));
                    }
                    case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        grip.animate().translationY(0f).setDuration(130).start();
                        view.getParent().requestDisallowInterceptTouchEvent(false);
                        float distance = event.getRawY() - downY;
                        if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                                && (Math.abs(distance) <= slop || direction * distance >= dp(28))) {
                            view.performClick();
                        }
                    }
                    default -> { }
                }
                return true;
            }
        });
        return target;
    }

    void setExpanded(boolean expanded) {
        this.expanded = expanded;
        expand.setText(expanded ? "Reducir" : "Ampliar");
        handle.setContentDescription(expanded ? "Reducir filtros" : "Ampliar filtros");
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

    void show(CaptureFilter photo) {
        update(photo, true);
        scroll.scrollTo(0, 0);
        setVisibility(VISIBLE);
    }

    void update(CaptureFilter photo, boolean canSelect) {
        current = photo;
        selectable = canSelect;
        updateTiles(photoTiles, photo, canSelect);
    }

    private void addSection(String query) {
        content.removeAllViews();
        photoTiles.clear();
        Context context = getContext();
        var section = CaptureUi.label(context, context.getString(R.string.filter_photo_section), 13, CaptureUi.accent(context));
        section.setGravity(Gravity.START);
        section.setTypeface(android.graphics.Typeface.create(section.getResources().getFont(R.font.roboto_flex), 700, false));
        section.setPadding(dp(4), dp(9), 0, dp(6));
        ViewCompat.setAccessibilityHeading(section, true);
        content.addView(section, new LayoutParams(-1, -2));

        CaptureFilter[] filters = java.util.Arrays.stream(CaptureFilter.values())
                .filter(filter -> filter.label.toLowerCase(java.util.Locale.ROOT).contains(query))
                .toArray(CaptureFilter[]::new);
        if (filters.length == 0) {
            content.addView(CaptureUi.label(context, "No hay filtros con ese nombre", 14, CaptureUi.muted(context)));
        }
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
                    photoTiles.put(filter, tile);
                } else {
                    row.addView(new View(context), tileLayout);
                }
            }
        }
        updateTiles(photoTiles, current, selectable);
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
