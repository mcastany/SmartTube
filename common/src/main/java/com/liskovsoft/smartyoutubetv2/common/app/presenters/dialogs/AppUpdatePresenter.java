package com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs;

import android.annotation.SuppressLint;
import android.content.Context;
import com.liskovsoft.appupdatechecker2.AppUpdateChecker;
import com.liskovsoft.appupdatechecker2.AppUpdateCheckerListener;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.LoadingManager;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;

public class AppUpdatePresenter extends BasePresenter<Void> implements AppUpdateCheckerListener {
    @SuppressLint("StaticFieldLeak")
    private static AppUpdatePresenter sInstance;
    private final AppUpdateChecker mUpdateChecker;
    private final AppDialogPresenter mSettingsPresenter;
    private final String[] mUpdateManifestUrls;
    private boolean mIsForceCheck;
    private boolean checking;
    public static final String UPDATE_READY = "ready_for_build";

    public static android.content.SharedPreferences updatePrefs(Context context) {
        return context.getSharedPreferences("touch_updates", 0);
    }

    public static String availableVersion(Context context) {
        String version = readyVersion(context);
        return version.equals(updatePrefs(context).getString("dismissed_version", "")) ? "" : version;
    }

    // Dismissal only hides the Home banner. Settings must still offer the download.
    public static String readyVersion(Context context) {
        android.content.SharedPreferences prefs = updatePrefs(context);
        String version = prefs.getString("available_version", "");
        if (prefs.getInt(UPDATE_READY, -1) != com.liskovsoft.sharedutils.helpers.AppInfoHelpers.getAppVersionCode(context)) return "";
        return version;
    }

    public static void dismiss(Context context, String version) {
        updatePrefs(context).edit().putString("dismissed_version", version).apply();
    }

    public AppUpdatePresenter(Context context) {
        super(context);
        mUpdateChecker = new AppUpdateChecker(context, this);
        mSettingsPresenter = AppDialogPresenter.instance(context);
        mUpdateManifestUrls = context.getResources().getStringArray(R.array.update_urls);
    }

    public static AppUpdatePresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new AppUpdatePresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    public static void unhold() {
        sInstance = null;
    }

    public static boolean touch(Context context) {
        return "app.smarttube.fdroid".equals(context.getPackageName());
    }

    public static String repository(Context context) {
        return context.getSharedPreferences("touch_updates", 0).getString("github", context.getString(R.string.touch_repository));
    }

    public boolean previewChannel() {
        return updatePrefs(getContext()).getBoolean("preview_channel",false);
    }

    public void setPreviewChannel(boolean preview) {
        if (preview != previewChannel()) changeSource(repository(getContext()),preview);
    }

    private boolean changeSource(String repo, boolean preview) {
        if (checking) {
            MessageHelpers.showMessage(getContext(), R.string.touch_checking);
            return false;
        }
        updatePrefs(getContext()).edit().remove(UPDATE_READY).remove("dismissed_version")
                .remove("available_version").remove("last_check").remove("check_failed")
                .remove("apk_bytes").putString("github",repo).putBoolean("preview_channel",preview).apply();
        start(true);
        return true;
    }

    public static void configure(Context context) {
        com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog.show(context,
                context.getString(R.string.touch_update_source), context.getString(R.string.touch_update_hint),
                repository(context), input -> {
                    String repo = input.trim().replaceFirst("^https://github[.]com/", "").replaceFirst("/$", "");
                    if (!repo.matches("[a-zA-Z0-9][a-zA-Z0-9-]{0,38}/[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,99}")) {
                        MessageHelpers.showMessage(context, R.string.touch_update_hint);
                        return false;
                    }
                    AppUpdatePresenter updater = instance(context);
                    return updater.changeSource(repo,updater.previewChannel());
                });
    }

    public boolean checkingNow() { return checking; }

    private void checked(boolean success) {
        android.content.SharedPreferences.Editor prefs = updatePrefs(getContext()).edit().putBoolean("check_failed", !success);
        if (success) prefs.putLong("last_check", System.currentTimeMillis());
        prefs.remove("check_started").apply();
    }

    public boolean autoDownloadEnabled() {
        return mUpdateChecker.isUpdateCheckEnabled();
    }

    public void autoDownload(boolean enabled) {
        mUpdateChecker.setUpdateCheckEnabled(enabled);
        if (touch(getContext())) updatePrefs(getContext()).edit().putBoolean("automatic", enabled).apply();
        if (enabled) start(false);
    }

    public void start(boolean forceCheck) {
        String[] urls = mUpdateManifestUrls;
        if (touch(getContext())) {
            if (checking) {
                if (forceCheck) {
                    mIsForceCheck = true;
                    MessageHelpers.showMessage(getContext(), R.string.touch_checking);
                }
                return;
            }
            String repo = repository(getContext());
            if (repo.isEmpty()) {
                if (forceCheck) configure(getContext());
                return;
            }
            checking = true;
            updatePrefs(getContext()).edit().putLong("check_started", System.currentTimeMillis()).apply();
            if (forceCheck) MessageHelpers.showMessage(getContext(), R.string.touch_checking);
            String route = previewChannel() ? "download/touch-preview" : "latest/download";
            String manifest = "https://github.com/" + repo + "/releases/" + route + "/smarttube-touch.json";
            urls = new String[]{forceCheck ? manifest + "?check=" + System.currentTimeMillis() : manifest};
        }
        mIsForceCheck = forceCheck;

        if (forceCheck) {
            LoadingManager.showLoading(getContext(), true);
            mUpdateChecker.forceCheckForUpdates(urls);
        } else {
            mUpdateChecker.checkForUpdates(urls);
        }
    }

    @Override
    public void onUpdateFound(String versionName, List<String> changelog, String apkPath) {
        checking = false;
        if (touch(getContext()) && !matchesInstalledApp(apkPath)) {
            onUpdateError(new IllegalArgumentException(getContext().getString(R.string.touch_bad_update)));
            return;
        }
        if (touch(getContext())) {
            checked(true);
            android.content.pm.PackageInfo archive = getContext().getPackageManager().getPackageArchiveInfo(apkPath, 0);
            if (archive != null && changelog != null && !changelog.isEmpty()) {
                updatePrefs(getContext()).edit().putInt("notes_build", archive.versionCode)
                        .putString("notes", android.text.TextUtils.join("\n\n", changelog)).apply();
            }
            updatePrefs(getContext()).edit().putString("available_version", versionName)
                    .putLong("apk_bytes",new java.io.File(apkPath).length())
                    .putInt(UPDATE_READY, com.liskovsoft.sharedutils.helpers.AppInfoHelpers.getAppVersionCode(getContext()))
                    .apply();
            if (!mIsForceCheck && !GeneralData.instance(getContext()).isOldUpdateNotificationsEnabled()) return;
        }
        if (mIsForceCheck) {
            LoadingManager.showLoading(getContext(), false);
            showUpdateDialog(versionName, changelog, apkPath);
        } else if (GeneralData.instance(getContext()).isOldUpdateNotificationsEnabled()) {
            showUpdateDialog(versionName, changelog, apkPath);
        } else {
            pinUpdateSection(versionName, changelog, apkPath);
        }
    }

    @Override
    public void onUpdateError(Exception error) {
        checking = false;
        if (touch(getContext())) {
            if (AppUpdateCheckerListener.UPDATE_CHECK_DISABLED.equals(error.getMessage())) {
                updatePrefs(getContext()).edit().remove("check_started").apply();
            } else {
                checked(AppUpdateCheckerListener.LATEST_VERSION.equals(error.getMessage()));
            }
        }
        if (touch(getContext()) && AppUpdateCheckerListener.LATEST_VERSION.equals(error.getMessage())) {
            updatePrefs(getContext()).edit().remove(UPDATE_READY).apply();
        }
        if (mIsForceCheck) {
            LoadingManager.showLoading(getContext(), false);

            if (AppUpdateCheckerListener.LATEST_VERSION.equals(error.getMessage())) {
                MessageHelpers.showMessage(getContext(), R.string.update_not_found);
            } else {
                MessageHelpers.showMessage(getContext(), String.format("%s: %s", getContext().getString(R.string.update_error),
                        error.getCause() != null ? error.getCause().getMessage() : error.getMessage()));
            }
        }

        onFinish();
    }

    @SuppressWarnings("deprecation")
    private boolean matchesInstalledApp(String path) {
        android.content.pm.PackageManager pm = getContext().getPackageManager();
        try {
            android.content.pm.PackageInfo installed = pm.getPackageInfo(getContext().getPackageName(),
                    android.content.pm.PackageManager.GET_SIGNATURES);
            android.content.pm.PackageInfo next = pm.getPackageArchiveInfo(path, android.content.pm.PackageManager.GET_SIGNATURES);
            return next != null && installed.packageName.equals(next.packageName)
                    && next.versionCode > installed.versionCode && installed.signatures != null
                    && installed.signatures.length > 0 && java.util.Arrays.equals(installed.signatures, next.signatures);
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException error) {
            return false;
        }
    }

    public static final int INSTALL_ACCESS = 15971;
    public void resumeInstall() {
        Context context = getContext();
        String expected = updatePrefs(context).getString("requested_install",null);
        updatePrefs(context).edit().remove("requested_install").apply();
        if (expected != null && expected.equals(readyVersion(context)) && android.os.Build.VERSION.SDK_INT >= 26
                && context.getPackageManager().canRequestPackageInstalls()) installReady(expected);
    }

    public void installReady(String version) {
        Context context = getContext();
        com.liskovsoft.appupdatechecker2.other.SettingsManager cache =
                new com.liskovsoft.appupdatechecker2.other.SettingsManager(context);
        String path = cache.getApkPath();
        if (version.isEmpty() || !version.equals(readyVersion(context))
                || !version.equals(cache.getLatestVersionName()) || path == null || !matchesInstalledApp(path)) {
            if (version.equals(readyVersion(context))) updatePrefs(context).edit().remove(UPDATE_READY).apply();
            start(true);
            return;
        }
        if (touch(context) && android.os.Build.VERSION.SDK_INT >= 26 && context instanceof android.app.Activity
                && !context.getPackageManager().canRequestPackageInstalls()) {
            android.app.Activity host = (android.app.Activity)context;
            android.content.Intent intent = new android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:"+host.getPackageName()));
            new android.app.AlertDialog.Builder(host,R.style.TabletDialog)
                    .setTitle(R.string.install_update).setMessage(R.string.touch_install_help)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.touch_install_settings,(d,i) -> {
                        updatePrefs(host).edit().putString("requested_install",version).apply();
                        try { host.startActivityForResult(intent,INSTALL_ACCESS); }
                        catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
                            updatePrefs(host).edit().remove("requested_install").apply();
                            com.liskovsoft.sharedutils.helpers.Helpers.installPackage(host,path);
                        }
                    }).show();
            return;
        }
        String notes = updatePrefs(context).getString("notes", "");
        if (!notes.isEmpty()) GeneralData.instance(context).setChangelog(java.util.Arrays.asList(notes.split("\n\n")));
        com.liskovsoft.sharedutils.helpers.Helpers.installPackage(context, path);
    }

    private void showUpdateDialog(String versionName, List<String> changelog, String apkPath) {
        // Don't show update dialog if the player opened or the app is collapsed
        if (getContext() == null || getViewManager().isPlayerInForeground() || !Utils.isAppInForegroundFixed()) {
            return;
        }

        if (touch(getContext())) {
            if (getContext() instanceof android.app.Activity) {
                new android.app.AlertDialog.Builder(getContext(), R.style.TabletDialog)
                        .setTitle(getContext().getString(R.string.touch_ready, versionName))
                        .setMessage(changelog == null ? "" : createChangelog(changelog))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.install_update, (dialog, which) -> installReady(versionName))
                        .show();
            }
            return;
        }

        mSettingsPresenter.appendSingleButton(
                UiOptionItem.from(getContext().getString(R.string.install_update), optionItem -> {
                    GeneralData.instance(getContext()).setChangelog(changelog);
                    mUpdateChecker.installUpdate();
                }, false));
        mSettingsPresenter.appendStringsCategory(getContext().getString(R.string.update_changelog), createChangelogOptions(changelog));
        //mSettingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.show_again), optionItem -> {
        //    mUpdateChecker.enableUpdateCheck(optionItem.isSelected());
        //}, mUpdateChecker.isUpdateCheckEnabled()));

        //mSettingsPresenter.setOnFinish(getOnFinish());
        mSettingsPresenter.showDialog(String.format("%s %s", getContext().getString(R.string.app_name), versionName), AppUpdatePresenter::unhold);
    }

    private void pinUpdateSection(String versionName, List<String> changelog, String apkPath) {
        // Don't show update dialog if the player opened or the app is collapsed
        if (getContext() == null) {
            return;
        }

        BrowsePresenter.instance(getContext()).pinItem(getContext().getString(R.string.update_found), R.drawable.action_info, new ErrorFragmentData() {
            @Override
            public void onAction() {
                GeneralData.instance(getContext()).setChangelog(changelog);
                mUpdateChecker.installUpdate();
            }

            @Override
            public String getMessage() {
                return String.format("%s %s", getContext().getString(R.string.app_name), versionName) + " " +
                        getContext().getString(R.string.update_changelog) + ":\n" +
                        createChangelog(changelog);
            }

            @Override
            public String getActionText() {
                return getContext().getString(R.string.install_update);
            }
        });
    }

    private List<OptionItem> createChangelogOptions(List<String> changelog) {
        List<OptionItem> options = new ArrayList<>();

        for (String change : changelog) {
            options.add(UiOptionItem.from(change));
        }

        return options;
    }

    private String createChangelog(List<String> changelog) {
        StringBuilder builder = new StringBuilder();

        int maxLines = 30;
        int lineNum = 0;

        for (String change : changelog) {
            if (lineNum > maxLines) {
                break;
            }

            builder.append("- ");
            builder.append(change);
            builder.append("\n");

            lineNum++;
        }

        return builder.toString();
    }
}
