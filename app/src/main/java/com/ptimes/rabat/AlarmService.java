package com.ptimes.rabat;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.util.Log;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Rings a prayer alarm: a looping sound on the alarm stream (heard in silent mode, and in
 * Do Not Disturb when it lets alarms through, as it does by default), vibration, and a
 * notification that opens {@link AlarmActivity} full screen over the lock screen.
 *
 * Runs in the foreground until dismissed, snoozed, or {@link #RING_MINUTES} pass.
 */
public class AlarmService extends Service {

    private static final String TAG = "AlarmService";
    private static final String ACTION_START = "com.ptimes.rabat.action.ALARM_START";
    static final String ACTION_SNOOZE = "com.ptimes.rabat.action.ALARM_SNOOZE";
    static final String ACTION_DISMISS = "com.ptimes.rabat.action.ALARM_DISMISS";
    /** Sent within the app when the ringing stops, so {@link AlarmActivity} closes. */
    static final String ACTION_STOPPED = "com.ptimes.rabat.action.ALARM_STOPPED";
    private static final String EXTRA_TEST = "test";

    static final String CHANNEL = "prayer_alarm";
    private static final int NOTIFICATION_ID = 10;
    private static final int SNOOZED_NOTIFICATION_ID = 11;
    private static final long RING_MINUTES = 10;

    private static final AudioAttributes ALARM_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    /** The prayer ringing now, or -1. Read by {@link AlarmActivity}. */
    static volatile int ringingIndex = -1;
    static volatile long ringingPrayerMs;
    static volatile boolean ringingTest;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::timedOut;
    private MediaPlayer player;
    private Vibrator vibrator;
    private AudioFocusRequest focus;
    private PowerManager.WakeLock wakeLock;

    /** Starts ringing for {@code index}; a test ring's snooze does nothing. */
    static void start(Context context, int index, long prayerMs, boolean test) {
        Intent intent = new Intent(context, AlarmService.class).setAction(ACTION_START)
                .putExtra(PrayerAlarm.EXTRA_INDEX, index)
                .putExtra(PrayerAlarm.EXTRA_PRAYER, prayerMs)
                .putExtra(EXTRA_TEST, test);
        context.startForegroundService(intent);
    }

    /** Snooze or dismiss, from the alarm screen or the notification's buttons. */
    static Intent command(Context context, String action, int index, long prayerMs, boolean test) {
        return new Intent(context, AlarmService.class).setAction(action)
                .putExtra(PrayerAlarm.EXTRA_INDEX, index)
                .putExtra(PrayerAlarm.EXTRA_PRAYER, prayerMs)
                .putExtra(EXTRA_TEST, test);
    }

    static boolean isRinging() {
        return ringingIndex >= 0;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        int index = intent == null ? 0 : intent.getIntExtra(PrayerAlarm.EXTRA_INDEX, 0);
        long prayerMs = intent == null ? 0 : intent.getLongExtra(PrayerAlarm.EXTRA_PRAYER, 0);
        boolean test = intent != null && intent.getBooleanExtra(EXTRA_TEST, false);
        Log.i(TAG, "command " + action + " index=" + index + " test=" + test);
        if (ACTION_START.equals(action)) {
            ring(index, prayerMs, test);
        } else if (ACTION_SNOOZE.equals(action)) {
            if (!test) {
                PrayerAlarm.snooze(this, index, prayerMs);
                showSnoozed(index, prayerMs);
            }
            stopRinging();
        } else {
            // Dismiss, or the system restarting the service: nothing should ring.
            PrayerAlarm.clearSnooze(this);
            PrayerAlarm.schedule(this);
            getSystemService(NotificationManager.class).cancel(SNOOZED_NOTIFICATION_ID);
            stopRinging();
        }
        return START_NOT_STICKY;
    }

    private void ring(int index, long prayerMs, boolean test) {
        ringingIndex = index;
        ringingPrayerMs = prayerMs;
        ringingTest = test;
        startInForeground(buildNotification(index, prayerMs, test));
        getSystemService(NotificationManager.class).cancel(SNOOZED_NOTIFICATION_ID);

        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PrayerTimes:alarm");
            wakeLock.setReferenceCounted(false);
        }
        wakeLock.acquire((RING_MINUTES + 1) * 60_000);

        stopSound();
        startSound();
        startVibration();
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, RING_MINUTES * 60_000);
    }

    private void startInForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            // Alarm apps may use the system-exempted type; media playback is the fallback.
            try {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
                return;
            } catch (RuntimeException e) {
                Log.w(TAG, "system-exempted foreground refused", e);
            }
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    static void ensureChannel(Context context) {
        Context c = AppSettings.wrap(context);
        NotificationChannel channel = new NotificationChannel(CHANNEL,
                c.getString(R.string.alarm_channel_name), NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(c.getString(R.string.alarm_channel_desc));
        // The service plays the sound and vibrates; the notification itself stays quiet.
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setBypassDnd(true);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification buildNotification(int index, long prayerMs, boolean test) {
        ensureChannel(this);
        Context c = AppSettings.wrap(this);
        PendingIntent full = PendingIntent.getActivity(this, 10,
                new Intent(this, AlarmActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent snooze = PendingIntent.getService(this, 11,
                command(this, ACTION_SNOOZE, index, prayerMs, test),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent dismiss = PendingIntent.getService(this, 12,
                command(this, ACTION_DISMISS, index, prayerMs, test),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_crescent)
                .setColor(getColor(R.color.gold_dark))
                .setContentTitle(title(c, index, prayerMs))
                .setContentText(c.getString(R.string.city))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setShowWhen(false)
                .setFullScreenIntent(full, true)
                .setContentIntent(full)
                .addAction(new Notification.Action.Builder(null,
                        c.getString(R.string.alarm_snooze, PrayerAlarm.SNOOZE_MINUTES), snooze).build())
                .addAction(new Notification.Action.Builder(null,
                        c.getString(R.string.alarm_dismiss), dismiss).build());
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    /** "Fajr 05:42", the line the notification and the alarm screen lead with. */
    static String title(Context c, int index, long prayerMs) {
        return PrayerData.name(c, index) + " · " + PrayerData.formatTime(c, Instant.ofEpochMilli(prayerMs));
    }

    /** After a snooze, a quiet note saying when it rings again, with a button to cancel it. */
    private void showSnoozed(int index, long prayerMs) {
        Instant until = PrayerAlarm.snoozedUntil(this);
        if (until == null || !PrayerAlerts.canNotify(this)) return;
        Context c = AppSettings.wrap(this);
        PendingIntent dismiss = PendingIntent.getService(this, 13,
                command(this, ACTION_DISMISS, index, prayerMs, false),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_crescent)
                .setColor(getColor(R.color.gold_dark))
                .setContentTitle(title(c, index, prayerMs))
                .setContentText(c.getString(R.string.alarm_snoozed_until,
                        PrayerData.formatTime(c, until)))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(PrayerAlarm.SNOOZE_MINUTES * 60_000)
                .addAction(new Notification.Action.Builder(null,
                        c.getString(R.string.alarm_cancel_snooze), dismiss).build())
                .build();
        getSystemService(NotificationManager.class).notify(SNOOZED_NOTIFICATION_ID, n);
    }

    /** Plays the chosen sound, falling back to the phone's alarm, ringtone, then notification sound. */
    private void startSound() {
        AudioManager audio = getSystemService(AudioManager.class);
        int mode = audio.getMode();
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
            return; // don't blast into a call; the vibration and the screen still alert
        }
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(ALARM_AUDIO)
                .build();
        audio.requestAudioFocus(focus);

        List<Uri> candidates = new ArrayList<>();
        Uri chosen = PrayerAlarm.sound(this);
        if (chosen != null) candidates.add(chosen);
        candidates.add(Settings.System.DEFAULT_ALARM_ALERT_URI);
        candidates.add(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
        candidates.add(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        for (Uri uri : candidates) {
            if (uri == null) continue;
            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setAudioAttributes(ALARM_AUDIO);
                mp.setDataSource(this, uri);
                mp.setLooping(true);
                mp.prepare();
                mp.start();
                player = mp;
                Log.i(TAG, "playing " + uri);
                return;
            } catch (Exception e) {
                Log.w(TAG, "can't play " + uri, e);
                mp.release();
            }
        }
    }

    private void startVibration() {
        vibrator = Build.VERSION.SDK_INT >= 31
                ? getSystemService(VibratorManager.class).getDefaultVibrator()
                : getSystemService(Vibrator.class);
        if (vibrator == null || !vibrator.hasVibrator()) return;
        VibrationEffect effect = VibrationEffect.createWaveform(new long[]{0, 700, 500}, 0);
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM));
        } else {
            vibrator.vibrate(effect, ALARM_AUDIO);
        }
    }

    private void stopSound() {
        if (player != null) {
            try {
                player.stop();
            } catch (IllegalStateException ignored) {
            }
            player.release();
            player = null;
        }
        if (focus != null) {
            getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
            focus = null;
        }
    }

    /** Rang for {@link #RING_MINUTES} unanswered: stop, and leave a note that it went off. */
    private void timedOut() {
        int index = ringingIndex;
        long prayerMs = ringingPrayerMs;
        stopRinging();
        if (index < 0 || !PrayerAlerts.canNotify(this)) return;
        Context c = AppSettings.wrap(this);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_crescent)
                .setColor(getColor(R.color.gold_dark))
                .setContentTitle(title(c, index, prayerMs))
                .setContentText(c.getString(R.string.alarm_timed_out, RING_MINUTES))
                .setCategory(Notification.CATEGORY_ALARM)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .build();
        getSystemService(NotificationManager.class).notify(NOTIFICATION_ID + 2, n);
    }

    private void stopRinging() {
        ringingIndex = -1;
        handler.removeCallbacks(timeout);
        stopSound();
        if (vibrator != null) vibrator.cancel();
        sendBroadcast(new Intent(ACTION_STOPPED).setPackage(getPackageName()));
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    }

    @Override
    public void onDestroy() {
        ringingIndex = -1;
        handler.removeCallbacks(timeout);
        stopSound();
        if (vibrator != null) vibrator.cancel();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
