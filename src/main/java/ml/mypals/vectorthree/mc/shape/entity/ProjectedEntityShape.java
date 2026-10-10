package ml.mypals.vectorthree.mc.shape.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.ryansrenderingkit.builders.vertexBuilders.VertexBuilder;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.EntityShape;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;


public final class ProjectedEntityShape extends EntityShape {
    private final @Nullable UUID sourceId;
    private final UUID identity;
    private @Nullable Entity source;

    public ProjectedEntityShape(String shapeId, @Nullable UUID sourceId, Entity placeholder) {
        super(transformer -> {}, Vec3.ZERO, placeholder, 0xF000F0);
        this.sourceId = sourceId;
        this.identity = ShapeEntities.uuidOf(shapeId);
    }

    public @Nullable Entity source() {
        Minecraft minecraft = Minecraft.getInstance();
        Entity found = sourceId == null || minecraft.level == null ? null : ml.mypals.vectorthree.mc.Levels.entity(minecraft.level, sourceId);
        if (found != null && found != source) {
            source = found;
            entity = found;
            generateRawGeometry(true);
        }
        return found;
    }

    @Override
    protected void drawInternal(VertexBuilder builder) {
        Entity projected = source();
        if (projected == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(builder.getPositionMatrix());
        EntityPoses.asIdentity(identity, () -> {
            dispatcher.render(projected, 0, 0, 0, projected.getYRot(), transformer.getTickDelta(), poseStack,
                    minecraft.renderBuffers().bufferSource(), light);
            return null;
        });
    }
}
