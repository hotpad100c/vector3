package ml.mypals.vectorthree.mixin.flashback;

import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.flashback.editor.ui.CustomImGuiWindowerSdl;
import imgui.moulberry90.ImGuiIO;
import imgui.moulberry90.flag.ImGuiKey;
import it.unimi.dsi.fastutil.ints.IntSet;
import ml.mypals.vectorthree.fb.Editors;
import ml.mypals.vectorthree.fb.timeline.ShapeTimeline;
import net.minecraft.client.input.InputQuirks;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLKeycode;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_KeyboardEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CustomImGuiWindowerSdl.class, remap = false)
public class ImGuiWindowerKeysMixin {
    @Shadow
    private IntSet gamePressedScancodes;

    // Flashback hands every movement key to the game, whatever modifiers are held. A D already moving the camera stays the game's.
    @Inject(method = "shouldPassToMinecraft", at = @At("HEAD"), cancellable = true)
    private void vector3$keepDuplicateShortcut(ImGuiIO io, SDL_KeyboardEvent event, int key, boolean shift, boolean ctrl,
            boolean alt, boolean superMod, CallbackInfoReturnable<Boolean> cir) {
        boolean command = InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY ? superMod : ctrl;
        if (key == ImGuiKey.D && command && !this.gamePressedScancodes.contains(event.scancode())
                && ShapeTimeline.claimsDuplicate()) cir.setReturnValue(false);
    }

    @Inject(method = "shouldPassToMinecraft", at = @At("HEAD"), cancellable = true)
    private void vector3$keepTypedValueCancel(ImGuiIO io, SDL_KeyboardEvent event, int key, boolean shift, boolean ctrl,
            boolean alt, boolean superMod, CallbackInfoReturnable<Boolean> cir) {
        if (key == ImGuiKey.Escape && (Editors.GIZMO_EDITOR.isTypingValue() || Editors.LIGHT_GIZMO.isTypingValue())) cir.setReturnValue(false);
    }

    // Ctrl is also sprint, so its release can go to the game only and leave ImGui believing it is still held.
    @Inject(method = "processEvent", at = @At(value = "INVOKE",
            target = "Lcom/moulberry/flashback/utils/InputHelper;sdlScancodeToImguiKey(I)I"))
    private void vector3$releaseCtrl(SDL_Event event, CallbackInfoReturnable<Boolean> cir, @Local ImGuiIO io) {
        if (event.type() == SDLEvents.SDL_EVENT_KEY_UP && (event.key().mod() & SDLKeycode.SDL_KMOD_CTRL) == 0) {
            io.addKeyEvent(ImGuiKey.ModCtrl, false);
        }
    }
}
