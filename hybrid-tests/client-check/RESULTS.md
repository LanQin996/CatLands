# CatLands 1.0.0-alpha.1 本机协议回归（2026-12-22）

**结论：三个场景全部通过，共 8 次登录。** 原始报告均为 `passed: true`，未命中脚本定义的异常、错误或移动过快告警。

- 发行包：`CatLands-1.12.2-1.0.0-alpha.1.jar`
- SHA-256：`0b95b0a1f5ed4031efffcf7a58942a6b4aea22d81f61e452b3610ba3a6f4b934`
- 服务端自报：Minecraft 1.12.2、Outlands 0.14.1-local、Forge 14.23.5.2864。

## 已验证

| 场景 | 实际观测 |
| --- | --- |
| `empty` | 原版协议、Forge 与 Outlands 三种配置各登录一次，均收到 81 个区块、版本命令回复与聊天回显。 |
| `network` | 两个测试插件同时加载，三次登录各触发一次 `PlayerJoinEvent`；插件命令、主线程调度、NMS 直接调用、反射与 NBT 测试通过。 |
| `mixed --bop` | TestMod、两个测试插件、Biomes O’ Plenty 7.0.1.2445、LuckPerms Bukkit 5.5.95 共存。两种 FML 配置均完整解码 11 份注册表、2477 条记录。 |

混合场景中，服务端检查和客户端聊天回执均确认 Forge 与 Bukkit 同时允许或拒绝。挖掘、放置和下落伤害均被插件取消，下一 Tick 状态检查通过。
按 `0 → -1 → 1 → 72 → 0` 切换维度，四次客户端重生包、Bukkit 事件和实体 NBT 均一致，每次只触发一次切换事件。
Outlands 配置下移动模组物品，两次背包事务均获确认；正常停服重启后用 Forge 配置重连，物品数量、元数据和自定义 NBT 恢复通过。

首次混合测试中，LuckPerms 曾短暂返回未翻译的命令成功键。复跑和增加双端状态断言后的运行均通过。脚本不将翻译文字本身视为授权成功。

## 复现

按 [运行说明](README.md) 准备 JDK 25、Node.js 22+、已有 EULA 确认和空闲的本机 25644 端口。在仓库根目录依次运行，首次下载依赖需联网。

```bat
gradlew.bat setup
gradlew.bat :outlands:catlandsJar :outlands:hybridFixtures
npm ci --prefix hybrid-tests/client-check --ignore-scripts --no-audit --no-fund
node hybrid-tests/client-check/run.cjs empty
node hybrid-tests/client-check/run.cjs network
node hybrid-tests/client-check/run.cjs mixed --bop
```

每次查看脚本打印位置的 `report.json` 和同目录日志。对比同一发行物时核对 `hash`；脚本不会强制匹配历史哈希。区块数是本轮观测值，不是固定阈值。

## 验证边界

使用 `minecraft-protocol 1.68.0` 和两个正式加载器的 FML 消息编解码类，测试程序驱动握手并申报固定 Mod 清单。该脚本不是完整游戏客户端，不能代替 Mod 生命周期或图形界面验证。两个正式游戏客户端和跨系统安装的独立实测见 [Alpha 验收记录](../VALIDATION.md)。
