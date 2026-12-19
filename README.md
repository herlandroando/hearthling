# Hearthling

> *"Long before silent ruins sank beneath moss and root, the Earthlings tended ancient hearths alongside forgotten builders. When the first Hollow Eclipse swallowed their skies, those builders vanished into ash—leaving only dormant earthen golems trembling in the dark."*

A story-driven settlement companion and progression mod for **Minecraft 1.21.1** (**NeoForge 21.1.268**, **Java 21**). Rekindle a forgotten **Hearthling Totem**, name loyal moss-and-stone **Earthlings**, build a thriving village of ten specialized workstations beneath your **Bright Aura**, hold the lantern line against **Umbral Raids**, and uncover the 7-chapter **Hearthling Chronicle**—culminating high above the clouds against **The Void Weaver** to awaken the **Inner Hearth**.

- **Mod ID**: `hearthling` (`com.greenmine.hearthling`)
- **Version**: `1.0.0`
- **License**: MIT
- **Quick Jump**: [Act I: Rekindle the Hearth](#act-i--rekindle-the-hearth) · [Act II: A Living Settlement](#act-ii--a-living-settlement) · [Act III: Hold the Lantern Line](#act-iii--hold-the-lantern-line) · [Act IV: The Hollow Eclipse](#act-iv--the-hollow-eclipse) · [Bestiary & Bosses](#umbral-bestiary--boss-encounters) · [Field Guide](#field-guide-blocks-items-entities--keybindings) · [Config](#configuration) · [Dev & Verify](#development--verification)

---

## Prologue — Before the First Eclipse

The night in Hearthling is not merely dark—it remembers.

Beneath the roots and stone of the Overworld sleep small, curious golems shaped from moss, clay, and amethyst spark. When the first **Hollow Eclipse** consumed their builders' world, those left behind either slumbered beside cold hearths or shattered in the dark and wandered away as hollow echoes of what they once were.

The moment you light a **Hearthling Totem** and speak an Earthling's name into the glow, that ancient promise stirs again. They call you **Master**. They harvest your wheat, temper iron at the anvil, fish from your dock, descend into deep mines behind a rope pulley, and hum happily when you return—yet your flame also draws old eyes from beyond the lantern line.

```mermaid
flowchart LR
    A["Prologue: The First Eclipse"] --> B["Act I: Rekindle the Hearth"]
    B --> C["Act II: A Living Settlement"]
    C --> D["Act III: Hold the Lantern Line"]
    D --> E["Act IV: The Hollow Eclipse"]
    E --> F["Epilogue: Inner Hearth"]
```

---

## Act I — Rekindle the Hearth

Every settlement begins with a single spark—and a choice.

1. **Place the Hearthling Totem** (`hearthling:hearthling_totem`) — One Totem per player anchors your home in a **64-block Bright Aura** radius. Break and relocate it at any time; active Earthlings are safely stored inside and ready to redeploy.
2. **Carry a Rune Stone** (`hearthling:rune_stone`) — Required to activate the Totem and open your remote Fog-of-War Command Map (`Right-click` or press **`G`**).
3. **Heed the Awakening Warning** — Bringing your first Earthling to life breaks the silence. The Totem warns you before summoning: while Earthlings walk your settlement, **Umbral Raids** will begin to stir after sundown.
4. **Name & Summon Your First Companion** — Offer `1` Sapling/Greenery, `2` Copper Ingots, `2` Iron Ingots, and `1` Amethyst Shard at the Totem. Every Earthling receives a name—and if one ever falls in battle, `1` Amethyst Shard brings them home with their name and upgrades intact.
5. **Expand Your Light** — Place **Bright Torches** (`hearthling:bright_torch`) to push your **Bright Aura** outward, or carry a fueled Bright Torch in your offhand (or an Earthling's pack) for a **Mobile Bright Aura** (`14 XZ / ±12 Y`) when descending into caves or storming the sky.

### Permanent Crystal Infusion
Offer Amethyst Shards and catalysts at your Totem to strengthen each Earthling forever—persisting through defeat and respawn. Standard mastery reaches **Tier `4`**; awakening your Totem with a **Hearth Core** unlocks **Tier `5`**:

| Track | Role | Base → Tier 4 | Tier 5 (*Awakened*) |
| :--- | :--- | :--- | :--- |
| **Vitality** | Max Health | `30` → `80` HP | `100` HP (*Heart of Hearth*) |
| **Haste** | Work & Move Speed | `1.00×` → `1.75×` work | `2.00×` work (*Sunlit Tempo*) |
| **Aegis** | Armor & Knockback Resistance | `0` → `16` Armor (`65%` KB res) | `20` Armor, `80%` KB res (*Ancient Bastion*) |

---

## Act II — A Living Settlement

Earthlings are more than silent workers—they carry **Mood**, **Diet**, expressive **voice lines** (*"Master! Yay, you're back!"*, *"Ooh, shiny!"*, *"Right behind you!"*), fence/gate traversal, automatic drop snatching, and **Golem Lift** mobility (Moss & Vine Grappling Tendrils, Earthen Stepping Pillars, and Copper-Spring Bounces).

### Ten Placeable Workstations & Jobs
Each of Hearthling's **10 non-mining Work Areas** is anchored by its own placeable Workstation block configured in-world with 3D area selection—place them anywhere you like to give your settlement real shape and craft:

| Workstation Block | Work Area / Job | Story & Purpose |
| :--- | :--- | :--- |
| **Inventory Shelf** (`hearthling:inventory_shelf`) | `Storage` | Sorts, hauls, and tidies linked chests across your settlement |
| **Farmer Tool Block** (`hearthling:farmer_tool_block`) | `Farm` | Tills, plants, and harvests crops with `Harvest Filter` rules |
| **Earthling Anvil** (`hearthling:earthling_anvil`) | `Blacksmith` | Runs autonomous `Blacksmithing` station crafting & smelting chores |
| **Barn Trough** (`hearthling:barn_trough`) | `Barn` | Feeds, breeds, and harvests `Livestock` (pairs with `Mob Capture Orb`) |
| **Kitchen Hearth** (`hearthling:kitchen_hearth`) | `Cook` | Cooks warm meals and stocks food for your settlement's diet rules |
| **Lumberjack Stump** (`hearthling:lumberjack_stump`) | `Forestry` | Fells trees, replants saplings, and keeps timber flowing |
| **Angler Dock Post** (`hearthling:angler_dock_post`) | `Fishing` | Casts lines from waterside docks and brings home the catch |
| **Guard Watch Post** (`hearthling:guard_watch_post`) | `Guard` | Patrols the lantern line, alerts on foes, slows torch decay, and shields allies |
| **Mystic Altar** (`hearthling:mystic_altar`) | `Shrine` | Grounds a **Mystic** wielding a Copper/Bronze-fueled `Mystic Staff` for AoE blessings & support beams |
| **Builder's Drafting Table** (`hearthling:builder_drafting_table`) | `Building` | Raises `Small Shelter`, `Mining Outpost`, `Watchtower`, `Wall`, `Platform`, and `Custom Room` blueprints |

### Beneath the Earth & Across the Map
- **Mine Shaft Gates & Rope Pulleys** (`hearthling:mine_shaft_gate`, `hearthling:mine_shaft_rope`): Place a Mine Shaft Gate inside Bright Aura to assign miners, carve staircases or vertical rope-pulley shafts, and confirm mining `Y` depth before unleashing `Ore Hunt`, `Target Vein`, or `Quarry Box` excavation.
- **Additional Autonomous Modes**: `Make a Way` (`Corridor`, `Point-to-Point`), `Make a Stair` (`Up` / `Down`), `Capture Mobs` (using `Mob Capture Orb`), and combined `Base Sim` chore scheduling (Earthlings even rest near lit campfires to recover Mood).
- **Rune Stone Command Map & Remote Chests**: Press **`G`** (or right-click your Rune Stone) to inspect the Fog-of-War map, read your **7-chapter Hearthling Chronicle**, and jump to distant work areas. `Shift + Right-click` any chest with a Rune Stone to link it to Work Areas and Chest Groups, and access linked storage remotely from the Totem with a 1-slot undoable **Trash Bin**.
- **Built-in QoL Protections**: Configurable `Tool Saver` (`Valuable`, `Enchanted Only`, `Off`), `Diet Mode` (`Cooked & Ready-to-Eat Only`, `Prefer Cooked`, `Any Food`), `Harvest Filter` matching, and friendly-fire safeguards for allied summons.

---

## Act III — Hold the Lantern Line

Comfort comes with a watch. The warmth of your settlement reaches far into the dark, and the night pushes back.

- **Bright Torches & Shadow Surges**: Every placed **Bright Torch** burns with a `40` HP fuel pool (refuel with Coal or Charcoal). Placed torches taunt nearby hostiles and warn you if attacked. A **Guard Earthling** nearby cuts decay by **`75%`**; an unguarded torch that burns out to `0` HP triggers a localized **Shadow Surge**, rattling nearby Earthlings' Mood and drawing Umbral attackers out of the mist.
- **Progressive Night-Only Umbral Raids**: Once your Totem is activated and at least one Earthling walks the world, night (`13000–22999`) brings tiered **Umbral Raids** spawning just beyond your Bright Aura. Victory escalates raid level (`Lv. 1–10` by default), paced by your **Hearthling Chronicle** milestones:
  - **Before Ch. II/III**: Capped at **Lv. `1–3`**
  - **After Ch. II (*Ashes of Light*) or Ch. III (*Fallen Sisters*)**: Unlocks **Lv. `4–5`**
  - **After Ch. IV (*The Eclipse Veil*)**: Unlocks **Lv. `6–7`**
  - **After Ch. V (*The Sky Torn Open*) or Awakening**: Unlocks **Lv. `8–10`**
  - Winning restores peace until the next dusk; dawn sends surviving raiders fleeing; losing every Earthling drops threat level until you rebuild.
- **Umbral Wall Siege**: Walls alone will not hold back the dark forever—blocked ground enemies can erect temporary **Umbral Siege Stairs** (`hearthling:umbral_siege_stair`) to climb defenses or chip their way through walls while sending HUD siege alerts.
- **Umbral Incense** (`hearthling:umbral_incense`): Want to test your defenses on your own terms? Hold right-click for `1.5s` to pull down night and summon an immediate Umbral Raid (does not stack with an active raid, and restores the prior hour once the fight concludes).

---

## Act IV — The Hollow Eclipse

Follow the echoes of the fallen hearths, record each discovery in the **Hearthling Chronicle**, and end the ancient curse that haunts your companions.

```mermaid
flowchart TD
    S1["1. Place Totem & Summon an Earthling — Ch. I"] --> S2["2. Survive Shadow Surges & Umbral Wisps — Ch. II"]
    S2 --> S3["3. Defeat Hollow Husks & Hollow Mystics — Ch. III"]
    S3 --> S4["4. Slay Eclipse Wardens & Gather 4 Eclipse Sigils — Ch. IV"]
    S4 --> S5["5. Craft & Activate Void Crack Catalyst (128+ from Totem, 64+ from Outposts, 80+ Sky Headroom) — Ch. V"]
    S5 --> S6["6. Climb the Void Palace & Defeat The Void Weaver — Ch. VI"]
    S6 --> S7["7. Offer Hearth Core at Your Totem: Inner Hearth Awakened — Ch. VII"]
```

<details>
<summary><strong>Spoiler: 7-Chapter Hearthling Chronicle Summary</strong></summary>

| Chapter | Title | Unlock Condition | Story Summary |
| :--- | :--- | :--- | :--- |
| **I** | *The Awakened Promise* | Place a Hearthling Totem or summon your first Earthling | Rekindling the Totem stirs dormant moss-and-stone golems left behind when the first Hollow Eclipse claimed their ancient builders. |
| **II** | *Ashes of Light* | Witness a Shadow Surge from an extinguished Bright Torch or defeat an Umbral Wisp | Beyond Bright Aura, dying lanterns draw **Umbral Wisps** that feed on flame and hurl themselves in blinding **Umbral Rush** dashes. |
| **III** | *Fallen Sisters* | Defeat a Hollow Husk or Hollow Mystic | Earthlings who lost their amethyst spark wander the deep strata as **Hollow Husks**—climbing Earthen Pillars, snapping Shadow-Vine Ropes, drawing bows or blades—led by **Hollow Mystics** bearing crackling **Mystic Staffs**. |
| **IV** | *The Eclipse Veil* | Defeat an Eclipse Warden or claim an Eclipse Sigil | Towering **Eclipse Wardens** fracture stone into **Cracked Rift Stone** and guard **Eclipse Sigils**; four Sigils bound with Amethyst and Crying Obsidian forge a **Void Crack Catalyst**. |
| **V** | *The Sky Torn Open* | Open a Void Crack far from home under open skies | Splitting the sky raises a deepslate stairway to an obsidian-and-amethyst sanctuary; carry a **Mobile Bright Torch** so Guards and Mystics can climb beside you. |
| **VI** | *Heart of the Weaver* | Defeat The Void Weaver inside the Void Palace | Severing **Void Weave** snares with a sword and shattering orbiting **Void Seals** collapses every **Void Crack Portal**—breaking the loom yields a warm **Hearth Core** as the Palace dissolves into starlight. |
| **VII** | *The Inner Hearth* | Offer a Hearth Core at the Hearthling Totem | Your settlement heals from the ancient Eclipse: Bright Torches burn eternally, Earthlings lose their fear of darkness, and **Tier 5 Infusion** opens. |

</details>

---

## Umbral Bestiary & Boss Encounters

| Entity | Role / Tier | Base HP | Where You Meet Them | Signature Loot |
| :--- | :--- | :--- | :--- | :--- |
| **Umbral Wisp** (`hearthling:umbral_wisp`) | Tier 1 Spirit | `12` | Shadow Surges, Raids & outer dark | Amethyst Shards, Coal, Glowstone/Redstone |
| **Hollow Husk** (`hearthling:hollow_husk`) | Tier 1–5 Fallen Golem | `30–100` (Tiered) | Deep caves, Raids & Void Crack Portals | Amethyst, Copper, Deepslate, Moss/Vine, chance of held gear |
| **Hollow Mystic** (`hearthling:hollow_mystic`) | Husk Mini-Boss | `60` (`6` Armor) | Deep caves (rare) & higher Raids | `15%` pre-charged **Mystic Staff**, Amethyst, Copper, Gems |
| **Eclipse Warden** (`hearthling:eclipse_warden`) | Tier 3 Mini-Boss | `140` (`8` Armor) | High-threat Raids, Surges & deep dark | **Eclipse Sigil** (`1×`), `7%` (+`3%`/Looting) **Eclipse Halberd Fragment** |
| **The Void Weaver** (`hearthling:void_weaver`) | Final Boss | `320` (`8` Armor) | Crown of the **Void Palace** (via Void Crack) | **Hearth Core** (`1×`) + Palace dissolution |

<details>
<summary><strong>Spoiler: Detailed Enemy & Boss Combat Mechanics</strong></summary>

- **Umbral Wisp**: Hunts lit **Bright Torches** within `24` blocks to drain `1.75` fuel per hit, switching to combat priority when a player or Earthling closes within `12` blocks. Telegraphs an amethyst flare before launching an **Umbral Rush** 3D dash (`4.0` damage, knockback, and Mood shock).
- **Hollow Husk**: Rolls Earthling-parity **Vitality** (`30–100` HP), **Haste**, and **Aegis** upgrades across Tiers `0–5`. Switches dynamically between bows, melee weapons, and unarmed slams; climbs **Earthen Stepping Pillars**, grapples with **Shadow-Vine Ropes**, and can build **Umbral Siege Stairs** or breach walls during raids.
- **Hollow Mystic**: Shaman mini-boss (`60` HP, `6` armor, purple boss bar) wielding a **Mystic Staff** (`100` charge). Fires **Amethyst Void Bolts**, casts **Corrupted Blessing** pulses on nearby Umbral allies, elevates on Earthen Pillars, and has a `15%` chance to drop a pre-charged **Mystic Staff**.
- **Eclipse Warden**: Towering armored knight (`140` HP, `8` armor, `80%` knockback resistance) carrying a Void Halberd beneath a floating obsidian-amethyst crescent ring:
  - **Rift Slam**: Fractures stone into temporary **Cracked Rift Stone** (`100` ticks normal / `80` ticks Overdrive) that restores itself on expiry, raising destructible **Amethyst Rift Crystals** (`10` HP). Unbroken crystals burst into `6` radial **Exploded Amethyst Shards** (`4.5` dmg); **shattering every crystal in a wave early triggers Crystal Resonance Stagger** (`50` ticks stunned, `1.25×` incoming damage, `12.0` resonance dmg).
  - **Halberd Seismic Cleave** (`10.5` frontal AoE sweep), **Crescent Ring Shard Volley** (`4.5` dmg spread), **Shadow Veil** (`12`-block darkness & morale suppression aura), and **Eclipse Overdrive** (`≤50%` HP).
- **The Void Weaver**: Four-armed airborne boss (`320` HP, `8` armor) spanning three named phases—**Phase 1: *Threads of Dusk*** (`>65%`), **Phase 2: *Light Snuff*** (`≤65%`), and **Phase 3: *Eclipse Abyss*** (`≤30%`):
  - **Dark Sight & Mood Siphon**: Applies continuous Darkness and a violet HUD veil, while siphoning Earthling Mood (`5 / 8 / 12` per phase)—heavily mitigated inside **Bright Aura** (`0.35×`) and under a **Mystic Buff** (`0.50×`).
  - **Void Weave Bind**: Telegraphs a `4.2`-block ground snare lasting `100` ticks (`5s`). **Swing any Sword** to sever it (scales `10–50%` progress per swing by attack damage; **`6` swings** with base Netherite, `15%` chance to drop **Void String**) before it reels victims in for a `22.0`-damage slam and wall-crashing knockback.
  - **15%-HP Void Crack Portals & Orbiting Void Seals**: At `85%`, `70%`, `55%`, `40%`, `25%`, and `10%` HP, vanishes into the rift and opens `2–3` **Void Crack Portals** summoning Hollow Husks every `130` ticks (`6.5s`, max `4` live). Portal cores are impervious—**shatter all `3` orbiting Void Seal Anchors** on each portal to implode it and draw the Weaver back into a **Crystal Nova**.
  - **Silk Lance Volley (`3 / 4 / 5` bolts) & Void Step Blink**: Escalates speed and projectile count with every phase until the Palace dissolves into starlight.

</details>

---

## Epilogue — The Inner Hearth

When the **Hearth Core** rests within your **Hearthling Totem**, the oldest scar of the Hollow Eclipse finally heals:
- Placed **Bright Torches** burn eternally without fuel decay.
- Your **Earthlings** gain an **Inner Hearth** of their own—immune to darkness fear.
- **Tier `5` Crystal Infusion** unlocks across **Vitality**, **Haste**, and **Aegis**.
- Natural night **Umbral Raids** subside by default (configurable), though **Umbral Incense** can still call forth a challenge whenever you wish.

---

## Field Guide: Blocks, Items, Entities & Keybindings

| Registry ID | Kind | Crafting / Role |
| :--- | :--- | :--- |
| `hearthling:hearthling_totem` | Block / Item | Shaped (`Copper`, `Amethyst`, `Iron`, `#hearthling:earthling_moss`, `Stone Bricks`) — Settlement hub |
| `hearthling:bright_torch` | Block / Item | Shaped (`Amethyst`, `Copper`, `Torch`, `Stick` → `2×`) — Bright Aura outpost (`40` HP; relight with Coal/Charcoal) |
| `hearthling:mine_shaft_gate` | Block / Item | Shaped (`Planks`, `Iron Pickaxe`, `Torch`, `Amethyst`, `Stone Bricks`) — Mining depth & miner assignment gate |
| `hearthling:mine_shaft_rope` | Block | Vertical rope-pulley shaft automatically hung below Mine Shaft Gates |
| `hearthling:inventory_shelf` | Workstation | Shaped (`Planks`, `Iron`, `Chest`) — `Storage` Work Area anchor |
| `hearthling:farmer_tool_block` | Workstation | Shaped (`Planks`, `Iron Hoe`, `Composter`) — `Farm` Work Area anchor |
| `hearthling:earthling_anvil` | Workstation | Shaped (`Iron`, `Copper`, `Anvil`) — `Blacksmith` Work Area anchor |
| `hearthling:barn_trough` | Workstation | Shaped (`Planks`, `Wheat`, `Hay Bale`) — `Barn` Work Area anchor |
| `hearthling:kitchen_hearth` | Workstation | Shaped (`Cobblestone`, `Campfire`, `Smoker`) — `Cook` Work Area anchor |
| `hearthling:lumberjack_stump` | Workstation | Shaped (`Planks`, `Iron Axe`, `Logs`) — `Forestry` Work Area anchor |
| `hearthling:angler_dock_post` | Workstation | Shaped (`Planks`, `Fishing Rod`, `Barrel`) — `Fishing` Work Area anchor |
| `hearthling:guard_watch_post` | Workstation | Shaped (`Planks`, `Iron Sword`, `Lantern`) — `Guard` Work Area anchor |
| `hearthling:mystic_altar` | Workstation | Shaped (`Stone Bricks`, `Amethyst`, `Amethyst Block`) — `Shrine` Work Area anchor |
| `hearthling:builder_drafting_table` | Workstation | Shaped (`Planks`, `Paper`, `Crafting Table`) — `Building` Work Area anchor |
| `hearthling:earthen_pillar` | Block | Temporary stepping pillar raised by Earthlings & Hollow Husks |
| `hearthling:umbral_siege_stair` | Block | Temporary siege stairs built by Umbral raiders against walled defenses |
| `hearthling:cracked_rift_stone` | Block | Temporary glowing stone fractured by Eclipse Warden Rift Slams (auto-restores) |
| `hearthling:rift_vein_stone` | Block | Decorative/Palace stone veined with rift energy |
| `hearthling:void_rune_pillar` | Block | Decorative/Palace rune-carved pillar |
| `hearthling:rune_stone` | Item | Shaped (`Smooth Stone`, `Amethyst`, `Lapis`) — Fog-of-War Command Map & Chest Linker |
| `hearthling:mob_capture_orb` | Item | Shaped (`Glass`, `Amethyst`, `Iron`, `#hearthling:earthling_moss` → `2×`) — Mob capture |
| `hearthling:mystic_staff` | Item | Shaped (`Diamond`, `Amethyst Block`, `Emerald`, `Copper Block`, `Blaze Rod`) or `15%` Hollow Mystic drop |
| `hearthling:umbral_incense` | Item | Shaped (`Amethyst`, `Coal`, `Clock` → `2×`) — Summons an immediate night Umbral Raid |
| `hearthling:eclipse_sigil` | Item | Dropped by **Eclipse Warden** (`4×` craft a Void Crack Catalyst) |
| `hearthling:eclipse_halberd_fragment` | Item | Rare **Eclipse Warden** drop (`7%`, `+3%`/Looting) — relic shard for future weapon forging |
| `hearthling:void_crack_catalyst` | Item | Shaped (`4× Eclipse Sigil`, `4× Amethyst`, `1× Crying Obsidian`) — Opens Ascending Staircase & Void Palace |
| `hearthling:void_string` | Item | `15%` drop when severing **Void Weave** snares |
| `hearthling:hearth_core` | Item | Dropped by **The Void Weaver** — Awakens Totem (*Inner Hearth*) or infuses Earthlings to Tier `5` |
| `hearthling:*_spawn_egg` | Items (`6×`) | Creative spawn eggs for `earthling`, `umbral_wisp`, `hollow_husk`, `hollow_mystic`, `eclipse_warden`, `void_weaver` |

**Default Keybindings** (category `Hearthling`):
- **Open Rune Stone Map**: `G`
- **Ping Earthling Location**: Unbound by default

---

## Configuration

Server-enforced common configuration lives at `config/hearthling-common.toml` (`EarthlingServerConfig`):
- **Settlement & Limits**: `maxActiveEarthlingsPerPlayer` (`8`, range `1–16`), `maxMiningRadius` (`24`), `maxBaseAutomationRadius` (`24`), `linkedChestRemoteAccessRange` (`-1` unlimited in loaded chunks)
- **Earthling Mobility & QoL**: `enableGolemLift`, `golemLiftMaxGrappleRange` (`9`), `enableAutoDropSnatch`, `enableMobCaptureHostiles`, `preventAlliedSummonFriendlyFire`, `defeatRetreatCooldownTicks` (`200`), `allowedFurnaceFuels`, `guardHostileWhitelist`, `guardHostileBlacklist`
- **Voice & Mood**: `enableEarthlingVoice`, `earthlingVoiceVolume` (`0.55`), `earthlingVoiceGlobalCooldownTicks` (`60`), `moodDrainPerAction` (`0.35`), `simRestMoodRecoveryPerSecond` (`0.5`), `swimMoodDrainPerSecond` (`1.0`), `darknessMoodDrainPerSecond` (`4.0`)
- **Bright Aura & Shadow Surges**: `brightTorchDecayHpPerMinute` (`2.0`), `brightTorchGuardedDecayMultiplier` (`0.25`), `brightTorchShadowSurgeEnabled` (`true`), `mobileBrightTorchRadius` (`14`), `mobileBrightTorchBurnSecondsPerHp` (`20`), `brightAuraHpRegenPerSecond` (`0.25`)
- **Night Umbral Raids & Incense**: `nightUmbralRaidsEnabled` (`true`), `nightUmbralRaidCooldownSeconds` (`210`), `nightUmbralRaidFirstDelaySeconds` (`30`), `nightUmbralRaidMaxLevel` (`10`), `nightUmbralRaidMaxWaveSize` (`12`), `nightUmbralRaidsAfterAwakening` (`false`), `allowUmbralIncenseAfterAwakening` (`true`)
- **Umbral Siege & Balance**: `enableUmbralWallSiege` (`true`), `umbralWallBreachSpeedMultiplier` (`1.0`), `umbralWallSiegeAlertCooldownSeconds` (`20`), `umbralMobHealthMultiplier` (`1.0`), `umbralMobDamageMultiplier` (`1.0`), `eclipseWardenHalberdFragmentDropChance` (`0.07`)
- **Mystic Earthlings**: `mysticAuraRadius` (`14`), `mysticAoeDurationTicks` (`900`), `mysticSingleDurationTicks` (`1200`)

---

## Development & Verification

### Prerequisites
- **Java 21** (configured via Gradle toolchain; if the shell's default `JAVA_HOME` is invalid, point it to your JDK 21 install first)
- **Gradle Wrapper** (`gradlew.bat` on Windows / `./gradlew` on Unix)

### Common Commands (Windows PowerShell)
```powershell
# Run JUnit 5 unit tests (includes NeoForge ModDev unitTest)
.\gradlew.bat test

# Compile and build the mod JAR
.\gradlew.bat build

# Launch Minecraft 1.21.1 NeoForge dev client
.\gradlew.bat runClient
```

### Automated In-Game Verification Harnesses
`build.gradle` exposes five `--quickPlaySingleplayer` verification modes ticked by the client harnesses in `com.greenmine.hearthling.client`:
```powershell
.\gradlew.bat runClient -PvisualVerify=<worldName>   # EarthlingVisualVerifier (ss_verify_*.png)
.\gradlew.bat runClient -PsimVerify=<worldName>      # BaseSimVisualVerifier (ss_sim_*.png)
.\gradlew.bat runClient -PqolVerify=<worldName>      # QolVisualVerifier (ss_qol_*.png)
.\gradlew.bat runClient -PliveVerify=<worldName>     # HearthlingLiveVerifier (end-to-end live suite)
.\gradlew.bat runClient -PstoryVerify=<worldName>    # StoryVisualVerifier (enemies, Eclipse Warden, Void Weaver, Awakening)
```

---

## Project Structure

```text
src/
├── main/
│   ├── java/com/greenmine/hearthling/
│   │   ├── block/            # HearthlingTotem, BrightTorch, WorkStation (10 jobs), MineShaftGate & Rope, UmbralSiegeStair, CrackedRiftStone, RiftVeinStone, VoidRunePillar, EarthenPillar
│   │   ├── client/           # ClientInit, keybinds, Dark-Astral GUIs (ChronicleScreen, VoidWeaverHudOverlay), renderers, verifiers
│   │   ├── config/           # EarthlingServerConfig (hearthling-common.toml)
│   │   ├── earthling/        # Task planners (incl. MysticGoal), Base Sim controllers, Golem Lift & navigation mobility
│   │   ├── entity/
│   │   │   ├── boss/         # VoidWeaverEntity, VoidWeaverPhaseLogic, VoidCrackPortalEntity (3 Void Seal Anchors), VoidWeaverEventHandlers
│   │   │   └── enemy/        # UmbralWisp, HollowHusk, HollowMystic, EclipseWarden, UmbralWallSiege, Rift Crystals & Shards
│   │   ├── inventory/        # EarthlingMenu, LinkedChestMenu, RemoteStorageMenu, TrashBinMenuHelper
│   │   ├── item/             # RuneStone, MobCaptureOrb, MysticStaff, UmbralIncense, EclipseSigil, EclipseHalberdFragment, VoidCrackCatalyst, VoidString, HearthCore
│   │   ├── network/          # NeoForge CustomPacketPayload packets (HearthlingNetwork)
│   │   ├── registry/         # DeferredRegisters (ModBlocks, ModBlockEntities, ModItems, ModEntities, ModMenus, ModSounds, ModCreativeTabs)
│   │   └── settlement/       # PlayerSettlement, ChronicleProgress, BrightAura, NightRaidPlanner/Handler, Rituals, InfusionTracks, VoidPalaceGenerator/Dissolver
│   └── resources/
│       ├── assets/hearthling/ # Blockstates, models, textures, sounds, en_us.json (UI, voice lines & 7-chapter Chronicle)
│       └── data/hearthling/   # Crafting recipes (19), item tags, biome modifiers, loot tables
└── test/
    └── java/com/greenmine/hearthling/ # JUnit 5 tests for planners, sim logic, raids, Chronicle, enemies, Void Palace & Void Weaver
scripts/                       # Procedural Python texture generators for Earthlings, accessories, Umbral mobs & Void Weaver
```
