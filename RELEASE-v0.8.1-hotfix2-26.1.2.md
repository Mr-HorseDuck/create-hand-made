# Create: Hand Made Fly 0.8.1-hotfix2（26.1.2 / Fabric）

> 本 hotfix 已被 `0.8.1-beta` 正式线取代：本模组的最新说明见 `RELEASE-v0.8.1-beta-26.1.2.md`（内容与 `0.8.1-hotfix2` 及之后的修复一致）。

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1 · Patchouli

**Hotfix2。** 在 `0.8.1-beta` 之上修了三个 JEI 问题：

1. **JEI 插件完全没能初始化（图标全部消失，有时直接崩溃）**：`CreateHandMadeJEI` 的静态初始化在分类构造函数里构造了 `new ItemStack(...)`，而 Fabric 下 JEI 会在物品组件绑定之前实例化插件 → 抛 `ExceptionInInitializerError`（`Components not bound yet`），JEI 随后丢掉整个 `create_hand_made` 插件入口。依赖 ItemStack 的图标（工作盆等）改为惰性解析。
2. **工作盆/工具动画改用 Create 的 `GuiGameElement` builder 缓存**，并修正了手工合成手套（manual / motorless）分类里置物台的缩放。
3. **JEI 工作盆改用 Create 原生 3D 方块状态绘制**，不再用等轴测物品模型（它的镜头角度始终对不上 Create 自己的分类页）：用 `ManualBlockRenderState`，与 `BasinBlazeBurnerRenderer` / `PressBasinRenderer` 同一套变换（`rotateX(-15.5°)` / `rotateY(22.5°)`，full-bright）。为此给 `GuiGraphicsExtractor.guiRenderState` 加了 mixin accessor（26.x 里它是 `private final` 字段）。

其余内容与 `0.8.1-beta` 相同（合成手套、批量加工附魔、API v3 等）。

**下载** `create_hand_made-mc26.1.2-0.8.1-hotfix2.jar`

---

# Create: Hand Made Fly 0.8.1-hotfix2 (26.1.2 / Fabric)

**Hotfix2.** Three JEI fixes on top of the 0.8.1 sync:

- **JEI plugin failed to initialise at all** (everything vanished, sometimes a crash): the static init of
  `CreateHandMadeJEI` constructed `new ItemStack(...)` inside category constructors, while Fabric's JEI
  instantiates the plugin before item components are bound → `ExceptionInInitializerError`
  (`Components not bound yet`); JEI then dropped the whole `create_hand_made` plugin entry point.
  ItemStack-dependent icons (basin, etc.) are now resolved lazily.
- **Reuse Create's `GuiGameElement` builder cache** for the basin/tool animations, and fixed the crafting
  glove (manual / motorless) category's depot scale.
- **The JEI basin is now drawn with Create's native 3D block state** instead of the isometric item model
  (whose camera never matched Create's own categories): `ManualBlockRenderState`, the same transform as
  `BasinBlazeBurnerRenderer` / `PressBasinRenderer` (`rotateX(-15.5°)` / `rotateY(22.5°)`, full-bright).
  This needed a mixin accessor for `GuiGraphicsExtractor.guiRenderState` (a `private final` field in 26.x).

Everything else matches `0.8.1-beta` (crafting glove, batch crafting enchantment, API v3, ...).
