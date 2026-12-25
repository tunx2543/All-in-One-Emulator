# Install an Android Libretro core

The app's Core buttons import a single Android `.so` shared library and verify that its ELF machine type matches the phone's primary ABI. The archive downloaded from the official build server must be extracted first.

## Select the correct Android ABI

Check Android Settings or use an Android system-info app to see whether the device is arm64-v8a, armeabi-v7a, x86_64, or x86. Most current Android phones use arm64-v8a, but confirm rather than assume.

Official Libretro build server:
https://buildbot.libretro.com/nightly/android/latest/

For arm64-v8a, the current official core archive paths are:

- GB / GBC (SameBoy): https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/sameboy_libretro_android.so.zip
- GBA (mGBA): https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/mgba_libretro_android.so.zip
- PSP (PPSSPP): https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/ppsspp_libretro_android.so.zip

For other ABIs, replace `arm64-v8a` with the exact ABI directory shown on the build server. Do not install a desktop, Linux, Windows, or mismatched-ABI core.

## Import steps

1. Download the matching `.zip` from the official build server.
2. Extract the archive using the Android file manager.
3. Locate the `.so` file inside the extracted folder.
4. In All-in-One Emulator, tap the matching Core import button (PSP, GB/GBC, or GBA).
5. Select the extracted `.so` file.
6. When the core status shows ready, tap a game in the library.

The app copies the selected core into its private storage. It does not execute a core from Downloads directly.

## Important limitations

- Buildbot's `latest` directory is a moving nightly target. It is suitable for local testing, not a pinned production release.
- This project has not yet pinned the exact source commit corresponding to a downloaded nightly binary or packaged its complete corresponding source and notices.
- PSP's PPSSPP core also needs its upstream helper assets for full functionality. Those are not installed automatically yet.
- The import flow validates the ELF header and CPU ABI only. It cannot guarantee that a core is genuine, compatible, or safe.
- Do not install core binaries from untrusted sites. Review the license and corresponding-source obligations before redistribution.
- The app still needs physical-device testing with legally redistributable homebrew test games before any system can be declared fully supported.
