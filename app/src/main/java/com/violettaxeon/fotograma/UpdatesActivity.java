package com.violettaxeon.fotograma;

import android.Manifest;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.WindowCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class UpdatesActivity extends ComponentActivity {
    private final ExecutorService requests = Executors.newSingleThreadExecutor();
    private final androidx.activity.result.ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                setNotifications(granted);
                if (!granted) toast("Permite las notificaciones para recibir avisos");
            });
    private MaterialSwitch notifications;
    private TextView latest;
    private TextView downloadPercentage;
    private com.google.android.material.progressindicator.LinearProgressIndicator downloadProgress;
    private TextView badge;
    private MaterialButton check, notes, download;
    private UpdateFeed.Release available;
    private boolean downloading;
    private long attemptedCode;
    private final androidx.activity.result.ActivityResultLauncher<Intent> installPermission =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (getPackageManager().canRequestPackageInstalls()) download();
                else toast("Android requiere permitir instalaciones desde Fotograma");
            });
    private int requestId;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) attemptedCode = state.getLong("attempted");
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        var screen = column();
        screen.setBackgroundColor(CaptureUi.base(this));
        CaptureUi.fitSystemBars(screen, 16);
        screen.addView(CaptureUi.navigation(this, R.drawable.camera_back,
                getText(R.string.camera_options_back), this::finish), new LinearLayout.LayoutParams(dp(48), dp(48)));
        var scroll = new ScrollView(this);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        var content = column();
        content.setPadding(0, dp(18), 0, dp(24));
        scroll.addView(content);
        text(content, "Actualizaciones", 34, true);
        text(content, "Versiones y notas de Fotograma", 16, false);

        var versionCard = card(content);
        var current = new LinearLayout(this);
        current.setGravity(Gravity.CENTER_VERTICAL);
        versionCard.addView(current, new LinearLayout.LayoutParams(-1, -2));
        var versionInfo = column();
        current.addView(versionInfo, new LinearLayout.LayoutParams(0, -2, 1f));
        text(versionInfo, "Versión instalada", 14, false);
        text(versionInfo, UpdateFeed.installed(this).versionName, 28, true);
        badge = CaptureUi.label(this, "", 13, CaptureUi.text(this));
        badge.setPadding(dp(12), dp(7), dp(12), dp(7));
        badge.setBackground(CaptureUi.materialContainer(this, true, false));
        current.addView(badge);
        latest = text(versionCard, "", 15, false);
        androidx.core.view.ViewCompat.setAccessibilityLiveRegion(latest, View.ACCESSIBILITY_LIVE_REGION_POLITE);
        downloadProgress = (com.google.android.material.progressindicator.LinearProgressIndicator)
                getLayoutInflater().inflate(R.layout.update_download_progress, versionCard, false);
        versionCard.addView(downloadProgress);
        downloadPercentage = text(versionCard, "", 13, false);
        downloadPercentage.setGravity(Gravity.END);
        downloadPercentage.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        downloadPercentage.setVisibility(View.GONE);
        notes = button(versionCard, "Ver registro de cambios", () -> {
            if (available == null) return;
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Fotograma " + available.version())
                    .setMessage(available.notes().isEmpty() ? "Esta versión no tiene notas." : available.notes())
                    .setPositiveButton("Cerrar", null).show();
        });
        check = button(versionCard, "Buscar actualizaciones", this::search);
        download = button(versionCard, "Descargar actualización", this::download);

        var notices = card(content);
        text(notices, "Notificaciones", 20, true);
        notifications = new MaterialSwitch(this);
        notifications.setText("Avisarme cuando haya una versión nueva");
        notifications.setMinHeight(dp(52));
        notifications.setChecked(UpdateReminder.permitted(this)
                && UpdateFeed.preferences(this).getBoolean("notifications", false));
        notifications.setOnClickListener(view -> {
            if (notifications.isChecked() && !UpdateReminder.permitted(this)) {
                notifications.setChecked(false);
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            } else {
                setNotifications(notifications.isChecked());
            }
        });
        notices.addView(notifications, new LinearLayout.LayoutParams(-1, -2));

        var channels = card(content);
        text(channels, "Canal de actualización", 20, true);
        text(channels, "aftermorning · estable\nmidnightly · experimental", 14, false);
        var group = new MaterialButtonToggleGroup(this);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        var stable = channelButton(group, "aftermorning");
        var experimental = channelButton(group, "midnightly");
        group.check(UpdateFeed.channel(this) == UpdateFeed.Channel.AFTERMORNING ? stable.getId() : experimental.getId());
        group.addOnButtonCheckedListener((parent, id, checked) -> {
            if (!checked) return;
            var channel = id == stable.getId() ? UpdateFeed.Channel.AFTERMORNING : UpdateFeed.Channel.MIDNIGHTLY;
            UpdateFeed.preferences(this).edit().putString("channel", channel.id).apply();
            search();
        });
        channels.addView(group, new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);
        search();
    }

    private void search() {
        var channel = UpdateFeed.channel(this);
        badge.setText(BuildConfig.UPDATE_CHANNEL);
        available = null;
        latest.setText("Buscando en " + channel.id + "…");
        downloadProgress.setVisibility(View.GONE);
        downloadPercentage.setVisibility(View.GONE);
        notes.setEnabled(false);
        download.setVisibility(View.GONE);
        check.setEnabled(false);
        int id = ++requestId;
        requests.execute(() -> {
            try {
                var release = UpdateFeed.latest(channel);
                runOnUiThread(() -> {
                    if (isDestroyed() || id != requestId) return;
                    available = release;
                    check.setEnabled(true);
                    if (release == null) {
                        latest.setText("Aún no hay versiones en " + channel.id);
                        return;
                    }
                    long installed = UpdateFeed.installed(this).getLongVersionCode();
                    boolean newer = release.code() > installed;
                    latest.setText("Última versión · " + release.version()
                            + (newer ? "\nActualización disponible" : release.code() == installed
                            ? "\nTienes la última versión" : "\nTu versión instalada es más reciente"));
                    notes.setEnabled(true);
                    download.setVisibility(newer ? View.VISIBLE : View.GONE);
                    if (newer && attemptedCode != release.code()) {
                        attemptedCode = release.code();
                        download();
                    }
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (isDestroyed() || id != requestId) return;
                    latest.setText("No se pudo consultar GitHub. Inténtalo de nuevo.");
                    check.setEnabled(true);
                });
            }
        });
    }

    private void download() {
        var release = available;
        if (release == null || downloading) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            try {
                installPermission.launch(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException error) {
                toast("Android no permite habilitar el instalador en este dispositivo");
            }
            return;
        }
        downloading = true;
        download.setEnabled(false);
        check.setEnabled(false);
        int id = requestId;
        latest.setText("Descargando Fotograma " + release.version() + "…");
        downloadProgress.setIndeterminate(true);
        downloadProgress.setVisibility(View.VISIBLE);
        requests.execute(() -> {
            java.io.File apk = null;
            String issue = null;
            try {
                apk = UpdateInstaller.download(this, release, percent -> runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing() || id != requestId || percent < 0) return;
                    downloadProgress.setProgressCompat(percent, true);
                    downloadPercentage.setText(java.text.NumberFormat.getPercentInstance().format(percent / 100.0));
                    downloadPercentage.setVisibility(View.VISIBLE);
                    if (percent == 100) latest.setText("Verificando la firma del APK…");
                }));
            } catch (Exception error) {
                android.util.Log.w("Fotograma", "Download or APK verification failed", error);
                issue = "No se pudo descargar o verificar la actualización.";
            }
            var result = apk;
            var failure = issue;
            runOnUiThread(() -> {
                downloading = false;
                if (isDestroyed()) return;
                download.setEnabled(true);
                check.setEnabled(true);
                if (id != requestId) return;
                downloadProgress.setVisibility(View.GONE);
                downloadPercentage.setVisibility(View.GONE);
                latest.setText(failure == null ? "Fotograma " + release.version() + " listo para instalar" : failure);
                if (result != null) {
                    try {
                        startActivity(UpdateInstaller.intent(this, result));
                    } catch (ActivityNotFoundException | SecurityException error) {
                        toast("No se pudo abrir el instalador de Android");
                    }
                }
            });
        });
    }

    private void setNotifications(boolean enable) {
        boolean enabled = UpdateReminder.setEnabled(this, enable);
        notifications.setChecked(enabled);
        if (enable && !enabled) toast("No se pudieron programar los avisos");
    }

    private LinearLayout column() {
        var layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout card(LinearLayout parent) {
        var card = column();
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(CaptureUi.materialContainer(this, false, true));
        var layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(18);
        parent.addView(card, layout);
        return card;
    }

    private TextView text(LinearLayout parent, String label, int size, boolean heading) {
        var text = CaptureUi.label(this, label, size, heading ? CaptureUi.text(this) : CaptureUi.muted(this));
        text.setGravity(Gravity.START);
        if (heading) text.setTypeface(android.graphics.Typeface.create(getResources().getFont(R.font.roboto_flex), 700, false));
        var layout = new LinearLayout.LayoutParams(-1, -2);
        layout.bottomMargin = dp(6);
        parent.addView(text, layout);
        return text;
    }

    private MaterialButton button(LinearLayout parent, String label, Runnable action) {
        var button = new MaterialButton(this);
        button.setText(label);
        button.setOnClickListener(view -> action.run());
        parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private MaterialButton channelButton(MaterialButtonToggleGroup parent, String label) {
        var button = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setId(View.generateViewId());
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setMinWidth(0);
        parent.addView(button, new LinearLayout.LayoutParams(0, -2, 1f));
        return button;
    }

    private int dp(int units) { return CaptureUi.dp(this, units); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("attempted", attemptedCode);
    }

    @Override protected void onDestroy() {
        requests.shutdownNow();
        super.onDestroy();
    }
}
