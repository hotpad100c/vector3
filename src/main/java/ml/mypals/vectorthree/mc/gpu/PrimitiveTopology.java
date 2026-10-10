package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.vertex.VertexFormat;

public enum PrimitiveTopology {
    TRIANGLES,
    QUADS,
    LINES,
    LINE_STRIP,
    TRIANGLE_STRIP,
    TRIANGLE_FAN;

    public VertexFormat.Mode mode() {
        return switch (this) {
            case TRIANGLES -> VertexFormat.Mode.TRIANGLES;
            case QUADS -> VertexFormat.Mode.QUADS;
            case LINES -> VertexFormat.Mode.LINES;
            case LINE_STRIP -> VertexFormat.Mode.LINE_STRIP;
            case TRIANGLE_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP;
            case TRIANGLE_FAN -> VertexFormat.Mode.TRIANGLE_FAN;
        };
    }

    public static PrimitiveTopology of(VertexFormat.Mode mode) {
        return switch (mode) {
            case TRIANGLES -> TRIANGLES;
            case QUADS -> QUADS;
            case LINES -> LINES;
            case LINE_STRIP -> LINE_STRIP;
            case TRIANGLE_STRIP -> TRIANGLE_STRIP;
            case TRIANGLE_FAN -> TRIANGLE_FAN;
            default -> TRIANGLES;
        };
    }
}
