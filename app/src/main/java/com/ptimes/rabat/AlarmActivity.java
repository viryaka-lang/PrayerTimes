package com.ptimes.rabat;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import java.time.Instant;

/** The ringing alarm, full screen and over the lock screen: snooze or dismiss. */
public class AlarmActivity extends BaseActivity {

    private final BroadcastReceiver stopped = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_alarm);
        padForSystemBars(findViewById(R.id.root));

        int index = AlarmService.ringingIndex;
        long prayerMs = AlarmService.ringingPrayerMs;
        boolean test = AlarmService.ringingTest;
        if (index < 0) {
            finish();
            return;
        }
        Instant prayer = Instant.ofEpochMilli(prayerMs);
        ((ImageView) findViewById(R.id.alarm_icon)).setImageResource(PrayerData.icon(index));
        ((TextView) findViewById(R.id.alarm_name)).setText(PrayerData.name(this, index));
        TextView arabic = findViewById(R.id.alarm_name_ar);
        if (AppSettings.isArabic(this)) {
            arabic.setVisibility(android.view.View.GONE);
        } else {
            arabic.setText(PrayerData.arabicName(this, index));
        }
        ((TextView) findViewById(R.id.alarm_time)).setText(PrayerData.formatTime(this, prayer));
        long minutes = Math.round((prayerMs - PrayerData.now().toEpochMilli()) / 60_000.0);
        String when = test ? getString(R.string.alarm_test_label)
                : minutes > 0 ? getResources().getQuantityString(R.plurals.alarm_in_minutes, (int) minutes, minutes)
                : getString(R.string.alert_now, PrayerData.name(this, index));
        ((TextView) findViewById(R.id.alarm_when)).setText(when + " · " + getString(R.string.city));

        TextView snooze = findViewById(R.id.alarm_snooze);
        snooze.setText(getString(R.string.alarm_snooze, PrayerAlarm.SNOOZE_MINUTES));
        snooze.setOnClickListener(v -> send(AlarmService.ACTION_SNOOZE, index, prayerMs, test));
        findViewById(R.id.alarm_dismiss).setOnClickListener(
                v -> send(AlarmService.ACTION_DISMISS, index, prayerMs, test));

        // The flag only takes effect on Android 13+; earlier ones ignore it.
        registerReceiver(stopped, new IntentFilter(AlarmService.ACTION_STOPPED), RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!AlarmService.isRinging()) finish();
    }

    private void send(String action, int index, long prayerMs, boolean test) {
        startService(AlarmService.command(this, action, index, prayerMs, test));
        finish();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(stopped);
        } catch (IllegalArgumentException ignored) {
            // finished before registering
        }
        super.onDestroy();
    }
}
