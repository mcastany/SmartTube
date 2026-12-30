package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.bumptech.glide.request.FutureTarget;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Hosts need local artwork URIs. Only issue opaque, scoped handles to catalog thumbnails. */
public final class CarArtwork extends ContentProvider {
    private static final LruCache<String, Cover> covers = new LruCache<>(1000);

    private static final class Cover {
        final Object model;
        final String scope;

        Cover(Object model, String scope) {
            this.model = model;
            this.scope = scope;
        }
    }

    static Uri register(Context context, String scope, File download, String url, String id) {
        File local = download == null ? null : MusicArtwork.file(context,download);
        Object model;
        if (local != null && local.isFile()) model = local;
        else {
            if (id != null && id.startsWith("local_")) return null;
            if (url == null || !url.startsWith("https://")) url = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
            String host = Uri.parse(url).getHost();
            if (host == null || !host.endsWith(".ytimg.com"))
                url = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
            model = url;
        }
        String token = UUID.randomUUID().toString();
        covers.put(token, new Cover(model, scope));
        return Uri.parse("content://" + context.getPackageName() + ".car.art/" + token);
    }

    static Bitmap bitmap(Context context, Uri uri) {
        if (uri == null) return null;
        Cover cover = covers.get(uri.getLastPathSegment());
        CarCatalog catalog = new CarCatalog(context);
        if (cover == null || !cover.scope.equals(catalog.scope())) return null;
        FutureTarget<Bitmap> target = Glide.with(context.getApplicationContext()).asBitmap()
                .load(cover.model).onlyRetrieveFromCache(cover.model instanceof String && !catalog.online())
                .disallowHardwareConfig().fitCenter().submit(384, 384);
        try {
            Bitmap image = target.get(8, TimeUnit.SECONDS);
            if (cover.scope.equals(catalog.scope())) return square(image);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception unavailable) {
            // A missing thumbnail must never interrupt audio.
        } finally {
            Glide.with(context.getApplicationContext()).clear(target);
        }
        return null;
    }

    // Car hosts crop album art to a square. Keep the entire thumbnail inside a tinted frame.
    private static Bitmap square(Bitmap image) {
        int w = image.getWidth(), h = image.getHeight(), side = Math.max(w, h);
        Bitmap result = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        Bitmap tint = Bitmap.createScaledBitmap(image, 4, 4, true);
        canvas.drawBitmap(tint, null, new RectF(0, 0, side, side), paint);
        canvas.drawColor(0xa0000000);
        canvas.drawBitmap(image, (side - w) / 2f, (side - h) / 2f, paint);
        return result;
    }

    private static int icon(Uri uri) {
        if (uri.getPathSegments().size() != 2 || !"icon".equals(uri.getPathSegments().get(0))) return 0;
        String id = uri.getLastPathSegment();
        if (CarCatalog.RESUME.equals(id)) return R.drawable.car_resume;
        if (CarCatalog.SUBS.equals(id)) return R.drawable.car_subs;
        if (CarCatalog.DOWNLOADS.equals(id)) return R.drawable.tablet_download;
        if (CarCatalog.LISTEN.equals(id)) return R.drawable.car_audio;
        if (CarCatalog.LISTS.equals(id)) return R.drawable.car_lists;
        return 0;
    }

    private Bitmap drawIcon(int id) {
        Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        android.graphics.drawable.Drawable drawable = getContext().getDrawable(id);
        drawable.setBounds(0, 0, 96, 96);
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String token = uri.getLastPathSegment();
        int resource = icon(uri);
        if (!"r".equals(mode) || token == null || (resource == 0 && covers.get(token) == null))
            throw new FileNotFoundException();
        return openPipeHelper(uri, getType(uri), null, uri, (fd, ignored, type, extras, handle) -> {
            try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(fd)) {
                Bitmap bitmap = resource == 0 ? bitmap(getContext(), handle) : drawIcon(resource);
                if (bitmap != null) bitmap.compress(resource == 0 ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, 90, out);
                out.flush();
            } catch (IOException ignoredClose) {
                // Client navigated away.
            }
        });
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return icon(uri) == 0 ? "image/jpeg" : "image/png"; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
