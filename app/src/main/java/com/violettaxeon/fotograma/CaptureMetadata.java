package com.violettaxeon.fotograma;

import android.location.Location;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;


record CaptureMetadata(String filter, boolean hdr, Location location) {
    private static final String[] CAMERA_TAGS = {
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL
    };
    private static final String[] COPY_TAGS = {
            ExifInterface.TAG_USER_COMMENT, ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF
    };

    void writePhoto(File source, File output) throws IOException {
        ExifInterface input = new ExifInterface(source);
        ExifInterface written = new ExifInterface(output);
        copyTags(input, written, CAMERA_TAGS);
        written.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_NORMAL));
        written.setAttribute(ExifInterface.TAG_USER_COMMENT, "Fotograma · Filtro: " + filter
                + " · HDR: " + (hdr ? "activado" : "desactivado"));
        if (location != null) written.setGpsInfo(location);
        written.saveAttributes();
    }

    static void copyPhoto(File source, File output) throws IOException {
        ExifInterface input = new ExifInterface(source);
        ExifInterface written = new ExifInterface(output);
        copyTags(input, written, CAMERA_TAGS);
        copyTags(input, written, COPY_TAGS);
        written.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_NORMAL));
        written.saveAttributes();
    }

    private static void copyTags(ExifInterface input, ExifInterface output, String[] tags) {
        for (String tag : tags) {
            String value = input.getAttribute(tag);
            if (value != null) output.setAttribute(tag, value);
        }
    }

    static File videoInfo(File video) {
        return new File(video.getParentFile(), video.getName().replaceFirst("\\.pending$", "") + ".txt");
    }
}
