package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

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
    private static final int ACCENT = 0xffff948a, MUTED = 0xffb5b5c0, SURFACE = 0xff19191e;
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
        presenter = new AppDialogPresenter(host,this);
        root = new LinearLayout(host);
        com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter.updatePrefs(host)
                .registerOnSharedPreferenceChangeListener(updates);
        root.setPadding(dp(18),dp(78),dp(18),dp(12));
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        navigation = column();
        LinearLayout field = new LinearLayout(host);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setBackground(shape(SURFACE,24));
        search = new EditText(host);
        search.setSingleLine();
        search.setHint(R.string.pad_search_settings);
        search.setHintTextColor(MUTED);
        search.setTextColor(Color.WHITE);
        search.setTextSize(16);
        search.setBackground(null);
        search.setPadding(dp(16),dp(10),0,dp(10));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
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
            boolean next = r-l >= dp(720) && r-l > b-t;
            if (next != wide) {
                if (!stack.isEmpty()) stack.peek().offset = scroll.getScrollY();
                wide = next;
                if (!wide && search.length() != 0 && selected) {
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

    private void bind() {
        pages = new SettingsPages(host,data.getItems(),this::refresh);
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
        navigation.setLayoutParams(new LinearLayout.LayoutParams(wide ? dp(264) : -1,-1));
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
        if (pages == null || !selected || stack.size() != 1 ||
                pages.categories.get(current).imageResId != R.drawable.settings_about) return;
        Page page = stack.peek();
        page.offset = scroll.getScrollY();
        page.groups = pages.organize(R.drawable.settings_about,page.source);
        renderPage();
    };

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener updates = (prefs,key) -> {
        if (root == null) return;
        root.removeCallbacks(redrawUpdates);
        root.post(redrawUpdates);
    };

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
        root.removeCallbacks(redrawUpdates);
        root.removeCallbacks(searchTask);
        if (picker != null) picker.dismiss();
        leave();
        presenter.releasePage();
        pages = null;
        root = null;
        index.clear();
        super.onDestroyView();
    }
    private void renderMenu() {
        if (root == null || pages == null) return;
        int offset = menu.getScrollY();
        categories.removeAllViews();
        String term = search.getText().toString().trim().toLowerCase(Locale.ROOT);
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
                if (!shown.add(hit.category + "/" + hit.title)) continue;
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
            if (term.isEmpty() || item.title.toLowerCase(Locale.ROOT).contains(term)) {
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

    private int score(Hit hit,String query) {
        String title = hit.title.toLowerCase(Locale.ROOT);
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
                    if ((id == R.string.dialog_account_list || id == R.string.dialog_remove_account)
                            && com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount() == null) continue;
                    Hit hit = new Hit();
                    hit.title = getString(id);
                    hit.terms = hit.title.toLowerCase(Locale.ROOT);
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

    private String aliases(CharSequence title) {
        int[] controls = {R.string.tablet_wifi,R.string.tablet_cleanup,R.string.tablet_storage,
                R.string.pad_limit,R.string.video_speed,R.string.subtitle_category_title};
        int[] words = {R.string.pad_wifi_terms,R.string.pad_cleanup_terms,R.string.pad_storage_terms,
                R.string.pad_limit_terms,R.string.pad_speed_terms,R.string.pad_sub_terms};
        for (int i=0;i<controls.length;i++) if (TextUtils.equals(title,getString(controls[i]))) return getString(words[i]);
        return "";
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
                hit.terms = (hit.title + " " + detail + " " + aliases(hit.title)
                        + " " + aliases(pages.categories.get(category).title)).toLowerCase(Locale.ROOT);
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
            up.setMinHeight(dp(48));
            up.setGravity(Gravity.CENTER_VERTICAL);
            up.setOnClickListener(v -> back());
            content.addView(up);
        }
        TextView title = text(page.title,24,Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(6),dp(6),0,dp(8));
        content.addView(title);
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
                    control.setClickable(false);
                    control.setFocusable(false);
                    control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    control.setChecked(option.isSelected());
                    control.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},
                            new int[]{ACCENT,0xffaaaaaf}));
                    line.addView(control);
                    line.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                        @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo info) {
                            super.onInitializeAccessibilityNodeInfo(view,info);
                            info.setClassName(Switch.class.getName());
                            info.setCheckable(true);
                            info.setChecked(control.isChecked());
                        }
                    });
                    switches.put(option,control);
                }
                if (position++ == highlight) target = line;
            }
        }
        if (stack.size() == 1) {
            int icon = pages.categories.get(current).imageResId;
            int summary = TabletDefaults.summary(icon);
            if (summary != 0) row(content,getString(R.string.pad_defaults),getString(summary),0,false,() ->
                    new AlertDialog.Builder(host,R.style.TabletDialog)
                            .setTitle(R.string.pad_defaults).setMessage(summary).setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton(R.string.tablet_reset,(d,i) -> {
                                TabletDefaults.apply(host,icon);
                                index.clear();
                                refresh();
                            }).show());
        }
        highlight = -1;
        View match = target;
        scroll.post(() -> {
            if (root == null || stack.peek() != page) return;
            scroll.scrollTo(0,match == null ? page.offset : Math.max(0,match.getTop()-dp(48)));
            if (match != null) {
                match.setSelected(true);
                match.setBackground(shape(0xff683837,14));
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
            picker = new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(group.title)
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
        row.setPadding(dp(16),dp(12),dp(14),dp(12));
        row.setMinimumHeight(dp(parent == categories ? 54 : 62));
        row.setSelected(active);
        row.setBackground(surface(active ? 0xff44282a : parent == categories ? 0xff101014 : SURFACE));
        row.setFocusable(true);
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
        labels.addView(text(title,16,active ? ACCENT : Color.WHITE));
        TextView subtitle = text(detail,14,MUTED);
        subtitle.setPadding(0,dp(4),0,0);
        subtitle.setVisibility(TextUtils.isEmpty(detail) ? View.GONE : View.VISIBLE);
        labels.addView(subtitle);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if (parent == content || !wide) {
            TextView arrow = text("›",24,MUTED);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(arrow);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(5);
        parent.addView(row,lp);
        return row;
    }

    private TextView heading(CharSequence label) {
        TextView view = text(label,15,ACCENT);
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
        bg.addState(new int[]{android.R.attr.state_focused},shape(0xff503437,14));
        bg.addState(new int[]{},shape(color,14));
        return new RippleDrawable(ColorStateList.valueOf(0x33ffffff),bg,null);
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(host);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
