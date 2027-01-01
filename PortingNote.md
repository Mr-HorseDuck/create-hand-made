# 移植笔记：Forge 1.20.1 → Fabric 1.20.1

本文件是本分支（`1.20.1-fabric`）唯一的技术移植记录：框架怎么换、哪些语义不一样、哪些是
Fabric 独有实现、哪些还没做、构建怎么跑。

- 上游基线：Forge 1.20.1 分支（git 基线 commit `8bc11dc` 可 diff 对照），当前版本 `0.8.1-beta`
- 本文合并自分片开发期留下的 `PORTING_GUIDE.md` 与 `PORT_QUESTIONS.md`（两份文档已删除，git 历史可查），
  并把其中已被证伪/已过时的条目改成了现状
- 玩家视角的功能说明在 [README.md](README.md)，不在本文件

---

## 1. 技术栈与版本锁定

| 项 | 值 | 出处 |
|---|---|---|
| Minecraft | 1.20.1 | `gradle.properties` |
| Fabric Loader | 0.16.9（依赖声明 `>=0.16.9`） | `gradle.properties` / `fabric.mod.json` |
| Fabric Loom | 1.19.4 | `gradle.properties` |
| Fabric API | 0.92.11+1.20.1（依赖声明 `>=0.92.0`） | `gradle.properties` / `fabric.mod.json` |
| Create Fabric | 6.0.8.1+build.1744-mc1.20.1（依赖声明 `>=6.0.8`） | `gradle.properties` / `fabric.mod.json` |
| Porting Lib | 2.3.13+1.20.1（只引入 `fluids` 模块） | `build.gradle` |
| Forge Config API Port | 随 Create Fabric 传递引入（8.x） | `build.gradle` 依赖树 |
| Parchment | 2023.09.03（mojmap 命名） | `gradle.properties` |
| JEI | 15.20.0.106（`modCompileOnly`） | `gradle.properties` |
| EMI | 1.1.22+1.20.1+fabric（`modCompileOnly`） | `gradle.properties` |
| KubeJS / Rhino | 2001.6.5-build.26 / 2001.2.3-build.10（`modCompileOnly`） | `gradle.properties` |
| Mod Menu | 7.2.2（`modCompileOnly`） | `gradle.properties` |
| Patchouli | 1.20.1-85-FABRIC（`modCompileOnly`） | `gradle.properties` |
| Java | 编译目标 17；运行 Gradle 的 JVM 需要 25 | `build.gradle` toolchain / Loom 1.19.x 要求 |

**`porting_lib_fluids` 必须 `include` 进 JiJ**（`build.gradle:56-57`）：Create Fabric 不打包这个模块，
不打进 jar 会在运行期直接 `NoClassDefFoundError: FluidStack`。

**可选依赖一律 `modCompileOnly` / `modRuntimeOnly`，不能写裸 `compileOnly`**（`build.gradle:62`）：
Modrinth 与 latvian.dev 发布的 jar 里是 intermediary 名（`net.minecraft.class_2960` 之类），
裸 `compileOnly` 不过 remap，javac 直接 `cannot find symbol`。

---

## 2. 关键语义差异（Forge → Fabric）

### 2.1 注册与生命周期

- `CreateHandMade implements net.fabricmc.api.ModInitializer`：`onInitialize()` = Forge 构造器 + `FMLCommonSetupEvent`。
- `CreateHandMadeClient implements ClientModInitializer`：`onInitializeClient()` = `FMLClientSetupEvent` + 全部客户端注册。
- `@Mod`、`@SubscribeEvent`、`@Mod.EventBusSubscriber`、`FMLJavaModLoadingContext`、`ModLoadingContext`、
  `MinecraftForge.EVENT_BUS.register(this)` 全部删除 → 在各入口调用静态 `register()`（幂等），
  回调一律 `XxxCallback.EVENT.register(lambda)` / `Event<T>` 字段。
- `DistExecutor` / `@OnlyIn` → `FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT`，
  或 `io.github.fabricators_of_create.porting_lib.utility.EnvExecutor.runWhenOn(...)`；能移进 `CreateHandMadeClient` 的就移进去。
- `ModList.get().isLoaded(id)` → `FabricLoader.getInstance().isModLoaded(id)`。
- **注册顺序有硬约束**：`REGISTRATE.register()` 必须在所有 `REGISTRATE.item(...)` builder 建好之后调用
  （`CreateRegistrate` 保留 Forge 的链式写法，但没有 `registerEventListeners(modBus)`）。
  当前 `onInitialize()` 顺序：fcap 配置注册 → `ModRegistries.CreativeTabs.register()` → `ModItems.register()` →
  `ModParticleTypes.register()` → `ModNetwork.register()` → `ModRegistries.Enchantments.register()` →
  `HandMadeRecipeTypes.register()` → `BellowsMediaEvents.register()` → `ServerLifecycleEvents.SERVER_STARTING` →
  `REGISTRATE.register()`。
- `DeferredRegister` / `RegistryObject` / `ForgeRegistries` → `BuiltInRegistries` / `Registries.<X>` + `Registry.register(...)`；
  `ForgeRegistries.ENCHANTMENTS` → `Registries.ENCHANTMENT`，`EnchantmentCategory` 用 vanilla。

### 2.2 网络

- `SimpleChannel` + `PROTOCOL_VERSION` 握手 → `me.pepperbell.simplenetworking.SimpleChannel`（Create Fabric 自带），
  通道名 `create_hand_made:main`。**没有版本协商**：老客户端不会被登录期拒绝，收到解不出的包按
  simplenetworking 默认行为丢弃/抛包异常。若要严格闸门，得自己在 `ServerPlayConnectionEvents.JOIN` 里校验 C2S 握手包（未做）。
- 投递方法对位：`PacketDistributor.PLAYER` → `ModNetwork.sendToPlayer(ServerPlayer, SimplePacketBase)`；
  `NEAR` → `sendToNear`；`TRACKING_CHUNK` → `sendToTracking(ServerLevel, BlockPos, ...)` / `sendToTracking(Entity, ...)`；
  `ALL` → `broadcast`；另有 `sendToWorld(ServerLevel, ...)`。
- 客户端注册顺序敏感：`ModNetwork.registerClientListener()` 必须最先，然后才是
  `ModParticleTypes.registerClientFactories()`；服务端**不要**调这两个。
- 当前 7 个包全部 S2C；服务端只 `initServerListener()`，客户端只 `initClientListener()`。

### 2.3 流体与流体能力

- `net.minecraftforge.fluids.FluidStack`（mB，`int`）→ `io.github.fabricators_of_create.porting_lib.fluids.FluidStack`
  （**droplet，`long`**）。
- **量纲：1 桶 = 81000 droplet = 1000 mB，即 1 mB = 81 droplet。** 换算必须整体走，不能只换常量名
  （旧 README 写的「1 mB = 81000」是错的）。
- `FluidType.BUCKET_VOLUME` 在 porting_lib 里不存在 → `net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants.BUCKET`（81000）。
- `IFluidHandler` 无对位：`FluidTank` 是 `SingleVariantStorage<FluidVariant>` 的具体子类，只能当自己的容器，
  不能当「查询别人」的返回类型 → 返回类型用 `Storage<FluidVariant>`（`FluidStorage.SIDED.find(...)`）。
  `CreateHandMadeApi.fluidHandlerAt(Level, BlockPos)` 因此返回 `@Nullable Storage<FluidVariant>`。
- `ItemHandlerHelper` 被砍过：只有 `canItemStacksStack` / `copyStackWithSize` / `growCopy` / `giveItemToPlayer`，
  **没有 `insertItem` / `extractItem`** → 直接走 `SlottedStackStorage#insertSlot(int, ItemVariant, long, TransactionContext)`
  / `#extractSlot(...)`，`getSlotCount()` 取代 `getSlots()`。
- 流体染色：`IClientFluidTypeExtensions.of(fluid).getTintColor(stack)` →
  `FluidVariantRendering.getColor(FluidVariant.of(fluid))`（不带 NBT，只看流体类型——灌注枪只存单一流体，可接受）。
- 灌注枪量纲只在 `InfusionGunContents.capacityMb()` ↔ `capacity()` 一处换算；tooltip 用 `amountMb()`。

### 2.4 配置（Forge Config API Port）

- `ForgeConfigSpec` / `ModConfig.Type.SERVER` / `Config.INSTANCE.x.get()` 原样保留。
- 注册入口（`ModLoadingContext.registerConfig` 不存在）：
  `fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.SERVER, Config.SPEC)`。
- 重载事件：`ModConfigEvents.loading(MODID)` / `.reloading(MODID)`。
- **配置文件目录是 `config/`**（不是 Forge 的 `serverconfig/`）：
  `config/create_hand_made-server.toml`、`-common.toml`、`-client.toml`。
- 分区：服务端 `[create_hand_made.disable]` 的 `kubejs` / `l3_recipes` / `bellows_third_party`（整个子系统关掉）；
  客户端 `[create_hand_made.disable]` 的 `jei` / `emi`（只关本机查看器页面）。
  Forge 0.7.x 的 `[compat] enable_jei/enable_emi`（服务端）**已不存在**，升级时注意迁移。
- 配置同步：`ConfigSyncPacket` 把服务端权威值推给客户端，重载时广播；
  **fcap 的 FileWatcher 可能在 playerList 尚未就绪时触发** → 广播前必须空判 `server` / `server.getPlayerList()`，
  并在 `server.execute(...)` 里发，否则启动早期 NPE。
- 配置界面自绘（`client/config/ConfigScreens`，Create 风格），无 Cloth Config；
  接入点是 Mod Menu 的 `getModConfigScreenFactory`（`compat/modmenu/CreateHandMadeModMenu`），命令入口 `/chm config`。

### 2.5 物品属性、渲染钩子、持久数据

- `ItemAttributeModifierEvent` 无对位 → 覆写 `getDefaultAttributeModifiers(EquipmentSlot)`，
  把 `ModRegistries.ItemAttributes.modifiersFor(stack, slot)` **追加**到 super 结果（不接则属性静默失效）。
- `RegisterItemDecorationsEvent` / `IItemDecorator` 无对位 → Mixin **`GuiGraphics#renderItemDecorations`**
  的 5 参重载 TAIL（4 参重载内部转调 5 参，因此 HUD 槽位与容器槽位都覆盖且只画一次）。
  **不要打在 `ItemRenderer` 上**：1.20.1 的 `ItemRenderer` 里根本没有 `renderGuiItemDecorations`（那是 26.x 的写法）。
- `RenderHandEvent` 无回调 → Mixin `ItemInHandRenderer`（`ItemInHandRendererMixin`）。
- `Entity#getPersistentData()` 无对位 → `EntityPersistentDataMixin` + `util.PersistentDataHolder`，
  键 `create_hand_made:data`，随实体 NBT 保存。**Mixin 目标必须是 `Entity`**：`addAdditionalSaveData` /
  `readAdditionalSaveData` 只声明在 `Entity`，`Player`/`ServerPlayer` 都未覆写，注进去会 method-not-found。
- 物品自定义渲染不用 `initializeClient` → `CreateRegistrate.customRenderedItem(() -> XRenderer::new)`，
  渲染器仍 `extends CustomRenderedItemModelRenderer`。

### 2.6 事件与玩法语义

| Forge | Fabric 对位 | 注意 |
|---|---|---|
| `PlayerInteractEvent.RightClickBlock` | `UseBlockCallback#EVENT` | 返回非 `PASS` 会短路整个 `useItemOn`；命中后要自己调 `item.use(...)` / `startUsingItem` |
| `PlayerInteractEvent.RightClickItem` / `LeftClickBlock` | `UseItemCallback#EVENT` / `AttackBlockCallback#EVENT` | 同上 |
| `AttackEntityEvent` | `porting_lib.entity.events.player.AttackEntityEvent` | 用前 javap 复核包名 |
| `LivingHurtEvent` | `porting_lib.entity.events.living.LivingHurtEvent` | — |
| `LivingKnockBackEvent` | `LivingEntityEvents.KNOCKBACK_STRENGTH` | 回调拿不到「被打目标」，只能按 attacker UUID 反查；移除标记交给 `releaseUsing` 的 finally |
| `TickEvent.ServerTickEvent` / `ClientTickEvent` | `ServerTickEvents.END_SERVER_TICK` / `ClientTickEvents.END_CLIENT_TICK` | 客户端 tick 回调无参：`PointerHighlightClient.onClientTick()` 为无参 |
| `RegisterCommandsEvent` | `CommandRegistrationCallback#EVENT` | — |
| `AddReloadListenerEvent` | `ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(...)` | 只在有逻辑服务端时运行；纯客户端连他人服不填充 `AUTO_MAP`（与 Forge 一致） |
| `PlayerLoggedIn/Out` | `ServerPlayConnectionEvents#JOIN` / `#DISCONNECT` | — |
| `RegisterParticleProvidersEvent` | `ParticleFactoryRegistry.getInstance().register(type, provider)` | — |
| `RenderGuiEvent` / HUD | `HudRenderCallback#EVENT` | — |
| `ModConfigEvent.Loading/Reloading` | fcap `ModConfigEvents.loading/reloading(MODID)` | — |
| `ConfigScreenHandler.ConfigScreenFactory` | Mod Menu `ModMenuApi#getModConfigScreenFactory()` | `modCompileOnly` + `compat/modmenu` 包 |
| `Entity#getPersistentData` | `EntityPersistentDataMixin` | 见 2.5 |
| `FluidPlaceBlockEvent` | **无对位** | 灌注枪放液体退化为「直接用源方块状态放置」，保护只剩 `player.mayInteract` |
| `GlobalLootModifier` | `LootTableEvents` | `BatchCraftingLootModifier` 挂在 `MODIFY` 上，读 `data/create_hand_made/loot_modifiers/` |
| `PlayerEvent.Clone` | `ServerPlayerEvents.COPY_FROM` | 「已赠送」标记要在回调里显式从旧 player 搬到新 player |
| `IForgeItem#getEnchantmentValue(ItemStack)` | vanilla `getEnchantmentValue()` | 返回常量，丢 stack 无差异 |
| `IForgeItem#canApplyAtEnchantingTable` | Porting Lib `CustomEnchantingBehaviorItem#canApplyAtEnchantingTable` | HandSaw / PressHammer / StirringStaff |
| `ToolAction(s)` | `porting_lib.tool.ToolAction(s)` | `state.getToolModifiedState(...)` → `BlockStateExtensions` 的 porting 版 |

**战利品修饰器的目录常量不能带结尾斜杠**：`BatchCraftingLootModifier` 里 `DIR = "loot_modifiers"`。
写成 `"loot_modifiers/"` 会让 `MultiPackResourceManager.checkTrailingDirectoryPath` 直接抛
`IllegalArgumentException: Trailing slash in path`，服务端 `Failed to load datapacks, can't proceed with server load`
起不来（0.8.1 修过一次）。

**鼓风媒介去重**：`BellowsMediaRegistry.collectType` 必须按 typeId 去重（内置表 / 数据包 / 自动扫描会重复收录），
否则启动日志打出 5 条伪「catalyst conflicts」。

**配方泛型**：Create Fabric 的 `FillingRecipe` / `PressingRecipe` / `ItemApplicationRecipe` 都是
`ProcessingRecipe<Container>`，`TOOL_RECIPE` 声明为 `RecipeType<ProcessingRecipe<Container>>`；
遍历用 `for (Recipe<?> r : level.getRecipeManager().getAllRecipesFor(...))` + `instanceof`，避免泛型不变性摩擦。

**序列组装的 JEI 子类别**：`IAssemblyRecipe#getJEISubCategory()` 返回 `SequencedAssemblySubCategoryType`
（record：jei / rei / emi 三个 supplier），基类是 `JeiSequencedAssemblySubCategory`（不再是 `SequencedAssemblySubCategory`）。
本工程只做 JEI，REI/EMI 槽给 `() -> () -> null`。

**JEI 流体**：`mezz.jei.api.forge.ForgeTypes` 不存在 → `mezz.jei.api.fabric.constants.FabricTypes.FLUID_STACK`，
`catalyst.addIngredient(FabricTypes.FLUID_STACK, CreateRecipeCategory.toJei(new FluidStack(fluid, FluidConstants.BUCKET)))`。

**EMI 必须走 entrypoint**：`@EmiEntrypoint` 注解在 Fabric 侧不被读取（`getEntrypointContainers("emi", EmiPlugin.class)`），
`fabric.mod.json` 的 `entrypoints.emi` 不可省。

### 2.7 公共 API

- `HandMadeToolUsedEvent` 不再是事件总线事件（classpath 没有 `net.minecraftforge.eventbus`）：类保留为纯数据对象
  （类名 / 构造器 / 五个访问器 / `isCancelable()` 签名不变），投递改 `ToolUseEvents.TOOL_USED.register(listener)`。
  第三方从 `@SubscribeEvent` 迁过来即可，`ToolUseEvents.post(...)` 的 12 处既有调用点无改动。
- 这是破坏性变更，已记在 [CHANGELOG.md](CHANGELOG.md)。
- `API_VERSION = 3`（`api/CreateHandMadeApi.java:75`）。

---

## 3. 本分支独有实现

| 文件 | 作用 |
|---|---|
| `mixin/EntityPersistentDataMixin.java` | 补 `Entity#getPersistentData()`（`PersistentDataHolder`，键 `create_hand_made:data`） |
| `mixin/client/GuiGraphicsDecorationsMixin.java` | 替代 `IItemDecorator` / `RegisterItemDecorationsEvent`（灌注枪液位角标） |
| `mixin/client/ItemInHandRendererMixin.java` | 替代 `RenderHandEvent`（手持渲染） |
| `network/ModNetwork.java` | simplenetworking 通道 `create_hand_made:main`，7 个 S2C 包 + 投递辅助 + 配置同步 |
| `bellows/BellowsMediaEvents.java` / `BellowsMediaRegistry.java` | 第三方鼓风媒介扫描 + json 兜底 + 类型覆盖 + 伪冲突去重 |
| `enchantment/BatchCrafting*.java` | 批量加工附魔、战利品附魔书（`LootTableEvents`）、书商交易 |
| `item/CraftingGloveItem.java` + `recipe/type/*` | 合成手套（0.8.1 新增，原版 + 机械合成 + `crafting_glove_recipe`） |
| `compat/jei/*`、`compat/emi/*` | JEI 类别（含「手工组装」「合成手套」）、原生 EMI 插件（`compat/emi/CreateHandMadeEMI`） |

`src/main/resources/create_hand_made.mixins.json`：`compatibilityLevel: JAVA_17`，common 1 个、client 2 个，
`defaultRequire: 1`。

---

## 4. 与 Forge 版的功能差异 / 未做项

1. **协议版本握手缺失**（见 2.2）——行为差异，非阻塞。
2. **液体放置不再经过保护事件**——Fabric 无 `FluidPlaceBlockEvent`，只剩 `player.mayInteract`。
3. **无 REI 兼容**（上游也没有）。
4. **风箱吹掉落物：已实现，不要当作差异**。`item/BellowsItem.java:317` 处理 `ItemEntity`，
   `applyToItemEntity` 在 `:1179`，配置项 `[create_hand_made.tools.bellows] process_full_stack`
   控制一口一件还是整组（`README.md` 的「地上的掉落物」写法与代码一致）。
5. **`docs/` 里仍是 Forge 写法的地方**：`docs/api.md` 的「适用版本」行、`@SubscribeEvent` 示例、
   `serverconfig/` 路径 —— 在 Fabric 分支按本文件 §2 对位（事件用 `ToolUseEvents.TOOL_USED`，
   配置在 `config/`，注册用 `modCompileOnly`）。
6. **`process_full_stack` / `bellows_type_overrides` 的默认值不会回填已存在的 toml**（fcap 行为），
   升级后要手动补行或删掉旧行重启。

---

## 5. 构建与开发环境

```bash
./gradlew build          # 产物 build/libs/create_hand_made-mc1.20.1-0.8.1-beta.jar
./gradlew runClient
./gradlew runServer      # 需要 run/eula.txt: eula=true
```

- **运行 Gradle 的 JVM 必须 25+**（Loom 1.19.x 硬要求），编译目标仍是 17。
  没装就在 `gradle.properties` 里加 `org.gradle.java.home=<JDK25 路径>`，或让 `JAVA_HOME` 指向 JDK 25。
- `runServer` 不会自行退出，被超时杀掉属正常；判断成功要看日志。
- **服务端启动自检**：日志里应出现
  `Loaded 4 bellows media entries` 与 `Loaded 1 batch_crafting loot modifier(s)`，
  并最终 `Done (x.xxxs)!`。若看到 `Trailing slash in path` → loot modifier 目录常量又带斜杠了；
  若看到 `Found catalyst conflicts` → 媒介去重又缺失了。
- **`build` 绿 ≠ 能跑**：0.8.1 的启动崩溃（§2.6 三条）编译期全无异常，必须跑一次 `runServer` / `runClient`。
- **Sodium 必须配 Indium**：否则 JEI 页面渲染方块模型时 `Recipe crashed: Tesselating block model`。
- 排查 API 的真实性：`javap -p <class>` 查 `~/.gradle/caches/modules-2/files-2.1/<group>/<artifact>/<ver>/*.jar`；
  次选 Create Fabric 的 `-sources.jar`。**不许臆造 API**。

---

## 6. 已知遗留 / 待办

- `compat/jei/category/HandCraftingGloveCategory.java:192` 的 `getTooltip(T, TooltipFlag)` 有 removal 警告（可编译，无害）。
- `docs/api.md` 的「适用版本」行待补 Fabric 分支说明。
- 尚未创建 GitHub Release 实体（`RELEASE.md` 文案已就绪）；jar 在 `build/libs/`，未入 git。

---

## 7. 历史沿革

- **0.7.4.1 → 0.8.1-beta**：从 Forge 1.20.1 同步上游 0.8.1（commit `c3d34aa`）：合成手套、批量加工附魔三来源开关、
  禁用分区（服务端 `kubejs` / `l3_recipes` / `bellows_third_party` + 客户端 `jei` / `emi`）、
  JEI/EMI 手套两页与手搓流水线版式重做、灌注枪右键交互修复、`HandMadeRecipes.Filling` 上限 4。
- **`8adbe82`**：三个启动期缺陷修复 —— loot modifier 目录尾斜杠（服务端起不来）、
  催化剂冲突误报（去重缺失）、配置重载广播 NPE（playerList 空判 + `server.execute`）。
- 更早：`e5afd3a`「Port to Fabric 1.20.1」（整体移植起点）。
