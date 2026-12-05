package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.function.IntConsumer;

final class UpdateInstaller {
    private UpdateInstaller() {}

    static File download(Context context, UpdateFeed.Release release, IntConsumer progress) throws IOException {
        File directory = new File(context.getCacheDir(), "updates");
        Files.createDirectories(directory.toPath());
        File pending = File.createTempFile("fotograma-", ".apk", directory);
        var connection = (HttpURLConnection) new URL(release.download()).openConnection();
        try {
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            try (var input = connection.getInputStream();
                 var output = Files.newOutputStream(pending.toPath())) {
                long length = connection.getContentLengthLong();
                long received = 0;
                int reported = length > 0 ? 0 : -1;
                progress.accept(reported);
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Descarga cancelada");
                    output.write(buffer, 0, count);
                    received += count;
                    if (length > 0) {
                        int percent = Math.min(99, (int) (received * 100.0 / length));
                        if (percent > reported) {
                            reported = percent;
                            progress.accept(percent);
                        }
                    }
                }
                if (length > 0 && received != length) throw new IOException("Descarga incompleta");
            }
            progress.accept(100);
            var manager = context.getPackageManager();
            int flags = PackageManager.GET_SIGNING_CERTIFICATES;
            var installed = manager.getPackageInfo(context.getPackageName(), flags);
            var archive = manager.getPackageArchiveInfo(pending.getAbsolutePath(), flags);
            if (archive == null || !installed.packageName.equals(archive.packageName)
                    || archive.getLongVersionCode() != release.code()
                    || archive.getLongVersionCode() <= installed.getLongVersionCode()
                    || archive.signingInfo == null || installed.signingInfo == null
                    || !Arrays.equals(archive.signingInfo.getApkContentsSigners(),
                            installed.signingInfo.getApkContentsSigners())) {
                throw new IOException("El APK no coincide con la app instalada o su firma");
            }
            File apk = new File(directory, "Fotograma-" + release.code() + ".apk");
            Files.move(pending.toPath(), apk.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return apk;
        } catch (PackageManager.NameNotFoundException error) {
            throw new IOException("No se pudo comprobar la app instalada", error);
        } finally {
            connection.disconnect();
            Files.deleteIfExists(pending.toPath());
        }
    }

    static Intent intent(Context context, File apk) {
        var uri = FileProvider.getUriForFile(context, context.getPackageName() + ".library", apk);
        return new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}
