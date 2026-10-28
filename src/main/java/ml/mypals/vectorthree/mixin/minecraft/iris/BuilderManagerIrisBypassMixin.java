package ml.mypals.vectorthree.mixin.minecraft.iris;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import ml.mypals.ryansrenderingkit.builderManager.BuilderManager;
import ml.mypals.vectorthree.mc.render.ShapeExit;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BuilderManager.class, remap = false)
public class BuilderManagerIrisBypassMixin {
    @WrapMethod(method = "flushDraws")
    private void vector3$flushInPortal(Operation<Void> original) {
        ShapeExit.portal(ShapeExit.KEEP_FORMATS, () -> original.call());
    }
}
