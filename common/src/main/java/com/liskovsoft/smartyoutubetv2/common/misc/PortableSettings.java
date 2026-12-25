package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import java.io.*;
import java.util.zip.*;

/** Only portable settings may cross the device boundary. Keep device credentials on restore. */
final class PortableSettings {
    private static final String[] KEYS = {"sidebar_data","main_ui_data2","video_player_data",
            "video_player_tweaks_data","general_data","channel_group_data","blocked_channel_data",
            "search_data","touch_home_order","tablet_local_playlists","moments"};

    static boolean allowed(String name) {
        if (name.contains("/") || name.contains("\\") || name.contains("..")) return false;
        for (String key : KEYS) if (name.equals(key) || name.endsWith("_" + key)) return true;
        return false;
    }

    static String general(String data,String current) {
        String[] parts = data.split("%OB%",-1);
        String[] local = current == null ? new String[0] : current.split("%OB%",-1);
        // Keep the destination backup filename, proxy switch, profile locks and child mode.
        for (int index : new int[]{0,10,33,34,41}) {
            if (index >= parts.length) parts = java.util.Arrays.copyOf(parts,index+1);
            parts[index] = index < local.length ? local[index] : "null";
        }
        StringBuilder out = new StringBuilder();
        for (int i=0;i<parts.length;i++) {
            if (i>0) out.append("%OB%");
            out.append(parts[i]);
        }
        return out.toString();
    }

    static boolean copy(File from,File to,boolean restoring) {
        File[] entries = from.listFiles();
        if (entries == null) return false;
        boolean copied = false;
        for (File file : entries) {
            String name = file.getName();
            if (!file.isFile() || !allowed(name)) continue;
            File dest = new File(to,name);
            if (!to.isDirectory() && !to.mkdirs()) return false;
            if (name.endsWith("general_data")) {
                String data = FileHelpers.getFileContents(file);
                if (data == null) continue;
                FileHelpers.stringToFile(general(data,restoring ? FileHelpers.getFileContents(dest) : null),dest);
            } else FileHelpers.copy(file,dest);
            copied |= dest.isFile();
        }
        return copied;
    }

    static void restoreCloud(InputStream stream,File cache,File files) throws IOException {
        File staging = new File(cache,"settings-" + java.util.UUID.randomUUID());
        if (!staging.mkdir()) throw new IOException("Cannot stage settings");
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            int count = 0, total = 0;
            byte[] buffer = new byte[8192];
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > 2048) throw new IOException("Too many entries");
                String prefix = "files/app_prefs/";
                String key = entry.getName().startsWith(prefix) ? entry.getName().substring(prefix.length()) : "";
                try (OutputStream out = allowed(key) ? new FileOutputStream(new File(staging,key)) : null) {
                    int length;
                    while ((length = zip.read(buffer)) != -1) {
                        if ((total += length) > 64*1024*1024) throw new IOException("Backup too large");
                        if (out != null) out.write(buffer,0,length);
                    }
                }
            }
            if (!copy(staging,new File(files,"app_prefs"),true)) throw new IOException("No portable settings");
        } finally { FileHelpers.delete(staging); }
    }

    private PortableSettings() {}
}
