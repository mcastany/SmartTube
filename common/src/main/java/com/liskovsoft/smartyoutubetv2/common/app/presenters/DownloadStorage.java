package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Only resolve paths provided by Android. Stored paths identify a volume, never authorize one. */
public final class DownloadStorage {
    private static final String DEFAULT = "download_volume";

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("offline",0);
    }

    private static File internal(Context context) { return context.getDir("offline",0); }

    public static List<File> roots(Context context) {
        List<File> roots = new ArrayList<>();
        roots.add(internal(context));
        for (File base : ContextCompat.getExternalFilesDirs(context,null)) {
            if (base == null) continue;
            String state = android.os.Build.VERSION.SDK_INT >= 21 ?
                    Environment.getExternalStorageState(base) : Environment.getExternalStorageState();
            if (Environment.MEDIA_MOUNTED.equals(state) || Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)) {
                File root = new File(base,"offline");
                if (!roots.contains(root)) roots.add(root);
            }
        }
        return roots;
    }

    public static boolean choose(Context context,File root) {
        List<File> roots = roots(context);
        if (!roots.contains(root) || !writable(root)) return false;
        prefs(context).edit().putString(DEFAULT,root.equals(roots.get(0)) ? "" : root.getPath()).apply();
        return true;
    }

    static boolean writable(File root) {
        return root != null && (root.isDirectory() || root.mkdirs()) && root.canWrite();
    }

    public static File selected(Context context) {
        return resolve(context,prefs(context).getString(DEFAULT,""));
    }

    private static File resolve(Context context,String path) {
        if (path.isEmpty()) return internal(context);
        for (File root : roots(context)) if (root.getPath().equals(path)) return root;
        return null;
    }

    public static long free(Context context) {
        File root = selected(context);
        return root == null ? 0 : (root.exists() ? root : root.getParentFile()).getUsableSpace();
    }

    static File target(Context context,String name,boolean queued) {
        String fallback = queued ? "" : prefs(context).getString(DEFAULT,"");
        File root = resolve(context,prefs(context).getString(name+".volume",fallback));
        return root == null ? null : new File(root,name);
    }

    static void pin(Context context,SharedPreferences.Editor editor,File file) {
        File root = file.getParentFile();
        editor.putString(file.getName()+".volume",root.equals(internal(context)) ? "" : root.getPath());
    }

    static File file(Context context,String name) {
        File root = resolve(context,prefs(context).getString(name+".volume",""));
        if (root != null) {
            File file = new File(root,name);
            if (file.isFile()) return file;
        }
        // Unmounted media should never redirect a write to another volume.
        return new File(new File(internal(context),".unavailable"),name);
    }

    static File pendingFile(Context context,String name) {
        File target = target(context,name,true);
        return target == null ? file(context,name) : target;
    }
}
