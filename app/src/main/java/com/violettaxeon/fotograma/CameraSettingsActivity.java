package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;

import java.util.Arrays;
import java.util.function.IntConsumer;

public final class CameraSettingsActivity extends ComponentActivity {
    static final String ASPECT = "photo_aspect";
    static final String QUALITY = "video_quality";
    static final String VIDEO_HDR = "video_hdr";
    static final String VIDEO_FPS = "video_fps";
    static final String HDR = "photo_hdr";
    static final String GRID = "assistance_grid";
    static final String LEVEL = "horizon_level";
    static final String LIVE_MODE = "live_photo_mode";
    static final int LIVE_OFF = 0, LIVE_AUTO = 1, LIVE_ALWAYS = 2;

    static int liveMode(SharedPreferences prefs) {
        return prefs.getInt(LIVE_MODE, prefs.getBoolean("live_photo", false) ? LIVE_ALWAYS : LIVE_OFF);
    }
    static final String LOCATION = "capture_location";

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("camera_settings", Context.MODE_PRIVATE);
    }

    private static final String DRAFT = "settings_draft";
    private static final String AUTO_QUALITY = "Automática";
    private Bundle draft;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        draft = state != null ? state.getBundle(DRAFT) : null;
        if (draft == null) draft = readPreferences();

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(CaptureUi.base(this));
        CaptureUi.fitSystemBars(screen, 12);
        screen.addView(createHeader(), new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.camera_settings_scroll);
        scroll.setVerticalScrollBarEnabled(false);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(4), 0, dp(4), dp(16));
        int width = getResources().getConfiguration().screenWidthDp > 584 ? dp(540) : -1;
        scroll.addView(fields, new android.widget.FrameLayout.LayoutParams(width, -2, Gravity.CENTER_HORIZONTAL));

        LinearLayout capture = section(fields, "Captura");
        choice(capture, "Proporción de foto", "↔", "", draft.getInt(ASPECT),
                index -> draft.putInt(ASPECT, index), "4:3", "16:9", "1:1", "Visor completo");
        choice(capture, "HDR de foto", "HDR", getIntent().getBooleanExtra("hdr_available", false)
                        ? "" : "Este lente no ofrece HDR de foto.",
                draft.getInt(HDR), index -> draft.putInt(HDR, index),
                "Desactivado", "Cuando esté disponible");
        choice(capture, "Foto Live", "◎", "Automático guarda un clip cuando hay suficiente luz.",
                draft.getInt(LIVE_MODE), index -> draft.putInt(LIVE_MODE, index),
                "Desactivado", "Automático", "Siempre activo");

        LinearLayout video = section(fields, "Grabación");
        String[] videoQualities = getIntent().getStringArrayExtra("qualities");
        final String[] qualities = videoQualities == null || videoQualities.length == 0
                ? new String[]{AUTO_QUALITY} : videoQualities;
        int qualityIndex = Arrays.asList(qualities).indexOf(draft.getString(QUALITY));
        choice(video, "Calidad de video", "MP4", "Opciones del lente actual.", qualityIndex,
                index -> draft.putString(QUALITY, qualities[index]), qualities);
        choice(video, "HDR de video", "HLG", getIntent().getBooleanExtra("video_hdr_available", false)
                        ? "" : "Este lente no ofrece HLG de 10 bits.",
                draft.getInt(VIDEO_HDR), index -> draft.putInt(VIDEO_HDR, index),
                "Desactivado", "HLG de 10 bits");

        LinearLayout guides = section(fields, "Guías del visor");
        choice(guides, "Cuadrícula", "#", "", draft.getInt(GRID),
                index -> draft.putInt(GRID, index), "Desactivada", "Regla de tercios", "3 × 4", "4 × 4");
        toggle(guides, LEVEL, "Nivelador", "Muestra una guía para alinear el horizonte.");

        LinearLayout metadata = section(fields, "Ubicación");
        toggle(metadata, LOCATION, "Ubicación aproximada", "Guarda la posición en los metadatos de la foto.");

        LinearLayout app = section(fields, "Aplicación");
        app.addView(CaptureUi.control(this, "Actualizaciones", view ->
                startActivity(new android.content.Intent(this, UpdatesActivity.class))),
                new LinearLayout.LayoutParams(-1, -2));

        setContentView(screen);
        CaptureUi.enter(screen, 8);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBundle(DRAFT, draft);
    }

    private Bundle readPreferences() {
        var prefs = preferences(this);
        Bundle values = new Bundle();
        values.putInt(ASPECT, prefs.getInt(ASPECT, 0));
        values.putString(QUALITY, prefs.getString(QUALITY, AUTO_QUALITY));
        values.putInt(HDR, prefs.getInt(HDR, 0));
        values.putInt(VIDEO_HDR, prefs.getInt(VIDEO_HDR, 0));
        values.putInt(GRID, prefs.getInt(GRID, 1));
        values.putBoolean(LEVEL, prefs.getBoolean(LEVEL, false));
        values.putInt(LIVE_MODE, liveMode(prefs));
        values.putBoolean(LOCATION, prefs.getBoolean(LOCATION, false));
        return values;
    }

    private void save() {
        preferences(this).edit()
                .putInt(ASPECT, draft.getInt(ASPECT))
                .putString(QUALITY, draft.getString(QUALITY, AUTO_QUALITY))
                .putInt(HDR, draft.getInt(HDR))
                .putInt(VIDEO_HDR, draft.getInt(VIDEO_HDR))
                .putInt(GRID, draft.getInt(GRID))
                .putBoolean(LEVEL, draft.getBoolean(LEVEL))
                .putInt(LIVE_MODE, draft.getInt(LIVE_MODE))
                .putBoolean(LOCATION, draft.getBoolean(LOCATION))
                .apply();
        setResult(RESULT_OK);
        finish();
    }

    private LinearLayout createHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(2), 0, dp(10));
        var back = CaptureUi.navigation(this, R.drawable.camera_back, getText(R.string.camera_options_back), this::finish);
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));

        TextView title = CaptureUi.label(this, "Configuración", 23, CaptureUi.text(this));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.START);
        ViewCompat.setAccessibilityHeading(title, true);
        var titleLayout = new LinearLayout.LayoutParams(0, -2, 1f);
        titleLayout.setMarginStart(dp(10));
        titleLayout.setMarginEnd(dp(6));
        header.addView(title, titleLayout);

        TextView save = CaptureUi.control(this, "Guardar", view -> save());
        save.setTextColor(CaptureUi.accent(this));
        save.setBackground(new RippleDrawable(ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.accent(this), 0x38)),
                CaptureUi.rounded(this, CaptureUi.selected(this), Color.TRANSPARENT, 18), null));
        header.addView(save);
        return header;
    }

    private LinearLayout section(LinearLayout parent, String name) {
        TextView label = CaptureUi.label(this, name, 14, CaptureUi.accent(this));
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setGravity(Gravity.START);
        label.setPadding(dp(6), dp(17), dp(6), dp(7));
        ViewCompat.setAccessibilityHeading(label, true);
        parent.addView(label, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(CaptureUi.materialContainer(this, false, true));
        card.setClipToOutline(true);
        parent.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    private void choice(LinearLayout card, String name, String mark, String hint, int value,
                        IntConsumer change, String... options) {
        addDivider(card);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(14), dp(10));
        row.setMinimumHeight(dp(62));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(CaptureUi.withAlpha(CaptureUi.accent(this), 0x28)),
                null, CaptureUi.rounded(this, Color.WHITE, Color.TRANSPARENT, 0)));

        TextView badge = CaptureUi.label(this, mark, 10, CaptureUi.accent(this));
        badge.setBackground(CaptureUi.rounded(this, CaptureUi.raised(this), Color.TRANSPARENT, 10));
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(badge, new LinearLayout.LayoutParams(dp(34), dp(34)));

        TextView label = CaptureUi.label(this, "", 15, CaptureUi.text(this));
        label.setGravity(Gravity.START);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        var labelLayout = new LinearLayout.LayoutParams(0, -2, 1f);
        labelLayout.setMarginStart(dp(12));
        labelLayout.setMarginEnd(dp(8));
        row.addView(label, labelLayout);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.camera_expand);
        arrow.setRotation(180);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(20), dp(20)));

        Runnable update = () -> {
            int index = (int) row.getTag();
            String summary = hint.isEmpty() ? options[index] : options[index] + "\n" + hint;
            label.setText(rowText(name, summary));
            row.setContentDescription(name + ", " + summary);
        };
        int initial = Math.max(0, Math.min(value, options.length - 1));
        row.setTag(initial);
        change.accept(initial);
        update.run();
        row.setFocusable(true);
        CaptureUi.pressMotion(row);
        row.setOnClickListener(view -> CaptureUi.showMaterialDialog(new AlertDialog.Builder(this, R.style.ExpressiveDialogTheme)
                .setSingleChoiceItems(options, (int) row.getTag(), (dialog, index) -> {
                    row.setTag(index);
                    change.accept(index);
                    update.run();
                    dialog.dismiss();
                }), name));
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toggle(LinearLayout card, String key, String name, String description) {
        addDivider(card);
        Switch control = new Switch(this);
        control.setText(rowText(name, description));
        control.setTextColor(CaptureUi.text(this));
        control.setTextSize(15);
        control.setSwitchPadding(dp(14));
        control.setPadding(dp(14), dp(11), dp(14), dp(11));
        control.setMinHeight(dp(62));
        control.setChecked(draft.getBoolean(key));
        control.setOnCheckedChangeListener((button, checked) -> draft.putBoolean(key, checked));
        card.addView(control, new LinearLayout.LayoutParams(-1, -2));
    }

    private CharSequence rowText(String title, String description) {
        var text = new SpannableString(title + "\n" + description);
        int start = title.length() + 1;
        text.setSpan(new RelativeSizeSpan(0.87f), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(CaptureUi.muted(this)), start, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    private void addDivider(LinearLayout card) {
        if (card.getChildCount() == 0) return;
        View line = new View(this);
        line.setBackgroundColor(CaptureUi.withAlpha(CaptureUi.outline(this), 44));
        var layout = new LinearLayout.LayoutParams(-1, dp(1));
        layout.setMarginStart(dp(14));
        layout.setMarginEnd(dp(14));
        card.addView(line, layout);
    }

    private int dp(int value) {
        return CaptureUi.dp(this, value);
    }
}
