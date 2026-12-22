# CatLands 单 Jar 启动器

## 服主：首次启动

使用 **64 位 Java 25**。把发行 Jar 放到独立、可写的服务器目录，在该目录打开终端执行：

```sh
java -version
java -Xms2G -Xmx6G -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui
```

- 运行时不需要 Gradle、源码或启动脚本。服务端根目录是**命令的工作目录**，不是 Jar 文件所在目录。堆大小、`-D` 系统属性、控制台输入和游戏参数都保留在同一 JVM 中；Foundation 可能另起短时补丁进程。
- 首次联网下载缺少的运行库和 Mojang 1.12.2 原版服务端，提取内置 Outlands loader，然后由 Foundation 生成服务端补丁覆盖包。原版服务端、依赖和补丁产物保存在 `libraries/` 下。
- 若 Minecraft 生成 `eula.txt` 后退出，请阅读 [Minecraft EULA](https://aka.ms/MinecraftEULA)。只有在你同意后才把该文件中的 `eula=false` 改为 `eula=true`，再运行相同命令。启动器不会代为同意。

## 控制台引导

启动流程参考了 [Youer 的分阶段引导](https://github.com/MohistMC/Youer/tree/3b807bbed856f28dddf70277f85bca246c0c2c81/youerlauncher)。CatLands 使用自己的启动器和猫咪标识，协议仍由服主在文件中确认，不要求面板提供交互式输入。

- **检查 → 安装 → 启动**：开屏展示版本、Java、系统、最大堆和工作目录。启动器先校验本地 SHA-256，再给出要下载的项数和体积。首次安装、缺失、损坏或升级时，实际请求的 HTTPS 地址位于每一行末尾，可直接复制。内置 loader 标记为“解包”，不发网络请求。
- **下载序号和实际进度不同**：5 个任务可以同时下载。[下载 4/93] 表示第 4 个文件开始请求；同一个文件切换备用源时序号不变，另列尝试次数。进度条只计入校验通过并写入完成的文件（含解包）。如果网络慢，会报告当前文件接收的字节数。缓存全部可用时没有下载列表。
- **遇到问题**：连接超时或 HTTP 错误时，检查失败行对应的下载地址和网络。如果显示 `No space left on device`，请先检查 `libraries/` 所在分区、容器或内存盘的剩余空间，换源无法解决本地空间不足。若手动补齐文件，请使用错误提示中的目标路径，重启时仍会校验。
- **首次启动**：生成协议文件后服务端会退出，不等控制台输入。端口绑定失败会提示要检查的地址和配置文件位置。
- **真正就绪**：模组、插件与世界按实际初始化阶段输出。FML 完成启动并放行登录后，显示监听地址、总耗时、世界数、FML 组件数（含内置）和已启用插件数。星号是监听所有本机地址，不是玩家要填写的公网地址。

可选参数写在 `-jar` **前面**，只影响本次进程：

| 选项 | 作用 |
| --- | --- |
| `-Dcatlands.color=auto` | 默认。识别交互控制台、Windows Terminal、IDEA 和部分终端模拟器，未知的无终端管道使用纯文本。 |
| `-Dcatlands.color=always` | 即使没有交互终端，也输出 ANSI 配色。适合支持 ANSI 的开服面板。 |
| `-Dcatlands.color=never` | 关闭启动器与服务端控制台主题，适合不支持 ANSI 的面板和文本采集。 |
| `-Dcatlands.lang=en` | 将 CatLands 新增引导切换到英文，默认中文。不会改变 Mod、插件或上游日志语言。 |
| `-Dcatlands.logo=false` | 隐藏猫咪图案，保留版本、依赖和状态信息。 |
| `-Dcatlands.debug=true` | 启动器安装失败时另打印完整堆栈。 |
| `-Dcatlands.nativeEncoding=true` | 供仍使用系统代码页的旧 Windows 面板使用。默认 Windows 重定向输出为 UTF-8，真实终端保留原编码。 |

控制台采用 ANSI 16 色，青色标识 CatLands、进度与链接，蓝色标识下载和模组，紫色标识阶段和插件，绿色表示完成，黄色提示协议与重试，红色表示错误。颜色的实际深浅由终端主题决定，文件日志保持纯文本。

颜色优先级：显式 `catlands.color=always/never` → `terminal.ansi=true/false` → `NO_COLOR` → `FORCE_COLOR` → 终端自动判断。在 Windows 的传统控制台中，引导器仅临时开启输出颜色，键盘输入仍由服务端 JLine 独占。面板若过滤 ANSI，需在面板中开启 ANSI 支持。

示例：`java -Dcatlands.color=always -Xmx6G -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui`。开发时可用 `gradlew.bat -Dcatlands.color=always :outlands:runCatLandsServer`。

启动器下载阶段早于 Log4j 初始化，排查下载问题时请保留控制台输出；服务端阶段的引导还可查看 `logs/latest.log`。

## 缓存和完整性

每次启动都按发行 Jar 中的 `catlands/libraries.tsv` 核对文件长度和 SHA-256。下载写入同目录的临时文件，校验通过后才替换目标文件。缺失或损坏的内嵌 loader 可直接重建；其他依赖损坏时需要可用下载源。每个远程文件最多尝试三次，按清单切换后备源。Foundation 对本地覆盖包执行 `deep` 检查，失效时可用现有原版 Jar 和二进制补丁离线重建。

缓存完整时，**启动器**不需要联网。迁移到离线机器时应复制相同版本的发行 Jar、整个 `libraries/` 和所需的服务端数据。不要只复制打过补丁的 Jar，也不要把 `libraries/` 或其子路径指向符号链接、NTFS 目录联接或外部文件。在线身份验证、插件、Mod 自己的下载与更新不在这个离线保证内。清单校验以发行 Jar 为信任根，请从可信来源取得发行 Jar。

## 构建和仓库

从仓库根目录使用 JDK 25 执行以下命令。Windows 使用 `gradlew.bat`，Linux 使用 `./gradlew`：

```sh
./gradlew setup
./gradlew :outlands:catlandsJar
./gradlew :outlands:test --tests 'org.catlands.bootstrap.*'
```

产物位于 `projects/outlands/build/libs/CatLands-1.12.2-1.0.0-alpha.3.jar`。外层只含启动器类、Manifest、依赖清单与 `catlands/outlands.jar`。内层是 Outlands 正式构建输出的 loader 与二进制补丁，不是原版 Minecraft 或已安装服务器。构建会拒绝打入原版类、源码、资源和额外嵌套 Jar。

默认 Maven 入口为 [https://nexus.jsdu.cn/repository/](https://nexus.jsdu.cn/repository/)，配置见 [repositories.gradle](repositories.gradle)。Gradle 依赖、插件实现和单 Jar 清单优先使用该镜像。仅含 POM 的插件标记交给原插件仓库，以免镜像对不存在的标记 Jar 返回 502。Minecraft 原版仍从 Mojang 获取，Gradle Wrapper 和远程发布地址不变。

| 场景 | 命令 |
| --- | --- |
| 镜像不可用，强制只用上游构建并生成不含该镜像的单 Jar 清单 | `./gradlew -PcatlandsMirror=false :outlands:catlandsJar` |
| 当前仓库配置的 Gradle 缓存已完整，不进行网络探测 | `./gradlew --offline :outlands:catlandsJar` |
| 本机此前只有原上游 Gradle 缓存 | `./gradlew --offline -PcatlandsMirror=false :outlands:catlandsJar` |

镜像预检失败时会跳过镜像；普通缺失项可由原仓库处理。若镜像在 Gradle 解析中途返回 5xx、超时，或只缓存了 POM 而缺少 Jar，Gradle 不一定自动切换仓库，请使用上表的禁用开关重新运行。该开关只影响本次构建，不能修改已经发布的 Jar。服主侧独立按清单重试和回退。

## 验证方法

1. 在空目录中仅放入发行 Jar，首次启动检查下载、Foundation 补丁日志和 Minecraft 的 EULA 提示。
2. 保留缓存，断开下载源后再次启动，确认出现缓存校验汇总、无下载链接并出现 `install: reusing`。若用户已同意 EULA 并启动了世界，用控制台 `stop` 关服。
3. 在**临时测试副本**里改变一份依赖的单个字节但不改变文件大小。联网重启应只重取该依赖，恢复清单中的 SHA-256；无可用后备源时应报错退出而非加载损坏文件。
4. 使用 `jar tf` 查看外层目录。测试覆盖首次安装、顺序与缓存、错误内容切换后备源、失败不覆盖旧文件以及越界路径拒绝。
