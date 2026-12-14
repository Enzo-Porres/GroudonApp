package io.github.enzoporres.groudon;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;

/** Copia del resumen y los avisos que envía la página. El progreso real vive en la propia página. */
final class Data {
    private Data() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("groudon", Context.MODE_PRIVATE); }

    static void save(Context c, String json) { prefs(c).edit().putString("data", json).apply(); }

    static JSONObject load(Context c) {
        try { return new JSONObject(prefs(c).getString("data", "{}")); }
        catch (JSONException e) { return new JSONObject(); }
    }
}
