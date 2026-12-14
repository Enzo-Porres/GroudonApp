package io.github.enzoporres.groudon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android borra las alarmas al reiniciar o actualizar la app: se vuelven a programar. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Reminders.scheduleNext(c);
        ProgressWidget.refresh(c);
    }
}
