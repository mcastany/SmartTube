package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;
import androidx.work.*;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** User-selected lists are scoped to the current account and library. Sync is additive. */
public final class SmartLibrary {
    private SmartLibrary() {}

    static boolean allowed(Context c) {
        return !PrivateSession.active() && !GeneralData.instance(c).isChildModeEnabled()
                && AccountsData.instance(c).isPasswordAccepted() && !OfflineVideos.localOnly(c);
    }

    private static String key(Context c) {
        return "lists."+DownloadLibraries.current(c);
    }

    private static Set<String> selected(Context c) {
        return new LinkedHashSet<>(ChannelDownloads.prefs(c).getStringSet(key(c),Collections.emptySet()));
    }

    static boolean any(Context c) {
        return !selected(c).isEmpty() || !ChannelDownloads.channels(c).isEmpty();
    }

    static void schedule(Context c, boolean now) {
        String name = ChannelDownloads.key(c);
        WorkManager work = WorkManager.getInstance(c);
        if (!any(c)) {
            work.cancelUniqueWork(name);
            work.cancelUniqueWork(name+".now");
            return;
        }
        Constraints wifi = new Constraints.Builder().setRequiresStorageNotLow(true)
                .setRequiredNetworkType(NetworkType.UNMETERED).build();
        Data data = new Data.Builder().putString("profile",name).build();
        work.enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(ChannelDownloads.class,6,TimeUnit.HOURS)
                        .setConstraints(wifi).setInputData(data).build());
        if (now) work.enqueueUniqueWork(name+".now",ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ChannelDownloads.class).setConstraints(wifi).setInputData(data).build());
    }

    public static void check(Activity host) {
        if (any(host)) schedule(host,true);
        Toast.makeText(host,any(host) ? R.string.smart_queued : R.string.pad_auto_hint,Toast.LENGTH_SHORT).show();
    }

    private static String id(MediaItem item, boolean channels) {
        if (channels) return item.getChannelId();
        String list = SavedPlaylists.id(item);
        return list != null ? list : item.getChannelId();
    }

    private static Map<String,MediaItem> sources(ContentService service, boolean channels) {
        if (!channels) {
            Map<String,MediaItem> lists = new LinkedHashMap<>();
            for (MediaItem item : SavedPlaylists.load(service)) {
                String list = id(item,false);
                if (list != null && !list.isEmpty()) lists.put(list,item);
            }
            return lists;
        }
        MediaGroup page = service.getSubscribedChannels();
        if (page == null) throw new IllegalStateException();
        Map<String,MediaItem> result = new LinkedHashMap<>();
        Set<String> visited = new HashSet<>();
        while (page != null && page.getMediaItems()!=null) {
            for (MediaItem item : page.getMediaItems()) {
                if (item == null) continue;
                String id = id(item,channels);
                if (id != null && !id.isEmpty()) result.put(id,item);
            }
            String next = page.getNextPageKey();
            if (next == null || next.isEmpty() || !visited.add(next)) break;
            page = service.continueGroup(page);
        }
        return result;
    }

    public static void downloadPlaylist(Activity host) {
        if (!allowed(host)) { Toast.makeText(host,R.string.smart_failed,Toast.LENGTH_LONG).show(); return; }
        String profile = ChannelDownloads.key(host);
        String library = key(host);
        AlertDialog loading = new AlertDialog.Builder(host,R.style.TabletDialog).setMessage(R.string.tablet_list_loading).show();
        io.reactivex.disposables.Disposable fetch = io.reactivex.Single.fromCallable(() -> {
            List<Video> choices = new ArrayList<>();
            for (MediaItem item : SavedPlaylists.load(YouTubeServiceManager.instance().getContentService())) {
                Video video = Video.from(new SavedPlaylists.Card(item));
                if (SavedPlaylists.downloadable(video)) choices.add(video);
            }
            return choices;
        }).subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .onErrorReturnItem(Collections.emptyList())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(choices -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    loading.dismiss();
                    if (!profile.equals(ChannelDownloads.key(host)) || !library.equals(key(host)) || !allowed(host)) return;
                    if (choices.isEmpty()) { Toast.makeText(host,R.string.smart_failed,Toast.LENGTH_LONG).show(); return; }
                    String[] titles = new String[choices.size()];
                    for (int i=0;i<titles.length;i++) titles[i] = choices.get(i).getTitle();
                    new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.tablet_playlist)
                            .setItems(titles,(dialog,index) -> {
                                if (profile.equals(ChannelDownloads.key(host)) && library.equals(key(host)) && allowed(host))
                                    OfflineVideos.chooseQuality(host,choices.get(index),true);
                            }).setNegativeButton(android.R.string.cancel,null).show();
                });
        loading.setOnCancelListener(dialog -> fetch.dispose());
    }

    public static void choose(Activity host,boolean channels) {
        if (!allowed(host)) { Toast.makeText(host,R.string.smart_failed,Toast.LENGTH_LONG).show(); return; }
        String profile = ChannelDownloads.key(host);
        String library = key(host);
        Map<String,String> labels = new LinkedHashMap<>();
        if (channels) labels.putAll(ChannelDownloads.channels(host));
        else {
            labels.put("WL",host.getString(R.string.smart_later));
            for (String id : selected(host)) if (!"WL".equals(id)) labels.put(id,ChannelDownloads.prefs(host).getString(library+"."+id,id));
        }
        AlertDialog loading = new AlertDialog.Builder(host,R.style.TabletDialog).setMessage(R.string.loading).show();
        io.reactivex.disposables.Disposable fetch = io.reactivex.Single.fromCallable(() ->
                sources(YouTubeServiceManager.instance().getContentService(),channels))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io()).timeout(35,TimeUnit.SECONDS)
                .onErrorReturnItem(Collections.emptyMap())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(items -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    loading.dismiss();
                    if (!allowed(host) || !profile.equals(ChannelDownloads.key(host)) || !library.equals(key(host))) return;
                    if (items.isEmpty()) Toast.makeText(host,R.string.smart_failed,Toast.LENGTH_LONG).show();
                    for (Map.Entry<String,MediaItem> entry : items.entrySet()) {
                        String title = entry.getValue().getTitle();
                        if (!"WL".equals(entry.getKey()) && title != null) labels.put(entry.getKey(),title);
                    }
                    if (labels.isEmpty()) return;
                    List<String> ids = new ArrayList<>(labels.keySet());
                    Set<String> before = channels ? ChannelDownloads.channels(host).keySet() : selected(host);
                    boolean[] checked = new boolean[ids.size()];
                    for (int i=0;i<ids.size();i++) checked[i]=before.contains(ids.get(i));
                    new AlertDialog.Builder(host,R.style.TabletDialog)
                            .setTitle(channels ? R.string.smart_channels : R.string.smart_playlists)
                            .setMultiChoiceItems(labels.values().toArray(new String[0]), checked,(d,i,value) -> checked[i]=value)
                            .setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton(android.R.string.ok,(d,i) -> {
                                if (!allowed(host) || !profile.equals(ChannelDownloads.key(host)) || !library.equals(key(host))) return;
                                SharedPreferences.Editor edit = ChannelDownloads.prefs(host).edit();
                                Set<String> lists = new LinkedHashSet<>();
                                for (int j=0;j<ids.size();j++) {
                                    String id = ids.get(j);
                                    if (channels) {
                                        if (!checked[j]) edit.remove("channel."+id).remove("since."+id).remove("limit."+id);
                                        else if (!before.contains(id)) edit.putString("channel."+id,labels.get(id)).putLong("since."+id,System.currentTimeMillis());
                                    } else if (checked[j]) {
                                        lists.add(id);
                                        edit.putString(library+"."+id,labels.get(id));
                                    } else edit.remove(library+"."+id);
                                }
                                if (!channels) edit.putStringSet(library,lists);
                                edit.apply();
                                schedule(host,true);
                            }).show();
                },error -> { if (!host.isDestroyed()) loading.dismiss(); });
        loading.setOnCancelListener(d -> fetch.dispose());
    }

    static void sync(Context c,String profile,Worker worker) {
        Set<String> choices = selected(c);
        if (choices.isEmpty()) return;
        String library = key(c);
        ContentService service = YouTubeServiceManager.instance().getContentService();
        Map<String,MediaItem> lists;
        try {
            lists = sources(service,false);
        } catch (RuntimeException unavailable) {
            if (!choices.contains("WL")) throw unavailable;
            lists = Collections.emptyMap();
        }
        for (String source : choices) {
            if (worker.isStopped() || !allowed(c) || !profile.equals(ChannelDownloads.key(c))
                    || !library.equals(key(c)) || !OfflineVideos.wifiConnected(c)) return;
            MediaItem list = lists.get(source);
            if (list == null && source.startsWith("VL")) list = lists.get(source.substring(2));
            MediaGroup page;
            try {
                page = list != null ? SavedPlaylists.videos(service,list) : null;
            } catch (RuntimeException unavailable) {
                if (!"WL".equals(source)) continue;
                page = null;
            }
            if (page == null && "WL".equals(source)) {
                List<MediaGroup> groups;
                try {
                    groups = service.getChannelObserve("VLWL").timeout(30,TimeUnit.SECONDS).blockingFirst();
                } catch (RuntimeException unavailable) { continue; }
                if (!groups.isEmpty()) page = groups.get(0);
            }
            Set<String> visited = new HashSet<>();
            int added = 0;
            while (page != null && page.getMediaItems() != null && added < 10) {
                for (MediaItem item : page.getMediaItems()) {
                    if (worker.isStopped() || !allowed(c) || !profile.equals(ChannelDownloads.key(c))
                            || !library.equals(key(c)) || !selected(c).contains(source) || !OfflineVideos.wifiConnected(c)) return;
                    if (item == null || item.isUpcoming() || item.isLive() || item.getVideoId() == null) continue;
                    if (OfflineVideos.enqueueSmart(c,Video.from(item)) && ++added >= 10) break;
                }
                String next = page.getNextPageKey();
                if (added >= 10 || next == null || next.isEmpty() || !visited.add(next)) break;
                try { page = service.continueGroup(page); }
                catch (RuntimeException unavailable) { break; }
            }
        }
    }
}
