package com.rutinas.android;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;
import java.util.*;
import org.json.*;

final class Engine {
    private static Engine instance;
    static Engine get(Context context) {
        if (instance == null) instance = new Engine(context.getApplicationContext());
        return instance;
    }

    final Morning aris;
    final Context context;
    final SharedPreferences store;
    final Handler handler = new Handler(Looper.getMainLooper());
    final NotificationManager notifications;
    private final Map<String,Long> lastSatisfied = new HashMap<>();
    private LogicGraph graph;
    private TextToSpeech speech;
    private boolean ready;
    private final List<String> waiting = new ArrayList<>();

    private Engine(Context context) {
        this.context = context;
        store = context.getSharedPreferences("rutinas", Context.MODE_PRIVATE);
        notifications = context.getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("runs", "Acciones", NotificationManager.IMPORTANCE_DEFAULT));
        aris = new Morning(this);
        JSONArray macros = read("macros");
        try {
            for (int i = 0; i < macros.length(); i++) {
                JSONObject m = macros.getJSONObject(i);
                if (m.has("triggers")) continue;
                String trigger = new String[]{"manual","plug","unplug"}[m.optInt("trigger")];
                m.put("id", UUID.randomUUID().toString());
                m.put("triggers", new JSONArray().put(new JSONObject().put("type", trigger)));
                m.put("actions", new JSONArray().put(new JSONObject()
                    .put("type", m.optInt("action")==1 ? "vibrate" : "notify")
                    .put("value", m.optString("message"))));
                JSONArray conditions = new JSONArray();
                if (m.optInt("condition") != 0)
                    conditions.put(new JSONObject().put("type", m.optInt("condition")==1 ? "charging" : "battery"));
                m.put("conditions", conditions);
            }
            save(macros);
        } catch (JSONException ex) { throw new IllegalStateException(ex); }
    }

    JSONArray read(String key) {
        try { return new JSONArray(store.getString(key, "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    void save(JSONArray macros) {
        graph = ScriptStructure.build(macros);
        store.edit().putString("macros", macros.toString()).apply();
    }

    boolean active() { return store.getBoolean("active", true); }

    boolean hasMailMonitor() {
        for (LogicGraph.LogicNode root : graph.initialNodes()) {
            if (root.active && isMailMonitor(root.script)) return true;
        }
        return false;
    }

    private boolean isMailMonitor(ScriptStructure script) {
        if (!"posted".equals(script.block.optString("type")) ||
            !Protocol.GMAIL.equals(script.block.optString("app"))) return false;
        JSONArray actions = script.macro.optJSONArray("actions");
        for (int i=0; i<actions.length(); i++) {
            JSONObject action = actions.optJSONObject(i);
            if ("add".equals(action.optString("type")) && Protocol.COUNT.equals(action.optString("key"))) return true;
        }
        return false;
    }

    void dispatch(String type) { dispatch(type, null); }

    void dispatch(String type, NotificationEvents.Event event) {
        if (!active()) return;
        Set<String> executed = new HashSet<>();
        boolean mailCounted = false;
        for (LogicGraph.LogicNode root : graph.initialNodes()) {
            JSONObject block = root.script.block;
            if (!root.active || !type.equals(block.optString("type"))) continue;
            boolean mail = event != null && Protocol.GMAIL.equals(event.app) && isMailMonitor(root.script);
            if (mail && !Protocol.eligibleMail(event.repeated, event.ongoing, mailCounted)) continue;
            if (event != null && !event.matches(block)) continue;
            if (type.equals("time") && !clock().equals(block.optString("value"))) continue;
            String id = root.script.macro.optString("id");
            if (executed.add(id) && checkAndSetCooldown(id, root.script.macro.optInt("cooldown"))) {
                int before = aris.count();
                advance(root);
                if (mail && aris.count()!=before) mailCounted=true;
            }
        }
    }

    // Adapted from Easer EventLotus.checkAndSetCooldown, Rui Zhao, GPL-3.0-or-later.
    private boolean checkAndSetCooldown(String id, int seconds) {
        if (seconds <= 0) return true;
        long now = SystemClock.elapsedRealtime();
        Long last = lastSatisfied.get(id);
        if (last != null && now - last < seconds * 1000L) return false;
        lastSatisfied.put(id, now);
        return true;
    }

    void test(String id) {
        LogicGraph.LogicNode node = graph.getNode(id + "/event/0");
        if (node != null) advance(node);
    }

    private void advance(LogicGraph.LogicNode root) {
        LogicGraph.LogicNode node = root;
        while (!graph.successorsM(node).isEmpty()) {
            node = graph.successorsM(node).iterator().next();
            if (node.script.block == null) {
                load(node.script.macro, 0);
                return;
            }
            if (!allows(node.script.block)) {
                log(node.script.macro, "Omitida por restricción");
                return;
            }
        }
    }

    static String clock() {
        return new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    }

    private boolean allows(JSONObject block) {
        BatteryManager battery = context.getSystemService(BatteryManager.class);
        boolean screen = context.getSystemService(PowerManager.class).isInteractive();
        int level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        switch (block.optString("type")) {
            case "charging": return battery.isCharging();
            case "battery": return !battery.isCharging();
            case "awake": return screen;
            case "asleep": return !screen;
            case "above": return level >= block.optInt("value");
            case "below": return level <= block.optInt("value");
            case "equals": return store.getInt("var:" + block.optString("key"), 0) == block.optInt("value");
            case "range":
                String now = clock();
                String start = block.optString("value"), end = block.optString("end");
                boolean after = now.compareTo(start)>=0, before = now.compareTo(end)<0;
                return start.compareTo(end)<0 ? after && before : after || before;
            default: return false;
        }
    }

    private void load(JSONObject macro, int index) {
        JSONArray actions = macro.optJSONArray("actions");
        for (int i = index; i < actions.length(); i++) {
            JSONObject action = actions.optJSONObject(i);
            String type = action.optString("type");
            if ("wait".equals(type)) {
                int next = i + 1;
                handler.postDelayed(() -> {
                    LogicGraph.LogicNode current = graph.getNode(macro.optString("id"));
                    if (active() && current != null && current.active && current.script.macro.toString().equals(macro.toString()))
                        load(macro, next);
                }, action.optInt("value") * 1000L);
                return;
            }
            try {
                execute(macro, action);
            } catch (RuntimeException ex) {
                log(macro, "Error en acción " + (i + 1) + " · " +
                    (ex instanceof IllegalStateException ? ex.getMessage() : "Revisa los permisos del dispositivo"));
                return;
            }
        }
        log(macro, "Ejecutada");
    }

    private void execute(JSONObject macro, JSONObject action) {
        String value = action.optString("value");
        String key = "var:" + action.optString("key");
        switch (action.optString("type")) {
            case "add":
                store.edit().putInt(key, store.getInt(key,0) + action.optInt("value")).apply();
                break;
            case "set": store.edit().putInt(key, action.optInt("value")).apply(); break;
            case "notify":
                if (!notifications.areNotificationsEnabled() || notifications.getNotificationChannel("runs").getImportance()==0)
                    throw new IllegalStateException("Activa las notificaciones");
                notifications.notify(macro.optString("id"), 1, new Notification.Builder(context, "runs")
                    .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(macro.optString("name"))
                    .setContentText(expand(value)).setAutoCancel(true).build());
                break;
            case "record": record("Usuario · " + macro.optString("name"), expand(value)); break;
            case "toast": Toast.makeText(context, expand(value), Toast.LENGTH_LONG).show(); break;
            case "say": speak(expand(value)); break;
            case "vibrate":
                Vibrator vibrator = context.getSystemService(Vibrator.class);
                if (!vibrator.hasVibrator()) throw new IllegalStateException("Vibración no disponible");
                vibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE));
                break;
            case "volume":
                AudioManager audio = context.getSystemService(AudioManager.class);
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                    Math.round(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * action.optInt("value") / 100f), 0);
                break;
            case "launch":
                Intent intent = context.getPackageManager().getLaunchIntentForPackage(value);
                if (intent == null) throw new IllegalStateException("Aplicación no disponible");
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (MainActivity.visible) context.startActivity(intent);
                else {
                    if (!notifications.areNotificationsEnabled()) throw new IllegalStateException("Activa las notificaciones");
                    PendingIntent open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
                    notifications.notify(value, 2, new Notification.Builder(context, "runs")
                        .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle(macro.optString("name"))
                        .setContentText("Toca para abrir la aplicación").setContentIntent(open).setAutoCancel(true).build());
                }
                break;
            default: throw new IllegalStateException("Acción desconocida");
        }
    }

    private String expand(String text) {
        for (String key : store.getAll().keySet())
            if (key.startsWith("var:")) text = text.replace("{" + key.substring(4) + "}", String.valueOf(store.getInt(key,0)));
        return text.replace("{hora}", clock());
    }

    private void speak(String text) {
        if (ready) {
            speech.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString());
            return;
        }
        waiting.add(text);
        if (speech == null) speech = new TextToSpeech(context, status -> handler.post(() -> {
            ready = status == TextToSpeech.SUCCESS;
            if (ready) for (String item : waiting) speak(item);
            else {
                Toast.makeText(context, "Voz de Android no disponible", Toast.LENGTH_LONG).show();
                speech = null;
            }
            waiting.clear();
        }));
    }

    void log(JSONObject macro, String result) {
        store.edit().putString("result:" + macro.optString("id"), result).apply();
        record(macro.optString("name"), result);
    }

    void record(String source, String result) {
        String stamp = new java.text.SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date());
        JSONArray log = read("log");
        JSONArray updated = new JSONArray().put(stamp + " · " + source + " — " + result);
        for (int i = 0; i < log.length() && i < store.getInt("limit", 20)-1; i++) updated.put(log.optString(i));
        store.edit().putString("log", updated.toString()).apply();
    }
}
