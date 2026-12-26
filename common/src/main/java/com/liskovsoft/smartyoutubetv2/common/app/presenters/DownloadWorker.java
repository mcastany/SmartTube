package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.ForegroundInfo;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.liskovsoft.smartyoutubetv2.common.R;

/** WorkManager persists scheduling. OfflineVideos owns the queue state and partial files. */
public final class DownloadWorker extends Worker {
    private static final String CHANNEL = "offline_video";
    private static final Object TRANSFER = new Object();
    private long updated;
    private String id;

    public DownloadWorker(Context context, WorkerParameters params) { super(context, params); }

    private static android.content.SharedPreferences rules(Context context) {
        return context.getSharedPreferences("offline",0);
    }

    public static boolean chargingOnly(Context context) { return rules(context).getBoolean("charging",false); }
    static boolean charging(Context context) {
        Intent status = context.registerReceiver(null,new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return status != null && status.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED,0) != 0;
    }

    public static int start(Context context) { return rules(context).getInt("windowStart",0); }
    public static int end(Context context) { return rules(context).getInt("windowEnd",0); }
    static long delay(Context context) {
        return TabletPolicy.untilWindow(java.util.Calendar.getInstance(),start(context),end(context));
    }

    public static void configure(Context context, boolean charging,int start,int end) {
        rules(context).edit().putBoolean("charging",charging).putInt("windowStart",start).putInt("windowEnd",end).apply();
        for (java.util.Map.Entry<String,?> entry : context.getSharedPreferences("offline_pending",0).getAll().entrySet()) {
            if (String.valueOf(entry.getValue()).startsWith("Q")) schedule(context,entry.getKey(),true);
        }
    }

    static void schedule(Context context, String id, boolean restart) {
        Constraints constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true).setRequiresCharging(chargingOnly(context)).build();
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(DownloadWorker.class)
                .setInitialDelay(delay(context),java.util.concurrent.TimeUnit.MILLISECONDS)
                .setInputData(new Data.Builder().putString("video",id).build()).setConstraints(constraints)
                .setBackoffCriteria(androidx.work.BackoffPolicy.LINEAR,30,java.util.concurrent.TimeUnit.SECONDS).build();
        WorkManager.getInstance(context).enqueueUniqueWork("offline_video_" + id, restart ? ExistingWorkPolicy.REPLACE : ExistingWorkPolicy.KEEP, work);
    }

    @Override public Result doWork() {
        id = getInputData().getString("video");
        if (id == null || !id.matches("[A-Za-z0-9_-]+")) return Result.failure();
        synchronized (TRANSFER) {
            if (isStopped() || delay(getApplicationContext()) > 0) return Result.retry();
            String first = OfflineVideos.nextTransfer(getApplicationContext(),id);
            if (!first.equals(id)) {
                // The selected job retains its original WorkRequest for recovery if interrupted.
                String scheduled = id;
                id = first;
                boolean finished = OfflineVideos.transfer(getApplicationContext(),first,this);
                id = scheduled;
                updated = 0;
                // Keep the original request pending if other jobs must still run ahead of it.
                if (!finished || isStopped() || delay(getApplicationContext()) > 0 ||
                        !id.equals(OfflineVideos.nextTransfer(getApplicationContext(),id))) return Result.retry();
            }
            return OfflineVideos.transfer(getApplicationContext(),id,this) ? Result.success() : Result.retry();
        }
    }

    void progress(String title, String status) {
        try {
            updateNotification(title,status);
        } catch (RuntimeException error) {
            android.util.Log.w("DownloadWorker","Unable to update transfer notification",error);
        }
    }

    private void updateNotification(String title, String status) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (updated != 0 && now - updated < 900 || isStopped()) return;
        Context context = getApplicationContext();
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && updated == 0) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, context.getString(R.string.tablet_downloads),
                    NotificationManager.IMPORTANCE_LOW));
        }
        int number = status.endsWith("%") ? Integer.parseInt(status.substring(0,status.length()-1)) : -1;
        NotificationCompat.Builder note = new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download).setOnlyAlertOnce(true).setOngoing(true)
                .setContentTitle(DownloadLibraries.shared(context,id+".mp4") ? title : context.getString(R.string.tablet_downloads)).setContentText(OfflineVideos.statusLabel(context,status))
                .setProgress(100,Math.max(0,number),number < 0);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch != null) note.setContentIntent(PendingIntent.getActivity(context,0,launch,flags));
        if (DownloadLibraries.shared(context,id+".mp4")) for (String action : new String[]{"pause","cancel"}) {
            Intent intent = new Intent(context,Control.class).setAction(action).putExtra("video",id);
            note.addAction(0,context.getString("pause".equals(action) ? R.string.tablet_pause : R.string.tablet_cancel),
                    PendingIntent.getBroadcast(context,id.hashCode(),intent,flags));
        }
        ForegroundInfo info = new ForegroundInfo(41009,note.build(),
                Build.VERSION.SDK_INT >= 29 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC : 0);
        if (updated == 0) {
            try { setForegroundAsync(info).get(); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return; }
            catch (java.util.concurrent.ExecutionException denied) {
                android.util.Log.w("DownloadWorker","Foreground unavailable, continuing as scheduled work",denied);
                return;
            }
        } else setForegroundAsync(info);
        updated = now;
    }

    public static final class Control extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            OfflineVideos.control(context,intent.getStringExtra("video"),"cancel".equals(intent.getAction()));
        }
    }
}
