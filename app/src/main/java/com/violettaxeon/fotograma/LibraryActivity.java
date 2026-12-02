package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.ThumbnailUtils;
import android.os.Bundle;
import android.util.Log;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LibraryActivity extends ComponentActivity {
    private static final String TAG = "FotogramaLibrary";
    private final ExecutorService images = Executors.newFixedThreadPool(2);
    private final ExecutorService exports = Executors.newSingleThreadExecutor();
    private final Set<File> exporting = new HashSet<>();
    private final LruCache<File, Bitmap> thumbnails = new LruCache<>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(File file, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };
    private PrivateLibrary library;
    private File selected;
    private TextView exportButton;
    private VideoView player;
    private int videoPosition;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        library = new PrivateLibrary(this);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                navigateBack();
            }
        });
        String name = state == null ? null : state.getString("selection");
        if (name != null) {
            for (File file : library.list()) {
                File restored = file;
                if (!name.equals(restored.getName()) && !PrivateLibrary.isVideo(file)) {
                    restored = PrivateLibrary.liveCompanion(file);
                }
                if (name.equals(restored.getName()) && restored.isFile()) {
                    videoPosition = state.getInt("video_position");
                    showItem(restored);
                    return;
                }
            }
        }
        showLibrary();
    }

    private LinearLayout screen(String title, String backLabel) {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(CaptureUi.base(this));
        CaptureUi.fitSystemBars(screen, 12);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        var back = CaptureUi.navigation(this, R.drawable.camera_back, backLabel, this::navigateBack);
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        header.setBackground(CaptureUi.liquidGlass(this, false, true));
        header.setPadding(dp(6), dp(4), dp(6), dp(4));
        TextView heading = CaptureUi.label(this, title, 22, CaptureUi.text(this));
        heading.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        LinearLayout.LayoutParams titleLayout = new LinearLayout.LayoutParams(0, -2, 1);
        titleLayout.setMarginStart(dp(14));
        header.addView(heading, titleLayout);
        screen.addView(header, new LinearLayout.LayoutParams(-1, -2));
        return screen;
    }

    private void showLibrary() {
        releasePlayer();
        selected = null;
        exportButton = null;
        videoPosition = 0;
        LinearLayout screen = screen("Biblioteca", "Volver a cámara");
        File[] captures = library.list();
        if (captures.length == 0) {
            TextView empty = CaptureUi.label(this, "Aquí verás las fotos y videos que captures.",
                    16, CaptureUi.muted(this));
            screen.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            GridView grid = new GridView(this);
            grid.setNumColumns(GridView.AUTO_FIT);
            grid.setColumnWidth(dp(102));
            grid.setVerticalSpacing(dp(8));
            grid.setHorizontalSpacing(dp(8));
            grid.setPadding(0, dp(14), 0, 0);
            grid.setAdapter(new CaptureAdapter(captures));
            grid.setOnItemClickListener((parent, view, position, id) -> showItem(captures[position]));
            screen.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        setContentView(screen);
        CaptureUi.enter(screen, 8);
    }

    private void showItem(File file) {
        releasePlayer();
        selected = file;
        boolean video = PrivateLibrary.isVideo(file);
        File companion = video ? null : PrivateLibrary.liveCompanion(file);
        boolean live = companion != null && companion.isFile();
        LinearLayout screen = screen(video ? "Video" : live ? "Foto Live" : "Foto", "Volver a la Biblioteca");
        FrameLayout preview = new FrameLayout(this);
        preview.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams previewLayout = new LinearLayout.LayoutParams(-1, 0, 1);
        previewLayout.topMargin = dp(12);
        previewLayout.bottomMargin = dp(12);
        screen.addView(preview, previewLayout);

        if (video) {
            player = new VideoView(this);
            preview.addView(player, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            configurePlayer(file);
        } else {
            ImageView photo = new ImageView(this);
            photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            photo.setContentDescription("Foto capturada");
            preview.addView(photo, new FrameLayout.LayoutParams(-1, -1));
            images.execute(() -> {
                Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                runOnUiThread(() -> {
                    if (!isDestroyed() && photo.isAttachedToWindow()) {
                        photo.setImageBitmap(bitmap);
                    }
                });
            });
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        if (live) {
            actions.addView(CaptureUi.control(this, "Ver clip Live", view -> {
                videoPosition = 0;
                showItem(companion);
                player.start();
            }));
        }
        actions.addView(CaptureUi.control(this, "Metadatos", view -> showMetadata(file)));
        screen.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        exportButton = CaptureUi.control(this, "", view -> exportFile(file));
        updateExportButton();
        screen.addView(exportButton, new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);
        CaptureUi.enter(screen.getChildAt(0), 6);
        CaptureUi.enter(actions, 8);
        CaptureUi.enter(exportButton, 8);
    }

    private void showMetadata(File file) {
        images.execute(() -> {
            String text;
            try {
                text = CaptureMetadata.describe(file);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Metadata could not be read", error);
                text = "No se pudieron leer los metadatos";
            }
            String result = text;
            runOnUiThread(() -> {
                if (!isDestroyed() && file.equals(selected)) {
                    CaptureUi.showGlassDialog(new android.app.AlertDialog.Builder(this, R.style.GlassDialogTheme)
                            .setMessage(result), "Metadatos");
                }
            });
        });
    }

    private void configurePlayer(File file) {
        VideoView video = player;
        MediaController controller = new MediaController(this);
        controller.setAnchorView(video);
        video.setMediaController(controller);
        video.setOnPreparedListener(media -> {
            if (video != player) {
                return;
            }
            if (videoPosition > 0) {
                video.seekTo(videoPosition);
            }
            controller.show();
        });
        video.setVideoPath(file.getAbsolutePath());
    }

    private void updateExportButton() {
        boolean active = exporting.contains(selected);
        exportButton.setEnabled(!active);
        exportButton.setText(active ? "Exportando…" : "Exportar a la galería");
    }

    private void exportFile(File file) {
        if (!exporting.add(file)) {
            return;
        }
        updateExportButton();
        exports.execute(() -> {
            String message = "Guardado en la galería del teléfono";
            try {
                PrivateLibrary.export(getContentResolver(), file);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Export failed", error);
                message = "No se pudo exportar el archivo";
            }
            String result = message;
            runOnUiThread(() -> {
                exporting.remove(file);
                if (!isDestroyed()) {
                    if (file.equals(selected)) {
                        updateExportButton();
                    }
                    Toast.makeText(this, result, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void navigateBack() {
        if (selected == null) {
            finish();
        } else {
            showLibrary();
        }
    }

    private void releasePlayer() {
        if (player != null) {
            player.stopPlayback();
            player = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null) {
            videoPosition = player.getCurrentPosition();
            player.pause();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (selected != null) {
            state.putString("selection", selected.getName());
            state.putInt("video_position", player != null ? player.getCurrentPosition() : videoPosition);
        }
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        images.shutdownNow();
        exports.shutdown();
        super.onDestroy();
    }

    private int dp(int value) {
        return CaptureUi.dp(this, value);
    }

    private final class CaptureAdapter extends BaseAdapter {
        private final File[] files;

        CaptureAdapter(File[] files) {
            this.files = files;
        }

        @Override
        public int getCount() {
            return files.length;
        }

        @Override
        public File getItem(int position) {
            return files[position];
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View previous, ViewGroup parent) {
            CaptureTile tile = previous instanceof CaptureTile
                    ? (CaptureTile) previous : new CaptureTile();
            tile.bind(getItem(position), position);
            return tile;
        }
    }

    private final class CaptureTile extends FrameLayout {
        private final ImageView image;
        private final TextView badge;
        private volatile File bound;

        CaptureTile() {
            super(LibraryActivity.this);
            setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, dp(112)));
            setBackground(CaptureUi.liquidGlass(LibraryActivity.this, false, true));
            setClipToOutline(true);
            image = new ImageView(LibraryActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image, new FrameLayout.LayoutParams(-1, -1));
            badge = CaptureUi.label(LibraryActivity.this, "▶", 18, Color.WHITE);
            badge.setBackground(CaptureUi.liquidGlass(LibraryActivity.this, false, false));
            FrameLayout.LayoutParams badgeLayout = new FrameLayout.LayoutParams(dp(32), dp(28),
                    Gravity.BOTTOM | Gravity.END);
            addView(badge, badgeLayout);
        }

        void bind(File file, int position) {
            boolean video = PrivateLibrary.isVideo(file);
            setContentDescription((video ? "Video " : "Foto ") + (position + 1));
            badge.setVisibility(video ? View.VISIBLE : View.GONE);
            bound = file;
            Bitmap cached = thumbnails.get(file);
            image.setImageBitmap(cached);
            if (cached == null) {
                images.execute(() -> loadThumbnail(file, video));
            }
        }

        private void loadThumbnail(File file, boolean video) {
            if (!file.equals(bound)) {
                return;
            }
            try {
                Size size = new Size(dp(160), dp(160));
                Bitmap bitmap = video ? ThumbnailUtils.createVideoThumbnail(file, size, null)
                        : ThumbnailUtils.createImageThumbnail(file, size, null);
                thumbnails.put(file, bitmap);
                runOnUiThread(() -> {
                    if (!isDestroyed() && file.equals(bound)) {
                        image.setImageBitmap(bitmap);
                    }
                });
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Thumbnail unavailable", error);
            }
        }
    }
}
