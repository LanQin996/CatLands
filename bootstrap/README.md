# CatLands 单 Jar 启动器

## 服主：首次启动

使用 **64 位 Java 25**。把发行 Jar 放到独立、可写的服务器目录，在该目录打开终端执行：

```sh
java -version
java -Xms2G -Xmx6G -jar CatLands-1.12.2-1.0.0-alpha.1.jar nogui
```

- 运行时不需要 Gradle、源码或启动脚本。服务端根目录是**命令的工作目录**，不是 Jar 文件所在目录。堆大小、`-D` 系统属性、控制台输入和游戏参数都保留在同一 JVM 中；Foundation 可能另起短时补丁进程。
- 首次联网下载缺少的运行库和 Mojang 1.12.2 原版服务端，提取内置 Outlands loader，然后由 Foundation 生成服务端补丁覆盖包。原版服务端、依赖和补丁产物保存在 `libraries/` 下。
- 若 Minecraft 生成 `eula.txt` 后退出，请阅读 [Minecraft EULA](https://aka.ms/MinecraftEULA)。只有在你同意后才把该文件中的 `eula=false` 改为 `eula=true`，再运行相同命令。启动器不会代为同意。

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

产物位于 `projects/outlands/build/libs/CatLands-1.12.2-1.0.0-alpha.1.jar`。外层只含启动器类、Manifest、依赖清单与 `catlands/outlands.jar`。内层是 Outlands 正式构建输出的 loader 与二进制补丁，不是原版 Minecraft 或已安装服务器。构建会拒绝打入原版类、源码、资源和额外嵌套 Jar。

默认 Maven 入口为 [https://nexus.jsdu.cn/repository/](https://nexus.jsdu.cn/repository/)，配置见 [repositories.gradle](repositories.gradle)。Gradle 依赖、插件实现和单 Jar 清单优先使用该镜像。仅含 POM 的插件标记交给原插件仓库，以免镜像对不存在的标记 Jar 返回 502。Minecraft 原版仍从 Mojang 获取，Gradle Wrapper 和远程发布地址不变。

| 场景 | 命令 |
| --- | --- |
| 镜像不可用，强制只用上游构建并生成不含该镜像的单 Jar 清单 | `./gradlew -PcatlandsMirror=false :outlands:catlandsJar` |
| 当前仓库配置的 Gradle 缓存已完整，不进行网络探测 | `./gradlew --offline :outlands:catlandsJar` |
| 本机此前只有原上游 Gradle 缓存 | `./gradlew --offline -PcatlandsMirror=false :outlands:catlandsJar` |

镜像预检失败时会跳过镜像；普通缺失项可由原仓库处理。若镜像在 Gradle 解析中途返回 5xx、超时，或只缓存了 POM 而缺少 Jar，Gradle 不一定自动切换仓库，请使用上表的禁用开关重新运行。该开关只影响本次构建，不能修改已经发布的 Jar。服主侧独立按清单重试和回退。

## 验证方法

1. 在空目录中仅放入发行 Jar，首次启动检查下载、Foundation 补丁日志和 Minecraft 的 EULA 提示。
2. 保留缓存，断开下载源后再次启动，确认没有 `Preparing` 下载行并出现 `install: reusing`。若用户已同意 EULA 并启动了世界，用控制台 `stop` 关服。
3. 在**临时测试副本**里改变一份依赖的单个字节但不改变文件大小。联网重启应只重取该依赖，恢复清单中的 SHA-256；无可用后备源时应报错退出而非加载损坏文件。
4. 使用 `jar tf` 查看外层目录。测试覆盖首次安装、顺序与缓存、错误内容切换后备源、失败不覆盖旧文件以及越界路径拒绝。
