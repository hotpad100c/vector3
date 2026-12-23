package ml.mypals.vectorthree.mixin.minecraft.iris.skyOverride;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import ml.mypals.vectorthree.core.port.Ports;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import org.spongepowered.asm.mixin.Debug;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Debug(export = true)
@Mixin(IrisPipelines.class)
public class PropertiesMixin {
    // Iris 1.12 has two overloads of getPipeline, older versions one.
    @ModifyReturnValue(method = "getPipeline*", at = @At("RETURN"), remap = false)
    private static ShaderKey isSky(ShaderKey key) {
        if (Ports.view().skyOverride() != null && IrisApi.getInstance().isShaderPackInUse() && isBlackListed(key)) {
            return ShaderKey.BASIC;
        }
        return key;
    }
    @Unique
    private static boolean isBlackListed(ShaderKey key){
        return key == ShaderKey.SKY_BASIC
                || key == ShaderKey.SKY_TEXTURED
                || key == ShaderKey.SKY_TEXTURED_COLOR
                || key == ShaderKey.SKY_BASIC_COLOR
                || key == ShaderKey.CLOUDS
                || key == ShaderKey.CLOUDS_SODIUM
                || key == ShaderKey.SHADOW_CLOUDS
                || key == ShaderKey.WEATHER;
    }
}
