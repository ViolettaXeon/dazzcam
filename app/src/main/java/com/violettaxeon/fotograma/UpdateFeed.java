package com.violettaxeon.fotograma;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

final class UpdateFeed {
    enum Channel {
        AFTERMORNING("aftermorning", "Estable"), MIDNIGHTLY("midnightly", "Experimental");

        final String id;
        final String label;

        Channel(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    record Release(String version, long code, String notes, String download) {}

    private static final String REPOSITORY = "ViolettaXeon/dazzcam";
    private static final Pattern VERSION_CODE = Pattern.compile("<!-- fotograma-version-code: ([0-9]+) -->");

    private UpdateFeed() {}

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("fotograma_updates", Context.MODE_PRIVATE);
    }

    static Channel channel(Context context) {
        return Channel.AFTERMORNING.id.equals(preferences(context).getString("channel", null))
                ? Channel.AFTERMORNING : Channel.MIDNIGHTLY;
    }

    static android.content.pm.PackageInfo installed(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException error) {
            throw new IllegalStateException(error);
        }
    }

    static Release latest(Channel channel) throws IOException, JSONException {
        Release latest = null;
        for (int page = 1; page <= 5; page++) {
            JSONArray entries = readPage(page);
            for (int i = 0; i < entries.length(); i++) {
                var entry = entries.getJSONObject(i);
                String tag = entry.optString("tag_name");
                if (entry.optBoolean("draft") || !tag.matches(channel.id + "-v[0-9]+\\.[0-9]+\\.[0-9]+")
                        || entry.optBoolean("prerelease") != (channel == Channel.MIDNIGHTLY)) continue;
                String body = entry.optString("body");
                var versionCode = VERSION_CODE.matcher(body);
                if (!versionCode.find()) continue;
                long code = Long.parseLong(versionCode.group(1));
                if (latest != null && code <= latest.code()) continue;
                var assets = entry.getJSONArray("assets");
                String name = "Fotograma-" + tag + ".apk";
                String download = "https://github.com/" + REPOSITORY + "/releases/download/" + tag + "/" + name;
                for (int j = 0; j < assets.length(); j++) {
                    var asset = assets.getJSONObject(j);
                    if (name.equals(asset.optString("name"))
                            && download.equals(asset.optString("browser_download_url"))) {
                        latest = new Release(tag.substring(channel.id.length() + 2), code,
                                VERSION_CODE.matcher(body).replaceAll("").trim(), download);
                        break;
                    }
                }
            }
            if (entries.length() < 30) break;
        }
        return latest;
    }

    private static JSONArray readPage(int page) throws IOException, JSONException {
        var connection = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPOSITORY
                + "/releases?per_page=30&page=" + page).openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "Fotograma-Android");
            try (var input = connection.getInputStream()) {
                var data = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) data.write(buffer, 0, count);
                return new JSONArray(new String(data.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            connection.disconnect();
        }
    }
}
