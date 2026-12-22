# CatLands 混合服验收

这些是**测试服专用夹具**。不会进服务端发行包，Gradle 也不会替你写入运行目录、改 EULA、给玩家授权或启动服务器。用独立空目录和测试存档；测试 Mod 会注册物品 `catlandstest:token` 和维度 72，不能在已有 72 号维度的整合包里直接运行。

## 构建和放置

在仓库根目录用 JDK 25，Windows 执行：

```bat
.\gradlew.bat :outlands:hybridFixtures
.\gradlew.bat :outlands:hybridSamples
```

Linux 使用 `./gradlew`。第二条可选，按 Modrinth 原始 SHA-512 校验 [Biomes O’ Plenty 7.0.1.2445](https://modrinth.com/mod/biomes-o-plenty/version/e5wgKLKS) 和 [LuckPerms Bukkit 5.5.95](https://modrinth.com/plugin/luckperms/version/kDV5uNjT)。校验通过的样本可离线复用，第三方组件首次运行仍可能下载其依赖。

从 `projects/outlands/build/hybrid-tests/` 复制选定文件到**专用测试服**同名子目录；开发服默认工作目录为 `projects/outlands/run/`。每个场景独立建服，不要在已保存 Mod 物品的世界上删 Mod 切换场景。

| `-PhybridScenario` | 复制内容 | 检查 |
| --- | --- | --- |
| `empty` | 无 | CatLands 品牌、1.12.2 服务端和开服完成 |
| `mod` | `mods/CatLandsTestMod.jar` | Forge 物品注册、默认权限、维度 0/-1/1/72 |
| `plugins` | `plugins/CatLandsTestPlugin.jar` 和 `plugins/CatLandsNmsTest.jar` | STARTUP/POSTWORLD、主线程延时任务、命令分发、物品移动、直接 NMS、常用反射和自定义 NBT |
| `mixed`（默认） | 上面三个 Jar | 另查 Forge 物品的 Bukkit 转换和 NBT、权限节点、Bukkit 世界可见性 |

要测试第三方组合，在 `mixed` 中另将 `samples/mods/` 和 `samples/plugins/` 下的 Jar 各自放进测试服 `mods/` 和 `plugins/`，追加 `-PrequireSamples=true` 要求 Forge 与 Bukkit 两边都实际装载。保持默认允许下界和末地；非测试世界和其他插件会影响事件结果。

## 无头验收

1. 分别通过开发任务 `:outlands:runCatLandsServer` 或正式单 Jar 启动；按 Minecraft 提示自行处理 EULA。出现 `Done` 后至少再等 5 个 Tick，检查 `CLTEST PASS` / `CLTEST FAIL` 行，再在控制台执行 `stop` 并等待进程退出。
2. 保存每次的 `logs/latest.log`。执行下列命令；若使用开发服当前日志可省略 `-PhybridLog`，其他路径相对仓库根目录或使用绝对路径。

```bat
.\gradlew.bat :outlands:checkHybridCompatibility -PhybridScenario=mixed -PhybridLog=E:/test/catlands/logs/latest.log -PrequireStop=true
```

检查任务仅读取最近一次启动的真实日志，不会因打包成功而通过。默认只验启动；`-PrequireStop=true` 另要求正常停止、保存、卸载主世界和对应夹具关闭回调。缺失必要标记、出现夹具失败、服务器崩溃或加载了与场景不符的夹具，均会报错。日志并不证明具体的客户端版本或客户端画面，仍需记录并核对下面的真实交互。

### 可选无头交互（仅 mixed）

仅在专用的空测试服上使用。把上述三个夹具放到对应目录，保持维度 72 的 (8,248,8)、(8,249,8) 为空气；全程不要登录。启动参数和验收参数是分开的：

```bat
.\gradlew.bat -Dcatlands.fixture.interactions=true :outlands:runCatLandsServer
.\gradlew.bat :outlands:checkHybridCompatibility -PrequireInteractions=true -PrequireStop=true
```

正式包用 `java -Dcatlands.fixture.interactions=true -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui`。`-D` 决定是否在服务器内执行，`-P` 只决定日志中是否必须出现全部七项结果。探针只在主线程第 5 Tick 的同步调用中临时注册 Bukkit 监听器。TestMod 创建 Forge FakePlayer 和未加入世界的测试猪，实际调用破坏、放置、攻击路径；TestPlugin 验证三种事件各触发一次并取消，TestMod 复核世界方块、手中数量和生命值，在 `finally` 恢复现场。该项不能代替真实客户端的登录和客户端预测回滚验收。

### 可选注册表和事务回归（仅 mixed）

这两项独立于上面的交互探针，默认均关闭，可按需要组合。每次启用注册表碰撞用例都应使用全新测试世界；它会额外注册两个测试物品，不能在同一存档中反复切换开关。

| 启动时的 JVM 参数 | 检查日志时的 Gradle 参数 | 验证内容 |
| --- | --- | --- |
| `-Dcatlands.fixture.registry=true` | `-PrequireRegistryChecks=true` | 需额外装 BOP。`probe-one` 和 `probeone` 压缩成同一旧别名后仍能分别查询；BOP 的 `biomesoplenty:grass` 方块与物品编号各自有效，转换及 `forge-key` 序列化能抵抗旧别名冲突。不要硬编码编号。 |
| `-Dcatlands.fixture.regressions=true` | `-PrequireRegressionChecks=true` | 空服主线程内实际取消 Forge 伤害并尝试由 Bukkit 重设、取消和允许各一次容器拖拽、在 1→72 通过自定义 ITeleporter 移动盔甲架并检查主手中的 Mod 物品和元数据。临时目标实体在检查后移除。 |

例如先放入三件夹具和 BOP，在独立测试目录中启动，完成后正常 `stop`，最后回到仓库根目录校验：

```bat
java -Dcatlands.fixture.registry=true -Dcatlands.fixture.regressions=true -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui
.\gradlew.bat :outlands:checkHybridCompatibility -PhybridLog=E:/test/catlands/logs/latest.log -PrequireRegistryChecks=true -PrequireRegressionChecks=true -PrequireStop=true
```

### 启动期世界热加载（mixed）

在三个测试 Jar 组成的独立空服上加 `-Dcatlands.fixture.worldLoad=true`，验收加 `-PrequireWorldLoad=true`。主世界初始化期间，插件查询 DIM72 不应主动载入它；随后 TestMod 连续两次请求加载 72 号维度，应返回同一实例。等待至少 5 个 tick 后正常 `stop`，验证四个世界的初始化、加载、保存、卸载事件和对象一致性。不要在这项计数测试中手动卸载世界。

### 四维度能力存档回归（mod 或 mixed）

使用 TestMod 和全新测试世界。首次启动在 0、-1、1、72 四个维度写入独立标记；等到服务器就绪后输入 `stop`。**先保存或验收本轮日志，再用同一存档重启**。次轮检查每个世界的能力只挂载一次，且读回的是从磁盘恢复的原值。

```bat
java -Dcatlands.fixture.capabilities=true -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui
java -Dcatlands.fixture.capabilities=true -Dcatlands.fixture.restoreCapabilities=true -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui
```

按实际组合给 `checkHybridCompatibility` 指定 `-PhybridScenario=mod` 或 `mixed`。首轮加 `-PrequireCapabilities=true`，次轮加 `-PrequireRestoredCapabilities=true`，两者都要求完整的关服保存记录。

## 玩家验证（仅 mixed）

分别用 Outlands 0.14.1 和 Forge 14.23.5.2864 客户端各做一次；客户端安装同版 TestMod 和服务端要求的内容 Mod，不安装 Bukkit 插件。使用专用测试账号，给它夹具权限 `catlandstest.control` 和 `catlandstest.item`（默认 OP）。

- 生存模式下执行 `/cltest cancel break` 后打掉一块普通石头；`/cltest cancel place` 后放置一块石头；`/cltest cancel damage` 后承受一次非致命摔伤。每次只做一个动作，等至少一 Tick。插件只拦截此玩家已指定的下一次未被取消的事件，并在下一 Tick 检查方块、手持数量或生命值。手动确认客户端没有幽灵方块、重复掉落或异常扣物。`/cltest cancel off` 可解除待测状态。
- 已启用 LuckPerms 时，控制台执行 `lp user <玩家> permission set catlandstest.use true` 后让该玩家执行 `/clperm allow`；改为 `false` 后执行 `/clperm deny`。插件比较在线玩家的 Forge 与 Bukkit 权限，不替玩家设权限。测试后使用 `lp user <玩家> permission unset catlandstest.use` 清理测试节点。
- 从主世界出发，在安全位置用传送门或 `/forge setdim <玩家> <维度号> <x> <y> <z>` 切换至 -1、1、72 再返回 0。检查客户端实际到达，插件仅记录进服和切换世界事件。追加 `-PrequirePlayerChecks=true` 要求上述登录、三种取消、授权/拒绝和四个维度的证据同属一次启动。
- 存档验证：背包留一格，执行 `/clnms issue`，移动两件测试物品到另一格但不要拆分或合并。正常退出并 `stop`，保持世界和 Mod 不变重启，同一玩家重进后执行 `/clnms verify`。对**第二次**日志追加 `-PrequireRestoredItem=true`，验证物品类型、数量、元数据、所有者及来自前一次插件生命周期的自定义 NBT。此选项不要求重复做其他玩家交互。

夹具目标为 Java 8 字节码。TestMod 不直接调用依赖 MCP 名称的原版成员，只使用构造器与 Forge API；NMS 插件专门按 Spigot `v1_12_R1` 描述符编译，`nms/stubs/` 仅为签名，不得放入插件。
