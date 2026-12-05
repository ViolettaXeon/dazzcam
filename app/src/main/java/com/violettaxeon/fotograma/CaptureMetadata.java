package com.violettaxeon.fotograma;

import android.location.Location;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;


record CaptureMetadata(String filter, boolean hdr, Location location) {
    private static final String[] DATE_TAGS = {
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED
    };
    private static final String[] CAMERA_TAGS = {
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MAKE,
            ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_LENS_SPECIFICATION,
            ExifInterface.TAG_BODY_SERIAL_NUMBER, ExifInterface.TAG_LENS_SERIAL_NUMBER
    };
    private static final String[] SETTINGS_TAGS = {
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_USER_COMMENT, ExifInterface.TAG_APERTURE_VALUE,
            ExifInterface.TAG_SHUTTER_SPEED_VALUE, ExifInterface.TAG_EXPOSURE_MODE,
            ExifInterface.TAG_FLASH, ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_EXPOSURE_PROGRAM
    };
    private static final String[] GPS_TAGS = {
            ExifInterface.TAG_GPS_VERSION_ID, ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF, ExifInterface.TAG_GPS_MAP_DATUM,
            ExifInterface.TAG_GPS_IMG_DIRECTION, ExifInterface.TAG_GPS_IMG_DIRECTION_REF
    };

    void writePhoto(File source, File output) throws IOException {
        ExifInterface input = new ExifInterface(source);
        ExifInterface written = new ExifInterface(output);
        copyTags(input, written, DATE_TAGS);
        if (written.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) == null) {
            var time = new java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.ROOT);
            written.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, time.format(new java.util.Date(source.lastModified())));
        }
        copyTags(input, written, CAMERA_TAGS);
        copyTags(input, written, SETTINGS_TAGS);
        written.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_NORMAL));
        written.setAttribute(ExifInterface.TAG_USER_COMMENT, "Fotograma · Filtro: " + filter
                + " · HDR: " + (hdr ? "activado" : "desactivado"));
        if (location != null) written.setGpsInfo(location);
        written.saveAttributes();
    }

    static void copyPhoto(File source, File output) throws IOException {
        ExifInterface input = new ExifInterface(source);
        ExifInterface written = new ExifInterface(output);
        copyTags(input, written, DATE_TAGS);
        copyTags(input, written, CAMERA_TAGS);
        copyTags(input, written, SETTINGS_TAGS);
        copyTags(input, written, GPS_TAGS);
        written.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_NORMAL));
        written.saveAttributes();
    }

    private static void copyTags(ExifInterface input, ExifInterface output, String[] tags) {
        for (String tag : tags) {
            String value = input.getAttribute(tag);
            if (value != null) output.setAttribute(tag, value);
        }
    }

    record ExportPolicy(boolean gps, boolean camera, boolean settings) {
        static ExportPolicy current(android.content.Context context) {
            var prefs = CameraSettingsActivity.preferences(context);
            return new ExportPolicy(prefs.getBoolean(CameraSettingsActivity.LOCATION, false),
                    prefs.getBoolean(CameraSettingsActivity.EXIF_CAMERA, true),
                    prefs.getBoolean(CameraSettingsActivity.EXIF_SETTINGS, true));
        }

        File prepare(File source, File directory) throws IOException {
            if (PrivateLibrary.isVideo(source)) return source;
            var original = new ExifInterface(source);
            boolean redactGps = !gps && hasTags(original, GPS_TAGS);
            boolean redactCamera = !camera && hasTags(original, CAMERA_TAGS);
            boolean redactSettings = !settings && hasTags(original, SETTINGS_TAGS);
            if (!redactGps && !redactCamera && !redactSettings) return source;
            if (PhotoFormat.of(source) == PhotoFormat.RAW) {
                throw new IOException("El DNG requiere conservar sus datos EXIF de cámara y captura.");
            }

            java.nio.file.Files.createDirectories(directory.toPath());
            File jpeg = File.createTempFile("foto-", ".jpg", directory);
            boolean keep = false;
            try {
                boolean heif = PhotoFormat.of(source) == PhotoFormat.HEIF;
                if (heif) {
                    var bitmap = FilmPhoto.readUpright(source, Integer.MAX_VALUE);
                    try (var stream = new java.io.FileOutputStream(jpeg)) {
                        if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 98, stream)) {
                            throw new IOException("No se pudo preparar la foto");
                        }
                    } finally {
                        bitmap.recycle();
                    }
                    copyPhoto(source, jpeg);
                } else {
                    java.nio.file.Files.copy(source.toPath(), jpeg.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                var output = new ExifInterface(jpeg);
                if (redactGps) erase(output, GPS_TAGS);
                if (redactCamera) erase(output, CAMERA_TAGS);
                if (redactSettings) erase(output, SETTINGS_TAGS);
                output.saveAttributes();
                if (heif) {
                    File rendered = File.createTempFile("foto-", ".heic", directory);
                    try {
                        HeifPhoto.encode(jpeg, rendered);
                        return rendered;
                    } catch (IOException error) {
                        rendered.delete();
                        throw error;
                    }
                }
                keep = true;
                return jpeg;
            } finally {
                if (!keep) jpeg.delete();
            }
        }

        private static boolean hasTags(ExifInterface file, String[] tags) {
            for (String tag : tags) if (file.getAttribute(tag) != null) return true;
            return false;
        }

        private static void erase(ExifInterface file, String[] tags) {
            for (String tag : tags) file.setAttribute(tag, null);
        }
    }

    static File videoInfo(File video) {
        return new File(video.getParentFile(), video.getName().replaceFirst("\\.pending$", "") + ".txt");
    }
}
