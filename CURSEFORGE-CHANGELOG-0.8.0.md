## 0.8.0-beta

一个内容版：新增「批量加工」附魔与整套帕秋莉手册，并修掉一批指杆 / 风箱的老问题。
没有破坏性改动：旧存档、旧配方、旧工具都不用处理。

**环境** Minecraft 1.21.1 · NeoForge 21.1.250 · Create 6.0.10
**可选** JEI · KubeJS · Patchouli（手册需要）

---

### 中文

**新增**

- **批量加工附魔**（1~3 级）：一次操作连做 2 / 4 / 8 份，8 个工具全部支持。
  耐久只扣 1 点、只做副手同一摞、每份单独掷概率。创造物品栏附带 1~3 级附魔书。
- **三条获取路**：
  - **手抄书**：一级 = 书 →（灌注 100 mB 水 → 冲压）×3；二级 = 一级书 →（缠魂 → 冲压）×3；
    三级 = 二级书 →（指杆施加青金石 → 冲压）×3；不能越级。
  - **附魔台**：可以正常刷出（`weight: 6`，不稀有）。
  - **图书管理员**：村民会出售。
- **帕秋莉手册**：4 分类 / 15 条目，中英双语。冲压锤砸书 90% 得到，另有首登赠送（默认关闭）与 `/chm book` 补发。
- **JEI 工具动画**：冲压锤绕握把抡、搅拌杖探入工作盆、研钵与研杵分体捣。

**修复**

- 指杆：副手不是配方要求的物品时不再消耗（含手搓流水线步骤）；返还水桶等容器残留；
  副手方块不再被顺带放置；JEI 类别不再因"无工具配方"抛异常。
- 风箱：产物打上「已加工」标记，玻璃不再被下一口烧毁；置物台 / 传送带也支持批量。
- 灌注枪：对着空气潜行右键销毁枪内液体（工具损坏音 + 流体粒子），`clear_on_sneak` 可关。
- 附魔：修正 `supported_items` 标签 id，铁砧与 JEI 现在能识别。

**内部**

- 手册版本号跟随构建展开；新增 `/chm book` 命令。

---

### English

**Added**

- **Batch Crafting enchantment (levels 1-3)**: one action processes 2 / 4 / 8 items on all eight hand tools.
  Only 1 durability, same offhand stack only, every item rolls on its own. Books for all three levels ship in the
  creative tab.
- **Three ways to get it**: copy the book through a hand sequenced assembly (book + 100 mB water + press, three rounds
  per tier); the enchanting table can roll it (`weight: 6`); librarians sell it.
- **Patchouli handbook**: 4 categories / 15 entries, Chinese and English; 90% from pressing a book, plus an optional
  first-join gift and `/chm book`.
- **JEI tool animations**: the hammer swings from its grip, the staff dips into the basin, mortar and pestle are drawn
  separately.

**Fixed**

- Pointer: no longer consumes an offhand item the recipe did not ask for (sequenced assembly steps included);
  returns buckets and other container remainders; no longer places the offhand block; JEI category no longer throws.
- Bellows: outputs are marked as processed, so freshly made glass is not destroyed; depots and belts support batching.
- Infusion Gun: sneak + right-click at nothing destroys the fluid inside (break sound + particles), toggleable.
- Enchantment: fixed the `supported_items` tag id so anvils and JEI recognise it.

**Internal**

- The handbook version now follows the build; new `/chm book` command.
