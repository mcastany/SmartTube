package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R;
import android.media.MediaMetadataRetriever;
import android.text.format.DateUtils;
import com.liskovsoft.mediaserviceinterfaces.data.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.Iterator;

final class OfflineMetadata {
    final JSONObject data;
    OfflineMetadata() { data = new JSONObject(); }

    OfflineMetadata(Context context, String key) {
        JSONObject parsed;
        try { parsed = new JSONObject(context.getSharedPreferences("offline", 0).getString(key + ".info", "{}")); }
        catch (Exception ignored) { parsed = new JSONObject(); }
        data = parsed;
    }

    private void add(String key, Object value) {
        if (value == null || value.toString().trim().isEmpty()) return;
        try { data.put(key, value.toString()); } catch (Exception ignored) {}
    }

    void duration(long millis) {
        if (millis > 0) add("Duration", DateUtils.formatElapsedTime(millis / 1000));
    }

    void collect(Video video, MediaItemFormatInfo info) {
        add("Title", video.title);
        add("Channel", video.author);
        add("Category", video.category);
        add("Description", video.description);
        add("Video ID", video.videoId);
        add("Channel ID", video.channelId);
        add("Source", "https://www.youtube.com/watch?v=" + video.videoId);
        add("Badge", video.badge);
        duration(video.getDurationMs());
        add("Title", info.getTitle());
        add("Channel", info.getAuthor());
        add("Channel ID", info.getChannelId());
        add("Description", info.getDescription());
        add("Uploaded", info.getUploadDate());
        add("Views", info.getViewCount());
        add("Paid content", info.getPaidContentText());
        duration(info.getMediaDurationMs());
        try {
            MediaItemMetadata meta = YouTubeServiceManager.instance().getMediaItemService().getMetadata(video.videoId);
            if (meta == null || !video.videoId.equals(meta.getVideoId())) return;
            add("Title", meta.getTitle());
            add("Channel", meta.getAuthor());
            add("Channel ID", meta.getChannelId());
            add("Description", meta.getDescription());
            add("Published", meta.getPublishedDate());
            add("Views", meta.getViewCount());
            add("Likes", meta.getLikeCount());
            add("Dislikes", meta.getDislikeCount());
            add("Subscribers", meta.getSubscriberCount());
            add("Badge", meta.getBadgeText());
            add("Subtitle", meta.getSecondTitle());
            duration(meta.getDurationMs());
            if (meta.getChapters() != null) {
                StringBuilder chapters = new StringBuilder();
                for (ChapterItem chapter : meta.getChapters())
                    chapters.append(DateUtils.formatElapsedTime(chapter.getStartTimeMs()/1000))
                            .append("  ").append(chapter.getTitle()).append('\n');
                add("Chapters", chapters);
            }
        } catch (RuntimeException ignored) { /* The format response still has basic metadata. */ }
    }

    void thumbnail(Video video, File destination, File media) {
        for (String url : new String[]{video.cardImageUrl, "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg"}) {
            if (url == null || !url.startsWith("https://")) continue;
            try {
                URLConnection connection = new URL(url).openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                try (InputStream input = connection.getInputStream();
                     FileOutputStream out = new FileOutputStream(destination)) {
                    byte[] buffer = new byte[16384];
                    int size = 0, count;
                    while ((count = input.read(buffer)) != -1) {
                        size += count;
                        if (size > 5242880) throw new IOException();
                        out.write(buffer, 0, count);
                    }
                }
                android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeFile(destination.getPath(), options);
                if (options.outWidth > 0) return;
            } catch (IOException ignored) {}
            destination.delete();
        }
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try (FileOutputStream out = new FileOutputStream(destination)) {
            reader.setDataSource(media.getPath());
            android.graphics.Bitmap frame = reader.getFrameAtTime();
            if (frame != null) {
                frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out);
                frame.recycle();
            }
        } catch (Exception ignored) { destination.delete(); }
        finally { try { reader.release(); } catch (Exception ignored) {} }
    }

    private String label(Context context, String key) {
        switch (key) {
            case "Duration": return context.getString(R.string.pad_info_duration);
            case "Channel": return context.getString(R.string.pad_info_channel);
            case "Category": return context.getString(R.string.pad_info_category);
            case "Description": return context.getString(R.string.pad_info_description);
            case "Video ID": return context.getString(R.string.pad_info_video_id);
            case "Channel ID": return context.getString(R.string.pad_info_channel_id);
            case "Source": return context.getString(R.string.pad_info_source);
            case "Badge": return context.getString(R.string.pad_info_badge);
            case "Uploaded": return context.getString(R.string.pad_info_uploaded);
            case "Views": return context.getString(R.string.pad_info_views);
            case "Paid content": return context.getString(R.string.pad_info_paid_content);
            case "Published": return context.getString(R.string.pad_info_published);
            case "Likes": return context.getString(R.string.pad_info_likes);
            case "Dislikes": return context.getString(R.string.pad_info_dislikes);
            case "Subscribers": return context.getString(R.string.pad_info_subscribers);
            case "Subtitle": return context.getString(R.string.pad_info_subtitle);
            case "Chapters": return context.getString(R.string.pad_info_chapters);
            default: return key;
        }
    }

    String details(Context context) {
        StringBuilder text = new StringBuilder();
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!key.equals("Title")) text.append(label(context,key)).append("\n").append(data.optString(key)).append("\n\n");
        }
        return text.toString().trim();
    }
}
