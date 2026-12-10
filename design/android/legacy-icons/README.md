# Legacy launcher icons: decision

**No legacy mipmap PNGs are produced, on purpose.**

- Adaptive icons exist since Android 8.0 (API 26). WallHub's `minSdk` is 29 (Android 10), so every supported device
  renders the adaptive icon from `design/android/adaptive-icon/`. `mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.png` would never be
  selected.
- `ic_launcher_round` / `android:roundIcon` only matters on API 25 launchers (Pixel round masks before adaptive icons). Android
  8.0 and later apply the mask themselves, so no round variant is needed either.
- Generating PNGs anyway would create unused, easily stale copies of the logo and a second place to keep in sync.

Consequences for v0.1.0 (`app/android/app/src/main/res/`):

1. Place `ic_launcher.xml` in `mipmap-anydpi/` (no `-v26` suffix needed at minSdk 29) and the three layer drawables in `drawable/`.
2. Delete the template's `mipmap-*dpi/ic_launcher.png` files that `flutter create` generates, so no stale Flutter icon can
   ever win a resource lookup.
3. Manifest: `android:icon="@mipmap/ic_launcher"`; no `android:roundIcon`.
4. If a consumer needs a bitmap (some notification or share-sheet paths, third-party widgets), render it from the vectors with
   `design/tools/android_render.sh`; do not hand-export.

Revisit only if `minSdk` is lowered below 26 (ADR on Android targets: `docs/architecture/decisions/0016-android-targets-and-toolchain.md`).
