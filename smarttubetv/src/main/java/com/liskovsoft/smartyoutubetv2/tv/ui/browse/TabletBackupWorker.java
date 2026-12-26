package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import androidx.work.*;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/** Only writes portable preferences to the document explicitly chosen for this profile. */
public final class TabletBackupWorker extends Worker {
    static final int REQUEST = 5313;
    public TabletBackupWorker(Context context,WorkerParameters params) { super(context,params); }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("tablet_backup",0);
    }
    private static String key(Context context) { return AppPrefs.instance(context).tabletAccountKey("daily_backup"); }
    static boolean enabled(Context context) { return prefs(context).contains(key(context)); }
    static String status(Context context) {
        if (!enabled(context)) return context.getString(R.string.pad_daily_hint);
        String owner = key(context);
        long time = prefs(context).getLong(owner+"_time",0);
        if (prefs(context).getBoolean(owner+"_error",false)) return context.getString(R.string.pad_backup_failed)
                + (time == 0 ? "" : "\n" + context.getString(R.string.pad_last_backup,
                        java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(time))));
        if (time == 0) return context.getString(R.string.tablet_queued);
        return context.getString(R.string.pad_last_backup,java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(time)));
    }

    static void stop(Activity host) {
        String owner = key(host);
        String uri = prefs(host).getString(owner,null);
        WorkManager.getInstance(host).cancelUniqueWork(owner);
        prefs(host).edit().remove(owner).remove(owner+"_time").remove(owner+"_error").apply();
        if (uri != null) try {
            host.getContentResolver().releasePersistableUriPermission(Uri.parse(uri),Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) {}
    }

    static void configure(Activity host,Runnable refresh) {
        if (enabled(host)) {
            new android.app.AlertDialog.Builder(host,R.style.TabletDialog)
                    .setTitle(R.string.pad_daily_stop).setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(android.R.string.ok,(d,i) -> {
                        stop(host);
                        refresh.run();
                    }).show();
            return;
        }
        try {
            host.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE,"SmartTube-daily.json")
                    .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION),REQUEST);
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(host,R.string.tablet_no_picker,android.widget.Toast.LENGTH_LONG).show();
        }
    }

    static void selected(Activity host,Uri uri) {
        try {
            host.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException e) {
            android.widget.Toast.makeText(host,R.string.tablet_doc_error,android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        String owner = key(host);
        prefs(host).edit().putString(owner,uri.toString()).apply();
        PeriodicWorkRequest work = new PeriodicWorkRequest.Builder(TabletBackupWorker.class,1,TimeUnit.DAYS)
                .setInputData(new Data.Builder().putString("profile",owner).build()).build();
        WorkManager.getInstance(host).enqueueUniquePeriodicWork(owner,ExistingPeriodicWorkPolicy.REPLACE,work);
        android.widget.Toast.makeText(host,R.string.pad_daily_on,android.widget.Toast.LENGTH_LONG).show();
    }

    @Override public Result doWork() {
        Context context = getApplicationContext();
        String owner = getInputData().getString("profile");
        if (!key(context).equals(owner) || !enabled(context)) return Result.success();
        String uri = prefs(context).getString(owner,null);
        if (uri == null) return Result.success();
        try {
            byte[] data = TabletOptions.exportData(context).toString(2).getBytes("UTF-8");
            if (isStopped() || !key(context).equals(owner) || !uri.equals(prefs(context).getString(owner,null))) return Result.success();
            try (OutputStream out = context.getContentResolver().openOutputStream(Uri.parse(uri),"wt")) {
                if (out == null) throw new java.io.IOException();
                out.write(data);
            }
            if (!uri.equals(prefs(context).getString(owner,null))) return Result.success();
            prefs(context).edit().putLong(owner+"_time",System.currentTimeMillis()).remove(owner+"_error").apply();
            return Result.success();
        } catch (Exception e) {
            if (!uri.equals(prefs(context).getString(owner,null))) return Result.success();
            prefs(context).edit().putBoolean(owner+"_error",true).apply();
            return getRunAttemptCount() < 3 ? Result.retry() : Result.failure();
        }
    }
}
