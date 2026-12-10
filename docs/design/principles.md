# Design principles

The product and visual principles that decide design questions in WallHub. The visual identity (logo, palette, type) is
final and described in [brand.md](brand.md); these principles decide how it is applied.

1. **Wallpapers are the protagonists.** UI colour, chrome and motion never compete with content. Surfaces are quiet;
   imagery fills the screen. Brand colour is not derived from wallpapers and wallpaper colours never restyle the UI
   ([design-system rules](../../.agents/rules/design-system.md)).
2. **One provider at a time, always visible.** The active provider is named in the app bar and drawer. Nothing is
   mixed across providers in a remote feed ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)).
   Library items always show their provider of origin.
3. **Honest controls.** Only controls the active provider can honour are shown. A refinement that only filters loaded
   results says so in its label and section. Disabled-because-key-missing controls explain how to enable them.
4. **Expressive, not noisy.** Use Material 3 Expressive through Morph for shape, spring motion and colour roles, with
   restraint: no cards around everything, no heavy borders, no glass over scrolling grids, no decorative gradients.
5. **Every state is designed.** Loading, ready, empty, error, offline, auth-required and rate-limited exist for every
   data screen ([screen-inventory](screen-inventory.md)). Errors keep what the user already has on screen.
6. **Direct manipulation, reversible actions.** Favourite, add to folder and download are one or two taps from a tile or
   the detail screen; removals offer undo (snackbar) instead of confirmation dialogs where safe.
7. **Fast feels designed.** Scrolling holds 60/90/120 Hz; skeletons only on first load; no layout jumps when images
   arrive (fixed aspect ratio from metadata).
8. **Accessible by default.** 48 dp targets, text to 200%, contrast AA, reduced motion respected, TalkBack flows tested
   ([accessibility](accessibility.md)).
9. **Local and respectful.** No account, no tracking, no dark patterns; attribution and source links are first-class
   (providers ask for credit). Sensitive content is off by default.
10. **Brand in the frame, not in the picture.** The full-strength brand palette lives in the symbol, the launcher icon,
    the splash and promotional graphics. Inside the app, brand colour appears only as tonal roles on actions and
    selection (about 70% surfaces, 20% neutral text and outlines, 10% accent).
11. **Two languages from day one.** English and Spanish; layouts tolerate 40% longer strings
    ([localization](localization.md)).

## What this rules out

Federated search or "All" tab; autoplay or decorative motion loops; modal interruption for non-blocking errors;
in-image dense text; separate light/dark information hierarchy (both themes share one layout).

## Related

[information-architecture.md](information-architecture.md) · [design-system.md](design-system.md) ·
[interactions.md](interactions.md)
