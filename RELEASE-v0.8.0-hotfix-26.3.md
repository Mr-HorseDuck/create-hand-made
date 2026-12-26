# Create: Hand Made Fly 0.8.0-hotfix（26.3 / Fabric）

> 环境：Minecraft 26.3 · Fabric Loader 0.20.1 · Fabric API 0.169.0+26.3 · Create Fly 26.3-6.0.9-3 · Java 25
> 可选：JEI 31.25.0.136（`jei-26.3-fabric`）· Mod Menu 21.0.2

**Hotfix。** 三处修复：

1. Patchouli 目前没有 Minecraft 26.3 的构建，本版本直接移除 Patchouli 手册支持：
手册物品、配方、`/chm book` 命令、`guidebook.give_on_first_join` 配置项以及整套
`patchouli_books` 书资源都不再随包发布，`fabric.mod.json` 的 `suggests` 也去掉了 `patchouli`。
2. 修复 `batch_crafting_1/2/3` 配方在 26.x 上无法解码、导致进入世界时报
`Failed to load level data or datapacks`（存档无损坏，只是配方加载中止）的问题：
这三条「手工序列组装」配方暂时移除（批量加工附魔本身保留），并修掉
`HandMadeSequencedAssemblyRecipe` 解码期的 `Components not bound yet` 空指针。
3. 修复 JEI 里研钵 / 碾钵（含捣杵）画不出来的问题：`AnimatedHandTool.drawMortar` 调
`blit` 时 UV 参数顺序传反（26.1 起是 `(u0, u1, v0, v1)`），得到零面积四边形。

其余内容与 `0.8.0-beta` 相同；`0.8.0-beta` 的说明见 `RELEASE-v0.8.0-beta-26.3.md`。

**下载** `create_hand_made-mc26.3-0.8.0-hotfix.jar`

---

## 🩹 修复：批量加工附魔配方导致世界无法加载

`batch_crafting_1/2/3`（`hand_sequenced_assembly` 序列组装配方）在 26.x 上解码失败会中断
整个配方加载（`Failed to load level data or datapacks`），世界无法进入。其
`minecraft:stored_enchantments` 仍用 1.21.1 的 `{"levels": {...}}` 包装（26.x 的
`ItemEnchantments.CODEC` 是附魔 → 等级的平铺映射），`ingredient` 仍用 1.21.1 的
`{"item": "..."}` 对象（26.x 的 `Ingredient.CODEC` 只接受字符串或字符串数组）。

本版先把这三条配方暂时移除（批量加工附魔本身保留），配方加载恢复正常。另修：
`HandMadeSequencedAssemblyRecipe` 的解码期检查不再调用 `ItemStackTemplate.create()`
（解码期注册表组件尚未绑定，会抛 `Components not bound yet` 空指针并同样中断配方加载）。

## 🔧 移除 Patchouli 手册

- 删除 `create_hand_made:handbook` 物品、冲压锤砸书配方（`handbook_press`）与全部模型/贴图；
- 删除 `HandbookItem`、`GuideBookGiver` 与 `/chm book` 命令树；
- 删除 `guidebook.give_on_first_join` 配置项（旧配置文件里残留的该键会被忽略）；
- 删除 `assets/create_hand_made/patchouli_books/` 与 `data/create_hand_made/patchouli_books/`；
- 删除对应的 11 个中英语言键（含 `item.create_hand_made.handbook.no_patchouli`）。

## 📦 其余内容（与 0.8.0-beta 一致）

- 批量加工附魔（1~3 级，2/4/8 份，耐久只扣 1 点）；
- 手搓流水线里的风箱步骤、JEI 工具动画与新版式；
- 指杆 / 风箱 / 灌注枪 / 附魔修复；
- 26.1.2 与 26.2 线不受本版本影响（26.2 另有同名 hotfix，26.1.2 仍带 Patchouli 手册支持）。

---

# Create: Hand Made Fly 0.8.0-hotfix (26.3 / Fabric)

**Hotfix.** Three fixes:

1. Patchouli has no Minecraft 26.3 build, so this release drops Patchouli handbook
support entirely: the handbook item, recipe, `/chm book` command, `guidebook.give_on_first_join`
config option and the whole `patchouli_books` data set are gone, and `suggests` no longer lists
`patchouli`.
2. Fixed the `batch_crafting_1/2/3` recipes failing to decode on 26.x, which aborted world
loading with `Failed to load level data or datapacks` (the save itself is intact): the three
hand-sequenced-assembly recipes are removed for now (the batch crafting enchantment itself
stays), and the decode-time `Components not bound yet` null pointer is fixed.
3. Fixed the mortar / crusher mortar (and pestle) not drawing in JEI: `AnimatedHandTool.drawMortar`
passed the `blit` UV arguments in the wrong order (26.1+ takes `(u0, u1, v0, v1)`), which produced
a zero-area quad.

Everything else matches `0.8.0-beta` (see `RELEASE-v0.8.0-beta-26.3.md`).

**Download** `create_hand_made-mc26.3-0.8.0-hotfix.jar`

- Removed (temporarily): `batch_crafting_1/2/3` — their `minecraft:stored_enchantments`
  still used the 1.21.1 `{"levels": {...}}` wrapper instead of 26.x's flat enchantment → level
  map, and `ingredient` the 1.21.1 `{"item": ...}` object instead of 26.x's string form;
- Fixed: `HandMadeSequencedAssemblyRecipe` no longer calls `ItemStackTemplate.create()` while
  decoding (components are not bound yet at that point → `Components not bound yet` NPE);
- Removed `create_hand_made:handbook`, the `handbook_press` recipe, models and textures;
- Removed `HandbookItem`, `GuideBookGiver` and the `/chm book` command tree;
- Removed the `guidebook.give_on_first_join` config key (stale keys in old config files are ignored);
- Removed `assets/create_hand_made/patchouli_books/` and `data/create_hand_made/patchouli_books/`;
- Removed 11 matching lang keys (en_us / zh_cn).
