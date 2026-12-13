# Create: Hand Made 0.6.3-beta

> 修复专用服务器上灌注枪吸流体源导致玩家被踢出 / Fixes player disconnection when the Infusion Gun picks up fluid sources on dedicated servers

这是一个**热修补丁**：只修复一个专用服务器上的崩溃，玩法、配方与客户端表现均无变更。

This is a **hotfix release**: it fixes a single dedicated-server crash. Gameplay, recipes and client-side behaviour are unchanged.

---

## 中文

### 修复

- **专用服务器上被踢出**：用灌注枪按住吸取流体源（潜行慢吸或整格吸取）时，玩家会在约 1 秒内被踢出服务器，服务端日志为 `lost connection: Internal server error`。
- 根因：粒子的生成调用了 Create 的 `com.simibubi.create.content.fluids.FluidFX#getFluidParticle`；`FluidFX` 内部引用 `net.minecraft.client.*`，NeoForge 的 `RuntimeDistCleaner` 在专用服务器上拒绝加载 client-only 类（`ClientLevel`），使玩家 tick 抛出 `ReportedException` 并断线：

  ```
  Attempted to load class net/minecraft/client/multiplayer/ClientLevel for invalid dist DEDICATED_SERVER
    at ...InfusionGunItem.spawnPickupProgressParticles(InfusionGunItem.java:600)
    at ...InfusionGunItem.onUseTick(InfusionGunItem.java:261)
  ```

- 修复方式：改为直接构造 `new FluidParticleData(AllParticleTypes.FLUID_PARTICLE.get(), fluid)` —— 与 Create 自身 `FluidFX#getFluidParticle()` 的实现完全一致，**粒子外观、数量与服务端→客户端的数据包均不变**。

### 验证

- 开发环境专用服务器（NeoForge 21.1.250 / Create 6.0.10-280）实测：
  - 修复前：对着水流体源潜行长按，约 1 秒即被踢出；
  - 修复后：水 / 岩浆 / Create 蜂蜜 / Create 巧克力 ×（潜行长按、整格吸取）共 8 种组合全部正常，无异常日志，粒子表现不变。
- 单人游戏、客户端渲染不受影响（该崩溃仅在专用服务器触发）。

### 致谢

- 感谢社区贡献者 **@yansunsky** 提交的修复（PR #4）。

---

## English

### Fixed

- **Disconnection on dedicated servers** — holding the Infusion Gun to pick up a fluid source (sneak-slow or full-block pickup) kicked the player within about a second, with `lost connection: Internal server error` in the server log.
- Root cause: the particle helper called Create's `com.simibubi.create.content.fluids.FluidFX#getFluidParticle`, and `FluidFX` references `net.minecraft.client.*`. NeoForge's `RuntimeDistCleaner` rejects client-only classes on a dedicated server (`ClientLevel`), so the player tick threw a `ReportedException` and the player was kicked:

  ```
  Attempted to load class net/minecraft/client/multiplayer/ClientLevel for invalid dist DEDICATED_SERVER
    at ...InfusionGunItem.spawnPickupProgressParticles(InfusionGunItem.java:600)
    at ...InfusionGunItem.onUseTick(InfusionGunItem.java:261)
  ```

- Fix: construct `new FluidParticleData(AllParticleTypes.FLUID_PARTICLE.get(), fluid)` directly — identical to what `FluidFX#getFluidParticle()` does internally, so the **particle look, count and server-to-client packets are unchanged**.

### Verified

- Dev dedicated server (NeoForge 21.1.250 / Create 6.0.10-280):
  - before: sneak-holding on a water source kicked the player within ~1s;
  - after: water / lava / Create honey / Create chocolate × (sneak-hold, full-block pickup) — 8 combinations, no disconnects, no error log, particles unchanged.
- Single-player and client-side rendering are unaffected (the crash only occurs on a dedicated server).

### Credits

- Thanks to **@yansunsky** for the fix (PR #4).
