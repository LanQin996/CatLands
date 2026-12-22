# CatLands · Minecraft 1.12.2 混合服务端

基于 [Outlands v0.14.1](https://github.com/Project-Outlands/Outlands/tree/v0.14.1) 和 Foundation 1.2.0，使用 Forge 14.23.5.2864 兼容层、Bukkit / Spigot API 与 CraftBukkit `v1_12_R1`。服务端使用 **64 位 Java 25**，不要求专用 CatLands 客户端。玩家的客户端和服务端仍需安装相互兼容的 Mod。

## 开服

**alpha.3** 增加彩色启动与服务端日志。支持 ANSI 的面板若仍是单色，请在 `-jar` 前加 `-Dcatlands.color=always`；若面板显示控制字符，则用 `-Dcatlands.color=never`。

第一次启动会逐项显示实际下载链接和进度；已有的运行库只校验、不重复下载。等待控制台出现 **[就绪] 已开放玩家连接** 后再进服。启动参数和故障处理见[控制台说明](bootstrap/README.md#控制台引导)。升级时请先正常关服并备份，只替换启动 Jar，保留原有的 `libraries/`、世界、模组、插件和配置。

把单个 CatLands Jar 放入独立空目录，进入该目录执行：

~~~sh
java -version
java -Xms2G -Xmx6G -jar CatLands-1.12.2-1.0.0-alpha.3.jar nogui
~~~

1. 确认第一行显示 Java 25。首次运行下载并校验运行库、Mojang 原版服务端，再生成补丁覆盖包。首次退出并生成 `eula.txt` 属正常行为。
2. 阅读 [Minecraft EULA](https://aka.ms/MinecraftEULA)，仅在同意后将文件中的 `eula=false` 改为 `eula=true`，再次执行启动命令。
3. 先空服启动到 `Done`，用 `stop` 正常关服，再将 Mod 和插件分别放入 `mods/` 和 `plugins/`。不要把测试夹具、上游 installer、universal 或另一个服务端 Jar 放入其中。
4. 混合设置在 `catlands.yml`，保留 `bukkit.yml`、`spigot.yml`、`server.properties`。`permissions.bridge-forge` 默认开启，已有自定义 Forge 权限处理器时不强制替换。

| 命令 | 用途 |
| --- | --- |
| `/catlands version` | 查看服务端、Minecraft、Outlands、Forge、Java 版本 |
| `/catlands status` | 查看在线人数、世界、FML 组件和插件数；权限 `catlands.command.status` |
| `/plugins`、`/tps` | 检查插件及运行状态 |
| `/save-all`、`/stop` | 保存、正常关服；在控制台输入时省略斜杠 |

**迁档前先关服并完整复制整个服务器目录**，包括全部维度、配置、Mod 和插件数据。先在副本验证加载、玩家物品和正常重启，再考虑切换。Alpha 不保证任意核心修改类 Mod、私有 NMS 插件或现有大整合包兼容。

## 开发和构建

使用 JDK 25 和仓库内的 Gradle Wrapper 9.9.4。在 IntelliJ IDEA 中以仓库**根目录**打开，Gradle 分发选择 Wrapper，Gradle JVM 与 Project SDK 均选择 25。不要用本地 Gradle 8.5。Windows 命令如下，Linux 将 `.\gradlew.bat` 换为 `./gradlew`。

~~~bat
.\gradlew.bat setup
.\gradlew.bat build :outlands:checkPatches :outlands:catlandsJar :outlands:hybridFixtures
.\gradlew.bat :outlands:runCatLandsServer
~~~

- 服主发行物：`projects/outlands/build/libs/CatLands-1.12.2-1.0.0-alpha.3.jar`，版本号来自 `src/main/resources/META-INF/catlands.properties`。日志中的 `0.14.1-local` 是上游加载器的本地构建标识。
- 开发服工作目录为 `projects/outlands/run/`，可用 `-PcatlandsRunDir=相对仓库根目录的路径` 指定隔离目录。默认 Maven 镜像为 [nexus.jsdu.cn](https://nexus.jsdu.cn/repository/)；故障时本次构建可加 `-PcatlandsMirror=false`。
- 原版改动先在 `projects/mcpbase/patched/` 编辑，**保存后先执行** `:mcpbase:makePatches`，再执行 `:outlands:checkPatches`。只提交 `patches/minecraft/` 的补丁，不提交反编译树、测试存档、凭证或依赖缓存。更新上游时用独立分支重放补丁并复测发行 Jar。
- [单 Jar 和下载回退](bootstrap/README.md) · [混合端测试](hybrid-tests/README.md) · [alpha.1 历史实测](hybrid-tests/VALIDATION.md) · [迁档检查](hybrid-tests/migration/README.md) · [协议和存档回归](hybrid-tests/client-check/README.md) · [来源与发布前许可核对](CATLANDS-NOTICES.md)

---

## 以下为 Outlands 上游构建说明

保留原加载器的开发与历史发布说明供维护参考。上游发布坐标、标签和 CI 流程**不是** CatLands 发布步骤。

1.12.2 的模组加载器。构建已从旧的 ForgeGradle 方案搬进本仓库自足实现：MCP 流程（反编译、访问转换、cleanup、
重命名）、补丁集、loader 源码、二进制补丁、安装器与启动器整合包，全部由本仓库产出。

英文版见 `README.md`。

## 环境要求

* JDK 25（`java -version`）
* 没有别的了：Gradle 由 wrapper 自行下载，反编译/打补丁的工具链从 maven 取

## 构建

```
./gradlew setup      # 反编译 + 打补丁（首次需要，之后改了补丁也需要）
./gradlew build      # 编译 loader、重混淆、生成二进制补丁、打包
```

产物在 `projects/outlands/build/libs/`：

| 文件 | 说明 |
|---|---|
| `outlands-<版本>.jar` | loader（universal）jar |
| `outlands-<版本>-installer.jar` | Forge 的安装器程序（GUI + `--installClient`/`--installServer`），内含我们的 `install_profile.json`、`version.json` 与 universal jar |
| `outlands-<版本>-sources.jar` | loader 源码（userdev 消费者注入的就是它） |
| `outlands-<版本>-userdev.jar` | 供模组开发环境使用的 userdev 产物 |
| `outlands-<版本>-srg.jar` | 重混淆后的 class（userdev 工具链使用） |
| `outlands-<版本>.zip` / `outlands-<版本>-local.zip` | MultiMC/Prism 实例包 |

`-Prelease` 会让启动器整合包指向已发布的 maven 地址，而不是本地 jar。

### 提交信息

提交的 subject 会在提交创建之前按 `cliff.toml` 校验：`type(scope): description`，type 取 changelog 分组或跳过的那些。
规则在 `.githooks/` 里，`./gradlew installGitHooks` 把 `core.hooksPath` 指过去——IntelliJ 每次 Gradle 同步都会跑它，
所以打开项目就够了。CI 会对钩子看不到的两条路径跑同一套规则：`--no-verify` 的提交，以及 GitHub squash 时当作提交
信息的 PR 标题。

### 版本号

Outlands 使用 SemVer：`X.Y.Z`，首个 SemVer 版本为 `0.13.0`。

* Git tag 带 `v` 前缀，例如 `v0.13.0`。
* Maven 坐标和 R2 元数据使用不带 `v` 的版本，例如 `0.13.0`。
* `main` 只发布新的 major/minor 稳定版。
* 稳定 `X.Y.0` 发布后创建 `release/X.Y` 维护分支。
* 维护分支只发布 patch。
* 预发布使用 `alpha.N`、`beta.N`、`rc.N`，绝不创建维护分支。

本地构建使用最近可达的 `vX.Y.Z` tag 并追加 `-local`，例如 `0.13.0-local`。首个 SemVer tag 存在前回退到
`0.13.0-local`。CI 通过 `-PreleaseVersion=<version>` 传入准确发布版本；发布 `-local` 版本会被拒绝。

在 `0.x` 阶段，minor 可以包含不兼容变更。patch 只用于崩溃、无法游玩和安全修复。

## 开发运行

```
./gradlew runOutlandsClient
./gradlew runOutlandsServer
```

工作目录都是 `projects/outlands/run/`。classpath 就是项目的 runtime classpath（mcp config 的库 + 为客户端 jar 内资源的
`extra` jar），FML 通过 `net.minecraftforge.boot.MainClient` 直接启动，中间没有 launcher，所以没人会去下载原版资源。
`runOutlandsClient` 会先下好：资源索引和它的 1305 个 objects（音效、除 `en_us` 外的 105 种语言、realms 图标）放进
`$GRADLE_USER_HOME/caches/outlands/assets`。它是缓存：只下一次，之后复用，`clean` 不会删，且只有客户端运行依赖它。

| 属性 | 含义 |
|---|---|
| `-PassetDirectory=<dir>` | 直接使用已有的资源目录（比如某个启动器的），不下载 |
| `-PassetsRepo=<url>` | 对象主机，默认 `https://resources.download.minecraft.net/` |
| `-PassetsConnections=<n>` | 并行下载数，默认 8 |

## 仓库结构

| 路径 | 内容 |
|---|---|
| `projects/mcpbase` | MCP 层：反编译、访问转换、mcpcleanup、补丁应用。产出 `projects/mcpbase/minecraft` 与 `.../patched` 两棵源码树 |
| `projects/outlands` | loader 源码（与打好补丁的 Minecraft 一起编译）、重混淆、二进制补丁、打包、userdev、安装器、启动器整合包 |
| `patches/minecraft` | 修改后的 Minecraft 源码，以可 git apply 的补丁形式维护 |
| `templates` | `LoaderVersion.java`，构建时填入当前版本 |
| `buildSrc` | 构建插件与任务（`top.outlands.gradle.*`） |
| `legacy/fg6` | 旧的 ForgeGradle 6 构建脚本，仅作参考 |

给模组开发者的坐标：`top.outlands:outlands:<版本>`（另有 `userdev`、`installer`、`sources`、`srg`、
`dev-sources`、`devenv`、`mmc` 分类器），来自 `https://maven.outlands.top/releases`。
其中 `mmc` 分类器就是启动器整合包（`outlands-<版本>-mmc.zip`），与 release 里附带的 zip 是同一个文件。

## 维护补丁

Minecraft 源码通过 `patches/minecraft/**.java.patch` 修改。它们是标准的 unified diff，带 `before/` + `after/`
前缀和完整 hunk 头，`git apply -p2`、`patch -p2` 和 IDE 都能直接读。

* `./gradlew :outlands:checkPatches` 校验所有补丁仍然可用
* `:mcpbase:makePatches` 从 `projects/mcpbase/patched` 重新生成补丁集

未打补丁的基线与打完补丁的树并排放，都是 MCP 名、都是生成物（gitignore）、都由 `:mcpbase:clean` 删除：

| 路径 | 内容 |
|---|---|
| `projects/mcpbase/minecraft` | 基线，未打补丁（`:mcpbase:extractBase`） |
| `projects/mcpbase/patched` | 已应用 `patches/minecraft`（`:mcpbase:applyPatches`） |

所以补丁可以直接当 diff 读：`diff -ru projects/mcpbase/minecraft projects/mcpbase/patched`，或者在 IDE 里两目录对比。
`:outlands` 编译的就是 `patched` 那棵。

基线树在 `:mcpbase` 里注册成了一个 source set，供 IDE 索引（`compileMinecraftJava` 被禁用——不参与编译，patched 树
已经由 `:outlands` 编译）；也正是这个 source set 让基线的 import 有 classpath 可以解析。

## 发布（维护者）

> 本地构建会优先用 `mavenLocal()`，CI 不会。凡是从 `top.outlands` fork 取的东西（ForgeDev 插件、mavenizer……）
> 都必须发布到 `maven.outlands.top`，否则会出现“本地能构建、发布构建失败”。想本地复现 CI，可以用 `--init-script`
> 把 `mavenLocal` 从所有仓库里去掉。

发布只能通过 **Release** workflow 的 **Workflow Dispatch** 页面触发，需要仓库 `Write` 及以上权限。
本地没有 `release` 任务，手动 push tag 也不会发布。

### 输入

| 输入 | 含义 |
|---|---|
| `target_branch` | `main` 或已有的 `release/X.Y` 分支 |
| `release_type` | `major`、`minor`、`patch` 或 `prerelease` |
| `prerelease_stage` | `release_type=prerelease` 时选择 `alpha`、`beta` 或 `rc` |
| `prerelease_base` | `release_type=prerelease` 时选择 `major` 或 `minor` |
| `dry_run` | 只校验并打印计划，不构建、不发布；默认 `true` |
| `resume_version` | 继续未完成的发布，例如 `0.13.1` |

workflow 始终从 `main` 运行，把 `target_branch` 解析为精确 commit，校验版本和序号，构建该 commit，发布 Maven，
创建 annotated tag，上传 R2 元数据并创建 GitHub Release。tag 永远不会被自动移动或删除。

### 分支策略

* `main`：稳定 major/minor，以及 upcoming major/minor 的预发布。
* `release/X.Y`：只发布该 `X.Y` 线的 patch。
* 稳定 `X.Y.0` 发布后在 tag commit 上创建 `release/X.Y`。
* 预发布和 patch 不创建分支。
* 官方只主动维护最新稳定线；旧线保持开放，接受社区 PR。

发布新的主线稳定版前，如果维护分支还有修复未进入 `main`，CI 会拒绝发布。维护版本发布后也会自动创建
forward-port PR；所有 forward-port PR 都必须人工 review。

### 更新日志与更新元数据

Release notes 完全由 [git-cliff](https://git-cliff.org) 根据 conventional commit 生成。同一份 Markdown 用于
GitHub Release 正文和 R2 的版本化对象：

```text
https://updates.arcseekers.com/changelog/<version>.md
```

现有 `CHANGELOG.md` 冻结为历史快照，CI 不再更新。update checker 和渠道元数据由 CI 生成并上传 R2，不存放在
本仓库中。

### CI secrets 与 variables

* `OUTLANDS_MAVEN_TOKEN` —— Maven 发布令牌；用户名 `fg` 不是秘密。
* `MDK_DISPATCH_TOKEN` —— 只访问 `Project-Outlands/MDK-Unimined` 的 fine-grained PAT，发布最后一步使用。
* `AWS_ACCESS_KEY_ID` —— R2 S3 Access Key。
* `AWS_SECRET_ACCESS_KEY` —— R2 S3 Secret Key。
* `AWS_ENDPOINT_URL` —— R2 S3 endpoint URL。

R2 bucket 名称为 `outlands-manifest`。

### 发布失败后继续

如果发布在 Maven 发布或 tag 创建之后失败，使用相同的 workflow，并把 `resume_version` 设置为不带 `v` 的
SemVer 版本。workflow 是幂等的：已有产物和 tag 只校验、不移动，已完成步骤会跳过。不要通过删除 tag 来重试发布。
