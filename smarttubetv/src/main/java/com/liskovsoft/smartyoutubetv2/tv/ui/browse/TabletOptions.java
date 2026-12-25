package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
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
    private static final int[] DAYS = {0, 1, 7, 30};
    static void show(Activity host) {
        String password = com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).getSettingsPassword();
        if (password == null) {
            open(host);
            return;
        }
        com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog.showPassword(
                host, host.getString(R.string.enter_settings_password), null, value -> {
                    if (!com.liskovsoft.smartyoutubetv2.common.utils.Utils.passwordMatch(password, value)) return false;
                    open(host);
                    return true;
                });
    }

    public static void openUnlocked(Activity host) {
        TabletSettings.show(host, false, index -> select(host,index));
    }

    private static void open(Activity host) {
        TabletSettings.show(host, true, index -> select(host, index));
    }

    private static void select(Activity host, int index) {
        MainUIData ui = MainUIData.instance(host);
        AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
            switch (index) {
                case 0: order(host, BrowsePresenter.instance(host).homeTitles()); break;
                case 1:
                    TabletSettings.preview(host, ui);
                    break;
                case 2: downloads(host); break;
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
                                    OfflineVideos.wifiOnly(host), OfflineVideos.retention(host)))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.tablet_export, (dialog, which) -> picker.run()).show();
                    break;
                case 5: AppUpdatePresenter.instance(host).start(true); break;
                case 6: notes(host, host.getString(R.string.tablet_notes)); break;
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

    private static void order(Activity host, List<String> rows) {
        if (rows.size() < 2) {
            toast(host, host.getString(R.string.tablet_load_first));
            return;
        }
        BrowsePresenter presenter = BrowsePresenter.instance(host);
        new com.liskovsoft.smartyoutubetv2.tv.ui.common.OrderEditor<>(host, rows, title -> title, false)
                .show(host, R.string.tablet_order, presenter::orderHome, () -> presenter.orderHome(Collections.emptyList()));
    }

    static void downloads(Activity host) {
        android.widget.ListView list = new android.widget.ListView(host);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(host, android.R.layout.simple_list_item_1);
        list.setAdapter(adapter);
        Runnable refresh = () -> {
            adapter.clear();
            adapter.addAll(downloadLabels(host));
        };
        refresh.run();
        list.setOnItemClickListener((parent, view, index, id) -> downloadControl(host,index,refresh));
        new AlertDialog.Builder(host).setTitle(R.string.tablet_downloads).setView(list)
                .setNegativeButton(R.string.tablet_close,null).show();
    }

    private static String[] downloadLabels(Activity host) {
        boolean wifi = OfflineVideos.wifiOnly(host);
        int days = OfflineVideos.retention(host);
        return new String[]{host.getString(R.string.tablet_wifi) + " · " + (wifi ? host.getString(R.string.tablet_on) : host.getString(R.string.tablet_off)),
                host.getString(R.string.tablet_cleanup) + " · " + (days == 0 ? host.getString(R.string.tablet_never) : days + "d"), host.getString(R.string.tablet_storage),
                host.getString(R.string.pad_limit) + " · " + (OfflineVideos.storageLimit(host) == 0 ? host.getString(R.string.pad_unlimited)
                        : android.text.format.Formatter.formatFileSize(host, OfflineVideos.storageLimit(host)))};
    }

    static void downloadControl(Activity host, int index) {
        downloadControl(host,index,() -> {});
    }

    private static void downloadControl(Activity host, int index, Runnable refresh) {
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
                        .setItems(new String[]{host.getString(R.string.tablet_never), host.getString(R.string.tablet_day1), host.getString(R.string.tablet_day7), host.getString(R.string.tablet_day30)}, (d, i) -> {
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
        if (installed == seen) return;
        prefs.edit().putInt("last_seen_build", installed).apply();
        boolean updated = seen > 0 && installed > seen;
        try {
            android.content.pm.PackageInfo info = host.getPackageManager().getPackageInfo(host.getPackageName(), 0);
            updated |= seen < 0 && info.lastUpdateTime > info.firstInstallTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        if (updated) {
            String text = prefs.getInt("notes_build", -1) == installed ? prefs.getString("notes", host.getString(R.string.tablet_notes)) : host.getString(R.string.tablet_notes);
            notes(host, text);
        }
    }

    private static void notes(Activity host, String text) {
        new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_news_title)).setMessage(text)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private static void toast(Context host, String message) {
        Toast.makeText(host, message, Toast.LENGTH_SHORT).show();
    }

    static void document(Activity host, int code, Uri uri) {
        if ((code != IMPORT && code != EXPORT) || !"content".equals(uri.getScheme())) return;
        MainUIData ui = MainUIData.instance(host);
        BrowsePresenter browse = BrowsePresenter.instance(host);
        JSONObject data = new JSONObject();
        if (code == EXPORT) {
            try {
                data.put("smarttubeTablet", 1).put("theme", ui.getColorSchemes().indexOf(ui.getColorScheme()))
                        .put("wifiOnly", OfflineVideos.wifiOnly(host)).put("retention", OfflineVideos.retention(host))
                        .put("rows", new JSONArray(browse.savedOrder()));
            } catch (org.json.JSONException e) { toast(host, host.getString(R.string.tablet_export_error)); return; }
        }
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
                    JSONArray list = source.getJSONArray("rows");
                    List<String> rows = new ArrayList<>();
                    for (int i = 0; i < list.length(); i++) {
                        String row = list.getString(i);
                        if (row.length() > 512 || i >= 256) throw new java.io.IOException();
                        rows.add(row);
                    }
                    host.runOnUiThread(() -> {
                        if (host.isFinishing() || host.isDestroyed()) return;
                        List<String> affected = new ArrayList<>();
                        for (OfflineVideos.Card card : OfflineVideos.expiring(host,days)) affected.add(card.title);
                        new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_import_prompt))
                                .setMessage(summary(host, ui.getColorSchemes().get(theme).nameResId, rows, wifi, days)
                                        + "\n\n" + host.getString(R.string.pad_expire,affected.size())
                                        + "\n" + android.text.TextUtils.join("\n",affected))
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(host.getString(R.string.tablet_apply_import), (d, i) -> {
                                    ui.setColorScheme(ui.getColorSchemes().get(theme));
                                    browse.orderHome(rows);
                                    OfflineVideos.setRetention(host, days);
                                    OfflineVideos.setWifiOnly(host, wifi);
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
