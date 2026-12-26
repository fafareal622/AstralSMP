//! Ability icons and the small digits used for cooldowns.
//!
//! Every image is 16 tall with the drawing at the top. Minecraft won't lift a glyph by
//! more than its own height, so the empty half is what lets these sit above the bar.

use crate::canvas::{Canvas, Rgb, WHITE};
use image::RgbaImage;

pub const HEIGHT: u32 = 16;

const VORTEX: [&str; 8] =
    ["..####..", ".#oooo#.", "#o.##.o#", "#o#..#o#", "#o#.w#o#", "#o.##..#", ".#oooo..", "..####.#"];
const BATH: [&str; 8] =
    [".w..w..w", "w..w..w.", ".w..w..w", "........", "########", "#oooooo#", ".#oooo#.", "..####.#"];
const DASH: [&str; 8] =
    ["....www.", "...ww...", "..ww....", ".wwwww#.", "...w##..", "..w##...", ".w##....", "##......"];
const INSTINCT: [&str; 8] =
    ["..####..", ".#....#.", "#..ww..#", "#.wwww.#", "#.wwww.#", "#..ww..#", ".#....#.", "..####.."];

const READY: [&str; 7] = [
    "........................",
    "........................",
    "###..####..##..###..#..#",
    "#..#.#....#..#.#..#.#..#",
    "###..###..####.#..#..###",
    "#.#..#....#..#.#..#....#",
    "#..#.####.#..#.###...##.",
];
/// Digits, ':' and '-', in the order of `DIGIT_CHARS`.
pub const DIGIT_CHARS: &str = "0123456789:-";
const DIGITS: [[&str; 7]; 12] = [
    [".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."],
    ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", "#####"],
    [".###.", "#...#", "....#", "..##.", ".#...", "#...#", "#####"],
    [".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###."],
    ["...##", "..#.#", ".#..#", "#...#", "#####", "....#", "....#"],
    ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    ["..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."],
    ["#####", "#...#", "....#", "...#.", "..#..", "..#..", "..#.."],
    [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    [".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."],
    [".....", "#....", "#....", ".....", ".....", "#....", "#...."],
    [".....", ".....", ".....", "#####", ".....", ".....", "....."],
];

fn icon(rows: &[&str], edge: Rgb, fill: Rgb) -> RgbaImage {
    let mut c = Canvas::new(8, HEIGHT);
    c.art(rows, 0, 0, false, |ch| match ch {
        '#' => edge,
        'o' => fill,
        _ => WHITE,
    });
    c.fix_width()
}

/// File name and image of each icon, in codepoint order.
pub fn icons() -> [(&'static str, RgbaImage); 5] {
    let (cyan, blue) = ((172, 244, 255), (46, 142, 224));
    let (gold, amber) = ((255, 205, 70), (255, 160, 30));
    let mut ready = Canvas::new(READY[0].len() as u32, HEIGHT);
    ready.art(&READY, 0, 0, false, |_| WHITE);
    [
        ("vortex", icon(&VORTEX, cyan, blue)),
        ("bath", icon(&BATH, cyan, blue)),
        ("dash", icon(&DASH, gold, amber)),
        ("instinct", icon(&INSTINCT, gold, amber)),
        ("ready", ready.fix_width()),
    ]
}

/// One row of 5 pixel wide cells. White, so the plugin can colour them.
pub fn digits() -> RgbaImage {
    let mut c = Canvas::new(5 * DIGITS.len() as u32, HEIGHT);
    for (i, rows) in DIGITS.iter().enumerate() {
        c.art(rows, i as i32 * 5, 0, false, |_| WHITE);
    }
    c.img
}
