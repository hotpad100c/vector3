package ml.mypals.vectorthree.fb.shape;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Lines and line strips used to be drawn with their points in world space around the points' centre, ignoring x/y/z.
 * Keyframes without the marker are from then: the centre becomes the position, so they stay where they were.
 */
final class LegacyLines {
    private static final String MARKER = "vector3_points";
    private static final String CHANNELS = "vector3_channels";

    private LegacyLines() {}

    static void mark(JsonObject keyframe) {
        keyframe.addProperty(MARKER, "local");
    }

    static JsonObject upgrade(JsonObject keyframe) {
        if (keyframe.has(MARKER) || !(keyframe.get("shape") instanceof JsonObject original)
                || !(original.get("shapeType") instanceof JsonPrimitive type)
                || !(original.get("points") instanceof JsonArray points) || points.isEmpty()) return keyframe;
        boolean line = type.getAsString().equals("line");
        if (!line && !type.getAsString().equals("line_strip")) return keyframe;

        JsonObject upgraded = keyframe.deepCopy();
        JsonObject shape = upgraded.getAsJsonObject("shape");
        JsonArray moved = shape.getAsJsonArray("points");
        while (line && moved.size() < 2) moved.add(new JsonObject());
        // A line only ever drew its first two points.
        int count = line ? 2 : moved.size();
        // A mount replaced the position with its own, so there only the points were off.
        boolean mounted = shape.has("mount") && !shape.get("mount").isJsonNull();
        for (String axis : new String[]{"x", "y", "z"}) {
            double sum = 0;
            for (int i = 0; i < count; i++) sum += number(moved.get(i).getAsJsonObject(), axis);
            double centre = sum / count;
            for (JsonElement point : moved) {
                point.getAsJsonObject().addProperty(axis, number(point.getAsJsonObject(), axis) - centre);
            }
            if (!mounted) shape.addProperty(axis, centre);
        }
        if (!mounted && upgraded.get(CHANNELS) instanceof JsonArray channels) keyPositionWithPoints(channels);
        return upgraded;
    }

    // The position now carries what the points alone did, so it has to be keyed exactly where they are.
    private static void keyPositionWithPoints(JsonArray channels) {
        JsonPrimitive position = new JsonPrimitive("position");
        channels.remove(position);
        if (channels.contains(new JsonPrimitive("points"))) channels.add(position);
    }

    private static double number(JsonObject json, String field) {
        return json.has(field) ? json.get(field).getAsDouble() : 0;
    }
}
