//! Small pixel-art helpers for the cooldown symbols.

use image::{Rgba, RgbaImage};

pub type Rgb = (u8, u8, u8);

pub const WHITE: Rgb = (255, 255, 255);
pub const DARK: Rgb = (18, 23, 28);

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
