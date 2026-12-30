package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadedPlaylist;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OrderEditor;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public final class PlayerPanel {
    private static final String KEY = "tablet_local_playlists";

    private static List<Video> upcoming() {
        List<Video> next = Playlist.instance().getAllAfterCurrent();
        return next == null ? new ArrayList<>() : new ArrayList<>(next);
    }

    static void open(Activity host, PlaybackFragment player) {
        if (player == null || !player.isEngineInitialized()) return;
        String owner = AppPrefs.instance(host).tabletAccountKey(KEY);
        List<Video> chapters = player.chapters();
        List<Video> queue = upcoming();
        Video playing = player.getVideo();
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!chapters.isEmpty()) {
            labels.add(host.getString(R.string.chapters) + " · " + chapters.size());
            actions.add(() -> timeline(host,player));
        }
        if (host == player.getActivity()) {
            labels.add(host.getString(R.string.tablet_related));
            actions.add(player::browseRelated);
        }
        if (!queue.isEmpty()) {
            labels.add(host.getString(R.string.pad_edit_queue) + " · " + queue.size());
            actions.add(() -> new OrderEditor<>(host,queue,v -> v.getTitle(),true)
                    .show(host,R.string.pad_edit_queue, draft -> {
                        if (!owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY)) || player.getVideo() != playing || !upcoming().equals(queue)) {
                            Toast.makeText(host,R.string.pad_queue_changed,Toast.LENGTH_SHORT).show();
                            return;
                        }
                        replace(host,player,draft);
                    },null));
        }
        if (playing != null && playing.hasVideo()) {
            labels.add(host.getString(queue.isEmpty() ? R.string.pad_save_current : R.string.pad_save_queue));
            actions.add(() -> {
                List<Video> copy = new ArrayList<>(queue);
                copy.add(0,playing);
                save(host,owner,copy,null);
            });
        }
        if (playing != null && !PrivateSession.active() && !android.text.TextUtils.isEmpty(playing.channelId)) {
            String id = playing.channelId;
            String name = playing.getAuthor();
            ChannelPlaybackDialog editor = new ChannelPlaybackDialog(host);
            labels.add(host.getString(R.string.pad_channel_playback));
            actions.add(() -> editor.edit(id,name));
        }
        JSONObject stored = read(host,owner);
        if (stored.length() > 0) {
            labels.add(host.getString(R.string.pad_lists) + " · " + stored.length());
            actions.add(() -> lists(host,player,owner,stored));
        }
        List<Video> choices = new ArrayList<>();
        for (Video video : player.panelItems(false)) {
            if (!video.equals(playing) && !queue.contains(video) && !choices.contains(video)) choices.add(video);
            if (choices.size() == 50) break;
        }
        if (!choices.isEmpty()) {
            labels.add(0,host.getString(R.string.pad_add_queue));
            actions.add(0,() -> {
                String[] names = new String[choices.size()];
                boolean[] selected = new boolean[names.length];
                for (int i = 0; i < names.length; i++) names[i] = describe(choices.get(i));
                new AlertDialog.Builder(host).setTitle(R.string.pad_add_queue)
                        .setMultiChoiceItems(names,selected,(d,i,on) -> {
                            selected[i] = on;
                            int count = 0;
                            for (boolean checked : selected) if (checked) count++;
                            ((AlertDialog)d).setTitle(host.getString(R.string.pad_add_queue) + " · " + count);
                        })
                        .setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.pad_save,(d,i) -> {
                            if (!owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY)) || playing != player.getVideo() || !upcoming().equals(queue)) {
                                Toast.makeText(host,R.string.pad_queue_changed,Toast.LENGTH_SHORT).show();
                                return;
                            }
                            List<Video> draft = new ArrayList<>(queue);
                            for (int n=0;n<names.length;n++) if (selected[n]) draft.add(choices.get(n));
                            replace(host,player,draft);
                            open(host,player);
                        }).show();
            });
        }
        int number = 1;
        for (Video video : queue) {
            labels.add(number++ + "   " + video.getTitle());
            actions.add(() -> PlaybackPresenter.instance(host).openVideo(video));
        }
        String heading = host.getString(queue.isEmpty() ? R.string.pad_no_queue : R.string.pad_up_next);
        if (playing != null) heading = host.getString(R.string.pad_now) + " · " + playing.getTitle() + "\n" + heading;
        android.widget.TextView summary = new android.widget.TextView(host);
        int pad = Math.round(18*host.getResources().getDisplayMetrics().density);
        summary.setPadding(pad,pad,pad,pad/2);
        summary.setTextSize(17);
        summary.setText(heading);
        new AlertDialog.Builder(host).setCustomTitle(summary)
                .setItems(labels.toArray(new String[0]),(d,i) -> actions.get(i).run())
                .setNegativeButton(android.R.string.cancel,null).show();
    }

    private static void replace(Activity host, PlaybackFragment player, List<Video> items) {
        Playlist.instance().replaceUpcoming(items);
        rememberQueue(host,player);
        if (!items.isEmpty()) Toast.makeText(host,host.getString(R.string.pad_up_next) + " · " + items.get(0).getTitle(),Toast.LENGTH_SHORT).show();
        SuggestionsController suggestions = PlaybackPresenter.instance(host).getController(SuggestionsController.class);
        if (suggestions != null) player.setNextTitle(suggestions.getNext());
    }

    static void rememberQueue(Activity host,PlaybackFragment player) {
        if (player == null || !player.isEngineInitialized() || player.getVideo() == null) return;
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController state =
                PlaybackPresenter.instance(host).getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController.class);
        if (state == null || state.isPrivateSession()) return;
        AppPrefs prefs = AppPrefs.instance(host);
        String key = prefs.tabletAccountKey("resume_queue");
        JSONArray queue = new JSONArray();
        List<Video> next = upcoming();
        if (!next.isEmpty()) {
            queue.put(player.getVideo().toString());
            for (Video video : next) queue.put(video.toString());
        }
        prefs.setData(key,queue.toString());
    }

    static int queueSize() {
        List<Video> next = Playlist.instance().getAllAfterCurrent();
        return next == null ? 0 : next.size();
    }

    static void transcript(Activity host,PlaybackFragment player) {
        Video video = player.getVideo();
        if (video == null) return;
        com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo source =
                com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.captionSource(video.videoId);
        if (source != null) loadTranscript(host,player,video,source);
    }

    static void timeline(Activity host, PlaybackFragment player) {
        Video video = player.getVideo();
        if (video == null) return;
        List<Video> chapters = player.chapters();
        List<String> titles = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        for (Video chapter : chapters) {
            titles.add(chapter.title);
            times.add(chapter.startTimeMs);
        }
        if (times.isEmpty()) {
            com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo source =
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.captionSource(video.videoId);
            if (source != null) loadTranscript(host,player,video,source);
            else Toast.makeText(host,R.string.pad_no_transcript,Toast.LENGTH_SHORT).show();
        } else showTimes(host,player,video,titles,times,false);
    }

    private static final java.util.WeakHashMap<Activity,TimelinePosition> lastTimeline = new java.util.WeakHashMap<>();
    private static final class TimelinePosition {
        String videoId,query;
        boolean transcript;
        int index,offset;
    }

    private static void showTimes(Activity host,PlaybackFragment player,Video video,List<String> titles,List<Long> times,boolean transcript) {
        EditText query = new EditText(host);
        query.setSingleLine();
        query.setHint(transcript ? R.string.pad_transcript : R.string.chapters);
        List<Long> matches = new ArrayList<>();
        android.widget.ArrayAdapter<String> rows = new android.widget.ArrayAdapter<>(host,android.R.layout.simple_list_item_single_choice);
        AlertDialog.Builder builder = new AlertDialog.Builder(host).setCustomTitle(query)
                .setSingleChoiceItems(rows,-1,(d,i) -> {
                    if (player.isEngineInitialized() && player.getVideo() == video) player.setPositionMs(matches.get(i));
                    d.dismiss();
                }).setNegativeButton(android.R.string.cancel,null);
        com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo source =
                com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.captionSource(video.videoId);
        if (!transcript && source != null) builder.setNeutralButton(R.string.pad_transcript,(d,i) ->
                loadTranscript(host,player,video,source));
        AlertDialog dialog = builder.show();
        query.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) {
                String term = s.toString().trim().toLowerCase(java.util.Locale.ROOT);
                matches.clear();
                rows.setNotifyOnChange(false);
                rows.clear();
                int current = -1;
                long position = player.getPositionMs();
                for (int i=0;i<times.size();i++) {
                    if (times.get(i) <= position) current = -1;
                    String line = android.text.format.DateUtils.formatElapsedTime(times.get(i)/1000) + "   " + titles.get(i);
                    if (!line.toLowerCase(java.util.Locale.ROOT).contains(term)) continue;
                    if (times.get(i) <= position) current = matches.size();
                    rows.add(line);
                    matches.add(times.get(i));
                }
                rows.notifyDataSetChanged();
                dialog.getListView().clearChoices();
                if (current >= 0) dialog.getListView().setItemChecked(current,true);
                dialog.getListView().setSelection(Math.max(0,current));
            }
        });
        TimelinePosition last = lastTimeline.get(host);
        boolean resume = last != null && last.transcript == transcript && video.videoId != null && video.videoId.equals(last.videoId);
        query.setText(resume ? last.query : "");
        if (resume) dialog.getListView().setSelectionFromTop(last.index,last.offset);
        dialog.setOnDismissListener(d -> {
            android.widget.ListView list = dialog.getListView();
            TimelinePosition position = new TimelinePosition();
            position.videoId = video.videoId;
            position.query = query.getText().toString();
            position.transcript = transcript;
            position.index = list.getFirstVisiblePosition();
            position.offset = list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop();
            lastTimeline.put(host,position);
        });
    }

    private static void loadTranscript(Activity host,PlaybackFragment player,Video video,
            com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo source) {
        AlertDialog progress = new AlertDialog.Builder(host).setMessage(R.string.pad_searching)
                .setNegativeButton(android.R.string.cancel,null).show();
        new Thread(() -> {
            List<String> lines = new ArrayList<>();
            List<Long> times = new ArrayList<>();
            java.io.File target = new java.io.File(host.getCacheDir(),java.util.UUID.randomUUID().toString());
            java.io.File vtt = new java.io.File(target + ".vtt"), ttml = new java.io.File(target + ".ttml");
            try {
                com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineCaptions.save(source,target);
                java.io.File file = vtt.exists() ? vtt : ttml;
                byte[] bytes = new byte[(int)file.length()];
                try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
                    in.readFully(bytes);
                }
                com.google.android.exoplayer2.text.Subtitle subs = com.google.android.exoplayer2.text.TranscriptDecoder.parse(bytes,vtt.exists());
                for (int i=0;i<subs.getEventTimeCount() && i<12000;i++) {
                    long us = subs.getEventTime(i);
                    for (com.google.android.exoplayer2.text.Cue cue : subs.getCues(us)) {
                        if (cue.text == null) continue;
                        String line = cue.text.toString().trim();
                        if (line.isEmpty() || !lines.isEmpty() && lines.get(lines.size()-1).equals(line)) continue;
                        lines.add(line);
                        times.add(us/1000);
                    }
                }
            } catch (Exception ignored) {
                lines.clear();
            } finally {
                vtt.delete();
                ttml.delete();
            }
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed() || !progress.isShowing()) return;
                progress.dismiss();
                if (!player.isEngineInitialized() || player.getVideo() != video) return;
                if (lines.isEmpty()) Toast.makeText(host,R.string.pad_no_transcript,Toast.LENGTH_SHORT).show();
                else showTimes(host,player,video,lines,times,true);
            });
        },"Transcript").start();
    }

    static void bookmark(Activity host, PlaybackFragment player) {
        Video video = player.getVideo();
        if (video == null || !video.hasVideo() || video.isLive) return;
        long ms = player.getPositionMs();
        String key = AppPrefs.instance(host).tabletAccountKey("moments");
        EditText note = new EditText(host);
        note.setHint(R.string.pad_note);
        new AlertDialog.Builder(host).setTitle(android.text.format.DateUtils.formatElapsedTime(ms/1000))
                .setView(note).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_save,(d,i) -> {
                    if (!key.equals(AppPrefs.instance(host).tabletAccountKey("moments"))) return;
                    JSONObject data = read(host,key);
                    try {
                        data.put(video.videoId + ":" + ms,new JSONObject().put("video",video.toString())
                                .put("ms",ms).put("note",note.getText().toString().trim()));
                        AppPrefs.instance(host).setData(key,data.toString());
                        Toast.makeText(host,R.string.saved_to_playlists,Toast.LENGTH_SHORT).show();
                    } catch (JSONException ignored) {}
                }).show();
    }

    public static final int EXPORT_MARKS = 5314;
    private static final java.util.WeakHashMap<Activity,String> exports = new java.util.WeakHashMap<>();

    private static void exportMarks(Activity host,String owner) {
        if (!owner.equals(AppPrefs.instance(host).tabletAccountKey("moments"))) return;
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(android.content.Intent.EXTRA_TITLE,"SmartTube-bookmarks.json");
        try {
            exports.put(host,owner);
            host.startActivityForResult(intent,EXPORT_MARKS);
        } catch (android.content.ActivityNotFoundException e) {
            exports.remove(host);
            Toast.makeText(host,R.string.tablet_no_picker,Toast.LENGTH_SHORT).show();
        }
    }

    public static void writeMarks(Activity host,android.net.Uri uri) {
        String owner = exports.remove(host);
        if (!AppPrefs.instance(host).tabletAccountKey("moments").equals(owner) ||
                !"content".equals(uri.getScheme())) {
            Toast.makeText(host,R.string.tablet_doc_error,Toast.LENGTH_SHORT).show();
            return;
        }
        JSONObject moments = read(host,owner);
        new Thread(() -> {
            try {
                JSONArray rows = new JSONArray();
                for (java.util.Iterator<String> it=moments.keys();it.hasNext();) {
                    JSONObject entry = moments.optJSONObject(it.next());
                    if (entry == null) continue;
                    Video video = Video.fromString(entry.optString("video"));
                    if (video == null || !video.hasVideo()) continue;
                    long ms = Math.max(0,entry.optLong("ms"));
                    rows.put(new JSONObject().put("title",video.getTitle()).put("positionMs",ms)
                            .put("note",entry.optString("note"))
                            .put("url","https://youtu.be/"+android.net.Uri.encode(video.videoId)+"?t="+ms/1000));
                }
                byte[] data = rows.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                try (java.io.OutputStream out = host.getContentResolver().openOutputStream(uri,"wt")) {
                    if (out == null) throw new java.io.IOException();
                    out.write(data);
                }
                host.runOnUiThread(() -> Toast.makeText(host,R.string.pad_saved_marks,Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                host.runOnUiThread(() -> Toast.makeText(host,R.string.tablet_doc_error,Toast.LENGTH_SHORT).show());
            }
        },"Export bookmarks").start();
    }

    private static List<Video> decode(JSONArray rows) {
        List<Video> videos = new ArrayList<>();
        for (int i=0;rows != null && i<rows.length();i++) {
            Video video = Video.fromString(rows.optString(i));
            if (video != null && video.hasVideo()) videos.add(video);
        }
        return videos;
    }

    public static void offlineLists(Activity host,List<OfflineVideos.Card> selection,Runnable done) {
        String owner = AppPrefs.instance(host).tabletAccountKey(KEY);
        JSONObject data = read(host,owner);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<Video> additions = new ArrayList<>();
        for (OfflineVideos.Card card : selection) {
            String id = com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadKey.source(card.key());
            if (!OfflineVideos.saved(host,id)) continue;
            Video video = Video.from(id);
            video.offlineAudio = card.audioOnly;
            video.title = card.title;
            video.secondTitle = card.channel;
            additions.add(video);
        }
        if (!selection.isEmpty() && additions.isEmpty()) return;
        if (!additions.isEmpty()) {
            labels.add(host.getString(R.string.pad_save_queue));
            actions.add(() -> save(host,owner,additions,done));
        }
        for (java.util.Iterator<String> it=data.keys();it.hasNext();) {
            String name = it.next();
            List<Video> videos = decode(data.optJSONArray(name));
            java.util.Set<String> ids = new java.util.HashSet<>();
            int available = 0;
            for (Video video : videos) {
                ids.add(video.videoId);
                if (OfflineVideos.savedTrack(host,video)) available++;
            }
            labels.add(name+" · "+host.getString(R.string.pad_available_offline,available,videos.size()));
            actions.add(() -> {
                if (additions.isEmpty()) {
                    manage(host,owner,name,videos,true);
                    return;
                }
                for (Video video : additions) {
                    if (ids.add(video.videoId)) videos.add(video);
                    else for (Video existing:videos) if (video.videoId.equals(existing.videoId))
                        existing.offlineAudio=video.offlineAudio;
                }
                writeList(host,owner,name,name,videos,true);
                done.run();
            });
        }
        AlertDialog.Builder picker = new AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(additions.isEmpty() ? R.string.pad_offline_lists : R.string.pad_add_list)
                .setNegativeButton(android.R.string.cancel,null);
        if (actions.isEmpty()) picker.setMessage(R.string.pad_select_list_help);
        else picker.setItems(labels.toArray(new String[0]),(dialog,index) -> {
            if (owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY))) actions.get(index).run();
        });
        picker.show();
    }

    private static void smartLists(Activity host, String owner, JSONObject data) {
        AppPrefs prefs = AppPrefs.instance(host);
        if (!owner.equals(prefs.tabletAccountKey(KEY))) return;
        List<Video> fresh = new ArrayList<>(), started = new ArrayList<>(), downloaded = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        VideoStateService states = VideoStateService.instance(host);
        for (java.util.Iterator<String> it = data.keys(); it.hasNext();) {
            for (Video video : decode(data.optJSONArray(it.next()))) {
                if (!seen.add(video.videoId)) continue;
                if (OfflineVideos.savedTrack(host,video)) downloaded.add(video);
                if (PrivateSession.active()) continue;
                VideoStateService.State state = states.getByVideoId(video.videoId);
                float progress = state != null && state.durationMs > 0
                        ? 100f * state.positionMs / state.durationMs : video.percentWatched;
                if (progress <= 0) fresh.add(video);
                else if (progress < 95) started.add(video);
            }
        }
        List<String> labels = new ArrayList<>();
        List<List<Video>> groups = new ArrayList<>();
        if (!PrivateSession.active()) {
            groups.add(fresh);
            labels.add(host.getString(R.string.pad_unwatched));
            groups.add(started);
            labels.add(host.getString(R.string.pad_started_list));
        }
        groups.add(downloaded);
        labels.add(host.getString(R.string.pad_play_downloaded));
        for (int i=0; i<groups.size(); i++) labels.set(i,labels.get(i)+" · "+groups.get(i).size());
        new AlertDialog.Builder(host).setTitle(R.string.pad_smart_lists)
                .setItems(labels.toArray(new String[0]),(dialog,index) -> {
                    if (!owner.equals(prefs.tabletAccountKey(KEY))) return;
                    List<Video> items = groups.get(index);
                    if (items.isEmpty()) Toast.makeText(host,R.string.pad_filter_empty,Toast.LENGTH_SHORT).show();
                    else if (items == downloaded) OfflineVideos.playSaved(host,items);
                    else if (!PrivateSession.active()) playList(host,items);
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    public static void library(Activity host) {
        AppPrefs prefs = AppPrefs.instance(host);
        String owner = prefs.tabletAccountKey(KEY);
        String marks = prefs.tabletAccountKey("moments");
        List<String> labels = new ArrayList<>();
        List<Video> covers = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        String saved = prefs.getData(prefs.tabletAccountKey("resume_queue"));
        if (saved != null) {
            try {
                JSONArray queue = new JSONArray(saved);
                List<Video> videos = new ArrayList<>();
                for (int i=0;i<queue.length();i++) {
                    Video item = Video.fromString(queue.optString(i));
                    if (item != null && item.hasVideo()) videos.add(item);
                }
                if (!videos.isEmpty()) {
                    labels.add(host.getString(R.string.pad_resume_queue) + " · " + videos.size());
                    covers.add(videos.get(0));
                    actions.add(() -> playList(host,videos));
                }
            } catch (JSONException ignored) {}
        }
        JSONObject data = read(host,owner);
        for (java.util.Iterator<String> it=data.keys();it.hasNext();) {
            String name = it.next();
            List<Video> videos = decode(data.optJSONArray(name));
            if (videos.isEmpty()) continue;
            covers.add(videos.get(0));
            labels.add(name + " · " + videos.size());
            actions.add(() -> manage(host,owner,name,videos,false));
        }
        JSONObject moments = read(host,marks);
        for (java.util.Iterator<String> it=moments.keys();it.hasNext();) {
            String id = it.next();
            JSONObject entry = moments.optJSONObject(id);
            if (entry == null) continue;
            Video video = Video.fromString(entry.optString("video"));
            if (video == null || !video.hasVideo()) continue;
            long time = entry.optLong("ms");
            covers.add(video);
            String label = host.getString(R.string.pad_moments) + " · " + android.text.format.DateUtils.formatElapsedTime(time/1000)
                    + "  " + entry.optString("note") + "\n" + video.getTitle();
            labels.add(label);
            actions.add(() -> new AlertDialog.Builder(host).setTitle(label)
                    .setPositiveButton(R.string.tablet_play,(d,i) -> {
                        if (marks.equals(prefs.tabletAccountKey("moments")))
                            PlaybackPresenter.instance(host).openVideo(video.videoId,false,time,false);
                    }).setNeutralButton(R.string.tablet_delete,(d,i) -> {
                        if (!marks.equals(prefs.tabletAccountKey("moments"))) return;
                        JSONObject current = read(host,marks);
                        current.remove(id);
                        prefs.setData(marks,current.toString());
                        library(host);
                    }).setNegativeButton(android.R.string.cancel,null).show());
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(host).setTitle(host.getString(R.string.touch_saved_here)
                + " · " + host.getString(owner.startsWith("tablet_guest_") ? R.string.tablet_guest : R.string.pad_library_profile))
                .setNegativeButton(android.R.string.cancel,null);
        if (data.length() > 0) dialog.setPositiveButton(R.string.pad_smart_lists,(d,i) -> smartLists(host,owner,data));
        if (moments.length() > 0) dialog.setNeutralButton(R.string.pad_export_marks,(d,i) -> exportMarks(host,marks));
        if (labels.isEmpty()) dialog.setMessage(R.string.pad_empty_lists);
        else dialog.setAdapter(new android.widget.ArrayAdapter<String>(host,android.R.layout.simple_list_item_1,labels) {
            @Override public android.view.View getView(int index, android.view.View recycled, android.view.ViewGroup parent) {
                android.widget.LinearLayout row = new android.widget.LinearLayout(host);
                int unit = Math.round(8*host.getResources().getDisplayMetrics().density);
                row.setPadding(unit*2,unit,unit*2,unit);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                android.widget.ImageView image = new android.widget.ImageView(host);
                row.addView(image,unit*12,unit*7);
                com.bumptech.glide.Glide.with(host).load(covers.get(index).getCardImageUrl()).into(image);
                row.addView(super.getView(index,null,row),-1,-2);
                return row;
            }
        },(d,i) -> { if (owner.equals(prefs.tabletAccountKey(KEY))) actions.get(i).run(); });
        dialog.show();
    }

    private static void playList(Activity host,List<Video> videos) {
        if (OfflineVideos.localOnly(host) || OfflineVideos.disconnected(host)) {
            com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.playSaved(host,videos);
            return;
        }
        Playlist queue = Playlist.instance();
        queue.setCurrent(videos.get(0));
        queue.replaceUpcoming(videos.subList(1,videos.size()));
        PlaybackPresenter.instance(host).openVideo(videos.get(0));
    }

    private static void manage(Activity host,String owner,String name,List<Video> videos,boolean offline) {
        String[] options = {host.getString(offline ? R.string.pad_play_downloaded : R.string.pad_all_videos),host.getString(R.string.pad_edit_list),
                host.getString(R.string.pad_rename_list),host.getString(R.string.tablet_delete)};
        if (offline) options = new String[]{options[0],host.getString(R.string.touch_play_from),options[1],options[2],options[3]};
        new AlertDialog.Builder(host).setTitle(name).setItems(options,(dialog,choice) -> {
            if (!owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY))) return;
            if (offline && choice == 1) {
                List<Video> available = new ArrayList<>();
                List<String> titles = new ArrayList<>();
                for (int i=0;i<videos.size();i++) {
                    Video track = videos.get(i);
                    if (!OfflineVideos.savedTrack(host,track)) continue;
                    available.add(track);
                    titles.add((i+1)+". "+track.getTitle());
                }
                if (available.isEmpty()) {
                    Toast.makeText(host,R.string.tablet_empty,Toast.LENGTH_SHORT).show();
                    return;
                }
                new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(name)
                        .setItems(titles.toArray(new String[0]),(d,start) -> {
                            if (owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY)))
                                OfflineVideos.playSaved(host,available,start);
                        }).setNegativeButton(android.R.string.cancel,null).show();
                return;
            }
            int index = offline && choice > 1 ? choice-1 : choice;
            if (index == 0) {
                if (offline) OfflineVideos.playSaved(host,videos);
                else playList(host,videos);
            } else if (index == 1) {
                new OrderEditor<>(host,videos,PlayerPanel::describe,true).show(host,R.string.pad_edit_list,
                        draft -> { if (!draft.isEmpty()) writeList(host,owner,name,name,draft,offline); },null);
            } else if (index == 2) {
                EditText title = new EditText(host);
                title.setSingleLine();
                title.setText(name);
                AlertDialog edit = new AlertDialog.Builder(host).setView(title).setTitle(R.string.pad_rename_list)
                        .setPositiveButton(R.string.pad_save,null).setNegativeButton(android.R.string.cancel,null).show();
                edit.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String next = title.getText().toString().trim();
                    if (next.isEmpty() || (!name.equals(next) && read(host,owner).has(next))) {
                        title.setError(host.getString(R.string.pad_exists));
                        return;
                    }
                    edit.dismiss();
                    writeList(host,owner,name,next,videos,offline);
                });
            } else new AlertDialog.Builder(host).setMessage(R.string.pad_delete_list)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.tablet_delete,(d,i) -> writeList(host,owner,name,null,videos,offline)).show();
        }).show();
    }

    private static void writeList(Activity host,String owner,String name,String next,List<Video> videos,boolean offline) {
        if (!owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY))) return;
        JSONObject data = read(host,owner);
        data.remove(name);
        if (next != null) {
            JSONArray rows = new JSONArray();
            for (Video video : videos) rows.put(video.toString());
            try { data.put(next,rows); } catch (JSONException ignored) { return; }
        }
        DownloadedPlaylist.store(host,owner,data.toString());
        if (offline) offlineLists(host,new ArrayList<>(),null);
        else library(host);
    }

    private static String describe(Video video) {
        String channel = video.getAuthor();
        return video.getTitle() + (channel == null ? "" : "\n" + channel)
                + (video.getDurationMs() <= 0 ? "" : " · " + android.text.format.DateUtils.formatElapsedTime(video.getDurationMs()/1000));
    }

    private static JSONObject read(Activity host, String owner) {
        String data = AppPrefs.instance(host).getData(owner);
        try { if (data != null) return new JSONObject(data); }
        catch (JSONException ignored) {}
        return new JSONObject();
    }

    private static void save(Activity host, String owner, List<Video> videos,Runnable done) {
        EditText name = new EditText(host);
        name.setSingleLine();
        name.setHint(R.string.pad_list_name);
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.pad_save_queue).setView(name)
                .setPositiveButton(R.string.pad_save,null).setNegativeButton(android.R.string.cancel,null).show();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        name.setOnEditorActionListener((v,action,event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (!owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY))) {
                dialog.dismiss();
                return;
            }
            JSONObject data = read(host,owner);
            if (title.isEmpty() || data.has(title)) {name.setError(host.getString(R.string.pad_exists));return;}
            JSONArray ids = new JSONArray();
            for (Video video : videos) if (video.hasVideo()) ids.put(video.toString());
            try { data.put(title,ids); }
            catch (JSONException e) {name.setError(e.getMessage());return;}
            DownloadedPlaylist.store(host,owner,data.toString());
            dialog.dismiss();
            if (done != null) done.run();
            Toast.makeText(host,R.string.saved_to_playlists,Toast.LENGTH_SHORT).show();
        });
    }

    private static void lists(Activity host, PlaybackFragment player, String owner, JSONObject data) {
        String[] names = new String[data.length()];
        int index=0;
        for (java.util.Iterator<String> it=data.keys();it.hasNext();) names[index++]=it.next();
        new AlertDialog.Builder(host).setTitle(R.string.pad_lists).setItems(names,(d,i) -> {
            String key = names[i];
            JSONArray stored = data.optJSONArray(key);
            List<Video> draft = new ArrayList<>();
            Video current = player.getVideo();
            List<Video> original = upcoming();
            for (int n=0;stored != null && n<stored.length();n++) {
                Video video = Video.fromString(stored.optString(n));
                if (video != null && video.hasVideo() && !video.equals(current)) draft.add(video);
            }
            new AlertDialog.Builder(host).setTitle(key).setMessage(R.string.pad_replace_queue)
                    .setPositiveButton(android.R.string.ok,(a,b) -> {
                        if (current != null && current == player.getVideo() && original.equals(upcoming())
                                && owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY)))
                            replace(host,player,draft);
                        else Toast.makeText(host,R.string.pad_queue_changed,Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton(android.R.string.cancel,null)
                    .setNeutralButton(R.string.tablet_delete,(a,b) -> new AlertDialog.Builder(host)
                            .setMessage(R.string.pad_delete_list).setPositiveButton(R.string.tablet_delete,(x,y) -> {
                                if (!owner.equals(AppPrefs.instance(host).tabletAccountKey(KEY))) return;
                                data.remove(key);
                                DownloadedPlaylist.store(host,owner,data.toString());
                            }).setNegativeButton(android.R.string.cancel,null).show()).show();
        }).show();
    }
}
