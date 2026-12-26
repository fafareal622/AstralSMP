//! The Ocean Star's combo bar: 5 combo stages, then a draining flow state.

use crate::canvas::{Canvas, DARK, GREY, Rgb, WHITE, mix, round};
use image::RgbaImage;
use std::f64::consts::PI;

// These must match OceanGlyphs in OceanStar.java
pub const STAGES: i32 = 5;
pub const FRAMES: i32 = 10;
pub const LEVELS: i32 = 30;
pub const PHASES: i32 = 8;

pub const WIDTH: i32 = 182;
pub const HEIGHT: i32 = 24;
const TOP: i32 = 10; // row where the bar itself starts
const MID: i32 = 91;

const CYAN: Rgb = (172, 244, 255);
const AQUA: Rgb = (105, 214, 245);
const BLUE: Rgb = (46, 142, 224);
const NAVY: Rgb = (16, 52, 88);
const FOAM: Rgb = (140, 236, 250);
const WATER: [Rgb; 9] = [
    (190, 250, 255), (140, 236, 250), (105, 214, 245), (74, 184, 238), (52, 152, 228),
    (46, 142, 224), (72, 178, 236), (124, 224, 248), (172, 244, 255),
];
/// Fill width either side of the middle, per stage.
const HALF: [i32; 6] = [0, 0, 24, 46, 66, 80];
/// Left and right edge of the dark track, per row.
const TRACK: [(i32, i32); 7] = [(8, 173), (6, 175), (4, 177), (2, 179), (4, 177), (6, 175), (8, 173)];
const CURL: [&str; 10] = [
    "...###...", "..#ooo#..", ".#o...##.", "#o..##...", "#o.#..#..", "#o.#.....", "#oo##....", ".#ooo###.",
    "..##ooooo", "....#####",
];
const WING: [&str; 11] = [
    "##.......", "#o##.....", "#ooo##...", ".#oooo##.", "..##oooo#", "....#####", "..##oooo#", ".#oooo##.",
    "#ooo##...", "#o##.....", "##.......",
];

#[derive(Clone, Copy, PartialEq)]
pub enum State {
    /// Waiting at a combo stage.
    Rest { stage: i32, flash: bool },
    /// Animating up to a combo stage.
    Rising { stage: i32, frame: i32 },
    /// Flow state, draining from `LEVELS` to 1.
    Flow { level: i32, phase: i32, flash: bool },
}

fn bubble(c: &mut Canvas, x: i32, y: i32, size: i32, alpha: u8) {
    let ring = [(1, 0), (2, 0), (0, 1), (3, 1), (0, 2), (3, 2), (1, 3), (2, 3)];
    match size {
        1 => c.blend(x, y, CYAN, alpha),
        2 => {
            for (dx, dy, colour) in [(0, 0, WHITE), (1, 0, CYAN), (0, 1, CYAN), (1, 1, AQUA)] {
                c.blend(x + dx, y + dy, colour, alpha);
            }
        }
        _ => {
            for (dx, dy) in ring {
                c.blend(x + dx, y + dy, CYAN, alpha);
            }
            c.blend(x + 1, y + 1, WHITE, alpha);
        }
    }
}

fn star(c: &mut Canvas, light: Rgb, white: bool) {
    let widths = [0, 0, 1, 2, 4, 5, 4, 2, 1, 0, 0];
    let shape: Vec<(i32, i32)> = widths
        .iter()
        .enumerate()
        .flat_map(|(y, w)| (-w..=*w).map(move |dx| (MID + dx, TOP + y as i32)))
        .collect();
    for &(x, y) in &shape {
        for oy in (-1..=1).filter(|oy| (TOP..=TOP + 10).contains(&(y + oy))) {
            for ox in -1..=1 {
                c.put(x + ox, y + oy, (8, 12, 18));
            }
        }
    }
    for &(x, y) in &shape {
        let core = (x - MID).abs() + (y - (TOP + 5)).abs() <= 2;
        c.put(x, y, if core || white { WHITE } else { light });
    }
}

/// One line per stage under the bar. `wipe` fills the next one while it animates.
fn pips(c: &mut Canvas, colour: Rgb, lit: i32, wipe: Option<f64>) {
    for i in 0..STAGES {
        let x = 50 + i * 17;
        c.rect(x, 22, x + 13, 23, DARK, 255);
        if i < lit {
            c.rect(x, 22, x + 13, 23, colour, 255);
        } else if let Some(t) = wipe.filter(|_| i == lit) {
            c.rect(x, 22, x + round(13.0 * t), 23, mix(WHITE, colour, t), 255);
        }
    }
}

pub fn draw(state: State) -> RgbaImage {
    let mut c = Canvas::new(WIDTH as u32, HEIGHT as u32);
    let (stage, rising, flow) = match state {
        State::Rest { stage, .. } => (stage, None, None),
        State::Rising { stage, frame } => (stage, Some(frame), None),
        State::Flow { level, phase, .. } => (STAGES, None, Some((level, phase))),
    };
    let flash = matches!(state, State::Rest { flash: true, .. } | State::Flow { flash: true, .. });
    let phase = flow.map_or(0, |(_, phase)| phase);
    let t = rising.map_or(1.0, |f| f64::from(f + 1) / f64::from(FRAMES));
    let ease = 1.0 - (1.0 - t).powi(2);
    let hit = flash || rising.is_some_and(|f| f < 2);
    let off = stage == 0;
    let (mut light, mut deep) = if off { (GREY, (70, 80, 95)) } else { (FOAM, BLUE) };
    if rising.is_some() && stage == 1 {
        light = mix(GREY, FOAM, ease);
        deep = mix((70, 80, 95), BLUE, ease);
    }

    for (row, (left, right)) in TRACK.iter().enumerate() {
        let y = TOP + 2 + row as i32;
        c.rect(*left, y, *right, y, DARK, 235);
    }

    let mut half = HALF[stage as usize];
    if rising.is_some() {
        let from = f64::from(HALF[stage as usize - 1]);
        half = round(from + (f64::from(half) - from) * ease);
    }
    if let Some((level, _)) = flow {
        half = round(14.0 + f64::from(level) / f64::from(LEVELS) * 66.0);
    }
    if half > 5 {
        draw_water(&mut c, half, t, rising, flow.is_some(), phase, hit);
        let edge = if rising.is_some() || stage == STAGES { WHITE } else { NAVY };
        for x in [MID - half, MID + half] {
            c.rect(x, TOP + 1, x, TOP + 9, edge, 255);
        }
    }

    draw_trim(&mut c, light, deep, hit, flow.is_some(), off);
    star(&mut c, light, hit || (flow.is_some() && phase < 3));

    if let Some(frame) = rising {
        draw_spray(&mut c, half, frame, ease, stage);
    }
    if flow.is_some() {
        for k in 0..16 {
            // bubbles rising out of the bar, looping every PHASES frames
            let side = if k % 2 == 1 { -1 } else { 1 };
            let x = MID + side * (8 + (k * 29) % (half - 8).max(12));
            let climb = (f64::from(phase * 12) / f64::from(PHASES) + f64::from(k * 5)) % 12.0;
            bubble(&mut c, x, TOP + 1 - round(climb), 1 + k % 3, if climb < 8.0 { 255 } else { 140 });
        }
        for x in 10..172 {
            let bright = (x + phase * 2) % 16 < 8;
            c.blend(x, TOP + 10, AQUA, if bright { 130 } else { 70 });
        }
    }

    match (flow, rising) {
        (Some((level, _)), _) => pips(&mut c, CYAN, (level * STAGES + LEVELS - 1) / LEVELS, None),
        (_, Some(_)) => pips(&mut c, AQUA, stage - 1, Some(ease)),
        _ => pips(&mut c, AQUA, stage, None),
    }
    c.fix_width()
}

fn draw_water(c: &mut Canvas, half: i32, t: f64, rising: Option<i32>, flow: bool, phase: i32, hit: bool) {
    let frame = f64::from(rising.unwrap_or(0));
    for dist in 0..=half {
        let d = f64::from(dist);
        let wobble = (f64::from(dist - phase * 3) / 24.0 * 2.0 * PI).sin();
        for row in 2..9 {
            let mut colour = WATER[row as usize - 1];
            if row == 4 + round((d / 4.0 - frame * 0.9).sin()) {
                colour = mix(colour, WHITE, 0.45); // ripple
            }
            if flow {
                // shine rolling from the middle to the sides
                let shine = (dist + (row - 5i32).abs() - phase * 3).rem_euclid(24);
                if let Some(s) = [0.85, 0.7, 0.5, 0.35, 0.2, 0.1].get(shine as usize) {
                    colour = mix(colour, WHITE, *s);
                }
            }
            if rising.is_some() && (d - t * f64::from(half)).abs() < 5.0 {
                colour = mix(colour, WHITE, 0.75);
            }
            if hit {
                colour = mix(colour, WHITE, 0.7);
            }
            c.blend(MID - dist, TOP + row, colour, 255);
            c.blend(MID + dist, TOP + row, colour, 255);
        }
        // crest rising out of the top of the bar
        let rise = if flow {
            round(1.4 + 1.6 * wobble)
        } else if rising.is_some() {
            round(3.0 * (1.0 - t * 0.5) * ((d - frame * 3.0) / 3.0).sin().max(0.0))
        } else {
            0
        };
        for k in 0..rise {
            let colour = if k == rise - 1 { CYAN } else { AQUA };
            for x in [MID - dist, MID + dist] {
                c.blend(x, TOP + 1 - k, colour, if flow { 230 } else { 255 });
            }
        }
    }
}

/// Wave trim with pearls, curled ends and the wings around the star.
fn draw_trim(c: &mut Canvas, light: Rgb, deep: Rgb, hit: bool, flow: bool, off: bool) {
    let bright = flow || hit;
    for x in 9..173 {
        c.put(x, TOP + 1, if bright { WHITE } else { light });
        c.put(x, TOP + 9, if bright { WHITE } else { deep });
        if (x - MID).rem_euclid(16) == 8 {
            c.put(x, TOP, if off { GREY } else { CYAN });
            c.put(x, TOP + 10, if off { GREY } else { AQUA });
        }
    }
    let colour = |ch| if ch == 'o' { deep } else if hit { WHITE } else { light };
    c.art(&CURL, 0, TOP, false, colour);
    c.art(&CURL, WIDTH - 9, TOP, true, colour);
    c.art(&WING, 77, TOP, false, colour);
    c.art(&WING, 96, TOP, true, colour);
}

/// Bubbles and spray thrown out while the bar grows.
fn draw_spray(c: &mut Canvas, half: i32, frame: i32, ease: f64, stage: i32) {
    for k in 0..12 {
        let side = if k % 2 == 1 { -1 } else { 1 };
        let x = MID + side * (10 + (k * 17) % half.max(20));
        let y = TOP + 1 - round(ease * f64::from(3 + k * 5 % 8));
        bubble(c, x, y, 1 + k % 3, if frame < 7 { 255 } else { (255 - (frame - 6) * 60) as u8 });
    }
    for x in [MID - half - 3 - frame / 2, MID + half + 3 + frame / 2] {
        for y in [TOP + 2 - frame % 3, TOP + 5, TOP + 8 + frame % 2] {
            c.blend(x, y, CYAN, (255 - frame * 18) as u8);
        }
    }
    if stage == 1 {
        // colour wakes up: pulses run down the empty track
        let pos = 14 + round(ease * 66.0);
        for (k, alpha) in [(0, 255), (6, 160), (12, 80)] {
            for y in TOP + 3..TOP + 8 {
                c.blend(MID - (pos - k), y, CYAN, alpha);
                c.blend(MID + (pos - k), y, CYAN, alpha);
            }
        }
    }
}

/// Every image, in the order the plugin expects.
pub fn glyphs() -> Vec<RgbaImage> {
    let rest = |flash| (0..=STAGES).map(move |stage| State::Rest { stage, flash });
    let rising = (1..=STAGES).flat_map(|stage| (0..FRAMES).map(move |frame| State::Rising { stage, frame }));
    let flow = (1..=LEVELS).flat_map(|level| (0..PHASES).map(move |phase| State::Flow { level, phase, flash: false }));
    let flash = (1..=LEVELS).map(|level| State::Flow { level, phase: 0, flash: true });
    rest(false).chain(rest(true)).chain(rising).chain(flow).chain(flash).map(draw).collect()
}
