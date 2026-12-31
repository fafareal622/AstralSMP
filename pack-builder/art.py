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

def vignette(frame):
    """Soft darkness at the edges of the screen only; frame 0 is a hint of it and 5 is the strongest.
    A title is 4 times bigger than its texture and ignores the window size, so this is drawn for
    the usual 480x270 interface and carries on outwards for bigger ones."""
    w, h = 256, 144
    img = Image.new("RGBA", (w, h)); px = img.load()
    strength = (frame+1)/6
    inner = .92 - .20*strength
    for x in range(w):
        for y in range(h):
            r = math.hypot((x+.5-w/2)*4/240, (y+.5-h/2)*4/135)   # 1 is the middle of an edge
            t = min(1, max(0, (r-inner)/.62)); a = t*t*(3-2*t)
            alpha = round(a*165*strength)
            if x in (0, w-1): alpha = max(alpha, 1)   # keeps every frame the same width
            px[x,y] = (6, 2, 12, alpha)
    return img

def glow(frame):
    """White light around the edges of the screen, tinted by the plugin during flow state. Four strengths."""
    w, h = 256, 144
    img = Image.new("RGBA", (w, h)); px = img.load()
    strength = .55 + .15*frame
    for x in range(w):
        for y in range(h):
            r = max(abs(x+.5-w/2)*4/240, abs(y+.5-h/2)*4/135)*.55 + math.hypot((x+.5-w/2)*4/240, (y+.5-h/2)*4/135)*.45
            t = clamp((r-.80)/.34)
            alpha = round(t*t*(3-2*t)*190*strength)
            if x in (0, w-1): alpha = max(alpha, 1)   # keeps every frame the same width
            px[x,y] = (255, 255, 255, alpha)
    return img

# ---- Fire star ----
# A dark neck with a slab of hot metal in the middle, wrapped in flames. The plugin tints the slab and
# the dots along the neck, so that they can fade between any colours.
FTOP = 31                  # the crest reaches this far above the middle of the bar
NECK, FTALL = 75, 5        # half the size of the neck
SLAB = 30                  # half the length of the slab
MW, MHALF = 104, 42        # width of the small bar's glyph, and half its length
FLAMES = 8                 # frames before the flames repeat
EMBER, FLARE, HOT, DEEPRED = (255,122,24), (255,196,60), (255,246,206), (196,30,14)
FRETS, DOTS = (-61.5, -49, -33.5, 55), (-68.5, -55, -41.5, 42, 65)
# How far the flames reach from the neck along its length, above it and below it
ABOVE = ((-91,0), (-88,7), (-83,18), (-76,20), (-70,11), (-58,8), (-44,6), (-34,2.5), (-31,0), (62,0), (69,5), (77,11), (83,18), (87,15), (91,3))
BELOW = ((-91,0), (-87,5), (-79,11), (-70,9), (-58,7), (-47,6), (-38,3), (-28,5), (-10,9), (18,10), (38,9), (48,4), (54,0),
         (62,0), (69,3), (79,9), (86,11), (91,4))
# Half of the wolf's head: distance from its middle, and down from the tips of its ears
WOLF = ((0,3.6), (2,3), (4.3,0), (5.2,4.2), (7,7.4), (5.2,7.6), (5.6,9.4), (3,10), (0,12))

def heat_colour(t):
    """0 is the coolest part of a flame, 1 the hottest."""
    return mix(DEEPRED, EMBER, t/.35) if t < .35 else mix(EMBER, FLARE, (t-.35)/.3) if t < .65 else mix(FLARE, HOT, (t-.65)/.35)

def along(points, x):
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        if x0 <= x <= x1: return y0 + (y1-y0)*(x-x0)/(x1-x0)
    return 0

def pointer(y):
    """Half the width of the blade that marks the middle of the bar."""
    return along(((-8.7,0), (-7,2.1), (-3,1.25), (4,.8), (6.2,1.6), (8.4,0)), y)

def in_wolf(u, v):
    inside = False
    for (x0, y0), (x1, y1) in zip(WOLF, WOLF[1:] + ((0,3.6),)):
        if (y0 > v) != (y1 > v) and u < x0 + (v-y0)*(x1-x0)/(y1-y0): inside = not inside
    return inside

def fire_back(frame):
    big, small, rise = cloud(21, 4), cloud(5, 8), frame/FLAMES
    def flame(x, y):
        """How hot the fire is here, swept back towards the right. Below 0 there is none."""
        h = max(0, abs(y) - FTALL + 1)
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
        heat = flame(x, y)
        if heat > .1:
            t = clamp((heat-.1)*1.12)
            out.append((mix((110,12,8), heat_colour(t), clamp(t*7)), clamp((heat-.1)*9)))
        for base, length in ((36,7), (45,9), (55,6)):           # slashes of flame above the neck
            up = -y - FTALL
            if 0 <= up <= 4.4:
                width_ = 1.5*(1-up/4.6) + .3
                near_ = clamp(1 - abs(x - base - up/4.4*length)/width_)
                if near_ > 0: out.append((heat_colour(.25 + near_*.6), clamp(near_*2.5)))
        v = y + FTOP - .6 + .8*math.sin(rise*2*math.pi)*.5      # the crest: a wolf's head of fire
        if v < 13 and abs(x) < 9:
            lick = small(x/1.6 + 7, y/3 + rise*8)
            if in_wolf(abs(x), v) or in_wolf(abs(x), v + 1.6*lick*(v < 6)):
                eye = near(abs(x)*.5 + v - 7.9, 1) if 1.1 < abs(x) < 4.2 else 0
                rim = not in_wolf(abs(x)+.8, v) or not in_wolf(abs(x), v+.8)
                t = .2 + .5*big(x/4, y/4 + rise*4) + (v-3)/22
                out.append((heat_colour(clamp(t + (.35 if rim else 0))), 1))
                if eye: out.append(((40,6,4), eye))
        # the neck, dark and fading into the flames at its right end
        shut = clamp((NECK - x)/20) if x > 0 else 1
        if abs(x) <= NECK and abs(y) <= FTALL:
            out.append((mix((44,12,8), (14,5,6), clamp((y+FTALL)/7)), clamp(shut*1.6)))
            rail = near(y + FTALL - .5, 1)
            if rail: out.append((mix(FLARE, HOT, .3), rail*shut))
            foot = near(y - FTALL + .25, .5)
            if foot: out.append((EMBER, foot*shut))
        for fret in FRETS:
            if abs(x - fret) <= 1 and abs(y) <= FTALL+.5:
                out.append((mix(HOT, FLARE, .35) if x - fret < 0 else mix(EMBER, FLARE, .4), clamp(shut*1.5)))
        nut = -NECK - .5 - max(0, y + 1)*.25                    # the bright end piece on the left
        if nut - 1.5 <= x <= -NECK+.5 and -FTALL-1 <= y <= FTALL: out.append((mix(WHITE, FLARE, clamp((y+6)/11)), 1))
        elif nut - 2.4 <= x < nut and -FTALL-1.5 <= y <= FTALL+.5: out.append(((70,14,8), .9))
        if abs(x) <= SLAB+1 and abs(y) <= FTALL+.5: out.append(((26,7,6), 1))
        if abs(x) <= pointer(y) + .9 and -9 <= y <= 8.6: out.append(((44,8,6), .9))
        if abs(x) <= pointer(y) + .15 and -8.7 <= y <= 8.4:     # the blade, lit from the left
            out.append((mix(WHITE, HOT, clamp((y+8)/8)) if x < 0 else mix(HOT, FLARE, clamp((y+9)/14)), 1))
        my = y - 11                                             # the small bar underneath
        if abs(x) <= MHALF+1 and abs(my) <= 2:
            edge = abs(x) > MHALF or abs(my) > 1.5
            out.append(((255,170,70) if edge else (26,8,7), 1))
        return out
    return layer(182, FTOP, VLOW, paint)

def fire_fill(frame):
    """Shades of white: the slab, like rounded metal with heat moving through it, and the dots of the neck."""
    n = cloud(31, 4)
    def paint(x, y):
        if abs(x) <= pointer(y) + .9 or abs(y) > FTALL: return []
        if abs(x) <= SLAB:
            shade = along(((-5,.66), (-4,.80), (-1,1), (1,.97), (5,.50)), y)
            shade += (n(x/7 + frame, y/6 + frame) - .5)*.16
            if abs(x) > SLAB-.5: shade = 1
            return [((round(255*clamp(shade)),)*3, 1)]
        if x < -NECK or x > NECK or any(abs(x-f) <= 1 for f in FRETS): return []
        shut = clamp((NECK-4 - x)/18) if x > 0 else 1
        for dot in DOTS:
            if math.hypot(x-dot, y) < 1.05: return [(WHITE, shut)]
        down = (y + 1)/(FTALL + 1)                              # rows of dots that grow towards the bottom
        if not 0 < down < .97: return []
        i, j = math.floor((x+NECK)*VD), math.floor((y+FTALL)*VD)
        hole = (i + 2*(j//2 % 2)) % 4 < 2 and j % 2 == 0
        return [((round(255*(.45 + .5*down)),)*3, shut*clamp(down*1.5)*(.15 if hole else .85))]
    return layer(182, FTOP, VLOW, paint)

def fire_flash(frame):
    strength = (.95, .6, .3)[frame]
    def paint(x, y):
        if abs(x) <= pointer(y) + .15: return []                # the blade stays in front
        on = math.hypot(max(0, abs(x)-SLAB), max(0, abs(y)-FTALL))
        neck = math.hypot(max(0, abs(x)-NECK+4), max(0, abs(y)-FTALL))
        glow = max(clamp(1 - on/5)**1.5*.8, clamp(1 - neck/4)**1.5*.45)
        return [((255,255,255), strength*(1 if on == 0 else glow))]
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
add("fire_back", [h for f in range(FLAMES) for h in halves(fire_back(f))], 4, VMID+FTOP, 0xE580, VD)
add("fire_fill", [h for f in range(4) for h in halves(fire_fill(f))], 4, VMID+FTOP, 0xE590, VD)
add("fire_flash", [h for f in range(3) for h in halves(fire_flash(f))], 4, VMID+FTOP, 0xE598, VD)
add("fire_meter", [fire_meter(l) for l in range(51)] + [fire_meter(50, f) for f in range(4)], 4, 4, 0xE5A0, VD)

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
for i in range(6): resized(vignette(i), 144, 69, f"vignette{i}", 0xE920+i)       # drawn as a title
for i in range(4): resized(glow(i), 144, 69, f"glow{i}", 0xE926+i)

item("ocean_star", [ocean_star(f) for f in range(4)]); item("velocity_star", [velocity_star(f) for f in range(4)], 3)
item("void_star", [void_star(f) for f in range(4)], 5); item("blank_star", [blank_star()]); item("fire_star", [fire_star(f) for f in range(4)], 4)
item("stardust", [stardust(f) for f in range(4)], 5); item("stardust_summoner", [summoner(f) for f in range(4)], 5)
item("wisp", [wisp(f) for f in range(4)], 4); black_hole()
json.dump(providers, open(os.path.join(OUT, "providers.json"), "w"))
print("wrote", len(providers), "font providers")
