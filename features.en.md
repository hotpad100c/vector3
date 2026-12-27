# Vector3 Features

Vector3 is an extension mod for [Flashback](https://modrinth.com/mod/flashback) that adds keyframed shape animations, camera controls, post-processing effects, and timeline editing tools.

> **Requirements**: Minecraft 26.3, Fabric Loader, Fabric API, Flashback, RyansRenderingKit  
> **Compatibility**: Sodium, Iris

---

## Shapes

- **Shape Tracks**: Keyframes record and interpolate position, rotation, scale, color, and visibility. Shapes are removed from the world when all keyframes are cleared or the track is disabled.
- **Shape Types**:
  - **Primitives**: Cuboid, Sphere, Disc, Cylinder, Cone.
  - **Lines**: Line Segment, Polyline, Arrow.
  - **Game Content**: Block (supports block states), Item, Entity (spawn a new entity or use "Project World Entity" to mirror an existing replay entity's movement and animations), OBJ Model.
  - **Effects**: Particle Emitter, BlastShape.
  - **Media & Text**: Text, Image, Video (supports start time, manual/auto-play, loop, and audio).
- **Layer System** (excluding Particle Emitters):
  - **World Layer**: Rendered in world space and affected by shaders.
  - **Screen (UI) Layer**: Rendered above post-processing effects and below fade overlays. Uses screen center as the origin in 1080p pixel units; unaffected by shaders, and cannot be mounted to entities or parented to World Layer shapes. Supports X/Y translation and Z-axis rotation only (hold `Ctrl` to snap to 10px) and takes selection priority in the viewport.
  - Switching layers resets position (screen center or 5 blocks in front of the camera) and converts scale automatically.
- **Wireframe & Outlines**: Supports colored wireframe overlays, wireframe-only mode, see-through rendering, and glowing outlines.
- **OBJ Models**:
  - Imports external `.obj` files with solid color, single texture, or `.mtl` multi-material support (per-material color, opacity, texture, plus global tint; falls back to solid color if `.mtl` is missing).
  - Static meshes are cached on the GPU. Supports directional face lighting (matching vanilla entity lighting) or full shader integration (supports MTL and LabPBR normal/specular maps) with a "Bypass Shaders" toggle.
- **Parent-Child Hierarchy**: Drag and drop in the Scene window to parent or unparent shapes. Child shapes inherit translation, rotation, and scale; reparenting automatically recalculates all keyframes to preserve world-space transforms.
- **Entity Mounting**: Mount shapes to entities (feet, body, or eye anchor with optional rotation inheritance) or specific model parts (e.g., head, hand; supports all modeled entities including the Ender Dragon). Shapes and children hide automatically if the target entity despawns. Mutually exclusive with shape parenting.
- **Text Rendering & Transitions**:
  - Supports JSON and `§` formatting codes, custom `.ttf`/`.otf` fonts (SDF rendering), drop shadows, keyframeable outline width, billboard modes, and true Bloom glow.
  - **Text Transitions**: By default, transitions erase and retype only characters after the first difference ("Keep Text" forces instant replacement). Supports per-keyframe in/out animations: Typewriter, Right-to-Left, Center-Out, Word-by-Word, Line-by-Line, and Scramble Decode.
- **File Browser**: System file picker dialogs available for OBJ, texture, image, video, audio, LUT, and lens dirt paths.

## Particle Emitter

- **Timeline-Driven**: Emits vanilla particles driven by replay time during playback and export (paused during scrubbing). Emitter bounds are visible in the editor; rotate (`R`) to adjust emission direction.
- **Modular Configuration**:
  - **Main**: Initial lifetime, speed, size (supports min/max ranges), inherit shape color, native particle motion, local simulation space, and max particle count.
  - **Emission**: Rate over time, rate over distance, and timed bursts (count, start tick, interval, cycles).
  - **Shape**: Cone, Sphere, Hemisphere, Box, Donut, and Line with configurable radius, thickness, angle, arc, and randomized direction.
  - **Forces & Physics**: Constant force, noise turbulence, color/size over lifetime, custom gravity multiplier, drag, and block collision.

## AreaShape

- **Region Baking & Transform**: Bakes a selected world region into a single transformable object (translate, rotate, scale, fade) while hiding the original blocks.
- **Content & Sync**: Preserves block entities and optionally projects entities and particles inside the bounds. Opacity is written to vertex colors for shader compatibility and proper depth sorting. Automatically re-bakes in real time when source blocks change.
- **Hierarchy & Layers**: Can be parented to other shapes (source region box remains fixed in place) or placed on the Screen (UI) layer to render only the baked copy.

## BlastShape

- **Block Shatter & Reform**: Splits a baked world region into flying fragments or reforms them back into place. Driven automatically via "Start Tick + Duration" or manually via "Progress" keyframes.
- **Trajectories & Timing**:
  - **Paths**: Linear, Parabolic, Explosion, and custom local waypoints with adjustable arc height and outward bulge.
  - **Timing Distribution**: Sphere/box collision sweep, scatter-to-origin, random, bottom-up, top-down, and stagger offsets, with configurable scatter center, radius, flattening, and seed.
- **Fragment Dynamics & Rendering**: Supports mid-air rotation, progressive fracturing (Block Grid, Noise, Voronoi), opacity, and scale animation, each with independent speed curves. Geometry (`M`) mode displays color-coded control handles. Rendered via GPU skinning with recalculated source-region lighting and shader support.

## Entity Pose

- **Pose Tracks & Rig Support**: Animates individual model parts with smooth keyframe interpolation. Supports world entities, Entity Shapes, and OBJ models (parses `o`/`g` groups and `arm/hand` hierarchy paths with customizable part pivots). Works on all modeled entities (mobs, players, Ender Dragon, boats, minecarts, end crystals, etc.), with armor, capes, elytra, and held items following automatically.
- **Blend Modes & Capture**: Supports "Replace Animation" and "Additive" modes with per-part rotation and translation toggles. Multiple pose tracks stack sequentially. Includes a one-click capture button to snapshot the entity's current animation pose into a keyframe.
- **Viewport Manipulation**: Right-click orange pivot markers to select parts and adjust via rotation rings (`R`) or translation arrows (`G`) with `Ctrl` snapping. Compatible with Per-Property Keyframing; "Project World Entity" shapes detach from the source entity once pose keyframes are added.

## Screen VFX

- **Track & Effect Stack**: Replaces and auto-migrates legacy Fade tracks. Keyframes hold a reorderable, collapsible stack of effects (use multiple tracks for duplicate effect types). All parameters interpolate and support Per-Property Keyframing. Applies exclusively to the Camera Preview window when detached.
- **Built-in Effects**:
  - **Color Grading**: Exposure, temperature, tint, hue shift, saturation, contrast, tone mapping (None / Neutral / ACES), channel mixer, Lift/Gamma/Gain wheels, grading curves (Master, Hue/Sat/Lum), split toning, and Shadows/Midtones/Highlights wheels.
  - **Bloom**: Intensity, threshold, soft threshold, radius, brightness clamp, tint, anti-flicker, high-quality filtering, and custom lens dirt textures.
  - **Depth of Field (DoF)**: Bi-directional, Near-only, Far-only, and Distance Blur modes; screen-center autofocus with smoothing, aperture & multi-pass downsample blur (natural foreground bleed), polygonal bokeh (circle and 3–8 blades), chromatic dispersion, anamorphic ratio, tilt-shift X/Y, and a "Show Focal Plane" visualizer.
  - **Vignette & Gaussian Blur**: Vignette (intensity, inner radius); Gaussian Blur (1080p pixel radius with large-radius downsampling and radial "Keep Center Sharp" falloff).
  - **LUT & Fade**: Built-in Neutral, Warm, Cool, and Teal-Orange presets plus external `256×16` LUT image loading; Fade overlay rendered above the UI layer.
  - **Optical & Stylized**: Film Grain, Pixelation, Lens Distortion/Chromatic Aberration/Optical Center, Lens Flare (triggered by sun by day and full moon by night), God Rays (volumetric light shafts with sky/bright-pixel thresholding and local `Light` keyframe boosting), Auto Exposure (with outlier rejection), Camera Motion Blur, Panini Projection, Ambient Occlusion (AO), and Screen Space Reflections (SSR, masked strictly by block states/tags).

## Light

- **Light Types & Properties**: Dedicated track supporting `PointLight`, `AreaLight` (configurable width, height, and range), and `SpotLight` (configurable inner/outer cone angles and length). Interpolates position, color, intensity (0–100), radius (up to 256 blocks), volumetric fog, and shadow strength; position supports expressions.
- **Parenting**: Can be parented to any shape to inherit transforms, or mounted on an entity (body part, model part, optional rotation), automatically recalculating local coordinates upon reparenting, and hide when the mounted entity disappears. Lights cannot be parents.
- **Voxel Lighting & Occlusion Pipeline**:
  - Surface lighting reconstructs normals from depth and samples an unshaded albedo buffer for accurate reflection without tinting black surfaces; multiple lights accumulate in a high-precision buffer with dithering to prevent banding.
  - Dynamically voxelizes blocks within `±190` blocks horizontally (`±96` vertically) around the camera into VRAM (slabs, stairs, fences and the like cast the shape of their model, stained glass tints the light that passes, and entities cast the parts of their posed model) and bakes octahedral / hemispherical-octahedral visibility maps, reused while the light and its surroundings stay the same. Provides off-screen, screen-space-independent voxel shadows and volumetric fog occlusion, falling back to screen-space estimation only outside the loaded voxel window.
  - Compensates for View Bobbing matrices to prevent light drift during movement.
- **Edited Like Shapes**: Each light track is one light with a fixed UUID and a name (old projects get theirs when opened). Lights are listed in the Scene window, where they can be searched, renamed, duplicated (`Ctrl+D`), deleted (`Del`) and dragged onto a parent, and they can be selected, moved, rotated and scaled together with shapes. Lights in a prefab transform with it.
- **Viewport Gizmos**: Direct in-world handles for position, direction, radius, AreaLight dimensions/distance, and SpotLight cone angles, plus typed values (such as `G X 9`; `B` scales the radius, or an AreaLight's width, height or range with `X`/`Y`/`Z`).

## Viewport Gizmo

- **Four Modes**: Move (`G`), Rotate (`R`), Scale (`B`), and Geometry (`M`, for dimensions, radii, line endpoints, and region corners) across shapes, cameras, orbits, entity poses, and prefabs.
- **Coordinates & Snapping**: Toggle between Global and Local coordinate spaces; hold `Ctrl` to snap to `0.5` blocks or `15°`. Drag the center handle for free camera-plane translation.
- **Shortcuts & Workflow**:
  - Right-click any shape to jump to and edit its nearest keyframe (suppresses Flashback's entity menu); enable "Auto Keyframe" to automatically record edits at the playhead.
  - Middle-click with a shape selected to snap it onto the targeted block surface or entity (hold `Ctrl` to center on the block).
  - Hovering the viewport or Scene window: `Ctrl+D` duplicates selected shapes with all keyframes to new tracks (remapping internal parent-child links), and `Del` removes them across all tracks.
  - All gizmos, paths, bounds, and helper overlays hide automatically during video export.

## Camera

- **Editor Camera & Preview**: Free orbit, pan, zoom, and `F` to focus on the targeted object. Dockable "Camera Preview" window keeps the main viewport decoupled by default ("Main View Ignores Camera") with experimental shader support.
- **Keyframe Enhancements**:
  - **Camera Gizmo**: 3D translation axes, free-move handle, and yaw/pitch/roll rings with `Ctrl` snapping.
  - **Orbit**: Adds tilt angle control and viewport gizmos for center, distance, and angle.
  - **Look To**: Locks camera orientation toward a target entity (eyes/center/feet), coordinate, or shape across a defined scope with smooth transitions.
  - **Dolly Zoom**: Adjusts FOV automatically during camera dollying to maintain constant subject framing size.
  - **Camera Shake**: Adds roll shake, local 3-axis position shake, multi-octave fractal noise, and presets (Handheld, Walking, Vehicle, Impact). Uses timeline integration for deterministic results across playback, scrubbing, and export.
  - **Track Entity**: Searchable dropdown and viewport eyedropper selection (no manual UUID entry), model-part anchoring with 3-axis rotation inheritance, and drag-to-scrub numeric fields.
- **Stability & Eyedropper**: Eliminates tracking jitter during pause/scrubbing; eyedropper pickers added to all entity and shape selectors.

## Timeline

- **Speed Curves**: Adds "Custom" interpolation with a multi-point Bezier curve editor (supports overshoot beyond `0–1` for bounce/anticipation) and built-in presets.
- **Special Control Tracks**:
  - **Skip**: Skips timeline segments during playback and export (max 1 track).
  - **Loop**: Repeats timeline segments `N` additional times during playback and export, labeled `x N` (max 1 track).
  - **Post-Keyframe Behavior**: Track context menu options for Hold, Loop, or Ping-Pong extrapolation after the final keyframe.
- **Grouping & Cross-Track Dragging**:
  - Group selected keyframes into color-coded bars for unified dragging, renaming, prefab saving, or ungrouping.
  - Drag keyframes or groups across compatible tracks; dragging below the bottom track creates a new track automatically (invalid drops highlight red).
  - Hold `Alt` while dragging keyframes, groups, or track handles to duplicate in place. Copied keyframes still belong to the original object; a copied track is a new, independent object, and its shapes get new UUIDs (Flashback's pivot-scale shortcut is remapped to `Ctrl+Alt`).
- **Editing Tools**:
  - **Ripple Delete**: `Ctrl+Delete` deletes selected keyframes and shifts all subsequent track content backward to close the gap.
  - **Distribute Evenly**: Spaces selected keyframes evenly across a specified tick duration.
  - **Multi-Keyframe Editing**: Displays shared and type-specific properties across multi-selections; mixed values show `-` and unlock with `Ctrl` for batch overrides (recorded as a single undo step).
  - **Property Copy/Paste**: `Ctrl+Right-Click` or drag-select properties in the Properties panel (`Ctrl+C` / `Ctrl+V`) to paste matching property names across keyframes or different shape types; persists in `config/vector3/property_clipboard.json`.
  - **Wheel Scrolling**: When the tracks overflow the window, use the wheel over the track names, or `Alt` + wheel over the keyframes, to scroll them up and down.
  - **Track Management**: Multi-select tracks to reorder or delete; supports Track Lock, same-type Solo, and a dedicated "Track Manager" window.
  - **Track Groups**: Right-click a track name to put the selected tracks in a group with its own header row. Click the group name to fold or unfold it; a folded header still marks where the keyframes are. Right-click the name to rename or dissolve the group (tracks and keyframes stay), and drag its handle to move the whole group. Folding only changes the display, not playback or export; groups and their folded state are saved with the replay. Independent of the keyframe groups above.
- **Playback & Export Fixes**: Real-time scrubbing preview, In/Out (`I`/`O`) loop playback, fixed marquee selection offset and click-through windows, frame-accurate video texture decoding during export, and aligned start offsets for partial-range exports.

## Per-Property Keyframing

- **Independent Property Channels**: Enabled via track context menu (turns track translucent dark purple). Individual keyframes store only modified properties, allowing separate interpolation, speed curves, and extrapolation per property.
- **Controls**: Properties panel adds `◀` (previous keyframe), `◆` (toggle keyframe at playhead), and `▶` (next keyframe) buttons per property. Partial keyframes display a dark bottom half on the timeline with hover tooltips listing recorded properties. Supported across Camera, Shapes, Entity Pose, and Screen VFX.

## Expressions

- **Universal Parameter Driving**: Right-click any property (numbers, vectors, colors, booleans, dropdowns, and `{expr}` templates in TextShapes) to attach expressions. Supports full-vector or per-component driving; driven tracks display an `fx` badge.
- **Language & Variables**:
  - Arithmetic, comparison, logical, and ternary operators; component-wise vector math, `dot`/`cross`, `lerp`/`smoothstep`/`remap`, seeded random/noise/`wiggle` (deterministic on export), `let` local variables, and `//` comments.
  - Built-in `time`, `tick`, `value` (underlying keyframed value), `self` (with `local()`/`world()` space conversions), `camera`, and replay-scoped `global.<name>` variables (supports eyedropper entity binding).
  - Cross-track references (e.g., `Cube.position.y`) and entity queries via `entity()` (position, velocity, health, `.nbt`, `.field`, `.data`).
- **Editor**: Syntax highlighting, error underlines, context-aware autocomplete (tracks, nearby entities, object members), hover value previews, and snippet insertion. Full reference in `expressions.md`.

## Clips

- **Multi-Replay Assembly**: Browse replays as thumbnail cards in the Clips window and drag them onto the pinned top "Clips" track. Drag edges to trim, middle-click or press `Ctrl+B` to split clips and audio, snap to clip edges/playhead, and auto-ripple overlapping clips to the right (undoable).
- **Lossless Rendering & Management**: Clicking "Apply Clip Changes" trims and concatenates replay data in the background and reloads automatically while preserving all other track keyframe timings. Source replays are backed up locally; cross-version replay stitching is blocked.
- **Audio & Blank Projects**: Audio keyframes support external files (`mp3`, `ogg`, `wav`, `flac`, `opus`), volume (`0–2`), pitch (`0.25–4`, scaling clip length), and edge trimming. Adds a "Blank Project" button to generate an empty void replay template.

## Prefabs

- **Placement & Library**: Manage built-in templates (Orbit, Dolly Zoom) and custom prefabs in the "Prefab Basket" window. Drag or double-click to enter interactive viewport placement mode (adjust center, rotation, scale, and duration multiplier with live path preview), generating independent shape IDs on confirm (single-step undo).
- **Saving & Re-Editing**: Save selected keyframes or groups as prefabs with coordinates converted relative to the prefab origin and Per-Property Keyframing states preserved. Placed prefab groups can re-enter placement mode at any time to adjust transforms.

## UI & Workflow

- **Consolidated Menus & Dockable Windows**: Top-bar toggles consolidated into a "Window" dropdown; keyframe editing converted into a dockable "Properties" window. All custom windows remember open states and docking layouts across sessions.
- **Core Panels**:
  - **Scene Window**: Lists the terrain, entities and every shape and light, including ones not active at the playhead. They form a parent-child tree with search, click to edit, drag to reparent, right-click renaming and duplicating, and middle-click ID copying.
  - **History Window**: Interactive undo/redo stack list allowing direct jumps to any state.
  - **Help Menu**: Press `?` to open a searchable, live-updated keybind reference and daily tips list.
  - **Preferences Migration**: Global editor toggles (Editor Mode, Instant Preview, Auto Keyframe) moved to `Flashback Preferences → Vector3`.
  - **AI Control (MCP)**: Turn the built-in MCP server on or off in Preferences → Vector3, change its port, and copy its address or ready-made instructions for your AI, so AI tools on this computer can operate the editor.

## Compatibility & Miscellaneous

- **Force Compatibility Mode**: Enabled by default; skips unreadable packets (e.g., `minecraft:transfer`), broken actions, or mismatched replay versions during playback, logging each issue type once.
- **Shader & Optimization Support**: Allows vanilla elements to bypass Iris shaders to prevent rendering artifacts; hides shader skies when Replay Visuals sky is disabled; integrates AreaShape baking with Sodium's chunk builder.
- **Additional Tools**: Top search filter in Properties; top-bar "Motion Paths" overlay displaying camera and shape trajectories (off by default, choices are remembered across restarts; right-click keyframe nodes to edit directly with Gizmos); audio fade-in/fade-out and automatic "Detect Beats" with keyframe snapping.
