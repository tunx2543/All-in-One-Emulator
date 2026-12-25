# Install an Android Libretro core

The app downloads the matching Android core ZIP from the official Libretro buildbot automatically the first time a game is launched. It selects the phone's primary ABI, extracts the `.so` library into private app storage, and verifies the ELF machine type. Manual import is no longer required for the supported core mappings.

## Select the correct Android ABI

Check Android Settings or use an Android system-info app to see whether the device is arm64-v8a, armeabi-v7a, x86_64, or x86. Most current Android phones use arm64-v8a, but confirm rather than assume.

Official Libretro build server:
https://buildbot.libretro.com/nightly/android/latest/

For arm64-v8a, the current official core archive paths are:

- GB / GBC (Gambatte): https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/gambatte_libretro_android.so.zip
- GBA (mGBA): https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/mgba_libretro_android.so.zip
- PSP (PPSSPP): https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/ppsspp_libretro_android.so.zip

For other ABIs, replace `arm64-v8a` with the exact ABI directory shown on the build server. Do not install a desktop, Linux, Windows, or mismatched-ABI core.

## Automatic installation

1. Connect the phone to the internet.
2. Import a legally obtained game file (`.iso`, `.cso`, `.gb`, `.gbc`, or `.gba`).
3. Tap the game.
4. The app downloads the corresponding core for the detected Android ABI, extracts it, validates the ELF machine type, and launches the game.

The current mapping is PPSSPP for PSP, Gambatte for GB/GBC, and mGBA for GBA. PSP homebrew executables in `.PBP` format are supported as importable files. ZIP imports are extracted into app-private storage with path-traversal protection and a 512 MB expanded-size limit; the game is launched from its extracted directory so sibling resources remain available.

The app stores the downloaded core in its private storage. It does not execute a core from Downloads directly.

## Important limitations

- Buildbot's `latest` directory is a moving nightly target. It is suitable for local testing, not a pinned production release.
- This project has not yet pinned the exact source commit corresponding to a downloaded nightly binary or packaged its complete corresponding source and notices.
- For PSP, the app also downloads the upstream PPSSPP `assets` directory into `system/PPSSPP` on first launch. This is separate from copyrighted PSP game images and does not include a proprietary PSP BIOS dump.
- The import flow validates the ELF header and CPU ABI only. It cannot guarantee that a core is genuine, compatible, or safe.
- Do not install core binaries from untrusted sites. Review the license and corresponding-source obligations before redistribution.
- Automatic downloads and the launch pipeline still need physical-device testing with legally redistributable homebrew test games before any system can be declared fully supported.
