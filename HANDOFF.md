# Create: Hand Made · Fabric 三线交接文档

> **快照时间**：2026-12-27
> **快照版本**：`0.8.1-hotfix3`（26.1.2 / 26.2 / 26.3 三线同版本）
> **快照提交**：`26.1.2-Fly ac75258` · `26.2-Fly 55c296e` · `26.3-Fly f87d0d0`（三线均与 upstream 同步，0/0）
> **文档定位**：给接手的开发者。本文所有路径、行数、提交号、jar 大小均为 2026-12-27 实测，不是回忆。

---

## 0. 三十秒概览

- **是什么**：Create 的附属模组，把手动操作做成"手持工具 + 配方驱动"的一整套玩法：手压锤、研钵、碾钵、手锯、搅拌杖、风箱、指针、灌注枪、合成手套。
- **跑在哪**：Fabric，MC **26.1.2 / 26.2 / 26.3** 三条线，前置 **Create Fly**（Fabric 版 Create，包名 `com.zurrtum.create`）。
- **在哪**：一个 git 仓库 + **三个 worktree** + 三条长期分支，全在 `C:\Users\Colin\Desktop\` 下。
- **现在什么状态**：`0.8.1-hotfix3` 三线全部构建通过、已推送、已装进三个测试实例。没有待修的已知 bug。
- **最容易踩的三件事**：① `HandMadeTool` 枚举顺序即网络协议顺序；② 三线差异只在少数文件，改一处必须三线同步；③ JEI 里每帧 `new` 一个 `GuiGameElement` builder 会耗尽 VRAM 把游戏打崩。

---

## 1. 项目基本盘

| 项 | 值 |
|---|---|
| mod id | `create_hand_made` |
| 显示名 | `Create: Hand Made` |
| Java 包 | `com.alben.createhandmade` |
| 许可证 | MIT |
| 作者 | alben、colin_101（`fabric.mod.json` 里是合成一个字符串 `"alben  colin_101"`，用户明确要求不改） |
| 环境 | `environment: "*"`（双端都要装） |
| 前置 | Fabric Loader ≥0.20.1、Fabric API、Java ≥25、Create Fly |
| 可选 | JEI（三个线不同最低版本）、Patchouli（仅 26.1.2 有手册功能） |
| 上游 | NeoForge 1.21.1 的原版 Create: Hand Made（我们这是 Fabric 三线移植） |
| 远端 | `https://github.com/Mr-HorseDuck/create-hand-made.git` |

**Create Fly 不是官方 Create**。它是 Create 的 Fabric 移植，包名从 `com.simibubi.create` 换成 `com.zurrtum.create`，类路径大批不同（`AllBlocks`、`AllItems`、`AllRecipeTypes`、`GuiGameElement` 等都在 `com.zurrtum.create.*` 下）。查 API 时**必须反编译对应版本的 create-fly jar**，不要照抄 1.21 Forge 的示例。

---

## 2. 仓库与工作区布局

### 2.1 一个 repo、三个 worktree

```
git worktree list
C:/Users/Colin/Desktop/fabric           ac75258 [26.1.2-Fly]
C:/Users/Colin/Desktop/fabric-26.2      55c296e [26.2-Fly]
C:/Users/Colin/Desktop/fabric-26.3      f87d0d0 [26.3-Fly]
```

三个目录共用**同一个 `.git`**。这意味着：

- 提交/切分支必须带 `git -C <目录>`，否则会操作到当前 shell 所在的那个 worktree；
- tag、`git stash`（默认）、reflog 是全仓库共享的；
- **同一个分支不能在两个 worktree 同时检出**（git 会直接拒绝）。

### 2.2 分支与 tag

长期分支：`26.1.2-Fly`、`26.2-Fly`、`26.3-Fly`。历史 tag 保留：`v0.8.0-beta*`、`v0.8.0-hotfix-26.{1.2,2,3}`、`v0.8.1-beta*`、`v0.8.2-beta`。

> ⚠️ **`v0.8.0-hotfix-26.2` / `-26.3` 指向的是旧提交**（发布时少推了东西）。**用户立场：不移动历史 tag**。要在说明里澄清就用 release notes 澄清，不要动 tag。

**`v0.8.1-hotfix*` 没有任何 tag** —— hotfix 系列只有 release notes 没有 tag，这是刻意的。

### 2.3 三线目录内容对照

| 路径 | 26.1.2 | 26.2 | 26.3 |
|---|---|---|---|
| `src/main/java/**/*.java` 数量 | 115 | 112 | 113 |
| 总行数 | 17,852 | 17,576 | 17,640 |
| `command/`（`/chm book [玩家们]` 补发手册、`/chm book reset [玩家们]` 清"已赠送"标记，需 gamemaster 权限） | ✅ | ❌ | ❌ |
| `guidebook/`（首次进服发书） | ✅ | ❌ | ❌ |
| Patchouli 手册资源（`assets/.../patchouli_books`） | ✅ 44 文件 + data 1 文件 + lang 6 键 | ⚠️ 残留 6 文件（无 book.json） | ⚠️ 残留 6 文件（无 book.json） |
| `data/create_hand_made/recipe/` JSON 数 | 14 | 13 | 13 |
| `mixin/client/` | `ItemInHandRendererMixin` + `GuiGraphicsExtractorAccessor` | 同左 | `FirstPersonHandsAndItemsRendererMixin`（类已改名）+ `GuiGraphicsExtractorAccessor`，另有 `mixin/EntityAccessor` |

26.2/26.3 的 Patchouli 残留（`mods.json`、`121n.json`、`crafting_glove.json`）是删功能后留下的死资源，不影响运行，清理与否随你——**要清就三线一起清，别只清一条**。

### 2.4 文件行尾是混的

同一个仓库里 LF 和 CRLF 混用，且**同一条线内部也不统一**（例：`BasinSlots.java` 三线都是 CRLF；`AnimatedHandTool.java` 26.1.2 是 LF、26.2/26.3 是 CRLF）。

- **不要**做全仓库行尾归一化提交（会全是假 diff）；
- 跨线搬文件用**保留行尾**的脚本（读入时记录是否有 `\r\n`，处理后再还原），别用 `cp` 后再 `git add` 硬碰；
- 比较跨线差异时 `git diff` 会显示整文件变化，用 `git -c core.autocrlf=false diff --no-index --strip-trailing-cr a b` 或 python 归一化后比较。

---

## 3. 当前状态快照（2026-12-27）

### 3.1 版本矩阵

| 项 | 26.1.2 | 26.2 | 26.3 |
|---|---|---|---|
| `minecraft_version` | 26.1.2 | 26.2 | 26.3 |
| `loom_version` | 1.19.4 | 1.19.4 | 1.19.7 |
| `loader_version` | 0.20.1 | 0.20.1 | 0.20.1 |
| `fabric_api_version` | 0.155.3+26.1.2 | 0.161.0+26.2 | 0.169.0+26.3 |
| `create_fly_version` | 26.1.2-6.0.9-4 | 26.2-6.0.9-2 | 26.3-6.0.9-3 |
| `jei_version` | 29.47.0.111 | 30.48.0.244 | 31.25.0.136 |
| `modmenu_version` | 18.1.0-beta.1 | 20.0.4 | 21.0.2 |
| `mod_version` | 0.8.1-hotfix3 | 0.8.1-hotfix3 | 0.8.1-hotfix3 |
| Java toolchain | 25 | 25 | 25 |

三线 `gradle.properties` 共同项：`mod_group_id=com.alben.createhandmade`、`mod_license=MIT`、`org.gradle.jvmargs=-Xmx4G`、`org.gradle.parallel=true`、`org.gradle.caching=true`、`org.gradle.configuration-cache=false`。

### 3.2 产物

| 线 | jar | 大小 |
|---|---|---|
| 26.1.2 | `build/libs/create_hand_made-mc26.1.2-0.8.1-hotfix3.jar` | 750,504 B |
| 26.2 | `build/libs/create_hand_made-mc26.2-0.8.1-hotfix3.jar` | 708,988 B |
| 26.3 | `build/libs/create_hand_made-mc26.3-0.8.1-hotfix3.jar` | 710,385 B |

jar 名由 `base.archivesName = "${mod_id}-mc${minecraft_version}"` + `mod_version` 决定，**改版本号就自动改名**。

### 3.3 部署位置

测试实例（正式集成包）：

```
C:\Users\Colin\Desktop\111\mc\wangzheshijie\.minecraft\versions\26.1.2-Fabric_0.20.1\mods   (30 个 jar)
C:\Users\Colin\Desktop\111\mc\wangzheshijie\.minecraft\versions\26.2-Fabric_0.20.1\mods     (84 个 jar)
C:\Users\Colin\Desktop\111\mc\wangzheshijie\.minecraft\versions\26.3-Fabric_0.20.1\mods     ( 8 个 jar)
```

三条线的 `mods` 里各自**只放对应那一个** `create_hand_made-mc<ver>-0.8.1-hotfix3.jar`（26.2 那个旧的 `0.8.0-hotfix` 已清掉）。桌面上曾经放的 jar 副本已被用户清理，**不要再往桌面丢 jar，交付以 `build/libs` + 实例 `mods` 为准**。

> 装 jar 前先确认游戏没开：Windows 会锁住 `mods` 里的 jar，覆盖会失败。

---

## 4. 从零到跑起来

### 4.1 环境

- **JDK**：什么都不用装。`build.gradle` 用 `toolchain { languageVersion = JavaLanguageVersion.of(25) }`，`settings.gradle` 里有 foojay toolchain resolver，Gradle 会自己下载合适的 JDK。
- **Gradle**：用仓库自带的 `gradlew`（`gradle/wrapper` 里锁了版本），不要用系统 `gradle`。
- **首次构建**：要拉 Loom + Minecraft + Create Fly + JEI，几分钟起步，正常。

### 4.2 构建

```powershell
# 在对应 worktree 根目录
.\gradlew build
# 或（推荐，本会话内的工具调用）
mc_gradle  projectDir=<worktree 绝对路径>  task=build
```

只想编译不打包：`.\gradlew compileJava`；要跑客户端：`.\gradlew runClient`（Loom 会自动生成 run 配置，但需要正确的 Create Fly 依赖，较慢）。

**构建成功判据**：`BUILD SUCCESSFUL` **且** `build/libs/*.jar` 时间戳更新。只看到 `BUILD SUCCESSFUL` 而 jar 没变，通常是 `up-to-date`——要强制产出就 `build --rerun-tasks` 或先 `clean`。

### 4.3 交付前的 jar 校验（别跳过）

改完代码最怕"编译过了但 jar 里是旧东西"。交付前至少核三样：

1. `fabric.mod.json` 里的 `version`（由 `processResources` expand 进来）＝ 目标版本；
2. `create_hand_made.mixins.json` 里的 client 条目数对得上源码里的 mixin 类；
3. 你这次改的那个 class 在 jar 里，且反编译出来的关键常量/字符串是你写的新值。

检查用 python（`zipfile` + `json`）写成 `.py` 脚本再跑——**不要**在 PowerShell 里用 `python -c "..."`，引号转义必炸。

### 4.4 CI

`.github/workflows/build.yml`：push / PR 触发，ubuntu-latest，setup-java 25 (temurin)，`gradle/actions/setup-gradle@v4`，先 `sed -i 's/\r$//' gradlew` 修行尾、`chmod +x`，再 `bash ./gradlew build`。

> **push 偶发"假失败"**：GitHub 连接被重置但远端其实已经收到。报 push 失败时先 `git fetch` 看 `rev-list --left-right --count @{u}...HEAD`，0/0 就是推成功了，别重复改代码重推。

---

## 5. 代码地图

### 5.1 包结构（以 26.1.2 为准）

```
com.alben.createhandmade
├─ CreateHandMade.java          主入口（注册、事件、LootTableEvents、ServerPlayConnectionEvents）
├─ CreateHandMadeClient.java    客户端入口
├─ ModRegistration.java         Identifier/RegistrationHelper 小工具
├─ ModDataComponents.java       数据组件（MortarContents、InfusionGunContents …）
├─ ServerConfig.java            全部配置项（约 39 个键）
├─ api/                        对外 Java API（CreateHandMadeApi，API_VERSION = 3）+ 事件/结果类型
├─ bellows/                     风箱介质表、风扇类型、数据包事件
├─ client/                      客户端模型与 HUD（BellowsItemModel、FluidLayerRenderer、HandSawHudRenderer、StirringAnimation …）
├─ command/                     /chm（仅 26.1.2）
├─ compat/jei/                  JEI 插件 + 15 个类别 + animations/ + sequenced/
├─ compat/modmenu/              ModMenu 配置界面（替代 NeoForge 的 catnip 配置屏）
├─ enchantment/                 BatchCrafting（附魔）+ BatchCraftingLoot（战利品注入）
├─ guidebook/                   首次进服发手册（仅 26.1.2）
├─ item/                        9 个工具 + 内容数据类 + 创造模式标签页 + 物品注册
├─ mixin/                       EntityAccessor（仅 26.3）、mixin/client
├─ network/                     8 个包 + ModNetwork + client/ClientPayloadHandler
├─ particle/                    粒子类型
├─ recipe/                      配方体系（21 个类，见 §6.1）
└─ util/                        杂项
```

### 5.2 关键类速查

| 你要做… | 去这个文件 |
|---|---|
| 加/改工具行为 | `item/<Tool>Item.java` |
| 加/改配方类型 | `recipe/HandMadeRecipeTypes.java` + `recipe/HandMadeRecipeSerializers.java` |
| 改 L1 收集范围（某个工具能继承哪些 Create 配方） | `recipe/HandMadeRecipePool.java` |
| 改 L2 过滤（数据包黑名单） | `recipe/HandMadeRecipeFilters.java` + `recipe/HandMadeRecipeFilterLoader.java` |
| 改序列组装 | `recipe/HandMadeSequencedAssemblyRecipe.java` + `recipe/HandMadeAssembly.java` |
| 加配置项 | `ServerConfig.java`（还要看 §6.4 的同步） |
| 加对外 API | `api/CreateHandMadeApi.java`（破坏性变更要 `API_VERSION++`） |
| 改 JEI 展示 | `compat/jei/**`（先读 §6.6 的坑） |
| 改客户端模型/HUD | `client/**` + `assets/create_hand_made/models/**` |
| 改文案 | `assets/create_hand_made/lang/{en_us,zh_cn}.json` |

### 5.3 资源与数据

```
src/main/resources/
├─ assets/create_hand_made/{items,lang,models,particles,patchouli_books,textures}
├─ data/create_hand_made/
│   ├─ recipe/*.json                本体配方（14 个）
│   ├─ tool_filter/*.json           L2 过滤表（字段 disabled / disabled_by_mod）
│   ├─ enchantment/                 batch_crafting 附魔
│   └─ patchouli_books/             （仅 26.1.2）
├─ data/minecraft/tags/enchantment/{in_enchanting_table,tradeable}.json
├─ data/minecraft/tags/item/enchantable/batchable.json
├─ create_hand_made.mixins.json
└─ fabric.mod.json
```

### 5.4 文档

- `docs/RECIPE_API.md`（639 行）—— **配方 JSON 的权威文档**：L1/L2/L3 三层模型、各 `*_recipe` 类型字段、风箱介质表、JEI 中的呈现方式。改配方行为**必须同步这里**。
- `docs/TOOL_REFERENCE.md`（104 行）—— 工具清单、配方来源明细表、统计数据口径。
- `README.md` / `README_EN.md` —— 面向玩家与整合包作者的说明。
- `RELEASE-v*.md` —— 每次发布的变更说明（中英双段），按线各一份。
- `PLAN.md` —— 2026-11-15 的 JEI 支持方案（历史文档，已落地，读它了解 JEI 层的设计意图）。

---

## 6. 核心机制（改动前必读）

### 6.1 配方三层模型

| 层 | 含义 | 载体 |
|---|---|---|
| **L1** | 默认继承：工具自动能用 Create 原有的同类配方（例如手压锤能压 Create 的压板配方） | `recipe/HandMadeRecipePool.java` 按 `HandMadeTool` 分派去收集 `RecipeType` |
| **L2** | 过滤：用数据包把某些配方对某个工具禁用 | `data/create_hand_made/tool_filter/*.json`，字段 `disabled`（按配方 id）/ `disabled_by_mod`（按 mod id） |
| **L3** | 独占：只有手搓才有的配方 | 自己的 `RecipeType`，见下 |

L3 的配方类型（`recipe/HandMadeRecipeTypes.java`）：

```java
TOOL_RECIPE,                 // create_hand_made:tool_recipe —— 用 tool 字段再分派到具体形状
STONECUTTING_RECIPE,         // create_hand_made:stonecutting_recipe
BELLOWS_RECIPE,              // create_hand_made:bellows_recipe
HAND_SEQUENCED_ASSEMBLY,     // create_hand_made:hand_sequenced_assembly
CRAFTING_GLOVE_RECIPE;       // create_hand_made:crafting_glove_recipe
```

`tool_recipe` 内部按 `tool` 字段 dispatch（`HandMadeRecipeSerializers.toolCodec`）：

| `tool` | 实际配方类 |
|---|---|
| `press_hammer_basin` / `stirring_staff` | `HandMadeToolRecipe`（多产物 + 流体） |
| `mortar` / `crusher_mortar` | `HandMadeCrushingRecipe` |
| `press_hammer_depot` | `HandMadePressingRecipe` |
| `hand_saw` | `HandMadeCuttingRecipe` |
| `infusion_gun` | `HandMadeFillingRecipe` |
| `pointer` | `HandMadeApplicationRecipe` |

> 注意：上游 NeoForge 版每个形状一个 serializer 类；我们**合并进了一个** `HandMadeRecipeSerializers`。所以照上游 diff 移植时，"新增 serializer 类"往往要改写成"在 `HandMadeRecipeSerializers` 里加一个工厂方法"。

**查询入口**统一走 `api/CreateHandMadeApi`，不要在业务代码里自己遍历 `RecipeManager`。

### 6.2 序列组装（hand_sequenced_assembly）在 26.x 的落法

JSON 形状（Create 26.x 实证）：

```json
{
  "type": "create_hand_made:hand_sequenced_assembly",
  "ingredient": "...",            // 起始物品
  "transitional_item": "...",     // 过渡物品
  "result": { "id": "..." },      // 单个结果，不是数组
  "loops": 1,                     // 可选
  "sequence": [
    { "type": "create_hand_made:tool_recipe", "tool": "hand_saw",
      "results": ["$result", { "id": "minecraft:feather", "chance": 0.1 }] }
  ]
}
```

规则：

- 步骤里 `results[0]` 用占位符 `"$result"`（filling 类步骤是 `"result": "$result"`），后面跟的是**副产物**；
- `$ingredient` / `$result` 会被运行时替换；
- **副产物数量有上限**，超了整条配方会被 `ProcessingRecipe#validate()` 丢弃 —— 所以 `recipe/HandMadeAssembly.java` 里有 `stepOutputLimit(recipe)` 做步数上限校验，序列化器加载时会 `warn`。

**三线差异（重要）**：Create 在 **26.1/26.2** 把展开后的每条步骤配方登记进 `SequencedAssemblyRecipe.GENERATE_RECIPES`；**26.3 删掉了这张表**，改为 `RecipeLoader.addRecipe` 逐个入队。`HandMadeRecipePool`、`HandMadeSequencedAssemblyRecipe`、`BellowsItem` 三处都做了分支适配——**照着 26.1.2 改完 26.3 会编译不过或运行时空指针**，这条差异必须记牢。

### 6.3 `HandMadeTool` 枚举：顺序即协议

```java
PRESS_HAMMER_BASIN, PRESS_HAMMER_AUTO_SQUARE, PRESS_HAMMER_DEPOT,
MORTAR, CRUSHER_MORTAR, HAND_SAW, STIRRING_STAFF,
STIRRING_STAFF_AUTO_SHAPELESS, STIRRING_STAFF_AUTO_BREWING,
POINTER, INFUSION_GUN, HAND_SAW_STONECUTTING,
CRAFTING_GLOVE      // ← 必须是最后一个
```

`HandMadeTool.PACKET_CODEC` 用 `buf.writeEnum(...)` **写 ordinal**。所以：

- **新工具只能往后追加**，插在中间会让新旧客户端/服务端解读错位；
- 删/重排 = 破坏网络协议，客户端和服务端必须同版本；
- `CRAFTING_GLOVE` 刻意排在最后，且**不在** `HandMadeToolRecipeSerializer.familyOf` 的 dispatch 表里，也**不在** `HandMadeRecipePool.supportsExclusiveRecipes` 里（它走自己的 `crafting_glove_recipe`）。

### 6.4 配置：`ServerConfig` + 双端同步

- 所有配置项集中在 `ServerConfig.java`（约 39 个键），路径式命名，例如 `tools.press_hammer.crit_damage_percent`（默认 150，范围 100–500）、`tools.bellows.push_strength`（5）、`tools.crafting_glove.max_depots`（256）、`api.fire_tool_used_events`（true）、`compat.enable_jei`（true）。
- 读取方式：`ServerConfig.INSTANCE.xxx.get()`。**加新键时**：在 `ServerConfig` 里声明字段 + 注册到 builder，然后确认它会被 `network/ServerConfigPacket` 带给客户端（客户端要读的配置必须同步，否则客户端读到默认值，出现"服务端改了但客户端表现不变"）。
- 客户端配置界面走 `compat/modmenu/CreateHandMadeConfigScreen`（NeoForge 版是 catnip 配置屏，我们没有）。

### 6.5 对外 Java API

`api/CreateHandMadeApi.java`，`API_VERSION = 3`。设计约定（写在类的 javadoc 里）：

- **破坏性变更才 `API_VERSION++`**，新增方法不算；
- 查询类：`recipesFor` / `recipesForFiltered` / `findRecipeFor` / `findRecipeMatchFor` / `recipeIdOf` / `toolTypeOf` / `toolTypesOf` / `isHandMadeTool` / `isRecipeDisabled` / `handSawRecipes` / `findPressingRecipe` / `findPointerRecipe`；
- 执行类成对提供 **`simulate` 重载**（`pressBasin`、`pressTransported`、`cutWithSaw`、`grindMortarOnce`、`injectItems`、`storeFluid`），返回值统一是 `HandMadeResult` 枚举（`SUCCESS`、`NO_INPUT`、`NO_RECIPE`、`FILTERED_OUT`、`NO_SPACE`、`NO_FLUID`、`NO_HANDLER`、`INVALID_TARGET`、`CLIENT_SIDE`、`FAILED`），`isSuccess()` 判定；
- 事件：`api/HandMadeToolUsedEvent` + `api/ToolUseEvents`（Fabric 的 `Event<Listener>`，受 `api.fire_tool_used_events` 开关控制）；
- 配套类型：`RecipeMatch`（配方 + 可空 id）、`ToolDamage`（`breakTool`）。
- `bellowsMedia*` 相关：风箱介质表查询（介质即能被风箱吹动的"燃料/介质"物品）。

**改 API 前先读 `docs/RECIPE_API.md` 与 API 类 javadoc**，对外承诺都在那儿。

### 6.6 JEI 层：这一层坑最多

三层结构：`CreateHandMadeJEI`（插件入口）→ 15 个 `*Category` → `animations/` 与 `sequenced/`（版式里的小动画与子类别面板）。

版式有两种来源：**大多数类别直接继承 Create 自己的类别**（例如工作盆类沿用 `BasinCategory` 的 `getHeight() = 103`，不要另外覆写高度）；**自绘的**是序列组装 `HandSequencedAssemblyCategory`（180×115，紧挨 Create 的序列组装版式）和手套 `HandCraftingGloveCategory`。

**① 千万不要每帧 new 一个 `GuiGameElement` builder。**
`GuiGameElement.of(stack).scale(n).render(graphics)` 内部会为每个新 builder 建一个 `ItemTransformElementRenderer` 纹理条目（`IdentityHashMap` 做 key），**纹理不回收**。JEI 每帧重绘 → 每帧一张新纹理 → 几分钟后显存爆掉，游戏直接崩：

```
java.lang.IllegalStateException: VK_ERROR_OUT_OF_DEVICE_MEMORY
  at ItemTransformElementRenderer.prepare → GpuTexture.create
```

正确写法：**用 `compat/jei/category/animations/GuiItemCache.java` 缓存 builder**（按 物品 + scale + padding + 旋转 做 key，位置不参与 key，所以还能做浮动动画）。缓存下来的 builder **绝不能调 `.clear()`**。

**② `GuiGameElement` 的 `scale` 是"16 像素的倍数"，不是像素。** 想要 22 像素的图标就写 `22f / 16f`。写 `22` 会得到 352 像素的方框，图标跑到屏幕外，只剩阴影和箭头（这个 bug 真实发生过）。

**③ 方块不要用物品路径硬撑。** `GuiGameElement.of(BlockState)` 走的是 `BlockTransformElementRenderer`，硬编码 `createFullDark()` → 渲染成一块黑灰板。要正确光照就用 Create 的 PIP 路径：构造 `ManualBlockRenderState` 并通过 `GuiGraphicsExtractorAccessor`（我们自己的 accessor mixin）拿到 `GuiRenderState`，`addPicturesInPictureState(...)`。这条路径与 Create 本体渲染角度一致（−15.5° / 22.5° 等轴测），也就是工作盆那种"看着对"的效果。

**④ 图标对齐靠"锚点"，不是靠中心。** 版式里 Create 的 `JEI_SHADOW`（宽 52）和 `JEI_DOWN_ARROW`（宽 18）各有自己的中心线；工具图标盒是 32 宽（scale 2）。要图标居中于阴影，X = 阴影中心 − 16。踩过的实例：研钵 `MORTAR_X = 42`（阴影中心 58）、碾钵 `MORTAR_X = 65`（箭头中心 81）。**改版式后一定截图验，别只算数**。

**⑤ `compat.enable_jei = false` 要能干净地关掉**：插件入口里有 early-out，加新类别时别绕过它。

### 6.7 网络包

`network/`：`ModNetwork`（注册）+ 8 个包：

`BellowsBlastPacket`、`FluidParticlesPacket`、`HandSawRecipesPacket`、`HighlightBlockPacket`、`PressParticlesPacket`、`ServerConfigPacket`、`StirringStatePacket`，客户端处理在 `network/client/ClientPayloadHandler`。

约定：客户端→服务端用 `ServerPlayNetworking`，服务端→客户端用 `ServerPlayNetworking.send`；**服务端侧处理前必须校验距离/权限**（这些包都是客户端可伪造的）。

### 6.8 数据组件

`ModDataComponents`：`MortarContents`（研钵里的物品 + 进度）、`InfusionGunContents`（灌注枪里的流体）。

写法是**直接字段访问**：`stack.get(ModDataComponents.MORTAR_CONTENTS)`，可能为 `null`，**API 层已保证 `mortarContents()` 不返回 null**（返回 `new MortarContents(ItemStack.EMPTY, 0)`）。组件变更要用 `stack.set(...)` 重新赋值，不要就地改对象（组件是值语义）。

### 6.9 客户端渲染 hook

`mixin/client/ItemInHandRendererMixin`（26.3 改名 `FirstPersonHandsAndItemsRendererMixin`）—— 第一人称手持工具的姿态修正。26.3 因为 MC 侧类改名，mixin 目标类也跟着变，**这是三线最容易漏的差异**。

`GuiGraphicsExtractorAccessor`（`@Accessor("guiRenderState")`）—— 让 JEI 代码能拿到 `GuiRenderState` 做 PIP 渲染。Create Fly 自己靠 `create.classtweaker`（accessWidener）拿到同一个字段，我们编译期看不到，所以自己写一个 accessor。

> **mixin 编译期不校验**：`@Mixin(Target.class)` 写错目标类，`compileJava` 照样成功，只有运行时崩。改 mixin 后必须①按名字 `javap` 确认目标类存在、②在客户端实际跑一次。

---

## 7. 三线同步方法

改一处 → 三线同步，固定流程：

1. **在 26.1.2 改完并 `build` 通过**（26.1.2 是主开发线）。
2. 判断这个文件在另外两线是否同构：
   ```powershell
   git -C C:\Users\Colin\Desktop\fabric-26.2 status --short -- <相对路径>
   ```
   相同则直接套用；不同则**只搬改动片段**，不要整文件覆盖。
3. 用**保留行尾**的脚本搬运（见 §2.4），或对两线各做一次等价的 `edit`。
4. 三条线各跑 `build`，各看 jar 时间戳。
5. 提交：功能提交一次、`docs/RELEASE-*` 单独一次（用户要求分开）。
6. 推送后 `git -C <dir> fetch` + `git rev-list --left-right --count @{u}...HEAD` 确认 0/0。
7. 三个 jar 复制到对应实例 `mods`。

**已知的三线特殊差异清单**（同步时必须人工确认）：

| 差异点 | 26.1.2 | 26.2 | 26.3 |
|---|---|---|---|
| 命令 `/chm` | 有 | 无 | 无 |
| 首次进服发手册 | 有 | 无 | 无 |
| Patchouli 资源 | 完整 | 残留 6 文件 | 残留 6 文件 |
| 第一人称 mixin | `ItemInHandRendererMixin` | 同左 | `FirstPersonHandsAndItemsRendererMixin` |
| 序列组装注册 | `GENERATE_RECIPES` | `GENERATE_RECIPES` | `RecipeLoader.addRecipe` |
| `handbook_press` 配方 JSON | 有 | 无 | 无 |
| loom | 1.19.4 | 1.19.4 | 1.19.7 |

---

## 8. 红线（踩了就出事）

1. **绝不 `git add -A` / `git add .`** —— 仓库里有构建产物、临时脚本、IDE 文件。永远 `git add -- <具体文件>`。
2. **不动历史 tag**。`v0.8.0-hotfix-26.2/26.3` 指旧提交也不动（用户明确定过）。
3. **不擅自升版本号**。`0.8.1-hotfix3` 是用户认可的值；要发新版先问。
4. **写含中文的文件必须 UTF-8（无 BOM）**。用 `write`/`edit` 工具，或 `[System.IO.File]::WriteAllText($p, $t, (New-Object System.Text.UTF8Encoding($false)))`。用 ASCII/PowerShell 重定向写中文会变成 `?`，而且提交推上去才发现。
5. **不要用 PowerShell 回写文本文件**（默认 cp936，会毁中文与行尾）。批量文本改动一律 python 脚本（脚本落盘再跑）+ `git diff` 复核。
6. **不要用 python `json.dumps` 重写 lang/资源 JSON**（会改行尾、改键序、丢空行，产生巨量假 diff）。
7. **mixin 改动必须 javap + 实机验证**（编译期不校验）。
8. **装 jar 前关游戏**（文件锁）。
9. **push 报错先 fetch 复核**，别急着改代码重推。
10. **JEI 里禁止每帧 new `GuiGameElement` builder**（§6.6 ①，这是把游戏打崩过的真实事故）。

---

## 9. 已踩的坑（问题 → 根因 → 修法）

| 症状 | 根因 | 修法 / 落点 |
|---|---|---|
| 打开 JEI 手套页几分钟后崩溃：`VK_ERROR_OUT_OF_DEVICE_MEMORY` | 每帧 `GuiGameElement.of(...)` 新建 builder → 新 `ItemTransformRenderKey` → 新 `GpuTexture`，纹理不回收 | 缓存 builder：`compat/jei/category/animations/GuiItemCache.java` |
| JEI 里置物台只看到阴影+箭头，图标不见了 | `GuiGameElement.scale` 是 16px 的倍数，写了 `22` → 352px 方框越界 | `SCALE = 22f / 16f`（`AnimatedCraftingGloveDepot`） |
| JEI 工作盆角度与 Create 本体不一致 | 走物品模型（烘焙等轴测），不是 Create 的 PIP 方块渲染 | `ManualBlockRenderState` + `GuiGraphicsExtractorAccessor`（`BasinSlots`） |
| 研钵/碾钵在 JEI 里偏右、不居中 | 用 `width/2 − 16` 定位，没对齐 Create 的阴影/箭头锚点 | `MORTAR_X = 42`（中心 58）/ `65`（中心 81） |
| JEI 研钵贴图发黑/花 | blit UV 参数错 | 已在 `27b1b4a` 修真 |
| 序列组装配方加载被丢弃，日志警告 "more item outputs than supported" | 步骤 `results` 超过该形状上限（filling 等上限极小） | `HandMadeAssembly.stepOutputLimit()` 做校验 + 加载期 `warn`，把超限写成日志而不是静默丢 |
| 带附魔/组件的输入匹配不上（批量合成书） | 原版 `Ingredient` 不支持组件匹配 | 用 Fabric 的 `fabric:components` 自定义 ingredient |
| 启动时 `Components not bound yet` NPE | 静态初始化阶段就 `new ItemStack(...)` | 延迟到首次 `draw` 时创建（`GuiItemCache` 就是懒建的） |
| 26.3 编译/运行不过 | Create 26.3 删了 `GENERATE_RECIPES`，改 `RecipeLoader.addRecipe` | `HandMadeRecipePool` / `HandMadeSequencedAssemblyRecipe` / `BellowsItem` 内分支 |
| 26.3 mixin 失效 | MC 把 `ItemInHandRenderer` 改名 `FirstPersonHandsAndItemsRenderer` | 26.3 用 `FirstPersonHandsAndItemsRendererMixin` |
| 提交上去中文全是 `?` | 用 ASCII 编码写文件 | 重写为 UTF-8 并补提交（`05dea54`/`4660efc`/`0369634` 修的就是这个） |
| 跨线 diff 全是整文件变化 | LF/CRLF 混用 | `--strip-trailing-cr` 或 python 归一化 |

---

## 10. 技术债 / 明确没做的东西

**代码层**

1. **三线不合并**：三条独立分支维护，同一改动要改三遍。用户明确要保留三线独立（不抽公共模块、不用多版本构建）。
2. **零自动化测试**：没有 unit test / game test。回归全靠手动跑三个实例。**优先补的应该是配方加载与 API simulate 路径的测试**。
3. **KubeJS 集成缺失**：上游 NeoForge 有 KubeJS 绑定（4 个类），Fabric 26.x 没有 KubeJS 版本，所以**没做**。`docs/RECIPE_API.md` 里仍有 17 处 KubeJS 章节——对 Fabric 读者是误导，要么删要么加"仅 NeoForge 版"注释。
4. **`ServerConfigPacket` 的端到端同步没有正式验证过**（只验证了编译与启动）。建议进服后改一项客户端要读的配置、看表现是否跟随。
5. **`BasinBlockEntity` 相关 mixin 依赖 Create 内部字段**，Create Fly 一升级就可能断——升级前置版本时要重点回归 JEI 与方块交互。
6. **26.2/26.3 的 Patchouli 残留资源**（§2.3）未清理。
7. `fabric.mod.json` 的 `authors` 是 `["alben  colin_101"]` 单字符串（两个名字挤一起），用户说不改，别再动。

**文档层**

8. `docs/RECIPE_API.md` 里部分示例仍是旧的 `"ingredients": [...]` 列表写法，与 26.x 实际形状（`ingredient` 单数、`result` 单数）不一致。
9. `PLAN.md` 是 JEI 方案历史文档，不是当前状态，别当规范读。

---

## 11. 命令速查

```powershell
# ---- 仓库/状态 ----
git -C C:\Users\Colin\Desktop\fabric        status --short
git -C C:\Users\Colin\Desktop\fabric        log --oneline -5
git -C C:\Users\Colin\Desktop\fabric-26.2   rev-list --left-right --count '@{u}...HEAD'   # 0  0 = 已同步
git worktree list

# ---- 构建（三线各跑一次）----
mc_gradle projectDir=C:\Users\Colin\Desktop\fabric        task=build
mc_gradle projectDir=C:\Users\Colin\Desktop\fabric-26.2   task=build
mc_gradle projectDir=C:\Users\Colin\Desktop\fabric-26.3   task=build

# ---- 提交（分功能提交 + docs 提交）----
git -C <dir> add -- src/main/java/com/alben/createhandmade/xxx.java
git -C <dir> commit -m "fix: ..."
git -C <dir> push origin <branch>

# ---- 交付 ----
Copy-Item C:\Users\Colin\Desktop\fabric\build\libs\create_hand_made-mc26.1.2-0.8.1-hotfix3.jar `
  'C:\Users\Colin\Desktop\111\mc\wangzheshijie\.minecraft\versions\26.1.2-Fabric_0.20.1\mods\' -Force

# ---- 查 Create Fly API（反编译）----
& 'C:\Program Files\Zulu\zulu-17\bin\javap.exe' -p -c -constants -cp <create-fly.jar> com.zurrtum.create.client.catnip.gui.element.GuiGameElement
& 'C:\Program Files\Zulu\zulu-17\bin\javap.exe' -p -cp <create-fly.jar> com.zurrtum.create.AllBlocks   # 确认目标类/字段真的存在

# ---- 源码（26.x 无混淆，官方 mojmap）----
# Minecraft 源码在 Loom 缓存里：%USERPROFILE%\.gradle\caches\fabric-loom\<mcver>\minecraft-merged.jar
```

**本机可用工具路径**：`C:\Program Files\Zulu\zulu-17\bin\javap.exe`、`jar.exe`；`C:\Python315\python.exe`。（`rg` 本机未安装，用 `Select-String`；PowerShell 里没有 `diff -u`。）

---

## 12. 给接手者的建议顺序

**第一小时**：读本文 §2/§3/§4，把三条线各 `build` 一次，确认环境能跑通；把三个实例启动一次，确认现状可用。

**第一天**：读 `docs/RECIPE_API.md` 与 `api/CreateHandMadeApi.java`，搞清楚 L1/L2/L3；随手改一个 lang 键走完"改 → 三线同步 → build → 提交 → 部署"全流程，建立肌肉记忆。

**第一个任务建议**（按性价比）：

1. 修 `docs/RECIPE_API.md` 的 KubeJS 章节与旧写法示例（纯文档，零风险，收益最大）；
2. 清理 26.2/26.3 的 Patchouli 残留资源（三线一起）；
3. 给 `ServerConfigPacket` 做一次端到端验证，失败就修（配置不同步是最容易"看起来没问题"的坑）；
4. 补配方加载的自动化测试（最小的 game test 或启动期自检日志）。

**别一上手就做的事**：合并三线、升 Create Fly 版本、重写 JEI 层、动 mixin（这四件事都需要对 §6 全部内容有实证理解）。

---

## 13. 术语表

| 词 | 含义 |
|---|---|
| Create Fly | Create 的 Fabric 移植，包名 `com.zurrtum.create` |
| L1 / L2 / L3 | 配方的三层模型：继承 / 过滤 / 独占 |
| 过渡物品（transitional item） | 序列组装中间产物 |
| 副产物（byproduct） | 序列组装步骤里 `results[1..]` 按概率产出的东西 |
| 介质（media） | 风箱能吹动的燃料/物品类别（`bellows_media`） |
| PIP | Picture-in-Picture，MC 26.x 的 GUI 内嵌 3D 渲染状态机制 |
| hotfix 系列 | 不打 tag 的补丁版本，靠 `RELEASE-v*.md` 记录 |
