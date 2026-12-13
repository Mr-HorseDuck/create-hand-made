# Create: Hand Made 0.6.0-beta

> 风箱：全面兼容第三方鼓风类型 / Bellows: full compatibility with third‑party fan processing types

---

## 中文

### 新增

- **风箱支持任意鼓风类型**：介质不再局限于 Create 的 4 种，DnD（梦想与欲望）、龙+、创意传动、更多触媒等模组注册的鼓风类型都能用手持风箱触发。
- **自动发现第三方触媒**：扫描命名形如 `<namespace>:fan_processing_catalysts/<type>` 的方块/物品/流体标签；另按 id 规律识别龙+ 的 `<color>_dye_bucket` 与创意传动的 `<color>_fan_dyeing_catalyst`。
- **数据包 `bellows_media` 新字段**：`catalysts`（标签）、`fluids`（无桶流体）、`priority`（优先级覆盖）。
- **配置项 `tools.bellows.bellows_type_overrides`**，两种语法：
  - 物品级：`"minecraft:powder_snow_bucket=create_dragons_plus:freezing"`（偏好，吃不下时仍回落）
  - 类型级：`"create_more_catalysts:withering=none"`（整体禁用）/ `"…=50"`（改优先级）
- **JEI**：
  - 新增「风箱 · 第三方兼容」类别，展示 `fan_type` 属于第三方模组的 `bellows_recipe`；
  - 风箱被注册为 DnD / 龙+ / 更多触媒 / 创意传动鼓风类别的催化剂。
- **冲突诊断**：启动时对"同一物品被多个鼓风类型认领"打 WARN，并提示用配置解决。

### 变更

- 实体转化改为**击中瞬间完成**（不再需要持续吹风 50 tick）；药水/治疗效果也只在松手时施加一次。
- `fan_type` 必须写**完整 id**（`create:blasting`），旧的短名 `blasting` 不再接受。
- 烈焰人燃烧室**只作为烟熏媒介**（熔炼与 DnD 超级冶炼不再读取它；超级冶炼请用 `dndesires:seething_sail`）。
- JEI 中龙+ / DnD 的第三方类别**只显示风箱**，更多触媒保持「风箱 + 媒介」。
- 配置默认值**不会回填到已有 toml**：升级后请删除 `bellows_type_overrides` 所在行并重启，或手动抄写默认值。

### 修复

- 用冷冻类介质加工水桶时多出一个空桶（容器空壳现在会被过滤）。
- 共用触媒（沙子、龙首、细雪桶）下，低优先级模组的实体效果被完全压制。
- 蓄力期间错误地施加实体效果（例如拿龙首蓄力时生物被传送）。
- 更多触媒「批量爆炸」只能触发一次、需重进世界（上游冷却靠气流 tick 递减，风箱无气流会永久卡住）。
- 龙+ 染色对生物无效：现在按染料变体写死复刻到羊（羊毛）与猫/狼（项圈）。

### 已知限制

- 风箱不产生 Create 的 `AirCurrent` 气流，因此**任何依赖气流的逻辑**（如龙+ 对**方块**的染色）都不支持。
- 部分第三方模组的 JEI 类别若未在注册阶段暴露真实 `RecipeType`，我们通过反射读取其 id 兜底；上游大版本更新后可能需要复检。
- 纯远程客户端连接服务器时，JEI 的媒介列表可能只包含"标签自动发现"的部分。

---

## English

### Added

- **Bellows now supports any fan processing type** — media are no longer limited to Create's four built‑in types; fan types registered by Dreams & Desires (DnD), Create: Dragons Plus, Create: Connected and More Catalysts can all be triggered by the handheld bellows.
- **Automatic third‑party catalyst discovery** — scans block/item/fluid tags named `<namespace>:fan_processing_catalysts/<type>`, plus id‑pattern rules for Dragons Plus' `<color>_dye_bucket` and Create: Connected's `<color>_fan_dyeing_catalyst`.
- **New `bellows_media` data pack fields**: `catalysts` (tag), `fluids` (bucket‑less fluids), `priority` (priority override).
- **New server config `tools.bellows.bellows_type_overrides`** with two syntaxes:
  - item level: `"minecraft:powder_snow_bucket=create_dragons_plus:freezing"` (preference, falls back when the preferred type cannot process the item)
  - type level: `"create_more_catalysts:withering=none"` (disable) / `"…=50"` (change priority)
- **JEI**:
  - new "Bellows: Third‑Party Compat" category listing `bellows_recipe` entries whose `fan_type` belongs to another mod;
  - the bellows is registered as a catalyst for DnD / Dragons Plus / More Catalysts / Create: Connected fan categories.
- **Conflict diagnostics** — a WARN lists every item claimed by multiple fan types at startup and points to the config option that resolves it.

### Changed

- Entity transformation now happens **instantly on hit** (no more 50‑tick exposure); potion/heal effects are applied once on release as well.
- `fan_type` must now be a **full id** (`create:blasting`); short names such as `blasting` are rejected.
- A blaze burner is now **only** a smoking medium (blasting and DnD's seething no longer read it; use `dndesires:seething_sail` for super smelting).
- In JEI, Dragons Plus / DnD categories show **only the bellows**; More Catalysts keeps "bellows + media".
- Config defaults are **not written back into an existing toml** — after upgrading, delete the `bellows_type_overrides` line and restart, or copy the new defaults manually.

### Fixed

- Processing a water bucket with a freezing medium produced a stray empty bucket (container remainders are now filtered).
- With shared media (sand, dragon head, powder snow bucket) lower‑priority mods' entity effects were completely starved.
- Entity effects were wrongly applied while charging (e.g. holding a dragon head teleported mobs).
- More Catalysts' "Bulk Exploding" only triggered once and required a world reload (its upstream cooldown is ticked by airflow, which the bellows does not have).
- Dragons Plus dyeing had no effect on mobs: it is now reproduced for sheep (wool) and cats/wolves (collars).

### Known limitations

- The bellows does not create a Create `AirCurrent`, so **anything that depends on airflow** (e.g. Dragons Plus dyeing of **blocks**) is not supported.
- Some third‑party JEI categories do not expose their `RecipeType` during registration; we fall back to reflection on their own recipe type ids, which may need re‑checking after major upstream updates.
- On a pure remote client, the JEI media list may only contain the tag‑discovered subset.
