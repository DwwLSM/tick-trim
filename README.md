# TickTrim (`ticktrim`)

A lightweight, **universal NeoForge 1.21.1** (`21.1.268+`) server and client tick optimizer focused on trimming wasted per-tick entity AI work, shader shadow-pass overhead, and redundant particle light lookups — with **zero save modifications**, **zero worldgen changes**, and **zero required dependencies**.

Works out of the box on **vanilla NeoForge 1.21.1 worlds** as well as heavy modpacks (with optional Iris and Sable integration gated cleanly via `IMixinConfigPlugin` / soft bridges).

---

## Features (`v0.1.0`)

### 1. Server: Distance-Based Passive Mob Throttling (DAB)
Distant livestock and ambient mobs routinely consume a large share of server MSPT running `aiStep()` (`serverAiStep`, `travel`, `pushEntities`) even when 50–120+ blocks away from every player.

- **Configurable Distance Tiers**:
  - `0–48 m` (default): **1/1 full rate** — near-base animals stay 100% responsive.
  - `48–96 m` (default): **1/2 rate** (`50–100 ms` eventual consistency).
  - `>96 m` or dimensions with no players: **1/3 rate**.
- **Parity-Balanced Entity-ID Staggering**:
  - Vanilla `Mob.serverAiStep()` only executes full `goalSelector.tick()` when `(tickCount + entityId) % 2 == 0`. A naive even-interval stagger `(gameTime + id) % 2 == 0` permanently locks half of all mobs to odd ticks so their goals stall.
  - TickTrim uses a parity-balanced scheduler (`phase == 0 || phase == interval + 1` modulo `2 * interval` for even intervals, `floorMod(gameTime + id, interval) == 0` for odd intervals) that guarantees both uniform per-tick load and exact 50/50 even/odd `tickCount` parity.
- **Real-Time Growth Preservation**:
  - When an `AgeableMob` skips `aiStep()`, TickTrim advances its `age` timer by `±1` toward `0` so baby growth and breeding cooldowns run at exact real-time speed regardless of distance.
- **Strict Safety Exclusions (Never Throttled)**:
  - Players, bosses (`#c:bosses`), hostile/combat mobs by default (optional toggle for distant non-targeting hostiles), villagers by default (optional toggle).
  - Named, tamed (`TamableAnimal` / `AbstractHorse`), leashed, breeding (`isInLove`), riding/ridden (`isVehicle` / `isPassenger`), dead/dying, hurt/panicking (within 100 ticks of damage), burning, freezing, in-lava, or mid-air falling land mobs.
  - Entities tracked by a **Sable** sub-level or residing in a Sable plot grid (soft optional bridge when Sable `2.0.x` is installed).
- **Safe Hook Boundary**: Wraps `LivingEntity.aiStep()` inside `LivingEntity.tick()` via MixinExtras `@WrapWithCondition` so `Entity.baseTick()` (fire, drowning, void, fluids, portals), status effects, equipment tracking, and `Mob.checkDespawn()` still execute every tick.

### 2. Client (Iris-Optional): Shadow-Pass Cosmetic & Entity Culling
Only loaded on the physical client when **Iris** (`1.8.x`) and `ShadowRenderingState` are present. Checks `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` (`~1 ns` static boolean read) so the **main render pass is 100% untouched**.

1. **Sheep Fur Shadow Cull**: Skips `SheepFurLayer.render(...)` during the shadow pass beyond a configurable camera distance (default `4.0 m`; `0.0` always culls in shadows).
2. **Tiny Non-Living Entity Shadow Skip**: Skips shadow-pass rendering of `ItemEntity`, `ItemFrame` (including `GlowItemFrame`), `Arrow`, `SpectralArrow`, and `ExperienceOrb` in `EntityRenderDispatcher.shouldRender(...)`.
3. **Distant Passive-Mob Shadow Cutoff**: Skips shadow-pass rendering for passive animals (`Animal`, `WaterAnimal`, `AmbientCreature`, excluding ridden mounts) beyond a configurable radius (default `32.0 m`; `0.0` disables).

### 3. Client: Particle Light-Color Per-Tick Cache
Caches `Particle.getLightColor(float)` and `TerrainParticle.getLightColor(float)` per `(client gameTime, packed BlockPos)` with zero `BlockPos` allocations (`BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z))`).

- Eliminates redundant intra-tick block-light (and mod sub-level light) queries across multiple rendered frames per tick with zero intra-tick visual loss.
- Applied via MixinExtras `@WrapMethod` at priority `1500` so it composes cleanly with mods that inject into `Particle.getLightColor` or redirect `LevelRenderer.getLightColor` (e.g., Sable `2.0.x`).

---

## Verification Summary (`v0.1.0`)

### Isolated Dedicated Server A/B (JDK `25.0.2`, NeoForge `21.1.268`, 402-animal + active Sable sub-level world, on top of Lithium `0.15.4` + Sable & Butchercraft Optimizer `1.0.0`)
| Metric | Control (no TickTrim) | With TickTrim `0.1.0` | Delta |
|---|---:|---:|---:|
| **1m MSPT Median** | `8.3 ms` | **`7.1 ms`** | **`-14.5%` (`-1.2 ms`)** |
| **1m MSPT P95** | `12.1 ms` | **`10.8 ms`** | **`-10.7%` (`-1.3 ms`)** |
| **10s MSPT P95** | `9.3 ms` | **`8.0 ms`** | **`-14.0%`** |
| **DAB Skip Rate (30 s window)** | — | **`66.3%`** (`181,600` skips / `90,800` runs / `1,362` excluded) | Exact `2:1` tier-2 stagger |
| **Errors / Warnings** | `0` | **`0`** | Clean exit |

### Compatibility & Unit Tests
- **Vanilla NeoForge `21.1.268` Smoke Test**: Verified clean startup with zero optional mods (`irisShadowMixins=false`, `sableBridge=false`), clean TOML generation, and falling-mob exclusion.
- **Modded Stack Smoke Test**: Verified clean startup alongside `Lithium 0.15.4`, `Sable 2.0.7` (+ Rapier), `Create 6.0.10`, `Create Aeronautics 1.3.3`, `Butchercraft 2.6.5`, and `Sable & Butchercraft Optimizer 1.0.0` with zero Mixin conflicts.
- **Client Mixin Audit**: Verified target descriptors and zero conflicts against `Sodium 0.8.15`, `Iris 1.8.14-beta.1`, `ImmediatelyFast 1.6.15`, `EntityCulling 1.12.3`, and `Sable 2.0.7`.
- **Unit Tests**: `8/8` JUnit 5 tests passing (DAB distance tiering, even/odd parity balance & uniform tick distribution, shadow cutoff boundaries, particle light cache hit/invalidation).

*Full-pack in-game A/B Spark captures (server + client FPS/shadow pass) will be added to this README once recorded on the target client GPU.*

---

## Installation

1. Install **NeoForge `21.1.0+`** (built and tested against `21.1.268`) for **Minecraft `1.21.1`** (Java 21+).
2. Drop `ticktrim-1.21.1-0.1.0.jar` into your `mods/` folder.
   - Safe on **dedicated servers** (client mixins and client configs are never loaded on `DEDICATED_SERVER`).
   - Safe on **singleplayer / clients** (works with or without Iris / shaders).
   - Safe to add or remove from existing worlds at any time (zero custom NBT, chunks, or `level.dat` changes).

---

## Configuration

### Server / Common (`config/ticktrim-common.toml`)
```toml
[dab]
enable_dab = true
dab_tier1_distance = 48.0          # 0..tier1 runs at full 1/1 rate
dab_tier1_interval = 2             # tier1..tier2 runs 1 of every 2 ticks (parity-balanced)
dab_tier2_distance = 96.0          # >tier2 (or empty dim) runs at tier2_interval
dab_tier2_interval = 3             # >tier2 runs 1 of every 3 ticks
dab_throttle_distant_hostiles = false
dab_throttle_distant_villagers = false
dab_exclude_sable_sublevels = true

[diagnostics]
debug_log = false
```

### Client (`config/ticktrim-client.toml`)
```toml
[iris_shadow_culling]
enable_iris_shadow_culling = true
cull_sheep_fur_in_shadows = true
sheep_fur_shadow_cull_distance = 4.0      # 0.0 = always cull in shadow pass
cull_tiny_entities_in_shadows = true      # ItemEntity, ItemFrame, Arrow, SpectralArrow, ExperienceOrb
passive_mob_shadow_cutoff_distance = 32.0 # 0.0 = disable passive-mob shadow cutoff

[particle_light_cache]
enable_particle_light_cache = true
```

---

## Commands

- `/ticktrim status` *(OP level 2)* — Displays active DAB config, Sable bridge status, live DAB skip/run/excluded counters, and (on integrated servers) local client shadow-cull and particle light-cache stats.
- `/ticktrim reset` *(OP level 2)* — Resets diagnostic counters.
- `/ticktrim-client status` / `/ticktrim-client reset` *(client-only)* — Inspect or reset local client shadow-cull and particle-cache counters even when connected to a remote dedicated server.

---

## Building from Source

Requires **JDK 21**:

```bash
./gradlew build
```

Output JAR: `build/libs/ticktrim-1.21.1-0.1.0.jar`

---

## Roadmap
- **`v0.2.0` (Planned / Experimental)**: Async snapshot-based entity separation (`LivingEntity.pushEntities`) behind a default-off config gate, subject to full soak testing and net MSPT ROI verification (`≥ 1.0 ms` over `v0.1.0`).

---

## License

Licensed under the **DwwLSM Non-Commercial License (`DwwLSM-NC` v1.0)** — see [LICENSE](LICENSE) for full terms.
- Personal, educational, research, and free non-commercial modpack use is permitted.
- Third-party commercial use is prohibited without prior written permission.
- AI/ML model training is permitted **except** by Anthropic, PBC or for Anthropic Claude models/systems.
