package edu.nvu.metallauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

/**
 * Independent, offline welcome launcher. It does not modify or copy the original
 * Smart Tools co. Metal Detector application.
 */
public class MainActivity extends Activity {
    private static final String TARGET_PACKAGE = "kr.sira.metal";
    private static final String START_URL = "https://nvu-launcher.invalid/start";
    private static final String STORE_URL = "https://play.google.com/store/apps/details?id=" + TARGET_PACKAGE;
    private static final String STORE_MARKET = "market://details?id=" + TARGET_PACKAGE;
    private WebView webView;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#F8FAFD"));
        getWindow().setStatusBarColor(Color.parseColor("#F8FAFD"));
        getWindow().setNavigationBarColor(Color.parseColor("#F8FAFD"));
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#F8FAFD"));
        webView.getSettings().setJavaScriptEnabled(false);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.getSettings().setBlockNetworkLoads(true);
        webView.getSettings().setBuiltInZoomControls(false);
        webView.getSettings().setDisplayZoomControls(false);
        // Only our locally bundled page is displayed. No JS bridge or image uploads.
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (!req.isForMainFrame()) return true;
                return handleLink(req.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleLink(url);
            }
        });
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) root.requestApplyInsets();
        webView.loadUrl("file:///android_asset/index.html");
    }

    private boolean handleLink(String url) {
        if (START_URL.equals(url)) { launchDetector(); return true; }
        if (STORE_URL.equals(url)) { openStore(); return true; }
        return true; // Block all other navigation.
    }

    private void launchDetector() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(TARGET_PACKAGE);
        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (ActivityNotFoundException | SecurityException ex) {
                Toast.makeText(this, "Unable to open Metal Detector.", Toast.LENGTH_SHORT).show();
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Metal Detector unavailable")
                .setMessage("Install or enable the original Metal Detector app by Smart Tools co. from Google Play, then return here and press Start.")
                .setPositiveButton("Google Play", (dialog, which) -> openStore())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openStore() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(STORE_MARKET)));
        } catch (ActivityNotFoundException | SecurityException first) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(STORE_URL)));
            } catch (ActivityNotFoundException | SecurityException second) {
                Toast.makeText(this, "No app can open Google Play.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
