# Morph Expressive usage (cheat sheet) — historical

> **Historical.** This page documents the Flutter design system used by the replaced Flutter app.
> It was replaced in v0.1.0 development by the native app with Material 3 Expressive
> ([ADR-0026](../architecture/decisions/0026-native-android-frontend.md)); the current reference is
> [android-design-system](android-design-system.md). Nothing here applies to code under `android/`.

Verified against `morph_expressive` 1.0.0 (pub cache `~/.pub-cache/hosted/pub.dev/morph_expressive-1.0.0/lib/`),
`material_ui` 1.13.0 and `fluent_icons_kit` 0.1.2. Every name below exists in that source; paths are relative to
`morph_expressive-1.0.0/lib/`. This page is a lookup for the UI team, not a tutorial. Rules about *when* to use what are
in [design-system.md](design-system.md) and `.agents/rules/design-system.md`.

## Ground rules

- Import `package:morph_expressive/morph_expressive.dart` (it exports every component, the foundations and `FluentIcons`) and
  `package:material_ui/material_ui.dart` for host widgets (`MaterialApp`, `Scaffold`, `ThemeData`, `ThemeMode`).
  Never `package:flutter/material.dart` (`morph_expressive.dart`, `morph_components.dart`).
- Colours, radii, durations and type come from the theme or the generated tokens. No `Color(0x...)`, no literal radii, no literal
  `Duration` in feature code (see [Reading tokens](#reading-tokens-in-widgets)).
- Provider-specific code never goes into generic widgets (`app/lib/shared/widgets/`).

## Installing the theme with `MaterialApp.router`

`MorphMaterialApp` has only a `home:` constructor (`foundations/theme/morph_material_app.dart:63`), so with `go_router` the app
uses `MaterialApp.router` and installs `MorphTheme` itself. `AppTheme` (`app/lib/app/theme/theme.dart`) does it:

```dart
MaterialApp.router(
  theme: AppTheme.light(),
  darkTheme: AppTheme.dark(),
  themeMode: preference.themeMode,          // ThemeModePreference.parse(stored).themeMode
  themeAnimationDuration: AppTheme.themeAnimationDuration,
  themeAnimationCurve: AppTheme.themeAnimationCurve,
  builder: AppTheme.builder,            // installs MorphTheme + the app Theme
  routerConfig: router,
  // localizationsDelegates / supportedLocales as usual
)
```

Facts that matter:

- `MorphTheme(data:, child:)` (`foundations/theme/morph_theme.dart:20`) **replaces the Material `Theme` of its subtree** with
  `MorphThemeData.toThemeData()` and keeps only the parent's `extensions`
  (`foundations/theme/morph_resolved_theme.dart:50-56`). A host `ThemeData` given to `MaterialApp.theme` (snackbar, dialog, bottom
  sheet, scaffold colour) is lost below the builder. `AppTheme.builder` therefore re-installs the app `Theme` just inside
  `MorphTheme`. Do not wrap the app in a bare `MorphTheme`.
- The colour scheme is built with the `MorphColorScheme(...)` constructor from explicit generated roles
  (`foundations/color/morph_color_scheme.dart:21`). No `fromSeed`, no dynamic colour (`MorphTheme.dynamicColoring`, `MorphDynamicColorHost`
  are not used).
- Read Morph data with `MorphTheme.of(context)` (`morph_theme.dart:59`) -> `MorphThemeData` (`foundations/theme/morph_theme_data.dart`):
  `.colorScheme` (`MorphColorScheme`), `.typeScale` (`MorphTypeScale`), `.typography`, `.density`, `.spacing`, `.snackBarTheme`,
  `.dialogTheme`, ... one `Morph*Theme` per component.
- Roles the app adds beyond `MorphColorScheme` (success/warning/info containers, `onImage`, `imageScrim`) are a `ThemeExtension`:
  `ExtraColorRoles.of(context)` (`app/lib/app/theme/colors.dart`).

### Reduced motion

`AppTheme.reduceMotionOf(context)` and `AppTheme.durationOf(context, d)` delegate to
`MorphMotion.reduceMotionOf` / `durationOf` (`foundations/interaction/morph_motion.dart:14-19`), which combine
`MediaQuery.disableAnimations`, an enclosing `MorphMotionScope` and the platform accessibility features
(`foundations/interaction/morph_motion_scope.dart:19-33`). Morph's own components already honour it (`MorphTappable`, skeleton,
liquid unfold). Use the helper for anything custom: `AnimatedFoo(duration: AppTheme.durationOf(context, MotionDurations.short4))`.

## Reading tokens in widgets

| Need | Use | Source |
|---|---|---|
| Colour role | `MorphTheme.of(context).colorScheme.primary` (any `MorphColorScheme` field) | `morph_color_scheme.dart:21-69` |
| Extra colour | `ExtraColorRoles.of(context).successContainer`, `.onImage`, `.imageScrim` | `colors.dart` |
| Text style | `MorphTheme.of(context).typeScale.bodyMedium` (`displayLarge` ... `labelSmall`); emphasized: `.typography.emphasized.titleMedium` | `foundations/type/morph_typography.dart:35,375` |
| Radius (dp) | `ShapeTokens.medium`, `.extraLarge`, `.thumbnailComfortable`, ... (also `MorphShapes.medium` and `MorphShapes.radiusMedium` as `BorderRadius`) | `tokens.g.dart`, `foundations/shape/morph_shapes.dart:13-42` |
| Spacing | `SpacingTokens.space4 ... space64`, `.screenMarginCompact`, `.gridGutterComfortable`, `.touchTarget` (48) | `tokens.g.dart` |
| Duration | `MotionDurations.short4`, `.medium2`, `.chip`, ... (`MorphMotion.short4` has the same values) | `morph_motion.dart:48` |
| Easing | `MotionEasings.standard`, `.enter`, `.exit`, `.spatial`, `.emphasized` (`Cubic`) | `tokens.g.dart` |
| Spring | `MotionSprings.dialogSpatial` (`stiffness`, `damping`); Morph's own: `MorphMotion.expressiveSpatialDefault` | `tokens.g.dart`, `morph_motion.dart` |
| Elevation / opacity / icon size | `ElevationTokens.level3`, `OpacityTokens.disabledContent`, `IconSizeTokens.medium` | `tokens.g.dart` |
| Brand colour (logo/splash only) | `BrandTokens.violet`, `SplashTokens.darkBackground` | `tokens.g.dart` |

`tokens.g.dart` is generated from `design/system/tokens/wallhub.tokens.json` by
`python3 scripts/dev/gen_dart_tokens.py` (`--check` in CI). Never edit it. `test/theme/token_parity_test.dart` fails if Dart and JSON
disagree.

Typography uses Plus Jakarta Sans (variable, `wght` axis only). `appTextStyle` sets both `fontWeight` and
`FontVariation('wght', w)`; Flutter does not derive the axis from `fontWeight` for a single variable asset, so a style built by hand
must do the same or it renders at the default weight. Do not use `MorphVariableFontConfig` (it adds `opsz`/`GRAD` axes the font lacks).

## Components

Constructors list the parameters that matter; see the cited file for the rest. `Widget` parameters take any widget; icons are
`IconData` or `Widget` as stated.

### App bar
`MorphAppBar` (`components/app_bars/morph_app_bars.dart:152`, a `PreferredSizeWidget`; use as `Scaffold.appBar`):
`leading`, `title` (Widget) / `titleText` (String), `subtitle`/`subtitleText`, `actions`, `centerTitle`, `variant`
(`MorphAppBarVariant.small|medium|large|mediumFlexible|largeFlexible`), `hideOnScroll`, `hideMode`, `controller`
(`MorphAppBarController`), `automaticallyImplyLeading`, `semanticLabel`. Bottom toolbar alternative: `MorphToolbar`
(`components/toolbars/morph_toolbars.dart`).

### Navigation bar (bottom, three destinations)
`MorphNavigationBar` (`components/navigation_bar/morph_navigation_bar.dart:83`): `required destinations`
(`List<MorphNavigationBarDestination>`), `selectedIndex`, `onDestinationSelected`, `labelBehavior`
(`MorphNavBarLabelBehavior.alwaysShow|onlySelected|alwaysHide`), `floating`, `iconSize`, named constructors `.expressive`, `.morph`.
`MorphNavigationBarDestination(icon: IconData?, selectedIcon: IconData?, label: String?, badgeCount, badgeDot, semanticLabel)`
(`.../models/morph_navigation_bar_destination.dart:11`). Pass `AppIcons.explore.regular` / `.filled`. Scroll-aware host with
refresh and back-to-top: `MorphNavigationBarHost(bar:, body:, hideOnScroll:, onRefresh:)` (`morph_navigation_bar_host.dart:31`).

### Navigation drawer
`MorphNavigationDrawer` (`components/navigation_drawer/morph_navigation_drawer.dart`): `required destinations`
(`List<MorphNavigationDestination>`), `required selectedIndex`, `required onDestinationSelected`, `headline`, `sections`
(`List<MorphNavigationDrawerSection(destinations:, header:)>`), `type` (`MorphNavigationDrawerType.standard|modal`), `dismissible`,
`onDismissed`, `controller`. `MorphNavigationDestination(label: String, icon: Widget?, selectedIcon: Widget?, badgeLabel, showBadge,
semanticLabel)` (`.../models/morph_navigation_destination.dart:5`). Rail for wide windows: `MorphNavigationRail`.

### Buttons
- `MorphButton` (`components/buttons/morph_buttons.dart`): `required onPressed`, `label` (Widget), `icon` (Widget), `child`,
  `style` (`MorphButtonStyle.filled|tonal|outlined|text|elevated`), `size` (`MorphButtonSize.xs|sm|md|lg|xl`: 32/40/56/96/136 dp),
  `shape` (`MorphButtonShape.round|square`), `isSelected`, `selectedIcon`, `selectedLabel`, `enabled`, `tooltip`, `semanticLabel`.
  Filled = `style: filled` (default), tonal = `style: tonal`, text = `style: text`.
- `MorphIconButton` (`components/icon_buttons/morph_icon_buttons.dart`): `required icon` (Widget), `onPressed`, `tooltip`,
  `semanticLabel`, `type` (`MorphIconButtonType.standard|filled|tonal|outlined`), `size` (`xs|sm|md|lg|xl`), `isSelected`,
  `selectedIcon`, `badgeValue`. Always set `tooltip`/`semanticLabel` (icon-only).
- `MorphFab` (`components/floating_action_buttons/morph_floating_action_buttons.dart`): `required icon` (Widget), `onPressed`,
  `size` (`MorphFabSize.small|regular|medium|large`), `color` (`MorphFabColor.primary|secondary|tertiary|primaryFilled|...|surface`),
  `tooltip`.
- `MorphExtendedFab` (`components/extended_fabs/morph_extended_fabs.dart`): `required label` (Widget), `icon`, `onPressed`,
  `size` (`MorphExtendedFabSize.small|medium|large`), `color`, `extended` (collapse on scroll via `MorphExtendedFabScrollVisibility`).
- Groups: `MorphButtonGroup`, `MorphSplitButton*`, `MorphFabMenu` (`components/button_group`, `split_buttons`, `fab_menu`).

### Chips
`MorphChip` (`components/chips/morph_chips.dart`): `required label` (Widget), `type` (`MorphChipType.assist|filter|input|suggestion`),
`selected`, `leading`, `avatar`, `trailing`, `onPressed`, `onDeleted` (input chips), `elevated`. Group with
`MorphChipGroup(groupLabel:, child:)` (`components/chips/morph_chip_group.dart`). A selected filter chip must also show a check
(selection is never colour alone).

### Segmented button
`MorphSegmentedButton<T>` (`components/segmented_buttons/morph_segmented_buttons.dart`): `required segments`
(`List<MorphSegment<T>>`; `MorphSegment(value:, label: Widget?, icon: Widget?, enabled:, semanticLabel:)`,
`models/morph_segment.dart:5`), `required selected` (`Set<T>`), `required onSelectionChanged`, `multiSelect`, `showSelectedIcon`.
Single-choice toggle: `MorphSegmentedToggle<T>` with `MorphSegmentedToggleOption<T>` (`morph_segmented_toggle.dart`).

### Search
- `MorphSearchBar` (`components/search/morph_search_bar.dart`): `controller`, `hintText`, `leading`, `trailing` (Widget lists),
  `onTap`, `onChanged`, `onSubmitted`, `enabled`, `autoFocus`.
- `MorphSearchAnchor` (`components/search/morph_search_anchor.dart`): `required builder`, `required suggestionsBuilder`,
  `searchController` (`MorphSearchController`), `viewHintText`, `viewOnSubmitted`; the full-screen search view.

### Text field
`MorphTextField` (`components/text_fields/morph_text_fields.dart`): `controller`, `label` (String), `supportingText`, `errorText`,
`leading`, `trailing`, `variant` (`MorphTextFieldVariant.filled|outlined`), `obscureText`, `enabled`, `keyboardType`,
`textInputAction`, `inputFormatters`, `onChanged`, `onSubmitted`, `maxLines`, `readOnly`, `isRequired`. Credential fields: never log
the value; storage rules in `.agents/rules/security.md`.

### Switch, slider, radio, checkbox
- `MorphSwitch(value:, onChanged:, selectedIcon:, unselectedIcon:, semanticLabel:)` (`components/switch_control/morph_switch_control.dart`).
- `MorphSlider(value:, onChanged:, min:, max:, divisions:, onChangeEnd:, label:, size: MorphSliderSize.xs|s|m|l|xl, semanticLabel:)`
  (`components/sliders/morph_sliders.dart`).
- `MorphRadio<T>(value:, groupValue:, onChanged:, label: Widget?, error:, semanticLabel:)` and
  `MorphRadioGroup<T>(groupValue:, onChanged:, groupLabel:, child:)` (`components/radio_button/`).
- `MorphCheckbox(value:, onChanged:, tristate:, error:, label:, semanticLabel:)` (`components/checkbox/morph_checkbox.dart`).

### List items
`MorphListItem` (`components/lists/morph_lists.dart`): `required headline` (Widget), `supportingText`, `overline`, `trailingText`
(Strings), `leading`, `trailing` (Widgets), `onTap`, `selected`, `enabled`, `showDivider`, `largeLeading`. Container: `MorphList`
(`components/lists/components/morph_list.dart`); avatar/image slots: `MorphListAvatar`, `MorphListImage`.

### Cards and surfaces
`MorphCard` (`components/cards/morph_cards.dart`): `child`, `type` (`MorphCardType.elevated|filled|outlined`), `surface`
(`MorphSurface`, `foundations/color/morph_variant.dart:57`), `onPressed`, `onLongPress`, `padding`, `borderRadius`, `color`,
`openBuilder` (container transform to a detail screen). Grouped: `MorphCardGroup`. Surfaces without a card: `MorphRoundedSurface`,
`MorphShapeContainer` (`foundations/shape/`).

### Dialogs
`MorphDialog` (`components/dialogs/morph_dialogs.dart`): `required title` (Widget), `icon`, `content`, `actions`
(`List<Widget>`, typically `MorphButton(style: text)`), `subhead`, `topDivider`, `bottomDivider`. Present with
`MorphDialog.show<T>(context, dialog: MorphDialog(...), barrierDismissible:, position:)` (`:121`), `.showAdaptive<T>` (`:193`),
`.showFullScreen<T>` (`:155`), `.showDiscardConfirmation` (`:234`).

### Bottom sheets
`MorphBottomSheet.show<T>(context, builder: (context) => ..., showDragHandle:, isDismissible:, enableDrag:, initialValue:
MorphBottomSheetValue.collapsed, expandToFullScreen:, fullScreenTitle:, controller:, onDismissRequest:)`
(`components/bottom_sheets/morph_bottom_sheets.dart:134`); `showAdaptive<T>` (`:180`). Header slot: `MorphBottomSheetHeader`.

### Snackbars
Two options, both verified:

- `showAppSnackBar(context, message, {action})` (`app/lib/shared/widgets/snack_bar.dart`): Material `SnackBar` styled by the
  theme with `inverseSurface` / `onInverseSurface` / `inversePrimary`, replaces the visible one. **Use this.**
- `MorphSnackbar.show(context, message:, actionLabel:, onAction:, showCloseButton:, duration:)`
  (`components/snackbar/morph_snackbar.dart:68`): overlay-based, replaces the current one, but paints `surfaceContainerHigh` (not the
  inverse roles, `styles/morph_snackbar_theme.dart:99`).

### Progress indicators
`MorphProgressIndicator.circular(value:, size:, strokeWidth:, color:, trackColor:, semanticsLabel:)`, `.linear(value:, linearSize:
MorphProgressIndicatorSize.s|m, color:, trackColor:, semanticsLabel:)`, plus `.circularWavy` / `.linearWavy`
(`components/progress_indicators/morph_progress_indicators.dart:37+`); `value: null` = indeterminate. Indeterminate page-level
loading: `MorphLoadingIndicator(variant: MorphLoadingIndicatorVariant.defaultStyle|contained, size:, semanticLabel:)`
(`components/loading_indicator/morph_loading_indicator.dart`). Placeholder content: use `SkeletonBox` / `SkeletonGrid`
(`app/lib/shared/widgets/skeleton.dart`); Morph's own `MorphSkeleton` needs a fragment shader and shimmers (not reduced-motion-quiet by
default beyond `MorphMotion`).

### Menus, tooltips, badges, divider
- `MorphMenu(anchorBuilder:, children:, position: MorphMenuAnchorPosition.bottomStart|..., onSelected:)`
  (`components/menus/morph_menus.dart`); item: `MorphMenuItem(label:, onTap:, leading:, trailing:, selected:, isDestructive:)`
  (`components/menus/components/morph_menu_item.dart`); imperative: `showMorphMenu<T>(...)` (`components/menus/components/morph_menu_popup.dart:48`),
  `showMorphContextMenu<T>` (`morph_context_menu_region.dart:31`).
- `MorphTooltip(child:, message:, persistent:)` (`components/tooltips/morph_tooltips.dart`).
- `MorphBadge(child:, count:, label:, showDot:, maxCount:, alignment: MorphBadgeAlignment.topRight, semanticLabel:)`
  (`components/badges/morph_badges.dart`).
- `MorphDivider(axis:, inset: MorphDividerInset.full|inset|middle, thickness:, indent:, endIndent:)`
  (`components/divider/morph_divider.dart`).

## Icons (Fluent via fluent_icons_kit)

`FluentIcons` is re-exported by `morph_expressive.dart`. API (`fluent_icons_kit-0.1.2/lib/fluent_icons_kit.dart`):
`FluentIcons.line.<name>` is the outlined (regular) glyph, `FluentIcons.filled.<name>` the filled glyph; both are `IconData`
(fonts `FluentKitLine`, `FluentKitFilled`). Names are snake_case (`compass_northwest`, `arrow_download`, `error_circle`).
These are getters on a const object, so they cannot appear in `const` expressions.

Feature code does not call `FluentIcons` directly: use `AppIcons` (`app/lib/shared/widgets/app_icons.dart`), one `AppIcon`
per concept with `.regular` and `.filled` and `resolve(selected:)`:

```dart
Icon(AppIcons.favorite.resolve(selected: isFavourite), size: IconSizeTokens.medium)
MorphNavigationBarDestination(
  icon: AppIcons.explore.regular,
  selectedIcon: AppIcons.explore.filled,
  label: l10n.navExplore,
)
```

Rule: filled = active/selected, regular = inactive (design/system/iconography/README.md). Concept names in `AppIcons`: explore,
library, colors, provider, menu, back, chevronRight, more, search, filter, sort, gridDensity, favorite, folder, folderOpen, download,
history, share, openExternal, add, edit, delete, close, check, refresh, settings, theme, language, key, storage, info, warning,
error, wifiOff. Icon-only controls need a tooltip/semantic label and a 48 dp target.
