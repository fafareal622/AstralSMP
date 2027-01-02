#!/usr/bin/env python3
"""Draws the art the Rust pack builder can't: run `python3 pack-builder/art.py` (needs Pillow and NumPy),
commit what changes under assets/generated, then build the pack as usual. Glyph codes must match the Java."""
import json, math, os, random, shutil
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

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
# ---- Items ----
# Drawn by hand at Minecraft's own 16x16, a letter for each pixel: K is the outline, then d, m, l and h go from
# shadow to light, with the light from the upper left. Shadows lean to a cooler colour and lights to a warmer one.
def drawn(rows, colours, size=16):
    img = Image.new("RGBA", (size, size))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".": img.putpixel((x, y), colours[c] + (255,))
    return img

STAR = [".......K.......",
        "......KhK......",
        "......KhK......",
        "...K.KhlmK.K...",
        "..KhKKhlmKKmK..",
        "...KhllllmmK...",
        ".KKhlhhllmmdKK.",
        "KhhlllhhlmmmddK",
        ".KKmlllllmmdKK.",
        "...KmllmmmdK...",
        "..KmKKmmdKKdK..",
        "...K.KmmdK.K...",
        "......KmK......",
        "......KdK......",
        ".......K......."]

def hand_star(colours, middle, first=4):
    """The shape every star shares, with its own rows in the middle."""
    return drawn(STAR[:first] + middle + STAR[first+len(middle):], colours)

def twinkle(img, x, y, colour, big):
    """A sparkle: a single pixel, or a small cross."""
    for dx, dy in ((0,0), (1,0), (-1,0), (0,1), (0,-1)) if big else ((0,0),):
        if img.getpixel((x+dx, y+dy))[3] == 0: img.putpixel((x+dx, y+dy), colour + (255,))

def twinkles(img, f, colour, spots=((2,1), (13,2), (13,13), (1,13))):
    """One sparkle opens while the last one closes, going round."""
    twinkle(img, *spots[f], colour, True); twinkle(img, *spots[f-1], colour, False)
    return img

def ocean_star(f):
    crest = [[".KKhllllwwmdKK.", "KhhlwllwddwmddK", ".KKwwwwwmddwKK.", "...KmmmmmmdK..."],
             [".KKhlllllwwdKK.", "KhhllwllwddwddK", ".KKwwlwwwmddKK.", "...KwmmmmmdK..."]][f//2]
    img = hand_star({"K": (16,38,92), "d": (28,74,160), "m": (38,116,206), "l": (74,178,236), "h": (158,230,248), "w": (240,254,255)}, crest, 6)
    return twinkles(img, f, (158,230,248))

def velocity_star(f):
    bolt = ["..KhKKlwwKKmK..", "...KhlwwdmmK...", ".KKhlwwdmmmdKK.", "KhhlwwwwwwdmddK", ".KKmmddwwdmdKK.", "...KmlwwdmdK...", "..KmKKwdmKKdK.."]
    img = hand_star({"K": (110,48,18), "d": (196,92,20), "m": (240,150,28), "l": (252,200,56), "h": (255,236,130), "w": (255,255,240)}, bolt)
    return twinkles(img, f, (255,236,130))

def void_star(f):
    hole = ["..KhKKwwlKKmK..", "...KwIIIIIlK...", ".KKwIIIIIIImKK.", "KhhwIIIIIIImddK", ".KKwIIIIIIImKK.", "...KlIIIIImK...", "..KmKKlmmKKdK.."]
    img = hand_star({"K": (30,14,58), "d": (70,32,136), "m": (112,58,200), "l": (160,104,240), "h": (204,160,255), "w": (246,230,255), "I": (10,5,20)}, hole)
    for x, y in (((6,6), (8,8)), ((8,6), (6,8)), ((9,7), (5,7)), ((8,9), (6,5)))[f]: img.putpixel((x, y), (70,32,136,255))  # something turns in there
    return twinkles(img, f, (204,160,255))

def fire_star(f):
    flame = [["..KhKKlymKKmK..", "...KlmyymmmK...", ".KKhlyyymymdKK.", "KhllmywwyymmddK", ".KKmyywwwymdKK.", "...KmyywyymK...", "..KmKKyymKKdK.."],
             ["..KhKKyymKKmK..", "...KlmyymymK...", ".KKhlyyyyymdKK.", "KhllyywwyymmddK", ".KKmywwwwymdKK.", "...KmyywyymK...", "..KmKKyymKKdK.."]][f % 2]
    img = hand_star({"K": (88,20,22), "d": (166,36,28), "m": (220,72,26), "l": (244,126,36), "h": (255,184,72), "y": (255,206,74), "w": (255,248,200)}, flame)
    for i, (x, y) in enumerate(((2,13), (13,14), (3,2), (12,3))):   # embers on their way up
        twinkle(img, x + (f+i) % 2, y - f//2, (255,184,72) if (f+i) % 2 else (244,126,36), False)
    return img

def blood_star(f):
    heart = ["...KlrrKrrdK...", ".KKlrwrrrrrdKK.", "KhlmrrrrrrrdddK", ".KKmdrrrrrddKK.", "...KmdrrrddK...", "..KmKKdrdKKdK.."]
    bright = f == 1                                    # one beat in four
    img = hand_star({"K": (46,8,28), "d": (92,10,34), "m": (130,16,38), "l": (168,26,44), "h": (214,70,70),
                     "r": (255,76,76) if bright else (232,44,54), "w": (255,214,200)}, heart, 5)
    for x, top, start in ((3,12,0), (11,12,2)):        # two drops, each falling in its turn
        age = (f - start) % 4
        for y in {0: (top,), 1: (top, top+1), 2: (top+2, top+3), 3: ()}[age]: img.putpixel((x, y), (200,30,46,255))
    return img

def blank_star():
    socket = ["...KhllSlmmK...", ".KKhllSSSmmdKK.", "KhhllSSSSSmmddK", ".KKmllSSSlmdKK.", "...KmllSlmdK..."]
    return hand_star({"K": (54,58,80), "d": (124,130,158), "m": (168,174,198), "l": (210,214,230), "h": (250,250,255), "S": (78,82,110)}, socket, 5)

def stardust(f):
    img = drawn(["", "", "", "", "", "", "",
                 ".......KK.......",
                 "......KhlK......",
                 ".....KhllmK.KK..",
                 "...KKlwlmmKKhmK.",
                 "..KhlllpllmlmdK.",
                 ".KhlpllmmmpmmddK",
                 ".KlmllmmpmmdmdK.",
                 "..KKmdmmddddKK..",
                 "....KKKKKKKK...."],
                {"K": (62,30,104), "d": (116,70,182), "m": (160,108,228), "l": (206,164,252), "h": (240,220,255), "w": (255,255,255), "p": (150,232,255)})
    return twinkles(img, f, (240,220,255), ((4,6), (11,5), (8,2), (13,7)))

def summoner(f):
    img = drawn([".....KKKKKK.....",
                 "...KKllmmmmKK...",
                 "..KlwwmmmmmmdK..",
                 "..KlwmmmmmmmdK..",
                 ".KlwmmmmmmmmmdK.",
                 ".KlmmmmmmmmmmdK.",
                 ".KlmmmmmmmmmmdK.",
                 ".KmmmmmmmmmmddK.",
                 ".KmmmmmmmmmmddK.",
                 "..KmmmmmmmmddK..",
                 "..KdmmmmmmdddK..",
                 "...KKddddddKK...",
                 "...KGgKKKKgnK...",
                 "..KGggggggggnK..",
                 ".KKnnnnnnnnnnKK.",
                 ".KKKKKKKKKKKKKK."],
                {"K": (34,20,56), "d": (62,32,112), "m": (92,50,160), "l": (140,92,214), "w": (232,216,255),
                 "G": (255,238,160), "g": (236,178,64), "n": (166,100,40)})
    size = (1, 2, 3, 2)[f]                             # the star inside swells and fades
    for i in range(-size, size+1):
        for x, y in ((8+i, 6), (8, 6+i)): img.putpixel((x, y), (255,255,255,255) if abs(i) < 2 else (255,216,120,255))
    return img

def wisp(f, bite=False):
    rows = ["",
            ".....pppppp.....",
            "...ppIIIIIIpp...",
            "..pIsssIIIIIIp..",
            "..pIsIIIIIIIIp..",
            ".pIIwwIIIIwwIIp.",
            ".pIIwwIIIIwwIIp.",
            ".pIIvvIIIIvvIIp.",
            ".pIIIIIIIIIIIIp.",
            "..pIIIIIIIIIIp..",
            "..pIIIIIIIIIIp..",
            "...pIIIIIIIIp...",
            "....ppIIIIIp....",
            "......ppIIIp....",
            ".........pIp....",
            "..........p....."]
    if bite:                                           # angry eyes and an open mouth full of teeth
        rows[5:12] = [".pwwIIIIIIIIwwp.",
                      ".pIwwwIIIIwwwIp.",
                      ".pIIvwIIIIwvIIp.",
                      ".pIIIIIIIIIIIIp.",
                      "..pwmwmwwmwmwp..",
                      "..pmmmmmmmmmmp..",
                      "...pwmwmmwmwp..."]
    sway = (0, 1, 0, -1)[f]                            # only the tail
    rows = [row if y < 12 or not row else ("." + row[:-1] if sway > 0 else row[1:] + "." if sway < 0 else row) for y, row in enumerate(rows)]
    return drawn(rows, {"p": (116,70,190), "I": (18,10,32), "s": (52,32,86), "w": (255,255,255), "v": (196,150,255), "m": (92,22,110)})

def item(name, frames, frametime=4):
    size = frames[0].width
    sheet = Image.new("RGBA", (size, size*len(frames)))
    for i, im in enumerate(frames): sheet.paste(im, (0, size*i))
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
    """Holds the place of the dark and rainbow screen edges. text.vsh stretches it over the whole screen and text.fsh
    draws them, so only its size and outline matter."""
    img = Image.new("RGBA", (256, 144))
    ImageDraw.Draw(img).rectangle((0, 0, 255, 143), outline=(255,255,255,255))
    return img

# ---- Fire star ----
# The Ocean bar's shape in fire colours, a little shorter, filled with one colour, which the plugin tints.
# It is wrapped in fire drawn as pixel art: tongues in flat layers of colour with a dark outline.
FTOP = 24                  # the flames reach this far above the middle of the bar
INSET = 16                 # how much shorter than the Ocean bar the main bar is at each end
FHALF, FTALL = 64.5, 3.5   # half the size of the main bar's filling
MW, MHALF = 104, 42        # width of the small bar's glyph, and half its length
SLIDE = 20                 # ticks a colour takes to slide in; matches Heat.java
EMBER, FLARE, HOT, DEEPRED = (255,122,24), (255,196,60), (255,246,206), (196,30,14)
GOLD, CRIMSON = (255,206,92), (206,44,14)   # the frame's light and deep colours
SHEEN = ((2,(255,196,96),110), (3,(255,196,96),50), (5,(120,14,0),34), (6,(120,14,0),60), (7,(120,14,0),30), (8,(255,150,60),60))   # row, colour, opacity

# The flat colours of the flames, from the dark outline inwards, and how much of a flame each fills
CELS = ((74,8,20), (206,38,26), (246,116,30), (255,202,70), (255,246,206))
FILLS = (1, .7, .42, .2)
# Every flame around the bar, placed by eye: where it stands, where its tip is, and half its width
FLAMES = ((-87,3,-87.5,-11,3.4), (-81,1,-77.5,-22,5.2), (-74,-3,-74.5,-12,3.2), (-65,-4,-60.5,-9,3.6), (-55,-4,-52.5,-7.5,2.6),
          (-46,-4,-41,-9,3.6), (-36,-4,-34.5,-7,2),
          (-21,-4,-19,-7.5,2.4), (19,-4,22.5,-8,3), (30,-4,31.5,-7,2), (46,-4,50,-8.5,3.4),
          (62,-4,64.5,-7.5,2.4), (70,-4,74.5,-11,3.4), (79,0,84.5,-21,5.2), (87,3,89,-9,3),
          (-85,4,-83,13,3.6), (-77,5,-71,15,4.6), (-66,5,-63,10.5,3), (-57,5,-51.5,13.5,4), (-47,5,-43.5,10,3), (-37,5,-33,8.5,2.6),
          (-24,5,-18,9,4), (-9,5,-4,9,4), (7,5,13,9,4), (22,5,28,9,4), (36,5,39,8.5,2.6), (46,5,51,11.5,3.6), (57,5,59,8.5,2.4),
          (66,5,71,13,4), (76,5,79,10.5,3), (84,4,87,14.5,4))
SPARKS = ((-84,-16,2), (-88,-17,2), (-90,-4,1), (77,-17,2), (90,-15,2), (-64,14,1), (55,14,2), (90,8,1), (-47,14,2))   # x, y and colour
# Flames beside the star in the middle, swept away from it: outline, red, orange, yellow, white
SPURT = ["...........###.....","......#####rr##....","....##rrrroooor##..","......##rrooyyyoo##",
         "..#####rrooyyywwwww","##rrrrroooyyywwwwww","..###rrrooyyyywwwww",".....##rrooyyyyoo##",
         "..###rrroooooor##..","...###rrrrrr##.....",".....#######......."]

def fire_gap(x, y):
    """How far this is outside the main bar's filling."""
    return math.hypot(max(0, abs(x-.5)-FHALF), max(0, abs(y-.5)-FTALL))

def fire_canvas(draw):
    """Draws in the Ocean bar's coordinates, then fits the result to the size of the Fire bar's layers."""
    img = Image.new("RGBA", (W, FTOP+VLOW)); draw(img)
    big = Image.new("RGBA", (W*VD, (FTOP+VLOW)*VD))
    big.paste(img.resize(big.size, 0), (0, (FTOP-Y-5)*VD))
    return big

def fire_flames():
    """The fire around the bar as pixel art, as large as Minecraft's own pixels. It stands still."""
    cells = {}
    def near_bar(x, y): return math.hypot(max(0, abs(x)-75), max(0, abs(y-.5)-5.5))
    for depth, fill in enumerate(FILLS):
        paths = []
        for x, y, tipx, tipy, width in FLAMES:                  # each bends on its way up, and ends in a point
            tall = tipy - y; tip = (x + (tipx-x)*fill**.5, y + tall*fill)
            paths.append((curve((x, y), (x - (tipx-x)*.35, y + tall*.55*fill), tip, 24), width*fill**.8))
        for x in range(-91, 91):
            for y in range(-FTOP, VLOW):
                at = (x+.5, y+.5)
                # a rim hugs the whole bar, so that the flames grow out of it without a seam
                if near_bar(*at) < (2.2, 1.2, 0, 0)[depth] or any(
                        math.dist(at, spot) < max(.55, width*(1 - (k/24)**1.5)) for path, width in paths for k, spot in enumerate(path)):
                    cells[x, y] = depth + 1
    img = Image.new("RGBA", (182, FTOP+VLOW))
    def dot(x, y, colour):
        if -91 <= x < 91 and -FTOP <= y < VLOW: img.putpixel((x+91, y+FTOP), CELS[colour] + (255,))
    for x, y in cells:
        for side in ((x+1,y), (x-1,y), (x,y+1), (x,y-1)):
            if side not in cells: dot(*side, 0)
    for (x, y), colour in cells.items(): dot(x, y, colour)
    for x, y, colour in SPARKS:
        if (x, y) not in cells: dot(x, y, colour)
    return img.resize((182*VD, (FTOP+VLOW)*VD), Image.NEAREST)

def fire_back():
    """The fire around the bar, and both empty bars."""
    def paint(x, y):
        if abs(x) <= 75 and abs(y-.5) <= 5.5: return [(CELS[0], 1)]   # the bar's own outline, as dark as the flames'
        my = y - 11                                             # the small bar underneath
        if abs(x) <= MHALF+1 and abs(my) <= 2:
            edge = abs(x) > MHALF or abs(my) > 1.5
            return [((255,170,70) if edge else (26,8,7), 1)]
        return []
    img = fire_flames(); img.alpha_composite(layer(182, FTOP, VLOW, paint))
    return img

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
        spurt = dict(zip("#royw", CELS))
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

def black_hole():
    """A voxel sphere model with a spiral drawn on it, one pixel for each voxel."""
    tex = drawn(["KKKdddmmmmddKKKK","KKdmmmllllmmdKKK","KdmmllhhllllmdKK","KdmlllddddmllmdK","dmmlddKKKKddllmd","dmldKKKKKKKKdlmd",
                 "dmldKKKddddKdlmm","mmldKKdmmlldKdlm","mldKKdlhhmddKdlm","mldKKdllmddKKdlm","mmldKKddddKKdllm","dmlldKKKKKKdllmd",
                 "KdmllddKKddllmdK","KKdmmlllllllmdKK","KKKddmmmmmmddKKK","KKKKKdddddddKKKK"],
                {"K": (14,8,28), "d": (48,22,92), "m": (88,42,160), "l": (136,76,220), "h": (204,154,255)})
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
    # item.fsh draws a smooth ball on this square, just big enough to cover the one above. The square itself is
    # invisible, so that the plain ball is still there if something like Iris replaces the shader
    mark = Image.new("RGBA", (16,16))
    for x in range(16):
        for y in range(16): mark.putpixel((x, y), (137, 42, 200 + x//8 + y//8*2, 0))   # must match item.vsh
    mark.save(f"{ITEMS}/textures/item/black_hole_mark.png")
    elements.append({"from":[-16,-16,8], "to":[32,32,8], "light_emission":15,
                     "faces":{k:{"uv":[1,1,15,15],"texture":"#m"} for k in ("north","south")}})
    json.dump({"textures":{"s":"astral:item/black_hole","m":"astral:item/black_hole_mark","particle":"astral:item/black_hole"},"elements":elements},
              open(f"{ITEMS}/models/item/black_hole.json","w"))
    json.dump({"model":{"type":"minecraft:model","model":"astral:item/black_hole"}}, open(f"{ITEMS}/items/black_hole.json","w"))

ROUND, BANDS, PANEL, SPLASH = 24, 12, 32, 48           # panels round the ball and from top to bottom, their pixels, and frames
def area_bubble():
    """The clear ball of the God armour: flat panels, each cut to its shape by the texture, which is animated. A drop
    lands on top of it, and its rings run down to the bottom. Its radius is 16, or one block. Most of it is left empty,
    because Minecraft doesn't draw water or clouds behind a see-through pixel of an item."""
    elements, rows = [], BANDS*PANEL
    down, inside = np.zeros((rows, PANEL)), np.zeros((rows, PANEL), bool)    # how far from the top, as an angle
    delta = math.pi/ROUND
    for band in range(BANDS):
        low, high = (math.pi*(band + k)/BANDS - math.pi/2 for k in (0, 1))
        (r0, y0), (r1, y1) = ((16*math.cos(a)*math.cos(delta), 16*math.sin(a)) for a in (low, high))
        long = math.hypot(r1-r0, y1-y0)
        out, along = ((y1-y0)/long, (r0-r1)/long), ((r1-r0)/long, (y1-y0)/long)   # away from the middle, and up the panel
        away, a, b = out[0]*r0 + out[1]*y0, along[0]*r0 + along[1]*y0, along[0]*r1 + along[1]*y1
        w0, w1 = 16*math.cos(low)*math.sin(delta), 16*math.cos(high)*math.sin(delta)
        wide, tilt, v = max(w0, w1), math.degrees(math.atan2(out[1], out[0])), (BANDS-1-band)*16/BANDS
        uv = [0, v, 16, v+16/BANDS]
        for k in range(ROUND):
            elements.append({"from":[round(8-wide,4), round(8+a,4), round(8-away,4)], "to":[round(8+wide,4), round(8+b,4), round(8-away,4)],
                             "rotation":{"origin":[8,8,8], "x":round(tilt,4), "y":360*k/ROUND, "z":0}, "shade":False, "shade_direction_override":"up",
                             "light_emission":15, "faces":{"south":{"uv":uv,"texture":"#s"}, "north":{"uv":[16,uv[1],0,uv[3]],"texture":"#s"}}})
        for py in range(PANEL):
            t, row = 1 - (py+.5)/PANEL, (BANDS-1-band)*PANEL + py
            for px in range(PANEL):
                x, y = ((px+.5)/PANEL*2 - 1)*wide, a + (b-a)*t
                up = out[1]*away + along[1]*y
                down[row, px] = math.acos(up/math.sqrt(x*x + away*away + y*y))
                inside[row, px] = abs(x) <= w0 + (w1-w0)*t + .02
    neon = np.array([(150,246,255), (74,240,255), (96,190,255), (130,150,255), (176,120,255), (226,112,240), (255,110,226)], float)
    hue = neon[np.clip(down/1.75*len(neon), 0, len(neon)-1).astype(int)]     # from the top to the ground
    y, x = np.indices(inside.shape)
    film = np.where((y % 2 == 0) & (x % 2 == 0), .22, 0)                      # just enough to see where the ball is
    sheet = Image.new("RGBA", (12*PANEL, SPLASH//12*rows))
    for frame in range(SPLASH):
        glow = np.zeros(inside.shape)
        for drop in (0, 1):                                                   # the last one is still on its way down
            front = (frame/SPLASH + drop)*1.6
            for ring, power in enumerate((1, .7, .45, .25)):
                at = front - ring*.19
                if at <= 0: continue
                behind = at - down                                            # steep in front, and softer behind
                glow = np.maximum(glow, power*(1 - .25*min(at/1.7, 1))*np.clip(1.2 - np.where(behind < 0, -behind/.035, behind/.075), 0, 1))
        level = np.select([glow > .8, glow > .6, glow > .42, glow > .27, glow > .12], [.92, .76, .58, .42, .28], 0)  # a few steps, as in pixel art
        alpha = np.maximum(level, film)*inside
        white = np.select([glow > .8, glow > .6], [.8, .4], 0)[...,None]
        rgba = np.dstack([hue + (255-hue)*white, alpha*255]).round().astype(np.uint8)
        rgba[alpha == 0] = 0
        sheet.paste(Image.fromarray(rgba, "RGBA"), (frame%12*PANEL, frame//12*rows))
    sheet.save(f"{ITEMS}/textures/item/bubble.png", optimize=True)
    json.dump({"animation":{"width":PANEL,"height":rows,"frametime":1}}, open(f"{ITEMS}/textures/item/bubble.png.mcmeta","w"))
    json.dump({"textures":{"s":"astral:item/bubble","particle":"astral:item/bubble"},"elements":elements}, open(f"{ITEMS}/models/item/bubble.json","w"))
    json.dump({"model":{"type":"minecraft:model","model":"astral:item/bubble"}}, open(f"{ITEMS}/items/bubble.json","w"))

def atom():
    """One ring of the Void star's force field (Atom.java): short rods in a circle of 16, or one block, and a bright cube
    with a tail that fades behind it. It is turned by the plugin, towards larger angles."""
    steps, rods = 16, 32
    tail = [(250,240,255), (232,206,255), (199,155,255), (172,120,246), (148,86,236), (126,60,226), (106,43,217), (90,36,188),
            (76,31,160), (64,27,136), (54,24,115), (46,21,98), (40,19,85), (35,17,74), (31,15,65), (28,14,58)]
    im = Image.new("RGBA", (steps, steps))
    for x in range(steps):
        for y in range(steps): im.putpixel((x, y), (*mix(tail[x], (255,255,255) if y < 5 else (0,0,0), .18 if y < 5 or y > 10 else 0), 255))
    im.save(f"{ITEMS}/textures/item/atom.png", optimize=True)
    elements = []
    def box(wide, thick, at, turn, step):
        faces = {side:{"uv":[step+.1, 0, step+.9, 16],"texture":"#s"} for side in ("north","south","east","west","up","down")}
        elements.append({"from":[round(8-wide/2,4), round(8-thick/2,4), round(8+at-thick/2,4)], "to":[round(8+wide/2,4), round(8+thick/2,4), round(8+at+thick/2,4)],
                         "rotation":{"origin":[8,8,8],"x":0,"y":turn,"z":0}, "shade":False, "shade_direction_override":"up", "light_emission":15, "faces":faces})
    for k in range(rods):
        behind = -k % rods
        box(2*16*math.tan(math.pi/rods) + .1, max(.24, .5 - behind*.022), 16, 360*k/rods, behind*steps//rods)
    box(1.7, 1.7, 16, 0, 0)
    json.dump({"textures":{"s":"astral:item/atom","particle":"astral:item/atom"},"elements":elements}, open(f"{ITEMS}/models/item/atom.json","w"))
    json.dump({"model":{"type":"minecraft:model","model":"astral:item/atom"}}, open(f"{ITEMS}/items/atom.json","w"))

# ---- Blood star ----
# Pixel art with one image pixel for each interface pixel, like Minecraft's own: a few flat colours,
# hard edges, light from the upper left. Two rails with blood winding along them, a wing at each end, the
# left one upside down, and a four-pointed star in the middle that blood flows outwards from.
BUP, BEND = 28, 58                 # reach above the middle, and how far the blood can flow to each side
BAR_X, BAR_Y = 64, 5               # half the size of the bar between the wings
GORE, CLOTTED, FRESH, PINK = (176,8,26), (84,0,12), (236,34,44), (255,150,150)
HW, HUP, HLOW = 28, 13, 11         # the star's glyph
REACH = 32                         # how far the wings and the glow can reach above and below the middle
FLOWS = 12                         # frames of the flowing blood, one interface pixel apart
BEATS, GLOWS = 8, 16               # sizes of the star in the middle, and strengths of the glow
# From shadow to light. Shadows lean to purple and lights to orange
TONES = {"#": (24,6,16), "d": (70,10,30), "m": (126,16,34), "l": (190,26,38), "h": (236,70,62), "w": (255,186,160)}

class Canvas:
    """Whole interface pixels, counted from the middle of the bar."""
    def __init__(self, width, up, low):
        self.img = Image.new("RGBA", (width, up+low)); self.cx, self.cy = width//2, up
    def dot(self, x, y, tone):
        x += self.cx; y += self.cy
        if 0 <= x < self.img.width and 0 <= y < self.img.height: self.img.putpixel((x, y), TONES[tone] + (255,))
    def shape(self, pixels):
        """Lays down a shape with a dark line around it."""
        for x, y in pixels:
            for near_ in ((x+1,y), (x-1,y), (x,y+1), (x,y-1)):
                if near_ not in pixels: self.dot(*near_, "#")
        for (x, y), tone in pixels.items(): self.dot(x, y, tone)
    def done(self): return self.img.resize((self.img.width*VD, self.img.height*VD), Image.NEAREST)

def curve(a, b, c, n=40):
    return [tuple((1-t)**2*p + 2*t*(1-t)*q + t*t*r for p, q, r in zip(a, b, c)) for t in (i/n for i in range(n+1))]

def feather(path, width, tones, blunt=False):
    """The pixels of one feather along a path. Its lit side faces the upper left."""
    out = {}; xs, ys = zip(*path); n = len(path)-1
    for x in range(math.floor(min(xs)-width-1), math.ceil(max(xs)+width+1)):
        for y in range(math.floor(min(ys)-width-1), math.ceil(max(ys)+width+1)):
            px, py = x+.5, y+.5
            gap, i = min((math.hypot(px-a, py-b), i) for i, (a, b) in enumerate(path)); t = i/n
            reach = width*((1-t**5)**.5 if blunt else max(.25, min(1, .7+t)*(1-t**2.6))) + (.3 if not blunt else 0)
            if gap > reach or (i in (0, n) and gap > .8): continue
            side = ((px-path[i][0])*-.5 + (py-path[i][1])*-.86)/max(.1, width)
            out[x, y] = tones[2] if side > .22 else tones[1] if side > -.3 else tones[0]
    return out

def wing(c, put):
    """One wing, drawn for the right end. `put` moves it into place, so that the light still falls from above."""
    def add(a, b, d, width, tones, blunt=False): c.shape(feather([put(*p) for p in curve(a, b, d)], width, tones, blunt))
    # long feathers, the longest first
    add((58,6), (86,7), (87.5,-23.5), 2.9, "dml")
    add((58,4), (80,3), (81.5,-20.5), 2.7, "dml")
    add((58,2), (74,0), (74.5,-15.5), 2.5, "dml")
    add((57,-1), (67,-2.5), (69.5,-10.5), 2.2, "dml")
    # two reaching back into the bar
    add((67,-1), (59,-2.5), (51,-.5), 1.7, "mlh"); add((67,4), (59,2.5), (52,4.5), 1.7, "mlh")
    # short round ones over the shoulder
    for a, b, d in (((76,3), (80.5,0), (82.5,-7.5)), ((69.5,5.5), (74.5,2.5), (76.5,-5)), ((62,7), (67.5,4), (70,-2))): add(a, b, d, 2.9, "mlh", True)
    # the front edge
    add((54,8), (74,10.5), (84.5,-3.5), 1.6, "mlh")

# Where the blood winding along each rail turns, drawn by eye: how far along, and how far off the rail
WINDING = (((-66,0),(-58,-1),(-51,1),(-42,-2),(-33,1),(-27,0),(-19,-2),(-10,1),(-3,0),(8,-1),(15,1),(22,-2),(32,-1),(38,1),(47,-2),(55,1),(66,0)),
           ((-66,0),(-57,1),(-49,-1),(-43,1),(-32,2),(-24,-1),(-14,1),(-6,0),(5,1),(13,-1),(21,2),(29,1),(36,-1),(46,2),(54,-1),(60,1),(66,0)))

def blood_back():
    """The black inside of the bar, with a faint red glow around it."""
    def paint(x, y):
        gap = math.hypot(max(0, abs(x)-BAR_X), max(0, abs(y)-BAR_Y))
        if gap == 0: return [((0,0,0), 1)]
        return [((130,0,16), .28*clamp(1-gap/4)**1.6)] if gap < 4 else []
    return layer(182, BUP, VLOW, paint)

def blood_frame():
    """The rails, the blood winding along them, then the wings."""
    c = Canvas(182, REACH, REACH)
    for rail, turns in zip((-6, 5), WINDING):
        c.shape({(x, rail): "d" for x in range(-BAR_X, BAR_X)})
        vein = {}
        for x in range(-65, 65):
            (x0, y0), (x1, y1) = next((a, b) for a, b in zip(turns, turns[1:]) if a[0] <= x < b[0])
            y = rail + round(y0 + (y1-y0)*(.5 - .5*math.cos(math.pi*(x-x0)/(x1-x0))))
            vein[x, y] = "h" if y < rail and x % 5 else "l"; vein.setdefault((x, y+1), "m")
        c.shape(vein)
    wing(c, lambda x, y: (x, y))
    wing(c, lambda x, y: (-x, 1-y))                             # upside down, and a touch lower, clear of the cooldowns
    return c.done()

# Twelve pixels of blood, which repeat along the bar
BLOOD = ("mmmmmmmmmmmm", "llllllmmllll", "lhhhhhllllll", "llllhhllllhl", "llllllllllll",
         "llllllllllll", "lmmmllllllll", "mmmmmmllllmm", "mmmmmmmmmmmm", "ddddmmddmmdd")
BLOOD_END = ((4,3,2,1,1,0,0,1,2,3), (4,2,1,1,0,0,1,1,1,3), (3,2,2,1,0,1,1,0,2,4))   # how ragged its end is, in turns

def blood_fills():
    """Each level of blood in each frame. It flows outwards, with a bright edge where it ends."""
    for frame in range(FLOWS):
        for level in range(101):
            c = Canvas(182, 6, 11); reach = round(5 + (BEND-5)*level/100) if level else 0
            for row, tones in enumerate(BLOOD):
                end = reach - BLOOD_END[frame//4][row]
                for side in range(max(0, end)):
                    tone = "w" if side == end-1 and 0 < row < 9 else "h" if side == end-1 else tones[(side-frame) % 12]
                    c.dot(side, row-5, tone); c.dot(-1-side, row-5, tone)
            yield from halves(c.done())

def blood_spark(beat, full):
    """The four-pointed star in the middle. It swells and glows with each heartbeat."""
    t = beat/(BEATS-1); long = 7 + round(2*t)
    img = layer(HW, HUP, HLOW, lambda x, y: [(FRESH, clamp(.7*t + (.35 if full else 0))*clamp(1 - math.hypot(x, y)/11)**1.5)])
    c = Canvas(HW, HUP, HLOW); gem = {}
    for x in range(-12, 12):
        for y in range(-12, 11):
            a, b = abs(x+.5), abs(y+.5)
            if (a/(long+3.5))**.72 + (b/(long+2))**.72 > 1: continue
            # every point is cut like a gem, with one face to the light and one away from it
            flat, faces = a > b, {(True, True): "hl", (False, True): "ml", (True, False): "lm", (False, False): "dd"}
            gem[x, y] = faces[x < 0, y < 0][0 if flat else 1]
            if a+b < 4: gem[x, y] = "h"
            if a+b < 2 or (x, y) in ((-2,-1), (-1,-2)): gem[x, y] = "w"
    if full or t > .8: gem = {at: {"d":"m","m":"l","l":"h","h":"h","w":"w"}[tone] for at, tone in gem.items()}
    c.shape(gem); img.alpha_composite(c.done())
    return wide(img)

def blood_glows():
    """White light around the whole bar and over it, ever stronger. The plugin gives it its colour."""
    shape = blood_frame(); d = ImageDraw.Draw(shape)
    d.rectangle([(91-BAR_X)*VD, (REACH-BAR_Y)*VD, (91+BAR_X)*VD, (REACH+BAR_Y)*VD], fill=(0,0,0,255))
    shape = shape.getchannel("A")
    near_, far = (shape.filter(ImageFilter.GaussianBlur(r*VD)).load() for r in (1.6, 4.2)); on = shape.load()
    w, h = shape.size; alpha = Image.new("L", shape.size); px = alpha.load()
    for i in range(w):
        for j in range(h):
            light = clamp(.75*near_[i,j]/255 + .85*far[i,j]/255)
            inside = .32 + .14*clamp((60 - abs((i+.5)/VD - 91))/14)     # the wings keep their feathers
            light = light*(1-on[i,j]/255) + inside*on[i,j]/255
            px[i,j] = round(255*light*clamp(min(i+1, j+1, w-i, h-j)/(3*VD)))   # never a hard edge
    for k in range(1, GLOWS+1):
        img = Image.new("RGBA", shape.size, (255,255,255,0)); img.putalpha(alpha.point(lambda a: round(a*k/GLOWS)))
        yield from halves(img)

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

# ---- Combat mark and admin menus ----
# Pixel art at Minecraft's own size, in few flat colours with light from the upper left.
NIGHT = (20,12,32)                                     # the outline of everything here
STEEL = ((255,255,255), (206,214,232), (132,142,172))  # a blade's edge, middle and back
GREENS, REDS = ((190,255,176), (92,214,104), (44,142,78)), ((255,176,160), (236,72,70), (150,28,50))
VIOLETS, GOLDS = ((226,206,255), (150,112,232), (88,58,160)), ((255,240,176), (246,192,72), (176,112,34))
GREYS = ((168,160,186), (112,104,132), (72,66,92))

def bordered(cells, size=16, colour=NIGHT):
    """Flat pixels with a dark outline around them."""
    img = Image.new("RGBA", (size, size))
    for x, y in cells:
        for side in ((x+1,y), (x-1,y), (x,y+1), (x,y-1)):
            if side not in cells and 0 <= side[0] < size and 0 <= side[1] < size: img.putpixel(side, colour+(255,))
    for at, c in cells.items():
        if 0 <= at[0] < size and 0 <= at[1] < size: img.putpixel(at, c+(255,))
    return img

def crossed_swords(grip=GOLDS):
    def sword():
        out = {}
        for i in range(8):                             # from the guard up to the tip
            x, y = 5+i, 10-i
            out[x, y] = STEEL[1]
            if i < 7: out[x, y-1] = STEEL[0]; out[x+1, y] = STEEL[2]
        out[13,2] = STEEL[0]
        for x, y, c in ((3,9,0), (4,10,1), (5,11,1), (6,12,2), (3,12,1), (2,13,2)): out[x, y] = grip[c]
        return out
    cells = {(15-x, y): c for (x, y), c in sword().items()}
    back = bordered(cells); back.alpha_composite(bordered(sword()))
    return back

def rows_of(rows, colours, dx=0, dy=0):
    return {(x+dx, y+dy): colours[c] for y, row in enumerate(rows) for x, c in enumerate(row) if c in colours}

def key(tones, rows):
    """A button like a cut gem, with a white sign on it."""
    cells = {}
    for x in range(2, 14):
        for y in range(2, 14):
            if (x in (2,13)) and (y in (2,13)): continue
            cells[x, y] = tones[0] if y == 2 or x == 2 else tones[2] if y == 13 or x == 13 else tones[1]
    img = bordered(cells)
    sign = rows_of(rows, {"#": WHITE}, 8 - len(rows[0])//2, 8 - len(rows)//2)
    for x, y in sign: img.putpixel((x, y+1), tones[2]+(255,))
    for at in sign: img.putpixel(at, WHITE+(255,))
    return img

PLUS = ["..##..","..##..","######","######","..##..","..##.."]
MINUS = ["######","######"]
ARROW_LEFT = ["...#...","..##...",".######","#######",".######","..##...","...#..."]
AGAIN = [".####.#","#....##","#...###","#......","#.....#",".#####."]
CROSS = ["##..##","######",".####.",".####.","######","##..##"]

def lever(on):
    tones = GREENS if on else GREYS
    cells = {(x, y): tones[2] if y == 5 else tones[1] for x in range(1, 15) for y in range(5, 11)
             if not (x in (1,14) and y in (5,10))}
    img = bordered(cells)
    left = 8 if on else 1
    knob = {(x, y): WHITE if y < 9 and x < left+5 else (196,190,214) for x in range(left, left+6) for y in range(4, 12)
            if not (x in (left, left+5) and y in (4,11))}
    img.alpha_composite(bordered(knob))
    return img

def clock(tones, hands=True):
    cells = {}
    for x in range(16):
        for y in range(16):
            far = math.hypot(x-7.5, y-7.5)
            if far < 6.4: cells[x, y] = (tones[0] if x+y < 13 else tones[1] if x+y < 19 else tones[2]) if far > 4.6 else (246,240,255)
    img = bordered(cells)
    if hands:
        for at in ((7,4), (7,5), (7,6), (7,7), (8,7), (9,7), (10,8)): img.putpixel(at, NIGHT+(255,))
    return img

def unset():
    """A time that follows another: only the outline of a clock."""
    img = Image.new("RGBA", (16,16))
    for x in range(16):
        for y in range(16):
            far = math.hypot(x-7.5, y-7.5)
            if 4.9 < far < 6.3 and int((math.atan2(y-7.5, x-7.5)/math.pi+1)*6) % 2 == 0: img.putpixel((x, y), GREYS[0]+(255,))
    return img

def no_wait():
    img = clock(((196,246,255), (104,206,240), (44,128,190)), False)
    for i, x in enumerate(range(4, 12)):
        for dx in (0, 1):
            if x+dx < 12: img.putpixel((x+dx, 11-i), (44,128,190,255))
    return img

def picked(img):
    """The corners of a frame around what is selected."""
    out = img.copy()
    for x, y in ((0,0), (1,0), (2,0), (3,0), (0,1), (0,2), (0,3)):
        for fx, fy in ((x,y), (15-x,y), (x,15-y), (15-x,15-y)): out.putpixel((fx, fy), GOLDS[0]+(255,))
    return out

def leaf():
    return bordered(rows_of(["........oo","......ooo#","....oooo##","...ooow###","..oooww##.","..oow###..","..ow####..",".ww###....",".w........","w........."],
                            {"o": GREENS[0], "#": GREENS[1], "w": GREENS[2]}, 3, 3))

def button(name, img):
    img.save(f"{ITEMS}/textures/item/menu_{name}.png")
    json.dump({"parent":"minecraft:item/generated","textures":{"layer0":f"astral:item/menu_{name}"}}, open(f"{ITEMS}/models/item/menu_{name}.json","w"))
    json.dump({"model":{"type":"minecraft:model","model":f"astral:item/menu_{name}"}}, open(f"{ITEMS}/items/menu_{name}.json","w"))

MARK_LEVELS = 20                                       # must match Glyphs.java
GHOST_FADES = 5                                        # must match FADES in Afterimages
def ghost():
    """An afterimage of the God armour: a glowing head, body and limb, tinted by the plugin. The eyes and the spine are brightest."""
    head = ["##oooo##","#......#","#......#","o,,,,,,o","owwooww,","o,,,,,,o","#,,..,,#","##oooo##"]
    chest = ["#oo..oo#","o.o##o.o","o..oo..o","o.,,,,.o","o......o",",,,oo,,,","o......o","o.,,,,.o","o......o",",,,oo,,,","o......o","#oooooo#"]
    spine = ["#oowwoo#","o..ww..o","o..,,..o","o.owwo.o","o..ww..o","o..,,..o","o.owwo.o","o..ww..o","o..,,..o","o.owwo.o","o..ww..o","#oooooo#"]
    limb = ["#oo#","o..o","o..o","o,,o","o..o","ooo,","o..o","o..o","o,,o","o..o","ooo,","#oo#"]
    back, flank = head[:3] + ["o......o"]*3 + head[6:], [r[0] + r[2:4] + r[0] for r in chest]
    sheet = [[" "]*32 for _ in range(32)]
    spots = {"face": (0,0,head), "skull": (8,0,back), "chest": (0,8,chest), "spine": (8,8,spine), "flank": (16,8,flank), "limb": (20,8,limb),
             "slab": (0,20,["#oooooo#","o......o","o......o","#oooooo#"]), "end": (8,20,["#oo#","o..o","o..o","#oo#"])}
    for x, y, rows in spots.values():
        for j, row in enumerate(rows):
            for i, c in enumerate(row): sheet[y+j][x+i] = c
    def uv(name):
        x, y, rows = spots[name]
        return {"uv": [x/2, y/2, (x+len(rows[0]))/2, (y+len(rows))/2], "texture": "#m", "tintindex": 0}
    # An item is shown turned half round, so the side to the north looks ahead
    parts = ({"north": "face", "south": "skull", "east": "skull", "west": "skull", "up": "skull", "down": "skull"},
             {"north": "chest", "south": "spine", "east": "flank", "west": "flank", "up": "slab", "down": "slab"},
             {"north": "limb", "south": "limb", "east": "limb", "west": "limb", "up": "end", "down": "end"})
    entries = []
    for fade in range(GHOST_FADES):
        left = (1, .76, .54, .34, .18)[fade]
        look = {".": (214, 165), ",": (196, 158), "o": (238, 190), "#": (250, 205), "w": (255, 255), " ": (255, 0)}
        img = Image.new("RGBA", (32,32))
        for y, row in enumerate(sheet):
            for x, c in enumerate(row):
                shade, alpha = look[c]
                img.putpixel((x,y), (shade, shade, shade, max(30, round(alpha*left)) if alpha else 0))
        img.save(f"{ITEMS}/textures/item/ghost_{fade}.png")
    for p, faces in enumerate(parts):
        for fade in range(GHOST_FADES):
            name = f"ghost_{p}_{fade}"
            json.dump({"textures": {"m": f"astral:item/ghost_{fade}", "particle": f"astral:item/ghost_{fade}"},
                       "elements": [{"from": [0,0,0], "to": [16,16,16], "shade": False, "light_emission": 15,
                                     "faces": {side: uv(look) for side, look in faces.items()}}]}, open(f"{ITEMS}/models/item/{name}.json", "w"))
            entries.append({"threshold": p*GHOST_FADES+fade, "model": {"type": "minecraft:model", "model": f"astral:item/{name}",
                            "tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": 0xFFFFFF}]}})
    json.dump({"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                         "entries": entries, "fallback": entries[0]["model"]}}, open(f"{ITEMS}/items/ghost.json", "w"))

def combat_mark(level):
    """A slot like the offhand's, with crossed swords over red that sinks as the time runs out."""
    img = Image.new("RGBA", (22,22)); d = ImageDraw.Draw(img)
    d.rectangle((0,0,21,21), fill=NIGHT+(255,))
    d.rectangle((1,1,20,20), fill=REDS[1]+(255,)); d.line((2,20,20,20), fill=REDS[2]+(255,)); d.line((20,2,20,20), fill=REDS[2]+(255,))
    d.line((1,1,19,1), fill=REDS[0]+(255,)); d.line((1,1,1,19), fill=REDS[0]+(255,))
    d.rectangle((2,2,19,19), fill=(38,16,34,255))
    full = round(18*level/MARK_LEVELS)
    if full:
        d.rectangle((2,20-full,19,19), fill=(132,24,44,255))
        d.line((2,20-full,19,20-full), fill=(226,70,70,255))
    for x, y in ((1,1), (20,1), (1,20), (20,20)): img.putpixel((x, y), NIGHT+(255,))
    img.alpha_composite(crossed_swords(), (3,3))
    return img

MARK_DIGITS = [[".##.","#..#","#..#","#..#","#..#","#..#",".##."], ["..#.",".##.","..#.","..#.","..#.","..#.",".###"],
          [".##.","#..#","...#","..#.",".#..","#...","####"], ["###.","...#","...#",".##.","...#","...#","###."],
          ["#..#","#..#","#..#","####","...#","...#","...#"], ["####","#...","###.","...#","...#","#..#",".##."],
          [".##.","#...","#...","###.","#..#","#..#",".##."], ["####","...#","..#.","..#.",".#..",".#..",".#.."],
          [".##.","#..#","#..#",".##.","#..#","#..#",".##."], [".##.","#..#","#..#",".###","...#","...#",".##."]]
def mark_digit(n):
    """White, to be tinted, with its outline on all sides so that it can be read anywhere."""
    cells = rows_of(MARK_DIGITS[n], {"#": WHITE}, 1, 1)
    img = Image.new("RGBA", (6,9), (0,0,0,0))
    for x, y in cells:
        for dx in (-1,0,1):
            for dy in (-1,0,1): img.putpixel((x+dx, y+dy), NIGHT+(255,))
    for at in cells: img.putpixel(at, WHITE+(255,))
    return img

MENU_W, MENU_H = 176, 222                              # a chest with six rows, and the player's own slots
MENU_STARS = ((150,9,2), (158,7,1), (165,12,1), (14,24,0), (31,60,0), (9,92,1), (24,118,0), (52,21,0), (88,30,0), (121,22,1), (160,34,0),
              (168,70,1), (149,104,0), (101,66,0), (70,100,0), (118,117,0), (43,110,1), (135,58,0), (8,48,0), (167,118,0), (76,62,0), (57,84,0))
def menu_back(wells):
    """Drawn over Minecraft's own chest screen. wells is every slot that gets a frame, and its colour."""
    img = Image.new("RGBA", (MENU_W, MENU_H)); d = ImageDraw.Draw(img)
    def box(x0, y0, x1, y1, c): d.rectangle((x0, y0, x1, y1), fill=c+(255,))
    box(2,0,173,221,NIGHT); box(0,2,175,219,NIGHT); box(1,1,174,220,NIGHT)
    box(2,1,173,220,VIOLETS[1]); box(1,2,174,219,VIOLETS[1])
    box(3,1,171,1,VIOLETS[0]); box(1,3,1,217,VIOLETS[0]); box(3,220,173,220,VIOLETS[2]); box(174,3,174,219,VIOLETS[2])
    box(3,3,172,218,NIGHT)
    for y, c in ((4,(50,34,86)), (17,(38,26,68)), (62,(33,22,60)), (98,(29,19,53))): box(4,y,171,217,c)
    box(4,16,171,16,(88,58,160))
    for x, y, size in MENU_STARS:
        d.point((x, y), fill=(226,206,255,255) if size else (112,88,172,255))
        if size:
            for dx, dy in ((1,0), (-1,0), (0,1), (0,-1)): d.point((x+dx, y+dy), fill=(112,88,172,255))
        if size == 2:
            d.point((x, y), fill=GOLDS[0]+(255,))
            for dx, dy in ((1,0), (-1,0), (0,1), (0,-1)): d.point((x+dx, y+dy), fill=GOLDS[1]+(255,))
            for dx, dy in ((2,0), (-2,0), (0,2), (0,-2)): d.point((x+dx, y+dy), fill=GOLDS[2]+(255,))
    # a light ribbon between the two halves, where Minecraft writes "Inventory" in dark grey
    box(4,126,171,136,(166,142,214)); box(4,126,171,126,(208,190,244)); box(4,136,171,136,(104,80,158)); box(4,137,171,137,NIGHT)
    def well(x, y, c):
        box(x,y,x+17,y+17,(12,7,22)); box(x+1,y+1,x+17,y+17,(104,80,158)); box(x+1,y+1,x+16,y+16,c)
    for row, col, c in wells: well(7+18*col, 17+18*row, c)
    for row in range(4):
        for col in range(9): well(7+18*col, 138+18*row if row < 3 else 196, (24,15,42))
    return img

def menu_backs():
    dark, calm, fight = (22,14,40), (20,44,42), (60,20,42)
    yield menu_back([])
    yield menu_back([(row, col, dark) for row in range(1,5) for col in range(1,8)])
    yield menu_back([(row, col, calm if row == 2 else fight) for row in (2,3) for col in range(2,8)])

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
add("void_back", halves(layer(182, VTOP, VLOW, void_hole)), 2, VMID+VTOP, 0xE550, VD)
add("void_core", [void_core(p, full) for full in (False, True) for p in range(4)], 4, VMID+CORE_UP, 0xE402, VD)
add("void_segment", [h for d in (False, True) for l in range(51) for h in halves(void_segment(l, d))], 4, VMID+SEG, 0xE480, VD)
add("fire_frame", halves(fire_frame()), 2, VMID+FTOP, 0xE620, VD)
add("fire_back", halves(fire_back()), 2, VMID+FTOP, 0xE610, VD)
add("fire_slide", [h for k in range(1, SLIDE) for h in halves(fire_slide(k))], 4, VMID+FTOP, 0xE5E0, VD)
add("fire_fill", halves(fire_fill()), 2, VMID+FTOP, 0xE590, VD)
add("fire_flash", [h for f in range(3) for h in halves(fire_flash(f))], 4, VMID+FTOP, 0xE598, VD)
add("fire_meter", [fire_meter(l) for l in range(51)] + [fire_meter(50, f) for f in range(4)], 4, 4, 0xE5A0, VD)

add("blood_back", halves(blood_back()), 2, VMID+BUP, 0xED00, VD)
add("blood_frame", halves(blood_frame()), 2, VMID+REACH, 0xED02, VD)
add("blood_spark", [blood_spark(b, f) for f in (False, True) for b in range(BEATS)], 4, VMID+HUP, 0xED04, VD)
add("blood_glow", list(blood_glows()), 4, VMID+REACH, 0xED20, VD)
add("bio_hearts", [bio_hearts(n) for n in range(21)], 3, -26, 0xED40)     # exactly over the player's own hearts
add("blood_fill", list(blood_fills()), 16, VMID+6, 0xEE00, VD)

def symbol(rows, colours, name, code, lift=0):
    """An 8x8 cooldown icon, which can be lifted above where the others are."""
    img = Image.new("RGBA", (8,8))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".": img.putpixel((x,y), colours[c]+(255,))
    if img.getpixel((7,0))[3] == 0: img.putpixel((7,0), (0,0,0,1))
    # Minecraft needs height >= ascent, so pad below, as the other cooldown symbols are
    resized(padded(img, 28+lift), 28+lift, 28+lift, name, code)

for i, rows in enumerate((
        ["..#.#...",".#...#..","#.###.#.","..#o#...","..#oo#..",".#.##.#.","#......#","........"],
        ["...##...",".#.##.#.","..#oo#..","##o..o##","##o..o##","..#oo#..",".#.##.#.","...##..."])):
    symbol(rows, {"#": LILAC, "o": VIOLET}, f"void_icon{i}", 0xE940+i)
symbol(["........","..###..#",".#ooo#.#","#owoooo#","#oooooo#",".#ooo#.#","..###..#","........"],
       {"#": (18,71,127), "o": (69,200,245), "w": WHITE}, "fishies_icon", 0xE942)
for i, rows in enumerate((                             # Ember Wave, Ignition Burst, Fireball
        ["......#.","..#...##","...#..#o",".#..#.#o",".#..#.#o","...#..#o","..#...##","......#."],
        ["#..#...#",".#.##.#.","..#oo#..","##owo#..","..#owo##","..#oo#..",".#.##.#.","#...#..#"],
        [".....#.#","....#.#.","..###o#.",".#oow#..","#ooww#..","#oooo#..",".#oo#...","..##...."])):
    symbol(rows, {"#": EMBER, "o": FLARE, "w": HOT}, f"fire_icon{i}", 0xE944+i, 3)
for i, rows in enumerate((                             # Heart Accumulation, Bio Enhancement, Bloodlust
        [".##.##..","#oo#oo#.","#ooooo#w",".#ooo#ww","..#o#www","...#..w.","......w.","......w."],
        ["#......o",".#....o.","..#wwo..","...oo...","..oww#..",".o....#.","o......#","........"],
        ["......ww",".....ww.","....ww..","o..ww...",".oww....","..oo....",".#.#o...","#...#..."])):
    symbol(rows, {"#": GORE, "o": FRESH, "w": (226,150,255) if i == 1 else PINK}, f"blood_icon{i}", 0xE947+i, 3)
resized(edges(), 144, 69, "edges", 0xE920)             # drawn as a title

item("ocean_star", [ocean_star(f) for f in range(4)]); item("velocity_star", [velocity_star(f) for f in range(4)], 3)
item("void_star", [void_star(f) for f in range(4)], 5); item("blank_star", [blank_star()]); item("fire_star", [fire_star(f) for f in range(4)], 4)
item("stardust", [stardust(f) for f in range(4)], 5); item("stardust_summoner", [summoner(f) for f in range(4)], 5)
item("blood_star", [blood_star(f) for f in range(4)], 5); item("wisp", [wisp(f) for f in range(4)], 4); item("wisp_bite", [wisp(f, True) for f in range(4)], 2); black_hole(); ghost(); area_bubble(); atom()

# The mark starts level with the top of the hotbar, and the numbers stand in the middle of it
add("combat_mark", [combat_mark(l) for l in range(MARK_LEVELS+1)], 7, -43, 0xED60)
add("mark_digits", [mark_digit(n) for n in range(10)], 10, -49, 0xED80)
add("menus", list(menu_backs()), 1, 13, 0xED90)        # from the title down to the last slot
for name, img in (("plus", key(GREENS, PLUS)), ("minus", key(REDS, MINUS)), ("back", key(VIOLETS, ARROW_LEFT)),
                  ("next", key(VIOLETS, [row[::-1] for row in ARROW_LEFT])), ("reset", key(((196,246,255), (78,150,222), (36,82,158)), AGAIN)),
                  ("delete", key(REDS, CROSS)), ("on", lever(True)), ("off", lever(False)), ("combat", crossed_swords()), ("calm", leaf())):
    button(name, img)
for name, img in (("time", clock(GREENS)), ("time_combat", clock(REDS)), ("zero", no_wait()), ("unset", unset())):
    button(name, img); button(name + "_selected", picked(img))
json.dump(providers, open(os.path.join(OUT, "providers.json"), "w"))
print("wrote", len(providers), "font providers")
