package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.ClipData;
import android.content.Intent;
import android.widget.ImageButton;
import android.graphics.Color;
import android.media.ThumbnailUtils;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.util.Log;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class LibraryActivity extends ComponentActivity {
    private static final String TAG = "FotogramaLibrary";
    private final ExecutorService images = Executors.newFixedThreadPool(2);
    private final ExecutorService previews = Executors.newSingleThreadExecutor();
    private final ExecutorService exports = Executors.newSingleThreadExecutor();
    private final Set<File> marked = new LinkedHashSet<>();
    private CaptureAdapter adapter;
    private LinearLayout libraryScreen;
    private ListView mosaic;
    private int firstVisibleRow, firstVisibleOffset;
    private Future<?> previewTask;
    private final java.util.Map<File, Float> ratios = new java.util.concurrent.ConcurrentHashMap<>();
    private LinearLayout batchActions;
    private TextView selectionCount;
    private boolean working, cropping;
    private final LruCache<File, Bitmap> thumbnails = new LruCache<>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(File file, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };
    private PrivateLibrary library;
    private File selected;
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
        if (state != null) {
            var names = state.getStringArrayList("marked");
            if (names != null) {
                for (File file : library.list()) if (names.contains(file.getName())) marked.add(file);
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
        if (title != null) {
            header.setBackground(CaptureUi.materialContainer(this, false, true));
            header.setPadding(dp(6), dp(4), dp(6), dp(4));
            TextView heading = CaptureUi.label(this, title, 22, CaptureUi.text(this));
            heading.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            LinearLayout.LayoutParams titleLayout = new LinearLayout.LayoutParams(0, -2, 1);
            titleLayout.setMarginStart(dp(14));
            header.addView(heading, titleLayout);
        }
        screen.addView(header, new LinearLayout.LayoutParams(-1, -2));
        return screen;
    }

    private void showLibrary() {
        cancelPreview();
        releasePlayer();
        selected = null;
        cropping = false;
        videoPosition = 0;
        if (libraryScreen != null) {
            if (!libraryScreen.isAttachedToWindow()) {
                setContentView(libraryScreen);
                if (mosaic != null) mosaic.setSelectionFromTop(firstVisibleRow, firstVisibleOffset);
            }
            return;
        }
        LinearLayout screen = screen("Biblioteca", "Volver a cámara");
        libraryScreen = screen;
        File[] captures = library.list();
        marked.retainAll(java.util.Arrays.asList(captures));
        if (captures.length == 0) {
            TextView empty = CaptureUi.label(this, "Aquí verás las fotos y videos que captures.",
                    16, CaptureUi.muted(this));
            screen.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            mosaic = new ListView(this);
            mosaic.setDivider(null);
            mosaic.setPadding(0, dp(10), 0, 0);
            mosaic.setClipToPadding(false);
            mosaic.setItemsCanFocus(true);
            mosaic.setVerticalScrollBarEnabled(false);
            var rows = new CaptureAdapter();
            adapter = rows;
            mosaic.setAdapter(rows);
            mosaic.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) ->
                    rows.setWidth(r - l));
            screen.addView(mosaic, new LinearLayout.LayoutParams(-1, 0, 1));
            images.execute(() -> {
                List<Capture> tiles = new ArrayList<>(captures.length);
                for (int i = 0; i < captures.length; i++) {
                    if (Thread.currentThread().isInterrupted()) return;
                    File file = captures[i];
                    tiles.add(new Capture(file, ratios.computeIfAbsent(file, LibraryActivity::aspectOf), i));
                }
                runOnUiThread(() -> {
                    if (!isDestroyed() && adapter == rows) rows.setCaptures(tiles);
                });
            });
            batchActions = new LinearLayout(this);
            batchActions.setGravity(Gravity.CENTER_VERTICAL);
            selectionCount = CaptureUi.label(this, "", 14, CaptureUi.text(this));
            batchActions.addView(selectionCount, new LinearLayout.LayoutParams(0, -2, 1));
            addAction(batchActions, R.drawable.library_save, "Exportar selección", () -> exportFiles(List.copyOf(marked)));
            addAction(batchActions, R.drawable.library_delete, "Borrar selección", () -> confirmDelete(List.copyOf(marked)));
            screen.addView(batchActions, new LinearLayout.LayoutParams(-1, -2));
            updateSelection();
        }
        setContentView(screen);
        CaptureUi.enter(screen, 8);
    }

    private void showItem(File file) {
        if (mosaic != null && mosaic.isAttachedToWindow() && mosaic.getChildCount() > 0) {
            firstVisibleRow = mosaic.getFirstVisiblePosition();
            firstVisibleOffset = mosaic.getChildAt(0).getTop() - mosaic.getPaddingTop();
        }
        cancelPreview();
        releasePlayer();
        selected = file;
        cropping = false;
        boolean video = PrivateLibrary.isVideo(file);
        File companion = video ? null : PrivateLibrary.liveCompanion(file);
        boolean live = companion != null && companion.isFile();
        LinearLayout screen = screen(null, "Volver a la Biblioteca");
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
            Bitmap thumbnail = thumbnails.get(file);
            photo.setImageBitmap(thumbnail);
            previewTask = previews.submit(() -> {
                Bitmap bitmap = loadPhoto(file);
                runOnUiThread(() -> {
                    if (!isDestroyed() && photo.isAttachedToWindow()) {
                        if (bitmap != null) photo.setImageBitmap(bitmap);
                        else if (thumbnail == null) {
                            var unavailable = CaptureUi.label(this, "Vista previa no disponible", 15, CaptureUi.muted(this));
                            preview.addView(unavailable, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
                        }
                    } else if (bitmap != null) bitmap.recycle();
                });
            });
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        if (live) addAction(actions, R.drawable.library_play, "Ver clip Live", () -> {
            videoPosition = 0;
            showItem(companion);
            player.start();
        });
        addAction(actions, R.drawable.library_save, "Guardar en la galería", () -> exportFiles(List.of(file)));
        addAction(actions, R.drawable.library_share, "Compartir", () -> share(file));
        if (!video && PhotoFormat.of(file) != PhotoFormat.RAW) addAction(actions, R.drawable.library_crop, "Recortar", () -> showCrop(file));
        addAction(actions, R.drawable.library_delete, "Borrar", () -> confirmDelete(List.of(file)));
        screen.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);
        CaptureUi.enter(actions, 8);
    }

    private void addAction(LinearLayout row, int icon, String label, Runnable action) {
        ImageButton button = CaptureUi.navigation(this, icon, label, () -> {
            if (!working) action.run();
        });
        button.setTooltipText(label);
        var params = new LinearLayout.LayoutParams(dp(46), dp(46));
        params.setMarginStart(dp(4));
        params.setMarginEnd(dp(4));
        row.addView(button, params);
    }

    private void share(File file) {
        working = true;
        var policy = CaptureMetadata.ExportPolicy.current(this);
        exports.execute(() -> {
            try {
                File shared = policy.prepare(file, new File(getCacheDir(), "shared-photos"));
                runOnUiThread(() -> {
                    working = false;
                    if (isDestroyed() || isFinishing()) return;
                    var uri = FileProvider.getUriForFile(this, getPackageName() + ".library", shared);
                    Intent send = new Intent(Intent.ACTION_SEND).setType(PrivateLibrary.mime(shared))
                            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    send.setClipData(ClipData.newRawUri(file.getName(), uri));
                    startActivity(Intent.createChooser(send, "Compartir"));
                });
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Share preparation failed", error);
                runOnUiThread(() -> {
                    working = false;
                    if (!isDestroyed()) toast(PhotoFormat.of(file) == PhotoFormat.RAW
                            ? "El DNG requiere conservar los datos de cámara y captura en EXIF."
                            : "No se pudo preparar la foto para compartir");
                });
            }
        });
    }

    private Bitmap loadPhoto(File file) {
        try {
            return loadPhoto(file, 1600);
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Photo preview unavailable", error);
            return null;
        }
    }

    private static Bitmap loadPhoto(File file, int edge) throws IOException {
        try {
            return FilmPhoto.readUpright(file, edge);
        } catch (IOException error) {
            if (PhotoFormat.of(file) != PhotoFormat.RAW) throw error;
            return new ExifInterface(file).getThumbnailBitmap();
        }
    }

    private void showCrop(File file) {
        cancelPreview();
        cropping = true;
        LinearLayout screen = screen(null, "Cancelar recorte");
        PhotoCropView crop = new PhotoCropView(this);
        screen.addView(crop, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView save = CaptureUi.control(this, "Guardar copia", view -> {
            if (working || !crop.hasPhoto()) return;
            var bounds = crop.selection();
            working = true;
            saveCrop(file, bounds);
        });
        save.setEnabled(false);
        screen.addView(save, new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);
        previewTask = previews.submit(() -> {
            Bitmap bitmap = loadPhoto(file);
            runOnUiThread(() -> {
                if (!isDestroyed() && crop.isAttachedToWindow() && bitmap != null) {
                    crop.setPhoto(bitmap);
                    save.setEnabled(true);
                } else if (bitmap != null) bitmap.recycle();
            });
        });
    }

    private void saveCrop(File file, android.graphics.RectF bounds) {
        exports.execute(() -> {
            File copy = null;
            try {
                copy = library.crop(file, bounds);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Crop failed", error);
            }
            File result = copy;
            runOnUiThread(() -> {
                working = false;
                if (isDestroyed()) return;
                if (result == null) toast("No se pudo guardar el recorte");
                else {
                    invalidateLibrary();
                    showItem(result);
                    toast("Recorte guardado como copia");
                }
            });
        });
    }

    private void toggleMarked(File file) {
        if (!marked.remove(file)) marked.add(file);
        updateSelection();
    }

    private void updateSelection() {
        if (adapter != null) adapter.notifyDataSetChanged();
        if (batchActions != null) {
            batchActions.setVisibility(marked.isEmpty() ? View.GONE : View.VISIBLE);
            selectionCount.setText(marked.size() + " en selección");
        }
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

    private void exportFiles(List<File> files) {
        if (files.isEmpty()) return;
        working = true;
        var policy = CaptureMetadata.ExportPolicy.current(this);
        exports.execute(() -> {
            int count = 0;
            boolean rawFailed = false;
            for (File file : files) {
                File prepared = file;
                try {
                    prepared = policy.prepare(file, new File(getCacheDir(), "shared-photos"));
                    PrivateLibrary.export(getContentResolver(), prepared, file.getName());
                    count++;
                } catch (IOException | RuntimeException error) {
                    rawFailed |= PhotoFormat.of(file) == PhotoFormat.RAW && (!policy.camera() || !policy.settings());
                    Log.w(TAG, "Export failed", error);
                } finally {
                    if (!prepared.equals(file)) prepared.delete();
                }
            }
            int exported = count;
            boolean rawNeedsMetadata = rawFailed;
            runOnUiThread(() -> {
                working = false;
                if (isDestroyed()) return;
                toast(exported == 1 && files.size() == 1 ? "Guardado en la galería"
                        : "Exportados " + exported + " de " + files.size()
                            + (rawNeedsMetadata ? " · El DNG requiere datos de cámara y captura" : ""));
            });
        });
    }

    private void confirmDelete(List<File> files) {
        if (files.isEmpty()) return;
        new android.app.AlertDialog.Builder(this, R.style.ExpressiveDialogTheme)
                .setTitle(files.size() == 1 ? "¿Borrar este archivo?" : "¿Borrar " + files.size() + " archivos?")
                .setMessage("Se eliminarán de la biblioteca privada.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Borrar", (dialog, which) -> deleteFiles(files))
                .show();
    }

    private void deleteFiles(List<File> files) {
        working = true;
        releasePlayer();
        exports.execute(() -> {
            List<File> removed = new ArrayList<>();
            for (File file : files) {
                try {
                    library.delete(file);
                    removed.add(file);
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Delete failed", error);
                }
            }
            runOnUiThread(() -> {
                working = false;
                if (isDestroyed()) return;
                for (File file : removed) {
                    thumbnails.remove(file);
                    ratios.remove(file);
                }
                marked.removeAll(removed);
                if (!removed.isEmpty()) invalidateLibrary();
                showLibrary();
                toast("Eliminados " + removed.size() + " de " + files.size());
            });
        });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void navigateBack() {
        if (working) return;
        if (cropping) showItem(selected);
        else if (selected != null) showLibrary();
        else if (!marked.isEmpty()) {
            marked.clear();
            updateSelection();
        } else finish();
    }

    private void invalidateLibrary() {
        libraryScreen = null;
        mosaic = null;
        adapter = null;
        batchActions = null;
        selectionCount = null;
        firstVisibleRow = firstVisibleOffset = 0;
    }

    private void cancelPreview() {
        if (previewTask != null) {
            previewTask.cancel(true);
            previewTask = null;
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
        if (!marked.isEmpty()) {
            ArrayList<String> names = new ArrayList<>();
            for (File file : marked) names.add(file.getName());
            state.putStringArrayList("marked", names);
        }
        if (selected != null) {
            state.putString("selection", selected.getName());
            state.putInt("video_position", player != null ? player.getCurrentPosition() : videoPosition);
        }
    }

    @Override
    protected void onDestroy() {
        cancelPreview();
        releasePlayer();
        previews.shutdownNow();
        images.shutdownNow();
        exports.shutdown();
        super.onDestroy();
    }

    private int dp(int value) {
        return CaptureUi.dp(this, value);
    }

    private static float aspectOf(File file) {
        try {
            int width, height, rotation;
            if (PrivateLibrary.isVideo(file)) {
                try (var video = new MediaMetadataRetriever()) {
                    video.setDataSource(file.getAbsolutePath());
                    width = Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    height = Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    String degrees = video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                    rotation = degrees == null ? 0 : Integer.parseInt(degrees);
                }
            } else {
                var options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), options);
                width = options.outWidth;
                height = options.outHeight;
                rotation = 0;
                try {
                    var exif = new ExifInterface(file);
                    rotation = exif.getRotationDegrees();
                    if (width <= 0 || height <= 0) {
                        width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0);
                        height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0);
                    }
                } catch (IOException error) {
                    Log.w(TAG, "Capture orientation unavailable", error);
                }
            }
            if (width > 0 && height > 0) {
                return rotation % 180 == 0 ? width / (float) height : height / (float) width;
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Capture dimensions unavailable", error);
        }
        return 1f;
    }

    private record Capture(File file, float aspect, int index) {}
    private record MosaicRow(List<Capture> captures, float height, int width) {}

    private final class CaptureAdapter extends BaseAdapter {
        private final List<MosaicRow> rows = new ArrayList<>();
        private List<Capture> captures = List.of();
        private final int gap = dp(2);
        private int width;

        void setWidth(int width) {
            if (this.width == width || width <= 0) return;
            this.width = width;
            reflow();
        }

        void setCaptures(List<Capture> captures) {
            this.captures = captures;
            reflow();
        }

        private void reflow() {
            if (width <= 0) return;
            rows.clear();
            float target = Math.min(dp(230), width * .50f);
            int from = 0;
            while (from < captures.size()) {
                int to = from + 1;
                float totalAspect = captures.get(from).aspect();
                float rowHeight = width / totalAspect;
                while (to < captures.size() && rowHeight > target && width > gap * (to - from)) {
                    float nextAspect = totalAspect + captures.get(to).aspect();
                    float nextHeight = (width - gap * (to - from)) / nextAspect;
                    if (nextHeight < target && target - nextHeight > rowHeight - target) break;
                    totalAspect = nextAspect;
                    rowHeight = nextHeight;
                    to++;
                }
                int contentWidth = width - gap * (to - from - 1);
                float height = to == captures.size() ? Math.min(rowHeight, target) : rowHeight;
                int usedWidth = Math.min(contentWidth, Math.round(height * totalAspect));
                rows.add(new MosaicRow(captures.subList(from, to), height, usedWidth));
                from = to;
            }
            notifyDataSetChanged();
        }

        @Override public int getCount() { return rows.size(); }
        @Override public MosaicRow getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean isEnabled(int position) { return false; }

        @Override
        public View getView(int position, View previous, ViewGroup parent) {
            LinearLayout row = previous instanceof LinearLayout existing
                    ? existing : new LinearLayout(LibraryActivity.this);
            MosaicRow data = getItem(position);
            int height = Math.max(1, Math.round(data.height()));
            row.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, height + gap));
            row.setPadding(0, 0, 0, gap);
            row.setBaselineAligned(false);
            int used = 0;
            for (int i = 0; i < data.captures().size(); i++) {
                Capture capture = data.captures().get(i);
                CaptureTile tile;
                if (i < row.getChildCount()) tile = (CaptureTile) row.getChildAt(i);
                else {
                    tile = new CaptureTile();
                    row.addView(tile);
                }
                int available = Math.max(1, data.width() - used);
                int tileWidth = i == data.captures().size() - 1 ? available
                        : Math.max(1, Math.min(available, Math.round(data.height() * capture.aspect())));
                var layout = new LinearLayout.LayoutParams(tileWidth, height);
                if (i > 0) layout.setMarginStart(gap);
                tile.setLayoutParams(layout);
                tile.bind(capture.file(), capture.index());
                used += tileWidth;
            }
            int remaining = row.getChildCount() - data.captures().size();
            if (remaining > 0) row.removeViews(data.captures().size(), remaining);
            return row;
        }
    }

    private final class CaptureTile extends FrameLayout {
        private final ImageView image;
        private final TextView badge;
        private volatile File bound;

        CaptureTile() {
            super(LibraryActivity.this);
            setFocusable(true);
            setOnClickListener(view -> {
                if (working || bound == null) return;
                if (marked.isEmpty()) showItem(bound);
                else toggleMarked(bound);
            });
            setOnLongClickListener(view -> {
                if (!working && bound != null) toggleMarked(bound);
                return true;
            });
            setBackground(CaptureUi.materialContainer(LibraryActivity.this, false, true));
            setClipToOutline(true);
            image = new ImageView(LibraryActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image, new FrameLayout.LayoutParams(-1, -1));
            badge = CaptureUi.label(LibraryActivity.this, "▶", 18, Color.WHITE);
            badge.setBackground(CaptureUi.materialContainer(LibraryActivity.this, false, false));
            FrameLayout.LayoutParams badgeLayout = new FrameLayout.LayoutParams(dp(32), dp(28),
                    Gravity.BOTTOM | Gravity.END);
            addView(badge, badgeLayout);
        }

        void bind(File file, int position) {
            boolean video = PrivateLibrary.isVideo(file);
            boolean checked = marked.contains(file);
            setSelected(checked);
            setContentDescription((video ? "Video " : "Foto ") + (position + 1)
                    + (checked ? ", en selección" : ""));
            boolean raw = PhotoFormat.of(file) == PhotoFormat.RAW;
            badge.setText(checked ? "✓" : raw ? "DNG" : "▶");
            badge.setTextSize(raw && !checked ? 10 : 18);
            badge.setBackground(CaptureUi.materialContainer(LibraryActivity.this, checked, false));
            badge.setVisibility(checked || video || raw ? View.VISIBLE : View.GONE);
            image.setAlpha(checked ? .65f : 1f);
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
                Size size = new Size(480, 480);
                Bitmap bitmap = video ? ThumbnailUtils.createVideoThumbnail(file, size, null)
                        : loadPhoto(file, 480);
                if (bitmap == null) return;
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
