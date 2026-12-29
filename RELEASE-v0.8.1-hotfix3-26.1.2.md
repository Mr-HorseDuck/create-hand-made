# Create: Hand Made Fly 0.8.1-hotfix3（26.1.2 / Fabric）

> 本 hotfix 已被 `0.8.1-beta` 正式线取代：本模组的最新说明见 `RELEASE-v0.8.1-beta-26.1.2.md`（内容与 `0.8.1-hotfix3` 及之后的修复一致）。

> 环境：Minecraft 26.1.2 · Fabric Loader 0.20.1 · Fabric API 0.155.3+26.1.2 · Create Fly 26.1.2-6.0.9-4 · Java 25
> 可选：JEI 29.47.0.111（`jei-26.1.2-fabric`）· Mod Menu 18.1.0-beta.1 · Patchouli

**Hotfix3。** 修正 JEI 里研钵（milling 页）与碾钵（crushing 页）横向偏右的问题：
两页原来都用 `getWidth() / 2f - 16` 摆图标，但页面装饰沿用的是 Create 26.1 的布局
（milling 的影子从 (32,40) 起、52 宽 → 中心 x 58；crushing 的下箭头从 (72,7) 起、18 宽 →
中心 x 81），于是图标中心落在 x 88.5，分别偏右 30.5 px 和 7.5 px。现在改为直接对齐各自的锚点：
milling `x = 42`、crushing `x = 65`，y 不变。

其余内容与 `0.8.1-hotfix2` 相同（见 `RELEASE-v0.8.1-hotfix2-26.1.2.md`）。

**下载** `create_hand_made-mc26.1.2-0.8.1-hotfix3.jar`

---

# Create: Hand Made Fly 0.8.1-hotfix3 (26.1.2 / Fabric)

**Hotfix3.** Fixes the JEI mortar (milling page) and crusher mortar (crushing page) icons sitting too far
to the right. Both pages placed the icon with `getWidth() / 2f - 16`, but their decorations follow
Create's 26.1 layout: the milling shadow starts at (32,40) with width 52 (centre x 58), and the crushing
down-arrow starts at (72,7) with width 18 (centre x 81). The icon centre landed at x 88.5 — 30.5 px and
7.5 px too far right — and now aligns to those anchors (`x = 42` / `x = 65`, y unchanged).

Everything else matches `0.8.1-hotfix2`.
