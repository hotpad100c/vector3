package ml.mypals.vectorthree.mixin.minecraft.area;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.mc.shape.area.AreaProjection;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// A particle inside the source of an area with particle projection is drawn where the area shows its region instead.
@Mixin(ParticleEngine.class)
public class AreaProjectParticleMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"))
    private void vector3$projectParticle(Particle particle, VertexConsumer consumer, Camera camera, float partialTick,
            Operation<Void> original) {
        ParticleAccessor position = (ParticleAccessor) particle;
        double x = position.vector3$x(), y = position.vector3$y(), z = position.vector3$z();
        AreaProjection.Projection projection = AreaProjection.forParticle(x, y, z);
        if (projection == null) {
            original.call(particle, consumer, camera, partialTick);
            return;
        }
        double xo = position.vector3$xo(), yo = position.vector3$yo(), zo = position.vector3$zo();
        Vec3 now = projection.map(x, y, z);
        Vec3 before = projection.map(xo, yo, zo);
        try {
            position.vector3$setX(now.x); position.vector3$setY(now.y); position.vector3$setZ(now.z);
            position.vector3$setXo(before.x); position.vector3$setYo(before.y); position.vector3$setZo(before.z);
            AreaProjection.withParticleAlpha(projection.alpha(), () -> original.call(particle, consumer, camera, partialTick));
        } finally {
            position.vector3$setX(x); position.vector3$setY(y); position.vector3$setZ(z);
            position.vector3$setXo(xo); position.vector3$setYo(yo); position.vector3$setZo(zo);
        }
    }
}
