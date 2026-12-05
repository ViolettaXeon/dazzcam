package com.violettaxeon.fotograma;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;

import java.io.File;

enum PhotoFormat {
    JPEG("jpg", "image/jpeg"), HEIF("heic", "image/heic"), RAW("dng", "image/x-adobe-dng");

    final String extension;
    final String mime;

    PhotoFormat(String extension, String mime) {
        this.extension = extension;
        this.mime = mime;
    }

    static PhotoFormat of(File file) {
        String name = file.getName();
        if (name.endsWith(".dng")) return RAW;
        if (name.endsWith(".heic")) return HEIF;
        return JPEG;
    }

    static boolean heifSupported() {
        for (MediaCodecInfo codec : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (!codec.isEncoder()) continue;
            for (String type : codec.getSupportedTypes()) {
                if (MediaFormat.MIMETYPE_VIDEO_HEVC.equalsIgnoreCase(type)
                        || MediaFormat.MIMETYPE_IMAGE_ANDROID_HEIC.equalsIgnoreCase(type)) {
                    try {
                        for (int color : codec.getCapabilitiesForType(type).colorFormats) {
                            if (color == MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface) return true;
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Some vendor codecs advertise formats without a usable capability record.
                    }
                }
            }
        }
        return false;
    }
}
