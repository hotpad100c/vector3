package ml.mypals.vectorthree.mc.gpu;

import java.nio.ByteBuffer;
import java.util.function.Supplier;

public final class GpuDevice {
    public record Info(boolean isZZeroToOne) {}

    private final CommandEncoder encoder = new CommandEncoder();

    GpuDevice() {}

    public CommandEncoder createCommandEncoder() {
        return encoder;
    }

    public GpuBuffer createBuffer(Supplier<String> label, int usage, long size) {
        return new GpuBuffer(label, usage, size, null);
    }

    public GpuBuffer createBuffer(Supplier<String> label, int usage, ByteBuffer data) {
        return new GpuBuffer(label, usage, data.remaining(), data);
    }

    public Info getDeviceInfo() {
        return new Info(false);
    }
}
