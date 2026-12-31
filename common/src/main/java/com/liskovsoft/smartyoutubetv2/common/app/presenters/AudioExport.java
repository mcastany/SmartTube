package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.R;
import java.io.*;
import java.util.ArrayList;

/** A one-time tree grant lets the user choose a different destination for each batch. */
public final class AudioExport extends Activity {
    public static void choose(Activity host, ArrayList<String> files) {
        if (files.isEmpty()) return;
        String owner=DownloadLibraries.current(host);
        String account=LocalHistory.owner(host);
        android.widget.LinearLayout panel=new android.widget.LinearLayout(host);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad=Math.round(host.getResources().getDisplayMetrics().density*20);
        panel.setPadding(pad,pad/2,pad,pad/2);
        android.widget.Spinner layout=new android.widget.Spinner(host);
        layout.setAdapter(new android.widget.ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,
                new String[]{host.getString(R.string.export_flat),host.getString(R.string.music_artist),host.getString(R.string.music_album)}));
        if (files.size()==1) {
            MusicTags preview=AudioLibrary.tags(host,files.get(0));
            android.widget.TextView text=new android.widget.TextView(host);
            String key=files.get(0);
            String label=filename(preview.artist,preview.title,DownloadKey.source(key));
            if(imported(key)){
                String mime=new OfflineMetadata(host,key).data.optString("OriginalMime");
                label=mime.isEmpty()?label.substring(0,label.length()-4):withExtension(label,mime);
            }
            text.setText(label+"\n"+preview.album);
            panel.addView(text);
        }
        panel.addView(layout,-1,Math.round(pad*2.5f));
        android.widget.CheckBox skip=new android.widget.CheckBox(host);
        skip.setText(R.string.export_skip);
        panel.addView(skip);
        android.widget.TextView space=new android.widget.TextView(host);
        space.setText(R.string.loading);
        panel.addView(space);
        new Thread(()->{
            long estimated=0;
            for(String file:files){
                if(!owner.equals(DownloadLibraries.current(host)))return;
                if(DownloadKey.validFile(file) && DownloadLibraries.visible(host,file))
                    estimated+=scratchEstimate(DownloadStorage.file(host,file));
            }
            String label="≈ "+android.text.format.Formatter.formatFileSize(host,estimated);
            host.runOnUiThread(()->space.setText(label));
        },"Estimate audio export").start();
        java.util.Set<String> ids=new java.util.HashSet<>();
        for (String file:files) ids.add(DownloadKey.source(file));
        java.util.List<String> albums=new ArrayList<>();
        albums.add(host.getString(R.string.music_album)+" · "+host.getString(R.string.tablet_off));
        for (java.util.Map.Entry<String,java.util.List<com.liskovsoft.smartyoutubetv2.common.app.models.data.Video>> entry:
                DownloadedPlaylist.available(DownloadedPlaylist.data(host),ids).entrySet()) {
            java.util.Set<String> members=new java.util.HashSet<>();
            for (com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video:entry.getValue()) members.add(video.videoId);
            if (members.containsAll(ids)) albums.add(entry.getKey());
        }
        android.widget.Spinner album=new android.widget.Spinner(host);
        if (albums.size()>1) {
            android.widget.TextView label=new android.widget.TextView(host);
            label.setText(R.string.export_album);
            panel.addView(label);
            album.setAdapter(new android.widget.ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,albums));
            panel.addView(album,-1,Math.round(pad*2.5f));
        }
        android.widget.ScrollView scroll=new android.widget.ScrollView(host);
        scroll.addView(panel);
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.audio_export)
                .setView(scroll).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.audio_folder,(d,i)-> {
                    if (account.equals(LocalHistory.owner(host)) && owner.equals(DownloadLibraries.current(host))) host.startActivity(new Intent(host,AudioExport.class)
                            .putStringArrayListExtra("files",files).putExtra("library",owner).putExtra("account",account)
                            .putExtra("album",album.getSelectedItemPosition()>0 ? albums.get(album.getSelectedItemPosition()) : "")
                            .putExtra("layout",layout.getSelectedItemPosition()).putExtra("skip",skip.isChecked()));
                }).show();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION),1);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this,R.string.audio_folder_missing,Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        Uri tree = data == null ? null : data.getData();
        if (request == 1 && result == RESULT_OK && tree != null && ContentResolver.SCHEME_CONTENT.equals(tree.getScheme())) {
            ArrayList<String> files = getIntent().getStringArrayListExtra("files");
            String library = getIntent().getStringExtra("library");
            if(!LocalHistory.owner(this).equals(getIntent().getStringExtra("account"))){
                Toast.makeText(this,R.string.touch_library_changed,Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            AudioExportWorker.start(getApplicationContext(),tree,files,library,getIntent().getStringExtra("album"),getIntent().getIntExtra("layout",0),
                    getIntent().getBooleanExtra("skip",false));
        }
        finish();
    }

    static String filename(String channel,String title,String id) {
        String label = (channel.isEmpty() ? title : channel+" - "+title)
                .replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]"," ").trim();
        if (label.isEmpty()) label = id;
        if (label.codePointCount(0,label.length()) > 60) label = label.substring(0,label.offsetByCodePoints(0,60));
        return label+".m4a";
    }

    static boolean imported(String key){
        return key.matches("local_[0-9a-f-]{36}~a[.]mp4");
    }

    static String withExtension(String name,String mime){
        return name.substring(0,name.lastIndexOf('.')+1)+extension(mime);
    }

    static String extension(String mime){
        switch(mime){
            case "audio/mpeg":return "mp3";
            case "audio/flac":case "audio/x-flac":return "flac";
            case "audio/x-wav":case "audio/wav":return "wav";
            case "audio/ogg":case "application/ogg":return "ogg";
            case "audio/opus":return "opus";
            case "audio/mp4":case "video/mp4":return "m4a";
            case "audio/aac":case "audio/aac-adts":return "aac";
            default:
                String ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                return ext==null?"bin":ext;
        }
    }

    private static String importedMime(Context app,String key,File original) throws IOException{
        String mime=new OfflineMetadata(app,key).data.optString("OriginalMime");
        if(!mime.isEmpty())return mime;
        android.media.MediaMetadataRetriever reader=new android.media.MediaMetadataRetriever();
        try{
            reader.setDataSource(original.getPath());
            mime=reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            return mime==null?"application/octet-stream":mime;
        }finally{reader.release();}
    }

    private static byte[] cover(File file) { return cover(file,false); }
    private static byte[] cover(File file,boolean compact) {
        android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(file.getPath(),options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > (compact?320:1024)) options.inSampleSize *= 2;
        android.graphics.Bitmap image = android.graphics.BitmapFactory.decodeFile(file.getPath(),options);
        if (image == null) return null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            for(int quality=90;quality>=30;quality-=15){
                bytes.reset();
                if(!image.compress(android.graphics.Bitmap.CompressFormat.JPEG,quality,bytes))return null;
                if(!compact || bytes.size()<=32768)return bytes.toByteArray();
            }
            return null;
        } finally { image.recycle(); }
    }

    // Flatten segmented MP4 into a conventional M4A, keeping the compressed AAC packets intact.
    private static void remux(File source,File target,AudioExportWorker worker) throws IOException {
        android.media.MediaExtractor extractor = new android.media.MediaExtractor();
        try {
            extractor.setDataSource(source.getPath());
            int audio = 0;
            while (audio < extractor.getTrackCount() && !"audio/mp4a-latm".equals(
                    extractor.getTrackFormat(audio).getString(android.media.MediaFormat.KEY_MIME))) audio++;
            if (audio == extractor.getTrackCount()) throw new IOException("Missing AAC track");
            android.media.MediaFormat format = extractor.getTrackFormat(audio);
            if (!"audio/mp4a-latm".equals(format.getString(android.media.MediaFormat.KEY_MIME))) throw new IOException("Expected AAC");
            extractor.selectTrack(audio);
            android.media.MediaMuxer mux = new android.media.MediaMuxer(target.getPath(),
                    android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            try {
                int track = mux.addTrack(format);
                mux.start();
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocateDirect(256*1024);
                android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
                long first = extractor.getSampleTime();
                if (extractor.getSampleTrackIndex() < 0) throw new IOException("Empty audio track");
                int samples=0;
                do {
                    if (++samples%128==0 && worker.cancelled()) throw new InterruptedIOException();
                    buffer.clear();
                    int bytes = extractor.readSampleData(buffer,0);
                    if (bytes < 0) throw new IOException("Unreadable audio");
                    info.set(0,bytes,extractor.getSampleTime()-first,android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME);
                    mux.writeSampleData(track,buffer,info);
                } while (extractor.advance());
                mux.stop();
            } finally { mux.release(); }
        } finally { extractor.release(); }
    }

    enum Outcome { WRITTEN, ORIGINAL, SKIPPED, FAILED }

    static long scratchEstimate(File source) {
        android.media.MediaExtractor extractor=new android.media.MediaExtractor();
        try {
            extractor.setDataSource(source.getPath());
            for(int i=0;i<extractor.getTrackCount();i++) {
                android.media.MediaFormat f=extractor.getTrackFormat(i);
                if (!"audio/mp4a-latm".equals(f.getString(android.media.MediaFormat.KEY_MIME))) continue;
                if (!f.containsKey("durationUs")) break;
                long rate=f.containsKey("bitrate") ? f.getInteger("bitrate") : 320000;
                if(f.getLong("durationUs")<=0)break;
                return Math.min(source.length(),(long)((rate>0?rate:320000)*1.12*f.getLong("durationUs")/8000000d));
            }
        } catch (IOException | RuntimeException ignored) {
        } finally { extractor.release(); }
        return source.length();
    }

    static Outcome copy(Context app,Uri tree,String key,String library,AudioExportWorker worker,File temp) {
        if (!DownloadKey.validFile(key) || !DownloadLibraries.visible(app,key,library)) return Outcome.FAILED;
        ContentResolver resolver = app.getContentResolver();
        Uri target = null;
        try {
            File original = DownloadStorage.file(app,key);
            MusicTags tags = AudioLibrary.tags(app,key);
            boolean fillAlbum=tags.album.isEmpty() && !worker.album().isEmpty();
            if(fillAlbum)tags.album=worker.album();
            String name = filename(tags.artist,tags.title,DownloadKey.source(key));
            boolean imported=imported(key);
            String mime=imported?importedMime(app,key,original):"audio/mp4";
            if(imported)name=withExtension(name,mime);
            Uri parent = worker.folder(tree,tags);
            name=worker.name(tree,parent,key,name);
            if (worker.skip(tree,parent,name)) return Outcome.SKIPPED;
            File custom=imported?MusicArtwork.custom(app,original):null;
            boolean edited=imported && (fillAlbum || custom!=null || AudioLibrary.prefs(app).getBoolean(key+".music.edited",false)
                    || AudioLibrary.prefs(app).contains(key+".music.track"));
            if (!imported && scratchEstimate(original)+2L*1024*1024>app.getCacheDir().getUsableSpace()) {
                worker.lowSpace();
                return Outcome.FAILED;
            }
            boolean originalOnly=false;
            if(edited)try{
                tags.source="";
                byte[] jpeg=custom==null?null:cover(custom,"ogg".equals(extension(mime)) || "opus".equals(extension(mime)));
                if(custom!=null && jpeg==null)throw new IOException("Cannot read custom cover");
                if("m4a".equals(extension(mime))){
                    try(InputStream in=new FileInputStream(original);OutputStream copy=new FileOutputStream(temp)){
                        byte[] buffer=new byte[65536];
                        int n;
                        while((n=in.read(buffer))!=-1){
                            if(worker.cancelled())throw new InterruptedIOException();
                            copy.write(buffer,0,n);
                        }
                    }
                    M4aTags.append(temp,tags,jpeg);
                }else ImportedTags.write(original,temp,extension(mime),tags,jpeg,worker);
            }catch(IOException | RuntimeException unsupported){
                if(worker.cancelled())return Outcome.FAILED;
                // The destination is still untouched. Preserve the source in its native format.
                originalOnly=true;
            }
            if(!imported){
                remux(original,temp,worker);
                M4aTags.append(temp,tags,cover(MusicArtwork.file(app,original)));
            }
            if (!library.equals(DownloadLibraries.current(app)) || !DownloadLibraries.visible(app,key,library)) return Outcome.FAILED;
            if (worker.cancelled()) return Outcome.FAILED;
            target = DocumentsContract.createDocument(resolver,parent,mime,name);
            if (target == null) return Outcome.FAILED;
            worker.created(target);
            try (InputStream source = new FileInputStream(imported && (!edited || originalOnly)?original:temp); OutputStream out = resolver.openOutputStream(target)) {
                if (out == null) throw new IOException();
                byte[] buffer = new byte[65536];
                int n;
                while ((n = source.read(buffer)) != -1) {
                    if (worker.cancelled()) throw new InterruptedIOException();
                    out.write(buffer,0,n);
                }
            }
            if(worker.cancelled())return Outcome.FAILED;
            return originalOnly?Outcome.ORIGINAL:Outcome.WRITTEN;
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("AudioExport","Export failed",e);

            return Outcome.FAILED;
        } finally {
            temp.delete();
        }
    }
}
