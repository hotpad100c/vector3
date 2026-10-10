package ml.mypals.vectorthree.mixin.minecraft.pose;

import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A model that takes its parts from the entity's own (armour) already carries the poses applied to them.
@Mixin(HumanoidModel.class)
public class HumanoidModelCopyMixin<T extends LivingEntity> {
    @Inject(method = "copyPropertiesTo", at = @At("RETURN"))
    private void vector3$inherited(HumanoidModel<T> model, CallbackInfo ci) {
        EntityPoses.inherited(model.head);
    }
}
