package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.*;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.ObjectAdapter;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** A temporary projection. The original adapter continues to receive paging and watch updates. */
final class SectionFilter {
    interface Display { void set(ObjectAdapter adapter); }
    private final VideoGroupObjectAdapter source;
    private final ArrayObjectAdapter results;
    private final Display display;
    private String query = "", channel;
    private int kind;

    SectionFilter(VideoGroupObjectAdapter source, Display display) {
        this.source = source;
        this.display = display;
        results = new ArrayObjectAdapter(source.getPresenterSelector());
    }

    boolean active() { return kind != 0 || !query.isEmpty() || channel != null; }

    boolean emptyResults() { return active() && results.size() == 0; }

    void refresh() {
        if (!active()) return;
        List<Video> items = new ArrayList<>();
        for (Video video : source.getAll()) {
            if (kind == 1 && video.percentWatched > 0 || kind == 2 && !video.isLive || kind == 3 && !video.isShorts) continue;
            if (channel != null && !channel.equals(video.getAuthor())) continue;
            if (!(video.getTitle() + " " + video.getAuthor()).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) continue;
            items.add(video);
        }
        if (!results.unmodifiableList().equals(items)) {
            results.clear();
            results.addAll(0,items);
        }
    }

    void show(Activity host) {
        LinearLayout form = new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * host.getResources().getDisplayMetrics().density);
        form.setPadding(padding,0,padding,padding);
        EditText search = new EditText(host);
        search.setHint(R.string.pad_prompt);
        search.setSingleLine();
        search.setText(query);
        form.addView(search);
        Spinner types = new Spinner(host);
        types.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,
                new String[]{host.getString(R.string.pad_any),host.getString(R.string.pad_unwatched),
                        host.getString(R.string.badge_live),host.getString(R.string.header_shorts)}));
        types.setSelection(kind);
        form.addView(types,-1,padding*3);
        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Video video : source.getAll()) if (video.getAuthor() != null && !video.getAuthor().isEmpty()) names.add(video.getAuthor());
        if (channel != null) names.add(channel);
        List<String> options = new ArrayList<>(names);
        options.add(0,host.getString(R.string.pad_channel));
        Spinner authors = new Spinner(host);
        authors.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,options));
        authors.setSelection(channel == null ? 0 : options.indexOf(channel));
        form.addView(authors,-1,padding*3);
        new AlertDialog.Builder(host).setTitle(R.string.pad_filter_title).setView(form)
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(R.string.tablet_reset,(d,i) -> {
                    query = ""; kind = 0; channel = null;
                    display.set(source);
                }).setPositiveButton(android.R.string.ok,(d,i) -> {
                    query = search.getText().toString().trim();
                    kind = types.getSelectedItemPosition();
                    channel = authors.getSelectedItemPosition() == 0 ? null : (String) authors.getSelectedItem();
                    refresh();
                    display.set(active() ? results : source);
                    if (active() && results.size() == 0) Toast.makeText(host,R.string.pad_filter_empty,Toast.LENGTH_LONG).show();
                }).show();
    }
}
