package ml.mypals.vectorthree.mcp;

import com.moulberry.flashback.editor.ui.ReplayUI;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.type.ImInt;
import net.minecraft.client.resources.language.I18n;

public final class McpPreferences {
    private static final String HIDDEN_TOKEN = "********";
    private static final int MIN_PORT = 1024;
    private static final int MAX_PORT = 65535;

    private final McpService service;
    private final ImInt port = new ImInt();

    public McpPreferences(McpService service) {
        this.service = service;
    }

    public void render() {
        ImGui.separatorText(I18n.get("vector3.preferences.mcp"));
        if (ImGui.checkbox(I18n.get("vector3.preferences.mcp.enabled"), service.enabled())) service.setEnabled(!service.enabled());
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.preferences.mcp.enabled.tooltip"));
        renderPort();
        if (!service.enabled()) return;
        if (!service.running()) {
            ImGui.pushTextWrapPos();
            ImGui.textColored(0xFF6666FF, I18n.get("vector3.preferences.mcp.failed", service.port()));
            ImGui.popTextWrapPos();
            return;
        }

        ImGui.alignTextToFramePadding();
        ImGui.textUnformatted(I18n.get("vector3.preferences.mcp.address", service.url()));
        ImGui.sameLine();
        copyButton("vector3.preferences.mcp.copy_address", service.url());

        ImGui.textUnformatted(I18n.get("vector3.preferences.mcp.prompt"));
        ImGui.indent();
        ImGui.pushTextWrapPos();
        ImGui.textUnformatted(prompt(HIDDEN_TOKEN));
        ImGui.popTextWrapPos();
        ImGui.unindent();
        copyButton("vector3.preferences.mcp.copy_prompt", prompt(service.token()));
        ImGui.sameLine();
        copyButton("vector3.preferences.mcp.copy_command", command());
    }

    private void renderPort() {
        ImGui.setNextItemWidth(ReplayUI.scaleUi(100));
        ImGui.inputInt(I18n.get("vector3.preferences.mcp.port"), port, 0);
        if (ImGui.isItemDeactivatedAfterEdit()) service.setPort(Math.clamp(port.get(), MIN_PORT, MAX_PORT));
        if (!ImGui.isItemActive()) port.set(service.port());
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.preferences.mcp.port.tooltip", MIN_PORT, MAX_PORT));
    }

    private String prompt(String token) {
        return I18n.get("vector3.preferences.mcp.prompt.text", service.url(), token);
    }

    private String command() {
        return "claude mcp add --transport http vector3 " + service.url() + " --header \"Authorization: Bearer " + service.token() + "\"";
    }

    private static void copyButton(String key, String text) {
        if (ImGui.button(I18n.get(key))) ImGui.setClipboardText(text);
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get(key + ".tooltip"));
    }
}
