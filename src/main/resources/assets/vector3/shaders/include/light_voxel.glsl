// A GPU copy of the world's light-blocking blocks and of the entities near the camera. The including shader
// declares the LightSettings block first (VoxelOrigin, VoxelMin, VoxelWrap, VoxelDims); the layout mirrors
// core/light/VoxelLayout.java.
uniform usamplerBuffer VoxelTags;
uniform usamplerBuffer VoxelBits;
uniform usamplerBuffer VoxelPages;
uniform usamplerBuffer VoxelShapes;
uniform samplerBuffer VoxelBoxes;

const uint SHAPE_OPAQUE = 1u << 24u;
const uint SHAPE_FULL = 1u << 25u;
const int SHAPE_WORDS = 129;
const int PAGE_WORDS = 2048;
const int MAX_BOXES = 64;

// A view-space point as blocks from the corner of the voxel window.
vec3 voxelFromView(vec3 view) {
    return vec3(dot(WorldX.xyz, view), dot(WorldY.xyz, view), dot(WorldZ.xyz, view)) + VoxelOrigin.xyz;
}

bool voxelInside(vec3 p) {
    return all(greaterThanEqual(p, vec3(0.0))) && all(lessThan(p, vec3(VoxelDims.xyz) * 16.0));
}

// Flags of a section (1 present, 2 holds occluders, 4 holds shaped blocks); 0 when it is not in the copy.
uint voxelSection(ivec3 rel, out int slot) {
    ivec3 absolute = VoxelMin.xyz + rel;
    uint hash = uint(absolute.x) * 73856093u ^ uint(absolute.y) * 19349663u ^ uint(absolute.z) * 83492791u;
    ivec3 wrapped = (VoxelWrap.xyz + rel) % VoxelDims.xyz;
    slot = (wrapped.y * VoxelDims.z + wrapped.z) * VoxelDims.x + wrapped.x;
    uint tag = texelFetch(VoxelTags, slot).r;
    if ((tag >> 3u) != (hash >> 3u) || (tag & 1u) == 0u) return 0u;
    return tag & 7u;
}

// 0 for air, 1 for a block that fills its cell and stops light, 2 + shape for any other.
int voxelCell(int slot, ivec3 local, bool shaped) {
    int bit = (local.y * 16 + local.z) * 16 + local.x;
    int base = slot * 256 + (bit >> 5);
    uint shift = uint(bit & 31);
    if (((texelFetch(VoxelBits, base).r >> shift) & 1u) != 0u) return 1;
    if (!shaped || ((texelFetch(VoxelBits, base + 128).r >> shift) & 1u) == 0u) return 0;
    int page = int(texelFetch(VoxelTags, VoxelDims.x * VoxelDims.y * VoxelDims.z + slot).r);
    uint pair = texelFetch(VoxelPages, page * PAGE_WORDS + (bit >> 1)).r;
    return 2 + int((pair >> uint((bit & 1) * 16)) & 0xFFFFu);
}

float leaveAt(vec3 base, float size, vec3 origin, vec3 inverse_, vec3 forward) {
    vec3 exits = (base + forward * size - origin) * inverse_;
    return min(min(exits.x, exits.y), exits.z);
}

// Distance at which the ray meets the shape in this cell between t and end, or -1. `pass` is the light it lets by.
float shapeHit(int shape, vec3 cell, vec3 origin, vec3 direction, vec3 inverse_, vec3 forward, float t, float end,
        out vec3 pass) {
    int base = shape * SHAPE_WORDS;
    uint header = texelFetch(VoxelShapes, base).r;
    pass = (header & SHAPE_OPAQUE) != 0u ? vec3(0.0)
            : vec3(float((header >> 16u) & 255u), float((header >> 8u) & 255u), float(header & 255u)) / 255.0;
    if ((header & SHAPE_FULL) != 0u) return t;
    for (int i = 0; i < 48; i++) {
        if (t >= end) return -1.0;
        ivec3 m = clamp(ivec3(floor((origin + direction * t - cell) * 16.0)), ivec3(0), ivec3(15));
        int bit = (m.y * 16 + m.z) * 16 + m.x;
        if (((texelFetch(VoxelShapes, base + 1 + (bit >> 5)).r >> uint(bit & 31)) & 1u) != 0u) return t;
        t = max(t, leaveAt(cell + vec3(m) / 16.0, 1.0 / 16.0, origin, inverse_, forward)) + 5e-4;
    }
    return -1.0;
}

// How much light gets along a ray (window-relative blocks) through the blocks: 0 when something opaque is in the
// way, tinted behind glass. Empty and unknown sections are crossed in one step; `unknown` is set when the ray
// went through a section that is not in the copy yet.
vec3 voxelTransmit(vec3 origin, vec3 direction, float span, int maxSteps, out bool unknown) {
    unknown = false;
    vec3 safe = direction + vec3(lessThan(abs(direction), vec3(1e-6))) * 1e-6;
    vec3 inverse_ = 1.0 / safe;
    vec3 forward = step(0.0, safe);
    vec3 limit = vec3(VoxelDims.xyz) * 16.0;
    vec3 transmit = vec3(1.0);
    float t = 0.0;
    for (int i = 0; i < maxSteps; i++) {
        if (t >= span) return transmit;
        vec3 p = origin + direction * t;
        if (any(lessThan(p, vec3(0.0))) || any(greaterThanEqual(p, limit))) {
            unknown = true;
            return transmit;
        }
        ivec3 cell = ivec3(floor(p));
        ivec3 rel = cell / 16;
        int slot;
        uint flags = voxelSection(rel, slot);
        float next;
        if ((flags & 2u) != 0u) {
            int content = voxelCell(slot, cell - rel * 16, (flags & 4u) != 0u);
            if (content == 1) return vec3(0.0);
            next = leaveAt(vec3(cell), 1.0, origin, inverse_, forward);
            if (content > 1) {
                vec3 pass;
                // Rounded to 1/16 block, a shape can stick out of the surface the ray starts on.
                if (shapeHit(content - 2, vec3(cell), origin, direction, inverse_, forward, max(t, 0.07),
                        min(next, span), pass) >= 0.0) {
                    transmit *= pass;
                    if (max(max(transmit.r, transmit.g), transmit.b) < 0.03) return vec3(0.0);
                }
            }
        } else {
            if (flags == 0u) unknown = true;
            next = leaveAt(vec3(rel * 16), 16.0, origin, inverse_, forward);
        }
        t = max(t, next) + 1e-3;
    }
    return transmit;
}

// Where a ray enters and leaves a box; it misses when the first is larger.
vec2 boxSpan(vec3 low, vec3 high, vec3 origin, vec3 inverse_) {
    vec3 a = (low - origin) * inverse_;
    vec3 b = (high - origin) * inverse_;
    return vec2(max(max(min(a.x, b.x), min(a.y, b.y)), min(a.z, b.z)),
            min(min(max(a.x, b.x), max(a.y, b.y)), max(a.z, b.z)));
}

// Where a ray enters part `index` of a posed model, or `range` when it misses. A part that holds the origin is the
// one the ray starts on.
float partEnter(int index, vec3 origin, vec3 direction, float range) {
    int at = MAX_BOXES * 4 + index * 3;
    vec4 x = texelFetch(VoxelBoxes, at);
    vec4 y = texelFetch(VoxelBoxes, at + 1);
    vec4 z = texelFetch(VoxelBoxes, at + 2);
    vec3 start = vec3(dot(x.xyz, origin) + x.w, dot(y.xyz, origin) + y.w, dot(z.xyz, origin) + z.w);
    vec3 path = vec3(dot(x.xyz, direction), dot(y.xyz, direction), dot(z.xyz, direction));
    path += vec3(lessThan(abs(path), vec3(1e-6))) * 1e-6;
    vec2 span = boxSpan(vec3(0.0), vec3(1.0), start, 1.0 / path);
    return span.x > 0.0 && span.y >= span.x ? min(span.x, range) : range;
}

// Distance to the nearest entity on the ray, or `range`. An entity whose own box holds the light carries it.
float voxelEntityDistance(vec3 origin, vec3 direction, float range, vec3 light) {
    vec3 safe = direction + vec3(lessThan(abs(direction), vec3(1e-6))) * 1e-6;
    vec3 inverse_ = 1.0 / safe;
    float nearest = range;
    for (int i = 0; i < VoxelDims.w; i++) {
        vec4 low = texelFetch(VoxelBoxes, i * 4);
        vec4 high = texelFetch(VoxelBoxes, i * 4 + 1);
        vec2 span = boxSpan(low.xyz, high.xyz, origin, inverse_);
        if (span.y < max(span.x, 0.0) || span.x >= nearest) continue;
        if (all(greaterThan(light, texelFetch(VoxelBoxes, i * 4 + 2).xyz))
                && all(lessThan(light, texelFetch(VoxelBoxes, i * 4 + 3).xyz))) continue;
        int first = int(low.w), count = int(high.w);
        if (count == 0) {
            if (all(greaterThan(origin, low.xyz + 0.15)) && all(lessThan(origin, high.xyz - 0.15))) continue;
            nearest = min(nearest, max(span.x, 0.0));
        }
        for (int part = first; part < first + count; part++)
            nearest = min(nearest, partEnter(part, origin, direction, nearest));
    }
    return nearest;
}

bool voxelEntityBlocked(vec3 origin, vec3 target) {
    vec3 path = target - origin;
    float span = max(length(path), 1e-4);
    return voxelEntityDistance(origin, path / span, span, target) < span;
}

// The visibility map of a light: for every direction (octahedral layout) the distance to the first occluder,
// where the first see-through block starts and the tint of the light after the ones before the occluder.
const int MAP_SIZE = 256;

float packTint(vec3 tint) {
    vec3 bytes = floor(clamp(tint, 0.0, 1.0) * 255.0 + 0.5);
    return bytes.r * 65536.0 + bytes.g * 256.0 + bytes.b;
}

vec3 unpackTint(float packed_) {
    return vec3(floor(packed_ / 65536.0), floor(mod(packed_, 65536.0) / 256.0), mod(packed_, 256.0)) / 255.0;
}

// An area light's map is not directional: texel (u, v) is the lane that starts at (u, v) on the face and widens with
// the spread, as the lit box does, so a point finds the lane that runs through it.
const float AREA_MAP_EXTENT = 1.1;

vec3 octDecode(vec2 e) {
    e = e * 2.0 - 1.0;
    vec3 v = vec3(e, 1.0 - abs(e.x) - abs(e.y));
    if (v.z < 0.0) v.xy = (1.0 - abs(v.yx)) * vec2(v.x >= 0.0 ? 1.0 : -1.0, v.y >= 0.0 ? 1.0 : -1.0);
    return normalize(v);
}

vec2 octEncode(vec3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    if (n.z < 0.0) n.xy = (1.0 - abs(n.yx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.y >= 0.0 ? 1.0 : -1.0);
    return n.xy * 0.5 + 0.5;
}

vec3 voxelDirection(vec3 view) {
    return vec3(dot(WorldX.xyz, view), dot(WorldY.xyz, view), dot(WorldZ.xyz, view));
}

vec3 hemiOctDecode(vec2 e) {
    e = e * 2.0 - 1.0;
    vec2 t = vec2(e.x + e.y, e.x - e.y) * 0.5;
    return normalize(vec3(t, 1.0 - abs(t.x) - abs(t.y)));
}

vec2 hemiOctEncode(vec3 v) {
    vec2 p = v.xy / (abs(v.x) + abs(v.y) + v.z);
    return vec2(p.x + p.y, p.x - p.y) * 0.5 + 0.5;
}

// Distance along the ray to the first opaque block, or `range` when there is none. The first half block is
// skipped so a light set into a block is not shut in by it.
float voxelDistance(vec3 origin, vec3 direction, float range, out float glassStart, out vec3 tint) {
    glassStart = range;
    tint = vec3(1.0);
    vec3 safe = direction + vec3(lessThan(abs(direction), vec3(1e-6))) * 1e-6;
    vec3 inverse_ = 1.0 / safe;
    vec3 forward = step(0.0, safe);
    vec3 limit = vec3(VoxelDims.xyz) * 16.0;
    float t = 0.5;
    for (int i = 0; i < 256; i++) {
        if (t >= range) return range;
        vec3 p = origin + direction * t;
        if (any(lessThan(p, vec3(0.0))) || any(greaterThanEqual(p, limit))) return range;
        ivec3 cell = ivec3(floor(p));
        ivec3 rel = cell / 16;
        int slot;
        uint flags = voxelSection(rel, slot);
        float next;
        if ((flags & 2u) != 0u) {
            int content = voxelCell(slot, cell - rel * 16, (flags & 4u) != 0u);
            if (content == 1) return t;
            next = leaveAt(vec3(cell), 1.0, origin, inverse_, forward);
            if (content > 1) {
                vec3 pass;
                float hit = shapeHit(content - 2, vec3(cell), origin, direction, inverse_, forward, t,
                        min(next, range), pass);
                if (hit >= 0.0) {
                    tint *= pass;
                    if (max(max(tint.r, tint.g), tint.b) < 0.03) return hit;
                    glassStart = min(glassStart, hit);
                }
            }
        } else {
            next = leaveAt(vec3(rel * 16), 16.0, origin, inverse_, forward);
        }
        t = max(t, next) + 1e-3;
    }
    return range;
}
