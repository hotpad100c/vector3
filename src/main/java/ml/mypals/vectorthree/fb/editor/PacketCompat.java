package ml.mypals.vectorthree.fb.editor;

import ml.mypals.vectorthree.core.Mod;
import imgui.moulberry90.ImGui;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.protocol.Packet;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class PacketCompat {
    private static final PersistentWindow STRICT = new PersistentWindow("vector3_strict_packets");
    private static final Set<String> reported = ConcurrentHashMap.newKeySet();

    private PacketCompat() {}

    public static boolean enabled() {
        return !STRICT.isOpen();
    }

    public static void renderMenuItem() {
        if (ImGui.menuItem(I18n.get("vector3.packet_compat"), "", enabled())) STRICT.toggle();
        if (ImGui.isItemHovered()) ImGui.setTooltip(I18n.get("vector3.packet_compat.tooltip"));
    }

    public static void skippedAction(String action, @org.jetbrains.annotations.Nullable RuntimeException exception) {
        String kind = action.replaceAll(" \\(\\d+ unread bytes\\)", " (unread bytes)");
        if (!reported.add(kind)) return;
        if (exception == null) Mod.LOGGER.warn("Force compatibility: skipped the rest of replay action {}", action);
        else Mod.LOGGER.warn("Force compatibility: skipped failing replay action {}", action, exception);
    }

    public static void skipped(Packet<?> packet, RuntimeException exception) {
        String type = packet.type().toString();
        if (reported.add(type)) Mod.LOGGER.warn("Force compatibility: skipped unsupported packet {}", type, exception);
    }
}
