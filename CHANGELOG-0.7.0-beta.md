# Create: Hand Made 0.7.0-beta

> 手搓也能组成流水线：新增「手工组装」——一条**机器读不到、只有手搓工具能推进**的序列组装，
> 并且原有的 L3 独占配方现在也能塞进原版 `create:sequenced_assembly` 里当一步。
> Hand tools can now form production lines: a new **handcrafted sequenced assembly** that Create's
> machines cannot even see, plus L3 recipes can be used as steps inside vanilla sequenced assembly.

玩法本身没有破坏性改动：所有旧配方、旧存档、旧工具都不需要处理。
No breaking gameplay changes: existing recipes, saves and tools keep working as-is.

---

## 中文

### 新增 · 手工组装（`create_hand_made:hand_sequenced_assembly`）

- 独立配方类型，字段与 `create:sequenced_assembly` **完全一致**
  （`ingredient` / `transitional_item` / `sequence` / `results` / `loops`），把 `type` 改掉即可迁移。
- **原版机器完全读不到**：Create 的部署器 / 压床 / 机械锯 / 注液器只查 `create:sequenced_assembly`，
  因此这条流水线只有本模组的手搓工具能一步步推进。
- 步骤写 `create_hand_made:tool_recipe`（本模组的 L3 独占配方），6 个家族都可用：
  冲压（置物台/传送带）、切削（副手）、注液、应用（置物台/传送带）、碾磨（副手）。
- 进度复用 Create 的 `SEQUENCED_ASSEMBLY` 数据组件，所以物品 tooltip 会照常显示「第 N / M 步」
  和下一步要做什么（例如 `指杆 · 燧石`、`灌注枪 · 250 mB 水`）。
- 加载期会明确告警这些写错的情况：机器步骤、工作盆家族步骤、`results[0]` 不是过渡物品、
  空 `sequence` / 空 `results` / `loops < 1`、空的 `transitional_item`。

### 新增 · L3 配方可以进原版序列组装

- 6 个 L3 家族类实现了 Create 的 `IAssemblyRecipe`，修掉「`... is not supported in Sequenced Assembly`」。
- 6 个手搓工具会按 **手搓专属类型 → 原版序列组装里的 L3 步骤 → 普通配方池** 的顺序查询。
- 机器依然执行不了 L3 步骤（type 与配方类两道判定都不匹配）——这是 L3「独占」的既有设计。

### 新增 · JEI

- 独立类别 **「手工组装」**：起始原料 → 每步的工具图标（带附加物/流体）→ 产物。
- 步骤块按步数**居中**；超过 6 步在右上角显示 `+N`，悬停可看被折叠的步骤。
- 带概率的产物用 Create 的概率槽底纹 + 归一化百分比 tooltip（序列组装是**权重池**，不是独立概率）。
- 圈数 > 1 时显示 Create 的序列循环图标 + `xN`（箭头下方居中）。

### 文档

- `docs/RECIPE_API.md` 新增「纯手搓序列组装」一节 + 概率语义说明 + JEI 约定，并整体精简。
- `docs/TOOL_REFERENCE.md` 记录工具侧查询顺序与实现要点。
- README（中英）新增「手工组装」介绍，并补全面向整合包作者的 L3 容器型说明与路线图。

### 已知限制

- **工作盆步骤不支持**：`press_hammer_basin` / `stirring_staff` 没有执行器（Create 原版同样不支持
  工作盆步骤），写了会在加载期 WARN。工作盆配方本身（含 `heat_requirement` 加热校验）在正常手搓下完全可用。
- **KubeJS 只支持 `event.custom`**，暂不提供 `event.recipes.create_hand_made.*` schema：
  KubeJS 2101 没有能表达「物品或流体混合原料」和「产物概率」的组件，注册 schema 会让带流体的配方被丢弃。
- **L2 过滤管不到流水线步骤**（步骤是内联配方，没有独立 id）。

---

## English

### Added · Handcrafted Assembly (`create_hand_made:hand_sequenced_assembly`)

- A standalone recipe type whose fields are **identical** to `create:sequenced_assembly`
  (`ingredient` / `transitional_item` / `sequence` / `results` / `loops`) — migrating is just a `type` change.
- **Create's machines cannot see it**: deployers, presses, saws and spouts only query
  `create:sequenced_assembly`, so only this mod's hand tools can advance the line.
- Steps are `create_hand_made:tool_recipe` entries (this mod's L3 recipes); all six families work:
  pressing (depot/belt), cutting (offhand), filling, application (depot/belt), crushing/milling (offhand).
- Progress reuses Create's `SEQUENCED_ASSEMBLY` data component, so item tooltips keep showing
  "step N / M" plus what the next step needs (e.g. `Pointer · Flint`, `Infusion Gun · 250 mB Water`).
- Load-time warnings cover the common mistakes: machine steps, basin-family steps, `results[0]` that is
  not the transitional item, empty `sequence` / `results`, `loops < 1`, and an empty `transitional_item`.

### Added · L3 recipes usable in vanilla sequenced assembly

- The six L3 family classes now implement Create's `IAssemblyRecipe`, fixing
  "`... is not supported in Sequenced Assembly`".
- Tools query in this order: **hand-only type → L3 steps inside vanilla sequenced assembly → normal recipe pool**.
- Machines still cannot execute L3 steps (both the type and the recipe-class checks fail) — that is the
  whole point of the exclusive L3 layer.

### Added · JEI

- A dedicated **"Handcrafted Assembly"** category: input → per-step tool icons (with their extra item or
  fluid) → results.
- The step row is **centered**; lines longer than 6 steps show `+N` on the top-right (hover to list the
  folded steps).
- Probabilistic results use Create's chance-slot texture plus a **normalized** percentage tooltip
  (sequenced assembly uses a weighted pool, not independent rolls).
- When `loops > 1`, Create's sequence-repeat icon + `xN` is drawn centered under the arrow.

### Documentation

- `docs/RECIPE_API.md`: new "handcrafted sequenced assembly" section, chance semantics and JEI conventions,
  plus overall trimming.
- `docs/TOOL_REFERENCE.md`: tool-side lookup order and implementation notes.
- READMEs (zh/en): new "Handcrafted Assembly" section, L3 container-form note for pack authors, roadmap.

### Known limitations

- **Basin steps are not supported**: `press_hammer_basin` / `stirring_staff` have no executor (Create does
  not support basin steps in sequenced assembly either) and warn at load time. Basin recipes themselves —
  including `heat_requirement` validation — work fine in normal hand crafting.
- **KubeJS supports `event.custom` only**; no `event.recipes.create_hand_made.*` schema yet, because KubeJS
  2101 has no component for mixed item/fluid ingredients or output chances (registering a schema drops
  recipes that use fluids).
- **L2 filters cannot reach line steps** (steps are inline recipes without their own id).
