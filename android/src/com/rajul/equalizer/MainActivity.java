package com.rajul.equalizer;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

public class MainActivity extends Activity {

    private static final int REQ_RECORD_AUDIO = 1001;
    private static final int REQ_FILE_CHOOSER = 1002;
    private static final int REQ_POST_NOTIFICATIONS = 1003;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingPermissionRequest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EqController.get().load(this);

        webView = new WebView(this);
        setContentView(webView);
        EqBridge eqBridge = new EqBridge();
        webView.addJavascriptInterface(eqBridge, "AndroidEq");
        // Marker so the page hides the Download menu inside the APK (download via web link).
        webView.addJavascriptInterface(eqBridge, "AndroidBridge");

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectBridgeScript(view);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                // Grant audio capture (microphone) to our bundled page.
                // If the app-level RECORD_AUDIO permission is not held yet,
                // ask the user first and grant/deny when they answer.
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                == PackageManager.PERMISSION_GRANTED) {
                            request.grant(request.getResources());
                        } else {
                            pendingPermissionRequest = request;
                            requestPermissions(
                                    new String[]{Manifest.permission.RECORD_AUDIO},
                                    REQ_RECORD_AUDIO);
                        }
                    }
                });
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingPermissionRequest == request) {
                    pendingPermissionRequest = null;
                }
            }

            @Override
            public boolean onShowFileChooser(WebView view,
                                             ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("audio/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
                try {
                    startActivityForResult(
                            Intent.createChooser(intent, "Pilih file audio"),
                            REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl("file:///android_asset/index.html");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIFICATIONS) {
            refreshWebStatus();
        }
        if (requestCode == REQ_RECORD_AUDIO && pendingPermissionRequest != null) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                pendingPermissionRequest.grant(pendingPermissionRequest.getResources());
            } else {
                pendingPermissionRequest.deny();
            }
            pendingPermissionRequest = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                results = new Uri[]{data.getData()};
            }
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private void injectBridgeScript(WebView view) {
        try {
            InputStream in = getAssets().open("bridge.js");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            reader.close();
            view.evaluateJavascript(sb.toString(), null);
        } catch (Exception ignored) {
            // Panel is an enhancement; in-app EQ keeps working without it.
        }
    }

    private void refreshWebStatus() {
        if (webView != null) {
            webView.evaluateJavascript(
                    "window.__eqRefreshStatus && window.__eqRefreshStatus();", null);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_POST_NOTIFICATIONS);
        }
    }

    /** Bridge called from bridge.js in the bundled equalizer page. */
    public class EqBridge {

        @JavascriptInterface
        public void setSystemMode(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    EqController.get().setEnabled(MainActivity.this, on);
                    if (on) {
                        requestNotificationPermissionIfNeeded();
                        try {
                            EqService.start(MainActivity.this);
                        } catch (Throwable ignored) {
                            // Effects are applied even if FGS start is refused.
                        }
                    } else {
                        EqService.stop(MainActivity.this);
                    }
                    refreshWebStatus();
                }
            });
        }

        @JavascriptInterface
        public void applyState(String json) {
            try {
                JSONObject o = new JSONObject(json);
                JSONArray arr = o.optJSONArray("gains");
                float[] gains = new float[10];
                if (arr != null) {
                    for (int i = 0; i < gains.length && i < arr.length(); i++) {
                        gains[i] = (float) arr.optDouble(i, 0);
                    }
                }
                EqController.get().updateState(
                        MainActivity.this,
                        gains,
                        (float) o.optDouble("preamp", 0),
                        o.optBoolean("bass", false),
                        (float) o.optDouble("bassPct", 65),
                        (float) o.optDouble("clarity", 0),
                        (float) o.optDouble("reverb", 0),
                        o.optBoolean("power", true));
                if (EqController.get().isEnabled()) {
                    EqService.refresh(MainActivity.this);
                }
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public boolean isSystemMode() {
            return EqController.get().isEnabled();
        }

        @JavascriptInterface
        public String getStatus() {
            return EqController.get().statusJson(EqService.isRunning());
        }
    }
}
