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
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                // Renderer died (OOM/GPU) - do NOT let the system kill the app; rebuild the WebView instead.
                try { view.destroy(); } catch (Exception ignored) {}
                if (renderCrashCount >= 3) {
                    // Repeated renderer deaths - stop the rebuild loop, show a plain message.
                    android.widget.TextView tv = new android.widget.TextView(MainActivity.this);
                    tv.setText("حصلت مشكلة في عرض الصفحة.\nاقفل التطبيق وافتحه تاني.");
                    tv.setGravity(android.view.Gravity.CENTER);
                    tv.setTextSize(16);
                    tv.setPadding(48, 48, 48, 48);
                try { setContentView(tv); } catch (Exception ignored) {}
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
                if (url != null && url.startsWith("file:")) return false;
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
