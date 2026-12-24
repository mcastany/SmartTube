package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.io.File;

public final class OfflinePlayer extends Activity {
    private VideoView video;
    private int position;
    private String progressKey;
    private boolean completed;
    private boolean resume = true;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String name = getIntent().getStringExtra("file");
        if (name == null || !name.matches("[a-zA-Z0-9_-]+[.]mp4")) { finish(); return; }
        progressKey = name + ".position";
        position = getSharedPreferences("offline", 0).getInt(progressKey, 0);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(0xff000000);
        video = new VideoView(this);
        screen.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        Button back = new Button(this);
        back.setText("←  Downloads");
        back.setAllCaps(false);
        back.setTextColor(0xffffffff);
        back.setBackgroundColor(0xb3222222);
        int inset = Math.round(16 * getResources().getDisplayMetrics().density);
        back.setPadding(inset, 0, inset, 0);
        back.setOnClickListener(v -> finish());
        screen.addView(back, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        setContentView(screen);
        video.setMediaController(new MediaController(this) {
            @Override public void show(int timeout) {
                super.show(timeout);
                back.setVisibility(android.view.View.VISIBLE);
            }

            @Override public void hide() {
                super.hide();
                back.setVisibility(android.view.View.GONE);
            }
        });
        video.setVideoPath(new File(OfflineVideos.folder(this), name).getPath());
        video.setOnCompletionListener(mp -> {
            completed = true;
            getSharedPreferences("offline", 0).edit().remove(progressKey).putLong(name + ".completed", System.currentTimeMillis()).apply();
            finish();
        });
        video.setOnPreparedListener(mp -> {
            if (position >= mp.getDuration() - 1500) position = 0;
            if (position > 0) video.seekTo(position);
            if (resume) video.start();
        });
        if (state != null) {
            position = state.getInt("position");
            resume = state.getBoolean("resume", true);
        }
    }

    @Override protected void onPause() {
        if (video != null && !completed && video.getDuration() > 0) {
            position = video.getCurrentPosition();
            resume = video.isPlaying();
            getSharedPreferences("offline", 0).edit().putInt(progressKey, position).remove(progressKey.replace(".position", ".completed")).apply();
            video.pause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (video != null) {
            if (position > 0) video.seekTo(position);
            if (resume) video.start();
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("position", position);
        state.putBoolean("resume", resume);
        super.onSaveInstanceState(state);
    }
}
