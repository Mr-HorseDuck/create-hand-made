# Create: Hand Made Fly 0.6.3-beta（26.1.2 / Fabric）

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1

**一个内容版。** 把上游 1.21 线的 `0.6.1 → 0.6.3` 整段移植过来，另外重做了 JEI 类别装饰、
加了 Mod Menu 配置界面和物品提示。

**下载** `create_hand_made-0.6.3-beta.jar`

---

## 🔧 上游 0.6.1 → 0.6.3 移植

### 风箱介质体系重做（0.6.1）

- **`fan_type` 从枚举变成鼓风类型 id**（`create:blasting`）。旧数据包写裸名 `blasting` 仍然认得，会自动补 `create:` 前缀。
- **新增数据包表 `data/<ns>/bellows_media/*.json`**，字段全部可选，旧数据包照常读：
  `type` / `ingredients` / `fluids` / `catalysts` / `priority`。
- **自动发现第三方鼓风类型**：扫 `<ns>:fan_processing_catalysts/<类型>` 与 `<ns>:fan_catalysts/<类型>`
  两个标签，装了别的鼓风机模组不用手写配置。
- **松手时按优先级挑类型**：数据包 `priority` 大的先，L3（本模组自制配方）优先于 L1（Create 原生）。
- **服务端覆盖 `tools.bellows.bellows_type_overrides`**（`config/create_hand_made-server.json`）：
  `<类型>=none` 禁用某类型、`<类型>=整数` 设优先级、`<物品>=<类型>` 把物品强制登记为该类型介质。
- 顺手删掉了旧的 `recipe/FanType.java` 枚举。

### 内容物的值语义（0.6.2）

灌了流体 / 装了物品的工具，**物流请求打包时数量会被夹成 0** —— 因为 `InfusionGunContents` 与
`MortarContents` 是 record，自动生成的 `equals` 退化成引用比较，`ItemStack#isSameItemSameComponents`
永远 false。两个类都改成了手写 `equals` / `hashCode`（按流体 + 用量、物品 + 计数比较），
并加了 `DEFAULT` 哨兵与 `isDefault()`。

### 手锯组件自愈（0.6.2）

切回默认切削配方时**移除** `HAND_SAW_RECIPE_INDEX` 组件，而不是写 0 —— 这样看起来相同的手锯又能堆叠了；
已经写坏 0 的存量物品在背包里待一 tick 会被自动清掉。手锯 tooltip 也会显示
`当前切削配方序号：#N`。

### 灌注枪的液体层

26.x 已经没有 `CustomRenderedItemModelRenderer`（BEWLR）那一套，所以上游的渲染器无法直接搬。
这里换成 `SpecialModelRenderer`：`items/infusion_gun.json` 用 `minecraft:composite` 叠两层 ——
本体一层、液体一层，液体按 `amount / 1000` 的高度从底部涨上来，颜色取流体本身的 tint。
手持、掉落物、展示框里不画液体层（和上游一致）。

### 公开 API（0.6.2）

新增 `com.alben.createhandmade.api.CreateHandMadeApi`，`API_VERSION = 1`，对外暴露 13 个方法：
8 件工具的读取与判断、灌注枪容量 / 当前量、配方查询入口。其它模组可以按 `API_VERSION` 判断兼容性。

### 专用服务器

上游 0.6.3 修的是「灌注枪吸流体源时走了 Create 的 `FluidFX`，该类引用 `net.minecraft.client.*`，
被 Fabric 的 `RuntimeDistCleaner` 拦下导致专用服务器崩溃」。本项目一直是直接构造
`FluidParticleData`，本来就没有这个崩溃，所以这一条是**确认无需改动**，不是漏改。

## 🎨 JEI 类别装饰：回到 1.21 的画法

0.5.x 里装饰被换成了 16×16 小图标，0.6.3 起恢复成上游 1.21 的效果：

- 每个类别用 `GuiGameElement.of(new ItemStack(工具)).at(x, y, z).scale(2)` 画一个**放大 2 倍的工具**，
  由 `AnimationTickHolder` 驱动抖动：手锯 45° 来回抖、研钵/碾钵上下浮动、冲压锤一记记砸、搅拌杖左右摇；
- 两个工作盆类别（冲压锤成型、搅拌杖混合）在 `BasinCategory.drawBackground` 之后**只补工作盆**：
  32.8 px、按 1.21 参考截图量的 `(89.5, 45)`，不画压机也不画搅拌器；
- 四个风箱类别只画**一道**影子，研钵居中；
- 箭头、加热条、加热等级文字、烈焰燃烧器全部由 Create 的 `BasinCategory.drawBackground` 提供，不再自己画
  （自己补一个就会变成盆下两个火）。

## ⚙️ Mod Menu 配置界面

装了 Mod Menu 时，模组列表里的齿轮会打开一个**原生 `OptionsSubScreen`**：8 件工具的分组标题 +
18 项设置，布尔是开关、整数与小数是滑块。不引入 Cloth Config 之类的额外前置。

## 💬 物品提示

8 件工具接进 Create 自己的 `ItemDescription` 体系（`AllItemTooltips.register`），
`item.create_hand_made.<工具>.tooltip.summary / .conditionN / .behaviourN` 会自动显示在物品名下面，
和 Create 本体的工具提示一个样式。这些键在语言文件里一直就有，之前没人去读。

## 🐛 其它修复

- **冲压锤的击退方向反了** —— 把目标往自己身上拽，而不是推开。原版 `knockback` 内部算的是
  `delta - dir`，所以要传「目标 → 攻击者」的方向。

## ✅ 验证状态

- `gradlew build` 通过（Gradle 9.8.2 + Loom 1.19.4 + JDK 25），产物 593,709 B，221 个条目；
- 字节码核对：`PressRenderState` / `MixingBasinRenderState` 引用为 0（机器模型确实没了）、
  `BasinSlots.drawBasin` 只有 `scale(2.05) → at(89.5, 45, 100)`、`mezz/*` 与 `com/zurrtum/*` 未被打进 jar；
- **尚未做**：进游戏目视 JEI 的 14 个类别装饰、Mod Menu 配置界面、物品提示。
  如遇到问题请附 `logs/latest.log` + 模组列表。

## 📦 安装

1. Minecraft 26.1.2 + Fabric Loader 0.20.1 + Fabric API 0.155.3+26.1.2；
2. **Create Fly 6.0.9-4**（mod id 仍是 `create`）；
3. 把 `create_hand_made-0.6.3-beta.jar` 放进 `mods/`；
4. 想要配方查询再装 JEI 29.47.0.111，想要配置界面再装 Mod Menu —— 两个都是可选。

从 `0.5.x` 升上来可以直接覆盖，存档无需处理；但**风箱数据包**如果写过 `fan_type` 的裸名枚举值，
新版本仍然兼容（自动补 `create:` 前缀）；如果写过 `recipe/FanType` 相关的第三方扩展，需要改成类型 id。

---

# English

**Environment** Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 6.0.9-4 · Java 25
**Optional** JEI 29.47.0.111 · Mod Menu 18.1.0-beta.1

A content release: the whole upstream `0.6.1 → 0.6.3` range is ported over, plus reworked JEI
category decorations, a Mod Menu config screen and item tooltips.

**Bellows media overhaul (0.6.1)** — `fan_type` is now a fan-processing-type id (`create:blasting`)
instead of an enum; bare names still work. New datapack table `data/<ns>/bellows_media/*.json`
with optional `ingredients` / `fluids` / `catalysts` / `priority`. Third-party fan types are
discovered automatically from the `<ns>:fan_processing_catalysts/<type>` and
`<ns>:fan_catalysts/<type>` tags, so no manual configuration is needed. On release the bellows
picks a type by priority (datapack priority first, L3 recipes over Create's native ones), and
`tools.bellows.bellows_type_overrides` lets a server disable a type, re-prioritise it, or force an
item to act as a given type's medium.

**Value semantics for tool contents (0.6.2)** — a tool holding fluid or items used to clamp to a
count of 0 when logistics requests tried to package it, because the auto-generated record `equals`
compared by reference. `InfusionGunContents` and `MortarContents` now implement `equals` /
`hashCode` by value, with a `DEFAULT` sentinel and `isDefault()`.

**Hand saw self-healing (0.6.2)** — switching back to the default cutting recipe removes the
`HAND_SAW_RECIPE_INDEX` component instead of writing 0, so identical saws stack again; existing
items written with 0 heal on the first inventory tick. The tooltip also shows the current recipe
index.

**Infusion gun fluid layer** — 26.x no longer has the BEWLR API, so upstream's renderer could not
be ported directly. It is now a `SpecialModelRenderer`, with `items/infusion_gun.json` switched to
`minecraft:composite`: the gun model plus a fluid layer whose height follows
`amount / 1000` and whose colour is the fluid's own tint. The layer is skipped in first/third
person, on the ground and in item frames, matching upstream.

**Public API (0.6.2)** — `com.alben.createhandmade.api.CreateHandMadeApi`, `API_VERSION = 1`,
13 methods covering tool lookups, the infusion gun's capacity and recipe access.

**Dedicated servers** — upstream's 0.6.3 fix targets a crash where the infusion gun pulled fluid
through Create's `FluidFX`, which references client classes. This project never used it (it builds
`FluidParticleData` directly), so that crash never applied here.

**JEI decorations back to the 1.21 look** — `GuiGameElement.of(tool).scale(2)` with an
`AnimationTickHolder`-driven wobble instead of 16×16 icons; the two basin categories add only the
basin (32.8 px at `(89.5, 45)`) on top of `BasinCategory.drawBackground`, with no press and no
mixer; bellows categories draw a single shadow; the mortar is centred. Arrows, heat bars,
heat-level text and the blaze burner all come from Create's own `drawBackground`.

**Mod Menu config screen** — a native `OptionsSubScreen` with 18 settings in 8 tool groups.
No Cloth Config dependency.

**Item tooltips** — the eight tools register with Create's `ItemDescription`, so
`item.create_hand_made.<tool>.tooltip.summary / .conditionN / .behaviourN` render under the item
name exactly like Create's own tooltips.

**Other fixes** — the press hammer knocked targets *towards* the player instead of away from them.

**Verified**: build passes (593,709 B, 221 entries); bytecode checked for the JEI decor and the jar
contents. In-game visual verification of the categories, the config screen and the tooltips is
still pending.
