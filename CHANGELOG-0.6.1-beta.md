# Create: Hand Made 0.6.1-beta

> 修正第三方鼓风类别在 JEI 中的催化剂（风箱）显示 / Fixes missing bellows catalysts in third‑party fan categories

这是一个以 **JEI 显示修复**为主的补丁版本，玩法逻辑无破坏性变更。

This is a patch release focused on **JEI display fixes**; gameplay logic is unchanged.

---

## 中文

### 修复

- **DnD「批量超级冶炼」等类别左侧不显示风箱**：DnD 把它的鼓风类别注册在 `create` 命名空间下，真实 UID 是 `create:fan_seething` / `fan_sanding` / `fan_freezing` / `fan_dragon_breathing`。此前按 `dndesires:*` 猜测导致全部失效。
- **龙+ 类别 UID 多余前缀**：真实 UID 为 `create_dragons_plus:sanding / freezing / ending / coloring`（无 `fan_` 前缀），已修正直连候选（反射兜底仍然保留）。
- **更多触媒（CMC）的模组联动类别不显示风箱**：其联动类别 UID 形如 `create_more_catalysts:mekanism_fan_salout`、`immersiveengineering_fan_preservation`（带集成名前缀）。现已支持按集成前缀匹配。

### 新增

- **通用类别匹配**：精确候选落空时，会在 JEI 已注册的全部类别中按 `<name>` / `fan_<name>` / `*_fan_<name>` 后缀匹配，并优先取**真实 `RecipeType` 实例**。因此任何遵循该命名规律的第三方/联动类别（含将来新增的集成）都会自动出现风箱，**无需再为该模组单独适配**。

### 其他

- JEI/鼓风相关的诊断日志降为 `DEBUG`，启动日志更干净。
- 移除了已不再使用的“持续吹风”历史实现（约 60 行死代码）。

---

## English

### Fixed

- **Missing bellows in DnD's "Bulk Seething" (and related) categories** — DnD registers its fan categories in the `create` namespace; the real UIDs are `create:fan_seething`, `create:fan_sanding`, `create:fan_freezing`, `create:fan_dragon_breathing`. The previous `dndesires:*` guesses never matched.
- **Redundant prefix in Dragons Plus UIDs** — the real UIDs are `create_dragons_plus:sanding / freezing / ending / coloring` (no `fan_` prefix); the direct candidates are now correct (the reflection fallback is kept).
- **Missing bellows in More Catalysts' mod‑integration categories** — their UIDs look like `create_more_catalysts:mekanism_fan_salout` or `immersiveengineering_fan_preservation` (integration name as a prefix). These are now matched.

### Added

- **Generic category matching** — when all exact candidates miss, we scan every registered JEI category for a UID whose path is `<name>`, `fan_<name>` or ends with `_fan_<name>`, and return the **real `RecipeType` instance**. Any third‑party or integration category following that naming convention (including future integrations) now gets the bellows automatically, with no per‑mod adaptation required.

### Other

- Bellows/JEI diagnostics moved to `DEBUG`; startup logs are quieter.
- Removed the obsolete "sustained blow" implementation (~60 lines of dead code).

---

## 已知限制 / Known limitations

- The bellows does not create a Create `AirCurrent`, so airflow‑dependent behaviour (e.g. Dragons Plus dyeing of **blocks**) is not available.
- Categories whose id has no relation to the fan type name are still not matched (non‑fan processing categories are intentionally excluded).
