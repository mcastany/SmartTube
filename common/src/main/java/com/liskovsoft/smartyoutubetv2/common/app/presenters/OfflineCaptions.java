package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import java.io.*;
import java.net.*;
import java.util.Locale;

public final class OfflineCaptions {
    private OfflineCaptions() {}
    public static final int MAX_TRACKS = 3;

    public static String languages(android.content.Context context) {
        return context.getSharedPreferences("offline",0).getString("ccLanguages","");
    }

    public static void languages(android.content.Context context,String languages) {
        context.getSharedPreferences("offline",0).edit().putString("ccLanguages",languages).apply();
    }

    static String base(String code) {
        return code == null ? "" : code.split("[-_]",2)[0].toLowerCase(Locale.ROOT);
    }

    static java.util.List<Integer> choose(java.util.List<String> codes,String preference,String device) {
        java.util.List<Integer> result = new java.util.ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        if ("off".equals(preference)) return result;
        String[] wanted = preference.isEmpty() ? new String[]{device} : preference.split(",");
        for (String code : wanted) {
            String language = base(code);
            if (language.isEmpty() || !used.add(language)) continue;
            for (int i=0;i<codes.size();i++) {
                if (language.equals(base(codes.get(i)))) {
                    result.add(i);
                    break;
                }
            }
            if (result.size() == MAX_TRACKS) break;
        }
        if (result.isEmpty() && preference.isEmpty() && !codes.isEmpty()) result.add(0);
        return result;
    }

    private static File slot(File video,int index) {
        return index == 0 ? video : new File(video+".cc"+index);
    }

    static File track(File video,int index) {
        File base = slot(video,index);
        File file = new File(base+".vtt");
        if (!file.isFile()) file = new File(base+".ttml");
        return file.isFile() ? file : null;
    }

    static void remove(File video) {
        for (int i=0;i<MAX_TRACKS;i++) {
            File base = slot(video,i);
            new File(base+".vtt").delete();
            new File(base+".ttml").delete();
            new File(base+".captions.part").delete();
        }
    }

    public static String save(MediaItemFormatInfo media, File target) {
        return save(media,target,"");
    }

    static String save(MediaItemFormatInfo media, File target,String preference) {
        if (media.getSubtitles() == null || "off".equals(preference)) return "";
        java.util.List<MediaSubtitle> tracks = new java.util.ArrayList<>();
        java.util.List<String> codes = new java.util.ArrayList<>();
        for (MediaSubtitle track : media.getSubtitles()) {
            if (track == null || track.getBaseUrl() == null || !track.getBaseUrl().startsWith("https://")) continue;
            tracks.add(track);
            codes.add(track.getLanguageCode());
        }
        java.util.List<String> saved = new java.util.ArrayList<>();
        for (int index : choose(codes,preference,Locale.getDefault().getLanguage())) {
            if (Thread.currentThread().isInterrupted()) break;
            String language = download(tracks.get(index),slot(target,saved.size()));
            if (!language.isEmpty()) saved.add(language);
        }
        return android.text.TextUtils.join(",",saved);
    }

    private static String download(MediaSubtitle selected,File target) {
        HttpURLConnection conn = null;
        File part = new File(target + ".captions.part");
        try {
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
            String code = selected.getLanguageCode();
            if (code == null || !code.matches("[A-Za-z0-9_-]{1,35}")) code = "und";
            return part.renameTo(new File(target + suffix)) ? code : "";
        } catch (IOException | RuntimeException ignored) {
            // An unavailable caption track must not discard a valid offline video.
        } finally {
            if (conn != null) conn.disconnect();
            part.delete();
        }
        return "";
    }
}
