package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import java.io.*;
import java.net.*;
import java.util.Locale;

public final class OfflineCaptions {
    private OfflineCaptions() {}
    public static String save(MediaItemFormatInfo media, File target) {
        HttpURLConnection conn = null;
        File part = new File(target + ".captions.part");
        try {
            if (media.getSubtitles() == null) return "";
            MediaSubtitle selected = null;
            String language = Locale.getDefault().getLanguage();
            for (MediaSubtitle track : media.getSubtitles()) {
                if (track == null || track.getBaseUrl() == null || !track.getBaseUrl().startsWith("https://")) continue;
                if (selected == null) selected = track;
                if (language.equals(track.getLanguageCode())) { selected = track; break; }
            }
            if (selected == null) return "";
            conn = (HttpURLConnection) new URL(selected.getBaseUrl()).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6000);
            if (conn.getResponseCode() != 200) return "";
            String suffix;
            try (BufferedInputStream stream = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream out = new FileOutputStream(part)) {
                byte[] bytes = new byte[8192];
                stream.mark(1024);
                int count = stream.read(bytes,0,1024);
                if (count < 1) return "";
                String prefix = new String(bytes,0,count,"UTF-8").replace("\ufeff","").trim();
                if (prefix.startsWith("WEBVTT")) suffix = ".vtt";
                else if (prefix.contains("<tt ") || prefix.contains("<tt>")) suffix = ".ttml";
                else return "";
                stream.reset();
                int total = 0;
                while ((count=stream.read(bytes)) != -1) {
                    total += count;
                    if (total > 4 * 1024 * 1024) return "";
                    out.write(bytes,0,count);
                }
            }
            return part.renameTo(new File(target + suffix)) ? selected.getLanguageCode() : "";
        } catch (IOException | RuntimeException ignored) {
            // An unavailable caption track must not discard a valid offline video.
        } finally {
            if (conn != null) conn.disconnect();
            part.delete();
        }
        return "";
    }
}
