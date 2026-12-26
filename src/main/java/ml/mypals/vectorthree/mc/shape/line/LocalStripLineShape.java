package ml.mypals.vectorthree.mc.shape.line;

import java.awt.Color;
import java.util.List;
import ml.mypals.ryansrenderingkit.shape.line.StripLineShape;
import net.minecraft.world.phys.Vec3;

/** The strip counterpart of {@link LocalLineShape}. */
public final class LocalStripLineShape extends StripLineShape {
    public LocalStripLineShape(List<Vec3> vertexes, float lineWidth, Color color, boolean seeThrough) {
        super(RenderingType.BATCH, transformer -> {}, vertexes, lineWidth, color, seeThrough);
    }

    @Override
    protected void generateRawGeometry(boolean lerp) {
        getModelVertexes().clear();
        if (getVertexes().size() < 2) return;
        getModelVertexes().addAll(getVertexes());
        int[] indices = new int[getVertexes().size()];
        for (int i = 0; i < indices.length; i++) indices[i] = i;
        setIndexBuffer(indices);
    }
}
