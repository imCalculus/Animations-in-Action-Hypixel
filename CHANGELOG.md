# Changelog

## [1.1.0] - Search, Saved Drop History & Polish Update (Minecraft 26.3)
### Added
- **Instant `/aia` Search Bar (`Ctrl+F`):** Real-time search across all 411 drops by name, ID, category, section, or group members with live toggles, rarity cycling, `Test` buttons, and `Up`/`Down`/`PageUp`/`PageDown` keyboard scrolling.
- **Persistent Saved Drop History (`history.json`):** Saves up to your last 100 rare drops across restarts with 1-hour same-drop compaction (e.g., `30x Cropie`), 1-click `Replay`, per-row `x` deletion, and `/aia history [gui|clear|remove <#>]`.
- **Flash Intensity Slider (`0%–100%`) & Safer Default:** Screen flash now defaults to `OFF` on fresh installs with a smooth `0%–100%` opacity slider.
- **Quick-Dismiss Active Reveal:** Press `Esc` while looting open Dungeon/Kuudra chests (or use `/aia skip` / the optional `Skip Active Animation` keybind) to clear an active reveal without closing your chest.
- **Mod Menu Support:** Added optional `ModMenuApi` integration (`compileOnly`).
### Fixed & Improved
- **Instant `Test` & `Replay` Previews:** Manual previews (`Test`, `Replay`, `Preview a random drop`, and `/aia test`) play immediately on screen instead of waiting behind an already-playing animation.
- **Unpadded & URL-Safe Skull Base64 Support:** Hardened `ItemLook.urlFromValue` to normalize whitespace, URL-safe Base64 characters, and missing `=` padding on live Hypixel player-head items.
- **Thread-Safety & Live `preferInventory` Upgrade:** Marshaled off-thread chat events onto the main client thread, synchronized `AnimationManager` and `ChatDetector` state, switched `Sprites` and `VoxelModel` caches to `ConcurrentHashMap`, and added 10-tick live inventory visual upgrading with `0ms` reveal start delay.
- **Bounded UTF-8 Debug Log:** Switched `chatlog.txt` writes to explicit `UTF-8` and added automatic 2 MB log rotation (`chatlog.old.txt`).
- **Command & Metadata Polish:** Removed the raw sleep thread in `/aia sound`, added rarity validation in `/aia test`, updated server filter example to `hypixel.net`, and pinned `fabric-api >= 0.165.0`.
### Removed

## [1.0.0] - Initial Release (Minecraft 26.3)
### Added
- Initial release of **Animations in Action: Hypixel** for **Minecraft 26.3** (Fabric, Java 25) with 3D spinning drop reveals, rarity-colored rays, custom audio, and `/aia` configuration GUI.
