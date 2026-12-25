# Emulator Core Integration Plan

## Selected technical direction

Use a Libretro frontend on Android rather than attempting to implement console emulation in Kotlin.

Candidate frontend: [LibretroDroid](https://github.com/Swordfish90/LibretroDroid), an Android C++ Libretro frontend used by Lemuroid. Its upstream documentation lists touchscreen input, audio/video, gamepad input, save-state serialization, SaveRAM serialization, and tested cores including Gambatte, mGBA, and PPSSPP.

- Upstream license: GPL-3.0 (verify the exact revision and bundled dependency notices before redistribution).
- Android integration: native C/C++ through Android NDK; ABI packaging and native build configuration are required.
- Candidate core mapping: Gambatte for GB/GBC, mGBA for GBA, PPSSPP for PSP.
- This is an integration target, not a claim that the cores are already in this app.

## Required implementation sequence

1. Pin a reviewed LibretroDroid release/commit and inspect its Gradle, NDK, ABI, and native library requirements.
2. Pin each core source revision separately. Audit each core's license, notices, dependencies, and redistribution conditions before packaging binaries.
3. Build arm64-v8a first; add armeabi-v7a only after a successful build and device test.
4. Implement a native rendering surface and lifecycle-safe session controller in the Android app.
5. Pass imported document URIs through Android's content resolver; copy content into app-private storage only when the core requires a filesystem path.
6. Download the matching Android core for the device ABI on first launch, and install PPSSPP helper assets into its system directory.
7. Wire touch controls, physical gamepads, audio focus, pause/resume, save states, and battery saves.
8. Test known homebrew test ROMs for each system on a physical Android device. Test PSP separately for performance and graphics compatibility.
9. Publish source and required license notices alongside every distributable APK.

## Acceptance criteria

A platform is not marked playable until all of the following pass:
- Core loads for the correct system and ABI.
- A legally redistributable test ROM boots and produces video and audio.
- Touch input and Android back/pause/resume work.
- SaveRAM and save states survive app restarts.
- No BIOS, firmware, commercial ROM, or copyrighted cover art is bundled without explicit redistribution rights.

## Upstream references

- LibretroDroid: https://github.com/Swordfish90/LibretroDroid
- Lemuroid Android frontend: https://github.com/Swordfish90/Lemuroid
- PPSSPP: https://github.com/hrydgard/ppsspp
- mGBA: https://github.com/mgba-emu/mgba
- SameBoy: https://github.com/LIJI32/SameBoy

## Current status

The app currently provides a Thai library UI, local file import, persistent library entries, platform filters, favorites, and removal from the library. It now downloads Gambatte, mGBA, and PPSSPP Android cores on demand and fetches PPSSPP helper assets for PSP. Battery SRAM persistence and Save/Load State slot 1 controls are wired. Selected redistributable GB/GBC/GBA homebrew games can be downloaded in-app; PSP PBP files and ZIP packages containing EBOOT.PBP can be imported. End-to-end gameplay on a physical Android device has not yet been verified; the acceptance criteria above remain open.
