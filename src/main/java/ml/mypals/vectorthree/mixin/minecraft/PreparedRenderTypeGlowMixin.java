package ml.mypals.vectorthree.mixin.minecraft;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import ml.mypals.vectorthree.mc.render.TextGlow;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A pipeline of another colour format throws inside the glow pass and leaves it open, which crashes the next pass.
@Mixin(PreparedRenderType.class)
public class PreparedRenderTypeGlowMixin {
    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private void vector3$skipForeignInGlow(StagedVertexBuffer.ExecuteInfo info, RenderPass pass, RenderPipeline pipeline, CallbackInfo ci) {
        if (TextGlow.isRouting() && !TextGlow.accepts(pipeline)) ci.cancel();
    }
}
