package ml.mypals.vectorthree.fb.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import imgui.moulberry90.type.ImString;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.core.shape.ShapeTimelineSelection;
import ml.mypals.vectorthree.fb.Editors;
import ml.mypals.vectorthree.fb.shape.ShapeCommands;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframe;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframeType;
import ml.mypals.vectorthree.fb.timeline.Timeline;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import ml.mypals.vectorthree.mc.shape.entity.ShapeEntities;
import ml.mypals.vectorthree.mixin.flashback.ReplayUIAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class SceneWindow {
    private static final PersistentWindow WINDOW = new PersistentWindow("vector3_scene");
    private static final ImString search = new ImString("", 128);
    private static boolean terrainSelected;
    private static String pendingDuplicate;

    private SceneWindow() {}

    public static void renderMenuItem() {
        if (ImGui.menuItem(I18n.get("vector3.scene.title"), "", WINDOW.isOpen())) WINDOW.toggle();
    }

    public static void render() {
        if (!WINDOW.isOpen()) return;
        ImGui.setNextWindowSize(320, 480, ImGuiCond.FirstUseEver);
        if (ImGui.begin(WINDOW.title(I18n.get("vector3.scene.title")), WINDOW.open())) {
            ImGui.setNextItemWidth(-1);
            ImGui.inputTextWithHint("##scene_search", I18n.get("vector3.scene.search"), search);
            if (ImGui.beginChild("##scene_tree", 0, 0, true)) {
                String filter = search.get().trim().toLowerCase(Locale.ROOT);
                ClientLevel level = Minecraft.getInstance().level;
                if (level == null) ImGui.textDisabled(I18n.get("vector3.scene.empty"));
                else {
                    renderTerrain(level, filter);
                    renderEntities(level, filter);
                    renderShapes(filter);
                }
            }
            ImGui.endChild();
        }
        ImGui.end();
        WINDOW.sync();
    }

    private static void renderTerrain(ClientLevel level, String filter) {
        String label = I18n.get("vector3.scene.terrain") + "  (" + level.dimension().identifier() + ")";
        if (!matches(label, filter)) return;
        if (!ImGui.collapsingHeader(I18n.get("vector3.scene.group.terrain") + "###scene_terrain", ImGuiTreeNodeFlags.DefaultOpen)) return;
        String selectedShape = Editors.GIZMO_EDITOR.selectedShapeId();
        boolean selected = terrainSelected && selectedShape == null && ReplayUI.getSelectedEntity() == null;
        if (ImGui.selectable(label + "###scene_terrain_item", selected)) selectTerrain();
    }

    private static void renderEntities(ClientLevel level, String filter) {
        Minecraft minecraft = Minecraft.getInstance();
        List<Entity> entities = new ArrayList<>();
        // The local player is Flashback's replay camera, and projected entities are listed as shapes.
        for (Entity entity : level.entitiesForRendering()) {
            if (entity == minecraft.player || ShapeEntities.shapeOf(entity.getUUID()) != null) continue;
            if (matches(describe(entity), filter) || entity.getStringUUID().startsWith(filter)) entities.add(entity);
        }
        entities.sort(Comparator.comparing(SceneWindow::describe));
        String header = I18n.get("vector3.scene.group.entities", entities.size()) + "###scene_entities";
        if (!ImGui.collapsingHeader(header, ImGuiTreeNodeFlags.DefaultOpen)) return;
        if (entities.isEmpty()) ImGui.textDisabled(I18n.get("vector3.scene.none"));
        for (Entity entity : entities) {
            boolean selected = ReplayUI.isEntitySelected(entity.getUUID());
            if (ImGui.selectable(describe(entity) + "###" + entity.getStringUUID(), selected)) selectEntity(entity);
            if (ImGui.isItemHovered()) ImGui.setTooltip(entity.getStringUUID());
        }
    }

    private static void renderShapes(String filter) {
        Map<String, String> shapes = new LinkedHashMap<>();
        for (Map.Entry<String, ShapeState> entry : sceneShapes().entrySet()) {
            String label = shapeLabel(entry.getKey(), entry.getValue());
            if (matches(label, filter) || entry.getKey().toLowerCase(Locale.ROOT).contains(filter)) shapes.put(entry.getKey(), label);
        }
        String header = I18n.get("vector3.scene.group.shapes", shapes.size()) + "###scene_shapes";
        if (!ImGui.collapsingHeader(header, ImGuiTreeNodeFlags.DefaultOpen)) return;
        if (shapes.isEmpty()) ImGui.textDisabled(I18n.get("vector3.scene.none"));
        String selectedShape = Editors.GIZMO_EDITOR.selectedShapeId();
        shapes.forEach((shapeId, label) -> {
            if (ImGui.selectable(label + "###" + shapeId, shapeId.equals(selectedShape))) selectShape(shapeId);
            if (ImGui.isItemHovered()) ImGui.setTooltip(shapeId);
            if (ImGui.beginPopupContextItem("##shape_menu_" + shapeId)) {
                if (ImGui.menuItem(I18n.get("vector3.scene.duplicate"))) pendingDuplicate = shapeId;
                ImGui.endPopup();
            }
        });
        if (pendingDuplicate != null) {
            duplicate(pendingDuplicate);
            pendingDuplicate = null;
        }
    }

    private static void duplicate(String shapeId) {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) return;
        String copyId = null;
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            ShapeCommands.Duplicate copy = ShapeCommands.duplicate(scene, Set.of(shapeId));
            if (copy == null) return;
            scene.push(copy.entry());
            KeyframeTrack track = scene.keyframeTracks.get(copy.selection().getFirst().trackIndex());
            if (track.keyframesByTick.firstEntry().getValue() instanceof ShapeKeyframe shape) copyId = shape.value.shapeId();
        } finally {
            state.release(stamp);
        }
        state.markDirty();
        Timeline.selected().clear();
        Timeline.setEditing(-1, -1);
        if (copyId != null) selectShape(copyId);
    }

    // Shapes come from the keyframes, so ones that aren't active at the playhead are listed too.
    private static Map<String, ShapeState> sceneShapes() {
        Map<String, ShapeState> shapes = new LinkedHashMap<>();
        EditorState state = EditorStateManager.getCurrent();
        if (state != null) {
            long stamp = state.acquireRead();
            try {
                EditorScene scene = state.getCurrentScene(stamp);
                for (KeyframeTrack track : scene.keyframeTracks) {
                    if (track.keyframeType != ShapeKeyframeType.INSTANCE) continue;
                    for (Keyframe keyframe : track.keyframesByTick.values()) {
                        if (keyframe instanceof ShapeKeyframe shape && shape.value != null) {
                            shapes.putIfAbsent(shape.value.shapeId(), shape.value);
                        }
                    }
                }
            } finally {
                state.release(stamp);
            }
        }
        for (String shapeId : ShapeTrackRegistry.shapeIds()) shapes.putIfAbsent(shapeId, ShapeTrackRegistry.state(shapeId));
        return shapes;
    }

    private static String shapeLabel(String shapeId, ShapeState keyframed) {
        ShapeState live = ShapeTrackRegistry.state(shapeId);
        ShapeState state = live != null ? live : keyframed;
        String type = state != null ? state.shapeType() : ShapeTrackRegistry.typeOf(shapeId);
        String name = state != null ? state.name() : null;
        if (name == null || name.isBlank()) {
            ShapeTrackRegistry.Definition definition = type != null ? ShapeTrackRegistry.definition(type) : null;
            String typeLabel = definition != null ? I18n.get(definition.name()) : type != null ? type : I18n.get("vector3.shape.unknown");
            int slash = shapeId.lastIndexOf('/');
            String shortId = slash >= 0 ? shapeId.substring(slash + 1) : shapeId;
            name = typeLabel + " (" + (shortId.length() > 8 ? shortId.substring(0, 8) : shortId) + ")";
        }
        return VectorIcons.withShapeIcon(type, name);
    }

    private static String describe(Entity entity) {
        return entity.getName().getString() + " [" + BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath() + "]";
    }

    private static boolean matches(String text, String filter) {
        return filter.isEmpty() || text.toLowerCase(Locale.ROOT).contains(filter);
    }

    private static void selectTerrain() {
        terrainSelected = true;
        Timeline.selected().clear();
        Timeline.setEditing(-1, -1);
        ReplayUIAccessor.vector3$setSelectedEntity(null);
    }

    private static void selectEntity(Entity entity) {
        terrainSelected = false;
        ReplayUIAccessor.vector3$setSelectedEntity(entity.getUUID());
        ReplayUIAccessor.vector3$setOpenSelectedEntityPopup(true);
    }

    private static void selectShape(String shapeId) {
        terrainSelected = false;
        ShapeTimelineSelection.request(shapeId);
    }
}
