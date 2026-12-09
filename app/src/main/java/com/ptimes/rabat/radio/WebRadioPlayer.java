package com.ptimes.rabat.radio;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.SimpleBasePlayer;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Plays the radio through SNRT's own web player: an off-screen WebView loads the
 * official live page (RadioStation.PAGE), and its player streams the station as it does
 * in a browser. This class turns that page into a Media3 player, so the media session,
 * the notification and Android Auto can start and stop it.
 *
 * Live radio has nothing to resume, so pausing closes the page (no data used while
 * paused) and playing opens it again. The player stops when headphones are unplugged.
 *
 * Audio focus is left to the WebView: its media player takes focus itself when the
 * stream starts, pauses for calls and resumes after them, and lowers the volume under
 * navigation prompts. A focus request of our own would only be taken away by that
 * player a moment later, which used to stop the radio. When the page's player pauses
 * without us asking, this class works out whether another app took over (then it
 * stops), a call is on (then it waits), or the page stopped by itself (then it plays
 * again).
 */
@OptIn(markerClass = UnstableApi.class)
public final class WebRadioPlayer extends SimpleBasePlayer {

    /** Hosts the page needs to play: SNRT's site and its streaming provider. */
    private static final String[] ALLOWED_HOSTS = {
            "snrtlive.ma", "snrt.ma", "easybroadcast.io", "easybroadcast.fr",
            "cdn.jsdelivr.net", "cdnjs.cloudflare.com"};

    /** Retries after an error or a stall before giving up and showing an error. */
    private static final int MAX_ATTEMPTS = 5;
    /** How long the page may take to start playing, or stay stuck buffering. */
    private static final long START_TIMEOUT_MS = 45_000;
    private static final long STALL_TIMEOUT_MS = 30_000;
    /** How long after an unexpected pause to look at what caused it. */
    private static final long PAUSE_CHECK_MS = 1_500;
    /** How long a pause with no other sound may last before the radio plays again. */
    private static final long PAUSE_RESUME_MS = 10_000;

    /**
     * Run in the page once loaded: finds the player's media element, follows its events
     * and starts it. The page builds its player after loading, so it waits up to 30 s.
     */
    private static final String HOOK_JS = "(function(){"
            + "if(window.__prayerRadio)return;window.__prayerRadio=1;"
            + "var tries=0;"
            + "function hook(){"
            + " var m=document.querySelector('video,audio');"
            + " if(!m){if(++tries<60)setTimeout(hook,500);else PrayerRadio.state('missing');return;}"
            + " window.__prayerRadioMedia=m;"
            + " ['playing','waiting','pause','error','ended'].forEach(function(e){"
            + "  m.addEventListener(e,function(){PrayerRadio.state(e);});});"
            + " m.muted=false;m.volume=1;"
            + " var p=m.play();if(p&&p.catch)p.catch(function(){PrayerRadio.state('blocked');});"
            + " if(!m.paused&&m.readyState>2)PrayerRadio.state('playing');"
            + "}"
            + "hook();})();";

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AudioManager audioManager;
    private final PowerManager.WakeLock wakeLock;

    private List<MediaItem> items = ImmutableList.of();
    private List<MediaItemData> playlist = ImmutableList.of();
    /** Replaces the station's subtitle on screen (the prayer countdown); null keeps it. */
    private @Nullable CharSequence subtitle;
    private boolean playWhenReady;
    private @Player.PlayWhenReadyChangeReason int playWhenReadyReason =
            PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST;
    private @Player.State int playbackState = STATE_IDLE;
    private @Nullable PlaybackException error;
    /** The page's player is paused, by a call or for a moment, while we still want sound. */
    private boolean transientLoss;
    /** The page's media element is paused (its last event was "pause"). */
    private boolean pagePaused;
    /** When the current unexpected pause began. */
    private long pausedAt;
    private boolean noisyRegistered;
    private int attempts;

    private @Nullable WebView web;
    /** Bumped for each page load, so events from a closed page are ignored. */
    private int generation;
    /** A retry is waiting to reopen the page. */
    private boolean loadPending;

    private final Runnable load = this::load;
    private final Runnable timeout = this::retry;
    private final Runnable pauseCheck = this::checkPause;

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                // Headphones or Bluetooth disconnected: stop rather than play out loud.
                setPlayWhenReady(false);
            }
        }
    };

    public WebRadioPlayer(Context context) {
        super(Looper.getMainLooper());
        this.context = context;
        audioManager = context.getSystemService(AudioManager.class);
        wakeLock = context.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PrayerTimes:radio");
        wakeLock.setReferenceCounted(false);
    }

    // --- Player state ---------------------------------------------------------------

    @NonNull
    @Override
    protected State getState() {
        @Player.State int state = playbackState;
        if (playlist.isEmpty() && state != STATE_IDLE) state = STATE_ENDED;
        return new State.Builder()
                .setAvailableCommands(new Commands.Builder()
                        .addAll(COMMAND_PLAY_PAUSE, COMMAND_PREPARE, COMMAND_STOP,
                                COMMAND_SET_MEDIA_ITEM, COMMAND_CHANGE_MEDIA_ITEMS,
                                COMMAND_GET_CURRENT_MEDIA_ITEM, COMMAND_GET_TIMELINE,
                                COMMAND_GET_METADATA, COMMAND_GET_AUDIO_ATTRIBUTES,
                                COMMAND_RELEASE)
                        .build())
                .setPlaylist(playlist)
                .setPlayWhenReady(playWhenReady, playWhenReadyReason)
                .setPlaybackState(state)
                .setPlaybackSuppressionReason(transientLoss
                        ? PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
                        : PLAYBACK_SUPPRESSION_REASON_NONE)
                .setIsLoading(state == STATE_BUFFERING)
                .setPlayerError(error)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build())
                .build();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleSetPlayWhenReady(boolean playWhenReady) {
        this.playWhenReady = playWhenReady;
        playWhenReadyReason = PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST;
        if (playWhenReady) {
            if (playbackState == STATE_READY || playbackState == STATE_BUFFERING) begin();
        } else {
            end();
            if (playbackState == STATE_BUFFERING) playbackState = STATE_READY;
        }
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handlePrepare() {
        error = null;
        attempts = 0;
        if (playlist.isEmpty()) {
            playbackState = STATE_ENDED;
        } else {
            playbackState = STATE_READY;
            if (playWhenReady) begin();
        }
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleStop() {
        end();
        error = null;
        playbackState = STATE_IDLE;
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleRelease() {
        end();
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleSetMediaItems(
            @NonNull List<MediaItem> mediaItems, int startIndex, long startPositionMs) {
        setPlaylist(mediaItems);
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleAddMediaItems(int index, @NonNull List<MediaItem> mediaItems) {
        List<MediaItem> items = currentItems();
        items.addAll(Math.min(index, items.size()), mediaItems);
        setPlaylist(items);
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleRemoveMediaItems(int fromIndex, int toIndex) {
        List<MediaItem> items = currentItems();
        items.subList(fromIndex, Math.min(toIndex, items.size())).clear();
        setPlaylist(items);
        return Futures.immediateVoidFuture();
    }

    private List<MediaItem> currentItems() {
        return new ArrayList<>(items);
    }

    /** There is only one station, so any item stands for it; the current page keeps playing. */
    private void setPlaylist(List<MediaItem> mediaItems) {
        items = ImmutableList.copyOf(mediaItems);
        buildPlaylist();
        if (playlist.isEmpty()) end();
    }

    /**
     * Shows {@code text} under the station's name wherever the session is shown: the car's
     * media card and player, and the phone's media notification.
     */
    public void setSubtitle(@Nullable CharSequence text) {
        if (text == null ? subtitle == null : subtitle != null && text.toString().equals(subtitle.toString())) {
            return;
        }
        subtitle = text;
        buildPlaylist();
        invalidateState();
    }

    private void buildPlaylist() {
        ImmutableList.Builder<MediaItemData> list = ImmutableList.builder();
        for (int i = 0; i < items.size(); i++) {
            MediaItem item = items.get(i);
            MediaItemData.Builder data = new MediaItemData.Builder(item.mediaId + "#" + i)
                    .setMediaItem(item)
                    .setIsSeekable(false)
                    .setIsDynamic(true)
                    .setLiveConfiguration(item.liveConfiguration)
                    .setDurationUs(C.TIME_UNSET);
            if (subtitle != null) {
                data.setMediaMetadata(item.mediaMetadata.buildUpon()
                        .setArtist(subtitle)
                        .setSubtitle(subtitle)
                        .build());
            }
            list.add(data.build());
        }
        playlist = list.build();
    }

    // --- Playing ----------------------------------------------------------------------

    /** Opens the page, or plays it again if it is open but paused. */
    private void begin() {
        if (loadPending) return;
        if (web != null) {
            if (pagePaused) {
                handler.removeCallbacks(pauseCheck);
                transientLoss = false;
                js("m.play();");
            }
            return;
        }
        if (!noisyRegistered) {
            IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(noisy, filter);
            }
            noisyRegistered = true;
        }
        wakeLock.acquire(4 * 60 * 60_000L);
        transientLoss = false;
        playbackState = STATE_BUFFERING;
        load();
    }

    /** Closes the page, which also gives back its audio focus. */
    private void end() {
        handler.removeCallbacks(load);
        loadPending = false;
        closePage();
        if (noisyRegistered) {
            context.unregisterReceiver(noisy);
            noisyRegistered = false;
        }
        if (wakeLock.isHeld()) wakeLock.release();
        transientLoss = false;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void load() {
        loadPending = false;
        closePage();
        int pageGeneration = ++generation;
        WebView view = new WebView(context);
        // Off screen, but laid out at a phone's size so the page builds its player normally.
        view.layout(0, 0, 720, 1280);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setBlockNetworkImage(true);
        view.addJavascriptInterface(new Bridge(pageGeneration), "PrayerRadio");
        view.setWebChromeClient(new WebChromeClient());
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                // Stay on SNRT's live page: ignore links and redirects elsewhere.
                return !isSnrt(request.getUrl());
            }

            @Nullable
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                // Only what the player needs; analytics, ads and fonts are left out.
                if (allowed(request.getUrl())) return null;
                return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null,
                        new ByteArrayInputStream(new byte[0]));
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (isSnrt(Uri.parse(url))) v.evaluateJavascript(HOOK_JS, null);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest request, WebResourceError err) {
                if (request.isForMainFrame()) post(pageGeneration, () -> retry());
            }
        });
        view.onResume();
        view.resumeTimers();
        web = view;
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, START_TIMEOUT_MS);
        view.loadUrl(RadioStation.PAGE);
    }

    private void closePage() {
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(pauseCheck);
        pagePaused = false;
        generation++;
        if (web != null) {
            web.stopLoading();
            web.loadUrl("about:blank");
            web.removeJavascriptInterface("PrayerRadio");
            web.destroy();
            web = null;
        }
    }

    /** Runs a script against the page's media element `m`, if the page is open. */
    private void js(String body) {
        if (web != null) {
            web.evaluateJavascript("(function(){var m=window.__prayerRadioMedia;if(!m)return;"
                    + body + "})();", null);
        }
    }

    /** Events from the page's player, on a WebView thread. */
    private final class Bridge {
        private final int pageGeneration;

        Bridge(int pageGeneration) {
            this.pageGeneration = pageGeneration;
        }

        @JavascriptInterface
        public void state(String event) {
            post(pageGeneration, () -> onPageEvent(event));
        }
    }

    private void post(int pageGeneration, Runnable action) {
        handler.post(() -> {
            if (pageGeneration == generation && web != null) action.run();
        });
    }

    private void onPageEvent(String event) {
        switch (event) {
            case "playing":
                handler.removeCallbacks(timeout);
                handler.removeCallbacks(pauseCheck);
                attempts = 0;
                pagePaused = false;
                transientLoss = false;
                playbackState = STATE_READY;
                break;
            case "waiting":
                pagePaused = false;
                if (playbackState == STATE_READY) playbackState = STATE_BUFFERING;
                handler.removeCallbacks(timeout);
                handler.postDelayed(timeout, STALL_TIMEOUT_MS);
                break;
            case "pause":
                // We never pause the page (stopping closes it), so the WebView paused it
                // for another sound, or the page stopped by itself. Look again shortly,
                // once the other sound has started.
                if (!pagePaused) {
                    pagePaused = true;
                    pausedAt = android.os.SystemClock.elapsedRealtime();
                }
                handler.removeCallbacks(pauseCheck);
                if (playWhenReady) handler.postDelayed(pauseCheck, PAUSE_CHECK_MS);
                return;
            default: // error, ended, missing, blocked
                retry();
                return;
        }
        invalidateState();
    }

    /** Decides what an unexpected pause of the page's player means; see the class comment. */
    private void checkPause() {
        if (web == null || !pagePaused || !playWhenReady) return;
        int mode = audioManager.getMode();
        boolean call = mode == AudioManager.MODE_IN_CALL
                || mode == AudioManager.MODE_IN_COMMUNICATION
                || mode == AudioManager.MODE_RINGTONE
                || mode == AudioManager.MODE_CALL_SCREENING;
        if (call) {
            // The WebView plays again when the call ends.
            transientLoss = true;
            handler.postDelayed(pauseCheck, PAUSE_CHECK_MS);
        } else if (audioManager.isMusicActive()) {
            // Another app is playing: stop, as any media app does.
            playWhenReady = false;
            playWhenReadyReason = PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS;
            end();
            if (playbackState == STATE_BUFFERING) playbackState = STATE_READY;
        } else if (android.os.SystemClock.elapsedRealtime() - pausedAt >= PAUSE_RESUME_MS) {
            // Nothing else is sounding for a while: the page stopped by itself.
            transientLoss = false;
            js("m.play();");
            return;
        } else {
            // Perhaps a voice assistant listening: wait a little before playing again.
            transientLoss = true;
            handler.postDelayed(pauseCheck, PAUSE_CHECK_MS);
        }
        invalidateState();
    }

    /** Reopens the page after a growing delay, then gives up with an error. */
    private void retry() {
        closePage();
        if (!playWhenReady) {
            if (playbackState == STATE_BUFFERING) playbackState = STATE_READY;
            invalidateState();
            return;
        }
        if (++attempts > MAX_ATTEMPTS) {
            end();
            playbackState = STATE_IDLE;
            error = new PlaybackException(
                    "Radio stream did not start", null,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED);
        } else {
            playbackState = STATE_BUFFERING;
            loadPending = true;
            handler.postDelayed(load, 3_000L * attempts);
        }
        invalidateState();
    }

    private static boolean isSnrt(Uri uri) {
        return hostMatches(uri, "snrtlive.ma");
    }

    private static boolean allowed(Uri uri) {
        String scheme = uri.getScheme();
        if (!"https".equals(scheme) && !"http".equals(scheme)) return true;
        for (String host : ALLOWED_HOSTS) {
            if (hostMatches(uri, host)) return true;
        }
        return false;
    }

    private static boolean hostMatches(Uri uri, String domain) {
        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        return host.equals(domain) || host.endsWith("." + domain);
    }
}
