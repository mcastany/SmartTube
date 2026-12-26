package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.KeyEvent;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.R;

/** Keyboard commands shared by online and downloaded playback. */
public final class TabletKeys {
    private TabletKeys() {}

    public static boolean help(Activity host,KeyEvent event) {
        if (event.getKeyCode()!=KeyEvent.KEYCODE_SLASH || !event.isCtrlPressed()) return false;
        if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) show(host);
        return true;
    }

    public static long seek(long position,long duration,boolean forward) {
        if (!forward) return Math.max(0,position-10000);
        return duration > 0 ? Math.min(duration,position+10000) : position+10000;
    }

    public static void show(Activity host) {
        ScrollView scroll = new ScrollView(host);
        LinearLayout rows = new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        int unit = Math.round(8*host.getResources().getDisplayMetrics().density);
        rows.setPadding(3*unit,unit,3*unit,unit);
        row(rows,null,R.string.pad_key_browse,unit);
        row(rows,"Ctrl + F",R.string.action_search,unit);
        row(rows,"Ctrl + H",R.string.header_home,unit);
        row(rows,"Ctrl + D",R.string.tablet_downloads,unit);
        row(rows,"Ctrl + ,",R.string.pad_key_settings,unit);
        row(rows,"Ctrl + R",R.string.pad_key_refresh,unit);
        row(rows,"Esc",R.string.pad_key_close,unit);
        row(rows,null,R.string.pad_playback_label,unit);
        row(rows,"Ctrl + J",R.string.pad_key_back,unit);
        row(rows,"Ctrl + K",R.string.pad_key_pause,unit);
        row(rows,"Ctrl + L",R.string.pad_key_ahead,unit);
        row(rows,"Ctrl + /",R.string.pad_keys,unit);
        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_keys)
                .setView(scroll).setPositiveButton(android.R.string.ok,null).show();
    }

    private static void row(LinearLayout rows,String keys,int title,int unit) {
        LinearLayout row = new LinearLayout(rows.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,unit,0,unit);
        TextView name = new TextView(rows.getContext());
        name.setText(title);
        name.setTextSize(keys==null ? 18 : 16);
        name.setTextColor(keys==null ? 0xffffa196 : 0xfffafafa);
        row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        if (keys!=null) {
            TextView chord = new TextView(rows.getContext());
            chord.setTypeface(android.graphics.Typeface.MONOSPACE);
            chord.setText(keys);
            chord.setTextColor(0xfffafafa);
            chord.setBackgroundColor(0xff34343c);
            chord.setPadding(unit,unit/2,unit,unit/2);
            row.addView(chord);
        }
        rows.addView(row,-1,-2);
    }
}
