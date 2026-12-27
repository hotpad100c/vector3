package ml.mypals.vectorthree.fb.editor;

import ml.mypals.vectorthree.core.Mod;
import com.moulberry.flashback.editor.ui.ReplayUI;
import imgui.moulberry90.ImFontAtlas;
import imgui.moulberry90.ImFontConfig;
import imgui.moulberry90.ImFontGlyphRangesBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.lwjgl.stb.STBTTFontinfo;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;

import static org.lwjgl.stb.STBTruetype.stbtt_FindGlyphIndex;
import static org.lwjgl.stb.STBTruetype.stbtt_GetFontOffsetForIndex;
import static org.lwjgl.stb.STBTruetype.stbtt_InitFont;

public final class VectorIcons {
    public static final char SHAPE_TRACK = '\uF500';
    public static final char LOOK_TO_TRACK = '\uF501';
    public static final char SKIP_TRACK = '\uF502';
    public static final char DOLLY_ZOOM_TRACK = '\uF503';
    public static final char CLIPS_TRACK = '\uF504';
    public static final char LOOP_TRACK = '\uF505';
    public static final char FADE_TRACK = '\uF506';
    public static final char POSE_TRACK = '\uF507';
    public static final char LIGHT_TRACK = '\uF508';
    private static final char FIRST_SHAPE_TYPE = '\uF510';
    private static final List<String> SHAPE_TYPES = List.of("box", "sphere", "face_circle", "cylinder", "cone",
            "line", "line_strip", "text", "block", "item", "entity", "obj", "arrow", "image", "video", "area", "particle", "blast");
    private static final char FIRST = '\uF500';
    private static final char LAST = '\uF5FF';
    private static final Identifier FONT = Mod.id("ui/icons.ttf");

    private static final BitSet present = new BitSet();
    private static @Nullable ImFontConfig lastConfig;

    private VectorIcons() {}

    public static String icon(char glyph, String fallback) {
        return present.get(glyph) ? String.valueOf(glyph) : fallback;
    }

    public static String withShapeIcon(@Nullable String shapeType, String label) {
        if ("light".equals(shapeType)) return present.get(LIGHT_TRACK) ? LIGHT_TRACK + " " + label : label;
        int index = shapeType == null ? -1 : SHAPE_TYPES.indexOf(shapeType);
        if (index < 0) return label;
        char glyph = (char) (FIRST_SHAPE_TYPE + index);
        return present.get(glyph) ? glyph + " " + label : label;
    }

    public static void mergeInto(ImFontAtlas atlas) {
        present.clear();
        byte[] bytes = readFont();
        if (bytes == null) return;
        ImFontGlyphRangesBuilder ranges = new ImFontGlyphRangesBuilder();
        ByteBuffer data = ByteBuffer.allocateDirect(bytes.length).put(bytes).flip();
        STBTTFontinfo info = STBTTFontinfo.malloc();
        try {
            if (!stbtt_InitFont(info, data, stbtt_GetFontOffsetForIndex(data, 0))) {
                Mod.LOGGER.warn("Icon font {} is not a readable TrueType/OpenType font", FONT);
                return;
            }
            for (char glyph = FIRST; glyph <= LAST; glyph++) {
                if (stbtt_FindGlyphIndex(info, glyph) != 0) {
                    present.set(glyph);
                    ranges.addChar(glyph);
                }
            }
        } finally {
            info.free();
        }
        if (present.isEmpty()) return;

        // The atlas keeps pointing into the config until it is built, so it lives until the next rebuild.
        if (lastConfig != null) lastConfig.destroy();
        ImFontConfig config = new ImFontConfig();
        lastConfig = config;
        config.setMergeMode(true);
        config.setOversampleH(2);
        config.setOversampleV(2);
        config.setGlyphOffset(0, (int) (5 * ReplayUI.getUiScale()));
        atlas.addFontFromMemoryTTF(bytes, (int) (20 * ReplayUI.getUiScale()), config, ranges.buildRanges());
    }

    private static byte @Nullable [] readFont() {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(FONT);
        if (resource.isEmpty()) return null;
        try (InputStream stream = resource.get().open()) {
            return stream.readAllBytes();
        } catch (Exception exception) {
            Mod.LOGGER.warn("Could not read icon font {}", FONT, exception);
            return null;
        }
    }
}
