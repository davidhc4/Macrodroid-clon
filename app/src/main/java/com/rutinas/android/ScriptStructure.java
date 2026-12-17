package com.rutinas.android;

import org.json.*;
import java.util.*;

// Each trigger is a root. A chain of conditions gates the shared profile.
final class ScriptStructure {
    final String id;
    final JSONObject macro, block;
    final List<String> predecessors;

    ScriptStructure(String id, JSONObject macro, JSONObject block, List<String> parents) {
        this.id = id;
        this.macro = macro;
        this.block = block;
        predecessors = parents;
    }

    String getName() { return id; }
    boolean isActive() { return macro.optBoolean("enabled", true); }
    List<String> getPredecessors() { return predecessors; }

    static LogicGraph build(JSONArray macros) {
        List<ScriptStructure> scripts = new ArrayList<>();
        for (int i = 0; i < macros.length(); i++) {
            JSONObject macro = macros.optJSONObject(i);
            String id = macro.optString("id");
            List<String> parents = new ArrayList<>();
            JSONArray triggers = macro.optJSONArray("triggers");
            for (int j = 0; j < triggers.length(); j++) {
                JSONObject event = triggers.optJSONObject(j);
                String key = id + "/event/" + j;
                scripts.add(new ScriptStructure(key, macro, event, Collections.emptyList()));
                parents.add(key);
            }
            JSONArray conditions = macro.optJSONArray("conditions");
            for (int j = 0; j < conditions.length(); j++) {
                String key = id + "/condition/" + j;
                scripts.add(new ScriptStructure(key, macro, conditions.optJSONObject(j), parents));
                parents = Collections.singletonList(key);
            }
            if (!parents.isEmpty()) scripts.add(new ScriptStructure(id, macro, null, parents));
        }
        return LogicGraph.createFromScriptList(scripts);
    }
}
