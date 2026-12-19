# Create: Hand Made
**中文** · [English](README_EN.md)
> 用双手完成机械动力的加工流程



[![MIT License](https://img.shields.io/badge/License-MIT-blue)](./LICENSE)
![Minecraft Version](https://img.shields.io/badge/Minecraft%20版本-1.21.1%7C1.20.1-success)
![Mod Loader Forge](https://img.shields.io/badge/Loader-Forge%7cNeoForge-red)
![CurseForge Downloads](https://img.shields.io/curseforge/dt/1712724?logo=curseforge&label=CurseForge%20%E4%B8%8B%E8%BD%BD%E9%87%8F&color=orange)

为 [Create](https://www.curseforge.com/minecraft/mc-mods/create) 添加一系列手工工具，
让玩家可以在没有机械的情况下完成部分加工流程。

**当前页面：NeoForge 1.21.1（主分支 `main`）**

其他版本分支：
[Forge 1.20.1](https://github.com/Mr-HorseDuck/create-hand-made/tree/1.20.1) ·
[Fabric 1.20.1](https://github.com/Mr-HorseDuck/create-hand-made/tree/1.20.1-fabric) ·
[Fabric 26.1.2](https://github.com/Mr-HorseDuck/create-hand-made/tree/26.1.2-Fly) ·
[Fabric 26.2](https://github.com/Mr-HorseDuck/create-hand-made/tree/26.2-Fly) ·
[Fabric 26.3](https://github.com/Mr-HorseDuck/create-hand-made/tree/26.3-Fly)



## 工具列表

| 工具 | 功能 |
|---|---|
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

8 个工具（冲压锤 / 研钵 / 碾钵 / 指杆 / 搅拌杖 / 灌注枪 / 风箱 / 手锯）还能被串成一条**只有手搓能推进**的多步流水线：

- 配方类型 `create_hand_made:hand_sequenced_assembly` —— **原版机器完全读不到**（Create 的机器只查
  `create:sequenced_assembly`），只有对应的手搓工具能一步步推进过渡物品；
- 字段与 `create:sequenced_assembly` **完全一致**（`ingredient` / `transitional_item` / `sequence` /
  `results` / `loops`），步骤写本模组的 `create_hand_made:tool_recipe`，改个 `type` 就能从原版格式迁移；
- JEI 有独立类别 **「手工组装」**：与 Create 原版序列组装同一套布局（起始原料 → 长箭头 → 产物，
  每列一个工具/风箱图标 + 附加物槽，罗马数字编号），超过 5 步显示 `+N`（悬停列出被折叠的步骤）、
  带概率的产物显示归一化百分比，每列工具图标下方还有一格概率副产物（悬停可列全）；
- 想「机器 + 手搓」混合？把 L3 步骤直接写进原版 `create:sequenced_assembly` 就行。

## 批量加工附魔

`create_hand_made:batch_crafting`（1~3 级，数据驱动）：附在手搓工具上，一次操作连做 **2 / 4 / 8** 份，
所有手搓工具都支持。附魔台、图书管理员、宝箱战利品三种来源（前两种可单独开关）。
耐久只扣 1 点、只作用于副手同一摞、每份单独掷概率。

## 风箱媒介（第三方）

会主动搜索媒介并注册，再用 json 兜底，所以大多数加了媒介的模组都能用。已知支持：

- [机械动力：龙+](https://www.curseforge.com/minecraft/mc-mods/create-dragons-plus)（Create: Dragons Plus）
- [机械动力：更多触媒](https://www.curseforge.com/minecraft/mc-mods/create-more-catalysts)（Create: More Catalysts）
- [机械动力：创意传动](https://www.curseforge.com/minecraft/mc-mods/create-connected)（Create: Connected）
- [机械动力：梦想与欲望](https://www.curseforge.com/minecraft/mc-mods/create-dreams-desires)（Create: Dreams n' Desires，仅 1.21）
- 可能支持 Mekanism 等模组

## 依赖

| 依赖 | 版本 | 类型              |
|---|---|-------------------|
| Minecraft | 1.21.1 | 必需              |
| NeoForge | 21.1.250+ | 必需              |
| Create | 6.0.10+ | 必需              |
| JEI | 19.0.0+ | 可选              |
| KubeJS | 2101.7.0+ | 可选（配方脚本）  |
| KubeJS Create | 2101.3.1+ | 可选（`CreateItem.of` 概率产物 / 工具专属语法糖） |
| Patchouli | 1.21.1-93+ | 可选（游戏内手册） |
| Sable | 2.0.5+ | 可选 （渲染适配） |

## 安装

1. 安装 NeoForge 21.1.250+
2. 安装 Create 6.0.10+ 及其依赖（Ponder、Flywheel）
3. 把本模组 jar 放进 `mods/` 文件夹
4. 启动游戏


## 面向整合包作者

本模组提供三层配方 API，让你修改手搓工具能做什么，**不影响 Create 机器**：

- **L2 · 过滤层** ——单独禁用某工具的某条 Create 配方
- **L3 · 独占层** ——添加只有手搓工具能读的配方
- **L3 · 容器型** ——用 `create_hand_made:hand_sequenced_assembly` 把多条手搓配方串成一条流水线

| 文档 | 内容 |
|---|---|
| [配方 API 参考](https://github.com/Mr-HorseDuck/create-hand-made/blob/main/docs/RECIPE_API.md) | L1/L2/L3 完整写法、手搓流水线（序列组装）、数据包 + KubeJS 示例、字段矩阵 |
| [工具速查表](https://github.com/Mr-HorseDuck/create-hand-made/blob/main/docs/TOOL_REFERENCE.md) | 每个工具的配方来源、L2/L3 支持、禁用连带、匹配顺序 |

支持**数据包**和 **KubeJS** 两种方式。KubeJS 侧是 `event.recipes.create_hand_made.*` 语法糖
（`tool_recipe` / `bellows_recipe` 统一入口 + 8 个工具专属简写）；要写**带概率**的产物，
额外装 KubeJS Create，即可用 `CreateItem.of(item, chance)`。

## 面向模组作者（Java API）

0.6.2 起对外开放 Java 互操作层：稳定入口 `com.alben.createhandmade.api.CreateHandMadeApi`
（`API_VERSION = 3`），另有工具类上直接开放的 `public static` 方法。
v2 起写操作带 `HandMadeResult` 结果枚举与 `simulate` 预演，v3 起有 `HandMadeToolUsedEvent`
（加工成功事件，可用 `[api] fire_tool_used_events` 关闭）与 `toolTypeOf` / `toolTypesOf` /
`isHandMadeTool` 工具类型查询。
没有公共 Maven —— 按「`compileOnly` 本地 jar + `ModList.get().isLoaded("create_hand_made")` 守卫」接，
**别做成硬依赖**。

三条必读红线：**客户端不调**、**不幂等（同一交互只调一次，否则复制物品）**、**耐久与消耗由调用方自己管**。

| 文档 | 内容 |
|---|---|
| [Java API 参考](https://github.com/Mr-HorseDuck/create-hand-made/blob/main/docs/JAVA_API.md) | 稳定入口逐方法、写操作结果枚举与预演、加工事件、工具类开放方法的分组表、三条红线、常见坑、最小接入示例 |

## 未来展望

内容已经大致到齐，后续以**修 bug、打补丁、联动与兼容**为主：

- 补 JEI / 手册 / 配置一类的小缺口（如无执行器的步骤目前只在服务器日志告警）
- 跟进 Create 与其他模组的版本变化

女仆联动由独立附属模组 [女仆：手搓学（Maid: Hand Made）](https://www.curseforge.com/minecraft/mc-mods/maid-hand-made) 提供，
本模组不再内置女仆支持。

## 鸣谢

模组与社区贡献者的完整名单见 [CREDITS.md](CREDITS.md)。

## 构建（开发者）

```bash
./gradlew build
