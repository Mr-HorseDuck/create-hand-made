# Create: Hand Made 0.8.0-beta（1.21.1 / NeoForge）

> 一个内容版：新增「批量加工」附魔与整套帕秋莉手册，并修掉一批指杆 / 风箱的老问题。
> 没有破坏性改动：旧存档、旧配方、旧工具都不用处理。

---

## 中文

### 新增

- **批量加工附魔**（`create_hand_made:batch_crafting`，数据驱动、1~3 级）：附在手搓工具上，一次操作连做 2 / 4 / 8 份。
  8 个工具全部支持。三条不变式：**耐久只扣 1 点**、**只作用于副手同一摞**、**每份单独掷概率**。
  创造模式物品栏附带 1~3 级附魔书。
- **三条获取路**：
  - **手抄书**（手搓流水线）：一级 = 书 →（灌注枪注 100 mB 水 → 冲压）×3；二级 = 一级书 →（缠魂 → 冲压）×3；
    三级 = 二级书 →（指杆施加青金石 → 冲压）×3。二级/三级用 `neoforge:components` 原料，只认对应等级的批量加工书，不能越级。
  - **附魔台**：进入 `#minecraft:non_treasure`，可以正常刷出（`weight: 6`，不稀有）。
  - **图书管理员**：同上，`#minecraft:tradeable` 传递生效，村民会出售。
- **帕秋莉手册**（可选依赖）：4 分类 / 15 条目，中英双语。冲压锤砸书按 90% 概率得到，另有首次进服赠送
  （`guidebook.give_on_first_join`，默认关闭，给整合包作者选择）与 `/chm book` 手动补发。
- **JEI 工具图标动画**：不再是平铺贴图 —— 冲压锤绕握把抡、搅拌杖探进工作盆绕圈、研钵与研杵分体捣、
  风箱 / 灌注枪 / 指杆保持轻浮。工作盆场景按盆的倾角变换，燃烧室正确压在盆后面。

### 修复

- **指杆**
  - 副手物品不是配方要求的那件时**不再被消耗**（手搓序列组装的指杆步骤同样校验）；
  - 应用配方**返还容器残留**：水桶 / 熔岩桶不再凭空消失；
  - 副手的方块物品不再被原版顺带放置（涂蜡时不会再掉出一块蜜脾块）；
  - JEI 类别遇到"没有工具字段"的应用配方时不再抛异常。
- **风箱**
  - 产物打上「已被该鼓风类型加工」标记：沙子烧成的玻璃不会再被下一口当成可烧物销毁；
  - 置物台与传送带上的物品现在同样支持批量加工（此前只有掉落物支持）。
- **灌注枪**：对着空气潜行右键可销毁枪内液体（工具损坏音 + 流体粒子），配置项 `tools.infusion_gun.clear_on_sneak` 可关。
- **附魔**：修正 `supported_items` 引用的标签 id，铁砧与 JEI 现在能正常识别。

### 内部

- 手册 `book.json` 的 `${mod_version}` 改由 `processResources` 展开，书里版本号自动跟随构建。
- 新增 `/chm book` 命令（补发手册，权限等级 2）。
- 文档：`docs/TOOL_REFERENCE.md` 明确「指杆不支持砂纸抛光」为有意设计。

---

## English

### Added

- **Batch Crafting enchantment** (`create_hand_made:batch_crafting`, data-driven, levels 1-3): one action processes
  2 / 4 / 8 items. All eight hand tools support it. Three invariants: **only 1 durability**, **same offhand stack only**,
  **every item rolls on its own**. The creative tab ships books for levels 1 to 3.
- **Three ways to obtain it**:
  - **Copy the book** (hand sequenced assembly): level 1 = book -> (Infusion Gun 100 mB water -> press) x3;
    level 2 = level 1 book -> (haunting -> press) x3; level 3 = level 2 book -> (Pointer + lapis -> press) x3.
    Levels 2 and 3 use `neoforge:components` ingredients, so only the matching book is accepted.
  - **Enchanting table**: added to `#minecraft:non_treasure` (`weight: 6`), so it can be rolled normally.
  - **Librarians**: the same tag feeds `#minecraft:tradeable`, so villagers sell it too.
- **Patchouli handbook** (optional dependency): 4 categories / 15 entries, Chinese and English. Obtainable by pressing a
  book (90%), by the first-join gift (`guidebook.give_on_first_join`, off by default) or with `/chm book`.
- **JEI tool animations**: the press hammer swings from its grip, the stirring staff dips into the basin, the mortar and
  pestle are drawn separately; bellows / gun / pointer keep their float.

### Fixed

- **Pointer**: no longer consumes an offhand item that the recipe does not ask for (including hand sequenced assembly
  steps); returns container remainders (buckets); no longer lets the offhand block item be placed; JEI category no longer
  throws on recipes without a tool.
- **Bellows**: outputs are marked as processed by that fan type, so freshly made glass is not destroyed by the next puff;
  depots and belts now support batch processing too.
- **Infusion Gun**: sneak + right-click at nothing destroys the fluid inside (break sound + fluid particles),
  toggleable via `tools.infusion_gun.clear_on_sneak`.
- **Enchantment**: fixed the `supported_items` tag id, so anvils and JEI recognise it.

### Internal

- `book.json`'s `${mod_version}` is now expanded by `processResources`.
- New `/chm book` command (permission level 2).
- `docs/TOOL_REFERENCE.md` records that pointer sandpaper polishing is intentionally unsupported.
