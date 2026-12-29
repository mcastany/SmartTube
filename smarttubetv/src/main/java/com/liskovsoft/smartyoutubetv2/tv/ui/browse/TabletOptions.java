package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.prefs.TabletLayout;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineCaptions;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class TabletOptions {
    private static final int EXPORT = 5310, IMPORT = 5311;
    private static final int[] DAYS = {0, 1, 3, 7, 14, 30};
    static void select(Activity host, int index) {
        MainUIData ui = MainUIData.instance(host);
        AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
            switch (index) {
                case 0: order(host, BrowsePresenter.instance(host).homeTitles()); break;
                case 1:
                    TabletSettings.preview(host, ui);
                    break;
                case 3: case 4:
                    boolean save = index == 3;
                    Intent intent = new Intent(save ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
                    if (save) intent.putExtra(Intent.EXTRA_TITLE, "SmartTube-tablet.json");
                    Runnable picker = () -> {
                        try { host.startActivityForResult(intent, save ? EXPORT : IMPORT); }
                        catch (android.content.ActivityNotFoundException e) { toast(host, host.getString(R.string.tablet_no_picker)); }
                    };
                    if (!save) picker.run();
                    else new AlertDialog.Builder(host).setTitle(R.string.tablet_export)
                            .setMessage(summary(host, ui.getColorScheme().nameResId, BrowsePresenter.instance(host).savedOrder(),
                                    OfflineVideos.wifiOnly(host), OfflineVideos.retention(host)) + exportSummary(host))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.tablet_export, (dialog, which) -> picker.run()).show();
                    break;
                case 5: AppUpdatePresenter.instance(host).start(true); break;
                case 6: notes(host, installedNotes(host)); break;
                case 8:
                    BrowsePresenter.instance(host).restoreHiddenResume();
                    toast(host, host.getString(R.string.pad_restored));
                    break;
                case 7:
                    updater.autoDownload(!updater.autoDownloadEnabled());
                    toast(host, updater.autoDownloadEnabled() ? host.getString(R.string.tablet_auto_on)
                            : host.getString(R.string.tablet_auto_off));
                    break;
            }
    }

    private static String summary(Activity host, int theme, List<String> rows, boolean wifi, int days) {
        boolean separate = com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host).isMultiProfilesEnabled();
        return host.getString(separate ? R.string.pad_export_scope : R.string.pad_export_shared) + "\n\n" + host.getString(theme) + "\n"
                + host.getString(R.string.tablet_order) + " · " + (rows.isEmpty() ? host.getString(R.string.pad_default)
                : android.text.TextUtils.join(" → ", rows)) + "\n"
                + host.getString(R.string.tablet_replace, host.getString(wifi ? R.string.tablet_on : R.string.tablet_off),
                        days == 0 ? host.getString(R.string.tablet_never) : days + "d");
    }

    private static String exportSummary(Activity host) {
        try {
            return details(host,exportData(host));
        } catch (org.json.JSONException e) {
            return "\n" + host.getString(R.string.tablet_export_error);
        }
    }

    private static String details(Activity host, JSONObject data) {
        StringBuilder text = new StringBuilder();
        int mode = data.optInt("appearanceMode",-1);
        int[] themes = {R.string.pad_classic_theme,R.string.pad_black_theme,R.string.pad_light_theme,R.string.pad_system_theme};
        if (mode >= 0 && mode < themes.length)
            text.append("\n").append(host.getString(R.string.pad_theme_mode)).append(" · ").append(host.getString(themes[mode]));
        if (data.has("cardScale")) text.append("\n").append(host.getString(R.string.pad_card_size)).append(" · ")
                .append(java.text.NumberFormat.getPercentInstance().format(data.optDouble("cardScale")));
        int[] sorts = {R.string.tablet_newest,R.string.tablet_largest,R.string.tablet_longest,R.string.pad_by_channel};
        int sort = data.optInt("sort",-1);
        if (data.has("charging") && sort >= 0 && sort < sorts.length)
            text.append("\n").append(host.getString(R.string.tablet_sort)).append(" · ").append(host.getString(sorts[sort]));
        if (data.has("ccLanguages")) {
            String cc = data.optString("ccLanguages");
            text.append("\n").append(host.getString(R.string.pad_transfer_cc)).append(" · ")
                    .append(cc.isEmpty() ? host.getString(R.string.pad_default) :
                            "off".equals(cc) ? host.getString(R.string.tablet_off) : cc);
        }
        String[] keys = {"reduceMotion","dimSeen","compactTitles","hideShorts","holdPreview","countdown",
                "shortPrefetch","shortUnmetered","autoShorts","haptics"};
        int[] labels = {R.string.pad_reduce_motion,R.string.pad_dim_seen,R.string.pad_short_titles,
                R.string.pad_hide_shorts,R.string.pad_hold_preview,R.string.pad_autoplay_timer,
                R.string.pad_preload,R.string.pad_short_network,R.string.pad_auto_shorts,R.string.pad_vibrate};
        for (int i=0;i<keys.length;i++) if (data.has(keys[i]))
            text.append("\n").append(host.getString(labels[i])).append(" · ")
                    .append(host.getString(data.optBoolean(keys[i]) ? R.string.tablet_on : R.string.tablet_off));
        JSONObject layout = data.optJSONObject("layout");
        if (layout != null) text.append("\n").append(host.getString(R.string.pad_layout_transfer,
                Math.round(layout.optDouble("sideFraction")*100),Math.round(layout.optDouble("bottomFraction")*100),
                Math.round(layout.optDouble("landscapeScale")*100),Math.round(layout.optDouble("portraitScale")*100),
                host.getString(layout.optBoolean("shortsMuted") ? R.string.tablet_on : R.string.tablet_off)));
        if (data.has("gestures")) text.append("\n").append(host.getString(R.string.pad_transfer_more));
        return text.toString();
    }

    private static void order(Activity host, List<String> rows) {
        if (rows.size() < 2) {
            toast(host, host.getString(R.string.tablet_load_first));
            return;
        }
        BrowsePresenter presenter = BrowsePresenter.instance(host);
        new com.liskovsoft.smartyoutubetv2.common.app.presenters.OrderEditor<>(host, rows, title -> title, false)
                .show(host, R.string.tablet_order, presenter::orderHome, () -> presenter.orderHome(Collections.emptyList()));
    }

    static void downloadControl(Activity host, int index, Runnable refresh) {
            if (index == 0) {
                new AlertDialog.Builder(host).setTitle(R.string.tablet_wifi)
                        .setSingleChoiceItems(new String[]{host.getString(R.string.tablet_off),host.getString(R.string.tablet_on)},
                                OfflineVideos.wifiOnly(host) ? 1 : 0, (dialog,i) -> {
                                    OfflineVideos.setWifiOnly(host, i == 1);
                                    refresh.run();
                                    dialog.dismiss();
                                }).setNegativeButton(android.R.string.cancel,null).show();
            } else if (index == 1) {
                new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_cleanup_message))
                        .setItems(new String[]{host.getString(R.string.tablet_never), host.getString(R.string.tablet_day1), host.getString(R.string.pad_day3), host.getString(R.string.tablet_day7), host.getString(R.string.pad_day14), host.getString(R.string.tablet_day30)}, (d, i) -> {
                            List<String> names = new ArrayList<>();
                            for (OfflineVideos.Card card : OfflineVideos.expiring(host,DAYS[i])) names.add(card.title);
                            new AlertDialog.Builder(host).setTitle(host.getString(R.string.pad_expire,names.size()))
                                    .setMessage(host.getString(R.string.tablet_cleanup_message) + "\n" + android.text.TextUtils.join("\n",names))
                                    .setNegativeButton(android.R.string.cancel,null)
                                    .setPositiveButton(R.string.pad_save,(d2,w) -> {
                                        OfflineVideos.setRetention(host,DAYS[i]);
                                        refresh.run();
                                    }).show();
                        }).show();
            } else if (index == 3) {
                int[] limits = {0,1,2,5,10,20,50};
                String[] choices = new String[limits.length];
                for (int i=0;i<limits.length;i++) choices[i] = limits[i]==0 ? host.getString(R.string.pad_unlimited) : limits[i] + " GB";
                new AlertDialog.Builder(host).setTitle(R.string.pad_limit).setItems(choices,(d,i) -> {
                    OfflineVideos.storageLimit(host, limits[i]*1_000_000_000L);
                    refresh.run();
                }).show();
            } else DownloadLibrary.show(host, false);
    }

    static void afterUpdate(Activity host) {
        SharedPreferences prefs = AppUpdatePresenter.updatePrefs(host);
        int installed = AppInfoHelpers.getAppVersionCode(host);
        int seen = prefs.getInt("last_seen_build", -1);
        String installedKey = "installed_notes_" + installed;
        if (!prefs.contains(installedKey) || host.getString(R.string.tablet_notes).equals(prefs.getString(installedKey,""))) {
            String message = installedNotes(host);
            prefs.edit().putString(installedKey,message)
                    .putString("installed_version_"+installed,AppInfoHelpers.getAppVersionName(host))
                    .putLong("installed_date_"+installed,System.currentTimeMillis()).apply();
        }
        if (installed == seen) return;
        prefs.edit().putInt("last_seen_build", installed).apply();
        boolean updated = seen > 0 && installed > seen;
        try {
            android.content.pm.PackageInfo info = host.getPackageManager().getPackageInfo(host.getPackageName(), 0);
            updated |= seen < 0 && info.lastUpdateTime > info.firstInstallTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        if (updated) {
            notes(host, installedNotes(host));
        }
    }

    static void history(Activity host) {
        SharedPreferences prefs = AppUpdatePresenter.updatePrefs(host);
        java.util.List<Integer> builds = new java.util.ArrayList<>();
        for (String key : prefs.getAll().keySet()) if (key.startsWith("installed_version_")) {
            try { builds.add(Integer.parseInt(key.substring("installed_version_".length()))); }
            catch (NumberFormatException ignored) {}
        }
        java.util.Collections.sort(builds,java.util.Collections.reverseOrder());
        StringBuilder text = new StringBuilder();
        for (int build : builds) {
            if (text.length() > 0) text.append("\n\n");
            text.append(prefs.getString("installed_version_"+build,"")).append(" · ")
                    .append(java.text.DateFormat.getDateInstance().format(new java.util.Date(prefs.getLong("installed_date_"+build,0))))
                    .append("\n").append(prefs.getString("installed_notes_"+build,""));
        }
        new AlertDialog.Builder(host).setTitle(R.string.pad_updates_history)
                .setMessage(text).setPositiveButton(android.R.string.ok,null).show();
    }

    private static String installedNotes(Activity host) {
        SharedPreferences prefs = AppUpdatePresenter.updatePrefs(host);
        int build = AppInfoHelpers.getAppVersionCode(host);
        String fallback = host.getString(build == 2514 ? R.string.touch_notes_2514 :
                build == 2513 ? R.string.touch_notes_2513 : build == 2512 ? R.string.touch_notes_2512 :
                build == 2511 ? R.string.touch_notes_2511 : build == 2510 ? R.string.touch_notes_2510 : R.string.touch_no_notes);
        return prefs.getInt("notes_build",-1) == AppInfoHelpers.getAppVersionCode(host)
                ? prefs.getString("notes",fallback) : fallback;
    }

    private static void notes(Activity host, String text) {
        new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_news_title)+" · "+AppInfoHelpers.getAppVersionName(host)).setMessage(text)
                .setNeutralButton(R.string.touch_release,(d,i) -> {
                    String repo = AppUpdatePresenter.repository(host);
                    if (repo.isEmpty()) return;
                    android.content.Intent link = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://github.com/"+repo+"/releases/tag/touch-"+AppInfoHelpers.getAppVersionCode(host)));
                    try { host.startActivity(link); } catch (android.content.ActivityNotFoundException missing) {
                        toast(host,link.getDataString());
                    }
                })
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private static void toast(Context host, String message) {
        Toast.makeText(host, message, Toast.LENGTH_SHORT).show();
    }

    static JSONObject exportData(Context host) throws org.json.JSONException {
        MainUIData ui = MainUIData.instance(host);
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs =
                com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host);
        String order = prefs.getProfileData("touch_home_order");
        android.content.SharedPreferences touch = host.getSharedPreferences("tablet_ui",0);
        return new JSONObject().put("smarttubeTablet",1).put("theme",ui.getColorSchemes().indexOf(ui.getColorScheme()))
                .put("charging",com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadWorker.chargingOnly(host))
                .put("startHour",com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadWorker.start(host))
                .put("endHour",com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadWorker.end(host))
                .put("limitBytes",OfflineVideos.storageLimit(host))
                .put("ccLanguages",OfflineCaptions.languages(host))
                .put("preset",OfflineVideos.preset(host)).put("bandwidth",OfflineVideos.bandwidth(host))
                .put("sort",host.getSharedPreferences("offline",0).getInt("sort",0))
                .put("wifiOnly",OfflineVideos.wifiOnly(host)).put("retention",OfflineVideos.retention(host))
                .put("rows",order == null || order.isEmpty() ? new JSONArray() : new JSONArray(order))
                .put("cardScale",ui.getVideoGridScale()).put("autoShorts",prefs.autoAdvanceShorts())
                .put("layout",TabletLayout.export(host))
                .put("appearanceMode",touch.getInt("appearanceMode",0))
                .put("reduceMotion",touch.getBoolean("reduceMotion",false))
                .put("hideShorts",touch.getBoolean("hideShorts",false))
                .put("shortPrefetch",touch.getBoolean("shortPrefetch",true))
                .put("shortUnmetered",touch.getBoolean("shortUnmetered",true))
                .put("gestures",com.liskovsoft.smartyoutubetv2.tv.ui.playback.TouchControls.export(host))
                .put("holdPreview",touch.getBoolean("holdPreview",false))
                .put("dimSeen",touch.getBoolean("dimSeen",false)).put("compactTitles",touch.getBoolean("compactTitles",false))
                .put("countdown",touch.getBoolean("countdown",true)).put("haptics",touch.getBoolean("haptics",false));
    }

    static final int LINK = 5316;

    private static String syncKey(Context host) {
        return com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host).tabletAccountKey("sync_source");
    }

    private static SharedPreferences links(Context host) {
        return host.getSharedPreferences("tablet_sync",0);
    }

    static String syncStatus(Context host) {
        return host.getString(links(host).contains(syncKey(host)) ? R.string.pad_linked : R.string.pad_link_hint);
    }

    static void sync(Activity host, Runnable refresh) {
        String key = syncKey(host);
        String source = links(host).getString(key,null);
        if (source == null) {
            try {
                host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json")
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),LINK);
            } catch (android.content.ActivityNotFoundException e) {
                toast(host,host.getString(R.string.tablet_no_picker));
            }
            return;
        }
        Uri uri = Uri.parse(source);
        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_sync)
                .setMessage(R.string.pad_linked).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_pull,(d,i) -> document(host,IMPORT,uri))
                .setNeutralButton(R.string.pad_unlink,(d,i) -> {
                    links(host).edit().remove(key).apply();
                    if (!links(host).getAll().containsValue(source)) {
                        try {
                            host.getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (SecurityException ignored) {}
                    }
                    refresh.run();
                }).show();
    }

    static void document(Activity host, int code, Uri uri) {
        String owner = syncKey(host);
        if (code == TabletBackupWorker.REQUEST && "content".equals(uri.getScheme())) {
            TabletBackupWorker.selected(host,uri);
            return;
        }
        if ((code != LINK && code != IMPORT && code != EXPORT) || !"content".equals(uri.getScheme())) return;
        MainUIData ui = MainUIData.instance(host);
        BrowsePresenter browse = BrowsePresenter.instance(host);
        final JSONObject data;
        try { data = code == EXPORT ? exportData(host) : null; }
        catch (org.json.JSONException e) { toast(host,host.getString(R.string.tablet_export_error)); return; }
        new Thread(() -> {
            try {
                if (code == EXPORT) {
                    try (OutputStream out = host.getContentResolver().openOutputStream(uri, "wt")) {
                        out.write(data.toString(2).getBytes("UTF-8"));
                    }
                    host.runOnUiThread(() -> toast(host, host.getString(R.string.tablet_export_success)));
                } else {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    try (InputStream in = host.getContentResolver().openInputStream(uri)) {
                        byte[] buffer = new byte[4096];
                        int n;
                        while ((n = in.read(buffer)) != -1) {
                            if (bytes.size() + n > 65536) throw new java.io.IOException();
                            bytes.write(buffer, 0, n);
                        }
                    }
                    JSONObject source = new JSONObject(bytes.toString("UTF-8"));
                    int theme = source.getInt("theme"), days = source.getInt("retention");
                    boolean wifi = source.getBoolean("wifiOnly");
                    if (source.getInt("smarttubeTablet") != 1 || theme < 0 || theme >= ui.getColorSchemes().size()
                            || java.util.Arrays.binarySearch(DAYS, days) < 0) throw new java.io.IOException();
                    if (source.has("cardScale")) {
                        double scale = source.getDouble("cardScale");
                        if (!(scale >= .5 && scale <= 2)) throw new java.io.IOException();
                    }
                    if (source.has("appearanceMode") && (source.getInt("appearanceMode") < 0 ||
                            source.getInt("appearanceMode") > 3)) throw new java.io.IOException();
                    TabletLayout layout = source.has("layout") ? TabletLayout.read(source.getJSONObject("layout")) : null;
                    boolean scheduling = source.has("charging");
                    boolean charging = scheduling && source.getBoolean("charging");
                    int start = scheduling ? source.getInt("startHour") : 0;
                    int end = scheduling ? source.getInt("endHour") : 0;
                    long limit = scheduling ? source.getLong("limitBytes") : 0;
                    String cc = source.optString("ccLanguages",OfflineCaptions.languages(host));
                    if (!cc.isEmpty() && !"off".equals(cc) && !cc.matches("[a-z]{2,3}(,[a-z]{2,3}){0,2}"))
                        throw new java.io.IOException();
                    int preset = source.optInt("preset",OfflineVideos.preset(host));
                    int bandwidth = source.optInt("bandwidth",OfflineVideos.bandwidth(host));
                    if (java.util.Arrays.binarySearch(OfflineVideos.qualities(),preset)<0 ||
                            java.util.Arrays.binarySearch(OfflineVideos.speeds(),bandwidth)<0)
                        throw new java.io.IOException();
                    int sort = scheduling ? source.getInt("sort") : 0;
                    if (start < 0 || start > 23 || end < 0 || end > 23 || limit < 0 || sort < 0 || sort > 3)
                        throw new java.io.IOException();
                    JSONArray list = source.getJSONArray("rows");
                    List<String> rows = new ArrayList<>();
                    for (int i = 0; i < list.length(); i++) {
                        String row = list.getString(i);
                        if (row.length() > 512 || i >= 256) throw new java.io.IOException();
                        rows.add(row);
                    }
                    host.runOnUiThread(() -> {
                        if (host.isFinishing() || host.isDestroyed() || !owner.equals(syncKey(host))) return;
                        List<String> affected = new ArrayList<>();
                        for (OfflineVideos.Card card : OfflineVideos.expiring(host,days)) affected.add(card.title);
                        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(code == LINK ? R.string.pad_sync : R.string.tablet_import_prompt)
                                .setMessage(summary(host, ui.getColorSchemes().get(theme).nameResId, rows, wifi, days)
                                        + details(host,source)
                                        + (scheduling ? "\n" + host.getString(R.string.pad_transfer_window,
                                                host.getString(charging ? R.string.tablet_on : R.string.tablet_off),
                                                start == end ? host.getString(R.string.pad_any_time) :
                                                        String.format(java.util.Locale.ROOT,"%02d:00 – %02d:00",start,end),
                                                limit == 0 ? host.getString(R.string.pad_unlimited) :
                                                        android.text.format.Formatter.formatFileSize(host,limit)) : "")
                                        + "\n" + host.getString(R.string.pad_quality_default)+" · "+preset+"p"
                                        + "\n" + host.getString(R.string.pad_bandwidth)+" · "+
                                                (bandwidth == 0 ? host.getString(R.string.pad_unlimited) : bandwidth+" KiB/s")
                                        + "\n\n" + host.getString(R.string.pad_expire,affected.size())
                                        + "\n" + android.text.TextUtils.join("\n",affected))
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(code == LINK ? R.string.pad_link_apply : R.string.tablet_apply_import, (d, i) -> {
                                    if (!owner.equals(syncKey(host))) return;
                                    if (code == LINK) {
                                        try {
                                            host.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                            links(host).edit().putString(owner,uri.toString()).apply();
                                        } catch (SecurityException e) {
                                            toast(host,host.getString(R.string.tablet_doc_error));
                                            return;
                                        }
                                    }
                                    ui.setColorScheme(ui.getColorSchemes().get(theme));
                                    double scale = source.optDouble("cardScale",0);
                                    if (scale >= .5 && scale <= 2) ui.setVideoGridScale((float)scale);
                                    if (source.has("autoShorts")) com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host)
                                            .autoAdvanceShorts(source.optBoolean("autoShorts",true));
                                    android.content.SharedPreferences.Editor touch = host.getSharedPreferences("tablet_ui",0).edit();
                                    int appearance = source.optInt("appearanceMode",-1);
                                    if (appearance >= 0 && appearance <= 3) touch.putInt("appearanceMode",appearance);
                                    if (source.has("countdown")) touch.putBoolean("countdown",source.optBoolean("countdown",true));
                                    if (source.has("haptics")) touch.putBoolean("haptics",source.optBoolean("haptics",false));
                                    for (String key : new String[]{"reduceMotion","holdPreview","dimSeen","compactTitles","hideShorts","shortPrefetch","shortUnmetered"})
                                        if (source.has(key)) touch.putBoolean(key,source.optBoolean(key,false));
                                    com.liskovsoft.smartyoutubetv2.tv.ui.playback.TouchControls.restore(touch,source.optJSONObject("gestures"));
                                    touch.apply();
                                    if (layout != null) layout.apply(host);
                                    browse.orderHome(rows);
                                    OfflineVideos.setRetention(host, days);
                                    OfflineVideos.setWifiOnly(host, wifi);
                                    OfflineVideos.configureTransfer(host,preset,bandwidth);
                                    OfflineCaptions.languages(host,cc);
                                    if (scheduling) {
                                        OfflineVideos.storageLimit(host,limit);
                                        OfflineVideos.sort(host,sort);
                                        com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadWorker.configure(host,charging,start,end);
                                    }
                                    host.recreate();
                                }).show();
                    });
                }
            } catch (Exception e) {
                host.runOnUiThread(() -> toast(host, host.getString(R.string.tablet_doc_error)));
            }
        }, "Tablet preferences").start();
    }
}
