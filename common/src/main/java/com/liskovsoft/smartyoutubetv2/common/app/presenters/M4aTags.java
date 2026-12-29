package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Write iTunes-style metadata without changing any media sample or its absolute offset. */
final class M4aTags {
    private static byte[] box(String name, byte[]... children) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        int size = 8;
        for (byte[] child : children) size += child.length;
        out.writeInt(size);
        out.writeBytes(name);
        for (byte[] child : children) out.write(child);
        return bytes.toByteArray();
    }

    private static byte[] field(String key,int type,byte[] value) throws IOException {
        return box(key,box("data",new byte[]{0,0,0,(byte)type,0,0,0,0},value));
    }

    private static byte[] text(String key,String value) throws IOException {
        return value.isEmpty() ? new byte[0] : field(key,1,value.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] metadata(MusicTags tags,byte[] jpeg) throws IOException {
        byte[] list = box("ilst",text("©nam",tags.title),text("©ART",tags.artist),
                text("©alb",tags.album),text("©day",tags.year),text("©gen",tags.genre),text("©cmt",tags.source),
                tags.track > 0 && tags.track <= 65535 ? field("trkn",0,new byte[]{0,0,(byte)(tags.track>>8),(byte)tags.track,0,0,0,0}) : new byte[0],
                jpeg == null ? new byte[0] : field("covr",13,jpeg));
        byte[] handler = box("hdlr",new byte[8],"mdirappl".getBytes(StandardCharsets.US_ASCII),new byte[9]);
        return box("udta",box("meta",new byte[4],handler,list));
    }

    private static long size(RandomAccessFile in,long end) throws IOException {
        long left = end-in.getFilePointer();
        long length = in.readInt() & 0xffffffffL;
        if (length == 1) {
            // MediaMuxer commonly uses a 64-bit mdat even for small files.
            long type = in.getFilePointer();
            in.readInt();
            length = in.readLong();
            in.seek(type);
            if (length < 16) throw new IOException("Invalid extended MP4 size");
        }
        if (length < 8 || length > left) throw new IOException("Invalid MP4 box at "+(in.getFilePointer()-4)+" length "+length+" remaining "+left);
        return length;
    }

    // Only operate on a private, freshly muxed temporary file. The original is never edited.
    static void append(File file,MusicTags tags,byte[] jpeg) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file,"rw")) {
            long end = in.length();
            for (long pos=0;pos<end;) {
                in.seek(pos);
                long length = size(in,end);
                if (in.readInt() != 0x6d6f6f76) { pos+=length; continue; } // moov
                if (length > 32*1024*1024) throw new IOException("Oversized moov");
                // Android may reserve space before mdat. Move only moov, leaving mdat offsets intact.
                if (pos+length != end) {
                    byte[] movie = new byte[(int)length];
                    in.seek(pos);
                    in.readFully(movie);
                    in.seek(pos+4);
                    in.writeBytes("free");
                    pos = end;
                    in.seek(pos);
                    in.write(movie);
                    end += length;
                }
                for (long child=pos+8;child<end;) {
                    in.seek(child);
                    long n = size(in,end);
                    if (in.readInt() == 0x75647461) { // replace the muxer's udta
                        in.seek(child+4);
                        in.writeBytes("free");
                    }
                    child+=n;
                }
                byte[] data = metadata(tags,jpeg);
                in.seek(end);
                in.write(data);
                in.seek(pos);
                in.writeInt((int)(length+data.length));
                return;
            }
            throw new IOException("Missing moov");
        }
    }
}
