package com.ptimes.rabat.radio;

import android.app.PendingIntent;
import android.content.Intent;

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

import java.util.List;

/**
 * Media service for Radio Mohammed VI: Android Auto lists the app among its media apps
 * through it and browses a single station. The phone's radio button, the media
 * notification and the car all control the same session.
 */
@OptIn(markerClass = UnstableApi.class)
public class RadioService extends MediaLibraryService {

    private @Nullable MediaLibrarySession session;

    @Override
    public void onCreate() {
        super.onCreate();
        WebRadioPlayer player = new WebRadioPlayer(this);
        // Ready with the station, so a bare "play" from the car or a headset starts it.
        player.setMediaItem(RadioStation.item(this));
        PendingIntent openApp = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaLibrarySession.Builder(this, player, new Callback())
                .setSessionActivity(openApp)
                .build();
    }

    @Nullable
    @Override
    public MediaLibrarySession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return session;
    }

    @Override
    public void onDestroy() {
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
            ImmutableList<MediaItem> children = RadioStation.ROOT_ID.equals(parentId) && page == 0
                    ? ImmutableList.of(RadioStation.item(RadioService.this))
                    : ImmutableList.of();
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
