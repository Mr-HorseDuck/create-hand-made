# Create: Hand Made Fly 0.8.1-beta（26.1.2 / Fabric）

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1 · Patchouli

**本版是 `0.8.1-beta` 线的正式发布。** 继承 `0.8.1-hotfix2` / `0.8.1-hotfix3` 的全部内容
（合成手套、批量加工附魔、API v3），外加一轮代码级体检修出来的 16 处问题：物品/结果丢失、
崩溃与卡顿、附魔台开关失效、渲染异常吞掉整帧。

> **版本说明**：本制品是 `0.8.1-beta` 线的最新构建，覆盖更早的 `0.8.1-beta` / `0.8.1-hotfix2` / `0.8.1-hotfix3`；这 16 处修复也曾以 `0.8.2` 的名字外发过一版，内容与本制品完全相同，仅版本标识不同。
> 为与上游 1.21 的 `0.8.1-beta` 对齐，版本号统一回到 `0.8.1-beta`，制品名也相应改为
> `create_hand_made-mc26.1.2-0.8.1-beta.jar`。

**下载** `create_hand_made-mc26.1.2-0.8.1-beta.jar`

---

## 🧤 丢东西 / 刷东西

- **合成手套产物溢出不再蒸发**：产物放不进背包时会掉落在地上（原来直接调用 `add` 后就当作成功，
  满包时物品直接消失）。
- **手锯切整叠时多余产物同样落地**，不再因为背包满而丢失；指针（pointer）应用结果也是。
- **研钵 / 碾钵没配方时不再扣料**：原来先清掉研钵里的内容并掉耐久，才去找配方，配方不存在时
  东西就白没了；现在改成先匹配配方，命中后才扣料、才发事件。
- **风箱配方解析加了缓存**（`BellowsMediaRegistry`）。原先物品模型与手持渲染每帧都要扫一遍
  ~200 条介质选择器（服务端 3 条 + 数据包 + 自动发现），这是手持风箱帧率偏低的主因。
  缓存键 = 物品 + 覆写表哈希 + vanilla_fan_only + 数据代次，数据包重载时整体失效。

## 🧩 崩溃 / 卡死

- **空的序列组装配方不再让游戏崩在 JEI 里**：`hand_sequenced_assembly` 的 `sequence` 为空时，
  步骤数取 0 会让 `% length` 除零。现在解码期直接丢弃这种配方（`fromDecoded` 返回空），
  运行时 `safeStepCount()` 兜底为 1，JEI 四个相关分类也都加了保护。
- **液体层渲染异常收窄到「缺模型」**：`FluidLayerRenderer` 原来 `catch (Throwable)`，
  任何 NPE / 状态异常都被静默吞掉并把整帧跳过；现在只捕获 `IllegalStateException` / `NullPointerException`，
  且同一种流体只 warn 一次。
- **配方池按帧缓存**：`HandMadeRecipePool` 的「基础配方池」原来每 tick / 每次 JEI 重绘都重新
  收集并排序（数千条配方 × 每帧），现在按 (工具, 维度, 过滤器代次, 注册表代次) 缓存，
  数据包重载或注册表变化时失效。搅拌棒一次批量加工只取一次池。

## ⚙️ 行为 / 配置

- **`batch_crafting.enchanting_table` 开关现在真的生效**：附魔台生成附魔列表时通过 mixin
  （`@ModifyArg`，修改 `EnchantmentHelper.selectEnchantment` 的附魔流）把本模组附魔过滤掉；
  关闭后原版附魔台不再刷出「批量加工」。
- **删除 `batch_crafting.villager_trades` 配置项**：`minecraft:tradeable` 标签只在
  `VillagerTrades.bootstrap` 注册交易时读一次，运行期改开关无效，留着是假开关。
- **合成手套支持镜像摆放 + 错位摆放**：3×3 配方不再要求与 `pattern` 完全对齐，
  允许在 3×3 网格里滑动匹配；`accept_mirrored` 为 true 的配方同时接受左右翻转
  （原来镜像分支走的是「完全对齐」检查，与不镜像时可错位自相矛盾）。
- **`crafting_glove` 补上 `enchantable/batchable` 与耐久相关标签**，与其它 8 把工具一致。

## 🖼️ 渲染 / JEI

- **每帧分配削减**：`FixedItemRenderer`、研钵 / 风箱 / 手锯 / 搅拌棒物品模型不再每帧 `new Matrix4f` /
  `new ItemStackRenderState`，改成实例字段复用（`updateForTopItem` 内部会先 `clear()`，复用安全）。
- **`HandMadeAssemblySubCategory` / `BellowsAssemblySubCategory` 的工具图标**改用 2D `graphics.item(...)`，
  不再每个重绘都走 `GuiGameElement` 的 PIP 路径。
- **研钵 / 碾钵 JEI 图标对齐修正在本版继续保留**（hotfix3 内容）。

## 🧹 工程

- **`.gitattributes` 统一行尾**（`*.java` / `*.json` / `*.md` / `*.properties` / `*.gradle` → `eol=lf`）：
  26.1.2 / 26.2 / 26.3 三条线来回同步时，CRLF/LF 混用会产生成百行假差异，现在一次性归一。
- **`ServerConfig` 增加本地快照与 `clearRemote()` 回滚**：远端配置包应用后若用户改成本地值，
  回滚路径不再残留远端值。
- **中文语言文件补齐两条配置分类名**（`create_hand_made.configuration.common` / `.server`）。

## 📦 移植差异（Fabric vs 上游 NeoForge 1.21）

- **无 KubeJS 集成**：Fabric 版不提供上游的 KubeJS 脚本层（`kubejs.*` 类与 `kubejs.plugins.txt` 都不随包）。
- **`batch_crafting_1` 的 filling 步骤不带纸副产物**：Fabric 的 filling 步骤是单产物，上游该步额外列了
  低概率的 `minecraft:paper`；附魔等级与升级结果不受影响。
- **配置界面在 Mod Menu**：NeoForge 的配置屏换成 `compat/modmenu` 下的 `CreateHandMadeConfigScreen`；
  没装 Mod Menu 时直接改 `config/create_hand_made-*.json`。
- **`fluidHandlerAt`**：上游依赖 NeoForge 能力系统，Fabric 版走本模组自己的流体抽象。
- **手册书（Patchouli）**：只在 26.1.2 线随包提供，26.2 / 26.3 线不带手册书。

---

> **升级提示**：`mods` 目录里只保留一份本模组 jar。之前装过 `create_hand_made-mc26.1.2-0.8.2.jar`
> 或更早的文件时，请先删除，再放入本制品，避免双载。

---

# Create: Hand Made Fly 0.8.1-beta (26.1.2 / Fabric)

**This is the release build of the `0.8.1-beta` line.** It carries everything from
`0.8.1-hotfix2` / `0.8.1-hotfix3` (crafting glove, batch crafting enchantment, API v3) plus 16
issues found by a code-level audit: item/result loss, crashes and stutter, a dormant
enchanting-table switch, and a render exception that silently skipped whole frames.

> **Version note**: this artifact is the latest build of the `0.8.1-beta` line and supersedes
> the earlier `0.8.1-beta` / `0.8.1-hotfix2` / `0.8.1-hotfix3` jars; these 16 fixes were
> also once published under the name `0.8.2`, with identical content.
> identical — only the version label differs. To stay aligned with upstream 1.21's `0.8.1-beta`,
> the version string is back to `0.8.1-beta` and the artifact is renamed accordingly.

**Download** `create_hand_made-mc26.1.2-0.8.1-beta.jar`

- **No more vanishing output**: crafting glove, hand saw (full-stack) and pointer results that do not
  fit in the inventory are now dropped on the ground instead of being lost.
- **Mortar / crusher mortar no longer eat their contents** when no recipe matches — the recipe is
  matched first, and contents + durability are only consumed on a hit.
- **Cached bellows media resolution** (item + override hash + vanilla-only flag + data revision),
  removing a per-frame scan of ~200 selectors in the item model and the in-hand renderer.
- **Empty `sequence` in `hand_sequenced_assembly` no longer divides by zero**: such recipes are
  dropped at decode time, `safeStepCount()` guards the runtime, and the four JEI categories are
  guarded too.
- **`FluidLayerRenderer` narrows `catch (Throwable)`** to `IllegalStateException` /
  `NullPointerException`, and warns once per fluid instead of silently skipping the frame forever.
- **Recipe pool cached per frame** (tool, dimension, filter revision, registry revision) instead of
  re-collecting and re-sorting thousands of recipes every tick; the stirring staff takes the pool
  once per batch operation.
- **`batch_crafting.enchanting_table` now actually works** via a `@ModifyArg` mixin on
  `EnchantmentHelper.selectEnchantment`. The `villager_trades` option was removed — the
  `minecraft:tradeable` tag is only read during `VillagerTrades.bootstrap`, so the switch could
  never take effect at runtime.
- **Crafting glove matches shifted and mirrored layouts** (sliding 3×3 window, `accept_mirrored`
  entries also accept the flipped grid).
- **Fewer per-frame allocations** in `FixedItemRenderer` and the mortar / bellows / saw / stirring
  staff item models (reused instance fields), and the sequenced-assembly sub-categories use the 2D
  `graphics.item(...)` path.
- **`.gitattributes` normalises line endings** (`*.java` / `*.json` / `*.md` / `*.properties` /
  `*.gradle` → `eol=lf`) so syncing the 26.1.2 / 26.2 / 26.3 lines no longer produces hundreds of
  phantom diff lines; `ServerConfig` gained a local snapshot plus `clearRemote()` rollback, and the
  Chinese lang file got the two missing config category names.

## Porting notes (Fabric vs upstream NeoForge 1.21)

- **No KubeJS integration**: the upstream KubeJS layer (`kubejs.*` classes and `kubejs.plugins.txt`)
  is not shipped on Fabric.
- **`batch_crafting_1` filling step has no paper byproduct**: the Fabric filling step takes a single
  result, while upstream lists a low-chance `minecraft:paper` there. Enchantment levels and the
  upgrade result are unaffected.
- **Config screen lives in Mod Menu**: the NeoForge config screen is replaced by
  `compat/modmenu`'s `CreateHandMadeConfigScreen`; without Mod Menu, edit
  `config/create_hand_made-*.json` directly.
- **`fluidHandlerAt`**: upstream relies on the NeoForge capability system; the Fabric build uses the
  mod's own fluid abstraction.
- **Guide book (Patchouli)**: shipped on the 26.1.2 line only, not on 26.2 / 26.3.
