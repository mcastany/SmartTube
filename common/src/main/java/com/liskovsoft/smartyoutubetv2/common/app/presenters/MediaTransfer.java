package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.io.*;
import java.net.HttpURLConnection;

final class MediaTransfer {
    interface Progress {
        void report(long bytes, long total) throws IOException;
        default void throttle(int bytes) throws IOException {}
        default void restarting() {}
    }

    static final class MissingMedia extends IOException {}

    private MediaTransfer() {}

    static void copy(HttpURLConnection conn, File file, String format, long expected, Progress progress) throws IOException {
        // Never append a different encoding to a partial file after refreshing the URL.
        File validator = new File(file + ".etag");
        long offset = file.length();
        String tag = null;
        if (offset > 0 && offset < expected && validator.isFile()) {
            try (DataInputStream input = new DataInputStream(new FileInputStream(validator))) {
                if (format.equals(input.readUTF())) tag = input.readUTF();
            } catch (IOException ignored) { }
        }
        if (tag != null && tag.startsWith("\"")) {
            conn.setRequestProperty("Range", "bytes=" + offset + "-");
            conn.setRequestProperty("If-Range", tag);
        } else {
            offset = 0;
        }
        try {
            int code = conn.getResponseCode();
            if (code == 404 || code == 410) throw new MissingMedia();
            String etag = conn.getHeaderField("ETag");
            if (code == 200) {
                if (file.length() > 0) progress.restarting();
                offset = 0;
                if (expected <= 0) expected = conn.getContentLength();
                if (validator.exists() && !validator.delete()) throw new IOException("Stale download validator");
            } else if (code != 206 || offset <= 0 || (etag != null && !etag.equals(tag))
                    || !("bytes " + offset + "-" + (expected - 1) + "/" + expected).equals(conn.getHeaderField("Content-Range"))) {
                throw new IOException("Unexpected media range");
            }
            try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(file, offset > 0)) {
                if (etag != null && etag.startsWith("\"")) {
                    try (DataOutputStream data = new DataOutputStream(new FileOutputStream(validator))) {
                        data.writeUTF(format);
                        data.writeUTF(etag);
                    }
                }
                byte[] buffer = new byte[65536];
                long received = offset;
                int count;
                while ((count = in.read(buffer)) != -1) {
                    progress.throttle(count);
                    out.write(buffer, 0, count);
                    received += count;
                    progress.report(received, expected);
                }
            }
            if (expected > 0 && file.length() != expected) throw new IOException("Incomplete media");
        } finally {
            conn.disconnect();
        }
    }
}
