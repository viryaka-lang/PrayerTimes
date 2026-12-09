package com.ptimes.rabat.radio;

import android.content.Context;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;

import com.google.common.collect.ImmutableList;
import com.ptimes.rabat.AppSettings;
import com.ptimes.rabat.PrayerData;
import com.ptimes.rabat.R;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * The day's prayer times as a folder Android Auto can browse next to the radio. Android
 * Auto gives an app a single entry on the car screen, so the prayer times live inside the
 * media app rather than in a screen of their own, which would hide the radio.
 */
final class CarPrayerTimes {

    static final String FOLDER_ID = "prayer_times";
    private static final String ITEM_PREFIX = "prayer_time_";

    private CarPrayerTimes() {
    }

    /** The "Prayer times today" tab; its subtitle has the next prayer and countdown. */
    static MediaItem folder(Context base) {
        Context context = AppSettings.wrap(base);
        MediaMetadata metadata = new MediaMetadata.Builder()
                .setTitle(context.getString(R.string.car_prayer_times))
                .setSubtitle(headline(base))
                .setArtworkUri(RadioStation.resourceUri(context, R.drawable.ic_crescent))
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build();
        return new MediaItem.Builder().setMediaId(FOLDER_ID).setMediaMetadata(metadata).build();
    }

    /** One row per prayer: its name and time, the next one marked. */
    static ImmutableList<MediaItem> items(Context base) {
        Context context = AppSettings.wrap(base);
        Instant now = PrayerData.now();
        PrayerData.Next current = PrayerData.current(context, now);
        PrayerData.Next next = current != null ? current : PrayerData.next(context, now);
        ImmutableList.Builder<MediaItem> items = ImmutableList.builder();
        if (next == null) return items.build();
        for (int i = 0; i < PrayerData.COUNT; i++) {
            String subtitle = "";
            if (i == next.index) {
                subtitle = context.getString(current != null ? R.string.now_badge : R.string.next_badge);
            }
            MediaMetadata metadata = new MediaMetadata.Builder()
                    .setTitle(PrayerData.name(context, i) + "  "
                            + PrayerData.formatTime(context, next.day.times[i]))
                    .setSubtitle(subtitle)
                    // Android Auto opens an empty page for a row that does nothing, so a
                    // tap on a prayer plays the radio (see RadioService.onAddMediaItems).
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build();
            items.add(new MediaItem.Builder()
                    .setMediaId(ITEM_PREFIX + i)
                    .setMediaMetadata(metadata)
                    .build());
        }
        return items.build();
    }

    /** "Fajr 05:47 · 8:25 remaining", or "+5 min since adhan" just after a prayer. */
    static String headline(Context base) {
        Context context = AppSettings.wrap(base);
        Instant now = PrayerData.now();
        PrayerData.Next current = PrayerData.current(context, now);
        PrayerData.Next next = current != null ? current : PrayerData.next(context, now);
        if (next == null) return context.getString(R.string.no_data_long);
        String text = PrayerData.name(context, next.index) + " "
                + PrayerData.formatTime(context, next.time()) + " · ";
        if (current != null) {
            long minutes = Duration.between(current.time(), now).getSeconds() / 60;
            return text + "+" + minutes + " " + context.getString(R.string.minutes_short) + " "
                    + context.getString(R.string.since_adhan);
        }
        long minutes = (Duration.between(now, next.time()).getSeconds() + 59) / 60;
        return text + String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60) + " "
                + context.getString(R.string.remaining);
    }
}
