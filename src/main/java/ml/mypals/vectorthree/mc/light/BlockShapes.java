package ml.mypals.vectorthree.mc.light;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import ml.mypals.vectorthree.core.light.ShapeGrid;
import ml.mypals.vectorthree.core.light.VoxelLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.TintedGlassBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** What every block state does to light: nothing, stop it, or one of the shapes in the palette the shaders read. */
final class BlockShapes {
    static final int NOTHING = 0, SOLID = 1, FIRST_SHAPE = 2;
    private static final int CLEAR = 0x8C8C8C;
    private static final Direction[] FACES = Arrays.copyOf(Direction.values(), 7);
    private static final Map<BlockState, Integer> KINDS = new IdentityHashMap<>();
    private static final Map<List<Integer>, Integer> PALETTE = new HashMap<>();
    private static GpuBuffer buffer;

    private BlockShapes() {}

    static GpuBuffer buffer() { return buffer; }

    static void ensure() {
        if (buffer != null) return;
        buffer = RenderSystem.getDevice().createBuffer(() -> "vector3_voxel_shapes",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST,
                VoxelLayout.MAX_SHAPES * VoxelLayout.SHAPE_WORDS * 4);
    }

    static void clear() {
        KINDS.clear();
        PALETTE.clear();
        if (buffer != null) buffer.close();
        buffer = null;
    }

    static int kind(BlockState state) {
        Integer known = KINDS.get(state);
        if (known != null) return known;
        int kind = compute(state);
        KINDS.put(state, kind);
        return kind;
    }

    private static int compute(BlockState state) {
        if (state.isAir()) return NOTHING;
        Block block = state.getBlock();
        if (state.isSolidRender() || state.is(BlockTags.LEAVES) || block instanceof TintedGlassBlock) return SOLID;
        if (state.getRenderShape() == RenderShape.INVISIBLE) return NOTHING;
        if (block instanceof StainedGlassBlock glass) return intern(full(), tint(glass.getColor().getTextureDiffuseColor()));
        if (block instanceof HalfTransparentBlock && !(block instanceof WaterloggedTransparentBlock))
            return intern(full(), CLEAR);
        VoxelShape collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (collision.isEmpty() && !(block instanceof FenceGateBlock)) return NOTHING;
        if (block instanceof StainedGlassPaneBlock pane)
            return intern(model(state, false), tint(pane.getColor().getTextureDiffuseColor()));
        if (block == Blocks.GLASS_PANE) return intern(model(state, false), CLEAR);
        ShapeGrid grid = model(state, true);
        return grid.isFull() ? SOLID : intern(grid, VoxelLayout.SHAPE_OPAQUE);
    }

    private static ShapeGrid full() {
        ShapeGrid grid = new ShapeGrid();
        grid.fill();
        return grid;
    }

    /** What is left of white light behind a pane of this colour; dark dyes stay dark. */
    private static int tint(int color) {
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        float scale = 0.85f / Math.max(0.5f, Math.max(red, Math.max(green, blue)) / 255f);
        return Math.round(red * scale) << 16 | Math.round(green * scale) << 8 | Math.round(blue * scale);
    }

    private static int intern(ShapeGrid grid, int header) {
        if (grid.isEmpty()) return NOTHING;
        if (grid.isFull()) header |= VoxelLayout.SHAPE_FULL;
        int[] words = new int[VoxelLayout.SHAPE_WORDS];
        words[0] = header;
        System.arraycopy(grid.words(), 0, words, 1, VoxelLayout.PLANE);
        List<Integer> key = Arrays.stream(words).boxed().toList();
        Integer known = PALETTE.get(key);
        if (known != null) return known;
        int index = PALETTE.size();
        if (index >= VoxelLayout.MAX_SHAPES) return NOTHING;
        VoxelWorld.upload(buffer, words, 0, words.length, index * VoxelLayout.SHAPE_WORDS);
        PALETTE.put(key, FIRST_SHAPE + index);
        return FIRST_SHAPE + index;
    }

    private static ShapeGrid model(BlockState state, boolean holes) {
        ShapeGrid grid = new ShapeGrid();
        List<BlockStateModelPart> parts = new ArrayList<>();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state)
                .collectParts(RandomSource.create(42), parts);
        for (BlockStateModelPart part : parts)
            for (Direction face : FACES)
                for (BakedQuad quad : part.getQuads(face)) mark(grid, quad, holes);
        // Chests, beds and the like are drawn by an entity renderer and have no model of their own.
        if (grid.isEmpty()) {
            VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            shape.forAllBoxes(grid::box);
        }
        return grid;
    }

    private static void mark(ShapeGrid grid, BakedQuad quad, boolean holes) {
        float[] corners = new float[12];
        float[] u = new float[4], v = new float[4];
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        for (int i = 0; i < 4; i++) {
            Vector3fc corner = quad.position(i);
            corners[i * 3] = corner.x();
            corners[i * 3 + 1] = corner.y();
            corners[i * 3 + 2] = corner.z();
            u[i] = (UVPair.unpackU(quad.packedUV(i)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
            v[i] = (UVPair.unpackV(quad.packedUV(i)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
        }
        SpriteContents contents = sprite.contents();
        boolean open = holes && quad.materialInfo().layer() != ChunkSectionLayer.SOLID;
        grid.face(corners, (s, t) -> open && contents.isTransparent(0,
                texel(u, s, t, contents.width()), texel(v, s, t, contents.height())));
    }

    private static int texel(float[] corner, float s, float t, int size) {
        float value = (corner[0] * (1 - s) + corner[1] * s) * (1 - t) + (corner[3] * (1 - s) + corner[2] * s) * t;
        return Math.clamp((int) (value * size), 0, size - 1);
    }
}
