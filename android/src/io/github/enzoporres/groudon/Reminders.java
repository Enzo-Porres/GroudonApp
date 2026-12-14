package io.github.enzoporres.groudon;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Programa y muestra los avisos. Solo hay una alarma activa: la del próximo aviso. */
final class Reminders {
    private static final String TASKS = "tasks", CHEER = "cheer";
    private static final long LATE = 60 * 60 * 1000L;      // un aviso con más de una hora de retraso ya no sirve

    private Reminders() {}

    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        return c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    static void scheduleNext(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent alarm = PendingIntent.getBroadcast(c, 0, new Intent(c, AlarmReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long now = System.currentTimeMillis(), next = Long.MAX_VALUE;
        JSONArray list = Data.load(c).optJSONArray("reminders");
        for (int i = 0; list != null && i < list.length(); i++) {
            long at = list.optJSONObject(i).optLong("at");
            if (at > now && at < next) next = at;
        }
        if (next == Long.MAX_VALUE) { am.cancel(alarm); return; }
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
    }

    /** Muestra los avisos cuya hora ha llegado y deja programado el siguiente. */
    static void fire(Context c) {
        long now = System.currentTimeMillis(), last = Data.prefs(c).getLong("fired", now - LATE);
        JSONArray list = Data.load(c).optJSONArray("reminders");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject r = list.optJSONObject(i);
            long at = r.optLong("at");
            if (at <= now && at > Math.max(last, now - LATE)) show(c, r.optString("id"), r.optString("title"), r.optString("text"), r.optBoolean("cheer"));
        }
        Data.prefs(c).edit().putLong("fired", now).apply();
        scheduleNext(c);
    }

    static void show(Context c, String id, String title, String text, boolean cheer) {
        if (!allowed(c)) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(TASKS, "Recordatorios de misiones", NotificationManager.IMPORTANCE_HIGH));
            nm.createNotificationChannel(new NotificationChannel(CHEER, "Mensajes de ánimo", NotificationManager.IMPORTANCE_DEFAULT));
            b = new Notification.Builder(c, cheer ? CHEER : TASKS);
        } else {
            b = new Notification.Builder(c).setDefaults(Notification.DEFAULT_ALL).setPriority(Notification.PRIORITY_HIGH);
        }
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(id, 1, b.setSmallIcon(R.drawable.ic_notify).setColor(c.getColor(R.color.accent)).setContentTitle(title).setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build());
    }
}
