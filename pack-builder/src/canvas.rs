//! Small pixel-art helpers shared by every bar.

use image::{Rgba, RgbaImage};

pub type Rgb = (u8, u8, u8);

pub const WHITE: Rgb = (255, 255, 255);
pub const GREY: Rgb = (105, 115, 125);
pub const DARK: Rgb = (18, 23, 28);

/// Blends from `a` to `b`. `t` is 0 to 1.
pub fn mix(a: Rgb, b: Rgb, t: f64) -> Rgb {
    let channel = |a: u8, b: u8| (f64::from(a) + (f64::from(b) - f64::from(a)) * t) as u8;
    (channel(a.0, b.0), channel(a.1, b.1), channel(a.2, b.2))
}

/// Rounds halves to the nearest even number, which keeps mirrored art symmetrical.
pub fn round(v: f64) -> i32 {
    v.round_ties_even() as i32
}

pub struct Canvas {
    pub img: RgbaImage,
}

impl Canvas {
    pub fn new(width: u32, height: u32) -> Self {
        Self { img: RgbaImage::new(width, height) }
    }

    fn contains(&self, x: i32, y: i32) -> bool {
        x >= 0 && y >= 0 && x < self.img.width() as i32 && y < self.img.height() as i32
    }

    /// Replaces a pixel, ignoring what was there.
    pub fn set(&mut self, x: i32, y: i32, c: Rgb, alpha: u8) {
        if self.contains(x, y) {
            self.img.put_pixel(x as u32, y as u32, Rgba([c.0, c.1, c.2, alpha]));
        }
    }

    /// Draws a pixel over what was there.
    pub fn blend(&mut self, x: i32, y: i32, c: Rgb, alpha: u8) {
        if !self.contains(x, y) {
            return;
        }
        let under = self.img.get_pixel(x as u32, y as u32).0;
        let top = f64::from(alpha) / 255.0;
        let below = f64::from(under[3]) / 255.0 * (1.0 - top);
        let total = top + below;
        if total <= 0.0 {
            return;
        }
        let channel = |a: u8, b: u8| ((f64::from(a) * top + f64::from(b) * below) / total).round() as u8;
        let out = (channel(c.0, under[0]), channel(c.1, under[1]), channel(c.2, under[2]));
        self.set(x, y, out, (total * 255.0).round() as u8);
    }

    /// Draws a solid pixel.
    pub fn put(&mut self, x: i32, y: i32, c: Rgb) {
        self.set(x, y, c, 255);
    }

    /// Fills a rectangle. Both corners are included.
    pub fn rect(&mut self, x0: i32, y0: i32, x1: i32, y1: i32, c: Rgb, alpha: u8) {
        for y in y0..=y1 {
            for x in x0..=x1 {
                self.set(x, y, c, alpha);
            }
        }
    }

    /// Draws rows of text as pixels. '.' is empty, other characters go through `colour`.
    pub fn art(&mut self, rows: &[&str], x0: i32, y0: i32, flip: bool, colour: impl Fn(char) -> Rgb) {
        for (y, row) in rows.iter().enumerate() {
            let width = row.len() as i32;
            for (x, c) in row.chars().enumerate().filter(|(_, c)| *c != '.') {
                let x = if flip { width - 1 - x as i32 } else { x as i32 };
                self.put(x0 + x, y0 + y as i32, colour(c));
            }
        }
    }

    /// Minecraft trims empty columns on the right of a glyph, so an almost invisible
    /// pixel in the corner fixes its width. The game doesn't draw alpha this low.
    pub fn fix_width(mut self) -> RgbaImage {
        let x = self.img.width() as i32 - 1;
        if self.img.get_pixel(x as u32, 0).0[3] == 0 {
            self.set(x, 0, (0, 0, 0), 1);
        }
        self.img
    }
}
