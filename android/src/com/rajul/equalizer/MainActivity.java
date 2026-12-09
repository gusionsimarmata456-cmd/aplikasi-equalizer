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
import android.media.audiofx.Visualizer;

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
    private Visualizer systemVisualizer;
    private volatile String lastSpectrumJson = null;
    private volatile boolean systemSpectrumWanted = false;
    private long lastSpectrumPushAt = 0;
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
        if (requestCode == REQ_RECORD_AUDIO && systemSpectrumWanted) {
            boolean ok = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) {
                startSystemVisualizerInternal();
            } else {
                pushSystemError("izin perekaman audio ditolak");
            }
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
        stopSystemVisualizerInternal();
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


    // ---------- Suara Sistem: Visualizer output sistem (session 0) ----------
    private synchronized boolean startSystemVisualizerInternal() {
        if (systemVisualizer != null) return true;
        try {
            Visualizer v = new Visualizer(0);
            int[] range = Visualizer.getCaptureSizeRange();
            int size = Math.min(1024, range[1]);
            size = Math.max(range[0], size);
            v.setCaptureSize(size);
            int rate = Math.min(Visualizer.getMaxCaptureRate() / 2, 20000); // millihertz, maks 20 Hz
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override
                public void onWaveFormDataCapture(Visualizer visualizer, byte[] waveform, int samplingRate) {
                    // tidak dipakai; spektrum dari FFT
                }
                @Override
                public void onFftDataCapture(Visualizer visualizer, byte[] fft, int samplingRate) {
                    handleFft(fft);
                }
            }, rate, false, true);
            v.setEnabled(true);
            systemVisualizer = v;
            return true;
        } catch (Throwable t) {
            pushSystemError("Visualizer sistem tidak bisa dimulai di HP ini (" + t.getClass().getSimpleName() + ")");
            return false;
        }
    }

    private synchronized void stopSystemVisualizerInternal() {
        systemSpectrumWanted = false;
        if (systemVisualizer != null) {
            try { systemVisualizer.setEnabled(false); } catch (Throwable ignored) {}
            try { systemVisualizer.release(); } catch (Throwable ignored) {}
            systemVisualizer = null;
        }
        lastSpectrumJson = null;
    }

    private void handleFft(byte[] fft) {
        if (fft == null || fft.length < 4) return;
        int bins = fft.length / 2;
        StringBuilder sb = new StringBuilder(bins * 4);
        sb.append('[');
        for (int i = 0; i < bins; i++) {
            double mag;
            if (i == 0) {
                mag = Math.abs(fft[0]);
            } else if (i == bins - 1 && fft.length > 1) {
                mag = Math.abs(fft[1]);
            } else {
                double re = fft[2 * i];
                double im = fft[2 * i + 1];
                mag = Math.hypot(re, im);
            }
            // magnitudo byte Visualizer -> dB kira-kira -88..-22 (format halaman)
            double db = mag <= 0.5 ? -88.0 : Math.max(-88.0, Math.min(-22.0, -88.0 + 66.0 * (Math.log10(mag + 1) / Math.log10(182.0))));
            if (i > 0) sb.append(',');
            sb.append(Math.round(db));
        }
        sb.append(']');
        lastSpectrumJson = sb.toString();
        long now = System.currentTimeMillis();
        if (now - lastSpectrumPushAt >= 90) {
            lastSpectrumPushAt = now;
            final String json = lastSpectrumJson;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (webView != null) {
                        webView.evaluateJavascript(
                            "window.EqSystemBridge&&window.EqSystemBridge.onSpectrum(" + json + ");", null);
                    }
                }
            });
        }
    }

    private void pushSystemError(final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(
                        "window.EqSystemBridge&&window.EqSystemBridge.onError("
                        + JSONObject.quote(msg) + ");", null);
                }
            }
        });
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
        public boolean requestAudioPermission() {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) return true;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
                }
            });
            return false;
        }

        @JavascriptInterface
        public boolean startSystemVisualizer() {
            systemSpectrumWanted = true;
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                requestAudioPermission();
                return true; // mulai setelah izin diberikan
            }
            final boolean[] result = new boolean[1];
            // Visualizer aman dibuat dari thread mana pun; langsung saja
            result[0] = startSystemVisualizerInternal();
            return result[0];
        }

        @JavascriptInterface
        public void stopSystemVisualizer() {
            stopSystemVisualizerInternal();
        }

        @JavascriptInterface
        public String getSystemSpectrum() {
            return lastSpectrumJson;
        }

        @JavascriptInterface
        public String getStatus() {
            return EqController.get().statusJson(EqService.isRunning());
        }
    }
}
