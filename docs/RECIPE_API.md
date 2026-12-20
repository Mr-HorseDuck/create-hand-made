# 配方 API 参考（L1 / L2 / L3）

本文对应 `create_hand_made` 0.6.2。想"改手搓工具能做什么"，只需要看懂这里的 L2 与 L3。

---

## 0. 三层结构

| 层 | 是什么 | 由谁提供 | 改动方式 |
|---|---|---|---|
| **L1** | 工具默认继承的 **Create 原生**配方类型 | Create（本模组只是去查） | 无法改动，只能整体禁用某几条（L2） |
| **L2** | **过滤器**：从候选集里剔除配方 | 数据包 JSON + KubeJS 脚本 | 写 `handmade/filter/<tool>.json` 或监听 KubeJS 事件 |
| **L3** | 工具**独占**配方，走本模组自己的 `RecipeType` | 数据包 JSON | 写 `recipes/*.json`，`type` 用 `create_hand_made:*` |

**为什么必须分三层**：L1 是 Create 的机器配方，如果直接改它，Create 的锯子/压机/工作盆会跟着变。L2 只影响"手搓工具看到的候选集"，L3 提供手搓专属配方，两者都不碰 Create 的机器行为。

关键代码：

- `recipe/HandMadeRecipePool`：L2 的两张过滤表 + `getBaseRecipes`（L1+L3 收集）/ `applyFilter`（L2 剔除）
- `recipe/HandMadeRecipeLoader`：读 `data/<ns>/handmade/filter/<tool>.json`
- `recipe/HandMadeRecipeTypes`：L3 的 `RecipeType` / `RecipeSerializer` 注册
- `kubejs/HandMadeKubeJS`：KubeJS 事件入口 + 事件组
- `kubejs/HandMadeKubeSchemas`：`tool_recipe` / `bellows_recipe` 的配方语法糖 schema

---

## 1. L1：工具 → Create 配方类型

`HandMadeRecipePool.getBaseRecipes(tool, level)` 的 switch 就是这张表。

| Tool id | L1 来源（Create RecipeType） | 备注 |
|---|---|---|
| `hand_saw` | `create:cutting` | 只收 `CuttingRecipe` |
| `hand_saw_stonecutting` | `minecraft:stonecutting` + `create_hand_made:stonecutting_recipe` | 受 Create 的 `recipes.allowStonecuttingOnSaw` 门控 |
| `press_hammer_depot` | `create:pressing` | 置物台 / 传送带路径 |
| `press_hammer_basin` | `create:compacting` | 按压时还额外识别"可压缩的合成配方"（4 份 → 1 份 / 9 份 → 1 份），见 `PressHammerItem.matchStaticFilters` |
| `mortar` | `create:milling` | |
| `crusher_mortar` | `create:crushing` + `create:milling` | 碾钵 = 研钵的升级版 |
| `stirring_staff` | `create:mixing` | 只收 `BasinRecipe` |
| `infusion_gun` | `create:filling` | |
| `pointer` | `create:deploying` + `create:item_application` | 只收 `ItemApplicationRecipe` |
| `bellows` | （无） | 风箱只有 L3 + 副手介质 → 鼓风类型 |
| `crafting_glove` | `minecraft:crafting` + `create:mechanical_crafting` | 另有 L3 `create_hand_made:crafting_glove_recipe`，见「合成手套独占配方」 |

> `PRESS_HAMMER_BASIN` / `PRESS_HAMMER_DEPOT` 是同一个物品（冲压锤）的两条独立路径，拆成两个 id 才能分别写 L2 / L3。

**L1 是"全量拉取"**：`getBaseRecipes` 不调 `matches()`，与输入物品无关。想判断"这件物品能不能加工"请用 `CreateHandMadeApi.findRecipeFor(tool, level, stack)`。

---

## 2. L2：过滤器

### 2.1 数据包

路径：`data/<namespace>/handmade/filter/<tool_id>.json`

```json
{
  "remove": [
    "create:cutting/andesite_alloy",
    "minecraft:stonecutting/stone_button"
  ]
}
```

- `<tool_id>` 必须与 `ToolType.id` 完全一致（见上表 / `recipe/ToolType`）。写错只会在日志里出现 `Unknown tool in filter:`。
- `remove` 里是**完整配方 id**。全部条目合并进该工具的一张表，多个数据包/多个文件相加。
- 只影响**该 tool id 自己的候选集**：禁 `hand_saw` 的 `create:cutting/x`，Create 的机械锯仍然能用这条配方。
- **对 L1 与 L3 一视同仁**：工具查询时先过 L2 再匹配，被禁用的独占配方也不会被选中（0.6.2 起统一，此前 L2 只作用于 L1）。
- **JEI 类别同样按 L2 过滤**：被禁用的配方不会出现在手搓工具的分类页里（否则玩家照着摆料必然没反应）。风箱分类不受影响——风箱没有 L2。
- `SequencedAssemblyRecipe` 这类动态配方没有稳定 id，禁不掉。

### 2.2 KubeJS

服务端事件 `HandMadeEvents.toolFilter`（实现全在 `kubejs/HandMadeKubeJS.java`：插件入口 + 事件组 `Events` + 事件对象 `ToolFilterEvent`）：

```js
HandMadeEvents.toolFilter(event => {
  // 精确禁用一条
  event.disable('hand_saw', 'create:cutting/oak_log')

  // 禁用某工具下、某个 mod 的全部配方（按 namespace 匹配）
  event.disableByMod('mortar', 'some_other_mod')
})
```

- 脚本重载（`/reload` 或 KubeJS 重载）时会先清空 KubeJS 过滤表再重新派发事件，所以**每次都必须在事件里重新声明**，不要指望增量。
- tool id 写错会直接抛 `IllegalArgumentException: Unknown tool id`。

### 2.3 重载语义（重要）

数据包与 KubeJS 是**两条独立的重载链路**，`/reload` 时不保证先后：

- `HandMadeRecipePool.resetData()` 只清数据包表 —— 由 `HandMadeRecipeLoader#apply` 调
- `HandMadeRecipePool.resetKubeJS()` 只清 KubeJS 表 —— 由 `HandMadeKubeJS#onServerReload` 调
- `reset()` 是两者都清，仅供调试

如果哪天要自己加一层过滤来源，**不要**调 `reset()`，否则会把另一条链路刚填进去的内容静默抹掉。

---

## 3. L3：独占配方

### 3.1 `create_hand_made:tool_recipe`（通用容器）

一个 `RecipeType` 收纳所有"工厂家族"，靠 JSON 里的 **`tool` 字段**分派到对应家族的 `ProcessingRecipeSerializer`。

```json
{
  "type": "create_hand_made:tool_recipe",
  "tool": "mortar",
  "ingredients": [
    { "item": "minecraft:iron_ore" }
  ],
  "results": [
    { "item": "create:crushed_raw_iron", "count": 1 }
  ],
  "processingTime": 100
}
```

`tool` 取值与对应家族 / 配方类：

| `tool` | 家族基类 | 实现类 | 额外约束 |
|---|---|---|---|
| `hand_saw` | `CuttingRecipe` | `HandMadeRecipes.Cutting` | |
| `press_hammer_depot` | `PressingRecipe` | `HandMadeRecipes.Pressing` | |
| `mortar` | `AbstractCrushingRecipe` | `HandMadeRecipes.Crushing` | 输出上限 7 |
| `crusher_mortar` | 同上（共用） | `HandMadeRecipes.Crushing` | 输出上限 7 |
| `infusion_gun` | `FillingRecipe` | `HandMadeRecipes.Filling` | **必须至少一个流体输入** |
| `pointer` | `ItemApplicationRecipe` | `HandMadeRecipes.Application` | 2 槽位匹配（被加工物 + 手持物） |
| `press_hammer_basin` | `BasinRecipe` | `HandMadeRecipes.Tool` | 整盆匹配 |
| `stirring_staff` | `BasinRecipe` | `HandMadeRecipes.Tool` | 整盆匹配 |

其余字段沿用 Create 的 `ProcessingRecipe` 序列化格式（`ingredients` / `results` / `processingTime` / `heatRequirement` / `fluidIngredients` / `fluidResults`）。

> ⚠️ 注意是 **camelCase**：Create 的 `ProcessingRecipeSerializer` 只读 `processingTime` / `heatRequirement`，写成 `processing_time` 会被静默忽略（时长退回默认 100 tick）。

**`exclusive_chance`（布尔，可选，默认 `false`）** —— 把 `results` 当"互斥权重表"而不是 Create 默认的"每条独立摇"：

```json
{
  "type": "create_hand_made:tool_recipe",
  "tool": "press_hammer_depot",
  "ingredients": [{ "item": "minecraft:book" }],
  "results": [
    { "item": "patchouli:guide_book",
      "nbt": { "patchouli:book": "create_hand_made:handbook" }, "chance": 0.9 },
    { "item": "minecraft:leather", "chance": 0.05 },
    { "item": "minecraft:paper",   "chance": 0.05 }
  ],
  "exclusive_chance": true
}
```

- 默认（`false`）= 原版语义：每个产物各自按 `chance` 摇一次，**可能同时出好几个**；
- 打开后一次只摇出**一个**：把各条 `chance` 当权重累加，摇一次落在哪段就出哪个；
- 权重总和 < 1 时，剩下那段表示"什么都没摇到"（料照扣，与概率配方摇空一致）；
- 目前**只有 `press_hammer_depot` 家族支持**（`HandMadeRecipes.Pressing`），别的 `tool` 写了只会打一条 warning 并被忽略。
- 模组自带的例子：[`handbook_press.json`](../src/main/resources/data/create_hand_made/recipes/handbook_press.json)（砸书 → 90% 手册 / 5% 皮革 / 5% 纸，外层包 `forge:conditional` 只在装了 Patchouli 时加载）。想关掉它，用 L2 过滤或 KubeJS 禁用即可。

**为什么注液必须校验流体输入**：Create 的 `validate()` 只检查上限、不检查下限，没有流体输入的灌注配方能加载成功，然后在工具侧 `getRequiredFluid()` 抛 `IllegalStateException` 运行时崩。这里在**加载期**就拒绝。

### 3.2 `create_hand_made:stonecutting_recipe`

结构等同原版 `minecraft:stonecutting`，只是 `RecipeType` 独立（供手锯的切石路径单独过滤）：

```json
{
  "type": "create_hand_made:stonecutting_recipe",
  "group": "",
  "ingredient": { "item": "minecraft:stone" },
  "result": { "item": "minecraft:stone_slab", "count": 2 }
}
```

### 3.3 `create_hand_made:bellows_recipe`

风箱专属：在 Create 的 `ProcessingRecipe` 之上多一个**必填**的 `fan_type`。

```json
{
  "type": "create_hand_made:bellows_recipe",
  "fan_type": "create:blasting",
  "ingredients": [
    { "item": "minecraft:raw_iron" }
  ],
  "results": [
    { "item": "minecraft:iron_ingot" }
  ]
}
```

- `fan_type` 必须是**带命名空间的完整 id**（`create:blasting`、`create:smoking`、`create:splashing`、`create:haunting`，或任何第三方注册进 `CreateBuiltInRegistries.FAN_PROCESSING_TYPE` 的类型）。
- 旧短名（`blasting`）已不再接受，会抛 `Invalid fan_type ... Must be a full resource location`。
- 输入上限 1、输出上限 12，不能指定 `processingTime`（风箱按次结算）。
- 同一物品同时命中 L3 与 Create 原生鼓风配方时，**L3 优先**（`BellowsItem.findL3Results` 先查 L3，未命中回落到 `FanProcessingType.canProcess`）。

### 3.4 `bellows_media/*.json`（副手介质 → 鼓风类型）

路径：`data/<namespace>/bellows_media/*.json`。它不属于三层配方，但决定"风箱副手拿什么才能吹出什么效果"。

```json
{
  "type": "create:blasting",
  "ingredients": [
    { "item": "minecraft:lava_bucket" }
  ]
}
```

字段（都可单独使用，展开后合并）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `type` | 完整 id | **必填**，鼓风类型 |
| `ingredients` | Ingredient 列表 | 原料（物品 / 标签） |
| `catalysts` | 单个标签字符串 | 如 `"#create:fan_catalysts/blasting"`，展开时扫 block/item/fluid 三个注册表 |
| `fluids` | 流体 id 列表 | 无桶流体的显式声明 |
| `priority` | 整数 | 覆盖该类型优先级（数字大的优先） |

解析失败只记 `Failed to parse bellows media:` 日志，不会中断其他文件。

---

## 合成手套独占配方（`create_hand_made:crafting_glove_recipe`）

合成手套的 **L3** 类型：

```
create_hand_made:crafting_glove_recipe
```

Create 的**动力合成器**（`create:mechanical_crafting`）与**工作台**（`minecraft:crafting`）都**永远看不到**这个类型下的配方 —— 只有合成手套会读到它们。

### 覆盖范围

| | 说明 |
| --- | --- |
| ✅ 支持 | 合成手套（唯一使用者）。整个 type 就是手套专用，所以**没有 `tool` 字段** |
| ❌ 不涉及 | 其它手搓工具；`tool_recipe` 家族（本类型**不在** `supportsExclusiveRecipes` / `familyOf` 里） |

### 字段

JSON 形状与**原版有序配方 `minecraft:crafting_shaped` 完全一致**（本模组直接复用原版的 `ShapedRecipe.Serializer` 编解码），额外多两个可选字段：

| 字段 | 必填 | 类型 | 说明 |
| --- | --- | --- | --- |
| `pattern` | ✅ | 字符串数组 | 同原版，最多 3×3 行的形状（如 `["ABA", "BBB"]`） |
| `key` | ✅ | 对象 | 同原版，把 `pattern` 里的字符映射到原料（`{ "item": ... }` / `{ "tag": ... }`） |
| `result` | ✅ | 物品栈 | 1.20.1 写法 `{ "item": ..., "count": ... }`，`count` 缺省 1 |
| `group` | ❌ | 字符串 | 同原版，可选分组字段 |
| `category` | ❌ | 字符串 | 同原版，`building` / `redstone` / `equipment` / `misc`（缺省 `misc`） |
| `accept_mirrored` | ❌ | 布尔 | **默认 false**。true 时允许左右镜像匹配（与 Create 的 `accept_mirrored` 同义） |
| `mode` | ❌ | 字符串 | **默认 `manual`**。`manual` = 手动合成 / `motorless` = 无动力合成 —— 决定这条配方出现在 JEI 的哪一页（见下「两个页」） |

**没有** `tool` 字段（归属由 type 隐含），**没有** `processing_time` / `heat_requirement`。

### 两个页：`manual` / `motorless`

| `mode` | JEI 页 | 对应原版 tier |
| --- | --- | --- |
| `manual`（缺省） | **手动合成** | 原版 `minecraft:crafting`（有序 / 无序） |
| `motorless` | **无动力合成** | `create:mechanical_crafting` |

JEI 的两个页本身也是照 Create 的「自动合成」/「动力合成」两页抄的
（布局沿用 Create 的网格类别，把页面右侧的**动力合成器**小图换成**置物台**，
上面的数字表示要摆几个置物台 = 配方里非空原料的格数）。

> **「手动合成」页只列 shaped + 单原料 shapeless。** 这是照抄 Create「自动合成」页
> （`automatic_shaped`）的过滤规则 —— 多槽无序配方没有"摆法"可画，Create 也不列。
> **但游戏里手套照样能做出多槽无序配方**（`CraftingRecipe#matches` 认 shapeless）。
> 所以「JEI 看不到、但做得出来」是预期行为。L3 的 `manual` 配方（`ShapedRecipe` 子类）不受影响。

### 数据包方式

- 目录：`data/<你的命名空间>/recipes/<任意文件名>.json`（1.20.1 是复数 `recipes`）
- 示例，`data/mypack/recipes/handmade_my_recipe.json`：

```json
{
  "type": "create_hand_made:crafting_glove_recipe",
  "pattern": [
    "ABA",
    "BBB"
  ],
  "key": {
    "A": { "item": "minecraft:stick" },
    "B": { "item": "create:andesite_alloy" }
  },
  "result": { "item": "minecraft:diamond", "count": 1 },
  "mode": "manual"
}
```

### KubeJS 方式

本模组**没有**为这个类型提供 KubeJS schema（`pattern` / `key` 是二维结构，现成的 schema 组件表达不了）。
想在 KubeJS 里写，用通用的 `event.custom(...)` 即可：

```js
ServerEvents.recipes(event => {
    event.custom({
        type: 'create_hand_made:crafting_glove_recipe',
        pattern: ['ABA', 'BBB'],
        key: {
            A: { item: 'minecraft:stick' },
            B: { item: 'create:andesite_alloy' }
        },
        result: { item: 'minecraft:diamond', count: 1 },
        mode: 'motorless'   // 省略 = 'manual'
    }).id('mypack:handmade_my_recipe')
})
```

> 想写「原版有序 / Create 的 mechanical_crafting」配方，照常用 `event.recipes.minecraft.crafting_shaped(...)`
> 或 `event.recipes.create.mechanical_crafting(...)` —— 手套的候选集本来就包含这两类，不需要单独的 type。

### 与 L1 / L2 的关系

| | 说明 |
| --- | --- |
| **L1 优先** | 候选集顺序是「原版 crafting → `create:mechanical_crafting` → 本 type」三者都在同一份列表里，按**宽×高面积降序**试，第一条命中的就用（同面积按上述顺序先到先得）。同一形状已经有原版 / Create 配方时，想让 L3 生效必须先**用 L2 把那几条让开** |
| **L2 可过滤** | 候选集由 `HandMadeRecipePool.collectCraftingGlove(level)` 给出（也即 `getBaseRecipes(ToolType.CRAFTING_GLOVE, level)`），在 `handmade/filter/crafting_glove.json` 的 `remove` 里写 L3 的 recipe id 即可单独禁用它 |
| **不做 automation 过滤** | 与冲压锤一致：候选集**不**做 `shouldIgnoreInAutomation` 过滤，**不**做烟花原料数限制。**JEI 的「手动合成」页照抄 Create 的「自动合成」页**（只列 shaped + 单原料 shapeless），所以**页面上看不到的多槽无序配方，游戏里依然做得出来** |
| **`disable.l3_recipes`** | 关掉后 `crafting_glove_recipe` 不参与收集（原版 crafting 与 `create:mechanical_crafting` 仍可用） |

### 手套是怎么读网格的（写给整合包作者）

- 原料摆在**水平相连的置物台**（同 Y、四向相邻）上；**空置物台也算连通**（BFS 会穿过它），但不贡献物品
- **斜角不连通**：只认正交四向，对角相邻的两个置物台属于两个独立连通块
- **每个置物台只算一件**：置物台里那一摞（`ItemStack`）只顶**一个配方格**，堆了 5 个铁锭仍然只算 1 格
  —— 只是扣掉 1 个后还剩 4 个、可以连着合成 4 轮。混堆时以占主导的那件为准，**杂物会直接让配方失效**
- 网格的**朝向**取玩家人物的面朝方向：`facing = player.getDirection()`、`right = facing.getClockWise()`；
  `gx = right·pos`、`gy = -(facing·pos)`
- 只拿**有物品**的格子定包围盒（所以空置物台不会把网格撑大）
- **最大配方优先**：候选按「宽×高」降序试，第一条命中的就用 —— **不做小配方退化**
  （任何多余的杂物都会使得包围盒变大、从而一条都匹配不上，这是预期行为）
- 连通置物台数量上限读 `tools.crafting_glove.max_depots`（**默认 256**，范围 1..4096）；
  撞上限时**只取已经连到的那一片**去查配方（BFS 层序的前 N 个），超出的置物台不参与匹配也不扣料
- 匹配到的配方 `assemble` 后：**产物直接进玩家背包**（背包满了掉脚下）、**每个非空格扣 1 个**、
  播冲压锤的 PRESS 粒子（每个有物品的格子各一次）+ 拾取音效（`ITEM_PICKUP`，不弹提示文字）
- 成功才扣 1 点耐久（失败不扣）；成功音 = 皮革穿戴（pitch 1.3）+ Create 的 `CRAFTER_CRAFT`（1.15），
  失败音 = 只有皮革低音（0.7）
- 支持「批量加工」附魔：1 / 2 / 3 级 = 2 / 4 / 8 轮，每轮重新收集网格、重新匹配
- 配置：`tools.crafting_glove.charge_ticks`（默认 16 tick）、`tools.crafting_glove.max_depots`（默认 256）

---

## 纯手搓序列组装（`create_hand_made:hand_sequenced_assembly`）

只有本模组的手搓工具能推进的流水线；**原版机器连读都读不到**。字段与 `create:sequenced_assembly`
完全一致（1.20.1 同样是 NBT 进度，物品 NBT 键 `SequencedAssembly:{id,Step,Progress}`），把 `type` 改掉即可迁移。

| | 本类型 | `create:sequenced_assembly` + L3 步骤 |
|---|---|---|
| 谁能读到 | 只有 6 个手搓工具 | Create 机器（只看得到自己的步骤）+ 手搓工具 |
| 步骤 | 只能是 `create_hand_made:tool_recipe` | Create 步骤与 L3 步骤可混用 |
| JEI | 独立类别「手搓流水线」 | Create 的序列组装类别 |

```json
{
  "type": "create_hand_made:hand_sequenced_assembly",
  "ingredient": { "item": "minecraft:iron_ingot" },
  "transitionalItem": { "item": "minecraft:paper" },
  "results": [ { "item": "minecraft:iron_block" } ],
  "loops": 2,
  "sequence": [
    {
      "type": "create_hand_made:tool_recipe",
      "tool": "press_hammer_depot",
      "ingredients": [ { "item": "minecraft:paper" } ],
      "results": [ { "item": "minecraft:iron_nugget" } ]
    }
  ]
}
```

**约束**

- 步骤 `type` 必须是 `create_hand_made:tool_recipe`；写机器步骤（`create:pressing` 等）→ **加载期直接报错**（1.20.1 这份实现比 1.21 更严：宁可加载失败，也不要"能加载但永远不前进"）。
- 步骤的 `tool` 必须是**有推进路径**的那六个：`press_hammer_depot` / `hand_saw` / `hand_saw_stonecutting` / `mortar` / `crusher_mortar` / `pointer` / `infusion_gun`。
  写工作盆家族（`press_hammer_basin` / `stirring_staff`）或 `bellows` 同样**加载期报错**——它们在流水线上没有执行器。
- **步骤的 `results[0]` 会被覆盖成「前进后的过渡物品」**（`enforceNextResult`），所以按惯例要写成过渡物品本身；第 2 个及之后的产物作为**副产物**保留。
- `results` 的 `chance` 是**权重**，不是独立概率（Create 也是先求和再抽一个产物），JEI 显示归一化后的百分比。
- L2 过滤（`disabled` / `disabled_by_mod`）**管不到流水线步骤**：步骤是内联配方，没有自己的 id。

**提示文本**：过渡物品的工具提示里，「下一步」显示成 `<工具> · <附加物/流体>`
（例如 `指杆 · 燧石`、`灌注枪 · 250 mB 水`），与 Create 的 “deploying item: …” 同义。

**过渡物品可以就是起始原料本身**：进度只存在物品 NBT 的 `SequencedAssembly` 里，物品身份不变也能被判为
「已在流程中」，所以"同一个东西原地被砸 N 下"不需要额外造过渡物品（`ingredient` 与 `transitionalItem`
写同一个物品即可，外观不变、只有工具提示显示「第 N / M 步」）。代价是它和普通同种物品不堆叠。
想改成看得见的东西，把 `transitionalItem` 换成别的物品即可（步骤的 `results[0]` 不用跟着改，反正会被覆盖）。

**步数 = `sequence.size()` × `loops`**，收尾判定 `(step + 1) / size >= loops`：单步 + `loops: 3` 就是连做 3 下出产物。

**玩家怎么推进**：把过渡物品放到介质上，再用该步的工具操作 ——
置物台 / 传送带（冲压锤、指杆、灌注枪）、副手 / 直接使用（手锯、研钵、碾钵）。

**KubeJS**：两种写法都行。

1. **原始 JSON**（`event.custom({...})`）—— 想把 `forge:conditional` 之类的外层包进来时用这个；
2. **语法糖**（0.7.2 起）：
   ```js
   event.recipes.create_hand_made.tool_recipe(
       'hand_saw',                                        // tool
       [Item.of('minecraft:gold_nugget').withChance(0.5), // results（能带概率）
        '2x minecraft:iron_nugget'],
       ['minecraft:iron_ingot']                           // ingredients
   ).processingTime(40).heatRequirement('heated')
   ```
   关键名与 Create 的 JSON 一一对应：`tool` / `results` / `ingredients` /
   `fluid_ingredients` / `fluid_results` / `processing_time` / `heat_requirement`。
   物品原料与流体原料是**两把键**（`ingredients` 放物品、`fluid_ingredients` 放流体），
   这是 1.20.1 的 Create 读法，不是混合数组。

   `results` 用的是 KubeJS 原生的 `ItemComponents.OUTPUT_ARRAY`（元素是 `OutputItem`），
   它本身就带概率：`RecipeJS#writeOutputItem` 会写 `chance` / `minRolls` / `maxRolls`，所以
   `chance` 不会被抹平成 1.0。写法可以是 `Item.of('id').withChance(0.25)`、
   `{item: '...', chance: 0.25}`，不写 `chance` 就是 1.0。
   （`CreateItem.of(item, chance)` 是 1.21 的 KubeJS Create 才注入的全局名，1.20.1 没有，
   写了会 `ReferenceError`。）

   **风箱**同理：`event.recipes.create_hand_made.bellows_recipe(fan_type, results, ingredients)`，
   `fan_type` 要写完整的 ResourceLocation（`create:blasting`、`dndesires:sanding`）。

   > 没有 1.21 那种「每个工具一个专属函数」（`event.recipes.create_hand_made.hand_saw(...)`）：
   > KubeJS 2001 没有 `typeOverride` 虚拟类型，硬注册 `create_hand_made:hand_saw` 会在取序列化器时抛
   > `has no serializer`。所以 `tool` 字段始终要手写。

**JEI**：类别页刻意做成和 Create 自己的序列组装**同一套版式**（180×115、罗马数字标步、
长箭头 + `xN` 圈数图标、随机产物的 `?` 底纹），差别只有产物是权重池 ——
主槽画权重最大的那条、其余注册成**隐藏产物**（看不见但「用途查询」能反查到），
鼠标停在整个产物槽上会列出池里每一条的归一化百分比；最多画 5 列，多出的在右上角显示 `+N`，
悬停可看被折叠步骤的工具与附加物/流体。

---

## 4. Java API

对外请统一绑 `com.alben.createhandmade.api`，不要直接依赖 `item` / `recipe` 内部类（签名视为不稳定）。

```java
// 查询
List<Recipe<?>> all   = CreateHandMadeApi.recipesFor(ToolType.MORTAR, level);          // L1 + L3，不含 L2
List<Recipe<?>> usable = CreateHandMadeApi.recipesForFiltered(ToolType.MORTAR, level);  // 已剔 L2
Recipe<?> one         = CreateHandMadeApi.findRecipeFor(ToolType.MORTAR, level, stack); // 按输入查
boolean disabled      = CreateHandMadeApi.isRecipeDisabled(ToolType.MORTAR, recipeId);

// 配置（读到的是"服务端权威值"，客户端也能安全调用）
int charge = HandMadeConfig.pressHammerChargeTicks();
boolean fell = HandMadeConfig.isTreeFellingEnabled();
```

`API_VERSION` 目前为 `1`：新增方法不升版本，破坏性变更才升。

---

## 5. 常见坑

1. **tool id 拼错不会有明显报错**：过滤器里写错只打 warning；`tool_recipe` 里写错会抛 `Unknown tool`。
2. **`recipesFor` 不等于"游戏里能做什么"**：它不含 L2。要最终口径用 `recipesForFiltered`。
3. **`findRecipeFor` 只覆盖"看一件物品就能判"的工具**：工作盆 / 搅拌杖 / 灌注枪 / 指杆 / 风箱返回 `null`，各自有专门入口（`pressBasin` / `findStirringRecipe` / `bellowsCanProcess` 等）。
4. **动态配方（`SequencedAssemblyRecipe`）没有稳定 id**，L2 与按 id 查找都管不到它。
5. **改 L1 是改不了的**：想"取消某个 Create 配方对手搓工具可见"，只能 L2 禁用；想"多出一条手搓专属配方"，写 L3。

## 6. 禁用分区（服务端开关）

`create_hand_made-common.toml` 的 `[create_hand_made.disable]` 有三个开关（默认全 `false`），以服务端为权威，并在登录 / 配置重载时同步给客户端；JEI / EMI 的显示也跟着服务端走。

| 键 | 关掉什么 |
|---|---|
| `kubejs` | KubeJS Create 支持：不向 KubeJS 注册 `tool_recipe` / `bellows_recipe` 的配方 schema；`HandMadeEvents.toolFilter` 不再派发；KubeJS 写入的过滤表在读侧一并忽略。**只在启动时读取一次**，改了要重启。 |
| `l3_recipes` | 单独的三层配方系统：`stonecutting_recipe` / `tool_recipe` / `bellows_recipe` / `hand_sequenced_assembly` / `crafting_glove_recipe` 五类配方全部忽略（配方文件照常加载，只是不参与任何加工与显示）；JEI / EMI 的独占分类页（含「手搓流水线」「风箱 · 第三方兼容」）不再注册。 |
| `bellows_third_party` | 风箱第三方兼容：只认 Create 原生的 blasting / smoking / haunting / splashing，不扫描第三方 `fan_type` 与触媒标签，JEI / EMI 的「风箱 · 第三方兼容」页不注册。`bellows.type_overrides` 对原生类型的覆盖仍生效。 |

`create_hand_made-client.toml` 的 `[create_hand_made.disable]` 是本机查看器开关（默认 `false`，不同步）：`jei`、`emi`。

### 组合语义

- `l3_recipes` 生效时：`isAvailable()`、`collectExclusiveRecipes()`、`collectBaseRecipes()` 的 L3 部分、`getStepRecipe()`、`isHandMadeAssemblyItem()`、`findSequencedExclusive()`、风箱 `findL3Results()` 全部短路，L3 与 L1 行为无交集。
- `kubejs` 生效时：L2 只剩数据包过滤器。

## 7. 批量加工附魔的来源开关（服务端开关）

`serverconfig/create_hand_made-server.toml` 的 `[create_hand_made.batch_crafting]` 有三个开关（默认全 `true`），以服务端为权威并随配置同步给客户端：

| 键 | 控制什么 |
|---|---|
| `enchanting_table` | 附魔台与随机附魔战利品（`Enchantment#isDiscoverable`）：关闭后本附魔不再出现在附魔台、也不再被 `enchant_randomly` 抽到 |
| `chest_loot` | 宝箱战利品：关闭后战利品修饰器 `create_hand_made:batch_crafting_book` 直接跳过（`BatchCraftingLootModifier` 入口早退） |
| `villager_trades` | 图书管理员交易（`Enchantment#isTradeable`）：关闭后随机交易不再带本附魔，同时控制图书管理员的固定批量附魔书交易 |

> 1.20.1 没有附魔数据标签，来源由 `BatchCrafting` 覆写的 `isDiscoverable()` / `isTradeable()` 决定；`isTreasureOnly()` 恒为 `false`。三个开关都是**每次调用时读配置**，改完 `/reload` 或配置重载即生效（已生成的村民交易不回溯）。
