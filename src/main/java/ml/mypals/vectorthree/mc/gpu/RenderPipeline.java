package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.vertex.VertexFormat;
import ml.mypals.vectorthree.core.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A GL program plus the fixed state a draw with it needs, described the way 26.x's RenderPipeline is. */
public final class RenderPipeline {
    private static final List<RenderPipeline> ALL = new ArrayList<>();
    private static final Pattern IMPORT = Pattern.compile("^\\s*#moj_import\\s+<([^>]+)>\\s*$", Pattern.MULTILINE);

    private final ResourceLocation location;
    private final ResourceLocation vertexShader, fragmentShader;
    private final BindGroupLayout layout;
    private final PrimitiveTopology topology;
    private final ColorTargetState colorTarget;
    private final @Nullable DepthStencilState depth;
    private final boolean cull;
    private final float biasScale, biasUnits;
    private final @Nullable VertexFormat vertexFormat;
    private final Map<String, String> defines;

    private int program;
    private final Map<String, Integer> samplerUnits = new HashMap<>();
    private final Map<String, Integer> texelUnits = new HashMap<>();
    private final Map<String, Integer> blockPoints = new HashMap<>();
    private final Map<String, Integer> locations = new HashMap<>();
    private int vao;

    private RenderPipeline(Builder b) {
        this.location = b.location;
        this.vertexShader = b.vertexShader;
        this.fragmentShader = b.fragmentShader;
        this.layout = b.layout;
        this.topology = b.topology;
        this.colorTarget = b.colorTarget;
        this.depth = b.depth;
        this.cull = b.cull;
        this.biasScale = b.biasScale;
        this.biasUnits = b.biasUnits;
        this.vertexFormat = b.vertexFormat;
        this.defines = Map.copyOf(b.defines);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static RenderPipeline register(RenderPipeline pipeline) {
        ALL.add(pipeline);
        return pipeline;
    }

    /** After a resource reload the shaders may have changed: every program is rebuilt on its next use. */
    public static void invalidateAll() {
        for (RenderPipeline pipeline : ALL) pipeline.destroy();
    }

    public ResourceLocation location() { return location; }
    public BindGroupLayout layout() { return layout; }
    public PrimitiveTopology topology() { return topology; }
    public ColorTargetState colorTarget() { return colorTarget; }
    public @Nullable DepthStencilState depth() { return depth; }
    public boolean cull() { return cull; }
    public float biasScale() { return biasScale; }
    public float biasUnits() { return biasUnits; }
    public @Nullable VertexFormat vertexFormat() { return vertexFormat; }

    int samplerUnit(String name) { return samplerUnits.getOrDefault(name, -1); }
    int texelUnit(String name) { return texelUnits.getOrDefault(name, -1); }
    int blockPoint(String name) { return blockPoints.getOrDefault(name, -1); }

    int uniformLocation(String name) {
        return locations.computeIfAbsent(name, n -> GL20.glGetUniformLocation(program(), n));
    }

    int vao() {
        if (vao == 0) vao = GL30.glGenVertexArrays();
        return vao;
    }

    int program() {
        if (program == 0) link();
        return program;
    }

    private void destroy() {
        if (program != 0) GL20.glDeleteProgram(program);
        program = 0;
        locations.clear();
        samplerUnits.clear();
        texelUnits.clear();
        blockPoints.clear();
    }

    private void link() {
        int vertex = compile(GL20.GL_VERTEX_SHADER, vertexShader, ".vsh");
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, fragmentShader, ".fsh");
        int id = GL20.glCreateProgram();
        GL20.glAttachShader(id, vertex);
        GL20.glAttachShader(id, fragment);
        if (vertexFormat != null) {
            List<String> names = vertexFormat.getElementAttributeNames();
            for (int i = 0; i < names.size(); i++) GL20.glBindAttribLocation(id, i, names.get(i));
        }
        GL20.glLinkProgram(id);
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
        if (GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == 0) {
            String log = GL20.glGetProgramInfoLog(id, 8192);
            GL20.glDeleteProgram(id);
            throw new IllegalStateException("Could not link " + location + ": " + log);
        }
        program = id;
        int unit = 0, point = 1;
        for (BindGroupLayout.Entry entry : layout.entries()) {
            switch (entry.type()) {
                case COMBINED_IMAGE_SAMPLER -> samplerUnits.put(entry.name(), unit++);
                case TEXEL_BUFFER -> texelUnits.put(entry.name(), unit++);
                case UNIFORM_BUFFER -> {
                    int index = GL31.glGetUniformBlockIndex(id, entry.name());
                    if (index != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(id, index, point);
                    blockPoints.put(entry.name(), point++);
                }
            }
        }
        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL20.glUseProgram(id);
        for (Map.Entry<String, Integer> sampler : samplerUnits.entrySet()) {
            int at = GL20.glGetUniformLocation(id, sampler.getKey());
            if (at >= 0) GL20.glUniform1i(at, sampler.getValue());
        }
        for (Map.Entry<String, Integer> texel : texelUnits.entrySet()) {
            int at = GL20.glGetUniformLocation(id, texel.getKey());
            if (at >= 0) GL20.glUniform1i(at, texel.getValue());
        }
        GL20.glUseProgram(previous);
    }

    private int compile(int type, ResourceLocation shader, String extension) {
        String source = preprocess(read(shader, extension), 0);
        StringBuilder defineText = new StringBuilder();
        for (Map.Entry<String, String> define : defines.entrySet())
            defineText.append("#define ").append(define.getKey()).append(' ').append(define.getValue()).append('\n');
        int versionEnd = source.indexOf('\n', source.indexOf("#version"));
        if (versionEnd >= 0) source = source.substring(0, versionEnd + 1) + defineText + source.substring(versionEnd + 1);
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, source);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == 0) {
            String log = GL20.glGetShaderInfoLog(id, 8192);
            GL20.glDeleteShader(id);
            throw new IllegalStateException("Could not compile " + shader + extension + " for " + location + ": " + log);
        }
        return id;
    }

    private static String read(ResourceLocation shader, String extension) {
        ResourceLocation file = shader.withPath(path -> "shaders/" + path + extension);
        try (InputStream in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(file).open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read shader " + file, exception);
        }
    }

    private static String preprocess(String source, int depth) {
        if (depth > 8) throw new IllegalStateException("Shader imports nest too deep");
        Matcher matcher = IMPORT.matcher(source);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            ResourceLocation include = ResourceLocation.parse(matcher.group(1));
            ResourceLocation file = include.withPath(path -> "include/" + path);
            matcher.appendReplacement(result, Matcher.quoteReplacement(preprocess(read(file, ""), depth + 1)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public static final class Builder {
        private ResourceLocation location = Mod.id("pipeline/unnamed");
        private ResourceLocation vertexShader = Mod.id("core/screenquad");
        private ResourceLocation fragmentShader;
        private BindGroupLayout layout = BindGroupLayout.builder().build();
        private PrimitiveTopology topology = PrimitiveTopology.TRIANGLES;
        private ColorTargetState colorTarget = new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM,
                ColorTargetState.WRITE_ALL);
        private DepthStencilState depth;
        private boolean cull = true;
        private float biasScale, biasUnits;
        private VertexFormat vertexFormat;
        private final Map<String, String> defines = new LinkedHashMap<>();

        private static ResourceLocation shader(String name) {
            return name.contains(":") ? ResourceLocation.parse(name) : Mod.id(name);
        }

        public Builder withLocation(ResourceLocation location) { this.location = location; return this; }
        public Builder withVertexShader(String name) { this.vertexShader = shader(name); return this; }
        public Builder withVertexShader(ResourceLocation name) { this.vertexShader = name; return this; }
        public Builder withFragmentShader(String name) { this.fragmentShader = shader(name); return this; }
        public Builder withFragmentShader(ResourceLocation name) { this.fragmentShader = name; return this; }
        public Builder withBindGroupLayout(BindGroupLayout layout) { this.layout = layout; return this; }
        public Builder withPrimitiveTopology(PrimitiveTopology topology) { this.topology = topology; return this; }
        public Builder withColorTargetState(ColorTargetState state) { this.colorTarget = state; return this; }
        public Builder withDepthStencilState(@Nullable DepthStencilState depth) { this.depth = depth; return this; }
        public Builder withDepthStencilState(Optional<DepthStencilState> depth) { this.depth = depth.orElse(null); return this; }
        public Builder withCull(boolean cull) { this.cull = cull; return this; }
        public Builder withDepthBias(float scale, float units) { this.biasScale = scale; this.biasUnits = units; return this; }
        public Builder withVertexFormat(VertexFormat format) { this.vertexFormat = format; return this; }
        public Builder withShaderDefine(String name) { defines.put(name, ""); return this; }
        public Builder withShaderDefine(String name, float value) { defines.put(name, Float.toString(value)); return this; }
        public Builder withShaderDefine(String name, int value) { defines.put(name, Integer.toString(value)); return this; }

        public RenderPipeline build() {
            if (fragmentShader == null) throw new IllegalStateException("A pipeline needs a fragment shader");
            return new RenderPipeline(this);
        }
    }
}
