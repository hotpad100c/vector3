package ml.mypals.vectorthree.core.light;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShapeGridTest {
    @Test
    void aSlabFillsTheLowerHalf() {
        ShapeGrid grid = new ShapeGrid();
        grid.box(0, 0, 0, 1, 0.5, 1);

        assertTrue(grid.get(0, 7, 15));
        assertFalse(grid.get(0, 8, 15));
        assertFalse(grid.isFull());
    }

    @Test
    void aFaceMarksTheCellsBehindIt() {
        ShapeGrid grid = new ShapeGrid();
        grid.face(new float[]{0, 0.5f, 0, 0, 0.5f, 1, 1, 0.5f, 1, 1, 0.5f, 0}, (s, t) -> false);

        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) {
                assertTrue(grid.get(x, 7, z));
                assertFalse(grid.get(x, 8, z));
            }
    }

    @Test
    void holesInTheTextureStayOpen() {
        ShapeGrid grid = new ShapeGrid();
        grid.face(new float[]{0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, (s, t) -> s < 0.5f);

        assertFalse(grid.get(3, 15, 3));
        assertTrue(grid.get(3, 15, 12));
    }

    @Test
    void facesOutsideTheBlockAreIgnored() {
        ShapeGrid grid = new ShapeGrid();
        grid.face(new float[]{0, 1.5f, 0, 0, 1.5f, 1, 1, 1.5f, 1, 1, 1.5f, 0}, (s, t) -> false);

        assertTrue(grid.isEmpty());
    }
}
