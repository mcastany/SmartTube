package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Private per-account details. Keep preferences and the initial results list small. */
public final class TransferReport {
    private final File file;
    private BufferedWriter writer;
    private boolean failed;
    private static final long WRITE_FAILED=-2;
    boolean unavailable(){return failed;}
    private final boolean export;
    private static final String HEADER="SmartTube export batch ";
    private final String batch;
    private boolean publishedByThisBatch(){
        if(batch==null)return false;
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8))){
            return (HEADER+batch).equals(in.readLine());
        }catch(IOException e){return false;}
    }
    private boolean append,alreadyPublished;
    private File part(){return new File(file+".part");}
    // Only keep rows committed with the worker's completed-file count.
    void resume(long bytes){
        File staged=part();
        if(bytes==WRITE_FAILED){failed=true;return;}
        if(bytes==0){staged.delete();return;}
        if(!staged.exists()){
            // A retry can begin between the atomic rename and clearing the active job.
            alreadyPublished=bytes>0 && file.isFile() && file.length()==bytes && publishedByThisBatch();
            failed=bytes>0 && !alreadyPublished;
            return;
        }
        try(RandomAccessFile out=new RandomAccessFile(staged,"rw")){
            if(out.length()<bytes){failed=true;return;}
            if(bytes>=0 && out.length()>bytes)out.setLength(bytes);
            append=out.length()>0;
        }catch(IOException e){failed=true;}
    }
    long checkpoint(){
        try{
            if(writer!=null)writer.flush();
            return failed?WRITE_FAILED:part().length();
        }catch(IOException e){failed=true;return WRITE_FAILED;}
    }
    private static File path(Context c,String owner,boolean export){
        String id=UUID.nameUUIDFromBytes(owner.getBytes(StandardCharsets.UTF_8)).toString();
        return new File(c.getFilesDir(),(export?"export-":"import-")+id+".txt");
    }
    TransferReport(Context c,String owner,boolean export){
        this(c,owner,export,null);
    }
    TransferReport(Context c,String owner,boolean export,String batch){
        this.batch=batch;
        file=path(c,owner,export);
        this.export=export;
    }
    void add(String fileName,String reason){
        if(failed)return;
        try{
            if(writer==null){
                writer=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(part(),append),StandardCharsets.UTF_8));
                if(!append && batch!=null){
                    writer.write(HEADER+batch);
                    writer.newLine();
                }
            }
            writer.write(String.valueOf(fileName).replace('\n',' ').replace('\r',' '));
            writer.write(" · ");
            writer.write(reason.replace('\n',' '));
            writer.newLine();
        }catch(IOException e){failed=true;}
    }
    boolean finish(boolean publish){
        File part=new File(file+".part");
        try{
            if(writer!=null)writer.close();
            if(!publish && export && !failed)return false;
            if(publish && alreadyPublished && writer==null)return true;
            if(publish && !failed && (writer!=null || append)){
                if(part.renameTo(file))return true;
                failed=true;
            }
        }catch(IOException error){failed=true;}
        part.delete();
        // Keep the last complete report on failure, but clear it after a clean batch.
        if(publish && (!export || !failed) && file.exists() && !file.delete())failed=true;
        return false;
    }
    public static List<String> page(Context c,String owner,boolean export,String term,int offset,int size)throws IOException{
        List<String> results=new ArrayList<>();
        if(!owner.equals(ListeningQueue.scope(c)) || PrivateSession.active())return results;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(new FileInputStream(path(c,owner,export)),StandardCharsets.UTF_8))){
            String line;
            boolean first=true;
            while((line=reader.readLine())!=null && !Thread.currentThread().isInterrupted()){
                if(first){
                    first=false;
                    if(export && line.startsWith(HEADER) && !line.contains(" · "))continue;
                }
                if(!line.toLowerCase(Locale.ROOT).contains(term))continue;
                if(offset-->0)continue;
                results.add(line);
                if(results.size()>=size)break;
            }
        }
        return results;
    }
    public static String scope(Context c){return ListeningQueue.scope(c);}
    public static boolean available(Context c,boolean export){
        return !PrivateSession.active() && path(c,scope(c),export).isFile();
    }
}
