package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.*;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Work requests carry opaque identifiers. Titles stay in the profile's local inbox. */
public final class VideoReminders extends Worker {
    private static final String CHANNEL = "watch_reminders";
    private static final Object LOCK = new Object();

    public VideoReminders(Context context,WorkerParameters parameters) { super(context,parameters); }

    private static String owner(Context context) {
        return AppPrefs.instance(context).tabletAccountKey(CHANNEL);
    }

    private static SharedPreferences store(Context context,String owner) {
        return context.getSharedPreferences(owner,Context.MODE_PRIVATE);
    }

    public static boolean allowed(Context context) {
        return !PrivateSession.active() && !GeneralData.instance(context).isChildModeEnabled()
                && AccountsData.instance(context).isPasswordAccepted();
    }

    private static boolean current(Context context,String key) {
        return allowed(context) && owner(context).equals(key);
    }

    private static String date(long at) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(at));
    }

    static boolean matches(SharedPreferences prefs,String token) {
        String id = prefs.getString("token:"+token,null);
        return id != null && token.equals(prefs.getString("id:"+id,null));
    }

    private static void clear(Context context,String key,String id) {
        synchronized (LOCK) {
            SharedPreferences prefs = store(context,key);
            String token = prefs.getString("id:"+id,null);
            if (token == null) return;
            prefs.edit().remove("id:"+id).remove("token:"+token).remove("at:"+id).remove("title:"+id).apply();
            WorkManager.getInstance(context).cancelUniqueWork(token);
            NotificationManagerCompat.from(context).cancel(token,1);
        }
    }

    private static void save(Context host,String key,String id,String title,long at) {
        if (!current(host,key)) return;
        long delay = at-System.currentTimeMillis();
        if (delay <= 0) {
            Toast.makeText(host,R.string.pad_future_time,Toast.LENGTH_LONG).show();
            return;
        }
        synchronized (LOCK) {
            clear(host,key,id);
            String token = UUID.randomUUID().toString();
            store(host,key).edit().putString("token:"+token,id).putString("id:"+id,token)
                    .putLong("at:"+id,at).putString("title:"+id,title).apply();
            Data input = new Data.Builder().putString("owner",key).putString("token",token).build();
            WorkManager.getInstance(host).enqueueUniqueWork(token,ExistingWorkPolicy.REPLACE,
                    new OneTimeWorkRequest.Builder(VideoReminders.class).setInputData(input)
                            .setInitialDelay(delay,TimeUnit.MILLISECONDS).build());
        }
        Toast.makeText(host,host.getString(R.string.pad_reminder_saved,date(at)),Toast.LENGTH_LONG).show();
        if (Build.VERSION.SDK_INT >= 33 && host instanceof Activity &&
                host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            ((Activity)host).requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},8412);
        } else if (!notificationsEnabled(host)) {
            Toast.makeText(host,R.string.pad_reminder_muted,Toast.LENGTH_LONG).show();
        }
    }

    public static void choose(Context host,Video video) {
        if (!allowed(host) || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")) return;
        choose(host,owner(host),video.videoId,video.getTitle());
    }

    private static void choose(Context host,String key,String id,String title) {
        if (!current(host,key)) return;
        long at = store(host,key).getLong("at:"+id,0);
        String[] times = {host.getString(R.string.pad_in_hour),host.getString(R.string.pad_tomorrow),
                host.getString(R.string.pad_pick_time)};
        AlertDialog.Builder picker = new AlertDialog.Builder(host).setTitle(at > 0 ? date(at) : title)
                .setItems(times,(d,index) -> {
                    Calendar when = Calendar.getInstance();
                    when.set(Calendar.SECOND,0);
                    when.set(Calendar.MILLISECOND,0);
                    if (index == 2) {
                        DatePickerDialog day = new DatePickerDialog(host,(view,y,m,date) -> {
                            when.set(y,m,date);
                            new TimePickerDialog(host,(clock,h,min) -> {
                                when.set(Calendar.HOUR_OF_DAY,h);
                                when.set(Calendar.MINUTE,min);
                                save(host,key,id,title,when.getTimeInMillis());
                            },when.get(Calendar.HOUR_OF_DAY),when.get(Calendar.MINUTE),
                                    android.text.format.DateFormat.is24HourFormat(host)).show();
                        },when.get(Calendar.YEAR),when.get(Calendar.MONTH),when.get(Calendar.DAY_OF_MONTH));
                        day.getDatePicker().setMinDate(System.currentTimeMillis());
                        day.show();
                        return;
                    }
                    if (index == 0) when.add(Calendar.HOUR_OF_DAY,1);
                    else {
                        when.add(Calendar.DAY_OF_MONTH,1);
                        when.set(Calendar.HOUR_OF_DAY,9);
                        when.set(Calendar.MINUTE,0);
                    }
                    save(host,key,id,title,when.getTimeInMillis());
                }).setNegativeButton(android.R.string.cancel,null);
        if (at > 0) picker.setNeutralButton(R.string.pad_remove_reminder,(dialog,index) -> {
            if (current(host,key)) clear(host,key,id);
        });
        picker.show();
    }

    public static void inbox(Context host) {
        if (!allowed(host)) return;
        String key = owner(host);
        SharedPreferences prefs = store(host,key);
        List<String> ids = new ArrayList<>();
        for (String field : prefs.getAll().keySet()) if (field.startsWith("id:")) ids.add(field.substring(3));
        Collections.sort(ids,(a,b) -> Long.compare(prefs.getLong("at:"+a,0),prefs.getLong("at:"+b,0)));
        List<String> rows = new ArrayList<>();
        for (String id : ids) rows.add(date(prefs.getLong("at:"+id,0))+" · "+prefs.getString("title:"+id,id));
        AlertDialog.Builder dialog = new AlertDialog.Builder(host).setTitle(R.string.pad_reminders)
                .setNegativeButton(android.R.string.cancel,null);
        if (!rows.isEmpty() && !notificationsEnabled(host)) {
            dialog.setTitle(host.getString(R.string.pad_reminders)+" · "+host.getString(R.string.pad_notifications_off));
            dialog.setPositiveButton(R.string.pad_notification_options,(d,i) -> {
                Intent settings = Build.VERSION.SDK_INT >= 26 ?
                        new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,host.getPackageName()) :
                        new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:"+host.getPackageName()));
                try { host.startActivity(settings); }
                catch (ActivityNotFoundException ignored) {
                    Toast.makeText(host,R.string.pad_reminder_muted,Toast.LENGTH_LONG).show();
                }
            });
        }
        if (rows.isEmpty()) dialog.setMessage(R.string.pad_no_reminders);
        else dialog.setItems(rows.toArray(new String[0]),(d,index) -> {
            if (!current(host,key)) return;
            String id = ids.get(index), title = prefs.getString("title:"+id,id);
            new AlertDialog.Builder(host).setTitle(title).setMessage(date(prefs.getLong("at:"+id,0)))
                    .setPositiveButton(R.string.pad_watch_now,(a,i) -> {
                        if (!current(host,key)) return;
                        Video video = Video.from(id);
                        video.title = title;
                        if (OfflineVideos.localOnly(host) || OfflineVideos.disconnected(host)) {
                            if (OfflineVideos.saved(host,id)) OfflineVideos.playSaved(host,Collections.singletonList(video));
                            else Toast.makeText(host,R.string.pad_not_saved_offline,Toast.LENGTH_LONG).show();
                        } else PlaybackPresenter.instance(host).openVideo(video);
                    }).setNeutralButton(R.string.pad_remind_me,(a,i) -> choose(host,key,id,title))
                    .setNegativeButton(R.string.pad_remove_reminder,(a,i) -> {
                        if (current(host,key)) { clear(host,key,id); inbox(host); }
                    }).show();
        });
        dialog.show();
    }

    private static boolean notificationsEnabled(Context host) {
        if (!NotificationManagerCompat.from(host).areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT < 26) return true;
        NotificationChannel channel = host.getSystemService(NotificationManager.class).getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    @Override public Result doWork() {
        Context context = getApplicationContext();
        String key = getInputData().getString("owner"), token = getInputData().getString("token");
        if (key == null || token == null) return Result.failure();
        synchronized (LOCK) {
            if (isStopped() || !matches(store(context,key),token)) return Result.success();
            NotificationManagerCompat manager = NotificationManagerCompat.from(context);
            if (!manager.areNotificationsEnabled()) return Result.success();
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(new NotificationChannel(CHANNEL,context.getString(R.string.pad_reminders),
                        NotificationManager.IMPORTANCE_DEFAULT));
            }
            NotificationCompat.Builder note = new NotificationCompat.Builder(context,CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder).setAutoCancel(true)
                    .setContentTitle(context.getString(R.string.pad_reminders))
                    .setContentText(context.getString(R.string.pad_reminder_open));
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (intent != null) note.setContentIntent(PendingIntent.getActivity(context,8412,intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            try { manager.notify(token,1,note.build()); }
            catch (SecurityException ignored) { /* The inbox remains accessible without permission. */ }
        }
        return Result.success();
    }
}
