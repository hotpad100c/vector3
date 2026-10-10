package ml.mypals.vectorthree.mixin.minecraft.pose;

import ml.mypals.vectorthree.mc.pose.PartRoots;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Models do not keep the root part they were baked from, so it is noted here (see PartRoots).
@Mixin(LayerDefinition.class)
public class LayerDefinitionRootMixin {
    @Inject(method = "bakeRoot", at = @At("RETURN"))
    private void vector3$noteRoot(CallbackInfoReturnable<ModelPart> cir) {
        PartRoots.register(cir.getReturnValue());
    }
}
