package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import com.liskovsoft.googlecommon.common.converters.gson.WithGson;
import com.liskovsoft.googlecommon.common.helpers.DefaultHeaders;
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import java.io.IOException;
import java.util.*;
import okhttp3.ResponseBody;
import org.json.*;
import retrofit2.Call;
import retrofit2.http.*;

/** Signed-in web library fallback for responses without TV shelves. */
final class WebPlaylists {
    @WithGson
    interface Api {
        @Headers({"Content-Type: application/json", "User-Agent: " + DefaultHeaders.USER_AGENT_WEB,
                "Referer: https://www.youtube.com/"})
        @POST("https://www.youtube.com/youtubei/v1/browse")
        Call<ResponseBody> browse(@Body String query);
    }

    static boolean read(Map<String,MediaItem> lists, Runnable publish) {
        boolean failed = false;
        Api api = RetrofitHelper.create(Api.class);
        for (String endpoint : new String[]{"FEplaylist_aggregation","FEplaylists"}) {
            Set<String> seen = new HashSet<>();
            String query = "\"browseId\":" + JSONObject.quote(endpoint);
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    Call<ResponseBody> request = api.browse(PostDataHelper.createQueryWeb(query));
                    String json = io.reactivex.Observable.fromCallable(() -> {
                        try (ResponseBody body = RetrofitHelper.get(request)) {
                            if (body == null) throw new IOException("Library unavailable");
                            return body.string();
                        }
                    }).subscribeOn(io.reactivex.schedulers.Schedulers.io())
                            .doOnDispose(request::cancel)
                            .timeout(6,java.util.concurrent.TimeUnit.SECONDS).blockingFirst();
                    String next = parse(new JSONObject(json),lists);
                    publish.run();
                    if (next == null || next.isEmpty() || !seen.add(next)) break;
                    query = "\"continuation\":" + JSONObject.quote(next);
                }
            } catch (JSONException | RuntimeException unavailable) {
                failed = true;
                android.util.Log.w("WebPlaylists","Library request failed: "+unavailable.getClass().getSimpleName());
            }
            if (!lists.isEmpty()) return true;
        }
        return !failed;
    }

    private static String value(JSONObject obj,String... path) {
        Object current = obj;
        for (String part : path) {
            if (current instanceof JSONObject) current = ((JSONObject)current).opt(part);
            else if (current instanceof JSONArray && "0".equals(part)) current = ((JSONArray)current).opt(0);
            else return null;
        }
        return current instanceof String && !((String)current).isEmpty() ? (String)current : null;
    }

    static String parse(JSONObject response,Map<String,MediaItem> lists) {
        String next = null;
        for (String root : new String[]{"contents","onResponseReceivedActions","onResponseReceivedEndpoints","continuationContents"}) {
            String token = visit(response.opt(root),lists,0);
            if (token != null) next = token;
        }
        return next;
    }

    private static String visit(Object node,Map<String,MediaItem> lists,int depth) {
        if (depth > 40) return null;
        String next = null;
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray)node;
            for (int i=0;i<array.length();i++) {
                String token = visit(array.opt(i),lists,depth+1);
                if (token != null) next = token;
            }
        } else if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject)node;
            if (obj.has("continuationItemRenderer"))
                return value(obj,"continuationItemRenderer","continuationEndpoint","continuationCommand","token");
            for (Iterator<String> keys = obj.keys();keys.hasNext();) {
                String key = keys.next();
                if (key.equals("lockupViewModel") || key.equals("playlistRenderer") || key.equals("gridPlaylistRenderer")) {
                    JSONObject card = obj.optJSONObject(key);
                    if (card != null) add(card,lists);
                } else if (!key.equals("menu") && !key.equals("navigationEndpoint")) {
                    String token = visit(obj.opt(key),lists,depth+1);
                    if (token != null) next = token;
                }
            }
        }
        return next;
    }

    private static void add(JSONObject card,Map<String,MediaItem> lists) {
        String id = value(card,"playlistId");
        if ("LOCKUP_CONTENT_TYPE_PLAYLIST".equals(value(card,"contentType"))) id = value(card,"contentId");
        if (id == null || !id.matches("[A-Za-z0-9_-]+")) return;
        String title = value(card,"metadata","lockupMetadataViewModel","title","content");
        if (title == null) title = value(card,"title","simpleText");
        if (title == null) title = value(card,"title","runs","0","text");
        if (title == null) return;
        String image = value(card,"contentImage","collectionThumbnailViewModel","primaryThumbnail",
                "thumbnailViewModel","image","sources","0","url");
        if (image == null) image = value(card,"thumbnails","0","thumbnails","0","url");
        YouTubeMediaItem item = new YouTubeMediaItem();
        item.setTitle(title);
        item.setPlaylistId(id);
        item.setChannelId("VL"+SavedPlaylists.id(item));
        if (image != null && image.startsWith("https://")) item.setCardImageUrl(image);
        String key = "list:"+SavedPlaylists.id(item);
        if (!lists.containsKey(key)) lists.put(key,item);
    }
}
