# BUG-HUNT-REPORT — create_hand_made 0.8.1-hotfix3 全量审查

审查日期：2026-12-27　基线：`C:\Users\Colin\Desktop\fabric`（26.1.2 线）HEAD `9a4e5ea`，`mod_version=0.8.1-hotfix3`
适用范围：三条线（26.1.2 / 26.2 / 26.3）。除特别标注「仅 26.x 线」的条目外，缺陷在三条线上代码形状一致。

---

## 0. 方法与核验口径

- **8 个只读切片并行审查**：配方层、9 件工具（物品层）、JEI + 客户端渲染 + mixin、api/network/ServerConfig/enchantment、三线漂移、资源与数据完整性、通用核心（bellows/config/组件/codec）、性能热路径。
- **每条 P0/P1 都由我二次核验**，手段是 `javap` 反编译真实 jar（Create Fly 26.1.2-6.0.9-4 / 26.3-6.0.9-3、loom 的 `minecraft-merged.jar`）+ 源码复读，不采信子智能体的单方结论。
- **本轮共推翻 6 条误报**（见 §2），其中 5 条是子智能体报的 P0。**因此本报告 P0 数为 0**：当前代码里没有「不修就崩/就坏档」的缺陷。
- 级别定义：**P0** 崩溃/坏档/必然失效；**P1** 功能静默失效、数据丢失、可感知的性能退化；**P2** 健壮性、卫生、可维护性。

统计：**P0 = 0　P1 = 11　P2 = 38**（去重合并后）。

---

## 1. P1 清单（建议本轮全修）

### 1.1 配置与网络

| # | 位置 | 症状 | 修法 |
|---|---|---|---|
| P1-1 | `src/main/java/com/alben/createhandmade/ServerConfig.java:282-291` | `clearRemote()` 只把 `remote` 置 false，**不回滚已套用的远程值**。`ClientPayloadHandler.java:68` 已在 DISCONNECT 调用它，但 `load()` 全程只在 `CreateHandMade.java:62` 启动时执行一次，于是**先进服务器、后退回单人存档，单人档会继续吃服务器配置**；若此时打开配置界面保存，脏值被写进本地 `server.json` 落盘 | `clearRemote()` 里远程值全部还原为磁盘值的快照（进服时保存一份 `Value` 快照，断开时整表回填） |
| P1-2 | `ServerConfig.java:181` | `batchCraftingEnchantingTable` **全工程零读取点**（唯一出现处就是声明本身）。`minecraft:enchantment/in_enchanting_table` 标签恒定生效，配置界面能改、`server.json` 能改，运行时无效果 | 在附魔台确定性判定处读该开关；或删掉配置项 + 对应 lang 键（README 宣称"可分别开关"必须与实现一致） |
| P1-3 | `ServerConfig.java:187` | `batchCraftingVillagerTrades` 同上，`tradeable` 标签恒定生效。对照：`batchCraftingChestLoot` 在 `BatchCraftingLoot.java:116` 是正常读取的 | 同上（村民交易可用 `TradeOfferHelper` / 交易列表构建处判定） |

### 1.2 物品 / 交互

| # | 位置 | 症状 | 修法 |
|---|---|---|---|
| P1-4 | `item/CraftingGloveItem.java:319`、`item/HandSawItem.java:488`、`item/PointerItem.java:439` | 三处都是 `if (!player.getInventory().add(stack)) player.drop(...)`。**已核验 `Inventory.add(int, ItemStack)` 字节码（merged jar 偏移 88-101）：返回 `stack.getCount() < oldCount`，即"只要装进去一部分就返回 true"** ⇒ 背包只剩 1 格空位时，装进去的那部分留下、**剩下的被静默丢弃**（既不进背包也不掉落） | 改成 `add(...)` 后判 `if (!stack.isEmpty()) drop(stack)`（`add` 会把剩余量写回传入栈） |
| P1-5 | `data/minecraft/tags/item/enchantable/durability.json` | 该标签列了 8 件物品，**唯独漏了 `create_hand_made:crafting_glove`**，而 `ModItems.java` 里手套是 `.durability(256).enchantable(15)`。后果：耐久/经验修补/坚固类附魔对手套不可用 | 补 `"create_hand_made:crafting_glove"` 进该标签（三条线同改；26.2/26.3 同样列了 8 件） |
| P1-6 | `compat/jei/category/HandSequencedAssemblyCategory.java:171,229,264,286` + `recipe/HandMadeSequencedAssemblyRecipe.java:185-189` | `baseStepCount()` 兜底 `Math.max(1, sequence.size()/loops)`，**序列为空时返回 1 而 `sequence()` 是空表**，四处 `recipe.sequence().get(i)` 直接 `IndexOutOfBoundsException`。`warnAboutBadSteps()` 第 89-91 行遇空表只是 `return`，既不修也不丢弃该配方 ⇒ 只要某个数据包写出 `"sequence": []`，**打开该配方的 JEI 页就崩渲染线程**（服务端不崩，进世界不崩，只在 JEI 布局/绘制时爆） | 四处统一 `Math.min(recipe.sequence().size(), MAX_STEPS)`；`warnAboutBadSteps` 空表分支 `LOGGER.warn` 后仍在 `fromDecoded` 里 `DataResult.error`（丢弃该配方），两条一起做才彻底 |

### 1.3 性能（都是"每次交互/每帧"级别的乘数，非偶发）

| # | 位置 | 症状 | 修法 |
|---|---|---|---|
| P1-7 | `bellows/BellowsMediaRegistry.java:363` → `:372-411`；调用点 `client/BellowsItemModel.java:209`、`mixin/client/ItemInHandRendererMixin.java:91` | `isMedia()` 直接 `!resolveAll(stack).isEmpty()`，而 `resolveAll` 每次线性遍历 `DATA_ENTRIES`（数据包实测 194 条 selector，每条 `matchesSelector` 都做 `Identifier.tryParse` + 注册表 `getOptional`）+ 两个桶循环 + `ensureAutoDiscovered()`。**这两个调用点都在每帧的渲染路径上** ⇒ 手持/展示风箱物品时每帧约 194 次 parse + 数百个临时对象 | 按 `Item` 身份做 `ConcurrentHashMap` 缓存 `resolveAll` 结果，用数据包重载 + `ServerConfig` 变更做失效版本号（现成的 `HandMadeRecipeFilters.revision()` 模式） |
| P1-8 | `item/PressHammerItem.java:346-349` → `recipe/HandMadeRecipePool.java:43,410-419,126-146` | `getBaseRecipes()` **完全没有缓存**：每次挥击构造 3 个配方池（`PRESS_HAMMER_BASIN` / `PRESS_HAMMER_AUTO_SQUARE` 各一次 `for (RecipeHolder<?> h : manager.getRecipes())` 全表扫），`mergeInGlobalOrder()` 再扫第三遍。整合包 N≈3000 时约 9k 次迭代/挥击；`CreateHandMadeApi.java:374` 同源 | 基础池按 `(tool, HandMadeRecipeFilters.revision())` 缓存，合并结果只算一次 |
| P1-9 | `item/StirringStaffItem.java:283-288`；调用点 `:114`（`use`）、`:166-177`（批量循环） | `findMatchingRecipe()` 每轮新建 3 个池 + `mergeInGlobalOrder` 第 4 次全表扫 + `new BasinInput(basin)`。满级批量 **8 轮 × 4 次全表扫 = 一次长按 32 次全表扫** | 池提出批量循环外（循环里只有盆内容变），并按 revision 缓存 |
| P1-10 | `item/CraftingGloveItem.java:341-345` | 每次合成都 `new ArrayList<>(getBaseRecipes(CRAFTING_GLOVE, level))` 再 `candidates.sort(...)`。手套收录全部合成配方（整合包数千条）⇒ 每次合成数千次迭代 + 一次数千元素排序 | 缓存"已排序"的列表（revision 驱动），与 P1-8/P1-9 共用同一套缓存 |
| P1-11 | `recipe/HandMadeRecipePool.java:71-72`（拼接）与 `:79-87`（开关判断） | `verboseRecipe("getBaseRecipes " + tool + ": collected=" + beforeAppend + ...)` 的字符串拼接**发生在 `debugVerboseRecipe.get()` 判断之前**，debug 关闭也照拼。它本身很便宜，但乘在 P1-8/9/10 的每一次配方查询上 | 先判开关再拼接，或改用 `:73` 那种 `debug("getBaseRecipes {}: {}", ...)` 延迟格式化 |

---

## 2. 被推翻的误报（6 条，重要：别再重复查）

| 原判 | 位置 | 驳回证据 |
|---|---|---|
| P0 ×2 | `compat/jei/category/sequenced/HandMadeAssemblySubCategory.java:112`、`BellowsAssemblySubCategory.java:108` | `GuiGameElement$GuiItemRenderBuilder.render` 字节码：偏移 4-6 `scale > 1 → ifgt 115`；偏移 13-33 三个旋转角任一非 0 → 同样跳 115；**scale==1 且无旋转走 45-63 的 `graphics.item(key.stack, x, y)` 纯 2D 路径**，不构造 `ItemTransformRenderState`、不进 `ItemTransformElementRenderer.prepare`、不 `GpuTexture.create`。构造器 `GuiRenderBuilder()` 默认 `scale = 1.0f`，这两处全程没调 `.scale()`/`.rotate()` ⇒ **无显存泄漏**。剩下的是每帧 ≤5 次 `new ItemStack` + builder + `ItemTransformRenderKey` 构造里那次**结果没人读**的 `appendItemLayers`，约 0.05-0.3% 帧预算 → 已降级为 P2-12 |
| P0 | `item/InfusionGunItem.java`（"整摞复制"） | `GenericItemFilling.fillItem(Level,int,ItemStack,FluidStack)` 两条路径都只拿单件、只扣 1：玻璃瓶路径偏移 89-101 `toFill.setAmount(required)` → `availableFluid.decrement` → `stack.shrink(1)`；通用路径偏移 102-207 `stack.copyWithCount(1)` → `insert` → `stack.shrink(1)` → 返回 `getContainer()`。我们传 `stack.copy()`，shrink 落在副本上，返回值恒为单件 ⇒ **不会复制** |
| P0 | `item/HandSawItem.java:480`（"缺客户端早退"） | `executeCut(Level,Player,ItemStack,boolean)` 第 435-437 行就是 `if (level.isClientSide()) return HandMadeResult.CLIENT_SIDE;`；全文件调用点只有 `:341-342`（外层已判 `!level.isClientSide()`）和 `:480`（同一受保护方法内）⇒ 客户端不结算 |
| P1 | `recipe/HandMadeRecipePool.java:95-96` vs 26.3 `:98-101`（"前缀判据未经验证，可能静默失效"） | Create Fly 26.3 `SequencedAssemblyRecipe$SequencedAssemblyRecipeMapCodec.decode` 偏移 494-543：`AllRecipeTypes.SEQUENCED_ASSEMBLY.toString()` → `Identifier.parse` →（`idGenerator.incrementAndGet()` + 产物 `item` 的 `getPath()`）`makeConcatWithConstants` → `Identifier.withSuffix(...)`；`lambda$decode$9` 偏移 60-76 再 `withSuffix(String.valueOf(results.size()))` → `RecipeLoader.addRecipe(id, recipe)`。**生成的 id 就是 `create:sequenced_assembly<N>_<item><K>`**，前缀判据与 26.1 的 `GENERATE_RECIPES` 身份比对等价，不是漏同步 |
| P1 | `item/HandSawItem.java:283,524-532`（"客户端 `hasCuttingRecipes` 恒 true 造成双端分叉"） | 第 515-522 行 javadoc 明确写着这是**有意的乐观放行**（"客户端多播一次动画远好于吞掉一次右键"，真正结算在服务端）。设计如此，不是缺陷 → 降为 P2-12 同类"注释与实现一致性"观察 |
| P1 | `item/InfusionGunItem.java` 与 3 处 `Inventory.add` 同型 | 全仓 `getInventory().add(` 只有 3 处（`CraftingGloveItem:319`、`HandSawItem:488`、`PointerItem:439`），灌枪不在其中 |

---

## 3. P2 清单

### 3.1 正确性 / 健壮性

| # | 位置 | 症状 | 修法 |
|---|---|---|---|
| P2-1 | `recipe/HandMadeCraftingGloveRecipe.java:202-204` | `acceptMirrored` 分支只调 `pattern.matches(input)`，要求网格尺寸与图案**恰好相等**；镜像形状放在更大的网格里永远合不成 | 镜像分支也走滑窗 `matchesAt`（把我们已有的非镜像逻辑镜像后复用） |
| P2-2 | `recipe/HandMadeStonecuttingRecipe.java:37-39` | `recipeBookCategory()` 返回 `null`。当前没有 `display` 所以不触发，一旦给配方加 display 就是 NPE | 返回 `RecipeBookCategories.STONECUTTER` |
| P2-3 | `recipe/HandMadeSequencedAssemblyRecipe.java:143-145` | `getSerializer()` 每次调用新建一个 serializer 实例 | 改 `HandMadeRecipeTypes.HAND_SEQUENCED_ASSEMBLY.getSerializer()` |
| P2-4 | `recipe/HandMadeRecipeFilters.java:23,30-32` | `revision++` 非原子（数据包重载 + 运行时禁用可能并发） | 改 `AtomicInteger.incrementAndGet()` |
| P2-5 | `item/MortarItem.java:188`、`item/CrusherMortarItem.java:142-144` | `next.shrink(1)` 早于 `current = next.copyWithCount(1)`：先改后拷，顺序颠倒（当前依赖下一行不读原 count 才没炸） | 先 `copyWithCount(1)` 再 `shrink(1)` |
| P2-6 | `item/MortarItem.java:199-200` | 没有匹配配方时仍然 `remove(MORTAR_CONTENTS)` + `hurtAndBreak`（白扣内容、白耗耐久） | 配方为 null 时直接返回 `NO_RECIPE`，不动物品 |
| P2-7 | `item/CraftingGloveItem.java:309` | `held.stack.shrink(1)` 直接改玩家手持栈，未先 copy（与其他三处 copy 后 shrink 的写法不一致，且此处若后续抛异常会吞掉玩家的物品） | 与 P1-4 一起统一为"copy → 操作 → 结算" |
| P2-8 | `item/BellowsItem.java:1111-1115` | `processWith(...)` 收到 `copyWithCount(consumed)`，未裁到 1（当前靠上游恒为 1 才正确） | 显式 `copyWithCount(1)` |
| P2-9 | `item/MortarContents` 的 `CODEC` | count=0 的栈编码会失败（当前 `EMPTY` 路径靠 `ItemStack.EMPTY` 提前返回规避） | codec 加 `xmap` 兜底，或明确 `count >= 1` 前置断言 |
| P2-10 | `bellows/BellowsMediaRegistry.java:291` | `AUTO_MAP = Map.copyOf(frozenItems)` 与 `reloadData(entries.values())` 传入 `HashMap.values()` ⇒ 丢"先出现者胜"的确定顺序，自动发现结果随 JVM 迭代顺序漂移 | 冻结成 `LinkedHashMap` 再 `Collections.unmodifiableMap` |
| P2-11 | `bellows/BellowsMediaRegistry.java:300-304` | `ensureAutoDiscovered()` 用 `AUTO_MAP.isEmpty()` 兼作"已初始化"哨兵 ⇒ 发现结果为空时每次调用都重跑一遍发现 | 改用独立 `volatile boolean` 哨兵 |
| P2-12 | `bellows/BellowsMediaRegistry.java:747-755` | `rules()` 五个字段非原子发布（读到新 `push_strength` + 旧 `ignite` 的组合） | 打包成不可变 record 一次替换 |
| P2-13 | `bellows/BellowsFanTypeNames.java:3,70` | 通用包里的类引用客户端专属 `net.minecraft.client.resources.language`（26.1.2 是 `I18n.exists`）。**当前唯一调用链在客户端**（`HandSequencedAssemblyCategory.java:320`），所以不会在专用服务器炸，但这是"common 引 client"的结构隐患 | 把 `has()` 换成不依赖客户端类的等价写法，或加 `Dist` 断言 |
| P2-14 | `api/CreateHandMadeApi.java:399-406` | `usePointerOnDepot(...)` 不做任何目标/手持校验，恒返回成功（无 C2S 入口，故只是 API 契约说谎） | 加 `acceptsHeldItem` 判定并返回 `INVALID_TARGET` |
| P2-15 | `client/FluidLayerRenderer.java`（`submit` 内） | 每帧 `catch (Throwable t) { return; }` 把真实异常吞成"液体层消失"，60 次/秒的静默失败点 | 收窄到预期异常类型，其余 `LOGGER.warn` 去重一次 |
| P2-16 | `client/HandSawItemModel.java:99,258` | `FELL_START_TICK`（`Map<UUID,Integer>`）只在"该帧未在砍树"时清理，UUID 反复进出会留残条（单人会话有界） | 断线事件 + `disconnect` 时 `clear()` |
| P2-17 | `compat/jei/category/animations/GuiItemCache.java:47-58` | 缓存键是 `(Item, scale, padding, rot)`，**数据组件不在键里**；同物品不同组件（研钵内料、灌枪流体）会共用先到者的贴图 | key 加 `DataComponentPatch`，或加 `builder(Item, float)` 重载并在 javadoc 写死"只接受组件无关栈" |
| P2-18 | `compat/jei/category/BellowsExclusiveCategory.java:124-132` | `exclusiveFanTypes()` 只按配方里出现的 `fan_type` 建类别；介质表与流体表都为空时仍 `addSlot` 出**零 ingredient 槽** | 两个来源皆空时不加槽，或塞占位物品 + tooltip"未知介质" |
| P2-19 | `compat/jei/CreateHandMadeJEI.java:303-310` | 配方重载时 19 个类别、28 个 `IRecipeType` 全量重建，无 revision 缓存（只在进世界/`/reload` 发生，不是每帧也不是每次开 JEI） | 若首次打开 JEI 有卡顿再按 revision 缓存 |

### 3.2 性能（P2：可感知但不改也不会坏）

| # | 位置 | 症状 | 修法 |
|---|---|---|---|
| P2-20 | `item/HandSawItem.java:185` | `syncHudData` 每服务端 tick 每玩家 `off.copyWithCount(1)`（含组件表），在变化检查**之前**；20 人 ≈ 400 次复制/秒 | 先比 `getItem()` + `getComponents()`，确认要推才复制 |
| P2-21 | `item/CraftingGloveItem.java:436-443` | 每个非空格位一个 `PressParticlesPacket`，再对 64 格内每玩家各发一次 ⇒ 3×3 合成最多 9×P 个包 | 合成后发一个带列表的包 |
| P2-22 | `item/StirringStaffItem.java:224-231`、`:240-267` | 每 4 tick 广播 `StirringStatePacket` + `stacks.add(s.copy())`（盆内最多 9 件）；无人在范围内时也照样复制 | 范围内无玩家时跳过复制（发送频率本身合理） |
| P2-23 | `client/FixedItemRenderer.java:42`、`client/MortarItemModel.java:363` | `submit(...)` 里每帧 `new ItemStackRenderState()`，并重做完整模型解析 | 在实例上持字段，仅在 `argument` 变化时更新 |
| P2-24 | `client/BellowsItemModel.java:120,145`、`HandSawItemModel.java:133,155,167`、`MortarItemModel.java:151,166,184,203`、`StirringStaffItemModel.java:131` | `update()` 每帧 `new Matrix4f(this.transformation)`（每渲染物品 2-3 个 × 64 B） | 复用字段 + `set(...)` |
| P2-25 | `compat/jei/category/BasinSlots.java:109-111` | 每帧每页 `new Matrix3x2f(graphics.pose())` + `new ManualBlockRenderState(...)`（贴图侧没问题，`ManualBlockRenderer` 用静态 `Deque<GpuTexture>` 池） | 复用 `Matrix3x2f` 字段 |
| P2-26 | `client/HandSawHudRenderer.java` | 每帧固定 ≤36 格 × (`blitSprite` + `graphics.item` + `itemDecorations`) = ≤108 次 GUI 状态提交；产物 >36 时 `drawIndicator` 每帧 `Component.translatable(...).getString()` | 按 `(outputs.size(), index)` 缓存滑动窗口与 `+N` 文案（revision 驱动） |
| P2-27 | `compat/jei/category/animations/GuiItemCache.java:51` + 4 个调用点 | 每帧 ≤7 次 `new Key(...)`，且 `AnimatedCraftingGloveDepot.java:52`、`HandSawCategory.java:144`、`HandSawStonecuttingCategory.java:174` 仅为取 `Item` 而 `new ItemStack(...)` | 加 `builder(Item, float)` 重载，省掉包装（`BUILDERS` 无淘汰但 key 空间受字面量参数约束，有界） |
| P2-28 | `compat/jei/category/sequenced/*.java:112` / `:108` | 见 §2：无泄漏，但每帧 ≤5 次 builder + 一次无人读取的 `appendItemLayers` | 直接 `graphics.item(new ItemStack(...), x, y)`，与 2D 分支字节级等价 |

### 3.3 资源 / 卫生

| # | 位置 | 症状 | 修法 |
|---|---|---|---|
| P2-29 | `assets/create_hand_made/models/item/crafting_glove.json:2` | `"parent": "item/handheld"` 未写命名空间（按 `minecraft:` 解析，功能正常），与其余 11 个模型写法不一致 | 改 `"minecraft:item/handheld"` |
| P2-30 | `assets/create_hand_made/items/crafting_glove.json:1` | 文件带 UTF-8 BOM。**已实测证伪影响**：Gson 2.10.1 / 2.13.2 / 2.14.0 都能跳过，无功能问题 | 去掉 BOM 保持一致性 |
| P2-31 | `assets/create_hand_made/lang/zh_cn.json` | 缺 `create_hand_made.configuration.common` / `.server` 两键（en_us 有，代码里零引用） | 补翻译，或把 en_us 里对应键一并删掉 |
| P2-32 | `data/minecraft/tags/item/enchantable/{durability,fire_aspect,mining,sharp_weapon,weapon}.json` | 没写 `"replace"`（省略时默认 false，**行为正确**），与另外 3 个写了 `"replace": false` 的标签不一致 | 补齐 `"replace": false` |
| P2-33 | `data/create_hand_made/recipe/byproduct_test.json` | 测试配方跟着正式包发布：`minecraft:stick` 经手锯+冲压产出 `minecraft:torch`，带 0.1 羽毛 / 0.03 线 / 0.05 纸副产物 | 移出主资源集，或改成默认禁用的内置数据包 |
| P2-34 | `item/ModCreativeModeTabs.java:41` | 注释写"附魔本身是宝藏附魔（附魔台不出）"，与 `in_enchanting_table` 标签、`README.md:374`、配置默认值 `true` 全部相反 | 修注释（数据是对的） |
| P2-35 | `compat/jei/CreateHandMadeJEI.java`（仅 26.2/26.3） | 各多 4 个死 import：`HandMadeRecipePool`、`HandMadeTool`、`client.Minecraft`、`world.level.Level`。同一修复在 26.1.2 是 `4e1ef36`，26.2/26.3 只落了方法体没落删 import | 删 4 行（无 checkstyle，纯噪音） |
| P2-36 | `bellows/BellowsFanTypeNames.java:70`（仅 26.2） | 保留 `// 26.2 removed I18n.exists; Language.has is the equivalent check.`，26.3 删了 | 三线统一（建议中文注释） |
| P2-37 | 26.2 / 26.3 各 6 个 patchouli 死资源 | `categories/mods.json`、`entries/mods/121n.json`、`entries/tools/crafting_glove.json`（各 en_us/zh_cn），两线都没有 `book.json`，Patchouli 不加载整棵树 | 随时可删（各约 1-2 KB） |
| P2-38 | 全仓库 | 行尾 CRLF/LF 混用：26.1.2 为 67 CRLF / 151 LF，26.2 为 123/50，26.3 为 160/14。本轮 24 个"差文件"里 0 个是纯空白差异，但混用已威胁三线 diff 的可核查性 | 加 `.gitattributes`（`*.java text eol=lf`）+ 一次 `git add --renormalize`（写操作，需单独授权） |

---

## 4. 假阳性白名单（已确认健康，别再翻）

- **三线实质等价**：220 个文本路径中 148 个三条线完全一致；24 个差异文件全部可归因于 6 类刻意差异（手册整体下线、26.3 mixin 改名 + `EntityAccessor`、`RecipeLoader` 取代 `GENERATE_RECIPES`、版本元数据、死资源、行尾）。三线 jar 的 mtime（17:27:52 / 17:27:56 / 17:28:01）均晚于该线最新源码 ⇒ hotfix3 三条线都编译通过，无断链。
- **显存泄漏（历史事故）已无残留**：所有 `GuiGameElement.of(` 站点要么走 `GuiItemCache`（key 稳定、贴图有界），要么走 scale==1 的 2D 分支（不建贴图）；`ManualBlockRenderState` 走静态池；`ManualBlockRenderer` 用 `MAX=6` 的 `Deque<GpuTexture>` 复用。
- **`HandSawItem.getCuttingRecipes`（`:627-657`）是健康的**：revision 键的 `ConcurrentHashMap`，上限 `CUTTING_CACHE_MAX = 512`，双重检查 `synchronized` 只在 revision 变化时进入，不在命中路径上。
- **手锯 HUD 是推模式**：`HandSawRecipeCache` 只在副手签名变化时填充，`HandSawHudRenderer.render` 每帧零配方查询、循环内零分配。
- **配置读取是免费的**：`ServerConfig.Value.get()`（`ServerConfig.java:307-309`）就是一次字段读，客户端模型里每帧 `.get()` 没问题，不要改。
- **`StickyUseSession` 安全**：4 张按侧拆的 `ConcurrentHashMap`，键 `(UUID, Item, InteractionHand)` 不含 `ItemStack`，`pruneIfLarge` 有 `size() > 64` 门控。
- **客户端搅拌状态安全**：`ClientStirringState.activePositions()` 每 tick 迭代时剪枝，空闲返回共享 `List.of()`；`StirringAnimation.tick()` 空列表立刻返回。
- **没有 BlockEntity ticker、没有 tick 期的 `getEntities`/`betweenClosed` 扫描、没有每 tick 网络包**：唯一高频流量是 `StirringStaffItem.java:224` 每 4 tick 的状态包。
- **配方匹配全在交互路径上，不在 tick 上**（`onUseTick` 从不调 `getBaseRecipes`，见 `CrusherMortarItem.java:70` 注释）。
- **mixin 有效性**：`GuiGraphicsExtractorAccessor` 的 `@Accessor("guiRenderState")` 与 merged jar 的 `private final GuiRenderState guiRenderState` 一致；`ItemInHandRendererMixin` 目标描述符实测一致；`required:true` + `defaultRequire:1` ⇒ 目标缺失硬失败，不静默失效。
- **dist 安全**：全仓只有 `CreateHandMadeClient` 引用 `client/` 与 `compat/jei/`，`jei_mod_plugin` 与 `client` 是独立 entrypoint。
- **图形状态平衡**：`pushMatrix/popMatrix` 仅 3 个文件使用（手套 3/3、序列组装 3/3、`AnimatedHandTool` 4/4），逐方法成对，早退都在 `pushMatrix` 之前；全仓零 `nextStratum/pauseScissor/enableScissor`。
- **静态表无界增长**：`ModJeiTypes.EXCLUSIVE_TYPES`、`ClientStirringState.ACTIVE`、`GuiItemCache.BUILDERS` 均受字面量/淘汰约束。
- **资源五层对齐**：注册 10 物品 ↔ 10 个 `items/*.json` ↔ 12 个 `models/item/*.json` ↔ 12 张 `textures/item/*.png` ↔ 全部 lang 名 100% 对齐；5 个自定义 model type 与 `ItemModels.ID_MAPPER` 双向零差集；无悬空引用、无紫色方块风险。
- **配方格式全绿**：14 个配方的 `type` 全部可解析；8 个组装步骤按族专属必填字段逐个校验（`infusion_gun`→`result` 单数、`pointer`→`target`+`ingredient`、`fan_type`→bellows、`press_hammer_depot`→pressing、`hand_saw`→cutting）全部正确；`$result` 均在索引 0。
- **26.2/26.3 资源缺失自洽**：各 70 个资源文件、缺 43 个（39 patchouli + 4 handbook），与"handbook 整条下线"一致，无悬空引用、无死 lang 键。

---

## 5. 建议修复顺序

**第一批（低风险、高收益，约半天）**
1. P1-4（3 处 `Inventory.add` 起步判定）+ P2-7：一起改成"copy → 操作 → 剩余判空掉落"。
2. P1-5（耐久标签，一行）、P1-2/P1-3（两个死配置：接线或删项）、P1-6（序列空表两处守卫 + 丢弃坏配方）。
3. P1-11（`verboseRecipe` 先判开关）+ P1-8/P1-9/P1-10（基础池按 revision 缓存）——同一个缓存改动能一次性吃掉 4 条性能项，并且让后续性能测量变干净。
4. P2-35/P2-36/P2-29/P2-30/P2-33（26.2/26.3 死 import、注释、模型 parent、BOM、测试配方）。

**第二批（需要设计判断）**
5. P1-7（`resolveAll` 缓存 + 失效机制）——唯一动到渲染每帧路径的性能项，收益最大但要小心失效时机。
6. P1-1（`clearRemote` 快照回滚）——配置系统的语义变更，建议连 P2-12 的原子发布一起做。
7. P2-1（手套镜像滑窗）、P2-2、P2-6（研钵空配方）、P2-5、P2-8。

**第三批（可选/卫生）**
8. §3.2 剩余分配类（P2-20～P2-28）、§3.3 剩余卫生项、P2-38 的 `.gitattributes`（写操作，需授权）。

**验证建议**：P1-7/P1-8/P1-9/P1-10 改完后，用 `/debug` 打开 `debug.verbose_recipe` 对同一次挥击/搅拌/合成采样一次，对比 `getBaseRecipes` 的耗时由毫秒级降到微秒级即可确认；P1-4 用"背包只剩 1 格空位时合成 64 件产物"的用例复现前后差异。

---

*本报告为只读审查产物：未修改任何源码、未运行 gradle、未做 git 写操作。所有行号对应 2026-12-27 的三线 working tree（26.1.2 HEAD `9a4e5ea` / 26.2 `afc0efe` / 26.3 `cb3c7bc`）。*
