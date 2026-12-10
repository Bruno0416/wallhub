//! Pure helpers: colour parsing/matching and fit-my-screen maths. Synchronous: no I/O.

use engine::domain::model::{ColorMatch, FitResult, ScreenSpec};
use flutter_rust_bridge::frb;

/// Parses `#RGB`, `RGB`, `#RRGGBB` or `RRGGBB` (case-insensitive) into `0xRRGGBB`.
#[frb(sync)]
pub fn color_parse_hex(input: String) -> Option<u32> {
    engine::domain::colors::parse_hex(&input)
}

/// `#RRGGBB` upper-case.
#[frb(sync)]
pub fn color_format_hex(rgb: u32) -> String {
    engine::domain::colors::format_hex(rgb)
}

/// Nearest palette colour in OKLab. `None` when the palette is empty.
#[frb(sync)]
pub fn color_nearest(palette: Vec<u32>, rgb: u32) -> Option<ColorMatch> {
    engine::domain::colors::nearest(&palette, rgb)
}

/// Crop/upscale evaluation of an image for a screen. `None` for degenerate sizes.
#[frb(sync)]
pub fn fit_evaluate(image_width: u32, image_height: u32, screen: ScreenSpec) -> Option<FitResult> {
    engine::domain::fit::evaluate(image_width, image_height, screen)
}
