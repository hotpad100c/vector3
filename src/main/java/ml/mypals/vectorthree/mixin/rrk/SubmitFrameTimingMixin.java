package ml.mypals.vectorthree.mixin.rrk;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import ml.mypals.ryansrenderingkit.era.submit.SubmitFrame;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * RRK 2 submits shapes along with vanilla's features, before the main pass. Shapes that open their own render pass
 * or EXIT portal need the finished scene, so all of them are drawn once the main pass ends, as RRK 1 did.
 */
@Mixin(value = SubmitFrame.class, remap = false)
public class SubmitFrameTimingMixin {
    @Shadow @Final private static List<Runnable> pending;

    @WrapMethod(method = "collect")
    private static void vector3$drawAfterMainPass(SubmitNodeCollector collector, Runnable render, Operation<Void> original) {
        pending.add(render);
    }
}
