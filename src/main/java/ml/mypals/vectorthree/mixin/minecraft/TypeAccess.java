package ml.mypals.vectorthree.mixin.minecraft;

import net.minecraft.client.renderer.rendertype.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderType.class)
public interface TypeAccess {
    @Invoker("create") static RenderType create(String name,RenderSetup setup){throw new AssertionError();}
}
