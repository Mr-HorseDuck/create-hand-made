# Create: Hand Made Fly 0.8.0-hotfix（26.1.2 / Fabric）

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1 · Patchouli

**Hotfix。** 修复 `batch_crafting_1/2/3` 附魔配方在 26.x 上无法解码、导致进入世界时报
`Failed to load level data or datapacks`（存档无损坏，只是配方加载中止）的问题。
其余内容与 `0.8.0-beta` 相同（仍带 Patchouli 手册支持）；`0.8.0-beta` 的说明见
`RELEASE-v0.8.0-beta-26.1.2.md`。

**下载** `create_hand_made-mc26.1.2-0.8.0-hotfix.jar`

---

## 🩹 修复：批量加工附魔配方导致世界无法加载

`batch_crafting_1/2/3` 的 `minecraft:stored_enchantments` 组件值仍用 1.21.1 的
`{"levels": {...}}` 包装，而 26.x 的 `ItemEnchantments.CODEC` 是附魔 → 等级的平铺映射。
解码失败会中断整个配方加载（`Failed to load level data or datapacks`），世界无法进入。
现已改为平铺映射，存档本身没有受损。

同时把这些配方的 `ingredient` 从 1.21.1 的 `{"item": "..."}` 对象改回 26.x 的字符串写法
（`"minecraft:book"`），`fabric:components` 的 `base` 同样改为字符串，`handbook_press` 一并修正。
26.x 的 `Ingredient.CODEC` 只接受字符串或字符串数组，对象写法会让配方加载再次中止。

---

# Create: Hand Made Fly 0.8.0-hotfix (26.1.2 / Fabric)

**Hotfix.** Fixed the `batch_crafting_1/2/3` enchanted-book recipes failing to decode on 26.x,
which aborted world loading with `Failed to load level data or datapacks` (the save itself
is intact). Everything else matches `0.8.0-beta` (Patchouli handbook is still included).
See `RELEASE-v0.8.0-beta-26.1.2.md` for the full 0.8.0 notes.

**Download** `create_hand_made-mc26.1.2-0.8.0-hotfix.jar`

- Fixed: `minecraft:stored_enchantments` in `batch_crafting_1/2/3` now uses the flat
  enchantment → level map that 26.x `ItemEnchantments.CODEC` expects (the 1.21.1 `{"levels": {...}}`
  wrapper was rejected, breaking world load);
- Fixed: `ingredient` in `batch_crafting_1/2/3` and `handbook_press` now uses the 26.x string form
  (`"minecraft:book"`) instead of the 1.21.1 `{"item": ...}` object, including the `base` of
  `fabric:components` — the 26.x `Ingredient.CODEC` only accepts a string or a string array.
