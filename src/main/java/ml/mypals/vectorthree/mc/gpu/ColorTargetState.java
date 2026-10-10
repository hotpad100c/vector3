package ml.mypals.vectorthree.mc.gpu;

import java.util.Optional;

public record ColorTargetState(Optional<BlendFunction> blendFunction, GpuFormat format, int writeMask) {
    public static final int WRITE_NONE = 0;
    public static final int WRITE_COLOR = 7;
    public static final int WRITE_ALPHA = 8;
    public static final int WRITE_ALL = 15;

    public ColorTargetState(BlendFunction blend) {
        this(Optional.of(blend), GpuFormat.RGBA8_UNORM, WRITE_ALL);
    }
}
