/*
 * Copyright (c) 2016 - 2019 Rui Zhao <renyuneyun@gmail.com>
 *
 * This file is part of Easer.
 *
 * Easer is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Easer is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Easer.  If not, see <http://www.gnu.org/licenses/>.
 */

// Rutinas adaptation, 2026. Local dispatch, removal events and filters.
package com.rutinas.android;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.*;
import java.util.*;
import org.json.JSONObject;

public final class NotificationEvents extends NotificationListenerService {
    private final Set<String> seen = new HashSet<>();

    private static NotificationEvents listener;
    private final Map<String,Protocol.Clock> clockTitles = new HashMap<>();

    static boolean connected() { return listener != null; }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        listener = this;
        seen.clear();
        clockTitles.clear();
        Engine engine = Engine.get(this);
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) for (StatusBarNotification sbn : active) {
                seen.add(sbn.getKey());
                if (Protocol.CLOCK.equals(sbn.getPackageName()))
                    clockTitles.put(sbn.getKey(), kind(sbn));
            }
        } catch (RuntimeException e) { engine.record("Sistema","No se pudieron consultar los avisos activos"); }
        engine.record("Sistema","Acceso a notificaciones conectado");
    }

    @Override public void onListenerDisconnected() {
        super.onListenerDisconnected();
        if (listener == this) listener = null;
        Engine.get(this).record("Sistema","Acceso a notificaciones desconectado");
        try { requestRebind(new android.content.ComponentName(this, NotificationEvents.class)); }
        catch (SecurityException ignored) { /* Permission was revoked. */ }
    }

    @Override public void onDestroy() {
        if (listener == this) listener = null;
        super.onDestroy();
    }

    static Collection<Protocol.Clock> clockState() {
        if (listener == null) return null;
        try {
            StatusBarNotification[] active = listener.getActiveNotifications();
            if (active == null) return null;
            List<Protocol.Clock> result = new ArrayList<>();
            for (StatusBarNotification sbn : active) if (Protocol.CLOCK.equals(sbn.getPackageName())) {
                if (title(sbn).isEmpty()) return null;
                result.add(kind(sbn));
            }
            return result;
        } catch (RuntimeException e) { return null; }
    }

    private static String title(StatusBarNotification sbn) {
        Bundle extras = sbn.getNotification().extras;
        return extras == null ? "" : extras.getCharSequence(Notification.EXTRA_TITLE,"").toString();
    }

    private static Protocol.Clock kind(StatusBarNotification sbn) {
        return Protocol.classify(title(sbn));
    }

    static final class Event {
        final String app, title, text;
        final boolean ongoing, repeated;

        Event(StatusBarNotification sbn, boolean repeated) {
            app = sbn.getPackageName();
            Bundle extras = sbn.getNotification().extras;
            title = title(sbn);
            text = extras == null ? "" : extras.getCharSequence(Notification.EXTRA_TEXT, "").toString();
            ongoing = sbn.isOngoing();
            this.repeated = repeated;
        }

        boolean matches(JSONObject filter) {
            if (!app.equals(filter.optString("app"))) return false;
            if (ongoing && filter.optBoolean("skip",true)) return false;
            if (repeated && filter.optBoolean("once",true)) return false;
            boolean fold = filter.optBoolean("fold", true);
            return match(title, filter.optString("title"), "contains", fold)
                && match(text, filter.optString("value"), filter.optString("mode"), fold);
        }

        static boolean match(String actual, String expected, String mode, boolean fold) {
            if (expected.isEmpty()) return true;
            if (fold) {
                actual = actual.toLowerCase(Locale.ROOT);
                expected = expected.toLowerCase(Locale.ROOT);
            }
            if ("exact".equals(mode)) return actual.equals(expected);
            if ("exclude".equals(mode)) return !actual.contains(expected);
            return actual.contains(expected);
        }
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        handle(sbn, false);
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        handle(sbn, true);
    }

    private void handle(StatusBarNotification sbn, boolean removed) {
        if (getPackageName().equals(sbn.getPackageName())) return;
        if ((sbn.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0 &&
            !Protocol.CLOCK.equals(sbn.getPackageName())) return;
        boolean repeated = !removed && !seen.add(sbn.getKey());
        if (removed) seen.remove(sbn.getKey());
        Engine engine = Engine.get(this);
        if (Protocol.CLOCK.equals(sbn.getPackageName())) {
            Protocol.Clock kind = kind(sbn);
            if (removed) {
                Protocol.Clock previous = clockTitles.remove(sbn.getKey());
                if (title(sbn).isEmpty() && previous != null) kind = previous;
                engine.aris.clockEvent(kind, true);
            } else if (clockTitles.put(sbn.getKey(), kind) != kind) {
                engine.aris.clockEvent(kind, false);
            }
        }
        engine.dispatch(removed ? "removed" : "posted", new Event(sbn, repeated));
    }
}
