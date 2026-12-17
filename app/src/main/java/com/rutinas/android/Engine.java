package com.rutinas.android;

import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;

final class Engine {
    static final String[] TRIGGERS = {"Manual", "Conectar cargador", "Desconectar cargador"};
    static final String[] ACTIONS = {"Notificación", "Vibración"};
    static final String[] CONDITIONS = {"Siempre", "Con cargador", "Sin cargador"};

    final Context context;
    final SharedPreferences store;

    Engine(Context context) {
        this.context = context;
        store = context.getSharedPreferences("rutinas", Context.MODE_PRIVATE);
    }

    JSONArray read(String key) {
        try {
            return new JSONArray(store.getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    void dispatch(int trigger) {
        JSONArray macros = read("macros");
        for (int i = 0; i < macros.length(); i++) {
            JSONObject macro = macros.optJSONObject(i);
            if (macro != null && macro.optBoolean("enabled") && macro.optInt("trigger") == trigger) {
                run(macro);
            }
        }
    }

    String run(JSONObject macro) {
        BatteryManager battery = context.getSystemService(BatteryManager.class);
        int condition = macro.optInt("condition");
        String result;
        if ((condition == 1 && !battery.isCharging()) || (condition == 2 && battery.isCharging())) {
            result = "Omitida por la restricción";
        } else if (macro.optInt("action") == 1) {
            Vibrator vibrator = context.getSystemService(Vibrator.class);
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE));
                result = "Vibración ejecutada";
            } else {
                result = "El dispositivo no tiene vibrador";
            }
        } else {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (!manager.areNotificationsEnabled()) {
                result = "Permite las notificaciones en los ajustes de Android";
            } else {
                manager.createNotificationChannel(new NotificationChannel("runs", "Macros", NotificationManager.IMPORTANCE_DEFAULT));
                Notification notification = new Notification.Builder(context, "runs")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(macro.optString("name"))
                    .setContentText(macro.optString("message"))
                    .setAutoCancel(true)
                    .build();
                manager.notify((int) SystemClock.elapsedRealtime(), notification);
                result = "Notificación enviada";
            }
        }
        JSONArray previous = read("log");
        JSONArray next = new JSONArray().put(macro.optString("name") + " · " + result);
        int limit = store.getInt("limit", 20);
        for (int i = 0; i < previous.length() && i < limit - 1; i++) {
            next.put(previous.optString(i));
        }
        store.edit().putString("log", next.toString()).apply();
        return result;
    }
}
