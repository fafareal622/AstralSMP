//! The Velocity Star's bar: a sweeping segment to time hits with, and a half circle
//! speed meter with a needle.

use crate::canvas::{Canvas, DARK, GREY, Rgb, WHITE, mix, round};
use image::RgbaImage;
use std::f64::consts::PI;

// These must match VelocityGlyphs in VelocityStar.java and Sweep.java
pub const SWEEP_STEPS: i32 = 16;
pub const LEVELS: i32 = 48;
const TRACK_LEFT: i32 = 10;
const TRACK_WIDTH: i32 = 162;
const SEGMENT: i32 = 32; // 20% of the bar

pub const WIDTH: i32 = 182;
pub const HEIGHT: i32 = 24;
const TOP: i32 = 10;
const MID: i32 = 91;

pub const METER_WIDTH: i32 = 72;
pub const METER_HEIGHT: i32 = 40;
/// Row the half circle stands on. The rows below are empty: they let the font lift it higher.
pub const METER_BASE: i32 = 30;
const METER_MID: i32 = METER_WIDTH / 2;

pub const GAUGE_WIDTH: i32 = 86;
pub const GAUGE_HEIGHT: i32 = 8;

const CORAL: Rgb = (255, 196, 180);
const CREAM: Rgb = (255, 238, 186);
const ICE: Rgb = (198, 244, 255);
const GOLD: Rgb = (255, 205, 70);
const INK: Rgb = (24, 22, 32);
const HEXAGRAM: [&str; 7] = ["...#...", "#######", ".#...#.", "..#.#..", ".#...#.", "#######", "...#..."];

#[derive(Clone, Copy, PartialEq)]
pub enum Look {
    Normal,
    Flow,
    Flash,
}

/// Coral to cream to ice blue, left to right.
fn pastel(t: f64) -> Rgb {
    if t < 0.5 { mix(CORAL, CREAM, t * 2.0) } else { mix(CREAM, ICE, t * 2.0 - 1.0) }
}

/// Left edge of the sweeping segment at each step.
pub fn segment_x(step: i32) -> i32 {
    TRACK_LEFT + round(f64::from(step * (TRACK_WIDTH - SEGMENT)) / f64::from(SWEEP_STEPS - 1))
}

pub fn bar(step: i32, look: Look) -> RgbaImage {
    let mut c = Canvas::new(WIDTH as u32, HEIGHT as u32);
    let (left, right) = (TRACK_LEFT, TRACK_LEFT + TRACK_WIDTH - 1);
    let flash = look == Look::Flash;
    let flow = look == Look::Flow;

    // soft light behind the bar, fading out towards the ends
    for x in left..=right {
        let fade = 1.0 - (f64::from(x - MID) / 86.0).abs();
        let tint = if flow { GOLD } else { pastel(f64::from(x - left) / f64::from(TRACK_WIDTH)) };
        for (y, strength) in [(TOP - 1, 60.0), (TOP, 110.0), (TOP + 10, 110.0), (TOP + 11, 60.0)] {
            c.set(x, y, tint, (fade * if flash { 2.0 * strength } else { strength }) as u8);
        }
    }

    // framed dark track
    c.rect(left - 1, TOP + 1, right + 1, TOP + 9, if flow { GOLD } else { WHITE }, 255);
    for y in TOP + 2..=TOP + 8 {
        for x in left..=right {
            let mut colour = mix(INK, (62, 56, 76), f64::from((y - TOP - 5).abs()) / 4.0);
            if flow {
                colour = mix(colour, pastel(f64::from(x - left) / f64::from(TRACK_WIDTH)), 0.55);
            }
            c.put(x, y, if flash { WHITE } else { colour });
        }
    }
    if !flash {
        // moon rock caps at both ends
        for x in 0..14 {
            for y in TOP + 2..=TOP + 8 {
                let crater = (x * 7 + y * 5) % 11 < 4;
                let colour = mix(INK, if crater { GREY } else { (176, 180, 190) }, f64::from(14 - x) / 14.0);
                c.put(left + x, y, colour);
                c.put(right - x, y, colour);
            }
        }
    }
    // end dots and arrows
    for (x, side) in [(left - 1, -1), (right + 1, 1)] {
        for dy in -1..=1 {
            c.put(x + side, TOP + 5 + dy, WHITE);
        }
        for i in 0..4i32 {
            for dy in -i..=i {
                let edge = i == 3 || dy.abs() == i;
                c.put(x + side * (3 + i), TOP + 5 + dy, if edge { (214, 218, 228) } else { INK });
            }
        }
    }

    // the sweeping segment
    let x0 = segment_x(step);
    c.rect(x0, TOP, x0 + SEGMENT - 1, TOP + 10, WHITE, 255);
    if !flash {
        for i in 1..SEGMENT - 1 {
            for y in TOP + 1..=TOP + 9 {
                let sheen = if y < TOP + 4 { 0.45 } else { 0.1 };
                c.put(x0 + i, y, mix(pastel(f64::from(i) / f64::from(SEGMENT)), WHITE, sheen));
            }
        }
        c.art(&HEXAGRAM, x0 + SEGMENT / 2 - 4, TOP + 2, false, |_| INK);
    }

    // the line to time hits against
    let line = if flash { GOLD } else { (10, 9, 14) };
    c.rect(MID - 2, TOP - 1, MID + 2, TOP + 11, (120, 122, 134), 255);
    c.rect(MID - 1, TOP - 1, MID + 1, TOP + 11, line, 255);
    c.fix_width()
}

/// The half circle. The needle goes from the left (slow) to the right (fast).
pub fn meter(level: i32, flow: bool) -> RgbaImage {
    let mut c = Canvas::new(METER_WIDTH as u32, METER_HEIGHT as u32);
    let value = f64::from(level) / f64::from(LEVELS);
    let craters = [(-7.0, 9.0, 4.2), (2.0, 13.0, 2.4), (8.0, 6.0, 3.0), (-1.0, 4.0, 2.0), (-11.0, 3.0, 2.0)];
    for y in 0..METER_BASE {
        for x in 0..METER_WIDTH {
            let (dx, dy) = (f64::from(x - METER_MID), f64::from(METER_BASE - 1 - y));
            let r = dx.hypot(dy);
            let along = 1.0 - dy.atan2(dx) / PI; // 0 on the left, 1 on the right
            if r < 17.5 {
                let mut colour = mix((236, 238, 242), (190, 194, 204), r / 17.5);
                if craters.iter().any(|(cx, cy, size)| (dx - cx).hypot(dy - cy) < *size) {
                    colour = mix(colour, (120, 124, 136), 0.55);
                }
                c.put(x, y, if flow { mix(colour, GOLD, 0.35) } else { colour });
            } else if r < 18.5 || (24.5..25.5).contains(&r) {
                c.put(x, y, if flow { GOLD } else { (226, 230, 238) });
            } else if r < 24.5 {
                let notch = [1.0 / 3.0, 2.0 / 3.0].iter().any(|n| (along - n).abs() * PI * r < 0.75);
                let colour = if notch {
                    GOLD
                } else if value > 0.0 && along <= value {
                    if flow { mix(pastel(along), GOLD, 0.45) } else { pastel(along) }
                } else {
                    (12, 11, 16)
                };
                c.put(x, y, colour);
            } else if r < 29.5 {
                let halo = if flow { GOLD } else { mix((186, 160, 255), (150, 235, 240), along) };
                c.set(x, y, halo, (110.0 * (29.5 - r) / 4.0) as u8);
            }
        }
    }
    needle(&mut c, PI * (1.0 - value));
    c.fix_width()
}

fn needle(c: &mut Canvas, angle: f64) {
    let (ux, uy) = (angle.cos(), angle.sin());
    // distance along the needle and away from its centre line
    let place = |x: i32, y: i32| {
        let (dx, dy) = (f64::from(x - METER_MID), f64::from(METER_BASE - 1 - y));
        (dx * ux + dy * uy, (dx * uy - dy * ux).abs())
    };
    // half width of the shape: a tapered blade with a diamond on the end
    let width = |along: f64| match along {
        a if (0.0..21.0).contains(&a) => 3.2 - a * 0.1,
        a if (22.0..28.5).contains(&a) => 2.9 - (a - 25.0).abs() * 0.9,
        _ => -1.0,
    };
    for y in 0..METER_BASE {
        for x in 0..METER_WIDTH {
            let (along, away) = place(x, y);
            let w = width(along);
            if w > 0.0 && away <= w {
                let gem = (4.0..7.0).contains(&along) || (14.0..18.0).contains(&along);
                let edge = away > w - 1.1;
                c.put(x, y, if edge { WHITE } else if gem { GOLD } else { INK });
            } else if (-1.0..29.5).contains(&along) && away <= width(along.clamp(0.0, 28.0)).max(0.0) + 1.0 {
                c.put(x, y, INK);
            }
        }
    }
}

/// The thin line under the bar, filled as far as the speed meter.
pub fn gauge(level: i32) -> RgbaImage {
    let mut c = Canvas::new(GAUGE_WIDTH as u32, GAUGE_HEIGHT as u32);
    c.rect(0, 0, GAUGE_WIDTH - 1, 3, (214, 218, 228), 255);
    c.rect(1, 1, GAUGE_WIDTH - 2, 2, DARK, 255);
    let inner = GAUGE_WIDTH - 2;
    for x in 0..inner * level / LEVELS {
        c.rect(1 + x, 1, 1 + x, 2, pastel(f64::from(x) / f64::from(inner)), 255);
    }
    c.fix_width()
}

pub fn bars() -> Vec<RgbaImage> {
    [Look::Normal, Look::Flow, Look::Flash]
        .into_iter()
        .flat_map(|look| (0..SWEEP_STEPS).map(move |step| bar(step, look)))
        .collect()
}

pub fn meters() -> Vec<RgbaImage> {
    [false, true].into_iter().flat_map(|flow| (0..=LEVELS).map(move |level| meter(level, flow))).collect()
}

pub fn gauges() -> Vec<RgbaImage> {
    (0..=LEVELS).map(gauge).collect()
}
