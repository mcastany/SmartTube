package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import androidx.fragment.app.Fragment;
import androidx.leanback.app.BrowseSupportFragment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.interfaces.SettingsSection;
import java.util.*;

import static com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory.*;

public final class TabletSettingsFragment extends Fragment implements SettingsSection,
        BrowseSupportFragment.MainFragmentAdapterProvider, AppDialogPresenter.PageHost {
    private int ACCENT, MUTED, SURFACE;
    private final BrowseSupportFragment.MainFragmentAdapter<Fragment> adapter =
            new BrowseSupportFragment.MainFragmentAdapter<>(this);
    private final Map<Integer,Integer> offsets = new HashMap<>();
    private final Deque<Page> stack = new ArrayDeque<>();
    private final List<Hit> index = new ArrayList<>();
    private final Map<OptionItem,Switch> switches = new HashMap<>();
    private SettingsGroup data;
    private SettingsPages pages;
    private AppDialogPresenter presenter;
    private Activity host;
    private LinearLayout root, navigation, categories, details, content;
    private ScrollView scroll, menu;
    private EditText search;
    private boolean wide, unlocked, selected, returning, indexing;
    private int current, generation, highlight = -1;
    private String previousQuery, restoreChild, accountTarget;
    private static final String RECENT = "tablet_changed";
    private String recentKey() {
        return com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host).tabletAccountKey(RECENT);
    }

    private List<String> changes() {
        List<String> result = new ArrayList<>();
        String stored = host.getSharedPreferences(RECENT,0).getString(recentKey(),"[]");
        try {
            org.json.JSONArray list = new org.json.JSONArray(stored);
            for (int i=0;i<list.length();i++) result.add(list.getString(i));
        } catch (org.json.JSONException ignored) { result.clear(); }
        return result;
    }

    private void changed(CharSequence title) {
        if (root == null || pages == null || current >= pages.categories.size() || TextUtils.isEmpty(title)) return;
        int icon = pages.categories.get(current).imageResId;
        if (icon == R.drawable.settings_account || icon == android.R.drawable.ic_lock_lock) return;
        String entry = host.getResources().getResourceEntryName(icon)+"\n"+title;
        List<String> entries = changes();
        entries.remove(entry);
        entries.add(0,entry);
        while (entries.size()>8) entries.remove(entries.size()-1);
        host.getSharedPreferences(RECENT,0).edit().putString(recentKey(),new org.json.JSONArray(entries).toString()).apply();
        index.clear();
        renderMenu();
    }

    private void showRecent() {
        if (index.isEmpty()) buildIndex();
        boolean any = false;
        for (String entry : changes()) {
            for (Hit hit : index) {
                SettingsItem item = pages.categories.get(hit.category);
                if (!entry.equals(host.getResources().getResourceEntryName(item.imageResId)+"\n"+hit.title)) continue;
                if (!any) categories.addView(heading(getString(R.string.pad_recent_settings)));
                any = true;
                row(categories,hit.title,item.title,0,false,() -> open(hit.category,hit.position));
                break;
            }
        }
        if (any) row(categories,getString(R.string.pad_clear_recent),"",0,false,() -> {
            host.getSharedPreferences(RECENT,0).edit().remove(recentKey()).apply();
            renderMenu();
        });
    }
    private int restoreChildOffset;
    private AlertDialog picker;
    private final Runnable searchTask = this::renderMenu;

    private static final class Page {
        CharSequence title;
        List<OptionCategory> groups, source;
        OptionCategory pickerGroup;
        Page parent;
        String filter = "";
        Runnable finish;
        final java.util.IdentityHashMap<OptionCategory,Integer> choices = new java.util.IdentityHashMap<>();
        int offset;
    }

    private static final class Hit {
        int category, position;
        boolean preferred;
        String title, terms;
    }

    @Override public BrowseSupportFragment.MainFragmentAdapter<Fragment> getMainFragmentAdapter() { return adapter; }
    @Override public boolean isEmpty() { return data == null || data.getItems().isEmpty(); }
    @Override public void clear() { data = null; }
    @Override public void update(SettingsGroup group) {
        data = group;
        if (root != null && !isEmpty()) bind();
    }

    @Override public View onCreateView(LayoutInflater inflater,ViewGroup parent,Bundle state) {
        host = requireActivity();
        TabletTheme theme = TabletTheme.of(host);
        ACCENT = theme.accent;
        MUTED = theme.muted;
        SURFACE = theme.surface;
        presenter = new AppDialogPresenter(host,this);
        root = new LinearLayout(host);
        com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter.updatePrefs(host)
                .registerOnSharedPreferenceChangeListener(updates);
        TabletBackupWorker.prefs(host).registerOnSharedPreferenceChangeListener(updates);
        boolean phone = getResources().getConfiguration().smallestScreenWidthDp < 600;
        int gutter = dp(phone ? 14 : 18);
        root.setPadding(gutter,dp(phone ? 70 : 78),gutter,dp(12));
        BrowseActivity.insetBelowHeader(host,root,dp(8));
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        navigation = column();
        LinearLayout field = new LinearLayout(host);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setBackground(shape(SURFACE,24));
        search = new EditText(host);
        search.setSingleLine();
        search.setMinHeight(dp(48));
        search.setHint(R.string.pad_search_settings);
        search.setHintTextColor(MUTED);
        search.setTextColor(TabletTheme.of(host).text);
        search.setTextSize(16);
        search.setBackground(null);
        search.setPadding(dp(16),dp(10),0,dp(10));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        field.addView(search,new LinearLayout.LayoutParams(0,-2,1));
        TextView clear = text("×",24,MUTED);
        clear.setGravity(Gravity.CENTER);
        clear.setContentDescription(getString(R.string.pad_clear_query));
        clear.setOnClickListener(v -> search.setText(""));
        field.addView(clear,dp(48),dp(48));
        clear.setVisibility(View.GONE);
        navigation.addView(field,-1,-2);
        menu = new ScrollView(host);
        categories = column();
        menu.addView(categories);
        navigation.addView(menu,new LinearLayout.LayoutParams(-1,0,1));
        details = column();
        scroll = new ScrollView(host);
        content = column();
        scroll.addView(content);
        details.addView(scroll,-1,-1);
        root.addView(navigation);
        root.addView(details,new LinearLayout.LayoutParams(0,-1,1));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            float scale=Math.max(1f,getResources().getConfiguration().fontScale);
            boolean next = r-l >= dp(Math.round(720*scale)) && r-l > b-t && b-t >= dp(480);
            if (next != wide) {
                if (selected && !stack.isEmpty()) stack.peek().offset = scroll.getScrollY();
                wide = next;
                if (!wide && (search.hasFocus() || search.length()!=0) && selected) {
                    // Temporarily hide the detail without losing the category or firing its save callback.
                    selected = false;
                } else if (wide && !stack.isEmpty()) selected = true;
                adapt();
                renderMenu();
                if (wide && !selected && unlocked && pages != null && search.length() == 0) open(current,-1);
                else renderPage();
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                menu.scrollTo(0,0);
                root.removeCallbacks(searchTask);
                root.postDelayed(searchTask,120);
            }
        });
        search.setOnEditorActionListener((v,id,event) -> { hideKeyboard(); return true; });
        if (host instanceof BrowseActivity) {
            Bundle saved = ((BrowseActivity)host).consumeSettingsSnapshot();
            if (state == null && saved != null && recentKey().equals(saved.getString("owner"))) state = saved;
        }
        if (state != null) {
            current = state.getInt("category");
            returning = state.getBoolean("detail");
            offsets.put(current,state.getInt("offset"));
            search.setText(state.getString("query",""));
            previousQuery = state.getString("previousQuery");
            restoreChild = state.getString("child");
            restoreChildOffset = state.getInt("childOffset");
        }
        adapt();
        return root;
    }

    @Override public void onViewCreated(View view,Bundle state) {
        super.onViewCreated(view,state);
        if (!isEmpty()) bind();
        if (adapter.getFragmentHost() != null) {
            adapter.getFragmentHost().notifyViewCreated(adapter);
            adapter.getFragmentHost().notifyDataReady(adapter);
        }
    }

    static final String REOPEN_APPEARANCE = "tablet.reopenAppearance";

    private void bind() {
        pages = new SettingsPages(host,data.getItems(),this::refresh);
        if (host.getIntent().getBooleanExtra(REOPEN_APPEARANCE,false)) {
            host.getIntent().removeExtra(REOPEN_APPEARANCE);
            for (int i = 0; i < pages.categories.size(); i++) {
                if (pages.categories.get(i).imageResId == R.drawable.settings_main_ui) {
                    current = i;
                    returning = true;
                    break;
                }
            }
        }
        current = Math.min(current,pages.categories.size()-1);
        unlocked = GeneralData.instance(host).getSettingsPassword() == null;
        index.clear();
        renderMenu();
        if (unlocked && (wide || returning || selected) && search.length() == 0) {
            String savedQuery = previousQuery;
            open(current,-1);
            previousQuery = savedQuery;
            returning = false;
        }
        else renderPage();
    }

    private void adapt() {
        navigation.setLayoutParams(new LinearLayout.LayoutParams(wide ? dp(Math.round(264*Math.max(1f,getResources().getConfiguration().fontScale))) : -1,-1));
        navigation.setVisibility(wide || !selected ? View.VISIBLE : View.GONE);
        details.setVisibility(wide || selected ? View.VISIBLE : View.GONE);
        details.setPadding(wide ? dp(24) : 0,0,0,0);
    }

    private void unlock(Runnable next) {
        String password = GeneralData.instance(host).getSettingsPassword();
        if (password == null || unlocked) { unlocked = true; next.run(); return; }
        SimpleEditDialog.showPassword(host,getString(R.string.enter_settings_password),null,value -> {
            if (!Utils.passwordMatch(password,value)) return false;
            if (root != null) { unlocked = true; next.run(); }
            return true;
        });
    }

    void focusSearch() {
        if (root == null) return;
        unlock(() -> {
            if (!wide && selected) { leave(); adapt(); }
            search.requestFocus();
            ((InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE)).showSoftInput(search,0);
        });
    }

    private void hideKeyboard() {
        ((InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
        search.clearFocus();
    }

    private void open(int category,int position) {
        if (pages == null) return;
        hideKeyboard();
        String query = search.getText().toString();
        leave();
        previousQuery = query.isEmpty() ? null : query;
        if (previousQuery != null) search.setText("");
        current = category;
        highlight = position;
        selected = true;
        adapt();
        renderMenu();
        SettingsItem item = pages.categories.get(category);
        if (item.imageResId == R.drawable.settings_account) {
            renderPage();
            int request = generation;
            new AccountSettingsPresenter(host).showWhenReady(action -> {
                if (root != null && request == generation) presenter.inPage(action);
            });
        } else presenter.inPage(item.onClick);
    }

    private final Runnable redrawUpdates = () -> {
        index.clear();
        if (pages == null || !selected || stack.size() != 1) return;
        int icon = pages.categories.get(current).imageResId;
        if (icon != R.drawable.settings_about && icon != R.drawable.settings_backup) return;
        Page page = stack.peek();
        page.offset = scroll.getScrollY();
        page.groups = pages.organize(icon,page.source);
        renderPage();
    };

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener updates = (prefs,key) -> {
        if (root == null) return;
        root.removeCallbacks(redrawUpdates);
        root.post(redrawUpdates);
    };

    private AlertDialog pendingReset;

    private void scheduleReset(int icon) {
        String owner = recentKey();
        AlertDialog dialog = new AlertDialog.Builder(host,R.style.TabletDialog)
                .setMessage(R.string.pad_reset_pending)
                .setNegativeButton(R.string.pad_undo_reset,null)
                .setPositiveButton(R.string.tablet_reset,(d,i) -> {
                    if (root == null || !owner.equals(recentKey())) return;
                    TabletDefaults.apply(host,icon);
                    index.clear();
                    refresh();
                }).show();
        pendingReset = dialog;
        Runnable commit = () -> {
            if (dialog.isShowing()) dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        };
        dialog.setOnDismissListener(d -> {
            if (root != null) root.removeCallbacks(commit);
            if (pendingReset == dialog) pendingReset = null;
        });
        android.view.accessibility.AccessibilityManager manager =
                (android.view.accessibility.AccessibilityManager) host.getSystemService(Activity.ACCESSIBILITY_SERVICE);
        if (manager == null || !manager.isEnabled()) root.postDelayed(commit,5000);
        else dialog.setMessage(getString(TabletDefaults.summary(icon)));
    }

    void refresh() {
        if (root != null && selected && unlocked) open(current,-1);
    }

    @Override public void show(CharSequence title,List<OptionCategory> groups,Runnable finish) {
        if (root == null || !selected && !indexing) return;
        SettingsItem category = pages.categories.get(current);
        if (indexing) {
            addIndex(current,pages.organize(category.imageResId,groups));
            return;
        }
        if (!stack.isEmpty()) stack.peek().offset = scroll.getScrollY();
        Page page = new Page();
        page.title = stack.isEmpty() || TextUtils.isEmpty(title) ? category.title : title;
        page.source = groups;
        page.groups = stack.isEmpty() ? pages.organize(category.imageResId,groups) : groups;
        page.finish = finish;
        if (stack.isEmpty() && offsets.containsKey(current)) page.offset = offsets.get(current);
        stack.push(page);
        if (stack.size() == 1 && accountTarget != null) {
            int position = 0;
            for (OptionCategory group : page.groups) {
                if (TextUtils.equals(group.title,accountTarget)) highlight = position;
                for (OptionItem option : group.options) {
                    if (TextUtils.equals(option.getTitle(),accountTarget)) highlight = position;
                    position++;
                    if (group.type == TYPE_RADIO_LIST) break;
                }
            }
            accountTarget = null;
        }
        if (stack.size() == 1 && restoreChild != null) {
            String titleToRestore = restoreChild;
            restoreChild = null;
            for (OptionCategory group : page.groups) {
                // Only reconstruct navigation-only pages. Never replay a setting or confirmation.
                if (group.options.size() == 1 && (TextUtils.equals(titleToRestore,getString(R.string.video_speed))
                        || TextUtils.equals(titleToRestore,getString(R.string.donation))
                        || TextUtils.equals(titleToRestore,getString(R.string.pad_auto_channels)))
                        && TextUtils.equals(group.options.get(0).getTitle(),titleToRestore)) {
                    choose(group.options.get(0),false);
                    if (stack.size() > 1) {
                        stack.peek().offset = restoreChildOffset;
                        return;
                    }
                }
                if (subpage(group) && TextUtils.equals(group.title,titleToRestore)) {
                    child(group);
                    stack.peek().offset = restoreChildOffset;
                    return;
                }
            }
        }
        if (stack.size() == 1 && highlight >= 0) {
            int start = 0;
            for (OptionCategory group : page.groups) {
                int count = group.type == TYPE_RADIO_LIST ? 1 : group.options.size();
                if (highlight >= start && highlight < start + count && subpage(group)) {
                    highlight -= start;
                    child(group);
                    return;
                }
                start += count;
            }
        }
        renderPage();
    }

    private void leave() {
        generation++;
        if (selected && !stack.isEmpty()) offsets.put(current,stack.size() == 1 ? scroll.getScrollY() : stack.getLast().offset);
        selected = false;
        while (!stack.isEmpty()) stack.pop().finish.run();
        switches.clear();
    }

    boolean canBack() {
        return root != null && (stack.size() > 1 || previousQuery != null || search.length() > 0 || !wide && selected);
    }

    @Override public void back() {
        if (root == null) return;
        if (search.length() > 0) {
            search.setText("");
            hideKeyboard();
            if (!wide && !selected && !stack.isEmpty()) leave();
            return;
        }
        if (stack.size() > 1) {
            if (stack.peek().pickerGroup != null) hideKeyboard();
            stack.pop().finish.run();
            renderPage();
            return;
        }
        String query = previousQuery;
        previousQuery = null;
        if (!wide || query == null) {
            leave();
            adapt();
            renderPage();
            renderMenu();
        }
        if (query != null) {
            search.setText(query);
            if (wide && selected) {
                if (!stack.isEmpty()) stack.peek().offset = scroll.getScrollY();
                renderPage();
            }
        }
    }

    @Override public void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        savePage(out);
    }

    void savePage(Bundle out) {
        if (host == null || !unlocked) return;
        out.putString("owner",recentKey());
        out.putInt("category",current);
        out.putBoolean("detail",selected);
        if (search != null) out.putString("query",search.getText().toString());
        out.putString("previousQuery",previousQuery);
        if (stack.size() > 1 && scroll != null) {
            out.putString("child",stack.peek().title.toString());
            out.putInt("childOffset",scroll.getScrollY());
        }
        if (scroll != null) out.putInt("offset",stack.size()>1 ? stack.getLast().offset : scroll.getScrollY());
    }

    @Override public void onDestroyView() {
        com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter.updatePrefs(host)
                .unregisterOnSharedPreferenceChangeListener(updates);
        TabletBackupWorker.prefs(host).unregisterOnSharedPreferenceChangeListener(updates);
        root.removeCallbacks(redrawUpdates);
        root.removeCallbacks(searchTask);
        if (picker != null) picker.dismiss();
        if (pendingReset != null) pendingReset.dismiss();
        leave();
        presenter.releasePage();
        searchAliases.clear();
        english = spanish = null;
        pages = null;
        root = null;
        index.clear();
        super.onDestroyView();
    }
    private void renderMenu() {
        if (root == null || pages == null) return;
        int offset = menu.getScrollY();
        categories.removeAllViews();
        String term = normalize(search.getText());
        if (!term.isEmpty() && !unlocked) {
            row(categories,getString(R.string.pad_unlock_settings),"",android.R.drawable.ic_lock_lock,false,
                    () -> unlock(this::renderMenu));
            return;
        }
        if (!term.isEmpty() && index.isEmpty()) buildIndex();
        if (!term.isEmpty()) {
            List<Hit> results = new ArrayList<>();
            for (Hit hit : index) if (hit.terms.contains(term)) results.add(hit);
            Collections.sort(results,(a,b) -> score(a,term)-score(b,term));
            java.util.Set<String> shown = new java.util.HashSet<>();
            for (Hit hit : results) {
                String label=normalize(hit.title);
                if (label.equals(normalize(getString(R.string.check_for_updates))) &&
                        pages.categories.get(hit.category).imageResId!=R.drawable.settings_about &&
                        hasAboutUpdate(results,label)) continue;
                if (!shown.add(hit.category + "/" + label)) continue;
                SettingsItem item = pages.categories.get(hit.category);
                row(categories,hit.title,item.title,0,false,() -> {
                    accountTarget = item.imageResId == R.drawable.settings_account ? hit.title : null;
                    open(hit.category,hit.position);
                });
            }
        }
        for (int i=0;i<pages.categories.size();i++) {
            SettingsItem item = pages.categories.get(i);
            int id = i;
            if (term.isEmpty() || normalize(item.title).contains(term)) {
                row(categories,item.title,wide ? "" : pages.hint(item.imageResId),item.imageResId,
                        selected && current == i,() -> unlock(() -> open(id,-1)));
            }
        }
        if (term.isEmpty() && unlocked && !changes().isEmpty()) showRecent();
        if (categories.getChildCount() == 0) categories.addView(heading(getString(R.string.pad_no_match)));
        if (term.isEmpty() && selected) {
            View active = categories.getChildAt(current);
            menu.post(() -> {
                if (root == null || active == null || active.getParent() != categories) return;
                int top = Math.min(offset,active.getTop());
                menu.scrollTo(0,Math.max(top,active.getBottom()-menu.getHeight()));
            });
        }
    }

    private boolean hasAboutUpdate(List<Hit> results,String label){
        for(Hit hit:results)if(pages.categories.get(hit.category).imageResId==R.drawable.settings_about &&
                normalize(hit.title).equals(label))return true;
        return false;
    }

    private int score(Hit hit,String query) {
        String title = normalize(hit.title);
        if (title.equals(query)) return 0;
        if (title.startsWith(query)) return 1;
        if (hit.preferred) return 2;
        return title.contains(query) ? 3 : 4;
    }

    private void buildIndex() {
        int original = current;
        indexing = true;
        try {
            for (current=0;current<pages.categories.size();current++) {
                SettingsItem category = pages.categories.get(current);
                if (category.imageResId != R.drawable.settings_account) presenter.inPage(category.onClick);
                else for (int id : new int[]{R.string.dialog_add_account,R.string.dialog_account_list,
                        R.string.dialog_remove_account,R.string.protect_account_with_password,
                        R.string.multi_profiles,R.string.select_account_on_boot}) {
                    if ((id == R.string.dialog_account_list || id == R.string.dialog_remove_account || id == R.string.protect_account_with_password)
                            && com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount() == null) continue;
                    Hit hit = new Hit();
                    hit.title = getString(id);
                    hit.terms = normalize(hit.title+" "+aliases(hit.title));
                    hit.category = current;
                    hit.position = -1;
                    index.add(hit);
                }
            }
        } finally {
            indexing = false;
            current = original;
        }
    }

    private static String normalize(CharSequence text) {
        return java.text.Normalizer.normalize(text.toString().trim().toLowerCase(Locale.ROOT),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","");
    }

    private android.content.res.Resources english,spanish;
    private android.content.res.Resources localized(String language) {
        android.content.res.Configuration config = new android.content.res.Configuration(getResources().getConfiguration());
        config.setLocale(new Locale(language));
        return host.createConfigurationContext(config).getResources();
    }

    private final Map<String,String> searchAliases = new java.util.HashMap<>();

    private void alias(int label,int... terms) {
        StringBuilder text = new StringBuilder(english.getString(label)).append(' ').append(spanish.getString(label));
        for (int id : terms) text.append(' ').append(english.getString(id)).append(' ').append(spanish.getString(id));
        searchAliases.put(getString(label),text.toString());
    }

    private String aliases(CharSequence title) {
        if (searchAliases.isEmpty()) {
            english = localized("en");
            spanish = localized("es");
            for (int id : new int[]{R.string.pad_appearance_label,R.string.pad_playback_label,R.string.pad_privacy_label,
                    R.string.dialog_add_account,R.string.dialog_account_list,R.string.dialog_remove_account,
                    R.string.protect_account_with_password,R.string.multi_profiles,R.string.select_account_on_boot,
                    R.string.pad_channel_playback,R.string.pad_auto_channels,R.string.pad_charging,R.string.pad_window,
                    R.string.pad_dim_seen,R.string.pad_history_opt,R.string.pad_local_history,R.string.pad_hold_preview,
                    R.string.pad_measure,R.string.pad_normalize,R.string.pad_personal_downloads,R.string.pad_preload,
                    R.string.pad_reset_hidden_home,R.string.pad_short_network,R.string.pad_short_titles,R.string.pad_vibrate,
                    R.string.pad_advanced,R.string.pad_auto_shorts,R.string.pad_autoplay_timer,R.string.pad_hide_shorts,
                    R.string.pad_double_seek,R.string.pad_swipe_seek,R.string.pad_boost,R.string.pad_light_swipe,
                    R.string.pad_sound_swipe,R.string.pad_rows_swipe,R.string.pad_mini_swipe,R.string.pad_short_swipe,
                    R.string.pad_short_dismiss,R.string.pad_short_like,R.string.pad_seek_step,R.string.pad_sensitivity}) alias(id);
            alias(R.string.tablet_wifi,R.string.pad_wifi_terms);
            alias(R.string.tablet_cleanup,R.string.pad_cleanup_terms);
            alias(R.string.tablet_storage,R.string.pad_storage_terms);
            alias(R.string.pad_destination,R.string.pad_storage_terms);
            alias(R.string.pad_limit,R.string.pad_limit_terms);
            alias(R.string.video_speed,R.string.pad_speed_terms);
            alias(R.string.subtitle_category_title,R.string.pad_sub_terms);
            alias(R.string.pad_caption_downloads,R.string.pad_sub_terms);
            alias(R.string.pad_keys,R.string.pad_key_terms);
            alias(R.string.pad_diagnostics,R.string.pad_report_terms);
            alias(R.string.pad_stats,R.string.pad_stats_terms);
            alias(R.string.pad_calendar,R.string.pad_stats_terms);
            alias(R.string.pad_bandwidth,R.string.pad_rate_terms);
            alias(R.string.pad_quality_default,R.string.pad_quality_terms);
            alias(R.string.check_for_updates,R.string.pad_update_terms);
            alias(R.string.pad_update_channel,R.string.pad_stable_channel,R.string.pad_preview_channel);
            alias(R.string.tablet_auto,R.string.pad_update_banner,R.string.pad_update_popup);
            alias(R.string.pad_updates_history);
            alias(R.string.pad_local_only,R.string.pad_offline_terms);
            alias(R.string.pad_theme_mode,R.string.pad_classic_theme,R.string.pad_light_theme,R.string.pad_black_theme,
                    R.string.pad_system_theme,R.string.pad_theme_terms);
            alias(R.string.pad_card_size,R.string.pad_compact,R.string.pad_roomy,R.string.pad_large_cards);
            alias(R.string.pad_parental_limits,R.string.pad_parental_terms);
            alias(R.string.pad_reduce_motion,R.string.pad_motion_terms);
            alias(R.string.pad_sync,R.string.pad_sync_terms);
            alias(R.string.pad_daily_backup);
            alias(R.string.tablet_import);
            alias(R.string.tablet_export);
        }
        String result = searchAliases.get(String.valueOf(title));
        return result == null ? "" : result;
    }

    private void addIndex(int category,List<OptionCategory> groups) {
        int position = 0;
        for (OptionCategory group : groups) {
            boolean radio = group.type == TYPE_RADIO_LIST;
            for (OptionItem option : group.options) {
                Hit hit = new Hit();
                hit.position = position++;
                hit.category = category;
                hit.title = String.valueOf(radio && !TextUtils.isEmpty(group.title) ? group.title : option.getTitle());
                String detail = option.getDescription() == null ? "" : option.getDescription().toString();
                hit.preferred = TextUtils.equals(hit.title,getString(R.string.video_speed)) ||
                        TextUtils.equals(hit.title,getString(R.string.tablet_storage));
                hit.terms = normalize(hit.title + " " + detail + " " + aliases(hit.title)
                        + " " + aliases(pages.categories.get(category).title));
                index.add(hit);
                if (radio) break;
            }
        }
    }

    private boolean subpage(OptionCategory group) {
        return group.type == TYPE_CHECKBOX_LIST && group.options.size() > 7 && !TextUtils.isEmpty(group.title);
    }

    private void child(OptionCategory group) {
        Page child = new Page();
        child.title = group.title;
        child.groups = pages.sections(group);
        if (highlight >= 0 && highlight < group.options.size()) {
            OptionItem target = group.options.get(highlight);
            int i = 0;
            for (OptionCategory section : child.groups) for (OptionItem item : section.options) {
                if (item == target) highlight = i;
                i++;
            }
        }
        child.finish = () -> {};
        stack.push(child);
        renderPage();
    }

    private void renderPage() {
        if (pages == null || root == null) return;
        content.removeAllViews();
        switches.clear();
        if (!selected || stack.isEmpty()) {
            if (!unlocked) row(content,getString(R.string.pad_unlock_settings),"",android.R.drawable.ic_lock_lock,
                    false,() -> unlock(() -> open(current,-1)));
            else if (selected) content.addView(heading(getString(R.string.pad_waiting_account)));
            else if (wide) content.addView(heading(getString(R.string.pad_pick_setting)));
            return;
        }
        Page page = stack.peek();
        if (!wide || stack.size() > 1 || previousQuery != null) {
            CharSequence parent = stack.size() > 1 ? stack.toArray(new Page[0])[1].title :
                    getString(previousQuery != null ? R.string.pad_search_settings : R.string.pad_section_back);
            TextView up = text("‹   " + parent,16,ACCENT);
            up.setContentDescription(getString(R.string.pad_back_to,parent));
            up.setMinHeight(dp(48));
            up.setGravity(Gravity.CENTER_VERTICAL);
            up.setOnClickListener(v -> back());
            content.addView(up);
        }
        TextView title = text(page.title,24,TabletTheme.of(host).text);
        androidx.core.view.ViewCompat.setAccessibilityPaneTitle(content,page.title);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(6),dp(6),0,dp(8));
        content.addView(title);
        if (page.pickerGroup != null) {
            renderChoices(page);
            return;
        }
        if (stack.size() == 1) {
            String hint = pages.hint(pages.categories.get(current).imageResId);
            if (!hint.isEmpty()) {
                TextView subtitle = text(hint,15,MUTED);
                subtitle.setPadding(dp(6),0,0,dp(12));
                content.addView(subtitle);
            }
        }
        int position = 0;
        View target = null;
        for (OptionCategory group : page.groups) {
            if (group == null || group.options == null || group.options.isEmpty()) continue;
            if (stack.size() == 1 && subpage(group)) {
                row(content,group.title,getString(R.string.pad_setting_count,group.options.size()),0,false,() -> {
                    page.offset = scroll.getScrollY();
                    child(group);
                });
                position += group.options.size();
                continue;
            }
            if (group.type == TYPE_RADIO_LIST) {
                View line = radio(page,group);
                if (position++ == highlight) target = line;
                continue;
            }
            if (!TextUtils.isEmpty(group.title) && !TextUtils.equals(group.title,page.title)) content.addView(heading(group.title));
            for (OptionItem option : group.options) {
                boolean toggle = group.type == TYPE_SINGLE_SWITCH || group.type == TYPE_CHECKBOX_LIST;
                LinearLayout line = row(content,option.getTitle(),option.getDescription(),0,false,
                        () -> {
                            choose(option,toggle);
                            if (toggle) changed(option.getTitle());
                        });
                if (TextUtils.equals(option.getTitle(),getString(R.string.tablet_storage))
                        && !com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.hasLibrary(host)) {
                    line.setClickable(false);
                    line.setFocusable(false);
                    line.removeViewAt(line.getChildCount()-1);
                }
                if (toggle) {
                    line.removeViewAt(line.getChildCount()-1);
                    Switch control = new Switch(host);
                    control.setChecked(option.isSelected());
                    TabletTheme.of(host).switchRow(line,control);
                    line.addView(control);
                    switches.put(option,control);
                }
                if (position++ == highlight) target = line;
            }
        }
        if (stack.size() == 1) {
            int icon = pages.categories.get(current).imageResId;
            int summary = TabletDefaults.summary(icon);
            if (summary != 0) row(content,getString(R.string.pad_defaults),getString(summary),0,false,() ->
                    new AlertDialog.Builder(host)
                            .setTitle(R.string.pad_defaults).setMessage(summary).setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton(R.string.tablet_reset,(d,i) -> scheduleReset(icon)).show());
        }
        highlight = -1;
        View match = target;
        scroll.post(() -> {
            if (root == null || stack.peek() != page) return;
            scroll.scrollTo(0,match == null ? page.offset : Math.max(0,match.getTop()-dp(48)));
            if (match != null) {
                match.setSelected(true);
                match.setBackground(shape(TabletTheme.of(host).focused,16));
                match.postDelayed(() -> {
                    match.setSelected(false);
                    match.setBackground(surface(SURFACE));
                },1600);
            }
        });
    }

    private void choose(OptionItem item,boolean toggle) {
        presenter.inPage(() -> {
            boolean enabled = !toggle || !item.isSelected();
            if (toggle && enabled) {
                if (item.getRequired() != null) for (OptionItem required : item.getRequired()) {
                    if (!required.isSelected()) Toast.makeText(host,getString(R.string.require_checked,required.getTitle()),Toast.LENGTH_SHORT).show();
                }
                if (item.getRadio() != null) for (OptionItem other : item.getRadio()) other.onSelect(false);
            }
            item.onSelect(enabled);
        });
        for (Map.Entry<OptionItem,Switch> entry : switches.entrySet())
            entry.getValue().setChecked(entry.getKey().isSelected());
    }

    private void renderChoices(Page page) {
        OptionCategory group = page.pickerGroup;
        EditText filter = new EditText(host);
        filter.setSingleLine();
        filter.setMinHeight(dp(48));
        filter.setHint(R.string.pad_filter_options);
        filter.setHintTextColor(MUTED);
        filter.setTextColor(TabletTheme.of(host).text);
        filter.setBackground(shape(SURFACE,20));
        filter.setPadding(dp(16),dp(12),dp(16),dp(12));
        filter.setText(page.filter);
        content.addView(filter,-1,-2);
        LinearLayout results = column();
        content.addView(results);
        Runnable draw = () -> {
            results.removeAllViews();
            String query = normalize(page.filter);
            for (int i=0;i<group.options.size();i++) {
                OptionItem option = group.options.get(i);
                if (!normalize(String.valueOf(option.getTitle())).contains(query)) continue;
                int index = i;
                boolean selected = page.parent.choices.containsKey(group)
                        ? page.parent.choices.get(group) == i : option.isSelected();
                LinearLayout line = row(results,option.getTitle(),option.getDescription(),0,selected,() -> {
                    back();
                    if (selected || stack.peek() != page.parent) return;
                    page.parent.choices.put(group,index);
                    choose(option,false);
                    changed(group.title);
                    if (stack.peek() == page.parent) renderPage();
                });
                if (line.getChildCount() > 1) line.removeViewAt(1);
                line.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(view,info);
                        info.setClassName(RadioButton.class.getName());
                        info.setCheckable(true);
                        info.setChecked(selected);
                    }
                });
                if (selected) {
                    TextView mark = text("✓",20,ACCENT);
                    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    line.addView(mark);
                }
            }
            if (results.getChildCount() == 0) results.addView(heading(getString(R.string.pad_no_match)));
        };
        filter.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence value,int start,int count,int after) {}
            public void onTextChanged(CharSequence value,int start,int before,int count) {}
            public void afterTextChanged(Editable value) {
                page.filter = value.toString();
                draw.run();
                scroll.scrollTo(0,0);
            }
        });
        draw.run();
        scroll.post(() -> { if (stack.peek() == page) scroll.scrollTo(0,page.offset); });
    }

    private View radio(Page page, OptionCategory group) {
        CharSequence[] names = new CharSequence[group.options.size()];
        int[] selectedIndex = {-1};
        for (int i=0;i<names.length;i++) {
            OptionItem option = group.options.get(i);
            names[i] = option.getTitle();
            if (option.isSelected()) selectedIndex[0] = i;
        }
        if (page.choices.containsKey(group)) selectedIndex[0] = page.choices.get(group);
        CharSequence value = selectedIndex[0] < 0 ? getString(R.string.pad_options_count,names.length) : names[selectedIndex[0]];
        LinearLayout line = row(content,group.title,value,0,false,() -> {});
        TextView summary = (TextView)((LinearLayout)line.getChildAt(0)).getChildAt(1);
        line.setOnClickListener(v -> {
            if (names.length > 8) {
                page.offset = scroll.getScrollY();
                Page choices = new Page();
                choices.parent = page;
                choices.pickerGroup = group;
                choices.groups = Collections.emptyList();
                choices.title = group.title;
                choices.finish = () -> {};
                stack.push(choices);
                renderPage();
                return;
            }
            picker = new AlertDialog.Builder(host).setTitle(group.title)
                    .setSingleChoiceItems(names,selectedIndex[0],(dialog,i) -> {
                        dialog.dismiss();
                        if (selectedIndex[0] == i) return;
                        selectedIndex[0] = i;
                        page.choices.put(group,i);
                        summary.setText(names[i]);
                        choose(group.options.get(i),false);
                        changed(group.title);
                    }).setNegativeButton(android.R.string.cancel,null).show();
        });
        return line;
    }

    private LinearLayout row(LinearLayout parent,CharSequence title,CharSequence detail,int icon,
                             boolean active,Runnable click) {
        LinearLayout row = new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean large=getResources().getConfiguration().fontScale>1.2f;
        row.setPadding(dp(large?8:16),dp(12),dp(large?8:14),dp(12));
        row.setMinimumHeight(dp(parent == categories ? 54 : 62));
        row.setSelected(active);
        row.setBackground(surface(active ? TabletTheme.of(host).selected : parent == categories ? TabletTheme.of(host).rail : SURFACE));
        androidx.core.view.ViewCompat.setScreenReaderFocusable(row,true);
        row.setFocusable(true);
        com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(row);
        row.setOnClickListener(v -> click.run());
        if (icon != 0) {
            ImageView image = new ImageView(host);
            image.setImageResource(icon);
            image.setColorFilter(active ? ACCENT : MUTED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(23),dp(23));
            lp.setMarginEnd(dp(14));
            row.addView(image,lp);
        }
        LinearLayout labels = column();
        labels.addView(text(title,16,active ? ACCENT : TabletTheme.of(host).text));
        TextView subtitle = text(detail,14,MUTED);
        subtitle.setPadding(0,dp(4),0,0);
        subtitle.setVisibility(TextUtils.isEmpty(detail) ? View.GONE : View.VISIBLE);
        labels.addView(subtitle);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if (!large && (parent == content || !wide)) {
            TextView arrow = text("›",24,MUTED);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(arrow);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(8);
        parent.addView(row,lp);
        return row;
    }

    private TextView heading(CharSequence label) {
        TextView view = text(label,15,ACCENT);
        androidx.core.view.ViewCompat.setAccessibilityHeading(view,true);
        view.setPadding(dp(8),dp(20),dp(8),dp(6));
        return view;
    }

    private TextView text(CharSequence label,int size,int color) {
        TextView view = new TextView(host);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable shape(int color,int corner) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(corner));
        return background;
    }

    private RippleDrawable surface(int color) {
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},shape(TabletTheme.of(host).focused,16));
        bg.addState(new int[]{},shape(color,16));
        return new RippleDrawable(ColorStateList.valueOf(TabletTheme.of(host).ripple),bg,null);
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(host);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
