package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import java.io.*;
import java.util.UUID;
import com.liskovsoft.smartyoutubetv2.common.R;

public final class MusicArtwork extends Activity {
    static File custom(Context c,File song){
        String id=AudioLibrary.prefs(c).getString(song.getName()+".cover","");
        return id.matches("[a-f0-9-]{36}")?new File(song+"."+id+".cover"):null;
    }
    static File file(Context c,File song){
        File art=custom(c,song);
        return art!=null && art.isFile()?art:new File(song+".thumb");
    }
    static void reset(Context c,File song){
        File old=custom(c,song);
        if(old!=null)old.delete();
        AudioLibrary.prefs(c).edit().remove(song.getName()+".cover").apply();
    }
    public static Drawable placeholder(Context c,String artist,String title){
        String text=artist==null || artist.trim().isEmpty()?title:artist;
        if(text==null || text.trim().isEmpty())text="♪";
        String[] parts=text.trim().split("\\s+");
        String initials=parts[0].substring(0,parts[0].offsetByCodePoints(0,1));
        if(parts.length>1){
            String last=parts[parts.length-1];
            initials+=last.substring(0,last.offsetByCodePoints(0,1));
        }
        Bitmap b=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);
        canvas.drawColor(Color.HSVToColor(new float[]{(text.hashCode()&65535)%360,.55f,.52f}));
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(34);
        paint.setColor(Color.WHITE);
        canvas.drawText(initials.toUpperCase(java.util.Locale.ROOT),48,60,paint);
        return new BitmapDrawable(c.getResources(),b);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(state==null)try{
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),1);
        }catch(ActivityNotFoundException e){fail();}
    }
    private void fail(){
        android.widget.Toast.makeText(this,R.string.tablet_unavailable,android.widget.Toast.LENGTH_SHORT).show();
        finish();
    }
    private static File listKey(Context c,String name){
        String id=UUID.nameUUIDFromBytes((ListeningQueue.scope(c)+"|"+name).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        return new File(c.getDir("offline",0),"list-"+id);
    }
    public static File listCover(Context c,String name){
        File file=custom(c,listKey(c,name));
        return file!=null && file.isFile()?file:null;
    }
    static void chooseList(Activity host,String name){
        if(PrivateSession.active())return;
        String scope=ListeningQueue.scope(host);
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(name)
                .setItems(new String[]{host.getString(R.string.music_cover),host.getString(R.string.music_reset_art)},(d,i)->{
                    if(!scope.equals(ListeningQueue.scope(host)) || PrivateSession.active())return;
                    if(i==1){reset(host,listKey(host,name));OfflineVideos.changed();return;}
                    host.startActivity(new Intent(host,MusicArtwork.class).putExtra("list",name)
                            .putExtra("library",DownloadLibraries.current(host)).putExtra("account",LocalHistory.owner(host)));
                }).show();
    }
    private boolean valid(String key){
        if(PrivateSession.active() || !DownloadLibraries.current(this).equals(getIntent().getStringExtra("library"))
                || !LocalHistory.owner(this).equals(getIntent().getStringExtra("account")))return false;
        String name=getIntent().getStringExtra("list");
        if(name!=null)return !PlaylistSync.read(DownloadedPlaylist.data(this),name).isEmpty();
        return DownloadKey.validFile(key) && DownloadLibraries.visible(this,key);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        String key=getIntent().getStringExtra("key");
        if(result!=RESULT_OK || data==null || data.getData()==null || !valid(key)){finish();return;}
        Uri uri=data.getData();
        String list=getIntent().getStringExtra("list");
        File song=list==null?DownloadStorage.file(this,key):listKey(this,list);
        String id=UUID.randomUUID().toString();
        File art=new File(song+"."+id+".cover");
        new Thread(()->{
            try{
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
                if(opts.outWidth<=0 || opts.outHeight<=0)throw new IOException();
                opts.inJustDecodeBounds=false;
                opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1024)opts.inSampleSize*=2;
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(art)){
                    Bitmap b=BitmapFactory.decodeStream(in,null,opts);
                    if(b==null || !b.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException();
                }
                runOnUiThread(()->{
                    if(valid(key) && (list!=null || song.isFile())){
                        reset(this,song);
                        AudioLibrary.prefs(this).edit().putString(song.getName()+".cover",id).apply();
                        OfflineVideos.changed();
                    }else art.delete();
                    finish();
                });
            }catch(Exception e){art.delete();runOnUiThread(this::fail);}
        },"Music artwork").start();
    }
}
