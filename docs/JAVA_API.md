# Create: Hand Made Java API

> **配套文档**：[配方 API 参考](RECIPE_API.md) · [手搓工具参考表](TOOL_REFERENCE.md)

面向**其他模组 / 附属模组作者**：本文讲 Java 侧能调用什么、哪些能碰、哪些碰了会出事。
只想改配方（数据包 / KubeJS）的话不需要看这篇，去看[配方 API 参考](RECIPE_API.md)。

适用：`1.21.1` · NeoForge `21.1.250+` · Create `6.0.10+` · 本模组 `0.8.1-beta+`（`API_VERSION = 3`）。

> **一句话**：先判 `ModList.get().isLoaded("create_hand_made")`，然后只绑定
> `com.alben.createhandmade.api.CreateHandMadeApi`。这个类以外的东西都是"能用但不保证"。

---

## 一、依赖怎么加

本模组**没有发布到任何公共 Maven**：`build.gradle` 里的 `publishing` 只发到本地 `repo/`（仓库里没有这个目录），
CurseForge / GitHub Releases 上只有 jar。所以按"软依赖 + 本地 jar"接：

```groovy
dependencies {
    // 把 create_hand_made-<version>.jar 放到 libs/ 下
    compileOnly files("libs/create_hand_made-0.7.1-beta.jar")
}
```

运行时不要硬依赖（`implementation` 或 `[[dependencies]]` 里的 mandatory 声明）：本模组在别人的整合包里通常是可选件，
硬依赖会让"没装手搓"的玩家直接起不来。用 `ModList.get().isLoaded("create_hand_made")` 守卫即可。

```java
import net.neoforged.fml.ModList;

public static boolean hasHandMade() {
    return ModList.get().isLoaded("create_hand_made");
}
```

> `compileOnly` 之后如果你把本模组的类型写进了**自己的公开方法签名**，那调用方就也被迫硬依赖了。
> 想保持松耦合，就把这些类型限制在自己类的私有/包内方法里。

---

## 二、稳定性契约

| 承诺级别 | 范围 | 说明 |
| --- | --- | --- |
| **稳定** | `com.alben.createhandmade.api.CreateHandMadeApi` 的类名、方法名、参数与返回类型 | 内部实现可以重构，签名不动 |
| **稳定（只追加）** | `HandMadeTool` 的常量名 | 允许在**末尾**追加新常量，不重排、不删（`tool_recipe` 的同步按 ordinal 走，插中间会错位） |
| **半稳定** | `MortarContents` / `InfusionGunContents` 的访问器、`ServerConfig` / `ClientConfig` 的键 | 名字稳定；记录里加字段、配置加键属于常规演进 |
| **不承诺** | `recipe` / `item` / `compat.jei` / `network` 包里的其他一切 | 包括工具类那批 public static 方法以外的内部类；随时可能改 |

`API_VERSION` 的变更纪律：

- **破坏性变更**（删方法、改签名、改语义）→ `API_VERSION` 递增；
- **新能力批次**（写操作 / 事件 / 结果枚举这类**扩大了承诺面**的新增）→ 也递增，因为它让
  「这个 API 会做什么」这件事本身变了（v1 只有查询，v2 起有了会改世界的写操作）；
- 同类化的零星新增方法 / 重载（如 `recipeIdOf`）→ 不递增；
- `API_VERSION` 是编译期常量（`static final int`），会被内联进你的 class 文件 ——
  想运行时判断版本，读注解或配置文件，别指望 `CreateHandMadeApi.API_VERSION` 在旧 jar 上"自适应"。

### v2 / v3 新增（0.8.1-beta 交付）

- `API_VERSION` 1 → 3。**v2**：写操作收进稳定入口并统一返回 `HandMadeResult`，每个都带
  `simulate = true` 预演重载。
- **v3**：`HandMadeToolUsedEvent`（服务端加工成功后发一次，可用配置
  `[api] fire_tool_used_events` 整体关闭）与 `toolTypeOf` / `toolTypesOf` / `isHandMadeTool`、
  `recipeIdOf` 等工具类型查询（见下）。
- 这两批都只是新增（v1 的 14 个方法一个没删、签名没改）；版本号递增是因为它们
  **扩大了承诺面**（v1 只有查询，v2 起有了会改世界的写操作）——按上面的纪律第 2 条。

---

## 三、稳定入口 `CreateHandMadeApi`

全部 `public static`、无实例、无注册步骤 —— 装上就能调。按功能分组如下：
配方查询、工具类型、风箱介质、灌注枪、研钵 / 碾钵、写操作（带预演）、风箱。

### 3.1 配方查询

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `recipesFor(HandMadeTool tool, Level level)` | `List<RecipeHolder<?>>` | 该工具此刻的**全部候选配方**。已经合并 L3 独占配方、已经剔除 L2 禁用项；**列表顺序就是游戏内的查询优先顺序**（取第一个能匹配的就是工具会用的那条）。返回不可变列表。 |
| `recipesForFiltered(HandMadeTool tool, Level level)` | `List<RecipeHolder<?>>` | 同 `recipesFor`（主分支的配方池已经内置 L2 过滤，两者等价）。 |
| `findRecipeFor(HandMadeTool tool, Level level, ItemStack input)` | `@Nullable RecipeHolder<?>` | 按输入物品查配方（只看一件物品的工具：手锯切削 / 切石、冲压锤 Depot、研钵、碾钵）；其余工具返回 `null`。 |
| `findRecipeMatchFor(HandMadeTool tool, Level level, ItemStack input)` | `@Nullable RecipeMatch` | 同 `findRecipeFor`，但连配方 ID 一起返回（`RecipeMatch#recipe()` / `#id()` / `#hasId()`）。 |
| `handSawRecipes(Level level, ItemStack input)` | `List<RecipeHolder<?>>` | 手锯在某输入上可用的切削配方（不可变）。 |
| `findPressingRecipe(Level level, ItemStack input)` | `@Nullable RecipeHolder<?>` | 冲压锤 / 置物台 / 传送带的压制配方。 |
| `isRecipeDisabled(HandMadeTool tool, ResourceLocation recipeId)` | `boolean` | 这条配方是否被 L2 过滤（数据包 `tool_filter/*.json` ∪ KubeJS 四个表）。 |
| `toolTypeOf(ItemStack stack)` | `@Nullable HandMadeTool` | 该物品的主工具类型；非手搓工具返回 `null`。冲压锤返回 `PRESS_HAMMER_DEPOT`，手锯返回 `HAND_SAW`，合成手套返回 `CRAFTING_GLOVE`。 |
| `toolTypesOf(ItemStack stack)` | `List<HandMadeTool>` | 该物品可走的全部类型（冲压锤 3 个、手锯 2 个、其余 1 个）；非手搓工具返回空列表。 |
| `isHandMadeTool(ItemStack stack)` | `boolean` | `toolTypeOf(...) != null`。 |
| `recipeIdOf(Level level, RecipeHolder<?> recipe)` | `@Nullable ResourceLocation` | 该配方在游戏里的 ID（`holder.id()`）；无管理器时返回 `null`。 |

`recipesFor` 的两个边界：

- 它**不**回答"某条手搓流水线现在该走哪一步"—— 那是 `HandMadeSequencedAssemblyRecipe.getStepRecipe(...)` 的活，
  依赖过渡物品与当前进度，不在本方法语义内；
- `recipesFor` 的结果已经过滤过 L2，所以**不需要**再对每条调 `isRecipeDisabled` 二次剔除（不会错，只是白干活）。
  `isRecipeDisabled` 适合的场景是：你在别处拿到一条 Create 配方 id，想预先判断"手搓工具还能不能用它"。
- `level` 传 `null`（例如还没进世界）返回**空列表**，不抛异常。

### 3.2 风箱介质

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `bellowsMediaTypes(ItemStack stack)` | `List<ResourceLocation>` | 这个物品能触发**哪些**鼓风类型。去重保序：数据包条目在前、自动发现补在后；已被配置禁用的类型**不会**出现。不是介质时返回**空列表**（不返回 `null`）。 |
| `isBellowsMedia(ItemStack stack)` | `boolean` | 等价于 `!bellowsMediaTypes(stack).isEmpty()`。 |
| `bellowsMediaItems(ResourceLocation typeId)` | `List<ItemStack>` | 该鼓风类型的全部介质物品（每个 `ItemStack` 数量为 1，同名物品已去重）。 |
| `isBellowsTypeDisabled(ResourceLocation typeId)` | `boolean` | 该类型是否被配置整体禁用。 |

> 同一个介质可能同时关联多个类型（装了多个鼓风扩展模组时非常常见）。**选哪个类型不是本模组 API 决定的**，
> 而是"能不能加工这一件 + 优先级"—— 想复刻这个选择，看 `BellowsItem.applyToTarget` 的 `pickedOut` 回填值，
> 别自己按 `getPriority()` 硬比（配置里的 `bellows_type_overrides` 会注入 `Integer.MAX_VALUE`）。

### 3.3 灌注枪

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `infusionGunCapacity()` | `int` | 容量 = **1000 mB**。 |
| `infusionGunContents(ItemStack gun)` | `InfusionGunContents` | 读枪内流体。**永不返回 `null`**；空枪返回 `fluid = FluidStack.EMPTY` 的记录。 |
| `setInfusionGunContents(ItemStack gun, InfusionGunContents contents)` | `void` | 写枪内流体。**传空内容会移除组件**（而不是存一个空记录），这样"倒空的枪"与"新枪"组件集相同，可以正常堆叠。 |
| `fluidSourceAt(Level level, BlockPos pos)` | `FluidStack` | 读该位置的流体源，固定 **1000 mB**；不是源方块、或该流体没有方块形式时返回 `FluidStack.EMPTY`。**只读**，不消耗、不改世界。 |
| `fluidHandlerAt(Level level, BlockPos pos)` | `@Nullable IFluidHandler` | 该位置的方块流体处理器；没有返回 `null`。**只读**查询。 |

`fluidSourceAt` 的判定细节（容易踩）：它用**"有没有方块形式"**来判断一种流体能不能被吸取，
而不是 `fluid.getBucket()` —— 因为 Create 的蜂蜜 / 巧克力有自己的桶物品，`getBucket()` 却返回空气。

### 3.4 研钵 / 碾钵

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `mortarContents(ItemStack stack)` | `MortarContents` | 读碗里的东西；**永不返回 `null`**，空碗返回空内容（`stack()` 为 `ItemStack.EMPTY`）。 |
| `setMortarContents(ItemStack stack, @Nullable MortarContents contents)` | `void` | 写碗里的东西；传 `null` 表示清空（移除组件）。 |
| `mortarProcessingTicks(MortarContents contents, boolean crusherMortar)` | `int` | 这次加工还需要多少 tick，**不含起手**。 |

`mortarProcessingTicks` 的三个坑：

1. **不含起手**：总时长 = 起手（`windupTicks`）+ 本值。起手只在一次连续长按的首次计入，别自己再叠一遍；
2. **不再乘系数**：`MortarContents` 里存的已经是 `配方 processing_time × 配置系数` 的最终值；
   只有旧存档（组件里是 0）才会回落到 `default_duration × 系数`；
3. **上限 1200**：任何路径的结果都被夹在 `[1, 1200]`（`MortarItem.MAX_PROCESSING_TICKS`）内。

### 3.5 写操作（v2 起返回结果枚举，全部带 `simulate` 重载）

所有写操作服务端才生效、客户端调用返回 `HandMadeResult.CLIENT_SIDE`；`simulate = true`
只判定、不消耗、不改物品、不播特效、不发事件。返回 `SUCCESS` 才算真的动了手。
枚举值：`SUCCESS` / `CLIENT_SIDE` / `INVALID_TARGET` / `NO_INPUT` / `NO_RECIPE` / `FILTERED_OUT` /
`NO_SPACE` / `NO_FLUID` / `NO_HANDLER` / `FAILED`。

| 方法 | 作用 |
| --- | --- |
| `pressBasin(Level, BlockPos, @Nullable ItemStack tool[, boolean simulate])` | 冲压锤压工作盆（批量附魔按等级连压 N 次）。 |
| `pressTransported(Level, BlockPos, @Nullable ItemStack tool[, boolean simulate])` | 冲压锤压置物台 / 传送带上的物品。 |
| `grindMortarOnce(Level, LivingEntity, ItemStack mortar, boolean crusherMortar[, boolean simulate])` | 研钵 / 碾钵磨一次（取副手物品）。 |
| `injectItems(Level, BlockPos, LivingEntity, ItemStack gun[, boolean simulate])` | 灌注枪把流体注入传送带物品。 |
| `storeFluid(Level, BlockPos, LivingEntity, ItemStack gun[, boolean simulate])` | 灌注枪把流体放入容器。 |
| `extractFluidTick(Level, BlockPos, LivingEntity, ItemStack gun, int rate)` | 灌注枪从方块容器抽取一 tick 流体（写操作、仅服务端，无 simulate 版本）。 |
| `applyBellows(Level, BlockPos, List<ResourceLocation> candidateIds, @Nullable ResourceLocation preferred[, boolean simulate])` | 风箱对传送带上的物品应用鼓风。预演走 `BellowsItem.canApply` 只读判定（不加工、不播粒子、不发事件）。 |
| `cutWithSaw(Level, Player, ItemStack saw[, boolean simulate])` | 手锯切一次（副手物品是原料）。 |
| `usePointerOnDepot(Player, Level, BlockPos, ItemStack tool, ItemStack held, RecipeHolder<?> recipe, DepotBlockEntity depot)` | 指杆处理置物台（`executeDepotProcess`）。只在服务端生效，返回是否执行（客户端 / 参数为 null 返回 `false`）。 |
| `damageTool(ItemStack stack, LivingEntity entity)` | 扣 1 点耐久（耐久耗尽按原版损坏）；只在服务端生效。 |

查询类（不写世界）：

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `findPointerRecipe(Level level, ItemStack target, ItemStack tool)` | `@Nullable RecipeHolder<?>` | 指杆在某目标上、用某工具的应用配方。 |
| `isPointerApplicationRecipe(@Nullable RecipeHolder<?> recipe)` | `boolean` | 该配方是否是指杆可执行的应用配方（Create 的 `ItemApplicationRecipe` 或本模组 L3 应用家族）。 |
| `findStirringRecipe(Level level, BasinBlockEntity basin)` | `@Nullable RecipeHolder<?>` | 搅拌杖在工作盆上的混合配方。 |
| `findStirringRecipe(Level level, BlockPos pos)` | `@Nullable RecipeHolder<?>` | 同上，按坐标取；该位置不是工作盆时返回 `null`。 |
| `bellowsCanProcess(Level level, ItemStack item, FanProcessingType type)` | `boolean` | 风箱能否用该鼓风类型加工这件物品（L3 优先、L1 兜底）。 |

### 3.6 `HandMadeToolUsedEvent`

服务端加工成功后发一次，不可取消；预演不发。字段：`tool()`（`HandMadeTool`）、`level()`、
`pos()`、`toolStack()`、`target()`（无单一目标时为 `ItemStack.EMPTY`）。机器/手搓共用同一次发射点；
风箱没有对应的 `HandMadeTool` 枚举，不发布此事件；
可用配置 `[api] fire_tool_used_events`（默认 `true`）整体关闭。监听写法：

```java
NeoForge.EVENT_BUS.addListener((HandMadeToolUsedEvent e) -> {
    if (e.tool() == HandMadeTool.HAND_SAW) { /* 记录一次切削 */ }
});
```

---

## 四、工具类上公开的 `public static` 方法

这些方法属于 `create_hand_made` 的工具类；0.8.0-beta（API v3）起，稳定入口新增了写操作包装
（返回 `HandMadeResult`、带 `simulate` 预演）与加工事件，见 3.5 / 3.6。
它们**没有** `CreateHandMadeApi` 那层保护：签名会随内部重构变，返回的也是 Create 的内部类型
（`RecipeHolder<?>` / `TransportedResult` / `StandardProcessingRecipe<?>`）。
能用，但跨版本升级要重新核对。下表只列主要入口，完整清单以源码为准。

图例：**⚠破坏** = 会改世界或消耗输入；**🖥仅服务端** = 内部没有 `isClientSide` 早退。

### 4.1 `BellowsItem`

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `findTargetItems(Level, BlockPos)` | 探测该位置可被鼓风的物品（置物台 / 传送带），返回 `copy()` | 只读 |
| `applyToTarget(Level, BlockPos, List<ResourceLocation> candidateIds, @Nullable ResourceLocation preferred, FanProcessingType[] pickedOut)` | 对第一件可加工物品应用鼓风：先筛"吃不吃得下"，再按优先级选**一个**类型 | **⚠破坏 🖥仅服务端**；介质不消耗；成功时把实际选中的类型回填进 `pickedOut[0]`（长度必须 ≥1） |
| `applyToItemEntity(Level, ItemEntity, List<ResourceLocation> candidateIds, @Nullable ResourceLocation preferred, FanProcessingType[] pickedOut)` | 对**地上的掉落物**应用一次鼓风加工：默认扣 1 个原料、产出 1 份（`tools.bellows.process_full_stack` 开启后整组一起） | **⚠破坏 ⛔不幂等**；内部已判 `isClientSide`；返回 `BlowOutcome`：`PROCESSED` / `ALREADY_PROCESSED`（已被该类型加工过，**不许烧**）/ `NO_RECIPE`（可以烧）。成功后写 `CreateData.Processing = {Type, Time:-1}`，与 Create 的"只加工一次"锁互通 |
| `findL3BellowsRecipe(Level, ItemStack, ResourceLocation fanTypeId)` | 只查 L3（`create_hand_made:bellows_recipe`）：`fan_type` 相同 + `matches` 通过 | 不含 L1；没有命中返回 `null` |
| `findEntitiesInRay(Level, Player, Vec3 origin, Vec3 target)` | 射线路径上的有效生物列表 | 射线长度有上限，超限直接返回空表 |
| `isValidBellowsTarget(Entity)` | 存活、非旁观、非创造飞行 | 纯判定 |
| `pushEntity(Entity, Vec3 origin, Vec3 target)` | 沿射线推实体：距离衰减、蹲下减半，并置 `hurtMarked` 强制同步 | **⚠破坏**（改实体速度） |
| `applyEntityEffectNow(@Nullable FanProcessingType, Entity, Level)` | 把 `affectEntity` "一次吹满"：最多 64 轮，`persistentData` 不再变化就停 | **⚠破坏**；治疗 / 药水类只会生效一次（这是设计，不是 bug） |
| `dropContainerRemainder(ItemStack input, List<ItemStack> results)` | 产物 ≥2 项时去掉"被倒空的容器"（例如水桶 → 细雪桶 + 空桶里的空桶） | 纯函数 |
| `broadcastBellows(Level, @Nullable BlockPos blastPos, List<ItemStack> stacks, Vec3 origin, Vec3 target, String typeId, boolean spawnBlast)` | 给 64 格内玩家发风箱视觉包 | 客户端调用直接返回（内部判 `ServerLevel`） |

### 4.2 `InfusionGunItem`

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `tryExtractMax(Level, BlockPos, Player, ItemStack gun)` | 从方块流体容器抽最大量进枪（受枪剩余空间 / 源量限制） | **⚠破坏 🖥仅服务端**；要求枪空或同种流体；成功扣 1 耐久 + 播音效 |
| `getFluidFromSource(Level, BlockPos)` | 该位置的源流体（1000 mB），否则 `EMPTY` | 只读 |
| `isFluidSource(Level, BlockPos)` | 是否是可吸取的流体源 | 只读 |
| `canInteractAt(Level, BlockPos, ItemStack gun)` | 这一格现在有没有任何可做的事（吸液 / 放液 / 注物品 / 倒方块） | 只判定 |
| `canInjectItemsAt(Level, BlockPos, InfusionGunContents)` | 该位置的传送物品能否被当前流体注入 | 只判定，不改世界 |
| `tryInjectItems(Level, BlockPos, Player, ItemStack gun)` | 对物品注液：先 `FillingRecipe`，再 `GenericItemFilling` | **⚠破坏 🖥仅服务端**；成功扣流体 + 1 耐久 |
| `finishInject(TransportedItemStack item, ItemStack stack, List<ItemStack> results)` | 把"消耗 1 个输入 + N 个产出"翻译成 `TransportedResult` | 只构造返回值、不写世界；但语义是**消耗 1 个输入**，同一个 `item` 调两次 = 两份产出 |
| `tryStoreFluid(Level, BlockPos, Player, ItemStack gun)` | 把枪内流体灌进方块容器 | **⚠破坏 🖥仅服务端**；成功扣流体 + 1 耐久 |
| `damageGun(ItemStack gun, Player player)` | 枪扣 1 点耐久（槽位取 `usedItemHand`） | **⚠消耗**；调用方自己决定什么时候扣 |
| `findFillingRecipe(Level, ItemStack target, FluidStack fluid)` | 注液配方查找 | 返回 `@Nullable`；查找顺序见下 |
| `requiredFluidOf(StandardProcessingRecipe<?> recipe)` | 取注液配方要求的流体（`SizedFluidIngredient`） | **非注液配方会抛 `IllegalStateException`** |
| `broadcastFluidParticles(Level, BlockPos, FluidStack)` | 给 64 格内玩家发流体粒子包 | 客户端调用直接返回 |

`findFillingRecipe` 的查找顺序（想要"和灌注枪一模一样"的行为就必须照抄这个顺序）：

1. 手搓流水线的当前步骤（`hand_sequenced_assembly` 里归属 `INFUSION_GUN` 的那一步，按 `getRequiredFluid().test(fluid)` 判定）；
2. Create 原版 `sequenced_assembly` 里的 FILLING 步骤；
3. `create_hand_made:tool_recipe`（L3 独占）里的 FILLING 步骤，且归属 `INFUSION_GUN`；
4. 配方池（Create 的 FILLING + L3 filling）。

**没有** `CAN_BE_AUTOMATED` 过滤 —— 灌注枪从一开始就不看这个，别自己加。

### 4.3 研钵 / 碾钵

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `MortarItem.findMillingRecipe(Level, SingleRecipeInput)` | 研磨配方查找：先手搓流水线步骤，再 `create_hand_made:tool_recipe` 步骤，最后配方池 `MORTAR` | 返回 `@Nullable`；取第一条匹配 |
| `CrusherMortarItem.findRecipe(Level, ItemStack)` | 碾钵查找：**CRUSHING 优先、MILLING 兜底** | 优先级由配方池保证（列表里 CRUSHING 全在前）；不要再分两段查 |

### 4.4 `PointerItem`

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `findRecipe(Level, ItemStack target, ItemStack tool)` | 指杆配方查找：**先 DEPLOYING、后 ITEM_APPLICATION**，且过 `CAN_BE_AUTOMATED` | 两类语义互斥，顺序固定，别改成合并按管理器顺序 |
| `executeDepotProcess(Player, Level, BlockPos, ItemStack tool, ItemStack held, RecipeHolder<?> recipe, DepotBlockEntity depot)` | 在置物台上执行一次该配方：替换物品、消耗副手工具、扣指杆耐久、播音效粒子 | **⚠破坏 🖥仅服务端 ⛔不幂等** |
| `tryProcessBelt(Player, Level, BlockPos, ItemStack tool)` | 在传送带 / 置物台位置上找配方并执行一次 | **⚠破坏 🖥仅服务端 ⛔不幂等**；返回是否真的做了一次 |
| `consumeTool(Player, ItemStack tool, RecipeHolder<?> recipe)` | 按配方的 `shouldKeepHeldItem()` 决定是否消耗副手"工具"；有耐久扣 1，否则减 1 个 | **⚠消耗** |
| `playProcessEffects(Level, BlockPos, ItemStack particleItem)` | 音效 + 部署粒子广播 | 客户端调用无粒子（内部判 `ServerLevel`） |

### 4.5 `PressHammerItem`

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `findTargetItems(Level, BlockPos)` | 探测该位置的物品：置物台 / 工作盆 / 传送带 | 只读，返回 `copy()` |
| `broadcastParticles(Level, BlockPos, List<ItemStack>)` | 冲压粒子包 | 客户端调用直接返回 |
| `tryPressBasin(Level, BlockPos)` | 对工作盆执行一次冲压：候选集 = `COMPACTING` ∪ 可压缩工作台配方，按**配方管理器全局顺序**合并后取第一条匹配 | **⚠破坏 🖥仅服务端 ⛔不幂等**；内部吞异常（畸形配方不该让冲压中断，这是刻意保留的行为） |
| `tryPressTransported(Level, BlockPos)` | 对第一件传送物品执行一次 PRESSING（含手搓步骤 / 独占 recipe，过 automation 过滤） | **⚠破坏 🖥仅服务端 ⛔不幂等**；匹配即消耗 1 个输入（**无论产出是否为空**） |
| `findPressingRecipe(Level, ItemStack)` | 置物台 / 传送带用的按压配方查找 | 顺序：手搓步骤 → 原版 sequenced → L3 独占步骤 → 配方池；返回 `@Nullable` |
| `findEntityHit(Player, Vec3 eye, Vec3 look, double reach)` | 射线找可击中的 `LivingEntity` | 只判定 |

### 4.6 `HandSawItem`

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `executeCut(Level, Player, ItemStack saw)` | 按当前选中的配方切削副手物品**一次**：消耗副手 1 个 + 容器残留、产物入背包、扣锯耐久、播音效 | **⚠破坏 🖥仅服务端 ⛔不幂等** |
| `fellTreeFromBroken(Level, Player, ItemStack saw, BlockPos pos, BlockState brokenState)` | 整树砍伐（`TreeCutter`） | **⚠破坏 🖥仅服务端**；受 `ServerConfig.enableTreeFelling` 开关控制，关闭时等价原版 |
| `canStrip(BlockState, UseOnContext)` | 该方块能否被当斧头剥皮 | 只判定 |
| `stripBlock(Level, Player, ItemStack saw, BlockPos pos, InteractionHand hand)` | 剥皮 / 刮铜 / 去蜡一次 | **⚠破坏 🖥仅服务端**；改世界 + 扣耐久 |
| `switchRecipe(Level, Player, ItemStack saw, ItemStack off)` | 切到下一条切削配方（写 `hand_saw_recipe_index` 组件） | 客户端直接返回 `SUCCESS`（不做任何事）；回到序号 0 时**移除组件**以便堆叠 |

> 另有 `getCuttingRecipes(Level, ItemStack)` 也是 `public static`（三段式：手搓步骤 / 原版 sequenced → CUTTING → 空才退切石），
> 但它不在当初那 40 个的清单里，按"半稳定"对待。

### 4.7 `StirringStaffItem`

| 方法 | 作用 | 注意 |
| --- | --- | --- |
| `broadcastStirParticles(Level, BlockPos, BasinBlockEntity)` | 搅拌粒子包（盆内非空物品） | 客户端调用直接返回 |

> 同类的 `findMatchingRecipe(Level, BasinBlockEntity)` 也是 `public static`（MIXING + 无序合成按管理器全局顺序合并，
> 再兜底自动酿造），同样按"半稳定"对待。

---

## 五、三条红线（写操作）

这三条是**开放的代价**：本模组自己的调用点都在 `if (!level.isClientSide)` 里、都在一次交互里只调一次、
都由调用方扣耐久。开放之后，这些前提**转移到了你身上**。

### 红线 1 · 客户端不调

以下方法内部**没有** `isClientSide` 早退，在客户端调用会造成幽灵方块 / 客户端与服务端状态分裂：

```text
executeDepotProcess  tryPressBasin  tryPressTransported  tryProcessBelt
executeCut           stripBlock     applyToTarget
```

（`finishInject` 只构造返回值、不写世界，客户端调不会改世界，但同样没有意义 —— 一起归到"只在服务端用"。）

写法上就是最常见的那个守卫：

```java
if (level instanceof ServerLevel server && !level.isClientSide) {
    PressHammerItem.tryPressBasin(level, pos);
}
```

> `broadcast*` 系列是另一回事：它们内部已经判了 `ServerLevel`，在客户端调只是什么都不做，不会炸。

### 红线 2 · 不幂等

`finishInject` / `executeDepotProcess` / `tryPressBasin` / `tryPressTransported` / `tryProcessBelt` / `executeCut` / `applyToItemEntity`
的语义都是"**拿走输入、塞回产出**"。同一个 tick 调两次就是两份产出 —— 这不是"多执行一次"，是**复制物品**。

调用方必须保证：一次玩家交互 → 只调一次。典型错误是"在 `useOn` 里调一次，又在 `onUseTick` 里调一次"。

### 红线 3 · 不代管消耗

| 消耗 | 谁负责 | 相关方法 |
| --- | --- | --- |
| 工具耐久 | **调用方** | `damageGun`、`consumeTool`、`saw.hurtAndBreak(...)`、`pointer.hurtAndBreak(...)` |
| 材料消耗 | **调用方** | `consumeTool`（副手工具）、`executeCut`（副手材料） |
| 长按节奏 | **调用方** | `StickyUseSession`（本模组内部的"一次连续会话"判定，未开放） |

不做这三件事的后果很直接：你等于给玩家提供了一个**无耐久、无冷却、无限产出**的加工器。

---

## 六、常见坑速查

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 读枪内流体 NPE | 以为 `getContents` 可能返回 `null` | 它永不返回 `null`；空枪是 `fluid = FluidStack.EMPTY` |
| 两把"一样的枪/碗"不堆叠 | 你绕过 `setContents` 直接 `stack.set(组件, 空内容)` | 用 `setInfusionGunContents` / `setMortarContents`，空内容会移除组件 |
| 加工快了几十倍 | 把 `mortarProcessingTicks` 的结果又乘了一次系数 | 它已经是最终值；只有 0（旧存档）才回落 `default_duration × 系数` |
| 加了 `CAN_BE_AUTOMATED` 过滤后灌注枪行为变了 | 灌注枪**从不**看这个标记 | 照抄 `findFillingRecipe` 的顺序，别自己加过滤 |
| 风箱"选错类型" | 你只看了 `getPriority()` | 先筛 `canProcess` / L3 命中，再比优先级，且配置优先项是 `Integer.MAX_VALUE` |
| 手锯切石序列错乱 | 切石段是"锯木全部不命中"才查的第三段 | 用 `getCuttingRecipes`，别自己拼候选集 |
| 吹掉落物时物品凭空消失 | 旧实现把 `ItemEntity` 当生物无条件打 `affectEntity`（熔炼 4 点、烟熏/洗涤 2 点，而物品只有 5 点 health） | 现在**先判定加工**：加工成功就不挨打；只有"加工不了"才按介质效果烧掉 |
| 一口气把一整组都加工了 | `tools.bellows.process_full_stack = true` | 默认 `false` 是一次一件；要"整组一起"才开这个开关 |
| 单位搞错 | 流体是 **mB**，时长是 **tick** | 20 tick = 1 秒；枪容量 1000 mB = 1 桶 |

---

## 七、一个最小可用的接入示例

需求：装了什么就做点事，没装就什么都不做 —— 不硬依赖、不复制物品、不越权改世界。

```java
package com.example.compat;

import com.alben.createhandmade.api.CreateHandMadeApi;
import com.alben.createhandmade.item.PressHammerItem;
import com.alben.createhandmade.recipe.HandMadeTool;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class HandMadeCompat {

    private static final boolean PRESENT = ModList.get().isLoaded("create_hand_made");

    public static boolean present() {
        return PRESENT;
    }

    /** 只读：这个工具现在能吃哪些研磨配方（已含 L3、已剔除 L2 禁用）。 */
    public static int millingCount(Level level) {
        if (!PRESENT) return 0;
        return CreateHandMadeApi.recipesFor(HandMadeTool.MORTAR, level).size();
    }

    /** 读：某条配方是不是被整合包作者禁掉了。 */
    public static boolean isDisabled(RecipeHolder<?> holder) {
        if (!PRESENT) return false;
        return CreateHandMadeApi.isRecipeDisabled(HandMadeTool.MORTAR, holder.id());
    }

    /** 写：替玩家执行一次冲压 —— 服务端、只调一次；工具耐久由调用方负责。 */
    public static boolean pressOnce(ServerLevel level, BlockPos pos) {
        if (!PRESENT) return false;
        // 一次交互只调一次：调两次就是两份产出（复制物品）。
        return PressHammerItem.tryPressBasin(level, pos);
    }
}
```

要点重复一遍：`PRESENT` 只判一次、读操作随便调、写操作**服务端 + 一次**、消耗自己管。

---

## 八、不对外承诺的部分

下面这些即便 `public`，也**不要**当成 API：

- `com.alben.createhandmade.network` 下的所有 payload / handler —— 包格式随版本变；
- `com.alben.createhandmade.compat.jei` 下的分类类 —— 只保证 JEI 里显示正确；
- `HandMadeRecipePool` / `HandMadeRecipeFilters` 的写接口（`disableFromDataPack` 等）—— 它们是给数据包 / KubeJS 用的内部通道，
  你直接调会造出"没有对应文件、也不被 `/reload` 清理"的脏状态；
- 任何 `mixin` 目标与 `@Redirect` 点 —— 本模组会为了去掉 Mixin 而改成公开 API（历史上就删过 `BasinBlockEntityMixin`），
  依赖 Mixin 的第三方会被动失效。

> 需要新能力时的正确做法：提 issue 说清楚场景，让作者在 `CreateHandMadeApi` 里**新增**一个方法。
> 零星新增不递增 `API_VERSION`，也不会破坏已有调用方；成批的新能力（写操作 / 事件）才会递增。
