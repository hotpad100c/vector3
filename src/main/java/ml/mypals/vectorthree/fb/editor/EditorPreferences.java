package ml.mypals.vectorthree.fb.editor;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import imgui.moulberry90.type.ImBoolean;
import ml.mypals.vectorthree.fb.timeline.PlaybackRange;
import net.minecraft.client.resources.language.I18n;

public final class EditorPreferences {
    private static final ImBoolean editorMode = new ImBoolean(Preferences.get("editor_mode", false));
    private static final ImBoolean instantPreview = new ImBoolean(Preferences.get("instant_preview", false));
    private static final ImBoolean autoKey = new ImBoolean(Preferences.get("auto_key", false));

    private EditorPreferences() {}

    public static boolean isEditorMode() { return editorMode.get(); }

    public static boolean isInstantPreview() { return instantPreview.get(); }

    public static boolean isAutoKey() { return autoKey.get(); }

    public static void render() {
        if (!ImGui.collapsingHeader(I18n.get("vector3.preferences.title"), ImGuiTreeNodeFlags.DefaultOpen)) return;
        ImGui.indent();
        ImGui.separatorText(I18n.get("vector3.preferences.editor"));
        if (ImGui.checkbox(I18n.get("vector3.preferences.editor_mode"), editorMode))
            Preferences.set("editor_mode", editorMode.get());
        if (ImGui.checkbox(I18n.get("vector3.preferences.instant_preview"), instantPreview))
            Preferences.set("instant_preview", instantPreview.get());
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.preferences.instant_preview.tooltip"));
        if (ImGui.checkbox(I18n.get("vector3.preferences.auto_key"), autoKey))
            Preferences.set("auto_key", autoKey.get());
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.preferences.auto_key.tooltip"));

        ImGui.separatorText(I18n.get("vector3.preferences.playback"));
        renderPlaybackLoop();
        PreferenceSections.render();
        ImGui.unindent();
    }

    private static void renderPlaybackLoop() {
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) return;
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            ImBoolean enabled = new ImBoolean(PlaybackRange.enabled(scene));
            if (ImGui.checkbox(I18n.get("vector3.preferences.loop_playback"), enabled)) {
                PlaybackRange.setEnabled(scene, enabled.get());
                state.markDirty();
            }
            if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.preferences.loop_playback.tooltip"));
        } finally {
            state.release(stamp);
        }
    }
}
