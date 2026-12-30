package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Rewrite headers only on exported copies. Stream media packets unchanged. */
final class ImportedTags {
    private static final String[] ID3={"TIT2","TPE1","TALB","TCON","TYER","TRCK"};
    private static final String[] VORBIS={"TITLE","ARTIST","ALBUM","GENRE","DATE","TRACKNUMBER"};
    private static final String[] WAV={"INAM","IART","IPRD","IGNR","ICRD","ITRK"};
    private static String[] fields(MusicTags t){
        String[] values=new String[]{t.title,t.artist,t.album,t.genre,t.year,t.track>0?String.valueOf(t.track):""};
        for(int i=0;i<values.length;i++)if(!t.replace(i,values[i]))values[i]=null;
        return values;
    }
    private static boolean replace(String[] keys,String key,String[] values){
        int index=Arrays.asList(keys).indexOf(key);
        return index>=0 && values[index]!=null;
    }
    private static int syncSafe(int n){
        return (n&127)|((n&0x3f80)<<1)|((n&0x1fc000)<<2)|((n&0xfe00000)<<3);
    }
    private static void frame(DataOutputStream out,String name,byte[] bytes,int version) throws IOException{
        out.writeBytes(name);out.writeInt(version==4?syncSafe(bytes.length):bytes.length);out.writeShort(0);out.write(bytes);
    }
    private static void id3(DataInputStream in,DataOutputStream out,String[] values,byte[] cover) throws IOException{
        int version=3;
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream tags=new DataOutputStream(data);
        in.mark(10);
        if(in.readUnsignedByte()=='I' && in.readUnsignedByte()=='D' && in.readUnsignedByte()=='3'){
            version=in.readUnsignedByte();
            in.readUnsignedByte();
            int flags=in.readUnsignedByte();
            int size=0;
            for(int i=0;i<4;i++){
                int n=in.readUnsignedByte();
                if(n>127)throw new IOException("Invalid ID3 size");
                size=(size<<7)|n;
            }
            if(version!=3 && version!=4 || flags!=0 || size>16*1024*1024)throw new IOException("Unsupported ID3 header");
            byte[] raw=new byte[size];
            in.readFully(raw);
            for(int offset=0;offset<size && raw[offset]!=0;){
                if(size-offset<10)throw new IOException("Invalid ID3 frame");
                String name=new String(raw,offset,4,StandardCharsets.US_ASCII);
                int n=0;
                for(int j=4;j<8;j++){
                    int b=raw[offset+j]&255;
                    if(version==4 && b>127)throw new IOException("Invalid frame size");
                    n=(n<<(version==4?7:8))|b;
                }
                if(n<0 || n>size-offset-10)throw new IOException("Invalid ID3 length");
                if(!replace(ID3,"TDRC".equals(name)?"TYER":name,values) && !(cover!=null && "APIC".equals(name)))
                    tags.write(raw,offset,10+n);
                offset+=10+n;
            }
        }else in.reset();
        for(int i=0;i<values.length;i++)if(values[i]!=null && !values[i].isEmpty()){
            byte[] utf=values[i].getBytes(StandardCharsets.UTF_16);
            byte[] value=new byte[utf.length+1];
            value[0]=1;
            System.arraycopy(utf,0,value,1,utf.length);
            frame(tags,i==4 && version==4?"TDRC":ID3[i],value,version);
        }
        if(cover!=null){
            ByteArrayOutputStream art=new ByteArrayOutputStream();
            art.write(0);art.write("image/jpeg".getBytes(StandardCharsets.US_ASCII));
            art.write(0);art.write(3);art.write(0);art.write(cover);
            frame(tags,"APIC",art.toByteArray(),version);
        }
        out.writeBytes("ID3");out.writeByte(version);out.writeShort(0);
        for(int shift=21;shift>=0;shift-=7)out.writeByte((data.size()>>shift)&127);
        data.writeTo(out);
    }
    private static void little(DataOutputStream out,int n)throws IOException{out.writeInt(Integer.reverseBytes(n));}
    private static void comment(DataOutputStream out,String text)throws IOException{
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
        little(out,bytes.length);out.write(bytes);
    }
    private static byte[] readComment(DataInputStream in)throws IOException{
        int size=Integer.reverseBytes(in.readInt());
        if(size<0 || size>in.available())throw new IOException("Bad comment length");
        byte[] raw=new byte[size];in.readFully(raw);return raw;
    }
    private static byte[] picture(byte[] jpeg)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(3);
        out.writeInt(10);out.writeBytes("image/jpeg");
        out.writeInt(0);
        // Unknown dimensions and depth are permitted in a FLAC picture block.
        for(int i=0;i<4;i++)out.writeInt(0);
        out.writeInt(jpeg.length);out.write(jpeg);
        return bytes.toByteArray();
    }
    private static void comments(DataOutputStream out,byte[] raw,String[] values,byte[] cover)throws IOException{
        List<byte[]> kept=new ArrayList<>();
        if(raw!=null){
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
            byte[] vendor=readComment(in);
            little(out,vendor.length);out.write(vendor);
            int count=Integer.reverseBytes(in.readInt());
            if(count<0 || count>100000)throw new IOException("Bad comment count");
            for(int i=0;i<count;i++){
                byte[] entry=readComment(in);
                int end=0;
                while(end<entry.length && entry[end]!='=')end++;
                String key=new String(entry,0,end,StandardCharsets.US_ASCII).toUpperCase(Locale.ROOT);
                if(cover!=null && ("METADATA_BLOCK_PICTURE".equals(key) || "COVERART".equals(key) || "COVERARTMIME".equals(key)))continue;
                if(!replace(VORBIS,key,values))kept.add(entry);
            }
        }else comment(out,"SmartTube");
        int count=kept.size()+(cover==null?0:1);
        for(String v:values)if(v!=null && !v.isEmpty())count++;
        little(out,count);
        if(cover!=null)comment(out,"METADATA_BLOCK_PICTURE="+android.util.Base64.encodeToString(picture(cover),android.util.Base64.NO_WRAP));
        for(byte[] entry:kept){little(out,entry.length);out.write(entry);}
        for(int i=0;i<values.length;i++)if(values[i]!=null && !values[i].isEmpty())comment(out,VORBIS[i]+"="+values[i]);
    }
    private static void flac(DataInputStream in,DataOutputStream out,String[] values,byte[] cover)throws IOException{
        if(in.readInt()!=0x664c6143)throw new IOException("Missing FLAC header");
        out.writeBytes("fLaC");
        byte[] original=null;
        boolean last=false;
        while(!last){
            int header=in.readInt();
            last=header<0;
            int n=header&0xffffff;
            int type=(header>>>24)&127;
            if(type==4){
                if(original!=null)throw new IOException("Duplicate FLAC comments");
                original=new byte[n];in.readFully(original);
            }else if(type==1 || type==6 && cover!=null){
                if(in.skipBytes(n)!=n)throw new EOFException();
            }else{
                out.writeInt(header&0x7fffffff);
                transfer(in,out,n);
            }
        }
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        DataOutputStream comments=new DataOutputStream(buffer);
        comments(comments,original,values,null);
        if(cover!=null){
            byte[] image=picture(cover);
            if(image.length>0xffffff)throw new IOException("Cover too large");
            out.writeInt(0x06000000|image.length);out.write(image);
        }
        if(buffer.size()>0xffffff)throw new IOException("Tags too large");
        out.writeInt(0x84000000|buffer.size());
        buffer.writeTo(out);
    }
    // Vorbis and Opus put the comment packet first on the second page.
    // Keep the remaining packet segments and page sequence numbers intact.
    private static void ogg(DataInputStream in,DataOutputStream out,String[] values,byte[] cover)throws IOException{
        for(int page=0;page<2;page++){
            byte[] header=new byte[27];
            in.readFully(header);
            if(!new String(header,0,4,StandardCharsets.US_ASCII).equals("OggS") || (header[5]&1)!=0)
                throw new IOException("Unexpected Ogg page");
            byte[] segments=new byte[header[26]&255];
            in.readFully(segments);
            int length=0;
            for(byte segment:segments)length+=segment&255;
            byte[] payload=new byte[length];
            in.readFully(payload);
            if(page==0){
                out.write(header);out.write(segments);out.write(payload);
                continue;
            }
            int old=0,start=0;
            do{
                if(start==segments.length)throw new IOException("Spanning Ogg tags");
                old+=segments[start]&255;
            }while((segments[start++]&255)==255);
            String prefix=new String(payload,0,Math.min(8,old),StandardCharsets.US_ASCII);
            boolean opus=prefix.equals("OpusTags");
            boolean flac=old>=4 && (payload[0]&127)==4;
            if(!opus && !flac && !prefix.startsWith("\003vorbis"))throw new IOException("Unrecognized Ogg metadata");
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            DataOutputStream tags=new DataOutputStream(body);
            if(!flac)tags.writeBytes(opus?"OpusTags":"\003vorbis");
            comments(tags,Arrays.copyOfRange(payload,flac?4:opus?8:7,old),values,cover);
            if(flac){
                byte[] data=body.toByteArray();
                body.reset();
                tags.writeInt((payload[0]<<24)|data.length);
                tags.write(data);
            }else if(!opus)tags.writeByte(1);
            int n=body.size()/255+1+segments.length-start;
            if(n>255)throw new IOException("Ogg tags too large");
            header[26]=(byte)n;
            Arrays.fill(header,22,26,(byte)0);
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            result.write(header);
            for(int left=body.size();left>=255;left-=255)result.write(255);
            result.write(body.size()%255);
            result.write(segments,start,segments.length-start);
            body.writeTo(result);
            result.write(payload,old,payload.length-old);
            byte[] bytes=result.toByteArray();
            int crc=0;
            for(byte b:bytes){
                crc^=(b&255)<<24;
                for(int bit=0;bit<8;bit++)crc=crc<0?(crc<<1)^0x04c11db7:crc<<1;
            }
            for(int i=0;i<4;i++)bytes[22+i]=(byte)(crc>>>(8*i));
            out.write(bytes);
        }
    }

    private static void wav(DataInputStream in,DataOutputStream out,String[] values,byte[] cover)throws IOException{
        if(in.readInt()!=0x52494646)throw new IOException("Missing RIFF header");
        long size=Integer.reverseBytes(in.readInt())&0xffffffffL;
        if(in.readInt()!=0x57415645 || size<4)throw new IOException("Invalid WAVE header");
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream tags=new DataOutputStream(data);
        tags.writeBytes("INFO");
        for(int i=0;i<values.length;i++)if(values[i]!=null && !values[i].isEmpty()){
            byte[] text=values[i].getBytes(StandardCharsets.UTF_8);
            tags.writeBytes(WAV[i]);little(tags,text.length+1);tags.write(text);tags.write(0);
            if(text.length%2==0)tags.write(0);
        }
        byte[] existing=null;
        if(size+8+data.size()>0xffffffffL)throw new IOException("WAVE too large");
        out.writeBytes("RIFF");little(out,(int)size+8+data.size());out.writeBytes("WAVE");
        for(long remaining=size-4;remaining>0;){
            int type=in.readInt(),length=in.readInt();
            long n=Integer.reverseBytes(length)&0xffffffffL;
            n+=n%2;
            if(n+8>remaining)throw new IOException("Invalid WAVE chunk");
            remaining-=8+n;
            if(cover!=null && (type==0x69643320 || type==0x49443320)){
                if(existing!=null || n>16*1024*1024)throw new IOException("Unsupported WAVE tags");
                existing=new byte[(int)n];in.readFully(existing);
                if(n<10 || existing[0]!='I' || existing[1]!='D' || existing[2]!='3')throw new IOException("Malformed WAVE tags");
                out.writeBytes("JUNK");out.writeInt(length);out.write(existing);
                continue;
            }
            if(type==0x4c495354 && n>=4){
                in.mark(4);
                if(in.readInt()==0x494e464f){
                    out.writeInt(type);out.writeInt(length);out.writeBytes("INFO");
                    for(long left=n-4;left>0;){
                        byte[] field=new byte[4];in.readFully(field);
                        int value=in.readInt();
                        long bytes=Integer.reverseBytes(value)&0xffffffffL;
                        bytes+=bytes%2;
                        if(bytes+8>left)throw new IOException("Invalid INFO chunk");
                        String key=new String(field,StandardCharsets.US_ASCII);
                        if(replace(WAV,"IPRT".equals(key)?"ITRK":key,values))out.writeBytes("JUNK");
                        else out.write(field);
                        out.writeInt(value);transfer(in,out,bytes);
                        left-=bytes+8;
                    }
                    continue;
                }
                in.reset();
            }
            out.writeInt(type);out.writeInt(length);transfer(in,out,n);
        }
        out.writeBytes("LIST");little(out,data.size());data.writeTo(out);
        if(cover!=null){
            ByteArrayOutputStream chunk=new ByteArrayOutputStream();
            id3(new DataInputStream(new ByteArrayInputStream(existing==null?new byte[1]:existing)),
                    new DataOutputStream(chunk),values,cover);
            out.writeBytes("id3 ");little(out,chunk.size());chunk.writeTo(out);
            if(chunk.size()%2!=0)out.write(0);
        }
    }
    private static void transfer(InputStream in,OutputStream out,long n)throws IOException{
        byte[] buf=new byte[32768];
        while(n>0){
            int read=in.read(buf,0,(int)Math.min(buf.length,n));
            if(read<0)throw new EOFException();
            out.write(buf,0,read);n-=read;
        }
    }
    static void write(File original,File target,String extension,MusicTags tags,byte[] cover,AudioExportWorker worker)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(original)));
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(target)))){
            String[] values=fields(tags);
            switch(extension){
                case "mp3":case "aac":id3(in,out,values,cover);break;
                case "flac":flac(in,out,values,cover);break;
                case "ogg":case "opus":ogg(in,out,values,cover);break;
                case "wav":wav(in,out,values,cover);break;
                default:throw new IOException("Unsupported tag format");
            }
            byte[] buf=new byte[65536];
            int n;
            while((n=in.read(buf))!=-1){
                if(worker!=null && worker.cancelled())throw new InterruptedIOException();
                out.write(buf,0,n);
            }
        }
        if("wav".equals(extension) && cover!=null)try(RandomAccessFile file=new RandomAccessFile(target,"rw")){
            long length=file.length()-8;
            if(length>0xffffffffL)throw new IOException("WAVE too large");
            file.seek(4);file.writeInt(Integer.reverseBytes((int)length));
        }
    }
}
