package io.github.enzoporres.groudon;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Widget con el progreso del día. Se actualiza con cada cambio en la app y cada media hora. */
public class ProgressWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) draw(c, m, id); }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) { draw(c, m, id); }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        for (int id : m.getAppWidgetIds(new ComponentName(c, ProgressWidget.class))) draw(c, m, id);
    }

    private static String count(int n, String one, String many) { return n + " " + (n == 1 ? one : many); }

    private static void draw(Context c, AppWidgetManager m, int id) {
        JSONObject d = Data.load(c);
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()), date = d.optString("date");
        int done = d.optInt("done"), total = d.optInt("total"), left = d.optInt("left"), streak = d.optInt("streak");
        String streakText = streak > 0 ? "Racha de " + count(streak, "día", "días") : "Sin racha todavía";
        String head, status, next = "";
        boolean bar = false;

        if (date.isEmpty()) {
            head = "Groudon"; status = "Ábrela para empezar tu día";
        } else if (date.compareTo(today) < 0) {
            head = "Nuevo día"; status = "Cierra la jornada anterior para empezar"; next = streakText;
        } else if (date.compareTo(today) > 0) {
            head = "Día cerrado"; status = streakText; next = "Mañana: " + count(total, "misión", "misiones");
        } else if (total == 0) {
            head = "Sin misiones hoy"; status = streakText;
        } else {
            bar = true;
            head = done + " de " + count(total, "misión", "misiones");
            status = done == total ? streakText + ". Día perfecto" : d.optBoolean("success") ? streakText + ". Hoy ya está asegurada"
                : (streak > 0 ? streakText + ". " : "") + (left == 1 ? "Falta 1" : "Faltan " + left) + " para el " + d.optInt("goal", 80) + " %";
            JSONArray list = d.optJSONArray("next");
            if (list != null && list.length() > 0) next = "Sigue: " + list.optString(0);
        }

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.headline, head);
        v.setTextViewText(R.id.status, status);
        v.setTextViewText(R.id.next, next);
        v.setTextViewText(R.id.pct, d.optInt("pct") + " %");
        v.setProgressBar(R.id.bar, 100, d.optInt("pct"), false);
        v.setViewVisibility(R.id.pct, bar ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.bar, bar ? View.VISIBLE : View.GONE);
        // En tamaños bajos solo cabe lo principal.
        int height = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
        v.setViewVisibility(R.id.next, next.isEmpty() || height < 100 ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.status, height < 72 ? View.GONE : View.VISIBLE);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id, v);
    }
}
