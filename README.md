# All-in-One Emulator

Android game-library app for PSP, Game Boy, Game Boy Color, and Game Boy Advance.

## Implemented in the current app shell
- Thai-first Android library UI.
- Import local ISO, CSO, GB, GBC, and GBA files through Android's document picker.
- Persistent library entries across app restarts.
- Search, platform filters, favorites, and removal from the library.
- GitHub Actions debug-APK workflow.

## Important: emulation status
**The current app shell does not run games yet.** The UI can import and organize files, but there is no integrated emulator core or in-app gameplay at this stage. Do not treat a successful APK build as proof that emulation works.

The technical direction and acceptance criteria for integrating real Android cores are documented in [CORE_INTEGRATION_PLAN.md](CORE_INTEGRATION_PLAN.md).

## Legal content policy
- No commercial game ROMs, PSP ISOs/CSOs, BIOS, firmware, or copyrighted cover packs are bundled.
- A downloadable catalog may contain only homebrew, public-domain, or explicitly redistributable games.
- Users can import game files they are legally entitled to use.
- Every core must retain upstream notices and comply with its own redistribution terms.

## Planned file types
- PSP: .iso, .cso
- Game Boy: .gb
- Game Boy Color: .gbc
- Game Boy Advance: .gba

## Build
Open in Android Studio and build the `app` module, or run the GitHub Actions workflow from the Actions tab. The workflow uploads a debug APK as an artifact when the run succeeds.

See [CORE_POLICY.md](CORE_POLICY.md) for content rules and [CORE_INTEGRATION_PLAN.md](CORE_INTEGRATION_PLAN.md) for the core integration plan.
