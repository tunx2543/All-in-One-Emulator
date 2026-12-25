# Third-party notices

This project includes the LibretroDroid Android frontend dependency:

- Project: https://github.com/Swordfish90/LibretroDroid
- Dependency coordinate: `com.github.swordfish90:libretrodroid:0.13.2`
- License: GNU General Public License v3.0 or later (GPL-3.0-or-later)
- Upstream license text: https://github.com/Swordfish90/LibretroDroid/blob/master/LICENSE
- Upstream source: https://github.com/Swordfish90/LibretroDroid

The emulator core binaries are **not bundled in this repository or APK at this stage**. The app has an import path for user-supplied Android Libretro core shared libraries. The core must match the device ABI and the selected platform:

| Platform | Expected core filename | Upstream project | License |
|---|---|---|---|
| Game Boy / Game Boy Color | `gambatte_libretro_android.so` | https://github.com/LIJI32/Gambatte | GPL-2.0 |
| Game Boy Advance | `mgba_libretro_android.so` | https://github.com/mgba-emu/mgba | MPL-2.0 |
| PSP | `ppsspp_libretro_android.so` | https://github.com/hrydgard/ppsspp | GPL-2.0-or-later |

The license table describes the upstream projects. A particular Libretro build may include additional dependencies and notices; inspect the exact binary's corresponding source revision and license files before redistributing it.

Official Libretro Android core build directory (choose the matching device ABI):
https://buildbot.libretro.com/nightly/android/latest/

Do not download or distribute commercial game ROMs, copyrighted PSP images, proprietary BIOS/firmware, or copyrighted artwork without permission. Import only files you are legally entitled to use.

## Distribution requirement

Before publishing an APK that includes LibretroDroid or any core binary, include the applicable license texts, copyright notices, and complete corresponding source or a valid written source offer as required by each license. Do not treat a link to a moving nightly build as a substitute for pinning and preserving the exact source revision.
