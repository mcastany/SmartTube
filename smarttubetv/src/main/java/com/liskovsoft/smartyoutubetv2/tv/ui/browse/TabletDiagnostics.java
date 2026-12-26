package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;
import org.json.JSONObject;

/** Explicit field list. Never include logcat, account data, URLs or raw preferences. */
final class TabletDiagnostics {
    static final int EXPORT = 5315;
    private TabletDiagnostics() {}

    static void preview(Activity host) {
        if (!(host instanceof BrowseActivity)) return;
        Configuration config = host.getResources().getConfiguration();
        try {
            String report = new JSONObject()
                    .put("version",AppInfoHelpers.getAppVersionName(host))
                    .put("build",AppInfoHelpers.getAppVersionCode(host))
                    .put("androidApi",Build.VERSION.SDK_INT)
                    .put("widthDp",config.screenWidthDp)
                    .put("heightDp",config.screenHeightDp)
                    .put("densityDpi",config.densityDpi)
                    .put("fontScale",config.fontScale)
                    .put("systemDarkMode",(config.uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES)
                    .put("pictureInPicture",host.getPackageManager().hasSystemFeature("android.software.picture_in_picture"))
                    .put("networkAvailable",!OfflineVideos.disconnected(host))
                    .put("offlineMode",OfflineVideos.localOnly(host))
                    .put("freeStorageGiB",host.getFilesDir().getUsableSpace()/(1024L*1024*1024))
                    .put("updateReady",!AppUpdatePresenter.readyVersion(host).isEmpty())
                    .toString(2);
            new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_diagnostics)
                    .setMessage(host.getString(R.string.pad_report_hint)+"\n\n"+report)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.pad_save,(d,i) -> {
                        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/json").putExtra(Intent.EXTRA_TITLE,"SmartTube-diagnostics.json");
                        try {
                            ((BrowseActivity)host).pendingDiagnostics = report;
                            host.startActivityForResult(create,EXPORT);
                        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
                            ((BrowseActivity)host).pendingDiagnostics = null;
                            toast(host,R.string.tablet_export_error);
                        }
                    }).show();
        } catch (JSONException invalid) {
            toast(host,R.string.tablet_export_error);
        }
    }

    static void write(Activity host,Uri target,String report) {
        if (target == null || !"content".equals(target.getScheme()) || report == null) {
            toast(host,R.string.tablet_export_error);
            return;
        }
        new Thread(() -> {
            try (OutputStream out = host.getContentResolver().openOutputStream(target,"wt")) {
                if (out == null) throw new IOException();
                out.write(report.getBytes(StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException error) {
                toast(host,R.string.tablet_export_error);
                return;
            }
            toast(host,R.string.pad_report_saved);
        },"tablet-diagnostics").start();
    }

    private static void toast(Activity host,int message) {
        host.runOnUiThread(() -> Toast.makeText(host.getApplicationContext(),message,Toast.LENGTH_SHORT).show());
    }
}
