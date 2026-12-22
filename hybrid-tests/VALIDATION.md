# CatLands 1.0.0-alpha.1 验收记录 · 2026-12-22

- 服务端：`CatLands-1.12.2-1.0.0-alpha.1.jar`，8,802,883 字节，Java 25。
- 此次交付文件 SHA-256：`0b95b0a1f5ed4031efffcf7a58942a6b4aea22d81f61e452b3610ba3a6f4b934`。
- 上游：[Outlands v0.14.1](https://github.com/Project-Outlands/Outlands/tree/v0.14.1)，Foundation 1.2.0，Forge 14.23.5.2864，Bukkit API 1.12.2-R0.1-SNAPSHOT。

## 构建和安装

在独立 Git 工作树禁用 Gradle 构建缓存，执行 `setup build :outlands:checkPatches :outlands:hybridFixtures :outlands:catlandsJar`。**749 项测试通过，无失败、错误或跳过**。没有使用已生成的 patched 源码作为输入，依赖及反编译工具缓存可复用。检查了归档内容及干净构建和交付包中 2,902 个客户端/服务端补丁条目，逐条 CRC 一致。资源换行、归档时间及编译器生成的调试信息可能不同，不能用独立重建包的哈希替代上面的交付校验值。

| 环境 | 实测内容 |
| --- | --- |
| Windows x64 | 从仅含这个 Jar 的中文空格目录运行；校验全部 94 项，首次退出并写出 `eula=false`；让网络代理不可达后重启，未重复下载。另在已确认协议的隔离测试目录完成开服、存档、关服。 |
| Linux x86_64 | QEMU 单核 Alpine，首次联网冷启动，92 项 Maven 依赖首选项目镜像，另有内嵌 loader 和 Mojang 服务端；关闭来宾网卡后第二次启动，94 项哈希均正确。另在离线来宾中使用已确认协议的空服世界副本运行至 `Done`，执行 `catlands status`、`stop`，三个维度均保存、卸载，退出 0。 |

两端首次安装都生成 1,451 条服务端二进制补丁，无跳过。没有在测试工具里将协议从 false 改为 true。GitHub Actions 工作流已配置；本记录依据本机实际运行，不代表远程 CI 已执行。

## 完整游戏客户端

本机回环隔离测试。客户端采用独立测试昵称和本地测试服，测试启动流程不替换游戏的 Mod 注册、握手或网络逻辑。两边都安装 Biomes O’ Plenty 7.0.1.2445。

| 1.12.2 客户端 | 结果 |
| --- | --- |
| Forge 14.23.5.2864，Java 8 | 17/17 项。启动 Mod、10 个注册表、135 个群系、382 个方块、574 个物品。客户端与服务器均建立 FML 连接，客户端收到进服及服务端现场聊天回执。断开后恢复注册表，双方正常退出。 |
| Outlands 0.14.1，Java 25 | 14/14 项。另加载 TestMod、服务端测试插件。完整 Mod 生命周期、11 个注册表、玩家进服和聊天回执，测试物品 ID 4259，背包中保存一件 `catlandstest:token`，断开后恢复注册表，双方正常退出。 |

另用[可重复的协议测试](client-check/RESULTS.md)验证非 OP 权限允许与拒绝、挖掘/放置/伤害取消、维度 `0 → -1 → 1 → 72 → 0`、背包事务和跨重启 NBT 恢复。没有把协议测试当成完整游戏客户端的 GUI 自动化。

## 混合端行为

以下为对服务器日志的不同断言组，彼此有重叠，不能相加当作不同单元测试。

| 组合 | 实际通过 |
| --- | --- |
| 无扩展、仅 TestMod、仅插件 | 分别 6、13、17 项；启动、保存及停止均正常。 |
| MCP 开发服 | 61 项。测试插件、直接 NMS 和反射、主线程任务、交互取消、维度加载和保存。 |
| 发行服：TestMod、两个测试插件、BOP、LuckPerms 5.5.95 | 首轮 72 项，原存档重启 76 项。含 Mod 注册名碰撞、BOP 同名方块与物品、Forge 伤害否决、容器拖拽守恒、自定义跨维度传送、佩戴物保留及启动期重复加载。 |
| 旧存档迁移 | [合成档回归](migration/README.md)：玩家离开时位于下界、旧副维度无独立 level.dat。重启后主档维度仍为 0；副档初始种子继承主档，玩家标签及 Forge 元数据未丢失。 |

副维度存档问题有旧包负对照：曾复现 -1、1、72 号维度二次挂载后覆盖持久化数据；当前包每个维度的能力挂载一次，重启逐个读回此前保存的标记。**不要将早期 preview 包用于真实存档。**

复测时先按[夹具说明](README.md)放置文件，首轮使用空白世界。启动时加以下 JVM 选项，重启时另加 `-Dcatlands.fixture.restoreCapabilities=true`：

~~~text
-Dcatlands.fixture.interactions=true -Dcatlands.fixture.registry=true -Dcatlands.fixture.regressions=true -Dcatlands.fixture.worldLoad=true -Dcatlands.fixture.capabilities=true
~~~

等待主线程探针运行完成，再执行 `save-all` 和 `stop`，保留每次启动的独立日志。对两次日志分别执行下列命令，次轮额外加 `-PrequireRestoredCapabilities=true`：

~~~bat
.\gradlew.bat :outlands:checkHybridCompatibility -PhybridLog=qa/server.log -PrequireSamples=true -PrequireInteractions=true -PrequireRegistryChecks=true -PrequireRegressionChecks=true -PrequireCapabilities=true -PrequireWorldLoad=true -PrequireStop=true
~~~

## 已知边界

- 本地离线玩家回归不验证 Mojang 在线账号登录、代理转发、外网环境或长期并发负载。正式服不需要关闭正版验证。
- 旧 Forge 客户端会报告其自身缺少签名数据；运行包已与官方安装器给出的哈希核对。测试中 Outlands 客户端固定 JVM 可见处理器数为 4，2 核串行模型加载路径曾在客户端初始化阶段失败。
- 主动踢出时偶尔可见 `handleDisconnection() called twice` 警告；实测登录及退出事件各一次，未复现重复清包。未验证所有 Mod、私有 NMS 调用、全部插件与大型整合包。
- 公开发布前依然需要完成[第三方许可及来源核查](../CATLANDS-NOTICES.md)。
