---
name: hearthling-live-verify
description: >-
  Run and inspect Hearthling's automated in-game Minecraft verification harnesses
  (visualVerify, simVerify, qolVerify, liveVerify) via Gradle runClient with
  quickPlaySingleplayer. Use when verifying rendering, GUIs, Earthling AI/sim
  behaviors, QOL features, or settlement mechanics in a live Minecraft client.
---

# Hearthling Live & Visual Verification Harnesses

Hearthling includes four deterministic in-game verification harnesses configured in `build.gradle` under `neoForge.runs.client` and ticked from `ClientInit`.

## Available Harnesses

| Gradle Property | System Property | Verifier Class | Focus | Screenshot Prefix |
| :--- | :--- | :--- | :--- | :--- |
| `-PvisualVerify=<world>` | `hearthling.visualVerify=true` | `EarthlingVisualVerifier` | Earthling model/angles, GUI, Harvest Filter, Build GUI, Golem Lift, live mining, remote GUI, pings | `ss_verify_*.png` |
| `-PsimVerify=<world>` | `hearthling.simVerify=true` | `BaseSimVisualVerifier` | Base Sim modes (Farm, Cook, Livestock, Capture, Storage, Alliance Guard, Gate/Fence traversal) | `ss_sim_*.png` |
| `-PqolVerify=<world>` | `hearthling.qolVerify=true` | `QolVisualVerifier` | Earthling QOL animations and 1-slot undoable Chest/Remote Storage Trash Bin | `ss_qol_*.png` |
| `-PliveVerify=<world>` | `hearthling.liveVerify=true` | `HearthlingLiveVerifier` | Server-tick synchronized end-to-end Settlement, Totem, Rune Stone, Work Areas, Chest Links, Guard/Taunt, underground mining | `run/screenshots/` |

## Steps

1. **Ensure unit tests pass first**:
   ```powershell
   .\gradlew.bat test
   ```
2. **Pick or check an existing singleplayer test world** in `run/saves/` (e.g., `Get-ChildItem run\saves -Directory`). Any world folder name in `run/saves/` can be passed to `--quickPlaySingleplayer`.
3. **Run the target harness** (replace `<flag>` and `<worldName>`):
   ```powershell
   .\gradlew.bat runClient -P<flag>=<worldName>
   ```
   Example:
   ```powershell
   .\gradlew.bat runClient -PliveVerify=AstralVerify_1796880141152
   ```
   Note: Only enable **one** verify property per run so harnesses do not conflict over camera/screens/stage coordinates.
4. **Verify results**:
   - Check `run/logs/latest.log` for the verifier's logger output (`AstralVisualVerify`, `AstralSimVerify`, `AstralQolVerify`, or `HearthlingLiveVerify`) and confirm zero failures/exceptions.
   - Inspect the newly generated screenshots in `run/screenshots/` using `read_file` to visually verify rendering and GUI layout.
