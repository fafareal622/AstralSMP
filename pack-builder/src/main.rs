//! Builds the AstralSMP resource pack.
//!
//! Run from the project folder:
//!     cargo run --release --manifest-path pack-builder/Cargo.toml
//!
//! Options:
//!     --out <folder>     where to write (default: target)

mod canvas;
mod symbols;

use image::{ImageFormat, RgbaImage, imageops};
use serde_json::{Map, Value, json};
use std::error::Error;
use std::fs::{self, File};
use std::io::{Cursor, Write};
use std::path::{Path, PathBuf};
use zip::{CompressionMethod, ZipWriter, write::SimpleFileOptions};

type Result<T> = std::result::Result<T, Box<dyn Error>>;

/// Every Minecraft version the pack is for, and the first and last pack format that its shaders work with.
const VERSIONS: [(&str, u32, u32); 4] = [("1.21.11", 75, 83), ("26.1", 84, 87), ("26.2", 88, 96), ("26.3", 97, 97)];
/// How far everything is lifted above where the action bar normally is.
const RAISE: i32 = 16;

// First character of each set of images. These must match the plugin.
const ICONS: u32 = 0xE900;
const FLASHBANG: u32 = 0xE910;
/// The Fire and Blood stars' cooldowns are this many pixels higher than the others
const LIFT: u32 = 3;
const RAISED_TIMERS: u32 = 0xE640;
const SPACES: u32 = 0xF820; // 8 positive powers of two, then 8 negative ones from 0xF830

#[derive(Default)]
struct Pack {
    files: Vec<(String, Vec<u8>)>,
    providers: Vec<Value>,
}

impl Pack {
    fn add_png(&mut self, name: &str, image: &RgbaImage) -> Result<()> {
        let mut bytes = Cursor::new(Vec::new());
        image.write_to(&mut bytes, ImageFormat::Png)?;
        self.files.push((format!("assets/astral/textures/font/{name}.png"), bytes.into_inner()));
        Ok(())
    }

    fn add_glyphs(&mut self, name: &str, image: &RgbaImage, height: u32, ascent: i32, chars: &[String]) -> Result<()> {
        // Minecraft refuses to load a font that breaks this rule
        assert!(ascent <= height as i32, "{name}: ascent {ascent} is higher than height {height}");
        self.add_png(name, image)?;
        self.providers.push(json!({
            "type": "bitmap", "file": format!("astral:font/{name}.png"),
            "height": height, "ascent": ascent, "chars": chars,
        }));
        Ok(())
    }

    /// Adds images as one sheet, numbered from `first`.
    /// `detail` is how many pixels of the image fit in one pixel of Minecraft's interface.
    fn add_sheet(&mut self, name: &str, images: &[RgbaImage], columns: u32, first: u32, ascent: i32, detail: u32)
        -> Result<()> {
        let (width, height) = images[0].dimensions();
        let rows = (images.len() as u32).div_ceil(columns);
        let mut sheet = RgbaImage::new(width * columns, height * rows);
        let mut chars = vec![String::new(); rows as usize];
        for i in 0..columns * rows {
            let (column, row) = (i % columns, i / columns);
            match images.get(i as usize) {
                Some(image) => {
                    imageops::replace(&mut sheet, image, i64::from(column * width), i64::from(row * height));
                    chars[row as usize].push(symbol(first + i)?);
                }
                None => chars[row as usize].push('\0'), // unused cell
            }
        }
        self.add_glyphs(name, &sheet, height / detail, ascent, &chars)
    }

    fn write_zip(mut self, path: &PathBuf) -> Result<()> {
        let font = json!({ "providers": self.providers });
        self.files.push(("assets/astral/font/bar.json".into(), serde_json::to_vec(&font)?));
        // Each version only reads the shaders in its own folder
        let overlays: Vec<_> = VERSIONS.iter().map(|(version, min, max)| {
            json!({ "directory": overlay(version), "min_format": min, "max_format": max })
        }).collect();
        let meta = json!({
            "pack": {
                "description": "Astral SMP Resource Pack for Minecraft 1.21.11 to 26.3",
                "min_format": VERSIONS[0].1, "max_format": VERSIONS[VERSIONS.len() - 1].2,
            },
            "overlays": { "entries": overlays },
        });
        self.files.push(("pack.mcmeta".into(), serde_json::to_vec(&meta)?));

        let mut zip = ZipWriter::new(File::create(path)?);
        let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);
        for (name, bytes) in &self.files {
            zip.start_file(name.as_str(), options)?;
            zip.write_all(bytes)?;
        }
        zip.finish()?;
        Ok(())
    }
}

fn symbol(code: u32) -> Result<char> {
    char::from_u32(code).ok_or_else(|| format!("{code:#x} is not a character").into())
}

fn spaces() -> Result<Value> {
    let mut advances = Map::new();
    for i in 0..8 {
        advances.insert(symbol(SPACES + i)?.to_string(), json!(1 << i));
        advances.insert(symbol(SPACES + 0x10 + i)?.to_string(), json!(-(1 << i)));
    }
    Ok(json!({ "type": "space", "advances": advances }))
}

/// Adds every file under `folder/assets` to the pack, and the fonts listed in `folder/providers.json`.
fn add_generated(pack: &mut Pack, folder: &Path) -> Result<()> {
    let providers: Vec<Value> = serde_json::from_slice(&fs::read(folder.join("providers.json"))?)?;
    pack.providers.extend(providers);
    let mut folders = vec![folder.join("assets")];
    while let Some(next) = folders.pop() {
        let mut entries = fs::read_dir(next)?.map(|e| e.map(|e| e.path())).collect::<std::io::Result<Vec<_>>>()?;
        entries.sort();
        for path in entries {
            if path.is_dir() {
                folders.push(path);
                continue;
            }
            let parts: Vec<_> = path.strip_prefix(folder)?.iter().map(|p| p.to_string_lossy()).collect();
            pack.files.push((parts.join("/"), fs::read(&path)?));
        }
    }
    Ok(())
}

/// The folder in the pack with the files for one version.
fn overlay(version: &str) -> String {
    format!("v{}", version.replace('.', "_"))
}

/// Adds Minecraft's own text and item shaders, with a few lines that draw the coloured screen edges and the smooth ball of
/// the Void star's black hole. They differ in every version. A line like `//!ball` stands for all of ball.glsl.
fn add_shaders(pack: &mut Pack, folder: &Path) -> Result<()> {
    let mut parts = Vec::new();
    for part in ["ball", "corners", "darkness", "edges"] {
        parts.push((format!("//!{part}\n"), fs::read_to_string(folder.join(part).with_extension("glsl"))?));
    }
    for (version, _, _) in VERSIONS {
        let mut paths = fs::read_dir(folder.join(version))?.map(|e| e.map(|e| e.path())).collect::<std::io::Result<Vec<_>>>()?;
        paths.sort();
        for path in paths {
            let mut shader = fs::read_to_string(&path)?;
            for (line, text) in &parts {
                shader = shader.replace(line, text);
            }
            let name = path.file_name().ok_or("a shader without a name")?.to_string_lossy();
            pack.files.push((format!("{}/assets/minecraft/shaders/core/{name}", overlay(version)), shader.into_bytes()));
        }
    }
    Ok(())
}

fn build() -> Result<Pack> {
    let mut pack = Pack::default();
    pack.providers.push(spaces()?);

    // The bars, screen overlays and item textures are drawn by art.py
    add_shaders(&mut pack, &Path::new(env!("CARGO_MANIFEST_DIR")).join("assets/shaders"))?;
    add_generated(&mut pack, &Path::new(env!("CARGO_MANIFEST_DIR")).join("assets/generated"))?;

    // An ascent of 10 puts the bar where the action bar text is
    let bar_ascent = 10 + RAISE;
    let symbol_ascent = bar_ascent + 2;
    for (i, (name, image)) in symbols::icons().iter().enumerate() {
        let chars = [symbol(ICONS + i as u32)?.to_string()];
        pack.add_glyphs(name, image, symbols::HEIGHT, symbol_ascent, &chars)?;
    }
    let timers: Vec<_> = (0..=symbols::ACTIVE).map(symbols::timer).collect();
    pack.add_sheet("timers", &timers, 16, 0xEA00, symbol_ascent, symbols::DETAIL)?;
    // The same a little higher, clear of the Fire and Blood bars. Minecraft needs height >= ascent, so these are padded below
    let raised: Vec<_> = timers.iter().map(|timer| {
        let mut image = RgbaImage::new(timer.width(), timer.height() + LIFT * symbols::DETAIL);
        imageops::replace(&mut image, timer, 0, 0);
        image
    }).collect();
    pack.add_sheet("timers_raised", &raised, 16, RAISED_TIMERS, symbol_ascent + LIFT as i32, symbols::DETAIL)?;
    // How full the Void bar is, written below it
    let percents: Vec<_> = (0..=100).map(symbols::percent).collect();
    pack.add_sheet("percent", &percents, 16, 0xE410, 4, symbols::DETAIL)?;

    // Earlier servers emit READY as U+E904 and send the time as individual characters.
    pack.add_glyphs("ready", &symbols::legacy_ready(), symbols::HEIGHT, symbol_ascent, &["\u{E904}".into()])?;
    pack.add_glyphs("digits", &symbols::legacy_digits(), symbols::HEIGHT, symbol_ascent,
                    &[symbols::DIGIT_CHARS.into()])?;

    // Shown as a title, which is 4 times bigger: 4096x2048, enough to cover any screen
    let white = RgbaImage::from_pixel(16, 8, image::Rgba([255; 4]));
    pack.add_glyphs("flashbang", &white, 512, 256, &[symbol(FLASHBANG)?.to_string()])?;

    Ok(pack)
}

#[test]
fn cooldown_font_supports_both_plugin_formats() {
    let pack = build().unwrap();
    let mut advances = std::collections::HashMap::new();
    for provider in &pack.providers {
        let Some(rows) = provider["chars"].as_array() else { continue };
        let path = provider["file"].as_str().unwrap().replace("astral:", "assets/astral/textures/");
        let bytes = &pack.files.iter().find(|(name, _)| name == &path).unwrap().1;
        let sheet = image::load_from_memory(bytes).unwrap().into_rgba8();
        let h = sheet.height() / rows.len() as u32;
        for (row, chars) in rows.iter().enumerate() {
            let chars = chars.as_str().unwrap();
            let w = sheet.width() / chars.chars().count() as u32;
            for (column, ch) in chars.chars().enumerate() {
                let label = matches!(ch, '0'..='9' | ':' | '-' | '\u{E900}'..='\u{E904}' | '\u{E940}'..='\u{E949}' | '\u{E640}'..='\u{E89A}' | '\u{EA00}'..='\u{EC5A}');
                let lift = if matches!(ch, '\u{E944}'..='\u{E949}' | '\u{E640}'..='\u{E89A}') { LIFT } else { 0 };
                let bar = matches!(ch, '\u{E402}'..='\u{E409}' | '\u{E410}'..='\u{E474}'
                    | '\u{E480}'..='\u{E54B}' | '\u{E550}'..='\u{E551}' | '\u{E590}'..='\u{E591}' | '\u{E5E0}'..='\u{E605}' | '\u{E610}'..='\u{E611}' | '\u{E620}'..='\u{E621}' | '\u{E598}'..='\u{E59D}' | '\u{E5A0}'..='\u{E5D6}' | '\u{ED00}'..='\u{ED54}' | '\u{ED60}'..='\u{ED74}' | '\u{ED80}'..='\u{ED89}' | '\u{ED90}'..='\u{ED92}' | '\u{EE00}'..='\u{F777}');
                if !label && !bar {
                    continue;
                }
                let detail = h / provider["height"].as_u64().unwrap() as u32;
                if label {
                    assert_eq!(provider["ascent"], 28 + lift);
                    assert_eq!(h, (symbols::HEIGHT + lift) * detail);
                }
                // Minecraft trims transparent columns, then adds a one-pixel gap.
                let right = (0..w).rev().find(|x| (0..h).any(|y| {
                    sheet.get_pixel(column as u32 * w + x, row as u32 * h + y)[3] != 0
                })).unwrap();
                assert!(advances.insert(ch, (right + 1).div_ceil(detail) + 1).is_none());
            }
        }
    }
    for ch in '0'..='9' { assert_eq!(advances[&ch], 6); }
    assert_eq!(advances[&':'], 2);
    assert_eq!(advances[&'-'], 6);
    assert_eq!(advances[&'\u{E904}'], 25);
    for ch in '\u{E900}'..='\u{E903}' { assert_eq!(advances[&ch], 9); }
    for ch in ('\u{EA00}'..='\u{EC5A}').chain('\u{E640}'..='\u{E89A}') { assert_eq!(advances[&ch], 32); }
    for ch in ('\u{E940}'..='\u{E942}').chain('\u{E944}'..='\u{E949}') { assert_eq!(advances[&ch], 9); }
    // The widths Glyphs.voidBar relies on
    for ch in ('\u{E550}'..='\u{E551}').chain('\u{E480}'..='\u{E54B}') { assert_eq!(advances[&ch], 92); }
    for ch in '\u{E402}'..='\u{E409}' { assert_eq!(advances[&ch], 35); }
    for ch in '\u{E410}'..='\u{E474}' { assert_eq!(advances[&ch], 29); }
    // And Glyphs.fireBar
    for ch in ('\u{E590}'..='\u{E591}').chain('\u{E598}'..='\u{E59D}').chain('\u{E5E0}'..='\u{E605}').chain('\u{E610}'..='\u{E611}').chain('\u{E620}'..='\u{E621}') { assert_eq!(advances[&ch], 92); }
    for ch in '\u{E5A0}'..='\u{E5D6}' { assert_eq!(advances[&ch], 105); }
    // And Glyphs.bloodBar and bioHearts
    for ch in ('\u{ED00}'..='\u{ED03}').chain('\u{ED20}'..='\u{ED3F}').chain('\u{EE00}'..='\u{F777}') { assert_eq!(advances[&ch], 92); }
    for ch in '\u{ED04}'..='\u{ED13}' { assert_eq!(advances[&ch], 29); }
    for ch in '\u{ED40}'..='\u{ED54}' { assert_eq!(advances[&ch], 82); }
    // And Glyphs.combatMark and menu
    for ch in '\u{ED60}'..='\u{ED74}' { assert_eq!(advances[&ch], 23); }
    for ch in '\u{ED80}'..='\u{ED89}' { assert_eq!(advances[&ch], 7); }
    for ch in '\u{ED90}'..='\u{ED92}' { assert_eq!(advances[&ch], 177); }
}

#[test]
fn every_version_has_its_shaders() {
    let pack = build().unwrap();
    for (version, _, _) in VERSIONS {
        let folder = format!("{}/", overlay(version));
        let shaders: Vec<_> = pack.files.iter().filter(|(name, _)| name.starts_with(&folder)).collect();
        assert_eq!(shaders.len(), 4, "{version}");
        for (name, bytes) in shaders {
            let text = std::str::from_utf8(bytes).unwrap();
            assert!(!text.contains("//!"), "{name} has a part that wasn't filled in");
        }
    }
    // They have to follow each other without a gap
    for pair in VERSIONS.windows(2) { assert_eq!(pair[0].2 + 1, pair[1].1); }
}

fn main() -> Result<()> {
    let mut out = PathBuf::from("target");
    let mut args = std::env::args().skip(1);
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "--out" => out = args.next().ok_or("--out needs a folder")?.into(),
            "--keep-item-name" => (), // accepted for older build scripts
            other => return Err(format!("unknown option {other}").into()),
        }
    }
    fs::create_dir_all(&out)?;
    let zip = out.join("AstralPack.zip");
    build()?.write_zip(&zip)?;
    println!("Built {}", zip.display());
    Ok(())
}
