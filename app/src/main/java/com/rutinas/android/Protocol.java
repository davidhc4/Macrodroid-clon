package com.rutinas.android;

import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

// Pure decision rules shared by the Android listener and replay tests.
final class Protocol {
    static final String CLOCK = "com.android.deskclock";
    static final String GMAIL = "com.google.android.gm";
    static final String COUNT = "intelligence_mail_count";
    private static final Pattern ALARM = Pattern.compile("^\\d{1,2}:\\d{2} alarma$", Pattern.CASE_INSENSITIVE);
    static final String OFFLINE = "Señor, no ha sido posible establecer comunicación con el servicio meteorológico. "
        + "Los datos atmosféricos no están disponibles en este momento. Continuaré con el resto del protocolo.";

    enum Clock { ALARM, SNOOZE, OTHER }
    static Clock classify(String title) {
        String normalized = title.replace('\u00a0',' ').trim();
        if (ALARM.matcher(normalized).matches()) return Clock.ALARM;
        if (normalized.toLowerCase(Locale.ROOT).contains("posponer")) return Clock.SNOOZE;
        return Clock.OTHER;
    }

    enum Decision { UNKNOWN, SNOOZED, RINGING, STOPPED }
    static Decision decide(Collection<Clock> active, boolean observedSnooze) {
        if (active == null) return Decision.UNKNOWN;
        if (observedSnooze || active.contains(Clock.SNOOZE)) return Decision.SNOOZED;
        if (active.contains(Clock.ALARM)) return Decision.RINGING;
        return Decision.STOPPED;
    }

    static int remaining(int current, int spoken) { return Math.max(0, current - spoken); }

    static String report(int count) {
        if (count == 0) return "Señor, no he registrado avisos nuevos de Gmail desde el último informe.";
        return "En cuanto a sus comunicaciones, señor, "
            + (count==1 ? "se ha registrado una notificación" : "se han registrado " + count + " notificaciones")
            + " de Gmail desde el último informe. Le recomiendo revisar su bandeja de entrada cuando disponga de tiempo.";
    }

    static String condition(int code) {
        switch (code) {
            case 0: return "cielo despejado";
            case 1: return "cielo mayormente despejado";
            case 2: return "cielo parcialmente nublado";
            case 3: return "cielo cubierto";
            case 45: return "niebla";
            case 48: return "niebla con escarcha";
            case 51: return "llovizna ligera";
            case 53: return "llovizna moderada";
            case 55: return "llovizna intensa";
            case 56: return "llovizna helada ligera";
            case 57: return "llovizna helada intensa";
            case 61: return "lluvia ligera";
            case 63: return "lluvia moderada";
            case 65: return "lluvia intensa";
            case 66: return "lluvia helada ligera";
            case 67: return "lluvia helada intensa";
            case 71: return "nevada ligera";
            case 73: return "nevada moderada";
            case 75: return "nevada intensa";
            case 77: return "granos de nieve";
            case 80: return "chubascos ligeros";
            case 81: return "chubascos moderados";
            case 82: return "chubascos intensos";
            case 85: return "chubascos de nieve ligeros";
            case 86: return "chubascos de nieve intensos";
            case 95: return "tormenta eléctrica";
            case 96: return "tormenta eléctrica con granizo ligero";
            case 99: return "tormenta eléctrica con granizo intenso";
            default: return "condiciones meteorológicas desconocidas";
        }
    }

    static String advice(double rain) {
        if (!Double.isFinite(rain) || rain < 0 || rain > 100)
            return "No dispongo de información suficiente para evaluar las precipitaciones.";
        if (rain <= 20) return "El pronóstico indica una baja probabilidad de lluvia, señor.";
        if (rain <= 50) return "Existe posibilidad de precipitaciones. Le sugiero estar atento a las condiciones atmosféricas.";
        if (rain <= 75) return "Le recomiendo llevar un paraguas si tiene previsto salir, señor.";
        return "Existe una alta probabilidad de precipitaciones. Le recomiendo llevar un paraguas y tomar las precauciones necesarias.";
    }

    static String number(double n) {
        return String.format(Locale.ROOT, "%.1f", n).replaceFirst("\\.0$", "").replace('.', ',');
    }

    static boolean eligibleMail(boolean repeated, boolean ongoing, boolean alreadyCounted) {
        return !repeated && !ongoing && !alreadyCounted;
    }

    static String forecastForDay(String json, String today) throws JSONException {
        JSONObject data = new JSONObject(json);
        if (!today.equals(data.getJSONObject("daily").getJSONArray("time").getString(0)) ||
            !data.getJSONObject("current").getString("time").startsWith(today + "T")) return OFFLINE;
        return forecast(data);
    }

    static String forecast(JSONObject data) throws JSONException {
        JSONObject current = data.getJSONObject("current"), daily = data.getJSONObject("daily");
        double temperature = current.getDouble("temperature_2m");
        double apparent = current.getDouble("apparent_temperature");
        double high = daily.getJSONArray("temperature_2m_max").getDouble(0);
        double low = daily.getJSONArray("temperature_2m_min").getDouble(0);
        if (!Double.isFinite(temperature) || !Double.isFinite(apparent) ||
            !Double.isFinite(high) || !Double.isFinite(low) || low > high) return OFFLINE;
        JSONArray chances = daily.optJSONArray("precipitation_probability_max");
        double rain = chances == null ? Double.NaN : chances.optDouble(0, Double.NaN);
        String sky = condition(current.optInt("weather_code", -1));
        String probability = rain >= 0 && rain <= 100 ?
            "La probabilidad máxima de lluvia durante el día es del " + number(rain) + " por ciento. " : "";
        return "Respecto a las condiciones atmosféricas, señor, actualmente se registra " + sky
            + " en Fusagasugá, con una temperatura de " + number(temperature)
            + " grados centígrados y una sensación térmica de " + number(apparent)
            + " grados. Para la jornada de hoy se prevé una temperatura máxima de " + number(high)
            + " grados y una mínima de " + number(low) + " grados. " + probability + advice(rain);
    }
}
