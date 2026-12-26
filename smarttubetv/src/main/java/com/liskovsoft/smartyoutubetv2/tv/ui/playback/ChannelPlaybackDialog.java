package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPlayback;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.List;

public final class ChannelPlaybackDialog {
    private final Activity host;
    private final String owner;
    private final SharedPreferences prefs;

    public ChannelPlaybackDialog(Activity host) {
        this.host = host;
        owner = ChannelPlayback.owner(host);
        prefs = host.getSharedPreferences(owner,0);
    }

    private boolean current() {
        return !PrivateSession.active() && owner.equals(ChannelPlayback.owner(host));
    }

    public void manage() {
        if (!current()) return;
        List<String> ids = ChannelPlayback.channels(prefs);
        String[] names = new String[ids.size()];
        for (int i=0;i<names.length;i++) names[i] = prefs.getString("name:"+ids.get(i),ids.get(i));
        AlertDialog.Builder list = new AlertDialog.Builder(host).setTitle(R.string.pad_channel_playback)
                .setNegativeButton(android.R.string.cancel,null);
        if (names.length == 0) list.setMessage(R.string.pad_channel_help);
        else list.setItems(names,(d,i) -> edit(ids.get(i),names[i]));
        list.show();
    }

    private Spinner choice(LinearLayout form,int label,String[] options,int selected) {
        TextView text = new TextView(host);
        text.setText(label);
        text.setTextSize(15);
        form.addView(text);
        Spinner picker = new Spinner(host);
        picker.setContentDescription(host.getString(label));
        picker.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,options));
        picker.setSelection(selected);
        form.addView(picker,-1,Math.round(52*host.getResources().getDisplayMetrics().density));
        return picker;
    }

    private Spinner number(LinearLayout form,int label,int[] values,int selected,boolean speed) {
        String[] options = new String[values.length];
        options[0] = host.getString(R.string.pad_default);
        int index = 0;
        for (int i=1;i<values.length;i++) {
            if (values[i] == selected) index = i;
            options[i] = speed ? java.text.NumberFormat.getInstance().format(values[i]/100f)+"×" : values[i]+"p";
        }
        return choice(form,label,options,index);
    }

    public void edit(String id,String name) {
        if (!current() || id == null || id.isEmpty()) return;
        ChannelPlayback rule = ChannelPlayback.load(prefs,id);
        ScrollView scroll = new ScrollView(host);
        LinearLayout form = new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24*host.getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad/2,pad,pad);
        scroll.addView(form);
        Spinner height = number(form,R.string.pad_channel_quality,ChannelPlayback.HEIGHTS,rule.height,false);
        Spinner speed = number(form,R.string.pad_channel_speed,ChannelPlayback.SPEEDS,rule.speed,true);
        String[] skips = new String[ChannelPlayback.INTROS.length];
        skips[0] = host.getString(R.string.tablet_off);
        int index = 0;
        for (int i=1;i<skips.length;i++) {
            if (ChannelPlayback.INTROS[i] == rule.intro) index = i;
            skips[i] = host.getString(R.string.pad_intro_duration,ChannelPlayback.INTROS[i]);
        }
        Spinner intro = choice(form,R.string.pad_intro,skips,index);
        Spinner volume = choice(form,R.string.pad_normalize,new String[]{host.getString(R.string.pad_default),
                host.getString(R.string.pad_normalize_on),host.getString(R.string.tablet_off)},rule.normalization);
        TextView help = new TextView(host);
        help.setText(R.string.pad_rule_hint);
        form.addView(help);
        new AlertDialog.Builder(host).setTitle(name == null || name.isEmpty() ? id : name).setView(scroll)
                .setNeutralButton(R.string.tablet_reset,(dialog,i) -> {
                    if (current()) ChannelPlayback.NONE.save(prefs,id,name);
                })
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,(dialog,i) -> {
                    if (!current()) return;
                    new ChannelPlayback(ChannelPlayback.HEIGHTS[height.getSelectedItemPosition()],
                            ChannelPlayback.SPEEDS[speed.getSelectedItemPosition()],
                            ChannelPlayback.INTROS[intro.getSelectedItemPosition()],volume.getSelectedItemPosition())
                            .save(prefs,id,name);
                }).show();
    }
}
