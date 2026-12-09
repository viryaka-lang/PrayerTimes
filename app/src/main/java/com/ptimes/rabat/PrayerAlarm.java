package com.ptimes.rabat;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Prayer alarms: for the prayers the user picks, a real alarm that rings like a clock app's,
 * full screen and on the alarm volume, until it is dismissed or snoozed (see
 * {@link AlarmService} and {@link AlarmActivity}).
 *
 * Armed with {@link AlarmManager#setAlarmClock}, which Android fires on time even in Doze and
 * shows as the phone's next alarm. One alarm is pending at a time; each ring arms the next.
 * Settings live in their own preferences file.
 */
public final class PrayerAlarm {

    private static final String TAG = "PrayerAlarm";
    static final String ACTION_RING = "com.ptimes.rabat.action.PRAYER_ALARM";
    static final String EXTRA_INDEX = "index";
    static final String EXTRA_PRAYER = "prayer";
    private static final String EXTRA_AT = "at";

    /** The prayers that can have an alarm, in order. */
    static final int[] PRAYERS = {
            PrayerData.FAJR, PrayerData.DHUHR, PrayerData.ASR, PrayerData.MAGHRIB, PrayerData.ISHA};
    /** Choices for how long before the prayer time the alarm rings. */
    static final int[] LEADS = {0, 10, 20, 30};

    static final long SNOOZE_MINUTES = 10;
    /** An alarm that comes this late (phone off, say) is skipped. */
    private static final long LATE_MINUTES = 10;

    private static final String PREFS = "prayer_alarm";
    private static final String KEY_ON = "on_";
    private static final String KEY_LEAD = "lead";
    private static final String KEY_SOUND = "sound";
    private static final String KEY_SNOOZE_AT = "snooze_at";
    private static final String KEY_SNOOZE_INDEX = "snooze_index";
    private static final String KEY_SNOOZE_PRAYER = "snooze_prayer";

    private PrayerAlarm() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Whether the prayer at {@code index} (a {@link PrayerData} index) has an alarm; all start off. */
    public static boolean enabled(Context context, int index) {
        return prefs(context).getBoolean(KEY_ON + index, false);
    }

    public static void setEnabled(Context context, int index, boolean on) {
        prefs(context).edit().putBoolean(KEY_ON + index, on).apply();
        schedule(context);
    }

    public static boolean anyEnabled(Context context) {
        for (int p : PRAYERS) if (enabled(context, p)) return true;
        return false;
    }

    /** Minutes before the prayer time that alarms ring, one of {@link #LEADS}. */
    public static int leadMinutes(Context context) {
        return prefs(context).getInt(KEY_LEAD, 0);
    }

    public static void setLeadMinutes(Context context, int minutes) {
        prefs(context).edit().putInt(KEY_LEAD, minutes).apply();
        schedule(context);
    }

    /** Whether an alarm rings right at this prayer's time, so the plain "time now" alert can stay quiet. */
    static boolean ringsAtPrayer(Context context, int index) {
        return enabled(context, index) && leadMinutes(context) == 0;
    }

    /** The chosen sound, or null for the phone's default alarm sound. */
    public static Uri sound(Context context) {
        String s = prefs(context).getString(KEY_SOUND, null);
        return s == null ? null : Uri.parse(s);
    }

    public static void setSound(Context context, Uri uri) {
        prefs(context).edit().putString(KEY_SOUND, uri == null ? null : uri.toString()).apply();
    }

    /** When and for which prayer the next alarm rings. */
    static final class Ring {
        final int index;
        final Instant prayer;
        final Instant at;

        Ring(int index, Instant prayer, Instant at) {
            this.index = index;
            this.prayer = prayer;
            this.at = at;
        }
    }

    /** The first alarm, snoozed ones included, that rings after {@code after}. */
    static Ring next(Context context, Instant after) {
        Ring best = null;
        SharedPreferences p = prefs(context);
        long snoozeAt = p.getLong(KEY_SNOOZE_AT, 0);
        if (snoozeAt > after.toEpochMilli()) {
            best = new Ring(p.getInt(KEY_SNOOZE_INDEX, PrayerData.FAJR),
                    Instant.ofEpochMilli(p.getLong(KEY_SNOOZE_PRAYER, snoozeAt)),
                    Instant.ofEpochMilli(snoozeAt));
        }
        long lead = leadMinutes(context) * 60L;
        LocalDate today = PrayerData.dateOf(context, after);
        for (int d = -1; d <= 2; d++) {
            PrayerData.Day day = PrayerData.day(context, today.plusDays(d));
            if (day == null) continue;
            for (int index : PRAYERS) {
                if (!enabled(context, index)) continue;
                Instant at = day.times[index].minusSeconds(lead);
                if (at.isAfter(after) && (best == null || at.isBefore(best.at))) {
                    best = new Ring(index, day.times[index], at);
                }
            }
        }
        return best;
    }

    private static PendingIntent ringIntent(Context context, Ring ring) {
        Intent intent = new Intent(context, PrayerWidget.class).setAction(ACTION_RING);
        if (ring != null) {
            intent.putExtra(EXTRA_INDEX, ring.index)
                    .putExtra(EXTRA_PRAYER, ring.prayer.toEpochMilli())
                    .putExtra(EXTRA_AT, ring.at.toEpochMilli());
        }
        return PendingIntent.getBroadcast(context, 5, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Arms the next alarm, or cancels it when none is on. */
    public static void schedule(Context context) {
        schedule(context, PrayerData.now());
    }

    private static void schedule(Context context, Instant after) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        Ring ring = next(context, after);
        if (ring == null) {
            alarms.cancel(ringIntent(context, null));
            return;
        }
        PendingIntent pi = ringIntent(context, ring);
        long realAt = PrayerData.toRealMillis(ring.at);
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            // Tapping the alarm icon or "next alarm" on the lock screen opens the alarm settings.
            PendingIntent show = PendingIntent.getActivity(context, 5,
                    new Intent(context, AlarmSettingsActivity.class),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            alarms.setAlarmClock(new AlarmManager.AlarmClockInfo(realAt, show), pi);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, realAt, pi);
        }
    }

    /** The alarm went off: ring if it is still wanted and on time, then arm the next one. */
    static void onAlarm(Context context, Intent intent) {
        Instant now = PrayerData.now();
        Log.i(TAG, "alarm: extras=" + intent.getExtras() + " now=" + now);
        Instant after = now;
        if (intent.hasExtra(EXTRA_AT)) {
            int index = intent.getIntExtra(EXTRA_INDEX, 0);
            Instant at = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_AT, 0));
            // Still what the settings and the timetable ask for (they may have changed since)?
            Ring expected = next(context, at.minusSeconds(1));
            boolean wanted = expected != null && expected.index == index && expected.at.equals(at);
            boolean late = now.isAfter(at.plusSeconds(LATE_MINUTES * 60));
            if (wanted && !late) {
                clearSnooze(context);
                AlarmService.start(context, index, expected.prayer.toEpochMilli(), false);
            }
            if (at.isAfter(after)) after = at;
        }
        schedule(context, after);
    }

    /** Rings again in {@link #SNOOZE_MINUTES}. */
    static void snooze(Context context, int index, long prayerMs) {
        long at = PrayerData.now().plusSeconds(SNOOZE_MINUTES * 60).toEpochMilli();
        prefs(context).edit()
                .putLong(KEY_SNOOZE_AT, at)
                .putInt(KEY_SNOOZE_INDEX, index)
                .putLong(KEY_SNOOZE_PRAYER, prayerMs)
                .apply();
        schedule(context);
    }

    static void clearSnooze(Context context) {
        prefs(context).edit().remove(KEY_SNOOZE_AT).apply();
    }

    /** A snoozed alarm still to come, or null. */
    static Instant snoozedUntil(Context context) {
        long at = prefs(context).getLong(KEY_SNOOZE_AT, 0);
        return at > PrayerData.now().toEpochMilli() ? Instant.ofEpochMilli(at) : null;
    }
}
