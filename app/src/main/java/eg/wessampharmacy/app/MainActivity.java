package eg.wessampharmacy.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wv = new WebView(this);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setAllowFileAccessFromFileURLs(true);
        wv.addJavascriptInterface(new NativeHttp(), "NativeHttp");
        wv.addJavascriptInterface(new NativeStore(), "NativeStore");
        wv.addJavascriptInterface(new NativeReminders(), "NativeReminders");
        ReminderUtil.ensureChannel(this);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 71);
                }
            } catch (Throwable ignored) {}
        }
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                // Renderer died (OOM/GPU) - do NOT let the system kill the app; rebuild the WebView instead.
                try { view.destroy(); } catch (Exception ignored) {}
                if (renderCrashCount >= 3) {
                    showCrashFallback();
                    return true;
                }
                renderCrashCount++;
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                    public void run() { try { recreate(); } catch (Exception ignored) {} }
                }, 800);
                return true;
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url == null) return false;
                if (url.startsWith("file:")) return false;
                if (url.startsWith("tel:")) {
                    try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse(url))); }
                    catch (Exception e) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {} }
                    return true;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {}
                return true;
            }
        });
        wv.loadUrl("file:///android_asset/www/index.html");
        setContentView(wv);
    }

    private android.webkit.WebView wv;
    private static int renderCrashCount = 0;

    private void showCrashFallback() {
        try {
            android.widget.LinearLayout lay = new android.widget.LinearLayout(this);
            lay.setOrientation(android.widget.LinearLayout.VERTICAL);
            lay.setGravity(android.view.Gravity.CENTER);
            lay.setPadding(48, 48, 48, 48);
            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText("حصلت مشكلة في عرض الصفحة");
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setTextSize(17);
            lay.addView(tv);
            android.widget.Button retry = new android.widget.Button(this);
            retry.setText("إعادة المحاولة");
            retry.setOnClickListener(new android.view.View.OnClickListener() {
                public void onClick(android.view.View v) { renderCrashCount = 0; recreate(); }
            });
            lay.addView(retry);
            android.widget.Button fresh = new android.widget.Button(this);
            fresh.setText("تسجيل دخول من جديد");
            fresh.setOnClickListener(new android.view.View.OnClickListener() {
                public void onClick(android.view.View v) {
                    try {
                        android.webkit.WebStorage.getInstance().deleteAllData();
                        getSharedPreferences("wa_store", MODE_PRIVATE).edit().clear().apply();
                    } catch (Exception ignored) {}
                    renderCrashCount = 0;
                    recreate();
                }
            });
            lay.addView(fresh);
            setContentView(lay);
        } catch (Exception ignored) {}
    }

    @Override
    public void onBackPressed() {
        if (wv != null && wv.canGoBack()) wv.goBack();
        else super.onBackPressed();
    }

    public class NativeReminders {
        @android.webkit.JavascriptInterface
        public void sync(String json) {
            try {
                org.json.JSONArray arr = new org.json.JSONArray(json);
                org.json.JSONObject specs = new org.json.JSONObject();
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.getJSONObject(i);
                    specs.put(o.getString("id"), o);
                }
                ReminderUtil.saveSpecs(MainActivity.this, specs);
                ReminderUtil.scheduleAll(MainActivity.this);
            } catch (Throwable ignored) {}
        }
        @android.webkit.JavascriptInterface
        public void cancelAll() {
            try {
                org.json.JSONObject old = ReminderUtil.readSpecs(MainActivity.this);
                java.util.Iterator<String> it = old.keys();
                while (it.hasNext()) ReminderUtil.cancelOne(MainActivity.this, it.next());
                ReminderUtil.prefs(MainActivity.this).edit().remove(ReminderUtil.KEY).apply();
            } catch (Throwable ignored) {}
        }
    }

    public class NativeStore {
        @android.webkit.JavascriptInterface
        public void save(String k, String v) {
            getSharedPreferences("wa_store", MODE_PRIVATE).edit().putString(k, v).apply();
        }
        @android.webkit.JavascriptInterface
        public String get(String k) {
            return getSharedPreferences("wa_store", MODE_PRIVATE).getString(k, null);
        }
        @android.webkit.JavascriptInterface
        public void clear() {
            getSharedPreferences("wa_store", MODE_PRIVATE).edit().clear().apply();
        }
    }

    public class NativeHttp {
        @android.webkit.JavascriptInterface
        public void request(final int id, final String method, final String url, final String body, final int timeoutMs) {
            new Thread(new Runnable() { public void run() {
                String result;
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(timeoutMs);
                    c.setReadTimeout(timeoutMs);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestMethod(method);
                    c.setRequestProperty("Accept", "*/*");
                    if (body != null) {
                        c.setDoOutput(true);
                        c.setRequestProperty("Content-Type", "text/plain;charset=UTF-8");
                        java.io.OutputStream os = c.getOutputStream();
                        os.write(body.getBytes("UTF-8"));
                        os.close();
                    }
                    int code = c.getResponseCode();
                    java.io.InputStream is = (code >= 200 && code < 400) ? c.getInputStream() : c.getErrorStream();
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                    result = code + "\n" + new String(bos.toByteArray(), "UTF-8");
                } catch (Exception e) {
                    result = "-1\n" + e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage());
                }
                final String r = result;
                wv.post(new Runnable() { public void run() {
                    try {
                        wv.evaluateJavascript("window.NativeHttp_cb&&window.NativeHttp_cb(" + id + "," + org.json.JSONObject.quote(r) + ")", null);
                    } catch (Throwable t) {
                        // Payload too large for Binder IPC or view already gone - never crash the app.
                    }
                }});
            }}).start();
        }
    }
}
