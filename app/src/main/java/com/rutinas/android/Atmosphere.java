package com.rutinas.android;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.Consumer;
import android.os.Handler;

final class Atmosphere {
    static final String URL_FORECAST = "https://api.open-meteo.com/v1/forecast?latitude=4.33646&longitude=-74.36378"
        + "&current=temperature_2m,apparent_temperature,weather_code"
        + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=America%2FBogota&forecast_days=1";
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler handler;
    private final Consumer<String> callback;
    private final Runnable timeout = () -> finish(Protocol.OFFLINE);
    private boolean completed;

    Atmosphere(Handler handler, Consumer<String> callback) {
        this.handler = handler;
        this.callback = callback;
    }

    void fetch() {
        handler.postDelayed(timeout, 15000);
        worker.execute(() -> {
            String report = download();
            handler.post(() -> finish(report));
        });
    }

    private void finish(String report) {
        if (completed) return;
        completed = true;
        handler.removeCallbacks(timeout);
        callback.accept(report);
    }

    static String download() {
        HttpURLConnection request = null;
        try {
            request = (HttpURLConnection)new URL(URL_FORECAST).openConnection();
            request.setUseCaches(false);
            request.setConnectTimeout(10000);
            request.setReadTimeout(10000);
            if (request.getResponseCode() != 200) return Protocol.OFFLINE;
            try (InputStream input = request.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (bytes.size() + n > 131072) return Protocol.OFFLINE;
                    bytes.write(buffer, 0, n);
                }
                String json = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
                String today = java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")).toString();
                return Protocol.forecastForDay(json, today);
            }
        } catch (Exception e) {
            return Protocol.OFFLINE;
        } finally {
            if (request != null) request.disconnect();
        }
    }
}
