package io.github.enzoporres.groudon;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Muestra la web de Groudon y le presta lo que un navegador no puede dar: avisos con la app cerrada,
 * widget y selector de archivos. Al cargar la web publicada, los cambios del juego llegan sin reinstalar.
 */
public class MainActivity extends Activity {
    private static final String URL = "https://enzo-porres.github.io/GroudonApp/";
    private static final int OPEN = 1, SAVE = 2, PERMISSION = 3;

    private WebView web;
    private ValueCallback<Uri[]> picker;
    private String pendingText;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.bg));
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);                 // aquí se guarda la partida
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);                // necesario para leer la copia elegida al importar
        web.addJavascriptInterface(new Bridge(), "GroudonAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (r.getUrl().toString().startsWith(URL)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (ActivityNotFoundException e) { /* sin navegador */ }
                return true;                          // ninguna otra web se abre aquí dentro: tendría acceso a Bridge
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) loadBundled();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picker != null) picker.onReceiveValue(null);
                picker = callback;
                // Sin filtro de tipo: muchos gestores no reconocen las copias .json.
                return launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), OPEN);
            }
        });
        setContentView(web);
        web.loadUrl(URL);
    }

    /** Sin red en la primera apertura: usa la copia incluida, con la misma dirección para compartir la partida. */
    private void loadBundled() {
        try (InputStream in = getAssets().open("index.html"); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            web.loadDataWithBaseURL(URL, new String(out.toByteArray(), StandardCharsets.UTF_8), "text/html", "UTF-8", URL);
        } catch (IOException e) {
            Toast.makeText(this, "No se pudo abrir Groudon sin conexión", Toast.LENGTH_LONG).show();
        }
    }

    private boolean launch(Intent i, int code) {
        try { startActivityForResult(i, code); return true; }
        catch (ActivityNotFoundException e) {
            if (code == OPEN) picker = null;
            Toast.makeText(this, "No hay ninguna app de archivos", Toast.LENGTH_LONG).show();
            return false;
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (code == OPEN && picker != null) {
            picker.onReceiveValue(uri == null ? null : new Uri[] { uri });
            picker = null;
        } else if (code == SAVE) {
            String text = pendingText;
            pendingText = null;
            if (uri == null || text == null) return;
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Archivo guardado", Toast.LENGTH_SHORT).show();
            } catch (IOException | RuntimeException e) {
                Toast.makeText(this, "No se pudo guardar el archivo", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code == PERMISSION) answerPermission();
    }

    private void answerPermission() { web.evaluateJavascript("GroudonPermission(" + Reminders.allowed(this) + ")", null); }

    @Override public void onBackPressed() {
        web.evaluateJavascript("window.GroudonBack ? GroudonBack() : false", handled -> { if (!"true".equals(handled)) finish(); });
    }

    @Override protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** Lo que la página puede pedir al teléfono. Se llama desde otro hilo. */
    private final class Bridge {
        @JavascriptInterface public void sync(String json) {
            Data.save(MainActivity.this, json);
            Reminders.scheduleNext(MainActivity.this);
            ProgressWidget.refresh(MainActivity.this);
        }

        @JavascriptInterface public boolean canNotify() { return Reminders.allowed(MainActivity.this); }

        @JavascriptInterface public void askPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, PERMISSION);
                else answerPermission();
            });
        }

        @JavascriptInterface public void notifyNow(String title, String text) { Reminders.show(MainActivity.this, "prueba", title, text, true); }

        @JavascriptInterface public void saveFile(String name, String type, String text) {
            runOnUiThread(() -> {
                pendingText = text;
                launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, name), SAVE);
            });
        }

        /** Devuelve false si la pantalla de inicio no permite añadir widgets desde una app. */
        @JavascriptInterface public boolean pinWidget() {
            if (Build.VERSION.SDK_INT < 26) return false;
            AppWidgetManager m = getSystemService(AppWidgetManager.class);
            return m != null && m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(MainActivity.this, ProgressWidget.class), null, null);
        }
    }
}
