package io.github.bruno0416.app.app.theme

import io.github.bruno0416.fluent.icons.FluentIcons
import io.github.bruno0416.fluent.icons.IconPair

/**
 * Semantic icons of the app, each an [IconPair] (outline [IconPair.regular], solid [IconPair.filled]).
 *
 * Usage: `Icon(AppIcons.Favourite.regular, null)`, or for a toggle
 * `Icon(AppIcons.Favourite.resolve(selected), null)`. Screens use these names, never the Fluent
 * glyph names, so a glyph can be swapped in one place. Leading icons inside a tonal circle (rows of
 * `ExpressiveListSection`) are drawn with their filled side by the shared row (filled-first). Pairs are created lazily: no vector is
 * built until it is read. Directional glyphs mirror in RTL (`autoMirror`).
 */
object AppIcons {
    val Menu: IconPair = IconPair({ FluentIcons.Regular.LineHorizontal3 }, { FluentIcons.Filled.LineHorizontal3 })
    val Back: IconPair = IconPair({ FluentIcons.Regular.ArrowLeft }, { FluentIcons.Filled.ArrowLeft })
    val ChevronRight: IconPair = IconPair({ FluentIcons.Regular.ChevronRight }, { FluentIcons.Filled.ChevronRight })
    val ChevronUp: IconPair = IconPair({ FluentIcons.Regular.ChevronUp }, { FluentIcons.Filled.ChevronUp })
    val ChevronDown: IconPair = IconPair({ FluentIcons.Regular.ChevronDown }, { FluentIcons.Filled.ChevronDown })
    val Close: IconPair = IconPair({ FluentIcons.Regular.Dismiss }, { FluentIcons.Filled.Dismiss })
    val More: IconPair = IconPair({ FluentIcons.Regular.MoreVertical }, { FluentIcons.Filled.MoreVertical })
    /** Explore destination. */
    val Explore: IconPair = IconPair({ FluentIcons.Regular.CompassNorthwest }, { FluentIcons.Filled.CompassNorthwest })
    val Search: IconPair = IconPair({ FluentIcons.Regular.Search }, { FluentIcons.Filled.Search })
    /** Filter sheet (options). */
    val Filters: IconPair = IconPair({ FluentIcons.Regular.Options }, { FluentIcons.Filled.Options })
    /** Single filter. */
    val Filter: IconPair = IconPair({ FluentIcons.Regular.Filter }, { FluentIcons.Filled.Filter })
    val History: IconPair = IconPair({ FluentIcons.Regular.History }, { FluentIcons.Filled.History })
    /** Clear the search history. */
    val ClearHistory: IconPair = IconPair({ FluentIcons.Regular.HistoryDismiss }, { FluentIcons.Filled.HistoryDismiss })
    /** Copy a suggestion into the search field. */
    val FillQuery: IconPair = IconPair({ FluentIcons.Regular.ArrowUpLeft }, { FluentIcons.Filled.ArrowUpLeft })
    /** Colour palette. */
    val Colour: IconPair = IconPair({ FluentIcons.Regular.Color }, { FluentIcons.Filled.Color })
    val Sort: IconPair = IconPair({ FluentIcons.Regular.ArrowSort }, { FluentIcons.Filled.ArrowSort })
    val Portrait: IconPair = IconPair({ FluentIcons.Regular.RectanglePortrait }, { FluentIcons.Filled.RectanglePortrait })
    val Landscape: IconPair = IconPair({ FluentIcons.Regular.RectangleLandscape }, { FluentIcons.Filled.RectangleLandscape })
    val Square: IconPair = IconPair({ FluentIcons.Regular.Square }, { FluentIcons.Filled.Square })
    /** Image resolution. */
    val Resolution: IconPair = IconPair({ FluentIcons.Regular.Ruler }, { FluentIcons.Filled.Ruler })
    /** Content rating / purity. */
    val ContentRating: IconPair = IconPair({ FluentIcons.Regular.Shield }, { FluentIcons.Filled.Shield })
    /** Top list ranking. */
    val HighestRated: IconPair = IconPair({ FluentIcons.Regular.Star }, { FluentIcons.Filled.Star })
    val Toplist: IconPair = IconPair({ FluentIcons.Regular.Trophy }, { FluentIcons.Filled.Trophy })
    val Random: IconPair = IconPair({ FluentIcons.Regular.ArrowShuffle }, { FluentIcons.Filled.ArrowShuffle })
    val Date: IconPair = IconPair({ FluentIcons.Regular.Calendar }, { FluentIcons.Filled.Calendar })
    val Views: IconPair = IconPair({ FluentIcons.Regular.Eye }, { FluentIcons.Filled.Eye })
    val Image: IconPair = IconPair({ FluentIcons.Regular.Image }, { FluentIcons.Filled.Image })
    val Fullscreen: IconPair = IconPair({ FluentIcons.Regular.FullScreenMaximize }, { FluentIcons.Filled.FullScreenMaximize })
    val Zoom: IconPair = IconPair({ FluentIcons.Regular.ZoomIn }, { FluentIcons.Filled.ZoomIn })
    /** Open the source page in the browser. */
    val OpenSource: IconPair = IconPair({ FluentIcons.Regular.Open }, { FluentIcons.Filled.Open })
    val Tag: IconPair = IconPair({ FluentIcons.Regular.Tag }, { FluentIcons.Filled.Tag })
    val Hide: IconPair = IconPair({ FluentIcons.Regular.EyeOff }, { FluentIcons.Filled.EyeOff })
    val Info: IconPair = IconPair({ FluentIcons.Regular.Info }, { FluentIcons.Filled.Info })
    val Favourite: IconPair = IconPair({ FluentIcons.Regular.Heart }, { FluentIcons.Filled.Heart })
    /** Add to a collection / folder. */
    val Collections: IconPair = IconPair({ FluentIcons.Regular.FolderAdd }, { FluentIcons.Filled.FolderAdd })
    val Folder: IconPair = IconPair({ FluentIcons.Regular.Folder }, { FluentIcons.Filled.Folder })
    /** Library destination. */
    val Library: IconPair = IconPair({ FluentIcons.Regular.Library }, { FluentIcons.Filled.Library })
    val Download: IconPair = IconPair({ FluentIcons.Regular.ArrowDownload }, { FluentIcons.Filled.ArrowDownload })
    val Pause: IconPair = IconPair({ FluentIcons.Regular.Pause }, { FluentIcons.Filled.Pause })
    val Play: IconPair = IconPair({ FluentIcons.Regular.Play }, { FluentIcons.Filled.Play })
    val Grid: IconPair = IconPair({ FluentIcons.Regular.Grid }, { FluentIcons.Filled.Grid })
    val Settings: IconPair = IconPair({ FluentIcons.Regular.Settings }, { FluentIcons.Filled.Settings })
    /** Appearance settings. */
    val Appearance: IconPair = IconPair({ FluentIcons.Regular.PaintBrush }, { FluentIcons.Filled.PaintBrush })
    /** Theme mode. */
    val Theme: IconPair = IconPair({ FluentIcons.Regular.DarkTheme }, { FluentIcons.Filled.DarkTheme })
    val Language: IconPair = IconPair({ FluentIcons.Regular.LocalLanguage }, { FluentIcons.Filled.LocalLanguage })
    /** API key. */
    val ApiKey: IconPair = IconPair({ FluentIcons.Regular.Key }, { FluentIcons.Filled.Key })
    val Storage: IconPair = IconPair({ FluentIcons.Regular.Storage }, { FluentIcons.Filled.Storage })
    val Delete: IconPair = IconPair({ FluentIcons.Regular.Delete }, { FluentIcons.Filled.Delete })
    /** About screen / generic document. */
    val Document: IconPair = IconPair({ FluentIcons.Regular.Document }, { FluentIcons.Filled.Document })
    /** Open-source licences. */
    val Licences: IconPair = IconPair({ FluentIcons.Regular.Certificate }, { FluentIcons.Filled.Certificate })
    val Dark: IconPair = IconPair({ FluentIcons.Regular.WeatherMoon }, { FluentIcons.Filled.WeatherMoon })
    val Light: IconPair = IconPair({ FluentIcons.Regular.WeatherSunny }, { FluentIcons.Filled.WeatherSunny })
    /** Wallpaper provider. */
    val Provider: IconPair = IconPair({ FluentIcons.Regular.Globe }, { FluentIcons.Filled.Globe })
    val Lock: IconPair = IconPair({ FluentIcons.Regular.LockClosed }, { FluentIcons.Filled.LockClosed })
    /** Privacy (data stays on the device). */
    val Privacy: IconPair = IconPair({ FluentIcons.Regular.LockShield }, { FluentIcons.Filled.LockShield })
    /** Duplicate downloads policy. */
    val Duplicates: IconPair = IconPair({ FluentIcons.Regular.ImageCopy }, { FluentIcons.Filled.ImageCopy })
    /** Viewing only (no download offered). */
    val ViewOnly: IconPair = IconPair({ FluentIcons.Regular.Eye }, { FluentIcons.Filled.Eye })
    /** Clear cache. */
    val ClearCache: IconPair = IconPair({ FluentIcons.Regular.Broom }, { FluentIcons.Filled.Broom })
    val Add: IconPair = IconPair({ FluentIcons.Regular.Add }, { FluentIcons.Filled.Add })
    val Edit: IconPair = IconPair({ FluentIcons.Regular.Edit }, { FluentIcons.Filled.Edit })
    val Check: IconPair = IconPair({ FluentIcons.Regular.Checkmark }, { FluentIcons.Filled.Checkmark })
    val Copy: IconPair = IconPair({ FluentIcons.Regular.Copy }, { FluentIcons.Filled.Copy })
    val Share: IconPair = IconPair({ FluentIcons.Regular.Share }, { FluentIcons.Filled.Share })
    val Retry: IconPair = IconPair({ FluentIcons.Regular.ArrowClockwise }, { FluentIcons.Filled.ArrowClockwise })
    val Undo: IconPair = IconPair({ FluentIcons.Regular.ArrowUndo }, { FluentIcons.Filled.ArrowUndo })
    val Success: IconPair = IconPair({ FluentIcons.Regular.CheckmarkCircle }, { FluentIcons.Filled.CheckmarkCircle })
    val Error: IconPair = IconPair({ FluentIcons.Regular.ErrorCircle }, { FluentIcons.Filled.ErrorCircle })
    val Warning: IconPair = IconPair({ FluentIcons.Regular.Warning }, { FluentIcons.Filled.Warning })
    val Offline: IconPair = IconPair({ FluentIcons.Regular.WifiOff }, { FluentIcons.Filled.WifiOff })
    val Clock: IconPair = IconPair({ FluentIcons.Regular.Clock }, { FluentIcons.Filled.Clock })
    val Sparkle: IconPair = IconPair({ FluentIcons.Regular.Sparkle }, { FluentIcons.Filled.Sparkle })
    val Apps: IconPair = IconPair({ FluentIcons.Regular.Apps }, { FluentIcons.Filled.Apps })
    /** A person (developer profile). */
    val Person: IconPair = IconPair({ FluentIcons.Regular.Person }, { FluentIcons.Filled.Person })
    /** Source code. */
    val Code: IconPair = IconPair({ FluentIcons.Regular.Code }, { FluentIcons.Filled.Code })
    /** Credits and acknowledgements. */
    val Heart: IconPair = IconPair({ FluentIcons.Regular.Heart }, { FluentIcons.Filled.Heart })
    /** App permissions. */
    val Permissions: IconPair = IconPair({ FluentIcons.Regular.ShieldCheckmark }, { FluentIcons.Filled.ShieldCheckmark })
    /** Long reading page (privacy policy). */
    val Policy: IconPair = IconPair({ FluentIcons.Regular.DocumentText }, { FluentIcons.Filled.DocumentText })
    /** Trailing marker of a destination outside the app (opens the browser). */
    val External: IconPair = IconPair({ FluentIcons.Regular.ArrowUpRight }, { FluentIcons.Filled.ArrowUpRight })
}
