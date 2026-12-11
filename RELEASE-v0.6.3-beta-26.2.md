# Create: Hand Made Fly 0.6.3-beta（26.2 / Fabric）

> 环境：Minecraft 26.2 · Fabric Loader 0.20.1 · Fabric API 0.161.0+26.2 · Create Fly 26.2-6.0.9-2 · Java 25
> 可选：JEI 30.48.0.244（`jei-26.2-fabric`）· Mod Menu 20.0.4

**一个内容版。** 内容与 [`v0.6.3-beta-26.1.2`](../../releases/tag/v0.6.3-beta-26.1.2) 相同，
构建在 26.2 上：上游 `0.6.1 → 0.6.3` 整段移植、JEI 类别装饰重做、Mod Menu 配置界面、物品提示。

**下载** `create_hand_made-0.6.3-beta.jar`

---

## 🔧 上游 0.6.1 → 0.6.3 移植

### 风箱介质体系重做（0.6.1）

- **`fan_type` 从枚举变成鼓风类型 id**（`create:blasting`），旧数据包写裸名 `blasting` 仍然认得；
- **新增数据包表 `data/<ns>/bellows_media/*.json`**：`type` / `ingredients` / `fluids` / `catalysts` / `priority`，字段全可选；
- **自动发现第三方鼓风类型**：扫 `<ns>:fan_processing_catalysts/<类型>` 与 `<ns>:fan_catalysts/<类型>` 标签；
- **按优先级挑类型**：数据包 `priority` 大的先，L3 优先于 L1；
- **服务端覆盖 `tools.bellows.bellows_type_overrides`**：`<类型>=none` 禁用、`<类型>=整数` 设优先级、
  `<物品>=<类型>` 强制物品当某类型介质；
- 删掉旧的 `recipe/FanType.java` 枚举。

### 内容物的值语义（0.6.2）

带流体 / 带物品的工具在物流请求打包时数量会被夹成 0（record 自动 `equals` 退化成引用比较。
`InfusionGunContents` 与 `MortarContents` 改为手写 `equals` / `hashCode`，加 `DEFAULT` 哨兵与 `isDefault()`。

### 手锯组件自愈（0.6.2）

切回默认切削配方时**移除** `HAND_SAW_RECIPE_INDEX` 组件而非写 0，看起来相同的手锯重新可堆叠；
存量物品入包一 tick 自愈；tooltip 显示 `当前切削配方序号：#N`。

### 灌注枪的液体层

26.x 没有 BEWLR（`CustomRenderedItemModelRenderer`），改用 `SpecialModelRenderer`：
`items/infusion_gun.json` 走 `minecraft:composite`，本体一层 + 液体一层，液面按 `amount / 1000` 涨，
颜色取流体 tint；手持 / 掉落物 / 展示框不画液体层。

### 公开 API（0.6.2）

`com.alben.createhandmade.api.CreateHandMadeApi`，`API_VERSION = 1`，13 个方法。

### 专用服务器

上游 0.6.3 修的是「灌注枪走 Create 的 `FluidFX`（引用客户端类）导致专用服务器崩溃」。
本项目一直直接构造 `FluidParticleData`，**本来就没有这个崩溃**，这一条是确认无需改动。

## 🎨 JEI 类别装饰：回到 1.21 的画法

- 每个类别 `GuiGameElement.of(new ItemStack(工具)).at(x, y, z).scale(2)` 画一个**放大 2 倍的工具**，
  由 `AnimationTickHolder` 驱动抖动（手锯 45° 抖、研钵/碾钵上下、冲压锤砸击、搅拌杖摇晃）；
- 两个工作盆类别在 `BasinCategory.drawBackground` 之后**只补工作盆**：32.8 px、`(89.5, 45)`，不画压机也不画搅拌器；
- 四个风箱类别只画**一道**影子，研钵居中；
- 箭头、加热条、加热等级文字、烈焰燃烧器全部由 Create 的 `drawBackground` 提供。

## ⚙️ Mod Menu 配置界面

原生 `OptionsSubScreen`，8 个工具分组 + 18 项设置，布尔是开关、整数与小数是滑块，不引入 Cloth Config。

## 💬 物品提示

8 件工具接进 Create 的 `ItemDescription` 体系，`item.create_hand_made.<工具>.tooltip.summary / .conditionN / .behaviourN`
自动显示在物品名下方。

## 🐛 其它修复

- 冲压锤的击退方向反了（把目标往自己身上拽，而不是推开）。

## 🔀 26.2 与 26.1.2 的差异（仅构建层）

| 26.1.2 | 26.2 |
|---|---|
| Create Fly `26.1.2-6.0.9-4`（`create >=6.0.9-4`） | Create Fly `26.2-6.0.9-2`（`create >=6.0.9-2`，26.2 线 build 号重排） |
| JEI `29.47.0.111` | JEI `30.48.0.244` |
| Mod Menu `18.1.0-beta.1` | Mod Menu `20.0.4` |
| Fabric API `0.155.3+26.1.2` | Fabric API `0.161.0+26.2` |
| `EntityType.SNOW_GOLEM` / `.BLAZE` | 移到 `EntityTypes` |
| `LivingEntity.knockback(double,double,double)` | 6 参重载（多出 `DamageSource`、`float`、`boolean`） |
| mixin 目标 `ItemInHandRenderer.renderArmWithItem` | `submitArmWithItem`（参数表相同） |

两个 jar 同名同版本号，靠 `fabric.mod.json` 里的 `minecraft` 依赖区间（`~26.1` / `~26.2`）区分。

## ✅ 验证状态

- `gradlew build` 通过（Gradle 9.8.2 + Loom 1.19.4 + JDK 25），产物 593,803 B，221 个条目；
- 字节码核对：`PressRenderState` / `MixingBasinRenderState` 引用为 0，
  `BasinSlots.drawBasin` 只有 `scale(2.05) → at(89.5, 45, 100)`，`mezz/*` 与 `com/zurrtum/*` 未打进 jar；
- **尚未做**：进游戏目视 JEI 的 14 个类别装饰、Mod Menu 配置界面、物品提示。

## 📦 安装

1. Minecraft 26.2 + Fabric Loader 0.20.1 + Fabric API 0.161.0+26.2；
2. **Create Fly 26.2-6.0.9-2**（mod id 仍是 `create`）；
3. 把 `create_hand_made-0.6.3-beta.jar` 放进 `mods/`；
4. JEI 30.48.0.244 / Mod Menu 20.0.4 均为可选。

---

# English

**Environment** Minecraft 26.2 · Fabric Loader 0.20.1 · Fabric API 0.161.0+26.2 · Create Fly 26.2-6.0.9-2 · Java 25
**Optional** JEI 30.48.0.244 · Mod Menu 20.0.4

Same content as `v0.6.3-beta-26.1.2`, built for 26.2: the whole upstream `0.6.1 → 0.6.3` range,
reworked JEI decorations, a Mod Menu config screen and item tooltips.

**Bellows media overhaul** — `fan_type` is now a fan type id (`create:blasting`) instead of an enum;
bare names still work. New datapack table `data/<ns>/bellows_media/*.json` with optional
`ingredients` / `fluids` / `catalysts` / `priority`. Third-party fan types are discovered from the
`fan_processing_catalysts` / `fan_catalysts` tags, the bellows picks a type by priority, and
`tools.bellows.bellows_type_overrides` lets a server disable, re-prioritise, or bind a type to an
item.

**Value semantics** — tools with fluid or items used to clamp to 0 when logistics requests packaged
them, because the record `equals` compared references. Fixed by value-based `equals` / `hashCode`.

**Hand saw self-healing** — returning to the default cutting recipe removes the recipe-index
component instead of writing 0, so identical saws stack again; stale items heal on the first tick
and the tooltip shows the current recipe index.

**Infusion gun fluid layer** — now a `SpecialModelRenderer` behind a `minecraft:composite` item
model: gun plus a fluid layer whose height follows `amount / 1000`, coloured by the fluid's tint.

**Public API** — `CreateHandMadeApi`, `API_VERSION = 1`, 13 methods.

**Dedicated servers** — upstream's 0.6.3 crash fix targets Create's client-side `FluidFX`, which
this project never used; nothing to change here.

**JEI decorations back to the 1.21 look** — `GuiGameElement.of(tool).scale(2)` with a tick-driven
wobble; the two basin categories add only the basin (32.8 px at `(89.5, 45)`); bellows categories
draw a single shadow; the mortar is centred.

**Mod Menu config screen** — native `OptionsSubScreen`, 18 settings, no Cloth Config.

**Item tooltips** — the eight tools register with Create's `ItemDescription`.

**Other fixes** — the press hammer knocked targets towards the player instead of away.

**26.2 build differences** — `EntityTypes` instead of `EntityType.SNOW_GOLEM` / `.BLAZE`, the
6-argument `LivingEntity.knockback` overload, and the `ItemInHandRenderer.submitArmWithItem` mixin
target. Both jars share the same file name; the `minecraft` dependency range (`~26.1` / `~26.2`)
tells them apart.

**Verified**: build passes (593,803 B, 221 entries); bytecode checked. In-game visual verification
of the JEI categories, the config screen and the tooltips is still pending.
