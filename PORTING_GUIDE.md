# Forge 1.20.1 → Fabric 1.20.1 移植指南（权威，所有分片必读）

工程根：`C:\Users\Colin\Desktop\chm-1.20`（原地改写，git 有 Forge 基线 8bc11dc 可 diff 对照）
目标环境：MC 1.20.1 · Fabric Loader 0.16.9 · Fabric API 0.92.11 · **Create Fabric 6.0.8.1**（`create`）· Porting Lib 2.3.13 · Registrate 1.3.79-MC1.20.1 · ForgeConfigAPIPort 8.0.0 · Parchment 2023.09.03（mojmap 命名）

## 0. 已就位、**禁止修改**的文件
`build.gradle`、`settings.gradle`、`gradle.properties`、`gradlew*`、`gradle/`、`src/main/resources/fabric.mod.json` 由 lead 统一维护（classpath 已验证可解析）。
**不要运行 gradle**（lead 统一编译）。不要改别人分片的包。不要动 `src/main/resources/assets|data`（除你被明确分配时）。
不要引入新的第三方依赖。

## 1. 入口与生命周期
- `CreateHandMade implements net.fabricmc.api.ModInitializer`，`onInitialize()` 内完成一切 common 初始化（相当于 Forge 构造器 + FMLCommonSetupEvent）。
- `CreateHandMadeClient implements net.fabricmc.api.ClientModInitializer`，`onInitializeClient()` 内完成客户端初始化（FMLClientSetupEvent + 所有客户端事件注册）。
- Forge 的 `FMLJavaModLoadingContext.get().getModEventBus()`、`@Mod`、`@SubscribeEvent`、`MinecraftForge.EVENT_BUS.register(this)`、`ModLoadingContext` **全部删除**；改为在各入口里注册静态回调（Fabric 回调是 `Event<T>` 字段，`XxxCallback.EVENT.register(lambda)`）。
- `DistExecutor` / `@OnlyIn(Dist.CLIENT)` / `@Mod.EventBusSubscriber` → 删除注解；需要按端区分时用 `net.fabricmc.api.EnvType` + `FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT`，或 `io.github.fabricators_of_create.porting_lib.utility.EnvExecutor.runWhenOn(EnvType.CLIENT, () -> ...)`。能移进 `CreateHandMadeClient` 的就移进去。
- `ModList.get().isLoaded("jei")` → `FabricLoader.getInstance().isModLoaded("jei")`。

## 2. 注册（Registrate 保留）
- `CreateRegistrate.create(MODID)` 可用，`REGISTRATE.item(name, Ctor).properties(...)...register()` 链式写法**原样保留**。
- Forge 的 `REGISTRATE.registerEventListeners(modBus)` **在 Fabric 不存在** → 在 `onInitialize()` 末尾调用 **`REGISTRATE.register()`**（`AbstractRegistrate#register()`，已 javap 确认）。
- `net.minecraftforge.registries.DeferredRegister` / `RegistryObject` / `ForgeRegistries` → 改为 `net.minecraft.core.registries.BuiltInRegistries` / `Registries.<X>` + `Registry.register(...)`；`RegistryObject<T>` → 直接用 `T` 或 `Supplier<T>`（Registrate 的 `ItemEntry<T>`/`RegistryEntry<T>` 仍可用）。
- `ForgeRegistries.ENCHANTMENTS` → `Registries.ENCHANTMENT`；`EnchantmentCategory` 用 vanilla。

## 3. 物品自定义渲染（Forge `initializeClient` 的替代）
Forge 写法（**删除**）：
```java
@OnlyIn(Dist.CLIENT) public void initializeClient(Consumer<IClientItemExtensions> c) { c.accept(SimpleCustomRenderer.create(this, new XRenderer())); }
```
Fabric 写法（在 `registry/ModItems.java` 的注册链上，**common 代码，安全**）：
```java
REGISTRATE.item("bellows", BellowsItem::new)
    .properties(p -> p.stacksTo(1).durability(256))
    .transform(CreateRegistrate.customRenderedItem(() -> BellowsItemRenderer::new))
    .register();
```
渲染器类保持 `extends com.simibubi.create.foundation.item.render.CustomRenderedItemModelRenderer`，`initializeClient`/`IClientItemExtensions`/`SimpleCustomRenderer` 全部不再需要。

## 4. 已验证的类替换表（可直接照用）
| Forge | Fabric 1.20.1 |
|---|---|
| `net.minecraftforge.fluids.FluidStack` | `io.github.fabricators_of_create.porting_lib.fluids.FluidStack`（**amount 为 long**，注意 int/long 转换） |
| `net.minecraftforge.fluids.FluidType` | `io.github.fabricators_of_create.porting_lib.fluids.FluidType` |
| `net.minecraftforge.fluids.capability.IFluidHandler` / `FluidTank` | `io.github.fabricators_of_create.porting_lib.transfer.fluid.FluidTank`（create 的 `SmartFluidTank` 继承它） |
| `net.minecraftforge.fluids.FluidUtil` | `io.github.fabricators_of_create.porting_lib.transfer.fluid.FluidUtil`（**javap 确认方法名后再用**） |
| `net.minecraftforge.items.ItemStackHandler` | `io.github.fabricators_of_create.porting_lib.transfer.item.ItemStackHandler` |
| `net.minecraftforge.items.IItemHandler` | `io.github.fabricators_of_create.porting_lib.transfer.item.SlottedStackStorage`（或直接 ItemStackHandler） |
| `net.minecraftforge.items.ItemHandlerHelper` | `io.github.fabricators_of_create.porting_lib.transfer.item.ItemHandlerHelper` |
| `net.minecraftforge.items.wrapper.RecipeWrapper` | `io.github.fabricators_of_create.porting_lib.transfer.item.RecipeWrapper` |
| `net.minecraftforge.common.ToolAction(s)` | `io.github.fabricators_of_create.porting_lib.tool.ToolAction(s)`；`state.getToolModifiedState(...)` → `io.github.fabricators_of_create.porting_lib.tool.extensions.BlockStateExtensions` 的 porting 版（javap 确认） |
| `net.minecraftforge.common.ForgeMod.BLOCK_REACH/ENTITY_REACH` | `io.github.fabricators_of_create.porting_lib.attributes.PortingLibAttributes.*`（javap 确认字段名） |
| `net.minecraftforge.common.*`（ForgeConfigSpec/ModConfig） | fcap 同名类（见 §6） |
| `net.minecraftforge.fml.ModList` | `net.fabricmc.loader.api.FabricLoader` |
| `net.minecraftforge.server.ServerLifecycleHooks` | `io.github.fabricators_of_create.porting_lib.utility.ServerLifecycleHooks` 或 Fabric `ServerLifecycleEvents` |
| `net.minecraftforge.common.crafting.*`（ingredient/conditions） | 普通 vanilla `Ingredient`/`Recipe` API；JSON 里 forge 条件改为 vanilla `fabric:load_conditions`（按需，慎重） |

## 5. 事件对照表（**每个都必须 javap 复核签名后再写**）
| Forge 事件 | Fabric 1.20.1 |
|---|---|
| `PlayerInteractEvent.RightClickBlock` | `net.fabricmc.fabric.api.event.player.UseBlockCallback#EVENT`（返回类型 `InteractionResult`；**返回非 PASS 会短路整个 useItemOn** → 命中后要自己调 `item.use(...)`/`startUsingItem`） |
| `PlayerInteractEvent.RightClickItem` | `UseItemCallback#EVENT` |
| `PlayerInteractEvent.LeftClickBlock` | `AttackBlockCallback#EVENT` |
| `AttackEntityEvent` | `io.github.fabricators_of_create.porting_lib.entity.events.player.AttackEntityEvent`（javap 确认包名） |
| `LivingHurtEvent` | `io.github.fabricators_of_create.porting_lib.entity.events.living.LivingHurtEvent`（已确认存在） |
| `LivingKnockBackEvent` | `io.github.fabricators_of_create.porting_lib.entity.events.living.LivingEntityEvents` 系（javap 确认） |
| `TickEvent.ServerTickEvent` | `net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents#END_SERVER_TICK` |
| `TickEvent.ClientTickEvent` | `ClientTickEvents#END_CLIENT_TICK` |
| `RegisterCommandsEvent` | `CommandRegistrationCallback#EVENT` |
| `AddReloadListenerEvent` | `ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(...)`（或 create 自己的 recipe 池刷新路径，见 S3） |
| `PlayerEvent.PlayerLoggedInEvent/PlayerLoggedOutEvent` | `ServerPlayConnectionEvents#JOIN` / `#DISCONNECT` |
| `RegisterParticleProvidersEvent` | `ParticleFactoryRegistry.getInstance().register(type, provider)` |
| `RenderGuiEvent`/HUD 叠加 | `HudRenderCallback#EVENT` |
| `RenderHandEvent` | **无回调** → Mixin `ItemInHandRenderer`（参考 `/tmp/fab261/src/main/java/com/alben/createhandmade/mixin/client/ItemInHandRendererMixin.java`） |
| `IItemDecorator`/`RegisterItemDecorationsEvent` | **无对应** → Mixin `ItemRenderer`（渲染后画角标），或 `ItemRendererAccessor` |
| `ItemAttributeModifierEvent` | **无对应** → 在物品类里覆写 `getDefaultAttributeModifiers(EquipmentSlot)`（1.20.1 签名 `Multimap<Attribute, AttributeModifier>`） |
| `ModConfigEvent.Loading/Reloading` | fcap `ModConfigEvents.loading(MODID)` / `.reloading(MODID)` |
| `ConfigScreenHandler.ConfigScreenFactory` | ModMenu `ModMenuApi#getModConfigScreenFactory()` |
| `NetworkEvent`/`SimpleChannel`/`PacketDistributor` | `me.pepperbell.simplenetworking`（create 自己的包体系，见下）；或 Fabric `ClientPlayNetworking`/`ServerPlayNetworking`（1.20.1 **没有 Payload**，用 `FriendlyByteBuf` 写包） |

### 5.1 网络包底座（S4 决定后其它分片跟随）
Create Fabric 的 `SimplePacketBase implements me.pepperbell.simplenetworking.C2SPacket, S2CPacket`，方法 `write(FriendlyByteBuf)`、`abstract boolean handle(Context)`；`SimpleChannel` 由 `me.pepperbell.simplenetworking.SimpleChannel` 提供（create 的 `AllPackets` 已建好通道）。**优先复用 create 的通道**（`AllPackets.getChannel()` 之类，javap `com.simibubi.create.AllPackets` 确认），这样不用自建 SimpleChannel。

## 6. 配置（fcap 8.0.0）
- `ForgeConfigSpec`/`ModConfig.Type.SERVER`/`Config.INSTANCE.x.get()` **原样保留**。
- 注册（Forge 的 `ModLoadingContext.get().registerConfig` 不存在）：
```java
fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry.INSTANCE
    .register(CreateHandMade.MODID, net.minecraftforge.fml.config.ModConfig.Type.SERVER, Config.SPEC);
```
- 重载事件：`fuzs.forgeconfigapiport.api.config.v2.ModConfigEvents.reloading(MODID).register(cfg -> ...)`。
- `net.minecraftforge.fml.config.ConfigTracker.INSTANCE.loadConfigs(...)` 原样可用。

## 7. 铁律
1. **不许臆造 API**。不确定就 `javap -p <class>` 查 jar：`~/.gradle/caches/modules-2/files-2.1/<group>/<artifact>/<ver>/*.jar`（先 `jar xf` 到 `/tmp/xxx` 再 javap）。
2. 次选查 create-fabric **sources jar**（同目录 `*-sources.jar`，`jar xf` 后读 `.java`，能看到真实用法）。
3. 次选看作者自己的 Fabric 实现 `/tmp/fab261`（26.1.2 分支，91 个类，事件/mixin/网络写法可直接借鉴；注意其 MC 26.x 专属 API 不能照抄）。
4. 实在无法对位时：**保留行为语义、写成显式的 vanilla 实现**，并在文件头用 `// PORT NOTE:` 注释说明，同时把问题追加进 `PORT_QUESTIONS.md`。
5. 保持公共 API 签名（构造器/方法名/可见性）**不变**，除非 Fabric 上语义必须变——那也要尽量减少调用点改动，并在返回里列出。
6. 不要留 `net.minecraftforge`、`com.mojang.blaze3d` 之外的旧导入；完成后自检 `grep -rn "net.minecraftforge\|@SubscribeEvent\|@Mod\b" <你的文件>` 应为空（fcap 的 `net.minecraftforge.common.ForgeConfigSpec`/`net.minecraftforge.fml.config.*` 除外）。
