package ml.mypals.vectorthree.mixin.minecraft;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderPipelines.class)
public interface PipelineAccess {
    @Invoker("register") static RenderPipeline register(RenderPipeline pipeline){throw new AssertionError();}
    @Accessor("GUI_TEXTURED_SNIPPET") static RenderPipeline.Snippet gui(){throw new AssertionError();}
    @Accessor("ENTITY_SNIPPET") static RenderPipeline.Snippet entity(){throw new AssertionError();}
}
