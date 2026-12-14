package io.github.bruno0416.app.app.theme

/**
 * Alpha tokens for content over wallpapers (`design/system/tokens/wallhub.tokens.json`, group
 * `opacity`). Each value is the share of `AppTheme.colors.imageScrim` laid under `onImage` content;
 * the contrast they guarantee is verified in `design/system/accessibility/contrast-report.md`.
 * Only tokens with a consumer are mirrored; add the others when a surface uses them.
 */
object Opacity {
    /** `opacity.badgeBackdrop`: provider badge / counter pill behind `onImage` text (>= 4.5:1 on white). */
    const val BadgeBackdrop: Float = 0.62f
}
