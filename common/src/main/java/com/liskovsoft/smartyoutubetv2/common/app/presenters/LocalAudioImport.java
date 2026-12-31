package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.widget.Toast;
import androidx.work.*;
import com.liskovsoft.smartyoutubetv2.common.R;
import java.io.*;
import java.util.UUID;

/** A read-only folder grant. Keep original media intact and publish each verified copy atomically. */
public final class LocalAudioImport extends Activity {
    public static void choose(Activity host){
        if(!PrivateSession.active())host.startActivity(new Intent(host,LocalAudioImport.class)
                .putExtra("owner",ListeningQueue.scope(host)));
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(state==null)try{
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),1);
        }catch(ActivityNotFoundException missing){finish();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        String owner=getIntent().getStringExtra("owner");
        Uri tree=data==null?null:data.getData();
        if(result==RESULT_OK && tree!=null && owner.equals(ListeningQueue.scope(this)) && !PrivateSession.active()){
            String token=UUID.randomUUID().toString();
            try{
                Data input=new Data.Builder().putString("owner",owner).putString("tree",tree.toString())
                        .putString("grant",token).build();
                TransferGrants.acquire(this,tree,token,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                // Copy serializes imports. Independent work lets each request release its own grant
                // even if an earlier import fails or its owner changes.
                WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(Copy.class).setInputData(input).build());
                Toast.makeText(this,R.string.music_import_busy,Toast.LENGTH_SHORT).show();
            }catch(RuntimeException denied){
                TransferGrants.release(this,tree,token,0);
                Toast.makeText(this,R.string.export_permission,Toast.LENGTH_LONG).show();
            }
        }
        finish();
    }
    static SharedPreferences reports(Context c){
        return reports(c,ListeningQueue.scope(c));
    }
    static SharedPreferences reports(Context c,String owner){
        return c.getSharedPreferences("imports."+owner,0);
    }
    public static String report(Context c){
        return PrivateSession.active()?null:reports(c).getString("report",null);
    }

    static final class Report {
        static final int MAX=100;
        final java.util.List<String> errors=new java.util.ArrayList<>(), unchanged=new java.util.ArrayList<>();
        boolean truncated;
        TransferReport full;
        Report(){}
        Report(Context app,String owner){full=new TransferReport(app,owner,false);}
        void close(){if(full!=null){full.finish(false);full=null;}}
        void add(String file,String reason,boolean same){
            if(full!=null)full.add(file,reason);
            java.util.List<String> group=same?unchanged:errors;
            if(group.size()>=MAX){truncated=true;return;}
            String name=file==null?"?":file.substring(0,Math.min(file.length(),160));
            group.add(name.replace('\n',' ').replace('\r',' ')+" · "+reason);
        }
        String render(Context c,String summary){
            if(full!=null){
                boolean stored=full.finish(true);
                full=null;
                if(stored && truncated)return summary;
            }
            StringBuilder result=new StringBuilder(summary);
            if(truncated)result.append(" · ").append(c.getString(R.string.ux_report_limit,MAX));
            for(String error:errors)result.append("\n").append(c.getString(R.string.ux_report_failed)).append(" · ").append(error);
            for(String line:unchanged)result.append("\n").append(line);
            return result.toString();
        }
    }

    static final class Space {
        long used, revision=-1;
        long bytes(Context app,long temporary){
            long current=OfflineVideos.revision();
            if(current!=revision){
                used=OfflineVideos.used(app)-temporary;
                revision=current;
            }
            return used;
        }
        void added(long delta){
            used+=delta;
            OfflineVideos.changed();
            revision++;
        }
    }

    static void saveInterrupted(Context app,String owner,Report details,int imported,int unchanged,int failed){
        String summary=app.getString(R.string.ux_interrupted,imported+unchanged+failed)+" · "+
                app.getString(R.string.ux_summary,imported,unchanged,failed);
        if(owner!=null)reports(app,owner).edit().putString("report",details.render(app,summary)).commit();
    }

    public static final class Copy extends Worker {
        private int reason;
        private final Space space=new Space();
        private final Context app;
        public Copy(Context context,WorkerParameters params){super(context,params);app=context.getApplicationContext();}
        private boolean valid(){
            return !isStopped() && !PrivateSession.active() && ListeningQueue.scope(app).equals(getInputData().getString("owner"))
                    && com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(app).isPasswordAccepted()
                    && !com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(app).isChildModeEnabled();
        }
        @Override public Result doWork(){
            synchronized(Copy.class){return copyFolder();}
        }
        private Result copyFolder(){
            Uri tree=Uri.parse(getInputData().getString("tree"));
            int imported=0,unchanged=0,failed=0;
            Report details=new Report(app,getInputData().getString("owner"));
            ContentResolver resolver=app.getContentResolver();
            try{
                if(!valid())return interrupted(details,imported,unchanged,failed);
                Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
                try(Cursor cursor=resolver.query(children,new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,
                        Document.COLUMN_MIME_TYPE},null,null,null)){
                    if(cursor==null)throw new IOException();
                    while(valid() && cursor.moveToNext()){
                        String mime=cursor.getString(2);
                        if(Document.MIME_TYPE_DIR.equals(mime))continue;
                        if(mime==null || !mime.startsWith("audio/")){
                            details.add(cursor.getString(1),app.getString(R.string.ux_unsupported),false);
                            failed++;
                            continue;
                        }
                        reason=R.string.ux_failed_import;
                        Uri uri=DocumentsContract.buildDocumentUriUsingTree(tree,cursor.getString(0));
                        try{
                            if(copy(uri,cursor.getString(1))){imported++;continue;}
                        }catch(Exception invalid){reason=R.string.ux_failed_import;}
                        if(!valid())return interrupted(details,imported,unchanged,failed);
                        if(reason==R.string.ux_unchanged)unchanged++;else failed++;
                        details.add(cursor.getString(1),app.getString(reason),reason==R.string.ux_unchanged);
                    }
                }
                if(!valid())return interrupted(details,imported,unchanged,failed);
                {
                    String summary=app.getString(R.string.ux_summary,imported,unchanged,failed);
                    reports(app,getInputData().getString("owner")).edit().putString("report",details.render(app,summary)).apply();
                    message(summary);
                }
                return Result.success();
            }catch(Exception error){
                if(!valid())return interrupted(details,imported,unchanged,failed);
                message(app.getString(R.string.pad_transfer_error));
                return Result.failure();
            }finally{
                details.close();
                if(!isStopped())TransferGrants.release(app,tree,getInputData().getString("grant"),
                        getInputData().getBoolean("release",false)?Intent.FLAG_GRANT_READ_URI_PERMISSION:0);
            }
        }
        private Result interrupted(Report details,int imported,int unchanged,int failed){
            saveInterrupted(app,getInputData().getString("owner"),details,imported,unchanged,failed);
            return Result.failure();
        }
        private void message(String text){
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->Toast.makeText(app,text,Toast.LENGTH_LONG).show());
        }
        static boolean identical(File a,File b) throws IOException {
            try(InputStream in=new FileInputStream(b)){return identical(a,in);}
        }
        static boolean identical(File a,InputStream in) throws IOException {
            if(!a.isFile() || in==null)return false;
            try(DataInputStream left=new DataInputStream(new FileInputStream(a))){
                byte[] x=new byte[65536],y=new byte[x.length];
                int n;
                while((n=in.read(y))!=-1){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    try{left.readFully(x,0,n);}catch(EOFException shorter){return false;}
                    for(int i=0;i<n;i++)if(x[i]!=y[i])return false;
                }
                return left.read()==-1;
            }
        }
        private boolean skip(int why){reason=why;return false;}
        private boolean copy(Uri uri,String display) throws Exception {
            String scope=DownloadLibraries.current(app);
            String key="local_"+UUID.nameUUIDFromBytes((scope+"|"+uri.getAuthority()+"|"+DocumentsContract.getDocumentId(uri))
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8))+"~a.mp4";
            File file=DownloadStorage.target(app,key,false);
            if(file==null || !DownloadStorage.writable(file.getParentFile()))return skip(R.string.pad_missing_volume);
            boolean replacing=file.isFile();
            if(replacing && !DownloadLibraries.visible(app,key))return skip(R.string.ux_busy);
            boolean same=false;
            if(replacing)try(InputStream in=app.getContentResolver().openInputStream(uri)){
                same=identical(file,in);
                if(same && (new File(file+".thumb").isFile() || new OfflineMetadata(app,key).data.optBoolean("artChecked")))
                    return skip(R.string.ux_unchanged);
            }
            String version=app.getSharedPreferences("offline",0).getString(key+".transferId","");
            File cover=new File(file+".thumb.part");
            File temp=new File(file+".part");
            long limit=OfflineVideos.storageLimit(app);
            long remaining=limit>0?limit-space.bytes(app,temp.length()+cover.length())+file.length():Long.MAX_VALUE;
            try{
                if(!same)try(InputStream in=app.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                    if(in==null)throw new IOException();
                    byte[] buf=new byte[65536];
                    int n;
                    while((n=in.read(buf))!=-1){
                        if((remaining-=n)<0)return skip(R.string.ux_limit);
                        if(isStopped())throw new InterruptedIOException();
                        out.write(buf,0,n);
                    }
                }
                MediaMetadataRetriever tags=new MediaMetadataRetriever();
                try{
                    tags.setDataSource((same?file:temp).getPath());
                    if(!"yes".equals(tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                            || "yes".equals(tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)))return skip(R.string.ux_unsupported);
                    String title=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                    if(title==null || title.trim().isEmpty()){
                        title=display==null?key:display;
                        int extension=title.lastIndexOf('.');
                        if(extension>0)title=title.substring(0,extension);
                    }
                    String artist=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                    String album=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
                    OfflineMetadata meta=new OfflineMetadata();
                    meta.data.put("Title",title).put("Channel",artist)
                            .put("OriginalMime",tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE));
                    meta.data.put("Genre",tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE))
                            .put("Year",tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR));
                    String track=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER);
                    if(track!=null && track.matches("[0-9]{1,5}(/.*)?"))meta.data.put("Track",Integer.parseInt(track.split("/")[0]));
                    String duration=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if(duration!=null)meta.duration(Long.parseLong(duration));
                    meta.data.put("Album",album).put("artChecked",true);
                    byte[] picture=tags.getEmbeddedPicture();
                    cover.delete();
                    if(picture!=null && picture.length>0 && picture.length<=4*1024*1024){
                        try(FileOutputStream art=new FileOutputStream(cover)){art.write(picture);}
                    }
                    if(same && !cover.isFile()){
                        if(valid() && (picture==null || picture.length==0 || picture.length>4*1024*1024))
                            OfflineVideos.markArtworkChecked(app,key,scope,version);
                        return skip(R.string.ux_unchanged);
                    }
                    if(!valid())throw new InterruptedIOException();
                    if(!OfflineVideos.acceptImport(app,temp,file,scope,title,meta,replacing,version,cover,same,space))
                        return skip(R.string.ux_busy);
                    return true;
                }finally{tags.release();}
            }finally{temp.delete();cover.delete();}
        }
    }
}
