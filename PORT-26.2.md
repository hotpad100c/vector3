# Vector3 · Minecraft 26.2

This backport brings the [1.5.0 changes](https://github.com/hotpad100c/vector3/commit/9272a6e49abe263119a4cdab00837a4872fcd382) to the 26.2 branch. It targets Flashback 0.43.6 and uses Minecraft 26.2's GLFW and OpenGL APIs. The build version is `1.5.0+mc26.2.r1`.

## 安装与兼容性

- 使用 Minecraft Java 版 26.2、Java 25、Fabric Loader 0.19.3 或更高版本、Fabric API 和 Flashback 0.43.6。构建时使用 Fabric API 0.161.2+26.2。
- 将 `vector3-1.5.0+mc26.2.r1.jar` 放入客户端的 `mods` 目录。JAR 已内嵌 RyansRenderingKit 2.2.0 和 Emergency Exit 0.1.5。避免同时加载多份 Vector3。
- 打开旧工程前，请备份 `flashback/editor_states`。切换到不支持对应轨道的版本后，避免覆盖保存旧工程。
- Vector3 可以独立计算灯光。使用它的图形轨道、灯光和双窗口功能无需额外安装摄影模组。MCP 服务默认关闭。

## 26.2 适配

- 适配 Flashback 0.43.6 的时间轴、工程状态和文件对话框。从「窗口 → 双窗口」打开辅助编辑窗口。两个窗口共用 OpenGL 上下文资源，输入由 GLFW 转发，布局分别保存。关闭辅助窗口可恢复单窗口布局。
- 移植场景管理、时间轴冻结、方块模型遮挡、染色玻璃透色及实体部件投影。低视角阴影和重叠灯光缓存的处理对应上游 `8fc551c` 与 `7c245d1`。
- 移植上游 `9297db7` 的文字辉光修复。兼容红色和 Alpha 通道的字形蒙版。在 26.2 的绘制路径中，如果重建后格式仍不兼容，仅跳过对应的辉光绘制。
- 适配 Sodium 0.9.1 和 Iris 1.11.2。该版本的 Iris 没有 OBJ 自定义阴影回调。

## Build

Use JDK 25 and run `./gradlew build` (Windows: `gradlew.bat build`). The runtime JAR and sources JAR are in `build/libs`.

For an offline build, cache the Gradle distribution, Loom, Minecraft and Fabric Loader first. Run `./gradlew --offline -PmodsDir=/path/to/jars build` with one copy of each of these dependencies in that directory:

- Fabric API 0.161.2+26.2 and Flashback 0.43.6 (the build extracts Lattice 2.1.0 from Flashback)
- Sodium 0.9.1, Iris 1.11.2, GeckoLib 5.5.8 and Entity Model Features 3.3.17 for Fabric 26.2
- `ryansrenderingkit-2.2.0-mc26.2.jar` and `emergency_exit-fabric-0.1.5-26.2.jar`
- `junit-platform-console-standalone-1.13.4.jar` for local tests
