"""Builds the resource pack. Run: python3 make_pack.py (needs Pillow)."""
import json, math, os, shutil, zipfile
from PIL import Image, ImageDraw

W, H, Y = 182, 24, 10          # glyph size, and the row where the bar starts
FRAMES, LEVELS, PHASES = 10, 30, 8   # must match StarBar.java
WHITE, GREY, DARK = (255,255,255), (105,115,125), (18,23,28)
CYAN, AQUA, BLUE, NAVY = (172,244,255), (105,214,245), (46,142,224), (16,52,88)
def mix(a, b, t): return tuple(int(a[i] + (b[i]-a[i])*t) for i in range(3))
def ramp(col):
    return [mix(col, WHITE, t) for t in (.75,.55,.35,.12)] + [col, mix(col,(20,60,140),.12),
            mix(col,WHITE,.15), mix(col,WHITE,.5), mix(col,WHITE,.7)]
WATER = [(190,250,255),(140,236,250),(105,214,245),(74,184,238),(52,152,228),
         (46,142,224),(72,178,236),(124,224,248),(172,244,255)]
# order must match StarType.java
STARS = [("ocean", WATER), ("fire", ramp((255,90,31))), ("earth", ramp((95,176,67))), ("air", ramp((160,215,235)))]
ICONS = {
 "fire":  ["...#...","..##...","..###.#",".####.#",".######","###o###","##ooo##",".#ooo#.","..###.."],
 "earth": [".......","..###..",".#o###.","#o#####","###.###","##.####","#######",".#####.","......."],
 "air":   [".......",".####..","#....#.","..##.#.",".#...#.","..###..",".......","#####..","......."],
}
HALF = [0, 0, 24, 46, 66, 80]  # fill width either side of the middle, per stage
CURL = ["...###...","..#ooo#..",".#o...##.","#o..##...","#o.#..#..","#o.#.....",
        "#oo##....",".#ooo###.","..##ooooo","....#####"]
WING = ["##.......","#o##.....","#ooo##...",".#oooo##.","..##oooo#","....#####",
        "..##oooo#",".#oooo##.","#ooo##...","#o##.....","##......."]

def put(img, x, y, col, a=255):
    if 0 <= x < W and 0 <= y < H:
        base = Image.new("RGBA", (1,1), img.getpixel((x,y)))
        base.alpha_composite(Image.new("RGBA", (1,1), col+(a,)))
        img.putpixel((x,y), base.getpixel((0,0)))

def bubble(img, x, y, size, a=255):
    if size <= 1:
        put(img, x, y, CYAN, a)
    elif size == 2:
        for dx, dy, c in ((0,0,WHITE),(1,0,CYAN),(0,1,CYAN),(1,1,AQUA)): put(img, x+dx, y+dy, c, a)
    else:  # hollow ring with a glint
        for dx, dy in ((1,0),(2,0),(0,1),(3,1),(0,2),(3,2),(1,3),(2,3)): put(img, x+dx, y+dy, CYAN, a)
        put(img, x+1, y+1, WHITE, a)

def star(img, light, white):
    shape = {(91+dx, Y+y) for y, w in enumerate([0,0,1,2,4,5,4,2,1,0,0]) for dx in range(-w, w+1)}
    for x, y in shape:
        for ox in (-1,0,1):
            for oy in (-1,0,1):
                if Y <= y+oy <= Y+10: put(img, x+ox, y+oy, (8,12,18))
    for x, y in shape:
        core = abs(x-91) + abs(y-(Y+5)) <= 2
        put(img, x, y, WHITE if core or white else light)

def pixel_art(img, rows, x0, y0, colours, flip=False):
    for y, row in enumerate(rows):
        for x, c in enumerate(row[::-1] if flip else row):
            if c != ".": put(img, x0+x, y0+y, colours[c])

def pips(d, col, lit, wipe=None):
    for i in range(5):  # one line per stage
        x = 50 + i*17
        d.rectangle((x,22,x+13,23), fill=DARK+(255,))
        if i < lit:
            d.rectangle((x,22,x+13,23), fill=col+(255,))
        elif wipe is not None and i == lit:
            d.rectangle((x,22,x+round(13*wipe),23), fill=mix(WHITE, col, wipe)+(255,))

def ocean(stage, flash=False, frame=None, level=None, phase=0):
    """stage 0-5 at rest, frame = stepping up to stage, level = draining flow state."""
    img = Image.new("RGBA", (W,H), (0,0,0,0)); d = ImageDraw.Draw(img)
    anim, flow = frame is not None, level is not None
    t = (frame+1)/FRAMES if anim else 1
    ease = 1 - (1-t)**2
    hit = flash or (anim and frame < 2)
    off = stage == 0 and not flow
    light = GREY if off else (140,236,250)
    deep = (70,80,95) if off else BLUE
    if anim and stage == 1: light, deep = mix(GREY,(140,236,250),ease), mix((70,80,95),BLUE,ease)

    d.polygon([(2,Y+5),(8,Y+2),(173,Y+2),(179,Y+5),(173,Y+8),(8,Y+8)], fill=DARK+(235,))

    half = HALF[stage]
    if anim: half = round(HALF[stage-1] + (HALF[stage]-HALF[stage-1])*ease)
    if flow: half = round(14 + level/LEVELS*66)
    if half > 5:
        for dist in range(0, half+1):
            wob = math.sin((dist - phase*3)/24*2*math.pi)
            for row in range(2, 9):
                c = WATER[row-1]
                if row == 4 + round(math.sin(dist/4.0 - (frame or 0)*.9)): c = mix(c, WHITE, .45)  # ripple
                if flow:  # shine rolling from the middle to the sides
                    shine = (dist + abs(row-5) - phase*3) % 24
                    if shine < 6: c = mix(c, WHITE, (.85,.7,.5,.35,.2,.1)[shine])
                if anim and abs(dist - t*half) < 5: c = mix(c, WHITE, .75)
                if hit: c = mix(c, WHITE, .7)
                for x in (91-dist, 90+dist+1): put(img, x, Y+row, c)
            if flow or anim:  # crest rising out of the top of the bar
                if flow: rise = round(1.4 + 1.6*wob)
                else: rise = round(3*(1-t*.5)*max(0, math.sin((dist - frame*3)/3)))
                for k in range(rise):
                    for x in (91-dist, 91+dist):
                        put(img, x, Y+1-k, CYAN if k == rise-1 else AQUA, 230 if flow else 255)
        for x in (91-half, 91+half):
            d.line((x,Y+1,x,Y+9), fill=(WHITE if anim or flow or stage == 5 else NAVY)+(255,))

    # wave trim with pearls, curled wave ends
    for x in range(9, 173):
        put(img, x, Y+1, WHITE if flow or hit else light)
        put(img, x, Y+9, WHITE if flow or hit else deep)
        if (x-91) % 16 == 8:
            put(img, x, Y, CYAN if not off else GREY); put(img, x, Y+10, AQUA if not off else GREY)
    colours = {"#": WHITE if hit else light, "o": deep}
    pixel_art(img, CURL, 0, Y, colours)
    pixel_art(img, CURL, W-9, Y, colours, True)
    pixel_art(img, WING, 77, Y, colours)
    pixel_art(img, WING, 96, Y, colours, True)
    star(img, light, hit or (flow and phase < 3))

    if anim:
        for k in range(12):  # bubbles thrown up as the bar grows
            side = -1 if k % 2 else 1
            x = 91 + side*(10 + (k*17) % max(half, 20))
            y = Y + 1 - round(ease*(3 + k*5 % 8))
            bubble(img, x, y, 1 + k % 3, 255 if frame < 7 else 255 - (frame-6)*60)
        for x in (91-half-3-frame//2, 91+half+3+frame//2):  # spray at the edges
            for y in (Y+2-frame % 3, Y+5, Y+8+frame % 2): put(img, x, y, CYAN, 255 - frame*18)
    if anim and stage == 1:  # colour wakes up: pulses run down the empty track
        pos = 14 + round(ease*66)
        for k, a in ((0,255),(6,160),(12,80)):
            for x in (91-(pos-k), 91+(pos-k)):
                for y in range(Y+3, Y+8): put(img, x, y, CYAN, a)
    if flow:  # bubbles rising up out of the bar, looping every PHASES frames
        for k in range(16):
            side = -1 if k % 2 else 1
            x = 91 + side*(8 + (k*29) % max(half-8, 12))
            climb = (phase*12/PHASES + k*5) % 12
            bubble(img, x, Y+1-round(climb), 1 + (k % 3), 255 if climb < 8 else 140)
        for x in range(10, 172):  # soft glow under the bar
            put(img, x, Y+10, AQUA, 70 + 60*((x + phase*2) % 16 < 8))

    if flow: pips(d, CYAN, math.ceil(level*5/LEVELS))
    elif anim: pips(d, AQUA, stage-1, ease)
    else: pips(d, AQUA, stage)
    put(img, 181, 0, (0,0,0), 1)  # fixes the glyph width
    return img

def plain(name, cols, stage, flash=False, frame=None):
    """Simpler bar used by the other stars until they are designed."""
    img = Image.new("RGBA", (W,H), (0,0,0,0)); d = ImageDraw.Draw(img)
    anim = frame is not None
    t = (frame+1)/FRAMES if anim else 1
    ease = 1 - (1-t)**2
    hit = flash or (anim and frame < 2)
    light = GREY if stage == 0 else cols[1]
    d.polygon([(0,Y+5),(4,Y+2),(177,Y+2),(181,Y+5),(177,Y+8),(4,Y+8)], fill=DARK+(235,))
    half = HALF[stage]
    if anim: half = round(HALF[stage-1] + (HALF[stage]-HALF[stage-1])*ease)
    if half > 5:
        for row, c in enumerate(cols, start=1):
            d.line((91-half,Y+row,91+half,Y+row), fill=(mix(c,WHITE,.7) if hit else c)+(255,))
        if anim:
            for dist in range(6, half):
                if abs(dist - t*half) < 5 or (dist - frame*4) % 16 < 3:
                    for x in (91-dist, 91+dist):
                        for y in range(Y+2, Y+9): put(img, x, y, WHITE, 120)
    for side in (-1,1):
        cx = 91 + (-6 if side < 0 else 5)
        d.polygon([(cx,Y+5),(cx+side*6,Y+1),(cx+side*4,Y+5),(cx+side*6,Y+9)], fill=light+(255,))
    d.rectangle((86,Y,96,Y+10), fill=(8,12,18,255), outline=light+(255,))
    pixel_art(img, ICONS[name], 88, Y+1, {"#": WHITE if hit else light, "o": WHITE})
    pips(d, cols[1], stage - (1 if anim else 0), ease if anim else None)
    put(img, 181, 0, (0,0,0), 1)
    return img

def glyphs(name, cols):
    draw = ocean if name == "ocean" else (lambda *a, **k: plain(name, cols, *a, **k))
    out = [draw(s) for s in range(6)] + [draw(s, True) for s in range(6)]
    out += [draw(s, frame=f) for s in range(1,6) for f in range(FRAMES)]
    if name == "ocean":
        out += [ocean(5, level=l, phase=p) for l in range(1,LEVELS+1) for p in range(PHASES)]
        out += [ocean(5, True, level=l) for l in range(1,LEVELS+1)]
    return out

def icon(rows):
    img = Image.new("RGBA", (8,8), (0,0,0,0))
    colours = {"#": CYAN, "o": BLUE, "w": WHITE}
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".": img.putpixel((x,y), colours[c]+(255,))
    return img

shutil.rmtree("pack", ignore_errors=True)
TEX = "pack/assets/astral/textures/font"
os.makedirs(TEX); os.makedirs("pack/assets/astral/font")
spaces = {chr(0xF820+i): 2**i for i in range(8)}
spaces.update({chr(0xF830+i): -(2**i) for i in range(8)})
providers = [{"type":"space","advances":spaces}]
icon(["..####..",".#oooo#.","#o.##.o#","#o#..#o#","#o#.w#o#","#o.##..#",".#oooo..","..####.#"]).save(f"{TEX}/vortex.png")
icon([".w..w..w","w..w..w.",".w..w..w","........","########","#oooooo#",".#oooo#.","..####.#"]).save(f"{TEX}/bath.png")
for code, n in ((0xE900,"vortex"), (0xE901,"bath")):
    providers.append({"type":"bitmap","file":f"astral:font/{n}.png","height":8,"ascent":7,"chars":[chr(code)]})
for s, (name, cols) in enumerate(STARS):
    images = glyphs(name, cols)
    per = 4 if name == "ocean" else 2
    sheet = Image.new("RGBA", (W*per, H*(len(images)//per)), (0,0,0,0))
    for i, im in enumerate(images):
        sheet.paste(im, (i % per * W, i // per * H))
    sheet.save(f"{TEX}/{name}.png")
    codes = "".join(chr(0xE000 + s*0x200 + i) for i in range(len(images)))
    # ascent 10 keeps the bar itself just above the armour row
    providers.append({"type":"bitmap","file":f"astral:font/{name}.png","height":H,"ascent":10,
                      "chars":[codes[i:i+per] for i in range(0,len(codes),per)]})
json.dump({"providers": providers}, open("pack/assets/astral/font/bar.json","w"))
json.dump({"pack":{"description":"Astral SMP star bars","min_format":97,"max_format":97}}, open("pack/pack.mcmeta","w"))
with zipfile.ZipFile("AstralPack.zip","w",zipfile.ZIP_DEFLATED) as z:
    for root,_,files in os.walk("pack"):
        for f in files:
            p = os.path.join(root,f); z.write(p, os.path.relpath(p,"pack"))

# animated preview: combo up to flow state, then the drain
def shot(img):
    bg = Image.new("RGBA", (W+12, H+8), (62,70,66,255))
    bg.alpha_composite(img, (6,4))
    return bg.resize((bg.width*5, bg.height*5), Image.NEAREST).convert("RGB")
frames, times = [shot(ocean(0))], [800]
for s in range(1,6):
    for f in range(FRAMES):
        frames.append(shot(ocean(s, frame=f))); times.append(60)
    if s < 5: frames.append(shot(ocean(s))); times.append(500)
for i in range(120):  # 12 seconds standing in for the 15 second drain
    frames.append(shot(ocean(5, level=max(1, math.ceil(LEVELS*(1-i/120))), phase=i % PHASES))); times.append(100)
frames.append(shot(ocean(0))); times.append(1200)
frames[0].save("flow_preview.gif", save_all=True, append_images=frames[1:], duration=times, loop=0)
still = [ocean(0), ocean(2), ocean(3, frame=4), ocean(5, level=30, phase=2), ocean(5, level=14, phase=5)]
strip = Image.new("RGB", (frames[0].width, frames[0].height*len(still)))
for i, im in enumerate(still):
    strip.paste(shot(im), (0, i*frames[0].height))
strip.save("strip.png")
