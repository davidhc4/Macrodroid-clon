package com.rutinas.android;

import android.app.*;
import android.content.*;
import android.os.*;

public final class Monitor extends Service {
    static boolean running;

    static void start(Context context, Engine engine) {
        if (running) return;
        try { context.startForegroundService(new Intent(context, Monitor.class)); }
        catch (RuntimeException e) { engine.record("Sistema","Android rechazó el inicio en segundo plano. Abre Rutinas."); }
    }
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            Engine engine = Engine.get(context);
            switch (intent.getAction()) {
                case Intent.ACTION_POWER_CONNECTED: engine.dispatch("plug"); break;
                case Intent.ACTION_POWER_DISCONNECTED: engine.dispatch("unplug"); break;
                case Intent.ACTION_SCREEN_ON: engine.dispatch("on"); break;
                case Intent.ACTION_SCREEN_OFF: engine.dispatch("off"); break;
                case Intent.ACTION_USER_PRESENT: engine.dispatch("unlock"); break;
                case Intent.ACTION_BATTERY_LOW: engine.dispatch("low"); break;
                case Intent.ACTION_TIME_TICK: engine.dispatch("time"); break;
            }
        }
    };

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        Engine engine = Engine.get(this);
        if (!engine.active()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        engine.notifications.createNotificationChannel(new NotificationChannel("monitor", "Automatización", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(10, new Notification.Builder(this,"monitor").setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("Rutinas activas").setContentText("Toca para gestionar las macros")
            .setContentIntent(open).setOngoing(true).build());
        if (!running) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_POWER_CONNECTED);
            filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(Intent.ACTION_BATTERY_LOW);
            filter.addAction(Intent.ACTION_TIME_TICK);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED);
            else registerReceiver(receiver, filter);
            running = true;
            engine.record("Sistema", "Servicio de automatización activo");
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (running) unregisterReceiver(receiver);
        running = false;
        Engine.get(this).record("Sistema","Servicio de automatización detenido");
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
