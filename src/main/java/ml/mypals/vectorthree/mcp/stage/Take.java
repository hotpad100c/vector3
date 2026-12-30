package ml.mypals.vectorthree.mcp.stage;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.record.Recorder;
import com.moulberry.flashback.record.ReplayExporter;
import com.moulberry.flashback.record.ReplayMarker;
import ml.mypals.vectorthree.core.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class Take {
    private static final int MARKER_COLOUR = 0xFFE0A030;

    public record Action(int tick, List<String> commands, @Nullable String marker) {}

    private final List<Action> actions;
    private final int duration;
    private final boolean unfreeze;
    private final Path output;
    private final String name;
    private final List<String> log = new ArrayList<>();
    private final CompletableFuture<List<String>> done = new CompletableFuture<>();
    private int step;

    public Take(List<Action> actions, int duration, boolean unfreeze, Path output, String name) {
        this.actions = actions;
        this.duration = duration;
        this.unfreeze = unfreeze;
        this.output = output;
        this.name = name;
    }

    public CompletableFuture<List<String>> done() {
        return done;
    }

    boolean tick(Minecraft minecraft) {
        Recorder recorder = Flashback.RECORDER;
        if (recorder == null || minecraft.player == null) {
            done.completeExceptionally(new IllegalStateException("The recording stopped before the script finished"));
            return true;
        }
        if (step == 0 && unfreeze) send(List.of("tick unfreeze"));
        for (Action action : actions) {
            if (action.tick() != step) continue;
            if (action.marker() != null) marker(recorder, minecraft.player, action.marker());
            if (!action.commands().isEmpty()) send(action.commands());
        }
        if (++step <= duration) return false;
        Flashback.RECORDER = null;
        try {
            recorder.endTickWithContext(true);
            ReplayExporter.export(recorder.finish(), output, name);
            done.complete(log);
        } catch (RuntimeException exception) {
            Mod.LOGGER.error("Could not save the stage recording", exception);
            done.completeExceptionally(exception);
        }
        return true;
    }

    private void marker(Recorder recorder, LocalPlayer player, String description) {
        recorder.addMarker(new ReplayMarker(MARKER_COLOUR, new ReplayMarker.MarkerPosition(
                new Vector3f((float) player.getX(), (float) player.getY(), (float) player.getZ()),
                player.level().dimension().identifier().toString()), description));
    }

    private void send(List<String> commands) {
        int at = step;
        Stage.commands(commands).whenComplete((output, error) -> {
            synchronized (log) {
                if (error != null) log.add("tick " + at + ": " + error.getMessage());
                else output.forEach(line -> log.add("tick " + at + ": " + line));
            }
        });
    }
}
