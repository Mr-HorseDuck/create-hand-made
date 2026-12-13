# Create: Hand Made 0.7.4.1（1.20.1 / Fabric）

> **本模组首次发布 Fabric 版本。** 玩法与内容与 Forge 版 0.7.4.1 完全一致——
> 同一个代码库整体移植到 Fabric 1.20.1，不加新玩法、不改配方数据、不改配置项。

**下载** `create_hand_made-mc1.20.1-0.7.4.1.jar`
**环境** Minecraft 1.20.1 · Fabric Loader 0.16.9+ · Fabric API 0.92.0+ · Create Fabric 6.0.8+
**Java** 17
**可选** JEI 15.20.0+ · EMI 1.1.0+ · KubeJS 2001.6.5+ · Patchouli 1.20.1-84+ · Mod Menu

> ⚠️ **装了 Sodium 的话，必须同时装 [Indium](https://modrinth.com/mod/indium)。**
> Create 与本模组的 JEI 配方页都用 `GuiGameElement` 在界面里渲染方块模型，走 Fabric Rendering API。
> Sodium 接管渲染管线后，缺 Indium 会让这些页面直接崩 `Recipe crashed: Tesselating block model`
> （NPE at `FabricClientHooksHelper.bufferModel`）。这是 Create Fabric 的既有要求，不是本模组引入的。
> 1.20.1 请用 `indium-1.0.36+mc1.20.1`，它要求 Sodium `~0.5.11`（0.5.11–0.5.x）。

`porting_lib_fluids` 已 Jar-in-Jar 内嵌，不需要单独安装。

---

## 📦 内容（与 Forge 版一致）

- **8 件手工工具**：手锯、冲压锤、研钵、碾钵、灌注枪、搅拌杖、指杆、风箱；
- **三层配方**（L1 Create 原生 / L2 数据包与 KubeJS 过滤 / L3 本模组独占）与手搓序列组装；
- **原生 JEI / EMI 配方页**：切削、切石、置物台冲压、工作盆打包与自动摆放、注液、研磨、粉碎、
  混合与自动无序/自动酿造、指杆应用、风箱熔炼/烟熏/缠魂/洗涤、第三方鼓风兼容、手工组装；
- **KubeJS 语法糖** 与 **Patchouli 手册**（4 分类 14 条目，中英双语）；
- **配置**：仍是 `ForgeConfigSpec` / SERVER 配置，由 Forge Config API Port 承载，TOML 分区与键名一处未动；
- 配置界面由 Mod Menu 打开（未装 Mod Menu 时用 `/chm config`）。

---

## ⚠️ 从 Forge 版迁移过来需要注意的

### 1. 公开 API 破坏性变更：`HandMadeToolUsedEvent` 不再是 Forge 事件

整套代码库已不含 `net.minecraftforge.eventbus`。该类改为**纯数据对象**（类名、构造器、五个访问器、
`isCancelable()` 签名全部不变），投递通道换成 Fabric 事件：

```java
// 旧（Forge）
@SubscribeEvent
public void onToolUsed(HandMadeToolUsedEvent event) { ... }

// 新（Fabric）
ToolUseEvents.TOOL_USED.register(event -> { ... });   // 建议在 mod 初始化时注册一次
```

`ToolUseEvents.post(...)` 的既有内部调用点无改动。**只用到工具行为、不订阅事件的整合包无需任何改动。**

### 2. 流体 API 的量纲是 droplet，不是 mB

Fabric 侧流体栈是 `porting_lib.fluids.FluidStack`，`amount` 为 `long`，**1 mB = 81 droplet**
（`FluidConstants.BUCKET` = 81000）。直接影响：

- `CreateHandMadeApi.fluidHandlerAt(Level, BlockPos)` 返回类型从 `IFluidHandler`
  改为 `@Nullable Storage<FluidVariant>`（Fabric Transfer API 没有 `IFluidHandler` 的对位接口）；
- 灌注枪容量的 API 值单位是 droplet（另提供 `*Mb` 版本给「按 mB 思考」的调用方）。

只上手玩不受影响——tooltip 与灌装界面仍按 mB 显示。

### 3. 网络协议版本握手已移除

Forge 版用 `NetworkRegistry.newSimpleChannel` 的版本串 `"3"` 在登录阶段拒绝版本不符的客户端；
`me.pepperbell.simplenetworking.SimpleChannel` 没有这个机制。后果：**旧客户端不会被登录拒绝**，
只会在收到解不出的包时按默认行为丢弃。多人服升级时请让客户端与服务端一起换版本。

### 4. 少数 Forge 钩子在 Fabric 侧退化（功能等价，保护语义略弱）

- 灌注枪放置方块时不再触发 Forge 的 `FluidPlaceBlockEvent`（领地/保护类模组无法拦截这一步），
  只剩 `player.mayInteract(...)` 的检查；
- 冲压锤蓄力击退改走 `LivingEntityEvents.KNOCKBACK_STRENGTH`，回调拿不到「被打的目标实体」，
  改为按攻击者反查（标记本身只在同步攻击期间存在，语义等价）；
- 风箱「本 tick 已鼓风」标记从实体持久化 NBT 改为服务端 `Map` + 每 tick 清空。

---

## 🔧 构建（开发者）

需要 **JDK 25 运行 Gradle**（fabric-loom 1.19.x 的硬性要求），编译目标仍是 Java 17：

```bash
./gradlew build        # 产物在 build/libs/
./gradlew runClient
./gradlew runServer    # 需先写 run/eula.txt: eula=true
```

关键构建约定（改之前先读）：`fabric-loom-remap` 1.19.4 + Gradle 9.x；`useLegacyMixinAp = true`
否则不生成 refmap、Mixin 会静默失效；`porting_lib_fluids` 必须 `include`，Create Fabric 不自带。

---

## 🧪 本版验证状态

| 项 | 结果 |
| --- | --- |
| `./gradlew build` | ✅ 通过 |
| 专用服务端启动 | ✅ `Done (3.375s)`，83 模组、22 配方、风箱介质与配置全部加载 |
| Mixin refmap | ✅ 三个 Mixin 均生成 intermediary 映射 |
| 客户端实机 | ⚠️ 由测试者本地验证；JEI 配方页崩溃问题已定位为缺 Indium（见上方警告） |

## 已知问题

- JEI 启动日志会出现 `Ingredients are being removed at runtime: 4 IJeiFluidIngredient`——
  不影响启动，但个别风箱/流体槽位可能是空的，正在跟进；
- 纯客户端连他人服务器时，数据包驱动的风箱介质表不由服务端同步（与 Forge 版行为相同）。

---

完整移植记录见 [`PORTING_GUIDE.md`](PORTING_GUIDE.md)，遗留与差异清单见
[`PORT_QUESTIONS.md`](PORT_QUESTIONS.md)。遇到问题请附 `logs/latest.log` 与模组列表反馈。
