## 0.6.1-beta

### 中文

**修复**
- 修复 DnD「批量超级冶炼 / 磨砂 / 冷冻 / 龙息」JEI 页左侧不显示风箱：这些类别注册在 `create` 命名空间（`create:fan_seething` 等），旧的 UID 猜测全部失效。
- 修复龙+「批量喷砂 / 冷冻 / 终结 / 染色」类的 UID 前缀错误（真实为 `create_dragons_plus:sanding` 等，无 `fan_` 前缀）。
- 修复更多触媒（CMC）的模组联动类别不显示风箱：其 UID 带集成名前缀，如 `mekanism_fan_salout`、`immersiveengineering_fan_preservation`。

**新增**
- 通用类别匹配：精确匹配落空时，会按 `<名称>` / `fan_<名称>` / `*_fan_<名称>` 在 JEI 已注册的全部类别中查找，并取真实 RecipeType 实例。今后任何遵循该命名规律的联动类别都会自动显示风箱，无需单独适配。

**其他**
- 鼓风与 JEI 相关诊断日志降为 DEBUG，启动日志更清爽。
- 移除约 60 行已废弃的「持续吹风」旧实现。

**已知限制**
- 风箱不产生 Create 的气流（AirCurrent），因此依赖气流的逻辑（如龙+ 对**方块**染色）不可用。

---

### English

**Fixed**
- Bellows now shows in DnD's "Bulk Seething / Sanding / Freezing / Dragon Breathing" JEI categories — these are registered in the `create` namespace (`create:fan_seething`, …), so previous UID guesses never matched.
- Fixed the extra `fan_` prefix in Dragons Plus UIDs (the real ones are `create_dragons_plus:sanding`, …).
- Bellows now shows in More Catalysts' mod-integration categories, whose UIDs carry an integration prefix (`mekanism_fan_salout`, `immersiveengineering_fan_preservation`, …).

**Added**
- Generic category matching: when exact candidates miss, every registered JEI category is scanned for `<name>` / `fan_<name>` / `*_fan_<name>` and the real `RecipeType` instance is used. Any integration following that naming convention now works with no per-mod patch.

**Other**
- Bellows/JEI diagnostics moved to DEBUG; quieter startup log.
- Removed ~60 lines of obsolete "sustained blow" code.

**Known limitation**
- The bellows creates no Create `AirCurrent`, so airflow-dependent behaviour (e.g. Dragons Plus dyeing of **blocks**) is unavailable.

---

## 0.6.0-beta

### 中文

**新增**
- 风箱支持**任意**第三方鼓风类型：DnD（梦想与欲望）、龙+、创意传动、更多触媒等模组注册的鼓风类型，都能用手持风箱触发。
- 自动发现第三方触媒：扫描 `<命名空间>:fan_processing_catalysts/<类型名>` 的方块 / 物品 / 流体标签；另按 id 规律识别龙+ 的 `<颜色>_dye_bucket` 与创意传动的 `<颜色>_fan_dyeing_catalyst`。
- 数据包 `bellows_media` 新增字段：`catalysts`（标签）、`fluids`（无桶流体）、`priority`（优先级覆盖）。
- 新配置 `tools.bellows.bellows_type_overrides`：
  - 物品级 `"minecraft:powder_snow_bucket=create_dragons_plus:freezing"`（偏好，吃不下时仍回落）；
  - 类型级 `"create_more_catalysts:withering=none"`（整体禁用）或 `"…=50"`（改优先级）。
- JEI 新增「风箱 · 第三方兼容」类别，展示 `fan_type` 属于第三方模组的 `bellows_recipe`；风箱同时被注册为 DnD / 龙+ / 更多触媒 / 创意传动鼓风类别的催化剂。
- 冲突诊断：启动时以 WARN 列出「同一物品被多个鼓风类型认领」并提示用配置解决。

**变更**
- 实体转化改为**击中瞬间完成**，不再需要持续吹 50 tick；药水 / 治疗也只在松手时施加一次。
- `fan_type` 必须写完整 id（`create:blasting`），旧的短名（`blasting`）不再接受。
- 烈焰人燃烧室**只作为烟熏媒介**；熔炼与 DnD 超级冶炼不再读取它（超级冶炼请用 `dndesires:seething_sail`）。
- JEI 中龙+ / DnD 的第三方类别只显示风箱，更多触媒保持「风箱 + 媒介」。
- 配置默认值不会回填到已有 toml：升级后请删除 `bellows_type_overrides` 所在行并重启，或手动抄写默认值。

**修复**
- 用冷冻类介质加工水桶时多出一个空桶（容器空壳现会被过滤）。
- 共用触媒（沙子、龙首、细雪桶）下低优先级模组的实体效果被完全压制。
- 蓄力期间错误地施加实体效果（例如拿龙首蓄力时生物被传送）。
- 更多触媒「批量爆炸」只能触发一次、需重进世界（其冷却靠气流 tick 递减，风箱无气流会永久卡住）。
- 龙+ 染色对生物无效：现已按染料变体复刻到羊（羊毛）与猫 / 狼（项圈）。

**已知限制**
- 风箱不产生 Create 的气流（AirCurrent），依赖气流的逻辑（如龙+ 对**方块**染色）不可用。
- 部分第三方 JEI 类别在注册阶段不暴露 RecipeType，通过反射读取其 id 兜底；上游大版本更新后可能需复检。
- 纯远程客户端连接服务器时，JEI 的媒介列表可能只包含标签自动发现的部分。

---

### English

**Added**
- **Any** third-party fan processing type now works with the handheld bellows: Dreams & Desires, Create: Dragons Plus, Create: Connected, More Catalysts, etc.
- Automatic third-party catalyst discovery from `<namespace>:fan_processing_catalysts/<type>` block/item/fluid tags, plus id-pattern rules for Dragons Plus' `<color>_dye_bucket` and Create: Connected's `<color>_fan_dyeing_catalyst`.
- New `bellows_media` data pack fields: `catalysts` (tag), `fluids` (bucket-less fluids), `priority` (priority override).
- New config `tools.bellows.bellows_type_overrides`:
  - item level `"minecraft:powder_snow_bucket=create_dragons_plus:freezing"` (preference with fallback);
  - type level `"create_more_catalysts:withering=none"` (disable) or `"…=50"` (change priority).
- New JEI category "Bellows: Third-Party Compat" listing `bellows_recipe` entries whose `fan_type` belongs to another mod; the bellows is also registered as a catalyst for DnD / Dragons Plus / More Catalysts / Create: Connected fan categories.
- Conflict diagnostics: a WARN at startup lists items claimed by multiple fan types and points to the config option that resolves it.

**Changed**
- Entity transformation now happens **instantly on hit**; potion/heal effects are applied once on release.
- `fan_type` must be a full id (`create:blasting`); short names such as `blasting` are rejected.
- A blaze burner is now **only** a smoking medium (blasting and DnD's seething no longer read it; use `dndesires:seething_sail` for super smelting).
- In JEI, Dragons Plus / DnD categories show only the bellows; More Catalysts keeps "bellows + media".
- Config defaults are not written back into an existing toml — delete the `bellows_type_overrides` line and restart after upgrading, or copy the new defaults manually.

**Fixed**
- A stray empty bucket appeared when processing a water bucket with a freezing medium (container remainders are now filtered).
- With shared media (sand, dragon head, powder snow bucket) lower-priority mods' entity effects were starved.
- Entity effects were wrongly applied while charging (e.g. holding a dragon head teleported mobs).
- More Catalysts' "Bulk Exploding" only fired once and required a world reload (its cooldown is ticked by airflow, which the bellows lacks).
- Dragons Plus dyeing had no effect on mobs; it is now reproduced for sheep (wool) and cats/wolves (collars).

**Known limitations**
- The bellows creates no Create `AirCurrent`, so airflow-dependent behaviour (e.g. Dragons Plus dyeing of **blocks**) is unavailable.
- Some third-party JEI categories do not expose their `RecipeType` during registration; reflection is used as a fallback and may need re-checking after major upstream updates.
- On a pure remote client, the JEI media list may only contain the tag-discovered subset.
