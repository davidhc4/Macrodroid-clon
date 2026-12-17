package com.rutinas.android;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;

public final class MainActivity extends Activity {
    private Engine engine;
    private LinearLayout content;
    private int page;
    private final String[] pages = {"Inicio", "Macros", "Plantillas", "Ajustes"};
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            engine.dispatch(Intent.ACTION_POWER_CONNECTED.equals(intent.getAction()) ? 1 : 2);
            if (page == 0) show(0);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        engine = new Engine(this);
        show(0);
        IntentFilter filter = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(power, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(power, filter);
        }
    }

    @Override protected void onDestroy() {
        unregisterReceiver(power);
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private void label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xfff4eee8);
        view.setTextSize(size);
        view.setPadding(0, dp(8), 0, dp(8));
        if (size >= 20) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(view);
    }

    private Button button(String title, Runnable action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(title);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private void show(int destination) {
        page = destination;
        LinearLayout root = column();
        int background = engine.store.getBoolean("amoled", false) ? 0xff000000 : 0xff201a22;
        root.setBackgroundColor(background);
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        ScrollView scroll = new ScrollView(this);
        content = column();
        content.setPadding(dp(22), dp(18), dp(22), dp(18));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout navigation = new LinearLayout(this);
        for (int i = 0; i < pages.length; i++) {
            int index = i;
            Button tab = button(pages[i], () -> show(index));
            tab.setTextColor(i == page ? 0xffffb788 : 0xffeee5ee);
            tab.setPadding(0, 0, 0, 0);
            navigation.addView(tab, new LinearLayout.LayoutParams(0, dp(56), 1));
        }
        root.addView(navigation);
        setContentView(root);
        label(page == 0 ? "Rutinas" : pages[page], 34);
        switch (page) {
            case 0:
                content.addView(button("Crear macro", () -> edit(-1, null)));
                label("Actividad reciente", 22);
                JSONArray log = engine.read("log");
                if (log.length() == 0) label("Aún no hay ejecuciones.", 16);
                for (int i = 0; i < log.length(); i++) label(log.optString(i), 16);
                break;
            case 1:
                content.addView(button("Nueva macro", () -> edit(-1, null)));
                JSONArray macros = engine.read("macros");
                if (macros.length() == 0) label("Guarda una macro o empieza con una plantilla.", 16);
                for (int i = 0; i < macros.length(); i++) {
                    JSONObject macro = macros.optJSONObject(i);
                    int index = i;
                    label(macro.optString("name"), 22);
                    label(Engine.TRIGGERS[macro.optInt("trigger")] + " → " + Engine.ACTIONS[macro.optInt("action")], 16);
                    Switch enabled = new Switch(this);
                    enabled.setText("Activa");
                    enabled.setChecked(macro.optBoolean("enabled"));
                    enabled.setOnCheckedChangeListener((view, checked) -> {
                        try { macro.put("enabled", checked); } catch (JSONException e) { throw new IllegalStateException(e); }
                        persist(index, macro);
                    });
                    content.addView(enabled);
                    content.addView(button("Editar", () -> edit(index, macro)));
                    content.addView(button("Probar", () -> run(macro)));
                }
                break;
            case 2:
                template("Aviso de carga", "Notifica cuando conectas el cargador.", 1, 0);
                template("Aviso al desconectar", "Vibra cuando desconectas el cargador.", 2, 1);
                break;
            case 3:
                Switch amoled = new Switch(this);
                amoled.setText("Negro AMOLED");
                amoled.setChecked(engine.store.getBoolean("amoled", false));
                amoled.setOnCheckedChangeListener((view, checked) -> {
                    engine.store.edit().putBoolean("amoled", checked).apply();
                    show(3);
                });
                content.addView(amoled);
                label("Historial de ejecuciones", 22);
                for (int limit : new int[]{20, 50, 100}) {
                    content.addView(button(limit + " entradas" + (engine.store.getInt("limit", 20) == limit ? " ✓" : ""), () -> {
                        JSONArray history = engine.read("log");
                        while (history.length() > limit) history.remove(history.length() - 1);
                        engine.store.edit().putInt("limit", limit).putString("log", history.toString()).apply();
                        show(3);
                    }));
                }
                break;
        }
    }

    private void template(String name, String description, int trigger, int action) {
        label(name, 22);
        label(description, 16);
        content.addView(button("Usar plantilla", () -> edit(-1, macro(name, description, trigger, action, 0, true))));
    }

    private JSONObject macro(String name, String message, int trigger, int action, int condition, boolean enabled) {
        try {
            return new JSONObject().put("name", name).put("message", message).put("trigger", trigger)
                .put("action", action).put("condition", condition).put("enabled", enabled);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private Spinner choice(LinearLayout parent, String title, String[] options, int index) {
        TextView label = new TextView(this);
        label.setText(title);
        label.setPadding(0, dp(12), 0, dp(4));
        parent.addView(label);
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(index);
        parent.addView(spinner);
        return spinner;
    }

    private void edit(int index, JSONObject initial) {
        JSONObject existing = initial == null ? new JSONObject() : initial;
        LinearLayout fields = column();
        fields.setPadding(dp(22), 0, dp(22), dp(12));
        EditText name = new EditText(this);
        name.setHint("Nombre de la macro");
        name.setSingleLine();
        name.setText(existing.optString("name"));
        fields.addView(name);
        Spinner trigger = choice(fields, "Disparador", Engine.TRIGGERS, existing.optInt("trigger"));
        Spinner action = choice(fields, "Acción", Engine.ACTIONS, existing.optInt("action"));
        Spinner condition = choice(fields, "Restricción", Engine.CONDITIONS, existing.optInt("condition"));
        EditText message = new EditText(this);
        message.setHint("Mensaje de la notificación");
        message.setText(existing.optString("message"));
        fields.addView(message);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(fields);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle(index < 0 ? "Nueva macro" : "Editar macro").setView(scroll)
            .setNegativeButton("Cancelar", null).setPositiveButton("Guardar", null);
        if (index >= 0) builder.setNeutralButton("Eliminar", (dialog, which) ->
            new AlertDialog.Builder(this).setMessage("¿Eliminar esta macro?")
                .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar", (confirm, selected) -> {
                    persist(index, null);
                    show(1);
                }).show());
        AlertDialog dialog = builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError("Escribe un nombre");
                return;
            }
            int selectedAction = action.getSelectedItemPosition();
            persist(index, macro(title, message.getText().toString(), trigger.getSelectedItemPosition(),
                selectedAction, condition.getSelectedItemPosition(), existing.optBoolean("enabled", true)));
            dialog.dismiss();
            show(1);
            if (selectedAction == 0) notificationPermission();
        });
    }

    private void persist(int index, JSONObject macro) {
        JSONArray macros = engine.read("macros");
        try {
            if (index < 0) macros.put(macro);
            else if (macro == null) macros.remove(index);
            else macros.put(index, macro);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        engine.store.edit().putString("macros", macros.toString()).apply();
    }

    private boolean notificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            return false;
        }
        return true;
    }

    private void run(JSONObject macro) {
        if (macro.optInt("action") == 0 && !notificationPermission()) return;
        Toast.makeText(this, engine.run(macro), Toast.LENGTH_SHORT).show();
    }
}
