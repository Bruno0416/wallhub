//! "Fit my screen": how much of an image is cropped, and whether it must be upscaled, when it
//! covers a screen while keeping its proportions (centre crop). Pure maths; the downloaded file
//! is never modified.
//!
//! ```text
//! scale = max(sw / iw, sh / ih)
//! visible = (sw / scale) * (sh / scale)
//! crop = 1 - visible / (iw * ih)
//! upscaling = scale > 1
//! ```

use crate::domain::model::{FitClass, FitFilter, FitResult, ScreenSpec};

/// Upper crop bound of each class, inclusive.
pub const PERFECT_MAX_CROP: f64 = 0.03;
pub const EXCELLENT_MAX_CROP: f64 = 0.10;
pub const COMPATIBLE_MAX_CROP: f64 = 0.25;
pub const FLEXIBLE_MAX_CROP: f64 = 0.40;

/// Tolerance for floating-point noise in scale and crop comparisons.
const EPSILON: f64 = 1e-9;

pub fn class_for_crop(crop: f64) -> FitClass {
    if crop <= PERFECT_MAX_CROP + EPSILON {
        FitClass::Perfect
    } else if crop <= EXCELLENT_MAX_CROP + EPSILON {
        FitClass::Excellent
    } else if crop <= COMPATIBLE_MAX_CROP + EPSILON {
        FitClass::Compatible
    } else if crop <= FLEXIBLE_MAX_CROP + EPSILON {
        FitClass::Flexible
    } else {
        FitClass::Any
    }
}

/// Upper crop bound of `class`, inclusive; `None` for [`FitClass::Any`].
pub fn max_crop(class: FitClass) -> Option<f64> {
    match class {
        FitClass::Perfect => Some(PERFECT_MAX_CROP),
        FitClass::Excellent => Some(EXCELLENT_MAX_CROP),
        FitClass::Compatible => Some(COMPATIBLE_MAX_CROP),
        FitClass::Flexible => Some(FLEXIBLE_MAX_CROP),
        FitClass::Any => None,
    }
}

/// Whether `filter` can only accept images of its screen's orientation: `Some(true)` portrait,
/// `Some(false)` landscape, `None` when an image of the other orientation (or a square one) may
/// still pass. A square image is the least-cropped image of the other orientation; when even it
/// exceeds the class's crop bound, every image of the other orientation does too, so a provider
/// may narrow its remote query by orientation without dropping anything the filter would accept.
pub fn implied_orientation(filter: &FitFilter) -> Option<bool> {
    let limit = max_crop(filter.max_class)?;
    let (w, h) = (filter.screen.width_px, filter.screen.height_px);
    if w == 0 || h == 0 || w == h {
        return None;
    }
    let (short, long) = (f64::from(w.min(h)), f64::from(w.max(h)));
    let square_crop = 1.0 - short / long;
    (square_crop > limit + EPSILON).then_some(h > w)
}

/// Evaluates an image against a screen. `None` when any dimension is zero.
pub fn evaluate(image_width: u32, image_height: u32, screen: ScreenSpec) -> Option<FitResult> {
    if image_width == 0 || image_height == 0 || screen.width_px == 0 || screen.height_px == 0 {
        return None;
    }
    let (iw, ih) = (f64::from(image_width), f64::from(image_height));
    let (sw, sh) = (f64::from(screen.width_px), f64::from(screen.height_px));
    let scale = (sw / iw).max(sh / ih);
    let visible = (sw / scale) * (sh / scale);
    let crop = (1.0 - visible / (iw * ih)).clamp(0.0, 1.0);
    let crop = if crop < EPSILON { 0.0 } else { crop };
    Some(FitResult {
        scale,
        crop_fraction: crop,
        requires_upscaling: scale > 1.0 + EPSILON,
        class: class_for_crop(crop),
    })
}

/// Largest scale a filter accepts: 1 without upscaling, `1 + max_upscale_percent / 100` with a
/// bounded upscale, `None` when any upscale is accepted.
pub fn max_scale(filter: &FitFilter) -> Option<f64> {
    match (filter.allow_upscaling, filter.max_upscale_percent) {
        (false, _) => Some(1.0),
        (true, Some(p)) => Some(1.0 + f64::from(p) / 100.0),
        (true, None) => None,
    }
}

/// Whether an image passes a fit filter. Images with unknown/zero size never pass a strict
/// filter; `FitClass::Any` with unbounded upscaling accepts everything.
pub fn accepts(filter: &FitFilter, image_width: u32, image_height: u32) -> bool {
    let limit = max_scale(filter);
    if filter.max_class == FitClass::Any && limit.is_none() {
        return true;
    }
    match evaluate(image_width, image_height, filter.screen) {
        Some(r) => r.class <= filter.max_class && limit.is_none_or(|max| r.scale <= max + EPSILON),
        None => false,
    }
}

/// Smallest image size (width, height) that can cover the screen within the filter's scale
/// limit: an image passes only if both sides are at least this large. `None` when any upscale is
/// accepted (no size bound). Providers with a native "at least" filter use it to skip images the
/// local refinement would discard anyway.
pub fn min_source_size(filter: &FitFilter) -> Option<(u32, u32)> {
    let max = max_scale(filter)?;
    let side = |px: u32| -> u32 {
        // Ceil with a small tolerance so 1.5 × 720 = 1080 keeps 720, not 721.
        let v = (f64::from(px) / max - EPSILON).ceil();
        (v.max(1.0)) as u32
    };
    Some((side(filter.screen.width_px), side(filter.screen.height_px)))
}

#[cfg(test)]
mod tests {
    use super::*;

    const PHONE: ScreenSpec = ScreenSpec {
        width_px: 1080,
        height_px: 2400,
    };

    fn eval(w: u32, h: u32) -> FitResult {
        evaluate(w, h, PHONE).expect("valid size")
    }

    #[test]
    fn orientation_is_implied_only_when_no_other_shape_could_pass() {
        let f = |w, h, class| FitFilter {
            screen: ScreenSpec {
                width_px: w,
                height_px: h,
            },
            max_class: class,
            allow_upscaling: true,
            max_upscale_percent: Some(50),
        };
        // 20:9 phone: a square image already crops 55 %.
        assert_eq!(
            implied_orientation(&f(1080, 2400, FitClass::Flexible)),
            Some(true)
        );
        assert_eq!(
            implied_orientation(&f(2400, 1080, FitClass::Flexible)),
            Some(false)
        );
        // Foldable inner screen (0.83): a 4:3 landscape image crops 37.5 %, inside Flexible.
        assert_eq!(
            implied_orientation(&f(1840, 2208, FitClass::Flexible)),
            None
        );
        assert!(
            evaluate(
                2000,
                1500,
                ScreenSpec {
                    width_px: 1840,
                    height_px: 2208
                }
            )
            .is_some_and(|r| r.class <= FitClass::Flexible)
        );
        // A stricter class on the same screen rules the other orientation out.
        assert_eq!(
            implied_orientation(&f(1840, 2208, FitClass::Excellent)),
            Some(true)
        );
        assert_eq!(implied_orientation(&f(1080, 2400, FitClass::Any)), None);
        assert_eq!(implied_orientation(&f(1500, 1500, FitClass::Perfect)), None);
    }

    #[test]
    fn reference_table_for_1080x2400() {
        let cases: [(u32, u32, f64, bool); 6] = [
            (1080, 2400, 0.0, false),
            (1104, 2448, 0.002, false),
            (1440, 3200, 0.0, false),
            (1632, 2912, 0.197, false),
            (2160, 3840, 0.20, false),
            (1080, 1920, 0.20, true),
        ];
        for (w, h, crop, up) in cases {
            let r = eval(w, h);
            assert!(
                (r.crop_fraction - crop).abs() < 0.0006,
                "{w}x{h}: crop {}",
                r.crop_fraction
            );
            assert_eq!(r.requires_upscaling, up, "{w}x{h}");
        }
        assert_eq!(eval(1080, 2400).class, FitClass::Perfect);
        assert_eq!(eval(1104, 2448).class, FitClass::Perfect);
        assert_eq!(eval(1632, 2912).class, FitClass::Compatible);
        assert_eq!(eval(2160, 3840).class, FitClass::Compatible);
    }

    #[test]
    fn landscape_image_on_portrait_phone_is_heavily_cropped() {
        let r = eval(3840, 2160);
        // Visible width = 2160 * 1080 / 2400 = 972 of 3840 → crop ≈ 74.7 %.
        assert!((r.crop_fraction - 0.746_875).abs() < 1e-6);
        assert_eq!(r.class, FitClass::Any);
        // Its height (2160) is below the screen height (2400): covering needs upscaling.
        assert!(r.requires_upscaling);
    }

    #[test]
    fn upscaling_is_independent_of_crop() {
        let r = eval(540, 1200); // same ratio, half size
        assert_eq!(r.crop_fraction, 0.0);
        assert!(r.requires_upscaling);
        assert_eq!(r.class, FitClass::Perfect);
    }

    #[test]
    fn class_boundaries_are_inclusive() {
        assert_eq!(class_for_crop(0.03), FitClass::Perfect);
        assert_eq!(class_for_crop(0.030_001), FitClass::Excellent);
        assert_eq!(class_for_crop(0.10), FitClass::Excellent);
        assert_eq!(class_for_crop(0.25), FitClass::Compatible);
        assert_eq!(class_for_crop(0.40), FitClass::Flexible);
        assert_eq!(class_for_crop(0.400_001), FitClass::Any);
    }

    #[test]
    fn degenerate_sizes() {
        assert!(evaluate(0, 100, PHONE).is_none());
        assert!(evaluate(100, 0, PHONE).is_none());
        assert!(
            evaluate(
                100,
                100,
                ScreenSpec {
                    width_px: 0,
                    height_px: 10
                }
            )
            .is_none()
        );
        let huge = evaluate(u32::MAX, u32::MAX, PHONE).unwrap();
        assert!(huge.crop_fraction.is_finite() && huge.scale > 0.0);
        let thin = evaluate(1, u32::MAX, PHONE).unwrap();
        assert!(thin.crop_fraction.is_finite() && thin.requires_upscaling);
    }

    #[test]
    fn filter_acceptance() {
        let strict = FitFilter {
            screen: PHONE,
            max_class: FitClass::Excellent,
            allow_upscaling: false,
            max_upscale_percent: None,
        };
        assert!(accepts(&strict, 1440, 3200));
        assert!(!accepts(&strict, 2160, 3840)); // 20 % crop
        assert!(!accepts(&strict, 540, 1200)); // needs upscaling
        assert!(!accepts(&strict, 0, 0));
        let any = FitFilter {
            screen: PHONE,
            max_class: FitClass::Any,
            allow_upscaling: true,
            max_upscale_percent: None,
        };
        assert!(accepts(&any, 3840, 2160));
        assert!(accepts(&any, 0, 0));
    }

    /// The "Fits my screen" default since 0.6.0 (docs/architecture/pagination.md#fit-my-screen):
    /// up to 40 % crop, up to 1.5× upscale.
    const PHONE_DEFAULT: FitFilter = FitFilter {
        screen: PHONE,
        max_class: FitClass::Flexible,
        allow_upscaling: true,
        max_upscale_percent: Some(50),
    };

    #[test]
    fn phone_default_accepts_common_portrait_wallpapers() {
        // 9:16 phone wallpaper on a 9:20 screen: 20 % crop, 1.17× upscale.
        assert!(accepts(&PHONE_DEFAULT, 1152, 2048));
        // The same ratio at 864x1536 needs 1.56×: too soft.
        assert!(!accepts(&PHONE_DEFAULT, 864, 1536));
        // Full HD 9:16 on 1080x2400: 20 % crop, 1.25× upscale.
        assert!(accepts(&PHONE_DEFAULT, 1080, 1920));
        // 2:3 portrait photo: 32.5 % crop, no upscale.
        assert!(accepts(&PHONE_DEFAULT, 4000, 6000));
        // 3:4 portrait: 40 % crop, at the inclusive bound.
        assert!(accepts(&PHONE_DEFAULT, 3000, 4000));
        // Exact screen ratio, two thirds of the size: 1.5× upscale, at the bound.
        assert!(accepts(&PHONE_DEFAULT, 720, 1600));
    }

    #[test]
    fn phone_default_rejects_what_would_look_wrong() {
        // Landscape on a portrait phone: 75 % crop.
        assert!(!accepts(&PHONE_DEFAULT, 3840, 2160));
        // Square: 55 % crop.
        assert!(!accepts(&PHONE_DEFAULT, 2000, 2000));
        // Right ratio but tiny: 2× upscale is blurry.
        assert!(!accepts(&PHONE_DEFAULT, 540, 1200));
        // 4:5 portrait: 44 % crop.
        assert!(!accepts(&PHONE_DEFAULT, 4000, 5000));
        assert!(!accepts(&PHONE_DEFAULT, 0, 0));
    }

    #[test]
    fn bounded_upscale_limit_is_inclusive() {
        let f = FitFilter {
            screen: PHONE,
            max_class: FitClass::Any,
            allow_upscaling: true,
            max_upscale_percent: Some(50),
        };
        assert!(accepts(&f, 720, 1600)); // exactly 1.5×
        assert!(!accepts(&f, 719, 1599)); // just above 1.5×
        // `max_upscale_percent` is ignored without `allow_upscaling`.
        let no_up = FitFilter {
            allow_upscaling: false,
            ..f
        };
        assert!(!accepts(&no_up, 720, 1600));
        assert!(accepts(&no_up, 1080, 2400));
    }

    #[test]
    fn min_source_size_follows_the_scale_limit() {
        assert_eq!(min_source_size(&PHONE_DEFAULT), Some((720, 1600)));
        let strict = FitFilter {
            allow_upscaling: false,
            ..PHONE_DEFAULT
        };
        assert_eq!(min_source_size(&strict), Some((1080, 2400)));
        let unbounded = FitFilter {
            max_upscale_percent: None,
            ..PHONE_DEFAULT
        };
        assert_eq!(min_source_size(&unbounded), None);
        // An odd screen rounds up: 1264 / 1.5 = 842.67 → 843.
        let odd = FitFilter {
            screen: ScreenSpec {
                width_px: 1264,
                height_px: 2780,
            },
            ..PHONE_DEFAULT
        };
        assert_eq!(min_source_size(&odd), Some((843, 1854)));
        // Every image at the minimum size passes the scale check.
        let (w, h) = min_source_size(&odd).unwrap();
        let r = evaluate(w, h, odd.screen).unwrap();
        assert!(r.scale <= 1.5 + 1e-9);
    }
}
