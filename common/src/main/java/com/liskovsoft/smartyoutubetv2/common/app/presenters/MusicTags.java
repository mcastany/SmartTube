package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MusicTags {
    private static final Pattern TOPIC = Pattern.compile("(?i)\\s+-\\s+Topic$");
    private static final Pattern OFFICIAL = Pattern.compile("(?i)\\s*[\\[(]official (?:music )?(?:video|audio)[\\])]\\s*$");
    private static final Pattern YEAR = Pattern.compile("\\b(?:19|20)\\d{2}\\b");
    String title, artist, album, year, genre, source;
    int track;
    // Empty values from older imports are unknown unless the user explicitly cleared them.
    int cleared, preserve;
    boolean replace(int field,String value){
        return (preserve & (1<<field))==0 && (!value.isEmpty() || (cleared & (1<<field))!=0);
    }

    private static String plain(String s) {
        return s.replaceAll("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]","").trim();
    }

    // WatchNext puts the optional album between author and the views/date fields.
    static String album(String subtitle,String author,String views,String date) {
        String[] parts = plain(subtitle).split(" • ");
        if (parts.length < 2 || !plain(parts[0]).equals(plain(author))) return "";
        int end = parts.length;
        if (!date.isEmpty() && plain(parts[end-1]).equals(plain(date))) end--;
        if (end > 1 && !views.isEmpty() && plain(parts[end-1]).equals(plain(views))) end--;
        return end == 2 && parts.length > 2 ? plain(parts[1]) : "";
    }

    MusicTags(String original,String channel,String category,String description,String subtitle,
              String views,String published,String uploaded,String id) {
        title = original;
        artist = channel;
        album = album(subtitle,channel,views,published);
        source = "https://www.youtube.com/watch?v="+id;
        genre = category;
        Matcher date = YEAR.matcher(uploaded+" "+published);
        year = date.find() ? date.group() : "";
        boolean topic = TOPIC.matcher(channel).find();
        boolean music = topic || !album.isEmpty() || "Music".equalsIgnoreCase(category)
                || "Música".equalsIgnoreCase(category) || OFFICIAL.matcher(title).find();
        String[] blocks = description.trim().split("\\r?\\n[ \\t]*\\r?\\n");
        if (blocks.length >= 3 && (blocks[0].startsWith("Provided to YouTube by ")
                || blocks[0].startsWith("Proporcionado a YouTube por "))) {
            String[] credit = blocks[1].split(" · ",2);
            if (credit.length == 2 && !credit[0].trim().isEmpty() && !credit[1].trim().isEmpty()
                    && !blocks[1].contains("\n")) {
                music = true;
                title = credit[0].trim();
                artist = credit[1].replace(" · ",", ").trim();
                String record = blocks[2].trim();
                if (album.isEmpty() && !record.contains("\n") && !record.startsWith("℗")
                        && !record.startsWith("©") && !record.contains(": ")) album = record;
                Matcher release = Pattern.compile("(?m)^Released on: ((?:19|20)\\d{2})-").matcher(description);
                if (release.find()) year = release.group(1);
                return;
            }
        }
        if (!music) return;
        artist = TOPIC.matcher(channel).replaceFirst("").trim();
        String clean = OFFICIAL.matcher(title).replaceFirst("").trim();
        String[] pair = clean.split(" [–—-] ",2);
        if (pair.length == 2 && !pair[1].trim().isEmpty() && !pair[0].trim().isEmpty()
                && (pair[0].trim().equalsIgnoreCase(artist) || (!topic && !clean.equals(original)))) {
            artist = pair[0].trim();
            clean = pair[1].trim();
        }
        if (!clean.isEmpty()) title = clean;
    }
}
