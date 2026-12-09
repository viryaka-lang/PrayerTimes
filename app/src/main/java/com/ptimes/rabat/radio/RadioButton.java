package com.ptimes.rabat.radio;

import android.content.ComponentName;
import android.content.Context;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;
import com.ptimes.rabat.R;

/**
 * The radio button on the main screen: starts and stops Radio Mohammed VI through the
 * same media session as the car and the notification, and shows its state.
 */
public final class RadioButton {

    private final Context context;
    private final TextView button;
    private @Nullable ListenableFuture<MediaController> future;
    private @Nullable MediaController controller;

    private final Player.Listener listener = new Player.Listener() {
        @Override
        public void onEvents(@NonNull Player player, @NonNull Player.Events events) {
            update();
        }
    };

    public RadioButton(Context context, TextView button) {
        this.context = context;
        this.button = button;
        button.setOnClickListener(v -> toggle());
        update();
    }

    /** Call from onStart. */
    public void connect() {
        if (future != null) return;
        SessionToken token = new SessionToken(context, new ComponentName(context, RadioService.class));
        ListenableFuture<MediaController> pending = new MediaController.Builder(context, token).buildAsync();
        future = pending;
        pending.addListener(() -> {
            if (future != pending) return;
            try {
                controller = pending.get();
            } catch (Exception e) {
                return;
            }
            controller.addListener(listener);
            update();
        }, ContextCompat.getMainExecutor(context));
    }

    /** Call from onStop; the radio keeps playing. */
    public void disconnect() {
        if (controller != null) controller.removeListener(listener);
        if (future != null) MediaController.releaseFuture(future);
        future = null;
        controller = null;
    }

    private boolean on() {
        return controller != null && controller.getPlayWhenReady()
                && controller.getPlaybackState() != Player.STATE_IDLE
                && controller.getPlaybackState() != Player.STATE_ENDED;
    }

    private void toggle() {
        if (controller == null) return;
        if (on()) {
            controller.pause();
        } else {
            if (controller.getMediaItemCount() == 0) controller.setMediaItem(RadioStation.item(context));
            controller.prepare();
            controller.play();
        }
    }

    private void update() {
        boolean on = on();
        int text;
        if (on && controller.getPlaybackState() == Player.STATE_BUFFERING) {
            text = R.string.radio_connecting;
        } else if (on) {
            text = R.string.radio_stop;
        } else if (controller != null && controller.getPlayerError() != null) {
            text = R.string.radio_failed;
        } else {
            text = R.string.radio_play;
        }
        button.setText(text);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(
                on ? R.drawable.ic_radio_stop : R.drawable.ic_radio_play, 0, 0, 0);
        button.setEnabled(controller != null);
    }
}
