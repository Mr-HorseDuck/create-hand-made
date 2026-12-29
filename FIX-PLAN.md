# FIX-PLAN — 0.8.1-hotfix3 → 0.8.1-beta 修复方案（代码级）

配套文档：[BUG-HUNT-REPORT.md](BUG-HUNT-REPORT.md)（问题清单与证据）。本文只讲**怎么改**，每条都给可直接粘贴的代码、三线落点、验证方式。

- 基线：`C:\Users\Colin\Desktop\fabric`（26.1.2-Fly）
- 平行线：`C:\Users\Colin\Desktop\fabric-26.2`、`C:\Users\Colin\Desktop\fabric-26.3`
- 行号以 26.1.2 为准；26.2 的对应文件与 26.1.2 **逐字一致**（drift 审计已确认），26.3 只有 API 形态差异（本文按条标注）

---

## 0. 执行顺序总表

| 批次 | 项 | 改动面 | 风险 | 用户可感知 |
|---|---|---|---|---|
| 一 | F1 背包余量丢弃 | 3 文件 | 极低 | 是（丢件 bug） |
| 一 | F2 耐久附魔标签 | 3 个 json | 极低 | 是（手套能上耐久） |
| 一 | F3 配置跨存档污染 | 1 文件 | 低 | 是 |
| 一 | F4 空序列崩 JEI | 2 文件 | 低 | 否（防坏数据包） |
| 一 | F5 配方池缓存 | 3 文件 | 中（并发） | 是（卡顿） |
| 一 | F6 两个死配置 | 1 新 mixin + 1 删项 | 中 | 是 |
| 二 | F7 风箱介质缓存 | 1 文件 | 中（失效时机） | 是（手持风箱掉帧） |
| 二 | F8 手套镜像滑窗 | 1 文件 | 低 | 是（手套配方） |
| 二 | F9 研钵空配方 | 2 文件 | 低 | 是 |
| 二 | F10 液体层异常吞没 | 1 文件 | 低 | 否（可诊断性） |
| 二 | F11 三线清理 | 26.2/26.3 | 极低 | 否 |
| 三 | F12–F15 逐帧分配 | 6 文件 | 低 | 否（帧时间） |
| 三 | F16 卫生（行尾/死资源/死 lang） | 全仓 | 低（写操作） | 否 |

第一批做完即可发版；二、三批是同一版本内的继续优化，不阻塞。

---

## F1 — `Inventory#add` 把"只装进去一部分"当全成功（P1，丢件）

**证据**：26.1.2 `net.minecraft.world.entity.player.Inventory#add(int, ItemStack)` 字节码 88–101：

```
88: aload_2 / getCount / istore_3(原数量)
...
88: aload_2  getCount
92: iload_3   (原数量)
93: if_icmpge 100      // 剩余 >= 原数量 → false
96: iconst_1           // 剩余 < 原数量 → true（哪怕只装进去 1 个）
```

且 `add` 内部 `stack.setCount(addResource(stack))` —— **余量写回传入的栈**。所以判据必须是"栈是否空了"，不是返回值。

### `src/main/java/com/alben/createhandmade/item/CraftingGloveItem.java:317–326`

```java
        // 给玩家：背包，塞不下就掉在脚下。
        // ★ Inventory#add 在「只装进去一部分」时也返回 true，且把没装进去的余量写回传入的栈
        //   （26.1: addResource 之后 stack.setCount）。所以判据是 result.isEmpty()，不是返回值。
        player.getInventory().add(result);
        if (result.isEmpty()) {
            // 吸收音效（物品直接进背包，这里补一个拾取音）
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2f,
                    1.0f + level.getRandom().nextFloat() * 0.4f);
        } else {
            player.drop(result, false);
        }
```

### `src/main/java/com/alben/createhandmade/item/HandSawItem.java:486–491`

```java
            for (ItemStack result : results) {
                if (result.isEmpty()) continue;
                ItemStack toInsert = result.copy();   // results 的原件后面还要用，别让 add 改掉它
                player.getInventory().add(toInsert);
                if (!toInsert.isEmpty()) {
                    player.drop(toInsert, false);
                }
            }
```

### `src/main/java/com/alben/createhandmade/item/PointerItem.java:437–442`

```java
        tool.shrink(1);
        if (!leftover.isEmpty()) {
            player.getInventory().add(leftover);  // leftover 是 convertInto().create() 出来的新栈，可原地被改
            if (!leftover.isEmpty()) {
                player.drop(leftover, false);
            }
        }
```

> 三线落点：26.2 与 26.1.2 这三处逐字一致（`HandSawItem.java:486–491`、`PointerItem.java:437–442`、`CraftingGloveItem.java:317–326`）；26.3 同位置但 `drop(result, false)` 是 3 参 `drop(result, false, Prediction.SERVER_ONLY)`，改的时候保留 26.3 的 3 参形式。
>
> 验证：创造模式给玩家塞满 36 格后合成 64 件 —— 旧代码一件不掉，新代码掉落 63 件。

---

## F2 — `crafting_glove` 漏进 `enchantable/durability`（P1）

三线的 `data/minecraft/tags/item/enchantable/durability.json` 都是 8 项、独缺手套（已实测）。在 `"create_hand_made:hand_saw"` 后补一行：

```json
{
  "values": [
    "create_hand_made:press_hammer",
    "create_hand_made:pointer",
    "create_hand_made:stirring_staff",
    "create_hand_made:infusion_gun",
    "create_hand_made:mortar",
    "create_hand_made:crusher_mortar",
    "create_hand_made:bellows",
    "create_hand_made:hand_saw",
    "create_hand_made:crafting_glove"
  ]
}
```

> 三线落点：三条线同一路径同一内容，直接三份都补。
> 验证：`/give` 手套 → 附魔台刷出「耐久/经验修补」；`ModItems.java` 里 `.durability(256).enchantable(15)` 才有意义。

---

## F3 — 配置跨存档污染：`clearRemote()` 不回滚（P1）

**现状**：`ServerConfig.java:282–286` `applyFromServer` 直接 `INSTANCE.apply(root)` 并置 `remote = true`；`clearRemote()`（`:288–291`）只把标志置回 false，**值仍是服务器的**。于是"进过服务器 → 回单人存档"会继续吃服务器配置，直到本地 `load()` 再被覆盖（而 `load()` 只在启动时跑）。

### `src/main/java/com/alben/createhandmade/ServerConfig.java`

在 `private static volatile boolean remote;`（`:271`）后加一行：

```java
    /** 进入服务器前的本地值快照（断开时按它回滚）。 */
    private static volatile JsonObject localSnapshot;
```

把 `:282–291` 换成：

```java
    public static void applyFromServer(JsonObject root) {
        if (localSnapshot == null) {
            // toJson() 每次都新建 JsonObject，天然是深拷贝；只在第一次进服时拍快照，
            // 避免「A 服 → B 服」互相覆盖时把 B 服的配置当成「本地值」存下来。
            localSnapshot = INSTANCE.toJson();
        }
        INSTANCE.apply(root);
        remote = true;
        CreateHandMade.LOGGER.debug("Applied {} config keys from the server", root.size());
    }

    /** 断开连接时调用，回到本地配置的语义。 */
    public static void clearRemote() {
        JsonObject snapshot = localSnapshot;
        localSnapshot = null;
        if (snapshot != null) {
            INSTANCE.apply(snapshot);
        }
        remote = false;
    }
```

> 不选"断开时重读磁盘"：客户端主线程做 I/O 会卡，而且 `NONE` 态下 `load()` 会 `save()` 覆写文件（见 `:225`），行为更难预测。
> 三线落点：`ServerConfig.java` 26.1.2 与 26.2 差 10 行（`guidebook.give_on_first_join` 键），26.3 同 26.2；本改动不碰那一段，三线可直接套用。
> 验证：单人存档把 `debug.enable_debug` 设 false → 进一个把它设 true 的服务器 → 日志出现 `[HandMade-Debug]` → 断开 → 日志不再出现。

---

## F4 — 空 `sequence` 让 JEI 崩（P1，需坏数据包）

**根因**：`HandMadeSequencedAssemblyRecipe.baseStepCount()`（`:185–189`）在 `sequence` 为空时 `Math.max(1, 0/loops)` 兜底成 1，但 `sequence()` 仍是空表 → JEI 的 4 处 `sequence().get(i)` 越界。

### `src/main/java/com/alben/createhandmade/recipe/HandMadeSequencedAssemblyRecipe.java`

在 `baseStepCount()` 后加一个安全版本：

```java
    /** 可安全展开的步骤数：空序列返回 0（{@link #baseStepCount()} 的 1 兜底只适合"能推进"的配方）。 */
    public int safeStepCount() {
        List<Recipe<?>> sequence = delegate.sequence();
        if (sequence.isEmpty()) {
            return 0;
        }
        int loops = Math.max(1, delegate.loops());
        return Math.max(1, sequence.size() / loops);
    }
```

同时把 `fromDecoded`（`:78–81`）换成"空序列直接丢弃"：

```java
    private static DataResult<HandMadeSequencedAssemblyRecipe> fromDecoded(SequencedAssemblyRecipe delegate) {
        if (delegate.sequence().isEmpty()) {
            return DataResult.error(() -> "[hand_sequenced_assembly] empty 'sequence' -- recipe dropped, "
                    + "it can never advance");
        }
        warnAboutBadSteps(delegate);
        return DataResult.success(new HandMadeSequencedAssemblyRecipe(delegate));
    }
```

> 丢弃而不是兜底：空序列的配方**永远不可能推进**（`getStepRecipe` 拿不到步骤），留在表里只会让 JEI 崩。`DataResult.error` 在 MapCodec 里只丢这一条配方，不会让整个 `RecipeManager` 加载失败（26.1 对单个配方解码失败是丢弃 + 日志）。

### `src/main/java/com/alben/createhandmade/compat/jei/category/HandSequencedAssemblyCategory.java`

四处 `recipe.baseStepCount()` → `recipe.safeStepCount()`（`:167`、`:203`、`:254`），并在 `draw`（`:198` 起）开头加守卫：

```java
        int seqSize = recipe.safeStepCount();
        if (seqSize == 0) {
            return;
        }
        int steps = Math.min(seqSize, MAX_STEPS);
```

`getTooltip`（`:253`）同理：`int seqSize = recipe.safeStepCount();` 后 `if (seqSize == 0) return;`。

> 三线落点：三线 `HandSequencedAssemblyCategory.java` 逐字一致；`HandMadeSequencedAssemblyRecipe.java` 26.3 只差一段 javadoc（`RecipeLoader` 语义）。
> 验证：放一个 `"sequence": []` 的 `hand_sequenced_assembly` 数据包 → 日志一条 error、JEI 打开不崩、`/reload` 正常。

---

## F5 — 基础配方池无缓存（P1，四条性能项的共同根因）

**症状回顾**：冲压锤每次挥击 3 次全表扫（`PressHammerItem.java:346–349`）；搅拌杖满级一批 32 次（`StirringStaffItem.java:170` 每轮 × `:283–290` 4 次）；手套每次合成排几千条（`CraftingGloveItem.java:341–345`）；`verboseRecipe` 每次调用先拼字符串（`HandMadeRecipePool.java:71–72`）。

### 1) `src/main/java/com/alben/createhandmade/recipe/HandMadeRecipePool.java`

在 `getBaseRecipes`（`:43`）前插入缓存层，原函数体改名 `buildBaseRecipes`：

```java
    /** 池缓存的键：工具 + 过滤表版本 + 配方管理器身份（换世界/换服必换 manager）。 */
    private record PoolKey(HandMadeTool tool, int revision, int managerId) {
    }

    private static final Map<PoolKey, List<RecipeHolder<?>>> POOL_CACHE = new ConcurrentHashMap<>();
    private static final int POOL_CACHE_LIMIT = 64;

    /**
     * 手工工具的候选配方池（带缓存）。
     *
     * <p>失效条件三件套：{@link HandMadeRecipeFilters#revision()}（过滤表增删/数据包重载）、
     * 配方管理器身份（换存档、重开服务器）、工具本身。命中后返回不可变列表 ——
     * 调用方需要排序就自己 {@code new ArrayList<>(...)}（手套就是这么做的）。</p>
     */
    public static List<RecipeHolder<?>> getBaseRecipes(HandMadeTool tool, Level level) {
        return getBaseRecipes(tool, level, Order.GLOBAL);
    }

    public static List<RecipeHolder<?>> getBaseRecipes(HandMadeTool tool, Level level, Order order) {
        if (level == null) {
            return List.of();
        }
        RecipeManager manager = recipeManager(level);
        PoolKey key = new PoolKey(tool, HandMadeRecipeFilters.revision(),
                manager == null ? 0 : System.identityHashCode(manager));
        List<RecipeHolder<?>> cached = POOL_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        List<RecipeHolder<?>> built = buildBaseRecipes(tool, level, order);
        if (POOL_CACHE.size() > POOL_CACHE_LIMIT) {
            POOL_CACHE.clear();          // 与 HandSawRecipeCache 同样的「满了整体清空」策略
        }
        List<RecipeHolder<?>> prior = POOL_CACHE.putIfAbsent(key, built);
        return prior != null ? prior : built;
    }

    /** 候选池的排列顺序。 */
    public enum Order {
        /** 配方管理器的全局顺序，序列组装步骤前置（等价于改造前的 RecipeFinder 顺序）。 */
        GLOBAL,
        /** 按「宽×高」降序 —— 合成手套要「最大配方优先」。 */
        AREA_DESC
    }

    private static List<RecipeHolder<?>> buildBaseRecipes(HandMadeTool tool, Level level, Order order) {
        List<RecipeHolder<?>> base = switch (tool) {
            case PRESS_HAMMER_BASIN -> collectPressHammerBasin(level);
            // …其余 case 原样保留…
        };

        collectExclusiveRecipes(tool, level, base);

        int beforeAppend = base.size();
        base = HandMadeRecipeRegistry.appendExclusive(tool, base);
        int beforeFilter = base.size();
        base.removeIf(holder -> !isSequencedStep(holder)
                && HandMadeRecipeFilters.isDisabled(tool, holder.id().identifier()));
        if (debugVerbose()) {
            verboseRecipe("getBaseRecipes " + tool + ": collected=" + beforeAppend
                    + ", afterExclusive=" + beforeFilter + ", afterL2Filter=" + base.size());
        }
        CreateHandMade.debug("getBaseRecipes {}: {} -> {} (L2 filter {} -> {})",
                tool, beforeAppend, base.size(), beforeFilter, base.size());

        List<RecipeHolder<?>> ordered = order == Order.AREA_DESC
                ? sortedByAreaDesc(base)
                : prioritizeSequencedSteps(base);
        return List.copyOf(ordered);
    }

    private static List<RecipeHolder<?>> sortedByAreaDesc(List<RecipeHolder<?>> base) {
        List<RecipeHolder<?>> copy = new ArrayList<>(base);
        copy.sort((a, b) -> Integer.compare(area(b.value()), area(a.value())));
        return copy;
    }

    /** 配方的「宽×高」；非合成配方记 0（排在最后）。 */
    private static int area(Recipe<?> recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return shaped.getWidth() * shaped.getHeight();
        }
        if (recipe instanceof ShapelessRecipe) {
            return 1;
        }
        return 0;
    }

    /** 详细日志开关（单独抽出来，避免在关掉时先拼字符串）。 */
    private static boolean debugVerbose() {
        try {
            return ServerConfig.INSTANCE.debugVerboseRecipe.get();
        } catch (Throwable ignored) {
            return false;
        }
    }
```

需要的 import：`java.util.concurrent.ConcurrentHashMap`、`java.util.Map`、`net.minecraft.world.item.crafting.ShapedRecipe`、`ShapelessRecipe`。

> ⚠ `AREA_DESC` 与 `GLOBAL` 必须分开缓存键：`PoolKey` 里要补 `order` 字段 —— 见下面"补丁"。
> **补丁**：`PoolKey(HandMadeTool tool, int revision, int managerId, Order order)`。

### 2) `src/main/java/com/alben/createhandmade/item/CraftingGloveItem.java:340–347`

```java
    private static RecipeHolder<?> findRecipe(Level level, CraftingInput input) {
        try {
            // 池已按 (tool, revision, manager, AREA_DESC) 缓存并排好序，这里不再复制/排序。
            for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(
                    HandMadeTool.CRAFTING_GLOVE, level, HandMadeRecipePool.Order.AREA_DESC)) {
                if (matchesGrid(holder.value(), input, level)) return holder;
            }
        } catch (Exception ignored) {
            // 畸形配方不应中断整次合成
        }
        return null;
    }
```

### 3) `src/main/java/com/alben/createhandmade/item/StirringStaffItem.java` — 池提出批量循环

`findMatchingRecipe`（`:283–290` 那段）改成"池外置 + 复用"：

```java
    /** 搅拌的候选池：三种工具类型的并集，按配方管理器的全局顺序合并（带池缓存，一次世界加载只需算一次）。 */
    private static List<RecipeHolder<?>> stirringPool(Level level) {
        return HandMadeRecipePool.mergeInGlobalOrder(level,
                HandMadeRecipePool.getBaseRecipes(HandMadeTool.STIRRING_STAFF, level),
                HandMadeRecipePool.getBaseRecipes(HandMadeTool.STIRRING_STAFF_AUTO_SHAPELESS, level),
                HandMadeRecipePool.getBaseRecipes(HandMadeTool.STIRRING_STAFF_AUTO_BREWING, level));
    }

    @Nullable
    private static RecipeHolder<?> findMatchingRecipe(Level level, BasinBlockEntity basin) {
        return findMatchingRecipe(level, basin, stirringPool(level));
    }

    @Nullable
    private static RecipeHolder<?> findMatchingRecipe(Level level, BasinBlockEntity basin,
                                                     List<RecipeHolder<?>> pool) {
        try {
            BasinInput input = new BasinInput(basin);
            for (RecipeHolder<?> holder : pool) {
                if (BasinRecipeCompat.matches(input, holder.value(), level)) {
                    if (DEBUG_RECIPES) {
                        debugRecipes(basin, "MATCH " + holder.id().identifier() + " (pool=" + pool.size() + ")");
                    }
                    return holder;
                }
            }
        } catch (Exception ignored) {
            // 畸形配方不中断搅拌
        }
        return null;
    }
```

`finishUsingItem`（`:167–176`）里循环外只算一次池：

```java
        int batch = BatchCrafting.batchSize(level, stack);
        List<RecipeHolder<?>> pool = stirringPool(level);   // ★ 循环外算一次
        boolean any = false;
        for (int round = 0; round < batch; round++) {
            RecipeHolder<?> matched = findMatchingRecipe(level, basin, pool);
            if (matched == null || !BasinRecipeCompat.apply(new BasinInput(basin), matched.value(), level)) {
                break;
            }
            basin.notifyChangeOfContents();
            any = true;
        }
```

> 池内容在批量过程中不变（变的只有盆内容），所以复用池是安全的；每轮仍重新 `matches`，符合原注释的意图。

### 4) `PressHammerItem.java:346–349` 与 `CreateHandMadeApi.java:374`

无需改代码 —— `getBaseRecipes` 命中缓存后，`mergeInGlobalOrder` 只剩 1 次全表扫（≈3000 次 identity 查表，微秒级）。若还要更狠，可给 `mergeInGlobalOrder` 加一个 `(revision, managerId) → Map<RecipeHolder,Integer>` 顺序索引；**不建议现在做**，先把缓存落地测一次。

> 三线落点：`HandMadeRecipePool.java` 三线一致（26.3 的 `isSequencedStep` 用 id 前缀判据，见 BUG-HUNT-REPORT 附注），`StirringStaffItem.java` / `CraftingGloveItem.java` 26.2 一致、26.3 有 `Prediction` 差异（与本次改动无关）。
> 验证：`debug.verbose_recipe=true` → 首次使用工具出现一条 `getBaseRecipes …` → 第二次不再出现（缓存命中）；`/reload` 后重新出现（revision 变了）。

---

## F6 — 两个"能改但不生效"的配置（P1）

### 6a `batch_crafting.enchanting_table` → 接线（已验证唯一运行时读点）

证据（26.1.2 merged jar，`javap -p -c net.minecraft.world.inventory.EnchantmentMenu`）：
`getEnchantmentList(RegistryAccess, ItemStack, int, int)` 里 `registry.get(EnchantmentTags.IN_ENCHANTING_TABLE)` → `HolderSet$Named.stream()` → `EnchantmentHelper.selectEnchantment(random, stack, level, stream)`。这就是附魔台取候选的**唯一**路径。

新建 `src/main/java/com/alben/createhandmade/mixin/EnchantingTableGateMixin.java`：

```java
package com.alben.createhandmade.mixin;

import com.alben.createhandmade.enchantment.BatchCraftingSources;

import net.minecraft.core.Holder;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantment;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.stream.Stream;

/**
 * 让 {@code batch_crafting.enchanting_table} 真正生效。
 *
 * <p>26.1 的附魔台只在一处读 {@code minecraft:in_enchanting_table}：
 * {@code EnchantmentMenu#getEnchantmentList} 把 {@code HolderSet$Named#stream()} 直接喂给
 * {@code EnchantmentHelper#selectEnchantment}。这里把这个流包一层过滤器 ——
 * 开关关掉时剔除「批量加工」附魔，其余附魔原样通过。</p>
 */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantingTableGateMixin {

    @ModifyArg(
            method = "getEnchantmentList",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;"
                            + "selectEnchantment(Lnet/minecraft/util/RandomSource;"
                            + "Lnet/minecraft/world/item/ItemStack;ILjava/util/stream/Stream;)Ljava/util/List;"),
            index = 3)
    private Stream<Holder<Enchantment>> createHandMade$gateBatchCrafting(Stream<Holder<Enchantment>> candidates) {
        return BatchCraftingSources.gateOnEnchantingTable(candidates);
    }
}
```

新建 `src/main/java/com/alben/createhandmade/enchantment/BatchCraftingSources.java`：

```java
package com.alben.createhandmade.enchantment;

import java.util.stream.Stream;

import com.alben.createhandmade.ServerConfig;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;

/** 「批量加工」附魔的各个来源开关（附魔台 / 村民交易 / 宝箱）。 */
public final class BatchCraftingSources {

    /** 本模组的「批量加工」附魔 id。 */
    public static final Identifier BATCH_CRAFTING =
            Identifier.fromNamespaceAndPath("create_hand_made", "batch_crafting");

    private BatchCraftingSources() {
    }

    /** 附魔台候选流放行/剔除。 */
    public static Stream<Holder<Enchantment>> gateOnEnchantingTable(Stream<Holder<Enchantment>> candidates) {
        if (enabled(ServerConfig.INSTANCE.batchCraftingEnchantingTable.get())) {
            return candidates;
        }
        return candidates.filter(holder -> !isBatchCrafting(holder));
    }

    private static boolean enabled(boolean configValue) {
        return configValue;
    }

    private static boolean isBatchCrafting(Holder<Enchantment> holder) {
        return holder.unwrapKey()
                .map(key -> key.location().equals(BATCH_CRAFTING))
                .orElse(false);
    }
}
```

在 `src/main/resources/create_hand_made.mixins.json` 的 `"mixins"` 数组里加 `"EnchantingTableGateMixin"` —— 注意这是**服务端也要加载**的 mixin（附魔台在服务端逻辑里），必须放 `"mixins"` 而不是 `"client"`。

### 6b `batch_crafting.villager_trades` → 建议删掉这个配置项

证据（26.1.2）：`EnchantmentTags.TRADEABLE` 只出现在 `net.minecraft.world.item.trading.VillagerTrades.bootstrap(BootstrapContext)` —— 也就是**注册/引导阶段**就把 `HolderSet` 烘进 `VillagerTrade` 数据里，运行时的"抽哪条附魔"代码里没有任何 tag 读点。要接这个开关只能拦 `HolderGetter.get(TagKey)` 或 `HolderSet$Named.stream()` 这类核心路径，收益远小于风险。

因此：把 `ServerConfig.java:186–188`（`batchCraftingVillagerTrades`）连同 `lang/en_us.json` / `lang/zh_cn.json` 的对应键一起删掉，README/手册改成"想禁用就用数据包覆盖 `minecraft:tradeable` 标签"。**这比留一个不生效的开关诚实。**

> 如果用户坚持保留开关：在 F6a 的框架上加第二个 mixin 到 `HolderSet$Named.stream()`（`key() == EnchantmentTags.TRADEABLE` 时过滤），但那会影响所有读取该 tag 的代码，必须实机回归村民繁殖/图书管理员交易 —— 单独排期，不并入本批。

---

## F7 — 风箱介质解析每帧全扫（P1）

`resolveAll`（`bellows/BellowsMediaRegistry.java:372–411`）每次遍历 `DATA_ENTRIES`（≈194 条 selector），而 `isMedia`（`:363`）每帧被 `client/BellowsItemModel.java:209` 与 `mixin/client/ItemInHandRendererMixin.java:91` 各调一次。

```java
    /** 介质解析结果的版本号：数据包重载 / 自动发现 / 覆盖表变化时 +1。 */
    private static final AtomicInteger MEDIA_REVISION = new AtomicInteger();
    private static final Map<MediaKey, List<Identifier>> MEDIA_CACHE = new ConcurrentHashMap<>();
    private static volatile int mediaCacheRevision = -1;

    private record MediaKey(Item item, List<String> overrides, boolean vanillaOnly, int revision) {
    }

    public static List<Identifier> resolveAll(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        return resolveAll(stack.getItem());
    }

    /** 单个物品的介质类型（带缓存；调用频率高的渲染/手持判定都走这里）。 */
    public static List<Identifier> resolveAll(Item item) {
        List<String> overrides = ServerConfig.INSTANCE.bellowsTypeOverrides.get();
        boolean vanillaOnly = vanillaFanOnly();
        int revision = MEDIA_REVISION.get();
        if (revision != mediaCacheRevision) {
            MEDIA_CACHE.clear();
            mediaCacheRevision = revision;
        }
        MediaKey key = new MediaKey(item, overrides, vanillaOnly, revision);
        List<Identifier> cached = MEDIA_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        List<Identifier> computed = List.copyOf(computeResolveAll(item));
        MEDIA_CACHE.putIfAbsent(key, computed);
        return computed;
    }

    /** 原 resolveAll 的循环体（改名，入参换成 Item）。 */
    private static LinkedHashSet<Identifier> computeResolveAll(Item item) {
        // …原 :376–411 的 4 个来源收集 + 三道过滤，原样搬过来…
    }
```

`MEDIA_REVISION.incrementAndGet()` 的调用点：`reloadData(...)`（`:28` 的监听器入口）、`autoDiscover()` 结尾（`:296` 后）、`clearDataPack` 之类清表处。

> `.get()` 读 `StringListValue` 每次返回内部 List —— 若要更省，把 `overrides` 换成它的 `hashCode()`（同时把 `MEDIA_REVISION` 在配置重载时 +1）。
> 三线落点：`BellowsMediaRegistry.java` 26.2/26.3 与 26.1.2 有 187 行差异（0.8.1 新增内容一致），改动落在同一函数上，直接套。
> 验证：装一个第三方鼓风扩展（如 Create: Dragons Plus）→ 手持风箱 F3 看帧时间；`/reload` 后介质变化立即生效。

---

## F8 — 手套镜像模式不做滑窗（P2，用户可感知）

`recipe/HandMadeCraftingGloveRecipe.java:200–217`：`acceptMirrored` 分支直接 `pattern.matches(input)`，位置固定；非镜像分支才滑窗。

`ShapedRecipePattern` 在 26.1 有公开访问器（已 javap 确认）：`width()`、`height()`、`ingredients() : List<Optional<Ingredient>>`、`matches(CraftingInput)`。所以两条模式可以合并成一条滑窗 + 可选的列翻转：

```java
    @Override
    public boolean matches(CraftingInput input, Level level) {
        int width = getWidth();
        int height = getHeight();
        if (input.width() < width || input.height() < height) {
            return false;
        }
        for (int offsetX = 0; offsetX <= input.width() - width; offsetX++) {
            for (int offsetY = 0; offsetY <= input.height() - height; offsetY++) {
                if (matchesAt(input, offsetX, offsetY, false)) {
                    return true;
                }
                if (acceptMirrored && matchesAt(input, offsetX, offsetY, true)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 在 (offsetX, offsetY) 处逐格比对；{@code mirrored} 时把列序左右翻转。 */
    private boolean matchesAt(CraftingInput input, int offsetX, int offsetY, boolean mirrored) {
        int width = getWidth();
        int height = getHeight();
        // ① 窗口外的格子必须为空（与 MechanicalCraftingRecipe 的写法一致）
        for (int x = 0; x < input.width(); x++) {
            for (int y = 0; y < input.height(); y++) {
                boolean inside = x >= offsetX && x < offsetX + width
                        && y >= offsetY && y < offsetY + height;
                if (!inside && !input.getItem(x, y).isEmpty()) {
                    return false;
                }
            }
        }
        // ② 窗口内逐格比对
        for (int x = 0; x < width; x++) {
            int srcX = mirrored ? width - 1 - x : x;
            for (int y = 0; y < height; y++) {
                Ingredient ingredient = patternIngredients.get(y * width + srcX).orElse(null);
                ItemStack stack = input.getItem(offsetX + x, offsetY + y);
                if (ingredient == null) {
                    if (!stack.isEmpty()) {
                        return false;
                    }
                } else if (!ingredient.test(stack)) {
                    return false;
                }
            }
        }
        return true;
    }
```

构造器里多存一个字段（`pattern.ingredients()` 是不可变列表，直接引用即可）：

```java
    private final List<Optional<Ingredient>> patternIngredients;
```

> 现有 `matchesAt(input, offsetX, offsetY)` 是 2 参版 —— 改 3 参并把 `acceptMirrored` 分支并进来，避免两套逻辑。
> 三线落点：`HandMadeCraftingGloveRecipe.java` 只有 26.1.2 有（0.8.1 新增，26.2/26.3 同步补过，三线一致）。
> 验证：`crafting_glove_recipe` 写一个不对称 3×3（如拼出 L 形）→ 镜像摆放 + 网格错位一格都应匹配。

---

## F9 — 研钵：没配方仍然扣内容 / 掉耐久（P2）

`item/MortarItem.java:188–200` 与 `item/CrusherMortarItem.java:136–148`：先 `shrink` 内容、`hurtAndBreak`，之后才判断"没有匹配配方"。修法是把"有没有配方"提到扣料之前：

```java
        RecipeHolder<?> matched = findRecipe(level, contents);   // 现有查找方法
        if (matched == null) {
            return HandMadeResult.NO_RECIPE;                     // ★ 放在 shrink / hurtAndBreak 之前
        }
        // …之后的扣料、产物、ToolUseEvents.post 保持原样…
```

> 实现时按现场变量名调整（`contents` / `held` 等）；关键是**顺序**，不要保留"先扣后判"。
> 三线落点：26.3 的这两个文件有 `drop(..., Prediction.SERVER_ONLY)` 差异，改动不涉及那一行。

---

## F10 — 液体层渲染把异常吞成"消失"（P2，可诊断性）

`client/FluidLayerRenderer.java` 的 `submit(...)` 里 `catch (Throwable t) { return; }`：任何真实错误都表现为"液体层静默消失"，60 次/秒。

```java
    private static boolean warned;

    // …
    } catch (RuntimeException ex) {
        if (!warned) {
            warned = true;
            CreateHandMade.LOGGER.warn("Fluid layer render failed; the fluid overlay will be hidden", ex);
        }
        return;
    }
```

> 不要 `catch (Throwable)`：`OutOfMemoryError` / `LinkageError` 这类必须原样抛出，否则 wait 现象更难查。

---

## F11 — 26.2 / 26.3 的同步清理（P2）

| 文件 | 改动 |
|---|---|
| `compat/jei/CreateHandMadeJEI.java`（26.2 `:23,:24,:34,:42`、26.3 同） | 删 4 行死 import：`HandMadeRecipePool`、`HandMadeTool`、`net.minecraft.client.Minecraft`、`net.minecraft.world.level.Level` |
| `bellows/BellowsFanTypeNames.java`（26.2 `:69`） | 删那行英文注释，三线统一（注释已在别处说明 `Language.has`） |
| `assets/create_hand_made/items/crafting_glove.json`（三线） | 去掉 UTF-8 BOM（实测无功能影响，纯一致性） |
| `assets/create_hand_made/models/item/crafting_glove.json:2`（三线） | `"item/handheld"` → `"minecraft:item/handheld"` |
| `data/minecraft/tags/item/enchantable/{durability,fire_aspect,mining,sharp_weapon,weapon}.json`（三线） | 补 `"replace": false` |
| `data/create_hand_made/recipe/byproduct_test.json`（三线） | 移到 `src/test/resources/` 或改名为 `byproduct_test.json.disabled`，避免测试配方随正式包发布 |
| `item/ModCreativeModeTabs.java:41`（三线） | 注释"附魔台不出"与数据相反 → 改成"默认进附魔台（可用 batch_crafting.enchanting_table 关掉）" |

---

## F12–F15 — 逐帧分配（P2，第三批）

- **F12** `client/FixedItemRenderer.java:42`、`client/MortarItemModel.java:363`：`submit` 里每帧 `new ItemStackRenderState()` → 改成渲染器实例字段，只在 `argument`（含组件）变化时 `updateForTopItem`。
- **F13** 四处模型的 `new Matrix4f(this.transformation)…`（`BellowsItemModel.java:120,145`、`HandSawItemModel.java:133,155,167`、`MortarItemModel.java:151,166,184,203`、`StirringStaffItemModel.java:131`）→ 实例字段 + `set(...)`。
- **F14** `compat/jei/category/BasinSlots.java:109–111` 每帧 `new Matrix3x2f(graphics.pose())` + `new ManualBlockRenderState(...)` → 复用一个 `Matrix3x2f` 字段 `set(...)`。
- **F15** `compat/jei/category/sequenced/{HandMadeAssemblySubCategory.java:112, BellowsAssemblySubCategory.java:108}`：`GuiGameElement.of(new ItemStack(...)).at(...)` 在 scale=1 时等价于 `graphics.item(stack, x, y)`，但要多付 `ItemTransformRenderKey` 构造函数里一次 `appendItemLayers` 解析 → 直接改 `graphics.item(...)`，顺手把每帧 `new ItemStack` 提到静态字段。

---

## F16 — 卫生（写操作，需用户点头）

1. `.gitattributes`：`*.java text eol=lf` + `* text=auto`，然后 `git add --renormalize .` 一次性归一化（当前 26.1.2 有 67 CRLF / 151 LF，任何朴素 diff 都会产生成百上千行假差异）。
2. 删 26.2/26.3 各 6 个 Patchouli 死资源（`assets/create_hand_made/patchouli_books/handbook/{en_us,zh_cn}/{categories/mods.json,entries/mods/121n.json,entries/tools/crafting_glove.json}`）。
3. 删 4 个无引用 lang 键（`book.` 前缀残留，按 `BUG-HUNT-REPORT.md` 表 D 的清单）。
4. 补 `lang/zh_cn.json` 缺的两个键（`create_hand_made.configuration.common` / `.server`），或者把 en_us 的对应键一起删 —— 选前者（以下是配置界面标题用的，留着更稳）。

---

## 附：撤回的三条"疑似问题"（不要改）

| 曾报 | 为什么不是问题 |
|---|---|
| `CraftingGloveItem.java:309` `held.stack.shrink(1)` 未 copy 就改 | `held.stack` 是置物台 BE 自己持有的可变栈，原地改完 `setHeldItem` 回写就是正确写法；外面没有别名 |
| 手锯客户端 `hasCuttingRecipes` 恒 true | `HandSawItem.java:515–533` 的 javadoc 写明了这是**有意**的乐观放行（"客户端多播一次动画远好于吞掉一次右键"），真正结算在服务端 |
| JEI 序列页两处 `GuiGameElement.of()` 显存泄漏 | `GuiItemRenderBuilder.render` 在 `scale==1 && 无旋转` 时走 `graphics.item()` 2D 分支，不建 `GpuTexture`；两处都没调 `.scale()` |

---

## 附：提交与验证流程（三线一致）

```powershell
# 每条线
cd C:\Users\Colin\Desktop\fabric            # 分别为 fabric / fabric-26.2 / fabric-26.3
# 1) 改代码（本文各条）
# 2) 编译
mc_gradle build
# 3) 只提交显式列出的文件
git add src/main/java/... src/main/resources/...
git commit -F $env:TEMP\msg.txt             # PS 5.1: -Encoding ASCII
git push
```

版本号：`gradle.properties` 的 `mod_version` → `0.8.1-beta`（本轮修复曾一度按 `0.8.2` 构建，定版回到 `0.8.1-beta`）（前缀保留 `create_hand_made-mc{ver}-`），并在三线的 `RELEASE-*.md` 里各补一段"修了什么"。

回归清单（每线各跑一遍）：

1. 手套 3×3 合成 + 背包满时余量掉落（F1）
2. 附魔台刷出「耐久」给手套（F2）
3. 进服/退服配置回滚（F3）
4. `/reload` 后配方池重建、JEI 不崩（F4/F5）
5. 附魔台 `batch_crafting.enchanting_table=false` → 不再刷出批量加工（F6a）
6. 手持风箱 F3 帧时间、`/reload` 后介质生效（F7）
7. 手套镜像/错位摆放匹配（F8）
8. 研钵空配方不掉料（F9）
