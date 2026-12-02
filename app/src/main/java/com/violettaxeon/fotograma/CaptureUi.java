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
    private CaptureUi() {}

    static int base(Context context) { return context.getColor(R.color.ui_background); }
    static int surface(Context context) { return context.getColor(R.color.ui_surface); }
    static int raised(Context context) { return context.getColor(R.color.ui_surface_raised); }
    static int text(Context context) { return context.getColor(R.color.ui_text); }
    static int muted(Context context) { return context.getColor(R.color.ui_muted); }
    static int outline(Context context) { return context.getColor(R.color.ui_outline); }
    static int accent(Context context) { return context.getColor(R.color.ui_accent); }
    static int selected(Context context) { return context.getColor(R.color.ui_accent_container); }

    static int withAlpha(int color, int alpha) {
        return androidx.core.graphics.ColorUtils.setAlphaComponent(color, alpha);
    }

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
        int highlight = active ? accent(context) : muted(context);
        int[] colors = panel ? new int[]{withAlpha(raised(context), 0xb0),
                withAlpha(base(context), 0x9a), withAlpha(surface(context), 0xc5)}
                : new int[]{withAlpha(highlight, 0x55),
                withAlpha(active ? selected(context) : surface(context), 0xba),
                withAlpha(raised(context), 0xc6)};
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        glass.setCornerRadius(dp(context, panel ? 25 : 22));
        glass.setStroke(dp(context, 1), withAlpha(highlight, active ? 0xff : 0x9b));
        return glass;
    }

    static TextView control(Context context, CharSequence text, View.OnClickListener action) {
        TextView button = label(context, text, 13, text(context));
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(context, 48));
        button.setPadding(dp(context, 13), 0, dp(context, 13), 0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(accent(context), 0x38)),
                liquidGlass(context, false, false), null));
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
