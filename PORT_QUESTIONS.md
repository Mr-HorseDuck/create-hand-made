## [port-emi-kubejs] 构建级问题（不属我可改的文件，需 lead 处理）

1. **EMI 在 Fabric 上必须走 `emi` entrypoint，注解扫描无效。**
   `EmiAgnosFabric.getPluginsAgnos()` 的字节码是 `FabricLoader.getInstance().getEntrypointContainers("emi", EmiPlugin.class)`；
   `@dev.emi.emi.api.EmiEntrypoint`（javap：无 `@Retention`，即 CLASS）在 Fabric 侧完全不被读取。
   `src/main/resources/fabric.mod.json` 的 `entrypoints` 目前只有 main / client / jei_mod_plugin / modmenu，
   需补：`"emi": ["com.alben.createhandmade.compat.emi.CreateHandMadeEMI"]`。
   （EMI jar 自带的 fabric.mod.json 里 `"emi": ["dev.emi.emi.EmiFabric"]` 就是这个机制的先例。）

2. **build.gradle 里 EMI / KubeJS / Rhino 用的是裸 `compileOnly`，Fabric 侧要改成 `modCompileOnly`。**
   Modrinth 与 maven.latvian.dev 发布的这两个 jar 是 intermediary 名（javap 可见 `net.minecraft.class_2960` 等），
   而 loom 只对 `modImplementation`/`modCompileOnly` 等 `mod*` 配置做 remap，裸 `compileOnly` 会
   让 javac 报 `cannot find symbol: class class_2960`。即：`compileOnly "maven.modrinth:emi:..."` →
   `modCompileOnly`（如需运行时调试再加 `modRuntimeOnly`），kubejs/rhino 同理。
   佐证：`~/.gradle/caches/fabric-loom/` 下没有任何 remapped mods 产物。

## [port-bellows] 构建级/跨分片问题（不属我可改的文件，需 lead 处理）

1. **`BellowsMediaEvents.register()` 必须由主初始化器显式调用。**
   全名：`com.alben.createhandmade.bellows.BellowsMediaEvents.register()`（`public static synchronized void`，幂等）。
   建议放在 `CreateHandMade` 的 `ClientModInitializer`/`ModInitializer` 的 `onInitialize` 里（与其它分片的 register 调用并列）。
   类底部的 `static { register(); }` 只是兜底：JVM 只在类被「首次主动使用」时才执行静态块，若无人引用该类就不会触发，
   所以不能靠它来代替显式调用。

2. **`Config` 的两个访问器形状被本分片依赖，请 Config 分片保持等价 API。**
   `BellowsMediaRegistry` 里两处：
   - 第 268 行 `if (Config.INSTANCE.debugEnabled.get())` → 需要 `get()` 返回 `boolean`/`Boolean`；
   - 第 634 行 `raw = Config.INSTANCE.bellowsTypeOverrides.get();` → `raw` 声明为 `List<? extends String>`。
   Fabric 侧若换成 Catnip/自定义 `ConfigValue<T>`，请保留 `INSTANCE` 单例 + `debugEnabled` / `bellowsTypeOverrides` 字段名与无参 `get()`。
   形状若变化，改动只涉及这两行，通知我即可。

3. **`recipe/HandMadeRecipeLoader.onAddReloadListener(AddReloadListenerEvent)` 需要同样的转换（不属我文件）。**
   该文件仍 import `net.minecraftforge.event.AddReloadListenerEvent`，应由 recipe 分片改成
   `ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener((IdentifiableResourceReloadListener) ...)`，
   否则整个项目仍有一处 Forge 依赖导致编译失败。

4. **语义提示（与 Forge 一致，非阻塞）：** Fabric 的 `SERVER_DATA` 资源重载监听器只在存在逻辑服务端时运行
   （专用服务端 + 集成服/单人/LAN 房主）。连他人服务器的纯客户端不填充 `AUTO_MAP` —— 这一点与 Forge 的
   `AddReloadListenerEvent` 行为相同，未做额外处理。若有客户端侧（GUI/配方展示）依赖 `resolve()`，需要走网络同步。

## [port-jei] 跨分片契约变更（recipe 包需同步，不属我可改的文件）

1. **`IAssemblyRecipe.getJEISubCategory()` 的返回类型在 create-fabric 6.0.8 变了。**
   - Forge 版（基线 8bc11dc）：`Supplier<Supplier<SequencedAssemblySubCategory>>`
   - Fabric 版：`com.simibubi.create.compat.recipeViewerCommon.SequencedAssemblySubCategoryType`
     （record，源码证实：`record SequencedAssemblySubCategoryType(Supplier<Supplier<JeiSequencedAssemblySubCategory>> jei,
      Supplier<Supplier<ReiSequencedAssemblySubCategory>> rei, Supplier<Supplier<EmiSequencedAssemblySubCategory>> emi)`）
   受影响文件（recipe 分片）：`recipe/HandMadeAssemblyRecipe.java` 第 77 行附近、`recipe/type/HandMadeRecipes.java`（各 override）。
   建议改法（本工程只做 JEI，REI/EMI 槽位给永不调用的空 supplier，避免引入 REI/EMI 类引用）：

   ```java
   private static final SequencedAssemblySubCategoryType JEI_ONLY =
           new SequencedAssemblySubCategoryType(
                   () -> HandMadeAssemblySubCategory::new,
                   () -> () -> null,   // 本工程未做 REI 兼容
                   () -> () -> null);  // 本工程未做 EMI 兼容

   @Override
   public SequencedAssemblySubCategoryType getJEISubCategory() {
       return JEI_ONLY;            // 风箱步骤同理，换 BellowsAssemblySubCategory::new
   }
   ```
   注意该方法在 interface 里**不是 default**（`SequencedAssemblySubCategoryType getJEISubCategory();`），
   所有 implements IAssemblyRecipe 的配方类都必须 override，否则编译报 abstract 未实现。
   同时 `import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;`
   全工程已不存在 —— 该基类 Fabric 侧叫 `JeiSequencedAssemblySubCategory`（我已在本包 3 个文件改完）。

2. **若 recipe 包也用到 `net.minecraftforge.fluids.FluidType.BUCKET_VOLUME`（1000 mB）：**
   porting_lib 的 `FluidStack`/`FluidType` **都没有** `BUCKET_VOLUME`。Fabric 等价常量是
   `net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants.BUCKET`，但量纲不同：= **81000**（droplet），
   即 «1 mB = 81 droplet»。若原代码是 `new FluidStack(fluid, amount * FluidType.BUCKET_VOLUME)`
   需整体换算，不能只换常量名（否则体积缩成 1/81）。我在 JEI 包里是构造
   `new FluidStack(fluid, FluidConstants.BUCKET)` 表示「一桶」，与 create-fabric 自身写法一致。

3. **JEI 包现在的流体落法（供 recipe 分片对齐参考，非要求）：**
   `catalyst.addIngredient(FabricTypes.FLUID_STACK, CreateRecipeCategory.toJei(new FluidStack(fluid, FluidConstants.BUCKET)))`
   —— `mezz.jei.api.forge.ForgeTypes` 在 Fabric 版 JEI 中不存在，对应 `mezz.jei.api.fabric.constants.FabricTypes`。
## [port-network] 需要 lead 接线 / 行为差异（本分片文件已改完）

1. **`ModParticleTypes.register()` 由有参改为无参**（原 `register(IEventBus)`）。
   全名：`com.alben.createhandmade.particle.ModParticleTypes.register()`（幂等）。
   `CreateHandMade.java` 第 47 行现在是 `ModParticleTypes.register(modEventBus)`，需删掉实参。

2. **客户端侧两处必须调用（顺序敏感）：**
   1) `com.alben.createhandmade.network.ModNetwork.registerClientListener()` —— 内部即
      `CHANNEL.initClientListener()`（`ClientPlayNetworking.registerGlobalReceiver`），必须最先；
   2) `com.alben.createhandmade.particle.ModParticleTypes.registerClientFactories()` ——
      `ParticleFactoryRegistry.getInstance().register(BELLOWS_AIR, Provider::new)`。
   服务端侧不要调这两者。

3. **协议版本握手被移除（行为差异，非阻塞）。** Forge 版 `ModNetwork.PROTOCOL_VERSION = "3"` +
   `NetworkRegistry.newSimpleChannel(..., version, clientAccepted, serverAccepted)` 会让版本不符的客户端
   连不上；`me.pepperbell.simplenetworking.SimpleChannel` 没有版本握手，通道名 `create_hand_made:main`
   只表示「同一个通道」。后果：老客户端收到 id 0..6 之外/解不出的包时按 simplenetworking 的默认行为丢弃或抛包异常
   （由 `ClientPlayNetworking` 处理），不会像 Forge 那样在登录阶段被拒。若需要严格的协议闸门，
   得在 `ServerPlayConnectionEvents.JOIN` 里手工校验一个 C2S 握手包 —— 本次未做。

4. **`includes`/`CustomPacketPayload` 细节：** 全部 7 个包都是 S2C，服务端只 `initServerListener()`
   注册通道接收器（当前没有 C2S 包，map 为空），客户端只 `initClientListener()` 注册 S2C 解码表。
   客户端不需要 `ServerPlayNetworking`。

5. **`PointerItem.java:212` 的 `PacketDistributor.TRACKING_CHUNK`** 已有对位方法：
   `com.alben.createhandmade.network.ModNetwork.sendToTracking(ServerLevel, BlockPos, SimplePacketBase)`
   （另有 `sendToTracking(Entity, ...)`、`sendToWorld(ServerLevel, ...)`）。其余 `PLAYER`/`NEAR`/`ALL`
   分别对应 `sendToPlayer` / `sendToNear` / `broadcast`。

## [port-client] 客户端 / 命令 / 手册：语义差异与 lead 接线

### 1. `IItemDecorator` 的对位目标是 `GuiGraphics`，不是 `ItemRenderer`（与 PORTING_GUIDE 第 73 行不一致）
`PORTING_GUIDE.md` 第 73 行写「Mixin `ItemRenderer` 渲染后钩子」，那是从 26.x 参考机抄的（那份 mixin 用
`SubmitNodeCollector`）。**1.20.1 的 `net.minecraft.client.renderer.entity.ItemRenderer`（obf `fpw`）里根本没有
`renderGuiItemDecorations`** —— 全类只有 `renderStatic/render/getModel/renderModelLists/getCompassFoilBuffer*/
getArmorFoilBuffer/renderQuadList/hasAnimatedTexture/getItemModelShaper`。
物品栏 / 快捷栏 / HUD 槽位的装饰实际由 `net.minecraft.client.gui.GuiGraphics#renderItemDecorations` 负责
（Forge 1.20.1 也是把 `IItemDecorator` 的调用点 patch 在这里）。
→ 我打在 `GuiGraphics#renderItemDecorations(Font,ItemStack,int,int,String)` 的 TAIL，只挂 5 参重载
（4 参重载内部转调 5 参），因此 HUD 槽位与容器槽位都被覆盖且只画一次。建议把 guide 第 73 行改成 `GuiGraphics`。

### 2. `Entity#getPersistentData()` 用 Entity mixin 补（新增 `PersistentDataHolder`）
1.20.1 无 `getPersistentData()`。`addAdditionalSaveData`/`readAdditionalSaveData` **只声明在 `Entity`**，
`Player`/`ServerPlayer` 都没覆写，往子类注入会 method-not-found，所以 mixin 目标是 `Entity`。
数据键 `create_hand_made:data`，随实体 NBT 保存 → 语义与 Forge 版一致（按玩家、随存档、每存档每人一次）。
备选方案（若评审不喜欢全局 Entity mixin）：加 Porting Lib `entity` 模块，用
`io.github.fabricators_of_create.porting_lib.entity.extensions.EntityExtensions#getCustomData()`，二选一即可。

### 3. 流体染色 API 语义差异
Forge `IClientFluidTypeExtensions.of(fluid).getTintColor(stack)` → Fabric
`FluidVariantRendering.getColor(FluidVariant.of(fluid))`（Transfer API，已在 compileClasspath 上）。
差异：`FluidVariant.of(Fluid)` 不带 NBT，染色只看流体类型，不区分「同种流体不同 NBT」（如药水）。
灌注枪只存单一流体，可接受。Porting Lib `fluids` 模块**不含**任何客户端着色 API（29 个类全查过）。

### 4. `PointerHighlightClient.onClientTick` 签名变更（唯一一处）
`TickEvent.ClientTickEvent` 类型不存在，`onClientTick(TickEvent.ClientTickEvent)` 无法保留，
改为无参 `onClientTick()`，唯一调用点是 `register()` 里的 `ClientTickEvents.END_CLIENT_TICK` lambda。
`ClientStates.StirAnimation.onClientTick` / `Reset.onLoggingOut` 同理（这两个原本就是 public static 的内部类方法）。

### 5. `PlayerEvent.Clone` → `ServerPlayerEvents.COPY_FROM` 的搬运责任
Forge 版「已赠送」标记跟着玩家 NBT 自动复制；现在它在我们自己的数据块里，`COPY_FROM` 里**显式**
从旧 player 搬到新 player，再做 `if (!alive) return; tryGive(...)`（`alive` == 旧版 `!isWasDeath()`）。

### 6. lead 接线清单
- 客户端（`CreateHandMadeClient`）：
  `com.alben.createhandmade.client.HandSawHudRenderer.register()`
  `com.alben.createhandmade.client.ClientStates.register()`
  `com.alben.createhandmade.client.PointerHighlightClient.register()`
  Mixin 两个（`ItemInHandRendererMixin` / `GuiGraphicsDecorationsMixin`）**不需要** register，靠 mixins.json 加载。
- 通用/服务端（`CreateHandMade`）：
  `com.alben.createhandmade.command.HandMadeCommands.register()`
  `com.alben.createhandmade.guidebook.GuideBookGiver.register()`
  全部 `register()` 幂等（内部 `registered` 布尔）。
- **`CreateHandMadeClient.java:47` 必须删**：`event.register(ModItems.INFUSION_GUN.get(), new HandRenderHandlers.InfusionGunDecorator());`
  （Forge `RegisterItemDecorationsEvent`，Fabric 无此事件；装饰已由 `GuiGraphicsDecorationsMixin` 接管。
  `InfusionGunDecorator` 类名保留，但已是纯静态持有类，不再实现 `IItemDecorator`。）

## [port-core] 入口/注册/API 分片（本分片文件已改完，需 lead 接线与跨分片配合）

1. **`IFluidHandler` 在 porting_lib 2.3.13 没有对位接口；`FluidTank` 不能当返回类型用。**
   `io.github.fabricators_of_create.porting_lib.transfer.fluid.FluidTank` 是
   `SingleVariantStorage<FluidVariant>` 的**具体子类**（javap 证实），只能当"我方容器"实现，
   不能当"查询别人的流体能力"的返回类型。Fabric 对位是
   `net.fabricmc.fabric.api.transfer.v1.storage.Storage<FluidVariant>`（`FluidStorage.SIDED.find(...)` 的返回类型）。
   因此 `CreateHandMadeApi.fluidHandlerAt(Level, BlockPos)` 的返回类型取 `@Nullable Storage<FluidVariant>`；
   `InfusionGunItem.getFluidHandler` 必须同步改成该返回类型（items 分片）。
   **量纲提醒**：porting_lib `FluidStack.amount` 是 `long`，1 mB = 81 droplet（同 port-jei 段第 2 条），
   `drain/fill` 的 amount 换算必须整体走，不能只换常量名。

2. **`ItemHandlerHelper` 存在但功能被砍过，不能照 Forge 版当"万能搬运工"用。**
   `io.github.fabricators_of_create.porting_lib.transfer.item.ItemHandlerHelper` 的静态方法只有
   `canItemStacksStack` / `copyStackWithSize` / `growCopy` / `giveItemToPlayer`（两个重载）——
   **没有** `insertItem` / `extractItem`。物品搬移要直接走
   `SlottedStackStorage#insertSlot(int, ItemVariant, long, TransactionContext)` /
   `#extractSlot(int, ItemVariant, long, TransactionContext)`（`getSlotCount()` 取代 `getSlots()`）。
   受影响：items 分片的 `MortarItem` / `CrusherMortarItem` / `InfusionGunItem`。

3. **`ItemAttributeModifierEvent` 无对位，属性数值已迁到静态方法，但调用方不在我文件范围内。**
   新 API（public static，已实现）：
   `com.alben.createhandmade.registry.ModRegistries.ItemAttributes.modifiersFor(ItemStack, EquipmentSlot)`
   → 返回 `Multimap<Attribute, AttributeModifier>`，只对 MAINHAND/OFFHAND 返回非空（原逻辑逐字保留，UUID 与数值不变）。
   **需 items 分片**在 5 个工具类（`PressHammerItem`/`PointerItem`/`StirringStaffItem`/`HandSawItem`，以及需要的话 `MortarItem` 系）
   覆写 `public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot)`，
   把 `super.getDefaultAttributeModifiers(slot)` 与 `modifiersFor(stack, slot)` **合并**（Forge 原语义是追加不是替换）。
   不接则属性**静默失效**（不报编译错）。

4. **`RegisterItemDecorationsEvent` 无对位，需 client 分片 Mixin。**
   原 `CreateHandMadeClient.onRegisterItemDecorations` 已移除（lead 指示该文件由 port-client 分片负责）。
   灌注枪 HUD 流体角标应改在 `ItemRenderer` 的 Mixin 里直接对 `ModItems.INFUSION_GUN` 绘制；
   装饰器实例仍可取 `item/contents` 与 `client/HandRenderHandlers` 里现成的。不接则**静默消失**。

5. **`HandMadeToolUsedEvent` 不再是 Forge 事件（公开 API 破坏性变更，务必写进 release notes）。**
   整个 classpath 不含 `net.minecraftforge.eventbus`，故该类改为纯数据对象（类名/构造器/五个访问器/`isCancelable()` 签名不变）。
   投递通道：
   ```java
   ToolUseEvents.TOOL_USED.register(event -> { ... });   // Event<Listener>，可按 Identifier 注册
   ```
   第三方从 `@SubscribeEvent` 迁到上面的写法即可；`ToolUseEvents.post(...)` 的 12 处既有调用点无改动。

6. **`modmenu` 是裸 `compileOnly`，模组代码不能直接引用 `ModMenuApi`。**
   与既有 EMI/KubeJS 结论同因：裸配置不 remap，jar 里是 intermediary 名（`class_437` 等），
   javac 会报 `cannot find symbol`。配置界面只能放 compat 分片且该文件必须存在：
   `com.alben.createhandmade.compat.modmenu.CreateHandMadeModMenu`（`fabric.mod.json` 已指认，
   当前类**不存在** → 装了 ModMenu 的客户端会在启动时报 entrypoint 找不到，需尽快补上）。
   该文件应实现 `ModMenuApi#getModConfigScreenFactory()` 并返回 `ConfigScreens.create(parent)`。

7. **已由本分片完成的接线（供 lead 汇总，避免重复调用）。**
   `CreateHandMade.onInitialize()` 现按此顺序执行：
   `ForgeConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.SERVER, Config.SPEC)` →
   `ModRegistries.CreativeTabs.register()` → `ModItems.register()` → `ModParticleTypes.register()` →
   `ModNetwork.register()` → `ModRegistries.Enchantments.register()` → `HandMadeRecipeTypes.register()` →
   `BellowsMediaEvents.register()` → `ServerLifecycleEvents.SERVER_STARTING` 监听 → `REGISTRATE.register()`。
   **仍未接线（客户端侧，需 lead 在 port-client 收尾时处理）**：
   `ModNetwork.registerClientListener()`（必须最先）与 `ModParticleTypes.registerClientFactories()`，
   两者都是服务端不该调用的。

---

## [port-items] item 包 16 个文件的移植遗留（Fabric 1.20.1）

1. **`InfusionGunItem`: `ForgeEventFactory.fireFluidPlaceBlockEvent` 无 Fabric 等价物。**
   原 Forge 走 `FluidPlaceBlockEvent` 让保护类 mod 改写/拒绝放置的方块状态。Fabric 侧没有该事件总线，
   现退化为「直接用源方块状态放置」（`BlockState hookedState = sourceState;`），保护逻辑只剩
   代码里的 `player.mayInteract(level, target)`。如需完整保护语义，需要另写 Fabric 事件/权限检查。

2. **`PressHammerItem`: `LivingKnockBackEvent` 在 Porting Lib 无等价物。**
   改用 `LivingEntityEvents.KNOCKBACK_STRENGTH`，其签名为
   `double onLivingEntityTakeKnockback(double strength, Player attacker)`。
   代价：回调拿不到「被打的目标实体」，因此无法按目标 UUID 查 `CHARGE_TARGET`
   （改为按 attacker UUID 反查，标记本身只在 `player.attack()` 同步调用期间存在，语义等价），
   并且不能在该回调里移除标记（交给 `releaseUsing` 的 finally / 窗口过期校验）。
   若后续发现蓄力击退会被其它来源的击退误触发，需要在 Forge 侧行为上再对齐。

3. **`BellowsItem`: `Entity#getPersistentData()` 无等价物。**
   原实现用 Forge 的持久化 NBT 记录「本 tick 已对该实体应用过的鼓风类型」。Fabric/Porting Lib
   没有 `getPersistentData`，改为静态 `Map<Entity, Set<ResourceLocation>> FAN_APPLIED_THIS_TICK`
   + `ServerTickEvents.END_SERVER_TICK` 每 tick 清空。行为等价（原本就按 tick 幂等），
   但表在服务端内存里，不随实体卸载清理（实体引用会被下一次 clear 丢掉）。

4. **单位变更：`InfusionGunContents.capacity()` / `amount()` 现在是 droplet（1 mB = 81 droplet）。**
   唯一换算点在 `InfusionGunContents.capacityMb()` ↔ `capacity()`；tooltip/提示用 `amountMb()`。
   **需要 api 分片跟进**：`api/CreateHandMadeApi.java:310-312` 的 `infusionGunCapacity()`
   直接 `return InfusionGunContents.capacity();`，其 javadoc 仍写「（mB）」，实际返回 droplet，
   建议改为 `return InfusionGunContents.capacityMb();`（或改注释）。

5. **属性修饰：Forge `ItemAttributeModifierEvent` → `ModRegistries.ItemAttributes.modifiersFor(...)`。**
   已在 `PressHammerItem` / `PointerItem` / `StirringStaffItem` / `HandSawItem` 覆写
   `getDefaultAttributeModifiers(EquipmentSlot)` 并把 `modifiersFor(new ItemStack(this), slot)`
   **并入** `super` 的返回值（追加语义）。`BellowsItem` / `InfusionGunItem` 在 `modifiersFor` 里
   没有条目，故未覆写（覆写也是空操作）。

6. **配方泛型不匹配（跨分片契约）：** create-fabric 的 `FillingRecipe` / `PressingRecipe` /
   `ItemApplicationRecipe` 都是 `ProcessingRecipe<net.minecraft.world.Container>`，
   而 `recipe/HandMadeRecipeTypes.TOOL_RECIPE` 声明为
   `RecipeType<ProcessingRecipe<RecipeWrapper>>`（泛型不变 → 不可互转）。
   我的文件已改成「`for (Recipe<?> r : …getAllRecipesFor(TOOL_RECIPE.get()))` + `instanceof`」，
   并对 `AllRecipeTypes.X.<Container, YRecipe>find(wrapper, level)` 显式传泛型。
   **建议** recipe 分片把 `TOOL_RECIPE` 改成 `RecipeType<ProcessingRecipe<Container>>`
   （或 `ProcessingRecipe<?>`），否则 `HandMadeRecipePool.isAvailable(...)` 等调用点会持续有摩擦。

7. **Forge 物品钩子在 Fabric 无对应重载（已内部消化，列出备查）：**
   - `IForgeItem#getEnchantmentValue(ItemStack)` → vanilla `Item#getEnchantmentValue()`（无参）。
     8 个物品类统一改签名（返回值 15，`PointerItem` 为 22），因为返回常量，丢 stack 无行为差异。
   - `IForgeItem#isCorrectToolForDrops(ItemStack, BlockState)` → vanilla
     `isCorrectToolForDrops(BlockState)`（仅 `HandSawItem` 用到）。
   - `IForgeItem#canApplyAtEnchantingTable(ItemStack, Enchantment)` → Porting Lib
     `CustomEnchantingBehaviorItem#canApplyAtEnchantingTable`（HandSaw / PressHammer / StirringStaff）。

8. **网络接口要求（network 分片必须提供）：** 我这 6 个类里的发包全部改成
   `ModNetwork.CHANNEL.xxx(...)`，要求 `ModNetwork.CHANNEL` 的类型是
   `me.pepperbell.simplenetworking.SimpleChannel`，且至少暴露：
   `sendToClient(S2CPacket, ServerPlayer)`、`sendToClientsAround(S2CPacket, ServerLevel, Vec3, double)`、
   `sendToClientsTracking(S2CPacket, ServerLevel, BlockPos)`（字段名保持 `CHANNEL`）。
