# TickTrim (`ticktrim`)

A lightweight, **universal NeoForge 1.21.1** (`21.1.268+`) server and client tick optimizer focused on trimming wasted per-tick entity AI work, synchronous entity-separation queries, shader shadow-pass overhead, and redundant particle light lookups — with **zero save modifications**, **zero worldgen changes**, and **zero required dependencies**.

Works out of the box on **vanilla NeoForge 1.21.1 worlds** as well as heavy modpacks (with optional Iris and Sable integration gated cleanly via `IMixinConfigPlugin` / soft bridges).

---

## Features (`v0.2.1`)

### 1. Server: Distance-Based Passive Mob Throttling (DAB)
Distant livestock and ambient mobs routinely consume a large share of server MSPT running `aiStep()` (`serverAiStep`, `travel`, `pushEntities`) even when 50–120+ blocks away from every player.

- **Configurable Distance Tiers**:
  - `0–48 m` (default): **1/1 full rate** — near-base animals stay 100% responsive.
  - `48–96 m` (default): **1/2 rate** (`50–100 ms` eventual consistency).
  - `>96 m` or dimensions with no players: **1/3 rate**.
- **Parity-Balanced Entity-ID Staggering**:
  - Vanilla `Mob.serverAiStep()` only executes full `goalSelector.tick()` when `(tickCount + entityId) % 2 == 0`. TickTrim uses a parity-balanced scheduler (`phase == 0 || phase == interval + 1` modulo `2 * interval` for even intervals, `floorMod(gameTime + id, interval) == 0` for odd intervals) that guarantees uniform per-tick load and exact 50/50 even/odd `tickCount` parity.
- **Real-Time Growth Preservation**:
  - When an `AgeableMob` skips `aiStep()`, TickTrim advances its `age` timer by `±1` toward `0` so baby growth and breeding cooldowns run at exact real-time speed regardless of distance.
- **Strict Safety Exclusions (Never Throttled)**:
  - Players, bosses (`#c:bosses`), hostile/combat mobs by default (optional toggle for distant non-targeting hostiles), villagers by default (optional toggle).
  - Named, tamed (`TamableAnimal` / `AbstractHorse`), leashed, breeding (`isInLove`), riding/ridden (`isVehicle` / `isPassenger`), dead/dying, hurt/panicking (within 100 ticks of damage), burning, freezing, in-lava, or mid-air falling land mobs.
  - Entities tracked by a **Sable** sub-level or residing in a Sable plot grid (soft optional bridge when Sable `2.0.x` is installed).
- **Safe Hook Boundary**: Wraps `LivingEntity.aiStep()` inside `LivingEntity.tick()` via MixinExtras `@WrapWithCondition` so `Entity.baseTick()` (fire, drowning, void, fluids, portals), status effects, equipment tracking, and `Mob.checkDespawn()` still execute every tick.

### 2. Server: Lock-Free Async Snapshot Entity Separation (`LivingEntity.pushEntities`)
**Enabled by default in `v0.2.1`** (`enable_async_entity_separation = true` in `config/ticktrim-common.toml`; can be disabled at any time as a hot-reloadable escape hatch). Replaces synchronous `LivingEntity.pushEntities()` entity-section scans on clustered mobs with a **lock-free, 1-tick-delayed "Snapshot → Async Uniform Grid Compute → Next-Tick Main-Thread Apply"** pipeline.

- **Zero Cost Escape Hatch**: Setting `enable_async_entity_separation = false` hot-reloads immediately, clears cached dimension state, and falls back to vanilla `LivingEntity.pushEntities()` with only a single volatile boolean check.
- **Strict Thread Isolation**:
  - At `LevelTickEvent.Post`, the main server thread copies lightweight primitive arrays (`entityId`, `x/y/z`, AABB bounds, flags) from `entityTickList` into a reusable double-buffered snapshot (`0` per-tick steady-state heap allocations).
  - A single daemon worker thread (`TickTrim-Separation-Worker`) bins entities into a zero-allocation `2×2×2` Uniform Grid, computes exact vanilla `Entity.push` separation deltas `(dvx, dvz)` and non-passenger cramming counts, and builds an open-addressed `entityId -> index` lookup table off-thread. **The worker thread never touches `Level`, `Entity`, `ChunkMap`, or NeoForge `EventBus`.**
  - On the next tick (`LevelTickEvent.Pre`), the completed result is promoted without ever blocking the main server thread; if a worker tick is still in flight, entities fall back seamlessly to vanilla `pushEntities()`.
- **100% Gameplay & Mod Compatibility**:
  - Automatically detects via `ClassValue` whether an entity class overrides `pushEntities()`, `doPush(Entity)`, or `push(Entity)` (excluding `Warden`, `IronGolem`, `Parrot`, `ArmorStand`, `Bat`, and modded custom-touch entities).
  - Excludes players, vehicles/passengers, sleeping mobs, custom scoreboard teams, huge hitboxes (`>4 m`), and Sable sub-level entities from async management — while still including them as read-only snapshot obstacles so any mob touching a player/boat/Sable entity falls back to vanilla `pushEntities()` for that tick.
  - Preserves exact vanilla `maxEntityCramming` damage and composes cleanly with Lithium `0.15.4`'s `unpushable_cramming` mixin.

### 3. Client (Iris-Optional): Shadow-Pass Cosmetic & Entity Culling
Only loaded on the physical client when **Iris** (`1.8.x`) and `ShadowRenderingState` are present. Checks `ShadowRenderingState.areShadowsCurrentlyBeingRendered()` (`~1 ns` static boolean read) so the **main render pass is 100% untouched**.

1. **Sheep Fur Shadow Cull**: Skips `SheepFurLayer.render(...)` during the shadow pass beyond a configurable camera distance (default `4.0 m`; `0.0` always culls in shadows).
2. **Tiny Non-Living Entity Shadow Skip**: Skips shadow-pass rendering of `ItemEntity`, `ItemFrame` (including `GlowItemFrame`), `Arrow`, `SpectralArrow`, and `ExperienceOrb` in `EntityRenderDispatcher.shouldRender(...)`.
3. **Distant Passive-Mob Shadow Cutoff**: Skips shadow-pass rendering for passive animals (`Animal`, `WaterAnimal`, `AmbientCreature`, excluding ridden mounts) beyond a configurable radius (default `32.0 m`; `0.0` disables).

### 4. Client: Two-Level Multi-Tick Particle Light-Color Cache
Caches `Particle.getLightColor(float)` and `TerrainParticle.getLightColor(float)` using a configurable multi-tick TTL (`particle_light_cache_ttl_ticks = 4`, i.e., `200 ms`, range `1–20`) with zero `BlockPos` allocations (`BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z))`):

- **L1 Per-Particle Cache**: Checks each particle's cached `(creationTick, packedPos)` in ~1 ns. Moving across a block boundary invalidates immediately with zero stale brightness.
- **L2 Shared Bounded Block-Position Cache**: A fixed-size zero-allocation direct-mapped primitive table on the render thread (`2048` base particle slots + `512` `TerrainParticle` `(packedPos, sourcePos)` slots) shares recent block-light lookups across co-located and newly spawned particles (including vanilla and modded subclasses that call `super.getLightColor(partialTick)`).
- **Safe Invalidation & TTL Non-Extension**: Automatically invalidates in O(1) on dimension/level switches, backwards `gameTime` jumps, level unload, client logout, and config reload without retaining `ClientLevel` references. Promoting an L2 hit into L1 preserves the original creation tick so cached light never outlives `particle_light_cache_ttl_ticks`.
- **Clean Mod Composition**: Applied via MixinExtras `@WrapMethod` at priority `1500` so it wraps both vanilla and mod hooks (such as Sable `2.0.x` sub-level particle lighting) cleanly.

---

## Verified Benchmark Results

### Heavy Modpack 3-Way A/B (`~170` mods, MC `1.21.1` / NeoForge `21.1.268`, alongside Lithium, Sable, Create/Aeronautics, Iris + Photon shaders, and Sable & Butchercraft Optimizer)

| Metric | Control (No TickTrim) | TickTrim DAB Only | TickTrim DAB + Async Separation | Net Delta vs. Control |
|---|---:|---:|---:|---:|
| **Server MSPT (1m mean)** | `36.44 ms` | `34.27 ms` (`-2.17 ms`) | **`31.27 ms`** (`-3.00 ms` vs. DAB) | **`-5.17 ms` (`-14.18%`)** |
| **Server MSPT (1m P95)** | `54.76 ms` | `52.19 ms` (`-2.57 ms`) | **`48.20 ms`** (`-3.98 ms` vs. DAB) | **`-6.55 ms` (`-11.97%`)** |
| **`LivingEntity.pushEntities` share** | `5.48%` | — | **`0.245%`** | **`-95.5%`** |
| **Client HUD Median FPS** | `24.0 FPS` | **`32.5 FPS`** | **`32.5 FPS`** | **`+8.5 FPS` (`+35.4%`)** |
| **Client 1% Low FPS** | `12.0 FPS` | **`17.5 FPS`** | **`17.5 FPS`** | **`+5.5 FPS` (`+45.8%`)** |
| **Iris `ShadowRenderer.renderEntities`** | `16.6–17.3%` | **`2.48–2.96%`** | **`2.48–2.96%`** | **`~-83%` shadow entity CPU** |
| **Shadow-pass `SheepFurLayer`** | `4.7–5.3%` | **`0.00%`** | **`0.00%`** | **`-100%`** |

- **Async Separation Reliability**: `0` missed ticks (`notReady = 0`) across `5,572` consecutive snapshots, `0.155–0.240%` safe vanilla fallbacks, `0.81%` max TickTrim server self-time, and `0` concurrency or Sable/Rapier errors.

### Controlled Dedicated-Server A/B (402-animal + active Sable sub-level benchmark world, on top of Lithium `0.15.4` + Sable & Butchercraft Optimizer `1.0.0`)

| Scenario | 1m MSPT Median | 1m MSPT P95 | 10s MSPT Median / P95 | Async Worker / Missed | Errors |
|---|---:|---:|---:|---:|---:|
| **Near-Base Control** (`DAB=off`, `AsyncSep=off`) | `14.8 ms` | `19.5 ms` | `14.7 / 19.7 ms` | — | `0` |
| **Near-Base + Async Sep** (`DAB=off`, `AsyncSep=on`) | **`11.8 ms` (`-3.0 ms` / `-20.3%`)** | `20.0 ms` | **`11.5 / 19.6 ms` (`-3.2 ms`)** | `248.6 µs` / `0` | `0` |
| **DAB Only** (`DAB=on`, `AsyncSep=off`) | `7.7 ms` | `13.5 ms` | `7.6 / 13.0 ms` | `0.0 µs` (off) | `0` |
| **DAB + Async Sep** (`DAB=on`, `AsyncSep=on`) | **`6.4 ms` (`-56.8%` total)** | **`10.0 ms` (`-48.7%`)** | **`6.3 / 7.3 ms`** | `225.1 µs` / `0` | `0` |

- **Automated Verification (`v0.2.1`)**: `21/21` JUnit 5 tests passing (DAB tiering & parity balance, shadow cutoff boundaries, multi-tick particle light TTL + shared L2 cache & invalidation, exact `1e-12` brute-force vanilla push parity, `ClassValue` override detection, 300-tick async stress test, and NightConfig TOML round-trip validation with `0` `ConfigTracker` correction warnings on fresh boot and restart).

---

## Installation

1. Install **NeoForge `21.1.0+`** (built and tested against `21.1.268`) for **Minecraft `1.21.1`** (Java 21+).
2. Drop `ticktrim-1.21.1-0.2.1.jar` into your `mods/` folder.
   - Safe on **dedicated servers** (client mixins and client configs are never loaded on `DEDICATED_SERVER`).
   - Safe on **singleplayer / clients** (works with or without Iris / shaders).
   - Safe to add or remove from existing worlds at any time (zero custom NBT, chunks, or `level.dat` changes).
3. All optimizations (including Async Entity Separation) are enabled out of the box in `v0.2.1` and can be toggled individually in `config/ticktrim-common.toml` and `config/ticktrim-client.toml` with live hot-reload support.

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

[async_separation]
enable_async_entity_separation = true  # Default-on in v0.2.1; set false to fall back to vanilla pushEntities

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
particle_light_cache_ttl_ticks = 4        # 1..20 ticks (4 ticks = 200 ms); moving across blocks refreshes immediately
```

---

## Commands

- `/ticktrim status` *(OP level 2)* — Displays active DAB config, Sable bridge status, live DAB counters, Async Separation stats (`applied`, `fallback`, `notReady`, `avgSnap`, `avgWorker`), and (on integrated servers) local client shadow-cull and L1/L2 particle light-cache stats.
- `/ticktrim reset` *(OP level 2)* — Resets diagnostic counters.
- `/ticktrim-client status` / `/ticktrim-client reset` *(client-only)* — Inspect or reset local client shadow-cull and L1/L2 particle-cache counters even when connected to a remote dedicated server.

---

## Building from Source

Requires **JDK 21**:

```bash
./gradlew build
```

Output JAR: `build/libs/ticktrim-1.21.1-0.2.1.jar`

---

## License

Licensed under the **DwwLSM Non-Commercial License (`DwwLSM-NC` v1.0)** — see [LICENSE](LICENSE) for full terms.
- Personal, educational, research, and free non-commercial modpack use is permitted.
- Third-party commercial use is prohibited without prior written permission.
- AI/ML model training is permitted **except** by Anthropic, PBC or for Anthropic Claude models/systems.
