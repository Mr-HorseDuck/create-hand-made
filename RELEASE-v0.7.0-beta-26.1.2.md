# Create: Hand Made Fly 0.7.0-beta（26.1.2 / Fabric）

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1

**一个内容版。** 把上游 1.21 线的 `0.7.0` 移植过来：新增只有手搓工具能推进的序列组装
`create_hand_made:hand_sequenced_assembly`、对应的 JEI「手工组装」类别，以及配方文档。

**下载** `create_hand_made-mc26.1.2-0.7.0-beta.jar`

---

## 🔧 手工序列组装（`create_hand_made:hand_sequenced_assembly`）

一个全新的配方类型，专门给手搓工具用的流水线：

- **字段与 `create:sequenced_assembly` 完全一致**（`ingredient` / `transitional_item` / `result` /
  `junks` / `loops` / `sequence`，步骤里照旧用 `$ingredient` / `$result` 占位符），把 `type` 换掉就能迁移；
- **只有 6 个能执行步骤的手搓工具能推进**：`press_hammer_depot` / `hand_saw` / `infusion_gun` /
  `pointer` / `mortar` / `crusher_mortar`；Create 的机器读不到这个类型；
- 步骤只接受 `create_hand_made:tool_recipe`。工作盆家族（`press_hammer_basin` / `stirring_staff` 及自动变体）、
  `hand_saw_stonecutting` 和机器步骤（`create:pressing` 等）在加载期只打 WARN，不会让整包配方加载失败，
  但它们永远不会前进；
- 过渡物品上的进度条、进度 lore、垃圾步骤与 `create:sequenced_assembly` 一致（复用 Create 的展开逻辑）；
- **26.x 的 JSON 形状**：`result` 是单个产物（带独立概率 `chance`，0~1），概率失败时可选 `junks` 列表，
  不是 1.21 的 `results` 列表。

```json
{
  "type": "create_hand_made:hand_sequenced_assembly",
  "ingredient": { "item": "minecraft:iron_ingot" },
  "transitional_item": { "id": "minecraft:paper" },
  "result": { "id": "minecraft:iron_block" },
  "loops": 2,
  "sequence": [
    {
      "type": "create_hand_made:tool_recipe",
      "tool": "press_hammer_depot",
      "ingredients": [ { "item": "minecraft:paper" } ],
      "results": [ { "id": "minecraft:iron_nugget" } ]
    }
  ]
}
```

## ⚙️ 26.x 实现说明

- Create Fly 26.x 的 `SequencedAssemblyRecipe` 是 **final record**，不能像 1.21 那样继承；
  本项目用 `HandMadeSequencedAssemblyRecipe` 包装它并复用它的 `MAP_CODEC` / `STREAM_CODEC`，
  在和解码期把 `sequence` 展开成一条条普通步骤配方（每步独立 id）——等价于 Create 自己
  `create:sequenced_assembly` 的做法；
- 展开出的步骤配方带与 Create 相同的进度组件、lore 和垃圾组件，所以现有的手搓工具查询路径
  （`HandMadeRecipePool`）直接就能推进它们；
- 配方池把步骤排在同输入的普通配方**前面**，并把生成 id（`create:sequenced_assembly_…`）从 L2 过滤
  （`disabled` / `disabled_by_mod`）中豁免 —— 流水线步骤无法被逐条禁用；
- 26.1 / 26.2 的 Create Fly 通过 `SequencedAssemblyRecipe.GENERATE_RECIPES` 识别生成步骤；
  26.3 删掉了这张表，改由 `RecipeLoader` 注册，因此 26.3 线按 id 前缀识别（见 26.3 说明）。

## 🎨 JEI：新类别「手工组装」

- 独立类别，UID `create_hand_made:hand_sequenced_assembly`，面板 **177×92**；
- 布局照抄上游 1.21 的 `HandSequencedAssemblyCategory`，按 26.x 的字段改成「单产物槽 + 可选垃圾槽」：
  起始原料槽、步骤块（工具槽 + 上方的附加物 / 流体槽）、长箭头、产物槽、垃圾槽；
- **步骤块按步数整体居中**，最多画 **6 步**，更多的在右上角显示 `+N`，悬停可看被折叠步骤的工具与
  附加物 / 流体；
- `loops > 1` 时箭头下方画 `↻ xN`；产物 `chance < 1` 时旁边画垃圾槽并给出概率提示；
- 类别图标为精密构件 + 黄铜手，配方的催化剂是 6 件可做步骤的手工具；
- 注册类别数 14 → **15**，按 17 个类型 UID 的路线继续与上游保持一致。

## 📚 文档与元数据

- `docs/RECIPE_API.md` 新增「纯手搓序列组装」章节（字段、约束、与 Create 序列组装的对比、JEI 说明）；
- README 更新：JEI 类别 / 类型数量（17 个类型里注册 15 个）、目录结构、验证状态；
- 语言文件新增 5 个键（`jei.create_hand_made.hand_sequenced_assembly`、`create_hand_made.recipe.assembly.chance / more_steps / some_fluid / unknown_tool`），en / zh 同构；
- `mod_version` 升为 `0.7.0-beta`；依赖与 mixin 未改动，从 `0.6.3-beta` 升级可直接覆盖。

## ✅ 验证状态

- `gradlew build` 通过（Gradle 9.8.2 + Loom 1.19.4 + JDK 25），产物 **611,815 B**，**189 个条目**（不含目录）；
- 静态/字节码核对：`HandSequencedAssemblyCategory` / `HandMadeAssembly` / `HandMadeSequencedAssemblyRecipe` 已在 jar 内；
  `mezz/*` 与 `com/zurrtum/*` 未被打进产物；en / zh 语言文件含新增 5 键；
- **尚未做**：进游戏目视 JEI 的「手工组装」类别（步骤居中、`+N` 折叠提示、圈数图标）、手工具推进
  `hand_sequenced_assembly` 实操、L2 豁免行为。如遇到问题请附 `logs/latest.log` + 模组列表。

## 📦 安装

1. Minecraft 26.1.2 + Fabric Loader 0.20.1 + Fabric API 0.155.3+26.1.2；
2. **Create Fly 26.1.2-6.0.9-4**（mod id 仍是 `create`）；
3. 把 `create_hand_made-mc26.1.2-0.7.0-beta.jar` 放进 `mods/`；
4. 想要配方查询再装 JEI 29.47.0.111，想要配置界面再装 Mod Menu 18.1.0-beta.1 —— 两个都是可选。

从 `0.6.3-beta` 升上来可以直接覆盖，存档和已有数据包无需处理；只有要使用新类型时才需要新增
`create_hand_made:hand_sequenced_assembly` 配方。

---

# English

**Environment** Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
**Optional** JEI 29.47.0.111 · Mod Menu 18.1.0-beta.1

A content release: the upstream 1.21 `0.7.0` range is ported over, adding
`create_hand_made:hand_sequenced_assembly` (a sequenced assembly that only the hand tools can
advance), its own JEI category, and recipe documentation.

**Handmade sequenced assembly (`create_hand_made:hand_sequenced_assembly`)** — a new recipe type
with exactly the same fields as `create:sequenced_assembly` (`ingredient`, `transitional_item`,
`result`, `junks`, `loops`, `sequence`, with `$ingredient` / `$result` placeholders), so switching
`type` is enough to migrate. Only the six tools that can run steps advance it
(`press_hammer_depot`, `hand_saw`, `infusion_gun`, `pointer`, `mortar`, `crusher_mortar`); Create's
machines cannot read the type. Steps accept only `create_hand_made:tool_recipe`; basin-family tools
(`press_hammer_basin`, `stirring_staff` and their automatic variants), `hand_saw_stonecutting` and
machine steps (`create:pressing` etc.) log a WARN at load time but never advance. The transitional
item shares Create's progress bar, progress lore and junk handling. Note the 26.x JSON shape: a
single `result` with an independent `chance` (0–1) and an optional `junks` list — not 1.21's
`results` list.

**26.x implementation notes** — Create Fly 26.x's `SequencedAssemblyRecipe` is a final record and
cannot be subclassed, so `HandMadeSequencedAssemblyRecipe` wraps it and reuses its
`MAP_CODEC` / `STREAM_CODEC`, expanding the sequence into ordinary per-step recipes at decode time
(one independent id per step), mirroring how Create itself handles `create:sequenced_assembly`.
The generated steps carry Create's progress components, lore and junk components, so the existing
hand-tool lookup path (`HandMadeRecipePool`) advances them. The pool puts expanded steps ahead of
normal recipes for the same input and exempts their generated ids (`create:sequenced_assembly_…`)
from L2 filtering (`disabled` / `disabled_by_mod`), so steps cannot be disabled individually. On
26.1 / 26.2 these ids are recognised through `SequencedAssemblyRecipe.GENERATE_RECIPES`; 26.3
removed that map in favour of `RecipeLoader`, so the 26.3 line reads the id prefix instead.

**JEI: "Handcrafted Assembly"** — a standalone category (`create_hand_made:hand_sequenced_assembly`,
177×92) following upstream's 1.21 layout, adapted to 26.x's single result + optional junk slot:
input slot, centred step block (tool slot plus extra ingredient / fluid above), long arrow, result
slot and junk slot. At most 6 steps are drawn; further steps collapse into a `+N` in the top-right
corner whose hover lists the folded steps with their tool and ingredient / fluid. `loops > 1`
draws `↻ xN` under the arrow, and `chance < 1` shows the junk slot with a probability tooltip.
The category icon is a precision mechanism plus a brass hand, and its catalysts are the six step
tools. Registered categories go from 14 to 15 of the 17 recipe type UIDs.

**Docs & metadata** — new "pure handmade sequenced assembly" chapter in `docs/RECIPE_API.md`;
README counts updated (15 of 17 JEI types); five new lang keys shared by en and zh; `mod_version`
is now `0.7.0-beta`. Dependencies and mixins are unchanged; upgrade from `0.6.3-beta` by dropping
the new jar in place.

**Verified** — build passes (Gradle 9.8.2 + Loom 1.19.4 + JDK 25), jar 611,815 B with 189 entries
(excluding directories). Bytecode / static checks: the three new classes are in the jar, no
`mezz/*` or `com/zurrtum/*` entries are bundled, and both lang files carry the five new keys.
Still pending: in-game visual verification of the JEI category, actually advancing a
`hand_sequenced_assembly` with the hand tools, and the L2 exemption behaviour.
