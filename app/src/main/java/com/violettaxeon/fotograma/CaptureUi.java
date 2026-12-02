package com.violettaxeon.fotograma;

import android.animation.AnimatorInflater;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.LinearLayout;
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
        int[] colors = panel ? new int[]{withAlpha(raised(context), 0xd0),
                withAlpha(surface(context), 0xa8), withAlpha(base(context), 0xc0),
                withAlpha(raised(context), 0xca)}
                : new int[]{withAlpha(highlight, 0x56),
                withAlpha(active ? selected(context) : surface(context), 0xd8),
                withAlpha(base(context), 0xc5), withAlpha(raised(context), 0xd2)};
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        glass.setCornerRadius(dp(context, panel ? 25 : 22));
        glass.setStroke(dp(context, 1), withAlpha(highlight, active ? 0xff : 0x9b));
        return glass;
    }

    static ImageButton navigation(Context context, int glyph, CharSequence label, Runnable action) {
        ImageButton button = new ImageButton(context);
        button.setImageResource(glyph);
        button.setContentDescription(label);
        button.setScaleType(ImageButton.ScaleType.CENTER);
        button.setPadding(0, 0, 0, 0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(accent(context), 0x38)),
                liquidGlass(context, false, false), null));
        button.setOnClickListener(view -> action.run());
        pressMotion(button);
        return button;
    }

    static void pressMotion(View view) {
        view.setStateListAnimator(AnimatorInflater.loadStateListAnimator(view.getContext(), R.animator.glass_press));
    }

    static void enter(View view, int offset) {
        view.animate().cancel();
        view.setAlpha(1f);
        view.setTranslationY(0f);
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), offset));
        view.animate().alpha(1f).translationY(0f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    static void showGlassDialog(AlertDialog.Builder builder, CharSequence title) {
        Context context = builder.getContext();
        AlertDialog dialog = builder.create();
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(context, 20), dp(context, 12), dp(context, 12), 0);
        TextView heading = label(context, title, 19, text(context));
        heading.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        ViewCompat.setAccessibilityHeading(heading, true);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        var close = navigation(context, R.drawable.camera_controls_close,
                context.getText(R.string.camera_close), dialog::dismiss);
        header.addView(close, new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        dialog.setCustomTitle(header);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new InsetDrawable(liquidGlass(context, false, true), dp(context, 14)));
            window.setWindowAnimations(R.style.GlassDialogMotion);
            if (Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(dp(context, 22));
        }
        dialog.show();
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
        pressMotion(button);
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
