package com.rutinas.android;

import android.content.*;

public final class Startup extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Engine engine = Engine.get(context);
        if (engine.active() && engine.aris.armed()) Monitor.start(context, engine);
    }
}
