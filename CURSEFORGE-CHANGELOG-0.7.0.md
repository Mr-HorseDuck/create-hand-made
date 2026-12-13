## 0.7.0-beta

手搓也能组成流水线：新增「手工组装」（机器读不到、只有手搓工具能推进的序列组装），
L3 独占配方也能塞进原版 `create:sequenced_assembly`。玩法无破坏性改动。

### 中文

**新增**
- **手工组装**（`create_hand_made:hand_sequenced_assembly`）：字段与 `create:sequenced_assembly` 完全一致，
  步骤写 `create_hand_made:tool_recipe`；**原版机器完全读不到**，只有对应手搓工具能推进。
- L3 独占配方实现 Create 的 `IAssemblyRecipe`，可在原版序列组装里当一步用。
- JEI 独立类别「手工组装」：步骤居中、超过 6 步显示 `+N`、概率产物显示归一化百分比、圈数显示循环图标 + `xN`。
- 过渡物品 tooltip 会指出下一步要准备的附加物 / 流体（如 `指杆 · 燧石`、`灌注枪 · 250 mB 水`）。

**改进**
- 写错时加载期会明确告警：机器步骤、工作盆步骤、`results[0]` 不是过渡物品、空 `sequence`/`results`、
  `loops < 1`、空 `transitional_item`。

**已知限制**
- 工作盆步骤不支持（Create 原版同样不支持）；工作盆配方本身（含 `heat_requirement` 加热校验）正常可用。
- KubeJS 只支持 `event.custom`，暂不提供 `event.recipes` schema。
- L2 过滤管不到流水线步骤（内联配方没有独立 id）。

---

### English

Hand tools can now form production lines: a new handcrafted sequenced assembly that Create's machines
cannot see, plus L3 recipes can be used as steps inside vanilla sequenced assembly.

**Added**
- **Handcrafted Assembly** (`create_hand_made:hand_sequenced_assembly`): fields identical to
  `create:sequenced_assembly`; steps are `create_hand_made:tool_recipe`; **Create machines cannot read it**,
  only the matching hand tool can advance the line.
- L3 recipes implement Create's `IAssemblyRecipe`, so they can be steps in vanilla sequenced assembly.
- Dedicated JEI category "Handcrafted Assembly": centered step row, `+N` beyond 6 steps, normalized chance
  percentages, and Create's sequence-repeat icon + `xN` for loops.
- Transitional item tooltips state what the next step needs (e.g. `Pointer · Flint`, `Infusion Gun · 250 mB Water`).

**Improved**
- Clear load-time warnings for common mistakes: machine/basin steps, `results[0]` that is not the
  transitional item, empty `sequence`/`results`, `loops < 1`, empty `transitional_item`.

**Known limitations**
- Basin steps are not supported (Create does not support them either); basin recipes themselves
  (including `heat_requirement`) work fine in normal hand crafting.
- KubeJS supports `event.custom` only; no `event.recipes` schema yet.
- L2 filters cannot reach line steps (inline recipes have no id).
