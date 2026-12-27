package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import java.io.File;
import java.util.*;

/** Merge playback positions without copying a private library's file paths into account history. */
public final class ResumeLibrary {
    private ResumeLibrary() {}

    static long duration(String label) {
        if (label == null || !label.matches("[0-9]{1,6}(:[0-5][0-9]){1,2}")) return 0;
        long seconds = 0;
        for (String part : label.split(":")) seconds = seconds*60 + Long.parseLong(part);
        return seconds*1000;
    }

    static boolean newer(SharedPreferences prefs,String file,State state) {
        return state == null || Math.max(prefs.getLong(file+".completed",0),
                prefs.getLong(file+".playedAt",0)) >= state.timestamp;
    }

    public static State position(Context context,String id,State stream) {
        if (!OfflineVideos.saved(context,id)) return stream;
        String file = id+".mp4";
        SharedPreferences prefs = DownloadLibraries.state(context,DownloadLibraries.current(context));
        if (!newer(prefs,file,stream)) return stream;
        long ended = prefs.getLong(file+".completed",0);
        long date = prefs.getLong(file+".playedAt",0);
        if (ended > 0) return null;
        int pos = prefs.getInt(file+".position",0);
        if (pos <= 0) return date > 0 ? null : stream;
        OfflineMetadata meta = new OfflineMetadata(context,file);
        long length = prefs.getLong(file+".durationMs",0);
        if (length <= 0) length = duration(meta.data.optString("Duration"));
        if (length <= 0 && stream != null) length = stream.durationMs;
        Video video = stream != null ? stream.video : Video.from(id);
        if (stream == null) {
            video.title = context.getSharedPreferences("offline",0).getString(file,id);
            video.author = meta.data.optString("Channel",null);
        }
        return new State(video,pos,length,1f,date);
    }

    static List<State> merge(Context context,List<State> streams) {
        Map<String,State> byId = new LinkedHashMap<>();
        for (State state : streams) {
            if (state.video != null && state.video.videoId != null) byId.put(state.video.videoId,state);
        }
        SharedPreferences prefs = DownloadLibraries.state(context,DownloadLibraries.current(context));
        Set<String> seen = new HashSet<>();
        for (String key : prefs.getAll().keySet()) {
            if (!key.endsWith(".mp4.position") && !key.endsWith(".mp4.completed") && !key.endsWith(".mp4.playedAt")) continue;
            String id = key.substring(0,key.lastIndexOf(".mp4."));
            if (!seen.add(id)) continue;
            State local = position(context,id,byId.get(id));
            if (local == null) byId.remove(id);
            else byId.put(id,local);
        }
        List<State> result = new ArrayList<>(byId.values());
        Collections.sort(result,(a,b) -> Long.compare(a.timestamp,b.timestamp));
        return result;
    }

    static void decorate(Context context,Video copy,State state) {
        copy.percentWatched = 100f * state.positionMs / state.durationMs;
        if (!OfflineVideos.saved(context,copy.videoId)) return;
        File thumb = new File(DownloadStorage.file(context,copy.videoId+".mp4")+".thumb");
        if (thumb.isFile()) copy.altCardImageUrl = Uri.fromFile(thumb).toString();
        copy.badge = android.text.format.DateUtils.formatElapsedTime(state.durationMs/1000);
    }
}
