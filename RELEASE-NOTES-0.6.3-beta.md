## 0.6.3-beta

热修补丁：只修一个**专用服务器上的崩溃**，玩法、配方与客户端表现均无变更。

### 🐛 修复

- **专用服务器上用灌注枪吸流体源会被踢出**（`lost connection: Internal server error`）
  - 现象：对着流体源潜行长按（慢吸）或整格吸取时，约 1 秒内玩家被踢出服务器，服务端日志报 `Attempted to load class net/minecraft/client/multiplayer/ClientLevel for invalid dist DEDICATED_SERVER`。
  - 根因：生成粒子时调用了 Create 的 `FluidFX#getFluidParticle`，而 `FluidFX` 内部引用 `net.minecraft.client.*`。NeoForge 的 `RuntimeDistCleaner` 在专用服务器上拒绝加载 client-only 类，玩家 tick 抛 `ReportedException`，玩家断开。
  - 修复：改为直接构造 `new FluidParticleData(AllParticleTypes.FLUID_PARTICLE.get(), fluid)` —— 与 Create 自身 `FluidFX#getFluidParticle()` 的实现完全一致，**粒子外观、数量、服务端→客户端数据包均不变**。

### ✅ 验证

- 开发环境专用服务器（NeoForge 21.1.250 / Create 6.0.10-280）：
  - 修复前：对着水流体源潜行长按，约 1 秒即被踢出；
  - 修复后：水 / 岩浆 / Create 蜂蜜 / Create 巧克力 ×（潜行长按、整格吸取），共 8 种组合全部正常，无异常日志，粒子表现不变。
- 单人游戏与客户端渲染不受影响（该崩溃仅在专用服务器触发）。

### 🙏 致谢

- 感谢社区贡献者 **@yansunsky** 提交的修复（PR #4）。

### 环境要求

- Minecraft 1.21.1 / NeoForge 21.1.x
- Create 6.0.10 及以上（可选联动：Create: Dragons Plus、Create: Dreams & Desires、Create More Catalysts、Create Connected 等）
- 旧版本存档与工具无需特殊处理，无物品 / 方块 ID 变更

---

### English

Hotfix release: fixes a dedicated-server crash only; gameplay, recipes and client-side behaviour are unchanged.

- **Fixed:** on dedicated servers, picking up a fluid source with the Infusion Gun kicked the player (`Internal server error`). The particle helper called Create's `FluidFX`, which references `net.minecraft.client.*` and is rejected by NeoForge's `RuntimeDistCleaner` on the server. It now constructs `FluidParticleData` directly — identical to what Create does internally, so particles look and behave exactly the same.
- **Verified:** dev dedicated server (NeoForge 21.1.250 / Create 6.0.10-280), water / lava / Create honey / chocolate × (sneak-hold, full-block pickup) — no disconnects, no error log.
- **Credits:** thanks to **@yansunsky** for the fix (PR #4).
