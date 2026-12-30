#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D DistanceSampler;
layout(std140) uniform LightSettings {
    vec4 LightPositionRadius;
    vec4 LightColorIntensity;
    vec4 Projection;
    vec4 Effects;
    mat4 ProjectionMatrix;
    mat4 InverseProjectionMatrix;
    vec4 LightDirectionType;
    vec4 AreaCone;
    vec4 AreaRight;
    vec4 AreaUp;
    vec4 WorldX;
    vec4 WorldY;
    vec4 WorldZ;
    vec4 VoxelOrigin;
    ivec4 VoxelMin;
    ivec4 VoxelWrap;
    ivec4 VoxelDims;
};
#moj_import <vector3:light_voxel.glsl>
uniform sampler2D VisibilitySampler;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const int ANCHORS = 12;

// An integer hash: sin() based hashes lose precision at pixel coordinates and show up as repeating patterns.
uint pcg(uint v) {
    uint state = v * 747796405u + 2891336453u;
    uint word = ((state >> ((state >> 28u) + 4u)) ^ state) * 277803737u;
    return (word >> 22u) ^ word;
}

// The window moves in whole sections; adding its corner in whole cells keeps the fog fixed to the world.
const float FOG_CELLS = 2.0;

float hashNoise(vec3 cell) {
    uvec3 q = uvec3(ivec3(floor(cell)) + VoxelMin.xyz * 16 * int(FOG_CELLS));
    return float(pcg(q.x ^ pcg(q.y ^ pcg(q.z)))) * (1.0 / 4294967295.0);
}

// Interleaved gradient noise: neighbouring pixels differ evenly, so the blur afterwards removes it well.
float pixelNoise(vec2 offset) {
    return fract(52.9829189 * fract(dot(gl_FragCoord.xy + offset, vec2(0.06711056, 0.00583715))));
}

float fogNoise(vec3 position) {
    vec3 cell = floor(position);
    vec3 fraction = fract(position);
    fraction = fraction * fraction * (3.0 - 2.0 * fraction);
    float x00 = mix(hashNoise(cell), hashNoise(cell + vec3(1.0, 0.0, 0.0)), fraction.x);
    float x10 = mix(hashNoise(cell + vec3(0.0, 1.0, 0.0)), hashNoise(cell + vec3(1.0, 1.0, 0.0)), fraction.x);
    float x01 = mix(hashNoise(cell + vec3(0.0, 0.0, 1.0)), hashNoise(cell + vec3(1.0, 0.0, 1.0)), fraction.x);
    float x11 = mix(hashNoise(cell + vec3(0.0, 1.0, 1.0)), hashNoise(cell + vec3(1.0, 1.0, 1.0)), fraction.x);
    return mix(mix(x00, x10, fraction.y), mix(x01, x11, fraction.y), fraction.z);
}

bool areaInterval(vec3 ray, vec3 center, float radius, out float start, out float end) {
    vec3 origin = vec3(dot(-center, AreaRight.xyz), dot(-center, AreaUp.xyz),
            dot(-center, LightDirectionType.xyz));
    vec3 direction = vec3(dot(ray, AreaRight.xyz), dot(ray, AreaUp.xyz),
            dot(ray, LightDirectionType.xyz));
    vec3 lower = vec3(-AreaCone.x * 0.5 - radius, -AreaCone.y * 0.5 - radius, 0.0);
    vec3 upper = vec3(AreaCone.x * 0.5 + radius, AreaCone.y * 0.5 + radius, AreaRight.w);
    start = 0.0;
    end = 50000.0;
    for (int axis = 0; axis < 3; axis++) {
        if (abs(direction[axis]) < 1e-5) {
            if (origin[axis] < lower[axis] || origin[axis] > upper[axis]) return false;
        } else {
            float a = (lower[axis] - origin[axis]) / direction[axis];
            float b = (upper[axis] - origin[axis]) / direction[axis];
            start = max(start, min(a, b));
            end = min(end, max(a, b));
        }
    }
    return end > start;
}

// How much of the light reaches a point, from the light's visibility map; the four nearest directions are blended.
vec3 mapVisibility(vec3 point, vec3 lightWindow) {
    vec3 offset = voxelFromView(point) - lightWindow;
    float reach = length(offset);
    if (reach < 1e-3) return vec3(1.0);
    vec2 coordinate;
    if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5) {
        vec3 local = vec3(dot(offset, voxelDirection(AreaRight.xyz)), dot(offset, voxelDirection(AreaUp.xyz)),
                dot(offset, voxelDirection(LightDirectionType.xyz)));
        float axial = max(local.z, 0.0);
        vec2 lane = local.xy / max(AreaCone.xy * 0.5 + LightPositionRadius.w * axial / max(AreaRight.w, 0.1),
                vec2(1e-3));
        coordinate = lane / AREA_MAP_EXTENT * 0.5 + 0.5;
        reach = length(vec3(local.xy - lane * AreaCone.xy * 0.5, axial));
    } else if (VoxelWrap.w > 0) {
        vec3 local = vec3(dot(offset, voxelDirection(AreaRight.xyz)), dot(offset, voxelDirection(AreaUp.xyz)),
                dot(offset, voxelDirection(LightDirectionType.xyz)));
        coordinate = hemiOctEncode(normalize(vec3(local.xy, max(local.z, 1e-3))));
    } else {
        coordinate = octEncode(offset / reach);
    }
    vec2 texel = coordinate * float(MAP_SIZE) - 0.5;
    ivec2 base = ivec2(floor(texel));
    vec2 fraction = texel - vec2(base);
    vec3 total = vec3(0.0);
    for (int y = 0; y < 2; y++) {
        for (int x = 0; x < 2; x++) {
            vec4 entry = texelFetch(VisibilitySampler, clamp(base + ivec2(x, y), ivec2(0), ivec2(MAP_SIZE - 1)), 0);
            vec3 visible = reach < entry.x ? (reach < entry.y ? vec3(1.0) : unpackTint(entry.z)) : vec3(0.0);
            total += visible * (x == 0 ? 1.0 - fraction.x : fraction.x) * (y == 0 ? 1.0 - fraction.y : fraction.y);
        }
    }
    return total;
}

vec3 screenOcclusion(vec3 point, vec3 emitter, float phase) {
    if (VoxelOrigin.w > 0.5) {
        vec3 from = voxelFromView(point);
        vec3 to = voxelFromView(emitter);
        if (voxelInside(from) && voxelInside(to)) {
            vec3 path = to - from;
            float span = length(path);
            bool unknown;
            vec3 transmit = voxelTransmit(from, path / max(span, 1e-4), max(span - 0.5, 0.0), 96, unknown);
            if (voxelEntityBlocked(from, to)) transmit = vec3(0.0);
            if (max(max(transmit.r, transmit.g), transmit.b) < 0.01 || !unknown) return 1.0 - transmit;
        }
    }
    vec2 uvJitter = (vec2(phase, fract(phase * 1.618)) - 0.5) * Projection.zw * 1.5;
    float coverage = 0.0;
    for (int i = 0; i < 8; i++) {
        vec3 probe = mix(point, emitter, (float(i) + phase) / 8.0);
        if (probe.z >= -0.05) continue;
        vec4 clip = ProjectionMatrix * vec4(probe, 1.0);
        if (clip.w <= 0.0) continue;
        vec2 uv = clip.xy / clip.w * 0.5 + 0.5 + uvJitter;
        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) continue;
        float observed = texture(DistanceSampler, uv).r;
        if (observed < 0.01 || observed >= 50000.0) continue;
        float bias = max(0.12, -probe.z * 0.004);
        float separation = -probe.z - observed;
        coverage += smoothstep(bias, bias + max(0.15, -probe.z * 0.01), separation);
    }
    return vec3(1.0 - exp(-coverage * 1.3));
}

void main() {
    vec4 rayPoint = InverseProjectionMatrix * vec4(texCoord * 2.0 - 1.0, 0.5, 1.0);
    vec3 ray = normalize(rayPoint.xyz / rayPoint.w);
    vec3 center = LightPositionRadius.xyz;
    float radius = LightPositionRadius.w;
    float start, end;
    if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5) {
        if (!areaInterval(ray, center, radius, start, end)) {
            fragColor = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
    } else {
        float bounds = radius;
        vec3 boundsCenter = center;
        if (LightDirectionType.w > 1.5) {
            float tangent = sqrt(max(1.0 - AreaCone.w * AreaCone.w, 0.0)) / max(AreaCone.w, 0.017);
            boundsCenter += LightDirectionType.xyz * radius * 0.5;
            bounds = length(vec2(radius * 0.5, radius * tangent));
        }
        float projected = dot(ray, boundsCenter);
        float discriminant = projected * projected - (dot(boundsCenter, boundsCenter) - bounds * bounds);
        if (discriminant <= 0.0) {
            fragColor = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        float reach = sqrt(discriminant);
        start = max(0.0, projected - reach);
        end = projected + reach;
    }
    float depth = texture(DistanceSampler, texCoord).r;
    end = min(end, depth / max(-ray.z, 1e-4));
    if (end <= start) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    int steps = min(64, (LightDirectionType.w > 0.5 ? 48 : 24)
            + int(clamp(Effects.w / 8.0, 0.0, 16.0)));
    float stepLength = (end - start) / float(steps);
    bool uniformPieces = LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5;
    // Point and spot light fall off with the distance to the light, so the ray is cut into pieces of equal angle
    // as seen from the light: they are short where the ray passes close to it and long far away.
    float lineDistance = max(length(ray * dot(ray, center) - center), 0.05);
    float angleStart = atan((start - dot(ray, center)) / lineDistance);
    float angleEnd = atan((end - dot(ray, center)) / lineDistance);
    vec3 scattering = vec3(0.0);
    vec3 lastVisible = vec3(-1.0);
    float jitter = pixelNoise(vec2(0.0));
    // Shadow rays are cast at a few depths along the view ray. Each pixel puts them at slightly different depths
    // and aims them at a different point of the light, so the silhouettes of the occluders at the different
    // depths do not line up into visible layers but average out into one smooth shadow.
    vec3 pixelBase = vec3(pixelNoise(vec2(0.0)), pixelNoise(vec2(37.0, 11.0)), pixelNoise(vec2(5.0, 71.0)));
    bool useMap = VoxelMin.w > 0 && Effects.y > 0.001;
    vec3 lightWindow = voxelFromView(center);
    vec3 occlusionAnchors[ANCHORS];
    float softness = LightDirectionType.w > 1.5 ? clamp(radius * 0.02, 0.025, 0.18)
            : clamp(radius * 0.04, 0.06, 0.4);
    for (int anchor = 0; anchor < ANCHORS; anchor++) {
        occlusionAnchors[anchor] = vec3(0.0);
        if (Effects.y <= 0.001 || useMap) continue;
        float seed = float(anchor);
        // Neighbouring pixels get evenly spread values, shifted along a golden-ratio sequence for each ray, so the
        // blur that follows averages them into a smooth shadow instead of leaving random grain.
        vec3 noise = fract(pixelBase + seed * vec3(0.7548776662, 0.5698402910, 0.6180339887));
        vec3 samplePoint = ray * mix(start, end, (seed + 0.15 + 0.7 * noise.x) / float(ANCHORS));
        vec3 emitter = center;
        if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5) {
            emitter += AreaRight.xyz * (AreaCone.x * 0.45 * (noise.y * 2.0 - 1.0))
                    + AreaUp.xyz * (AreaCone.y * 0.45 * (noise.z * 2.0 - 1.0));
        } else {
            vec3 axis = samplePoint - center;
            axis = dot(axis, axis) > 1e-8 ? normalize(axis) : vec3(0.0, 0.0, 1.0);
            vec3 first = normalize(cross(axis, abs(axis.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
            vec3 second = cross(axis, first);
            float angle = 6.2831853 * noise.z;
            emitter += (first * cos(angle) + second * sin(angle)) * (softness * sqrt(noise.y));
        }
        occlusionAnchors[anchor] = screenOcclusion(samplePoint, emitter, noise.y);
    }
    for (int i = 0; i < 64; i++) {
        if (i >= steps) break;
        float along = (float(i) + jitter) / float(steps);
        float distanceAlong = start + along * (end - start);
        float piece = stepLength;
        if (!uniformPieces) {
            float angle = mix(angleStart, angleEnd, along);
            float offset = lineDistance * tan(angle);
            distanceAlong = dot(ray, center) + offset;
            float secant = 1.0 + tan(angle) * tan(angle);
            piece = lineDistance * secant * (angleEnd - angleStart) / float(steps);
        }
        vec3 point = ray * distanceAlong;
        vec3 emitter = center;
        float shape = 1.0;
        float radial;
        if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5) {
            vec3 displacement = point - center;
            emitter += AreaRight.xyz * clamp(dot(displacement, AreaRight.xyz),
                    -AreaCone.x * 0.5, AreaCone.x * 0.5);
            emitter += AreaUp.xyz * clamp(dot(displacement, AreaUp.xyz),
                    -AreaCone.y * 0.5, AreaCone.y * 0.5);
            float reach = max(AreaRight.w, 0.1);
            float axial = dot(LightDirectionType.xyz, displacement);
            float spread = radius * clamp(axial / reach, 0.0, 1.0);
            float halfWidth = AreaCone.x * 0.5 + spread;
            float halfHeight = AreaCone.y * 0.5 + spread;
            float feather = max(0.08, spread * 0.12);
            shape = (1.0 - smoothstep(halfWidth - feather, halfWidth + feather,
                    abs(dot(displacement, AreaRight.xyz))))
                    * (1.0 - smoothstep(halfHeight - feather, halfHeight + feather,
                    abs(dot(displacement, AreaUp.xyz))));
            shape *= smoothstep(0.0, max(0.1, reach * 0.025), axial)
                    * (1.0 - smoothstep(reach * 0.85, reach, axial));
            radial = 1.0 / (1.0 + 2.0 * (axial / reach) * (axial / reach));
        } else if (LightDirectionType.w > 1.5) {
            vec3 toPoint = point - center;
            float axial = dot(LightDirectionType.xyz, toPoint);
            float lateral = length(toPoint - LightDirectionType.xyz * axial);
            float outerTangent = sqrt(max(1.0 - AreaCone.w * AreaCone.w, 0.0))
                    / max(AreaCone.w, 0.017);
            float innerTangent = sqrt(max(1.0 - AreaCone.z * AreaCone.z, 0.0))
                    / max(AreaCone.z, 0.017);
            float outerWidth = max(axial, 0.0) * outerTangent;
            float innerWidth = max(axial, 0.0) * innerTangent;
            float feather = max(outerWidth - innerWidth, 0.01);
            shape = 1.0 - smoothstep(outerWidth - feather, outerWidth, lateral);
            shape *= smoothstep(0.0, max(radius * 0.025, 0.05), axial);
            shape *= 1.0 - smoothstep(radius * 0.88, radius, axial);
            radial = 1.0 / (1.0 + 2.0 * (axial / radius) * (axial / radius));
            // Spread over the width of the cone here, not over the radius, so a long reach does not dim the beam.
            // The constant keeps the default light as bright as the other types.
            shape /= 2.1 + 2.1 * outerWidth;
        } else {
            radial = max(0.0, 1.0 - length(point - center) / radius);
        }
        if (shape <= 0.0 || radial <= 0.0) continue;
        float variation = 0.85 + 0.3 * fogNoise(voxelFromView(point) * FOG_CELLS);
        float fraction = clamp((distanceAlong - start) / max(end - start, 1e-4), 0.0, 1.0);
        float anchorPosition = clamp(fraction * float(ANCHORS) - 0.5, 0.0, float(ANCHORS - 1));
        int anchor = min(int(floor(anchorPosition)), ANCHORS - 2);
        vec3 occlusion;
        if (useMap) {
            vec3 visible = mapVisibility(point, lightWindow);
            vec3 change = abs(visible - lastVisible);
            bool edge = lastVisible.r >= 0.0 && max(max(change.r, change.g), change.b) > 0.06;
            lastVisible = visible;
            if (edge) visible = (visible + mapVisibility(point - ray * piece / 3.0, lightWindow)
                    + mapVisibility(point + ray * piece / 3.0, lightWindow)) / 3.0;
            occlusion = 1.0 - visible;
        } else occlusion = mix(occlusionAnchors[anchor], occlusionAnchors[anchor + 1], anchorPosition - float(anchor));
        vec3 visibility = 1.0 - Effects.y * occlusion;
        scattering += radial * radial * shape * variation * visibility * piece;
    }
    float lengthScale = LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5
            ? max(AreaRight.w, 0.1) : LightDirectionType.w > 1.5 ? 1.0 : max(radius, 0.1);
    scattering /= lengthScale;
    // Little light is scattered onward, so a beam is faint seen from behind the lamp and does not veil what it lights.
    if (LightDirectionType.w > 1.5)
        scattering *= 1.0 - 0.6 * smoothstep(0.2, 0.95, dot(ray, LightDirectionType.xyz));
    fragColor = vec4(LightColorIntensity.rgb * LightColorIntensity.a * Effects.x
            * scattering * 0.55 * (1.0 + Effects.z * 0.3), 1.0);
}
