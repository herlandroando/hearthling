# Hearthling (`mcxray-blocks`) — Project Guide

## Project Identity & Toolchain
- **Mod**: Hearthling (`mod_id = hearthling`, group `com.greenmine.hearthling`, version `1.0.0`).
- **Platform**: Minecraft **1.21.1**, **NeoForge `21.1.268`**, `net.neoforged.moddev` (`2.0.150`), **Java 21**.
- **Workspace**: `d:\Ando\Project\mcxray-blocks` (not a Git repo; avoid `git grep`).
- **Legacy Naming Guardrail**: Some internal UI/verifier classes and scripts still carry the older `Astral*` / `astralreveal` name. Always use `hearthling` (`HearthlingMod.MOD_ID`) for all new registry IDs, resource locations, assets, data recipes/tags, and config keys.
  - **Known script gotcha**: `scripts/generate_earthling_textures.py` currently targets `src/main/resources/assets/astralreveal/textures/entity`; actual mod textures live in `src/main/resources/assets/hearthling/textures/entity/`.

## Architecture Map (`src/main/java/com/greenmine/hearthling/`)
- `HearthlingMod.java` — Main `@Mod("hearthling")` entrypoint; registers DeferredRegisters, common config (`hearthling-common.toml`), network payloads, attributes, creative tabs, event handlers, and guards client init behind `FMLEnvironment.dist == Dist.CLIENT`.
- `registry/` — `ModBlocks`, `ModBlockEntities`, `ModItems`, `ModEntities`, `ModMenus`, `ModSounds`, `ModCreativeTabs`.
- `block/` & `block/entity/` — `HearthlingTotemBlock`, `BrightTorchBlock`, `EarthenPillarBlock` and their block entities.
- `item/` — `RuneStoneItem`, `MobCaptureOrbItem`.
- `entity/` — `EarthlingEntity`, `EarthlingInventory`, `EarthlingMood`, `EarthlingVoiceController`, `EarthlingDietHelper`, `EarthlingAllianceHandler` / `Helper`, `EarthlingSavedData`.
- `earthling/`
  - `task/` — Autonomous work goals & pure planners (`MiningTaskPlanner`, `MiningPathfinder`, `BuildingTaskPlanner`, `BuildingPresets`, `StairTaskPlanner`, `WayTaskPlanner`, `WorkAreaAccessPlanner`, `MultiWorkScheduler`, `GuardGoal`, `GuardCombatLogic`, `EarthlingDropSnatchGoal`, `TaskSettings`, `HarvestFilterMatcher`).
  - `sim/` — Base simulation controllers & mod-compat helpers (`BaseSimGoal`, `SimChoreScheduler`, `FarmingController`, `CookingController`, `ForestryController`, `LivestockController`, `MobCaptureController`, `StorageController`, `StoragePlanner`, `SeedCompatHelper`, `ModdedCookCompatHelper`).
  - `mobility/` — `EarthlingGroundNavigation`, `GateTraversalController`, `GolemLiftController` / `Planner` / `Mode`.
- `settlement/` — `PlayerSettlement`, `SettlementSavedData`, `EarthlingRecord`, `WorkArea`, `WorkAreaChestResolver`, `BrightAuraService`, `MobileBrightAuraHandler`, `TotemRitualService`, `MapSliceSampler`, `InfusionTrack`, `HpUpgradeTier`, `ChestGroup`, `FarmCropFilter`, `CookItemFilter`.
- `inventory/` — `EarthlingMenu`, `LinkedChestMenu`, `RemoteStorageMenu`, `TrashBinMenuHelper`.
- `network/` — NeoForge `CustomPacketPayload` C2S/S2C packets registered in `HearthlingNetwork` (`PROTOCOL_VERSION = "3"`).
- `config/` — `EarthlingServerConfig` (`ModConfigSpec`, `hearthling-common.toml`).
- `client/` — Client-only init (`ClientInit`), keybinds, packet handlers, `ClientSettlementCache`, `EarthlingPingManager`, GUI screens (`client/gui/`), Dark-Astral UI primitives (`client/gui/ui/`), entity/world renderers (`client/render/`), and automated verification harnesses (`*Verifier.java`).

## Coding & Design Invariants
1. **Strict Client/Server Separation**: Never reference `net.minecraft.client.*` or `com.greenmine.hearthling.client.*` from common/server packages. Wire all client hooks inside `ClientInit.init(modBus)`.
2. **Dark-Astral UI System**: Build all custom screens and HUD overlays using the shared tokens and widgets in `client/gui/ui/` (`AstralTheme`, `AstralDraw`, `AstralCustomButton`, `AstralEditBox`) for visual consistency.
3. **Pure-Logic Unit Testability**: Keep planners, schedulers, filters, NBT serializers, and settlement logic decoupled from live `ServerLevel` instances where possible so they can be verified fast with JUnit 5 (`src/test/java`).
4. **Networking Discipline**: Register every new payload in `HearthlingNetwork.register` with matching `TYPE`, `STREAM_CODEC`, and handler. Update `PROTOCOL_VERSION` if making breaking wire-format changes.
5. **Client Logout Cleanup**: Clear any new client-side static caches in `ClientInit.onLoggingOut`.
6. **Server-Tick Performance Invariants**:
   - **Use chunk-level scans, never 3D block triple loops**: Use `ChunkBlockEntityScanner.forEachInBox(...)` (`LevelChunk.getBlockEntities()`) to find chests/furnaces/campfires/stations, and `LevelChunkSection.hasOnlyAir()` / `maybeHas(...)` + distance-first pruning for block scans.
   - **Snapshot & cache chest/recipe lookups**: Never call `EarthlingInventory.hasMatching`/`extractOne` inside per-entity, per-station, or per-recipe loops (snapshot once with `inv.collectAvailableItemPool(...)`), cache `RecipeManager` keyword/ingredient queries per manager instance & recipe count, and always pass `scanChestInWorkAreaCached` (not uncached `scanChestInWorkArea`) into `WorkAreaChestResolver`.
   - **Throttle empty/idle goal checks**: Gate missing-resource checks (`tryConsumeFood`, `GuardGoal` torch-fuel checks) and idle/stalled AI scans (`BaseSimGoal`, `EarthlingWorkGoal`) with cooldowns or exponential backoff (`>= 20` ticks).
   - **Avoid all-dimension entity scans**: Look up active owned Earthlings by UUID via `EarthlingSavedData` + `SettlementSavedData` (`level.getEntity(uuid)`), not `level.getEntities(ModEntities.EARTHLING.get(), ...)`.
7. **Earthling AI & Repositioning Invariants**:
   - **Centralize auto-eat on the entity**: Keep mood (`< 35%`) and low-HP (`< 45%`) auto-eating in `EarthlingEntity.tickAutoEat(ServerLevel)` (called from `aiStep()` with a 20-tick miss cooldown), never inside individual goals (`EarthlingWorkGoal`, `BaseSimGoal`, `GuardGoal`), so Idle, Guard, Scared, and Paused Earthlings always eat.
   - **Reset AI state & check standability on teleport**: Any action that teleports or repositions an Earthling (e.g. `callToPlayer`) must pick a standable open block near the target, stop `getNavigation()`, release `liftController`, and call `workGoal.invalidatePlan()`.
   - **Filter blacklisted positions in spiral/batch planners**: When consuming `WorkAreaAccessPlanner.planGateSpiralBatch(...)` in `EarthlingWorkGoal.buildMineGatePlanBatch`, filter out `blacklistedPositions` so stalled spiral steps cannot trigger an infinite re-plan loop.

## Build & Verification Commands (Windows PowerShell)
- **JDK prerequisite**: If the shell's default `JAVA_HOME` is invalid (e.g. `C:\java`), set Java 21 first:
  ```powershell
  $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot'
  ```
- **Run unit tests** (JUnit 5 + NeoForge ModDev `unitTest`):
  ```powershell
  .\gradlew.bat test
  ```
- **Compile & package mod jar**:
  ```powershell
  .\gradlew.bat build
  ```
- **Launch dev client**:
  ```powershell
  .\gradlew.bat runClient
  ```
- For automated in-game visual/simulation/live verification harnesses (`-PvisualVerify`, `-PsimVerify`, `-PqolVerify`, `-PliveVerify`), use the `hearthling-live-verify` skill.
