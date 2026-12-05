package com.violettaxeon.fotograma;

import android.content.Context;
import android.location.Location;
import android.net.Uri;

import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.container.Mp4LocationData;
import androidx.media3.effect.DefaultVideoFrameProcessor;
import androidx.media3.effect.RgbMatrix;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.InAppMp4Muxer;
import androidx.media3.transformer.Transformer;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

@UnstableApi
final class FilmVideo {
    private FilmVideo() {}

    static void export(Context context, File source, File destination, FilmLook look, boolean hdr,
                       boolean audio, Location location, Consumer<Exception> completion) {
        try {
            float[] matrix = look.glMatrix();
            RgbMatrix grade = (timeUs, useHdr) -> matrix;
            var item = new EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(source)))
                    .setEffects(new Effects(List.of(), List.of(grade))).build();
            var sequence = audio ? EditedMediaItemSequence.withAudioAndVideoFrom(List.of(item))
                    : EditedMediaItemSequence.withVideoFrom(List.of(item));
            var composition = new Composition.Builder(sequence)
                    .setHdrMode(hdr ? Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL
                            : Composition.HDR_MODE_KEEP_HDR).build();
            var builder = new Transformer.Builder(context)
                    .setVideoFrameProcessorFactory(new DefaultVideoFrameProcessor.Factory.Builder()
                            .setSdrWorkingColorSpace(DefaultVideoFrameProcessor.WORKING_COLOR_SPACE_ORIGINAL)
                            .build())
                    .addListener(new Transformer.Listener() {
                        @Override
                        public void onCompleted(Composition composition, ExportResult result) {
                            completion.accept(null);
                        }

                        @Override
                        public void onError(Composition composition, ExportResult result, ExportException error) {
                            completion.accept(error);
                        }
                    });
            if (location != null) {
                builder.setMuxerFactory(new InAppMp4Muxer.Factory(entries -> {
                    entries.removeIf(Mp4LocationData.class::isInstance);
                    entries.add(new Mp4LocationData((float) location.getLatitude(), (float) location.getLongitude()));
                }));
            }
            builder.build().start(composition, destination.getAbsolutePath());
        } catch (RuntimeException error) {
            completion.accept(error);
        }
    }
}
