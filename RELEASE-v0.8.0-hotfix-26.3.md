# Create: Hand Made Fly 0.8.0-hotfix（26.3 / Fabric）

> 环境：Minecraft 26.3 · Fabric Loader 0.20.1 · Fabric API 0.169.0+26.3 · Create Fly 26.3-6.0.9-3 · Java 25
> 可选：JEI 31.25.0.136（`jei-26.3-fabric`）· Mod Menu 21.0.2

**Hotfix。** 两处修复：

1. Patchouli 目前没有 Minecraft 26.3 的构建，本版本直接移除 Patchouli 手册支持：
手册物品、配方、`/chm book` 命令、`guidebook.give_on_first_join` 配置项以及整套
`patchouli_books` 书资源都不再随包发布，`fabric.mod.json` 的 `suggests` 也去掉了 `patchouli`。
2. 修复 `batch_crafting_1/2/3` 附魔配方在 26.x 上无法解码、导致进入世界时报
`Failed to load level data or datapacks`（存档无损坏，只是配方加载中止）的问题。

其余内容与 `0.8.0-beta` 相同；`0.8.0-beta` 的说明见 `RELEASE-v0.8.0-beta-26.3.md`。

**下载** `create_hand_made-mc26.3-0.8.0-hotfix.jar`

---

## 🩹 修复：批量加工附魔配方导致世界无法加载

`batch_crafting_1/2/3` 的 `minecraft:stored_enchantments` 组件值仍用 1.21.1 的
`{"levels": {...}}` 包装，而 26.x 的 `ItemEnchantments.CODEC` 是附魔 → 等级的平铺映射。
解码失败会中断整个配方加载（`Failed to load level data or datapacks`），世界无法进入。
现已改为平铺映射，存档本身没有受损。

同时把这些配方的 `ingredient` 从 1.21.1 的 `{"item": "..."}` 对象改回 26.x 的字符串写法
（`"minecraft:book"`），`fabric:components` 的 `base` 同样改为字符串。
26.x 的 `Ingredient.CODEC` 只接受字符串或字符串数组，对象写法会让配方加载再次中止。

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

**Hotfix.** Two fixes:

1. Patchouli has no Minecraft 26.3 build, so this release drops Patchouli handbook
support entirely: the handbook item, recipe, `/chm book` command, `guidebook.give_on_first_join`
config option and the whole `patchouli_books` data set are gone, and `suggests` no longer lists
`patchouli`.
2. Fixed the `batch_crafting_1/2/3` enchanted-book recipes failing to decode on 26.x, which
aborted world loading with `Failed to load level data or datapacks` (the save itself is intact).

Everything else matches `0.8.0-beta` (see `RELEASE-v0.8.0-beta-26.3.md`).

**Download** `create_hand_made-mc26.3-0.8.0-hotfix.jar`

- Fixed: `minecraft:stored_enchantments` in `batch_crafting_1/2/3` now uses the flat
  enchantment → level map that 26.x `ItemEnchantments.CODEC` expects (the 1.21.1 `{"levels": {...}}`
  wrapper was rejected, breaking world load);
- Fixed: `ingredient` in `batch_crafting_1/2/3` now uses the 26.x string form (`"minecraft:book"`)
  instead of the 1.21.1 `{"item": ...}` object, including the `base` of `fabric:components` —
  the 26.x `Ingredient.CODEC` only accepts a string or a string array;
- Removed `create_hand_made:handbook`, the `handbook_press` recipe, models and textures;
- Removed `HandbookItem`, `GuideBookGiver` and the `/chm book` command tree;
- Removed the `guidebook.give_on_first_join` config key (stale keys in old config files are ignored);
- Removed `assets/create_hand_made/patchouli_books/` and `data/create_hand_made/patchouli_books/`;
- Removed 11 matching lang keys (en_us / zh_cn).
