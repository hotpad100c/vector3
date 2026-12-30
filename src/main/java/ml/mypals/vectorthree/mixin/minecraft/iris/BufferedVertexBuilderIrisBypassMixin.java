package ml.mypals.vectorthree.mixin.minecraft.iris;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import ml.mypals.ryansrenderingkit.builders.vertexBuilders.BufferedVertexBuilder;
import ml.mypals.vectorthree.mc.render.ShapeExit;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BufferedVertexBuilder.class, remap = false)
public class BufferedVertexBuilderIrisBypassMixin {
    @WrapMethod(method = "draw")
    private void vector3$drawInPortal(Vec3 cameraPos, Operation<Void> original) {
        ShapeExit.portal(ShapeExit.KEEP_FORMATS, () -> original.call(cameraPos));
    }
}
