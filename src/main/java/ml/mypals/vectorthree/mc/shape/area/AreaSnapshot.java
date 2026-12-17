package ml.mypals.vectorthree.mc.shape.area;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.NonNull;

// Taken on the main thread like vanilla's RenderRegionCache, then read by a worker: copies of the block palettes in
// [min, max], with tints, light engine and height still answered by the live level as vanilla's section region does.
final class AreaSnapshot implements BlockAndTintGetter {
    private final ClientLevel level;
    private final BlockPos min;
    private final BlockPos max;
    private final int sectionMinX, sectionMinY, sectionMinZ;
    private final int sectionsX, sectionsY, sectionsZ;
    private final PalettedContainer<BlockState>[] sections;
    private final Long2ObjectOpenHashMap<BlockEntity> blockEntities = new Long2ObjectOpenHashMap<>();

    @SuppressWarnings("unchecked")
    AreaSnapshot(ClientLevel level, BlockPos min, BlockPos max) {
        this.level = level;
        this.min = min;
        this.max = max;
        sectionMinX = SectionPos.blockToSectionCoord(min.getX());
        sectionMinY = SectionPos.blockToSectionCoord(min.getY());
        sectionMinZ = SectionPos.blockToSectionCoord(min.getZ());
        sectionsX = SectionPos.blockToSectionCoord(max.getX()) - sectionMinX + 1;
        sectionsY = SectionPos.blockToSectionCoord(max.getY()) - sectionMinY + 1;
        sectionsZ = SectionPos.blockToSectionCoord(max.getZ()) - sectionMinZ + 1;
        sections = new PalettedContainer[sectionsX * sectionsY * sectionsZ];
        for (int sx = 0; sx < sectionsX; sx++) {
            for (int sz = 0; sz < sectionsZ; sz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(sectionMinX + sx, sectionMinZ + sz, false);
                if (chunk == null) continue;
                LevelChunkSection[] chunkSections = chunk.getSections();
                for (int sy = 0; sy < sectionsY; sy++) {
                    int index = level.getSectionIndexFromSectionY(sectionMinY + sy);
                    if (index < 0 || index >= chunkSections.length || chunkSections[index].hasOnlyAir()) continue;
                    sections[sectionIndex(sx, sy, sz)] = chunkSections[index].getStates().copy();
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (!blockEntity.isRemoved() && inside(blockEntity.getBlockPos())) {
                        blockEntities.put(blockEntity.getBlockPos().asLong(), blockEntity);
                    }
                }
            }
        }
    }

    BlockPos min() {
        return min;
    }

    BlockPos max() {
        return max;
    }

    private int sectionIndex(int sx, int sy, int sz) {
        return sx + sectionsX * (sy + sectionsY * sz);
    }

    private boolean inside(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    @Override
    public @NonNull BlockState getBlockState(@NonNull BlockPos pos) {
        if (!inside(pos)) return Blocks.AIR.defaultBlockState();
        PalettedContainer<BlockState> section = sections[sectionIndex(
                SectionPos.blockToSectionCoord(pos.getX()) - sectionMinX,
                SectionPos.blockToSectionCoord(pos.getY()) - sectionMinY,
                SectionPos.blockToSectionCoord(pos.getZ()) - sectionMinZ)];
        return section == null ? Blocks.AIR.defaultBlockState() : section.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    @Override
    public @NonNull FluidState getFluidState(@NonNull BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(@NonNull BlockPos pos) {
        return blockEntities.get(pos.asLong());
    }

    @Override
    public @NonNull LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinY() {
        return level.getMinY();
    }

    @Override
    public @NonNull CardinalLighting cardinalLighting() {
        return level.cardinalLighting();
    }

    @Override
    public int getBlockTint(@NonNull BlockPos pos, @NonNull ColorResolver resolver) {
        return level.getBlockTint(pos, resolver);
    }
}
