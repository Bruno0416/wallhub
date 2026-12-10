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

/// Whether an image passes a fit filter. Images with unknown/zero size never pass a strict
/// filter; `FitClass::Any` with upscaling allowed accepts everything.
pub fn accepts(filter: &FitFilter, image_width: u32, image_height: u32) -> bool {
    if filter.max_class == FitClass::Any && filter.allow_upscaling {
        return true;
    }
    match evaluate(image_width, image_height, filter.screen) {
        Some(r) => r.class <= filter.max_class && (filter.allow_upscaling || !r.requires_upscaling),
        None => false,
    }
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
        };
        assert!(accepts(&strict, 1440, 3200));
        assert!(!accepts(&strict, 2160, 3840)); // 20 % crop
        assert!(!accepts(&strict, 540, 1200)); // needs upscaling
        assert!(!accepts(&strict, 0, 0));
        let any = FitFilter {
            screen: PHONE,
            max_class: FitClass::Any,
            allow_upscaling: true,
        };
        assert!(accepts(&any, 3840, 2160));
        assert!(accepts(&any, 0, 0));
    }
}
