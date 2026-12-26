package com.liskovsoft.smartyoutubetv2.tv.ui.signin;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.List;

/** Keep the device-code request alive while the user is in the browser. */
public final class TouchSignInFragment extends Fragment implements SignInView {
    private SignInPresenter presenter;

    @Override public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle state) {
        return inflater.inflate(R.layout.touch_signin, container, false);
    }

    @Override public void onViewCreated(View root, Bundle state) {
        View panel = root.findViewById(R.id.login_panel);
        int limit = Math.round(440 * getResources().getDisplayMetrics().density);
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int width = Math.min(limit, v.getWidth()
                    - ((View) panel.getParent()).getPaddingLeft() * 2);
            if (width > 0 && panel.getLayoutParams().width != width) {
                panel.getLayoutParams().width = width;
                panel.post(panel::requestLayout);
            }
        });
        presenter = SignInPresenter.instance(requireContext());
        presenter.setView(this);
        root.findViewById(R.id.login_cancel).setOnClickListener(v -> close());
        root.findViewById(R.id.login_retry).setOnClickListener(v -> requestCode());
        requestCode();
    }

    private void requestCode() {
        View root = requireView();
        root.findViewById(R.id.login_open).setVisibility(View.GONE);
        root.findViewById(R.id.login_manual).setVisibility(View.GONE);
        root.findViewById(R.id.login_code_panel).setVisibility(View.GONE);
        root.findViewById(R.id.login_status).setVisibility(View.GONE);
        root.findViewById(R.id.login_retry).setVisibility(View.GONE);
        root.findViewById(R.id.login_loading).setVisibility(View.VISIBLE);
        ((TextView) root.findViewById(R.id.login_intro)).setText(R.string.touch_login_intro);
        presenter.onViewInitialized();
    }

    @Override public void showCode(String code, String url) {
        showCode(code, url, null);
    }

    @Override public void showCode(String code, String url, String fullUrl) {
        View root = getView();
        if (root == null) return;
        root.findViewById(R.id.login_loading).setVisibility(View.GONE);
        root.findViewById(R.id.login_retry).setVisibility(View.VISIBLE);
        Uri link = Uri.parse(fullUrl != null ? fullUrl : url != null ? url : "");
        String host = link.getHost();
        if (TextUtils.isEmpty(code) || TextUtils.isEmpty(url) || !"https".equals(link.getScheme())
                || host == null || !(host.equals("youtube.com") || host.equals("www.youtube.com")
                || host.equals("google.com") || host.equals("www.google.com") || host.equals("accounts.google.com"))) {
            root.findViewById(R.id.login_open).setVisibility(View.GONE);
            root.findViewById(R.id.login_manual).setVisibility(View.GONE);
            root.findViewById(R.id.login_code_panel).setVisibility(View.GONE);
            root.findViewById(R.id.login_status).setVisibility(View.GONE);
            ((TextView) root.findViewById(R.id.login_intro)).setText(R.string.touch_login_error);
            return;
        }

        TextView open = root.findViewById(R.id.login_open);
        open.setVisibility(View.VISIBLE);
        open.setText(fullUrl == null ? R.string.touch_login_google : R.string.touch_login_open);
        TextView manual = root.findViewById(R.id.login_manual);
        manual.setVisibility(View.VISIBLE);
        manual.setText(getString(R.string.touch_login_manual, url));
        root.findViewById(R.id.login_code_panel).setVisibility(View.VISIBLE);
        ((TextView) root.findViewById(R.id.login_code)).setText(code);
        TextView copy = root.findViewById(R.id.login_copy);
        copy.setText(R.string.touch_login_copy);
        copy.setOnClickListener(v -> {
            ClipData clip = ClipData.newPlainText("SmartTube", code);
            if (Build.VERSION.SDK_INT >= 24) {
                PersistableBundle extras = new PersistableBundle();
                extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(extras);
            }
            ((ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(clip);
            copy.setText(R.string.touch_login_copied);
        });
        open.setOnClickListener(v -> {
            TextView status = root.findViewById(R.id.login_status);
            status.setVisibility(View.VISIBLE);
            status.setText(openBrowser(link) ? getString(R.string.touch_login_waiting)
                    : getString(R.string.touch_login_browser, url));
        });
    }

    private boolean openBrowser(Uri link) {
        // Resolve a generic HTTPS link first. SmartTube itself handles YouTube deep links.
        PackageManager manager = requireContext().getPackageManager();
        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")).addCategory(Intent.CATEGORY_BROWSABLE);
        ResolveInfo preferred = manager.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY);
        List<Intent> browsers = new ArrayList<>();
        for (ResolveInfo info : manager.queryIntentActivities(web, PackageManager.MATCH_DEFAULT_ONLY)) {
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(requireContext().getPackageName())) continue;
            Intent intent = new Intent(web).setData(link).setPackage(pkg);
            if (preferred != null && preferred.activityInfo != null && pkg.equals(preferred.activityInfo.packageName)) {
                browsers.clear();
                browsers.add(intent);
                break;
            }
            browsers.add(intent);
        }
        if (browsers.isEmpty()) return false;
        Intent launch = browsers.remove(0);
        if (!browsers.isEmpty()) launch = Intent.createChooser(launch, null)
                .putExtra(Intent.EXTRA_INITIAL_INTENTS, browsers.toArray(new Intent[0]));
        try {
            startActivity(launch);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    @Override public void close() {
        if (getActivity() != null) getActivity().finish();
    }

    @Override public void onDestroyView() {
        presenter.onViewDestroyed();
        super.onDestroyView();
    }
}
