package ml.mypals.vectorthree.fb.editor;

import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.flag.ImGuiHoveredFlags;
import imgui.moulberry90.flag.ImGuiInputTextFlags;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import imgui.moulberry90.type.ImString;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.core.shape.ShapeTimelineSelection;
import ml.mypals.vectorthree.core.shape.ShapeTree;
import ml.mypals.vectorthree.fb.Editors;
import ml.mypals.vectorthree.fb.light.LightProxy;
import ml.mypals.vectorthree.fb.shape.SceneObjects;
import ml.mypals.vectorthree.fb.shape.ShapeCommands;
import ml.mypals.vectorthree.fb.shape.ShapeReparent;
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
import java.util.HashSet;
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
    private static final String DRAG_PAYLOAD = "vector3_shape";
    private static String pressedShape;
    private static Reparent pendingReparent;
    private static final ImString renaming = new ImString("", 256);
    private static Rename pendingRename;
    private static boolean hovered;

    private record Reparent(String child, String parent) {}
    private record Rename(String id, String name) {}

    private SceneWindow() {}

    public static boolean isHovered() { return hovered; }

    public static void renderMenuItem() {
        if (ImGui.menuItem(I18n.get("vector3.scene.title"), "", WINDOW.isOpen())) WINDOW.toggle();
    }

    public static void render() {
        hovered = false;
        if (!WINDOW.isOpen()) return;
        ImGui.setNextWindowSize(320, 480, ImGuiCond.FirstUseEver);
        if (ImGui.begin(WINDOW.title(I18n.get("vector3.scene.title")), WINDOW.open())) {
            hovered = ImGui.isWindowHovered(ImGuiHoveredFlags.RootAndChildWindows);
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
        Set<String> selected = new HashSet<>();
        Map<String, ShapeState> shapes = sceneShapes(selected);
        String active = Editors.GIZMO_EDITOR.selectedShapeId();
        if (active != null) selected.add(active);

        Map<String, String> parents = new LinkedHashMap<>();
        shapes.forEach((id, state) -> parents.put(id, state == null || state.mount() != null ? null : state.parentShapeId()));
        ShapeTree tree = new ShapeTree(parents);
        Set<String> matching = new HashSet<>();
        shapes.forEach((id, state) -> {
            if (matches(ShapeTrackRegistry.displayName(id, state), filter) || matches(ShapeTrackRegistry.typeLabel(id, state), filter)
                    || matches(id, filter)) matching.add(id);
        });

        String header = I18n.get("vector3.scene.group.shapes", matching.size()) + "###scene_shapes";
        boolean open = ImGui.collapsingHeader(header, ImGuiTreeNodeFlags.DefaultOpen);
        unparentTarget();
        if (open) {
            if (matching.isEmpty()) ImGui.textDisabled(I18n.get("vector3.scene.none"));
            ShapeRows rows = new ShapeRows(shapes, tree, tree.withAncestors(matching::contains), selected, !filter.isEmpty());
            for (String root : tree.roots()) renderShape(root, rows);
            if (ImGui.getDragDropPayload(DRAG_PAYLOAD) != null) ImGui.textDisabled(I18n.get("vector3.scene.drop_to_unparent"));
            ImGui.dummy(Math.max(1, ImGui.getContentRegionAvailX()), Math.max(24, ImGui.getContentRegionAvailY()));
            unparentTarget();
        }
        if (!ImGui.isMouseDown(0)) pressedShape = null;
        applyPending();
    }

    private record ShapeRows(Map<String, ShapeState> shapes, ShapeTree tree, Set<String> shown, Set<String> selected, boolean searching) {}

    private static void renderShape(String shapeId, ShapeRows rows) {
        if (!rows.shown.contains(shapeId)) return;
        ShapeState state = rows.shapes.get(shapeId);
        List<String> children = rows.tree.children(shapeId).stream().filter(rows.shown::contains).toList();
        String type = state != null ? state.shapeType() : ShapeTrackRegistry.typeOf(shapeId);
        String label = VectorIcons.withShapeIcon(type, ShapeTrackRegistry.displayName(shapeId, state));
        int flags = ImGuiTreeNodeFlags.OpenOnArrow | ImGuiTreeNodeFlags.OpenOnDoubleClick
                | ImGuiTreeNodeFlags.SpanAvailWidth | ImGuiTreeNodeFlags.DefaultOpen;
        if (children.isEmpty()) flags |= ImGuiTreeNodeFlags.Leaf | ImGuiTreeNodeFlags.NoTreePushOnOpen;
        if (rows.selected.contains(shapeId)) flags |= ImGuiTreeNodeFlags.Selected;

        ImGui.pushID(shapeId);
        // Searching uses its own open state, so a collapsed parent can't hide a match.
        boolean open = ImGui.treeNodeEx(label + (rows.searching ? "###match" : "###node"), flags);
        // Selecting focuses the Properties window, which would cancel a drag, so it waits for the release.
        if (ImGui.isItemClicked(0) && !ImGui.isItemToggledOpen()) pressedShape = shapeId;
        if (ImGui.isItemHovered()) {
            if (ImGui.isMouseReleased(0) && shapeId.equals(pressedShape)) selectShape(shapeId);
            if (ImGui.isItemClicked(2)) ImGui.setClipboardText(shapeId);
            ImGui.setTooltip(shapeId + "\n" + I18n.get("vector3.scene.shape_hint"));
        }
        if (ImGui.beginPopupContextItem("##shape_menu")) {
            if (ImGui.isWindowAppearing()) renaming.set(state == null || state.name() == null ? "" : state.name());
            ImGui.setNextItemWidth(200);
            if (ImGui.inputTextWithHint("##rename", I18n.get("vector3.scene.rename"), renaming, ImGuiInputTextFlags.EnterReturnsTrue)) {
                pendingRename = new Rename(shapeId, renaming.get().trim());
                ImGui.closeCurrentPopup();
            }
            if (ImGui.menuItem(I18n.get("vector3.scene.duplicate"))) pendingDuplicate = shapeId;
            if (ImGui.menuItem(I18n.get("vector3.scene.copy_id"))) ImGui.setClipboardText(shapeId);
            ImGui.endPopup();
        }
        if (ImGui.beginDragDropSource()) {
            pressedShape = null;
            ImGui.setDragDropPayload(DRAG_PAYLOAD, shapeId);
            ImGui.text(label);
            ImGui.endDragDropSource();
        }
        if (canDrop(shapeId, rows) && ImGui.beginDragDropTarget()) {
            if (ImGui.acceptDragDropPayload(DRAG_PAYLOAD) instanceof String dragged) pendingReparent = new Reparent(dragged, shapeId);
            ImGui.endDragDropTarget();
        }
        if (!children.isEmpty() && open) {
            for (String child : children) renderShape(child, rows);
            ImGui.treePop();
        }
        ImGui.popID();
    }

    private static boolean canDrop(String shapeId, ShapeRows rows) {
        if (!(ImGui.getDragDropPayload(DRAG_PAYLOAD) instanceof String dragged)) return false;
        ShapeState child = rows.shapes.get(dragged), parent = rows.shapes.get(shapeId);
        return child != null && parent != null && !parent.shapeType().equals(LightProxy.TYPE) && child.screen() == parent.screen() && rows.tree.canParent(dragged, shapeId);
    }

    private static void unparentTarget() {
        if (!ImGui.beginDragDropTarget()) return;
        if (ImGui.acceptDragDropPayload(DRAG_PAYLOAD) instanceof String dragged) pendingReparent = new Reparent(dragged, null);
        ImGui.endDragDropTarget();
    }

    private static void applyPending() {
        if (pendingDuplicate != null) duplicate(pendingDuplicate);
        pendingDuplicate = null;
        EditorState state = EditorStateManager.getCurrent();
        if (pendingReparent != null && state != null) ShapeReparent.reparent(state, pendingReparent.child, pendingReparent.parent);
        pendingReparent = null;
        if (pendingRename != null && state != null) rename(state, pendingRename);
        pendingRename = null;
    }

    private static void rename(EditorState state, Rename rename) {
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            var entry = ShapeCommands.rename(scene, rename.id, rename.name);
            if (entry == null) return;
            scene.push(entry);
        } finally {
            state.release(stamp);
        }
        state.markDirty();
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
            copyId = SceneObjects.id(track.keyframesByTick.firstEntry().getValue());
        } finally {
            state.release(stamp);
        }
        state.markDirty();
        Timeline.selected().clear();
        Timeline.setEditing(-1, -1);
        if (copyId != null) selectShape(copyId);
    }

    // Shapes come from the keyframes, so ones that aren't active at the playhead are listed too.
    private static Map<String, ShapeState> sceneShapes(Set<String> selected) {
        Map<String, ShapeState> shapes = new LinkedHashMap<>();
        EditorState state = EditorStateManager.getCurrent();
        if (state != null) {
            int cursor = TimelineWindow.getCursorTick();
            long stamp = state.acquireRead();
            try {
                EditorScene scene = state.getCurrentScene(stamp);
                selected.addAll(ShapeCommands.shapesIn(scene, Timeline.selected()));
                for (KeyframeTrack track : scene.keyframeTracks) {
                    if (!SceneObjects.holds(track.keyframeType)) continue;
                    Map<String, ShapeState> onTrack = new LinkedHashMap<>();
                    track.keyframesByTick.forEach((tick, keyframe) -> {
                        ShapeState shape = SceneObjects.state(keyframe);
                        if (shape == null) return;
                        if (tick <= cursor) onTrack.put(shape.shapeId(), shape);
                        else onTrack.putIfAbsent(shape.shapeId(), shape);
                    });
                    onTrack.forEach(shapes::putIfAbsent);
                }
            } finally {
                state.release(stamp);
            }
        }
        for (String shapeId : ShapeTrackRegistry.shapeIds()) shapes.putIfAbsent(shapeId, ShapeTrackRegistry.state(shapeId));
        return shapes;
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
