## 0.6.3-beta

热修补丁：只修复专用服务器上的一个崩溃，玩法与配方无变更。

### 中文

**修复**
- 专用服务器上用灌注枪吸取流体源时玩家被踢出（服务端 `Internal server error`）。原因是粒子生成调用了 Create 的 `FluidFX`，该类引用 `net.minecraft.client.*`，被 `RuntimeDistCleaner` 在服务端拒绝加载（`ClientLevel`）。现改为直接构造 `FluidParticleData`，粒子表现不变。

**致谢**
- 社区贡献者 @yansunsky（PR #4）。

---

### English

Hotfix: fixes a single dedicated-server crash; gameplay and recipes are unchanged.

**Fixed**
- On dedicated servers, picking up a fluid source with the Infusion Gun kicked the player (`Internal server error`). The particle helper called Create's `FluidFX`, which references `net.minecraft.client.*` and is rejected by `RuntimeDistCleaner` on the server (`ClientLevel`). It now constructs `FluidParticleData` directly; particle behaviour is unchanged.

**Credits**
- Thanks to community contributor @yansunsky (PR #4).
