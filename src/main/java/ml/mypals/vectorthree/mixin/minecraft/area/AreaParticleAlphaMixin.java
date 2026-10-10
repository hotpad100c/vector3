package ml.mypals.vectorthree.mixin.minecraft.area;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import ml.mypals.vectorthree.mc.shape.area.AreaProjection;
import net.minecraft.client.particle.SingleQuadParticle;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// A projected particle of a translucent area fades with it.
@Mixin(SingleQuadParticle.class)
public class AreaParticleAlphaMixin {
    @ModifyExpressionValue(method = "renderVertex",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/particle/SingleQuadParticle;alpha:F", opcode = Opcodes.GETFIELD))
    private float vector3$areaAlpha(float alpha) {
        return alpha * AreaProjection.particleAlpha();
    }
}
