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

import androidx.core.view.ViewCompat;

final class WelcomeScreen extends LinearLayout {
    WelcomeScreen(Context context, Runnable onContinue) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(CaptureUi.base(getContext()));
        CaptureUi.fitSystemBars(this, 18);

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        addView(scroll, new LayoutParams(-1, 0, 1));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        content.setPadding(0, dp(8), 0, dp(12));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.mipmap.ic_launcher);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        content.addView(icon, new LayoutParams(dp(56), dp(56)));

        TextView title = text(R.string.welcome_title, 30, CaptureUi.text(getContext()), true);
        LayoutParams titleLayout = new LayoutParams(-1, -2);
        titleLayout.topMargin = dp(12);
        titleLayout.bottomMargin = dp(18);
        content.addView(title, titleLayout);

        addSection(content, R.string.welcome_camera_title, R.string.welcome_camera_body);
        addSection(content, R.string.welcome_filters_title, R.string.welcome_filters_body);
        addSection(content, R.string.welcome_library_title, R.string.welcome_library_body);

        TextView action = CaptureUi.control(context, context.getString(R.string.welcome_open_camera),
                view -> {
                    view.setEnabled(false);
                    onContinue.run();
                });
        action.setTextSize(16);
        action.setTextColor(CaptureUi.base(getContext()));
        action.setMinHeight(dp(54));
        action.setBackground(new RippleDrawable(ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.base(context), 0x30)),
                CaptureUi.rounded(context, CaptureUi.accent(getContext()), Color.TRANSPARENT, 20), null));
        LayoutParams actionLayout = new LayoutParams(-1, -2);
        actionLayout.topMargin = dp(10);
        addView(action, actionLayout);
    }

    private void addSection(LinearLayout content, int title, int description) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setPadding(dp(15), dp(12), dp(15), dp(12));
        card.setBackground(CaptureUi.materialContainer(getContext(), false, true));

        card.addView(text(title, 17, CaptureUi.accent(getContext()), true), new LayoutParams(-1, -2));
        TextView body = text(description, 15, CaptureUi.text(getContext()), false);
        body.setLineSpacing(dp(3), 1f);
        LayoutParams bodyLayout = new LayoutParams(-1, -2);
        bodyLayout.topMargin = dp(5);
        card.addView(body, bodyLayout);

        LayoutParams cardLayout = new LayoutParams(-1, -2);
        cardLayout.bottomMargin = dp(10);
        content.addView(card, cardLayout);
    }

    private TextView text(int resource, int size, int color, boolean heading) {
        TextView label = CaptureUi.label(getContext(), getContext().getText(resource), size, color);
        label.setGravity(Gravity.START);
        if (heading) {
            label.setTypeface(android.graphics.Typeface.create(label.getResources().getFont(R.font.roboto_flex), 700, false));
            ViewCompat.setAccessibilityHeading(label, true);
        }
        return label;
    }

    private int dp(int size) {
        return CaptureUi.dp(getContext(), size);
    }
}
