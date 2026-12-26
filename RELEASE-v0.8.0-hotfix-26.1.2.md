# Create: Hand Made Fly 0.8.0-hotfix（26.1.2 / Fabric）

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1 · Patchouli

**Hotfix。** 修复 `batch_crafting_1/2/3` 配方在 26.x 上解码失败、导致进入世界时报
`Failed to load level data or datapacks`（存档无损坏，只是配方加载中止）的问题：
这三条「手工序列组装」配方暂时移除（批量加工附魔本身保留），配方加载恢复正常；同时修掉
`HandMadeSequencedAssemblyRecipe` 解码期的 `Components not bound yet` 空指针。
另修 JEI 里研钵 / 碾钵（含捣杵）画不出来的问题（`blit` 的 UV 参数顺序传反）。
其余内容与 `0.8.0-beta` 相同（仍带 Patchouli 手册支持）；`0.8.0-beta` 的说明见
`RELEASE-v0.8.0-beta-26.1.2.md`。

**下载** `create_hand_made-mc26.1.2-0.8.0-hotfix.jar`

---

## 🩹 修复：批量加工附魔配方导致世界无法加载

`batch_crafting_1/2/3`（`hand_sequenced_assembly` 序列组装配方）在 26.x 上解码失败会中断
整个配方加载（`Failed to load level data or datapacks`），世界无法进入。其
`minecraft:stored_enchantments` 仍用 1.21.1 的 `{"levels": {...}}` 包装（26.x 的
`ItemEnchantments.CODEC` 是附魔 → 等级的平铺映射），`ingredient` 仍用 1.21.1 的
`{"item": "..."}` 对象（26.x 的 `Ingredient.CODEC` 只接受字符串或字符串数组）。

本版先把这三条配方暂时移除（批量加工附魔本身保留），配方加载恢复正常；`handbook_press`
的 `ingredient` 改为字符串写法。另修：`HandMadeSequencedAssemblyRecipe` 的解码期检查不再调用
`ItemStackTemplate.create()`（解码期注册表组件尚未绑定，会抛 `Components not bound yet`
空指针并同样中断配方加载）。

---

# Create: Hand Made Fly 0.8.0-hotfix (26.1.2 / Fabric)

**Hotfix.** Fixed the `batch_crafting_1/2/3` recipes failing to decode on 26.x, which aborted
world loading with `Failed to load level data or datapacks` (the save itself is intact): the
three hand-sequenced-assembly recipes are removed for now (the batch crafting enchantment
itself stays), and the decode-time `Components not bound yet` null pointer in
`HandMadeSequencedAssemblyRecipe` is fixed. Everything else matches `0.8.0-beta`
(Patchouli handbook is still included).
See `RELEASE-v0.8.0-beta-26.1.2.md` for the full 0.8.0 notes.

**Download** `create_hand_made-mc26.1.2-0.8.0-hotfix.jar`

- Removed (temporarily): `batch_crafting_1/2/3` — their `minecraft:stored_enchantments`
  still used the 1.21.1 `{"levels": {...}}` wrapper instead of 26.x's flat enchantment → level
  map, and `ingredient` the 1.21.1 `{"item": ...}` object instead of 26.x's string form;
- Fixed: `handbook_press` `ingredient` now uses the 26.x string form (`"minecraft:book"`);
- Fixed: `HandMadeSequencedAssemblyRecipe` no longer calls `ItemStackTemplate.create()` while
  decoding (components are not bound yet at that point → `Components not bound yet` NPE).
