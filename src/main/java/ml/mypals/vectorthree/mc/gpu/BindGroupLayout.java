package ml.mypals.vectorthree.mc.gpu;

import java.util.ArrayList;
import java.util.List;

public final class BindGroupLayout {
    public record Entry(String name, UniformType type, GpuFormat texelFormat) {}

    private final List<Entry> entries;

    private BindGroupLayout(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<Entry> entries() {
        return entries;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final List<Entry> entries = new ArrayList<>();

        public Builder withSampler(String name) {
            entries.add(new Entry(name, UniformType.COMBINED_IMAGE_SAMPLER, null));
            return this;
        }

        public Builder withUniform(String name, UniformType type) {
            entries.add(new Entry(name, type, null));
            return this;
        }

        public Builder withUniform(String name, UniformType type, GpuFormat format) {
            entries.add(new Entry(name, type, format));
            return this;
        }

        public BindGroupLayout build() {
            return new BindGroupLayout(entries);
        }
    }
}
