package ml.mypals.vectorthree.core.port;

import ml.mypals.vectorthree.core.shape.ShapeState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public interface ShapeEditing {
    @Nullable String selectedShapeId();

    boolean screenSpace();

    boolean ownsScreenOverlay(Identifier id);

    @Nullable ShapeState stateAt(String shapeId, double tick);

    int lastKeyframeTick(String shapeId);

    ShapeEditing NONE = new ShapeEditing() {
        public @Nullable ShapeState stateAt(String shapeId, double tick) { return null; }
        public int lastKeyframeTick(String shapeId) { return -1; }
        public @Nullable String selectedShapeId() { return null; }
        public boolean screenSpace() { return false; }
        public boolean ownsScreenOverlay(Identifier id) { return false; }
    };
}
