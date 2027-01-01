#!/usr/bin/env python3
"""Draws the art the Rust pack builder can't: run `python3 pack-builder/art.py` (needs Pillow),
commit what changes under assets/generated, then build the pack as usual. Glyph codes must match the Java."""
import json, math, os, random, shutil
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "assets", "generated")
W, H, Y = 182, 34, 10          # glyph size, and the row where the Ocean bar starts
VH, ARC, POSITIONS = 48, 24, 17  # Velocity glyph height, meter steps, white bar positions
FRAMES, LEVELS, PHASES = 10, 30, 8   # must match StarBar.java
WHITE, GREY, DARK = (255,255,255), (105,115,125), (18,23,28)
CYAN, AQUA, BLUE, NAVY = (172,244,255), (105,214,245), (46,142,224), (16,52,88)
def mix(a, b, t): return tuple(int(a[i] + (b[i]-a[i])*t) for i in range(3))
WATER = [(190,250,255),(140,236,250),(105,214,245),(74,184,238),(52,152,228),
         (46,142,224),(72,178,236),(124,224,248),(172,244,255)]
# order must match StarType.java
HALF = [0, 0, 0, 18, 24, 35, 46, 56, 66, 73, 80]  # fill width either side of the middle, per HALF stage
STEP = 5  # frames for each half stage; matches Combo.java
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

def pips(d, col, lit, wipe=None, half=False):
    for i in range(5):  # one line per stage
        x = 50 + i*17
        d.rectangle((x,22,x+13,23), fill=DARK+(255,))
        if i < lit:
            d.rectangle((x,22,x+13,23), fill=col+(255,))
        elif wipe is not None and i == lit:
            d.rectangle((x,22,x+round(13*wipe*(.5 if half else 1)),23), fill=mix(WHITE, col, wipe)+(255,))
        elif wipe is None and half and i == lit:
            d.rectangle((x,22,x+6,23), fill=col+(255,))

def ocean(stage, flash=False, frame=None, level=None, phase=0):
    """stage is in half stages, 0-10. frame = rising to it, level = draining flow state."""
    img = Image.new("RGBA", (W,H), (0,0,0,0)); d = ImageDraw.Draw(img)
    anim, flow = frame is not None, level is not None
    t = (frame+1)/STEP if anim else 1
    if anim: wake = min(1, (stage-1+t)/2); frame = frame*2  # same ripple speed as before
    ease = 1 - (1-t)**2
    hit = flash or (anim and frame < 2)
    off = stage == 0 and not flow
    light = GREY if off else (140,236,250)
    deep = (70,80,95) if off else BLUE
    if anim and stage <= 2: light, deep = mix(GREY,(140,236,250),wake), mix((70,80,95),BLUE,wake)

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
            d.line((x,Y+1,x,Y+9), fill=(WHITE if anim or flow or stage == 10 else NAVY)+(255,))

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
    if anim and stage <= 2:  # colour wakes up: pulses run down the empty track
        pos = 14 + round(wake*66)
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
    elif anim:
        # the line being filled wipes in, a half step at a time
        pips(d, AQUA, (stage-1)//2, ease, half=stage % 2 == 1)
    else: pips(d, AQUA, stage//2, half=stage % 2 == 1)
    put(img, 181, 0, (0,0,0), 1)  # fixes the glyph width
    return img


GH, GW = 50, 86      # speedometer glyph
BH = 26              # speed bar glyph
PEACH, CREAM, ICE = (255,214,196), (250,236,190), (200,244,250)
def pastel(t, gold=False):
    a, b, c = ((255,176,40), (255,228,90), (255,252,215)) if gold else (PEACH, CREAM, ICE)
    return mix(a, b, t*2) if t < .5 else mix(b, c, t*2-1)
def over(img, x, y, col, a=255):
    if 0 <= x < img.width and 0 <= y < img.height:
        base = Image.new("RGBA", (1,1), img.getpixel((x,y)))
        base.alpha_composite(Image.new("RGBA", (1,1), col+(a,)))
        img.putpixel((x,y), base.getpixel((0,0)))

DIGITS = {"1":[".#.","##.",".#.",".#.","###"], "2":["##.","..#",".#.","#..","###"], "3":["##.","..#",".#.","..#","##."]}
def heat(t):  # green -> yellow -> red, like a rev counter
    return mix((60,220,110), (255,220,50), t*2) if t < .5 else mix((255,220,50), (255,60,45), t*2-1)

def gauge(level, flow=False):
    """Car-style speedometer. 49 levels, speed 1 on the left to speed 3 on the right."""
    img = Image.new("RGBA", (GW,GH), (0,0,0,0)); d = ImageDraw.Draw(img)
    cx, cy, frac = 43, 27, level/48
    def point(at, r):
        a = math.pi*(1-at)
        return (cx + math.cos(a)*r, cy - math.sin(a)*r)
    for y in range(0, cy+1):
        for x in range(cx-28, cx+29):
            r = math.hypot(x-cx, y-cy)
            if r > 27.4: continue
            at = 1 - math.atan2(cy-y, x-cx)/math.pi
            if r > 26.3: col = (40,42,50)
            elif r > 24.3:  # chrome rim with a red line over the last fifth
                col = (255,200,60) if flow else mix((235,238,245), (130,136,150), y/cy)
                if at > .8: col = (230,40,40)
            elif r > 23.3: col = (30,30,36)
            else:
                col = (44,30,12) if flow else (16,18,26)
                if 19.5 < r <= 22.5:
                    col = heat(at) if level and at <= frac else mix(heat(at), (20,22,30), .82)
            over(img, x, y, col)
    for i in range(21):  # tick marks
        at, major = i/20, i % 5 == 0
        d.line((point(at, 15 if major else 17), point(at, 19)), fill=(255,255,255,255) if major else (150,156,170,255))
    for n, at in (("1",.08), ("2",.5), ("3",.92)):
        x, y = point(at, 11.5)
        for j, row in enumerate(DIGITS[n]):
            for i, c in enumerate(row):
                if c == "#": over(img, round(x)-1+i, round(y)-3+j, (255,90,80) if n == "3" else (240,244,255))
    for third in (1/3, 2/3):  # where the bonuses start
        x, y = point(third, 25.5)
        d.rectangle((x-1, y-1, x, y), fill=(255,190,30,255))
    tip = point(min(max(frac, .02), .98), 21)
    d.line((cx, cy-1, tip[0], tip[1]), fill=(8,8,12,255), width=3)
    d.line((cx, cy-1, tip[0], tip[1]), fill=(255,250,180,255) if flow else (255,55,45,255), width=1)
    d.pieslice((cx-4, cy-5, cx+4, cy+3), 180, 360, fill=(215,220,230,255), outline=(70,74,86,255))
    d.rectangle((cx-1, cy-2, cx+1, cy), fill=(90,96,110,255))
    over(img, GW-1, 0, (0,0,0), 1)
    return img

def speed_bar(step, mode="normal"):
    img = Image.new("RGBA", (W,BH), (0,0,0,0)); d = ImageDraw.Draw(img)
    flash, flow = mode == "flash", mode == "flow"
    edge = (255,236,130) if flow else (245,245,248)
    for x in range(6, 176):  # soft glow above and below
        fade = min(1, min(x-6, 175-x)/24)
        for y, a in ((2,90), (12,90), (1,35), (13,35)):
            over(img, x, y, (255,220,90) if flow else WHITE, int(a*fade*(2.4 if flash else 1)))
    d.rectangle((9,3,172,11), fill=(58,56,64,225), outline=edge+(255,))
    for y in (6,8): d.line((10,y,171,y), fill=(30,28,36,255))
    for x0, way in ((2,1), (179,-1)):
        for i in range(5):
            for y in range(3+i, 12-i):
                if i in (0,4) or y in (3+i, 11-i): over(img, x0+i*way, y, (214,188,160))
    left = 10 + round(step*130/15)   # same maths as Sweep.java
    for dx in range(32):
        col = pastel(dx/31, flow)
        if flash: col = mix(col, WHITE, .75)
        for y in range(3, 12):
            over(img, left+dx, y, col if 0 < dx < 31 and 3 < y < 11 else WHITE)
        for y in (2,12): over(img, left+dx, y, WHITE, 150)
    for i, a in ((1,120), (2,60)):
        for y in range(3, 12):
            over(img, left-i, y, WHITE, a); over(img, left+31+i, y, WHITE, a)
    if flow:
        for k in range(8): over(img, left+2+(k*11+step*5) % 28, (k*3+step) % 3, (255,240,120))
    if flash:
        for x in range(10, 172):
            for y in range(4, 11): over(img, x, y, WHITE, 120)
    d.rectangle((89,0,93,14), fill=(230,230,236,170))   # the thin timing line
    d.rectangle((90,0,92,14), fill=(18,18,22,255))
    over(img, W-1, 0, (0,0,0), 1)
    return img

def ocean_glyphs():
    out = [ocean(x) for x in range(11)] + [ocean(x, True) for x in range(11)]
    out += [ocean(x, frame=f) for x in range(1,11) for f in range(STEP)]
    out += [ocean(10, level=l, phase=p) for l in range(1,LEVELS+1) for p in range(PHASES)]
    out += [ocean(10, True, level=l) for l in range(1,LEVELS+1)]
    return out

def icon(rows):
    img = Image.new("RGBA", (8,8), (0,0,0,0))
    colours = {"#": CYAN, "o": BLUE, "w": WHITE}
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".": img.putpixel((x,y), colours[c]+(255,))
    if img.getpixel((7,0))[3] == 0: img.putpixel((7,0), (0,0,0,1))  # every icon is the same width
    return img



TEX = os.path.join(OUT, "assets/astral/textures/font")
ITEMS = os.path.join(OUT, "assets/astral")
def silhouette(long=15, short=9.5, inner=5, c=15.5):
    pts = []
    for i in range(16):
        a = -math.pi/2 + i*math.pi/8
        r = long if i % 4 == 0 else short if i % 2 == 0 else inner
        pts.append((c + math.cos(a)*r, c + math.sin(a)*r))
    return pts

def shape_mask(pts):
    m = Image.new("1", (32,32)); ImageDraw.Draw(m).polygon(pts, fill=1); return m

def outlined(fill_fn, outline):
    img = Image.new("RGBA", (32,32)); m = shape_mask(silhouette())
    for x in range(32):
        for y in range(32):
            if m.getpixel((x,y)):
                edge = any(not (0 <= x+i < 32 and 0 <= y+j < 32 and m.getpixel((x+i,y+j))) for i,j in ((1,0),(-1,0),(0,1),(0,-1)))
                img.putpixel((x,y), (outline if edge else fill_fn(x,y)) + (255,))
    return img

def glint(img, x, y, col, big=False):
    for dx, dy in [(0,0),(1,0),(-1,0),(0,1),(0,-1)] + ([(2,0),(-2,0),(0,2),(0,-2)] if big else []):
        if 0 <= x+dx < 32 and 0 <= y+dy < 32:
            img.putpixel((x+dx,y+dy), col + (255 if abs(dx)+abs(dy) < 2 else 150,))

def ocean_star(f):
    def fill(x,y):
        c = mix((160,244,255), (24,78,178), min(1, max(0, (y-4)/22)))
        wave = math.sin((x + f*3)/3.0)*1.6
        for row in (11, 18, 24):
            if abs(y - (row + wave)) < .8: c = mix(c, WHITE, .65)
            elif abs(y - (row + wave + 1.4)) < .7: c = mix(c, (12,40,110), .35)
        if (x-15.5)**2 + (y-15.5)**2 < 12: c = mix(c, WHITE, .75)
        return c
    img = outlined(fill, (10,34,92))
    for i, (x,y) in enumerate(((5,7),(26,9),(24,26),(7,24))):
        if i == f: glint(img, x, y, (190,246,255))
        else: img.putpixel((x,y), (105,214,245,230))
    return img

def velocity_star(f):
    def fill(x,y):
        d = math.hypot(x-15.5, y-15.5)
        c = mix((255,253,225), (255,205,40), min(1, d/8)) if d < 8 else mix((255,205,40), (255,120,20), min(1,(d-8)/7))
        if (x*2 - y + f*4) % 14 == 0: c = mix(c, WHITE, .6)  # streaks of speed
        return c
    img = outlined(fill, (120,52,6))
    bolt = [(18,8),(12,17),(16,17),(13,24),(21,13),(17,13),(20,8)]
    d = ImageDraw.Draw(img); d.polygon(bolt, fill=(255,255,255,255), outline=(150,70,0,255))
    for i, (x,y) in enumerate(((5,6),(27,7),(26,25),(5,25))):
        if (i+f) % 2 == 0: glint(img, x, y, (255,240,130))
    return img

def blank_star():
    img = outlined(lambda x,y: (0,0,0), (255,255,255))
    m = shape_mask(silhouette())
    for x in range(32):
        for y in range(32):
            if m.getpixel((x,y)) and img.getpixel((x,y))[:3] == (0,0,0): img.putpixel((x,y), (255,255,255,35))
    pts = silhouette(10, 6.5, 3.5)
    d = ImageDraw.Draw(img)
    for a, b in zip(pts, pts[1:]+pts[:1]):   # dashed "draw your star here" outline
        d.line((a, ((a[0]+b[0])/2, (a[1]+b[1])/2)), fill=(196,200,214,255))
    return img

def stardust(f):
    img = Image.new("RGBA", (32,32)); rnd = random.Random(7)
    colours = [(196,140,255),(255,170,240),(150,160,255),(255,255,255),(130,230,255),(160,100,230)]
    for _ in range(230):   # a soft heap
        x = int(rnd.gauss(16, 6)); spread = max(0, 1 - ((x-16)/13)**2)
        y = int(27 - abs(rnd.gauss(0, 4.6))*spread*1.3 + rnd.random()*2)
        if 2 <= x < 30 and 0 <= y < 31: img.putpixel((x,y), rnd.choice(colours)+(255,))
    for i in range(26):    # a swirl rising off it
        t = i/26; a = t*9 + f*math.pi/2
        x = int(16 + math.cos(a)*(9*(1-t)+1)); y = int(19 - t*16 + math.sin(a)*2)
        img.putpixel((x,y), colours[(i+f) % 5] + (int(255 - t*90),))
    for i, (x,y) in enumerate(((8,23),(20,21),(24,11),(10,9),(17,5))):
        if (i+f) % 3 == 0: glint(img, x, y, (255,255,255), True)
        elif (i+f) % 3 == 1: glint(img, x, y, (230,200,255))
    return img

def summoner(f):
    img = Image.new("RGBA", (32,32)); d = ImageDraw.Draw(img)
    d.ellipse((6,6,25,25), fill=(46,22,74,235), outline=(214,220,240,255))
    for i in range(34):
        t = i/34; a = t*11 + f*math.pi/2
        x = int(15.5 + math.cos(a)*8*t); y = int(15.5 + math.sin(a)*8*t)
        img.putpixel((x,y), mix((255,255,255), (170,90,255), t) + (255,))
    d.rectangle((12,3,19,6), fill=(70,60,66,255), outline=(30,24,30,255))   # netherite cap
    d.polygon([(8,27),(23,27),(26,30),(5,30)], fill=(78,68,74,255), outline=(30,24,30,255))
    d.line((10,26,21,26), fill=(255,205,80,255)); d.line((11,7,20,7), fill=(255,205,80,255))
    d.line((9,11,11,9), fill=(255,255,255,220))
    glint(img, (27,4,28,5)[f], (9,22,20,26)[f], (227,181,255))
    return img

def item(name, frames, frametime=4):
    sheet = Image.new("RGBA", (32, 32*len(frames)))
    for i, im in enumerate(frames): sheet.paste(im, (0, 32*i))
    sheet.save(f"{ITEMS}/textures/item/{name}.png")
    if len(frames) > 1:
        json.dump({"animation":{"frametime":frametime}}, open(f"{ITEMS}/textures/item/{name}.png.mcmeta","w"))
    json.dump({"parent":"minecraft:item/generated","textures":{"layer0":f"astral:item/{name}"}}, open(f"{ITEMS}/models/item/{name}.json","w"))
    json.dump({"model":{"type":"minecraft:model","model":f"astral:item/{name}"}}, open(f"{ITEMS}/items/{name}.json","w"))
    return frames[0]


# ---- Void star ----
LILAC, VIOLET, GOLD, INK = (199,155,255), (106,43,217), (232,196,104), (8,5,15)

# The Void bar is drawn in layers, with twice the detail of Minecraft's interface. A glyph can't be
# more than 256 pixels wide, so anything as wide as the bar is cut into a left and a right half.
VD = 2                     # pixels of the image for each pixel of the interface
VTOP, VLOW = 35, 16        # how far the drawing reaches above and below the middle of the bar. Any lower
                           # would cover the held item's name, which Minecraft draws underneath the bar
VMID = 11                  # the middle of the bar, above the line text stands on
SEG = 8                    # the same reach for the glowing segment
CORE_W, CORE_UP, CORE_LOW = 34, 11, 11  # the small black hole in the middle
TRACK = 85                 # half the length of the track
PALE_GOLD, MAUVE = (236,214,92), (158,110,170)

def clamp(t): return min(1, max(0, t))
def near(distance, width, soft=.5):
    """1 on a line this wide, fading to 0 at its edges."""
    return clamp((width/2 + soft - abs(distance)) / soft)

def layer(width, up, low, paint):
    """paint(x, y) gets interface pixels from the middle of the bar, y pointing down, and gives a
    list of (colour, opacity) to lay on top of each other."""
    img = Image.new("RGBA", (width*VD, (up+low)*VD)); px = img.load()
    for i in range(width*VD):
        for j in range((up+low)*VD):
            r = g = b = a = 0.0
            for col, o in paint((i+.5)/VD - width/2, (j+.5)/VD - up):
                o = clamp(o)
                if o <= 0: continue
                out = o + a*(1-o)
                r, g, b = ((c*o + old*a*(1-o))/out for c, old in zip(col, (r, g, b)))
                a = out
            if a < .1: a = 0   # Minecraft doesn't draw anything this faint
            px[i,j] = (round(r), round(g), round(b), round(a*255))
    return img

def halves(img):
    middle = img.width//2
    return [wide(img.crop((0,0,middle,img.height))), wide(img.crop((middle,0,img.width,img.height)))]

def wide(img):
    """Keeps the glyph's full width, which Minecraft would otherwise trim."""
    if img.getpixel((img.width-1, 0))[3] == 0: img.putpixel((img.width-1, 0), (0,0,0,1))
    return img

HOLE, RISE = 18, 5         # radius of the great black hole behind the bar, and how far above the middle it sits
DISC, DISC_FLAT, TILT = 48, 9, math.radians(15)   # its ring: half its length and thickness, and the lean

def void_hole(x, y):
    """What doesn't move at the back: the black hole with its tilted ring, the haze and the empty track."""
    line, y = y, y + RISE                                       # the track stays put; the black hole moves up
    r, high = math.hypot(x, y), clamp((HOLE - y)/(2*HOLE))      # high: 1 at the top of the sphere, 0 at the bottom
    u, v = x*math.cos(TILT) + y*math.sin(TILT), y*math.cos(TILT) - x*math.sin(TILT)
    flat, turn = math.hypot(u/DISC, v/DISC_FLAT), math.atan2(v/DISC_FLAT, u/DISC)
    ring = []
    if .56 < flat < 1:
        t = (flat-.56)/.44                                      # 0 on the inside, 1 on the outside
        hot = mix((255,244,214), PALE_GOLD, t*3) if t < .33 else mix(PALE_GOLD, VIOLET, (t-.33)/.67)
        streak = .72 + .28*math.sin(flat*46 + turn*2)           # bands of gas
        bright = 1 - .35*math.cos(turn)*(1 if v > 0 else .6)    # the side turning towards you is brighter
        ring = [(hot, clamp(min(t/.12, (1-t)/.45))*streak*bright*.92)]
    out = [] if v > 0 else ring                                 # the far half goes behind the sphere
    out.append((mix(VIOLET, PALE_GOLD, high), .55*clamp(1 - abs(r-HOLE)/5)**2 if r > HOLE else 0))
    out.append((INK, .96*clamp((HOLE + .3 - r)/.6)))
    out.append((mix((150,96,250), (255,232,150), high), near(r - HOLE + .4, 1.1)))   # light bent around the edge
    if v > 0: out += ring                                       # and the near half passes in front
    y = line
    ends = clamp((TRACK + 4 - abs(x))/22)
    out.append((mix((70,40,96), (120,98,60), clamp(-y/9)), .34*ends*clamp(1 - (abs(y)-3)/6)))   # haze
    if abs(x) <= TRACK and abs(y) <= 3.5:
        edge = abs(x) > TRACK-.5 or abs(y) > 3
        out.append((MAUVE, .75) if edge else ((34,22,46), .88))
    return out

SMOKE = 16                 # frames before the smoke repeats

def cloud(seed, period):
    """Soft noise that repeats every `period` rows, so it can scroll for ever."""
    rnd = random.Random(seed); grid = [[rnd.random() for _ in range(32)] for _ in range(period)]
    ease = lambda t: t*t*(3-2*t)
    def at(x, y):
        i, j = math.floor(x), math.floor(y); a, b = ease(x-i), ease(y-j)
        g = lambda k, l: grid[l % period][k % 32]
        return (g(i,j)*(1-a) + g(i+1,j)*a)*(1-b) + (g(i,j+1)*(1-a) + g(i+1,j+1)*a)*b
    return at

def void_smoke(frame):
    """Shadows rising off both sides of the bar."""
    big, small = cloud(3, 4), cloud(8, 8)
    rise = frame/SMOKE
    def paint(x, y):
        side = 1 if x > 0 else -1
        up = clamp((9 - y)/42)                                  # 0 at the bottom of the smoke, 1 at the top
        lean = 60 + math.sin(y/7 + rise*2*math.pi + side)*3*up*1.5 + 5*up
        width = 21 - 7*up
        body = clamp(1.15 - abs(abs(x)-lean)/width)*clamp(up*4)*clamp((1-up)*2 - .1)
        if body <= 0: return []
        n = big(x/8 + 9*side, y/8 + rise*4)*.62 + small(x/4 + 5*side, y/4 + rise*8)*.38
        thick = clamp((n - .62 + body*.5)*3.2)*clamp(body*3)   # thins out to nothing at the edges
        # black smoke with a violet edge, so that it shows up at night too
        return [(mix((92,48,150), (12,6,22), clamp(thick*1.7 - .25)), thick*.86)]
    return layer(182, VTOP, VLOW, paint)

def void_backs():
    hole = layer(182, VTOP, VLOW, void_hole)
    for frame in range(SMOKE):
        img = void_smoke(frame); img.alpha_composite(hole)
        yield from halves(img)

def void_segment(level, drain):
    """The lit part of the track, growing out from the middle. Level 0-50."""
    half = 0 if level == 0 else 6 + (TRACK-6)*level/50
    rnd = random.Random(level*17)
    flecks = [(rnd.choice((-1,1))*(half + rnd.uniform(-6,9)), rnd.uniform(-7,7), rnd.uniform(.5,1.5),
               INK if rnd.random() < .65 else VIOLET) for _ in range(46)] if drain else []
    def paint(x, y):
        out = []
        if half and abs(x) <= half + 3:                # a soft glow outside the frame
            gap = math.hypot(max(0, abs(x)-half), max(0, abs(y)-5))
            if gap > 0: out.append((mix(PALE_GOLD, VIOLET, (x/half+1)/2), .42*clamp(1 - gap/3)))
        if half and abs(x) <= half and abs(y) <= 5:
            across = (x/half + 1)/2
            if abs(x) > half-.75 or abs(y) > 4.25:
                # gold on the left, turning violet to the right and towards the bottom
                col = mix(PALE_GOLD, (140,84,240), clamp(across*.8 + (y+5)/10*.35))
                out.append((mix(col, WHITE, .35) if level == 50 else col, 1))   # brighter once it is full
            else:
                glow = clamp(1 - abs(x)/(half*.95))*clamp(1 - abs(y)/7)
                out.append((mix((34,20,50), (118,66,150), glow), .96))
        for fx, fy, size, col in flecks:               # shadows peeling off as it empties
            if abs(x-fx) < size and abs(y-fy) < size*.7: out.append((col, .85))
        return out
    return layer(182, SEG, VMID, paint)   # tall enough that the ascent fits in the height

def void_core(phase, full):
    """The small black hole in the middle of the bar, turning over four frames. White hot when full."""
    img = Image.new("RGBA", (CORE_W, CORE_UP+CORE_LOW)); cx, cy = CORE_W//2, CORE_UP
    for y in range(cy-9, cy+9):
        for x in range(cx-15, cx+16):
            dx, dy = x-cx, y-cy
            flat = math.hypot(dx/13.0, dy/4.0)
            if .55 < flat <= 1.05:                              # accretion disc
                swirl = (math.atan2(dy*3, dx)*3/math.pi + flat*4 - phase/2) % 2
                over(img, x, y, mix((255,236,255), VIOLET, min(1, swirl/1.4)), int(235 - abs(flat-.8)*380) if flat > .9 else 235)
            r = math.hypot(dx, dy)
            if r <= 5.2: over(img, x, y, INK)                   # event horizon
            elif r <= 6.6 and not (abs(dy) < 2 and .55 < flat <= 1.05):
                over(img, x, y, (255,240,255) if full else LILAC, 255 if r <= 6 else 130)
    for dx in range(-7, 8): over(img, cx+dx, cy+2, (232,206,255), 210 - abs(dx)*22)   # the disc passing in front
    big = Image.new("RGBA", (CORE_W*VD, (CORE_UP+CORE_LOW)*VD))
    big.paste(img.resize(big.size, 0), (-1,-1))                 # half a pixel back, onto the exact middle
    return wide(big)

def edges():
    """Holds the place of the dark screen edges. text.vsh stretches it over the whole screen and text.fsh
    draws the darkness, so only its size and outline matter."""
    img = Image.new("RGBA", (256, 144))
    ImageDraw.Draw(img).rectangle((0, 0, 255, 143), outline=(255,255,255,255))
    return img

# ---- Fire star ----
# The Ocean bar's shape in fire colours, a little shorter, filled with one colour, which the plugin tints.
# It is wrapped in fire drawn like in an anime: spiky tongues in flat layers of colour with a dark outline.
FTOP = 24                  # the flames reach this far above the middle of the bar
INSET = 16                 # how much shorter than the Ocean bar the main bar is at each end
FHALF, FTALL = 64.5, 3.5   # half the size of the main bar's filling
MW, MHALF = 104, 42        # width of the small bar's glyph, and half its length
SLIDE = 20                 # ticks a colour takes to slide in; matches Heat.java
EMBER, FLARE, HOT, DEEPRED = (255,122,24), (255,196,60), (255,246,206), (196,30,14)
GOLD, CRIMSON = (255,206,92), (206,44,14)   # the frame's light and deep colours
SHEEN = ((2,(255,196,96),110), (3,(255,196,96),50), (5,(120,14,0),34), (6,(120,14,0),60), (7,(120,14,0),30), (8,(255,150,60),60))   # row, colour, opacity

# The layers of the flames, from the dark outline inwards: how hot each starts, and its colour
CELS = ((.10,(96,10,12)), (.19,(232,52,18)), (.38,(255,132,24)), (.60,(255,214,72)), (.84,(255,250,224)))
# How far the flames reach from the neck along its length, above it and below it
ABOVE = ((-91,0), (-88,7), (-83,18), (-76,20), (-70,11), (-58,8), (-44,6), (-34,2.5), (-31,0), (62,0), (69,5), (77,11), (83,18), (87,15), (91,3))
BELOW = ((-91,0), (-87,5), (-79,11), (-70,9), (-58,7), (-47,6), (-38,3), (-28,5), (-10,9), (18,10), (38,9), (48,4), (54,0),
         (62,0), (69,3), (79,9), (86,11), (91,4))
# Flames beside the star in the middle, swept away from it: outline, red, orange, yellow, white
SPURT = ["...........###.....","......#####rr##....","....##rrrroooor##..","......##rrooyyyoo##",
         "..#####rrooyyywwwww","##rrrrroooyyywwwwww","..###rrrooyyyywwwww",".....##rrooyyyyoo##",
         "..###rrroooooor##..","...###rrrrrr##.....",".....#######......."]

def heat_colour(t):
    """0 is the coolest part of a flame, 1 the hottest."""
    return mix(DEEPRED, EMBER, t/.35) if t < .35 else mix(EMBER, FLARE, (t-.35)/.3) if t < .65 else mix(FLARE, HOT, (t-.65)/.35)

def along(points, x):
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        if x0 <= x <= x1: return y0 + (y1-y0)*(x-x0)/(x1-x0)
    return 0

def fire_gap(x, y):
    """How far this is outside the main bar's filling."""
    return math.hypot(max(0, abs(x-.5)-FHALF), max(0, abs(y-.5)-FTALL))

def fire_canvas(draw):
    """Draws in the Ocean bar's coordinates, then fits the result to the size of the Fire bar's layers."""
    img = Image.new("RGBA", (W, FTOP+VLOW)); draw(img)
    big = Image.new("RGBA", (W*VD, (FTOP+VLOW)*VD))
    big.paste(img.resize(big.size, 0), (0, (FTOP-Y-5)*VD))
    return big

def fire_back():
    """The fire around the bar, which stands still, and both empty bars."""
    big, small, rise = cloud(21, 4), cloud(5, 8), .75
    def flame(x, y):
        """How hot the fire is here, swept back towards the right. Below 0 there is none."""
        h = max(0, abs(y) - 4)
        root = x - h*.55
        reach = along(ABOVE if y < 0 else BELOW, root if abs(root) < 91 else x)
        if reach < .5: return -1
        n = big(root/3 + 9, y/11 + rise*4)*.65 + small(root/1.5 + 4, y/6 + rise*8)*.35
        tongue = 1 - abs(math.sin(root*.62 + 1.5*math.sin(rise*2*math.pi + root*.25)))   # sharp tips, side by side
        heat = .80 - h/reach*(.95 - .45*tongue) + (n-.5)*1.25
        if -76 < x < 74 and y < 0:                              # keeps clear of the cooldowns above
            heat = min(heat, .1 + (9.4 + max(0, -71-x)*2.2 + max(0, x-71)*3 + y)/2.5)
        if y > 0 and -30 < root < 50: heat = min(heat, .5)      # calmer around the small bar
        return heat*clamp((90.8-abs(x))/2.5)*clamp((VLOW-y)/2)
    def paint(x, y):
        out = []
        gap = math.hypot(max(0, abs(x)-75), max(0, abs(y-.5)-5.5))
        if gap > 0:
            # a glowing rim hugs the whole bar, and the flames grow out of it without a seam
            heat, join = flame(x, y), clamp(gap/3.2)
            heat = max(.80 - gap*.32, heat*join + min(heat, .74)*(1-join))
        else: heat = -1
        for start, colour in CELS:                              # flat colours with hard edges
            if heat > start: out = [(colour, 1)]
        if gap == 0: out = [(CELS[0][1], 1)]                    # the bar's own outline, as dark as the flames'
        my = y - 11                                             # the small bar underneath
        if abs(x) <= MHALF+1 and abs(my) <= 2:
            edge = abs(x) > MHALF or abs(my) > 1.5
            out.append(((255,170,70) if edge else (26,8,7), 1))
        return out
    return layer(182, FTOP, VLOW, paint)

def fire_frame():
    """What lies over the filling: its light and shade, then the Ocean bar's trim, curls and star, with flames for wings."""
    def draw(img):
        for x in range(11+INSET, 172-INSET):
            dist = abs(x-91)
            for row, col, a in SHEEN: put(img, x, Y+row, col, a)
            put(img, x, Y + 4 + round(math.sin(dist/4)), (255,214,130), 90)     # ripple
        for x in (11+INSET, 171-INSET): ImageDraw.Draw(img).line((x,Y+1,x,Y+9), fill=(255,240,200,255))
        for x in range(9+INSET, 173-INSET):
            put(img, x, Y+1, GOLD); put(img, x, Y+9, CRIMSON)
            if (x-91) % 16 == 8: put(img, x, Y, HOT); put(img, x, Y+10, EMBER)
        curl = {"#": GOLD, "o": CRIMSON}
        spurt = dict(zip("#royw", (colour for _, colour in CELS)))
        for rows, left, right, colours in ((CURL, INSET, W-9-INSET, curl), (SPURT, 72, 92, spurt)):
            pixel_art(img, rows, left, Y, colours); pixel_art(img, rows, right, Y, colours, True)
        star(img, GOLD, False)
    return fire_canvas(draw)

def fire_fill():
    return layer(182, FTOP, VLOW, lambda x, y: [] if fire_gap(x, y) else [(WHITE, 1)])

def fire_slide(step):
    """The next colour coming in from the left, behind a soft edge. It lies over the colour from before."""
    soft = 75
    front = -FHALF + (2*FHALF + soft)*step/SLIDE
    def paint(x, y):
        t = clamp((front - x)/soft)
        t = t*t*(3-2*t)
        if t < .11:                                             # too faint to be drawn, so scatter dots instead
            i, j = math.floor(x*VD), math.floor(y*VD)
            t = .11 if (i*7 + j*13 + i*j*3) % 16 < t/.11*16 else 0
        return [] if fire_gap(x, y) else [(WHITE, t)]
    return layer(182, FTOP, VLOW, paint)

def fire_flash(frame):
    strength = (.95, .6, .3)[frame]
    def paint(x, y):
        gap = fire_gap(x, y)
        return [(WHITE, strength if gap == 0 else strength*.75*clamp(1 - gap/5)**1.5)] if gap < 5 else []
    return layer(182, FTOP, VLOW, paint)

def fire_meter(level, blaze=None):
    """The small bar, fading from white to red along its length. 0 to 50, then four frames of it shining when full."""
    end = -MHALF + 2*MHALF*level/50
    def paint(x, y):
        out = []
        if blaze is not None:
            gap = math.hypot(max(0, abs(x)-MHALF-1), max(0, abs(y)-2))
            if 0 < gap < 2.5: out.append((FLARE, (.5 + .15*math.sin(blaze*math.pi/2 + x/7))*clamp(1 - gap/2.5)))
        if level and -MHALF <= x <= end and abs(y) <= 1.5:
            t = (x + MHALF)/(2*MHALF)
            col = mix(WHITE, (255,150,40), t/.5) if t < .5 else mix((255,150,40), (232,20,12), (t-.5)/.5)
            if blaze is not None: col = mix(col, FLARE, .4*clamp(math.sin(x/9 - blaze*math.pi/2)))
            out.append((mix(col, (90,10,6), .28) if y > .5 else col, 1))
        return out
    return wide(layer(MW, 4, 5, paint))

def fire_star(f):
    n = cloud(41, 4)
    def fill(x, y):
        v = n(x/5, y/5 + f)*.7 + clamp((y-4)/24)*.55
        c = heat_colour(clamp(v))
        if (x-15.5)**2 + (y-17)**2 < 14: c = mix(c, HOT, .8)
        return c
    img = outlined(fill, (92,14,6))
    for i, (x,y) in enumerate(((7,8),(25,6),(27,22),(5,24))):
        y = (y - f*2) % 32
        img.putpixel((x,y), (FLARE if (i+f) % 2 else EMBER)+(255,))
        if (i+f) % 4 == 0: glint(img, x, y, HOT)
    return img

def void_star(f):
    def fill(x, y):
        r = math.hypot(x-15.5, y-15.5)
        if r < 4.6: return INK
        if r < 6.2: return mix((240,220,255), LILAC, (r-4.6)/1.6)
        swirl = math.sin(math.atan2(y-15.5, x-15.5)*2 + r*.7 - f*math.pi/2)
        return mix((52,16,100), (140,80,230), (swirl+1)/2)
    img = outlined(fill, (20,4,44))
    for i in range(4):
        a = i*math.pi/2 + f*math.pi/8 + .6
        glint(img, int(15.5+math.cos(a)*12), int(15.5+math.sin(a)*12), LILAC if (i+f) % 2 else (255,240,255))
    return img

def wisp(f):
    img = Image.new("RGBA", (32,32)); d = ImageDraw.Draw(img); rnd = random.Random(f)
    for i in range(7):  # smoky tail
        x, y = 16 + math.sin(i*.9 + f*math.pi/2)*(i*.8), 15 + i*2.3
        r = 8 - i
        d.ellipse((x-r, y-r, x+r, y+r), fill=(14,8,24, 235 - i*24))
    d.ellipse((7,4,25,22), fill=(10,6,18,250), outline=(122,76,200,255))
    for x in (12, 19):
        d.rectangle((x-1,10,x+1,13), fill=(255,255,255,255)); img.putpixel((x, 12), (170,120,255,255))
    for _ in range(14):
        img.putpixel((rnd.randrange(3,29), rnd.randrange(2,30)), (150,100,230,190))
    return img

def black_hole():
    """A voxel sphere model wrapped in slow purple and black cloud."""
    size = 64
    tex = Image.new("RGBA", (size,size)); px = tex.load(); rnd = random.Random(11)
    waves = [(rnd.uniform(.05,.16), rnd.uniform(.05,.16), rnd.uniform(0,6.28)) for _ in range(6)]
    for x in range(size):
        for y in range(size):
            dx, dy = x-size/2, y-size/2; r = math.hypot(dx,dy); a = math.atan2(dy,dx)
            v = math.sin(a*2 + r*.22)*.5 + sum(math.sin(x*p + y*q + o) for p,q,o in waves)/7
            t = min(1, max(0, v*.8 + .35 + (r/size - .3)))
            c = mix((10,3,22), (74,22,150), min(1,t*1.5)) if t < .66 else mix((74,22,150), (190,120,255), (t-.66)*2.9)
            px[x,y] = c + (255,)
    elements = []
    for y in range(-8, 8):
        for z in range(-8, 8):
            span = 64 - (y+.5)**2 - (z+.5)**2
            if span <= .25: continue
            half = round(math.sqrt(span))
            if half < 1: continue
            x0, x1, y0, y1, z0, z1 = 8-half, 8+half, 8+y, 9+y, 8+z, 9+z
            uv = {"north":[x0,16-y1,x1,16-y0], "south":[x0,16-y1,x1,16-y0], "up":[x0,z0,x1,z1],
                  "down":[x0,z0,x1,z1], "east":[z0,16-y1,z1,16-y0], "west":[z0,16-y1,z1,16-y0]}
            elements.append({"from":[x0,y0,z0], "to":[x1,y1,z1], "light_emission":15,
                             "faces":{k:{"uv":v,"texture":"#s"} for k,v in uv.items()}})
    tex.save(f"{ITEMS}/textures/item/black_hole.png")
    json.dump({"textures":{"s":"astral:item/black_hole","particle":"astral:item/black_hole"},"elements":elements},
              open(f"{ITEMS}/models/item/black_hole.json","w"))
    json.dump({"model":{"type":"minecraft:model","model":"astral:item/black_hole"}}, open(f"{ITEMS}/items/black_hole.json","w"))

# ---- Blood star ----
# A long glass capsule with blood flowing out from a blade in the middle. Dark feathers hang over its
# ends, with spikes around them and chains underneath.
BUP, BEND, BTALL = 24, 62, 2.9     # reach above the middle, and half the length and height of the strip of blood
CAP_X, CAP_Y = 77, 5.5             # half the size of the capsule around it
GORE, CLOTTED, FRESH, PINK, IRON = (176,8,26), (84,0,12), (236,34,44), (255,150,150), (34,10,16)
HW, HUP, HLOW = 28, 13, 11         # the blade's glyph
DROP_W, DROP_UP, DROP_LOW = 40, 52, 11
FINE = 12                          # shapes are drawn this many times bigger, then shrunk to smooth their edges

class Sketch:
    """Smooth shapes in interface pixels from the middle of the bar."""
    def __init__(self, width, up, low):
        self.size, self.cx, self.cy = (width, up+low), width/2, up
        self.img = Image.new("RGBA", (width*FINE, (up+low)*FINE)); self.d = ImageDraw.Draw(self.img)
    def at(self, points): return [((x+self.cx)*FINE, (y+self.cy)*FINE) for x, y in points]
    def shape(self, points, col, a=255): self.d.polygon(self.at(points), fill=col+(a,))
    def line(self, points, col, width): self.d.line(self.at(points), fill=col+(255,), width=max(1, round(width*FINE)), joint="curve")
    def done(self):
        small = self.img.convert("RGBa").resize((self.size[0]*VD, self.size[1]*VD), Image.BOX).convert("RGBA")
        small.putalpha(small.getchannel("A").point(lambda a: 0 if a < 40 else a))
        return small

def feather(s, x, y, angle, length, width, bend, shade):
    """One curved feather from its root, with a dark outline, a lit edge and a quill."""
    spine, left, right = [], [], []
    a = math.radians(angle)
    for i in range(15):
        t = i/14; w = width*(math.sin(min(1, t*2.2)*math.pi/2)*.6 + .4)*(1-t**1.9)
        spine.append((x, y)); n = (-math.sin(a), math.cos(a))
        left.append((x+n[0]*w, y+n[1]*w)); right.append((x-n[0]*w, y-n[1]*w))
        x += math.cos(a)*length/14; y += math.sin(a)*length/14; a += math.radians(bend)/14
    whole = left + right[::-1]
    s.line(whole + whole[:1], (6,1,3), .7)
    s.shape(whole, mix((15,5,8), (40,7,13), shade))
    s.shape(left + spine[::-1], mix((34,8,13), (92,13,24), shade))
    s.line(spine[:12], mix((104,20,30), (190,38,48), shade), .3)

def spike(s, x, y, angle, length, width):
    """A steel spike, lit from one side, with blood on its tip."""
    a = math.radians(angle); u, n = (math.cos(a), math.sin(a)), (-math.sin(a), math.cos(a))
    p = lambda along, out: (x + u[0]*along + n[0]*out, y + u[1]*along + n[1]*out)
    s.line([p(0,width), p(length,0), p(0,-width), p(0,width)], (16,6,9), 1)
    s.shape([p(0,width), p(length,0), p(0,0)], (112,92,98)); s.shape([p(0,-width), p(length,0), p(0,0)], (226,212,212))
    s.shape([p(length*.52,width*.48), p(length,0), p(length*.62,-width*.38)], GORE)
    s.shape([p(length*.66,0), p(length,0), p(length*.62,-width*.38)], FRESH)

def chain(s, points):
    """Links along a curve, seen from the front and from the side by turns."""
    path = []
    for (x0,y0), (x1,y1) in zip(points, points[1:]):
        n = max(1, round(math.hypot(x1-x0, y1-y0)*8))
        path += [(x0+(x1-x0)*i/n, y0+(y1-y0)*i/n) for i in range(n)]
    step = 17
    for k, i in enumerate(range(0, len(path)-step, step)):
        (x0,y0), (x1,y1) = path[i], path[i+step]
        a = math.atan2(y1-y0, x1-x0); cx, cy = (x0+x1)/2, (y0+y1)/2
        turn = lambda u, v: (cx + u*math.cos(a) - v*math.sin(a), cy + u*math.sin(a) + v*math.cos(a))
        if k % 2:
            s.line([turn(-1.5,0), turn(1.5,0)], (14,6,9), 1.5); s.line([turn(-1.3,0), turn(1.3,0)], (178,120,124), .7)
        else:
            oval = [turn(1.55*math.cos(t*math.pi/9), 1.15*math.sin(t*math.pi/9)) for t in range(19)]
            s.line(oval, (14,6,9), 1.25); s.line(oval, (150,92,98), .6)

def sag(x0, y0, x1, y1, drop): return [(x0+(x1-x0)*t/16, y0+(y1-y0)*t/16 + drop*math.sin(math.pi*t/16)) for t in range(17)]

def drip(s, x, y, long):
    s.line([(x,y), (x,y+long)], GORE, .8)
    s.shape([(x + .95*math.cos(t*math.pi/8), y+long + 1.15*math.sin(t*math.pi/8)) for t in range(16)], FRESH)

def capsule_gap(x, y, grow=0):
    """How far this is outside the capsule. Below 0 is inside it."""
    return math.hypot(max(0, abs(x) - CAP_X + CAP_Y), y) - CAP_Y - grow

def blood_gap(x, y): return math.hypot(max(0, abs(x)-BEND), max(0, abs(y)-BTALL))

def blood_back():
    """Spikes and chains behind the capsule, and the smoky dark inside it."""
    s = Sketch(182, BUP, VLOW)
    for angle, long in ((-142,8.5), (-162,9.5), (179,10), (160,9.5), (140,9), (118,7)): spike(s, -75, 0, angle, 5+long, 2.1)
    for angle, long in ((-74,6.5), (-48,8), (-22,9), (4,9.5), (30,9), (56,8), (82,6.5)): spike(s, 73, 0, angle, 4.5+long, 2.1)
    chain(s, sag(-60, 5, -38, 5, 5.5)); chain(s, sag(-46, 5, -24, 5, 3.5))
    chain(s, sag(28, 5, 52, 5, 4.5)); chain(s, sag(45, 5, 69, 6, 6)); chain(s, [(66,5), (66.5,10), (66,15.5)])
    smoke = cloud(31, 8); fine = cloud(32, 8)
    def inside(x, y):
        gap = capsule_gap(x, y)
        if gap > 0: return [((130,0,16), .28*clamp(1-gap/4)**1.6)] if gap < 4 else []
        n = smoke(x/7 + 40, y/4 + 3)*.6 + fine(x/3 + 50, y/2 + 2)*.4
        side = clamp((abs(x)-22)/40)                            # red smoke gathers at the ends
        out = [(mix((9,3,6), (26,6,11), clamp((y+5)/10)), 1)]
        out.append((mix((112,6,20), (236,96,96), clamp((n-.45)*2.3)), side**.9*clamp((n-.24)*2.9)))
        if blood_gap(x, y) == 0: out.append(((18,3,7), .72*clamp((BEND+1-abs(x))/9)))    # the empty strip
        return out
    img = s.done(); img.alpha_composite(layer(182, BUP, VLOW, inside))
    return img

def blood_frame():
    """The capsule's thin steel rim and its shine, then the feathers over both ends."""
    def rim(x, y):
        gap = capsule_gap(x, y); out = []
        if -1.1 < gap <= .9: out.append(((18,5,9), 1))
        if -.75 < gap <= .25: out.append((mix((250,214,210), (142,40,50), clamp((y+5)/9)), 1))
        return out
    img = layer(182, BUP, VLOW, rim)
    s = Sketch(182, BUP, VLOW)
    # the left wing: long feathers falling past the end, short ones over its shoulder, and a crest
    for f in ((-79,-9,128,23,1.7,-58,.1), (-77,-9,118,24.5,1.8,-46,.35), (-75,-8,110,23.5,1.8,-40,.1), (-73,-8,103,22,1.8,-34,.45),
              (-71,-7,96,21,1.7,-28,.15), (-69,-7,88,17,1.6,-22,.5), (-67,-6,78,13,1.5,-16,.2),
              (-79,-10,-172,8,1.3,58,.1), (-79,-11,-150,10,1.4,50,.4), (-78,-12,-128,11,1.4,40,.1), (-76,-12,-106,9.5,1.3,24,.45),
              (-80,-12,118,13,1.6,-40,.75), (-78,-12,104,15,1.7,-34,.95), (-76,-11,92,14,1.7,-28,.7), (-74,-10,80,12,1.6,-22,.95),
              (-72,-9,66,10,1.5,-14,.7), (-79,-13,70,8,1.5,-30,1), (-77,-13,50,8,1.4,-18,.85)): feather(s, *f)
    # the right wing curls up and back over its end
    for f in ((74,-5,-8,25,1.6,-128,.1), (74,-5,-14,22,1.6,-112,.4), (75,-5,-22,19,1.6,-92,.15), (75,-5,-34,16.5,1.5,-70,.5),
              (76,-5,-50,14,1.5,-44,.2), (77,-5,-70,11,1.4,-14,.55), (73,-5,-4,12,1.6,-50,.8), (74,-4,-16,9,1.5,-36,1), (73,-5,-30,8,1.4,-30,.7)): feather(s, *f)
    for x, y, long in ((-72,10,2.8), (-54,5.8,4.2), (-31,5.8,2.6), (33,5.8,3.4), (58,5.8,2.4), (73,5.6,4.5)): drip(s, x, y, long)
    img.alpha_composite(s.done())
    return img

def blood_flow(frame):
    """The full strip: blood with the sheen of polished metal. It flows outwards, and repeats after four frames."""
    swirl = cloud(77, 4)
    bands = ((-2.9,(96,2,14)), (-2.0,(190,14,30)), (-1.0,(255,128,122)), (-.2,(232,44,52)), (1.1,(150,4,20)), (2.9,(64,0,10)))
    def paint(x, y):
        if blood_gap(x, y): return []
        side = abs(x); y = min(2.89, max(-2.89, y))
        c = next(mix(a, b, (y-y0)/(y1-y0)) for (y0,a), (y1,b) in zip(bands, bands[1:]) if y <= y1)
        n = swirl(y/3 + 9, (side - frame*3)/3)*.6 + .4*(.5 + .5*math.sin((side - frame*3)/12*2*math.pi + y*.8))
        c = mix(c, CLOTTED, .45*clamp((n-.55)*3)); c = mix(c, (255,150,140), .4*clamp((.34-n)*4))
        return [(c, 1)]
    return layer(182, BUP, VLOW, paint)

def blood_fills():
    """Each level is cut out of the full strip, with a bright edge where the blood ends."""
    for frame in range(4):
        full = blood_flow(frame)
        for level in range(101):
            img = Image.new("RGBA", full.size); src, dst = full.load(), img.load()
            reach = 3 + (BEND-3)*level/100 if level else 0
            for i in range(img.width):
                side = abs((i+.5)/VD - 91)
                if side > reach: continue
                for j in range((BUP-5)*VD, (BUP+5)*VD):
                    if src[i,j][3]: dst[i,j] = PINK + (255,) if reach - side < 1 else src[i,j]
            yield from halves(img)

def blood_blade(beat, full):
    """The blade standing in the middle. It glows with each heartbeat."""
    glow = (0, .3, .55, .8)[beat]
    def halo(x, y):
        gap = math.hypot(x, max(0, abs(y)-5))
        return [(FRESH, clamp(glow + (.35 if full else 0))*clamp(1 - gap/7)**1.7)]
    img = layer(HW, HUP, HLOW, halo)
    s = Sketch(HW, HUP, HLOW)
    edge = [(0,-10.4), (1.7,-6.6), (1,-4.4), (1,4), (1.8,5.8), (0,8.8), (-1.8,5.8), (-1,4), (-1,-4.4), (-1.7,-6.6)]
    s.line(edge + edge[:1], (14,5,8), 1.3)
    s.shape(edge, (250,238,236)); s.shape([p for p in edge if p[0] >= 0], (176,150,154))
    s.shape([(0,8.6), (1.2,6.9), (0,6.1), (-1.2,6.9)], FRESH)                          # blood on the lower tip
    gem = [(0,-1.9), (1.5,0), (0,1.9), (-1.5,0)]
    s.line(gem + gem[:1], (14,5,8), 1.1); s.shape(gem, mix(GORE, (255,96,90), glow)); s.shape([(0,-1.9), (-1.5,0), (0,0)], PINK)
    img.alpha_composite(s.done())
    return wide(img)

def blood_flash(frame):
    strength = (.95, .6, .28)[frame]
    def paint(x, y):
        gap = capsule_gap(x, y)
        if blood_gap(x, y) == 0: return [((255,214,210), strength)]
        if gap <= 0: return [((255,110,106), strength*.7)]
        return [((255,70,70), strength*.8*clamp(1 - gap/8)**1.6)] if gap < 8 else []
    return layer(182, BUP, VLOW, paint)

def droplet(x, y, cx, cy, size, stretch):
    """Below 1 inside a drop whose point is on top."""
    dx, dy = (x-cx)/size, (y-cy)/size
    if dy < 0: return abs(dx)/max(.001, (1 + dy/stretch))**1.1 if dy > -stretch else 9
    return math.hypot(dx, dy)

def target(x, y, radius, strength, colour):
    """The ring that closes in on the blade. It is time to sneak when it touches."""
    return [(colour, strength*near(math.hypot(x, y+.5) - radius, 1.1))]

def blood_drop(frame):
    """0-15 falling, 16-19 landed and waiting, 20-23 caught, 24-27 missed."""
    def paint(x, y):
        out = []
        if frame < 16:
            t = frame/15; cy = -46 + 38*t*t                     # speeds up
            out += target(x, y, 18 - 9.5*t, .25 + .6*t, mix((150,20,30), PINK, t))
            size, stretch = 3.3, 1.7 + 1.1*t
            for k in range(1, 4):                                # smaller drops trailing behind
                if math.hypot(x - math.sin(k*2.4)*1.2, y - cy + 6 + k*4.2*(.5+t)) < 1.25 - k*.25: out.append((GORE, .9))
            d = droplet(x, y, 0, cy, size, stretch)
            if d < 1.32: out.append((IRON, 1))
            if d < 1: out.append((PINK if math.hypot(x+1, y-cy-.1) < .85 else mix(FRESH, GORE, clamp((x+y-cy)/4 + .4)), 1))
        elif frame < 20:
            k = (frame-16)/4
            out += target(x, y, 8.6 + .9*math.sin(k*2*math.pi), 1, (255,240,170))
            out += target(x, y, 11.5 + 2*k, .6*(1-k), PINK)
            for i in range(7):                                   # the splash
                a = -math.pi*(i+.5)/7; r = 8 + 5*k
                if math.hypot(x - math.cos(a)*r*1.1, y - math.sin(a)*r + 1 - 5*k*k) < 1.2 - k*.5: out.append((FRESH, 1))
        elif frame < 24:
            k = (frame-20)/3
            out += target(x, y, 10 + 8*k, 1 - .75*k, (255,250,230))
            out += target(x, y, 8 + 5*k, .8 - .6*k, FRESH)
            for i in range(12):
                a = i*math.pi/6 + .2; r = 9 + 8*k
                if abs(math.cos(a)*(y+.5) - math.sin(a)*x) < .55 and r-3 < math.hypot(x, y+.5) < r and y < 9:
                    if math.cos(a)*x + math.sin(a)*(y+.5) > 0: out.append((PINK if i % 2 else (255,240,200), 1 - .7*k))
        else:
            k = (frame-24)/3
            for i in range(9):                                   # it runs off, dark and cold
                a = -math.pi*(i+.5)/9; r = 9 + 2*k
                if math.hypot(x - math.cos(a)*r*1.15, (y - math.sin(a)*r*.7 - 7*k*k)*.7) < 1.25: out.append(((92,70,76), 1 - .75*k))
            out += target(x, y, 9.5, .5 - .5*k, (120,110,116))
        return out
    return wide(layer(DROP_W, DROP_UP, DROP_LOW, paint))

# Minecraft's hardcore heart: # outline, - empty inside, o light, e eyes, d shaded
HEART_BOX = ["..##.##..",".#--#--#.","#-------#","#-------#","#-------#",".#-----#.","..#---#..","...#-#...","....#...."]
HEART_FULL = [".........","..oo.oo..",".oeoooeo.",".oeeoeeo.",".doeoeod.","..doood..","...dod...","....d....","........."]

def bio_hearts(halves_lit):
    """Ten dark red hearts in a row, placed just like Minecraft's."""
    img = Image.new("RGBA", (81, 9))
    colours = {"#": (16,0,2), "-": (44,26,28), "o": (150,8,18), "e": (48,0,6), "d": (98,2,10)}
    for heart in range(10):
        lit = clamp((halves_lit - heart*2)/2)
        for rows in (HEART_BOX, HEART_FULL):
            for y, row in enumerate(rows):
                for x, c in enumerate(row):
                    if c == ".": continue
                    if rows is HEART_FULL and (lit == 0 or lit == .5 and x > 4): continue
                    img.putpixel((heart*8 + x, y), colours[c] + (255,))
        if lit: img.putpixel((heart*8 + 2, 1), (214,92,96,255))
    return wide(img)

def blood_star(f):
    n = cloud(52, 4)
    def fill(x, y):
        v = n(x/5, y/5 - f)*.6 + clamp((28-y)/26)*.5
        c = mix(CLOTTED, GORE, v/.5) if v < .5 else mix(GORE, FRESH, clamp((v-.5)/.5))
        if (x-12.5)**2 + (y-11)**2 < 5: c = mix(c, PINK, .8)
        return c
    img = outlined(fill, (38,0,8))
    heart = ["##.##","#####","#####",".###.","..#.."]
    for y, row in enumerate(heart):
        for x, c in enumerate(row):
            if c == "#": img.putpixel((13+x, 13+y), (PINK if (x,y) == (1,0) else (255,70,76) if f % 2 else (226,26,40)) + (255,))
    for i, (x, y0) in enumerate(((9,22),(16,28),(23,21))):       # drips
        y = y0 + (f + i) % 4*2
        for dy, a in ((0,255),(-1,255),(-2,150)):
            if 0 <= y+dy < 32: img.putpixel((x, y+dy), (FRESH if dy == 0 else GORE) + (a,))
    return img

# ---- write everything ----
providers = []
def add(name, images, per, ascent, base, detail=1):
    """detail is how many pixels of the image fit in one pixel of the interface."""
    w, h = images[0].size
    assert ascent <= h//detail, f"{name}: Minecraft refuses a font with an ascent above its height"
    rows = (len(images)+per-1)//per
    sheet = Image.new("RGBA", (w*per, h*rows))
    for i, im in enumerate(images): sheet.paste(im, (i % per*w, i//per*h))
    sheet.save(f"{TEX}/{name}.png", optimize=True)
    codes = "".join(chr(base+i) for i in range(len(images))).ljust(rows*per, "\0")
    providers.append({"type":"bitmap","file":f"astral:font/{name}.png","height":h//detail,"ascent":ascent,
                      "chars":[codes[i:i+per] for i in range(0,len(codes),per)]})

def padded(img, height):
    out = Image.new("RGBA", (img.width, height)); out.paste(img, (0,0)); return out

def resized(img, height, ascent, name, base):
    """For screen overlays, whose size on screen differs from the texture."""
    img.save(f"{TEX}/{name}.png", optimize=True)
    providers.append({"type":"bitmap","file":f"astral:font/{name}.png","height":height,"ascent":ascent,"chars":[chr(base)]})

shutil.rmtree(OUT, ignore_errors=True)
for folder in ("textures/font", "textures/item", "items", "models/item"): os.makedirs(f"{ITEMS}/{folder}")

# Ascents line the bars up under the cooldown labels, which the Rust builder places at 28
add("ocean", [padded(i.crop((0,0,W,26)) if i.height >= 26 else i, 26) for i in ocean_glyphs()], 4, 26, 0xE000)
add("speed_bar", [speed_bar(p, m) for m in ("normal","flow","flash") for p in range(16)], 4, 19, 0xE200)
add("speedometer", [gauge(l, f) for f in (False, True) for l in range(49)], 7, 44, 0xE2B0)
add("void_back", list(void_backs()), 4, VMID+VTOP, 0xE550, VD)
add("void_core", [void_core(p, full) for full in (False, True) for p in range(4)], 4, VMID+CORE_UP, 0xE402, VD)
add("void_segment", [h for d in (False, True) for l in range(51) for h in halves(void_segment(l, d))], 4, VMID+SEG, 0xE480, VD)
add("fire_frame", halves(fire_frame()), 2, VMID+FTOP, 0xE620, VD)
add("fire_back", halves(fire_back()), 2, VMID+FTOP, 0xE610, VD)
add("fire_slide", [h for k in range(1, SLIDE) for h in halves(fire_slide(k))], 4, VMID+FTOP, 0xE5E0, VD)
add("fire_fill", halves(fire_fill()), 2, VMID+FTOP, 0xE590, VD)
add("fire_flash", [h for f in range(3) for h in halves(fire_flash(f))], 4, VMID+FTOP, 0xE598, VD)
add("fire_meter", [fire_meter(l) for l in range(51)] + [fire_meter(50, f) for f in range(4)], 4, 4, 0xE5A0, VD)

add("blood_back", halves(blood_back()), 2, VMID+BUP, 0xED00, VD)
add("blood_frame", halves(blood_frame()), 2, VMID+BUP, 0xED02, VD)
add("blood_blade", [blood_blade(b, f) for f in (False, True) for b in range(4)], 4, VMID+HUP, 0xED04, VD)
add("blood_flash", [h for f in range(3) for h in halves(blood_flash(f))], 2, VMID+BUP, 0xED10, VD)
add("blood_drop", [blood_drop(f) for f in range(28)], 7, VMID+DROP_UP, 0xED20, VD)
add("bio_hearts", [bio_hearts(n) for n in range(21)], 3, -26, 0xED40)     # exactly over the player's own hearts
add("blood_fill", list(blood_fills()), 8, VMID+BUP, 0xEE00, VD)

def symbol(rows, colours, name, code):
    """An 8x8 cooldown icon."""
    img = Image.new("RGBA", (8,8))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".": img.putpixel((x,y), colours[c]+(255,))
    if img.getpixel((7,0))[3] == 0: img.putpixel((7,0), (0,0,0,1))
    # Minecraft needs height >= ascent, so pad below, as the other cooldown symbols are
    resized(padded(img, 28), 28, 28, name, code)

for i, rows in enumerate((
        ["..#.#...",".#...#..","#.###.#.","..#o#...","..#oo#..",".#.##.#.","#......#","........"],
        ["...##...",".#.##.#.","..#oo#..","##o..o##","##o..o##","..#oo#..",".#.##.#.","...##..."])):
    symbol(rows, {"#": LILAC, "o": VIOLET}, f"void_icon{i}", 0xE940+i)
for i, rows in enumerate((                             # Ember Wave, Ignition Burst, Fireball
        ["......#.","..#...##","...#..#o",".#..#.#o",".#..#.#o","...#..#o","..#...##","......#."],
        ["#..#...#",".#.##.#.","..#oo#..","##owo#..","..#owo##","..#oo#..",".#.##.#.","#...#..#"],
        [".....#.#","....#.#.","..###o#.",".#oow#..","#ooww#..","#oooo#..",".#oo#...","..##...."])):
    symbol(rows, {"#": EMBER, "o": FLARE, "w": HOT}, f"fire_icon{i}", 0xE944+i)
for i, rows in enumerate((                             # Heart Accumulation, Bio Enhancement, Bloodlust
        [".##.##..","#oo#oo#.","#ooooo#w",".#ooo#ww","..#o#www","...#..w.","......w.","......w."],
        ["#......o",".#....o.","..#wwo..","...oo...","..oww#..",".o....#.","o......#","........"],
        ["......ww",".....ww.","....ww..","o..ww...",".oww....","..oo....",".#.#o...","#...#..."])):
    symbol(rows, {"#": GORE, "o": FRESH, "w": (226,150,255) if i == 1 else PINK}, f"blood_icon{i}", 0xE947+i)
resized(edges(), 144, 69, "edges", 0xE920)             # drawn as a title

item("ocean_star", [ocean_star(f) for f in range(4)]); item("velocity_star", [velocity_star(f) for f in range(4)], 3)
item("void_star", [void_star(f) for f in range(4)], 5); item("blank_star", [blank_star()]); item("fire_star", [fire_star(f) for f in range(4)], 4)
item("stardust", [stardust(f) for f in range(4)], 5); item("stardust_summoner", [summoner(f) for f in range(4)], 5)
item("blood_star", [blood_star(f) for f in range(4)], 5); item("wisp", [wisp(f) for f in range(4)], 4); black_hole()
json.dump(providers, open(os.path.join(OUT, "providers.json"), "w"))
print("wrote", len(providers), "font providers")
