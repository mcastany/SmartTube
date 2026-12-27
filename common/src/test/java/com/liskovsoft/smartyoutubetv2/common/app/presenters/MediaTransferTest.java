package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class MediaTransferTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static class Response extends HttpURLConnection {
        final String body, tag, range;
        Response(String body, String tag, String range) throws Exception {
            super(new URL("https://example.invalid/video"));
            this.body = body;
            this.tag = tag;
            this.range = range;
        }
        public void connect() {}
        public void disconnect() {}
        public boolean usingProxy() { return false; }
        public int getResponseCode() { return range == null ? 200 : 206; }
        public String getHeaderField(String name) { return name.equals("ETag") ? tag : range; }
        public InputStream getInputStream() { return new ByteArrayInputStream(body.getBytes()); }
    }

    private File partial(String tag) throws Exception {
        File file = folder.newFile();
        try {
            MediaTransfer.copy(new Response("abc", tag, null), file, "18", 6,
                    (n, total) -> { throw new InterruptedIOException(); });
            fail();
        } catch (InterruptedIOException expected) {
            assertEquals(3, file.length());
        }
        return file;
    }

    @Test public void missingMediaNeverWritesErrorBodyToDisk() throws Exception {
        for (int code : new int[]{404,410}) {
            File dest = new File(folder.getRoot(),"missing"+code);
            Response missing = new Response("error",null,null) {
                @Override public int getResponseCode() { return code; }
            };
            try {
                MediaTransfer.copy(missing,dest,"18",-1,(n,total) -> fail());
                fail("Expected missing media");
            } catch (MediaTransfer.MissingMedia expected) {
                assertFalse(dest.exists());
            }
        }
    }

    @Test public void resumeMatchingFile() throws Exception {
        File file = partial("\"v1\"");
        Response response = new Response("def", "\"v1\"", "bytes 3-5/6");
        MediaTransfer.copy(response, file, "18", 6, (n, total) -> assertEquals(6, n));
        assertEquals("bytes=3-", response.getRequestProperty("Range"));
        assertEquals("\"v1\"", response.getRequestProperty("If-Range"));
        assertEquals("abcdef", new String(Files.readAllBytes(file.toPath())));
    }

    @Test public void replaceChangedFile() throws Exception {
        File file = partial("\"v1\"");
        MediaTransfer.copy(new Response("123456", "\"v2\"", null), file, "18", 6, (n, t) -> {});
        assertEquals("123456", new String(Files.readAllBytes(file.toPath())));
    }

    @Test public void reportRestartWhenServerIgnoresRange() throws Exception {
        File file = partial("\"v1\"");
        int[] restarts = {0};
        MediaTransfer.copy(new Response("123456", null, null), file, "18", 6, new MediaTransfer.Progress() {
            @Override public void restarting() { restarts[0]++; }
            @Override public void report(long bytes, long total) { assertEquals(6, bytes); }
        });
        assertEquals(1, restarts[0]);
    }

    @Test public void ignoreWeakValidators() throws Exception {
        File file = partial("W/\"v1\"");
        Response response = new Response("123456", null, null);
        MediaTransfer.copy(response, file, "18", 6, (n, t) -> {});
        assertNull(response.getRequestProperty("Range"));
    }

    @Test(expected = IOException.class) public void rejectWrongOffset() throws Exception {
        MediaTransfer.copy(new Response("def", "\"v1\"", "bytes 2-5/6"), partial("\"v1\""), "18", 6, (n, t) -> {});
    }

    @Test(expected = IOException.class) public void rejectTruncatedBody() throws Exception {
        MediaTransfer.copy(new Response("abc", null, null), folder.newFile(), "18", 6, (n, t) -> {});
    }
}
