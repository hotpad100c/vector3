package ml.mypals.vectorthree.fb.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.moulberry.flashback.state.EditorSceneHistory;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;

import java.lang.reflect.Type;
import java.util.List;

/** Saves only the steps around the current one: the whole history can be several times the size of the scene. */
public final class SavedHistory implements JsonSerializer<EditorSceneHistory> {
    public static final int MAX_STEPS = 30;

    @Override
    public JsonElement serialize(EditorSceneHistory history, Type type, JsonSerializationContext context) {
        HistoryWindow.HistoryView view = (HistoryWindow.HistoryView) history;
        List<EditorSceneHistoryEntry> entries = view.vector3$entries();
        int position = view.vector3$position();
        int from = Math.max(0, position - MAX_STEPS), to = Math.min(entries.size(), position + MAX_STEPS);
        JsonArray kept = new JsonArray();
        for (EditorSceneHistoryEntry entry : entries.subList(from, to)) {
            kept.add(context.serialize(entry, EditorSceneHistoryEntry.class));
        }
        JsonObject json = new JsonObject();
        json.add("entries", kept);
        json.addProperty("position", position - from);
        return json;
    }
}
