# Create: Hand Made — Fabric 26.1.2 移植版

**中文** · [English](README_EN.md)

> 用双手完成机械动力的加工流程

[![MIT License](https://img.shields.io/badge/License-MIT-blue)](./LICENSE)
![Minecraft Version](https://img.shields.io/badge/Minecraft%20%E7%89%88%E6%9C%AC-26.1.2-success)
![Mod Loader Fabric](https://img.shields.io/badge/Loader-Fabric-orange)

为 [Create](https://www.curseforge.com/minecraft/mc-mods/create) 添加一系列手工工具，
让玩家可以在没有机械的情况下完成部分加工流程。

本仓库是 [Mr-HorseDuck/create-hand-made](https://github.com/Mr-HorseDuck/create-hand-made)（NeoForge 1.21.1，`main` 线）
的 **Minecraft 26.1.2 + Fabric** 移植：Create 前置由 Create（Forge/NeoForge 版）换成 Create Fly
（`com.zurrtum.create`，mod id 仍是 `create`）。移植过程、API 变化以及与 1.20.1 两条线（Forge / Fabric 1.20.1）
的差异见 [`PortingNote.md`](PortingNote.md)。

## 工具列表

| 工具 | 功能 |
| --- | --- |
| **冲压锤** | 长按右键蓄力，冲压工作盆 / 置物台 / 传送带上的物品 |
| **研钵** | 手工研磨物品（MILLING 配方） |
| **碾钵** | 手工粉碎（CRUSHING），无配方时退回研磨 |
| **指杆** | 部署加工（DEPLOYING / ITEM_APPLICATION），潜行右键高亮方块 |
| **搅拌杖** | 手工搅拌工作盆（MIXING + 无序合成 + 自动酿造） |
| **灌注枪** | 抽取 / 注入流体，支持物品填充配方 |
| **风箱** | 用副手介质施加鼓风加工（熔炼 / 烟熏 / 缠魂 / 洗涤），置物台 / 传送带 / **地上的掉落物**都能吹（掉落物一次一件，可配置整组） |
| **手锯** | 切削、砍树、剥皮、刮铜 |
| **合成手套** | 把原料按配方摆在水平相连的置物台上，蓄力右键合成（原版 + 机械合成）；产物给玩家 |

## 手工组装（手搓流水线）

9 个工具还能被串成一条**只有手搓能推进**的多步流水线：

- 配方类型 `create_hand_made:hand_sequenced_assembly` —— **原版机器完全读不到**（Create 的机器只查
  `create:sequenced_assembly`），只有对应的手搓工具能一步步推进过渡物品；
- 字段与 `create:sequenced_assembly` **完全一致**（`ingredient` / `transitional_item` / `sequence` /
  `results` / `loops`），步骤写本模组的 `create_hand_made:tool_recipe`，改个 `type` 就能从原版格式迁移；
- JEI 有独立类别 **「手工组装」**：与 Create 原版序列组装同一套布局（起始原料 → 长箭头 → 产物，
  每列一个工具/风箱图标 + 附加物槽，罗马数字编号），超过 5 步显示 `+N`（悬停列出被折叠的步骤）、
  带概率的产物显示归一化百分比；
- 想「机器 + 手搓」混合？把 L3 步骤直接写进原版 `create:sequenced_assembly` 就行。

## 风箱媒介（第三方）

- 会主动搜索媒介并注册，并通过 json 兜底，所以几乎兼容所有带媒介的模组；
- 目前已知支持：龙 + 更多触媒、创意传动、梦想与欲望（仅 1.21）；
- 可能支持 Mek 等模组。

## 依赖

| 依赖 | 版本 | 类型 |
| --- | --- | --- |
| Minecraft | 26.1.2 | 必需 |
| Fabric Loader | 0.20.1+ | 必需 |
| Fabric API | 0.155.3+26.1.2 | 必需 |
| Create Fly（mod id `create`） | 26.1.2-6.0.9-4 | 必需 |
| Java | 25+ | 必需 |
| JEI | 29.47.0.111+ | 可选（配方查看，编译期 `compileOnly`） |
| Mod Menu | 18.1.0-beta.1+ | 可选（配置界面入口，编译期 `compileOnly`） |
| Patchouli | 任意 26.x 版 | 可选（游戏内手册） |

本线不含 **KubeJS**（Fabric 26.x 上没有）与 **Sable**（上游 1.21.1 NeoForge 的渲染适配）。

## 安装

1. 安装 Fabric Loader 0.20.1+
2. 安装 Fabric API 与 Create Fly（及其依赖）
3. 把本模组 jar 放进 `mods/` 文件夹
4. 启动游戏（需要 Java 25）

## 面向整合包作者

本模组提供三层配方 API，让你修改手搓工具能做什么，**不影响 Create 机器**：

- **L2 · 过滤层** ——单独禁用某工具的某条 Create 配方
- **L3 · 独占层** ——添加只有手搓工具能读的配方
- **L3 · 容器型** ——用 `create_hand_made:hand_sequenced_assembly` 把多条手搓配方串成一条流水线

| 文档 | 内容 |
| --- | --- |
| [配方 API 参考](docs/RECIPE_API.md) | L1/L2/L3 完整写法、手搓流水线（序列组装）、数据包示例、字段矩阵 |
| [工具速查表](docs/TOOL_REFERENCE.md) | 每个工具的配方来源、L2/L3 支持、禁用连带、匹配顺序 |

本线只支持**数据包**：KubeJS 在 Fabric 26.x 上不存在，上游的 KubeJS 语法糖（`event.recipes.create_hand_made.*`）已移除。

## 面向模组作者（Java API）

0.6.2 起对外开放 Java 互操作层：稳定入口 `com.alben.createhandmade.api.CreateHandMadeApi`
（`API_VERSION = 3`），另有工具类上直接开放的 `public static` 方法。
v2 引入 `HandMadeResult` 结果枚举与 `simulate` 预演重载，v3 引入 `HandMadeToolUsedEvent`
（加工成功事件，可用 `[api] fire_tool_used_events` 关闭）与 `toolTypeOf` / `toolTypesOf` /
`isHandMadeTool` 工具类型查询。方法清单以 `src/main/java/com/alben/createhandmade/api/` 为准
（上游另有 [Java API 参考](https://github.com/Mr-HorseDuck/create-hand-made/blob/main/docs/JAVA_API.md)，本仓库未附）。
没有公共 Maven —— 按「`compileOnly` 本地 jar + `FabricLoader.getInstance().isModLoaded("create_hand_made")` 守卫」接，
**别做成硬依赖**。

三条必读红线：**客户端不调**、**不幂等（同一交互只调一次，否则复制物品）**、**耐久与消耗由调用方自己管**。

## 游戏内手册

本模组自带一本 [Patchouli](https://modrinth.com/mod/patchouli) 手册（book id `create_hand_made:handbook`），
物品是 `create_hand_made:handbook`（右键打开）。

- 首次进世界自动送书：`guidebook.give_on_first_join`（默认 `false`，由整合包作者开启）；
  不开启时玩家用**冲压锤砸书**的配方拿手册。
- 手动发书：`/chm book`（给自己，权限等级 2）、`/chm book <玩家们>`（批量补发）、
  `/chm book reset [玩家们]`（清掉「已赠送」标记）。
- 书页内容在 `assets/create_hand_made/patchouli_books/handbook/`（`en_us` / `zh_cn`）。

## 配置与命令

- 配置：`config/create_hand_made-server.json`（服务端生成）；玩家登录时由服务端下发，数据包重载后也会重发。
- 配置界面：装了 Mod Menu 时从模组列表进入。
- `/chm book` —— 给自己发一本手册（权限等级 2）；`/chm book <玩家们>` 批量补发；`/chm book reset [玩家们]` 清掉「已赠送」标记。
- 首次进世界自动送书由 `guidebook.give_on_first_join` 控制（默认关闭）。

## 未来展望

- **JEI 标注无执行器的步骤**（工作盆 / 机器步骤目前只有服务器日志告警）
- **车万女仆兼容**（见 1.20.1 分支的实现）

## 构建（开发者）

```powershell
# 1) 编译（用项目自带 wrapper，不要用系统 gradle）
.\gradlew.bat build
# 2) 产物
#    build/libs/create_hand_made-mc26.1.2-0.8.1-beta.jar
```

Gradle 守护进程需要 JDK 25（`gradle/gradle-daemon-jvm.properties` 已钉，foojay toolchain 会自动 provision JDK 25）；
Create Fly 依赖走 Modrinth Maven，`libs/` 只是离线缓存（已 gitignore）。
构建细节与踩坑见 [`PortingNote.md`](PortingNote.md)。

## 移植说明

- 上游 **NeoForge 1.21.1**（`main` 线）→ **Fabric 26.1.2**；Create 前置由 Create（Forge/NeoForge 版）换成 **Create Fly**。
- 1.20.1 的两条线（Forge 与 Fabric 1.20.1）作为移植对照，见 [`PortingNote.md`](PortingNote.md) §6。
- 要点：Create Fly 的流体以 **droplets** 计数（1 桶 = 81000，1 mB = 81）；配置改为自建 JSON + 服务端下发；
  无 KubeJS；Java 25；26.x 的 API 变化与踩坑集中在 [`PortingNote.md`](PortingNote.md) §5。
- 1.20.1 线的批量附魔在本线由 `LootTableEvents` 实现（Fabric 没有 `GlobalLootModifier`）。

## 鸣谢

- 上游 [Mr-HorseDuck/create-hand-made](https://github.com/Mr-HorseDuck/create-hand-made)
- [Create](https://github.com/Creators-of-Create/Create) · Create Fly

## 许可

沿用上游 MIT 许可，见 [`LICENSE`](LICENSE)。
