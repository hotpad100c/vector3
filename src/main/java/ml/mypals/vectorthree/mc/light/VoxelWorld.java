package ml.mypals.vectorthree.mc.light;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.core.light.VoxelLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class VoxelWorld {
    private static final long BUDGET_NANOS = 2_500_000L;
    private static final long NONE = Long.MIN_VALUE;
    private static final int[][] ORDER = windowOrder();
    private static final Set<Long> DIRTY_SECTIONS = new HashSet<>();
    private static final Set<Long> DIRTY_COLUMNS = new HashSet<>();

    private static ClientLevel world;
    private static GpuBuffer tagBuffer, bitBuffer, pageBuffer, boxBuffer;
    private static int boxCount;
    private static final List<Occluder> OCCLUDERS = new ArrayList<>();
    private static final IntArrayList FREE_PAGES = new IntArrayList();
    private static int generation;
    private static long[] slotKey;
    private static int[] tags, bits;
    private static final int[] page = new int[VoxelLayout.PAGE_WORDS];
    private static boolean tagsDirty;
    private static int minX, minY, minZ;
    private static boolean ready;

    private record Occluder(AABB hitbox, AABB bounds, List<Matrix4f> parts) {}

    private VoxelWorld() {}

    public static boolean occluder(BlockState state) {
        return BlockShapes.kind(state) != BlockShapes.NOTHING;
    }

    public static void blockChanged(BlockPos pos, BlockState before, BlockState after) {
        if (tagBuffer == null || world == null || BlockShapes.kind(before) == BlockShapes.kind(after)) return;
        DIRTY_SECTIONS.add(VoxelLayout.key(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4));
    }

    public static void columnChanged(int chunkX, int chunkZ) {
        if (world == null) return;
        DIRTY_COLUMNS.add(VoxelLayout.key(chunkX, 0, chunkZ));
    }

    public static boolean contains(Vec3 position) {
        double x = position.x - minX * 16.0, y = position.y - minY * 16.0, z = position.z - minZ * 16.0;
        return x >= 0 && y >= 0 && z >= 0 && x < VoxelLayout.GX * 16 && y < VoxelLayout.GY * 16
                && z < VoxelLayout.GZ * 16;
    }

    public static GpuBuffer tags() { return tagBuffer; }
    public static GpuBuffer bits() { return bitBuffer; }
    public static GpuBuffer pages() { return pageBuffer; }
    public static GpuBuffer shapes() { return BlockShapes.buffer(); }
    public static GpuBuffer boxes() { return boxBuffer; }
    public static int boxCount() { return ready ? boxCount : 0; }

    /** Changes whenever the copy of the blocks does. */
    public static int generation() { return generation; }

    public static boolean entityNear(Light light) {
        AABB reach = reach(light);
        for (Occluder occluder : OCCLUDERS) if (occluder.bounds.intersects(reach)) return true;
        return false;
    }

    private static AABB reach(Light light) {
        double reach = light.radius() * 2.5;
        if (light.type() == Light.Type.AREA)
            reach = Math.max(reach, light.areaReach() + light.radius() + Math.max(light.areaWidth(), light.areaHeight()));
        return new AABB(light.position(), light.position()).inflate(reach);
    }

    public static boolean ready() { return ready; }
    public static float originX(Vec3 camera) { return (float) (camera.x - minX * 16.0); }
    public static float originY(Vec3 camera) { return (float) (camera.y - minY * 16.0); }
    public static float originZ(Vec3 camera) { return (float) (camera.z - minZ * 16.0); }
    public static int minX() { return minX; }
    public static int minY() { return minY; }
    public static int minZ() { return minZ; }

    public static void clear() {
        world = null;
        ready = false;
        DIRTY_SECTIONS.clear();
        DIRTY_COLUMNS.clear();
        if (tagBuffer != null) tagBuffer.close();
        if (bitBuffer != null) bitBuffer.close();
        if (pageBuffer != null) pageBuffer.close();
        if (boxBuffer != null) boxBuffer.close();
        BlockShapes.clear();
        OCCLUDERS.clear();
        FREE_PAGES.clear();
        generation++;
        tagBuffer = null;
        bitBuffer = null;
        pageBuffer = null;
        boxBuffer = null;
        boxCount = 0;
        slotKey = null;
        tags = null;
        bits = null;
    }

    public static boolean update(ClientLevel level, Vec3 camera, List<Light> lights, Entity hidden) {
        if (level != null && world != level) {
            clear();
            world = level;
        }
        ensureBuffers();
        if (level == null || lights.isEmpty()) {
            ready = false;
            return false;
        }
        int cameraX = (int) Math.floor(camera.x) >> 4, cameraY = (int) Math.floor(camera.y) >> 4,
                cameraZ = (int) Math.floor(camera.z) >> 4;
        minX = cameraX - VoxelLayout.GX / 2;
        minY = cameraY - VoxelLayout.GY / 2;
        minZ = cameraZ - VoxelLayout.GZ / 2;
        applyDirty();
        long deadline = System.nanoTime() + BUDGET_NANOS;
        int built = 0;
        for (int[] offset : ORDER) {
            int sx = minX + offset[0], sy = minY + offset[1], sz = minZ + offset[2];
            int slot = VoxelLayout.slot(sx, sy, sz);
            long key = VoxelLayout.key(sx, sy, sz);
            if (slotKey[slot] == key) continue;
            scan(level, sx, sy, sz, slot);
            slotKey[slot] = key;
            generation++;
            if ((++built & 3) == 0 && System.nanoTime() > deadline) break;
        }
        if (tagsDirty) {
            upload(tagBuffer, tags, 0, tags.length, 0);
            tagsDirty = false;
        }
        collectBoxes(level, camera, lights, hidden);
        ready = true;
        return true;
    }

    private static void ensureBuffers() {
        if (tagBuffer != null) return;
        slotKey = new long[VoxelLayout.SLOTS];
        Arrays.fill(slotKey, NONE);
        tags = new int[VoxelLayout.SLOTS * 2];
        Arrays.fill(tags, VoxelLayout.SLOTS, tags.length, -1);
        for (int i = VoxelLayout.PAGES - 1; i >= 0; i--) FREE_PAGES.add(i);
        bits = new int[VoxelLayout.SLOTS * VoxelLayout.WORDS];
        tagBuffer = RenderSystem.getDevice().createBuffer(() -> "vector3_voxel_tags",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, VoxelLayout.SLOTS * 8);
        bitBuffer = RenderSystem.getDevice().createBuffer(() -> "vector3_voxel_bits",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST,
                VoxelLayout.SLOTS * VoxelLayout.WORDS * 4);
        pageBuffer = RenderSystem.getDevice().createBuffer(() -> "vector3_voxel_pages",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST,
                VoxelLayout.PAGES * VoxelLayout.PAGE_WORDS * 4);
        BlockShapes.ensure();
        boxBuffer = RenderSystem.getDevice().createBuffer(() -> "vector3_voxel_boxes",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, (VoxelLayout.MAX_BOXES * VoxelLayout.BOX_TEXELS
                + VoxelLayout.MAX_PARTS * VoxelLayout.PART_TEXELS) * 16);
        tagsDirty = true;
    }

    private static void applyDirty() {
        if (!DIRTY_SECTIONS.isEmpty()) {
            for (long key : DIRTY_SECTIONS) {
                for (int slot = 0; slot < slotKey.length; slot++) if (slotKey[slot] == key) slotKey[slot] = NONE;
            }
            DIRTY_SECTIONS.clear();
        }
        if (!DIRTY_COLUMNS.isEmpty()) {
            for (long column : DIRTY_COLUMNS) {
                int cx = (int) (column << 38 >> 38), cz = (int) (column >> 26 << 38 >> 38);
                for (int sy = minY; sy < minY + VoxelLayout.GY; sy++) {
                    int slot = VoxelLayout.slot(cx, sy, cz);
                    if (slotKey[slot] == VoxelLayout.key(cx, sy, cz)) slotKey[slot] = NONE;
                }
            }
            DIRTY_COLUMNS.clear();
        }
    }

    private static void scan(ClientLevel level, int sx, int sy, int sz, int slot) {
        int base = slot * VoxelLayout.WORDS;
        int flags = 0;
        LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, ChunkStatus.FULL, false);
        int index = level.getSectionIndexFromSectionY(sy);
        if (chunk != null) {
            flags = VoxelLayout.PRESENT;
            if (index >= 0 && index < level.getSectionsCount()) {
                LevelChunkSection section = chunk.getSection(index);
                if (!section.hasOnlyAir() && section.maybeHas(VoxelWorld::occluder)) {
                    flags = fill(section, base, slot, flags);
                    if ((flags & VoxelLayout.FILLED) != 0) upload(bitBuffer, bits, base, VoxelLayout.WORDS, base);
                }
            }
        }
        if ((flags & VoxelLayout.SHAPED) == 0) releasePage(slot);
        int tag = chunk == null ? 0 : VoxelLayout.tag(sx, sy, sz, flags);
        if (tags[slot] != tag) {
            tags[slot] = tag;
            tagsDirty = true;
        }
    }

    private static int fill(LevelChunkSection section, int base, int slot, int flags) {
        Arrays.fill(bits, base, base + VoxelLayout.WORDS, 0);
        Arrays.fill(page, 0);
        boolean paged = false;
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    int kind = BlockShapes.kind(section.getBlockState(x, y, z));
                    if (kind == BlockShapes.NOTHING) continue;
                    if (kind == BlockShapes.SOLID) {
                        VoxelLayout.set(bits, base, x, y, z);
                        flags |= VoxelLayout.FILLED;
                        continue;
                    }
                    if (!paged) {
                        if (!takePage(slot)) continue;
                        paged = true;
                    }
                    VoxelLayout.setShaped(bits, base, x, y, z);
                    VoxelLayout.setShape(page, x, y, z, kind - BlockShapes.FIRST_SHAPE);
                    flags |= VoxelLayout.FILLED | VoxelLayout.SHAPED;
                }
        if (paged) upload(pageBuffer, page, 0, page.length, tags[VoxelLayout.SLOTS + slot] * VoxelLayout.PAGE_WORDS);
        return flags;
    }

    private static boolean takePage(int slot) {
        int at = VoxelLayout.SLOTS + slot;
        if (tags[at] >= 0) return true;
        if (FREE_PAGES.isEmpty()) return false;
        tags[at] = FREE_PAGES.removeInt(FREE_PAGES.size() - 1);
        tagsDirty = true;
        return true;
    }

    private static void releasePage(int slot) {
        int at = VoxelLayout.SLOTS + slot;
        if (tags[at] < 0) return;
        FREE_PAGES.add(tags[at]);
        tags[at] = -1;
        tagsDirty = true;
    }

    private static void collectBoxes(ClientLevel level, Vec3 camera, List<Light> lights, Entity hidden) {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Entity> found = new ArrayList<>();
        List<AABB> reaches = lights.stream().map(VoxelWorld::reach).toList();
        double limit = VoxelLayout.GX * 8.0;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity == hidden || entity.isRemoved() || entity.isInvisible() || entity.isSpectator()) continue;
            if (!(entity instanceof LivingEntity) && !(entity instanceof VehicleEntity)) continue;
            AABB box = entity.getBoundingBox();
            if (box.getXsize() > 6 || box.getYsize() > 6 || box.getZsize() > 6) continue;
            if (box.getXsize() < 0.2 || box.getYsize() < 0.2 || box.getZsize() < 0.2) continue;
            if (entity.distanceToSqr(camera) > limit * limit) continue;
            AABB near = box.inflate(2);
            if (reaches.stream().noneMatch(near::intersects)) continue;
            found.add(entity);
        }
        found.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(camera)));
        OCCLUDERS.clear();
        boxCount = Math.min(found.size(), VoxelLayout.MAX_BOXES);
        if (boxCount == 0) return;
        int partCount = 0;
        for (Entity entity : found.subList(0, boxCount)) {
            AABB hitbox = entity.getBoundingBox().move(entity.getPosition(partial).subtract(entity.position()));
            List<Matrix4f> parts = EntityParts.of(entity, camera, partial);
            if (partCount + parts.size() > VoxelLayout.MAX_PARTS) parts = List.of();
            partCount += parts.size();
            OCCLUDERS.add(new Occluder(hitbox, parts.isEmpty() ? hitbox : bounds(parts, camera), parts));
        }
        uploadOccluders(camera, partCount);
    }

    private static AABB bounds(List<Matrix4f> parts, Vec3 camera) {
        Vector3f low = new Vector3f(Float.MAX_VALUE), high = new Vector3f(-Float.MAX_VALUE), corner = new Vector3f();
        for (Matrix4f part : parts)
            for (int i = 0; i < 8; i++) {
                part.transformPosition(i & 1, i >> 1 & 1, i >> 2, corner);
                low.min(corner);
                high.max(corner);
            }
        return new AABB(low.x, low.y, low.z, high.x, high.y, high.z).move(camera);
    }

    private static void uploadOccluders(Vec3 camera, int partCount) {
        int head = VoxelLayout.MAX_BOXES * VoxelLayout.BOX_TEXELS * 16;
        int size = head + partCount * VoxelLayout.PART_TEXELS * 16;
        ByteBuffer data = MemoryUtil.memCalloc(size).order(ByteOrder.nativeOrder());
        try {
            int first = 0;
            for (Occluder occluder : OCCLUDERS) {
                corner(data, occluder.bounds.getMinPosition(), first);
                corner(data, occluder.bounds.getMaxPosition(), occluder.parts.size());
                corner(data, occluder.hitbox.getMinPosition(), 0);
                corner(data, occluder.hitbox.getMaxPosition(), 0);
                first += occluder.parts.size();
            }
            data.position(head);
            Vector3f origin = new Vector3f(originX(camera), originY(camera), originZ(camera));
            for (Occluder occluder : OCCLUDERS)
                for (Matrix4f part : occluder.parts) {
                    Matrix4f inverse = new Matrix4f().translation(origin).mul(part).invert();
                    data.putFloat(inverse.m00()).putFloat(inverse.m10()).putFloat(inverse.m20()).putFloat(inverse.m30());
                    data.putFloat(inverse.m01()).putFloat(inverse.m11()).putFloat(inverse.m21()).putFloat(inverse.m31());
                    data.putFloat(inverse.m02()).putFloat(inverse.m12()).putFloat(inverse.m22()).putFloat(inverse.m32());
                }
            data.position(0).limit(size);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(boxBuffer.slice(0, size), data);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    private static void corner(ByteBuffer data, Vec3 corner, float extra) {
        data.putFloat((float) (corner.x - minX * 16.0)).putFloat((float) (corner.y - minY * 16.0))
                .putFloat((float) (corner.z - minZ * 16.0)).putFloat(extra);
    }

    static void upload(GpuBuffer buffer, int[] source, int offset, int count, int target) {
        ByteBuffer data = MemoryUtil.memAlloc(count * 4);
        try {
            data.order(ByteOrder.nativeOrder()).asIntBuffer().put(source, offset, count);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(
                    buffer.slice((long) target * 4, (long) count * 4), data);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    private static int[][] windowOrder() {
        List<int[]> offsets = new ArrayList<>();
        for (int y = 0; y < VoxelLayout.GY; y++)
            for (int z = 0; z < VoxelLayout.GZ; z++)
                for (int x = 0; x < VoxelLayout.GX; x++) offsets.add(new int[]{x, y, z});
        int cx = VoxelLayout.GX / 2, cy = VoxelLayout.GY / 2, cz = VoxelLayout.GZ / 2;
        offsets.sort(Comparator.comparingInt(o -> (o[0] - cx) * (o[0] - cx) + (o[1] - cy) * (o[1] - cy) * 4
                + (o[2] - cz) * (o[2] - cz)));
        return offsets.toArray(new int[0][]);
    }
}
