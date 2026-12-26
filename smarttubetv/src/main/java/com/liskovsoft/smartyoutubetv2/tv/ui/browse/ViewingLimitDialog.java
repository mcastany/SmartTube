package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ViewingLimits;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Calendar;

final class ViewingLimitDialog {
    private static final int[] OPTIONS = {0,15,30,45,60,90,120,180,240,300,360};
    private final Activity host;
    private final ViewingLimits limits;

    ViewingLimitDialog(Activity host) {
        this.host = host;
        limits = ViewingLimits.get(host);
    }

    private String clock(int minutes) {
        Calendar time = Calendar.getInstance();
        time.set(Calendar.HOUR_OF_DAY,minutes/60);
        time.set(Calendar.MINUTE,minutes%60);
        return android.text.format.DateFormat.getTimeFormat(host).format(time.getTime());
    }

    private String duration(int minutes) {
        return minutes == 0 ? host.getString(R.string.pad_unlimited) : host.getString(R.string.pad_limit_minutes,minutes);
    }

    String summary() {
        String result = duration(limits.minutes());
        if (limits.minutes()>0) result += " · "+host.getString(R.string.pad_minutes_left,(limits.remaining()+59999)/60000);
        if (limits.start()!=limits.end()) {
            String hours = host.getString(R.string.pad_quiet_hours)+" · "+clock(limits.start())+" – "+clock(limits.end());
            result = limits.minutes()==0 ? hours : result+"\n"+hours;
        }
        return result;
    }

    void show(Runnable refresh) {
        AlertDialog.Builder builder = new AlertDialog.Builder(host).setTitle(R.string.pad_parental_limits);
        android.content.Context context = builder.getContext();
        ScrollView scroll = new ScrollView(context);
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int unit = Math.round(8*host.getResources().getDisplayMetrics().density);
        form.setPadding(3*unit,2*unit,3*unit,unit);
        scroll.addView(form);
        TextView info = new TextView(context);
        info.setText(host.getString(R.string.pad_limit_explanation) +
                (GeneralData.instance(host).getSettingsPassword()==null ? "\n\n"+host.getString(R.string.pad_protect_limits) : ""));
        form.addView(info);
        TextView caption = new TextView(context);
        caption.setText(R.string.pad_daily_limit);
        caption.setPadding(0,unit*2,0,0);
        form.addView(caption);
        Spinner daily = new Spinner(context);
        daily.setContentDescription(caption.getText());
        String[] names = new String[OPTIONS.length];
        int selected = 0;
        for (int i=0;i<OPTIONS.length;i++) {
            names[i] = duration(OPTIONS[i]);
            if (OPTIONS[i]==limits.minutes()) selected=i;
        }
        daily.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,names));
        daily.setSelection(selected);
        form.addView(daily,-1,unit*7);
        CheckBox quiet = new CheckBox(context);
        quiet.setText(R.string.pad_quiet_hours);
        quiet.setChecked(limits.start()!=limits.end());
        form.addView(quiet,-1,unit*6);
        int[] hours = quiet.isChecked() ? new int[]{limits.start(),limits.end()} : new int[]{21*60,7*60};
        LinearLayout times = new LinearLayout(context);
        form.addView(times);
        times.setVisibility(quiet.isChecked() ? 0 : 8);
        quiet.setOnCheckedChangeListener((v,on) -> times.setVisibility(on ? 0 : 8));
        for (int i=0;i<2;i++) {
            int index = i;
            Button button = new Button(context);
            button.setAllCaps(false);
            Runnable update = () -> button.setText(host.getString(index == 0 ? R.string.pad_quiet_start :
                    R.string.pad_quiet_end,clock(hours[index])));
            update.run();
            button.setOnClickListener(v -> new TimePickerDialog(host,(picker,h,m) -> {
                hours[index] = h*60+m;
                update.run();
            },hours[index]/60,hours[index]%60,android.text.format.DateFormat.is24HourFormat(host)).show());
            times.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        }
        AlertDialog dialog = builder.setView(scroll).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_save,null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (quiet.isChecked() && hours[0]==hours[1]) {
                Toast.makeText(host,R.string.pad_quiet_invalid,Toast.LENGTH_SHORT).show();
                return;
            }
            limits.configure(OPTIONS[daily.getSelectedItemPosition()],quiet.isChecked()?hours[0]:0,quiet.isChecked()?hours[1]:0);
            dialog.dismiss();
            refresh.run();
        });
    }
}
