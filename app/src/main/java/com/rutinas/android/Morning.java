package com.rutinas.android;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

final class Morning {
    static final String TITLE = "A.R.I.S. Morning Protocol";
    static final String MAIL = "A.R.I.S. Intelligence - Mail Monitor";
    static final String COUNT = "var:" + Protocol.COUNT;
    private final Engine engine;
    private final Context context;
    private final SharedPreferences store;
    private final Handler handler;
    private final PowerManager.WakeLock wake;
    private final AudioManager audio;
    private final AudioAttributes attributes = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private final AudioFocusRequest focus;
    private TextToSpeech speech;
    private Runnable next;
    private String utterance;
    private long lastAlarm = -60000;
    private boolean checking, snoozed, testing, busy;
    private int generation;
    private final Runnable timeout = () -> stop("Tiempo de espera de voz agotado");
    private final Runnable verify = this::verifyAlarm;

    Morning(Engine engine) {
        this.engine = engine;
        context = engine.context;
        store = engine.store;
        handler = engine.handler;
        wake = context.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Rutinas:Morning");
        wake.setReferenceCounted(false);
        audio = context.getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).setOnAudioFocusChangeListener(change -> {
                if (change < 0 && busy) stop("Lectura interrumpida por otro audio");
            }, handler).build();
    }

    boolean armed() { return store.getBoolean("morning", false); }
    boolean running() { return busy || checking; }
    int count() { return store.getInt(COUNT, 0); }
    void log(String line) { engine.record("A.R.I.S.", line); }

    void clockEvent(Protocol.Clock kind, boolean removed) {
        if (!armed() || !engine.active()) return;
        if (kind == Protocol.Clock.SNOOZE && !removed) {
            if (checking) snoozed = true;
            log("Reloj · Posponer detectado");
            return;
        }
        if (kind != Protocol.Clock.ALARM) {
            if (removed) log("Reloj · Aviso descartado por el filtro de título");
            return;
        }
        if (!removed) {
            log("Reloj · Alarma activa");
            return;
        }
        if (running() || SystemClock.elapsedRealtime() - lastAlarm < 15000) {
            log("Awakening · Evento duplicado omitido");
            return;
        }
        checking = true;
        snoozed = false;
        wake.acquire(10000);
        log("Awakening · Alarma eliminada. Comprobando aplazamiento en 2 s");
        handler.postDelayed(verify, 2000);
    }

    private void verifyAlarm() {
        checking = false;
        if (!engine.active() || !armed()) { stop("Protocolo pausado"); return; }
        switch (Protocol.decide(NotificationEvents.clockState(), snoozed)) {
            case UNKNOWN: stop("Awakening · Sin conexión al Reloj. Lectura omitida"); return;
            case SNOOZED: stop("Awakening · Alarma pospuesta. Lectura omitida"); return;
            case RINGING: stop("Awakening · Sigue sonando una alarma"); return;
            case STOPPED:
                lastAlarm = SystemClock.elapsedRealtime();
                start(false);
        }
    }

    void start(boolean preview) {
        if (running()) { log("Ya hay una comprobación o lectura en curso"); return; }
        busy = true;
        testing = preview;
        int token = ++generation;
        wake.acquire(210000);
        log(preview ? "Prueba manual iniciada" : "Awakening · Alarma detenida. Informe iniciado");
        handler.postDelayed(timeout, 15000);
        try {
            speech = new TextToSpeech(context, status -> handler.post(() -> {
                if (token != generation) return;
                if (status != TextToSpeech.SUCCESS) { stop("Error al iniciar la voz de Android"); return; }
                try { prepare(); }
                catch (RuntimeException e) { stop("Error al configurar la voz de Android"); }
            }));
        } catch (RuntimeException e) { stop("Motor de voz no disponible"); }
    }

    private void prepare() {
        if (speech.setLanguage(new Locale("es","ES")) < 0) {
            stop("Instala una voz en español en Android");
            return;
        }
        List<Voice> voices = new ArrayList<>();
        Set<Voice> available = speech.getVoices();
        if (available != null) for (Voice voice : available) {
            if ("es-ES".equalsIgnoreCase(voice.getLocale().toLanguageTag()) &&
                !voice.isNetworkConnectionRequired() && (voice.getFeatures()==null || !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))
                voices.add(voice);
        }
        voices.sort(Comparator.comparing(Voice::getName));
        JSONArray names = new JSONArray();
        for (Voice voice : voices) names.put(voice.getName());
        store.edit().putString("voices", names.toString()).apply();
        String choice = store.getString("voice", "");
        Voice selected = voices.size()>=7 ? voices.get(6) : null;
        for (Voice voice : voices) if (voice.getName().equals(choice)) selected = voice;
        if (selected == null && !voices.isEmpty()) selected = voices.get(0);
        if (selected != null) speech.setVoice(selected);
        Voice assigned = speech.getVoice();
        log("Voz · " + (assigned == null ? "Predeterminada" : assigned.getName()));
        speech.setPitch(0.8f);
        speech.setSpeechRate(0.9f);
        speech.setAudioAttributes(attributes);
        speech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) { handler.post(() -> complete(id, true)); }
            @Override public void onError(String id) { handler.post(() -> complete(id, false)); }
            @Override public void onStop(String id, boolean interrupted) { onError(id); }
        });
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            stop("Volumen multimedia en cero. Se conserva el contador");
            return;
        }
        say(greeting(), this::atmosphere);
    }

    private void say(String message, Runnable after) {
        handler.removeCallbacks(timeout);
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            stop("Android denegó el foco de audio");
            return;
        }
        next = after;
        utterance = UUID.randomUUID().toString();
        handler.postDelayed(timeout, 60000);
        if (speech.speak(message, TextToSpeech.QUEUE_ADD, null, utterance) == TextToSpeech.ERROR)
            stop("Falló la síntesis de voz");
    }

    private void complete(String id, boolean ok) {
        if (!busy || !id.equals(utterance)) return;
        handler.removeCallbacks(timeout);
        utterance = null;
        audio.abandonAudioFocusRequest(focus);
        if (!ok) { stop("Lectura interrumpida"); return; }
        try { next.run(); }
        catch (RuntimeException e) { stop("Fallo al continuar el informe"); }
    }

    private String greeting() {
        String name = store.getString("salutation","").trim();
        String date = new SimpleDateFormat("h 'y' mm 'minutos. Hoy es' EEEE, d 'de' MMMM", new Locale("es","ES")).format(new Date());
        String text = "Buenos días, señor" + (name.isEmpty() ? "" : " " + name)
            + ". Protocolo de despertar iniciado. Son las " + date + ". ";
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null) return text;
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE,0);
        if (level >= 0 && scale > 0)
            text += "Su dispositivo dispone actualmente de un " + Math.round(100f*level/scale) + " por ciento de carga. ";
        if (battery.hasExtra(BatteryManager.EXTRA_TEMPERATURE))
            text += "La temperatura de la batería es de " + Protocol.number(battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0)/10.0)
                + " grados centígrados. ";
        String status;
        switch (battery.getIntExtra(BatteryManager.EXTRA_STATUS,0)) {
            case BatteryManager.BATTERY_STATUS_CHARGING: status="cargando"; break;
            case BatteryManager.BATTERY_STATUS_FULL: status="carga completa"; break;
            case BatteryManager.BATTERY_STATUS_DISCHARGING: status="descargando"; break;
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: status="conectado sin cargar"; break;
            default: status="desconocido";
        }
        return text + "Estado energético actual, " + status + ".";
    }

    private void atmosphere() {
        log("Chronos y Pulse · Lectura completada");
        int token = generation;
        new Atmosphere(handler, report -> {
            if (token != generation) return;
            log(report.equals(Protocol.OFFLINE) ? "Atmosphere · Pronóstico no disponible" : "Atmosphere · Pronóstico recibido");
            say(report, this::intelligence);
        }).fetch();
    }

    private void intelligence() {
        if (!engine.hasMailMonitor()) {
            log("Intelligence · Monitor de Gmail inactivo");
            soundtrack();
            return;
        }
        int spoken = count();
        String message = spoken==0 && !NotificationEvents.connected()
            ? "Señor, el acceso a notificaciones está desconectado. No puedo confirmar sus avisos de Gmail."
            : Protocol.report(spoken);
        long epoch = store.getLong("mailReset",0);
        say(message, () -> {
            if (!testing && epoch == store.getLong("mailReset",0))
                store.edit().putInt(COUNT, Protocol.remaining(count(), spoken)).apply();
            log("Intelligence · " + spoken + " avisos leídos" + (testing ? " en prueba, contador intacto" : ""));
            soundtrack();
        });
    }

    private void soundtrack() {
        String id = store.getString("playlist", "");
        if (!testing && !id.isEmpty()) {
            try { music(id); }
            catch (RuntimeException e) { log("Soundtrack · Revisa YouTube Music y los permisos"); }
        }
        stop(testing ? "Prueba terminada" : "Informe completado");
    }

    private void music(String id) {
        String app = "com.google.android.apps.youtube.music";
        Uri uri = Uri.parse("https://music.youtube.com/playlist").buildUpon().appendQueryParameter("list",id).build();
        try {
            MediaSessionManager manager = context.getSystemService(MediaSessionManager.class);
            ComponentName listener = new ComponentName(context, NotificationEvents.class);
            for (MediaController controller : manager.getActiveSessions(listener)) {
                PlaybackState state = controller.getPlaybackState();
                if (app.equals(controller.getPackageName()) && state != null &&
                    (state.getActions() & PlaybackState.ACTION_PLAY_FROM_URI) != 0) {
                    controller.getTransportControls().playFromUri(uri,null);
                    log("Soundtrack · Petición enviada a YouTube Music");
                    break;
                }
            }
        } catch (SecurityException e) { log("Soundtrack · Sin acceso a la sesión multimedia"); }
        Intent open = new Intent(Intent.ACTION_VIEW,uri).setPackage(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (open.resolveActivity(context.getPackageManager()) == null) open.setPackage(null);
        if (!engine.notifications.areNotificationsEnabled()) { log("Soundtrack · Avisos desactivados"); return; }
        PendingIntent action = PendingIntent.getActivity(context, 3, open, PendingIntent.FLAG_IMMUTABLE);
        engine.notifications.notify(13, new Notification.Builder(context,"runs")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("A.R.I.S. · Soundtrack")
            .setContentText("Abrir playlist en YouTube Music").setAutoCancel(true).setContentIntent(action).build());
    }

    void stop(String reason) {
        ++generation;
        busy = checking = false;
        utterance = null;
        next = null;
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(verify);
        if (speech != null) {
            speech.stop();
            speech.shutdown();
            speech = null;
        }
        audio.abandonAudioFocusRequest(focus);
        if (wake.isHeld()) wake.release();
        log(reason);
    }
}
