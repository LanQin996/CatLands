# CatLands

**CatLands** 是基于 [Outlands](https://github.com/Project-Outlands/Outlands) 的 Minecraft 1.12.2 混合服务端，移植了 [CatRoom](https://github.com/NovaEngineering-Source/CatRoom) 的 Bukkit / Spigot 支持，让你在同一个世界里使用 Forge 模组和 Bukkit 插件。

**Minecraft 1.12.2** · **Forge 14.23.5.2864** · **CraftBukkit `v1_12_R1`** · **Java 25**

## 项目特性

- **模组与插件共存**：从 `mods/` 加载 Forge 模组，从 `plugins/` 加载 Bukkit / Spigot 插件。玩家无需安装专用的 CatLands 客户端，但仍需安装整合包要求的客户端模组。
- **权限互通**：内置 Forge 与 Bukkit 权限桥，在线玩家的 Forge 权限查询可交给 Bukkit 权限插件处理。默认开启，可在 `catlands.yml` 中通过 `permissions.bridge-forge` 调整。
- **单 JAR 启动**：首次运行自动下载原版服务端和依赖，后续启动校验 `libraries/` 中的文件，仅补齐缺失或损坏的文件。
- **中文控制台**：显示下载进度、世界加载状态和插件启用数量。需要英文引导时，在 `-jar` 前加上 `-Dcatlands.lang=en`。

## 快速开服

请使用 **64 位 Java 25**。启动器只接受 Java 25，不支持更高或更低的主版本。没有服务端 JAR 时，请先[从源码构建](#从源码构建)。

将 `CatLands-1.12.2-*.jar` 放入独立目录，在该目录打开终端。以下以 `1.0.0-alpha.3` 为例，请按实际文件名和可用内存调整命令：

```sh
java -version
java -Xms2G -Xmx6G -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui
```

1. 首次启动需要联网。服务端生成 `eula.txt` 后会退出，这是正常流程。
2. 阅读 [Minecraft EULA](https://aka.ms/MinecraftEULA)。如果同意，将 `eula=false` 改为 `eula=true`，保存后再次执行启动命令。
3. 先不装模组和插件，等控制台显示 **[就绪] 已开放玩家连接**，输入 `stop` 保存并关服。
4. 将模组放进 `mods/`，插件放进 `plugins/`，重新启动。若有插件未启用，输入 `plugins` 查看状态，并检查 `logs/latest.log`。

> **迁移旧存档前请先备份。** 当前版本处于 Alpha 阶段，部分核心模组或直接调用 Minecraft 内部类（NMS）的插件可能不兼容。建议在完整的服务器副本上验证各维度、玩家背包和重启后的存档，再迁移正式服。

### 常用命令

| 控制台命令 | 用途 |
| --- | --- |
| `catlands version` | 查看 CatLands、Minecraft、Outlands、Forge 和 Java 版本 |
| `catlands status` | 查看在线人数、世界数、活跃 FML 组件数和插件启用情况，需 `catlands.command.status` 权限 |
| `plugins` | 列出插件及启用状态 |
| `stop` | 保存世界并关闭服务端 |

在游戏内执行命令时加上 `/`，例如 `/catlands status`。

## 从源码构建

安装 Git 和 **JDK 25**，克隆仓库后进入项目根目录。使用仓库自带的 Gradle Wrapper，无需另装 Gradle。使用 IntelliJ IDEA 时，将 Project SDK 和 Gradle JVM 都设为 JDK 25。

Windows：

```bat
.\gradlew.bat setup
.\gradlew.bat :outlands:catlandsJar
```

Linux / macOS：

```sh
./gradlew setup
./gradlew :outlands:catlandsJar
```

开服使用 `projects/outlands/build/libs/CatLands-1.12.2-<版本号>.jar`，版本号来自 [catlands.properties](src/main/resources/META-INF/catlands.properties)。同目录下的 Outlands `universal` 包不是独立启动器。

## 开发提示

- **修改加载器、插件兼容层或启动器**：直接编辑 [src/main/](src/main/) 或 [bootstrap/](bootstrap/)，无需生成 Minecraft 补丁。
- **修改 Minecraft 原版逻辑**：运行 `setup` 后，对照 `projects/mcpbase/minecraft/`，在 `projects/mcpbase/patched/` 中修改。先运行 `:mcpbase:makePatches`，再运行 `:outlands:checkPatches`。提交 [patches/minecraft/](patches/minecraft/) 中的补丁。**生成补丁前不要运行 `clean`**，否则这两个目录及尚未保存为补丁的改动都会被删除。
- **启动开发服**：运行 `:outlands:runCatLandsServer`，默认工作目录为 `projects/outlands/run/`。可用 `-PcatlandsRunDir=run-dev` 将其改为仓库根目录下的 `run-dev/`。

## 致谢与许可

感谢 [Outlands](https://github.com/Project-Outlands/Outlands) 提供加载器和构建基础，感谢 [CatRoom](https://github.com/NovaEngineering-Source/CatRoom) 与 [CatServer](https://github.com/Luohuayu/CatServer) 的混合服务端实现。

仓库保留了上游的 [LGPL 2.1 许可文本](LICENSE)。各组件的授权请参阅对应源码声明及 [licenses/](licenses/) 目录。
