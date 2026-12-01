package com.violettaxeon.fotograma;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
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
        Files.createDirectories(directory.toPath());
        String name = "Fotograma_" + System.currentTimeMillis() + "_" + UUID.randomUUID();
        return new File(directory, name + (video ? ".mp4.pending" : ".jpg.pending"));
    }

    File publish(File pending) throws IOException {
        String name = pending.getName().replaceFirst("\\.pending$", "");
        File published = new File(directory, name);
        Files.move(pending.toPath(), published.toPath(), StandardCopyOption.ATOMIC_MOVE);
        return published;
    }

    File[] list() {
        File[] files = directory.listFiles(file -> file.isFile()
                && (file.getName().endsWith(".jpg")
                || (isVideo(file) && !file.getName().endsWith(".live.mp4"))));
        if (files == null) {
            return new File[0];
        }
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        return files;
    }

    static File liveCompanion(File photo) {
        return new File(photo.getParentFile(), photo.getName().replaceFirst(
                "\\.jpg(\\.pending)?$", ".live.mp4$1"));
    }

    static boolean isVideo(File file) {
        return file.getName().endsWith(".mp4");
    }

    static void export(ContentResolver resolver, File file) throws IOException {
        boolean video = isVideo(file);
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, file.getName());
        values.put(MediaStore.MediaColumns.MIME_TYPE, video ? "video/mp4" : "image/jpeg");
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
