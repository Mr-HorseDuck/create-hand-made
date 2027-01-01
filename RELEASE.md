# Create: Hand Made 0.8.1-beta（1.20.1 / Fabric）

> 这一版首次交付 **合成手套**——把原料按配方摆在水平相连的置物台上、蓄力右键直接合成；
> 批量加工附魔补上宝箱战利品来源与三个来源开关，JEI / EMI 加上手套两页，
> 手搓流水线的 JEI 页按 Create 版式重做。**协议版本仍是 3**，配方格式与 API 签名都没变。

**下载** `create_hand_made-mc1.20.1-0.8.1-beta.jar`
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

## 🧤 本版新增

### 合成手套（`create_hand_made:crafting_glove`，耐久 256）

- 把原料按配方摆在**水平相连的置物台**上，对着其中任意一块**长按右键蓄力**再松手即可合成；
- 蓄力时长 `tools.crafting_glove.charge_ticks`（默认 16 tick），连通置物台上限
  `tools.crafting_glove.max_depots`（默认 256，范围 1..4096）；
- 候选配方 = 原版 `crafting` + Create `mechanical_crafting` + 本模组独占的 `create_hand_made:crafting_glove_recipe`
  （L3，`mode` 字段分「手动 / 无动力」两档）；
- 产物直接进背包（满了掉脚下），每个非空格扣 1 个材料，**只有合成成功才扣 1 点耐久**；
- 支持「批量加工」附魔：1 / 2 / 3 级分别连续合成 2 / 4 / 8 轮。

### 批量加工附魔

- **改回普通附魔**：不再是宝藏附魔，附魔台可以刷出（稀有度 UNCOMMON，最大成本公式对齐 1.21 的 non_treasure 版本）；
- **新增宝箱战利品来源**：走 `create_hand_made:batch_crafting_book` 战利品修饰器，可在任意战利品表里配；
- **三个来源开关**（服务端 `[batch_crafting]`，默认全开）：`enchanting_table` / `chest_loot` / `villager_trades`，
  关掉哪个来源就不再出现本附魔（`villager_trades` 同时管图书管理员的固定批量附魔书交易）。

### 配方查看器

- **JEI / EMI 合成手套两页**：「手动合成」（原版 crafting + L3 manual）与「无动力合成」
  （`create:mechanical_crafting` + L3 motorless）。JEI 版式照抄 Create 的网格类别（网格 + 置物台小图 + 所需置物台数）；
  EMI 侧是简化版「输入槽 → 箭头 → 输出槽」。
- **手搓流水线页按 Create 版式重做**：每列一个工具 / 风箱图标 + 附加物槽、罗马数字编号，
  每列多出**副产物格**（显示第一个副产物的概率），悬停列出全部副产物与概率；超过 5 步显示 `+N`。
- **各工具页观感**：催化剂补齐配套设施（置物台 / 传送带连接器 / 工作盆），
  工具图标移到置物台上方，冲压锤改成真 3D 动画，工作盆类页的层序对齐游戏内。

### 配置「禁用分区」

- 服务端 `create_hand_made-common.toml` → `[create_hand_made.disable]`：`kubejs`（关闭 KubeJS 联动）、
  `l3_recipes`（关闭三层配方系统与 JEI / EMI 独占分类页）、`bellows_third_party`（关闭风箱第三方兼容）。
  只在启动时读一次，改了要重启；登录与配置重载时同步给客户端，JEI / EMI 的显示跟随服务端。
- 仅本机 `create_hand_made-client.toml` → `[create_hand_made.disable]` 的 `jei` / `emi`：只影响本机配方查看器。
- 游戏内配置界面新增「禁用」与「禁用 · 本机查看器」两页（联机时前者只读）。

### 其他

- 手抄书流水线配方第一步各多一条 5% 掉纸的副产物；
- 手册新增「合成手套」词条（中英各 5 页），「批量加工」补上三个来源开关，工具分类改九件；
- 新增 `docs/RECIPE_API.md` 3.5 节「合成手套独占配方」与 `docs/TOOL_REFERENCE.md` 手套一节。

---

## 🔧 修复

- **灌注枪右键方块交互**（对齐 1.21 分支）：右键方块与长按交互统一走 `canInteractAt` 判定
  （流体源 / 流体容器 / 可替换方块），不满足时直接放行；潜行时「放流体方块 → 注入 → 存容器」，
  不潜行时「注入 → 存容器 → 放流体方块」；目标格是流体容器时不会再往它旁边放流体方块，
  枪内不足 1000 mB 时不放方块。
- **手搓流水线步骤 `results` 上限 WARN 前移**：解析每一步时就检查产物数是否超过该家族上限
  （压印 2、切削 / 注液 / 应用 4、粉碎 7、风箱 12），超了立刻警告并说明 `results[0]` 是过渡物品。
- **`HandMadeRecipes.Filling` 产物上限补齐为 4**，与 JEI 副产物格、流水线警告口径一致。

---

## ⚠️ 升级注意（从 0.7.4.1-beta / 0.8.0-beta 上来）

1. **服务端 `[compat] enable_jei / enable_emi` 已移除**——之前把它们设成 `false` 的，
   请改到客户端 `create_hand_made-client.toml` 的 `[create_hand_made.disable]` 设 `jei = true` / `emi = true`。
2. 批量加工附魔的三个来源开关在服务端 `[batch_crafting]`，默认全开即旧行为。
3. **协议版本仍是 3**，客户端与服务端可以分别升级；但要看到手套与新的 JEI 页，两边都得换。
4. 从 **Forge 版**首次迁移过来的话，仍有三条破坏性差异（`HandMadeToolUsedEvent` 改成 Fabric 事件、
   流体量纲是 droplet（1 mB = 81 droplet）、网络协议版本握手不存在），细节见
   [`PORTING_GUIDE.md`](PORTING_GUIDE.md)。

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
| `./gradlew build` | ✅ 通过（无 Forge 导入残留） |
| 专用服务端启动 | ✅ `Done (3.368s)`，83 模组、24 配方、4 条风箱介质、1 条批量加工战利品修饰器全部加载 |
| Mixin refmap | ✅ 三个 Mixin 均生成 intermediary 映射 |
| 客户端实机 | ⚠️ 由用户本地验证（渲染 / 手套蓄力 / 配置界面 / 手册） |

## 已知问题

- JEI 启动日志会出现 `Ingredients are being removed at runtime: 4 IJeiFluidIngredient`——
  不影响启动，但个别风箱 / 流体槽位可能是空的，正在跟进；
- 纯客户端连他人服务器时，数据包驱动的风箱介质表不由服务端同步（与 Forge 版行为相同）。

---

完整移植记录见 [`PORTING_GUIDE.md`](PORTING_GUIDE.md)，遗留与差异清单见
[`PORT_QUESTIONS.md`](PORT_QUESTIONS.md)。遇到问题请附 `logs/latest.log` 与模组列表反馈。
