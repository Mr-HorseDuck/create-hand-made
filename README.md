# Create: Hand Made — Fabric 1.20.1

手工制作玩法（手锯、压锤、研钵、灌注枪、搅拌杖、风箱）的 Create 附属模组，本分支为 **Minecraft 1.20.1 / Fabric** 移植版。

> 原版工程为 Forge 1.20.1（同一套玩法，版本号同为 0.7.4.1）。本分支是把那套代码整体移植到 Fabric 的成果。

## 运行环境

| 项 | 版本 |
| --- | --- |
| Minecraft | 1.20.1 |
| Fabric Loader | ≥ 0.16.9 |
| Fabric API | ≥ 0.92.0（开发用 0.92.11+1.20.1） |
| Create Fabric | ≥ 6.0.8（开发用 6.0.8.1+build.1744-mc1.20.1） |
| Java | 17 |
| 可选 | JEI 15.20+、EMI 1.1+、KubeJS 2001.6.5+、Patchouli 1.20.1-84+、Mod Menu |

`porting_lib_fluids` 已通过 Jar-in-Jar 内嵌（Create Fabric 自身不含这个模块），无需额外安装。

> **装了 Sodium 就必须同时装 Indium。** Create（以及本模组的 JEI 页面）用 `GuiGameElement`
> 在配方界面里渲染方块模型，走的是 Fabric Rendering API；Sodium 会接管渲染管线，
> 缺 Indium 时 FRAPI 不可用，配方界面就会 `Recipe crashed: Tesselating block model`。
> Create 自己也会在聊天栏提示 `Sodium is installed, but Indium is not`。

## 构建

```bash
./gradlew build          # 产物在 build/libs/
./gradlew runClient      # 开发客户端
./gradlew runServer      # 开发服务端（需先放 run/eula.txt: eula=true）
```

**注意：运行 Gradle 的 JVM 必须是 JDK 25。** fabric-loom 1.19.x 强制要求启动 JVM 为 25+，
而模组编译目标仍是 Java 17（`build.gradle` 的 toolchain）。本地没有 JDK 25 时，在
`gradle.properties` 里加一行 `org.gradle.java.home=<你的 JDK25 路径>`，或让 `JAVA_HOME` 指向 JDK 25 再跑。

## 与 Forge 版的差异（移植要点）

- 注册体系从 Registrate + `DeferredRegister` 迁到 `CreateRegistrate` + `BuiltInRegistries`；
  `REGISTRATE.register()` 必须在所有 builder 建好之后调用。
- 网络从 `SimpleChannel` 迁到 `me.pepperbell.simplenetworking`（Create Fabric 自带）。
- 流体从 `net.minecraftforge.fluids.FluidStack`（mB）迁到 `porting_lib.fluids.FluidStack`（**droplet**，1 mB = 81000）。
- 配置仍是 `ForgeConfigSpec` / `ModConfig.Type.SERVER`，由 Forge Config API Port 承载，
  注册入口是 `ForgeConfigRegistry.INSTANCE.register(...)`（没有 `ModLoadingContext`）。
- 物品属性从 `ItemAttributeModifierEvent` 改为覆写 `getDefaultAttributeModifiers(slot)`。
- 物品栏角标 / 手持渲染用两个客户端 Mixin（`GuiGraphicsDecorationsMixin`、`ItemInHandRendererMixin`）实现
  Forge 的 `IItemDecorator` / `RenderHandEvent`。
- `Entity#getPersistentData()` 由 `EntityPersistentDataMixin` + `util.PersistentDataHolder` 补上。
- 公开 API 破坏性变更：`HandMadeToolUsedEvent` 不再是 Forge 事件总线事件，改用
  `ToolUseEvents.TOOL_USED.register(listener)`（见 `PORT_QUESTIONS.md`）。

移植过程中确认的框架约定见 [`PORTING_GUIDE.md`](PORTING_GUIDE.md)；
已知遗留/差异清单见 [`PORT_QUESTIONS.md`](PORT_QUESTIONS.md)。

## 许可

MIT（见 LICENSE）。
