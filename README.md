# All-in-One Emulator

Android game-library and emulator frontend for PSP, Game Boy, Game Boy Color, and Game Boy Advance.

## Implemented
- Thai-first Android library UI.
- Import local ISO, CSO, PBP, ZIP (PSP homebrew), GB, GBC, and GBA files; safely unpack PSP homebrew ZIP archives containing EBOOT.PBP through Android's document picker.
- Persistent library entries, search, platform filters, favorites, and removal.
- LibretroDroid Android frontend dependency.
- Landscape game-session activity using LibretroDroid's OpenGL view.
- Touch controls for D-pad, A/B/X/Y, Start, and Select.
- In-app downloads for selected redistributable GB/GBC/GBA homebrew games, plus a PSP homebrew catalog link.
- Save/Load State slot 1 controls and per-game battery SRAM persistence.
- Automatic on-demand download of Android Libretro cores from the official Libretro buildbot, selected by phone ABI, with ELF/CPU-ABI validation.
- Game-session activity wired to LibretroDroid's OpenGL renderer when a matching core is installed.

## Current limitations
**This is still a development build, not yet verified as fully playable.** Core downloads are automatic on first launch from the official Libretro Android buildbot, but each system still needs end-to-end testing on a real device. The Homebrew section downloads selected GB/GBC/GBA games into the app library. PSP homebrew ZIP archives can be imported and safely extracted to locate EBOOT.PBP. Save-state slot 1 controls are implemented but still need physical-device testing. PSP helper assets are downloaded from the upstream PPSSPP repository on first PSP launch. Touch controls still require device testing.

Expected core names:
- PSP: `libppsspp_libretro_android.so`
- GB/GBC: `libgambatte_libretro_android.so`
- GBA: `libmgba_libretro_android.so`

The app uses the GPL-3.0-or-later LibretroDroid frontend. Review [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) before redistributing builds. The exact core binaries and their source revisions must be pinned and license-audited before bundling. See [CORE_INSTALL_GUIDE.md](CORE_INSTALL_GUIDE.md) for automatic core setup and supported systems.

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
- [CORE_INSTALL_GUIDE.md](CORE_INSTALL_GUIDE.md)
