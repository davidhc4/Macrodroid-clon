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

    static final class Event {
        final String app, title, text;
        final boolean ongoing, repeated;

        Event(StatusBarNotification sbn, boolean repeated) {
            app = sbn.getPackageName();
            Bundle extras = sbn.getNotification().extras;
            title = extras.getCharSequence(Notification.EXTRA_TITLE, "").toString();
            text = extras.getCharSequence(Notification.EXTRA_TEXT, "").toString();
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
        if ((sbn.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        boolean repeated = !removed && !seen.add(sbn.getKey());
        if (removed) seen.remove(sbn.getKey());
        Engine.get(this).dispatch(removed ? "removed" : "posted", new Event(sbn, repeated));
    }
}
