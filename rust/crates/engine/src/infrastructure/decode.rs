//! Bounded image decoding for colour analysis (jpeg, png, webp).
//!
//! Decoding is CPU work: callers run it on the blocking pool. Inputs are untrusted files from a
//! provider CDN, so size and dimensions are capped before and during decoding (no memory bombs).

use std::io::BufReader;
use std::path::Path;

use image::{ImageReader, Limits, imageops::FilterType};

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::ErrorKind;

/// Largest file accepted for analysis: whatever the thumbnail cache accepts
/// (`cache::MAX_THUMB_BYTES`).
pub const MAX_INPUT_BYTES: u64 = crate::infrastructure::cache::MAX_THUMB_BYTES;
/// Largest accepted width or height (pixels).
pub const MAX_DIMENSION: u32 = 4096;
/// The analysis buffer fits in this square.
pub const SAMPLE_SIZE: u32 = 64;
/// Decoder allocation ceiling (a 4096x4096 RGBA frame is 64 MiB).
const MAX_ALLOC_BYTES: u64 = 96 * 1024 * 1024;

/// A small RGBA sample of an image, row-major, 4 bytes per pixel.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Sample {
    pub width: u32,
    pub height: u32,
    pub rgba: Vec<u8>,
}

/// Decodes `path` into a sample of at most 64x64 pixels.
///
/// Errors: `IntegrityFailure` (too large, unsupported or corrupt image), `StorageFailure`
/// (cannot read the file).
pub fn decode_sample(path: &Path) -> CoreResult<Sample> {
    let meta = std::fs::metadata(path)?;
    if meta.len() > MAX_INPUT_BYTES {
        return Err(refused("file too large for analysis"));
    }
    let file = std::fs::File::open(path)?;
    let reader = ImageReader::new(BufReader::new(file))
        .with_guessed_format()
        .map_err(CoreError::from)?;
    sample_from(reader)
}

fn sample_from<R: std::io::BufRead + std::io::Seek>(
    mut reader: ImageReader<R>,
) -> CoreResult<Sample> {
    let mut limits = Limits::default();
    limits.max_image_width = Some(MAX_DIMENSION);
    limits.max_image_height = Some(MAX_DIMENSION);
    limits.max_alloc = Some(MAX_ALLOC_BYTES);
    reader.limits(limits);
    let decoded = reader.decode().map_err(|e| {
        tracing::debug!(error = %e, "image decode refused");
        refused("image could not be decoded")
    })?;
    let small = if decoded.width() > SAMPLE_SIZE || decoded.height() > SAMPLE_SIZE {
        decoded.resize(SAMPLE_SIZE, SAMPLE_SIZE, FilterType::Triangle)
    } else {
        decoded
    };
    let rgba = small.to_rgba8();
    Ok(Sample {
        width: rgba.width(),
        height: rgba.height(),
        rgba: rgba.into_raw(),
    })
}

fn refused(message: &str) -> CoreError {
    CoreError::new(ErrorKind::IntegrityFailure, message)
}
