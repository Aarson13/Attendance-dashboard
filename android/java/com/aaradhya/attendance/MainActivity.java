package com.aaradhya.attendance;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;

/**
 * The whole Android app: a WebView around the deployed dashboard.
 *
 * The dashboard keeps the semester in its own database, which lives on the site it is served from,
 * so the app cannot carry a copy of the pages - it opens the address you give it and then behaves
 * exactly like the site does in a browser. On the first run it asks for that address; the same
 * screen comes back when the address stops answering.
 *
 * Three things a browser page cannot do on its own are wired here:
 *   1. the file picker the timetable OCR tab opens ("choose a timetable photo"),
 *   2. the blob downloads the Settings tab produces ("Export everything"), saved to Downloads,
 *   3. the Back button.
 */
public class MainActivity extends Activity {

    private static final int REQ_PICK_IMAGE = 1001;
    private static final String PREFS = "attendance";
    private static final String KEY_SITE = "site";

    private WebView web;
    private View setupView;
    private EditText addressField;
    private ValueCallback<Uri[]> pendingImages;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0F1216);

        web = new WebView(this);
        web.setBackgroundColor(0xFF0F1216);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        configure();

        setupView = buildSetup();
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(setupView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        String site = prefs.getString(KEY_SITE, "").trim();
        if (site.isEmpty()) showSetup();
        else loadSite(site, false);
    }

    /* ---------- the address screen ---------- */

    private View buildSetup() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(24);
        column.setPadding(pad, pad, pad, pad);
        column.setBackgroundColor(0xFF0F1216);

        TextView title = new TextView(this);
        title.setText("Attendance dashboard");
        title.setTextColor(0xFFE8EDF3);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);

        TextView hint = new TextView(this);
        hint.setText("Enter the address of your deployed dashboard, the same one you open on a laptop.\n\n"
                + "For example:\nhttps://your-project.pages.dev\n\n"
                + "The app opens that page and saves to the same database, so the phone and the laptop share one semester.");
        hint.setTextColor(0xFF9BA6B4);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hint.setPadding(0, dp(12), 0, dp(20));

        addressField = new EditText(this);
        addressField.setHint("https://your-project.pages.dev");
        addressField.setHintTextColor(0xFF5E6A78);
        addressField.setTextColor(0xFFE8EDF3);
        addressField.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        addressField.setSingleLine(true);
        addressField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        addressField.setBackgroundColor(0xFF171B21);
        addressField.setPadding(dp(14), dp(14), dp(14), dp(14));

        Button open = new Button(this);
        open.setText("Open dashboard");
        open.setAllCaps(false);
        open.setOnClickListener(v -> {
            String value = normalise(addressField.getText().toString());
            if (value.isEmpty()) {
                Toast.makeText(this, "Type the address first, for example https://your-project.pages.dev", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString(KEY_SITE, value).apply();
            loadSite(value, true);
        });

        TextView note = new TextView(this);
        note.setText("Your address is kept on this phone only. The site must already be deployed, and the phone needs internet.");
        note.setTextColor(0xFF6F7B89);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setPadding(0, dp(18), 0, 0);

        LinearLayout.LayoutParams full = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        column.addView(title, full);
        column.addView(hint, full);
        column.addView(addressField, full);
        column.addView(open, full);
        column.addView(note, full);

        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(0xFF0F1216);
        scroller.addView(column, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        return scroller;
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private void showSetup() {
        addressField.setText(prefs.getString(KEY_SITE, ""));
        setupView.setVisibility(View.VISIBLE);
        web.setVisibility(View.GONE);
    }

    private void loadSite(String address, boolean announce) {
        setupView.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        web.loadUrl(address);
        if (announce) Toast.makeText(this, "Opening " + address, Toast.LENGTH_SHORT).show();
    }

    /** Accepts "example.com", "example.com/app.html" and full addresses; a bare host gets app.html. */
    private static String normalise(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        if (!value.matches("(?i)^https?://.*")) value = "https://" + value;
        Uri uri = Uri.parse(value);
        String path = uri.getPath();
        if (path == null || path.isEmpty() || path.equals("/")) {
            value = value.endsWith("/") ? value + "app.html" : value + "/app.html";
        }
        return value;
    }

    /* ---------- the WebView ---------- */

    @SuppressWarnings("SetJavaScriptEnabled")
    private void configure() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setTextZoom(100);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        web.addJavascriptInterface(new Downloads(), "AndroidApp");

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (pendingImages != null) pendingImages.onReceiveValue(null);
                pendingImages = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                try {
                    startActivityForResult(Intent.createChooser(pick, "Choose a timetable image"), REQ_PICK_IMAGE);
                    return true;
                } catch (Exception e) {
                    pendingImages = null;
                    return false;
                }
            }
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String url = uri.toString();
                String site = prefs.getString(KEY_SITE, "");
                // Staying inside the dashboard, and inside the sites it links to for its own assets.
                if (url.startsWith(site) || url.startsWith("file:///android_asset/")) return false;
                // Anything else is a real website: hand it to the phone's browser.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request == null || !request.isForMainFrame()) return;
                String failing = request.getUrl() == null ? "" : request.getUrl().toString();
                if (failing.startsWith("file:///android_asset/")) return;
                Toast.makeText(MainActivity.this,
                        "Could not open the dashboard. Check the address and that the phone has internet.",
                        Toast.LENGTH_LONG).show();
                showSetup();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                // Remember the name of a download the moment the page clicks its anchor, because the
                // DownloadListener below only receives the blob: URL.
                view.evaluateJavascript(
                        "(function(){if(window.__apkDownloadHook)return;window.__apkDownloadHook=true;"
                        + "document.addEventListener('click',function(e){"
                        + "var a=e.target&&e.target.closest?e.target.closest('a[download]'):null;"
                        + "if(a)window.__apkDownload={url:a.href,name:a.download||'download'};},true);})();",
                        null);
            }
        });

        // "Export everything (JSON)" and the CSV samples are blob: downloads in the page. The page has
        // the bytes, so the bytes are read there and handed to Java as a data: URL.
        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            if (url == null) return;
            if (url.startsWith("blob:")) {
                String js = "(function(){var d=window.__apkDownload;var x=new XMLHttpRequest();"
                        + "x.open('GET'," + quote(url) + ",true);x.responseType='blob';"
                        + "x.onload=function(){var r=new FileReader();r.onloadend=function(){"
                        + "AndroidApp.saveFile(d&&d.name?d.name:'attendance-export',r.result);};"
                        + "r.readAsDataURL(x.response);};x.send();})();";
                web.evaluateJavascript(js, null);
                return;
            }
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                Toast.makeText(this, "Could not open that link.", Toast.LENGTH_LONG).show();
            }
        });
    }

    /** JSON string literal for a URL handed back into the page. */
    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_PICK_IMAGE) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[] { data.getData() };
            }
            if (pendingImages != null) {
                pendingImages.onReceiveValue(result);
                pendingImages = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onBackPressed() {
        if (setupView != null && setupView.getVisibility() == View.VISIBLE) {
            super.onBackPressed();
            return;
        }
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        web.restoreState(state);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("AndroidApp");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Saves an exported file (JSON / CSV) into the phone's Downloads folder. */
    private final class Downloads {

        @JavascriptInterface
        public void saveFile(String name, String dataUrl) {
            if (dataUrl == null) return;
            try {
                int comma = dataUrl.indexOf(',');
                if (comma < 0) throw new IllegalArgumentException("not a data URL");
                String head = dataUrl.substring(0, comma);
                String body = dataUrl.substring(comma + 1);
                byte[] bytes = head.contains(";base64")
                        ? Base64.decode(body, Base64.DEFAULT)
                        : body.getBytes("UTF-8");

                String mime = "application/octet-stream";
                if (head.startsWith("data:")) {
                    int semi = head.indexOf(';');
                    String declared = head.substring(5, semi > 5 ? semi : head.length());
                    if (!declared.isEmpty()) mime = declared;
                }

                String safe = name == null || name.trim().isEmpty() ? "attendance-export" : name.trim();
                safe = safe.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");

                ContentValues row = new ContentValues();
                row.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                row.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                row.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

                Uri target = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, row);
                if (target == null) throw new IllegalStateException("Downloads folder is not writable");
                try (OutputStream out = getContentResolver().openOutputStream(target)) {
                    if (out == null) throw new IllegalStateException("no output stream");
                    out.write(bytes);
                }
                toast("Saved to Downloads: " + safe);
            } catch (Exception e) {
                toast("Could not save the file: " + e.getMessage());
            }
        }
    }

    private void toast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }
}
