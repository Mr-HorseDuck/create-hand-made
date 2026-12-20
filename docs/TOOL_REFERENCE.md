# 工具速查表

配合 [配方 API 参考](./RECIPE_API.md) 使用。本文回答"每个工具读哪些配方、L2/L3 怎么作用、禁一条会连带什么"。

**通用约定**

- 所有工具都是 **L3 优先、L1 兜底**（手锯例外，见下）。
- **L2 过滤对 L1 与 L3 一视同仁**，只作用于本工具自己的过滤表（L3 的归属看 JSON 的 `tool` 字段；碾钵读到的 `tool: mortar` 条目按 `crusher_mortar` 表过滤）。JEI 的分类页与工具用同一套口径。
- "禁用连带"指：禁用这个 tool id 的某条配方，会不会影响同一个物品的**另一条**路径。
- 所有时间参数在 `config/create_hand_made-server.toml` 的 `tools.*` 下，单位 tick（20 tick = 1 秒）。这些参数**服务端权威**：多人游戏里客户端拿到的是服务端同步下来的值。

---

## 冲压锤 Press Hammer

- **操作**：长按右键蓄力（`press_hammer.charge_ticks`，默认 15）→ 松手。对准实体：命中即暴击（×1.5）并附带额外击退；对准工作盆：按压整盆；对准置物台/传送带：按压上面的物品。
- **两条独立路径**（同一物品，不同 tool id）：

| 路径 | tool id | L1 | L3 `tool` | 匹配顺序 |
|---|---|---|---|---|
| 置物台 / 传送带 | `press_hammer_depot` | `create:pressing` | `press_hammer_depot` | L3 → L1 `PRESSING`（只收可自动化配方） |
| 工作盆 | `press_hammer_basin` | `create:compacting` + **可压缩的合成配方**（4→1 / 9→1） | `press_hammer_basin` | L3 → L1 `RecipeFinder(compacting \| 可压缩合成)` |

- **禁用连带**：
  - 禁 `press_hammer_depot` 的配方 → 只影响置物台/传送带路径，工作盆照旧。
  - 禁 `press_hammer_basin` → 同时影响 `create:compacting` 与"可压缩合成"两类候选（它们走同一张过滤表）。
- **彩蛋：砸书出手册**。把 `minecraft:book` 放在**置物台或传送带**上砸（工作盆不参与）：90% 变成《手搓学：从入门到入土》，5% 砸成皮革，5% 砸成纸——三者**互斥**，一次只出一种。批量附魔时每份独立摇。需要装 Patchouli（否则手册物品不存在，这条彩蛋自动不生效）。
  - 它是一条**普通的 L3 数据包配方**（`create_hand_made:tool_recipe`，`tool = press_hammer_depot`，靠可选字段 `exclusive_chance: true` 表示"权重表只出一个"），文件在 `data/create_hand_made/recipes/handbook_press.json`。整合包想改概率 / 换产物 / 干脆禁掉，走 L2 过滤或 KJS 即可，不需要改代码。
  - 压缩合成路径受 Create 的 `recipes.allowShapedSquareInPress` 门控，关掉后连候选都不会出现。
- **批量**：附魔 **批量加工**（Batch Crafting）等级 n → 一次最多 2ⁿ 份（1→2、2→4、3→8）；某一份摇不出产物按"白磨"处理（消耗材料、不产出），整批零命中时不动原料也不扣耐久。
- **耐久**：只有真的按压成功才扣 1 点；挥空、对着空气不扣。

---

## 研钵 Mortar

- **操作**：副手放原料 → 主手研钵长按右键（起手 `windup_ticks` 默认 20，加工 `processing_ticks` 默认 100）。产物在加工完成时产出，可附 **批量加工**。
- **配方来源**：L3（`tool: mortar`）→ L1 `create:milling` → L2 过滤。
- **禁用连带**：`mortar` 表作用于研钵读到的全部候选（L1 `create:milling` + `tool: mortar` 的 L3）。碾钵也会读 `tool: mortar` 的 L3 条目，但那些是按 `crusher_mortar` 表过滤的——两张表互不影响。

- **配置**：`mortar.windup_ticks`(20) / `processing_ticks`(100) / `pound_cycle_ticks`(10，杵上下捶捣动画周期)。

---

## 碾钵 Crusher Mortar

- **操作**：同研钵（研钵 + 钻石合成）。
- **配方来源**：L3（`tool: crusher_mortar` **或** `tool: mortar`）→ L1 `create:crushing`，无命中回落 `create:milling` → L2 过滤（表 id 为 `crusher_mortar`）。
- **上限**：L3 单条最多 7 个产出（取"研钵 4"与"粉碎 7"的并集）。
- **禁用连带**：`crusher_mortar` 表覆盖它读到的全部候选（L1 `create:crushing` / `create:milling` + L3，含 `tool: mortar` 的条目）。
- **配置**：`crusher_mortar.windup_ticks`(20) / `processing_ticks`(100) / `pound_cycle_ticks`(10)。

---

## 搅拌杖 Stirring Staff

- **操作**：对着有料的工作盆长按右键，连续搅拌（起手 `windup_ticks` 默认 8，之后每 `processing_ticks` 默认 60 完成一次）。副手使用需要潜行。
- **配方来源**：L3（`tool: stirring_staff`，`BasinRecipe` 家族）→ L1 `create:mixing` + Create 允许的无序合成（受 `recipes.allowShapelessInMixer` 门控）→ L2 过滤。
- **禁用连带**：只影响手搓搅拌。Create 的机械搅拌器完全不受影响（L2 只作用于工具候选集）。
- **配置**：`stirring_staff.windup_ticks`(8) / `processing_ticks`(60)。

---

## 灌注枪 Infusion Gun

- **操作**：右键流体源抽取 → 右键目标方块/物品注入；也能直接执行填充配方。
- **清空**：**对着空气**（准心没指到任何方块）潜行 + 右键 → 把枪里的流体直接倒掉，
  准心上方给一行提示。对着方块潜行右键仍按原行为走（放液体源 / 慢速抽液），不会被抢。
  由 `[tools.infusion_gun] clear_on_sneak`（默认开）控制。
- **配方来源**：L3（`tool: infusion_gun`，`FillingRecipe` 家族，**必须声明至少一个流体输入**，否则加载期报错）→ L1 序列组装 / `create:filling` → L2 过滤。
- **放置/抽取有保护检查**：放流体前走 `player.mayInteract` 与 `ForgeEventFactory.fireFluidPlaceBlockEvent`（被保护插件取消则放弃），抽流体只查 `mayInteract`。
- **禁用连带**：`infusion_gun` 表作用于灌注枪的填充路径（L1 与 L3 都算）；枪本身的"抽/注流体"是方块交互，不走配方，无法用 L2 禁用。
- **配置**：`infusion_gun.capacity`（容量 100–8000 mB，默认 1000）、
  `infusion_gun.clear_on_sneak`（空气潜行右键清空，默认开）；充液时长沿用填充配方自身的 `processingTime`。

---

## 指杆 Pointer

- **操作**：右键方块执行部署加工（被加工物在方块上/置物台/传送带上）；潜行右键高亮方块。
- **配方来源**：L3（`tool: pointer`，`ItemApplicationRecipe` 家族，2 槽位匹配）→ L1 `create:deploying` + `create:item_application` → L2 过滤。
- **禁用连带**：`pointer` 表作用于指杆的 L1 与 L3 候选。`SequencedAssemblyRecipe` 动态配方没有稳定 id，禁不掉。
- **批量**：可附 **批量加工**。一次点击最多处理 2ⁿ 份（1→2、2→4、3→8），每份独立结算；消耗型手持物按副手实际数量封顶，保留型手持物（模具/催化剂一类）不受数量限制。整批零命中时不动料、不扣耐久。
- **配置**：无专属时间参数。

---

## 手锯 Hand Saw

- **操作**：副手放原料 → 主手长按右键连续切削（起手 `windup_ticks` 默认 10，之后每 `cut_ticks` 默认 20 一次）；潜行左键整树砍伐（`enable_tree_felling`）；右键可剥皮/刮铜等（沿原版斧行为）。
- **配方来源（三段，注意短路）**：
  1. **L3**（`tool: hand_saw`）—— **命中就直接返回，不再看 L1**；
  2. L1：序列组装优先，否则 `create:cutting`（跳过 `shouldIgnoreInAutomation` 的配方）→ L2 过滤表 `hand_saw`；
  3. 以上都没有 → 切石回退：`minecraft:stonecutting` + `create_hand_made:stonecutting_recipe`，走独立的 L2 表 `hand_saw_stonecutting`。
- **列表顺序稳定**：结果按配方 id 排序（动态配方排最后），保证客户端/服务端选中同一条。
- **禁用连带**：
  - `hand_saw` 与 `hand_saw_stonecutting` 是两张表：禁切削不会影响切石回退；L3 切削按 `hand_saw` 表过滤。
  - 切石整条路径受 Create 的 `recipes.allowStonecuttingOnSaw` 门控（关闭时 L1 与 L3 切石都不出现）。
- **整树砍伐**：以玩家为上下文破坏方块（走 `BlockEvent.BreakEvent` 与玩家工具算掉落），每次砍伐只扣 1 点耐久。
- **配置**：`hand_saw.enable_tree_felling`(true) / `windup_ticks`(10) / `cut_ticks`(20)。

---

## 风箱 Bellows

- **操作**：主手风箱长按右键（蓄力 `bellows.charge_ticks` 默认 10），副手放"介质"决定鼓风类型；也可对置物台/传送带上的物品、或对实体吹。
- **没有 L1**：它不走 `applyFilter`，候选是
  1. L3 `create_hand_made:bellows_recipe`（按 `fan_type` + `matches` 匹配，L3 命中的产出优先）；
  2. 未命中则回落 Create 原生 `FanProcessingType`（`create:blasting` / `smoking` / `splashing` / `haunting`，含第三方注册的类型）。
- **介质来源**（`data/<ns>/bellows_media/*.json` + 自动发现 + 内置规则）：物品/标签 → 鼓风类型；服务器配置 `bellows.bellows_type_overrides` 可逐行覆盖。
- **禁用手段**：没有 L2。想删掉某条 L3 风箱配方，直接删/改那个数据包文件；想禁掉某个介质，用配置覆盖或数据包。
- **配置**：`bellows.charge_ticks`(10) / `bellows.bellows_type_overrides`（每行 `物品或标签=类型id`） / `bellows.push_strength`(5) / `bellows.blast_ignite_seconds`(6) / `bellows.smoke_ignite_seconds`(2) / `bellows.haunting_seconds`(3) / `bellows.process_full_stack`(false)。
- **批量**：可附 **批量加工**。一口最多吹 2ⁿ 份（1→2、2→4、3→8），每份独立结算；`bellows.process_full_stack` 为 true 时无视附魔、整组/整堆一口吹完。已被同一种风加工过的产物会带「已加工」标记，不会再被同一鼓风烧一次。
- **耐久**：只有真吹到东西（加工了物品，或吹到实体且介质对实体有实际效果）才扣。

---

## 合成手套 Crafting Glove

- **操作**：把原料按配方摆在**水平相连的置物台**上，对着其中任意一块**长按右键**蓄力（`crafting_glove.charge_ticks`，默认 16 tick）→ 松手；射线命中的那个方块就是网格锚点（连通上限见下）。
- **配方来源**：候选 = 原版 `minecraft:crafting` → `create:mechanical_crafting` → L3 `create_hand_made:crafting_glove_recipe`，经 L2 过滤表 `crafting_glove`；按**宽×高面积降序**取第一条命中的（不做小配方退化）。**不做** `shouldIgnoreInAutomation` 过滤，**不做**烟花原料限制。
- **摆法**：同 Y、四向 BFS 连通（**空置物台也算连通**、**斜角不连通**）；**每个置物台只算一件**（那一摞归成 1 个配方格，混堆时杂物直接让配方失效）；`facing = player.getDirection()` 决定网格的 +x / -y，所以**同一个摆法站在不同方向看会得到不同网格**。
- **连通上限**：`tools.crafting_glove.max_depots`（**默认 256**，范围 1..4096）。撞上限时**只取已经连到的那一片**继续查配方（BFS 层序前 N 个），超出的不参与匹配也不扣料；查不到配方时给一行 actionbar 提示（`message.create_hand_made.crafting_glove.depot_limit`）。
- **得失**：成功 → 产物直接进背包（背包满了掉脚下）+ 拾取音（`ITEM_PICKUP`）、每个非空格扣 1 个、每格播 PRESS 粒子、**只扣 1 点耐久**；失败 → 什么都不扣、不扣耐久，只一声低音皮革声。音效：成功 = `ARMOR_EQUIP_LEATHER`（pitch 1.3）+ `CRAFTER_CRAFT`（pitch 1.15）叠放。
- **批量**：可附 **批量加工**。1 / 2 / 3 级 = 2 / 4 / 8 轮，每轮重新收集网格、重新匹配。
- **JEI / EMI**：两个页「手动合成」（`mode: manual`）/「无动力合成」（`mode: motorless`）；**「手动合成」页照抄 Create「自动合成」页的过滤**（只列 shaped + 单原料 shapeless），页上看不到的多槽无序配方**游戏里仍能做**。EMI 侧只有简化的两页。
- **禁用连带**：`crafting_glove` 表作用于手套的全部候选（L1 原版 crafting / `create:mechanical_crafting` + L3）；`disable.l3_recipes` 关掉后 L3 不参与收集（L1 仍可用）。
- **配置**：`crafting_glove.charge_ticks`(16) / `crafting_glove.max_depots`(256)。
- **不改 Create 的置物台**：只读 `getHeldItem()` / 写 `setHeldItem()`（写完 `notifyUpdate()`）。

---

## 快速对照表

| 工具 | L1 | L2 表 | L3 `tool` | 匹配顺序 | 主要配置 |
|---|---|---|---|---|---|
| 冲压锤 · 置物台 | `create:pressing` | `press_hammer_depot` | `press_hammer_depot` | L3 → L1 | `press_hammer.charge_ticks` / `charge_window_ticks` / `crit_damage_percent` |
| 冲压锤 · 工作盆 | `create:compacting` + 压缩合成 | `press_hammer_basin` | `press_hammer_basin` | L3 → L1 | 同上 |
| 研钵 | `create:milling` | `mortar` | `mortar` | L3 → L1 | `mortar.*` |
| 碾钵 | `create:crushing` + `milling` | `crusher_mortar` | `crusher_mortar` / `mortar` | L3 → CRUSHING → MILLING | `crusher_mortar.*` |
| 搅拌杖 | `create:mixing` + 无序合成 | `stirring_staff` | `stirring_staff` | L3 → L1 | `stirring_staff.*` |
| 灌注枪 | `create:filling` | `infusion_gun` | `infusion_gun`（必须带流体输入） | L3 → L1 | `infusion_gun.capacity` / `clear_on_sneak` |
| 指杆 | `deploying` + `item_application` | `pointer` | `pointer` | L3 → L1 | — |
| 手锯 · 切削 | `create:cutting` | `hand_saw` | `hand_saw` | **L3（短路）→ L1** | `hand_saw.*` |
| 手锯 · 切石 | `minecraft:stonecutting` + `stonecutting_recipe` | `hand_saw_stonecutting` | — | 切削全空时回退 | `hand_saw.enable_tree_felling` |
| 风箱 | 无 | 无 | `bellows_recipe`（`fan_type`） | L3 → Create 鼓风类型 | `bellows.*` |
| 合成手套 | `minecraft:crafting` + `create:mechanical_crafting` | `crafting_glove` | `crafting_glove_recipe` | 面积降序（原版 crafting → mechanical_crafting → L3） | `crafting_glove.charge_ticks` / `max_depots` |

## 序列组装（手搓流水线）

`create_hand_made:hand_sequenced_assembly` 让多件工具接力加工同一个人物品：把过渡物品放到介质上，
用当前步骤对应的工具操作，它会带着进度前进，走完 `loops` 圈后从结果池抽产物。

| 步骤归属 | 怎么推进 |
|---|---|
| 冲压锤 · 置物台 | 过渡物品放置物台 / 传送带，蓄力砸 |
| 指杆 | 过渡物品放置物台 / 传送带，手持试剂右键 |
| 灌注枪 | 过渡物品放置物台 / 传送带，枪内有对应流体 |
| 手锯 | 过渡物品拿在副手，主手手锯切削 |
| 研钵 / 碾钵 | 过渡物品拿在副手，主手研磨/碾磨 |

过渡物品的物品提示里会显示进度（第 N / M 步）和「下一步要做什么」——形如 `指杆 · 燧石`。

## 批量加工附魔的来源开关

`serverconfig/create_hand_made-server.toml` 的 `[create_hand_made.batch_crafting]`（默认全 `true`，服务端权威并同步客户端）：

| 键 | 控制什么 |
|---|---|
| `enchanting_table` | 附魔台与随机附魔战利品（`Enchantment#isDiscoverable`） |
| `chest_loot` | 宝箱战利品（战利品修饰器 `create_hand_made:batch_crafting_book` 入口早退） |
| `villager_trades` | 图书管理员随机交易（`Enchantment#isTradeable`）与固定批量附魔书交易 |

1.20.1 没有附魔数据标签；三个开关都是每次调用时读配置，改完 `/reload` 或配置重载即生效（已生成的村民交易不回溯）。
