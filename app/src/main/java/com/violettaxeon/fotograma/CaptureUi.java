package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

final class CaptureUi {
    static final int BASE = 0xff101518;
    static final int TEXT = 0xffeff7f3;
    static final int MUTED = 0xffacbfba;
    static final int MINT = 0xffb6f2db;

    private CaptureUi() {}

    static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    static void fitSystemBars(View view, int padding) {
        ViewCompat.setOnApplyWindowInsetsListener(view, (target, insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int gap = dp(target.getContext(), padding);
            target.setPadding(bars.left + gap, bars.top + gap, bars.right + gap, bars.bottom + gap);
            return insets;
        });
    }

    static GradientDrawable rounded(Context context, int color, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        if (border != Color.TRANSPARENT) {
            shape.setStroke(dp(context, 1), border);
        }
        return shape;
    }

    static TextView label(Context context, CharSequence text, int size, int color) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(size);
        label.setGravity(Gravity.CENTER);
        return label;
    }

    static GradientDrawable liquidGlass(Context context, boolean active, boolean panel) {
        int[] colors = panel ? new int[]{0xb03a5257, 0x9a151e26, 0xc517272b}
                : active ? new int[]{0xe2c7f9e9, 0xba78d6bf, 0xe2b7f4df}
                : new int[]{0xc275949a, 0x94222c37, 0xc6324e56};
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        glass.setCornerRadius(dp(context, panel ? 25 : 22));
        glass.setStroke(dp(context, 1), active ? 0xffd3fff3 : 0x9bc9e8e5);
        return glass;
    }

    static TextView control(Context context, CharSequence text, View.OnClickListener action) {
        TextView button = label(context, text, 13, TEXT);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(context, 48));
        button.setPadding(dp(context, 13), 0, dp(context, 13), 0);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x66758d90, 0xba253035});
        glass.setCornerRadius(dp(context, 22));
        glass.setStroke(dp(context, 1), 0x74d2e1dd);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x38b6f2db), glass, null));
        button.setOnClickListener(action);
        button.setFocusable(true);
        ViewCompat.setAccessibilityDelegate(button, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        return button;
    }
}
