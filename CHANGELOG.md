# Changelog

本模组所有值得记录的变更都写在这里。
版本号规则 `x.y.z-beta`；需要单独出修补版时在后面追加一位（`x.y.z.w-beta`，如 `0.7.1.1-beta`）。`beta` 期间对外 API 仍可能调整，但会尽量保持方法签名稳定。

---

## 0.8.3-beta — 2027-01-02

基准：`0.8.1-beta`（含 970df2c 的审计修复与之后的本地改动）。这一版**只修 bug 与降低开销**，不改对外 API 签名、不新增玩法。
问题清单来自两轮覆盖全域的只读审计（第一轮 77 条记录见 `docs/AUDIT-2026-12-27.md`；第二轮 P1×4 + P2×22 见下文），全部修完。

**协议版本 4 → 5**：`ConfigSyncPacket` 增带 `bellows_type_overrides` 列表（联机客户端拿到与服务端同一套风箱类型覆盖规则），`FilterSyncPacket` 增带 KubeJS 来源的过滤条目（`kube:` / `kubemod:` 前缀）。**0.8.3-beta 不能与 0.8.1.1 及更早版本互连**，客户端与服务端需同版本。（0.8.1-beta 为协议 3；0.8.1.1 已把 L2 过滤表同步加进来升到 4。）

### 修复

- 序列组装（L3 流水线）的步骤不再走 Create 的 `SequencedRecipe` 带宽路径，专服登录与配方重载时不再有类型转换失败导致的断连风险。
- 带强制产物的步骤能正常推进：`HandMadeRecipes.Pressing#rollResults` 不再无视 `forcedResult`。
- 手锯切石页跟随 Create 的 `create:allowStonecuttingOnSaw`，被关掉的切石配方不再出现在页面里。
- JEI / EMI 不再显示被 L2 过滤掉的配方（含联机场景）。
- 搅拌杖批量轮数按实际可用份数钳制，不再出现「要 8 份但只有 2 份」的空转。
- 手锯副手目标就是锯子本身时直接放弃，不再自食。
- 指杆右键的客户端早退提到配方查找之前，客户端不再扫全表。
- 风箱 `bellows_type_overrides` 立即生效，不再「开一次 JEI 才生效」。
- 风箱第三方介质在客户端可见；第三方催化剂与手搓序列组装催化剂受禁用开关门控。
- 配置界面只读页显示服务端在用的值；`disable` 页在联机时可编辑。
- 坏包与坏 NBT 不再抛出异常：粒子/爆破包解码前先校验条目数，步骤索引越界钳位。
- 死亡重生不再重复发放手册。
- 手册的「首次进世界赠送」开关（`guidebook.give_on_first_join`）现在也管住创造模式物品栏末尾那本手册：关掉后首登不送、创造栏也不列；开关切换后创造栏立即重建，不用重开存档。
- 创造模式物品栏的本模组页签末尾列出手册（带 `patchouli:book` 标记，没装 Patchouli 时自动跳过），丢书后可直接取回。
- 配置界面写入配置项失败时不再静默吞异常，日志会记一条警告；开关拦下首登赠送时也会在日志里写明（方便核对是否真的生效）。
- 风箱第一人称蓄力动画读同步后的蓄力时长，不再写死 tick 数。
- 灌注枪抽取不匹配时保留待处理项；风箱附魔拷贝完整装备槽与持久数据。
- 批量加工附魔的类别注释与实际工具数一致。

### 性能

- 配方查询加缓存：手套候选集、反查表（多槽）、序列步骤查询、工具配方桶，均按 `cacheEpoch` 失效。
- 风箱：介质查询结果缓存、解析缓存原地写、类型 id 与介质合并表预建索引、自动发现改用显式标志。
- 配置界面行布局与 tooltip 只在换页/重置时重建；手锯 HUD 不再每帧查配方。
- 渲染与粒子：风箱气流粒子预算步长并删除无用坐标，灌注枪渲染复用向量，研钵渲染不再用静态累加量。
- 搅拌杖与冲压锤的粒子改 `PacketDistributor.NEAR`，不再逐玩家发包。

### 内部

- 新增 `FilterSyncPacket`（协议 4）与 `client/ClientLogoutEvents`；玩家状态表统一在登出、克隆、换维度时清理。
- 静态状态表多数换 `ConcurrentHashMap` 或改内存去重。
- JEI：产物槽按画布高度截断，GL 状态按原值恢复，动画栈懒加载，序列组装 tooltip 预建。
- EMI：布局与介质只算一次，手套页一次过滤，空原料不画箭头，布局计数改为列表长度。
- 新增 `docs/AUDIT-2026-12-27.md`，记录 77 条问题的证据、复核与修复进度。

### 修复（第二轮审计：P1 4 条 + P2 22 条）

**正确性（P1）**
- 手搓序列组装在 `loops > 1` 时能正常收尾：`getStepFor` 的钳位上限改为总步数 `sequence.size() × loops − 1`（此前钳到 `size − 1`，Step 写到 size 后被钳回去，死循环在过渡物品上）。
- 序列组装步骤的「强制推进产物」可重复取用：手锯切削缓存命中、批量加工逐份摇、过滤器预摇 + 正式摇都拿到推进后的过渡物品。
- 玩家用研钵 / 碾钵手搓完成时补发 `HandMadeToolUsedEvent`（与对外 API 路径一致，白磨不发）。
- EMI「搅拌杖 · 自动酿造」页不再恒空（纯流体产物的药水配方照常显示）。

**联机 / 同步（P2）**
- 配置界面只读页在正式版里显示 `SyncedServerConfig` 同步下来的服务端值（改为显式判 `Config.SPEC.isLoaded()`，不再依赖只有开发环境才抛的异常）。
- 多人游戏下「禁用分区」页的改动会落盘（`CommonConfig` 无论单/多人均写回本机 toml）。
- KubeJS 来源的 L2 过滤表随 `FilterSyncPacket` 同步；KubeJS 服务端脚本重载后补发给在线玩家。
- 风箱 `bellows_type_overrides` 随 `ConfigSyncPacket` 同步给客户端：联机潜行切类型 / 触媒选择不再双端口径分叉。
- 联机收到配置 / 过滤同步后请求 EMI 重新注册：禁用开关与 L2 过滤立即生效，不再等下一次 EMI 重载。

**工具 / 配方（P2）**
- 「批量加工」附魔适用类别补上合成手套（此前手套的批量合成拿不到该附魔）。
- 风箱 `process_full_stack = true` 对置物台 / 传送带整堆同样生效（此前仅掉落物）。
- 风箱自动发现读取 `debugEnabled` 前先判 `Config.SPEC.isLoaded()`（开发环境远程客户端不再抛异常）。
- 非 `exclusive_chance` 的冲压锤步骤有强制产物时按 Create 口径只替换 `results[0]`，`results[1..]` 副产物照常摇。
- L3 配方加载期校验物品输入下限（指杆 ≥2 个、手锯 / 冲压锤 Depot / 灌注枪 ≥1 个），坏数据包不再在运行时 `matches()` 抛异常。
- 冲压锤副手使用时耐久 / 破损广播报副手槽；普通攻击事件先消费蓄力标记（副手蓄力不再残留）。
- 搅拌杖客户端不再写入 Create 静态 `RecipeFinder` 缓存（单人下服务端不再拿到客户端配方实例，L2 过滤照常生效）。
- 灌注枪吸取源方块前先判能否接纳：异种流体不再「方块没了、流体没进枪」；右键判定在客户端不再扫描配方表。

**查看器 / 界面（P2）**
- 小 GUI 下配置窗口不再把最后一行压到保存 / 重置按钮上（上下边距 20 → 4 px，极矮时溢出的行整行隐藏）。
- JEI：`disable.jei` 时不再往第三方鼓风类别注入风箱催化剂；研钵研磨页产物槽按画布高度截断并注册隐藏产物；灌注枪页显示全部产物；序列组装页去掉与游戏侧矛盾的「什么都不出 N%」并改用归一化概率判定。
- EMI：序列组装页显示起始原料；产物概率按总权重归一化；搅拌杖混合页 / 冲压盆页不再丢掉纯流体产物配方。

**内部**
- `PROTOCOL_VERSION` 4 → 5；新增 `compat/emi/EmiReloadBridge`（客户端专用，EMI 缺席时无操作）。

### 修复（第三轮审计：P3 22 条）

- 创造栏手册门控随 `ConfigSyncPacket` 新增的槽 18（`give_on_first_join`）同步：联机客户端按服务端开关列出 / 不列出手册，同步到达时重建创造栏。
- 手册配置注释改为「每个存档每人只送一次（换存档会再送）」，与实际行为一致。
- `/chm reload` 只重载本模组自己的 SERVER / COMMON 配置，不再连带重读其他模组的配置并给它们发 Loading 事件。
- 公开 API：`recipesFor` / `recipesForFiltered` / `findRecipeFor` / `handSawRecipes` 对 null 工具 / 世界 / 物品安全返回。
- 单人配置界面落盘与广播一起在集成服务端线程执行，避免与集成服务端并发读写同一份配置。
- 窗口缩放重跑 `init()` 不再清掉撤销快照与键盘焦点行。
- 方块高亮使用 `HighlightBlockPacket` 里的颜色，不再写死 0xFFD966；`FilterSyncPacket` / `ConfigSyncPacket` 解码加条目数上限。
- JEI：单副产物步骤的悬停「副产物」行恢复显示，第 2 个及之后副产物注册为隐藏产物；风箱熔炼 / 烟熏页与 Create 同口径（熔炼剔除与高炉重复的输入，两页都剔除不可自动化配方）。
- EMI：手锯切石页 / 风箱烘烤页空原料不再画箭头；1 进 1 出等窄版式的加热标签按文字宽度加宽画布。
- 风箱掉落物「同类型只加工一次」锁不再被手选 / 偏好类型旁路；`resolveEffective` 的偏好类型同时校验 `type=none` 禁用。
- 冲压锤工作盆路径也吃「批量加工」附魔（每份重新 match + apply，做不了即停）；新增带 `batchSize` 的 `tryPressBasin` 重载。
- 手锯副手可用：手锯切另一只手上的物品（主手拿锯切副手，副手拿锯切主手）。
- 灌注枪长按途中损坏时清理该玩家静态状态（先记标记再扣耐久、吸取触发标记不再写回）；`capacity` 低于 1000 时「一个流体方块」当量按容量算，放 / 吸源方块照常可用。
- 世界卸载 / 客户端退服清理以 RecipeManager 为键的静态缓存（`ToolRecipeCache`、手套候选缓存、指杆配方记忆），不再滞留旧存档配方表；`MortarContents` 的 record 构造对 null 兜底为空栈。

---

## 0.8.1-beta — 2026-12-20

基准：`0.8.0-beta`。这一版首次交付 **合成手套**（把原料按配方摆在水平相连的置物台上、蓄力右键合成），
批量加工附魔补上宝箱战利品来源与三个来源开关，JEI / EMI 加上手套两页，手搓流水线 JEI 按 Create 版式重做
（每列副产物格 + 悬停清单），并带上此前 0.8.0-beta 尚未发布的「禁用分区」等改动。
同版还调整了 JEI 配方页的呈现：各工具页的催化剂补上配套设施，工具图标移到置物台上方，冲压锤改成真 3D 动画，
工作盆类页的层序也对齐了游戏内。**协议版本仍是 3**，配方格式与 API 签名都没变。

### 新增

- **合成手套**（`create_hand_made:crafting_glove`，耐久 256）：把原料按配方摆在**水平相连的置物台**上，
  对着其中任意一块长按右键蓄力（`tools.crafting_glove.charge_ticks`，默认 16 tick）松手即可合成。
  候选集 = 原版 `crafting` + Create `mechanical_crafting` + 本模组的 `create_hand_made:crafting_glove_recipe`
  （L3，带 `mode` 字段分「手动 / 无动力」两档）；产物直接进背包（满了掉脚下），每个非空格扣 1 个，
  成功才扣 1 点耐久；支持「批量加工」附魔（1 / 2 / 3 级 = 2 / 4 / 8 轮）。
  连通置物台上限 `tools.crafting_glove.max_depots`（默认 256，范围 1..4096）。
- **配置「禁用分区」**：
  - 服务端权威：`create_hand_made-common.toml` → `[create_hand_made.disable]`
    - `kubejs`：关闭 KubeJS 联动——不再向 KubeJS 注册本模组的配方 schema（脚本里用
      `create_hand_made.tool_recipe` / `bellows_recipe` 的配方会被 KubeJS 报成未知配方类型），
      不再派发 `HandMadeEvents.toolFilter`，KubeJS 写进配方池的过滤表全部忽略。只在启动时读一次，改了要重启。
    - `l3_recipes`：关闭三层配方系统——`stonecutting_recipe` / `tool_recipe` / `bellows_recipe` /
      `crafting_glove_recipe` / `hand_sequenced_assembly` 五类自有配方全部忽略（含工具里的手搓流水线查找），
      工具退回 Create 原生配方与二层过滤；JEI / EMI 的独占分类页（含「手搓流水线」）不再注册。
    - `bellows_third_party`：关闭风箱第三方兼容——只保留 Create 原生四种鼓风类型与触媒，不扫描第三方
      `fan_type` / 触媒标签；JEI / EMI 的「风箱 · 第三方兼容」页不再注册。`bellows.type_overrides`
      对原生类型的覆盖照旧生效。
  - 仅本机：`create_hand_made-client.toml` → `[create_hand_made.disable]` 的 `jei` / `emi`——不向对应
    配方查看器注册本模组的分类与配方，只影响本机显示。
  - 服务端三项在登录与配置重载时同步给客户端，JEI / EMI 的显示跟随服务端；游戏内配置界面新增
    「禁用」与「禁用 · 本机查看器」两页（联机时前者只读、后者可改）。
- **批量加工附魔改回普通附魔**：不再是宝藏附魔，附魔台可以刷出（稀有度 UNCOMMON，最大成本公式对齐
  1.21 的 non_treasure 版本）；图书管理员交易与宝箱来源照旧。手册文案同步更新。
- **批量加工附魔来源开关**（服务端 `[batch_crafting]`，默认全开）：`enchanting_table`（附魔台，同时控制
  随机附魔战利品）、`chest_loot`（宝箱战利品，走 `create_hand_made:batch_crafting_book` 战利品修饰器）、
  `villager_trades`（图书管理员随机交易与村民附魔台产物，同时控制图书管理员的固定批量附魔书交易）。
  关闭后该来源不再出现本附魔。
- **JEI / EMI 合成手套两页**：「手动合成」（原版 crafting + L3 manual）/「无动力合成」
  （`create:mechanical_crafting` + L3 motorless）。JEI 版式照抄 Create 的网格类别（网格 + 置物台小图 +
  所需置物台数）；「手动合成」页只列 shaped + 单原料 shapeless（多槽无序配方游戏里仍可做）。
  EMI 侧是简化版「输入槽 → 箭头 → 输出槽」。
- **JEI 手搓流水线版式重做**（对齐 Create 版式）：每列一个工具 / 风箱图标 + 附加物槽，罗马数字编号；
  每列多出**副产物格**（显示第一个副产物的概率），悬停列出全部副产物与概率；
  超过 5 步显示 `+N`（悬停列出被折叠的步骤）。
- **手抄书流水线第一步 5% 掉纸**：`batch_crafting_1/2/3.json` 第一步 `results` 末尾各多一条
  `{"item":"minecraft:paper","chance":0.05}`。

### 修复

- **灌注枪右键方块交互**（对齐 1.21 分支）：
  - 右键方块与长按交互统一走 `canInteractAt` 判定（流体源 / 流体容器 / 可替换方块），不满足时直接放行。
  - 长按顺序：潜行时「放流体方块 → 注入 → 存容器」；不潜行时「注入 → 存容器 → 放流体方块」。
  - 目标格是流体容器时不会再把枪里的流体方块放到它旁边（目格守卫）；枪内液体不足 1000 mB 时不放
    流体方块；放置流体方块不再要求潜行。
- **手搓流水线步骤 results 上限 WARN 前移**：解析每一步时就检查产物数是否超过该家族的上限
  （压印 2、切削 / 注液 / 应用 4、粉碎 7、风箱 12），超了立刻打一条 warning 并说明 `results[0]` 是过渡物品；
  1.20.1 上配方仍会加载（Create 的 `validate` 只打 WARN），1.21 会直接拒绝加载。
- **`HandMadeRecipes.Filling` 产物上限补齐为 4**（此前继承 Create 的 1），JEI 副产物格与流水线 WARN 口径一致。
- **JEI 催化剂补齐配套设施**：冲压锤置物台页补 置物台 / 传送带连接器，冲压锤工作盆两页补 工作盆，
  搅拌杖三页补 工作盆，灌注枪 / 指杆页补 置物台 / 传送带连接器，风箱四页与风箱独占页补 置物台 / 传送带连接器，
  合成手套两页补 置物台，手搓序列组装页补 传送带连接器。
- **风箱 / 灌注枪 / 指杆 JEI**：工具图标上移，下方画一个置物台作示意，不再是工具悬空贴在方块旁。
- **冲压锤 JEI**：改成真 3D 动画（朝向补 180°、位置对齐、z 坐标、额外的 X 倾斜，砸下曲线换成新的 `hammerStrike`），
  不再是平面贴图。
- **工作盆类 JEI 层序**：工作盆画到 z=250，烈焰燃烧器（实际 z=50）与第三方变种燃烧室不再盖在盆前面；
  冲压锤与搅拌杖的 3D 模型 z=250.5，略靠前避开与盆几何共面的深度冲突。

### 文档

- `docs/RECIPE_API.md` 新增 3.5 节「合成手套独占配方」，第 6 节「禁用分区」补上 `crafting_glove_recipe`
  与手套两页。
- `docs/TOOL_REFERENCE.md` 新增合成手套一节与快速对照表行。
- `README.md` 工具列表加合成手套，手册说明改九件工具。
- 手册新增「合成手套」词条（中英各 5 页），「批量加工」词条补上三个来源开关，工具分类改九件。
- 新增 `CREDITS.md`（致谢名单，中英双语）。

### 内部

- `HandMadeRecipePool` 新增 `collectCraftingGlove` 并把 `crafting_glove_recipe` 算进 L3（`disable.l3_recipes` 对它同样生效）。
- `HandMadeAssembly` 新增 `stepByproducts` / `stepOutputLimit`；`HandMadeRecipes` 新增 `maxOutputCount`。
- `SyncedServerConfig` 槽位扩到 18（新增手套蓄力时长；旧 14 / 17 槽的同步包仍兼容）。
- 新增 `compat/emi/CraftingGloveEmi.java`，EMI 分类加 `hand_crafting_glove_manual` / `hand_crafting_glove_motorless`。

### 迁移提示

- 旧的服务端 `[compat] enable_jei / enable_emi` 已移除；之前把它设为 `false` 的，请改到客户端的
  `[create_hand_made.disable]` 设 `jei = true` / `emi = true`。
- 批量加工附魔的三个来源开关在服务端 `[batch_crafting]`；需要恢复旧行为（附魔台 / 交易 / 宝箱都能出）保持默认全开即可。

---

## 0.8.0-beta — 2026-12-16

基准：`0.7.4.2`。把 1.21.1 分支 0.8.0-beta 的玩法同步过来：批量加工附魔补齐到 8 件工具并配上
手抄书流水线，JEI 工具图标做成了使用动作动画，外加一批指杆 / 风箱的修复。**协议版本仍是 3**，
配方格式与 API 签名都没变。

### 新增

- **批量加工附魔补齐到全部 8 件工具**：本版新加 **搅拌杖**（每个搅拌周期连搅 2ⁿ 次，每轮重新找配方）、
  **灌注枪**（一次注入 2ⁿ 份）、**风箱**（一口最多吹 2ⁿ 份，掉落物与置物台/传送带都算）；此前手锯 / 冲压锤 /
  研钵 / 碾钵 / 指杆已经支持。
- **手抄书的流水线配方**（`batch_crafting_1/2/3.json`）：一级 = 书 →（灌注枪注 100 mB 水 → 冲压）×3；
  二级 = 一级书 →（缠魂 → 冲压）×3；三级 = 二级书 →（指杆施加青金石 → 冲压）×3。只能按等级一级一级抄，
  不能越级。
- **风箱配置 `bellows.process_full_stack`**（默认 false）：打开后一口吹风直接加工整组 / 整堆，不再看附魔等级。
- **JEI 工具图标动画**：冲压锤绕握把抡、搅拌杖探进工作盆绕圈、研钵与研杵分体捣、风箱 / 灌注枪 / 指杆保持轻浮；
  工作盆场景按盆的倾角绘制，燃烧室层级修正（不再盖住盆）。
- 手册新增「批量加工」词条（中英各 5 页）。

### 修复

- **指杆**：副手物品不是配方要求的那件时不再被消耗（手搓序列组装步骤同样校验）；应用配方返还容器残留
  （水桶 / 熔岩桶）；副手的方块物品不再被原版顺带放置；JEI 类别遇到没有工具字段的应用配方时不再抛异常。
- **风箱**：产物打上「已被该类型加工」标记，玻璃不会再被下一口鼓风当成可烧物销毁；置物台与传送带上的
  物品同样支持批量加工（此前只有掉落物支持）。
- **搅拌杖**：批量搅拌时每轮都重新匹配配方，不会复用上一轮已经失配的结果。

### 文档

- `docs/TOOL_REFERENCE.md` 风箱一节补上批量说明与 `process_full_stack` 配置项。

### 内部

- 新增 `compat/jei/category/animations/AnimatedHandTool.java`，12 个 JEI 类别改为调用它绘制动画。
- `Config` 新增 `bellows.process_full_stack`（配置界面「风箱」页同步出一个布尔项）。
- `ModRegistries.EnchantmentCategories.HAND_MADE_BATCHABLE` 扩到全部 8 件手搓工具。

---

## 0.7.4.2 — 2026-12-13

基准：`0.7.4.1`。这一版给「批量加工」附魔补上了获取途径，并把它的结算口径统一成
「每份独立结算」；对外 API 签名没有改动，**协议版本仍是 3**。

### 新增

- **批量加工附魔终于有来源了**：
  - **村民**：图书管理员 3 级卖 I 级书（14–20 绿宝石 / 6 次），4 级卖 II 级（26–34 / 4 次），
    5 级卖 III 级（42–56 / 3 次）。
  - **宝箱**：14 张宝藏战利品表各有 8% 概率出书，出书后 I / II / III 权重为 6 : 3 : 1。
  - **创造栏**：本模组页里摆了 I / II / III 三本附魔书，方便测试与整合包排版。
- **指杆支持批量加工**：一次右键最多处理 2ⁿ 份（置物台与传送带两条路径都生效）。
  消耗型手持物按副手实际数量封顶，模具一类「用完不消耗」的不封顶。

### 变更

- **批量加工改为「每份独立结算」**：手锯原本是摇一次产物再把数量乘份数，概率/加权配方会
  "N 份同生共死"（要么全出、要么全不出）；现在每份各摇一次，摇空的那份按"白切"照扣料。
  研钵、碾钵、冲压锤本来就是逐份结算，现在四件工具的口径完全一致。

### 文档

- 手册新增「相关模组」分类，中英文各 6 页：1.20.1 Forge / 1.20.1 Fabric / 1.21.1 NeoForge /
  26.1.2 Fabric / 26.2 Fabric / 26.3 Fabric，列出各自的前置、可选依赖与联动模组。
- `docs/TOOL_REFERENCE.md` 的指杆一节补上批量说明。

### 内部

- 新增村民交易事件订阅 `BatchCraftingTrades` 与战利品修饰器 `BatchCraftingLootModifier`
  （`IGlobalLootModifier` 实现 + `data/forge/loot_modifiers/global_loot_modifiers.json` 登记），
  在 `GLOBAL_LOOT_MODIFIER_SERIALIZERS` 注册对应 codec。

---

## 0.7.4.1 — 2026-12-12

基准：`0.7.4-beta`。这一版**只修 bug 与降低开销**，不加新玩法、不动配方数据，
对外 API 签名一个没改，**协议版本仍是 3**。

### 修复

- **手锯切削状态跨存档残留**：`onPlayerLoggedOut` 之前只清服务端的切削集合，客户端那份没清 ——
  在切削中退世界/换存档后，UUID 还留着，表现为「一进服就单手锯贴图」。现在两边一起清。
- **指杆高亮框断线不清**：高亮按颜色记 BlockPos，只有「主手不是指杆」时才会被 tick 清掉；
  断线时玩家实体已经不在了，于是直接把坐标带进了下一个存档/服务器。现在登出时一并清空。
- **冲压锤蓄力标记不随退服清理**：`CHARGED_ATTACK` 正常只在下次攻击时移除，玩家退服不走那条路径，
  条目会按玩家数累积、重进服还带着旧标记。补了退服清理，同时删掉订阅了却什么都不做的空方法。

### 优化

- **手锯切削缓存的查找不再深拷贝 NBT**：`ItemStacks.Key.of` 每次都要 `tag.copy()` 整份 NBT，
  而它挂在 HUD 每帧与传送带逐物品的热路径上。新增不拷贝的探测键（只用于查找），入表仍用拷贝键，
  避免外部改动 tag 导致表内哈希漂移。
- **手锯 HUD 不再每帧重取产物**：满窗 36 格就是每帧 36 次 `getResultItem`（每次新建 ItemStack）。
  改成按配方实例缓存，用 `RecipeManager` 实例 + 配方代次做失效。
- **风箱介质覆盖规则的查找改索引**：原来逐条规则线性扫，且每条规则都要查一次物品注册表；
  现在在规则重建时一次性建表，查询 O(1)。烈焰人燃烧室物品也解析一次后缓存（只在非空时写入）。
- **配方过滤不再无谓拷贝**：三种过滤都没开时原来也 `new ArrayList<>` 复制整表，再被 API 层
  `List.copyOf` 复制一次。现在只套一层不可变视图，零元素拷贝。
- **搅拌杖的搅拌状态包改为范围广播**：原来是遍历全体在线玩家、逐个算距离、逐个发包；
  改成一次 `PacketDistributor.NEAR`（半径 64），服务端自己筛目标。

### 内部

- **配方 ID 反查表**：原来 manager 与表是两个独立 volatile 字段，读侧先读表后读 manager，
  存在读到「新表 + 旧 manager」并误判命中的窗口。改为单个 record 一次原子发布。
- **手搓流水线的「强制下一产物」改为一次性**：Create 的 `rollResults` 读 `forcedResult` 后不重置，
  而这一步配方实例是共享的，残值会留给别的路径（例如只看 `fan_type` 的只读查询）误取上一步的过渡物品。
  现在在取走时自清；只读 `fan_type` 的那条路径读完也显式撤掉。

---

## 0.7.4-beta — 2026-12-11

基准：`0.7.3-beta`。这一版给灌注枪补了「把枪里的液体倒掉」的入口、把上一版漏记的 KubeJS 清理补进变更记录，
并**移除车万女仆（Touhou Little Maid / TLM）兼容支持**——本模组回归纯玩家手工工具，不再接入任何女仆行为。
玩法与配方数据没有破坏性变化，**协议版本仍是 3**。

### 新增

- **灌注枪可以清空液体**：**对着空气**（准心没指到任何方块）**潜行 + 右键**，把枪里的流体直接倒掉
  —— 不可回收、不落地、不溢进背包，准心上方给一行提示「已清空：水（1000 mB）」。
  - 只在「没指到方块」时生效：对着方块潜行右键仍是原来的行为（放液体源 / 慢速抽液），不会抢操作。
  - 枪里没液体时不吞这一手，也不提示。
  - 配置项 `[tools.infusion_gun] clear_on_sneak`（默认 `true`），配置界面的「灌注枪」页有对应开关。
    关掉后完全回到旧行为。

### 移除

- **删除女仆兼容层**：整个 `src/tlmCompat` 源集（8 种女仆行为、女仆配置 `MaidConfig`、气泡 `MaidBubbleHelper`、
  指杆标记 `Pointer*`、`TaskHandMade`）、`compat/MaidApiHooks`、`client/config/ConfigSectionProvider` 全部移除。
- 构建：`build.gradle` 去掉 `tlmCompat` 源集、`tlmCompatCompileOnly` / `runtimeOnly` 的 TLM 依赖、
  `compileTlmCompatJava` 任务、jar 合并与 `tlm_version_range` 占位；`gradle.properties` 删除 `tlm_version` /
  `tlm_version_range`；`templates/META-INF/mods.toml` 删除 `touhou_little_maid` 可选依赖块。
- 主代码：`CreateHandMade` 去掉 `MOD_EVENT_BUS` 字段与构造期反射初始化女仆的整块；`CreateHandMadeApi.damageTool`
  去掉女仆免耐久钩子（统一走 `ToolDamage.breakTool`）；`ConfigScreens` 去掉女仆配置页/保存逻辑与 `maidProvider()`。
- 资源：中英 `lang` 各删 193 条女仆相关键（含整段 `message.maidfactory.bubble.*`）；Patchouli 手册删除女仆分类
  与「女仆概览 / 指杆标记」两页，并改写「配置与文件位置」「指杆」「致谢」相关页。
- 指杆回归纯玩家行为：右键部署 / 施加 + 潜行右键高亮方块；Ctrl+滚轮 Mark / Fluid 模式随女仆兼容一并移除。

### 内部

- `InfusionGunItem.use(...)` 的「没指到方块」分支改写：先判 `isShiftKeyDown() && clearOnSneakEnabled()
  && !getContents(gun).isEmpty()`，命中就走新增的 `clearContents(...)`；否则照旧 `pass`。
- 新增 `InfusionGunItem.clearOnSneakEnabled()`（读配置，失败回落 `true`）与
  `clearContents(Level, Player, ItemStack)`：先取 `fluid` / `amount` 快照再 `setContents(gun, null)`，
  只有服务端改 NBT 并发 actionbar 消息（`displayClientMessage(..., true)`），客户端只回 `consume`，
  避免「本地清空 → 服务端回滚」的闪动。
- lang：灌注枪清空相关 +5 键（配置项 2 条、清空提示 1 条、物品 tooltip 的 condition6/behaviour6），
  随后移除女仆时统一删 193 键，两语言各 202 键、完全对齐。
- 手册灌注枪「要点」页与 `docs/TOOL_REFERENCE.md` 同步补这条操作。

---

## 0.7.3-beta — 2026-12-06

基准：`0.7.2-beta`。这一版把几个原先写死的数值开放成配置项，玩法与配方数据没有变化，
**协议版本仍是 3**。

### 新增

- **灌注枪容量**（`[tools.infusion_gun] capacity`，默认 1000 mB，范围 100–8000）：
  物品提示里的「x / 容量」、图标液面、API `infusionGunCapacity()` 都跟着走。
- **冲压锤蓄力暴击伤害**（`[tools.press_hammer] crit_damage_percent`，默认 150 = 1.5 倍，范围 100–500）。
- **风箱吹飞力度与点火/缠魂时长**（`[tools.bellows]`）：
  `push_strength`(5) / `blast_ignite_seconds`(6) / `smoke_ignite_seconds`(2) / `haunting_seconds`(3)。
- **JEI / EMI 页面开关**（`[compat] enable_jei` / `enable_emi`，默认都 true）：
  整合包里某个查看器出问题时可以只关页面，不必卸模组；关掉只影响配方页，不影响任何加工逻辑。
- **配方查询详细日志**（`[debug] verbose_recipe`，默认 false）：逐次输出配方池查询与过滤的数量统计。
- **女仆按工具开关**（`[maid]` 下的 `enable_press_hammer` / `enable_infusion_gun` / `enable_hand_saw` /
  `enable_stirring_staff` / `enable_mortar` / `enable_crusher_mortar` / `enable_bellows` / `enable_pointer`，
  默认全 true）：只关某一件工具时，女仆不会主动用它加工 —— 工具留在她手上也不动手，
  比原来的「整模组黑名单」精细。

### 修复

- **KubeJS 语法糖的产物组件做了简化**：`results` 改用 KubeJS 原生的
  `ItemComponents.OUTPUT_ARRAY`（元素 `OutputItem` 自带 `chance` / `minRolls` / `maxRolls`，
  `RecipeJS#writeOutputItem` 会写出去），删掉上一版多余的自定义组件。
  文档里 `CreateItem.of(item, chance)` 的例子改成 `Item.of(item).withChance(chance)` ——
  `CreateItem` 是 1.21 的 KubeJS Create 才注入的全局名，1.20.1 写它会 `ReferenceError`。
  写出来的 JSON 形状不变，老脚本照常能跑。

### 内部

- 删 `kubejs/HandMadeProcessingOutputComponent`（约 260 行）；`HandMadeKubeJS` 少一个
  `registerRecipeComponents` 钩子；`HandMadeKubeSchemas` 的 `results` 键类型改为
  `ItemComponents.OUTPUT_ARRAY`。
- `InfusionGunContents.CAPACITY` 常量改为 `capacity()` 方法（读配置，失败回落 1000），
  所有读取点（提示、`remaining()`、`withFill()`、两处渲染、API）同步改。
- `PressHammerItem.CHARGED_CRIT_MULTIPLIER`、`BellowsItem` 的 `PUSH_BASE` / 三个 tick 常量
  都改为带兜底的配置读取方法（配置未加载时回落默认值，避免客户端早期调用炸掉）。
- `HandMadeRecipePool` 加 `verbose(...)` 私有方法，只在 `debug.verbose_recipe` 为真时打日志。
- 女仆 8 个行为在 `tryStart` 第一步读 `maid.enable_*`，关掉即整段跳过；`MaidConfigSectionProvider`
  新增「工具开关」页（女仆页 3 → 4 页）。
- 配置界面：「冲压锤」页 +1 项、「风箱」页 +4 项，新增「灌注枪」页，「其他」页 +3 项
  （verbose_recipe、enable_jei、enable_emi）；lang 中英各 **390 键**。

### 升级注意

- 新增的键在旧存档的 `serverconfig/create_hand_made-server.toml` 里会自动补上默认值，
  不用手动改；已有键的值保持不变。
- 灌注枪容量是 SERVER 配置：多人游戏里客户端图标液面按本地文件值画，可能和服务端实际容量不一致，
  但装液上限判断永远在服务端，不受影响。

---

## 0.7.2-beta — 2026-12-05

基准：`0.7.1.2-beta`。这一版给风箱补了一个选择介质类型的小功能，并修掉手册主页面
「换个语言就露馅」的问题。玩法与配方数据没有变化，**协议版本仍是 3**。

### 新增

- **风箱可以手动选介质类型**：副手那件介质同时能提供多个鼓风类型时（比如沙子既是洗涤、
  又是沙纸），**潜行 + 右键**会在这些类型之间循环 —— 和手锯「潜行右键换配方」是同一套手感。
  - 循环末尾留一个「自动」位：交还给原来的行为（看眼前目标能吃什么再决定），
    不用为了恢复默认去改 NBT。
  - 选过的类型存进吹风器的 NBT（`BellowsTypeId` / `BellowsTypeIndex`，前者是权威值，
    后者只是列表顺序的兜底）；悬停提示会显示「已选类型：……」。
  - 换成别的副手介质、原先选中的类型不在新候选里时，自动回落到「自动」。
  - 对实体吹时（介质效果叠在生物身上）只给选中的那一个类型，不再把所有类型一起叠上去。
  - 选中的类型加工不了眼前的目标时不拦着 —— 仍然让给能干的类型，与以前一致。
  - **没什么可切的时候不吞这一手**：副手空、那件东西没有鼓风类型、或者只有一种类型
    且没存过选择时，潜行右键照常蓄力吹风，既不提示也不改 NBT —— 快捷键不会挡住正常玩法。
- **配置界面的零碎开关合成一页「其他」**：手册赠送、调试日志、API 事件开关，都是
  「调一次就不再动」的项，以前各占一页把常用页挤到要滚动，现在合到同一页；
  分类栏从 9 页减到 7 页（装了女仆是 10 页）。

- **手工流水线里的风箱步骤现在有画面了**：序列组装配方的某一步是 `create_hand_made:bellows_recipe`
  时，JEI 的那一列以前什么都不画（或者按「手搓工具」画了个空框），现在换成风箱专属的子类别 ——
  风箱图标 + 需要的介质（物品/流体都认），列宽与手搓工具一致，两者混排不会错位。
  也顺带覆盖了「作者把风箱步骤塞进 Create 自己的序列组装」的情况。
- **KubeJS 配方语法糖**（`event.recipes.create_hand_made.tool_recipe(...)` /
  `.bellows_recipe(...)`）：以前只能 `event.custom({...})` 贴原始 JSON 才能按位置传参。
  现在 `results` 走 KubeJS 原生的 `ItemComponents.OUTPUT_ARRAY`（元素 `OutputItem`，自带
  `chance` / `minRolls` / `maxRolls`），`Item.of('...').withChance(0.5)`、
  `{item: '...', chance: 0.25}` 都能原样落地。
  键名与 Create 的 JSON 一一对应：`tool` / `results` / `ingredients` / `fluid_ingredients` /
  `fluid_results` / `processing_time` / `heat_requirement`（1.20.1 的物品与流体原料是两把键，不是混合数组）。
  1.21 那种「每个工具一个专属函数」在这里没有 —— KubeJS 2001 没有虚拟类型机制，`tool` 字段要手写。

### 修复

- **英文界面下手册主页面还是中文**：`book.json` 的 `name` / `subtitle` / `landing_text`
  以前是写死的中文，Patchouli 对这三个字段本来就是按翻译键取的，现在改成
  `create_hand_made.handbook.*` 键并补了中英两套翻译。别的语言没有这些键时会回落英文标题，
  总比硬显示中文好。
  - 顺手删掉落地页里写死的「模组版本 0.6.4-beta」那句。
  - **没有**打开 Patchouli 的 `"i18n": true` 开关：那个开关会把页面正文整段当翻译键去查，
    本模组是双语 entries 目录，开了一开就全变成键名。

### 内部

- **手册里的版本号不再硬编码**：`book.json` 增加 `macros` 段，`version` 由 Gradle 在
  `processResources` 阶段从 `gradle.properties` 的 `mod_version` 展开，落地页用
  `$(version)` 引用。以后改版本号不用再想起来去改手册。
- 风箱新增 `BellowsItem.NBT_TYPE_INDEX` / `NBT_TYPE_ID`、`orderedTypes(...)`、
  `chosenTypeId(...)`、`typeLabel(...)`，`selectTypeForTargets(...)` 与
  `selectTypesForEntities(...)` 各加一个 `@Nullable ResourceLocation chosen` 参数；
  lang 中英各 +7 键（「其他」页三处开关的配置名与提示；同时删掉 3 个不再引用的分类名）。
- KubeJS 侧新增 `kubejs/HandMadeKubeSchemas`（schema 定义），`HandMadeKubeJS` 多转发
  `registerRecipeSchemas` 钩子。1.20.1 的 KubeJS 2001.x 没有 schema JSON 基线也没有
  `typeOverride`，所以整份 schema 只能在 Java 里定义；产物直接用原生的
  `ItemComponents.OUTPUT_ARRAY`（`OutputItem` 自带 chance），不需要自定义组件。
- 调试日志补了几条排障用的：`[HandMade-Debug] bellows release:` 打副手介质解析出的类型、
  选中的类型、目标数量与是否加工成功；启动时 `built-in media mappings` 打写死映射的注册状态。
  都只在 `debug.enable_debug` 打开时输出。

### 升级注意

- 0.7.1.2 及以前的吹风器没有类型 NBT，升级后默认就是「自动」，行为不变。
- 想让以前靠优先级自动挑的类型固定下来，潜行右键循环选中即可。

## 0.7.1.2-beta — 2026-11-29

基准：`0.7.1.1-beta`。这一版补上**原生 EMI 支持** —— 只装 EMI、不装 JEI 的玩家终于能看到本模组的全部配方；
风箱的「第三方兼容」页也不再是空壳，会把第三方触媒模组自己的鼓风配方镜像过来。
玩法、配方与存档数据都没有变化，**协议版本仍是 3**。

### 新增

- **原生 EMI 支持**（`compat/emi`，与 JEI 侧并列、互不依赖）：18 个分类全部有对应页面 ——
  手锯切削 / 切石、冲压锤置物台 / 工作盆 / 自动摆放、灌注枪注液、研钵研磨、碾钵粉碎、
  搅拌杖搅拌 / 自动无序 / 自动酿造、指杆涂装、风箱熔炼 / 烟熏 / 缠魂 / 喷溅 / 第三方介质、手工组装。
  - 以前只装 EMI（不装 JEI）的玩家**看不到任何本模组配方**：本模组编译期只依赖 JEI API，
    jar 里没有 JEI 类，EMI 内置的 JEMI 桥需要运行时真的存在 JEI 才会翻译。现在按 EMI 自己的
    `EmiPlugin` 写了一份，只装 EMI 也能查配方、也能从物品反查「怎么来的」。
  - 配方数据与 JEI 侧共用同一份来源（`HandMadeRecipePool` + Create 的 `RecipeManager`），
    两边不会漂移；L2 过滤（数据包 / KubeJS 禁用）也照做，被禁的配方不会在 EMI 里复活。
  - 切石在 EMI 里是「一条配方一页」：JEI 那边靠 Create 的 `BlockCuttingCategory` 折叠成 15 格，
    那个类在 Create 的 `compat.jei` 包里，**装了 EMI 却没装 JEI 时会 NoClassDefFoundError**，所以不能复用。
  - 新增两条 lang 键（`emi.create_hand_made.bellows_media` / `.loops`），界面文案与 JEI 侧共用分类名。
- **风箱「第三方兼容」页会列第三方模组自己的鼓风配方**：第三方触媒模组（龙+ / 更多触媒 / 创意传动这类）
  的鼓风类型 id 与它们的配方类型 id 同名（`create_dragons_plus:freezing`、`create_more_catalysts:etch`），
  所以直接按同名 id 去配方类型注册表把配方取出来镜像成页面 —— 装了什么触媒模组，这一页就有对应的条目，
  不必再等别人给本模组写 `bellows_recipe` 数据包。数据包作者手写的 `bellows_recipe` 仍然照旧收录，两者共用这个分类。
  功能上本来就走「直接调用该鼓风类型」这条路（不看配方），所以这一页补的是**可查性**，不是新玩法。

### 修复

- **嵌套路径的触媒标签不再漏**：龙+ 的触媒标签是 `create_dragons_plus:fan_processing_catalysts/coloring/<颜色>`，
  解析器以前见到路径里有 `/` 就放弃，导致它一大半触媒从来没被认成介质；现在逐段缩短路径，
  取第一个确实注册过的鼓风类型（`coloring/blue` -> `coloring`）。
- **加热需求不再显示键名**：`HeatCondition.getTranslationKey()` 返回 `recipe.heat_requirement.heated`，
  **不带 `create.` 前缀**（Create 自己显示时会另拼），以前直接丢给 `Component.translatable` 就露出键名；
  现在补前缀后再翻译，并做了「已有前缀就不重复加」的防御。
- **EMI 分类名显示成 `jei.create_hand_made.*`**：EMI 按 `emi.category.<命名空间>.<路径>` 找名字，
  而本模组只有 JEI 那一套键；现在分类自己覆写 `getName()`，复用现有翻译。
- **箭头压住产物槽的角**：EMI 的 `FillingArrowWidget` 实际是 24×17 px，排版里按 22 px 算的，
  产物槽被压掉 2 px；现在按 24 px + 4 px 间距让位。
- **流体槽溢出画布**：`addTank(..., 18, 32, ...)` 的液柱会画出页面外，改成普通槽位参与网格，
  与物品原料一起排。
- **一条配方都没有的分类整个消失**：EMI 会把空分类从索引里藏掉（JEI 会保留一个空分类），
  玩家会误读成「不支持」。第三方兼容页现在只在确实一条都没有时放一张说明页，保证分类始终可见。

### 内部

- **EMI 走 Modrinth 的 maven**（`compileOnly` + `runtimeOnly`，`gradle.properties` 的 `emi_version`）。
  `maven.terraformersmc.com` 现在会 301 后超时，而 `api.modrinth.com/maven` 本来就在仓库列表里；
  `mods.toml` 里 emi 也是 `mandatory=false` / `side="CLIENT"`，只在客户端的插件扫描阶段起作用。
  EMI 的配方页不复用 Create 的 `CreateRecipeCategory`（JEI 专用），排版全部按 EMI 的
  `BasicEmiRecipe` + `WidgetHolder` 自己写，集中在 `EmiLayouts` 一份坐标表里。

- `compat/emi` 共 13 个源文件（编译后 17 个 class）：`CreateHandMadeEMI`（`@EmiEntrypoint`）、
  `EmiCategories`（18 个分类，内部类 `Category` 覆写 `getName()` 复用 JEI 的翻译键）、
  `HandMadeEmiRecipe` / `EmiStacks` / `EmiLayouts`（共用排版与栈转换，坐标常量集中在 `EmiLayouts`），
  以及各族 `*Emi`：手锯 / 切石 / 冲压 / 研钵+碾钵 / 搅拌 / 风箱 / 指杆 / 序列组装。
- 新增 4 条 lang 键：`emi.create_hand_made.bellows_media`（需要）、`.loops`（循环 n 次，序列组装用）、
  `.bellows_exclusive_none` / `.bellows_exclusive_none_hint`（空分类说明页）。中英各 342 键，键集一致。
- `BellowsMediaRegistry.catalystTypeIdFor` 由「只认单层标签」改为「由长到短试到命中的注册表类型」，
  顺带把 `autoDiscover` 的日志口径补上第三方类型的统计。

### 升级注意

1. **协议版本仍是 3**：`0.7.1` / `0.7.1.1` / `0.7.1.2` 可以互连。
2. EMI 与 JEI 可以同时装：两套页面各自独立注册，不会重复，也不会因为少装另一个而报错。
3. 风箱「第三方兼容」页的内容和以前不同了：现在列的是第三方模组自己的鼓风配方；以前这一页只列本模组的 `bellows_recipe`。
4. 没有方块 / 物品 ID 变化，旧存档、旧工具、旧标记、旧配方全部继续有效。

## 0.7.1.1-beta — 2026-11-28

基准：`0.7.1-beta`。这一版是 `0.7.1` 的修补与补齐：修好了**指杆 Shift + 右键女仆没反应**，把女仆的灌注枪
收窄成只做「指杆标记灌注」，配置界面继续打磨（滚动条 / 只读灰值 / 撤销 / 键盘 / 音效），
对外 API 补上工具识别与配方 ID、让 `HandMadeToolUsedEvent` 覆盖三种来源；
**协议版本没变（仍为 3）**，与 `0.7.1` 可以互连；`0.7.0` 及更早仍需先升到 `0.7.1`。

### 新增

- **对外 API 补三处缺口**（`CreateHandMadeApi`，`docs/api.md` 同步）：
  - `toolTypeOf(ItemStack)` / `toolTypesOf(ItemStack)` / `isHandMadeTool(ItemStack)`：以前接入方只能自己 `instanceof` 十连，
    而且冲压锤的「工作盆 / 置物台」、手锯的「锯木 / 切石」在物品上是同一个东西，外部根本拆不出来；
    现在能直接问到主类型与全部类型（`toolTypeOf` 给主类型、`toolTypesOf` 给全部，做「这件被 KJS 禁了没」要用后者）。
  - `findRecipeMatchFor(ToolType, Level, ItemStack)` 与新类 `RecipeMatch`：1.20.1 的 `Recipe` 不是 `RecipeHolder`、
    拿不到 `id()`，这个方法把配方 ID 一起返回（动态配方无稳定 ID 时 `id()` 为 `null`、`hasId()` 为 `false`）。
- **对外 API 收尾三处**：
  - `damageTool` 不再写死灌注枪：扣耐久抽成 `api/ToolDamage.breakTool`，API 与灌注枪内部的 6 处调用点共用
    同一份实现。以前传自己的物品进来，实际执行的是灌注枪那套逻辑；现在**任何 `ItemStack` 都能用**，
    灌注枪行为不变。
  - `HandMadeResult.canSucceed()` 标为过时：与 `isSuccess()` 完全等价，只是 0.6.x 时期的第二种叫法，
    同一个语义对外给两个名字只会让接入方猜。方法保留不删（删了会让已有调用方直接编译不过）。
  - 补 `@since 0.7.1.1` 与线程说明：类注释与文档写明「写操作必须服务端主线程、查询可任意线程读」，
    本版新增的方法与类都标了版本，接入方能一眼看出哪些是新加的。
- **配置界面的细节补强**（读起来更省事、点错了也能退）：
  - **只读页不再是一片空白**：多人游戏里 SERVER 页照样把滑块 / 开关画出来，只是压暗、不能拖，
    玩家至少能看见服务端当前调成了多少；右上角仍有锁标记，底部一行「只读：本页配置由服务端决定」。
  - **改动过的项有痕迹**：偏离默认值的行，标签右边点一颗黄铜色小点；
    「恢复本页默认」按下之后按钮变成「撤销」（回退箭头图标），可以把刚才那一页的值原样放回去。
  - **滑块左侧显示值域**（如 `1-200`），悬停说明里再补「默认：X / 范围：A-B」兜底。
  - **Shift 精调**：按住 Shift 拖动按位移走 ±1，Shift + 滚轮一次 ±10 —— 跨度大的项（1-1200）也能落到整数上。
  - **悬停说明延迟 250 ms**：不再一扫过整页就弹一片提示。
  - **窗口高度跟着分类数量走**：分类多的（装了女仆兼容共 11 项）窗口自动加高到一屏放得下，
    装不下才出现滚动条；屏幕太矮时压到 200 px 下限，不会让窗口底边伸出屏幕外。
  - **标签超宽截断加省略号**：以前长翻译会直接压到滑块和值域上，现在按渲染宽度截断（值域占的宽度先扣掉）。
  - **键盘也能调**：方向键选行、左右改值（Shift 十步）、PageUp/PageDown 换分类、Enter 保存退出；
    动过键盘才画焦点框，鼠标玩家不会看到多余方框。底部左侧有一条灰字提示，不用猜。
  - **按钮有声音**：保存 / 恢复默认 / 撤销 / 换分类 / 拨开关都会响一声原版的 `UI_BUTTON_CLICK`。

### 变更

- **`HandMadeToolUsedEvent` 覆盖到玩家手搓与女仆**：以前这个事件只在「第三方通过 API 写操作」时发，
  玩家自己手搓、女仆用工具都不发 —— 想统计工具使用次数的话，正常玩法一条都收不到。现在发射点下沉到各工具
  真正成功的那一步（`PressHammerItem.tryPressBasin` / `tryPressTransported`、`MortarItem` / `CrusherMortarItem.tryGrindOnce`、
  灌注枪 `tryInjectItems` / `tryStoreFluid`、`BellowsItem.applyToTarget`、手锯切削、搅拌、指杆应用），
  三种来源各发**一次**（预演不发）。想静音用新的服务器配置 `[api] fire_tool_used_events`（默认 `true`，
  关掉只影响外部监听方，不影响任何加工逻辑）。**接入方注意**：以前收不到的原生加工现在也会进事件，
  按「每次事件记一笔」写的统计数值会跳一档。
- **女仆兼容的「屏蔽模组」改为代码里写死，不再开放配置**：原来它是单独一份 COMMON 配置
  （`MaidStartupConfig`，`config/create_hand_made-maid.toml`）+配置界面第四页，现在改成
  `HandMadeMaidExtension.BLOCKED_MODS` 里的常量（默认只有 `maidassemblyline`）。这类兼容性判定属于模组自己的知识，
  交给玩家改 config 只会造成「女仆兼容神神失灵」。配置界面女仆页 4 -> 3
  （基础 / 冷却一 / 冷却二），`ConfigOption.Strings` 与 `list_hint` 一并删除；`/chm reload` 也不再提「改完要重启」。
- **女仆的灌注枪只保留「指杆标记灌注」，「主动灌注」整个拿掉**：原来优先级 7 的 `MaidUseInfusionGunBehavior`
  会在没标目标时自己扫附近的置物台 / 工作盆注液，容易和玩家手搓抢同一个容器。现在这个行为整个删除，
  灌注枪只走优先级 6 的液体搬运——**必须用指杆标好输入盆 + 输出目标**才动手。行为表 9 条变 8 条，
  后面的优先级顺延（搅拌杖 7 / 手锯 8 / 研钵 9 / 碾钵 10 / 风箱 11 / 指杆部署 12）。
  配置项 `maid.passive_infusion_gun` 与配置界面「灌注枪就近注液」开关一并删除（旧 toml 里的残留键会被忽略）。
- **分类栏补滚动条与渐隐，窗口高度自适应**：装了女仆兼容时分类共 11 项、一屏放不下，以前只有滚轮、
  看不出下面还有页；现在分类栏右侧有细滚动条，上下边缘按还有没有内容决定是否渐隐（不再无条件压暗首末行），
  并且窗口高度改成跟着分类数量算（8 项 234 px、11 项 300 px，屏幕太矮时压到下限）。

### 修复

- **指杆 Shift + 右键女仆没反应**：客户端在 `InteractionKeyMappingTriggered` 上取消右键，本意是「别让指杆走原版
  使用逻辑」，但同一个取消也一起吞掉了 `ServerboundInteractPacket` —— 服务端根本收不到交互，女仆侧的
  `InteractMaidEvent` 自然不触发。现在只在**命中方块**时取消，命中实体时放行，让原版把交互包发出去；
  同时液体模式不再额外发标记包（避免与女仆模组那条路径重复应用），女仆判定改成 `instanceof EntityMaid`。

### 内部

- 新增 `api/ToolUseEvents`（事件唯一发射点，带配置门控）与 `api/RecipeMatch`；`CreateHandMadeApi` 里 6 处
  `fireToolUsed(...)` 全部删掉，改由工具侧在自己成功的那一步发射。
- 女仆侧有 3 条路径是自己复写了一遍加工逻辑（不复用物品侧方法），事件在各自成功分支里补发：
  `MaidUseHandSawBehavior`（传送带 / 置物台两处）、`MaidUsePointerDeployBehavior`（传送带 / 置物台两处）、
  `MaidUseStirringStaffBehavior`；其余女仆行为本来就走 `CreateHandMadeApi`，自动经过工具侧的发射点。
- 新增 `Config.apiFireToolUsedEvents`（`[api] fire_tool_used_events`）与配置界面「API」页（第 9 页，只有这一个开关）。
- 删除 `behavior/MaidUseInfusionGunBehavior`（主动灌注）；灌注枪的行为只剩 `MaidUseLiquidTransferBehavior`，
  `TaskHandMade` 的优先级改成连续 5–12。
- **性能：配方 / 介质查询不再每次重建列表**。
  `HandMadeRecipePool.getBaseRecipes` 按「RecipeManager 实例 + cacheEpoch + 切石门控」缓存一份不可变列表
  （原来每次调用都新建 ArrayList 并把对应 RecipeType 整表遍历一遍，有独占配方的工具还要再遍历一遍）；
  `BellowsMediaRegistry.resolveAll` 按「注册表快照 + Item」缓存解析结果 —— 风箱渲染器每帧都会问一次
  「手上 / 副手是不是介质」，原来每问一次就建一个 LinkedHashSet。两处缓存的失效都靠「表实例换没换」判断，
  不需要任何人记得手动清。介质缓存只对无 NBT、未掉耐久的物品生效（`Ingredient` 可能按 NBT 匹配）。
- **性能：切石查找不再造中间列表**。`findRecipeFor(HAND_SAW_STONECUTTING)` 以前先 `recipesForFiltered`
  造一份完整列表、只为取第一条命中，现在边扫边用 `isAvailable` 跳过被禁配方（判定口径与 `applyFilter` 一致）。
- 新增 `api/ToolDamage`：`breakTool(ItemStack, LivingEntity)` 是扣耐久的唯一实现；
  `InfusionGunItem.damageGun` 改为转发（方法名保留，内部 6 处调用点不动），`CreateHandMadeApi.damageTool`
  也走它，于是「API 只对灌注枪有效」这条耦合消失。`InfusionGunItem` 顺手删掉不再使用的 `EquipmentSlot` import。
- `HandMadeResult.canSucceed()` 加 `@Deprecated(since = "0.7.1.1")` 与 `@deprecated` Javadoc（保留方法体，
  只换实现为 `return this == SUCCESS;` 不变）。
- **`mods.toml` 补上女仆模组软依赖**：`touhou_little_maid`、`mandatory=false`、`ordering="AFTER"`、
  版本区间 `[1.5,1.6)`（`gradle.properties` 新增 `tlm_version_range`）。此前完全没有声明，
  女仆扩展能否被扫描到只取决于 modid 字典序（`create_hand_made` 恰好排在 `touhou_little_maid` 前面）；
  没装女仆模组的玩家不受影响，只是加载顺序被写死了。
### 升级注意

1. **协议版本仍是 3**：`0.7.1` 与 `0.7.1.1` **可以互连**；`0.6.4` / `0.7.0`（协议 2）不能，要先升到 `0.7.1` 或更高。
2. 旧 toml 里如果还留着 `maid.passive_infusion_gun` 或 `blocked_mods`，**会被直接忽略**（不报错，也不必手删）。
3. `HandMadeToolUsedEvent` 现在原生加工也发：按事件条数统计的数值会跳一档。
4. 没有方块 / 物品 ID 变化，旧存档、旧工具、旧标记、旧配方全部继续有效。

## 0.7.1-beta — 2026-11-22

基准：`0.7.0-beta`。这一版把**配置界面**从头重做（不再依赖 Cloth Config，改成机械动力风的机械动力界面），
并把手册的**首登赠送**改成动态联动取书。玩法、配方、存档数据都没有破坏性改动；
唯一需要注意的是**协议版本升到 3**（见「升级注意」）。

### 新增

- **配置界面：机械动力风、模组自带（不再依赖 Cloth Config）**：模组列表里的「配置」按钮打开的界面
  外观与零件全部**借用 Create / Catnip 自己的那一套**——`AbstractSimiScreen` 窗口 +
  `BoxElement` 深色面板（两层描边与内发光都是代码画）+ `IconButton` 与
  `AllIcons.I_CONFIG_SAVE / I_CONFIG_RESET / I_CONFIG_LOCKED` 图标，文字取
  `UIRenderHelper.COLOR_TEXT*` 的同一组色值（`#eeeeee` / `#a3a3a3` / `#8ab6d6`），
  所以是机械动力那套观感，且**不需要额外贴图**。
  - 顺带把以前 Cloth 版漏掉的手册项 `guidebook.give_on_first_join` 也放进了界面。
  - 女仆配置拆成 4 页（基础 / 冷却一 / 冷却二 / 屏蔽模组）。
- **数值改成可拖动条**：起手 / 加工 / 冷却这些 tick 参数不再用 Create 的 `ScrollInput`
  （它只能滚轮、点不动），换成自绘的整数条 —— **拖动旋钮、点击条上任意位置定位、滚轮 ±1 微调**
  三种都支持，两端严格贴住内缘；条内只显示当前值，标签在行左边只画一次。
- **打开界面时糊背景 + 藏 HUD**：复用原版自带的 `minecraft:shaders/post/blur.json` 自己建 `PostChain`，
  每帧处理主渲染目标（等价 1.21 的 `processBlurEffect`，不动全局后处理；光影模组跑不起来会自动停用）；
  同时临时打开 `Options.hideGui`，物品栏 / 生命条 / 聊天 / 尊重该开关的小地图都让位，
  关掉界面后还原成打开前的状态。存档里**只留模糊**（不叠暗色、不提亮），主菜单里铺原版泥土底。
- **`/chm config` 命令**：玩家随时打开配置界面（多人游戏里是只读视图，SERVER 配置仍由服务端权威）。
- **`/chm book` 命令**（权限等级 2）：补发手册。`/chm book` 给自己、`/chm book @a` 批量补发
  （无视「已赠送」标记，老存档 / 老服务器统一补书就用它）、`/chm book reset [玩家们]` 清掉标记让下次登录重送。
  发不出去时聊天栏会说清是「没装 Patchouli」还是「拿不到书物品」。
- **手册首登赠送改为动态联动取书**：优先反射 `PatchouliAPI.get().getBookStack(...)`
  （方法声明在 `PatchouliAPI$IPatchouliAPI` 接口上、还要先查 `isStub()`），
  拿不到再退回 `patchouli:guide_book` + NBT、最后才是独立物品；取到哪条路会打一条 INFO 日志。
  标记写在玩家自己的持久数据里 → **老存档里的老玩家首次装模组后登录就会收到**；换存档会再送一本。

### 变更

- **碾钵加工时长的默认值改成 50 tick**（原来是 100，和研钵一样）：碾钵是「先粉碎、没配方才退回研磨」，
  本来就该比研钵快 —— 手册里一直这么写，但代码默认值没跟上。**已有存档不受影响**（toml 里写死的 100 会保留），
  只有新建存档的默认值变成 50；想改回去把 `crusher_mortar.processing_ticks` 设为 100 即可。
- **移除 Cloth Config 依赖**：`build.gradle` 的 compileOnly/runtimeOnly、`mods.toml` 的可选依赖段、
  `gradle.properties` 的版本号全部删掉；`HandMadeClothConfigIntegration` 与 tlmCompat 的
  `MaidClothConfigIntegration` 一并删除，改成 `client/config/` 下的一套自绘界面 +
  `ConfigSectionProvider` 接口（女仆页由 tlmCompat 提供数据、主代码用反射接）。
- **只读判定改成按页**：只有 `ModConfig.Type.SERVER` 的页在多人游戏里只读（目前所有页都是 SERVER）。
  保存也随之分流：SERVER 类型的 SPEC 只在单人存档里存。
- **协议版本 `PROTOCOL_VERSION` 2 → 3**：新增 `/chm config` 用的空包 `OpenConfigScreenPacket`。

### 内部

- 新增 `client/config/`：`ConfigOption`（布尔 / 整数的纯数据描述）、`ConfigCategorySpec`、
  `ConfigSectionProvider`（可选模组提供配置页的接口）、`HandMadeConfigScreen`（机械动力风界面 + 自绘整数条）、
  `ScreenBackdrop`（背景模糊）。
- tlmCompat 侧新增 `client/MaidConfigSectionProvider`：只提供数据、不画界面，取代原来的 Cloth 集成。
- **开发环境补上 Patchouli 运行时依赖**（`runtimeOnly`，不进 jar）：以前 `runClient` 里没有 Patchouli，
  「首登送书 / 砸书出手册」无从测试，表现就是"开场没送书"且日志里什么都没有。

### 升级注意

1. **协议版本由 2 升到 3**：`0.7.1` 与 `0.6.4` / `0.7.0` **不能互连**，客户端与服务端都要升到 `0.7.1`。
2. **不再需要 Cloth Config**：装了也不冲突，只是模组不再用它；`mods.toml` 里的可选依赖也删掉了。
3. 没有方块 / 物品 ID 变化，旧存档、旧工具、旧标记、旧配方全部继续有效。

## 0.7.0-beta — 2026-11-21

基准：`0.6.4-beta`。这一版把 Create 的**序列组装**搬到手搓工具上（从 1.21.1 分支 `main` 的 0.7.0-beta 移植），
并把手册的获取方式从「合成」改成「砸」。玩法没有破坏性改动，老存档直接升；
唯一的例外是**手册的工作台配方被移除了**（见「升级注意」）。

### 新增

- **手搓序列组装**（`create_hand_made:hand_sequenced_assembly`）：一条**只有手搓工具能推进**的多步流水线。
  - 注册成**独立 RecipeType**，Create 的机器（部署器 / 压床 / 机械锯 / 注液器）只查 `create:sequenced_assembly`，**读不到也跑不了**。
  - JSON 字段与 `create:sequenced_assembly` 完全一致（`ingredient` / `transitionalItem` / `sequence` / `results` / `loops`），把 `type` 改掉即可迁移；进度沿用原版 NBT（`SequencedAssembly:{id,Step,Progress}`），所以 Create 自带的「第 N / M 步」tooltip 照常显示。
  - `sequence` 里每一步必须是 `create_hand_made:tool_recipe`；**加载期校验**，写机器步骤会直接报错，而不是"能加载但永远卡住"。
    步骤的 `tool` 也校验：只有置物台 / 传送带 / 副手那几个工具有推进路径，写工作盆家族（`press_hammer_basin` / `stirring_staff`）或 `bellows` 同样报错。
  - 六个工具都能推进对应家族的步骤：冲压锤（置物台 / 传送带）、手锯（切削）、研钵与碾钵（碾磨）、灌注枪（注液）、指杆（应用）。
- **L3 配方可以直接作为原版序列组装的步骤**：L3 家族类现在实现了 Create 的 `IAssemblyRecipe`，
  整合包作者在 `create:sequenced_assembly` 的 `sequence` 里写 `create_hand_made:tool_recipe` 不再加载失败。
  （机器仍然执行不了这些步骤——它们只在手搓时被推进。）
- **JEI 新类别「手搓流水线」**：起始原料 → 每步的工具 + 额外原料/流体 → 产物。
  版式刻意与 Create 自己的序列组装对齐（背景 180×115、罗马数字标步、长箭头 + `xN` 圈数图标、
  随机产物的 `?` 底纹、单步 tooltip），差别只有产物是**权重池**：主槽画权重最大的那条，
  其余注册成隐藏产物（看不见，但「用途查询」照样能反查到），槽位 tooltip 列出全池的归一化百分比。
  最多画 5 列，多出的在右上角显示 `+N`，悬停可看被折叠的步骤。
- **砸书出手册**：把书放在置物台 / 传送带上用冲压锤砸 —— **90% 出手册、5% 砸成皮革、5% 砸成纸**
  （三者互斥，一次只出一种；带批量附魔时每份独立摇）。工作盆不参与。
  这是一条**数据包配方**而不是硬编码：`data/create_hand_made/recipes/handbook_press.json`，
  `tool: press_hammer_depot` + 新增的可选字段 **`exclusive_chance: true`**（把 `results` 当互斥权重表，
  一次只摇一个；Create 默认是每条独立摇，可能同时出好几种）。整合包可改概率、换产物或用 L2 过滤 / KJS 禁掉。
  没装 Patchouli 时这条配方不加载（外层 `forge:conditional`）。

### 变更

- **手册的工作台合成配方已移除**（`0.6.4` 的「书 ×1 + 冲压锤 ×1」无序合成）。现在获取途径是：
  首次进世界赠送、冲压锤砸书、`/give`。老玩家手里的手册不受影响。

### 内部

- 新增 `recipe/HandMadeAssembly`（工具 → 物品 / 语言键 / 步骤描述）、`recipe/HandMadeAssemblyRecipe`
  （`IAssemblyRecipe` 的公共实现）、`recipe/HandMadeSequencedAssemblyRecipe`（继承 `SequencedAssemblyRecipe`，
  重写父类四处私有步进逻辑）、对应 serializer，以及 JEI 类别 `HandSequencedAssemblyCategory` + 子类别。
- 新增可选配方字段 `exclusive_chance`：`HandMadeRecipes.Pressing` 覆写
  `rollResults(List<ProcessingOutput>)`（`RecipeApplier.applyRecipeOn` 走的正是这个重载），
  值由 `ProcessingRecipe` 预留的 `readAdditional` / `writeAdditional` 钩子读写，不需要动 serializer。
- JEI 步骤列改走 Create 的 `SequencedAssemblySubCategory` 通道（一列一步、宽 25、
  附加物 / 流体槽落在列内 `x+4, y=15`），不再自己算槽位坐标。
- 1.20.1 差异：`RecipeHolder` 不存在（直接用配方实例）、进度存 NBT 而非 DataComponent、
  `ProcessingRecipe` 单泛型参数、流体用 Create 的 `FluidIngredient`。

### 注意（给整合包作者）

- 序列组装的**过渡物品**会把 `ingredients[0]` 换成「过渡物品 ∪ 起始原料」，所以手搓工具的第 0 槽匹配语义沿用原版。
- 步骤的 `results[0]` 会被覆盖成「前进后的过渡物品」（`enforceNextResult`），按惯例写成过渡物品本身。
- **步数 = `sequence.size()` × `loops`**，收尾判定 `(step + 1) / size >= loops`；只写一步 + `loops: 3` 就是连做 3 下出产物。
- **过渡物品可以就是起始原料本身**（进度只存在 NBT 里，物品身份不变也算「在流程中」），
  所以「同一个东西原地被砸 N 下」不需要额外造过渡物品；代价是它和普通同种物品不堆叠。
- **L2 过滤管不到流水线步骤**：步骤是内联配方，没有自己的 id。

### 升级注意

1. **手册不能再合成**：`0.6.4` 的「书 ×1 + 冲压锤 ×1」配方已移除。已经拿到手册的玩家不受影响；要再来一本就砸书或用 `/give`。
2. 没有方块 / 物品 ID 变化，旧存档、旧工具、旧标记、旧配方全部继续有效。
3. 客户端与服务端**协议版本未变**（仍为 2），可与 `0.6.4` 互通，但建议同步升级。
4. 对外 `API_VERSION` 仍为 **3**：这一版只新增了配方类型与内部类，没动任何对外方法签名。

---

## 0.6.4-beta — 2026-11-15

基准：`0.6.3-beta`。这一版加了**帕秋莉手册**（游戏内指南书），中英双语；另修掉一轮排查发现的 5 处静默失效。玩法无破坏性改动。

### 新增

- **游戏内手册《手搓学：从入门到入土》**（英文副标题 *Hand Made Guide*）。需要安装 **Patchouli**；没装则完全无感（手册数据被忽略、不报错）。
  - 五个分类：**工具**（8 件工具各一条：能做什么配方、操作方式、要点）、**女仆**（9 种行为与优先级、指杆指定目标、只加工模式、好感度加成）、**配方**（三层系统与 L2/L3 写法）、**配置**（三个文件位置、服务端权威、热重载、图形界面）、**其他**（作者的话、致谢）。
  - 自定义书图标：`model` 指向 `create_hand_made:handbook`（16×16 贴图 + `item/generated` 模型），不再用 Patchouli 默认的棕色书。
  - 中英双语：`zh_cn` 与 `en_us` 各一套完整内容。
- **首次进游戏自动送一本**：新玩家第一次进入世界时自动获得手册，每名玩家只送一次（记在玩家数据里，换存档不会重复）。
  - 可用配置项 `guidebook.give_on_first_join` 关掉（默认 `true`，位置在存档的 `serverconfig/create_hand_made-server.toml`）。
  - 手动补一本：`/give @s patchouli:guide_book{patchouli:book:"create_hand_made:handbook"}`。
  - 也可以**合成**：`书 ×1 + 冲压锤 ×1`（无序合成，外层 `forge:conditional` + `mod_loaded(patchouli)`，没装 Patchouli 时这条配方不加载）。**冲压锤不消耗**——耐久、附魔、自定义名字都原样留在格子里，可以连着合好几本（覆写 `getRemainingItems` 实现）。

### 修复

共同点是「代码以为自己在生效、实际没生效」——不崩溃、不报错，属于最难自己发现的那类。

- **女仆液体标记的清除逻辑从未生效**：换下手持物时清液体三坐标的处理器没注册进事件总线，`clearLiquid()` 全库没有调用点。后果是坐标永久残留，之后给另一只女仆应用标记会把过期坐标一起复制过去，让她按旧目标搬液体。现已注册。
- **手锯切削配方缓存从未命中**：缓存键直接用了 `ItemStack`，而 1.20.1 的 `ItemStack` 没有重写 `equals`/`hashCode`（只有 `matches` / `isSameItemSameTags` 等静态比较），`copyWithCount(1)` 每次都造新实例，键永远不相等——缓存变成「只写不读」，反而每次多一次分配。改用新增的 `util/ItemStacks.Key`（物品 + NBT 值语义）。
- **女仆指杆部署的按物品去重同样失效**：同因。`Set<ItemStack>` 的 `add()` 永远成功，物流箱同款物品占满几十格时仍逐格完整查配方。改用 `Set<ItemStacks.Key>`。
- **指针模式网络包不校验取值**：改过的客户端可往指杆 NBT 写任意整数。服务端写入前补 `Mode.isValidMode`。
- **只读路径会给物品挂空 NBT**：手锯 HUD 每帧读当前配方序号时用 `getOrCreateTag()`，tag 为 null 时会塞一个空 `CompoundTag`，而**空 `{}` 与 `null` 在 `isSameItemSameTags` 下并不相等**，客户端栈与服务端栈会「标签不同」，影响过滤器比对与堆叠合并。读取路径统一改为不写入。

### 内部

- 手册完全**数据驱动**，没有引入 Patchouli 编译依赖：内容在 `assets/create_hand_made/patchouli_books/handbook/`，`book.json` 在 `data/create_hand_made/patchouli_books/handbook/`（1.20+ 要求 `use_resource_pack: true`，`book.json` 仍留在 `data/`）。
- 送出的手册用 `patchouli:guide_book` + NBT `patchouli:book`。已核对 Patchouli 1.20.1 源码（`ItemModBook` 只有无参构造、`BookRegistry` 不按书注册物品）：所有书**共用一个通用物品**，并不存在 `create_hand_made:handbook` 这个独立物品。

### 升级注意

- 手册需要 **Patchouli**，且**客户端与服务端都要装**：送书是服务端行为，服务端没装不会送；服务端装了而客户端没装会因缺少物品而不同步。不装 Patchouli 不影响模组其它任何功能。
- **已存档的玩家不会补发手册**（只对首次登录生效）；用合成或 `/give` 补一本。
- 手册**不在创造模式物品栏里**（Patchouli 默认不给书分配创造标签页），请用合成或 JEI 搜书。
- 没有方块 / 物品 ID 变化，协议版本未变（仍为 2）；对外 `API_VERSION` 仍为 3，没有破坏性变更。

---

## 0.6.3-beta — 2026-11-13

基准：`0.6.2-beta`。这一版把指杆给女仆指定目标的方式放开（能只标工作方块、只做加工），并修掉一轮代码审查发现的并发与配置读取问题。玩法没有破坏性改动，老存档的标记继续有效。

### 新增

- **女仆：只加工模式（可以只标工作方块）**。用指杆 MARK 模式指定目标时，现在**只有工作方块是必需的**：不标输入 / 输出，女仆就只处理你放在工作方块上的物品，**不自己取料、也不把产物搬到别处**。冲压锤 / 手锯 / 风箱的 Depot 分支与 Belt 分支、冲压锤的 Basin 分支都支持。适合把取料和产物搬运交给机械臂 / 传送带 / 物流，只让女仆负责「敲 / 锯 / 吹」那一步的场景。
- **女仆：液体模式的过剩输出可选**。液体模式（MODE_LIQUID）现在只需标**输入盆 + 输出**，过剩输出可以不标；不标时输出塞不下就停手，不往任何容器倒。适合不希望女仆把多余液体倒回任何容器、避免和其它管路抢液的情况。
- **提示语区分模式**：应用标记时聊天栏会说明当前是「完整物流」「只加工模式」，还是「未标过剩输出」；液体模式缺少标记时用自己的提示（不再和 MARK 模式共用一条）。

### 修复

- **并发**：搅拌杖的目标缓存、手锯的连续切削玩家集合改为**客户端与服务端各存一份**（并用并发容器兜底）。此前两者共用同一张普通 `HashMap` / `HashSet`，而 `use()` 与每 tick 的逻辑两侧都会跑，集成服务器里两个线程会同时读写同一个表——理论上可能在扩容期卡死，实际更常见的表现是一侧清掉另一侧正在用的条目，导致搅拌 / 切削的音效与粒子提前中断。
- **对外 API**：`HandMadeConfig.isDebugLoggingEnabled()` 补上配置加载状态判断。它底层读的是 SERVER 类型配置，客户端、主菜单、开发环境下可能尚未加载，此前直接读取会抛异常；现在未加载时按「不打日志」处理。
- **风箱**：蓄力判定把「是否客户端」的判断提到读配置之前，并改用同步镜像值。此前客户端会读到 SERVER 配置的默认值（开发环境还会抛异常），和实际生效的阈值可能不一致，表现为提示音响了但服务端不认、或反之。
- **两类标记互斥（明确为设计行为）**：给女仆应用液体标记会清掉她原来的工作方块 / 输入 / 输出，反之亦然。以前是整块覆盖，会把玩家手上**另一套过期坐标**一起带给女仆，让她按旧目标干活；现在按当前指杆模式裁掉另一类再写。同时在 TLM 交互事件路径里排除液体模式，消除了液体模式下误弹「标记不完整」的问题。

### 变更

- **对外 API：写操作返回具体结果 + 支持预演，`API_VERSION` 升到 3**：
  - 写操作不再返回 `boolean`，改为返回 `HandMadeResult`：`SUCCESS`、`NO_RECIPE`、`FILTERED_OUT`、`NO_INPUT`、`NO_SPACE`、`NO_FLUID`、`NO_HANDLER`、`INVALID_TARGET`、`CLIENT_SIDE`、`FAILED`。以前笼统的"没反应"现在能说清是哪种。
  - 每个写操作新增 `simulate = true` 的**预演重载**：只判定不执行，不消耗材料、不扣耐久、不播特效。可以"先问能不能、再决定做不做"。
  - 写操作成功执行后（预演不发）会发 `HandMadeToolUsedEvent`，附属模组做统计 / 进度 / 连锁时不必再包一层。注意本模组自己的工具逻辑不经过 API，所以不发这个事件。
  - `findStirringRecipe` 新增按 `BlockPos` 取的重载，调用方不必 import Create 的 `BasinBlockEntity`。
  - **破坏性**：依赖方若写过 `if (api.pressBasin(...))`，需要改成 `.isSuccess()`。
- **对外 API 加固，`API_VERSION` 升到 2**：
  - 8 个写操作（冲压、研磨、注入、存液、抽液、鼓风、扣耐久）在**客户端调用会被静默拒绝**，不再改动本地状态。此前只在文档里写「只在服务端调用」，误调会产生幻影物品或耐久不同步。
  - 查询类方法统一返回**不可变列表**（`recipesFor` 此前返回可变列表，与其它查询不一致）；传入 `null` / 空物品时返回安全默认值而不是抛 NPE。
  - `mortarContents` 与 `infusionGunContents` 语义统一：**都永不返回 `null`**，空容器返回空对象、判空统一用 `isEmpty()`。此前研钵那边返回 `null`，调用方要写两套判空。
  - 依赖本 API 的整合包 / 附属模组若曾就地修改 `recipesFor` 的返回值，需要先自己拷贝一份。

### 内部

- **性能：手锯的切削配方查询加缓存**。`getCuttingRecipes` 原本每次调用都要遍历全部切削配方逐个匹配（整合包里常有几百条），并且这个函数挂在「传送带上每个物品各查一次」的路径上。现在按「配方表 + 输入物品」缓存结果，配方重载或过滤器变化时自动失效。
- **性能：L2 过滤判定去掉无谓分配**。判断单条配方是否被过滤器禁用时，不再构造临时列表，直接查配方 ID；六处工具/搅拌杖的调用点一并改用它。
- **性能：女仆指杆部署按物品去重**。找可部署原料时，同一个物品占多个槽位只查一次配方（物流箱里同款物品常占满整排）。
- **彻底移除 Mixin**：最后一个 `BasinBlockEntityMixin` 已改写为「客户端 tick + 公开 API」，模组现在**不再包含任何字节码注入**。同时移除了 MixinGradle 插件、注解处理器、`create_hand_made.mixins.json` 与 `mods.toml` 里的 mixin 段。
- `tryExtractFromBasin` 缩进修正。
- 文档：`docs/TOOL_REFERENCE.md` 补充「只加工模式」「过剩输出可选」「两类标记互斥」三节，并说明只加工模式会**沿加工链一路做下去**（产物留在工作方块上，若还能被同一工具继续加工就继续做，每一步正常消耗耐久）及两种控制办法；README 功能列表同步。

### 升级注意

- **标记行为变了**：以前必须把工作方块、输入、输出都标齐才能应用到女仆，现在只标工作方块也能应用（进入只加工模式）。如果你之前依赖「少标一个就报错」来确认自己标全了，注意现在不会拦你。
- **两类标记不能共存**：一只女仆要么听加工 / 部署目标，要么听液体搬运目标。切换类型会清掉另一类，想换回来就切回对应模式重新标记并应用。
- 不需要迁移数据，旧标记继续有效；没有方块 / 物品 ID 变化。客户端与服务端协议版本未变（仍为 2）。

---

## 0.6.2-beta — 2026-11-08

基准：`0.6.1-beta`（仓库 `1.20.1` 分支的上一个 release）。这一版以「把遗留问题修干净、把女仆兼容补完整」为主，没有推倒既有玩法。

> 说明：仓库里 `gradle.properties` 的 `mod_version` 在 0.6.1 发布时漏改了，代码是 0.6.1 但版本号仍写着 0.6.0，本次一并修正。

### 新增

- **女仆：灌注枪行为启用**（行为表第 9 项，优先级 7）。女仆手持灌注枪、且没有被指杆指定目标时，会自己找附近的置物台注液、工作盆存液；玩家用指杆指定过抽 / 注 / 过剩目标时自动让位给优先级 6 的液体搬运，避免两边抢同一个容器。可用 `maid.passive_infusion_gun = false` 关掉（默认开）。附近找不到目标时先扣冷却再扫描，不会每 tick 全量扫方块。
- **女仆：好感度加成真正生效**。冷却按好感度等级 ×0.925 / ×0.85 / ×0.775（即 −7.5% / −15% / −22.5%），另有 5% / 10% / 15% 概率不消耗工具耐久。此前 `adjustCooldown` 写好了却没有任何调用点，「好感度缩短冷却」实际一直没生效。
- **女仆：首次使用气泡**。女仆第一次拿某件手搓工具时冒一条提示，每个女仆每件工具只提示一次。
- **配置同步**：主配置的 14 个时间参数由服务端统一下发给客户端（见「变更」里的协议版本），多人服里客户端看到的就是服务端实际生效的值；退出世界时清空镜像。
- **对外 Java API 扩充**：`CreateHandMadeApi` 从 13 个方法扩到 31 个（新增 18 个，其中 8 个是带副作用的写操作：`pressBasin` / `pressTransported` / `grindMortarOnce` / `injectItems` / `storeFluid` / `extractFluidTick` / `applyBellows` / `damageTool`），并补上 `recipesForFiltered`（走 L2）、`findRecipeFor`、`recipeIdOf` 等；`API_VERSION` 仍为 1。
- **文档**：新增 `docs/RECIPE_API.md`（三层配方与数据包 / KubeJS 写法）、`docs/TOOL_REFERENCE.md`（每工具操作与配方来源速查），并重写 `docs/api.md`。

### 修复

- **安全**：女仆网络包补服务端校验（必须手持指杆 + 女仆属于发送者 + 距离 ≤ 64），此前伪造包可给任意玩家的女仆写标记；指杆标记同样补「手持指杆 + 够得着」校验。
- **手锯砍树**：改为带玩家上下文调用，保护类插件、统计、附魔掉落正常生效；耐久仍只扣 1 点。
- **灌注枪**：放置流体先后走 `mayInteract` 与流体放置事件（事件返回空气即中止）；吸取流体也做权限判断。
- **耐久**：白磨、整批零命中、空挥等无效操作不再扣工具耐久。
- **客户端状态**：退出世界时清空服务端配置镜像与搅拌追踪，避免从多人服退回单人后沿用上个服务端的参数。
- **女仆配置界面**：冲压锤冷却滑块误读成「指杆部署」值的问题。
- **`/chm reload`**：原来从 `.minecraft/config` 重载，而 SERVER 配置实际在存档的 `serverconfig/`，导致重载反而把内存里的值刷成默认；已改为正确路径。
- **配置读取时机**：初始化阶段读取尚未加载的 SERVER 配置，在开发环境会抛异常，现改为先判加载状态。
- **L2 过滤口径统一**：过滤表此前只作用于 L1，现在同时作用于 L3 独占配方（8 处工具查询 + JEI 分类页），禁用一条配方不再出现「工具里禁了、JEI 里还在」的情况。

### 变更

- **主配置改为 SERVER 类型**：文件位于存档的 `serverconfig/create_hand_made-server.toml`，14 个时间参数由服务端同步给客户端；单人可改、多人只读。
- **女仆配置拆分为两份**：运行时数值走 SERVER 配置（`serverconfig/create_hand_made-maid-server.toml`），`blocked_mods` 单独留在 `config/create_hand_made-maid.toml`（它要在模组初始化阶段读取，改动需重启）。女仆配置界面与主配置一致，非单人环境只读。
- **网络协议版本升到 2**：客户端与服务端需同一版本，否则无法连接。

### 内部

- 源码文件合并重构，`.java` 文件 `131 → 101`（131 含本版新增的 8 个文件；对比 0.6.1 的 123 个，实际净减 22）。同类的小类收进宿主文件的嵌套类，行为与注册逻辑不变。
- 删除死代码 `MaidCutHelper`（62 行，重构后已无引用）。
- 删除 resources 下重复错位的 `data/create_hand_made/data/create_hand_made/` 目录（12 个文件）。它的 namespace 实际是 `data`，从未被游戏加载过，正确路径上的同名文件一直存在。

### 升级注意

- 如果你在 `config/create_hand_made-maid.toml` 里调过冷却、搜索半径、粒子等级等，这些键在 0.6.2 之后不再生效：请进单人世界一次，改存档里的 `serverconfig/create_hand_made-maid-server.toml`（或直接在游戏内的模组配置界面改）。
- 旧版的客户端与服务端不能混用（协议版本已升）。

---

## 0.6.1-beta — 2026-11-01

补上本文件建立前就已经发布过的版本，方便对照。

### 修复

- 灌注枪、研钵内容物的 `equals` / `hashCode` 改为值语义，修复带内容物的工具被物流请求打包时静默失败。
- 手锯切回默认配方不再写 `NBT_RECIPE_INDEX = 0`，存量手锯进背包一 tick 自动自愈。
- 碾钵起手判断改用 `crusherMortarWindupTicks`，不再误读研钵配置。
- 研钵 / 碾钵的音效与粒子逻辑抽到 `MortarGrindEffects`，消除复制粘贴错位。
- 修复 Issues #2。

### 新增

- `CreateHandMadeApi` 稳定 API 入口（`API_VERSION = 1`，13 个方法）与 `docs/api.md`。
- 开放 6 个工具类的 `public static` 方法（`PointerItem.executeDepotProcess`、`PressHammerItem` 5 个）。
- 手锯 tooltip 显示当前切削配方序号。

### 变更

- 灌注枪液体层改由 BEWLR 渲染，仓储管理员的 3D 物品网格正常显示。
- 删除 `GuiGraphicsMixin`，mixin 列表只剩 `BasinBlockEntityMixin`。

---
