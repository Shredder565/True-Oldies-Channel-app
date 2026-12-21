package com.trueoldies.radio;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionCommands;
import androidx.media3.session.SessionResult;

import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

/**
 * Background audio for the radio. An ExoPlayer plays the station's live stream,
 * Media3 draws the media notification and keeps playback alive when the app is
 * backgrounded, and ICY (SHOUTcast/Icecast) metadata flows out as the player's
 * MediaMetadata so controllers can show the current song.
 *
 * Recording is driven by custom session commands from the activity; it runs on
 * its own connection in {@link Recorder} so the saved file is clean MP3.
 */
public class PlaybackService extends MediaSessionService {

    public static final String STREAM = "https://ais-edge89-dal02.cdnstream.com/b92108_128mp3";

    public static final String CMD_REC_START = "com.trueoldies.radio.REC_START";
    public static final String CMD_REC_STOP = "com.trueoldies.radio.REC_STOP";
    public static final String CMD_REC_STATE = "com.trueoldies.radio.REC_STATE";
    public static final String KEY_RECORDING = "recording";
    public static final String KEY_FILE = "file";

    private MediaSession mediaSession;
    private final Recorder recorder = new Recorder();

    @Override
    public void onCreate() {
        super.onCreate();

        ExoPlayer player = new ExoPlayer.Builder(this)
                .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus= */ true)
                .setHandleAudioBecomingNoisy(true)
                .build();

        MediaItem item = new MediaItem.Builder()
                .setUri(STREAM)
                .setMediaMetadata(new MediaMetadata.Builder()
                        .setStation("True Oldies Channel")
                        .setTitle("True Oldies Channel")
                        .build())
                .build();
        player.setMediaItem(item);
        // Not prepared/played here — the activity prepares and plays on "power on".

        mediaSession = new MediaSession.Builder(this, player)
                .setCallback(new Callback())
                .build();
    }

    private final class Callback implements MediaSession.Callback {
        @Override
        public MediaSession.ConnectionResult onConnect(MediaSession session,
                                                       MediaSession.ControllerInfo controller) {
            SessionCommands commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(new SessionCommand(CMD_REC_START, Bundle.EMPTY))
                    .add(new SessionCommand(CMD_REC_STOP, Bundle.EMPTY))
                    .add(new SessionCommand(CMD_REC_STATE, Bundle.EMPTY))
                    .build();
            return new MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build();
        }

        @Override
        public ListenableFuture<SessionResult> onCustomCommand(MediaSession session,
                                                               MediaSession.ControllerInfo controller,
                                                               SessionCommand customCommand,
                                                               Bundle args) {
            Bundle result = new Bundle();
            switch (customCommand.customAction) {
                case CMD_REC_START:
                    recorder.start(getApplicationContext());
                    break;
                case CMD_REC_STOP:
                    String saved = recorder.stop();
                    if (saved != null) result.putString(KEY_FILE, saved);
                    break;
                case CMD_REC_STATE:
                default:
                    break;
            }
            result.putBoolean(KEY_RECORDING, recorder.isActive());
            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS, result));
        }
    }

    @Nullable
    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onTaskRemoved(@Nullable Intent rootIntent) {
        // If the user swipes the app away and nothing is playing, stop the service.
        if (mediaSession != null && !mediaSession.getPlayer().getPlayWhenReady()) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        recorder.stop();
        if (mediaSession != null) {
            mediaSession.getPlayer().release();
            mediaSession.release();
            mediaSession = null;
        }
        super.onDestroy();
    }
}
