package br.lek.jornada;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Jornada: o app web rodando offline, com ponte para notificações e widget. */
public class MainActivity extends Activity {
    private WebView web;
    private boolean loaded = false;
    private String pending = null;

    /** Ponte chamada pelo app web (window.Native). */
    public class Bridge {
        @JavascriptInterface
        public void sync(String json) {
            Jornada.prefs(MainActivity.this).edit().putString("state", json).apply();
            Jornada.refresh(getApplicationContext());
        }

        @JavascriptInterface
        public boolean canNotify() { return Jornada.canNotify(MainActivity.this); }

        @JavascriptInterface
        public void askNotify() {
            runOnUiThread(new Runnable() {
                @Override public void run() { requestNotify(true); }
            });
        }
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        int noite = Color.parseColor("#0d0d0b");
        Window w = getWindow();
        w.setStatusBarColor(noite);
        w.setNavigationBarColor(noite);

        web = new WebView(this);
        web.setBackgroundColor(noite);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUserAgentString(s.getUserAgentString() + " JornadaApk/2");
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("file".equals(u.getScheme())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                loaded = true;
                deliver();
            }
        });
        setContentView(web);
        pending = actionOf(getIntent());
        if (saved != null) web.restoreState(saved);
        else web.loadUrl("file:///android_asset/index.html");
        requestNotify(false);
    }

    void requestNotify(boolean force) {
        if (Build.VERSION.SDK_INT < 33 || Jornada.canNotify(this)) return;
        if (!force && Jornada.prefs(this).getBoolean("asked", false)) return;
        Jornada.prefs(this).edit().putBoolean("asked", true).apply();
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        Jornada.refresh(getApplicationContext());
    }

    static String actionOf(Intent i) {
        if (i == null || i.getAction() == null || !i.getAction().startsWith("act:")) return null;
        String a = i.getAction().substring(4);
        return a.matches("[a-z:]{1,20}") ? a : null;
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        pending = actionOf(i);
        deliver();
    }

    void deliver() {
        if (!loaded || pending == null) return;
        String a = pending;
        pending = null;
        if ("open".equals(a)) return;
        web.evaluateJavascript("window.nativeAction&&window.nativeAction('" + a + "')", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        // Voltar fecha a janela aberta; sem janela, sai do app.
        web.evaluateJavascript(
            "(function(){var m=document.getElementById('modal');if(m&&m.classList.contains('on')){m.classList.remove('on');return '1'}return '0'})()",
            new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String v) {
                    if (v == null || !v.contains("1")) finish();
                }
            });
    }
}
