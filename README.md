# All-in-One Emulator

Android game-library and emulator frontend for PSP, Game Boy, Game Boy Color, and Game Boy Advance.

## Implemented
- Thai-first Android library UI.
- Import local ISO, CSO, GB, GBC, and GBA files through Android's document picker.
- Persistent library entries, search, platform filters, favorites, and removal.
- LibretroDroid Android frontend dependency.
- Landscape game-session activity using LibretroDroid's OpenGL view.
- Import slots for Android Libretro core shared libraries.

## Current limitations
**This is not yet a ready-to-play all-in-one emulator APK.** Emulator core binaries are not bundled. To test a game session, the matching Android `.so` core must first be supplied and imported for the device ABI. No core download, license/source verification, or physical-device gameplay test has been completed yet.

Expected core names:
- PSP: `ppsspp_libretro_android.so`
- GB/GBC: `sameboy_libretro_android.so`
- GBA: `mgba_libretro_android.so`

The app uses the GPL-3.0-or-later LibretroDroid frontend. Review [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) before redistributing builds. The exact core binaries and their source revisions must be pinned and license-audited before bundling.

## Legal content policy
- No commercial game ROMs, PSP ISOs/CSOs, BIOS, firmware, or copyrighted cover packs are bundled.
- A downloadable catalog may contain only homebrew, public-domain, or explicitly redistributable games.
- Users can import game files they are legally entitled to use.
- Core source, binaries, notices, and corresponding-source obligations must be preserved.

## Build
Open in Android Studio and build the `app` module, or run the GitHub Actions workflow from the Actions tab. A successful debug build does not by itself prove that a core can boot a game.

See:
- [CORE_POLICY.md](CORE_POLICY.md)
- [CORE_INTEGRATION_PLAN.md](CORE_INTEGRATION_PLAN.md)
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
