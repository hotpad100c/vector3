package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.type.ImString;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import ml.mypals.vectorthree.core.timeline.TrackGroup;
import ml.mypals.vectorthree.core.timeline.TrackRows;
import net.minecraft.client.resources.language.I18n;

import java.util.List;
import java.util.Map;

public final class TrackGroupHeaders {
    private static final ImString name = new ImString(128);

    private TrackGroupHeaders() {}

    public static void draw(TrackRows rows, float panelX, float panelY, float rowsTop, float right) {
        float lineHeight = TrackLayout.lineHeight();
        ImDrawList drawList = ImGui.getWindowDrawList();
        for (Map.Entry<String, Integer> header : rows.headers().entrySet()) {
            TrackGroup group = TrackGroups.find(Timeline.scene(), header.getKey());
            if (group == null) continue;
            float top = rowsTop + header.getValue() * lineHeight;
            int colour = TrackTimeline.groupColour(group.id());
            drawList.addRectFilled(panelX, top, right, top + lineHeight, tint(colour, 0x38));
            int shown = group.collapsed() ? 0 : rows.members(group.id()).size();
            drawList.addRectFilled(panelX, top, panelX + 2, top + (1 + shown) * lineHeight, tint(colour, 0xD0));
            ImGui.pushID(group.id());
            header(rows, group, panelX, panelY + 6 + header.getValue() * lineHeight, right);
            ImGui.popID();
        }
    }

    private static void header(TrackRows rows, TrackGroup group, float panelX, float textY, float right) {
        float size = ImGui.getTextLineHeight(), spacing = ImGui.getStyle().getItemSpacingX();
        ImDrawList drawList = ImGui.getWindowDrawList();
        ImGui.setCursorScreenPos(panelX + 2, textY);
        ImGui.textDisabled("\ue945");
        if (ImGui.isItemClicked(0)) TrackReorder.grab(group.id());
        float arrowX = ImGui.getItemRectMaxX(), optionsX = right - (size + spacing) * 3;

        ImGui.setCursorScreenPos(arrowX, textY);
        boolean toggled = ImGui.invisibleButton("##toggle", Math.max(1, optionsX - spacing - arrowX), size);
        boolean menu = ImGui.isItemClicked(1);
        if (ImGui.isItemHovered()) {
            drawList.addRectFilled(arrowX, textY, optionsX - spacing, textY + size, 0x20FFFFFF, 3);
        }
        float middle = size / 2, reach = size * 0.28f, centreX = arrowX + middle, centreY = textY + middle;
        if (group.collapsed()) {
            drawList.addTriangleFilled(centreX - reach * 0.6f, centreY - reach, centreX - reach * 0.6f, centreY + reach,
                    centreX + reach, centreY, -1);
        } else {
            drawList.addTriangleFilled(centreX - reach, centreY - reach * 0.6f, centreX, centreY + reach,
                    centreX + reach, centreY - reach * 0.6f, -1);
        }
        drawList.pushClipRect(arrowX, textY - 2, optionsX - spacing, textY + size + 2, true);
        drawList.addText(arrowX + size + 2, textY, -1, group.name() + "  (" + rows.members(group.id()).size() + ")");
        drawList.popClipRect();

        ImGui.setCursorScreenPos(optionsX, textY);
        menu |= ImGui.invisibleButton("##options", size, size) || ImGui.isItemClicked(1);
        drawList.addText(optionsX - 2, textY, -1, "\ue5d2");
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.track_group.options"));

        if (menu) {
            name.set(group.name());
            ImGui.openPopup("##vector3TrackGroup");
        }
        if (ImGui.beginPopup("##vector3TrackGroup")) {
            menu(rows, group);
            ImGui.endPopup();
        }
        if (toggled) TrackLayout.setCollapsed(group.id(), !group.collapsed());
    }

    private static void menu(TrackRows rows, TrackGroup group) {
        EditorScene scene = Timeline.scene();
        if (ImGui.inputText(I18n.get("vector3.track_group.name"), name) && !name.get().isBlank()) {
            Timeline.upgradeToSceneWrite();
            TrackGroups.update(Timeline.scene(), group.id(), value -> value.withName(name.get().trim()));
            Timeline.state().markDirty();
        }
        List<KeyframeTrack> joining = scene.keyframeTracks.stream().filter(track -> TrackSelection.contains(track)
                && TrackGroups.groupable(track) && !group.id().equals(TrackGroups.tag(track))).toList();
        if (!joining.isEmpty() && ImGui.menuItem(I18n.get("vector3.track_group.add_selected", joining.size()))) {
            assign(joining, group.id());
        }
        if (!group.collapsed() && ImGui.menuItem(I18n.get("vector3.track_group.select"))) {
            Timeline.clearKeyframeSelection();
            TrackSelection.replace(rows.members(group.id()).stream().map(scene.keyframeTracks::get).toList());
        }
        if (ImGui.menuItem(I18n.get("vector3.track_group.dissolve"))) {
            Timeline.upgradeToSceneWrite();
            TrackGroups.dissolve(Timeline.scene(), group.id());
            Timeline.state().markDirty();
        }
    }

    public static void trackItems(int trackIndex) {
        EditorScene scene = Timeline.scene();
        KeyframeTrack clicked = scene.keyframeTracks.get(trackIndex);
        List<KeyframeTrack> targets = (TrackSelection.contains(clicked)
                ? scene.keyframeTracks.stream().filter(TrackSelection::contains) : List.of(clicked).stream())
                .filter(TrackGroups::groupable).toList();
        if (targets.isEmpty()) return;
        ImGui.separator();
        if (ImGui.menuItem(I18n.get("vector3.track_group.create", targets.size()))) {
            Timeline.upgradeToSceneWrite();
            TrackGroups.create(Timeline.scene(), I18n.get("vector3.track_group.default_name",
                    TrackGroups.all(Timeline.scene()).size() + 1), targets);
            Timeline.state().markDirty();
        }
        TrackRows rows = TrackGroups.rows(scene);
        if (!rows.headers().isEmpty() && ImGui.beginMenu(I18n.get("vector3.track_group.add"))) {
            for (String id : rows.headers().keySet()) {
                boolean inside = targets.stream().allMatch(track -> id.equals(TrackGroups.tag(track)));
                if (ImGui.menuItem(TrackGroups.find(scene, id).name() + "###" + id, "", inside)) assign(targets, id);
            }
            ImGui.endMenu();
        }
        if (targets.stream().anyMatch(track -> TrackGroups.groupOf(scene, track) != null)
                && ImGui.menuItem(I18n.get("vector3.track_group.leave"))) {
            assign(targets, null);
        }
        ImGui.separator();
    }

    private static void assign(List<KeyframeTrack> tracks, String group) {
        Timeline.upgradeToSceneWrite();
        TrackGroups.assign(tracks, group);
        Timeline.state().markDirty();
    }

    public static void drawBars(ImDrawList drawList, TrackRows rows, float x, float rowsTop, float lineHeight) {
        float left = x + Timeline.middleX();
        for (Map.Entry<String, Integer> header : rows.headers().entrySet()) {
            TrackGroup group = TrackGroups.find(Timeline.scene(), header.getKey());
            if (group == null) continue;
            float top = rowsTop + header.getValue() * lineHeight;
            drawList.addRectFilled(left, top, x + Timeline.width(), top + lineHeight,
                    tint(TrackTimeline.groupColour(group.id()), group.collapsed() ? 0x38 : 0x20));
            if (!group.collapsed()) continue;
            IntSet drawn = new IntOpenHashSet();
            for (boolean enabled : new boolean[]{true, false}) {
                for (int index : rows.members(group.id())) {
                    KeyframeTrack track = Timeline.scene().keyframeTracks.get(index);
                    if (track.enabled == enabled) drawMarks(drawList, track, x, top + lineHeight / 2, drawn);
                }
            }
        }
    }

    private static void drawMarks(ImDrawList drawList, KeyframeTrack track, float x, float middle, IntSet drawn) {
        float size = Timeline.keyframeSize() * 0.5f, right = x + Timeline.width();
        int colour = track.enabled ? 0xE0FFFFFF : 0x60FFFFFF;
        for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
            int offset = Timeline.xOf(entry.getKey());
            float at = x + offset, width = entry.getValue().getCustomWidthInTicks();
            if (at - size > right) break;
            if (width > 0) {
                float end = x + Timeline.xOf(entry.getKey() + Math.round(width));
                if (end >= x) drawList.addRectFilled(at, middle - size / 2, Math.max(at + 1, end), middle + size / 2, tint(colour, 0x60));
            }
            if (at + size < x + Timeline.middleX() || !drawn.add(offset)) continue;
            drawList.addQuadFilled(at, middle - size, at + size, middle, at, middle + size, at - size, middle, colour);
        }
    }

    private static int tint(int colour, int alpha) {
        return colour & 0x00FFFFFF | alpha << 24;
    }
}
