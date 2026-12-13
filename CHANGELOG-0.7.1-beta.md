# Create: Hand Made 0.7.1-beta

> 手搓配方现在能写成 KubeJS 语法糖、能带概率产物；手搓流水线里可以把风箱当作一步；
> 配置界面换成了 Create 风格（全中文、可编辑触媒覆盖列表，也能一键切回原版），
> 并且删掉了项目里最后一个 Mixin。
> KubeJS sugar and probabilistic outputs, bellows steps inside the handcrafted pipeline,
> a Create-style localized config screen (switchable back to the vanilla one), and the
> last Mixin is gone.

游戏行为没有破坏性改动：旧存档、旧配方、旧工具都不用处理。
No breaking gameplay changes: existing saves, recipes and tools keep working as-is.

---

## 中文

### 新增 · KubeJS 语法糖（`event.recipes.create_hand_made.*`）

- 8 个**工具专属入口**：`press_hammer_basin` / `press_hammer_depot` / `stirring_staff` / `mortar` /
  `crusher_mortar` / `hand_saw` / `infusion_gun` / `pointer`。位置参数是 `(results, ingredients)`，
  `tool` 字段由 schema 自动写入；`.heated()` / `.superheated()` / `.processingTime(n)` 照常可用。
- 实现方式是 KubeJS 的「虚拟配方类型」（`RecipeSchema.typeOverride` 指向 `create_hand_made:tool_recipe`），
  所以产出物仍是一条普通 `tool_recipe` —— 配方池、JEI、序列引用的逻辑一行都没改。

### 新增 · 带概率的产物（`CreateItem.of`）

- `results` 现在可以写 `CreateItem.of(item, chance)`，也可以写 `{ id: 'minecraft:gold_nugget', chance: 0.25 }`。
- 为此新增 recipe component `create_hand_made:processing_output`（codec 直接复用 Create 的
  `ProcessingOutput.CODEC_NEW`），并覆盖 `tool_recipe` / `bellows_recipe` 的 schema 把它挂到 `results` 上。
- `event.replaceOutput(...)` 之类的批量替换会**保留原概率**，不会把 `chance` 悄悄变成 1.0。
- 约束：`chance` 必须大于 0（缺省 1.0）；`count` 与 `chance` 正交，`'3x'` 是每一个各掷一次。

### 变更 · KubeJS Create 是可选前置

- 上述能力只在检测到 **KubeJS Create**（`kubejs_create`）时注册；没装则跳过 —— 不报错，日志留一行 INFO。
- 没装时 `event.recipes.create_hand_made.tool_recipe(...)` 照旧可用，只是 `results` 表达不了概率
  （与 0.7.0-beta 行为一致），要概率仍可写数据包 JSON。

### 新增 · 手搓流水线支持风箱步骤

- `create_hand_made:hand_sequenced_assembly` 的 `sequence` 里现在可以写
  `create_hand_made:bellows_recipe`（JSON 与普通风箱配方完全一样），与工具步骤可混排。
- 实现方式：抽了无 `tool` 字段的基接口 `HandMadeAssemblyStep`（`IAssemblyRecipe` 的默认实现），
  风箱配方实现它 —— 于是仍然满足 `SequencedRecipe.CODEC` 的「`ProcessingRecipe` + `IAssemblyRecipe`」，
  同时**不影响**机器步骤的既有判定（机器步骤照旧在加载期 WARN）。
- 推进方式：过渡物品放**置物台 / 传送带**，副手持该步骤 `fan_type` 的触媒后长按风箱，一次推进一格；
  介质不消耗，风箱照常扣耐久、出粒子。触媒类型不匹配时不会误推进。
- 步骤优先级：命中当前步骤的触媒类型**短路优先**于配置里的 `bellows_type_overrides` 首选与其它候选 ——
  沙子默认首选 DnD「磨砂」，但某一步要 CMC「扬沙」时也能推进，多模组共用触媒时不会卡住流水线。
- JEI：流水线类别里的风箱步骤画风箱图标 + 按 `fan_type` 查到的触媒槽
  （复用 `BellowsMediaRegistry` 与「风箱 · 第三方兼容」同一口径）；另新增 `BellowsAssemblySubCategory`，
  供作者把风箱步骤塞进原版 `create:sequenced_assembly` 时显示。
- 提示文本统一显示**鼓风类型名**：过渡物品 tooltip、JEI 步骤悬停、`+N` 折叠列表三处一致
  （`风箱鼓风 · 批量冷冻` / `#7 风箱 · 批量扬砂`），类型名走各模组 `recipe.fan_<type>` 语言键；
  没有语言键的类型改用**触媒示例**（`风箱鼓风 · 细雪桶`；多触媒时 `沙子（共 5 种触媒）`），
  绝不甩裸 id（详见 `BellowsFanTypeNames` / `HandMadeBellowsRecipe#displayName`）。
- 流水线 JEI 版式调整：起始原料与产物槽的**中心**压到长箭头的**中线**上，
  步骤图标（工具 / 风箱）移到箭头上方 —— 「原料 ──流水线──▶ 产物」读成一条线。
- 步骤副产物上 JEI：画在箭头**下方**、该步那一列里向下延申（**只画 1 个**，带概率底纹与百分比；
  第 2 个及之后的进该步的悬停提示）。此前步骤副产物完全不显示。它与上方工具图标
  **以相同的中心距分居箭头上下**，圈数徽标相应移到左上角；卡片高度压到 177×106，
  一个 JEI 页面能放下两条流水线。

### 新增 · Create 风格的中文配置界面

- 配置界面从 NeoForge 默认的 `ConfigurationScreen` 换成 **Create（catnip）风格**：齿轮阴影背景、
  搜索框、单值重置、保存/丢弃/全部重置，并保留了「联机 op 可在线改服务端配置」这条 Create 界面才有的路径。
- catnip 的界面本身**只把配置键名转成英文**（不读语言文件），所以这里继承它的列表页、把每个 entry
  换成本地化版本：标签、悬停提示首行都走 `create_hand_made.configuration.*` 语言键
  （两级 fallback：全路径 → 末段，兼容 `enable_tree_felling` / `bellows_type_overrides` 两个历史键）。
- 入口直接落在 `[tools]` 层：我们只有 SERVER 一种配置，不需要 Create 那个「通用 / 服务端」按钮页，
  同时也绕开了 catnip「当前组只有 1 个子组时自动下钻到未本地化页面」的坑。
- 列表类配置（`bellows_type_overrides`）在 Create 界面里**也能改**：行尾多一个编辑按钮，点开逐行编辑器
  （每行一个输入框 + 删除、新增一行、恢复默认、完成/取消；行号与「像不像一条规则」的红字提示）。
  悬停能看到配置注释、当前条数与内容预览。
- 为此新增 `UpdateServerConfigListPayload`：catnip 自带的保存包只能承载标量（List 会抛异常），
  所以列表走我们自己的包，服务端按同一套规则处理（权限 2 + `ValueSpec` 校验 → 写入 → 落盘）。
  单人同进程直接生效；联机时 op 改完立刻落在服务端 `serverconfig/`。
- **两种界面可以切换，选择会被记住**：新增客户端配置 `create_hand_made-client.toml` 的
  `use_create_style`（默认 true）。Create 界面右侧多一颗图标按钮，点一下切回原版界面并记住这个选择；
  想切回来，去原版界面 Client 一节的这个布尔值勾上即可（原版界面有真正的列表编辑器，适合编触媒覆盖列表）。

### 修复

- `zh_cn` / `en_us` 里 `...configuration.section.create.hand.made.**common**.toml` 的键改为
  `...**server**.toml`（实际文件名是 `create_hand_made-server.toml`，否则那个按钮标题一直回退成 "Server Config"）。
- `ServerConfig` 的 `defineListAllowEmpty` 改用 NeoForge 21.1 推荐的 `Supplier` 重载，消除编译期 Deprecated 警告。
- JEI 产物槽的概率提示从 `addTooltipCallback` 换成 `addRichTooltipCallback`，消除 JEI 的 `forRemoval` 警告。

### 变更 · 去掉唯一的 Mixin（搅拌液面动画改用公开 API）

- 删掉 `BasinBlockEntityMixin`（`@Redirect` `lazyTick()` 里那次 `setAreFluidsMoving` 调用）与
  `create_hand_made.mixins.json`，`neoforge.mods.toml` 模板里的 `[[mixins]]` 也去掉 ——
  **本项目从此零 Mixin**。
- 搅拌杖手搓时让工作盆液面继续动起来改成：`client/StirringAnimation` 在 `ClientTickEvent.Post`
  （晚于 level tick、早于本帧渲染）里用公开方法 `areFluidsMoving()` / `setAreFluidsMoving(boolean)`
  对正在搅拌的盆补写一次 `true`；上方有正在运行的机械搅拌器时仍交给 Create 自己管。
- 代价（实测，每 11 tick 一次）：液面转速从恒定 20 变成 17.0↔19.0 的锯齿（振幅约 10%，均值约 18），
  且那一个 tick 的流体粒子会按"静止"分支走一次。换来的好处是不注入字节码、Create 内部改名也不会静默失效。
- 顺带修掉 `ClientStirringState.clear()` 从无调用点的问题（现挂在断开连接时），
  并让 `activePositions()` 对"换存档后 gameTime 回退"的旧标记直接作废。

### 文档

- `docs/RECIPE_API.md`：KubeJS 一节合并重写为「两种入口 + `results` 写法 + 软前置」一段，
  删掉重复的独立小节与过时的"写不了概率"说明；序列组装一节补「风箱步骤」写法与推进说明。
- `docs/TOOL_REFERENCE.md`：配方来源说明补上「风箱也会先查手搓流水线」。
- README（中/英）：依赖表补 KubeJS Create（可选），移除"KubeJS 语法糖"的未来展望条目。

### 已知限制

- 序列组装步骤（`sequence` 里的内联配方）仍然只有 `event.custom`，没有对应语法糖。

---

## English

### Added · KubeJS sugar (`event.recipes.create_hand_made.*`)

- 8 **per-tool entry points**: `press_hammer_basin` / `press_hammer_depot` / `stirring_staff` / `mortar` /
  `crusher_mortar` / `hand_saw` / `infusion_gun` / `pointer`. Positional args are `(results, ingredients)`;
  the `tool` field is filled in by the schema, and `.heated()` / `.superheated()` / `.processingTime(n)` still work.
- Implemented as KubeJS "virtual recipe types" (`RecipeSchema.typeOverride` → `create_hand_made:tool_recipe`),
  so the output is still a plain `tool_recipe` — the recipe pool, JEI and sequenced-assembly code is untouched.

### Added · Probabilistic outputs (`CreateItem.of`)

- `results` now accepts `CreateItem.of(item, chance)` as well as `{ id: 'minecraft:gold_nugget', chance: 0.25 }`.
- Backed by a new recipe component `create_hand_made:processing_output` (codec is Create's own
  `ProcessingOutput.CODEC_NEW`), wired into the `tool_recipe` / `bellows_recipe` schemas.
- Bulk edits such as `event.replaceOutput(...)` **keep the original chance** instead of silently resetting it to 1.0.
- Constraints: `chance` must be > 0 (default 1.0); `count` and `chance` are orthogonal, `'3x'` rolls per item.

### Changed · KubeJS Create is an optional prerequisite

- The above is only registered when **KubeJS Create** (`kubejs_create`) is present; otherwise it is skipped
  (no error, one INFO log line).
- Without it, `event.recipes.create_hand_made.tool_recipe(...)` keeps working exactly as in 0.7.0-beta,
  but `results` cannot express chance — use datapack JSON for that.

### Added · Bellows steps in the handcrafted pipeline

- `create_hand_made:hand_sequenced_assembly` now accepts `create_hand_made:bellows_recipe` steps (same JSON
  as a normal bellows recipe) and they can be mixed freely with tool steps.
- Implemented by extracting a tool-less base interface `HandMadeAssemblyStep` (default impl of
  `IAssemblyRecipe`); the bellows recipe implements it, so it still satisfies `SequencedRecipe.CODEC`
  (`ProcessingRecipe` + `IAssemblyRecipe`) **without** loosening the check that keeps machine steps out
  (they still warn at load time).
- Advancing: put the transitional item on a **depot / belt**, hold the catalyst matching the step's
  `fan_type` in the offhand and hold right-click with the bellows — one blow per step. The medium is not
  consumed; the bellows still takes durability and spawns particles. A wrong catalyst never advances (or
  consumes) anything.
- Step precedence: a catalyst matching the current step **short-circuits** the configured
  `bellows_type_overrides` preference and all other candidates — e.g. sand prefers DnD sanding by default,
  yet a step asking for CMC sand-blow still advances, so shared catalysts cannot stall a line.
- JEI: the pipeline category now draws a bellows icon for such steps plus a catalyst slot resolved from
  `fan_type` (same source as the "Bellows: Third-Party Compat" category); a new
  `BellowsAssemblySubCategory` covers authors putting bellows steps into vanilla `create:sequenced_assembly`.
- Tooltips show the **fan type name** consistently in all three places (transitional item tooltip, JEI step
  hover, `+N` folded list): `Bellows Blast · Bulk Freezing` / `#7 Bellows · Batch Sand Blow`, resolved from the
  usual `recipe.fan_<type>` language keys. Types without such a key fall back to a **catalyst example**
  (`Bellows Blast · Powder Snow Bucket`, or `Sand (5 catalysts)` when there are several) so a raw id is
  never shown unless even that is unavailable (see `BellowsFanTypeNames` / `#displayName`).
- Pipeline JEI layout: the **centres** of the input and output slots now sit on the **centre line** of the
  long arrow, and the step icons (tool / bellows) moved above the arrow, so the page reads as
  "input ──pipeline──▶ output".
- Step byproducts are now shown in JEI: drawn **below the arrow**, in that step's own column and extending
  downwards (**one row only**, with the chance-tinted slot and percentage; any further byproducts are listed in
  the step tooltip). Previously step byproducts were not displayed at all. They are mirrored above by the tool
  icons at the same distance, the loop badge moved to the top-left corner, and the card is now 177×106 so a
  single JEI page holds two pipelines.

### Added · Create-style localized config screen

- The config UI switched from NeoForge's default `ConfigurationScreen` to the **Create (catnip) style** screen:
  cog-shadow background, search box, per-value reset, save/discard/reset-all — and it keeps the Create-only
  ability for an in-game op to edit a SERVER config on a remote server.
- catnip's screen only converts config key names into English (it never reads language files), so this subclasses
  its list screen and rebuilds every entry as a localized one: label and first tooltip line come from the
  `create_hand_made.configuration.*` keys (two-level fallback: full path → last segment, which keeps the legacy
  `enable_tree_felling` / `bellows_type_overrides` keys working).
- The entry point lands directly on the `[tools]` group: we only have a SERVER config, so Create's
  "common/server" button page is pointless here, and skipping it also avoids catnip's "auto-descend into a
  non-localized page when the current group has exactly one subgroup" trap.
- List-valued options (`bellows_type_overrides`) **are editable in the Create screen too**: the row gets an edit
  button that opens a per-row editor (one field per rule, delete row, add row, reset to default, done/cancel;
  row numbers and a red "doesn't look like a rule" hint). Hovering the row shows the config comment, the rule
  count and a preview.
- That needs a new `UpdateServerConfigListPayload`: catnip's own save packet only carries scalars (a List makes it
  throw), so lists travel on our packet and the server applies them under the same rules (permission 2 +
  `ValueSpec` validation -> set -> save). Instant in singleplayer; on a server an op's change lands in
  `serverconfig/` immediately.
- **The two screens are switchable and the choice is remembered**: new client config
  `create_hand_made-client.toml` → `use_create_style` (default true). The Create-style screen gains an icon
  button on its right side that switches back to the vanilla screen and records the choice; to come back,
  tick that boolean in the vanilla screen's Client section (the vanilla screen has a real list editor, which is
  what you want when editing the catalyst override list).

### Fixed

- `zh_cn` / `en_us`: keys `...configuration.section.create.hand.made.**common**.toml` renamed to
  `...**server**.toml` (the file is `create_hand_made-server.toml`; the button title used to fall back to
  "Server Config").
- `ServerConfig`'s `defineListAllowEmpty` now uses the NeoForge 21.1 `Supplier` overload, removing the compile-time
  deprecation warning.
- The JEI output-slot chance note moved from `addTooltipCallback` to `addRichTooltipCallback`, removing JEI's
  `forRemoval` warning.

### Changed · Removed the only Mixin (stirring fluid animation now uses the public API)

- Deleted `BasinBlockEntityMixin` (a `@Redirect` on the `setAreFluidsMoving` call inside `lazyTick()`) and
  `create_hand_made.mixins.json`, plus the `[[mixins]]` entry in the `neoforge.mods.toml` template —
  **the mod now ships zero mixins**.
- The stirring-staff fluid animation is now driven by `client/StirringAnimation`: on `ClientTickEvent.Post`
  (after the level tick, before the frame is rendered) it calls the public
  `areFluidsMoving()` / `setAreFluidsMoving(boolean)` on every basin being stirred; when a running
  mechanical mixer sits above, Create keeps handling it as before.
- Cost (measured, once per 11 ticks): the fluid rotation speed goes from a constant 20 to a 17.0–19.0 sawtooth
  (~10% amplitude, mean ~18), and that one tick's fluid particles take the "static" branch. In exchange there is
  no bytecode injection and no silent breakage if Create renames its internals.
- Also fixed: `ClientStirringState.clear()` had no call site (now hooked to disconnecting), and
  `activePositions()` discards stale marks when `gameTime` goes backwards (switching saves).

### Documentation

- `docs/RECIPE_API.md`: the KubeJS section is merged into one "two entry points + `results` forms + optional
  dependency" block; the sequenced-assembly section documents bellows steps and how to advance them.
- `docs/TOOL_REFERENCE.md`: recipe-source note now mentions that the bellows also queries the handcrafted
  pipeline first.
- READMEs (zh/en): KubeJS Create added to the dependency table (optional); the KubeJS-sugar roadmap item is removed.

### Known limitations

- Sequenced-assembly steps (inline recipes inside `sequence`) still require `event.custom`; no sugar for them.
