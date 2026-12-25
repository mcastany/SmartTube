package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.OrderEditor;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class PlayerPanel {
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
            actions.add(() -> {
                String[] sections = new String[chapters.size()];
                int current = 0;
                for (int i=0;i<sections.length;i++) {
                    Video chapter = chapters.get(i);
                    sections[i] = chapter.badge + "   " + chapter.title;
                    if (chapter.startTimeMs <= player.getPositionMs()) current = i;
                }
                new AlertDialog.Builder(host).setTitle(R.string.chapters)
                        .setSingleChoiceItems(sections, current, (d,i) -> {
                            if (player.isEngineInitialized() && playing == player.getVideo())
                                player.setPositionMs(chapters.get(i).startTimeMs);
                            d.dismiss();
                        }).show();
            });
        }
        if (host == player.getActivity()) {
            labels.add(host.getString(R.string.tablet_related));
            actions.add(() -> player.showSuggestions(true));
        }
        if (!queue.isEmpty()) {
            labels.add(host.getString(R.string.pad_edit_queue) + " · " + queue.size());
            actions.add(() -> new OrderEditor<>(host,queue,v -> v.getTitle(),true)
                    .show(host,R.string.pad_edit_queue, draft -> {
                        if (player.getVideo() != playing || !upcoming().equals(queue)) {
                            Toast.makeText(host,R.string.pad_queue_changed,Toast.LENGTH_SHORT).show();
                            return;
                        }
                        replace(host,player,draft);
                    },null));
        }
        if (playing != null && playing.hasVideo()) {
            labels.add(host.getString(R.string.pad_save_queue));
            actions.add(() -> {
                List<Video> copy = new ArrayList<>(queue);
                copy.add(0,playing);
                save(host,owner,copy);
            });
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
            labels.add(host.getString(R.string.pad_add_queue));
            actions.add(() -> {
                String[] names = new String[choices.size()];
                boolean[] selected = new boolean[names.length];
                for (int i = 0; i < names.length; i++) names[i] = choices.get(i).getTitle();
                new AlertDialog.Builder(host).setTitle(R.string.pad_add_queue)
                        .setMultiChoiceItems(names,selected,(d,i,on) -> selected[i] = on)
                        .setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.pad_save,(d,i) -> {
                            if (playing != player.getVideo() || !upcoming().equals(queue)) {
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
        new AlertDialog.Builder(host).setTitle(queue.isEmpty() ? R.string.pad_no_queue : R.string.pad_up_next)
                .setItems(labels.toArray(new String[0]),(d,i) -> actions.get(i).run())
                .setNegativeButton(android.R.string.cancel,null).show();
    }

    private static void replace(Activity host, PlaybackFragment player, List<Video> items) {
        Playlist.instance().replaceUpcoming(items);
        SuggestionsController suggestions = PlaybackPresenter.instance(host).getController(SuggestionsController.class);
        if (suggestions != null) player.setNextTitle(suggestions.getNext());
    }

    private static JSONObject read(Activity host, String owner) {
        String data = AppPrefs.instance(host).getData(owner);
        try { if (data != null) return new JSONObject(data); }
        catch (JSONException ignored) {}
        return new JSONObject();
    }

    private static void save(Activity host, String owner, List<Video> videos) {
        EditText name = new EditText(host);
        name.setSingleLine();
        name.setHint(R.string.pad_list_name);
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.pad_save_queue).setView(name)
                .setPositiveButton(R.string.pad_save,null).setNegativeButton(android.R.string.cancel,null).show();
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
            AppPrefs.instance(host).setData(owner,data.toString());
            dialog.dismiss();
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
                                AppPrefs.instance(host).setData(owner,data.toString());
                            }).setNegativeButton(android.R.string.cancel,null).show()).show();
        }).show();
    }
}
