# Create: Hand Made Fly 0.5.2-beta（26.1.2 / Fabric）

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）

**一个修复版。** 只改了手锯的整树砍伐耐久消耗，其它一切不变：JEI 的 14 个配方类别、
配方、物品、语言文件、网络协议都没有变动。

**下载** `create_hand_made-0.5.2-beta.jar`

---

## 🐛 修复：连锁砍树把锯子一次扣废

`0.5.0` / `0.5.1` 里，潜行左键砍一棵树会把**整棵树按方块数扣耐久** —— 砍一棵丛林木
（几十个原木外加一堆树叶）差不多能把一把新锯子直接扣到爆，而且完全无声无息。

正确行为是：**一次连锁砍伐总共只消耗 1 点耐久**，也就是你最初挖碎的那个原木本身的消耗。

### 为什么会这样

Create 的 `TreeCutter.Tree#destroyBlocks` 在 26.x 里是**逐方块**走
`BlockHelper.destroyBlockAs` → `ItemStack.mineBlock` 的（字节码里就这么调），
而 `destroyBlocks` 的入参里正好带一件「用哪件工具破坏」的物品栈。
之前直接把真实手锯传了进去，于是每破坏一块木头，游戏就按正常挖掘规则给它扣 1 点耐久 ——
一棵树扣几千点，锯子当场报废。

### 怎么修的

改成传一份**耐久上限被拉高的副本**参与破坏与掉落计算：

- 副本仍是同一件物品、同样的附魔与组件，所以掉落判定（精准采集 / 时运）、
  挖掘统计、破坏粒子都和原来**完全一致**；
- 耐久只消耗在这份用完即弃的副本上，真实手锯毫发无损；
- 真实的 1 点耐久仍然由最初那块原木的原版挖掘路径扣掉，不需要额外补扣。

副作用：**再也没有「砍树砍到一半锯子突然爆掉、剩下的木头掉一地」这种情况了**。

## ✅ 验证状态

- `gradlew build` 通过（Gradle 9.8.2 + Loom 1.19.4 + JDK 25），产物 `create_hand_made-0.5.2-beta.jar`；
- **尚未做**：进游戏实测一棵大树确认耐久只掉 1 点、以及 JEI 的 14 个类别仍然正常。
  如遇到问题请附 `logs/latest.log` + 模组列表。

## 📦 安装

覆盖旧的 `create_hand_made-0.5.x-beta.jar` 即可，存档与配方无需任何处理。

1. Minecraft 26.1.2 + Fabric Loader 0.20.1 + Fabric API；
2. **Create Fly 6.0.9-4**（mod id 仍是 `create`）；
3. 把 `create_hand_made-0.5.2-beta.jar` 放进 `mods/`；
4. 想要配方查询再装 JEI 29.47.0.111（Fabric 版），不装也能正常进游戏。

---

# English

**Environment** Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 6.0.9-4 · Java 25
**Optional** JEI 29.47.0.111 (`jei-26.1.2-fabric`)

A bug-fix release. Only the hand saw's tree-felling durability cost changed; the 14 JEI categories,
recipes, items, language files and network protocol are all untouched.

**Fixed** — chain-felling a tree drained one durability point per block in `0.5.0` / `0.5.1`, so a single
large tree could destroy a fresh saw. Create's `TreeCutter.Tree#destroyBlocks` walks every block through
`BlockHelper.destroyBlockAs` → `ItemStack.mineBlock`, damaging the stack that is passed in as "the tool".
The real saw is now replaced by a copy with an inflated `MAX_DAMAGE` component: drops, tool context and
mining stats stay identical, the durability is spent on the throwaway copy, and the genuine single point
still comes from the original log's vanilla break. A full chain-fell now costs exactly 1 durability, and
the saw can no longer break halfway through and leave the rest of the tree on the ground.

**Verified**: build passes. In-game verification of the durability counter and the JEI categories is
still pending.
