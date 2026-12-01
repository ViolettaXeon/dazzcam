package com.violettaxeon.fotograma;

import android.location.Location;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

import android.media.MediaMetadataRetriever;

record CaptureMetadata(String filter, boolean hdr, Location location) {
    void writePhoto(File source, File output) throws IOException {
        ExifInterface input = new ExifInterface(source);
        ExifInterface written = new ExifInterface(output);
        for (String tag : new String[]{ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
                ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_DATETIME_ORIGINAL}) {
            String value = input.getAttribute(tag);
            if (value != null) written.setAttribute(tag, value);
        }
        written.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_NORMAL));
        written.setAttribute(ExifInterface.TAG_USER_COMMENT, "Fotograma · Filtro: " + filter
                + " · HDR: " + (hdr ? "activado" : "desactivado"));
        if (location != null) written.setGpsInfo(location);
        written.saveAttributes();
    }
    static File videoInfo(File video) {
        return new File(video.getParentFile(), video.getName().replaceFirst("\\.pending$", "") + ".txt");
    }

    static String describe(File file) throws IOException {
        if (PrivateLibrary.isVideo(file)) {
            File sidecar = videoInfo(file);
            String description = sidecar.isFile() ? new String(Files.readAllBytes(sidecar.toPath()), java.nio.charset.StandardCharsets.UTF_8)
                    : "Video · ISO y exposición por fotograma no disponibles";
            try (var video = new MediaMetadataRetriever()) {
                video.setDataSource(file.getAbsolutePath());
                String coordinates = video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION);
                return coordinates == null ? description : description + "\nUbicación: " + coordinates;
            }
        }

        ExifInterface exif = new ExifInterface(file);
        StringBuilder fields = new StringBuilder();
        String comment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT);
        if (comment != null) fields.append(comment).append('\n');
        append(fields, "ISO", exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY));
        String seconds = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME);
        append(fields, "Obturación", seconds == null ? null : seconds + " s");
        append(fields, "Compensación EV", exif.getAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE));
        double[] coordinates = exif.getLatLong();
        if (coordinates != null) {
            append(fields, "Ubicación", String.format(Locale.ROOT, "%.4f, %.4f", coordinates[0], coordinates[1]));
        }
        return fields.length() > 0 ? fields.toString().trim() : "Esta foto no incluye metadatos de captura";
    }

    private static void append(StringBuilder fields, String title, String value) {
        if (value != null) fields.append(title).append(": ").append(value).append('\n');
    }
}
