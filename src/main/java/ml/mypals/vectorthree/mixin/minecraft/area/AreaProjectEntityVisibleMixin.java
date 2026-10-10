package ml.mypals.vectorthree.mixin.minecraft.area;

import ml.mypals.vectorthree.mc.shape.area.AreaProjection;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class AreaProjectEntityVisibleMixin {
    // The source may be out of sight while its projection is not.
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private <E extends Entity> void vector3$keepProjected(E entity, net.minecraft.client.renderer.culling.Frustum frustum,
            double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && AreaProjection.forEntity(entity) != null) cir.setReturnValue(true);
    }
}
