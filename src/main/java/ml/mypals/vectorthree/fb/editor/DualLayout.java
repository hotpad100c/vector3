package ml.mypals.vectorthree.fb.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.ReplayUI;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiStyleVar;
import imgui.moulberry90.flag.ImGuiWindowFlags;
import imgui.moulberry90.type.ImInt;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.window.SecondWindow;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DualLayout {
    public static final float GAP = 0;
    private static final long IDLE_NANOS = 250_000_000L;
    private static final long SNAPSHOT_NANOS = 5_000_000_000L;
    private static final int NO_REPLAY_FRAMES = 10;
    private static final String SECOND_DOCK = "Vector3SecondDock";
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("vector3").resolve("dual_layout.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static int pass;

    private static boolean frameActive;
    private static boolean wanted;
    private static boolean vertical;
    private static String singleIni;
    private static int lastDock;
    private static float mainW, mainH, secW, secH, secScaleX = 1, secScaleY = 1;
    private static long lastOverlayNanos;
    private static int noReplayFrames;

    private static String singleLayout;
    private static String dualLayout;
    private static boolean dualApplied;
    private static boolean needDefault;
    private static long lastSnapshot;

    static {
        load();
    }

    private DualLayout() {}

    public static boolean frameActive() {
        return frameActive;
    }

    public static float mainW() { return mainW; }
    public static float mainH() { return mainH; }
    public static float secW() { return secW; }
    public static float secH() { return secH; }
    public static float secScaleX() { return secScaleX; }
    public static float secScaleY() { return secScaleY; }
    public static float secondX() { return vertical ? 0 : mainW + GAP; }
    public static float secondY() { return vertical ? mainH + GAP : 0; }
    public static float canvasW() { return vertical ? Math.max(mainW, secW) : mainW + GAP + secW; }
    public static float canvasH() { return vertical ? mainH + GAP + secH : Math.max(mainH, secH); }

    public static void setMain(float w, float h) {
        mainW = w;
        mainH = h;
    }

    public static void beginFrame() {
        lastOverlayNanos = System.nanoTime();
        watchReplay();
        boolean wasOpen=SecondWindow.isOpen();
        SecondWindow.update();
        boolean open = SecondWindow.isOpen();
        if (wasOpen!=open) DualInput.attach(SecondWindow.handle());
        int lw = SecondWindow.logicalWidth();
        int lh = SecondWindow.logicalHeight();
        int pw = SecondWindow.pixelWidth();
        int ph = SecondWindow.pixelHeight();
        boolean sized = lw > 0 && lh > 0 && pw > 0 && ph > 0;
        wanted = open && sized;
        if (wanted) {
            secW = lw;
            secH = lh;
            // a little over a pixel count keeps the renderer's int(size * scale) from rounding down
            secScaleX = (pw + 0.25f) / lw;
            secScaleY = (ph + 0.25f) / lh;
            vertical = SecondWindow.stackedVertically();
        }
        // Not tied to ReplayUI.isActive(), which only updates inside the frame: the frame that reactivates the editor
        // must already use the two-window canvas, or the panels docked in the second window get thrown out.
        frameActive = wanted;
    }

    public static void endFrame() {
        if (!SecondWindow.isOpen() || Flashback.isExporting()) return;
        SecondWindow.drawFrame(frameActive && ReplayUI.isActive() ? SecondWindow.imguiTarget() : null);
    }

    public static void idleFrame() {
        watchReplay();
        if (SecondWindow.isOpen() && !Flashback.isExporting() && System.nanoTime() - lastOverlayNanos > IDLE_NANOS) {
            SecondWindow.drawFrame(null);
            lastOverlayNanos=System.nanoTime();
        }
    }

    private static void watchReplay() {
        if (!SecondWindow.isOpen() || Flashback.getReplayServer() != null) {
            noReplayFrames = 0;
            return;
        }
        if (++noReplayFrames > NO_REPLAY_FRAMES) SecondWindow.request(false);
    }

    public static void applyLayout() {
        if (wanted == dualApplied) {
            snapshot();
            return;
        }
        String current = ImGui.saveIniSettingsToMemory();
        if (wanted) {
            singleLayout = current;
            // Keep Flashback's single-window ini untouched, including if the game exits while split.
            singleIni=ImGui.getIO().getIniFilename();
            ImGui.getIO().setIniFilename(null);
            needDefault = dualLayout == null;
            if (dualLayout != null) ImGui.loadIniSettingsFromMemory(dualLayout);
        } else {
            dualLayout = current;
            needDefault = false;
            if (lastDock!=0) imgui.moulberry90.internal.ImGui.dockBuilderRemoveNode(lastDock);
            ImGui.getIO().setIniFilename(singleIni);
            if (singleLayout != null) ImGui.loadIniSettingsFromMemory(singleLayout);
        }
        dualApplied = wanted;
        save(dualApplied);
    }

    private static void snapshot() {
        if (!dualApplied || System.nanoTime() - lastSnapshot < SNAPSHOT_NANOS) return;
        lastSnapshot = System.nanoTime();
        String current = ImGui.saveIniSettingsToMemory();
        if (current.equals(dualLayout)) return;
        dualLayout = current;
        save(true);
    }

    public static void secondDock(float menuBarHeight) {
        float top = vertical ? 0 : menuBarHeight;
        float x = secondX();
        float y = secondY() + top;
        float w = secW;
        float h = Math.max(1, secH - top);
        ImGui.getBackgroundDrawList().addRectFilled(x, secondY(), x + w, secondY() + secH, 0xFF1E1E1E);

        int dock = ImGui.getID(SECOND_DOCK);
        lastDock=dock;
        if (needDefault || imgui.moulberry90.internal.ImGui.dockBuilderGetNode(dock) == null) {
            needDefault = false;
            defaultLayout(dock, w, h);
        }

        ImGui.setNextWindowPos(x, y);
        ImGui.setNextWindowSize(w, h);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, 0);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0, 0);
        int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoDocking | ImGuiWindowFlags.NoBringToFrontOnFocus | ImGuiWindowFlags.NoNavFocus
                | ImGuiWindowFlags.NoBackground | ImGuiWindowFlags.NoSavedSettings;
        if (ImGui.begin("Vector3SecondDockHost", flags)) ImGui.dockSpace(dock, 0, 0, 0);
        ImGui.end();
        ImGui.popStyleVar(3);
    }

    private static void defaultLayout(int dock, float w, float h) {
        imgui.moulberry90.internal.ImGui.dockBuilderRemoveNode(dock);
        imgui.moulberry90.internal.ImGui.dockBuilderAddNode(dock, 1 << 10);
        imgui.moulberry90.internal.ImGui.dockBuilderSetNodeSize(dock, w, h);
        ImInt right = new ImInt();
        ImInt left = new ImInt();
        imgui.moulberry90.internal.ImGui.dockBuilderSplitNode(dock, 1, 0.3f, right, left);
        imgui.moulberry90.internal.ImGui.dockBuilderDockWindow("###Timeline", left.get());
        imgui.moulberry90.internal.ImGui.dockBuilderDockWindow("###vector3_properties", right.get());
        imgui.moulberry90.internal.ImGui.dockBuilderDockWindow("###vector3_shape_manager", right.get());
        imgui.moulberry90.internal.ImGui.dockBuilderDockWindow("###Visuals", right.get());
        if(FabricLoader.getInstance().isModLoaded("one_mcoo_in_time"))
            imgui.moulberry90.internal.ImGui.dockBuilderDockWindow("###one_mcoo_lens", right.get());
        imgui.moulberry90.internal.ImGui.dockBuilderFinish(dock);
    }

    private static void load() {
        if (!Files.isRegularFile(FILE)) return;
        try {
            JsonObject json = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            if (json.has("single")) singleLayout = json.get("single").getAsString();
            if (json.has("dual")) dualLayout = json.get("dual").getAsString();
        } catch (IOException | RuntimeException exception) {
            Mod.LOGGER.warn("Could not read {}, using the default layout", FILE, exception);
        }
    }

    private static void save(boolean dualActive) {
        JsonObject json = new JsonObject();
        if (singleLayout != null) json.addProperty("single", singleLayout);
        if (dualLayout != null) json.addProperty("dual", dualLayout);
        json.addProperty("dualActive", dualActive);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(json), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Mod.LOGGER.warn("Could not save {}", FILE, exception);
        }
    }

}
