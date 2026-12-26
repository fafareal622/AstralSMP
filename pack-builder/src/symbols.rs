//! Ability icons and the small digits used for cooldowns.
use crate::canvas::{Canvas, Rgb, WHITE};
use image::RgbaImage;

pub const HEIGHT: u32 = 28;
pub const DISABLED: u32 = 600;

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
    c.art(rows, 0, 1, false, |ch| match ch {
        '#' => edge,
        'o' => fill,
        _ => WHITE,
    });
    c.fix_width()
}

/// File name and image of each icon, in codepoint order.
pub fn icons() -> [(&'static str, RgbaImage); 4] {
    let (cyan, blue) = ((172, 244, 255), (46, 142, 224));
    let (gold, amber) = ((255, 205, 70), (255, 160, 30));
    [
        ("vortex", icon(&VORTEX, cyan, blue)),
        ("bath", icon(&BATH, cyan, blue)),
        ("dash", icon(&DASH, gold, amber)),
        ("instinct", icon(&INSTINCT, gold, amber)),
    ]
}

pub fn legacy_ready() -> RgbaImage {
    let mut c = Canvas::new(READY[0].len() as u32, HEIGHT);
    c.art(&READY, 0, 0, false, |_| WHITE);
    c.fix_width()
}

pub fn legacy_digits() -> RgbaImage {
    let mut c = Canvas::new(5 * DIGITS.len() as u32, HEIGHT);
    for (i, rows) in DIGITS.iter().enumerate() {
        c.art(rows, i as i32 * 5, 1, false, |_| WHITE);
    }
    c.img
}

/// A single fixed-width glyph keeps the label centered over any background.
pub fn timer(seconds: u32) -> RgbaImage {
    let mut c = Canvas::new(28, HEIGHT);
    c.rect(0, 0, 27, 9, crate::canvas::DARK, 230);
    if seconds == 0 {
        c.art(&READY, 2, 0, false, |_| WHITE);
    } else {
        let label = if seconds == DISABLED {
            "---".to_string()
        } else {
            format!("{}:{:02}", seconds / 60, seconds % 60)
        };
        let mut x = if seconds == DISABLED { 5 } else { 4 };
        for ch in label.chars() {
            c.art(&DIGITS[DIGIT_CHARS.find(ch).unwrap()], x, 1, false, |_| WHITE);
            x += if ch == ':' { 2 } else { 6 };
        }
    }
    c.img
}
