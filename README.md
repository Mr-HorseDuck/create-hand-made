# Create: Hand Made

> 用双手完成机械动力的加工流程

[![MIT License](https://img.shields.io/badge/License-MIT-blue)](./LICENSE)
![Minecraft Version](https://img.shields.io/badge/Minecraft%20版本-1.20.1-success)
![Mod Loader](https://img.shields.io/badge/Loader-Fabric-orange)

为 [Create](https://www.curseforge.com/minecraft/mc-mods/create) 添加一系列手工工具，
让玩家可以在没有机械的情况下完成部分加工流程。

**当前页面：Fabric 1.20.1（分支 `1.20.1-fabric`）**

其他版本分支：
[NeoForge 1.21.1（主分支 main）](https://github.com/Mr-HorseDuck/create-hand-made/tree/main) ·
[Forge 1.20.1](https://github.com/Mr-HorseDuck/create-hand-made/tree/1.20.1) ·
[Fabric 26.1.2](https://github.com/Mr-HorseDuck/create-hand-made/tree/26.1.2-Fly) ·
[Fabric 26.2](https://github.com/Mr-HorseDuck/create-hand-made/tree/26.2-Fly) ·
[Fabric 26.3](https://github.com/Mr-HorseDuck/create-hand-made/tree/26.3-Fly)

本分支是上游 Forge 1.20.1 的 Fabric 移植，玩法、配置项与版本号与上游同步（当前 `0.8.1-beta`）。
框架层面的逐项差异（注册、网络、流体量纲、配置、渲染钩子……）见 [PortingNote.md](PortingNote.md)。

## 工具列表

| 工具 | 功能 |
|---|---|
| **冲压锤** | 长按右键蓄力，冲压工作盆 / 置物台 / 传送带上的物品 |
| **研钵** | 手工研磨物品（MILLING 配方） |
| **碾钵** | 手工粉碎（CRUSHING），无配方时退回研磨 |
| **指杆** | 部署加工（DEPLOYING / ITEM_APPLICATION），潜行右键高亮方块 |
| **搅拌杖** | 手工搅拌工作盆（MIXING + 无序合成 + 自动酿造） |
| **灌注枪** | 抽取 / 注入流体，支持物品填充配方 |
| **风箱** | 用副手介质施加鼓风加工（熔炼 / 烟熏 / 缠魂 / 洗涤），置物台 / 传送带 / **地上的掉落物**都能吹（掉落物一口一件，可在配置里改成整组） |
| **手锯** | 切削、砍树、剥皮、刮铜 |
| **合成手套** | 把原料按配方摆在水平相连的置物台上，蓄力右键合成（原版 + 机械合成）；产物给玩家 |

## 功能列表

- **批量加工**附魔 `create_hand_made:batch_crafting`（1~3 级，数据驱动）：附在手搓工具上，一次操作连做
  **2 / 4 / 8** 份，所有手搓工具都支持，只处理副手同一摞、每份单独掷概率。
  附魔台、图书管理员、宝箱战利品三种来源，三者都能在服务端配置里单独关闭。
- **手搓流水线**：`create_hand_made:hand_sequenced_assembly` —— 只有手搓工具能一步步推进的多步加工，
  Create 的机器**读不到也跑不了**；数据包作者可以用它做「必须自己动手」的高级产物
- **模组自带的配置界面**：机械动力风，模组列表里点「配置」或游戏里敲 `/chm config` 打开
  （**不需要 Cloth Config**）；时间类参数（起手 / 加工 / 冷却）都是一个能拖的条
- `/chm reload` 热重载配置；`/chm book` 补发手册（默认只发一次，需要时用它救急）
- 客户端配置里的「禁用分区」：本机不装 JEI/EMI 的两套页面也能照常玩，页面不想看也能关

## 手工组装（手搓流水线）

8 个工具（冲压锤 / 研钵 / 碾钵 / 指杆 / 搅拌杖 / 灌注枪 / 风箱 / 手锯）还能被串成一条**只有手搓能推进**的多步流水线：

- 配方类型 `create_hand_made:hand_sequenced_assembly` —— **原版机器完全读不到**（Create 的机器只查
  `create:sequenced_assembly`），只有对应的手搓工具能一步步推进过渡物品；
- 字段与 `create:sequenced_assembly` **完全一致**（`ingredient` / `transitional_item` / `sequence` /
  `results` / `loops`），步骤写本模组的 `create_hand_made:tool_recipe`，改个 `type` 就能从原版格式迁移；
- JEI 有独立类别 **「手工组装」**：与 Create 原版序列组装同一套布局（起始原料 → 长箭头 → 产物，
  每列一个工具/风箱图标 + 附加物槽，罗马数字编号），超过 5 步显示 `+N`（悬停列出被折叠的步骤），
  带概率的产物显示归一化百分比；
- 想「机器 + 手搓」混合？把 L3 步骤直接写进原版 `create:sequenced_assembly` 就行。

## 风箱媒介（第三方）

风箱会主动搜索其它模组注册的鼓风媒介并自动登记，再用 json 兜底，所以大多数加了媒介的模组都能用。
上游已验证过的组合见[主分支 README](https://github.com/Mr-HorseDuck/create-hand-made/tree/main)，
本分支走同一套扫描逻辑但未逐一实测。

单个物品或整个类型想改行为/禁用，写 `config/create_hand_made-server.toml` 的
`[create_hand_made.tools.bellows] bellows_type_overrides`：

```toml
bellows_type_overrides = [
  'minecraft:powder_snow_bucket=create_dragons_plus:freezing',  # 物品级偏好，吃不下时仍回落
  'create_more_catalysts:withering=none',                       # 类型级：整体禁用
  'create_more_catalysts:withering=50',                         # 类型级：改优先级
]
```

## 依赖

| 依赖 | 版本 | 类型 |
|---|---|---|
| Minecraft | 1.20.1 | 必需 |
| Fabric Loader | 0.16.9+ | 必需 |
| Fabric API | 0.92.0+ | 必需 |
| Create Fabric | 6.0.8+ | 必需 |
| Java | 17+ | 必需 |
| JEI | 15.20.0+ | 可选（配方查看器） |
| EMI | 1.1.0+ | 可选（自带原生 EMI 插件，不依赖 JEI） |
| KubeJS | 2001.6.5+ | 可选（配方脚本） |
| Patchouli（帕秋莉手册） | 1.20.1-84+ | 可选（提供游戏内手册与「砸书出手册」彩蛋） |
| Mod Menu | 任意 | 可选（在模组列表里提供「配置」按钮） |

`porting_lib_fluids` 已经通过 Jar-in-Jar 内嵌（Create Fabric 自身不含这个模块），**不需要额外安装**。

## 安装

1. 安装 Fabric Loader 0.16.9+
2. 安装 Fabric API 0.92.0+ 与 Create Fabric 6.0.8+ 及其依赖（Ponder、Flywheel）
3. 把本模组 jar 放进 `mods/` 文件夹
4. 启动游戏（需要 Java 17+）

> **装了 Sodium 就必须同时装 Indium。** Create（以及本模组的 JEI 页面）用 `GuiGameElement`
> 在配方界面里渲染方块模型，走的是 Fabric Rendering API；Sodium 会接管渲染管线，
> 缺 Indium 时 FRAPI 不可用，配方界面就会 `Recipe crashed: Tesselating block model`。
> Create 自己也会在聊天栏提示 `Sodium is installed, but Indium is not`。

## 面向整合包作者

本模组提供三层配方 API，让你修改手搓工具能做什么，**不影响 Create 机器**：

- **L2 · 过滤层** —— 单独禁用某工具的某条 Create 配方
- **L3 · 独占层** —— 添加只有手搓工具能读的配方
- **L3 · 容器型** —— 用 `create_hand_made:hand_sequenced_assembly` 把多条手搓配方串成一条流水线

| 文档 | 内容 |
|---|---|
| [配方 API 参考](docs/RECIPE_API.md) | L1/L2/L3 完整写法、手搓流水线（序列组装）、数据包 + KubeJS 示例、字段矩阵 |
| [工具速查表](docs/TOOL_REFERENCE.md) | 每个工具的配方来源、L2/L3 支持、禁用连带、匹配顺序 |
| [Java API](docs/api.md) | `CreateHandMadeApi` 的 42 个方法、写操作副作用 |
| [更新日志](CHANGELOG.md) | 每个版本的新增、修复、破坏性变更与升级须知 |

数据包和 KubeJS 脚本都能改配方：数据包改 L2 过滤（`data/<ns>/handmade/filter/<tool>.json`）与 L3 独占配方；
KubeJS 既能在 `HandMadeEvents.toolFilter` 里按 id / mod 禁用配方，也能直接用
`event.recipes.create_hand_made.tool_recipe(...)` 写带概率的 L3 配方（`results` 支持 `chance`）。

客户端不想看某些页面，改 `config/create_hand_made-client.toml` 的
`[create_hand_made.disable]` 里对应项即可（`jei` / `emi`，默认都显示）；
不想让整合包用到整个子系统，用服务端配置 `disable` 分区里的 `kubejs` / `l3_recipes` / `bellows_third_party`。

## 面向模组作者（Java API）

稳定入口 `com.alben.createhandmade.api.CreateHandMadeApi`（`API_VERSION = 3`），另有工具类上直接开放的
`public static` 方法。写操作带 `HandMadeResult` 结果枚举与 `simulate` 预演；
`HandMadeToolUsedEvent`（加工成功事件，可用 `[api] fire_tool_used_events` 关闭）与
`toolTypeOf` / `toolTypesOf` / `isHandMadeTool` 工具类型查询。

没有公共 Maven —— 按「`modCompileOnly` 本地 jar + `FabricLoader.getInstance().isModLoaded("create_hand_made")` 守卫」接，
**别做成硬依赖**。三条必读红线：**客户端不调**、**不幂等（同一交互只调一次，否则复制物品）**、
**耐久与消耗由调用方自己管**。

Fabric 侧唯一与 Forge 不同的接入点是事件监听：本机没有 Forge 事件总线，
`HandMadeToolUsedEvent` 改用 `ToolUseEvents.TOOL_USED.register(listener)` 投递（细节见 [PortingNote.md](PortingNote.md)）。

## 游戏内手册

安装 [Patchouli](https://www.curseforge.com/minecraft/mc-mods/patchouli) 后，首次进入世界会自动获得
《手搓学：从入门到入土》（中英双语）。内容涵盖 9 件工具、三层配方系统与配置说明。

不想要自动送书，可以在 `config/create_hand_made-server.toml` 里把 `[create_hand_made.guidebook]` 的
`give_on_first_join` 设为 `false`。书丢了也能再弄一本：把**书**放在置物台 / 传送带上，用**冲压锤**砸
（九成出手册，小概率砸成皮革或纸）；或者用 `/chm book`（权限 2）直接补发，`/chm book @a` 可以给全服补。手动补一本：

```
/give @s patchouli:guide_book{patchouli:book:"create_hand_made:handbook"}
```

## 未来展望

- 补 JEI / 手册 / 配置一类的小缺口
- 跟进 Create Fabric 与其他模组的版本变化
- 女仆联动由独立附属模组提供，本模组不内置女仆支持

## 鸣谢

模组与社区贡献者的完整名单见 [CREDITS.md](CREDITS.md)。

## 许可

MIT（见 [LICENSE](./LICENSE)）。

## 构建（开发者）

```bash
./gradlew build          # 产物在 build/libs/
./gradlew runClient      # 开发客户端
./gradlew runServer      # 开发服务端（需先放 run/eula.txt: eula=true）
```

**注意：运行 Gradle 的 JVM 必须是 JDK 25。** fabric-loom 1.19.x 强制要求启动 JVM 为 25+，
而模组编译目标仍是 Java 17（`build.gradle` 的 toolchain）。本地没有 JDK 25 时，在
`gradle.properties` 里加一行 `org.gradle.java.home=<你的 JDK25 路径>`，或让 `JAVA_HOME` 指向 JDK 25 再跑。

移植相关的构建约束、事件/类对照表、已知遗留，全部集中在 [PortingNote.md](PortingNote.md)。
