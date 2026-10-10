package ml.mypals.vectorthree.mixin.minecraft.particle;

import ml.mypals.vectorthree.mixin.minecraft.area.ParticleAccessor;
import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SingleQuadParticle.class)
public interface QuadParticleAccessor extends ParticleAccessor {
    @Accessor("quadSize") float vector3$quadSize();
    @Accessor("quadSize") void vector3$setQuadSize(float value);
}
