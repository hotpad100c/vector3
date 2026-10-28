package ml.mypals.vectorthree.mcp.game;

import com.moulberry.flashback.Flashback;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

public final class ClientThread {
    private static final long DEFAULT_TIMEOUT_MS = 30_000;
    private static volatile long ticks;

    private ClientThread() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> ticks++);
    }

    public static <T> T call(Callable<T> task) throws Exception {
        if (Flashback.EXPORT_JOB != null) throw new ToolException("An export is running; wait for it with export_status");
        CompletableFuture<T> future = new CompletableFuture<>();
        Minecraft.getInstance().execute(() -> {
            try {
                future.complete(task.call());
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        });
        return await(future, DEFAULT_TIMEOUT_MS);
    }

    public static void run(Runnable task) throws Exception {
        call(() -> {
            task.run();
            return null;
        });
    }

    public static <T> T await(CompletableFuture<T> future, long timeoutMs) throws Exception {
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof Exception cause) throw cause;
            throw exception;
        } catch (TimeoutException exception) {
            throw new ToolException("Timed out waiting for the game");
        }
    }

    public static void waitUntil(BooleanSupplier condition, long timeoutMs, String what) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!call(condition::getAsBoolean)) {
            if (System.currentTimeMillis() > deadline) throw new ToolException("Timed out waiting for " + what);
            Thread.sleep(100);
        }
    }

    public static void waitTicks(int count) throws Exception {
        long target = ticks + count;
        long deadline = System.currentTimeMillis() + 10_000L + count * 100L;
        while (ticks < target) {
            if (System.currentTimeMillis() > deadline) throw new ToolException("Timed out waiting for client ticks");
            Thread.sleep(20);
        }
    }
}
