package ml.mypals.vectorthree.fb.camera.target;

import ml.mypals.vectorthree.core.camera.target.Target;

import ml.mypals.vectorthree.fb.camera.ViewportPick;
import ml.mypals.vectorthree.fb.editor.Eyedropper;
import ml.mypals.vectorthree.core.entity.BodyPart;
import ml.mypals.vectorthree.fb.VectorCombos;
import com.moulberry.flashback.editor.ui.ImGuiHelper;
import imgui.moulberry90.ImGui;
import ml.mypals.vectorthree.fb.editor.EntityPicker;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.Objects;
import java.util.UUID;

/** The editor for a {@link Target}: entity picker with body part, position with crosshair pick, or shape. */
public final class TargetEditor {
    private static final double PICK_DISTANCE = 256;

    private TargetEditor() {}

    public static Target edit(Target target) {
        return edit(target, null);
    }

    /**
     * @param fixedPositionLabel when set, a position target isn't editable and shows this instead, e.g.
     *                           for a prefab whose position target is its placement center
     */
    public static Target edit(Target target, @Nullable String fixedPositionLabel) {
        Target edited = target;
        Target.Kind kind = VectorCombos.targetKind(I18n.get("vector3.target"), edited.kind());
        if (kind != edited.kind()) edited = edited.withKind(kind);
        switch (edited.kind()) {
            case ENTITY -> {
                UUID entity = EntityPicker.combo(I18n.get("vector3.target.entity"), edited.entity());
                if (!Objects.equals(entity, edited.entity())) edited = edited.withEntity(entity);
                BodyPart part = VectorCombos.bodyPart(I18n.get("flashback.body_part"), edited.bodyPart());
                if (part != edited.bodyPart()) edited = edited.withBodyPart(part);
            }
            case POSITION -> {
                if (fixedPositionLabel != null) {
                    ImGui.textDisabled(fixedPositionLabel);
                    break;
                }
                float[] position = {(float) edited.x(), (float) edited.y(), (float) edited.z()};
                if (ImGui.dragFloat3(I18n.get("vector3.target.position"), position, 0.05f)) {
                    edited = edited.withPosition(position[0], position[1], position[2]);
                }
                if (ImGui.button(I18n.get("vector3.target.pick_crosshair"))) {
                    Vec3 hit = crosshairTarget();
                    edited = edited.withPosition(hit.x, hit.y, hit.z);
                }
            }
            case SHAPE -> {
                String shapeId = shapeCombo(edited.shapeId());
                if (!Objects.equals(shapeId, edited.shapeId())) edited = edited.withShapeId(shapeId);
            }
        }
        return edited;
    }

    private static @Nullable String shapeCombo(@Nullable String current) {
        String preview = current == null ? I18n.get("vector3.entity_picker.none") : ShapeTrackRegistry.displayName(current);
        String result = current;
        if (ImGui.beginCombo(I18n.get("vector3.target.shape"), preview)) {
            for (String shapeId : ShapeTrackRegistry.shapeIds()) {
                if (ImGui.selectable(ShapeTrackRegistry.displayName(shapeId) + "###" + shapeId, shapeId.equals(current))) {
                    result = shapeId;
                }
            }
            ImGui.endCombo();
        }
        String dropped = Eyedropper.shape("target_shape");
        return dropped != null ? dropped : result;
    }

    public static Target defaultTarget() {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vector3fc forward = camera.getLookVector();
        ViewportPick.Hit hit = ViewportPick.pick(camera.getPosition(), new Vec3(forward.x(), forward.y(), forward.z()));
        Target target = Target.at(crosshairTarget()).withKind(Target.Kind.ENTITY);
        return hit != null && hit.entity() != null ? target.withEntity(hit.entity().getUUID()) : target;
    }

    public static Vec3 crosshairTarget() {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vector3fc forward = camera.getLookVector();
        Vec3 from = camera.getPosition();
        Vec3 to = from.add(forward.x() * PICK_DISTANCE, forward.y() * PICK_DISTANCE, forward.z() * PICK_DISTANCE);
        if (minecraft.level != null && minecraft.player != null) {
            HitResult hit = minecraft.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, minecraft.player));
            if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
        }
        return from.add(forward.x() * 5, forward.y() * 5, forward.z() * 5);
    }
}
