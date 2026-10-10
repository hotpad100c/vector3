package ml.mypals.vectorthree.mixin.minecraft;

import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShaderInstance.class)
public interface ShaderInstanceAccessor {
    @Accessor("lastProgramId")
    static void vector3$setLastProgramId(int id) {
        throw new AssertionError();
    }

    @Accessor("lastAppliedShader")
    static void vector3$setLastAppliedShader(ShaderInstance shader) {
        throw new AssertionError();
    }
}
