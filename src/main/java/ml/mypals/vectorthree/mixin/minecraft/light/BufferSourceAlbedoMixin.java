package ml.mypals.vectorthree.mixin.minecraft.light;

import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.mc.light.AlbedoCapture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Entity and block entity geometry also goes to the albedo capture while the level renders.
@Mixin(MultiBufferSource.BufferSource.class)
public class BufferSourceAlbedoMixin {
    @Inject(method = "getBuffer", at = @At("RETURN"), cancellable = true)
    private void vector3$captureAlbedo(RenderType type, CallbackInfoReturnable<VertexConsumer> cir) {
        cir.setReturnValue(AlbedoCapture.wrap(type, cir.getReturnValue()));
    }
}
