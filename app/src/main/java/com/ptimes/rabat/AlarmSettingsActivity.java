package com.ptimes.rabat;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;

/** Settings for {@link PrayerAlarm}: which prayers ring, how early, and the sound. */
public class AlarmSettingsActivity extends BaseActivity {

    private static final int REQUEST_NOTIFY = 1;
    private static final int REQUEST_SOUND = 2;

    private final TextView[] descriptions = new TextView[PrayerAlarm.PRAYERS.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alarm_settings);
        padForSystemBars(findViewById(R.id.root));
        findViewById(R.id.back).setOnClickListener(v -> finish());
        AlarmService.ensureChannel(this); // so the channel check below has something to read

        ViewGroup prayers = findViewById(R.id.alarm_prayers);
        for (int i = 0; i < PrayerAlarm.PRAYERS.length; i++) {
            int index = PrayerAlarm.PRAYERS[i];
            View row = getLayoutInflater().inflate(R.layout.row_reminder, prayers, false);
            Switch toggle = row.findViewById(R.id.reminder_switch);
            toggle.setText(PrayerData.name(this, index));
            toggle.setChecked(PrayerAlarm.enabled(this, index));
            toggle.setOnCheckedChangeListener((button, on) -> {
                PrayerAlarm.setEnabled(this, index, on);
                if (on && !PrayerAlerts.canNotify(this)) {
                    askToNotify();
                } else if (on && !canShowFullScreen()) {
                    // Without this the alarm only rings and peeks as a notification (Android 14+).
                    allowFullScreen();
                }
                refresh();
            });
            descriptions[i] = row.findViewById(R.id.reminder_desc);
            prayers.addView(row);
        }

        RadioGroup lead = findViewById(R.id.alarm_lead);
        for (int minutes : PrayerAlarm.LEADS) {
            RadioButton option = (RadioButton) getLayoutInflater()
                    .inflate(R.layout.option_alarm_lead, lead, false);
            option.setId(View.generateViewId());
            option.setText(minutes == 0 ? getString(R.string.alarm_at_time)
                    : getResources().getQuantityString(R.plurals.alarm_before, minutes, minutes));
            option.setTag(minutes);
            lead.addView(option);
            if (minutes == PrayerAlarm.leadMinutes(this)) option.setChecked(true);
        }
        lead.setOnCheckedChangeListener((group, id) -> {
            PrayerAlarm.setLeadMinutes(this, (Integer) group.findViewById(id).getTag());
            refresh();
        });

        findViewById(R.id.alarm_sound_row).setOnClickListener(v -> pickSound());
        findViewById(R.id.alarm_test).setOnClickListener(v -> test());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isRecreating()) return;
        refresh();
    }

    private void refresh() {
        Instant now = PrayerData.now();
        int lead = PrayerAlarm.leadMinutes(this);
        for (int i = 0; i < PrayerAlarm.PRAYERS.length; i++) {
            int index = PrayerAlarm.PRAYERS[i];
            Instant at = PrayerAlarm.enabled(this, index) ? nextRing(index, lead, now) : null;
            descriptions[i].setVisibility(at == null ? View.GONE : View.VISIBLE);
            if (at != null) descriptions[i].setText(getString(R.string.alarm_rings_at, when(at)));
        }

        TextView next = findViewById(R.id.alarm_next);
        Instant snoozed = PrayerAlarm.snoozedUntil(this);
        PrayerAlarm.Ring ring = PrayerAlarm.next(this, now);
        if (snoozed != null) {
            next.setText(getString(R.string.alarm_snoozed_until, PrayerData.formatTime(this, snoozed)));
        } else if (ring != null) {
            next.setText(getString(R.string.alarm_next,
                    PrayerData.name(this, ring.index), when(ring.at)));
        } else {
            next.setText(R.string.alarm_none);
        }

        ((TextView) findViewById(R.id.alarm_sound_name)).setText(soundName());
        showWarnings();
    }

    /** When this prayer's alarm next rings. */
    private Instant nextRing(int index, int lead, Instant now) {
        LocalDate today = PrayerData.today(this);
        for (int d = 0; d <= 2; d++) {
            PrayerData.Day day = PrayerData.day(this, today.plusDays(d));
            if (day == null) continue;
            Instant at = day.times[index].minusSeconds(lead * 60L);
            if (at.isAfter(now)) return at;
        }
        return null;
    }

    /** "05:32", or "Thu 05:32" when it's not today. */
    private String when(Instant t) {
        LocalDate date = PrayerData.dateOf(this, t);
        String time = PrayerData.formatTime(this, t);
        return date.equals(PrayerData.today(this)) ? time
                : PrayerData.formatDate(this, "EEE", date) + " " + time;
    }

    private String soundName() {
        Uri uri = PrayerAlarm.sound(this);
        if (uri == null) return getString(R.string.alarm_sound_default);
        Ringtone ringtone = RingtoneManager.getRingtone(this, uri);
        String title = ringtone == null ? null : ringtone.getTitle(this);
        return title == null ? getString(R.string.alarm_sound_default) : title;
    }

    private void pickSound() {
        Uri current = PrayerAlarm.sound(this);
        startActivityForResult(new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.alarm_sound))
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        current != null ? current : Settings.System.DEFAULT_ALARM_ALERT_URI),
                REQUEST_SOUND);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_SOUND || resultCode != RESULT_OK || data == null) return;
        Uri picked = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        PrayerAlarm.setSound(this,
                picked == null || picked.equals(Settings.System.DEFAULT_ALARM_ALERT_URI) ? null : picked);
        refresh();
    }

    /** Rings now, for the next prayer, the way a real alarm would. */
    private void test() {
        PrayerData.Next next = PrayerData.nextPrayer(this, PrayerData.now());
        int index = next == null ? PrayerData.FAJR : next.index;
        long prayerMs = next == null ? System.currentTimeMillis() : next.time().toEpochMilli();
        AlarmService.start(this, index, prayerMs, true);
        // While the phone is in use the full-screen notification only peeks, so open the screen here.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!isFinishing() && AlarmService.isRinging()) {
                startActivity(new Intent(this, AlarmActivity.class));
            }
        }, 400);
    }

    /** Lists what would keep an alarm from ringing or showing, each with a tap to fix it. */
    private void showWarnings() {
        LinearLayout box = findViewById(R.id.alarm_warnings);
        box.removeAllViews();
        if (!PrayerAlarm.anyEnabled(this)) return;

        if (!PrayerAlerts.canNotify(this)) {
            addWarning(box, R.string.alarm_warn_notifications, v -> askToNotify());
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel channel = nm.getNotificationChannel(AlarmService.CHANNEL);
        if (PrayerAlerts.canNotify(this) && channel != null
                && channel.getImportance() < NotificationManager.IMPORTANCE_HIGH) {
            addWarning(box, R.string.alarm_warn_channel, v -> startActivity(
                    new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                            .putExtra(Settings.EXTRA_CHANNEL_ID, AlarmService.CHANNEL)));
        }
        if (!canShowFullScreen()) {
            addWarning(box, R.string.alarm_warn_full_screen, v -> allowFullScreen());
        }
        if (Build.VERSION.SDK_INT >= 31
                && !getSystemService(AlarmManager.class).canScheduleExactAlarms()) {
            addWarning(box, R.string.alarm_warn_exact, v -> startActivity(
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()))));
        }
        AudioManager audio = getSystemService(AudioManager.class);
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
            addWarning(box, R.string.alarm_warn_volume, v -> {
                audio.adjustStreamVolume(AudioManager.STREAM_ALARM,
                        AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                refresh();
            });
        }
    }

    private boolean canShowFullScreen() {
        return Build.VERSION.SDK_INT < 34
                || getSystemService(NotificationManager.class).canUseFullScreenIntent();
    }

    private void allowFullScreen() {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private void addWarning(LinearLayout box, int text, View.OnClickListener onClick) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(getColor(R.color.gold));
        view.setTextSize(14);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        view.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        view.setMinHeight((int) (48 * getResources().getDisplayMetrics().density));
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        view.setPadding(pad, pad, pad, pad);
        view.setBackgroundResource(android.R.drawable.list_selector_background);
        view.setOnClickListener(onClick);
        box.addView(view);
    }

    /** Asks for notifications, or opens the system screen once the app may no longer ask. */
    private void askToNotify() {
        if (Build.VERSION.SDK_INT >= 33 && (AppSettings.firstNotifyRequest(this)
                || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFY);
        } else {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        refresh();
    }
}
