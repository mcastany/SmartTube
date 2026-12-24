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

final class TabletOptions {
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

    private static void open(Activity host) {
        MainUIData ui = MainUIData.instance(host);
        AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
        String[] items = {
                host.getString(R.string.tablet_order), host.getString(R.string.color_scheme) + " · " + host.getString(ui.getColorScheme().nameResId),
                host.getString(R.string.tablet_download_options), host.getString(R.string.tablet_export), host.getString(R.string.tablet_import),
                host.getString(R.string.check_for_updates), host.getString(R.string.tablet_news),
                host.getString(R.string.tablet_auto) + " · " + (updater.autoDownloadEnabled() ? host.getString(R.string.tablet_on) : host.getString(R.string.tablet_off))
        };
        new AlertDialog.Builder(host).setTitle("Tablet").setItems(items, (dialog, index) -> {
            switch (index) {
                case 0: order(host, BrowsePresenter.instance(host).homeTitles()); break;
                case 1:
                    List<MainUIData.ColorScheme> colors = ui.getColorSchemes();
                    String[] labels = new String[colors.size()];
                    for (int i = 0; i < labels.length; i++) labels[i] = host.getString(colors.get(i).nameResId);
                    new AlertDialog.Builder(host).setTitle(R.string.color_scheme)
                            .setSingleChoiceItems(labels, colors.indexOf(ui.getColorScheme()), (d, i) -> {
                                d.dismiss();
                                ui.setColorScheme(colors.get(i));
                                host.recreate();
                            }).show();
                    break;
                case 2: downloads(host); break;
                case 3: case 4:
                    boolean save = index == 3;
                    Intent intent = new Intent(save ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
                    if (save) intent.putExtra(Intent.EXTRA_TITLE, "SmartTube-tablet.json");
                    try { host.startActivityForResult(intent, save ? EXPORT : IMPORT); }
                    catch (android.content.ActivityNotFoundException e) { toast(host, host.getString(R.string.tablet_no_picker)); }
                    break;
                case 5: AppUpdatePresenter.instance(host).start(true); break;
                case 6: notes(host, host.getString(R.string.tablet_notes)); break;
                case 7:
                    updater.autoDownload(!updater.autoDownloadEnabled());
                    toast(host, updater.autoDownloadEnabled() ? host.getString(R.string.tablet_auto_on)
                            : host.getString(R.string.tablet_auto_off));
                    break;
            }
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void order(Activity host, List<String> rows) {
        if (rows.size() < 2) {
            toast(host, host.getString(R.string.tablet_load_first));
            return;
        }
        new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_reorder))
                .setItems(rows.toArray(new String[0]), (d, i) -> {
                    rows.add(0, rows.remove(i));
                    order(host, rows);
                }).setPositiveButton(android.R.string.ok, (d, i) -> BrowsePresenter.instance(host).orderHome(rows))
                .setNeutralButton(host.getString(R.string.tablet_reset), (d, i) -> BrowsePresenter.instance(host).orderHome(Collections.emptyList()))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    static void downloads(Activity host) {
        boolean wifi = OfflineVideos.wifiOnly(host);
        int days = OfflineVideos.retention(host);
        String[] labels = {host.getString(R.string.tablet_wifi) + " · " + (wifi ? host.getString(R.string.tablet_on) : host.getString(R.string.tablet_off)),
                host.getString(R.string.tablet_cleanup) + " · " + (days == 0 ? host.getString(R.string.tablet_never) : days + "d"), host.getString(R.string.tablet_storage)};
        new AlertDialog.Builder(host).setTitle(R.string.tablet_downloads).setItems(labels, (dialog, index) -> {
            if (index == 0) {
                OfflineVideos.setWifiOnly(host, !wifi);
                downloads(host);
            } else if (index == 1) {
                new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_cleanup_message))
                        .setItems(new String[]{host.getString(R.string.tablet_never), host.getString(R.string.tablet_day1), host.getString(R.string.tablet_day7), host.getString(R.string.tablet_day30)}, (d, i) -> {
                            OfflineVideos.setRetention(host, DAYS[i]);
                            downloads(host);
                        }).show();
            } else DownloadLibrary.show(host, false);
        }).show();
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
                        new AlertDialog.Builder(host).setTitle(host.getString(R.string.tablet_import_prompt))
                                .setMessage(host.getString(R.string.tablet_replace, host.getString(wifi ? R.string.tablet_on : R.string.tablet_off),
                                        days == 0 ? host.getString(R.string.tablet_never) : days + "d"))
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
