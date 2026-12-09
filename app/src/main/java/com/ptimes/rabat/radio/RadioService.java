package com.ptimes.rabat.radio;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.LibraryResult;
import androidx.media3.session.MediaLibraryService;
import androidx.media3.session.MediaSession;
import androidx.media3.session.SessionError;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.ptimes.rabat.MainActivity;
import com.ptimes.rabat.PrayerData;

import java.util.List;

/**
 * Media service for Radio Mohammed VI: Android Auto lists the app among its media apps
 * through it and browses the station and the day's prayer times (CarPrayerTimes). The phone's radio button, the media
 * notification and the car all control the same session.
 */
@OptIn(markerClass = UnstableApi.class)
public class RadioService extends MediaLibraryService {

    private @Nullable MediaLibrarySession session;
    private WebRadioPlayer player;

    @Override
    public void onCreate() {
        super.onCreate();
        player = new WebRadioPlayer(this);
        // Ready with the station, so a bare "play" from the car or a headset starts it.
        player.setMediaItem(RadioStation.item(this));
        // Under the station's name: the time to the next prayer, or since the last one.
        player.setSubtitle(CarPrayerTimes.headline(this));
        PendingIntent openApp = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaLibrarySession.Builder(this, player, new Callback())
                .setSessionActivity(openApp)
                .build();
        handler.postDelayed(refresh, 60_000 - System.currentTimeMillis() % 60_000);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());

    /**
     * Once a minute: the countdown under the station's name and the car's prayer times
     * list move on.
     */
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (session == null) return;
            player.setSubtitle(CarPrayerTimes.headline(RadioService.this));
            session.notifyChildrenChanged(RadioStation.ROOT_ID, 2, null);
            session.notifyChildrenChanged(CarPrayerTimes.FOLDER_ID, PrayerData.COUNT, null);
            handler.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };

    @Nullable
    @Override
    public MediaLibrarySession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return session;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(refresh);
        if (session != null) {
            session.getPlayer().release();
            session.release();
            session = null;
        }
        super.onDestroy();
    }

    private final class Callback implements MediaLibrarySession.Callback {

        @NonNull
        @Override
        public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(
                @NonNull MediaLibrarySession session,
                @NonNull MediaSession.ControllerInfo browser,
                @Nullable LibraryParams params) {
            return Futures.immediateFuture(
                    LibraryResult.ofItem(RadioStation.root(RadioService.this), params));
        }

        @NonNull
        @Override
        public ListenableFuture<LibraryResult<MediaItem>> onGetItem(
                @NonNull MediaLibrarySession session,
                @NonNull MediaSession.ControllerInfo browser,
                @NonNull String mediaId) {
            if (RadioStation.STATION_ID.equals(mediaId)) {
                return Futures.immediateFuture(
                        LibraryResult.ofItem(RadioStation.item(RadioService.this), null));
            }
            if (RadioStation.RADIO_FOLDER_ID.equals(mediaId)) {
                return Futures.immediateFuture(
                        LibraryResult.ofItem(RadioStation.radioFolder(RadioService.this), null));
            }
            if (CarPrayerTimes.FOLDER_ID.equals(mediaId)) {
                return Futures.immediateFuture(
                        LibraryResult.ofItem(CarPrayerTimes.folder(RadioService.this), null));
            }
            if (RadioStation.ROOT_ID.equals(mediaId)) {
                return Futures.immediateFuture(
                        LibraryResult.ofItem(RadioStation.root(RadioService.this), null));
            }
            return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE));
        }

        @NonNull
        @Override
        public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(
                @NonNull MediaLibrarySession session,
                @NonNull MediaSession.ControllerInfo browser,
                @NonNull String parentId,
                int page,
                int pageSize,
                @Nullable LibraryParams params) {
            ImmutableList<MediaItem> children = ImmutableList.of();
            if (page == 0 && RadioStation.ROOT_ID.equals(parentId)) {
                children = ImmutableList.of(RadioStation.radioFolder(RadioService.this),
                        CarPrayerTimes.folder(RadioService.this));
            } else if (page == 0 && RadioStation.RADIO_FOLDER_ID.equals(parentId)) {
                children = ImmutableList.of(RadioStation.item(RadioService.this));
            } else if (page == 0 && CarPrayerTimes.FOLDER_ID.equals(parentId)) {
                children = CarPrayerTimes.items(RadioService.this);
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(children, params));
        }

        /**
         * Whatever a controller asks to play (the station picked in the car, or a voice
         * search such as "play Radio Mohammed VI"), it gets the station.
         */
        @NonNull
        @Override
        public ListenableFuture<List<MediaItem>> onAddMediaItems(
                @NonNull MediaSession mediaSession,
                @NonNull MediaSession.ControllerInfo controller,
                @NonNull List<MediaItem> mediaItems) {
            return Futures.immediateFuture(ImmutableList.of(RadioStation.item(RadioService.this)));
        }
    }
}
