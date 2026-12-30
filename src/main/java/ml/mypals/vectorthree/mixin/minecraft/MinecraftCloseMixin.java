package ml.mypals.vectorthree.mixin.minecraft;

import ml.mypals.vectorthree.mc.window.SecondWindow;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftCloseMixin {
    @ModifyExpressionValue(method="pauseIfInactive",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/platform/Window;isFocused()Z"))
    private boolean vector3$editorFocused(boolean main){return main || SecondWindow.focused();}

    @Inject(method = "close", at = @At("HEAD"))
    private void vector3$closeSecondWindow(CallbackInfo ci) {
        SecondWindow.close();
    }
}
