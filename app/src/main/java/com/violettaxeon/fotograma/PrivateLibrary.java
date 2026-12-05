package com.violettaxeon.fotograma;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.UUID;

final class PrivateLibrary {
    private final File directory;

    PrivateLibrary(Context context) {
        directory = new File(context.getFilesDir(), "library");
    }

    File newCapture(boolean video) throws IOException {
        return newMedia(video ? "mp4" : PhotoFormat.JPEG.extension);
    }

    File newPhoto(PhotoFormat format) throws IOException {
        return newMedia(format.extension);
    }

    private File newMedia(String extension) throws IOException {
        Files.createDirectories(directory.toPath());
        String name = "Fotograma_" + System.currentTimeMillis() + "_" + UUID.randomUUID();
        return new File(directory, name + "." + extension + ".pending");
    }

    File publish(File pending) throws IOException {
        String name = pending.getName().replaceFirst("\\.pending$", "");
        File published = new File(directory, name);
        Files.move(pending.toPath(), published.toPath(), StandardCopyOption.ATOMIC_MOVE);
        return published;
    }

    File[] list() {
        File[] files = directory.listFiles(file -> file.isFile()
                && (file.getName().endsWith(".jpg") || file.getName().endsWith(".heic")
                || file.getName().endsWith(".dng")
                || (isVideo(file) && !file.getName().endsWith(".live.mp4"))));
        if (files == null) {
            return new File[0];
        }
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        return files;
    }

    File crop(File source, RectF bounds) throws IOException {
        File pending = newCapture(false);
        Bitmap photo = FilmPhoto.readUpright(source, Integer.MAX_VALUE);
        try {
            int width = photo.getWidth(), height = photo.getHeight();
            int left = Math.min(width - 1, Math.round(width * bounds.left));
            int top = Math.min(height - 1, Math.round(height * bounds.top));
            int right = Math.max(left + 1, Math.round(width * bounds.right));
            int bottom = Math.max(top + 1, Math.round(height * bounds.bottom));
            Bitmap cut = Bitmap.createBitmap(photo, left, top, right - left, bottom - top);
            try (OutputStream output = Files.newOutputStream(pending.toPath())) {
                if (!cut.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                    throw new IOException("Cannot encode crop");
                }
            } finally {
                if (cut != photo) cut.recycle();
            }
            CaptureMetadata.copyPhoto(source, pending);
            return publish(pending);
        } finally {
            photo.recycle();
            Files.deleteIfExists(pending.toPath());
        }
    }

    void delete(File file) throws IOException {
        Files.deleteIfExists(file.toPath());
        if (isVideo(file)) Files.deleteIfExists(CaptureMetadata.videoInfo(file).toPath());
        else Files.deleteIfExists(liveCompanion(file).toPath());
    }

    static File liveCompanion(File photo) {
        return new File(photo.getParentFile(), photo.getName().replaceFirst(
                "\\.(jpg|heic|dng)(\\.pending)?$", ".live.mp4$2"));
    }

    static boolean isVideo(File file) {
        return file.getName().endsWith(".mp4");
    }

    static String mime(File file) {
        return isVideo(file) ? "video/mp4" : PhotoFormat.of(file).mime;
    }

    static void export(ContentResolver resolver, File file, String displayName) throws IOException {
        boolean video = isVideo(file);
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime(file));
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES) + "/Fotograma");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri collection = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        Uri destination = resolver.insert(collection, values);
        if (destination == null) {
            throw new IOException("Cannot create public media entry");
        }
        boolean success = false;
        try {
            try (OutputStream output = resolver.openOutputStream(destination)) {
                if (output == null) {
                    throw new IOException("Cannot open public media entry");
                }
                Files.copy(file.toPath(), output);
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (resolver.update(destination, ready, null, null) != 1) {
                throw new IOException("Cannot publish public media entry");
            }
            success = true;
        } finally {
            if (!success) {
                resolver.delete(destination, null, null);
            }
        }
    }
}
