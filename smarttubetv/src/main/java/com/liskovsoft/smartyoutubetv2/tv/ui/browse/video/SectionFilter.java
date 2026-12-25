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
    private static final java.util.WeakHashMap<Activity,java.util.Map<String,State>> session = new java.util.WeakHashMap<>();
    private static final class State {
        String query, channel;
        int kind;
    }
    private State state;
    private AlertDialog progress;
    private io.reactivex.disposables.Disposable request;

    void restore(Activity host,String key) {
        java.util.Map<String,State> sections = session.get(host);
        if (sections == null) { sections = new java.util.HashMap<>(); session.put(host,sections); }
        state = sections.get(key);
        if (state == null) { state = new State(); sections.put(key,state); remember(); }
        else {
            query = state.query; channel = state.channel; kind = state.kind;
            if (active()) { refresh(); display.set(results); }
        }
    }

    private void remember() {
        if (state == null) return;
        state.query = query; state.channel = channel; state.kind = kind;
    }

    boolean searching() { return progress != null && progress.isShowing(); }
    void cancel() {
        if (request != null) request.dispose();
        if (progress != null) progress.dismiss();
        progress = null;
    }

    private void searchMore(Activity host) {
        if (source.size() == 0) { Toast.makeText(host,R.string.pad_end_search,Toast.LENGTH_SHORT).show(); return; }
        progress = new AlertDialog.Builder(host).setMessage(R.string.pad_searching)
                .setNegativeButton(android.R.string.cancel,null).show();
        progress.setOnDismissListener(d -> { if (d == progress) cancel(); });
        page(host,((Video)source.get(source.size()-1)).getGroup(),new java.util.HashSet<>());
    }

    private void page(Activity host,com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup group,
                      java.util.Set<String> seen) {
        if (!searching()) return;
        Runnable end = () -> {
            cancel();
            Toast.makeText(host,host.getString(R.string.pad_end_search) + " · " + results.size(),Toast.LENGTH_LONG).show();
        };
        if (group == null || android.text.TextUtils.isEmpty(group.getNextPageKey()) || !seen.add(group.getNextPageKey())) {
            end.run();
            return;
        }
        progress.setMessage(host.getString(R.string.pad_searching) + "  " + results.size() + " / " + source.size());
        request = com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(host)
                .searchPage(group,next -> host.getWindow().getDecorView().post(() -> page(host,next,seen)),
                        error -> { cancel(); Toast.makeText(host,R.string.pad_search_error,Toast.LENGTH_LONG).show(); },end::run);
    }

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
        boolean[] searchAll = {false};
        AlertDialog formDialog = new AlertDialog.Builder(host).setTitle(R.string.pad_filter_title).setView(form)
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(R.string.tablet_reset,(d,i) -> {
                    query = ""; kind = 0; channel = null;
                    remember();
                    display.set(source);
                }).setPositiveButton(android.R.string.ok,(d,i) -> {
                    query = search.getText().toString().trim();
                    kind = types.getSelectedItemPosition();
                    channel = authors.getSelectedItemPosition() == 0 ? null : (String) authors.getSelectedItem();
                    remember();
                    refresh();
                    display.set(active() ? results : source);
                    if (searchAll[0]) searchMore(host);
                    else if (active() && results.size() == 0) Toast.makeText(host,R.string.pad_filter_empty,Toast.LENGTH_LONG).show();
                }).show();
        formDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(R.string.pad_more_search);
        formDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
            searchAll[0] = true;
            formDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
    }
}
