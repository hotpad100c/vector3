package ml.mypals.vectorthree.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.ui.CustomImGuiImplGlfw;
import com.moulberry.flashback.editor.ui.ReplayUI;
import imgui.moulberry90.ImGuiIO;
import ml.mypals.vectorthree.fb.editor.DualInput;
import ml.mypals.vectorthree.fb.editor.DualLayout;
import ml.mypals.vectorthree.mc.window.SecondWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=CustomImGuiImplGlfw.class,remap=false)
abstract class GlfwDualMixin {
    @WrapOperation(method="newFrame",at=@At(value="INVOKE",target="Limgui/moulberry90/ImGuiIO;setDisplaySize(FF)V"))
    private void vector3$canvas(ImGuiIO io,float width,float height,Operation<Void> original){
        DualLayout.setMain(width,height);
        if(DualLayout.frameActive())original.call(io,DualLayout.canvasW(),DualLayout.canvasH());
        else original.call(io,width,height);
    }

    @Inject(method="newFrame",at=@At("RETURN"))
    private void vector3$input(CallbackInfo ci){
        if(SecondWindow.isOpen())DualInput.update(ReplayUI.getIO());
    }

    // Defer focus changes until both native windows have received their events for the frame.
    @WrapOperation(method="windowFocusCallback",at=@At(value="INVOKE",target="Limgui/moulberry90/ImGuiIO;addFocusEvent(Z)V"))
    private void vector3$focus(ImGuiIO io,boolean focused,Operation<Void> original){
        if(!SecondWindow.isOpen())original.call(io,focused);
    }
}
