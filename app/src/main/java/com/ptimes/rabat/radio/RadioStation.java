package com.ptimes.rabat.radio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;

import com.ptimes.rabat.AppSettings;
import com.ptimes.rabat.R;

import java.io.ByteArrayOutputStream;

/** Radio Mohammed VI du Saint Coran (SNRT), the one station the app plays. */
public final class RadioStation {

    /** SNRT's official live page; its own player plays the stream (see WebRadioPlayer). */
    public static final String PAGE = "https://snrtlive.ma/fr/idaat-mohammed-assadiss";

    static final String ROOT_ID = "root";
    static final String STATION_ID = "radio_mohammed_vi";
    static final String RADIO_FOLDER_ID = "radio";

    private static byte[] artwork;

    private RadioStation() {
    }

    /** The playable station, titled in the app's language. */
    public static MediaItem item(Context base) {
        Context context = AppSettings.wrap(base);
        MediaMetadata metadata = new MediaMetadata.Builder()
                .setTitle(context.getString(R.string.radio_name))
                .setArtist(context.getString(R.string.radio_subtitle))
                .setStation(context.getString(R.string.radio_name))
                .setArtworkData(artwork(context), MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .build();
        return new MediaItem.Builder()
                .setMediaId(STATION_ID)
                .setUri(Uri.parse(PAGE))
                .setLiveConfiguration(new MediaItem.LiveConfiguration.Builder().build())
                .setMediaMetadata(metadata)
                .build();
    }

    /**
     * Top of what Android Auto browses. Its two folders, the radio and the prayer times
     * (CarPrayerTimes), show as two tabs on the car screen.
     */
    static MediaItem root(Context base) {
        Context context = AppSettings.wrap(base);
        MediaMetadata metadata = new MediaMetadata.Builder()
                .setTitle(context.getString(R.string.app_name))
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build();
        return new MediaItem.Builder().setMediaId(ROOT_ID).setMediaMetadata(metadata).build();
    }

    /** The "Radio" tab, holding the station. */
    static MediaItem radioFolder(Context base) {
        Context context = AppSettings.wrap(base);
        MediaMetadata metadata = new MediaMetadata.Builder()
                .setTitle(context.getString(R.string.radio_section))
                .setArtworkUri(resourceUri(context, R.drawable.ic_radio_play))
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build();
        return new MediaItem.Builder().setMediaId(RADIO_FOLDER_ID).setMediaMetadata(metadata).build();
    }

    /** A drawable as a URI Android Auto can load, for tab icons. */
    static Uri resourceUri(Context context, int id) {
        return Uri.parse("android.resource://" + context.getPackageName() + "/" + id);
    }

    /** The app icon (gold crescent on dark green) as a PNG, for the car screen and notification. */
    static synchronized byte[] artwork(Context context) {
        if (artwork == null) {
            int size = 320;
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(context.getColor(R.color.bg_top));
            Drawable icon = context.getDrawable(R.drawable.ic_launcher_foreground);
            if (icon != null) {
                icon.setBounds(0, 0, size, size);
                icon.draw(canvas);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            bitmap.recycle();
            artwork = out.toByteArray();
        }
        return artwork;
    }
}
