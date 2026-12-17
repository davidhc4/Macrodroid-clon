package com.rutinas.android;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProtocolTest {
    @Test public void hyperOsClock() {
        assertEquals(Protocol.Clock.OTHER,Protocol.classify("Próxima alarma: 01:18"));
        assertEquals(Protocol.Clock.ALARM,Protocol.classify("01:18 alarma"));
        assertEquals(Protocol.Clock.ALARM,Protocol.classify("7:30 alarma"));
        assertEquals(Protocol.Clock.SNOOZE,Protocol.classify("Posponer 01:26"));
        assertEquals(Protocol.Clock.OTHER,Protocol.classify("01:25 alarma de prueba"));
        assertEquals(Protocol.Decision.UNKNOWN,Protocol.decide(null,false));
        assertEquals(Protocol.Decision.SNOOZED,Protocol.decide(Collections.singleton(Protocol.Clock.SNOOZE),false));
        assertEquals(Protocol.Decision.SNOOZED,Protocol.decide(Collections.emptyList(),true));
        assertEquals(Protocol.Decision.RINGING,Protocol.decide(Collections.singleton(Protocol.Clock.ALARM),false));
        assertEquals(Protocol.Decision.STOPPED,Protocol.decide(Collections.singleton(Protocol.Clock.OTHER),false));
    }

    @Test public void mailDuplicates() {
        assertTrue(Protocol.eligibleMail(false,false,false));
        assertFalse(Protocol.eligibleMail(true,false,false));
        assertFalse(Protocol.eligibleMail(false,true,false));
        assertFalse(Protocol.eligibleMail(false,false,true));
    }

    @Test public void rejectPreviousDay() throws JSONException {
        assertEquals(Protocol.OFFLINE,Protocol.forecastForDay("{daily:{time:['2026-12-13']}}","2026-12-14"));
    }

    @Test public void preserveIncomingMail() {
        assertEquals(2, Protocol.remaining(5,3));
        assertEquals(0, Protocol.remaining(3,3));
        assertEquals(0, Protocol.remaining(0,3));
        assertTrue(Protocol.report(1).contains("una notificación"));
        assertTrue(Protocol.report(2).contains("2 notificaciones"));
    }

    @Test public void weatherThresholds() {
        assertTrue(Protocol.advice(20).contains("baja"));
        assertTrue(Protocol.advice(21).contains("atento"));
        assertTrue(Protocol.advice(50).contains("atento"));
        assertTrue(Protocol.advice(51).contains("llevar"));
        assertFalse(Protocol.advice(75).contains("precauciones"));
        assertTrue(Protocol.advice(76).contains("precauciones"));
        for (double value : new double[]{Double.NaN,-1,101})
            assertTrue(Protocol.advice(value).contains("suficiente"));
    }

    @Test public void forecastAndMissingRain() throws JSONException {
        JSONObject data = new JSONObject("{current:{weather_code:1,temperature_2m:18,apparent_temperature:18.9},"
            + "daily:{temperature_2m_max:[24.3],temperature_2m_min:[17.5],precipitation_probability_max:[15]}}");
        String report = Protocol.forecast(data);
        assertTrue(report.contains("cielo mayormente despejado"));
        assertTrue(report.contains("18,9"));
        assertTrue(report.contains("15 por ciento"));
        assertTrue(report.endsWith("lluvia, señor."));
        data.getJSONObject("daily").remove("precipitation_probability_max");
        assertTrue(Protocol.forecast(data).contains("suficiente"));
        data.getJSONObject("daily").put("temperature_2m_max",new JSONArray("[1]"));
        assertEquals(Protocol.OFFLINE,Protocol.forecast(data));
    }
}
