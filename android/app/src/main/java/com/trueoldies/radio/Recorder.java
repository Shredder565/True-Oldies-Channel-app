package com.trueoldies.radio;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Records the live stream to an MP3 file by opening its own connection and
 * copying the bytes. Files land in Music/True Oldies Channel (via MediaStore on
 * Android 10+, or the public Music folder below that). No "Icy-MetaData" header
 * is sent, so the server streams clean MP3 with no metadata interleaving.
 */
final class Recorder {

    private volatile boolean running;
    private Thread thread;
    private volatile String lastPath;

    synchronized void start(Context ctx) {
        if (running) return;
        running = true;
        lastPath = null;
        final Context app = ctx.getApplicationContext();
        thread = new Thread(() -> record(app), "stream-recorder");
        thread.start();
    }

    /** Stops recording and returns the saved file's display path, or null. */
    synchronized String stop() {
        if (!running) return lastPath;
        running = false;
        try {
            if (thread != null) thread.join(5000);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        thread = null;
        return lastPath;
    }

    boolean isActive() {
        return running;
    }

    private void record(Context ctx) {
        String name = "True Oldies "
                + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(new Date())
                + ".mp3";

        OutputStream out = null;
        InputStream in = null;
        HttpURLConnection conn = null;
        Uri pendingUri = null;

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
                values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");
                values.put(MediaStore.Audio.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_MUSIC + "/True Oldies Channel");
                values.put(MediaStore.Audio.Media.IS_PENDING, 1);
                pendingUri = ctx.getContentResolver()
                        .insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
                if (pendingUri != null) {
                    out = ctx.getContentResolver().openOutputStream(pendingUri);
                    lastPath = "Music/True Oldies Channel/" + name;
                }
            } else {
                File dir = new File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        "True Oldies Channel");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File file = new File(dir, name);
                out = new FileOutputStream(file);
                lastPath = file.getAbsolutePath();
            }

            if (out == null) {
                running = false;
                return;
            }

            conn = (HttpURLConnection) new URL(PlaybackService.STREAM).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            in = conn.getInputStream();

            byte[] buffer = new byte[16384];
            int n;
            while (running && (n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            out.flush();
        } catch (Exception ignored) {
            // best-effort recording; a dropped connection just ends the file
        } finally {
            closeQuietly(in);
            if (conn != null) {
                try { conn.disconnect(); } catch (Exception ignored) { }
            }
            closeQuietly(out);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pendingUri != null) {
                try {
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.Audio.Media.IS_PENDING, 0);
                    ctx.getContentResolver().update(pendingUri, done, null, null);
                } catch (Exception ignored) { }
            }
            running = false;
        }
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try { c.close(); } catch (Exception ignored) { }
        }
    }
}
