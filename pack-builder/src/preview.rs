//! Pictures of the bars, to check changes without opening Minecraft.

use crate::symbols;
use crate::ocean::{self, State};
use crate::velocity::{self, Look};
use image::codecs::gif::{GifEncoder, Repeat};
use image::{Delay, Frame, Rgba, RgbaImage, imageops};
use std::error::Error;
use std::fs::File;
use std::path::Path;

const SCALE: u32 = 4;
const BACKGROUND: Rgba<u8> = Rgba([62, 70, 66, 255]);

fn enlarge(image: &RgbaImage) -> RgbaImage {
    imageops::resize(image, image.width() * SCALE, image.height() * SCALE, imageops::Nearest)
}

fn scene(layers: &[(&RgbaImage, i64, i64)]) -> RgbaImage {
    let mut scene = RgbaImage::from_pixel(194, 60, BACKGROUND);
    for (image, x, y) in layers {
        imageops::overlay(&mut scene, *image, 6 + x, 4 + y);
    }
    scene
}

fn cooldowns(mut scene: RgbaImage, first: usize, top: i64) -> RgbaImage {
    let icons = symbols::icons();
    for (i, x, seconds) in [(first, 6, 75), (first + 1, 137, 0)] {
        let mut label = symbols::timer(seconds);
        if seconds == 0 {
            let tint = if first == 0 { [142, 240, 255] } else { [255, 246, 200] };
            for pixel in label.pixels_mut() {
                for channel in 0..3 {
                    pixel[channel] = (u16::from(pixel[channel]) * tint[channel] / 255) as u8;
                }
            }
        }
        imageops::overlay(&mut scene, &icons[i].1, 6 + x, 4 + top - 2);
        imageops::overlay(&mut scene, &label, 6 + x + 11, 4 + top - 2);
    }
    scene
}

fn ocean_scene(state: State) -> RgbaImage {
    cooldowns(scene(&[(&ocean::draw(state), 0, 20)]), 0, 20)
}

/// Laid out like the plugin does it.
fn velocity_scene(step: i32, look: Look, level: i32) -> RgbaImage {
    let meter = velocity::meter(level, look == Look::Flow);
    let left = i64::from(91 - velocity::METER_WIDTH / 2);
    cooldowns(scene(&[
        (&velocity::bar(step, look), 0, 21),
        (&meter, left, 0),
        (&velocity::gauge(level), i64::from(91 - velocity::GAUGE_WIDTH / 2), 44),
    ]), 2, 21)
}

fn gif(path: &Path, frames: Vec<RgbaImage>) -> Result<(), Box<dyn Error>> {
    let mut encoder = GifEncoder::new_with_speed(File::create(path)?, 20);
    encoder.set_repeat(Repeat::Infinite)?;
    for frame in frames {
        encoder.encode_frame(Frame::from_parts(enlarge(&frame), 0, 0, Delay::from_numer_denom_ms(50, 1)))?;
    }
    Ok(())
}

pub fn write(out: &Path) -> Result<(), Box<dyn Error>> {
    let stills = [
        ocean_scene(State::Rest { stage: 2, flash: false }),
        ocean_scene(State::Flow { level: 24, phase: 2, flash: false }),
        velocity_scene(3, Look::Normal, 0),
        velocity_scene(8, Look::Flash, 20),
        velocity_scene(13, Look::Normal, 34),
        velocity_scene(5, Look::Flow, 48),
    ];
    let mut sheet = RgbaImage::new(194 * 2, 60 * 3);
    for (i, still) in stills.iter().enumerate() {
        imageops::replace(&mut sheet, still, (i as i64 % 2) * 194, (i as i64 / 2) * 60);
    }
    enlarge(&sheet).save(out.join("preview.png"))?;

    let rising = (1..=ocean::STAGES).flat_map(|stage| {
        let rest = std::iter::repeat_n(State::Rest { stage, flash: false }, 6);
        (0..ocean::FRAMES).map(move |frame| State::Rising { stage, frame }).chain(rest)
    });
    let draining = (0..90).map(|i| State::Flow { level: ocean::LEVELS - i / 3, phase: i % ocean::PHASES, flash: false });
    gif(&out.join("ocean.gif"), rising.chain(draining).map(ocean_scene).collect())?;

    let mut level = 0;
    let velocity = (0..150).map(|tick| {
        let phase = tick % 30;
        let step = if phase < velocity::SWEEP_STEPS { phase } else { 30 - phase };
        let flow = tick > 100;
        if step == 8 && !flow {
            level = (level + 16).min(velocity::LEVELS);
        }
        let look = if flow { Look::Flow } else if tick > 5 && (7..=9).contains(&step) { Look::Flash } else { Look::Normal };
        velocity_scene(step, look, level)
    });
    gif(&out.join("velocity.gif"), velocity.collect())
}
