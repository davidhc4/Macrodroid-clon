package com.rutinas.android;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;
import org.json.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    private Engine engine;
    private WebView web;
    static boolean visible;
    private boolean loaded;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
        if ("log".equals(key) || (key != null && key.startsWith("var:"))) refresh();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        engine = Engine.get(this);
        getWindow().setStatusBarColor(0xff10151e);
        getWindow().setNavigationBarColor(0xff151d28);
        web = new WebView(this);
        web.setBackgroundColor(0xff10151e);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) { return true; }
            @Override public void onPageFinished(WebView v, String url) {
                loaded = true;
                refresh();
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        engine.store.registerOnSharedPreferenceChangeListener(listener);
    }

    @Override public void onResume() {
        super.onResume();
        visible = true;
        syncMonitor();
        refresh();
    }

    private void syncMonitor() {
        boolean needed = engine.aris.armed();
        JSONArray macros = engine.read("macros");
        for (int i = 0; i < macros.length(); i++) {
            JSONObject macro = macros.optJSONObject(i);
            if (!macro.optBoolean("enabled")) continue;
            JSONArray events = macro.optJSONArray("triggers");
            for (int j = 0; j < events.length(); j++) {
                String type = events.optJSONObject(j).optString("type");
                if (!Arrays.asList("manual", "posted", "removed").contains(type)) needed = true;
            }
        }
        Intent monitor = new Intent(this, Monitor.class);
        if (needed && engine.active()) {
            if (visible) Monitor.start(this, engine);
        } else stopService(monitor);
    }

    @Override protected void onPause() {
        visible = false;
        super.onPause();
    }
    @Override protected void onDestroy() {
        loaded = false;
        engine.store.unregisterOnSharedPreferenceChangeListener(listener);
        web.destroy();
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("back()", result -> {
            if (!"true".equals(result)) finish();
        });
    }

    private boolean hasNotificationAccess() {
        ComponentName component = new ComponentName(this, NotificationEvents.class);
        if (Build.VERSION.SDK_INT >= 27)
            return engine.notifications.isNotificationListenerAccessGranted(component);
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return enabled != null && Arrays.asList(enabled.split(":")).contains(component.flattenToString());
    }

    private void refresh() {
        if (!loaded || !visible) return;
        try {
            JSONObject data = new JSONObject();
            JSONObject vars = new JSONObject(), results = new JSONObject();
            for (Map.Entry<String,?> entry : engine.store.getAll().entrySet()) {
                String key = entry.getKey();
                if (key.startsWith("var:")) vars.put(key.substring(4), entry.getValue());
                if (key.startsWith("result:")) results.put(key.substring(7), entry.getValue());
            }
            data.put("vars", vars).put("results", results).put("macros", engine.read("macros"))
                .put("log", engine.read("log")).put("active", engine.active())
                .put("limit", engine.store.getInt("limit",20))
                .put("amoled", engine.store.getBoolean("amoled",false))
                .put("notify", engine.notifications.areNotificationsEnabled())
                .put("access", hasNotificationAccess())
                .put("connected",NotificationEvents.connected()).put("monitor",Monitor.running)
                .put("morning",engine.aris.armed()).put("running",engine.aris.running())
                .put("mail",engine.hasMailMonitor()).put("voices",engine.read("voices"))
                .put("voice",engine.store.getString("voice",""))
                .put("salutation",engine.store.getString("salutation",""))
                .put("playlist",engine.store.getString("playlist",""));
            web.evaluateJavascript("update(" + data + ")", null);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (code == 10) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    out.write(engine.read("macros").toString(2).getBytes(StandardCharsets.UTF_8));
                }
                message("Macros exportadas");
            } else if (code == 11) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                    byte[] bytes = new byte[8192];
                    int length;
                    while ((length = in.read(bytes)) != -1) {
                        if (buffer.size() + length > 1024 * 1024) throw new IOException();
                        buffer.write(bytes, 0, length);
                    }
                }
                String json = buffer.toString("UTF-8");
                web.evaluateJavascript("restoreMacros(" + JSONObject.quote(json) + ")", null);
            }
        } catch (Exception error) {
            message("Revisa el archivo y los permisos. Tamaño máximo de importación 1 MB.");
        }
    }

    public final class Bridge {
        @JavascriptInterface public String apps() {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            PackageManager pm = getPackageManager();
            Map<String,String> apps = new HashMap<>();
            for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                String pkg = info.activityInfo.packageName;
                if (!pkg.equals(getPackageName())) apps.put(pkg, info.loadLabel(pm).toString());
            }
            return new JSONObject(apps).toString();
        }

        @JavascriptInterface public void send(String command, String value) {
            runOnUiThread(() -> {
                try {
                    switch (command) {
                        case "morning":
                            boolean enabled = Boolean.parseBoolean(value);
                            engine.store.edit().putBoolean("morning",enabled).apply();
                            if (!enabled && engine.aris.running()) engine.aris.stop("Protocolo pausado");
                            engine.aris.log(enabled ? "Morning Protocol activado" : "Morning Protocol desactivado");
                            syncMonitor();
                            break;
                        case "preview": engine.aris.start(true); break;
                        case "stop": engine.aris.stop("Cancelado por el usuario"); break;
                        case "profile":
                            JSONObject profile = new JSONObject(value);
                            String playlist = profile.optString("playlist");
                            if (!playlist.matches("[a-zA-Z0-9_-]{0,150}")) return;
                            engine.store.edit().putString("salutation",profile.optString("salutation"))
                                .putString("playlist",playlist).putString("voice",profile.optString("voice")).apply();
                            break;
                        case "export":
                            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                                .putExtra(Intent.EXTRA_TITLE, "rutinas.json"), 10);
                            break;
                        case "import":
                            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 11);
                            break;
                        case "macros": engine.save(new JSONArray(value)); syncMonitor(); break;
                        case "test": engine.test(value); break;
                        case "access": startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); break;
                        case "notify":
                            if (Build.VERSION.SDK_INT >= 33 && !engine.notifications.areNotificationsEnabled()
                                && !engine.store.getBoolean("asked", false)) {
                                engine.store.edit().putBoolean("asked",true).apply();
                                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                            } else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                            break;
                        case "active":
                            engine.store.edit().putBoolean(command, Boolean.parseBoolean(value)).apply();
                            if (!engine.active() && engine.aris.running()) engine.aris.stop("Automatización pausada");
                            syncMonitor();
                            break;
                        case "amoled": engine.store.edit().putBoolean(command, Boolean.parseBoolean(value)).apply(); break;
                        case "limit":
                            int limit = Integer.parseInt(value);
                            JSONArray log = engine.read("log");
                            while (log.length() > limit) log.remove(log.length()-1);
                            engine.store.edit().putInt("limit",limit).putString("log", log.toString()).apply();
                            break;
                        case "reset":
                            SharedPreferences.Editor edit = engine.store.edit().putInt("var:" + value,0);
                            if (Protocol.COUNT.equals(value)) edit.putLong("mailReset",SystemClock.elapsedRealtime());
                            edit.apply();
                            break;
                        case "clear": engine.store.edit().remove("log").apply(); break;
                    }
                    refresh();
                } catch (Exception ex) {
                    Toast.makeText(MainActivity.this, "No se pudo completar la operación", Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
