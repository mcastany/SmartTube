package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import androidx.work.*;
import com.liskovsoft.smartyoutubetv2.common.R;
import java.io.*;
import java.util.*;
import org.json.JSONArray;

/** Persist a batch outside WorkManager's input-size limit. Each completed document is checkpointed. */
public final class AudioExportWorker extends Worker {
    private static final String CHANNEL = "audio_exports";
    private static final int NOTICE = 41012;
    private static final Object LOCK = new Object();
    private final Context app;
    private final SharedPreferences job;
    private final Map<String,Uri> folders = new HashMap<>();
    private final Map<Uri,Map<String,Uri>> directories=new HashMap<>();
    private boolean foreground;
    private long started;
    private int initial;
    private String library;

    public AudioExportWorker(Context context,WorkerParameters params) {
        super(context,params);
        app=getApplicationContext();
        job=state(app);
    }

    private static SharedPreferences state(Context c) { return c.getSharedPreferences(CHANNEL,0); }

    static String retryKey(String library) { return "retry."+library; }

    static Set<String> retries(SharedPreferences prefs,String owner) {
        Set<String> keys=new LinkedHashSet<>(prefs.getStringSet(retryKey(owner),Collections.emptySet()));
        // Preserve the last batch from versions that only stored a single failure list.
        if (owner.equals(prefs.getString("owner",null))) keys.addAll(prefs.getStringSet("failed",Collections.emptySet()));
        return keys;
    }

    static final class Progress {
        final Set<String> failed;
        int written, skipped, originals;

        Progress(SharedPreferences job,String library) {
            failed=retries(job,library);
            originals=job.getInt("originals",0);
            skipped=job.getInt("skipped",0);
            written=job.getInt("written",Math.max(0,job.getInt("done",0)-job.getStringSet("failed",Collections.emptySet()).size()));
        }

        void record(String key,AudioExport.Outcome outcome) {
            switch (outcome) {
                case FAILED: failed.add(key); break;
                case ORIGINAL: originals++; failed.remove(key); break;
                case WRITTEN: written++; failed.remove(key); break;
                case SKIPPED: skipped++; break;
            }
        }
    }

    static int missingGrants(boolean read,boolean write){
        return (read?0:Intent.FLAG_GRANT_READ_URI_PERMISSION) | (write?0:Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    }

    static synchronized void start(Context c,Uri tree,List<String> files,String owner,String album,int arrangement,boolean skip) {
        if (files.isEmpty() || !DownloadLibraries.current(c).equals(owner)) return;
        SharedPreferences state=state(c);
        if (state.contains("active")) {
            show(c,c.getString(R.string.export_busy));
            return;
        }
        String id=UUID.randomUUID().toString();
        try {
            TransferGrants.acquire(c,tree,id,missingGrants(false,false));
        } catch (SecurityException denied) {
            show(c,c.getString(R.string.export_permission));
            return;
        }
        String prior=state.getString("owner",null);
        SharedPreferences.Editor edit=state.edit();
        if (prior!=null) edit.putStringSet(retryKey(prior),retries(state,prior));
        edit.remove("reportBytes").remove("lowSpace").remove("failed").remove("cancel").remove("status").remove("done").remove("written").remove("originals").remove("skipped")
                .remove("acquired").putString("account",LocalHistory.owner(c))
                .putString("active",id).putString("owner",owner).putString("tree",tree.toString())
                .putString("files",new JSONArray(files).toString()).putString("album",album).putInt("layout",arrangement)
                .putBoolean("skip",skip).apply();
        schedule(c,id);
        show(c,c.getString(R.string.audio_exporting));
    }

    private static void schedule(Context c,String id) {
        WorkManager.getInstance(c).enqueueUniqueWork("export-"+id,ExistingWorkPolicy.KEEP,new OneTimeWorkRequest.Builder(AudioExportWorker.class)
                .setInputData(new Data.Builder().putString("batch",id).build()).build());
    }

    // Old retry sets are keyed by download library, independently of the last export.
    static synchronized Set<String> migrateRetries(SharedPreferences state,String library,String scope){
        Set<String> failed=retries(state,scope);
        Set<String> legacy=retries(state,library);
        if(!legacy.isEmpty()){
            failed.addAll(legacy);
            SharedPreferences.Editor edit=state.edit().putStringSet(retryKey(scope),new HashSet<>(failed))
                    .remove(retryKey(library));
            if(library.equals(state.getString("owner",null)))edit.remove("failed");
            edit.apply();
        }
        return failed;
    }

    public static boolean pending(Activity host,Runnable newExport) {
        SharedPreferences state=state(host);
        String owner=DownloadLibraries.current(host);
        String scope=ListeningQueue.scope(host);
        if (state.contains("active")) {
            if (!owner.equals(state.getString("owner",null)) || !sameOwner(host,state,owner)) {
                show(host,host.getString(R.string.export_busy));
                return true;
            }
            String batch=state.getString("active",null);
            if(batch==null)return false;
            schedule(host,batch);
            new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.audio_export)
                    .setMessage(state.getString("status",host.getString(R.string.audio_exporting)))
                    .setNegativeButton(android.R.string.ok,null)
                    .setPositiveButton(R.string.export_stop,(d,i)->cancel(state,batch)).show();
            return true;
        }
        Set<String> failed=migrateRetries(state,owner,scope);
        if (failed.isEmpty()) return false;
        ArrayList<String> files=new ArrayList<>();
        for (String key:failed) if (DownloadKey.validFile(key) && DownloadLibraries.visible(host,key,owner)
                && DownloadStorage.file(host,key).isFile()) files.add(key);
        if (files.isEmpty()) return false;
        String[] names=new String[files.size()];
        boolean[] selected=new boolean[files.size()];
        Arrays.fill(selected,true);
        for (int i=0;i<names.length;i++) names[i]=AudioLibrary.tags(host,files.get(i)).title;
        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_retry_jobs)
                .setMultiChoiceItems(names,selected,(d,i,checked)->selected[i]=checked)
                .setNeutralButton(R.string.export_new,(d,i)->newExport.run())
                .setNegativeButton(R.string.export_dismiss,(d,i)->{
                    if (state.contains("active") || !scope.equals(ListeningQueue.scope(host))) return;
                    SharedPreferences.Editor editor=state.edit().remove(retryKey(scope));
                    if (owner.equals(state.getString("owner",null))) editor.remove("failed");
                    editor.apply();
                })
                .setPositiveButton(R.string.tablet_retry,(d,i)->{
                    if (!scope.equals(ListeningQueue.scope(host))) return;
                    for (int j=selected.length-1;j>=0;j--) if (!selected[j]) files.remove(j);
                    AudioExport.choose(host,files);
                }).show();
        return true;
    }

    static void show(Context c,String text) {
        new android.os.Handler(c.getMainLooper()).post(()->Toast.makeText(c,text,Toast.LENGTH_LONG).show());
    }
    String album() { return job.getString("album",""); }
    static boolean sameOwner(Context c,SharedPreferences state,String library){
        return library.equals(DownloadLibraries.current(c)) &&
                LocalHistory.owner(c).equals(state.getString("account",null));
    }
    boolean cancelled() {
        return isStopped() || job.getBoolean("cancel",false) || !sameOwner(app,job,library);
    }
    private void update(int done,int total) {
        String status=app.getString(R.string.audio_exporting)+" "+done+" / "+total;
        if (done>initial) {
            long seconds=(android.os.SystemClock.elapsedRealtime()-started)*(total-done)/(done-initial)/1000;
            if (seconds>1) status+=" · ≈ "+android.text.format.DateUtils.formatElapsedTime(seconds);
        }
        job.edit().putString("status",status).apply();
        NotificationManager manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT>=26) manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                app.getString(R.string.audio_export),NotificationManager.IMPORTANCE_LOW));
        Intent cancel=new Intent(app,Cancel.class).putExtra("batch",job.getString("active",""));
        Notification notice=new NotificationCompat.Builder(app,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle(app.getString(R.string.audio_exporting)).setContentText(status).setOnlyAlertOnce(true)
                .setOngoing(true).setProgress(total,done,false).addAction(0,app.getString(R.string.export_stop),
                        PendingIntent.getBroadcast(app,NOTICE,cancel,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE)).build();
        try {
            if (!foreground) {
                setForegroundAsync(new ForegroundInfo(NOTICE,notice,Build.VERSION.SDK_INT>=29 ?
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC : 0)).get();
                foreground=true;
            } else manager.notify(NOTICE,notice);
        } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        catch (Exception denied) { android.util.Log.w("AudioExport","Progress notification unavailable"); }
    }

    static synchronized void cancel(SharedPreferences state,String batch){
        if(batch!=null && batch.equals(state.getString("active",null)))state.edit().putBoolean("cancel",true).apply();
    }

    public static final class Cancel extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent intent) {
            String id=intent.getStringExtra("batch");
            cancel(state(c),id);
        }
    }

    static String assignment(String key,String label){
        return UUID.nameUUIDFromBytes((key+"\n"+label).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    // Reserve the actual destination name, including unsuffixed names. Keep titles
    // and source identifiers out of the index. The export worker serializes batches.
    static String plannedName(SharedPreferences registry,String parent,String label,String key){
        return plannedName(registry,registry,parent,label,key);
    }

    private static String plannedName(SharedPreferences registry,SharedPreferences oldNames,
                                      String parent,String label,String key){
        int dot=label.lastIndexOf('.');
        String stem=label.substring(0,dot),extension=label.substring(dot);
        String owner=assignment("source",key);
        String slot="slot."+assignment(parent,assignment(owner,label.toLowerCase(Locale.ROOT)));
        int number=registry.getInt(slot,0);
        if(number==0){
            // Older versions saved only numeric suffixes, before extension conversion.
            String legacy=oldNames.getString(assignment(key,stem+".m4a"),"");
            number=legacy.matches(" \\([0-9]{1,8}\\)")?
                    Math.max(1,Integer.parseInt(legacy.substring(2,legacy.length()-1))):1;
        }
        String base=stem;
        int offset=0;
        java.util.regex.Matcher suffix=java.util.regex.Pattern.compile("^(.+) \\(([0-9]{1,8})\\)$").matcher(stem);
        // Increment a suffix only if this app assigned it. Preserve years and episode numbers.
        String generated="generated."+assignment(parent,label.toLowerCase(Locale.ROOT));
        if(suffix.matches() && registry.getBoolean(generated,false)){
            base=suffix.group(1);
            offset=Math.max(0,Integer.parseInt(suffix.group(2))-1);
        }
        for(;;number++){
            String candidate=(number==1?stem:base+" ("+(number+offset)+")")+extension;
            String reserved="owner."+assignment(parent,candidate.toLowerCase(Locale.ROOT));
            String prior=registry.getString(reserved,null);
            if(prior!=null && !prior.equals(owner))continue;
            if(prior==null || !registry.contains(slot)){
                SharedPreferences.Editor edit=registry.edit().putString(reserved,owner).putInt(slot,number);
                if(number>1)edit.putBoolean("generated."+assignment(parent,candidate.toLowerCase(Locale.ROOT)),true);
                edit.apply();
            }
            return candidate;
        }
    }

    String name(Uri tree,Uri parent,String key,String label){
        return destinationName(app,library,tree,parent,key,label);
    }

    static String destinationName(Context app,String library,Uri tree,Uri parent,String key,String label){
        SharedPreferences oldNames=app.getSharedPreferences("exportNames."+assignment(library,tree.toString()),0);
        // Two selected trees may point at the same physical subfolder.
        String folder=assignment(parent.getAuthority(),DocumentsContract.getDocumentId(parent));
        SharedPreferences registry=app.getSharedPreferences("exportOwners."+folder,0);
        return plannedName(registry,oldNames,folder,label,key);
    }

    public static boolean reportUnavailable(Context c){
        return !PrivateSession.active() && state(c).getBoolean("reportUnavailable."+ListeningQueue.scope(c),false);
    }

    public static String lastResult(Context c){
        return PrivateSession.active()?null:state(c).getString("summary."+ListeningQueue.scope(c),null);
    }

    private Uri child(Uri tree,Uri parent,String name) {
        String lookup=name.toLowerCase(Locale.ROOT);
        if(directories.containsKey(parent))return directories.get(parent).get(lookup);
        Map<String,Uri> entries=new HashMap<>();
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(parent));
        try (android.database.Cursor cursor=app.getContentResolver().query(children,new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)) {
            if (cursor==null) throw new IllegalStateException();
            while(cursor.moveToNext()){
                String label=cursor.getString(1);
                if(label!=null)entries.put(label.toLowerCase(Locale.ROOT),
                        DocumentsContract.buildDocumentUriUsingTree(tree,cursor.getString(0)));
            }
        }
        directories.put(parent,entries);
        return entries.get(lookup);
    }

    Uri folder(Uri tree,MusicTags tags) throws IOException {
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        int layout=job.getInt("layout",0);
        String group=layout==1 ? tags.artist : layout==2 ? tags.album : "";
        if (group.isEmpty()) return parent;
        String label=AudioExport.filename("",group,"Audio");
        label=label.substring(0,label.length()-4);
        if (label.equals(".") || label.equals("..")) return parent;
        if (folders.containsKey(label)) return folders.get(label);
        Uri dir=child(tree,parent,label);
        if (dir==null) dir=DocumentsContract.createDocument(app.getContentResolver(),parent,DocumentsContract.Document.MIME_TYPE_DIR,label);
        if (dir==null) throw new IOException();
        folders.put(label,dir);
        return dir;
    }

    void lowSpace() {
        if (!job.getBoolean("lowSpace",false)) show(app,app.getString(R.string.music_low_space));
        job.edit().putBoolean("lowSpace",true).apply();
    }

    static boolean sameDocument(Uri a,Uri b) {
        if (a.equals(b)) return true;
        try {
            return Objects.equals(a.getAuthority(),b.getAuthority()) &&
                    DocumentsContract.getDocumentId(a).equals(DocumentsContract.getDocumentId(b));
        } catch (RuntimeException invalid) { return false; }
    }

    boolean skip(Uri tree,Uri parent,String name) throws IOException {
        Set<String> pending=unfinished(job,library);
        if (pending.isEmpty() && !job.getBoolean("skip",false)) return false;
        Uri existing=child(tree,parent,name);
        if (existing==null) return false;
        for (String uri:pending) if (sameDocument(existing,Uri.parse(uri)))
            throw new IOException("Previous incomplete export could not be removed");
        return job.getBoolean("skip",false);
    }

    void created(Uri target) throws IOException {
        if (!job.edit().putString("partial",target.toString()).commit()) throw new IOException();
    }

    static Set<String> unfinished(SharedPreferences prefs,String owner) {
        Set<String> pending=new HashSet<>(prefs.getStringSet("unfinished."+owner,Collections.emptySet()));
        String partial=prefs.getString("partial",null);
        if (partial!=null && owner.equals(prefs.getString("owner",null))) pending.add(partial);
        return pending;
    }

    interface Delete { boolean remove(Uri uri) throws Exception; }

    static void cleanPending(SharedPreferences job,String library,Delete delete) {
        Set<String> pending=unfinished(job,library);
        for (Iterator<String> it=pending.iterator();it.hasNext();) {
            Uri uri=Uri.parse(it.next());
            try {
                if (delete.remove(uri)) it.remove();
            } catch (Exception ignored) {
                // A revoked grant can be restored by picking this folder again.
            }
        }
        job.edit().putStringSet("unfinished."+library,pending).remove("partial").commit();
    }

    private void cleanup() {
        Uri tree=Uri.parse(job.getString("tree",""));
        cleanPending(job,library,uri->{
            try {
                if(DocumentsContract.deleteDocument(app.getContentResolver(),uri))return true;
            } catch(SecurityException revoked){ /* Try the newly granted tree below. */ }
            if(!java.util.Objects.equals(tree.getAuthority(),uri.getAuthority()))return false;
            Uri granted=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getDocumentId(uri));
            return !granted.equals(uri) && sameDocument(granted,uri) &&
                    DocumentsContract.deleteDocument(app.getContentResolver(),granted);
        });
    }

    @Override public Result doWork() {
        synchronized (LOCK) {
            String id=getInputData().getString("batch");
            if (id==null || !id.equals(job.getString("active",null))) return Result.success();
            library=job.getString("owner","");
            Uri tree=Uri.parse(job.getString("tree",""));
            String reportOwner=job.contains("account")?job.getString("account","")+"."+library:library;
            Progress progress=new Progress(job,reportOwner);
            Set<String> failed=progress.failed;
            started=android.os.SystemClock.elapsedRealtime();
            initial=job.getInt("done",0);
            TransferReport report=new TransferReport(app,reportOwner,true,id);
            report.resume(initial==0?0:job.getLong("reportBytes",-1));
            File temp=new File(app.getCacheDir(),"audio-export-"+id+".m4a");
            try {
                cleanup();
                JSONArray files=new JSONArray(job.getString("files","[]"));
                int done=initial;
                for (;done<files.length();done++) {
                    if (cancelled()) break;
                    update(done,files.length());
                    String key=files.getString(done);
                    AudioExport.Outcome outcome=AudioExport.copy(app,tree,key,library,this,temp);
                    if (outcome==AudioExport.Outcome.FAILED) {
                        cleanup();
                        if (cancelled()) break;
                    }
                    if(outcome!=AudioExport.Outcome.WRITTEN && sameOwner(app,job,library)){
                        int reason=outcome==AudioExport.Outcome.SKIPPED?R.string.ux_file_exists:
                                outcome==AudioExport.Outcome.ORIGINAL?R.string.ux_original_reason:R.string.pad_transfer_error;
                        report.add(AudioLibrary.tags(app,key).title,app.getString(reason));
                    }
                    progress.record(key,outcome);
                    if (!job.edit().remove("partial").remove("failed").putInt("done",done+1).putLong("reportBytes",report.checkpoint())
                            .putInt("originals",progress.originals).putInt("written",progress.written).putInt("skipped",progress.skipped)
                            .putStringSet(retryKey(reportOwner),new HashSet<>(failed)).commit()) return Result.retry();
                }
                if (isStopped()) return Result.retry();
                if (done<files.length()) {
                    for (int i=done;i<files.length();i++) failed.add(files.getString(i));
                    job.edit().remove("failed").putStringSet(retryKey(reportOwner),new HashSet<>(failed)).commit();
                }
                String summary=app.getString(progress.originals>0?R.string.ux_full_exports:R.string.audio_export_result,progress.written,files.length())
                            +(progress.originals==0 ? "" : " · "+app.getString(R.string.ux_tag_fallback,progress.originals))
                            +(progress.skipped==0 ? "" : " · "+app.getString(R.string.export_skipped,progress.skipped))
                            +((files.length()-progress.written-progress.skipped-progress.originals)==0?"":" · "+
                                    app.getString(R.string.ux_incomplete,files.length()-progress.written-progress.skipped-progress.originals))
                            +(failed.isEmpty() ? "" : " · "+app.getString(R.string.pad_retry_jobs));
                report.finish(true);
                job.edit().putString("summary."+reportOwner,summary)
                        .putBoolean("reportUnavailable."+reportOwner,report.unavailable()).apply();
                report=null;
                if(sameOwner(app,job,library))show(app,summary);
            } catch (org.json.JSONException malformed) {
                show(app,app.getString(R.string.pad_transfer_error));
            } finally {
                if(report!=null)report.finish(false);
                temp.delete();
            }
            TransferGrants.release(app,tree,id,job.getInt("acquired",0));
            job.edit().remove("active").remove("files").remove("tree").commit();
            return Result.success();
        }
    }
}
