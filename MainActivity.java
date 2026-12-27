package com.chorus.app;

import android.app.Activity;
import android.content.Intent;
import android.webkit.JavascriptInterface;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class MainActivity extends Activity {

    private static MainActivity current;
    private WebView web;
    private boolean serviceStarted;

    static void command(String name, long ms) {
        MainActivity a = current;
        if (a == null) return;
        a.runOnUiThread(() -> a.web.evaluateJavascript(
                "window.chorusCmd && chorusCmd('" + name + "'," + ms + ")", null));
    }

    private class Bridge {
        @JavascriptInterface
        public void update(String title, String artist, String cover,
                           boolean playing, double duration, double position) {
            runOnUiThread(() -> {
                if (!serviceStarted && !playing) return;
                Intent intent = new Intent(MainActivity.this, PlayerService.class)
                        .putExtra("title", title).putExtra("artist", artist)
                        .putExtra("cover", cover).putExtra("playing", playing)
                        .putExtra("duration", (long) duration)
                        .putExtra("position", (long) position);
                if (serviceStarted) startService(intent);
                else startForegroundService(intent);
                serviceStarted = true;
            });
        }
    }

    @Override
    protected void onDestroy() {
        stopService(new Intent(this, PlayerService.class));
        current = null;
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);
        current = this;
        web.addJavascriptInterface(new Bridge(), "ChorusNative");

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());

        // chorus.html лежит в app/src/main/assets
        web.loadDataWithBaseURL("https://chorus-4f32d.firebaseapp.com/",
                readAsset("chorus.html"), "text/html", "UTF-8", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ApkCleaner.run(this);
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } catch (IOException e) {
            return "Не найден файл " + name;
        }
    }
}
