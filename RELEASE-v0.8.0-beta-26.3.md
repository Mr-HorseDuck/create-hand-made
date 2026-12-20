# Create: Hand Made Fly 0.8.0-beta（26.3 / Fabric）

> 环境：Minecraft 26.3 · Fabric Loader 0.20.1 · Fabric API 0.169.0+26.3 · Create Fly 26.3-6.0.9-3 · Java 25
> 可选：JEI 31.25.0.136（`jei-26.3-fabric`）· Mod Menu 21.0.2 · **Patchouli（新增可选）**

**一个内容版。** 把上游 1.21 线的 `0.7.1` + `0.8.0` 移植过来：批量加工附魔、帕秋莉手册、
手搓流水线里的风箱步骤、JEI 工具动画与新版式，以及一批指杆 / 风箱 / 灌注枪 / 附魔的修复。
没有破坏性改动：旧存档、旧配方、旧工具不用处理。

**下载** `create_hand_made-mc26.3-0.8.0-beta.jar`

---

## 🔮 批量加工附魔（`create_hand_made:batch_crafting`）

数据驱动附魔，1~3 级：一次操作连做 **2 / 4 / 8** 份。8 件手工具全部支持
（`#create_hand_made:enchantable/batchable`：冲压锤 / 研钵 / 粉碎研钵 / 手锯 / 搅拌杖 /
灌注枪 / 风箱 / 指杆）。三条不变式：

- **耐久只扣 1 点**（一次结算，不管做了几份）；
- **只作用于副手同一摞**（那摞空了或换了东西就提前停，不跨堆叠）；
- **每份单独掷概率**（多产物 / 概率产物照常各自 roll）。

创造模式物品栏附带 1~3 级附魔书。三条获取路：

- **手抄书**（手搓流水线，`hand_sequenced_assembly`）：
  一级 = 书 →（灌注枪注 100 mB 水 → 冲压锤）×3；
  二级 = 一级书 →（风箱缠魂 `fan_type: create:haunting` → 冲压锤）×3；
  三级 = 二级书 →（指杆施加青金石 → 冲压锤）×3。
  二级 / 三级用 `fabric:components` 原料（对应上游的 `neoforge:components`），
  只认对应等级的书，**不能越级**；
- **附魔台**：进入 `#minecraft:non_treasure`（`weight: 6`，不稀有），可正常刷出；
- **图书管理员**：同上，原版 `#minecraft:tradeable` 引用了 `#minecraft:non_treasure`，村民会出售。

## 📖 帕秋莉手册（可选依赖）

- 4 分类 / 15 条目，中英双语（`assets/create_hand_made/patchouli_books/handbook/{en_us,zh_cn}/`）；
- **获取**：冲压锤砸书有 **90%** 概率得到手册（`handbook_press`，另 10% 是纸）；
  首次进服赠送由配置项 `guidebook.give_on_first_join` 控制（**默认关闭**，给整合包作者选择）；
  `/chm book [目标玩家]` 手动补发，`/chm book reset [目标玩家]` 清掉「已赠送」标记
  （权限等级 2，`create_hand_made:guidebook_given` 玩家标签跨重启保留）；
- **不装帕秋莉也能玩**：手册是本模组自己的物品（`create_hand_made:handbook`），
  打开时才在运行时反射 `PatchouliAPI.get()`，**没有编译期依赖**；没装时物品提示里说明
  （`item.create_hand_made.handbook.no_patchouli`）。`fabric.mod.json` 的 `suggests` 已加 `patchouli`；
- `/chm` 已被别的模组占用时只打一行 WARN 并跳过注册，不会崩。

## 💨 手搓流水线支持风箱步骤

- `create_hand_made:hand_sequenced_assembly` 的 `sequence` 里现在可以写
  `create_hand_made:bellows_recipe`（JSON 与普通风箱配方一致），与工具步骤可混排；
- **推进方式**：过渡物品放置物台 / 传送带，副手持该步骤 `fan_type` 对应的触媒后长按风箱，
  一次一格；介质不消耗，风箱照常扣耐久、出粒子；触媒类型不匹配时不会误推进；
- **步骤优先级**：命中当前步骤的触媒类型**短路优先**于 `bellows_type_overrides` 首选与其它候选 ——
  沙子默认首选 DnD「磨砂」，某一步要 CMC「扬沙」时也能推进；
- **提示文本统一显示鼓风类型名**（过渡物品 tooltip、JEI 步骤悬停、`+N` 折叠列表三处一致），
  类型名走各模组 `recipe.fan_<type>` 语言键；没有语言键的类型改用**触媒示例**
  （`风箱鼓风 · 细雪桶`），不甩裸 id（`BellowsFanTypeNames` / `BellowsMediaRegistry`）；
- 风箱产物打上「已被该鼓风类型加工」标记：沙子烧成的玻璃不会被下一口当成可烧物销毁；
  置物台与传送带上的物品同样支持（`tools.bellows.process_full_stack` 默认 false，
  即默认只加工 1 个，`true` 时整组一起加工）。

## 🎨 JEI

- **工具图标动画**（`AnimatedHandTool`）：冲压锤绕握把抡、搅拌杖探进工作盆绕圈、
  研钵与研杵分体捣，风箱 / 灌注枪 / 指杆保持轻浮；工作盆场景按盆的倾角变换，
  燃烧器正确压在盆后面；
- **「手工组装」类别改版（177×106）**：起始原料与产物槽的**中心**压到长箭头的**中线**上，
  步骤图标（工具 / 风箱）移到箭头上方；步骤副产物画在箭头**下方**该步那一列（只画一行，
  其余进悬停提示），与上方图标以相同中心距对称分布；圈数徽标移到左上角，`+N` 在右上角；
- 新增 `BellowsAssemblySubCategory`：作者把风箱步骤塞进原版 `create:sequenced_assembly` 时显示；
- 类别数 15 + 按第三方 `fan_type` 动态生成的「风箱 · 第三方类型独占」。

## 🛠 修复

- **指杆**：副手物品不是配方要求的那件时**不再被消耗**（手搓序列组装的指杆步骤同样校验）；
  应用配方**返还容器残留**（水桶 / 熔岩桶不再凭空消失，读 `USE_REMAINDER`）；
  副手的方块物品不再被原版顺带放置；JEI 类别遇到没有工具字段的应用配方不再抛异常；
- **风箱**：产物打上加工标记（见上）；置物台 / 传送带支持批量；
- **灌注枪**：对着空气潜行右键销毁枪内液体（工具损坏音 + 流体粒子），
  配置项 `tools.infusion_gun.clear_on_sneak`（默认 **true**）可关；
- **附魔**：修正 `supported_items` 引用的标签 id，铁砧与 JEI 现在能正常识别。

## ⚙️ 26.x 实现说明

- `HandMadeAssemblyStep` 接口（无 `tool` 字段）替代 1.21 的 `IAssemblyRecipe` 默认实现，
  风箱配方实现它，`HandMadeToolRecipeLike` 从它继承 —— 机器步骤照旧在加载期 WARN；
- **搅拌液面动画改用公开 API**：删除 `BasinBlockEntityMixin`（`lazyTick()` 里的 `@Redirect`），
  改为 `client/StirringAnimation` 在 `ClientTickEvents.END_CLIENT_TICK` 里对正在搅拌的盆
  调用公开方法 `areFluidsMoving()` / `setAreFluidsMoving(boolean)`；`ClientStirringState.clear()`
  挂到断开连接，`activePositions()` 对「换存档后 gameTime 回退」直接作废；
  上游「零 Mixin」这一条在 Fabric 线上**不成立**：`client/ItemInHandRendererMixin` 仍在
  （Fabric 没有对应的 `RenderHandEvent`，用来隐藏已被自定义物品模型画过预览的那只手）；
- **26.3 API 差异**（相对 26.2 行）：Create Fly 26.3 删掉了 `SequencedAssemblyRecipe.GENERATE_RECIPES`，
  手搓流水线的步骤识别改按配方 id 前缀（`create:sequenced_assembly_`）判断（`BellowsItem` /
  `HandMadeRecipePool.isSequencedStep`）；`ItemStack` / `ItemEntity` 的掉落改
  `player.drop(stack, false, Prediction.SERVER_ONLY)`、`placeItemBackInInventory(stack, Prediction.SERVER_ONLY)`；
  `LivingEntity#swing` 只剩 3 参形态（`swing(hand, SwingAnimation, true)`）；`invulnerableTime` 字段改为
  `getInvulnerableTime()` / `setInvulnerableTime(int)`；`Enderman` 类名大小写变化；物品模型改用
  `ItemQuads.split(...)` + `layer.setQuads(...)`；客户端手部渲染入口改名为
  `FirstPersonHandsAndItemsRenderer`（mixin 随之改名），实体状态改由 `EntityAccessor` mixin 标记；
- 新增配置键：`tools.bellows.process_full_stack`（false）、`tools.infusion_gun.clear_on_sneak`（true）、
  `guidebook.give_on_first_join`（false）；
- `book.json` 的 `${mod_version}` 由 `processResources` 展开，书里版本号自动跟随构建；
- 语言文件 124 → **144** 键（en / zh 同构）；
- **未移植（Fabric 线没有对应能力）**：上游 0.7.1 的 KubeJS 语法糖与
  `CreateItem.of` 概率产物（无 KubeJS 集成）、Create（catnip）风格配置界面
  （Fabric 用 Mod Menu 屏幕）；
- `docs/RECIPE_API.md`、`docs/TOOL_REFERENCE.md` 已同步（前者仍保留上游的 KubeJS 章节文字）。

## ✅ 验证状态

- `gradlew build` 通过（Gradle 9.8.2 + Loom 1.19.7 + JDK 25），产物 **681,015 B**，
  **251 个条目**（不含目录）；26.2 / 26.3 行同步通过；
- 静态 / 字节码核对：`enchantment/BatchCrafting`、`guidebook/GuideBookGiver`、`item/HandbookItem`、
  `command/HandMadeCommands`、`client/StirringAnimation`、
  `compat/jei/category/animations/AnimatedHandTool`、`bellows/BellowsFanTypeNames`、
  `recipe/HandMadeAssemblyStep` 均在 jar 内；`mezz/*` 与 `com/zurrtum/*` 未被打进；
  手册 4 分类 / 15 条目 × 2 语言、lang 各 144 键；
- **尚未做**：进游戏目视 JEI 动画与版式、批量加工附魔三路获取（流水线 / 附魔台 / 交易）、
  风箱步骤推进、手册打开与 `/chm book`。如遇问题请附 `logs/latest.log` + 模组列表。

## 📦 安装

1. Minecraft 26.3 + Fabric Loader 0.20.1 + Fabric API 0.169.0+26.3；
2. **Create Fly 26.3-6.0.9-3**（mod id 仍是 `create`）；
3. 把 `create_hand_made-mc26.3-0.8.0-beta.jar` 放进 `mods/`；
4. 可选：JEI 31.25.0.136、Mod Menu 21.0.2、Patchouli（读手册）。

从 `0.7.0-beta` 升上来可以直接覆盖：新附魔、新配方、新手册数据会随包加载，
旧存档、旧数据包无需处理。

---

# English

**Environment** Minecraft 26.3 · Fabric Loader 0.20.1 · Fabric API 0.169.0+26.3 · Create Fly 26.3-6.0.9-3 · Java 25
**Optional** JEI 31.25.0.136 · Mod Menu 21.0.2 · **Patchouli (new, optional)**

A content release porting upstream 1.21's `0.7.1` + `0.8.0`: the batch crafting enchantment,
the Patchouli handbook, bellows steps inside the handcrafted pipeline, JEI tool animations and a
new pipeline layout, plus a batch of pointer / bellows / infusion gun / enchantment fixes.
No breaking changes: existing saves, recipes and tools keep working as-is.

**Batch crafting (`create_hand_made:batch_crafting`)** — a data-driven enchantment with levels
1–3: one action processes **2 / 4 / 8** items. All eight hand tools support it
(`#create_hand_made:enchantable/batchable`: press hammer, mortar, crusher mortar, hand saw,
stirring staff, infusion gun, bellows, pointer). Three invariants: **only 1 durability**,
**same offhand stack only** (the loop stops early when that stack is empty or changed, never
crossing stacks), and **every item rolls on its own**. The creative tab ships books for levels
1 to 3. Three ways to obtain it: **copying the book** in the handcrafted pipeline (level 1 =
book → infusion gun 100 mB water → press, ×3; level 2 = level 1 book → haunting bellows step →
press, ×3; level 3 = level 2 book → pointer + lapis → press, ×3; levels 2 and 3 use a
`fabric:components` ingredient so only the matching book is accepted — the Fabric counterpart
of upstream's `neoforge:components`); the **enchanting table** via `#minecraft:non_treasure`
(weight 6); and **librarians**, since vanilla's `#minecraft:tradeable` includes
`#minecraft:non_treasure`.

**Patchouli handbook (optional dependency)** — 4 categories / 15 entries in Chinese and English
(`assets/create_hand_made/patchouli_books/handbook/{en_us,zh_cn}/`). Obtained by pressing a book
with the press hammer (**90%**, the other 10% being paper), by the first-join gift
(`guidebook.give_on_first_join`, **off by default**), or with `/chm book [targets]`
(`/chm book reset [targets]` clears the "already given" mark; permission level 2; the
`create_hand_made:guidebook_given` player tag survives restarts). It works **without Patchouli
installed**: the book is our own item (`create_hand_made:handbook`) and only touches
`PatchouliAPI.get()` by reflection at open time — **no compile-time dependency**; the item
tooltip explains when Patchouli is missing. `suggests` now lists `patchouli`. If `/chm` is
already taken by another mod, registration logs one WARN and is skipped.

**Bellows steps in the handcrafted pipeline** — `create_hand_made:hand_sequenced_assembly` now
accepts `create_hand_made:bellows_recipe` steps (same JSON as a normal bellows recipe), mixed
freely with tool steps. Put the transitional item on a depot / belt, hold the catalyst matching
the step's `fan_type` in the offhand and hold right-click with the bellows: one step per blow;
the medium is not consumed, the bellows still takes durability and spawns particles, and a wrong
catalyst never advances (or consumes) anything. A catalyst matching the current step
**short-circuits** the configured `bellows_type_overrides` preference and all other candidates.
Tooltips show the fan type name consistently in all three places (transitional item, JEI step
hover, `+N` folded list), resolved from the usual `recipe.fan_<type>` language keys, falling
back to a catalyst example rather than a raw id (`BellowsFanTypeNames` / `BellowsMediaRegistry`).
Bellows outputs are marked as processed by that fan type (freshly made glass is not destroyed by
the next puff), and depots / belts are supported too (`tools.bellows.process_full_stack`,
default false = process one item, true = the whole stack).

**JEI** — tool animations (`AnimatedHandTool`): the press hammer swings from its grip, the
stirring staff dips into the basin and circles, mortar and pestle are drawn separately, and
bellows / gun / pointer keep their float; basin scenes follow the basin's tilt with the burner
correctly behind the basin. The "Handcrafted Assembly" category is now 177×106: input and output
slot **centres** sit on the long arrow's centre line, step icons (tool / bellows) moved above the
arrow, step byproducts are drawn **below** the arrow in that step's column (one row only, further
ones listed in the hover) mirrored at the same centre distance, the loop badge moved to the
top-left and `+N` stays top-right. `BellowsAssemblySubCategory` covers bellows steps added to
vanilla `create:sequenced_assembly`. 15 registered categories plus the dynamic
"Bellows: Third-Party Compat" ones.

**Fixes** — Pointer no longer consumes an offhand item the recipe does not ask for (including
hand sequenced assembly steps), returns container remainders (`USE_REMAINDER`), no longer lets
the offhand block item be placed, and its JEI category no longer throws on recipes without a
tool field. Bellows mark their outputs as processed and support depots / belts. The infusion gun
destroys its fluid on sneak + right-click at nothing (break sound + fluid particles), toggled by
`tools.infusion_gun.clear_on_sneak` (default true). Fixed the enchantment's `supported_items`
tag id so anvils and JEI recognise it.

**26.x implementation notes** — `HandMadeAssemblyStep` (a tool-less interface) replaces 1.21's
default `IAssemblyRecipe` implementation; the bellows recipe implements it and
`HandMadeToolRecipeLike` extends it, so machine steps still log a WARN at load time. The
stirring fluid animation now uses the public API: `BasinBlockEntityMixin` is deleted and
`client/StirringAnimation` calls `areFluidsMoving()` / `setAreFluidsMoving(boolean)` from
`ClientTickEvents.END_CLIENT_TICK`; `ClientStirringState.clear()` is hooked to disconnecting and
`activePositions()` discards stale marks when `gameTime` goes backwards. Upstream's "zero
mixins" does **not** hold on the Fabric line: `client/ItemInHandRendererMixin` remains (Fabric
has no `RenderHandEvent`) to hide the hand whose preview the custom item model already draws. On 26.3 (vs the 26.2 line): Create Fly 26.3 removed
`SequencedAssemblyRecipe.GENERATE_RECIPES`, so pipeline steps are now recognised by recipe id
prefix (`create:sequenced_assembly_`) in `BellowsItem` / `HandMadeRecipePool.isSequencedStep`;
drops use `player.drop(stack, false, Prediction.SERVER_ONLY)` and
`placeItemBackInInventory(stack, Prediction.SERVER_ONLY)`; `LivingEntity#swing` only has the
3-argument form (`swing(hand, SwingAnimation, true)`); `invulnerableTime` is now
`getInvulnerableTime()` / `setInvulnerableTime(int)`; the `Enderman` class name changed case;
item models use `ItemQuads.split(...)` + `layer.setQuads(...)`; the client hand renderer was
renamed to `FirstPersonHandsAndItemsRenderer` (and its mixin with it); and entity state is marked
through an `EntityAccessor` mixin.
New config keys: `tools.bellows.process_full_stack` (false),
`tools.infusion_gun.clear_on_sneak` (true), `guidebook.give_on_first_join` (false). `book.json`'s
`${mod_version}` is expanded by `processResources`. Lang files went from 124 to **144** keys
(en / zh in sync). **Not ported** (no Fabric equivalent): upstream 0.7.1's KubeJS sugar and
`CreateItem.of` probabilistic outputs (no KubeJS integration), and the Create-style (catnip)
config screen (Fabric uses a Mod Menu screen). `docs/RECIPE_API.md` and
`docs/TOOL_REFERENCE.md` are synced (the former keeps upstream's KubeJS chapter text).

**Verified** — `gradlew build` passes (Gradle 9.8.2 + Loom 1.19.7 + JDK 25), jar 681,015 B with
251 entries (excluding directories); the 26.2 / 26.3 lines build as well. Static / bytecode
checks: `enchantment/BatchCrafting`, `guidebook/GuideBookGiver`, `item/HandbookItem`,
`command/HandMadeCommands`, `client/StirringAnimation`,
`compat/jei/category/animations/AnimatedHandTool`, `bellows/BellowsFanTypeNames` and
`recipe/HandMadeAssemblyStep` are in the jar; no `mezz/*` or `com/zurrtum/*` entries are bundled;
the handbook has 4 categories / 15 entries in each language and both lang files have 144 keys.
Still pending: in-game visual verification of the JEI animations and layout, the three
acquisition routes for batch crafting, advancing a bellows step, opening the handbook and
`/chm book`.

**Install** — Minecraft 26.3 + Fabric Loader 0.20.1 + Fabric API 0.169.0+26.3, Create Fly
26.3-6.0.9-3 (mod id is still `create`), then drop
`create_hand_made-mc26.3-0.8.0-beta.jar` into `mods/`. Optional: JEI 31.25.0.136, Mod Menu
21.0.2, Patchouli. Upgrading from `0.7.0-beta` is a straight drop-in: the new
enchantment, recipes and handbook data load with the pack; saves and datapacks need no changes.
