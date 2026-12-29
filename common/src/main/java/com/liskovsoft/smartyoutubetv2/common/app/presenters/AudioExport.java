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
        host.startActivity(new Intent(host,AudioExport.class).putStringArrayListExtra("files",files)
                .putExtra("library",DownloadLibraries.current(host)));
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
            Context app = getApplicationContext();
            Toast.makeText(app,R.string.audio_exporting,Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                int count = 0;
                for (String file : files) {
                    if (!DownloadLibraries.current(app).equals(library)) break;
                    if (copy(app,tree,file,library)) count++;
                }
                String message = app.getString(R.string.audio_export_result,count,files.size());
                new android.os.Handler(app.getMainLooper()).post(() ->
                        Toast.makeText(app,message,Toast.LENGTH_LONG).show());
            },"Audio export").start();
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

    private static byte[] cover(File file) {
        android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(file.getPath(),options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > 1024) options.inSampleSize *= 2;
        android.graphics.Bitmap image = android.graphics.BitmapFactory.decodeFile(file.getPath(),options);
        if (image == null) return null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            return image.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,bytes) ? bytes.toByteArray() : null;
        } finally { image.recycle(); }
    }

    // Flatten segmented MP4 into a conventional M4A, keeping the compressed AAC packets intact.
    private static void remux(File source,File target) throws IOException {
        android.media.MediaExtractor extractor = new android.media.MediaExtractor();
        try {
            extractor.setDataSource(source.getPath());
            android.media.MediaFormat format = extractor.getTrackFormat(0);
            if (!"audio/mp4a-latm".equals(format.getString(android.media.MediaFormat.KEY_MIME))) throw new IOException("Expected AAC");
            extractor.selectTrack(0);
            android.media.MediaMuxer mux = new android.media.MediaMuxer(target.getPath(),
                    android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            try {
                int track = mux.addTrack(format);
                mux.start();
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocateDirect(256*1024);
                android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
                long first = extractor.getSampleTime();
                if (extractor.getSampleTrackIndex() < 0) throw new IOException("Empty audio track");
                do {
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

    private static MusicTags tags(Context app,String key) {
        org.json.JSONObject data = new OfflineMetadata(app,key).data;
        String id = key.substring(0,key.length()-4);
        String title = app.getSharedPreferences("offline",0).getString(key,data.optString("Title",id));
        MusicTags tags = new MusicTags(title,data.optString("Channel"),data.optString("Category"),
                data.optString("Description"),data.optString("Subtitle"),data.optString("Views"),
                data.optString("Published"),data.optString("Uploaded"),id);
        if (tags.album.isEmpty()) {
            java.util.Map<String,java.util.List<com.liskovsoft.smartyoutubetv2.common.app.models.data.Video>> lists =
                    DownloadedPlaylist.available(DownloadedPlaylist.data(app),java.util.Collections.singleton(id));
            if (lists.size() == 1) {
                tags.album = lists.keySet().iterator().next();
                for (com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video : lists.get(tags.album)) {
                    tags.track++;
                    if (id.equals(video.videoId)) break;
                }
            }
        }
        return tags;
    }

    private static boolean copy(Context app,Uri tree,String key,String library) {
        if (!key.matches("[a-zA-Z0-9_-]+[.]mp4") || !DownloadLibraries.visible(app,key,library)
                || !app.getSharedPreferences("offline",0).getBoolean(key+".audioOnly",false)) return false;
        ContentResolver resolver = app.getContentResolver();
        Uri target = null;
        File temp = null;
        try {
            File original = DownloadStorage.file(app,key);
            MusicTags tags = tags(app,key);
            String name = filename(tags.artist,tags.title,key.substring(0,key.length()-4));
            temp = File.createTempFile("audio-export-",".m4a",app.getCacheDir());
            remux(original,temp);
            M4aTags.append(temp,tags,cover(new File(original+".thumb")));
            if (!library.equals(DownloadLibraries.current(app)) || !DownloadLibraries.visible(app,key,library)) return false;
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            target = DocumentsContract.createDocument(resolver,parent,"audio/mp4",name);
            if (target == null) return false;
            try (InputStream source = new FileInputStream(temp); OutputStream out = resolver.openOutputStream(target)) {
                if (out == null) throw new IOException();
                byte[] buffer = new byte[65536];
                int n;
                while ((n = source.read(buffer)) != -1) out.write(buffer,0,n);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("AudioExport","Export failed",e);
            if (target != null) try { DocumentsContract.deleteDocument(resolver,target); } catch (Exception ignored) {}
            return false;
        } finally {
            if (temp != null) temp.delete();
        }
    }
}
