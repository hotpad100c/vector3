package ml.mypals.vectorthree.mixin.minecraft;

import net.minecraft.client.renderer.EffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EffectInstance.class)
public interface EffectInstanceAccessor {
    @Accessor("lastProgramId")
    static void vector3$setLastProgramId(int id) {
        throw new AssertionError();
    }

    @Accessor("lastAppliedEffect")
    static void vector3$setLastAppliedEffect(EffectInstance effect) {
        throw new AssertionError();
    }
}
