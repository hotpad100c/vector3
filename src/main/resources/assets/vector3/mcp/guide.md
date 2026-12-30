# Vector3 MCP guide

You are driving the Flashback replay editor with the Vector3 extension inside a running Minecraft client. Flashback
plays back a recorded world; everything you add lives on timeline tracks as keyframes and is interpolated between them.

## Units and conventions

- Time is in replay ticks: 20 ticks = 1 second. Keyframe maps use the tick as the key: `{"0": {...}, "40": {...}}`.
- World positions are Minecraft block coordinates (y is up). Rotations are degrees: `yaw`, `pitch`, `roll`.
- Shapes on the Screen (UI) layer (`"screen": true`) use 1080p pixels with the origin at the screen centre.
- Colours are ARGB ints; shape tools also accept `"#RRGGBB"` / `"#AARRGGBB"`.

## Workflow

1. `status`. If no replay is open, `new_empty_project` (void world, for pure motion graphics) or `list_replays` + `open_replay`.
2. Learn the data before writing it: `list_keyframe_types`, `describe_keyframe_type`, `list_shape_types`, `describe_shape`.
   Read the `vector3://features` resource for what each track and shape type can do.
3. Build: `create_shape` / `set_shape_keyframes` for shapes and text, `add_track` / `set_keyframes` for everything else
   (camera, FOV, time of day, screen VFX, lights, look-to, entity pose, ...).
4. Check: `screenshot` at key ticks. Use `view: "camera"` with the Camera Preview window open to see the final framing.
5. Fix with `set_keyframes`, `move_keyframes`, `delete_keyframes`, or `undo`.

6. Render: `export_video` (mp4 by default), then `export_status` with `wait: true`. Nothing else works while it runs.
   For a transparent background, `set_replay_visuals` with `renderSky: false`, then export as `png_sequence`, `mov` or `webm`. A shader pack draws
   its own sky, so transparency only works with shaders off.

## Recording real game mechanics (stage)

A replay only contains what was recorded. For redstone, pistons, mobs, fluids or explosions, record them first:

1. `stage_create` (flat by default: the ground is at y = -61, so build from y = -60). You are an invisible spectator.
2. Build with `stage_commands` (`setblock`, `fill`, `clone`, `summon`, `place`). Add `strict` to `setblock` / `fill`
   (`setblock 0 -60 0 observer[facing=up] strict`) to place blocks without block updates, so observers and redstone do
   not fire while you build. Game rules use the new names, e.g. `gamerule advance_time false`. Keep the player near the scene with
   `tp @s x y z yaw pitch`: only chunks around the player are recorded. Check the build with `get_blocks`.
3. `stage_record` with a script: `[{"tick": 0, "marker": "start"}, {"tick": 20, "commands": ["setblock 0 -60 0 redstone_block"], "marker": "fire"}]`
   and a `duration`. The world is frozen until tick 0, so nothing moves before the take starts.
4. The result lists each marker's replay tick. `open_replay` the file, then line keyframes up with those ticks
   (text when the piston fires, a camera move, FREEZE / SPEED keyframes for slow motion, ...).
5. Re-record if the mechanism misbehaved (the stage keeps its blocks), and `stage_close` when done.

Pure motion graphics (moving blocks, text, shapes) do not need a stage: use an empty project and shapes
(the `block` shape type shows any block, with `blockProperties` such as `{"facing": "up", "extended": "true"}`).

## Writing keyframes

- Every write is a JSON patch, deep-merged onto a base: the keyframe already at that tick, else the nearest earlier
  keyframe of the same track (or shape), else the type's default. Send only the fields that change. `null` removes a field.
- Each tool call is one undo step, labelled "AI: ..." in the editor's History window, so the user can step back through your work.
- `interpolation_type` is one of SMOOTH, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, HOLD, HERMITE. A segment between two
  keyframes uses the outgoing side of the first and the incoming side of the second; HOLD on either keeps the first
  keyframe's value until the second, so do not put HOLD on a keyframe you want to animate into.
- An empty project's timeline grows to your last keyframe + 100 ticks. `set_timeline_length` makes any replay's timeline
  longer; past the end of the recording the world stays frozen on its last frame.
- Track indices shift down after `delete_tracks`; call `list_tracks` again before reusing indices.
- A track holds one kind of keyframe. Shape keyframes carry their shape id, so one Shape track normally animates one shape.

## Checking your work

- `screenshot` after `set_playhead` jumps straight to a tick. Inside a FREEZE (or SPEED) section a jump does not
  reproduce the frozen frame: the world shows the moment you jumped from, and after the freeze ends it snaps to the
  current tick. Export (which plays in order) is the reference; judge freezes from an exported clip or PNG sequence.
- CAMERA `position` is the camera entity's feet; the lens is 1.62 blocks higher. Write `"eye": [x, y, z]` instead of
  `position` to place the lens directly.

## Tips

- Text is a shape of type `text`; its content and style live under `text` (see `describe_shape` with type `text`).
  Changing `text.value` between keyframes types the difference out and in; `inAnimation` / `outAnimation` pick the effect.
- Use `list_entities` to get UUIDs for Track Entity, Look To, shape mounting and entity pose tracks.
- Parameters can be driven by expressions; see the `vector3://expressions` resource.
- Keep the camera moving smoothly: few camera keyframes with SMOOTH or EASE_IN_OUT, at least 40 ticks apart.
