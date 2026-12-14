package io.github.enzoporres.groudon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Reminders.fire(c);
        ProgressWidget.refresh(c);
    }
}
