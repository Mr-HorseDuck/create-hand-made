# Create: Hand Made — 移植笔记（Porting Note）· Fabric 26.3

> [README](README.md) 讲怎么用，这里讲怎么移植：版本谱系、26.x 的踩坑记录、以及与 1.20.1 两条线的对照。
>
> [中文 README](README.md) · [English README](README_EN.md)

---

## 0. 移植谱系与版本矩阵

本仓库是 [Mr-HorseDuck/create-hand-made](https://github.com/Mr-HorseDuck/create-hand-made)（NeoForge 1.21.1，`main` 线）
的 **Fabric 26.3** 移植。同一条上游还有两条 1.20.1 分支（Forge 与 Fabric 1.20.1），移植时作为对照，差异明细见 §6。

| 线 | Minecraft | 加载器 | 平台 API | Create 前置 | Java | 主要可选依赖 | 模组版本 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 上游 NeoForge | 1.21.1 | NeoForge 21.1.250+ | — | Create 6.0.10+（NeoForge） | 21 | JEI 19.0.0+、KubeJS 2101.7.0+、KubeJS Create 2101.3.1+、Sable 2.0.5+ | 0.8.1-beta |
| 1.20.1 Forge | 1.20.1 | Forge 47.3.0+ | — | Create 6.0.8+（Forge） | 17 | JEI 15.2.0+、EMI 1.1.0+、KubeJS 2001.6.5+、Patchouli 1.20.1-84+ | 0.8.1.1 |
| 1.20.1 Fabric | 1.20.1 | Fabric Loader ≥0.16.9 | Fabric API ≥0.92.0（开发 0.92.11+1.20.1） | Create Fabric ≥6.0.8（开发 6.0.8.1+build.1744-mc1.20.1；依赖 Jar-in-Jar 的 `porting_lib_fluids`） | 17 | JEI 15.20+、EMI 1.1+、KubeJS 2001.6.5+、Patchouli 1.20.1-84+、Mod Menu | 0.8.1-beta |
| **本线 Fabric 26.3** | 26.3 | Fabric Loader 0.20.1+ | Fabric API 0.169.0+26.3 | Create Fly 26.3-6.0.9-3（mod id `create`） | 25 | JEI 31.25.0.136+、Mod Menu 21.0.2+ | 0.8.1-beta |

- 三条 Fabric 线各自独立构建，jar 文件名带 MC 版本，互不覆盖。
- 上游 0.8.1 要求 Create 6.0.10+；本线置换成 Create Fly 6.0.9-x，所需 API 完全重叠，`depends.create` 的下限按 Create Fly 版本声明。
- 本线的移植记录见 `RELEASE-v0.8.1-beta-26.3.md`（含 hotfix2 / hotfix3 两份补充）。

---

## 1. 目标环境

| 项目 | 版本 |
| --- | --- |
| Minecraft | 26.3 |
| 模组加载器 | Fabric Loader 0.20.1 |
| Fabric API | 0.169.0+26.3 |
| Create 前置 | Create Fly 26.3-6.0.9-3（mod id `create`，版本 `6.0.9-3`） |
| Java | 25 |
| JEI（可选） | 31.25.0.136（`jei-26.3-fabric`，编译期 `compileOnly`，不打包、不设硬依赖） |
| Mod Menu（可选） | 21.0.2（编译期 `compileOnly`，只在装了 Mod Menu 时提供配置界面入口） |
| Gradle | 9.8.2（wrapper 已钉；Loom 1.19.x 要求 ≥ 9.8.0） |
| Fabric Loom | 1.19.7（钉死 stable） |
| Gradle 守护进程 JVM | 25（`gradle/gradle-daemon-jvm.properties`；Loom 1.19.x 的插件字节码要求 JVM 25） |

26.1 起 Minecraft 不再混淆、使用官方 Mojang 映射，因此 Loom 配置里没有 `mappings` 段，
依赖统一用 `implementation` / `compileOnly`。

---

## 2. 构建与产物

```powershell
# 1) 编译（用项目自带 wrapper，不要用系统 gradle）
.\gradlew.bat build
# 2) 产物（文件名带 MC 版本，三条线的 jar 不会互相覆盖）
#    build/libs/create_hand_made-mc26.3-0.8.1-beta.jar
```

`build.gradle` 通过 `implementation "maven.modrinth:create-fly:${create_fly_version}"` 引用前置
（仓库地址 `https://api.modrinth.com/maven`，用 `exclusiveContent` 只让 `maven.modrinth` 组走它），
**不需要再手动放 jar**；`libs/` 已进 `.gitignore`，本地留一份只是为了离线时能复用。
JEI 是 `compileOnly`，不参与运行时。

Java 25 由 `java.toolchain` + `settings.gradle` 的 foojay resolver 提供（缺 JDK 会自动下载）；
Gradle 自身跑在哪个 JVM 上由 `gradle/gradle-daemon-jvm.properties` 的 `toolchainVersion=25` 决定，
换机不需要改 `JAVA_HOME`。

---

## 3. 已移植的内容

### 3.1 九个工具（行为完整）

| 工具 | 功能 |
| --- | --- |
| 冲压锤 `press_hammer` | 长按冲压工作盆 / 置物台 / 传送带上的物品；蓄力暴击 + 击退 |
| 研钵 `mortar` | 副手供料，长按研磨（milling） |
| 碾钵 `crusher_mortar` | 优先粉碎（crushing），无配方退回研磨 |
| 指杆 `pointer` | 与置物台 / 传送带上的物品做装配（deploying）；潜行高亮方块 |
| 搅拌杖 `stirring_staff` | 长按搅拌工作盆（mixing / compacting / 无序合成 / 酿造） |
| 灌注枪 `infusion_gun` | 抽液 / 注液 / 存液 / 放流体源 / 吸走整格流体，1000 mB 容量 |
| 风箱 `bellows` | 副手介质鼓风（熔炼 / 烟熏 / 缠魂 / 洗涤）+ 气流推生物 |
| 手锯 `hand_saw` | 副手供料连续切削、潜行整树砍伐、去皮 / 刮铜 / 去蜡 |
| 合成手套 `crafting_glove` | 右侧四向连通的置物台网格当作合成台：原版 crafting / `create:mechanical_crafting` / L3 独占配方，蓄力 16 tick 触发 |

### 3.2 配方体系（L1 / L2 / L3 三层）

- **L1 原版 Create 配方**：直接复用 Create Fly 的 `BasinRecipe`、`MillingRecipe`、
  `CrushingRecipe`、`PressingRecipe`、`CuttingRecipe`、`FillingRecipe`、
  `ItemApplicationRecipe`、`PotionRecipe` 等。
- **L2 风箱介质表**：`data/<ns>/bellows_media/*.json` 自定义 + 由 Create 的
  `FAN_PROCESSING_CATALYSTS_*` 方块/流体标签自动发现。文件格式：

  ```json
  {
    "type": "create:blasting",
    "ingredients": ["minecraft:lava_bucket", "#c:buckets/lava"]
  }
  ```

  `ingredients` 里每项是**字符串选择器**：`"ns:id"` 表示单个物品，`"#ns:tag"` 表示物品标签。
  这里没有用 `Ingredient.CODEC`，因为数据包重载走的是无注册表的 `JsonOps`，
  而 `Ingredient.CODEC` 内部的 `HolderSetCodec` 需要 registry 才能解析 id。
- **L3 独占配方**：本模组自己的 `RecipeType` / `RecipeSerializer`，Create 的机器看不到：
  - `create_hand_made:tool_recipe`（六个家族共用，按 `tool` 字段分派）
  - `create_hand_made:stonecutting_recipe`（手锯切石）
  - `create_hand_made:bellows_recipe`（风箱）
  - `create_hand_made:crafting_glove_recipe`（合成手套：有形状配方 + `accept_mirrored` / `mode`）

  对应的 record 类：`HandMadeBasinRecipe`、`HandMadeMillingRecipe`、
  `HandMadeCrushingRecipe`、`HandMadePressingRecipe`、`HandMadeCuttingRecipe`、
  `HandMadeFillingRecipe`、`HandMadeApplicationRecipe`、`HandMadeBellowsRecipe`、
  `HandMadeStonecuttingRecipe`、`HandMadeCraftingGloveRecipe`。

### 3.3 配置

`ServerConfig` 用自建 JSON 实现（Fabric 没有 NeoForge 的 `ModConfigSpec`）：

```
config/create_hand_made-server.json
```

保留原来的 `.get()` 调用形式，路径与 NeoForge 版一致（`tools.hand_saw.windup_ticks` 等），
带 min/max 钳制。首次启动自动写出默认值。

**服务端下发**：玩家登录时服务端通过 `network/ServerConfigPacket` 把整份 JSON 推给客户端
（`ServerPlayConnectionEvents.JOIN` + `ServerPlayNetworking.send`），客户端 `ServerConfig.applyFromServer`
覆盖内存值并置 `isRemote()`；断开时 `clearRemote()`。

- 为什么需要：`windup_ticks` / `processing_ticks` 这类值同时驱动服务端判定与客户端动画，
  客户端若读自己那份本地文件，多人下就会「服务器放行了、客户端还在抖」；
- 客户端**不写盘**，Mod Menu 界面在 `isRemote()` 下也忽略修改、标题追加「由服务器管理」。

### 3.4 研钵 / 碾钵的「钵 + 杵 + 动画」

原版用 Create 的 `CustomRenderedItemModelRenderer` 把「钵」「杵」当两个独立模型分别渲染。
Fabric 26.1 没有那套 API，改用 26.1 自己的扩展点：

| 层 | 内容 | 实现 |
| --- | --- | --- |
| 1 | 钵 | `assets/create_hand_made/models/item/mortar.json` 的 quads |
| 2 | 碗里的内容物 | 现搭一个 `ItemStackRenderState`（`FIXED` 变换），交给同一个 `SubmitNodeCollector` |
| 3 | 杵 | `models/item/mortar_pestle.json` 的 quads，独立位移 / 旋转 |

- 物品定义 `assets/create_hand_made/items/mortar.json` 用自定义类型
  `create_hand_made:mortar`，JSON 里给出 `bowl`（钵）与 `pestle`（杵）两个模型 id，
  由 `client/MortarItemModel.java` 的 `Unbaked` 解析；客户端初始化时通过
  `ItemModels.ID_MAPPER.put(...)` 注册这个类型。
- 动画只在**第一人称**播放：起手把 `item/generated` 侧对屏幕的姿态转正并前伸，
  之后杵按「抬 → 砸 → 贴合」循环、钵反向下沉做对撞。相位与音效共用
  `StickyUseSession.processingElapsedTicks`，所以「听到砸声」=「看到砸到底」。
- GUI / 第三人称 / 掉落物是静态合成（钵 → 内容物 → 杵），图标不会动。
- 视觉参数（基准位置、振幅、缩放、旋转、深度偏移）与原 NeoForge 版一一对应，
  写在 `MortarItemModel` 的 `MORTAR_PARAMS` / `CRUSHER_PARAMS` 里；
  时间参数（起手时长、捶捣周期）仍读 `ServerConfig`。
- **坐标系必须做一次共轭换算**（这里踩过坑，改参数前务必先读）：

  ```
  旧 NeoForge：Display · Windup · Part · T(-0.5)      // 自定义渲染器在 T(-0.5) 之前被调用
  新 26.1    ：Display · T(-0.5) · localTransform     // ItemTransform#apply 末尾就是 T(-0.5)
  ⇒ localTransform = T(+0.5) · Windup · Part · T(-0.5)
  ```

  直接把 `Windup` 当 `localTransform` 用，旋转支点会从「贴图中心」跑到「贴图左下角」，
  整体还会多偏一个 `T(-0.5)`。实测症状：钵比目标位置偏右约 7 像素（看起来「还在右手」）、
  杵因为绕角点转 45° 而整体偏左约 8 像素。代码里 `base` 以 `translate(0.5, 0.5, 0.5)` 开头、
  钵/杵两个图层末尾再 `translate(-0.5, -0.5, -0.5)` 就是为了抵掉这一层。
  **内容物图层例外**：它由 `ContentsRenderer` 现搭 `ItemStackRenderState`，
  里面的 `FIXED` 变换自带 `T(-0.5)`，所以那一层**不要**补尾部的 `T(-0.5)`。
- `baseX = -0.90` 不是拍脑袋的值：26.1 第一人称手臂把物品放在 `(±0.56, -0.52, -0.72)`，
  `item/generated` 的 firstperson 变换再给 `translation.x = 1.13`（×0.0625 = 0.0706）、
  `scale = 0.68`，所以水平居中需要 `-(0.56 + 0.0706) / 0.68 ≈ -0.93`；
  `-0.90` 只剩约 0.3 像素偏差。

### 3.5 手锯的 HUD 与第一人称动画

- **HUD 配方预览**：26.1 客户端拿不到全量配方（`Recipe#getResultItem()` 也已删除），
  所以由服务端在「主手手锯 + 副手供料」的签名变化时推 S2C 包
  `HandSawRecipesPacket(input, outputs)`；客户端存进 `item/HandSawRecipeCache`
  （按「物品 + 组件」匹配），`client/HandSawHudRenderer` 通过 Fabric
  `HudElementRegistry.addLast(...)` 在屏幕上方 1/3 处绘制配方格：
  18px 格子 + 4px 间距、最多 9 列 × 4 行，超出时用 `+N` 滑动窗口，当前配方描金边。
- **客户端判定策略**：`HandSawItem.hasCuttingRecipes()` 在客户端先查推送缓存，
  缓存里还没有这件原料时**乐观放行**（服务端才是权威），与搅拌杖「客户端只做结构判定」
  的既有范式一致。潜行右键切换配方、`use()/useOn()/onUseTick()` 全部走这条路径。
- **切削动画**：`client/HandSawItemModel`（物品定义类型 `create_hand_made:hand_saw`）
  把锯子按 `SAW_TARGET` 前伸并做小幅摆动；副手原料用一个
  `FixedItemRenderer`（`SpecialModelRenderer` + 子 `ItemStackRenderState`）预览。
  相位与音效共用 `StickyUseSession`，手别恒为 `MAIN_HAND`。
- **必须取消副手原版渲染**：26.3 里副手物品由 `FirstPersonHandsAndItemsRenderer.submitArmWithItem`
  绘制，方法是 private，Fabric 没有等价事件 → `mixin/client/FirstPersonHandsAndItemsRendererMixin`
  在 HEAD 处按同一条件 `cancel()`，否则预览层会和原版副手物品叠成两份。
- 坐标系仍按 3.4 的共轭公式；副手预览层是 `FIXED` 变换的子图层，
  自带 `T(-0.5)`，所以那一层**不补**尾部 `T(-0.5)`。
- 潜行左键整树砍伐、去皮 / 刮铜 / 去蜡仍走原逻辑（虚拟铁斧 + `AttackBlockCallback`）。

### 3.6 风箱 / 搅拌杖的第一人称动画

两者沿用 3.5 的同一套范式（自定义 `ItemModel` 类型 + 共轭坐标换算 + 必要时 mixin 取消副手渲染）。

**风箱 `create_hand_made:bellows`（`client/BellowsItemModel`）**

| 层 | 内容 | 实现 |
| --- | --- | --- |
| 1 | 风箱本体 | `models/item/bellows.json` 的 quads，局部变换 = 单位阵 |
| 2 | 副手介质预览 | `FixedItemRenderer` 子图层（`FIXED` 变换），画在本体之上 |

- 蓄力进度 = `getTicksUsingItem() / tools.bellows.charge_ticks`（运行时读配置），
  介质从画面外的 `START_*`（缩放 1.0）smoothstep 飞到 `TARGET_*`（缩放 0.2），
  朝向为 `YP 90° · XP 45°`（都乘 `modifier`），左手末尾再追加 180°。
- 只在「正在使用这一手的风箱 + 另一只手放着合法介质」时显示预览；
  `BellowsMediaRegistry.resolve()` 为空就不画。
- 介质那只手的原版渲染由 `FirstPersonHandsAndItemsRendererMixin` 取消（与 3.5 手锯共用同一个注入点），
  否则会看到两份介质。

**搅拌杖 `create_hand_made:stirring_staff`（`client/StirringStaffItemModel`）**

- 只有本体一层，靠改写 `localTransform` 做动画：
  - **起手**：位移插值到正前方加工位（`POS_X/POS_Y/POS_Z`）+ 6 次旋转把杖头从贴图对角线方向
    转成「斜指屏幕前方」；
  - **加工**：叠加一个水平小圆（`STIR_CIRCLE_RADIUS`），相位取「会话加工 tick」，
    周期 = `processing_ticks` 换算成「整数圈 / 件」（`STIR_CIRCLE_TARGET_TICKS = 20t ≈ 1 圈/秒`），
    每件边界相位回 0 不跳变，`STIR_CIRCLE_FADE_IN_TICKS` 做渐入。
- 镜像规律（实机定稿）：基准 `POS_X/POS_Y` 不乘 `modifier`、`POS_Z` 乘；
  圆偏移 X 乘 `−modifier`、Z 乘 `modifier`；两次 YP 与一次 XP 乘 `modifier`，两次 ZP 不乘。
- 时间参数（起手 / 单件加工时长）与 `StirringStaffItem` 共用 `ServerConfig` 与 `StickyUseSession`。

**灌注枪**：旧渲染器的旋转是注释掉的（只有 `pushPose` → 画原模型 → `popPose`），
等价于普通 JSON 模型，所以不需要自定义 `ItemModel`，现状与上游一致。

### 3.7 JEI 支持（`compat/jei/`，19 个类型里注册了 17 个）

JEI 插件走 Fabric 的 `jei_mod_plugin` entrypoint（键名与 Create Fly 自己的 `fabric.mod.json` 一致），
`depends` 里**故意不**声明 `jei`：没装 JEI 时插件类根本不会被加载，装了就自动出现配方页。
依赖用**完整 mod jar**（`compileOnly`）而**不是** `-fabric-api` 薄壳 —— 薄壳里只有 `mezz.jei.api`，
没有 `mezz.jei.common.Internal`。

| 类别 | UID 后缀 | 数据源（L1 + L3） | 布局抄自 |
| --- | --- | --- | --- |
| 手锯切削 | `hand_saw_cutting` | `CUTTING` + `HandMadeCuttingRecipe` | `SawingCategory` |
| 手锯切石 | `hand_saw_stonecutting` | 原版 `STONECUTTING` + `HandMadeStonecuttingRecipe` | 继承 `BlockCuttingCategory`（5×3 折叠，>15 并入同槽） |
| 冲压锤·置物台 | `hand_press_depot` | `PRESSING` + `HandMadePressingRecipe` | `PressingCategory` |
| 冲压锤·工作盆 | `hand_press_basin` | `COMPACTING` + `HandMadeToolRecipe` | `CompactingCategory` |
| 研钵研磨 | `mortar_milling` | `MILLING` + `HandMadeCrushingRecipe` | `MillingCategory` |
| 碾钵粉碎 | `crusher_mortar_crushing` | `CRUSHING`（去重 `MILLING`）+ L3 | `CrushingCategory` |
| 搅拌杖混合 | `stirring_staff_mixing` | `MIXING` + `HandMadeToolRecipe` | `MixingCategory` |
| 搅拌杖自动酿造 | `stirring_staff_auto_brewing` | `POTION` | `PotionCategory` |
| 指杆应用 | `pointer_application` | `DEPLOYING` + `ITEM_APPLICATION` + L3 | `DeployingCategory` |
| 风箱熔炼 / 烟熏 | `bellows_blasting` / `bellows_smoking` | `SMELTING`→`BLASTING`→`SMOKING` 三级去重 + L3（按 `fan_type`） | `FanBlastingCategory` |
| 风箱缠魂 / 洗涤 | `bellows_haunting` / `bellows_splashing` | `HAUNTING` / `SPLASHING` + L3 | `FanHauntingCategory` / `FanWashingCategory` |
| 灌注枪注液 | `hand_infusion_gun` | `FILLING` + `HandMadeFillingRecipe` | `SpoutFillingCategory` |
| 手工组装 | `hand_sequenced_assembly` | `hand_sequenced_assembly`（L3 `HandMadeSequencedAssemblyRecipe`） | 自建 177×92（照抄上游 `HandSequencedAssemblyCategory`） |

关键设计：

- **配方来源只有一个**：`JeiRecipeSource` → `mezz.jei.common.Internal.getClientSyncedRecipes()`
  （返回 MC 的 `RecipeMap`）。**不能**用 `level.getRecipeManager()` —— 26.1 客户端没有它，
  照抄上游会得到「类别存在但一条配方都没有」这种静默失败。JEI 的内部 API 只在这一处封装。
- **零显示代理**：L1 与 L3 在 26.1 里本来就实现了同一批接口，所以泛型直接绑接口就够：
  单输入多产物 6 类共用 `CreateSingleStackRollableRecipe`；工作盆 3 类共用 `BasinRecipe`
  （`MixingRecipe`/`CompactingRecipe`/`PotionRecipe`/`HandMadeToolRecipe` 都实现它）；
  指杆用 `ItemApplicationRecipe`；灌注枪用 `CreateRecipe<FillingInput>`。
  只有切石（`BlockCuttingDisplay`）和风箱熔炼/烟熏（自建 `display/BellowsCookingDisplay`）
  需要独立显示类型。上游那套 `asDeployerProxy` / `wrapAsBasin` / `asBellowsCookingProxy` 全部不需要。
- **装饰**：逐句照抄 **1.21 上游**（`neo-source/.../compat/jei/category/`）—— `AllGuiTextures` 的
  SHADOW / LONG_ARROW / DOWN_ARROW 按原坐标铺底，工具物品用
  `GuiGameElement.of(new ItemStack(ModItems.X)).at(x, y, z).scale(2).render(graphics)` **放大 2 倍**，
  并由 `AnimationTickHolder.getTicks()/getPartialTicks()` 驱动抖动：锯沿 45° 斜抖
  （`shake = sin(t × 0.4f) × 2.5f`）、研钵/碾钵/风箱纯 Y 轴抖、冲压锤用 `abs(sin)` 单向砸击、
  指杆与搅拌杖轻摇。**纹理坐标一律用 Create 26.1 自己类别的坐标**（那套是按我们的槽位布局摆的，
  箭头才会落在输入槽与输出槽之间）：锯 `(70,6)/(55,55)`、切石 `(31,6)/(16,50)`、
  磨石 `(85,32)/(43,4)/(32,40)`、粉碎 `(72,7)`、压机 `(61,41)/(52,54)`、
  风扇 `JEI_SHADOW(46,27)` + 带 `shift` 的 `JEI_LONG_ARROW` —— **只画一道影子**，
  不用 Create 在 `(65,39)` 的第二道底纹（放大 2 倍的物品压上去会显脏）。
  工具位置逐类挑面板空白带（`(72,4)` / `(66,16)` / `(72,30)` / 研钵 `(40,4)` 等），**不压任何槽位**。
  两个工作盆类别在 `BasinCategory.drawBackground` 之后调 `BasinSlots.drawBasin(graphics)`，只补**工作盆**：
  - 盆走**方块状态路径**并带倾角，照抄 1.21 上游 `StirringStaffMixingCategory.java:64-76`：
    `translate(w/2+3, 34)` + `Axis.XP.rotationDegrees(-15.5f)` + `Axis.YP.rotationDegrees(22.5f)` +
    `GuiGameElement.of(AllBlocks.BASIN.getDefaultState()).scale(23)`。
    26.1 写成 `.rotate(-15.5f, 22.5f, 0f).scale(2.3f).at(87, 32, 100)`；
    锤子 / 搅拌杖以 `z = 200` 叠在盆前。**不画搅拌器，也不画压机**。
  - **`scale` 语义两版不同，不能照抄 23**：`javap -p -c` 实测 26.1 的
    `BlockTransformRenderKey.update` 第一条指令就是 `size = scale * 16.0f + padding`——
    26.1 的 `scale` 是「16 px 的倍数」，1.21 的 `scale` 是「像素」，所以要 `/16`。
    `2.3 ⇒ 37 px`，与 1.21 截图里盆宽约占面板 1/5 的比例一致；照抄 23 会画出 368 px 的巨块盖住整个面板。
  - **燃烧器不要自己画**：`BasinCategory.drawBackground` 已经画了
    `BasinBlazeBurnerRenderState(new Matrix3x2f(pose), 91, 69, recipe.heat().visualizeAsBlazeBurner())`
    （javap 实证，offset 94-120），连带 `JEI_HEAT_BAR(80,88)` / `JEI_NO_HEAT_BAR(80,88)` /
    `JEI_SHADOW(81,68)` / `JEI_LIGHT(81,88)` / 加热等级文字。再补一个就是盆下**两个**燃烧器。
    盆的位置因此对准它：燃烧器占 `91..121 × 69..105`，中心 x = 106，37 px 的盆放 `(87, 32)`，底边正好压在燃烧器顶边。
  - **光照缺口**：26.1 的 `BlockTransformElementRenderer.prepare` 硬写 `createFullDark()`，
    没有 1.21 的 `lighting(DEFAULT_LIGHTING)` / `atLocal(0, 1.65, 0)`，所以盆会比上游略暗——能力缺口，不是参数问题。
  **三种错误画法**（都试过、都不对）：16×16 小图标、`graphics.item(...)`、把装饰换成 Create 的 3D 机器模型。
- **未注册 2 个类型**：`hand_press_basin_auto_square` / `stirring_staff_auto_shapeless`
  （工作台配方 → 工作盆语义）。26.1 的 `BasinRecipe` 只有 `matchCraftingRecipe` / `applyCraftingRecipe`
  （运行期 `BasinInput` 入口），**没有** `convertShaped` / `convertShapeless`，做不出可显示的
  `BasinRecipe`，因此不注册，也不自造 3×3 布局。
- 上游对灌注枪的「转换配方」（`SpoutCategory.consumeRecipes`）26.1 已无该入口，本期不做。
- **dev 内不会加载 JEI**：Loom 1.19.4 没有 `modLocalRuntime`；需要 `runClient` 里目视时，
  把 JEI 的发布 jar 丢进 `run/mods/`。

### 3.8 Mod Menu 支持（`compat/modmenu/`）

装了就自动生效，没装就完全无痕 —— 走 `modmenu` entrypoint，`depends` 里**不**声明 `modmenu`：
Mod Menu 自己扫 entrypoint 时才实例化 `CreateHandMadeModMenu`，没装时这个类连加载都不会发生，
所以 `compileOnly` 足够。

| 文件 | 作用 |
| --- | --- |
| `CreateHandMadeModMenu` | 实现 `ModMenuApi#getModConfigScreenFactory()`，返回配置界面工厂 |
| `CreateHandMadeConfigScreen` | 继承原版 `OptionsSubScreen`，把 `ServerConfig` 的 18 项排成原版样式的滚动列表 |

界面**复用原版自己的选项界面**：`CreateHandMadeConfigScreen` 只填 `addOptions()`，
滚动、分组标题、「左侧标签 + 右侧控件」的行排布、底部「完成」按钮全部由原版
`OptionsList` / `HeaderAndFooterLayout` 提供 —— 外观与手感跟「视频设置 / 控制」那类界面完全一致，
也白拿滑块拖拽、循环按钮、旁白（narration）与尺寸变化后的重布局。

每项配置被包装成一个 `OptionInstance`：

| 配置类型 | 控件 | 构造方式 |
| --- | --- | --- |
| `IntValue` | 原生滑块 | `new OptionInstance.IntRange(min, max)` |
| `DoubleValue` | 原生滑块（映射到自己的区间） | `UnitDouble.INSTANCE.xmap(pct -> min + pct * span, v -> (v - min) / span)` |
| `BoolValue` | ON / OFF 循环按钮 | `OptionInstance.createBoolean(...)`（开关文案用原版 `options.on` / `options.off`） |

7 个工具分组标题复用既有翻译键 `create_hand_made.configuration.tools.<tool>`，
每行悬浮提示复用该组的 `.tooltip`。值一改就写回 `ServerConfig`，点「完成」时 `save()` 落盘
（与 `/createhandmade config` 命令同一份 JSON）。

- **不引 Cloth Config**：18 个扁平数值项，`ServerConfig` 已是唯一真相源（含夹紧、序列化、
  `ServerConfigSyncPayload` 同步），原版控件够用，引第三方库只会多一层要跟着 MC 版本追的依赖。
- **两条版本线共用同一份代码**：26.1.2 与 26.2 的 `OptionsSubScreen` / `OptionsList` /
  `OptionInstance` 签名逐字一致，唯一差别是 `OptionInstance` 构造器最后一参从
  `java.util.function.Consumer<T>` 换成了 `OptionInstance.ValueUpdateListener<? super T>`——
  两者都是单抽象方法的函数式接口，传方法引用在两条线上都能编译（已实测双线通过）。
- 返回父界面在 26.2 只有 `Minecraft#setScreenAndShow`（`setScreen` 已删除），
  它内部是 `Gui#setScreen` + `renderFrame(false)`；26.1.2 两个方法都有，所以统一用前者。

### 3.9 物品提示（tooltip，`client/CreateHandMadeTooltips`）

8 件工具的提示内容**直接复用 Create 自己的提示体系**，而不是手写 `appendHoverText`：
`CreateHandMadeClient` 里调一次 `AllItemTooltips.register(item, "item.create_hand_made.<tool>")`，
Create 的 `ItemStackMixin#appendTooltip` 随后就能按物品在 `TooltipModifier.REGISTRY` 里查到
`ItemDescription.Modifier`，把语言文件里的摘要与「条件 → 行为」逐行排出来 —— 灰底摘要、术语斜体、
分隔线全部与原版 Create 物品一致。

| 语言键 | 含义 |
| --- | --- |
| `item.create_hand_made.<tool>.tooltip.summary` | 一句话摘要 |
| `item.create_hand_made.<tool>.tooltip.conditionN` | 使用条件 |
| `item.create_hand_made.<tool>.tooltip.behaviourN` | 该条件下的效果 |

- 这套键在移植前就随上游写好了，但一直**没有任何东西去读**：Create Fly 只渲染注册过
  `TooltipModifier` 的物品，其余物品原样返回，所以之前物品提示里只有名字和耐久条。
- 8 件工具全部登记（含注液枪 —— 它另有 `appendHoverText` 显示储液量，两段内容并存）。
- 跟随 Create 客户端配置里的 `tooltips` 开关，关掉后与 Create 自身物品一起消失。
- 注册代码必须留在客户端（`com.zurrtum.create.client` 包），专用服务端不加载。
- 26.2 与 26.1.2 的 `AllItemTooltips.register(Item, String)` / `ItemDescription` 签名逐字一致，
  两条线共用同一份代码。


### 3.10 上游 0.6.1 → 0.6.3 的移植

上游 `main` 线（1.21.1 NeoForge）从 0.6.1 到 0.6.3 的内容已并入本项目。核心变化是**风箱介质
从「四个内置枚举」变成了「任意鼓风类型 + 数据包表」**，其余是物流/堆叠/API 的修补。

| 上游版本 | 内容 | 本项目的落地位置 |
| --- | --- | --- |
| 0.6.1 | 风箱介质支持第三方鼓风类型（不再局限于内置四种） | `bellows/BellowsFanTypes`、`bellows/BellowsMediaRegistry`（684 行重写）、`item/BellowsItem` |
| 0.6.1 | 介质表可同时枚举「物品 / 流体 / 催化剂」，并带优先级 | `bellows/BellowsMediaEntry`（`fluids`/`catalysts`/`priority`） |
| 0.6.1 | 自动发现：扫 `<ns>:fan_processing_catalysts/*` 与 `<ns>:fan_catalysts/*` | `BellowsMediaRegistry` 的自动发现流程 |
| 0.6.1 | JEI 里每个第三方鼓风类型一个独立类别 | `compat/jei/display/BellowsExclusiveDisplay`、`compat/jei/category/BellowsExclusiveCategory` |
| 0.6.1 | 服务端可禁用某类型 / 改优先级 | `ServerConfig` 的 `tools.bellows.bellows_type_overrides`（`<type_id>=none` 或 `<type_id>=整数`） |
| 0.6.2 | 带液体/进度的物品无法被物流请求打包（值语义） | `InfusionGunContents` / `MortarContents` 手写 `equals`/`hashCode` |
| 0.6.2 | 手锯「看起来相同却不堆叠」 | `HandSawItem` 切回默认配方时**移除**组件，入包一 tick 自愈 |
| 0.6.2 | 公开工具 API | `api/CreateHandMadeApi`（`API_VERSION = 1`） |
| 0.6.2 | 灌注枪液体层改走物品渲染 | `client/InfusionGunFluidModel` + `client/FluidLayerRenderer` |
| 0.6.3 | 专用服务器吸取流体时崩溃 | 本项目本来就绕过 `FluidFX`，直接建 `FluidParticleData` |

- `recipe/FanType.java` 已删除（上游同步删除）。配方 JSON 的 `fan_type` 现在写**类型 id**
  （`create:blasting`）；裸名（`blasting`）会自动补 `create:` 前缀，旧数据包照常读。
  详见 `docs/RECIPE_API.md`。
- 上游 0.6.2 起要求 Create 6.0.10+。本项目两条线依赖的 Create Fly 是 6.0.9-4 / 6.0.9-2，
  所需 API 完全重叠，因此 `depends.create` 的下限**不动**。
- 液体层不是上游的 BEWLR（Create Fly 26.1 已删 `CustomRenderedItemModelRenderer`），
  而是 `minecraft:composite` + 自定义 `ItemModel` + `SpecialModelRenderer`：
  `items/infusion_gun.json` 把「枪本体模型」与「液体层模型」拼起来，液体画在枪身正面之后
  （`z = 0.49`），靠枪贴图的透明窗口露出 —— 等效于上游「先画液体再画枪身」。
  第一/第三人称手持、掉落物、展示框不画液体（平面液体会像浮空的水方块）。

---

### 3.11 上游 0.8.1 的移植

- **合成手套** `create_hand_made:crafting_glove`（耐久 256）：右侧水平相连的置物台网格整体当工作台网格，
  蓄力 `tools.crafting_glove.charge_ticks`（默认 16 tick）后合成；支持原版 `minecraft:crafting`、
  `create:mechanical_crafting` 与本模组 L3 `create_hand_made:crafting_glove_recipe`；受**批量附魔**
  `create_hand_made:batch_crafting` 影响一次合成 2/4/8 份；JEI 有「手动合成」「无动力合成」两个类别。
- **批量附魔 `batch_crafting`**：`data/create_hand_made/enchantment/batch_crafting.json`（1~3 级，等级每级翻倍）。
  三条获取来源各有开关：附魔台（`batch_crafting.enchanting_table`）、图书管理员交易（`batch_crafting.villager_trades`）、
  宝箱战利品（`batch_crafting.chest_loot`，Fabric 侧用 `LootTableEvents.MODIFY_DROPS` 实现 `enchantment/BatchCraftingLoot`）。
- **配置新增键**（`ServerConfig`）：`tools.hand_saw.process_full_stack`、`tools.press_hammer.crit_damage_percent`（默认 150）、
  `tools.press_hammer.process_full_stack`、`tools.crafting_glove.{charge_ticks,max_depots}`、
  `tools.bellows.{push_strength,blast_ignite_seconds,smoke_ignite_seconds,haunting_seconds,vanilla_fan_only}`、
  `tools.infusion_gun.capacity`（默认 1000）、`debug.{enable_debug,verbose_recipe}`、`api.fire_tool_used_events`、
  `compat.enable_jei`、`batch_crafting.{enchanting_table,chest_loot,villager_trades}`。
- **Java API 升到 v3**：`api/HandMadeResult`、`api/ToolUseEvents`（工具使用事件）、`api/ToolDamage`、`api/RecipeMatch`，
  `CreateHandMadeApi` 新增 `findRecipeFor` / `toolTypeOf` / `pressBasin` / `cutWithSaw` / `grindMortarOnce` 等带 `simulate`
  的写操作（Fabric 侧事件用 `Event<Listener>`，没有 NeoForge 的 capability）。
- **JEI**：新增 `HandCraftingGloveCategory`（两个手套类别）、`AnimatedCraftingGloveDepot`；各风箱 / 合成类别
  改为先判 `getIngredients().isEmpty()`；合成手套与精压机同套动画。
- **未移植**（NeoForge 专用）：`ClientConfig`、`ModLootModifiers` / `BatchCraftingSources`（反射改 `HolderSet.Named#bind`）、
  `network/UpdateServerConfigListPayload`、`kubejs/*` 与 `HandMadeConfigScreen`（我方用 `compat/modmenu/CreateHandMadeConfigScreen`）。

## 4. NeoForge → Fabric 的等价替换

| NeoForge | Fabric |
| --- | --- |
| `PlayerInteractEvent.RightClickBlock` | `UseBlockCallback`（命中时在回调内手动调用 `use()` / `startUsingItem()`，返回 `CONSUME` 短路整个 `useItemOn`） |
| `PlayerInteractEvent.LeftClickBlock` | `AttackBlockCallback`（只覆盖 START） |
| `BlockEvent.BreakEvent` | `PlayerBlockBreakEvents.AFTER` |
| `ServerTickEvent.Post` | `ServerTickEvents.END_SERVER_TICK` |
| `PlayerEvent.PlayerLoggedOutEvent` | `ServerPlayConnectionEvents.DISCONNECT` |
| `AttackEntityEvent` 扣耐久 | `DataComponents.WEAPON` |
| `CriticalHitEvent` / `LivingKnockBackEvent` | 在 `releaseUsing()` 命中实体分支内直接补伤害 + `knockback()` |
| `Capabilities.FluidHandler.BLOCK` | `FluidHelper.getFluidInventory(Level, BlockPos, Direction)` → `FluidInventory` |
| `ItemAbilities` / `getToolModifiedState` | 委托虚拟铁斧 `Items.IRON_AXE.useOn(...)` |
| `ModConfigSpec`（SERVER） | 自建 JSON（见上） |

---

## 5. 26.1 / Create Fly 带来的 API 变化（移植时踩过的坑）

- `Level.isClientSide` 字段 → `isClientSide()`；`Level.random` → `getRandom()`。
- `Item.use()` 返回 `InteractionResult`；`getUseAnimation()` 返回 `ItemUseAnimation`；
  `releaseUsing()` 返回 `boolean`；`getEnchantmentValue()` 移除 → `Item.Properties.enchantable(15)`。
- `InteractionResult` 无 `sidedSuccess`：客户端用 `SUCCESS`、服务端用 `SUCCESS_SERVER`；
  `CONSUME` 表示不挥手。
- `appendHoverText(ItemStack, Item.TooltipContext, TooltipDisplay, Consumer<Component>, TooltipFlag)`。
- `ItemStack.getCraftingRemainingItem()` 移除 → `DataComponents.USE_REMAINDER`。
- `Recipe` 只有 `assemble(T)`（无 `registryAccess`、无 `getResultItem`）。
- **配方只在服务端可用**：26.1 不再把全量配方同步给客户端，客户端只拿 property set /
  切石配方。因此 `HandMadeRecipePool` 走 `level.getServer().getRecipeManager()`，客户端返回空列表；
  客户端只做结构判定，真正的配方校验放服务端。
- **Create Fly 在加载期已把序列组装展开成普通配方**，所以配方池天然覆盖序列组装，
  不需要 `SequencedAssemblyRecipe.getRecipe`。
- Create Fly 的配方全部改写成 `record` + `MapCodec` / `StreamCodec`：
  `StandardProcessingRecipe`、`ProcessingRecipe`、`ProcessingRecipeParams`、
  `IRecipeTypeInfo` 都不存在了。
- `BasinRecipe` 没有静态 `match` / `apply`。**不能**简单换成
  `recipe instanceof BasinRecipe` —— 原版 `ShapelessRecipe` / `ShapedRecipe`
  **不实现** `BasinRecipe`，旧版的静态入口内部会分派到
  `BasinRecipe.matchCraftingRecipe` / `applyCraftingRecipe`。直接写 `instanceof`
  会让「搅拌杖手工搅拌工作台无序配方」「冲压锤把工作台配方压成方块」静默失效
  （现象：右键工作盆完全没反应）。统一走 `recipe/BasinRecipeCompat` 的三路分派。
- `BasinBlockEntity` 没有 `inputInventory` → `basin.itemCapability`
  （`BasinInventory implements ItemInventory extends Container`）。
- `DepotBlockEntity.getHeldItem()` 返回 `@Nullable TransportedItemStack`（不是 `ItemStack`）。
- `FluidInventory.extract/insert` 返回 `int`（实际转移量）。
- **流体单位变了（灌注枪踩过的坑）**：NeoForge 版 Create 的 `FluidStack` 以 mB 计数
  （1 桶 = 1000 mB），Create Fly 改走 Fabric Transfer API，以 **droplets** 计数
  （**1 桶 = 81000 droplets，1 mB = 81**，1 瓶 = 27000）。所有 `FluidStack.getAmount()`、
  `FluidIngredient.amount()`、配方 JSON 的 `amount` 都是 droplets。
  本模组对外仍按 mB 表达（枪容量 1000 mB、单次抽取 25 mB），跨边界统一用
  `InfusionGunContents.DROPLETS_PER_MB` 换算。若直接沿用 1000，会出现
  「枪显示满 1000 但工作盆水量几乎不动」「吸一格水只存 12 mB」「12 mB 能放回一整格水」
  「注液配方永远凑不够一瓶 27000」等一串现象。
- `BasinBlockEntity` 的流体库存 `BasinFluidHandler` 有 4 个槽位：
  **0/1 = 输出罐，2/3 = 输入罐**，容量各 81000 droplets（1 桶）。`isValid()` 对输出槽返回
  false（禁止插入），所以 `insert` 只会进输入罐；`extract` 则从 0 开始扫，
  先抽输出罐。
- `AllDamageSources.get(level).fan_lava` / `.fan_fire`；`entity.hurt` → `entity.hurtServer(...)`。
- `CreateRegistries.FAN_PROCESSING_TYPE`（`CreateBuiltInRegistries` 里没有）。
- **26.1 的配方 JSON 格式变了**：`Ingredient` 现在是字符串，
  `{"item": "minecraft:stick"}` → `"minecraft:stick"`，
  `{"tag": "c:plates/iron"}` → `"#c:plates/iron"`。本模组所有数据文件已按新格式重写。
- `RecipeType.register(String)` 只会注册到 `minecraft:` 命名空间，
  自定义命名空间必须自己 `new RecipeType<>(){}` 再 `Registry.register(BuiltInRegistries.RECIPE_TYPE, id, ...)`。
- `ItemParticleOption` 构造器改为接受 `Item` 或 `ItemStackTemplate`（不再接受 `ItemStack`）。
- `ChunkPos(BlockPos)` 构造器移除 → `ChunkPos.containing(pos)`。
- `UseOnContext#getHitResult()` 变为 `protected`。
- **26.1 的物品渲染是「数据 → 提交」两段式**：`assets/<ns>/items/<id>.json` 解析成
  `ItemModel`，`update()` 只往 `ItemStackRenderState` 里装图层（quads / special model / 变换），
  真正绘制由 `SubmitNodeCollector` 在提交阶段完成。自定义模型类型用
  `ItemModels.ID_MAPPER.put(id, MAP_CODEC)` 注册（该字段已被
  `fabric-transitive-access-wideners-v1` 放宽为 public，且是 `LateBoundIdMapper`，
  客户端初始化时补注册即可，晚于原版 `bootstrap()` 也没问题）。
- **26.1 的物品模型多了一层「物品定义」**：`assets/<ns>/models/item/*.json` 只是模型本身，
  还必须为每个物品提供 `assets/<ns>/items/<id>.json` 来声明用哪个模型：

  ```json
  {
    "model": {
      "type": "minecraft:model",
      "model": "create_hand_made:item/press_hammer"
    }
  }
  ```

  缺这一层时物品会渲染成紫黑方块（"missing model"）。原版 26.1 有 1507 个这样的文件。
  另外模型里的 `parent` 建议写全命名空间（`minecraft:item/handheld`）。

---

### 5.1 26.1.2 → 26.2 的差异（四处）

从 26.1.2 线升到 26.2 线，**业务代码只动了 3 行 + 1 处 mixin 方法名**，其余全是版本号：

| 变化 | 26.1.2 | 26.2 | 处理 |
| --- | --- | --- | --- |
| 实体类型常量搬了家 | `EntityType.SNOW_GOLEM` / `.BLAZE` | **`EntityTypes`** 类的 `SNOW_GOLEM` / `BLAZE` | `BellowsItem` 改用 `EntityTypes.*`（多一行 import） |
| 击退必须带伤害来源 | `knockback(power, x, z)` | `knockback(power, x, z, DamageSource, float[, boolean])` | `PressHammerItem` 传 `player.damageSources().playerAttack(player), 0.0f`；强度仍是 `2.4 × (1 - 击退抗性)`（方法内部只把 power 乘该系数，第 5 个 float 不参与） |
| 手中渲染方法改名 | `ItemInHandRenderer.renderArmWithItem` | **`submitArmWithItem`**（参数表完全一致） | `mixin/client/ItemInHandRendererMixin` 的 `@Inject(method = ...)` 改方法名 |
| Create Fly 版本号更「低」 | `6.0.9-4` | `6.0.9-2`（26.2 线的 build 号从 1 重排） | `fabric.mod.json` 的 `depends.create` 放宽到 `>=6.0.9-2`；**若沿用 `>=6.0.9-4`，loader 会直接拒绝加载** |
| 切屏方法只剩一个名字 | `Minecraft#setScreen` | **`setScreenAndShow`**（`setScreen` 已删除） | `CreateHandMadeConfigScreen` 改用 `setScreenAndShow`（该方法 26.1.2 也有，两条线共用一份代码） |

**Mod Menu 侧零改动**：Mod Menu 从 18.1.0-beta.1 升到 20.0.4，但
`com.terraformersmc.modmenu.api.ModMenuApi`、`ConfigScreenFactory`、`"modmenu"` entrypoint 键名完全一致，
配置界面代码与 26.1.2 线逐字相同。唯一的差异是上面表格最后一行的方法名。

**JEI 侧零改动**：JEI 从 29.x 跳到 **30.x**（`30.48.0.244`），但 `mezz.jei.common.Internal.getClientSyncedRecipes()`
与 `IRecipeCategory` 的 6 个抽象方法、`IRecipeType.create(Identifier, Class)` 全部不变，
14 个类别与 `JeiRecipeSource` 一行没改就通过编译。

**Create Fly 26.2 的 JEI 兼容层签名与 26.1.2 逐字一致**（`CreateCategory`、`BasinCategory` 的静态 helper、
`addChanceSlot` / `addFluidSlot` / `drawBackground` 等），所以类别代码不需要跟着改。

---

### 5.2 26.2 → 26.3 的差异（七处）

从 26.2 线升到 26.3 线，**业务代码动了 9 个文件（其中 1 个 mixin 重写、1 个新增）、4 个模型文件的
一行、外加两个 mixin 目标**，其余全是版本号。26.3 的 API 变动集中在第一人称渲染与实体状态：

| 变化 | 26.2 | 26.3 | 处理 |
| --- | --- | --- | --- |
| 第一人称手部渲染整类被拆 | `ItemInHandRenderer` | **`FirstPersonHandsAndItemsRenderer`** | mixin 类跟着改名 |
| 手部渲染入口方法 | `renderArmWithItem(AbstractClientPlayer, ...)` → `submitArmWithItem(AbstractClientPlayer, ...)` | **`submitArmWithItem(PlayerRenderState, FirstPersonHandsAndItemsRenderState, ...)`**（玩家状态被提取进 render state，`AbstractClientPlayer` 参数没有了） | `FirstPersonHandsAndItemsRendererMixin` 改描述符；判定所需的玩家改从 `Minecraft.getInstance().player` 取（渲染就在客户端渲染线程上跑） |
| 伤害标记字段被删 | `Entity.hurtMarked`（public 字段） | 只剩 `protected void markHurt()` | 新增 `mixin/EntityAccessor`（`@Invoker("markHurt")`），`BellowsItem` 改走 accessor |
| 无敌帧字段变 private | `Entity.invulnerableTime`（public 字段） | `getInvulnerableTime()` / `setInvulnerableTime(int)` | `PressHammerItem` 改访问器 |
| 挥动动画只剩三参形态 | `LivingEntity#swing(InteractionHand, boolean)` | `swing(InteractionHand, SwingAnimation, boolean)` | `PressHammerItem` 传物品的 `getInteractAnimation()`；26.3 把「挥动动画」拆成了 attack / interact 两份，`use()` 路径取 interact |
| 丢弃物品的方法搬了家 | `Player#drop(ItemStack, boolean)` | **`LivingEntity#drop(ItemStack, boolean, Prediction)`** | `HandSawItem` 传 `Prediction.SERVER_ONLY`（服务端权威，与 Create Fly 自身一致） |
| 图层的 quad 列表改为整体设置 | `LayerRenderState#prepareQuadList()`（可变列表） | **`setQuads(ItemQuads)`** | 4 个 `ItemModel` 改成 `layer.setQuads(ItemQuads.split(quads.getAll()))`，`split` 按材质把 quad 分成 solid / translucent 两桶（Create Fly 的模型同一写法） |
| 背包回填要多一个预测模式 | `Inventory#placeItemBackInInventory(ItemStack)` | `(ItemStack, Prediction)` | `CrusherMortarItem` / `MortarItem` 传 `Prediction.SERVER_ONLY` |
| 末影人类名大小写变了 | `EnderMan` | **`Enderman`**（包路径不变） | `BellowsItem` 的 `instanceof` 与 import |

**「静默」的一项**：26.3 把 Blaze3D 的渲染类拆去了 `com.mojang.renderpearl.api`（268 个类）。
本模组**没有**在源码里点名那些搬家的类（只用 `RenderPipelines.GUI_TEXTURED`、
`Sheets.translucentItemSheet()`、`TextureAtlasSprite` 这类入口），所以这次拆分对源码是透明的，
一处也没改——但下次若升级 renderpearl 线，需要重新核对 `GuiGraphicsExtractor` 的 `blit` 重载。

**JEI / Mod Menu 侧零代码改动**：JEI 从 `30.48.0.244` 升到 `31.25.0.136`（`jei-26.3-fabric`），
15 个被导入的 API 类**没有**一个成员被删；Mod Menu 从 `20.0.4` 升到 `21.0.2`，
`ModMenuApi` / `ConfigScreenFactory` 的签名逐字一致。

**Create Fly 侧零代码改动**：26.3 的 Create 源树与 26.2 相比 719 个文件有差异，但本模组导入的 14 个
Create 类里没有一个删掉了本模组用到的成员（`PotionRecipe#register` 被删，但本模组只在 javadoc 里提过它）。
前置因此只是换了 jar：`create-fly-26.3-6.0.9-3.jar`（版本号 `6.0.9-3`，26.3 线重排过 build 号）。

---

## 6. 与 1.20.1 两条线的移植差异对照

1.20.1 的 Forge 版与 Fabric 版是同一条上游的两个分支，本线（Fabric 26.3）另起一条。
三者做法对照（1.20.1 侧的事实取自各自仓库的 `README.md` 与 `PORTING_GUIDE.md`，本线侧以本仓库源码为准）：

| 主题 | 1.20.1 Forge | 1.20.1 Fabric | 本线 Fabric 26.3 |
| --- | --- | --- | --- |
| 注册 | `DeferredRegister` + `CreateRegistrate` 并存，`REGISTRATE.register()` 在所有 builder 建好后最后调 | `CreateRegistrate`（Registrate）+ `BuiltInRegistries`，`REGISTRATE.register()` 在 `onInitialize()` 末尾调 | 无 Registrate：`Registry.register(BuiltInRegistries.*, id, ...)`（见 `ModRegistration`） |
| 网络 | `SimpleChannel` 双向 | `me.pepperbell.simplenetworking` 双向（Create Fabric 自带） | 自定义 `CustomPacketPayload` + `PayloadTypeRegistry`，7 个 S2C 包 |
| 流体单位 | `net.minecraftforge.fluids.FluidStack`，mB 计数（1 桶 = 1000） | `porting_lib.fluids.FluidStack`，**droplet** 计数（1 桶 = 81000，1 mB = 81） | Create Fly 走 Fabric Transfer API，`FluidStack` 同样以 droplet 计数（1 桶 = 81000，1 mB = 81） |
| 配置 | `ForgeConfigSpec` | 仍是 `ForgeConfigSpec` + `ModConfig.Type.SERVER`，由 Forge Config API Port 承载，注册入口是 `ForgeConfigRegistry.INSTANCE.register(...)` | 自建 JSON（`config/create_hand_made-server.json`）+ 服务端下发 |
| 物品属性 | `ItemAttributeModifierEvent` | 覆写 `Item#getDefaultAttributeModifiers(slot)`，mixin 补工具槽位 | 同 1.20.1 Fabric |
| 物品自定义渲染 | `initializeClient` + `IClientItemExtensions` / `SimpleCustomRenderer`，渲染器 `extends CustomRenderedItemModelRenderer` | `CreateRegistrate.customRenderedItem(...)`，渲染器仍是 `CustomRenderedItemModelRenderer` | Create Fly 26.1 已删 BEWLR：改为自定义 `ItemModel` 类型（`client/*ItemModel`）+ `SpecialModelRenderer` + `ItemInHandRendererMixin` |
| 角标 / 手持渲染 | `IItemDecorator` / `RenderHandEvent` | `GuiGraphicsDecorationsMixin` + `ItemInHandRendererMixin` | `CreateHandMadeTooltips`（Fabric `TooltipModifier`）+ `ItemInHandRendererMixin` |
| 持久化数据 | `Entity#getPersistentData()` | `EntityPersistentDataMixin` + `util.PersistentDataHolder` | 无此处方：玩家标记用原版实体 NBT 标签（`GuideBookGiver`），方块侧用 Create 自己的同步数据（`BellowsItem`） |
| 附魔来源 / 战利品注入 | `GlobalLootModifier` | `LootTableEvents` | `LootTableEvents.MODIFY_DROPS`（`enchantment/BatchCraftingLoot`） |
| 工具使用事件（Java API） | Forge 事件总线事件 `HandMadeToolUsedEvent` | 改为 `ToolUseEvents.TOOL_USED.register(listener)`（破坏性变更） | `ToolUseEvents.EVENT`（Fabric `Event<Listener>`），见 `api/ToolUseEvents` |
| Java | 17 | 17 | 25 |
| Gradle 守护进程 JVM | — | 必须 JDK 25（fabric-loom 1.19.x 强制），模组编译目标仍是 17 | 必须 JDK 25（`gradle/gradle-daemon-jvm.properties`），模组编译目标 25 |
| 第三方集成 | JEI、EMI、KubeJS、Patchouli、车万女仆 | JEI、EMI、KubeJS、Patchouli、Mod Menu | JEI、Mod Menu；**无 KubeJS**（Fabric 26.x 上没有） |
| 连接 API 的变化 | 1.20.1 → 1.21.1（上游 `main` 线） | 同上 | 26.1 起不再混淆，官方 Mojang 映射，详见 §5 |

要点小结：

- 1.20.1 的两条线只差在加载器适配（事件、网络、配置承载、注册、渲染挂钩），**Create 侧的 API 是一致的**；
  本线还多一层 Create Fly 的 API 变更（`ProcessingRecipe` 变 `record`、`BasinRecipe` 没有静态 `match`/`apply`、流体单位换 droplet），
  这些见 §4 与 §5。
- 1.20.1 Fabric 用 `porting_lib_fluids` 做 FluidStack；本线直接用 Create Fly 的 Fabric Transfer API（`FluidInventory` / `FluidStack`）。
- 三线的 `mod_version` 同为 `0.8.1-beta`（1.20.1 Forge 线是 `0.8.1.1`）。

来源：`C:\Users\Colin\Desktop\chm-1.20`（1.20.1 Fabric：`README.md`「与 Forge 版的差异（移植要点）」、「`PORTING_GUIDE.md`」）、
`C:\Users\Colin\Desktop\create-hand-made-1.20.1`（1.20.1 Forge：`README.md`）。

---

## 7. 已知缺失 / 暂缓项

| 项 | 原因 | 影响 |
| --- | --- | --- |
| **KubeJS 支持** | KubeJS 在 Fabric 26.2 上不存在 | 已彻底移除：`kubejs` 包、`kubejs.plugins.txt`、`recipe_schema` 全部删除。L3 配方改为纯数据包 JSON。 |
| **JEI 的两个自动类别** | 26.1 的 `BasinRecipe` 没有 `convertShaped` / `convertShapeless`（只有运行期 `BasinInput` 入口），做不出可显示的 `BasinRecipe` | `hand_press_basin_auto_square` / `stirring_staff_auto_shapeless` 不注册；其余 17 个类别正常（见 §3.7）。 |
| **灌注枪物品栏液体底图** | ~~`GuiGraphicsMixin` 依赖已变更的 26.1 渲染 API~~ 已用 `minecraft:composite` 物品模型 + `FluidLayerRenderer`（`SpecialModelRenderer`）重新实现，见 3.10 | 已恢复：枪身之后按液面高度画流体，本体不透明像素在前、液体在后（`FLUID_Z = 0.49`）。 |
| **`ServerConfigPayload` 客户端同步** | 需要自建 S2C 包 | 目前两端各自读本地 JSON。单人游戏完全一致；多人游戏里客户端与服务器的计时参数若被改过可能不同步（默认值下无影响）。 |
| **`docs/JAVA_API.md`** | 本仓库未附（上游有） | 需要方法级清单时看 `src/main/java/com/alben/createhandmade/api/` 或上游 GitHub 仓库 |
| **游戏内手册（26.2 / 26.3 线）** | 这两条线未打包 Patchouli 手册资源，也没有 `/chm` 命令（26.1.2 线才有） | 游戏内没有手册，其余功能不受影响 |
| **`neo-source/`** | 这两条线没有（26.1.2 线保留作移植参考） | 仅影响移植对照，不影响构建 |

Create 的 `CustomRenderedItemModelRenderer` 那一套在 Create Fly 里已删除，但**全部 3D 手持渲染都已恢复**：
研钵、碾钵、手锯、风箱、搅拌杖各自注册了自定义 `ItemModel` 类型（见 3.4 ~ 3.6）。
灌注枪的旧渲染器本身是空操作（旋转被注释掉，只有 `pushPose` → 画原模型 → `popPose`），
所以普通 JSON 模型与上游等价，不需要自定义类型。

启用的 mixin 共四个：

- `mixin/EnchantingTableGateMixin` —— 让 `batch_crafting.enchanting_table` 关掉时附魔台不再给出「批量加工」附魔。
- `mixin/EntityAccessor` —— `@Invoker("markHurt")`：26.3 删掉了 `Entity.hurtMarked` 字段，风箱改走这个 accessor。
- `mixin/client/FirstPersonHandsAndItemsRendererMixin` —— 手锯切削 / 风箱蓄力时取消「已被预览副本替代」的那只手的原版渲染（见 3.5、3.6）。
- `mixin/client/GuiGraphicsExtractorAccessor` —— 打开 `GuiGraphicsExtractor.guiRenderState`，供 JEI 类别发 Create 的 Picture-in-Picture 状态（如 `ManualBlockRenderState` 画工作盆）。
---

## 8. 目录结构

```
fabric/
├─ build.gradle / gradle.properties / settings.gradle
├─ gradle/gradle-daemon-jvm.properties  ← 钉 Gradle 守护进程用 JDK 25
├─ libs/create-fly-26.3-6.0.9-3.jar     ← 本地缓存，已 gitignore（依赖走 Modrinth Maven）
├─ src/main/java/com/alben/createhandmade/
│  ├─ CreateHandMade.java                 主入口 + 事件接线
│  ├─ CreateHandMadeClient.java           客户端入口（粒子工厂 + 网络接收器）
│  ├─ ServerConfig.java                   自建 JSON 配置
│  ├─ ModDataComponents.java
│  ├─ bellows/                            风箱介质表（数据包 + 自动发现）
│  ├─ client/                             客户端状态 + 5 个自定义 ItemModel + 手锯 HUD
│  ├─ compat/jei/                         JEI 插件：17 个类别 + 唯一配方来源 + 2 个 display record
│  ├─ compat/modmenu/                     Mod Menu 入口 + 原生配置界面
│  ├─ item/                               9 个工具 + 注册 + 手锯配方缓存
│  ├─ mixin/EnchantingTableGateMixin.java
│  ├─ mixin/EntityAccessor.java
│  ├─ mixin/client/FirstPersonHandsAndItemsRendererMixin.java + GuiGraphicsExtractorAccessor.java
│  ├─ network/                            7 个 S2C 包
│  ├─ particle/
│  ├─ recipe/                             配方池 / 类型 / 序列化器 / L3 record
│  └─ util/
├─ src/main/resources/
│  ├─ fabric.mod.json
│  ├─ create_hand_made.mixins.json
│  ├─ assets/create_hand_made/            模型 / 纹理 / 语言 / 粒子
│  └─ data/create_hand_made/              合成配方 + 风箱介质
```

`repo/` 是上游仓库的完整克隆，仅作对照。

---

## 9. 验证状态

> 以下是各版本的验证记录（写于 0.6.x ~ 0.8.1-beta 期间）：其中数字以当时版本为准（配置项 18 → 现在 38、JEI 固定类别 15 → 现在 17、UID 17 → 现在 19）。当前状态见 §3.3（配置）、§3.7（JEI）、§3.11（上游 0.8.1 的移植）。
- `.\gradlew.bat build` → **BUILD SUCCESSFUL**（Gradle 9.8.2 + Loom 1.19.4 + JDK 25），产出
  `create_hand_made-mc26.3-0.7.0-beta.jar`（约 612 KB，含 JEI 支持的 24 个 class、Mod Menu 的 2 个 class，
以及 226 KB 的 `mod_logo.png` —— 模组图标 512×512）。
- **Mod Menu 支持的静态验证（已通过）**：
  - jar 内含 `compat/modmenu/CreateHandMadeModMenu.class` 与 `CreateHandMadeConfigScreen.class`；
  - `com/terraformersmc/` 前缀条目 **0 项**（`compileOnly` 的 Mod Menu 未被打进产物）；
  - 构建产物与 jar 内两处 `fabric.mod.json` 均含 `modmenu` entrypoint，`${version}` 已展开；
  - `ServerConfig.allValues()` 返回的 18 项与语言文件里的 `create_hand_made.configuration.<path>`
    一一对应（含补上的 `tools.hand_saw.enable_tree_felling`），7 个分组的标题键与 `.tooltip` 键齐备；
  - 界面继承原版 `OptionsSubScreen` 后，滑块/开关/滚动/「完成」按钮均由 `OptionsList` 与
    `HeaderAndFooterLayout` 提供，`create_hand_made.configuration.value.on/off` 已删除（改用原版开关文案）。
- **Mod Menu 的目视验收（尚未做）**：装上 Mod Menu 后模组列表里是否出现「配置」按钮、
  界面 18 项文案与 7 个分组标题是否齐全、滑块拖动是否顺手且数值夹在区间内、开关是否能在
  ON/OFF 间切换、滚动与悬浮提示是否正常、改完点「完成」后重进界面数值是否保留；
  以及**不装 Mod Menu** 时客户端是否照常启动。
- **JEI 支持的静态验证（已通过，D 阶段）**：
  - `--rerun-tasks` 强制重编译 → BUILD SUCCESSFUL，`compileJava` / `jar` 均真正执行；
  - jar 内含 `compat/jei/` 全部 21 个 class；`mezz/` 与 `com/zurrtum/` 前缀条目 **0 项**
    （`compileOnly` 的 JEI 未被打进产物，前置 Create Fly 也没有）；
  - `fabric.mod.json`（构建产物与 jar 内两处）均含 `jei_mod_plugin`，`${version}` 已展开；
  - 17 个 UID 的 path 与上游 NeoForge 版**逐字一致**（老玩家的 JEI 收藏不会失效）；
  - 类别实例数 = **15**、`addRecipes` 调用数 = 15，且都有 `getRecipes()` 数据源（`addCraftingStation` 另有第三方的风箱独占类别）；
  - 未装 JEI 的启动安全（静态）：`CreateHandMade` / `CreateHandMadeClient` 里 `compat.jei` 引用 **0 处**，
    `mezz.jei` 只出现在 `compat/jei/` 内部；
  - 15 个 `TITLE_KEY` 在 `en_us` / `zh_cn` 两个语言文件里齐备。
- **JEI 的目视验收（尚未做，需要你在正式客户端确认）**：
  1. 卸掉 JEI 启动一次，确认模组照常加载（静态已证无引用，运行期未实测）；
  2. 装上 JEI 后逐个展开 15 个类别：槽位是否重叠、**放大 2 倍的工具物品**（手锯 / 研钵 / 碾钵 /
     冲压锤 / 搅拌杖 / 指杆 / 灌注枪 / 风箱）是否在面板中央、抖动动画是否流畅（JEI 暂停游戏时也应继续动）、
     是否有空类别、
     点亮「手锯 / 研钵 / 搅拌杖」等能否反查到对应类别；
  3. **R11 风险**：L3 独占配方（`tool_recipe` / `stonecutting_recipe` / `bellows_recipe`）是否真的出现在客户端
     `RecipeMap` 里。若缺席，类别会「存在但为空」且**不报错** —— `JeiRecipeSource.recipeMap()` 在
     `hasClientSyncedRecipes() == false` 时会打一条 **debug 级**日志（用 log4j2 配置把
     `com.alben.createhandmade` 调到 debug 即可看到），据此判断是"快照没同步"还是"L3 没进快照"。
  - dev 内想直接看到 JEI：把 JEI 发布 jar 丢进 `run/mods/`（Loom 1.19.4 没有 `modLocalRuntime`）。
- 资源完整性静态校验：8 个 `assets/create_hand_made/items/<id>.json` 全部指向存在的
  `models/item/<id>.json`，10 个模型的 `parent`（`minecraft:item/handheld` / `generated`）
  与 `layer0` 纹理在合并后的 Minecraft 资源中均能解析；其中 6 个物品定义使用自定义
  `ItemModel` 类型（`mortar` / `hand_saw` / `bellows` / `stirring_staff` / `infusion_gun`）。
- `.\gradlew.bat runClient` → 客户端能正常启动、进入世界：
  - `Reloading ResourceManager: vanilla, create, create_hand_made, ...` 成功
  - 资源重载与进入世界后**没有任何** `Unable to load model` / 模型解析相关的 WARN/ERROR
  - 研钵/碾钵的「钵 + 杵 + 内容物」三层模型 + 第一人称捶捣动画已由人工进游戏目视确认
    （玩家实拍截图：钵水平居中于屏幕中心、杵立在碗中并随节奏上下捶捣、碗内原料正常显示）。
  - 手锯已由人工进游戏目视确认：副手供料时 HUD 配方浮层正常出现、潜行右键切换配方时
    高亮框跟随、切削时锯子前伸摆动、副手原料预览只有一份（无"分身"）、
    潜行左键整树砍伐与 GUI / 第三人称外观均正常。
  - 风箱 / 搅拌杖已由人工进游戏目视确认：风箱蓄力时介质从画面外飞到风箱前、介质那只手
    不再重复渲染；搅拌杖起手转正前伸、加工时绕盆心画圆，连续搅拌不重播起手。
  - 搅拌杖的加工逻辑已由 `[CHM-RECIPE]` 日志确认（见下）：对工作盆里的
    `minecraft:blue_dye + minecraft:white_dye` 命中原版无序配方
    `minecraft:light_blue_dye_from_blue_white_dye`，产物 `light_blue_dye`
    数量随每次搅拌 2 → 4 → 6 → 8 递增；无可匹配配方时正确输出 `no match`。
  - 灌注枪已由人工进游戏确认（修正液滴单位之后）：对工作盆长按可抽满 1 桶
    （1000 mB = 81000 droplets）且盆内水量同步清空、短按地面放出整格流体、
    长按水源方块整格吸取、短按置物台/传送带上的物品可正常注液。
- `.\gradlew.bat runServer` → 服务端正常启动到 `Done`：
  - `Create: Hand Made (Fabric port) initialised`
  - `Loaded 3435 recipes`（含本模组 8 个合成配方，无解析错误）
  - 风箱介质表 4 个文件全部解析成功
  - `config/create_hand_made-server.json` 自动生成，18 个配置项齐全
- 灌注枪 / 指针 / 压锤的功能与配方均已人工进游戏确认
  （研钵、碾钵、手锯、风箱、搅拌杖、灌注枪全部实测通过）。
- **排查开关**：
  - `-Dcreate_hand_made.debugRecipes=true` → 搅拌杖每次尝试打印一行 `[CHM-RECIPE]`，
    包含工作盆坐标、盆内物品、`mixing/shapeless/brewing` 三类候选数量、命中的配方 id
    或 `no match` / `exception` —— 可快速区分「候选集为空」与「有候选但没匹配上」。
  - `-Dcreate_hand_made.debugInfusion=true` → 灌注枪每次抽取 / 存入 / 放置打印
    `[CHM-GUN]`，含工作盆 4 个槽位（0/1 输出罐、2/3 输入罐）在操作前后的真实内容，
    用来排查流体单位与槽位选择问题。

---

## 10. 许可

沿用上游 MIT 许可，见 `LICENSE`。
