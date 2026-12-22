# CatLands 本机协议回归

这个工具验证**发行 Jar** 能否让普通玩家登录、同步区块和触发混合事件。它不启动图形界面、不读取启动器或账户、不连接外部游戏服。测试服和客户端固定为 `127.0.0.1:25644`，离线测试昵称 `CatLandsQA`，不授予 OP。测试结束后依次退出客户端和 `stop` 测试服。

## 运行

在项目根目录准备 JDK 25、Node.js 22+ 和 npm。先阅读 [Minecraft EULA](https://aka.ms/MinecraftEULA)；同意后由本人确认开发服的 `projects/outlands/run/eula.txt`。工具只复制已有文件，未确认时直接退出。不要同时运行多组测试或占用测试端口。

```bat
gradlew.bat :outlands:catlandsJar :outlands:hybridFixtures
npm ci --prefix hybrid-tests/client-check --ignore-scripts --no-audit --no-fund
node hybrid-tests/client-check/run.cjs empty
node hybrid-tests/client-check/run.cjs network
node hybrid-tests/client-check/run.cjs mixed --bop
```

Linux 使用 `./gradlew` 替代 `gradlew.bat`。只需要一个场景时只执行相应的一行。首次运行会下载校验固定的协议支持库、原版 1.12.2 客户端 Jar 和所选测试依赖；服务端与 LuckPerms 会按自身机制准备所需运行库。所有世界、玩家资料、辅助 Java 类和日志都在 `.gradle/catlands/clientcheck/` 下，不会改动开发服的存档。

| 场景 | 内容 |
| --- | --- |
| `empty` | 无额外插件或 Mod，用原版、Forge、Outlands 三种协议配置轮流登录同一服，检查区块、版本命令、聊天和退出。 |
| `network` | 同上，加两个测试插件，每次登录必须只有一次 `PlayerJoinEvent`。 |
| `transfer` | 加 TestMod、测试插件及 LuckPerms；按 0 → -1 → 1 → 72 → 0 传送，逐次对比客户端 respawn、Bukkit 切换事件和玩家实际 NBT 的 Dimension。 |
| `mixed`（默认） | 另检查 LuckPerms 授权与拒绝、挖掘/放置/下落伤害取消、真实背包点击事务。Outlands 配置玩家将带 NBT 的 Mod 物品从 38 格移至 9 格，停服重启后由 Forge 配置重新登录并核对物品与 NBT。 |

`transfer` 和 `mixed` 可追加 `--bop`，加载 Biomes O’ Plenty 7.0.1.2445；这仍是用于固定交互位置的超平坦世界，不检验 BOP 地形生成。混合场景用 LuckPerms Bukkit 5.5.95，仅给隔离测试玩家设置夹具节点，不读取真实玩家数据。

## 结果与边界

查看命令打印的 `report.json` 及同目录 `*-server.log`、`*-client.log`。成功时进程返回 0 并打印 `PASS true`。超时、协议错误、缺少预期事件、维度不一致或存档校验失败会返回非零；诊断保留在该次独立目录中。服务器堆上限 1400 MiB，FML 消息处理进程上限 128 MiB。

- 传输层使用 [minecraft-protocol](https://github.com/PrismarineJS/node-minecraft-protocol) 的 1.12.2 离线模式（协议 340）。
- Forge 和 Outlands 场景分别调用 [Forge 14.23.5.2864](https://maven.minecraftforge.net/net/minecraftforge/forge/1.12.2-14.23.5.2864/) 与 [Outlands 0.14.1](https://maven.outlands.top/releases/top/outlands/outlands/0.14.1/) 发布物中的 FML 消息编解码类和状态枚举。测试程序驱动各阶段，申报固定的 Mod 清单，逐包解码注册表并检查确认序列。
- **这不是两个完整游戏客户端的实机验证。** 客户端没有执行完整 FML 启动、Mod 生命周期、注册表注入、渲染或物理预测；若要验证第三方整合包和实际画面，仍需使用真实配套客户端。
