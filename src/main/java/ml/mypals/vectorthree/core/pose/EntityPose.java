package ml.mypals.vectorthree.core.pose;

import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record EntityPose(@Nullable UUID entity, Mode mode, Map<String, Limb> parts, boolean joints) {
    public static final String ROOT = "root";

    public enum Mode {
        ABSOLUTE,
        ADDITIVE
    }

    public record Limb(boolean rotate, boolean move, float xRot, float yRot, float zRot, float x, float y, float z) {
        public static final Limb NONE = new Limb(false, false, 0, 0, 0, 0, 0, 0);

        public boolean active() {
            return rotate || move;
        }

        public Limb withRotate(boolean rotate) {
            return new Limb(rotate, move, xRot, yRot, zRot, x, y, z);
        }

        public Limb withMove(boolean move) {
            return new Limb(rotate, move, xRot, yRot, zRot, x, y, z);
        }

        public Limb withRotation(float xRot, float yRot, float zRot) {
            return new Limb(rotate, move, xRot, yRot, zRot, x, y, z);
        }

        public Limb withOffset(float x, float y, float z) {
            return new Limb(rotate, move, xRot, yRot, zRot, x, y, z);
        }

        Limb lerp(Limb to, float amount) {
            Limb rotation = rotate && to.rotate ? new Limb(true, false, Mth.rotLerp(amount, xRot, to.xRot),
                    Mth.rotLerp(amount, yRot, to.yRot), Mth.rotLerp(amount, zRot, to.zRot), 0, 0, 0)
                    : rotate ? this : to.rotate ? to : NONE;
            Limb offset = move && to.move ? new Limb(false, true, 0, 0, 0, Mth.lerp(amount, x, to.x),
                    Mth.lerp(amount, y, to.y), Mth.lerp(amount, z, to.z))
                    : move ? this : to.move ? to : NONE;
            return new Limb(rotation.rotate, offset.move, rotation.xRot, rotation.yRot, rotation.zRot,
                    offset.x, offset.y, offset.z);
        }
    }

    public EntityPose(@Nullable UUID entity, Mode mode, Map<String, Limb> parts) {
        this(entity, mode, parts, false);
    }

    public EntityPose {
        parts = parts == null ? Map.of() : Map.copyOf(parts);
        if (mode == null) mode = Mode.ABSOLUTE;
    }

    public EntityPose withEntity(@Nullable UUID entity) {
        return new EntityPose(entity, mode, parts, joints);
    }

    public EntityPose withMode(Mode mode) {
        return new EntityPose(entity, mode, parts, joints);
    }

    public EntityPose withJoints(boolean joints) {
        return new EntityPose(entity, mode, parts, joints);
    }

    public EntityPose withPart(String name, Limb limb) {
        Map<String, Limb> next = new LinkedHashMap<>(parts);
        next.put(name, limb);
        return new EntityPose(entity, mode, next, joints);
    }

    public EntityPose withParts(Map<String, Limb> parts) {
        return new EntityPose(entity, mode, parts, joints);
    }

    public EntityPose lerp(EntityPose to, float amount) {
        if (!Objects.equals(entity, to.entity) || mode != to.mode || joints != to.joints) return amount < 0.5f ? this : to;
        Map<String, Limb> blended = new LinkedHashMap<>();
        for (Map.Entry<String, Limb> entry : parts.entrySet()) {
            Limb other = to.parts.getOrDefault(entry.getKey(), Limb.NONE);
            Limb limb = entry.getValue().lerp(other, amount);
            if (limb.active()) blended.put(entry.getKey(), limb);
        }
        for (Map.Entry<String, Limb> entry : to.parts.entrySet()) {
            if (!blended.containsKey(entry.getKey()) && entry.getValue().active()) blended.put(entry.getKey(), entry.getValue());
        }
        return new EntityPose(entity, mode, blended, joints);
    }
}
