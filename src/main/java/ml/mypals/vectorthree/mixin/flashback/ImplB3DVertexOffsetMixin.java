package ml.mypals.vectorthree.mixin.flashback;

import com.moulberry.flashback.editor.ui.CustomImGuiImplB3D;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiBackendFlags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Indices are 16-bit, so ImGui aborts the game once a window draws 65536 vertices, unless it may start over with an
// offset. renderDrawData already draws with each command's vertex offset; Flashback just never says so.
@Mixin(value = CustomImGuiImplB3D.class, remap = false)
public class ImplB3DVertexOffsetMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void vector3$allowVertexOffset(CallbackInfo ci) {
        ImGui.getIO().addBackendFlags(ImGuiBackendFlags.RendererHasVtxOffset);
    }
}
