package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;

import androidx.activity.ComponentActivity;
import androidx.core.view.WindowCompat;

public final class CameraSettingsActivity extends ComponentActivity {
    static final String ASPECT = "photo_aspect";
    static final String QUALITY = "video_quality";
    static final String VIDEO_HDR = "video_hdr";
    static final String HDR = "photo_hdr";
    static final String GRID = "assistance_grid";
    static final String LEVEL = "horizon_level";
    static final String LIVE = "live_photo";
    static final String LOCATION = "capture_location";

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("camera_settings", Context.MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        var prefs = preferences(this);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(CaptureUi.base(this));
        CaptureUi.fitSystemBars(screen, 16);
        var title = CaptureUi.label(this, "Configuración", 28, CaptureUi.text(this));
        title.setGravity(Gravity.START);
        screen.addView(title);
        ScrollView scroll = new ScrollView(this);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(fields);
        Spinner aspect = option(fields, "Proporción de foto", prefs.getInt(ASPECT, 0),
                "4:3", "16:9", "1:1", "Visor completo");
        var qualities = getIntent().getStringArrayExtra("qualities");
        if (qualities == null) qualities = new String[]{"Automática"};
        String selectedQuality = prefs.getString(QUALITY, "Automática");
        int qualityIndex = Math.max(0, java.util.Arrays.asList(qualities).indexOf(selectedQuality));
        Spinner quality = option(fields, "Calidad de video · lente actual", qualityIndex, qualities);
        boolean hdrAvailable = getIntent().getBooleanExtra("hdr_available", false);
        Spinner hdr = option(fields, hdrAvailable ? "HDR de foto · compatible con este lente"
                : "HDR de foto · no disponible con este lente", prefs.getInt(HDR, 0),
                "Desactivado", "Usar HDR cuando esté disponible");
        boolean videoHdrAvailable = getIntent().getBooleanExtra("video_hdr_available", false);
        Spinner videoHdr = option(fields, videoHdrAvailable ? "HDR de video · HLG compatible"
                : "HDR de video · HLG no disponible con este lente", prefs.getInt(VIDEO_HDR, 0),
                "Desactivado", "HLG de 10 bits con filtro Original");
        Spinner grid = option(fields, "Cuadrícula", prefs.getInt(GRID, 1),
                "Desactivada", "Regla de tercios", "3 × 4", "4 × 4");
        Switch level = toggle(fields, "Nivelador", prefs.getBoolean(LEVEL, false));
        Switch live = toggle(fields, "Foto Live · clip alrededor de la captura", prefs.getBoolean(LIVE, false));
        Switch location = toggle(fields, "Incluir ubicación aproximada", prefs.getBoolean(LOCATION, false));
        String[] availableQualities = qualities;
        screen.addView(CaptureUi.control(this, "Guardar ajustes", view -> {
            prefs.edit().putInt(ASPECT, aspect.getSelectedItemPosition())
                    .putString(QUALITY, availableQualities[quality.getSelectedItemPosition()])
                    .putInt(HDR, hdr.getSelectedItemPosition())
                    .putInt(VIDEO_HDR, videoHdr.getSelectedItemPosition()).putInt(GRID, grid.getSelectedItemPosition())
                    .putBoolean(LEVEL, level.isChecked()).putBoolean(LIVE, live.isChecked())
                    .putBoolean(LOCATION, location.isChecked()).apply();
            setResult(RESULT_OK);
            finish();
        }), new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);
    }

    private Spinner option(LinearLayout parent, String heading, int value, String... options) {
        var label = CaptureUi.label(this, heading, 15, CaptureUi.accent(this));
        label.setGravity(Gravity.START);
        label.setPadding(0, CaptureUi.dp(this, 16), 0, 0);
        parent.addView(label);
        Spinner spinner = new Spinner(this);
        spinner.setContentDescription(heading);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, options));
        spinner.setMinimumHeight(CaptureUi.dp(this, 48));
        spinner.setSelection(Math.max(0, Math.min(options.length - 1, value)));
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
        return spinner;
    }

    private Switch toggle(LinearLayout parent, String label, boolean checked) {
        Switch toggle = new Switch(this);
        toggle.setText(label);
        toggle.setTextColor(CaptureUi.text(this));
        toggle.setChecked(checked);
        toggle.setMinHeight(CaptureUi.dp(this, 52));
        parent.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        return toggle;
    }
}
