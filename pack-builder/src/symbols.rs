//! Ability icons and the small digits used for cooldowns.
use crate::canvas::{Canvas, Rgb, WHITE};
use image::RgbaImage;

pub const HEIGHT: u32 = 28;
/// Labels 0 to 600 are seconds. These two follow them.
pub const DISABLED: u32 = 601;
pub const ACTIVE: u32 = 602;
/// Height of the labels that sit above the Void bar's black hole instead of beside it.
pub const RAISED: u32 = 50;
/// Labels are drawn with twice the detail, so their corners can be rounded.
pub const DETAIL: u32 = 2;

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

/// The letters used by cooldown labels. The last row hangs below the line.
fn letter(ch: char) -> [&'static str; 8] {
    match ch {
        'R' => ["####.", "#...#", "#...#", "####.", "#..#.", "#...#", "#...#", "....."],
        'A' => [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#", "....."],
        'a' => [".....", ".....", ".###.", "....#", ".####", "#...#", ".####", "....."],
        'c' => [".....", ".....", ".###.", "#...#", "#....", "#...#", ".###.", "....."],
        'd' => ["....#", "....#", ".##.#", "#..##", "#...#", "#...#", ".####", "....."],
        'e' => [".....", ".....", ".###.", "#...#", "#####", "#....", ".####", "....."],
        'i' => ["#", ".", "#", "#", "#", "#", "#", "."],
        '%' => ["#...#", "#..#.", "...#.", "..#..", ".#...", ".#..#", "#...#", "....."],
        's' => [".....", ".....", ".####", "#....", ".###.", "....#", "####.", "....."],
        't' => [".#.", ".#.", "###", ".#.", ".#.", ".#.", "..#", "..."],
        'v' => [".....", ".....", "#...#", "#...#", "#...#", ".#.#.", "..#..", "....."],
        'y' => [".....", ".....", "#...#", "#...#", "#...#", ".####", "....#", "####."],
        _ => {
            let digit = DIGITS[DIGIT_CHARS.find(ch).expect("no such letter")];
            let mut rows = ["....."; 8];
            rows[..7].copy_from_slice(&digit);
            rows
        }
    }
}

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

/// Doubles a drawing and rounds its corners (the Scale2x method).
fn smooth(small: &[Vec<bool>]) -> Vec<Vec<bool>> {
    let at = |x: i32, y: i32| {
        y >= 0 && x >= 0 && small.get(y as usize).and_then(|row| row.get(x as usize)).copied().unwrap_or(false)
    };
    let mut big = vec![vec![false; small[0].len() * 2]; small.len() * 2];
    for y in 0..small.len() {
        for x in 0..small[0].len() {
            let (i, j) = (x as i32, y as i32);
            let (here, up, right, left, down) = (at(i, j), at(i, j - 1), at(i + 1, j), at(i - 1, j), at(i, j + 1));
            big[y * 2][x * 2] = if left == up && left != down && up != right { up } else { here };
            big[y * 2][x * 2 + 1] = if up == right && up != left && right != down { right } else { here };
            big[y * 2 + 1][x * 2] = if down == left && down != right && left != up { left } else { here };
            big[y * 2 + 1][x * 2 + 1] = if right == down && right != up && down != left { down } else { here };
        }
    }
    big
}

/// Plain white text for the plugin to colour. The shadow is a quarter as bright, which is how
/// Minecraft shades its own.
fn text(label: &str, width: usize, height: u32, centred: bool) -> RgbaImage {
    let letters: Vec<_> = label.chars().map(letter).collect();
    let length = letters.iter().map(|rows| rows[0].len() + 1).sum::<usize>() - 1;
    let mut x = if centred { (width - length) / 2 } else { 0 };
    let mut small = vec![vec![false; width]; 9];
    for rows in &letters {
        for (y, row) in rows.iter().enumerate() {
            for (i, _) in row.chars().enumerate().filter(|(_, c)| *c == '#') {
                small[y + 1][x + i] = true;
            }
        }
        x += rows[0].len() + 1;
    }
    let mut c = Canvas::new(width as u32 * DETAIL, height * DETAIL);
    let big = smooth(&small);
    for (offset, colour) in [(DETAIL as i32, (63, 63, 63)), (0, WHITE)] {
        for (y, row) in big.iter().enumerate() {
            for (x, _) in row.iter().enumerate().filter(|(_, on)| **on) {
                c.put(x as i32 + offset, y as i32 + offset, colour);
            }
        }
    }
    c.fix_width()
}

/// "Ready", "45s", "Active" or "---". Every label has the same width.
pub fn timer(state: u32, height: u32) -> RgbaImage {
    let label = match state {
        0 => "Ready".to_string(),
        DISABLED => "---".to_string(),
        ACTIVE => "Active".to_string(),
        seconds => format!("{seconds}s"),
    };
    text(&label, 31, height, false)
}

/// How full the Void bar is, written under it.
pub fn percent(value: u32) -> RgbaImage {
    text(&format!("{value}%"), 28, 10, true)
}
