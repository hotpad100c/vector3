package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import ml.mypals.vectorthree.mc.pose.EntityParts;
import ml.mypals.vectorthree.mc.shape.entity.ShapeEntities;
import ml.mypals.vectorthree.mc.shape.model.TexturedObjShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class WorldTools {
    private static final int MAX_VOLUME = 65_536;
    private static final int MAX_BLOCKS = 4_000;

    private WorldTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("get_blocks",
                "Lists the non-air blocks in a box of the world as it is shown now (in a replay: at the playhead). Blocks are grouped by block state, each with its positions.",
                Schema.object().vector("from", "Corner [x, y, z]", true).vector("to", "Opposite corner [x, y, z]", true),
                args -> ClientThread.call(() -> blocks(args)));
        tools.add("list_pose_parts",
                "Lists the posable part names of an entity (uuid from list_entities) or of an entity / obj shape (shape id), "
                        + "and the uuid to put in a vector3_entity_pose keyframe's entity field.",
                Schema.object().string("entity", "World entity uuid", false).string("shape", "Entity or obj shape id", false),
                args -> ClientThread.call(() -> parts(args)));
    }

    private static ToolResult parts(Args args) {
        UUID uuid;
        if (args.has("shape")) uuid = ShapeEntities.uuidOf(args.string("shape"));
        else if (args.has("entity")) uuid = UUID.fromString(args.string("entity"));
        else throw new ToolException("Give entity or shape");
        List<String> names;
        TexturedObjShape obj = ShapeEntities.objShape(uuid);
        if (obj != null) {
            names = obj.partNames();
        } else {
            Entity entity = ShapeEntities.resolve(uuid);
            if (entity == null) throw new ToolException("No such entity or shape at the playhead");
            names = EntityParts.names(entity);
        }
        JsonObject json = new JsonObject();
        json.addProperty("entity", uuid.toString());
        JsonArray list = new JsonArray();
        names.forEach(list::add);
        json.add("parts", list);
        return ToolResult.json(json);
    }

    private static ToolResult blocks(Args args) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) throw new ToolException("Not in a world");
        BlockPos a = pos(args.get("from")), b = pos(args.get("to"));
        BlockPos min = BlockPos.min(a, b), max = BlockPos.max(a, b);
        long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (volume > MAX_VOLUME) throw new ToolException("Box too large (" + volume + " blocks, at most " + MAX_VOLUME + ")");
        Map<String, JsonArray> byState = new LinkedHashMap<>();
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (++count > MAX_BLOCKS) break;
            JsonArray position = new JsonArray();
            position.add(pos.getX());
            position.add(pos.getY());
            position.add(pos.getZ());
            byState.computeIfAbsent(state.toString().replace("Block{", "").replace("}", ""), key -> new JsonArray()).add(position);
        }
        JsonObject json = new JsonObject();
        JsonObject states = new JsonObject();
        byState.forEach(states::add);
        json.add("blocks", states);
        json.addProperty("count", Math.min(count, MAX_BLOCKS));
        if (count > MAX_BLOCKS) json.addProperty("truncated", true);
        return ToolResult.json(json);
    }

    private static BlockPos pos(JsonElement element) {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != 3) {
            throw new ToolException("Positions must be [x, y, z]");
        }
        JsonArray array = element.getAsJsonArray();
        return BlockPos.containing(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
    }
}
