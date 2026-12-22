# CatLands 来源、版权与待核验事项

核对范围：Minecraft 1.12.2 / CatLands 1.0.0-alpha.1，2026-12-22。

**当前记录不构成再分发许可。** 本树保留 Outlands 的 [根 LICENSE](LICENSE)（GNU LGPL 2.1）。它不能取代各文件原有的授权，也不足以说明整个混合端可以按 LGPL 2.1 发布。下列来源有不同条款和未解决的授权问题；在逐项确认前，不应把源码、二进制补丁、整合 Jar 或缓存包标为已获公开发布授权。

## 1. 实际来源与移植边界

| 来源 | 本树使用的内容 | 已核实的依据与限制 |
| --- | --- | --- |
| [Project-Outlands/Outlands v0.14.1](https://github.com/Project-Outlands/Outlands/tree/8be22a64449d230a883d78290da2dedb7acdf90f) | 主仓库、Forge/FML、启动和补丁链、构建、资源、原有测试。CatLands 在此基础上修改服务端，并非纯净上游。 | [项目许可](https://github.com/Project-Outlands/Outlands/blob/8be22a64449d230a883d78290da2dedb7acdf90f/LICENSE)为 LGPL 2.1。大量 Forge 文件头明确指向 LGPL 2.1；保留其版权和免责声明。另有两个不一致的单文件声明，见下文。 |
| [NovaEngineering-Source/CatRoom](https://github.com/NovaEngineering-Source/CatRoom/tree/2902a8aaa32bfbcb7dc1ec7cb5e5c2a9fafd0e07) | 实际引入和适配了 Bukkit、CraftBukkit、Spigot、部分 catserver 运行代码、配置、映射、权限桥和事件修改。以其 [Cleanroom 祖先](https://github.com/NovaEngineering-Source/CatRoom/tree/f81dd1ee501a64a91a60a7883bddc0492971982a) 提取差异，在 Outlands 的 MCP 生成树重新生成补丁，未把 Bouncepad 或旧启动器作为底座。 | [CatRoom 根许可](https://github.com/NovaEngineering-Source/CatRoom/blob/2902a8aaa32bfbcb7dc1ec7cb5e5c2a9fafd0e07/LICENSE)和 Outlands 根文本一致。该文本早于 [CatRoom 导入猫端代码的提交](https://github.com/NovaEngineering-Source/CatRoom/commit/efd3d885b45025ad1e5edddfe88a6e03e7db9714)，不能据此认定后来导入的代码已经重新许可。 |
| [Luohuayu/CatServer 1.12.2](https://github.com/Luohuayu/CatServer/tree/54e4806e31d34615ba6d01bcac32f16953fd6f73) | 原始行为参考，且 [CatRoom README](https://github.com/NovaEngineering-Source/CatRoom/blob/2902a8aaa32bfbcb7dc1ec7cb5e5c2a9fafd0e07/README.md) 明确其源自 CatServer。本树包含在两项目中均存在的代码，例如 [SpigotConfig](src/main/java/org/spigotmc/SpigotConfig.java)。 | 固定参考版本的 [根许可](https://github.com/Luohuayu/CatServer/blob/54e4806e31d34615ba6d01bcac32f16953fd6f73/LICENSE)为 [LGPL 3](licenses/LGPL-3.0.txt)，其正文引用 [GPL 3](licenses/GPL-3.0.txt)。这个参考版本不一定等于当初实际导入版本。须按来源提交与文件核准条款、例外和贡献者权限。 |

本项目新增的身份、命令、兼容和桥接逻辑在 [org.catlands](src/main/java/org/catlands)，单 Jar 启动器在 [bootstrap](bootstrap)，测试夹具在 [hybrid-tests](hybrid-tests)。[Minecraft 补丁](patches/minecraft)和 [Forge 改动](src/main/java/net/minecraftforge)涉及世界、实体、插件生命周期、权限、网络和可取消事件。保留版本历史和原文件头；不要把这些衍生改动归为完全原创。维护者须明确新增代码的授权并检查与上游的兼容性。

## 2. 发布前的关键阻塞项

- **Outlands 的单文件声明。** [Intern.java](src/main/java/net/minecraftforge/fml/common/discovery/Intern.java) 和 [ParallelJarParse.java](src/main/java/net/minecraftforge/fml/common/discovery/ParallelJarParse.java) 写明 Copyright (c) 2026 Outlands contributors，且指定 “Outlands License Version 1.0”。固定版本仅发现根 LGPL 2.1 文本，未见该名称的完整条款。参见 [871c6b22](https://github.com/Project-Outlands/Outlands/commit/871c6b22e18b8bbdb07faf1a95222fff72cf886f) 和 [ae1beebf](https://github.com/Project-Outlands/Outlands/commit/ae1beebf7f42fdf9c08a5c01d8c4639b65b109ae)。提交说明不能代替适用许可，请取得上游澄清。
- **Bukkit / CraftBukkit / Spigot。** 本树直接含 API 和实现，不只是调用外部插件接口。[Bukkit/Bukkit](https://github.com/Bukkit/Bukkit/blob/f210234e59275330f83b994e199c76f6abd41ee7/LICENCE.txt) 和 [SpigotMC/Spigot-API](https://github.com/SpigotMC/Spigot-API/blob/b3e065a2b11a6dd2590606600ae58ba08e8763f8/LICENCE.txt) 的公开许可文件均为 [GPL 3](licenses/GPL-3.0.txt)。这些历史副本不能证明每个 CraftBukkit、Spigot 或 NMS 文件的授权。内嵌 [Bukkit 与 CraftBukkit POM](src/main/resources/META-INF/maven/org.bukkit) 仅标明版本，缺少适用许可声明。应对照 [Spigot 1.12.2 版本索引](https://hub.spigotmc.org/versions/1.12.2.json) 追溯实际引入的提交、补丁和贡献者；版本索引本身不是来源证明。另见 [CraftBukkit 历史权利主张](https://github.com/github/dmca/blob/master/2014/2014-09-05-CraftBukkit.md)，该记录不等同于裁判或授权。
- **Paper 衍生代码。** [ServerTick 事件](src/main/java/com/destroystokyo/paper/event/server) 及部分调度器修改来自 CatRoom 的 Paper 移植，参见 [28ec486](https://github.com/NovaEngineering-Source/CatRoom/commit/28ec4863e8bd0ac2edd004de0f3fd47f7f7fcacd)。[Paper 许可说明](https://github.com/PaperMC/Paper/blob/28342c2c9477ef86b96c1b5a09c99f305ede4872/LICENSE.md)区分继承的 GPL 3 和特定贡献者的 MIT 选择。须逐项核对历史来源，不应推定所有改动均可按 MIT 使用。
- **映射与补丁。** [cb2srg.srg](src/main/resources/mappings/v1_12_R1/cb2srg.srg) 来自 CatRoom，开发时的 SRG→MCP 表由 Outlands 构建按基线生成，不打包旧表；另见 [映射更新](https://github.com/NovaEngineering-Source/CatRoom/commit/eb0608ee8075880ede007e67aac5537feb36f5a3)。构建还使用 MCP stable 39 和 Outlands 对应 MCPConfig。公开的 [MinecraftForge/MCPConfig 说明](https://github.com/MinecraftForge/MCPConfig/blob/187b41c991ccef420cb4cc4bc50ce1836dfe9995/README.md)与[修改版 zlib 声明](licenses/MCPConfig.txt)要求保留来源、标识修改及注意衍生坐标。它不当然覆盖 MCP stable、CraftBukkit 映射、合成表或原版代码。须单独核对派生、打包与再分发权限。
- **Minecraft 本体与标识。** 遵守 [Minecraft EULA](https://www.minecraft.net/en-us/eula) 和 [使用指引](https://www.minecraft.net/en-us/usage-guidelines)。正式 Jar 只嵌入 loader、二进制补丁和启动清单；运行时由服主从 Mojang 获取原版服务端。不要发布原版 Jar、反编译源码树、安装后覆盖包、缓存目录或用户数据。二进制补丁形式不自动授予分发权。Outlands、Forge、Minecraft 等名称、徽标、图标、翻译和其他资源还需另行确认，不能暗示官方认可。

## 3. 其他归属与许可文本

| 代码或组件 | 归属与核验依据 |
| --- | --- |
| [LongHashSet](src/main/java/org/bukkit/craftbukkit/v1_12_R1/util/LongHashSet.java) 与 Forge 的 [versioning](src/main/java/net/minecraftforge/fml/common/versioning) 部分文件 | 前者基于 CompactHashSet，Copyright 2011 Ontopia Project；后者含 Apache Software Foundation 的衍生实现。见 [Apache License 2.0](licenses/Apache-2.0.txt)。发布时核对相关上游 NOTICE、修改标识和归属，不能仅提供许可证正文。 |
| [LWJGL 兼容实现](src/main/java/org/lwjgl) | 保留 LWJGL Project 多个年份的 BSD 风格声明；[版权与条款](licenses/LWJGL-BSD.txt)汇集文件头中的年份和共同条件。分发二进制时同样须提供声明，不得擅自使用名称背书。 |
| [CodecIBXM](src/main/java/paulscode/sound/codecs/CodecIBXM.java) 和 [IBXM](src/main/java/ibxm) | Paul Lamb（[Paulscode](http://www.paulscode.com)）的 CodecIBXM 采用自定义条件，包括不得冒称作者及修改说明要求；Martin Cameron 的 IBXM 另有 BSD 条件。[两份文件头声明](licenses/CodecIBXM-IBXM.txt)不应混作同一种许可。另需核对 IBXM 源码所示 2008 版与声明年份。 |
| [Windows 主题实现](src/main/java/net/minecraftforge/client/windows) | DwmApi、WindowsTheme 指明源自 [LemonCaramel/Mica](https://github.com/LemonCaramel/Mica/blob/6a8e3210362ebb2559637e2be70677d535dabf9f/LICENSE)，见 [MIT 副本](licenses/Mica-MIT.txt)。 |
| [MixinBooter](src/main/java/zone/rong/mixinbooter)、[ConfigAnytime 兼容入口](src/main/java/com/cleanroommc/configanytime) | 分别参考 [CleanroomMC/MixinBooter](https://github.com/CleanroomMC/MixinBooter/blob/58133c96a4f785fb12bc6901335db545b86cfa79/LICENSE) 的 LGPL 2.1 和 [CleanroomMC/ConfigAnytime](https://github.com/CleanroomMC/ConfigAnytime/blob/765cc801b7b3da597cf8c6eb1f6594fd0adb2e71/LICENSE) 的 [MIT 副本](licenses/ConfigAnytime-MIT.txt)。须区分上游实现和兼容包装，不推定目录中每个文件适用同一条款。 |
| [Foundation 1.2.0](https://github.com/Project-Outlands/Foundation/blob/b9669bafebe01d29df3ec7f41b57587e1d803042/LICENSE) | 由启动器另行获取。附[公开 MIT 文本](licenses/Foundation-MIT.txt)供核对；以确切 Maven 构件及其源码版本为准。 |

以上副本和根 LICENSE 保留了可核实的条款，**不是完整的第三方依赖清单**。还需逐项复核 [Forge 内嵌的差分库](src/main/java/net/minecraftforge/fml/repackage/com/nothome/delta)、Gradle Wrapper、打包资源和 [Gradle 运行依赖](projects/outlands/dependencies.gradle)。例如 [MySQL Connector/J 9.5.0 的 POM](https://repo.maven.apache.org/maven2/com/mysql/mysql-connector-j/9.5.0/mysql-connector-j-9.5.0.pom)写明 GPL v2 与 Universal FOSS Exception v1.0，不是通用豁免。另行下载及镜像托管也需核对各自条款，不能将镜像可访问视为许可。Biomes O’ Plenty、LuckPerms 等外部测试样本不是本项目发行内容。

## 4. 公开分发前的检查

1. 以拟发布提交和实际构件为准，列出所有来源、来源版本、修改日期、适用许可、版权头和 NOTICE；逐项解决上面的未确认问题。没有授权依据的内容先取得许可或替换。
2. 由维护者确认 GPL、LGPL 各版本、例外条款及不同组件的组合和分发方式是否相容。根据适用条件准备对应源码、补丁、可重建脚本、必要的修改与重新链接说明，以及许可和免责声明。不能仅提供一个上游主页链接。
3. 检查发行包、内嵌 loader、安装器及可能上传的每个附件，确保不包含原版游戏、未获准的映射、缓存或测试样本。将必要的来源与许可证随获准发行物一同提供。仓库中的文本**不会自动进入**单 Jar；CI 成功只说明技术检查通过。
