package com.violettaxeon.fotograma;

import androidx.heifwriter.HeifWriter;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

final class HeifPhoto {
    private HeifPhoto() {}

    static void encode(File jpeg, File destination) throws IOException {
        var image = FilmPhoto.readUpright(jpeg, Integer.MAX_VALUE);
        try (var writer = new HeifWriter.Builder(destination.getAbsolutePath(),
                image.getWidth(), image.getHeight(), HeifWriter.INPUT_MODE_BITMAP)
                .setQuality(94).build()) {
            byte[] exif = exifBlock(jpeg);
            writer.start();
            if (exif != null) writer.addExifData(0, exif, 0, exif.length);
            writer.addBitmap(image);
            writer.stop(10000);
        } catch (Exception error) {
            throw new IOException("HEIF encoding failed", error);
        } finally {
            image.recycle();
        }
    }

    private static byte[] exifBlock(File jpeg) throws IOException {
        try (var input = new DataInputStream(new FileInputStream(jpeg))) {
            if (input.readUnsignedShort() != 0xffd8) throw new IOException("Invalid JPEG");
            for (;;) {
                int marker = input.readUnsignedShort();
                if (marker == 0xffda || marker == 0xffd9) return null;
                int length = input.readUnsignedShort() - 2;
                if (length < 0) throw new IOException("Invalid JPEG segment");
                if (marker == 0xffe1) {
                    byte[] data = new byte[length];
                    input.readFully(data);
                    if (length >= 6 && data[0] == 'E' && data[1] == 'x'
                            && data[2] == 'i' && data[3] == 'f' && data[4] == 0 && data[5] == 0) return data;
                } else if (input.skipBytes(length) != length) {
                    throw new IOException("Truncated JPEG");
                }
            }
        }
    }
}
