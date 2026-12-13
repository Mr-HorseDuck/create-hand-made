## 0.6.2-beta

### 中文

**修复**
- 带液体 / 加工进度的工具（注液枪、研钵）无法被「仓储管理员」打包请求，待打包栏会闪一下消失。
- 外观相同的手锯无法堆叠（切回默认配方后会残留一份组件）。

**改进**
- 注液枪的液体层改为物品自带渲染：仓储管理员、JEI、物品栏里都能正确显示液体；手持、掉落物、展示框不显示。
- 手锯 tooltip 显示当前所选切削配方序号（#1、#2…）。

**联动**
- 开放 40 个工具方法供其他模组直接调用，并新增稳定 API 入口 `CreateHandMadeApi`（API_VERSION = 1）。

---

### English

**Fixed**
- Tools holding fluid / processing progress (Infusion Gun, Mortar) could not be packaged by the Stock Keeper — the pending slot flashed and disappeared.
- Hand Saws with an identical look would not stack (a leftover component remained after cycling back to the default recipe).

**Improved**
- The Infusion Gun's fluid layer is now part of the item's own model: it renders correctly in the Stock Keeper, JEI and inventories, and is hidden in hand, as a dropped item and in item frames.
- The Hand Saw tooltip shows the currently selected cutting recipe number (#1, #2, …).

**Integration**
- 40 tool methods are now public for other mods, plus a stable API entry point `CreateHandMadeApi` (`API_VERSION = 1`).
