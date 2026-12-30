package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import ml.mypals.vectorthree.fb.clips.ClipKeyframeType;
import ml.mypals.vectorthree.fb.prefab.PrefabGroup;
import ml.mypals.vectorthree.fb.prefab.PrefabGroups;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class GroupTools {
    private GroupTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("create_group",
                "Groups the keyframes of some tracks (default: every track except Clips) between from and to (inclusive) into a named timeline group: "
                        + "a coloured bar the user can drag, rename or ungroup. A keyframe belongs to at most one group, so keyframes already in "
                        + "another group move to the new one (the result lists which groups lost keyframes). The bar colour comes from the group id.",
                Schema.object().string("name", "Group name", true).integers("tracks", "Track indices, default all", false)
                        .integer("from", "First tick, default 0", false).integer("to", "Last tick, default the end", false),
                args -> ClientThread.call(() -> create(args)));
        tools.add("list_groups", "Lists the timeline groups: id, name, first and last tick, and the ticks they hold on each track.",
                Schema.object(), args -> ClientThread.call(GroupTools::list));
        tools.add("rename_group", "Renames a group (by id or name).",
                Schema.object().string("group", "Group id or name", true).string("name", "New name", true),
                args -> ClientThread.call(() -> rename(args)));
        tools.add("move_group", "Moves every keyframe of a group by offset ticks, like dragging its bar. One undo step.",
                Schema.object().string("group", "Group id or name", true).integer("offset", "Ticks, may be negative", true),
                args -> ClientThread.call(() -> move(args)));
        tools.add("delete_group", "Ungroups a group, keeping its keyframes; with delete_keyframes true, removes the keyframes too (one undo step).",
                Schema.object().string("group", "Group id or name", true).bool("delete_keyframes", "Default false", false),
                args -> ClientThread.call(() -> delete(args)));
    }

    private static ToolResult create(Args args) {
        String name = args.string("name");
        int from = args.integer("from", 0), to = args.integer("to", Integer.MAX_VALUE);
        return ToolResult.json(Editor.write(scene -> {
            List<Integer> indices = new ArrayList<>();
            if (args.has("tracks")) {
                for (int index : args.integers("tracks")) {
                    Editor.track(scene, index);
                    indices.add(index);
                }
            } else {
                for (int i = 0; i < scene.keyframeTracks.size(); i++) {
                    if (scene.keyframeTracks.get(i).keyframeType != ClipKeyframeType.INSTANCE) indices.add(i);
                }
            }
            List<SelectedKeyframes> selection = new ArrayList<>();
            Set<String> takenFrom = new LinkedHashSet<>();
            int count = 0;
            for (int index : indices) {
                KeyframeTrack track = scene.keyframeTracks.get(index);
                IntOpenHashSet ticks = new IntOpenHashSet();
                for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.subMap(from, true, to, true).entrySet()) {
                    ticks.add((int) entry.getKey());
                    String previous = PrefabGroups.groupOf(entry.getValue());
                    PrefabGroup owner = previous == null ? null : PrefabGroups.groups(scene).get(previous);
                    if (owner != null) takenFrom.add(owner.name());
                }
                if (ticks.isEmpty()) continue;
                count += ticks.size();
                selection.add(new SelectedKeyframes(track.keyframeType, index, ticks));
            }
            if (selection.isEmpty()) throw new ToolException("No keyframes between ticks " + from + " and " + to + " on those tracks");
            PrefabGroups.create(scene, name, selection);
            SelectedKeyframes first = selection.getFirst();
            String id = PrefabGroups.groupOf(scene.keyframeTracks.get(first.trackIndex()).keyframesByTick
                    .get(first.keyframeTicks().iterator().nextInt()));
            JsonObject json = describe(find(scene, id));
            json.addProperty("keyframes", count);
            JsonArray taken = new JsonArray();
            takenFrom.forEach(taken::add);
            if (!taken.isEmpty()) json.add("took_keyframes_from", taken);
            return json;
        }));
    }

    private static ToolResult list() {
        return ToolResult.json(Editor.read(scene -> {
            JsonArray list = new JsonArray();
            for (PrefabGroups.Span span : PrefabGroups.spans(scene)) list.add(describe(span));
            return list;
        }));
    }

    private static JsonObject describe(PrefabGroups.Span span) {
        JsonObject json = new JsonObject();
        json.addProperty("id", span.group().id());
        json.addProperty("name", span.group().name());
        json.addProperty("first_tick", span.firstTick());
        json.addProperty("last_tick", span.lastTick());
        JsonObject tracks = new JsonObject();
        span.members().forEach((index, ticks) -> {
            JsonArray list = new JsonArray();
            ticks.forEach((int tick) -> list.add(tick));
            tracks.add(String.valueOf(index), list);
        });
        json.add("tracks", tracks);
        return json;
    }

    private static PrefabGroups.Span find(EditorScene scene, String key) {
        List<PrefabGroups.Span> named = new ArrayList<>();
        for (PrefabGroups.Span span : PrefabGroups.spans(scene)) {
            if (span.group().id().equals(key)) return span;
            if (span.group().name().equals(key)) named.add(span);
        }
        if (named.size() == 1) return named.getFirst();
        if (named.isEmpty()) throw new ToolException("No group " + key + ". Use list_groups.");
        throw new ToolException(named.size() + " groups are called " + key + "; use the id from list_groups");
    }

    private static ToolResult rename(Args args) {
        String name = args.string("name");
        return ToolResult.json(Editor.write(scene -> {
            PrefabGroups.Span span = find(scene, args.string("group"));
            PrefabGroups.rename(scene, span.group(), name);
            return describe(find(scene, span.group().id()));
        }));
    }

    private static ToolResult move(Args args) {
        int offset = args.integer("offset");
        return ToolResult.json(Editor.write(scene -> {
            PrefabGroups.Span span = find(scene, args.string("group"));
            scene.push(PrefabGroups.move(scene, span, offset));
            return describe(find(scene, span.group().id()));
        }));
    }

    private static ToolResult delete(Args args) {
        boolean keyframes = args.bool("delete_keyframes", false);
        Editor.history(scene -> {
            PrefabGroups.Span span = find(scene, args.string("group"));
            if (keyframes) scene.push(PrefabGroups.delete(scene, span));
            else PrefabGroups.dissolve(scene, span);
        });
        return ToolResult.text(keyframes ? "Group and its keyframes deleted" : "Ungrouped; keyframes kept");
    }
}
