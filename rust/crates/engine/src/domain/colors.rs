//! Colour engine slice for v0.1.0: HEX parsing, sRGB → OKLab, nearest palette colour and
//! palette distance for local refinement.
//!
//! Written in this repository ([ADR-0021]): the conversions follow Björn Ottosson's published OKLab
//! definition (<https://bottosson.github.io/posts/oklab/>). No external colour library is used.
//!
//! [ADR-0021]: ../../../docs/architecture/decisions/0021-independent-colour-engine.md

use crate::domain::model::{ColorMatch, ColorMatchQuality, PaletteMatch};

/// OKLab distance at or below which a match is reported as close (OQ-012 working value).
pub const CLOSE_DISTANCE: f64 = 0.10;
/// OKLab distance at or below which a match is reported as approximate (OQ-012 working value).
pub const APPROXIMATE_DISTANCE: f64 = 0.20;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Oklab {
    pub l: f64,
    pub a: f64,
    pub b: f64,
}

/// Parses `#RGB`, `RGB`, `#RRGGBB` or `RRGGBB` (case-insensitive, surrounding spaces ignored).
pub fn parse_hex(input: &str) -> Option<u32> {
    let hex = input.trim();
    let hex = hex.strip_prefix('#').unwrap_or(hex);
    if !hex.chars().all(|c| c.is_ascii_hexdigit()) {
        return None;
    }
    match hex.len() {
        6 => u32::from_str_radix(hex, 16).ok(),
        3 => {
            let expanded: String = hex.chars().flat_map(|c| [c, c]).collect();
            u32::from_str_radix(&expanded, 16).ok()
        }
        _ => None,
    }
}

/// `#RRGGBB`, upper case.
pub fn format_hex(rgb: u32) -> String {
    format!("#{:06X}", rgb & 0xFF_FFFF)
}

fn srgb_channel_to_linear(c: u8) -> f64 {
    let c = f64::from(c) / 255.0;
    if c <= 0.04045 {
        c / 12.92
    } else {
        ((c + 0.055) / 1.055).powf(2.4)
    }
}

/// Converts `0xRRGGBB` (sRGB, D65) to OKLab.
pub fn to_oklab(rgb: u32) -> Oklab {
    let r = srgb_channel_to_linear(((rgb >> 16) & 0xFF) as u8);
    let g = srgb_channel_to_linear(((rgb >> 8) & 0xFF) as u8);
    let b = srgb_channel_to_linear((rgb & 0xFF) as u8);

    let l = 0.412_221_470_8 * r + 0.536_332_536_3 * g + 0.051_445_992_9 * b;
    let m = 0.211_903_498_2 * r + 0.680_699_545_1 * g + 0.107_396_956_6 * b;
    let s = 0.088_302_461_9 * r + 0.281_718_837_6 * g + 0.629_978_700_5 * b;

    let (l, m, s) = (l.cbrt(), m.cbrt(), s.cbrt());
    Oklab {
        l: 0.210_454_255_3 * l + 0.793_617_785_0 * m - 0.004_072_046_8 * s,
        a: 1.977_998_495_1 * l - 2.428_592_205_0 * m + 0.450_593_709_9 * s,
        b: 0.025_904_037_1 * l + 0.782_771_766_2 * m - 0.808_675_766_0 * s,
    }
}

/// Euclidean distance in OKLab (ΔEok).
pub fn distance(a: u32, b: u32) -> f64 {
    let (x, y) = (to_oklab(a), to_oklab(b));
    ((x.l - y.l).powi(2) + (x.a - y.a).powi(2) + (x.b - y.b).powi(2)).sqrt()
}

fn quality(requested: u32, matched: u32, d: f64) -> ColorMatchQuality {
    if requested & 0xFF_FFFF == matched & 0xFF_FFFF {
        ColorMatchQuality::Exact
    } else if d <= CLOSE_DISTANCE {
        ColorMatchQuality::Close
    } else if d <= APPROXIMATE_DISTANCE {
        ColorMatchQuality::Approximate
    } else {
        ColorMatchQuality::Distant
    }
}

/// Nearest palette colour to `rgb` in OKLab. Ties keep the earliest palette entry, so the
/// result is deterministic. `None` for an empty palette.
pub fn nearest(palette: &[u32], rgb: u32) -> Option<ColorMatch> {
    let rgb = rgb & 0xFF_FFFF;
    let mut best: Option<(u32, f64)> = None;
    for &candidate in palette {
        let d = distance(rgb, candidate);
        if best.is_none_or(|(_, bd)| d < bd) {
            best = Some((candidate & 0xFF_FFFF, d));
        }
    }
    best.map(|(matched, d)| ColorMatch {
        requested: rgb,
        matched,
        distance: d,
        quality: quality(rgb, matched, d),
    })
}

/// Smallest OKLab distance between `target` and any colour of a wallpaper palette; `None` when
/// the wallpaper has no colours. Used to order results by closeness inside one loaded page.
pub fn palette_distance(target: u32, colors: &[u32]) -> Option<f64> {
    colors
        .iter()
        .map(|&c| distance(target, c))
        .min_by(|a, b| a.total_cmp(b))
}

/// A dominant colour of an image with its share of the analysed pixels (`0.0..=1.0`).
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct WeightedColor {
    pub rgb: u32,
    pub weight: f64,
}

/// Equal weights for a palette that has none (provider palettes, extracted colours of remote
/// items): each colour counts `1 / n`.
pub fn uniform_weights(colors: &[u32]) -> Vec<WeightedColor> {
    let n = colors.len().max(1) as f64;
    colors
        .iter()
        .map(|&rgb| WeightedColor {
            rgb: rgb & 0xFF_FFFF,
            weight: 1.0 / n,
        })
        .collect()
}

/// How well a wallpaper palette answers a colour query (single colour or palette).
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PaletteScore {
    /// Mean coverage of the requested colours, `0.0..=1.0` (higher is better).
    pub score: f64,
    /// Distance used as tie-breaker (lower is better): the closest match for `Any`, the worst
    /// of the per-colour closest matches for `All`.
    pub distance: f64,
}

/// Coverage of one requested colour by a weighted palette: the summed weight of the palette
/// colours within [`CLOSE_DISTANCE`], each scaled by its closeness `1 - d / CLOSE_DISTANCE`.
/// `None` when no palette colour is within the bound. The second value is the smallest distance.
pub fn color_coverage(target: u32, palette: &[WeightedColor]) -> Option<(f64, f64)> {
    let mut coverage = 0.0;
    let mut best: Option<f64> = None;
    for c in palette {
        let d = distance(target, c.rgb);
        if d <= CLOSE_DISTANCE {
            coverage += c.weight.clamp(0.0, 1.0) * (1.0 - d / CLOSE_DISTANCE);
            best = Some(best.map_or(d, |b: f64| b.min(d)));
        }
    }
    best.map(|d| (coverage.min(1.0), d))
}

/// Scores a weighted palette against requested colours.
///
/// - `Any`: at least one requested colour has a palette colour within [`CLOSE_DISTANCE`].
/// - `All`: every requested colour has one.
///
/// The score is the mean coverage over the requested colours (a colour with no match counts 0),
/// so wallpapers where the requested colours cover more of the image rank first. `None` when the
/// item does not match, the request is empty or the palette is empty. Deterministic.
pub fn palette_score(
    targets: &[u32],
    palette: &[WeightedColor],
    mode: PaletteMatch,
) -> Option<PaletteScore> {
    if targets.is_empty() || palette.is_empty() {
        return None;
    }
    let mut total = 0.0;
    let mut matched = 0usize;
    let mut best_any = f64::INFINITY;
    let mut worst_all: f64 = 0.0;
    for &t in targets {
        if let Some((coverage, d)) = color_coverage(t, palette) {
            total += coverage;
            matched += 1;
            best_any = best_any.min(d);
            worst_all = worst_all.max(d);
        }
    }
    let ok = match mode {
        PaletteMatch::Any => matched > 0,
        PaletteMatch::All => matched == targets.len(),
    };
    ok.then(|| PaletteScore {
        score: total / targets.len() as f64,
        distance: match mode {
            PaletteMatch::Any => best_any,
            PaletteMatch::All => worst_all,
        },
    })
}

/// Hue angle of an OKLab colour in degrees, `0.0..360.0`.
pub fn hue_degrees(lab: Oklab) -> f64 {
    let h = lab.b.atan2(lab.a).to_degrees();
    if h < 0.0 { h + 360.0 } else { h }
}

/// Chroma of an OKLab colour.
pub fn chroma(lab: Oklab) -> f64 {
    (lab.a * lab.a + lab.b * lab.b).sqrt()
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The 29 colours Wallhaven accepts (docs/providers/wallhaven.md).
    const WALLHAVEN: [u32; 29] = [
        0x660000, 0x990000, 0xcc0000, 0xcc3333, 0xea4c88, 0x993399, 0x663399, 0x333399, 0x0066cc,
        0x0099cc, 0x66cccc, 0x77cc33, 0x669900, 0x336600, 0x666600, 0x999900, 0xcccc33, 0xffff00,
        0xffcc33, 0xff9900, 0xff6600, 0xcc6633, 0x996633, 0x663300, 0x000000, 0x999999, 0xcccccc,
        0xffffff, 0x424153,
    ];

    #[test]
    fn parses_hex_forms() {
        assert_eq!(parse_hex("#EC679C"), Some(0xEC679C));
        assert_eq!(parse_hex("ec679c"), Some(0xEC679C));
        assert_eq!(parse_hex("  #fff "), Some(0xFFFFFF));
        assert_eq!(parse_hex("0a3"), Some(0x00AA33));
        for bad in [
            "", "#", "#12", "#12345", "#1234567", "zzzzzz", "#12 456", "+12345",
        ] {
            assert_eq!(parse_hex(bad), None, "{bad}");
        }
        assert_eq!(format_hex(0xec679c), "#EC679C");
        assert_eq!(format_hex(0x00_00_0a), "#00000A");
    }

    #[test]
    fn oklab_reference_values() {
        // Reference values from Ottosson's post: white L=1, a=b=0; black L=0.
        let w = to_oklab(0xFFFFFF);
        assert!((w.l - 1.0).abs() < 1e-4 && w.a.abs() < 1e-4 && w.b.abs() < 1e-4);
        let k = to_oklab(0x000000);
        assert!(k.l.abs() < 1e-9 && k.a.abs() < 1e-9 && k.b.abs() < 1e-9);
        // sRGB red ≈ (0.6279, 0.2249, 0.1258).
        let r = to_oklab(0xFF0000);
        assert!(
            (r.l - 0.6279).abs() < 1e-3
                && (r.a - 0.2249).abs() < 1e-3
                && (r.b - 0.1258).abs() < 1e-3
        );
    }

    #[test]
    fn exact_match_is_exact() {
        for &c in &WALLHAVEN {
            let m = nearest(&WALLHAVEN, c).unwrap();
            assert_eq!((m.matched, m.quality), (c, ColorMatchQuality::Exact));
            assert!(m.distance < 1e-12);
        }
    }

    #[test]
    fn nearest_is_the_true_minimum() {
        // Brute-force check of the minimum over a grid of inputs.
        for r in (0..=255).step_by(51) {
            for g in (0..=255).step_by(51) {
                for b in (0..=255).step_by(51) {
                    let rgb = (r << 16) | (g << 8) | b;
                    let m = nearest(&WALLHAVEN, rgb).unwrap();
                    let min = WALLHAVEN
                        .iter()
                        .map(|&c| distance(rgb, c))
                        .fold(f64::INFINITY, f64::min);
                    assert!((m.distance - min).abs() < 1e-12);
                }
            }
        }
    }

    #[test]
    fn reference_example_pink() {
        // #EC679C is a light pink; its OKLab-nearest Wallhaven colour must be the pink entry.
        let m = nearest(&WALLHAVEN, 0xEC679C).unwrap();
        let min = WALLHAVEN
            .iter()
            .map(|&c| distance(0xEC679C, c))
            .fold(f64::INFINITY, f64::min);
        assert_eq!(m.distance, min);
        assert_eq!(m.matched, 0xEA4C88);
        assert_eq!(m.quality, ColorMatchQuality::Close);
    }

    #[test]
    fn greys_black_and_white() {
        assert_eq!(nearest(&WALLHAVEN, 0x050505).unwrap().matched, 0x000000);
        assert_eq!(nearest(&WALLHAVEN, 0xFAFAFA).unwrap().matched, 0xFFFFFF);
        assert_eq!(nearest(&WALLHAVEN, 0x9A9A9A).unwrap().matched, 0x999999);
        assert_eq!(nearest(&WALLHAVEN, 0xC8C8C8).unwrap().matched, 0xCCCCCC);
    }

    #[test]
    fn saturated_colours() {
        assert_eq!(nearest(&WALLHAVEN, 0xFFFF10).unwrap().matched, 0xFFFF00);
        assert_eq!(nearest(&WALLHAVEN, 0xD00000).unwrap().matched, 0xCC0000);
        assert_eq!(nearest(&WALLHAVEN, 0x0068D0).unwrap().matched, 0x0066CC);
    }

    #[test]
    fn ties_keep_first_entry_and_empty_palette_is_none() {
        let m = nearest(&[0x112233, 0x112233], 0x000000).unwrap();
        assert_eq!(m.matched, 0x112233);
        assert!(nearest(&[], 0x123456).is_none());
        // Deterministic across calls.
        assert_eq!(nearest(&WALLHAVEN, 0x7F3F9F), nearest(&WALLHAVEN, 0x7F3F9F));
    }

    #[test]
    fn palette_distance_picks_closest_colour() {
        assert_eq!(palette_distance(0x123456, &[]), None);
        let d = palette_distance(0xFF0000, &[0x0000FF, 0xFF0000]).unwrap();
        assert!(d < 1e-12);
    }

    fn w(rgb: u32, weight: f64) -> WeightedColor {
        WeightedColor { rgb, weight }
    }

    #[test]
    fn coverage_exact_and_approximate() {
        let palette = [w(0xFF0000, 0.6), w(0x0000FF, 0.4)];
        let (c, d) = color_coverage(0xFF0000, &palette).unwrap();
        assert!((c - 0.6).abs() < 1e-12 && d < 1e-12);
        // A slightly different red is still close but covers less.
        let (c2, d2) = color_coverage(0xF01010, &palette).unwrap();
        assert!(d2 > 0.0 && d2 <= CLOSE_DISTANCE && c2 < 0.6 && c2 > 0.0);
        // Green is far from both.
        assert_eq!(color_coverage(0x00FF00, &palette), None);
        assert_eq!(color_coverage(0x00FF00, &[]), None);
    }

    #[test]
    fn palette_score_modes() {
        let palette = [w(0xFF0000, 0.5), w(0x0000FF, 0.3), w(0xFFFFFF, 0.2)];
        let any = palette_score(&[0xFF0000, 0x00FF00], &palette, PaletteMatch::Any).unwrap();
        assert!((any.score - 0.25).abs() < 1e-12);
        assert_eq!(
            palette_score(&[0xFF0000, 0x00FF00], &palette, PaletteMatch::All),
            None
        );
        let all = palette_score(&[0xFF0000, 0x0000FF], &palette, PaletteMatch::All).unwrap();
        assert!((all.score - 0.4).abs() < 1e-12 && all.distance < 1e-12);
        assert_eq!(palette_score(&[], &palette, PaletteMatch::Any), None);
        assert_eq!(palette_score(&[0xFF0000], &[], PaletteMatch::Any), None);
    }

    #[test]
    fn palette_score_orders_by_coverage() {
        let mostly_red = [w(0xFF0000, 0.8), w(0x000000, 0.2)];
        let speck_of_red = [w(0x000000, 0.95), w(0xFF0000, 0.05)];
        let a = palette_score(&[0xFF0000], &mostly_red, PaletteMatch::Any).unwrap();
        let b = palette_score(&[0xFF0000], &speck_of_red, PaletteMatch::Any).unwrap();
        assert!(a.score > b.score);
        // Deterministic.
        assert_eq!(
            palette_score(&[0xFF0000], &mostly_red, PaletteMatch::Any),
            Some(a)
        );
    }

    #[test]
    fn uniform_weights_sum_to_one() {
        let u = uniform_weights(&[0x111111, 0x222222, 0x333333, 0x444444]);
        assert_eq!(u.len(), 4);
        assert!((u.iter().map(|c| c.weight).sum::<f64>() - 1.0).abs() < 1e-12);
        assert!(uniform_weights(&[]).is_empty());
    }
}
