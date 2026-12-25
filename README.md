# All-in-One Emulator

Android game-library app for PSP, Game Boy, Game Boy Color, and Game Boy Advance.

## Current status
This repository begins with an Android application shell: Thai-first library UI and local game-file import. **Emulation is not integrated yet.** A platform is only described as playable after a compatible open-source core is integrated, licensed correctly, and tested on Android.

## Legal content policy
- No commercial game ROMs, PSP ISOs/CSOs, BIOS, firmware, or copyrighted cover packs are bundled.
- The downloadable catalog is reserved for homebrew, public-domain, or explicitly redistributable games.
- Users can import local game files they are legally entitled to use.
- Core integrations must retain upstream license notices and comply with redistribution terms.

## Planned file types
- PSP: .iso, .cso
- Game Boy: .gb
- Game Boy Color: .gbc
- Game Boy Advance: .gba

## Build
Open in Android Studio and build the `app` module. GitHub Actions builds a debug APK on pushes to main.

See [CORE_POLICY.md](CORE_POLICY.md) for integration and distribution requirements.
