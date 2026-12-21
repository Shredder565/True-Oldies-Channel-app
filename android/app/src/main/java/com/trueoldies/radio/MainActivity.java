package com.trueoldies.radio;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;

import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

/**
 * Shows the radio face (assets/radio.html) in a WebView and connects it to the
 * native {@link PlaybackService}. The page calls window.Android.* to control
 * playback; player events (state, song title, recording) are pushed back into
 * the page via onEvent(...).
 */
public class MainActivity extends Activity {

    private WebView web;
    @Nullable private MediaController controller;
    @Nullable private ListenableFuture<MediaController> controllerFuture;
    private boolean pageLoaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        web = new WebView(this);
        web.setBackgroundColor(0xFF15110D);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/radio.html");

        // Android 13+ needs permission to show the playback notification.
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        SessionToken token = new SessionToken(this, new ComponentName(this, PlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                controller = controllerFuture.get();
                controller.addListener(new PlayerEvents());
            } catch (Exception ignored) {
                // service not reachable; UI still loads, power just won't start audio
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    protected void onStop() {
        if (controllerFuture != null) {
            MediaController.releaseFuture(controllerFuture);
            controllerFuture = null;
        }
        controller = null;
        super.onStop();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
    }

    // ---- JS -> native ----
    private final class Bridge {
        @JavascriptInterface
        public void power(boolean on) {
            runOnUiThread(() -> {
                if (controller == null) return;
                if (on) {
                    controller.prepare();
                    controller.play();
                } else {
                    controller.stop();
                }
            });
        }

        @JavascriptInterface
        public void setVolume(double v) {
            runOnUiThread(() -> {
                if (controller != null) controller.setVolume((float) Math.max(0, Math.min(1, v)));
            });
        }

        @JavascriptInterface
        public void record(boolean on) {
            runOnUiThread(() -> {
                if (controller == null) return;
                SessionCommand cmd = new SessionCommand(
                        on ? PlaybackService.CMD_REC_START : PlaybackService.CMD_REC_STOP, Bundle.EMPTY);
                ListenableFuture<SessionResult> f = controller.sendCustomCommand(cmd, Bundle.EMPTY);
                f.addListener(() -> {
                    try {
                        SessionResult r = f.get();
                        boolean recording = r.extras.getBoolean(PlaybackService.KEY_RECORDING);
                        String file = r.extras.getString(PlaybackService.KEY_FILE);
                        if (recording) {
                            pushEvent("{kind:'rec'}");
                        } else {
                            pushEvent("{kind:'saved',text:" + jsString(file != null ? file : "") + "}");
                        }
                    } catch (Exception ignored) { }
                }, ContextCompat.getMainExecutor(MainActivity.this));
            });
        }
    }

    // ---- native -> JS ----
    private final class PlayerEvents implements Player.Listener {
        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            if (isPlaying) pushEvent("{kind:'state',text:'playing'}");
        }

        @Override
        public void onPlaybackStateChanged(int state) {
            if (state == Player.STATE_BUFFERING) {
                pushEvent("{kind:'state',text:'connecting'}");
            } else if (state == Player.STATE_IDLE) {
                pushEvent("{kind:'state',text:'off'}");
            }
        }

        @Override
        public void onPlayerError(PlaybackException error) {
            pushEvent("{kind:'state',text:'error'}");
            pushEvent("{kind:'message',text:" + jsString("Connection failed — tap power to retry") + "}");
        }

        @Override
        public void onMediaMetadataChanged(MediaMetadata mediaMetadata) {
            CharSequence title = mediaMetadata.title;
            if (title == null) title = mediaMetadata.displayTitle;
            if (title != null) {
                String t = title.toString().trim();
                // ignore the placeholder we set on the media item itself
                if (!t.isEmpty() && !t.equals("True Oldies Channel")) {
                    pushEvent("{kind:'title',text:" + jsString(t) + "}");
                }
            }
        }
    }

    private void pushEvent(String json) {
        if (web == null) return;
        web.post(() -> {
            if (pageLoaded) {
                web.evaluateJavascript("window.onEvent && onEvent(" + json + ")", null);
            }
        });
    }

    /** Minimal JSON/JS string literal escaping. */
    private static String jsString(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append("\"").toString();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
