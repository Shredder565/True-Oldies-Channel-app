package com.trueoldies.radio;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;

/**
 * A single full-screen WebView that loads the retro radio face (assets/radio.html)
 * and plays the station's live stream through the page's own HTML5 audio player.
 * There is no native audio code in this version; the look and the controls come
 * straight from the desktop app's UI.
 */
public class MainActivity extends Activity {

    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        web = new WebView(this);
        web.setBackgroundColor(0xFF15110D); // match the cabinet's dark backdrop

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        // Let the page start playback itself when the power knob is tapped.
        s.setMediaPlaybackRequiresUserGesture(false);

        // A chrome client is enough for HTML5 media to behave normally in a WebView.
        web.setWebChromeClient(new WebChromeClient());

        setContentView(web);
        web.loadUrl("file:///android_asset/radio.html");
    }

    /** Back button steps through WebView history, then leaves the app. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank"); // stop the stream
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
