"""Draws the weapon textures and writes the models of the resource pack.

Usage: python tools/textures.py [preview.png]      (needs Pillow)

The textures of Echo Saber and Sunbreaker are finished files; this script only writes their models.
Thornfang and Tidecaller are finished pictures in tools/base/, which this script animates. u runs along the
weapon from the lower left to the upper right corner, v across it with positive values towards the lower right.
"""
import json
import math
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from PIL import Image

SIZE, FRAMES = 64, 24
PACK = Path(__file__).resolve().parent.parent / "resourcepack"
TEXTURES = PACK / "assets/akashic/textures/item"
BASE = Path(__file__).resolve().parent / "base"
sin, cos, pi, hypot = math.sin, math.cos, math.pi, math.hypot

RAMPS = {name: [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in colors.split()] for name, colors in {
    "gold": "5a2a10 8f4c18 c87a22 eda936 ffd25e fff0a8",
    "steel": "1d222e 3a4256 65718a 98a6bd cdd8e6 ffffff",
    "black": "0b0913 1e1a2e 342e4d 4e4670 7168a0 a59dce",
    "void": "10051f 220b42 3b1470 5c22a8 8a4dff b98cff e6d4ff",
    "ice": "123a63 1f6699 3c9acb 74c8ea b2e8fa e4fbff ffffff",
    "blood": "1c0308 3d0710 6e0c1c a5152b d92b3f ff6b6b ffc2b8",
    "holy": "8a6a3a c7a566 e8d6a4 f8efd2 fffbef ffffff",
    "jade": "06281c 0c4a30 15754a 28a566 55d38a a2f2bd e6ffec",
    "wood": "24130f 43241a 684029 8d5f3c b38658 d8b382",
    "leaf": "173a26 2b6338 4f9447 8cc65a c9ea86",
    "storm": "0d1540 1b2c7a 2c55bd 4590ee 82c8ff c8ecff ffffff",
    "violet": "1c0f45 38207f 5f3cc0 8d66ee bfa0ff ebdcff",
    "cosmos": "0e0730 25105c 4a1c94 7f35c9 bd56dc f58bdc ffd0ee",
    "magma": "160a0a 2c1212 471a16 6b241a 93331f",
    "copper": "3f1c12 743420 ad5a36 dc8a5c f6bd92",
    "string": "6d7486 a4acbd d8deea",
    "bone": "4a4238 857a66 b8ad93 ded6bf f6f1e2",
    "soul": "04222b 0a3f4a 126470 1f939a 3fd0cc 9ff5ec e4fffb",
    "dusk": "0d0a22 1b1542 30276e 4c3fa3 7c6bff b3a8ff e6e1ff",
    "autumn": "3a1008 6f2410 a8421a d96d22 f5a03a ffd06e fff0bf",
    "abyss": "061a33 0b3057 12508a 1a7fb0 3fc6cf 9ff0e4 effffb",
    "time": "062622 0c4a43 167a70 2fb6a8 78dccb c8f6ea f4fffb",
    "sky": "16304f 285b90 468fcc 7fc2f0 bfe6ff f2fbff ffffff",
    "cloud": "52687f 8299b3 b4c8dc dbe8f4 f7fcff ffffff",
    "flame": "4a0d08 8f1d0c d13d12 f5761c ffb23a ffe27a fffbd8",
    "moon": "1b1846 38347e 625fbd 9896e6 cbccff f3f2ff ffffff",
    # Lights: no outline.
    "*sun": "c8341a f0622a ff9530 ffc94a fff09a ffffff",
    "*void": "5c22a8 8a4dff b98cff e6d4ff ffffff",
    "*ice": "3c9acb 74c8ea b2e8fa ffffff",
    "*blood": "8c1022 d92b3f ff5a5a ffb0a0",
    "*jade": "28a566 55d38a a2f2bd f0fff4",
    "*volt": "4590ee 82c8ff c8ecff ffffff",
    "*rune": "1f4fa8 3f86e6 82c0ff e0f3ff",
    "*star": "bd56dc f58bdc ffd0ee ffffff",
    "*rose": "c4356e f0628f ff97b3 ffd5df",
    "*water": "1c8fb5 35bfc6 76e3d4 f4fffb",
    "*soul": "1f939a 3fd0cc 9ff5ec effffd",
    "*dusk": "4c3fa3 7c6bff b3a8ff f3f0ff",
    "*autumn": "d96d22 f5a03a ffd06e fff6d8",
    "*dragon": "8a2be0 c04cff f09bff fff0ff",
    "*time": "2fb6a8 78dccb c8f6ea ffffff",
    "*sand": "eda936 ffd25e fff0a8 ffffff",
    "*sky": "4f9dff 8fcbff d0eeff ffffff",
    "*moon": "8580f0 b9b8ff e4e4ff ffffff",
    # The colors in the finished pictures, darkest first.
    "rose": "4d0f33 8a1c4e c4356e f0628f ff97b3 ffd5df fff4f6",
    "water": "0a1f4d 0f3a78 14609a 1c8fb5 35bfc6 76e3d4 b8f7e4 f4fffb",
}.items()}


def rod(v, width):
    return .52 - .42 * v / width


def ball(u, v, cu, cv, radius):
    """Shade of a lit sphere, or None outside of it."""
    a, b = (u - cu) / radius, (v - cv) / radius
    if a * a + b * b > 1:
        return None
    return .99 if hypot(a - .2, b + .45) < .28 else .5 - .42 * b + .16 * a


def noise(i):
    x = sin(i * 127.1 + 11.7) * 43758.5453
    return x - math.floor(x)


def segment(u, v, a, b):
    """Distance to the line from a to b, and how far along it, 0 to 1."""
    du, dv = b[0] - a[0], b[1] - a[1]
    t = max(0, min(1, ((u - a[0]) * du + (v - a[1]) * dv) / (du * du + dv * dv)))
    return hypot(u - a[0] - t * du, v - a[1] - t * dv), t


def path(u, v, points):
    best, total = 99, 0
    for i in range(len(points) - 1):
        d, t = segment(u, v, points[i], points[i + 1])
        if d < best:
            best, total = d, (i + t) / (len(points) - 1)
    return best, total


class Curve:
    """A smooth line. Says how far a place is from it, and how far along the line that is, from 0 to 1."""

    def __init__(self, *points, steps=56):
        self.line, self.known = [], {}
        for i in range(steps + 1):
            t, row = i / steps, list(points)
            while len(row) > 1:
                row = [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t) for a, b in zip(row, row[1:])]
            self.line.append(row[0])

    def __call__(self, u, v):
        """Positive on the right of the line for somebody who looks at the picture and follows it."""
        if (u, v) not in self.known:
            best = (99, 0)
            for i in range(len(self.line) - 1):
                a, b = self.line[i], self.line[i + 1]
                d, t = segment(u, v, a, b)
                if d < abs(best[0]):
                    side = (b[0] - a[0]) * (v - a[1]) - (b[1] - a[1]) * (u - a[0])
                    best = (d if side >= 0 else -d, (i + t) / (len(self.line) - 1))
            self.known[u, v] = best
        return self.known[u, v]


def render(shape, phase=0.0, sparks=()):
    pixels = {}
    for y in range(SIZE):
        for x in range(SIZE):
            up = SIZE - 1 - y
            found = shape((x + up) / 2, (x - up) / 2, phase)
            if found:
                pixels[x, y] = found
    image = Image.new("RGBA", (SIZE, SIZE))
    for (x, y), (material, shade) in pixels.items():
        ramp = RAMPS[material]
        index = max(0, min(len(ramp) - 1, int(shade * len(ramp))))
        if material[0] != "*":
            if (x + 1, y) not in pixels or (x, y + 1) not in pixels:
                index = 0
            elif (x - 1, y) not in pixels or (x, y - 1) not in pixels:
                index = min(index, 1)
        image.putpixel((x, y), ramp[index] + (255,))
    put_sparks(image, sparks)
    return image


def put_sparks(image, sparks):
    for u, v, material, shade in sparks:
        x, y = round(u + v), round(SIZE - 1 - (u - v))
        if 0 <= x < SIZE and 0 <= y < SIZE and not image.getpixel((x, y))[3]:
            ramp = RAMPS[material]
            image.putpixel((x, y), ramp[max(0, min(len(ramp) - 1, int(shade * len(ramp))))] + (255,))


def drift(phase, material, count, low, high, spread, rise=9):
    """Sparks that leave the blade and fade."""
    out = []
    for i in range(count):
        q = (phase + noise(i)) % 1
        side = 1 if i % 2 else -1
        u = low + (high - low) * noise(i + 50)
        if q < .85:
            out.append((u + rise * .5 * q, side * (spread + rise * q * .6), material, 1 - q))
    return out


def wave(distance, length):
    """1 where a light that runs along the weapon is, 0 at length and beyond. distance wraps around at 1."""
    distance = abs((distance + .5) % 1 - .5)
    return max(0, 1 - distance / length)


def recolor(name, material, shift, sparks):
    """Animates a finished picture: shift(u, v, p) makes its pixels of one material lighter or darker."""
    base = Image.open(BASE / f"{name}.png").convert("RGBA")
    ramp = RAMPS[material]
    frames = []
    for i in range(FRAMES):
        frame, p = base.copy(), i / FRAMES
        for y in range(SIZE):
            for x in range(SIZE):
                color = base.getpixel((x, y))
                if color[3] and color[:3] in ramp[1:]:
                    up = SIZE - 1 - y
                    index = ramp.index(color[:3]) + round(shift((x + up) / 2, (x - up) / 2, p))
                    frame.putpixel((x, y), ramp[max(1, min(len(ramp) - 1, index))] + (255,))
        put_sparks(frame, sparks(p))
        frames.append(frame)
    return frames


def grip(u, v, low, high, wrap, metal, width=1.9):
    if low <= u < high and abs(v) <= width:
        k = (u + v * .75) % 2.5
        return (metal, .72 - .14 * v) if k < .55 else (wrap, rod(v, width) + (.12 if k > 1.7 else 0))
    return None


# ------------------------------------------------------------------ swords

def void_reaver(u, v, p):
    pulse = .5 + .5 * sin(2 * pi * p)
    s = ball(u, v, 4.4, 0, 2.9)
    if s is not None: return "void", s
    s = ball(u, v, 19.4, 0, 2.6)
    if s is not None: return "*void", s * .7 + .3 * pulse
    if hypot(u - 19.4, v) <= 3.7: return "black", .75 - .1 * v
    found = grip(u, v, 7, 16.4, "black", "void")
    if found: return found
    a = abs(v)
    if a <= 10.5 and abs(u - 19.4 + (a - 5) * .55 * (a > 5)) <= 2.3 - .15 * a: return "black", .62 + .16 * (u - 19.4) - .02 * v
    if a > 8 and hypot(u - 15.8, a - 10) < 1.7: return "void", .6
    # Fragments that broke off float beside the blade.
    for i, (cu, cv, r) in enumerate(((33, -10.2, 2.1), (43.5, 10, 2.3), (51.5, -9.4, 1.8), (29, 9.6, 1.6), (57, 7.2, 1.4))):
        cv += round(2 * sin(2 * pi * p + i * 1.7)) / 2
        d = abs(u - cu) + abs(v - cv) * 1.25
        if d <= r * 1.5: return "void", .75 - .16 * (v - cv)
    if 22 <= u <= 62.3:
        t = (u - 22) / 40.3
        w = 6.1 + .7 * sin(t * 7) if t < .74 else 6.3 * (1 - (t - .74) / .26) ** .8 + .2
        for nu, side in ((32, -1), (43.5, 1), (51.5, -1)):          # bites where the fragments were
            w -= max(0, 2.6 - abs(u - nu)) * .85 if v * side > 0 else 0
        if a <= w:
            crack = 1.9 * sin(u * .55) + 1.1 * sin(u * 1.37 + 1)
            if abs(v - crack * .8) < .72 and t < .93: return "*void", .35 + .6 * (.5 + .5 * sin(2 * pi * p - u * .25))
            for k in range(5):
                bu = 27 + k * 6.4
                sd = -1 if k % 2 else 1
                if 0 < (v - crack * .8) * sd < 4.2 and abs(u - bu - abs(v) * .8) < .55: return "*void", .2 + .4 * pulse
            rim = w - a
            if rim < 1.2: return "black", .95 if v < 0 else .5
            return "black", .45 if v < 0 else .28
    return None


def glacial_edge(u, v, p):
    s = ball(u, v, 4.6, 0, 2.7)
    if s is not None: return "ice", s
    found = grip(u, v, 7, 16.5, "steel", "ice", 1.7)
    if found: return found
    a = abs(v)
    # Guard: a crown of ice shards.
    for lean, length, width in ((.95, 11, 1.9), (1.45, 9.5, 1.7), (.45, 8.5, 1.6)):
        along = (u - 18.5) * cos(lean) + a * sin(lean)
        off = -(u - 18.5) * sin(lean) + a * cos(lean)
        if 0 <= along <= length and abs(off) <= width * (1 - along / length) + .3:
            return "ice", (.85 if off * (1 if v > 0 else -1) < 0 else .45) + .1 * along / length
    if 17 <= u <= 62.6:
        t = (u - 17) / 45.6
        w = 2.9 + 2.6 * sin(min(1, t * 1.5) * pi * .62) if t < .62 else 5.2 * (1 - (t - .62) / .38) + .15
        if a <= w:
            gleam = max(0, 1 - abs(u + v * .7 - (12 + 64 * p)) / 2.4)
            ridge = .9 * sin(u * .23)
            facet = (u + (v - ridge) * (1.6 if v > ridge else -1.6)) % 9
            if abs(v - ridge) < .5: return "ice", .99
            s = (.82 if v < ridge else .50) + (.13 if facet < 3 else -.10 if facet > 7.6 else 0)
            if w - a < 1.1: s = .98 if v < 0 else .34
            return "ice", min(.99, s + .4 * gleam)
    # Splinters along the blade.
    for i, (cu, side, length) in enumerate(((27, -1, 5.5), (34, 1, 6), (41, -1, 5))):
        q = v * side - 3.5
        if 0 <= q <= length and abs(u - cu - q * 1.1) <= 1.5 * (1 - q / length) + .2: return "ice", .9 if side < 0 else .6
    return None


def blood_oath(u, v, p):
    beat = max(0, sin(2 * pi * p)) ** 2
    s = ball(u, v, 4.4, 0, 2.6)
    if s is not None: return "blood", s
    found = grip(u, v, 6.8, 16.5, "black", "blood", 1.8)
    if found: return found
    s = ball(u, v, 20, 0, 2.7)
    if s is not None: return "*blood", s * .6 + .4 * beat
    if hypot(u - 20, v) <= 3.8: return "black", .8 - .1 * v
    a = abs(v)
    cu = 19 + .16 * max(0, a - 3) ** 2                                 # horned guard
    if a <= 9.6 and abs(u - cu) <= 2.1 - .17 * a: return "black", .55 + .2 * (u - cu) - .02 * v
    if 22 <= u <= 62.4:
        t = (u - 22) / 40.4
        c = -1.6 * sin(t * pi)
        w = 4.4 * (1 - t ** 3.2) + .3
        r = v - c
        tooth = 2.7 * (((u - 23) / 5.4) % 1) * (1 - t * .6) if r > 0 else 1.0 * (((u - 23) / 8) % 1)
        if -w - tooth * (r < 0) <= r <= w + tooth * (r > 0):
            vein = .5 * sin(u * .5)
            if abs(r - vein) < .85 - .5 * t and t < .92:
                return "*blood", .3 + .65 * max(beat * .6, max(0, 1 - abs(u - (20 + 50 * p)) / 6))
            if abs(r - vein) < 1.7 - .6 * t: return "blood", .22
            edge = w + (tooth if r > 0 else 0) - abs(r)
            if edge < 1.2: return "blood", .80 if r < 0 else .62
            return ("black", .55) if r < 0 else ("black", .3)
    return None


def feathered_wing(u, v, a, base_u):
    for i in range(5):
        lean = .62 + i * .24
        length = 15 - i * 1.7
        along = (u - base_u) * cos(lean) + (a - 1.5) * sin(lean)
        off = -(u - base_u) * sin(lean) + (a - 1.5) * cos(lean)
        w = 1.45 * min(1, (length - along) / 2.5) if along <= length else -1
        if along >= 0 and abs(off) <= w:
            return "holy", (.92 if off < .3 else .55) - (.12 if v > 0 else 0) - (.2 if along < 3 else 0)
    return None


def seraphim(u, v, p):
    glow = .5 + .5 * sin(2 * pi * p)
    s = ball(u, v, 4.6, 0, 2.6)
    if s is not None: return "gold", s
    found = grip(u, v, 7, 17, "holy", "gold", 1.7)
    if found: return found
    s = ball(u, v, 20.6, 0, 2.2)
    if s is not None: return "*sun", .55 + .44 * max(s, glow)
    if hypot(u - 20.6, v) <= 3.5: return "gold", .72 - .1 * v
    a = abs(v)
    if 23 <= u <= 62.6:
        t = (u - 23) / 39.6
        w = 3.7 - .9 * sin(t * pi) + (.9 if t > .55 else 0) * sin((t - .55) / .45 * pi) if t < .8 else 3.4 * (1 - (t - .8) / .2) + .15
        if a <= w:
            gleam = max(0, 1 - abs(u - (18 + 56 * p)) / 4)
            if a < .7 and t < .86: return "*sun", .62 + .37 * max(gleam, .3 * glow)
            if a < 1.5 and t < .82: return "gold", .7 if v < 0 else .5
            return "holy", (.97 if v < 0 else .62) if w - a > 1 else (.9 if v < 0 else .4)
    if u > 17: return feathered_wing(u, v, a, 18.5)
    return None


def thornfang_shift(u, v, p):
    if u < 9: return .5 + .9 * sin(2 * pi * p - hypot(u - 5.5, v) * 1.2)       # the rose opens and closes
    return 2.3 * wave(u / 48 - p, .16) - .35                                  # sap rises through the thorns


def tidecaller_shift(u, v, p):
    current = sin(u * .42 + v * .5 - 4 * pi * p) + .5 * sin(u * .9 - v * .7 - 2 * pi * p)
    return .95 * current + 1.6 * wave(u / 60 - p, .08)


def verdant_fang(u, v, p):
    P = 2 * pi * p
    s = ball(u, v, 4.8, 0, 2.8)
    if s is not None: return "jade", s
    if 7 <= u < 19:
        c = .9 * sin(u * .7)
        if abs(v - c) <= 1.8: return ("jade", .5) if (u - v) % 4.2 < .8 else ("wood", rod(v - c, 1.8))
    a = abs(v)
    cu = 20 + .05 * a * a * (1 if v < 0 else -.6)                      # roots as a guard
    if a <= 10 and abs(u - cu) <= 1.9 - .13 * a: return "wood", .55 + .2 * (u - cu)
    for cu, cv, lean, length in ((23, -7.5, -1.0, 6), (18, 8, 1.2, 6), (24, 5.5, .8, 5)):
        lean += .16 * sin(P + cv)
        x = (u - cu) * cos(lean) + (v - cv) * sin(lean)
        y = -(u - cu) * sin(lean) + (v - cv) * cos(lean)
        if 0 <= x <= length and abs(y) <= 1.7 * sin(pi * (x / length) ** .8): return "leaf", .93 if abs(y) < .35 else .65 if y < 0 else .4
    if 20 <= u <= 62.4:
        t = (u - 20) / 42.4
        c = -5.2 * sin(t * pi) * .8 + 1.2 * t
        w = (4.6 + .8 * sin(t * 5)) * (1 - t ** 3) + .3
        r = v - c
        for phase in (0, pi):                                          # two roots climbing the lower half
            y = 3.6 * sin(u * .34 + phase)
            if t < .55 and cos(u * .34 + phase) > -.3 and abs(r - y) < 1.05: return "wood", .7 - .3 * (r - y)
        if abs(r) <= w:
            facet = (u * .8 + r * 2.1) % 8
            s = .78 if r < -.6 else .46
            pulse = wave(t * .9 - p, .15)
            if abs(r + .3) < .5 + .8 * pulse and t < .93: return "*jade", .45 + .54 * pulse
            s += .3 * wave(t * .9 - p, .1)
            if w - abs(r) < 1.1: return "jade", .93 if r < 0 else .3
            return "jade", s + (.14 if facet < 2 else -.12 if facet > 6.6 else 0)
    return None


ZIGZAG = [(22, 0), (30, -3.4), (32.5, 2.6), (42, -2.6), (44, 3.0), (53, -1.6), (54.5, 1.6), (62.5, 0)]


def stormcaller(u, v, p):
    flash = 1 if (p * FRAMES) % 8 < 2 else .35
    s = ball(u, v, 4.4, 0, 2.6)
    if s is not None: return "violet", s
    found = grip(u, v, 6.8, 16.6, "storm", "violet", 1.8)
    if found: return found
    s = ball(u, v, 19.8, 0, 2.3)
    if s is not None: return "*volt", s * .6 + .4 * flash
    if hypot(u - 19.8, v) <= 3.5: return "violet", .8 - .1 * v
    a = abs(v)
    for points in ([(19.5, 2), (23, 6), (20, 7.5), (26, 12)],):         # guard: two small bolts
        d, t = path(u, a, points)
        if d <= 1.55 * (1 - t * .75) + .2: return "violet", .75 if v < 0 else .5
    d, t = path(u, v, ZIGZAG)
    if u >= 21:
        w = 4.1 * (1 - t) ** .6 + .45
        if d <= w:
            travelling = max(0, 1 - abs(t - (p * 3) % 1) / .14)
            if d < .95 * (1 - t * .4): return "*volt", .55 + .44 * max(travelling, flash * .5)
            if d < 1.9 * (1 - t * .5): return "storm", .72
            return ("storm", .56) if v < 0 else ("violet", .38)
    return None


def abyssal_verdict(u, v, p):
    s = ball(u, v, 4.4, 0, 2.9)
    if s is not None: return "steel", s
    found = grip(u, v, 7, 17, "black", "steel", 1.9)
    if found: return found
    a = abs(v)
    if 17 <= u <= 21.4 and a <= 9.4 - .0 * u:
        if hypot(u - 19.2, v) < 1.6: return "*rune", .5 + .45 * sin(2 * pi * p)
        if a > 6.6 and 18.4 < u < 20: return "black", .3
        return "steel", .35 + .14 * (u - 17) - .012 * v
    if 21 <= u <= 60.8:
        t = (u - 21) / 39.8
        w = 6.0 + .8 * t
        if 21 <= u < 24.5: w = 4.2 + (u - 21) * .5
        if -w <= v <= w and u <= 56.5 - v * .62:                        # slanted, axe-like end
            end = 56.5 - v * .62 - u
            if a < 2.7 and 25 < u < 52:                                  # runes in a dark channel
                m = (u - 26) % 6.2
                glyph = int((u - 26) // 6.2)
                lit = .5 + .5 * sin(2 * pi * p - glyph * 1.1)
                on = {0: abs(v) < .45 or abs(m - 1.2) < .5, 1: abs(abs(v) - m * .45) < .55,
                      2: hypot(m - 2.2, v) > 1.2 and hypot(m - 2.2, v) < 2.2,
                      3: abs(v - (m - 2.2) * .8) < .55 or abs(m - 3.6) < .45, 4: abs(m - 2) < .5 or abs(v + 1) < .45}
                if m < 4.4 and a < 2.2 and on.get(glyph, False): return "*rune", .15 + .8 * lit
                return "black", .25
            if a < 3.5 and 24 < u < 53: return "steel", .3 if v < 0 else .15
            if w - a < 1.3 or end < 1.8: return "steel", .93 if v < 0 or end < 1.8 else .62
            return "black", .72 if v < 0 else .48
    return None


def astral_devourer(u, v, p):
    P = 2 * pi * p
    s = ball(u, v, 4.4, 0, 2.6)
    if s is not None: return "cosmos", s
    found = grip(u, v, 6.8, 15.5, "violet", "gold", 1.8)
    if found: return found
    d, ang = hypot(u - 21, v), math.atan2(v, u - 21)
    if d <= 1.7: return "black", .1
    if d <= 7.2 and not (u > 24 and abs(v) < 4):                       # a turning galaxy as the guard
        arm = cos(2 * ang - d * .95 + P)
        if d < 2.7: return "*star", .95
        if arm > .25 - (.25 if d < 4 else 0): return "*star", .75 - .09 * d + .25 * arm
        if d <= 6.3: return "cosmos", .28
        return None
    if 23 <= u <= 62.5:
        t = (u - 23) / 39.5
        c = -5.6 * sin(t * pi) * .75 + 2.2 * t
        w = 4.9 * (1 - t ** 2.6) + .3
        r = v - c
        if abs(r) <= w:
            for i in range(16):                                        # twinkling stars
                su, sr = 26 + 33 * noise(i), (noise(i + 30) * 2 - 1) * 2.6
                if abs(u - su) < .5 and abs(r - sr) < .5: return "*star", .4 + .59 * (.5 + .5 * sin(P + i * 2.4))
            if w - abs(r) < 1.1: return "cosmos", .97 if r < 0 else .62
            band = sin(u * .32 + r * .8 - P) + .6 * sin(u * .7 - r * .9 + P)
            return "cosmos", .34 + .17 * band
    return None


def gear(u, v, cu, cv, radius, teeth, turn, tooth=1.5):
    """How far a place is inside of a gear, negative outside of it."""
    d = hypot(u - cu, v - cv)
    return radius + (tooth if cos(teeth * (math.atan2(v - cv, u - cu) - turn)) > -.1 else 0) - d


def paradox(u, v, p):
    P = 2 * pi * p
    s = ball(u, v, 4.4, 0, 2.7)
    if s is not None: return "gold", s
    d = hypot(u - 20.5, v)
    if d <= 6.1:                                                      # a clock as the guard
        for turn, length, width in ((P, 4.9, .62), (-2.2, 3.4, .75)):
            along = (u - 20.5) * cos(turn) + v * sin(turn)
            if -.8 <= along <= length and abs((u - 20.5) * -sin(turn) + v * cos(turn)) <= width: return "black", .2
        if d < 1.2: return "gold", .5
        hour = (math.atan2(v, u - 20.5) / (pi / 6)) % 1
        if d > 4.6 and min(hour, 1 - hour) < .2: return "gold", .35
        return "holy", .9 - .035 * v - (.25 if d > 5.4 else 0)
    if gear(u, v, 20.5, 0, 7.8, 12, P / 12) >= 0: return "gold", .66 - .035 * v + (.14 if d < 7 else 0)
    found = grip(u, v, 7, 13.5, "time", "gold", 1.8)
    if found: return found
    for cu, cv, radius, teeth in ((27.2, 9.2, 3.1, 6), (15.6, -10.6, 2.7, 6)):
        inside = gear(u, v, cu, cv, radius, teeth, .3 - P / teeth, 1.2)
        if inside >= 0: return ("gold", .8) if hypot(u - cu, v - cv) < 1.1 else ("time", .6 - .06 * (v - cv))
    if 27 <= u <= 62.6:
        cut = u - v * .55                                             # slices that jump out of their time
        k = max(0, min(5, int((cut - 33) // 6.2) + 1)) if cut >= 33 else 0
        jump = 2.6 * wave(p - k * .13, .16) * (1 if k % 2 else -1) if 0 < k < 5 else 0
        gap = (cut - 33) % 6.2 if cut >= 33 else 3
        t = (u - 27) / 35.6
        w = (4.6 + .9 * sin(t * pi)) * min(1, (1 - t) / .3) ** .75 + .15
        r = v - jump
        a = abs(r)
        if a <= w:
            if gap < .75 and k and t < .9: return "*time", .5 + .49 * wave(p - k * .13, .3)
            if a < 1.5 and t < .84:                                   # sand that runs up in a glass
                grain = noise(int(u * 1.0 - 24 * p * 2) + 31 * round(r))
                return ("*sand", .3 + .69 * grain) if a < 1 else ("gold", .3)
            if w - a < 1.25: return "gold", .9 if r < 0 else .55
            return "time", (.78 if r < 0 else .48) + .22 * wave(t - p, .16)
        if k and jump and a <= w + 1.4 and wave(p - k * .13, .1) > .2: return "*time", .15
    return None


def twin_star(u, v, cu, cv, size):
    """A star with four points. Returns how far inside, or None."""
    a, b = abs(u - cu), abs(v - cv)
    reach = sqrt_sum(a, b) / sqrt_sum(size, 0)
    return 1 - reach if reach <= 1 else None


def sqrt_sum(a, b):
    return math.sqrt(a) + math.sqrt(b)


def gemini_blade(u, v, p, body, metal, light, ice):
    """One of the two blades. Both have the same shape, but one burns on its back and the other one has crystals."""
    P = 2 * pi * p
    s = ball(u, v, 4.2, 0, 2.5)
    if s is not None: return light, s
    star = twin_star(u, v, 20.5, 0, 6.2 + .7 * sin(P))                 # the same star in both guards
    if star is not None: return light, .35 + .9 * star
    found = grip(u, v, 6.5, 16.5, "black", metal, 1.8)
    if found: return found
    for side, reach in ((1, 9), (-1, 7)):                             # wings of the guard, bent towards the tip
        q = v * side
        if 1 <= q <= reach:
            middle = 18.8 + .055 * q * q
            thick = 2.3 * (1 - (q / reach) ** 2.2) + 1.1
            if abs(u - middle) <= thick: return metal, .8 - .2 * (u - middle) / thick - (.12 if side > 0 else 0)
    if not 21 <= u <= 62.6: return None
    t = (u - 21) / 41.6
    r = v + 2.6 * sin(t * pi) - 1.1 * t                                # a slight curve
    edge, back = (4.1 + .8 * sin(t * pi)) * (1 - t ** 3.2) + .2, 2.7 * (1 - t ** 2.4) + .2
    if -back <= r <= edge:
        if edge - r < 1.15: return light, .99 - .3 * wave(t - p, .2)
        if edge - r < 2.3 and t < .93: return light, .3 + .5 * wave(t - p, .25)
        if r < -back + .95: return metal, .9
        groove = abs(r + .2)
        if groove < .62 and .1 < t < .82: return light, .45 + .54 * wave(t * 1.5 - p * 2, .3)
        if groove < 1.15 and .08 < t < .85: return body, .12
        return body, .62 - .07 * r + .25 * wave(t - p, .14)
    q = -back - r
    if q <= 0: return None
    if ice:                                                            # crystals that stand on the back
        for t0, size in ((.1, 4.6), (.24, 3.6), (.38, 4.4), (.54, 3.2), (.69, 2.6)):
            a = (t - t0) * 41.6 - q * .75
            if q <= size and -.3 - 1.3 * (1 - q / size) <= a <= .3 + 1.3 * (1 - q / size):
                return light, .35 + .5 * q / size + .3 * wave(t0 - p, .18)
        return None
    for i in range(6):                                                 # flames that run to the tip
        t0 = .06 + .14 * i
        size = (4.9 - .45 * i) * (.72 + .28 * sin(P * 2 + i * 2.1))
        a = (t - t0) * 41.6 - q * (.95 + .25 * sin(P + i * 1.7))
        if q <= size and abs(a) <= 1.9 * (1 - q / size) ** .8 + .15: return light, .95 - .75 * q / size
    return None


def gemini(u, v, p):
    return gemini_blade(u, v, p, "black", "gold", "*sun", False)


def gemini_left(u, v, p):
    return gemini_blade(u, v, p, "storm", "steel", "*ice", True)


# ------------------------------------------------------------------ bows

PULLS = {"": (0, 1.5, None), "_pulling_0": (1.5, 6, 0), "_pulling_1": (3, 11, 1), "_pulling_2": (4.5, 16, 2)}


def bow(limb, arrow, string="string"):
    """limb(u, r, s, p) draws around the middle line of the wood; s runs from -1 to 1 between the ends."""
    def shape(pull):
        bend, nock, stage = PULLS[pull]

        def draw(u, v, p):
            reach = 29 - bend * .7
            s = (u - 32) / reach
            line = 1 + bend - (12.5 + bend) * (1 - min(1, abs(s)) ** 2.1)
            if abs(s) <= 1.06:
                found = limb(u, v - line, s, p)
                if found: return found
            if stage is not None:
                tip = nock - 37
                if tip <= v <= nock + .5:
                    side, along = abs(u - 32), v - tip
                    if along < 6 and side <= along * .42 + .3: return arrow, .95 - .06 * along
                    if along >= 6 and side <= .6: return "wood", .7
                    if nock - 6 < v < nock - .5 and side <= 1.9: return arrow, .5
            for end in (-1, 1):
                d, _ = segment(u, v, (32 + end * reach, 1 + bend), (32, nock))
                if d <= .48: return string, .75
            return None
        return draw
    return shape


def curve_slope(s):
    """Blades on the outside of a limb lean outwards."""
    return s * 2.4


def solstice_limb(u, r, s, p):
    a, P = abs(s), 2 * pi * p
    d = hypot(u - 32, r)
    if d <= 2.4: return "*sun", .75 + .24 * sin(P)
    if d <= 3.8: return "gold", .8 - .1 * r
    if r < 0 and d <= 10.5:                                            # half a sun at the grip
        ang = math.atan2(-r, u - 32)
        for i in range(1, 8):
            diff = abs(ang - i * pi / 8) * d
            length = 10 if i % 2 == 0 else 7.6
            if d <= length and diff <= 1.35 * (length - d) / (length - 3.8) + .3: return ("*sun", .6 - .05 * d + .2 * sin(P + i)) if i % 2 else ("gold", .8)
    w = 2.7 * (1 - a ** 3) + .7
    if abs(r) <= w:
        if abs(r) < .6 and a > .16: return "*sun", .45 + .4 * sin(u * .5 - P)
        return "gold", rod(r, w) + (.18 if abs(a - .5) < .03 or abs(a - .75) < .03 else 0)
    if .3 < a < .8 and -w - 3.4 * (1 - ((a * 5) % 1)) <= r < 0: return "gold", .85
    return None


def phantom_limb(u, r, s, p):
    a, P = abs(s), 2 * pi * p
    for gap in (.27, .52, .76):                                        # broken into floating pieces
        if abs(a - gap + r * .008 * (1 if s > 0 else -1)) < .035: return None
    piece = sum(a > gap for gap in (.27, .52, .76))
    r += round(2 * .7 * sin(P + piece * 1.6)) / 2 * (piece > 0)
    w = 3.1 * (1 - a ** 2.6) + .6
    if a < .1 and abs(r) < 1.4: return "*void", .6 + .35 * sin(P)
    if -w - (1.8 if piece else 0) * ((a * 6) % 1) <= r <= w:
        if abs(r + .2) < .6: return "*void", .3 + .5 * (.5 + .5 * sin(u * .6 - P))
        return ("void", .62) if r < 0 else ("black", .38)
    return None


def wildheart_limb(u, r, s, p):
    a, P = abs(s), 2 * pi * p
    pulse = wave(a * .9 - p, .16)                                      # life runs from the grip to the ends
    core = ball(u, r, 32, 0, 2.6 + .3 * sin(P))
    if core is not None: return "*jade", core * .65 + .2 + .15 * sin(P)
    r -= .8 * sin(u * .55)
    w = 2.5 * (1 - a ** 3) + .8
    for i, (place, side) in enumerate(((.22, -1), (.42, 1), (.6, -1), (.82, -1), (.34, -1))):
        x, y = (a - place) * 29, r * side
        x += .13 * y * sin(P + i * 1.9)
        if 0 <= y - 1 <= 6 and abs(x - (y - 1) * .55) <= 1.75 * sin(pi * min(1, (y - 1) / 6) ** .8): return "leaf", .9 if abs(x - (y - 1) * .55) < .4 else .6 if x < 0 else .45
    if abs(r) <= w:
        vine = 2.0 * sin(u * .75)
        if a > .13 and abs(r - vine) < .6 + .5 * pulse: return ("*jade", .3 + .69 * pulse) if pulse > .1 else ("leaf", .7)
        if a <= .13: return "leaf", .35 + (.35 if (u + r) % 2.4 < .9 else 0)
        return "wood", rod(r, w) + (.14 if sin(r * 4 + u * .4) > .6 else 0)
    for place in (.5, .72):
        if -w - 3.2 < r < 0 and abs((a - place) * 29) <= 1.2 * (1 - (-r - w) / 3.2): return "wood", .85
    return None


def winter_limb(u, r, s, p):
    a = abs(s)
    gleam = max(0, 1 - abs(s - (-1.3 + 2.6 * p)) / .09)
    if hypot(u - 32, r) < 2.0: return "*ice", .9
    w = 2.8 * (1 - a ** 2.4) + .5
    if abs(r) <= w:
        facet = (u + r * 1.6 * (1 if s > 0 else -1)) % 6
        return "ice", min(.99, (.82 if r < 0 else .5) + (.14 if facet < 2 else 0) + .4 * gleam)
    for place, length in ((.18, 7), (.36, 6.5), (.54, 5.5), (.72, 4.5), (.9, 3.5)):
        q = -r - w + .5
        if 0 <= q <= length and abs((a - place) * 29 - q * .75) <= 1.5 * (1 - q / length) + .25: return "ice", .92 if q > length * .4 else .7
    return None


def blood_limb(u, r, s, p):
    a = abs(s)
    beat = max(0, sin(4 * pi * p)) ** 2 * (1 if p < .5 else .55)       # two beats, the second one weaker
    heart = ball(u, r, 32, 0, 2.7 + .8 * beat)
    if heart is not None: return "*blood", heart * .65 + .35 * beat
    pulse = max(wave(a * .55 - p, .1), .6 * wave(a * .55 - p + .5, .1))
    w = 2.6 * (1 - a ** 3) + .7
    if abs(r) <= w:
        if abs(r) < .55 + .5 * pulse and a > .12: return "*blood", .3 + .69 * pulse
        return ("black", .7) if r < 0 else ("black", .4)
    for place, length in ((.2, 4.5), (.45, 5.5), (.68, 5), (.92, 6)):
        q = -r - w + .5
        if 0 <= q <= length and abs((a - place) * 29 - q * .5 - q * q * .05) <= 1.6 * (1 - q / length) + .25: return "blood", min(.99, .45 + .4 * q / length + .35 * pulse)
    return None


def tempest_limb(u, r, s, p):
    a = abs(s)
    flash = max(0, 1 - abs(a - (p * 3) % 1) / .15)
    if hypot(u - 32, r) < 2.1: return "*volt", .8
    if hypot(u - 32, r) < 3.6: return "violet", .75 - .1 * r
    zig = 2.4 * (abs(((a * 3.2) % 1) * 2 - 1) - .5) * (a > .12)
    w = 2.3 * (1 - a ** 3) + .7
    q = r - zig
    if abs(q) <= w:
        if abs(q) < .65: return "*volt", .4 + .55 * flash
        return ("storm", .66) if q < 0 else ("violet", .4)
    for place in (.3, .62, .9):
        q = -r - w
        if 0 <= q <= 5 and abs((a - place) * 29 - q * .8) <= 1.3 * (1 - q / 5) + .2: return "storm", .85
    return None


# ------------------------------------------------------------------ pickaxes

def pickaxe(head, wrap, metal, wood="wood"):
    def draw(u, v, p):
        found = head(u, v, p)
        if found: return found
        s = ball(u, v, 4, 0, 2.4)
        if s is not None: return metal, s
        found = grip(u, v, 6, 17, wrap, metal, 1.8)
        if found: return found
        if 17 <= u <= 47 and abs(v) <= 1.6:
            return (metal, .75 - .2 * v) if 17 <= u < 18.2 or 30 <= u < 31 else (wood, rod(v, 1.6) + (.1 if sin(u * 1.3 + v * 3) > .6 else 0))
        return None
    return draw


def arc(u, v, top=49, curve=.036, reach=21, thick=4.2):
    """Position inside a curved pickaxe head: distance to the middle line, half width and progress to the tip."""
    a = abs(v)
    if a > reach: return None
    t = a / reach
    w = thick * (1 - t ** 1.8) + .35
    off = u - (top - curve * a * a)
    return (off, w, t) if abs(off) <= w else None


def sunforged_head(u, v, p):
    P = 2 * pi * p
    d = hypot(u - 48, v)
    if d <= 2.6: return "*sun", .8 + .19 * sin(P)
    if d <= 4: return "gold", .8 - .1 * v
    found = arc(u, v)
    if found:
        off, w, t = found
        if abs(off) < .75 * (1 - t) + .25: return "*sun", .5 + .4 * sin(abs(v) * .6 - P)
        return "gold", (.9 if off > 0 else .5) - (.12 if v > 0 else 0)
    for i in range(-3, 4):                                             # flames on top
        cv = i * 4.6
        q = u - (49 - .036 * cv * cv) - 3 + abs(i) * .4
        length = (7.5 if i % 2 == 0 else 5) - abs(i) * .7 + .8 * sin(P + i * 2)
        if 0 <= q <= length and abs(v - cv - .5 * sin(q)) <= 1.6 * (1 - q / length) + .2: return "*sun", .75 - .55 * q / length
    return None


def voidbreaker_head(u, v, p):
    P = 2 * pi * p
    d = abs(u - 48) * .8 + abs(v)
    if d <= 4.4: return "*void", .85 - .16 * d + .2 * sin(P) + (.15 if v < 0 else 0)
    if d <= 6: return "black", .75 - .05 * v
    found = arc(u, v, thick=4.6)
    if found:
        off, w, t = found
        if .62 < t < .69: return None                                   # the tips float
        crack = 1.1 * sin(v * .9)
        if abs(off - crack) < .55 and t < .95: return "*void", .3 + .5 * (.5 + .5 * sin(abs(v) * .5 - P))
        return "black", .82 if off > w - 1.3 else .5 if off > 0 else .3
    return None


def frostbite_head(u, v, p):
    # A drill: a cone with a spiral on one side, a short spike on the other.
    if 0 <= v <= 21:
        c = 48 - .022 * v * v
        w = 6.2 * (1 - v / 21.5) + .3
        if abs(u - c) <= w:
            thread = (v + (u - c) * .55 - 4.2 * 3 * p) % 4.2             # the drill turns
            return "ice", (.92 if thread < 1.4 else .55 if thread < 3 else .28) + (.05 if u > c else -.08)
    if -15 <= v < 0:
        t = -v / 15
        w = 3.6 * (1 - t ** 1.5) + .3
        c = 48 - .03 * v * v
        if abs(u - c) <= w: return "ice", min(.99, (.88 if u > c else .52) + .4 * wave(t - 2 * p, .15))
    if -4 < v < 3 and 41.5 <= u <= 54.5:
        if hypot(u - 48, v + .5) < 1.8: return "*ice", .7 + .29 * sin(2 * pi * p)
        return "steel", .7 - .06 * v
    return None


def emerald_head(u, v, p):
    P = 2 * pi * p
    d = abs(u - 48) * .75 + abs(v)
    if d <= 4: return "*jade", .85 - .2 * d + (.2 if v < 0 else 0) + .25 * sin(P)
    if d <= 5.4: return "gold", .7
    for cu, cv, lean, length in ((43, -4, -2.2, 7), (43, 4, 2.2, 7), (53, -4, -.7, 6), (53, 4, .7, 6)):
        lean += .17 * sin(P + cu + cv)
        x = (u - cu) * cos(lean) + (v - cv) * sin(lean)
        y = -(u - cu) * sin(lean) + (v - cv) * cos(lean)
        if 0 <= x <= length and abs(y) <= 1.8 * sin(pi * (x / length) ** .8): return "leaf", .93 if abs(y) < .35 else .65 if y < 0 else .4
    found = arc(u, v, thick=4.4)
    if found:
        off, w, t = found
        facet = (abs(v) + off * 1.4) % 6
        gleam = wave(t * .8 - p, .14)
        if gleam > .55 and abs(off) < w * .45: return "*jade", gleam
        return "jade", min(.99, (.85 if off > 0 else .45) + (.12 if facet < 1.6 else -.1 if facet > 5 else 0) + .3 * gleam)
    return None


def infernal_head(u, v, p):
    P = 2 * pi * p
    found = arc(u, v, thick=5.6, curve=.034, reach=20)
    if found:
        off, w, t = found
        crack = 1.8 * sin(abs(v) * .7 + 1) * (1 - t * .5)
        flow = .5 + .5 * sin(abs(v) * .55 - P)                          # lava flows to the tips
        if abs(off - crack) < .8 + .35 * flow: return "*sun", .72 * flow + .27 * (1 - t)
        if abs((abs(v) + off * .8) % 7 - 3) < .5 and abs(off) < w - .8: return "*sun", .05 + .4 * flow
        return "magma", .9 if off > w - 1.4 else .55 if off > 0 else .35
    for cv in (-13, -7, 0, 7, 13):
        q = u - (49 - .034 * cv * cv) - 4.6 + abs(cv) * .12
        if 0 <= q <= 4.4 and abs(v - cv) <= 1.8 * (1 - q / 4.4) + .2:
            heat = .5 + .5 * sin(P - abs(cv) * .4)
            return ("*sun", .15 + .35 * heat) if q > 4.4 - 3 * heat else ("magma", .8)
    return None


def titan_head(u, v, p):
    a = abs(v)
    c = 46.5 - .02 * v * v
    if a <= 16:
        w = 6.0 if a < 13.5 else 6.0 - (a - 13.5) * 1.6                     # a massive, blunt head
        if abs(u - c) <= w:
            off = u - c
            m = (a - 3.4) % 5.4
            glyph = int((a - 3.4) // 5.4)
            if a > 3.4 and abs(off) < 2.7 and m < 3.6:
                on = {0: abs(m - 1.6) < .5 or abs(off - .8) < .5, 1: abs(abs(off) - m * .6) < .6}.get(glyph, False)
                if on: return "*rune", .2 + .75 * (.5 + .5 * sin(2 * pi * p - glyph * 1.6))
            if hypot(off, v) < 1.9: return "*rune", .8
            if 2.4 < a < 3.3: return "steel", .2
            return "steel", .95 if off > w - 1.3 else .7 if off > 0 else .45 if off > 1.2 - w else .25
    return None


# ------------------------------------------------------------------ scythes

def shaft(u, v, low, high, wood, wrap, metal, width=1.6, grips=((8, 17), (30, 38)), bend=0):
    """A long handle with a knob, two places to hold it and rings beside them."""
    s = ball(u, v, low, 0, 2.3)
    if s is not None: return metal, s
    v -= bend * sin(u * .21)
    if low <= u <= high and abs(v) <= width:
        for a, b in grips:
            if a <= u < b: return grip(u, v, a, b, wrap, metal, width)
            if a - 1.6 <= u < a or b <= u < b + 1.6: return metal, .8 - .2 * v
        return wood, rod(v, width) + (.12 if sin(u * 1.1 + v * 2.6) > .65 else 0)
    return None


REAPER = Curve((53, 0), (51, -12), (39, -21), (24.5, -22))


def soulreaper(u, v, p):
    P = 2 * pi * p
    d = hypot(u - 54, v + .5)                                          # a skull holds the blade
    if d <= 5 and u > 49:
        a = abs(v + .5)
        eye = hypot(u - 54, a - 2)
        if eye < .8: return "*soul", .6 + .39 * sin(P)
        if eye < 1.75 or hypot(u - 51.8, a) < .6 or u < 51.2 and a % 1.7 < .6: return "black", 0
        return "bone", .98 - .07 * d - .06 * v
    r, t = REAPER(u, v)
    inner, back = 6.4 * (1 - t ** 1.8) + .3, 1.7 * (1 - t) + .4
    if -inner <= r <= back:
        edge = inner + r
        if edge < 1.0: return "*soul", .99
        if r > back - 1.0: return "black", .7
        if abs(r + inner * .4 + .8 * sin(t * 19)) < .5 + .5 * wave(t - p, .2) and t < .9:
            return "*soul", .35 + .6 * wave(t - p, .25)
        return "soul", .2 + .5 * (1 - edge / (inner + back)) + .25 * wave(t - p, .2)
    flame = 1.2 + 3.6 * (1 - t) * max(0, sin(t * 24 + P)) * (.6 + .4 * sin(t * 9 - P))
    if 0 < r - back <= flame and .03 < t < .93: return "*soul", .85 - .75 * (r - back) / flame
    return shaft(u, v, 4.2, 52, "black", "soul", "bone")


CRESCENT = Curve((52, 0), (55, -13), (38, -25), (21, -19))


def crimson_moon(u, v, p):
    P = 2 * pi * p
    beat = max(0, sin(P)) ** 2
    s = ball(u, v, 53, 0, 3.0)
    if s is not None: return "*blood", s * .6 + .4 * beat
    if hypot(u - 53, v) <= 4.4: return "gold", .8 - .1 * v
    if 55 < u <= 60.5 and abs(v) <= 1.7 * (1 - (u - 55) / 5.5) + .2: return "gold", .85 if v < 0 else .5
    r, t = CRESCENT(u, v)
    inner, back = 7.6 * sin(pi * min(1, t * .8 + .2)) ** .8 + .2, 1.2 * (1 - t) + .3
    if -inner <= r <= back:                                            # the moon with its seas
        edge = inner + r
        if edge < 1.1: return "*blood", .75 + .24 * beat
        if r > back - .9: return "gold", .75
        for ct, cr, size in ((.2, -3, 1.5), (.38, -4.6, 1.9), (.55, -2.6, 1.3), (.7, -3.8, 1.2)):
            if hypot((t - ct) * 42, r - cr) < size: return "blood", .22
        return "blood", .42 + .4 * (1 - edge / (inner + back)) + .22 * wave(t - p, .18)
    for i, t0 in enumerate((.35, .55, .72)):                           # drops fall off the edge
        q = (p * 1.0 + i * .37) % 1
        cu, cv = CRESCENT.line[int(t0 * 56)]
        x, up = cu + cv - 1 + 3 * t0, cu - cv - 9 - 11 * q
        if hypot(u + v - x, (u - v - up) * .7) < 1.2 * (1 - q * .5): return "*blood", .7 - .5 * q
    return shaft(u, v, 4.2, 52, "black", "blood", "gold")


NIGHT = Curve((52.5, 0), (50, -11.5), (39.5, -19), (25, -21.5))


def duskbringer(u, v, p):
    P = 2 * pi * p
    lid = 1 if .42 < p < .5 else 0                                     # the eye blinks
    d = hypot(u - 53, v)
    if d <= 4.6:
        if d > 3.5: return "steel", .7 - .08 * v
        if lid: return "dusk", .3 if abs(u - 53) > .6 else .1
        look = 1.0 * sin(P)
        if abs(v - look) < .6 and abs(u - 53) < 2.4: return "black", 0
        return "*dusk", .95 - .2 * hypot(u - 53, v - look)
    r, t = NIGHT(u, v)
    scallop = abs(sin(t * pi * 3.5))                                   # like the wing of a bat
    inner, back = (3.4 + 4.6 * scallop) * (1 - t ** 2.2) + .3, 1.4 * (1 - t) + .5
    if t > .8: inner = min(inner, 5 * (1 - t) * 5 + .3)
    if -inner <= r <= back:
        edge = inner + r
        for i in range(9):                                             # stars
            if hypot((t - .06 - .09 * i) * 40, r + 1.2 + 3 * noise(i + 9)) < .55: return "*dusk", .4 + .59 * (.5 + .5 * sin(P + i * 2.1))
        if edge < 1.0: return "*dusk", .5 + .45 * wave(t - p, .3)
        if r > back - 1.0: return "steel", .55
        rib = abs((t * 3.5) % 1 - .5) < .05
        return "dusk", .55 if rib else .12 + .22 * (1 - edge / (inner + back))
    for t0, size in ((.12, 3.6), (.32, 3.1), (.52, 2.6)):              # thorns on the back
        q = r - back
        if 0 <= q <= size and abs((t - t0) * 40 - q * .8) <= 1.5 * (1 - q / size) + .2: return "dusk", .7
    return shaft(u, v, 4.2, 52, "dusk", "black", "steel")


LEAFBLADE = Curve((52, 0), (53, -11), (41, -21), (25, -22))
LEAVES = [(52, 2.6, .5), (48.5, 3.6, 1.15), (21, -3.6, -1.9), (26, 3.6, 1.6)]


def leaf_shape(u, v, cu, cv, lean, length):
    x = (u - cu) * cos(lean) + (v - cv) * sin(lean)
    y = -(u - cu) * sin(lean) + (v - cv) * cos(lean)
    if 0 <= x <= length and abs(y) <= length * .3 * sin(pi * (x / length) ** .8): return .93 if abs(y) < .35 else .66 if y < 0 else .42
    return None


def autumns_end(u, v, p):
    P = 2 * pi * p
    for i, (cu, cv, lean) in enumerate(LEAVES):
        found = leaf_shape(u, v, cu, cv, lean + .2 * sin(P + i * 1.7), 6.5)
        if found: return "autumn", found if i % 2 else found * .72
    r, t = LEAFBLADE(u, v)
    tooth = .9 * ((t * 11) % 1)
    inner, back = (6.6 + tooth) * (1 - t ** 2) + .3, 2.2 * (1 - t) + .4
    if -inner <= r <= back:                                            # one big leaf with its veins
        edge = inner + r
        if abs(r) < .55 and t < .94: return "*autumn", .45 + .5 * wave(t - p, .25)
        side = (t * 9 + abs(r) * .22) % 1
        if side < .13 and abs(r) > .6: return "autumn", .82
        if edge < 1.0: return "*autumn", .8
        warm = .5 + .5 * sin(t * 7 - P + r * .3)
        return "autumn", (.38 if r < 0 else .55) + .22 * warm
    if hypot(u - 52, v) <= 3.4: return "wood", .75 - .1 * v
    for i in range(3):                                                 # leaves that already fell
        q = (p + i / 3) % 1
        found = leaf_shape(u, v, 40 - 26 * q + 3 * i, -9 + 5 * sin(2 * pi * q + i * 2) + 5 * i - 4 * q, 5 * q + i, 4)
        if found and q < .92: return "autumn", found
    return shaft(u, v, 4.2, 52, "wood", "autumn", "copper", 1.7, bend=.8)


TWIN = Curve((52.5, 0), (50, -11), (41, -17), (31, -18.5))


def twin_blade(u, v, p, metal, light):
    r, t = TWIN(u, v)
    inner, back = 6.0 * (1 - t ** 1.9) + .3, 1.6 * (1 - t) + .4
    if -inner <= r <= back:
        edge = inner + r
        if edge < 1.0: return light, .97
        if r > back - .9: return metal, .92
        if abs(r + inner * .45) < .45 + .5 * wave(t - p, .2) and t < .88: return light, .4 + .55 * wave(t - p, .3)
        return metal, .25 + .45 * (1 - edge / (inner + back)) + .2 * wave(t - p, .2)
    for t0, size in ((.1, 4), (.3, 3.4), (.5, 2.8), (.7, 2.2)):        # rays on the back
        q = r - back
        if 0 <= q <= size and abs((t - t0) * 34 - q * .5) <= 1.4 * (1 - q / size) + .2: return light, .75 - .1 * q
    return None


def eclipse_twinblade(u, v, p):
    P = 2 * pi * p
    d, angle = hypot(u - 31.5, v), math.atan2(v, u - 31.5)
    if d <= 4: return "black", .05 if d < 3.2 else .3
    corona = 6.3 + 1.5 * sin(angle * 6 + P) + .8 * sin(angle * 9 - 2 * P)
    if d <= corona and abs(v) > .4: return ("*sun" if u - v * .4 > 31.5 else "*dusk"), .99 - .16 * (d - 4)
    # The lower half is the upper one turned around, with the moon instead of the sun.
    sun = u >= 31.5
    a, b = (u, v) if sun else (63 - u, -v)
    metal, light = ("gold", "*sun") if sun else ("dusk", "*dusk")
    s = ball(a, b, 53.5, 0, 2.7)
    if s is not None: return light, s
    if hypot(a - 53.5, b) <= 4: return metal, .75 - .1 * v
    if 56 < a <= 61.5 and abs(b) <= 1.8 * (1 - (a - 56) / 5.5) + .2: return metal, .85 if v < 0 else .5
    found = twin_blade(a, b, p if sun else (p + .5) % 1, metal, light)
    if found: return found
    if a <= 52 and abs(v) <= 1.6:
        if 40 <= a < 48: return grip(a, b, 40, 48, "black", metal, 1.6)
        if 38.6 <= a < 40 or 48 <= a < 49.5: return metal, .8 - .2 * v
        return "black", rod(v, 1.6) + .1
    return None


# ------------------------------------------------------------------ axes

def bit(u, v, middle, reach, tall, neck=3.2, bow=.045, beard=0):
    """One blade of an axe on the side of negative v: distance to the edge and to the upper or lower side."""
    a = -v
    if a < 1: return None
    q = u - middle
    edge = reach - bow * q * q - a
    grown = neck + (tall - neck) * min(1, max(0, (a - 2) / (reach - 5))) ** 1.7
    side = grown + (beard * max(0, (a - 5) / (reach - 5)) if q < 0 else 0) - abs(q)
    return (edge, side) if edge >= 0 and side >= 0 else None


def beast(u, v, length, hide, eye, fire=None):
    """The head of a monster that looks to the lower right, with its mouth open. Without horns and ears."""
    q = v - 1
    if q < 0: return None
    if hypot(u - 44.6, q - 4.4) < 1.15: return eye
    top = 47.4 - .02 * q * q + (1.1 if 2.5 < q < 5.5 else 0) + (.9 if length - 3 < q < length - .8 else 0)
    low = 41.2 + .1 * q
    if q <= length and low <= u <= top - max(0, q - length + 1.5) * 1.6:
        if hypot(u - top + 1.6, q - length + 2) < .6: return "black", 0         # nostril
        return hide, (.82 if u > top - 1.6 else .56) - .1 * ((u * 1.7 + v * 2.3) % 3.2 < .9)
    for k in range(4):                                                 # teeth, from above and below
        cq = length * (.48 + .14 * k)
        if abs(q - cq) < (u - low + 2.2) * .5 and low - 2.2 < u < low: return "bone", .95
    jaw = 38.6 - .36 * max(0, q - 3)
    if q <= length * .82:
        if abs(u - jaw) <= 1.9 * (1 - q / length) + .5: return hide, .42
        if jaw < u < low and q < length * .5: return fire if fire else ("black", 0)
    return None


def spike(u, v, cu, cv, lean, length, width, bend=0):
    """1 on the bright side of a horn, 0 on the dark side, or None beside it."""
    x = (u - cu) * cos(lean) + (v - cv) * sin(lean)
    y = -(u - cu) * sin(lean) + (v - cv) * cos(lean) + bend * x * x
    return None if not 0 <= x <= length or abs(y) > width * (1 - x / length) + .25 else 1 if y < 0 else 0


def worldsplitter(u, v, p):
    P = 2 * pi * p
    d = abs(u - 42) * .8 + abs(v)
    if d <= 4: return "*sun", .95 - .14 * d + .15 * sin(P)
    if d <= 5.4: return "gold", .72 - .05 * v
    a = -abs(v)
    found = bit(u, a, 40.5, 17.8, 11, 4.6, .045)
    if found:
        edge, side = found
        crack = 2.4 * sin(-a * .55 + 1) + 1.0 * sin(-a * 1.3)
        flow = .5 + .5 * sin(-a * .6 - P)                              # the lava runs to the edges
        if edge < 1.3: return "*sun", .55 + .4 * wave(u / 24 - p, .3)
        if abs(u - 41 - crack) < .75 + .4 * flow: return "*sun", .3 + .65 * flow
        for k, lean in ((8, 1), (12.5, -1), (5.5, -1)):
            if (u - 41 - crack) * lean > 0 and abs(-a - k - (u - 41) * lean * .45) < .5 and side > .8: return "*sun", .1 + .5 * flow
        if side < 1.1: return "magma", .95
        return "magma", .62 if (u * .9 + a * .7) % 7 < 3 else .4
    for cv, lean, length in ((0, 0, 14), (-2.4, -.42, 8.5), (2.4, .42, 8.5)):     # a peak with a burning top
        side = spike(u, v, 45, cv, lean, length, 2.4 if cv == 0 else 1.8)
        if side is not None:
            return ("*sun", .9 - .1 * (u - 50) + .1 * sin(P + cv)) if u > 45 + length * .5 else ("magma", .55 + .4 * side)
    return shaft(u, v, 3.6, 48, "black", "blood", "gold", 1.8, ((7, 17),))


WYRM = Curve((41, -1), (50, -6), (50, -11), (36, -22))


def wyrmcleaver(u, v, p):
    P = 2 * pi * p
    # The head of the dragon looks backwards, its wing is the blade.
    for cu, cv, lean, length, width, bend in ((47, 3.2, -.05, 12.5, 1.9, .02), (46.6, 7, .35, 8, 1.4, .03)):    # horns
        side = spike(u, v, cu, cv, lean, length, width, bend)
        if side is not None: return "bone", .45 + .5 * side
    found = beast(u, v, 15, "violet", ("*dragon", .6 + .39 * sin(P)), ("*dragon", .35 + .3 * sin(P + v)))
    if found: return found
    a = -v
    if v < -.5:
        spread = min(1, a / 19)
        top = 44 + 11 * spread ** .8 - .02 * a * a
        low = 39 - 14 * spread ** .75
        finger = (u - 41) / max(1, 4 + a * .75)                        # -1 to 1 across the wing
        reach = 20 - 2.6 * abs(sin(finger * pi * 1.6)) - 1.6 * finger * finger
        if low <= u <= top and a <= reach:
            rib = min(abs(finger - f) for f in (-.92, -.31, .31, .92)) * (4 + a * .75)
            if a > reach - 1.2: return "*dragon", .55 + .44 * wave(u / 28 - p, .3)
            if rib < .8: return "violet", .92 if a < reach - 3 else .75
            glow = wave(a / 20 - p, .3)
            return ("*dragon", .1 + .25 * glow) if glow > .75 else ("cosmos", .18 + .24 * a / 20 + .22 * glow)
    if hypot(u - 42, v) <= 4: return "violet", .7 - .1 * v
    return shaft(u, v, 3.6, 47, "black", "violet", "bone", 1.8, ((7, 17),))


def ragnarok(u, v, p):
    P = 2 * pi * p
    flash = 1 if (p * FRAMES) % 8 < 2 else .3
    d = hypot(u - 42, v)
    if d <= 2.4: return "*volt", .6 + .39 * flash
    if d <= 4.2: return "gold", .8 - .08 * v
    found = bit(u, -abs(v), 41, 17.6, 10.3, 3.6, .05, 2.6)
    if found:
        edge, side = found
        a = abs(v)
        if edge < 1.4: return "steel", .99 if v < 0 else .8
        if edge < 2.4: return "steel", .35
        q = u - 41
        rune = abs(q) < .65 and 5.5 < a < 14 or abs(abs(q) - (13.6 - a)) < .8 and 9 < a < 13.7
        if rune:                                                       # the rune of the god of war
            lit = wave(a / 16 - p * 2, .3)
            return ("*volt", .3 + .69 * lit) if lit > .15 else ("gold", .72)
        if side < 1: return "steel", .85 if u > 42 else .3
        return "storm", .28 + .1 * (a % 5 < 2)
    # Lightning around the head.
    for k in range(2):
        q = (p * 3 + k * .5) % 1
        if q < .4:
            side = 1 if k else -1
            points = [(51, 3 * side), (54, 6.5 * side), (50.5, 8.5 * side), (53, 10 * side)]
            if path(u, v, points)[0] < .55: return "*volt", .95 - q
    if 45 < u <= 59 and abs(v) <= 2.3 * (1 - (u - 45) / 14) + .2: return "steel", .92 if v < 0 else .5
    return shaft(u, v, 3.6, 47, "wood", "storm", "gold", 1.8, ((7, 17), (28, 33)))


def elderwood(u, v, p):
    P = 2 * pi * p
    for i, (cu, cv, lean) in enumerate(((52, 1.4, .5), (50, 3, 1.3), (30, 1.8, 1.0), (24, -1.8, -1.2))):
        found = leaf_shape(u, v, cu, cv, lean + .18 * sin(P + i * 1.8), 7 if i < 2 else 5.5)
        if found: return "leaf", found
    found = bit(u, v, 41.5, 17.4, 10.2, 3.4, .05, 3)
    if found:                                                          # a blade of green crystal
        edge, side = found
        a = -v
        if edge < 1.2: return "*jade", .97
        vine = 2.2 * sin(a * .55 + .6)
        if a < 13 and abs(u - 41.5 - vine) < .85: return "wood", .75
        if a < 12 and abs(u - 41.5 + vine) < .5 + .4 * wave(a / 18 - p, .25): return "*jade", .35 + .6 * wave(a / 18 - p, .3)
        facet = (u * .9 + a * 1.2) % 8
        return "jade", min(.99, .5 + (.2 if facet < 2.4 else -.14 if facet > 6.4 else 0) + .3 * wave(a / 18 - p, .2) - (.1 if side < 1 else 0))
    if 0 < v <= 8:                                                     # a root on the other side
        if abs(u - 42.5 - .05 * v * v) <= 3.6 - .36 * v: return "wood", .7 if u > 43 else .4
    if hypot(u - 42.5, v) <= 3.6: return "wood", .8 - .1 * v
    if 45 < u <= 54 and abs(v - .6 * sin(u * .6)) <= 1.8 * (1 - (u - 45) / 10) + .3: return "wood", .7 - .2 * v
    return shaft(u, v, 3.6, 46, "wood", "leaf", "jade", 1.8, ((7, 16),), .7)


def bloodhowl(u, v, p):
    P = 2 * pi * p
    beat = max(0, sin(P)) ** 2
    # The head of a wolf is the back of the axe.
    for cu, cv, lean, length, width in ((46.6, 2.6, .1, 7.5, 2.3), (46.8, 5.6, .45, 5.5, 1.7)):          # ears
        side = spike(u, v, cu, cv, lean, length, width)
        if side is not None: return "steel", .3 + .45 * side
    found = beast(u, v, 13, "steel", ("*blood", .55 + .44 * beat))
    if found: return found
    found = bit(u, v, 41.5, 17.6, 10, 3.6, .052, 4)
    if found:
        edge, side = found
        a = -v
        notch = .9 * ((u * .32) % 1)
        if edge < notch: return None
        if edge < 1.6 + notch: return "*blood", .55 + .4 * beat
        if edge < 2.6 + notch: return "steel", .3
        for k in (-1, 0, 1):                                           # three scratches
            if 5 < a < 13 and abs(u - 42 - k * 3 - (a - 9) * .35) < .6: return "*blood", .15 + .8 * wave(a / 16 - p + k * .1, .3)
        return "black", .75 if side < 1 and u > 42 else .3 + .12 * (u > 42)
    if hypot(u - 42, v) <= 3.8: return "steel", .7 - .1 * v
    if 45 < u <= 53 and abs(v) <= 1.8 * (1 - (u - 45) / 8) + .2: return "steel", .85 if v < 0 else .5
    return shaft(u, v, 3.6, 46, "wood", "blood", "steel", 1.8, ((7, 17),))


# ------------------------------------------------------------------ trident

PRONG = Curve((40, 1), (40, 9.5), (46, 9), (55, 6.4))


def leviathan_head(u, v, p):
    P = 2 * pi * p
    a = abs(v)
    s = ball(u, v, 41, 0, 3.0)
    if s is not None: return "*water", s * .7 + .3 * (.5 + .5 * sin(P))
    if hypot(u - 41, v) <= 4.4: return "gold", .78 - .1 * v
    light = wave(u / 62 - p, .12)
    if 44 <= u <= 62.6:                                                # the long point in the middle
        t = (u - 44) / 18.6
        w = 1.7 if t < .45 else 3.6 * (1 - (t - .45) / .55) + .1
        if a <= w:
            if a < .5 and t < .9: return "*water", .4 + .59 * light
            return "abyss", (.88 if v < 0 else .5) + .1 * light
    r, t = PRONG(u, a)                                                 # two that bend inwards
    w = 1.9 * (1 - t ** 2.5) + .35
    if abs(r) <= w: return "abyss", min(.99, (.86 if r > 0 else .48) - (.1 if v > 0 else 0) + .25 * light)
    q = (u - 49) * .7 + (a - 9.5)
    if 0 <= a - 8.6 <= 3.4 and abs(u - 47.4 + (a - 8.6) * .9) <= 1.4 * (1 - (a - 8.6) / 3.4) + .2: return "abyss", .7
    for i, (cu, side) in enumerate(((36, 1), (36, -1))):               # fins that move with the water
        found = leaf_shape(u, v, cu, side * 1.4, side * (2.2 + .15 * sin(P)), 8)
        if found: return "*water", .2 + .6 * found
    return None


def serpent(u, v, p, width, thick):
    """It winds around the handle."""
    q = u * .5 - 2 * pi * p
    if cos(q) > -.25 and abs(v - width * sin(q)) < thick: return "abyss", .8 if (u * 1.4) % 2 < 1.2 else .6
    return None


def leviathan(u, v, p):
    found = leviathan_head(u, v, p)
    if found: return found
    found = serpent(u, v, p, 2.3, 1) if 8 <= u <= 36 else None
    if found: return found
    a = abs(v)
    if 2 <= u < 6 and a <= (u - 2) * .6 + .3: return "gold", .8 - .1 * v
    return shaft(u, v, 6.5, 38, "black", "abyss", "gold", 1.5, ((13, 25),))


def leviathan_in_hand(u, v, p):
    """The head is smaller and the handle thinner, so that the whole trident can be longer without getting plump."""
    size = .7
    found = leviathan_head(62.6 - (62.6 - u) / size, v / size, p)
    if found: return found
    found = serpent(u, v, p, 1.9, .8) if 6 <= u <= 20 or 34 <= u <= 45 else None
    if found: return found
    a = abs(v)
    if .8 <= u < 4 and a <= (u - .8) * .55 + .2: return "gold", .8 - .1 * v
    if 4 <= u < 5 and a <= 1.9: return "gold", .9 - .12 * v
    if not 5 <= u <= 48 or a > 1.3: return None
    if 21.5 <= u < 32.5: return grip(u, v, 21.5, 32.5, "abyss", "gold", 1.3)
    if 20 <= u < 21.5 or 32.5 <= u < 34 or 45.5 <= u: return "gold", .8 - .2 * v
    return "black", rod(v, 1.3)


# ------------------------------------------------------------------ spears

def sky_head(h, v, p):
    """The heads of the spears: h runs from the end of the shaft to the tip."""
    P = 2 * pi * p
    a = abs(v)
    s = ball(h, v, 1, 0, 2.4)
    if s is not None: return "*sky", .35 + .64 * s
    if hypot(h - 1, v) <= 3.7: return "gold", .78 - .1 * v
    if 3 <= h <= 27.2:
        t = (h - 3) / 24.2
        w = 1.7 + 3.1 * (t / .3) if t < .3 else 4.8 * (1 - (t - .3) / .7) ** .8 + .15
        if a <= w:
            if a < .75 and .06 < t < .74: return "*sky", .25 + .74 * wave(t - p, .3)
            if w - a < 1.1: return "sky", .97 if v < 0 else .62
            return "sky", (.72 if v < 0 else .4) + .2 * wave(t - p, .16)
    x = (a - 2.2) / 14.5
    if 0 <= x <= 1:                                                    # wings of a swallow
        top = 2.2 + 25 * x * (1 - x) - 3 * x + .6 * sin(P) * x
        low = top - (2.6 + 6.2 * (1 - x) ** .7 * (.6 + .4 * abs(sin(x * 11)))) * (1 - x ** 5)
        if low <= h <= top: return "cloud", (.97 if top - h < 1.4 else .74 if (x * 4) % 1 > .25 else .46) - (.1 if v > 0 else 0)
    for k in (0, 1):                                                   # wind goes around the blade
        c = 6.6 * sin(h * .34 - P + k * pi)
        if 5 <= h <= 23 and cos(h * .34 - P + k * pi) > -.15 and abs(v - c) < .62 * (1 - abs(h - 14) / 11): return "*sky", .55 + .4 * cos(h * .34 - P + k * pi)
    return None


def phoenix_head(h, v, p):
    P = 2 * pi * p
    a = abs(v)
    s = ball(h, v, .6, 0, 2.3)
    if s is not None: return "*sun", .45 + .54 * s
    if hypot(h - .6, v) <= 3.5: return "gold", .8 - .1 * v
    if 2.5 <= h <= 27.2:                                               # the blade is a flame
        t = (h - 2.5) / 24.7
        c = 1.0 * sin(h * .42 - P) * sin(pi * t)
        w = (5.0 * sin(pi * (t * .78 + .2)) ** .9 + .55 * sin(h * 1.15 - 2 * P) * sin(pi * t)) * (1 if t < .8 else (1 - t) / .2 * .85 + .15)
        r = abs(v - c)
        if r <= w:
            if r < w * .34 and t < .9: return "*sun", .99 - .45 * t
            return "flame", max(.12, .86 - .55 * r / w - .18 * t + (.06 if v < c else -.06))
    for i in range(5):                                                 # wings of burning feathers
        lean = .55 + i * .27 + .07 * sin(P - i * .8)
        length = 15.5 - i * 1.9
        along = (h + .5) * cos(lean) + (a - 1.6) * sin(lean)
        off = -(h + .5) * sin(lean) + (a - 1.6) * cos(lean)
        w = 1.55 * min(1, (length - along) / 3.2) if along <= length else -1
        if along >= 0 and abs(off) <= w: return "flame", max(.15, min(.95, .95 - .62 * along / length + (.08 if off < 0 else -.08) + .14 * wave(along / length * .6 - p, .2)))
    for k in (-1, 1):                                                  # tail
        d = -h
        c = k * (2.1 + .55 * d * .35 + .8 * sin(d * .45 + P) * d / 13)
        if 0 < d <= 14 and abs(v - c) < 1.25 * (1 - d / 14) + .25: return "flame", .85 - .5 * d / 14
    return None


def moon_head(h, v, p):
    P = 2 * pi * p
    a = abs(v)
    if 1 <= h <= 27.2:
        t = (h - 1) / 26.2
        w = 1.2 + 2.6 * sin(pi * min(1, t * .95 + .05)) ** 1.6 if t < .62 else (1.2 + 2.6 * sin(pi * .639) ** 1.6) * (1 - (t - .62) / .38) ** .9 + .1
        if a <= w:
            if a < .6 and t > .3 and t < .9: return "*moon", .3 + .69 * wave(t - p, .25)
            return "moon", (.95 if v < 0 else .5) if w - a > 1 else (.8 if v < 0 else .36)
    outer, inner = hypot(h - 7, v), hypot(h - 10.6, v)
    if outer <= 10.4 and inner > 8.1:                                  # the moon, and light that runs from tip to tip
        q = math.atan2(v, -(h - 7)) / pi * .5
        g = wave(q - p, .16)
        if inner < 9.1: return "*moon", .55 + .44 * g
        for ch, cv, size in ((-1.6, 2.6, .9), (-.4, -4.6, 1.1), (3.2, 8.2, .8)):
            if hypot(h - ch, v - cv) < size: return "moon", .42
        return "moon", min(.99, .86 - .05 * (outer - 6) - .02 * v + .2 * g)
    s = ball(h, v, -4.6, 0, 1.9)
    if s is not None: return "*moon", .4 + .59 * s
    if hypot(h + 4.6, v) <= 3: return "steel", .8 - .12 * v
    for i in range(3):                                                 # stars around it
        ch, cv = ((19, 9.5), (24, -7), (15.5, -13))[i]
        glow = .5 + .5 * sin(P + i * 2.1)
        x, y = (h - ch + v - cv) * .7071, (h - ch - v + cv) * .7071
        if min(abs(x), abs(y)) < .5 and max(abs(x), abs(y)) < .6 + 1.6 * glow: return "*moon", .99 if max(abs(x), abs(y)) < .6 else .35 + .4 * glow
    return None


def spear(head, wood, wrap, metal, in_hand):
    """The hand needs a picture of its own, in which the shaft is thinner and the whole spear longer."""
    base, size = (45.5, .68) if in_hand else (35.4, 1)

    def shape(u, v, p):
        found = head((u - base) / size, v / size, p)
        if found: return found
        if not in_hand: return shaft(u, v, 3.6, base, wood, wrap, metal, 1.7, ((9, 19),))
        s = ball(u, v, 2.4, 0, 1.9)
        if s is not None: return metal, s
        if not 2 <= u <= base or abs(v) > 1.35: return None
        if 21 <= u < 34: return grip(u, v, 21, 34, wrap, metal, 1.35)
        if 19.6 <= u < 21 or 34 <= u < 35.4 or 42 <= u: return metal, .8 - .2 * v
        return wood, rod(v, 1.35)

    return shape


# ------------------------------------------------------------------ list

SWORDS = {
    "echo_saber": None, "sunbreaker": None,
    "thornfang": ("rose", thornfang_shift, lambda p: drift(p, "*rose", 9, 18, 56, 7, 8)),
    "tidecaller": ("water", tidecaller_shift, lambda p: drift(p, "*water", 9, 24, 56, 8, 8)),
    "void_reaver": (void_reaver, lambda p: drift(p, "*void", 8, 28, 56, 7)),
    "glacial_edge": (glacial_edge, lambda p: drift(p, "*ice", 7, 28, 58, 5, 7)),
    "blood_oath": (blood_oath, lambda p: drift(p, "*blood", 6, 26, 52, 6, 6)),
    "seraphim": (seraphim, lambda p: drift(p, "*sun", 7, 36, 58, 4, 8)),
    "verdant_fang": (verdant_fang, lambda p: drift(p, "*jade", 7, 28, 58, 6, 7)),
    "stormcaller": (stormcaller, lambda p: drift((p * 2) % 1, "*volt", 8, 26, 58, 5, 8)),
    "abyssal_verdict": (abyssal_verdict, lambda p: drift(p, "*rune", 6, 28, 54, 8, 6)),
    "astral_devourer": (astral_devourer, lambda p: drift(p, "*star", 9, 28, 58, 6, 8)),
    "paradox": (paradox, lambda p: drift(p, "*sand", 6, 30, 58, 7, 7) + drift(1 - p, "*time", 4, 26, 52, 9, 5)),
    "gemini": (gemini, lambda p: drift(p, "*sun", 8, 26, 58, 6, 8)),
}
# What the left hand holds. In menus and on the ground, a pair is shown crossed.
LEFT = {"gemini": (gemini_left, lambda p: drift(p, "*ice", 8, 26, 58, 6, 6))}
SCYTHES = {
    "soulreaper": (soulreaper, lambda p: drift(p, "*soul", 9, 26, 52, 9, 8)),
    "crimson_moon": (crimson_moon, lambda p: drift(p, "*blood", 5, 20, 50, 5, 5)),
    "duskbringer": (duskbringer, lambda p: drift(p, "*dusk", 9, 24, 52, 8, 9)),
    "autumns_end": (autumns_end, lambda p: drift(p, "*autumn", 6, 16, 50, 6, 7)),
    "eclipse_twinblade": (eclipse_twinblade, lambda p: drift(p, "*sun", 6, 34, 54, 6, 7) + drift(p, "*dusk", 6, 9, 29, 6, 7)),
}
AXES = {
    "worldsplitter": (worldsplitter, lambda p: drift(p, "*sun", 9, 44, 57, 5, 8)),
    "wyrmcleaver": (wyrmcleaver, lambda p: drift(p, "*dragon", 8, 34, 54, 7, 8)),
    "ragnarok": (ragnarok, lambda p: drift((p * 2) % 1, "*volt", 8, 34, 55, 8, 7)),
    "elderwood": (elderwood, lambda p: drift(p, "*jade", 8, 26, 54, 5, 8)),
    "bloodhowl": (bloodhowl, lambda p: drift(p, "*blood", 6, 30, 50, 6, 6)),
}
SPEARS = {
    "skypiercer": (sky_head, "cloud", "sky", "gold", lambda p: drift(p, "*sky", 9, 30, 58, 7, 8)),
    "phoenix_lance": (phoenix_head, "black", "blood", "gold", lambda p: drift(p, "*sun", 11, 26, 56, 8, 9)),
    "lunaris": (moon_head, "black", "moon", "steel", lambda p: drift(p, "*moon", 8, 28, 58, 9, 7)),
}
TRIDENTS = {
    "leviathan": (leviathan, leviathan_in_hand, lambda p: drift(p, "*water", 9, 36, 58, 7, 8)),
}
BOWS = {
    "solstice_bow": bow(solstice_limb, "*sun"), "phantom_string": bow(phantom_limb, "*void", "void"),
    "wildheart_longbow": bow(wildheart_limb, "leaf"), "winters_grasp": bow(winter_limb, "ice", "*ice"),
    "bloodstring": bow(blood_limb, "blood", "*blood"), "tempest_arc": bow(tempest_limb, "storm", "*volt"),
}
PICKAXES = {
    "sunforged_pickaxe": (pickaxe(sunforged_head, "magma", "gold"), lambda p: drift(p, "*sun", 5, 50, 58, 6, 6)),
    "voidbreaker": (pickaxe(voidbreaker_head, "void", "black", "black"), lambda p: drift(p, "*void", 6, 42, 56, 9, 7)),
    "frostbite_drill": (pickaxe(frostbite_head, "storm", "steel", "steel"), lambda p: drift(p, "*ice", 6, 44, 56, 9, 7)),
    "emerald_excavator": (pickaxe(emerald_head, "leaf", "gold"), lambda p: drift(p, "*jade", 6, 46, 56, 8, 7)),
    "infernal_crusher": (pickaxe(infernal_head, "blood", "magma", "black"), lambda p: drift(p, "*sun", 7, 48, 57, 7, 8)),
    "titans_relic": (pickaxe(titan_head, "storm", "steel", "steel"), lambda p: drift(p, "*rune", 5, 48, 56, 9, 6)),
}


def write_json(name, content):
    target = PACK / name
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8", newline="\n")


def save(name, frames):
    strip = Image.new("RGBA", (SIZE, SIZE * len(frames)))
    for i, frame in enumerate(frames):
        strip.paste(frame, (0, i * SIZE))
    strip.save(TEXTURES / f"{name}.png", optimize=True)
    write_json(f"assets/akashic/textures/item/{name}.png.mcmeta", {"animation": {"frametime": 2}})


def draw(shape, sparks=None):
    return [render(shape, i / FRAMES, sparks(i / FRAMES) if sparks else ()) for i in range(FRAMES)]


def model(name, parent, overrides=None):
    content = {"parent": parent, "textures": {"layer0": f"akashic:item/{name}"}}
    if overrides:
        content["overrides"] = overrides
    write_json(f"assets/akashic/models/item/{name}.json", content)


# How large a weapon is in the hand of others and in the own view, and where on its handle the hand is.
HELD = {
    "great_axe": (1.4, .92, 17), "axe": (1.1, .8, 13),
}
# Tridents have a picture of their own for the hand, in which they are longer.
TRIDENT = (2.2, 1.2, 27)

# Scythes are held upright beside the body, the double one across it. For others and for the own view: where the
# handle points, where the blade points (outward from the body, up, forward), the size, where on the handle the
# hand is, and the place of the hand. In the own view, all three points of a trident can be seen as well.
TRIDENT_VIEW = ((-.1, 1, .5), (-1, 0, .3), 1.2, 24, (5, -2, -1))
POSES = {
    "scythe": (((0, 1, .2), (.8, 0, 1), 2.05, 19.5, (1.5, -1.83, 1.53)),
               ((-.1, 1, .5), (-1, 0, .3), 1.15, 21.5, (3.5, -2, -1))),
    "double_scythe": (((-.15, .5, .85), (-1, -.9, .3), 2.1, 31, (.6, -1.83, 1.53)),
                      ((-.25, 1, .45), (-1, 0, .3), 1.1, 25.5, (3.5, -2, -1))),
}


def hands(third, first, at, throwing=False):
    """The positions in both hands. Like "handheld" of the game, but the hand stays at one place of the handle."""
    along = (at / 63 * 16 - 8) * math.sqrt(2)                          # from the middle of the picture

    def hand(turn, size, up, front, side):
        lean = math.radians(turn + 45)
        move = [side, round(up - along * sin(lean) * size, 2), round(front - along * cos(lean) * size, 2)]
        return {hand: {"rotation": [0, -90 * mirror, turn * mirror], "translation": move, "scale": [size] * 3}
                for hand, mirror in (("righthand", 1), ("lefthand", -1))}

    # To throw it, the arm goes up, so the weapon has to point the other way.
    places = {"thirdperson": hand(235 if throwing else 55, third, -1.83, 1.53, 0),
              "firstperson": hand(70 if throwing else 25, first, -1.27, -.5, 1.13)}
    return {f"{view}_{name}": value for view, both in places.items() for name, value in both.items()}


def unit(v):
    length = math.sqrt(sum(x * x for x in v))
    return [x / length for x in v]


def posed(shaft, blade, size, at, place, first, left):
    """The values for one hand with which the game shows a weapon in one of the POSES."""
    side = -1 if left else 1
    if first:
        shaft, blade = ([side * x, y, -z] for x, y, z in (shaft, blade))
    else:
        # In the hand of others, y points forward and z up the arm, which hangs 18 degrees forward.
        c, s = cos(pi / 10), sin(pi / 10)
        shaft, blade = ([side * x, y * s + z * c, y * c - z * s] for x, y, z in (shaft, blade))
    shaft = unit(shaft)
    along = sum(a * b for a, b in zip(shaft, blade))
    blade = unit([b - along * a for a, b in zip(shaft, blade)])
    # In the picture the handle goes to the upper right and the blade to the upper left.
    right = [(a - b) * math.sqrt(.5) for a, b in zip(shaft, blade)]
    up = [(a + b) * math.sqrt(.5) for a, b in zip(shaft, blade)]
    front = [right[1] * up[2] - right[2] * up[1], right[2] * up[0] - right[0] * up[2],
             right[0] * up[1] - right[1] * up[0]]
    turn = [math.degrees(x) for x in (math.atan2(-front[1], front[2]), math.asin(max(-1, min(1, front[0]))),
                                      math.atan2(-up[0], right[0]))]
    grip = 16 * size * (at / 63 - .5)
    move = [p * (side if i == 0 else 1) - grip * (right[i] + up[i]) for i, p in enumerate(place)]
    # The game mirrors these for the left hand.
    return {"rotation": [round(turn[0], 2), round(turn[1] * side, 2), round(turn[2] * side, 2)],
            "translation": [round(move[0] * side, 2), round(move[1], 2), round(move[2], 2)], "scale": [size] * 3}


def write_held_models():
    for name, views in POSES.items():
        write_json(f"assets/akashic/models/item/held_{name}.json", {
            "parent": "minecraft:item/generated",
            "display": {f"{view}_{hand}": posed(*values, view == "firstperson", hand == "lefthand")
                        for view, values in zip(("thirdperson", "firstperson"), views)
                        for hand in ("righthand", "lefthand")}})
    # The same as minecraft:item/spear_in_hand, which clients before 1.21.11 do not have.
    write_json("assets/akashic/models/item/held_spear.json", {
        "parent": "minecraft:item/generated", "gui_light": "front",
        "display": {"thirdperson_righthand": {"rotation": [5, 270, -40], "translation": [0, 2, 2], "scale": [1.7, 1.7, .85]},
                    "thirdperson_lefthand": {"rotation": [5, -270, 40], "translation": [0, 2, 2], "scale": [1.7, 1.7, .85]},
                    "firstperson_righthand": {"rotation": [-20, 90, -35], "translation": [3.13, 2, .13],
                                              "scale": [1.36, 1.36, .68]},
                    "firstperson_lefthand": {"rotation": [-20, -90, 35], "translation": [3.13, 2, .13],
                                             "scale": [1.36, 1.36, .68]}}})
    for name, sizes in HELD.items():
        write_json(f"assets/akashic/models/item/held_{name}.json",
                   {"parent": "minecraft:item/generated", "display": hands(*sizes)})
    held = {**hands(*TRIDENT), **{f"firstperson_{hand}": posed(*TRIDENT_VIEW, True, hand == "lefthand")
                                  for hand in ("righthand", "lefthand")}}
    for name, display in (("held", held), ("thrown", hands(*TRIDENT, throwing=True))):
        for place in display.values():
            # A picture this large would be as thick as a beam.
            place["scale"] = [*place["scale"][:2], place["scale"][2] / 2]
        write_json(f"assets/akashic/models/item/{name}_trident.json",
                   {"parent": "minecraft:item/generated", "display": display})


def held_parent(name):
    if name.endswith("_in_hand"):
        return "akashic:item/held_" + ("spear" if name.removesuffix("_in_hand") in SPEARS else "trident")
    if name in SPEARS: return "minecraft:item/generated"
    if name == "eclipse_twinblade": return "akashic:item/held_double_scythe"
    if name in SCYTHES: return "akashic:item/held_scythe"
    if name in AXES: return "akashic:item/held_" + ("axe" if name in ("elderwood", "bloodhowl") else "great_axe")
    return "minecraft:item/handheld"


def crossed(name):
    """Both blades of a pair, the right one in front."""
    frames = []
    for right, left in zip(drawn(name), drawn(f"{name}_left")):
        frame = left.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        frame.alpha_composite(right)
        frames.append(frame)
    return frames


def drawn(name):
    """All pictures of a weapon that is not a bow. Runs in a process of its own."""
    if name.endswith("_pair"):
        return crossed(name.removesuffix("_pair"))
    if name.endswith("_left"):
        return draw(*LEFT[name.removesuffix("_left")])
    in_hand = name.endswith("_in_hand")
    if name.removesuffix("_in_hand") in TRIDENTS:
        inventory, hand, sparks = TRIDENTS[name.removesuffix("_in_hand")]
        return draw(hand if in_hand else inventory, sparks)
    if in_hand or name in SPEARS:
        *parts, sparks = SPEARS[name.removesuffix("_in_hand")]
        if not in_hand:
            return draw(spear(*parts, False), sparks)
        # In the hand, the game expects the tip in the upper left corner.
        near = draw(spear(*parts, True), lambda p: [s for s in sparks(p) if s[0] > 44 and abs(s[1]) < 12])
        return [frame.transpose(Image.Transpose.FLIP_LEFT_RIGHT) for frame in near]
    drawing = {**SWORDS, **PICKAXES, **SCYTHES, **AXES}[name]
    if drawing:
        return recolor(name, *drawing) if isinstance(drawing[0], str) else draw(*drawing)
    strip = Image.open(TEXTURES / f"{name}.png").convert("RGBA")
    return [strip.crop((0, y, SIZE, y + SIZE)) for y in range(0, strip.height, SIZE)]


def plain(name):
    return {"type": "minecraft:model", "model": f"akashic:item/{name}"}


def in_hands(name, held):
    """Another model in the hands than in the inventory, in item frames and on the ground."""
    both = [f"{view}_{hand}" for view in ("firstperson", "thirdperson") for hand in ("righthand", "lefthand")]
    return {"type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": both, "model": held}], "fallback": plain(name)}


def lying(name):
    """Another model in menus, in item frames and on the ground than in the hands, and when it flies."""
    return {"type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": ["gui", "ground", "fixed"], "model": plain(f"{name}_pair")}], "fallback": plain(name)}


def main():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    write_held_models()
    in_hand = [f"{name}_in_hand" for name in (*SPEARS, *TRIDENTS)]
    pairs = [f"{name}{part}" for name in LEFT for part in ("_left", "_pair")]
    names = [*SWORDS, *pairs, *SCYTHES, *AXES, *SPEARS, *in_hand, *TRIDENTS, *PICKAXES]
    with ProcessPoolExecutor() as pool:
        preview = dict(zip(names, pool.map(drawn, names)))
    for name in names:
        if name not in SWORDS or SWORDS[name]:
            save(name, preview[name])
        model(name, held_parent(name))
        if name not in in_hand and not name.endswith("_pair"):
            write_json(f"assets/akashic/items/{name}.json", {"model": plain(name)})
    for name in LEFT:
        write_json(f"assets/akashic/items/{name}.json", {"model": lying(name)})
    for name in SPEARS:
        write_json(f"assets/akashic/items/{name}.json", {
            "model": in_hands(name, plain(f"{name}_in_hand")), "swap_animation_scale": 1.95})
    for name in TRIDENTS:
        write_json(f"assets/akashic/models/item/{name}_throwing.json", {
            "parent": "akashic:item/thrown_trident", "textures": {"layer0": f"akashic:item/{name}_in_hand"}})
        write_json(f"assets/akashic/items/{name}.json", {"model": in_hands(name, {
            "type": "minecraft:condition", "property": "minecraft:using_item",
            "on_false": plain(f"{name}_in_hand"), "on_true": plain(f"{name}_throwing")})})
    for name, shape in BOWS.items():
        for pull in PULLS:
            preview[name + pull] = draw(shape(pull))
            save(name + pull, preview[name + pull])
            if pull:
                model(name + pull, "minecraft:item/bow")
        # The overrides are for 1.21 to 1.21.3; later versions use the file in items/.
        model(name, "minecraft:item/bow", [
            {"predicate": {"pulling": 1}, "model": f"akashic:item/{name}_pulling_0"},
            {"predicate": {"pulling": 1, "pull": 0.65}, "model": f"akashic:item/{name}_pulling_1"},
            {"predicate": {"pulling": 1, "pull": 0.9}, "model": f"akashic:item/{name}_pulling_2"}])
        write_json(f"assets/akashic/items/{name}.json", {"model": {
            "type": "minecraft:condition", "property": "minecraft:using_item", "on_false": plain(name),
            "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 0.05,
                        "fallback": plain(f"{name}_pulling_0"),
                        "entries": [{"threshold": 0.65, "model": plain(f"{name}_pulling_1")},
                                    {"threshold": 0.9, "model": plain(f"{name}_pulling_2")}]}}})
    write_vanilla_models()
    # 34 is Minecraft 1.21. The versions up to 26.4.1 did not change what this pack uses.
    write_json("pack.mcmeta", {"pack": {
        "description": "Akashic weapons", "pack_format": 34, "supported_formats": [34, 999],
        "min_format": 34, "max_format": 999}})
    write_icon(preview["echo_saber"][0])
    if len(sys.argv) > 1:
        write_preview(preview, sys.argv[1])


def write_vanilla_models():
    """Minecraft 1.21 and 1.21.1 choose the model by a number on the vanilla item. Must match weapons.yml."""
    def numbered(names, start, pulls=False):
        entries = []
        for i, name in enumerate(names):
            if name.endswith("_left"):
                i = [*SWORDS].index(name.removesuffix("_left"))
            entries.append({"predicate": {"custom_model_data": start + i}, "model": f"akashic:item/{name}"})
            if pulls:
                for stage, pull in enumerate((None, .65, .9)):
                    predicate = {"custom_model_data": start + i, "pulling": 1}
                    if pull:
                        predicate["pull"] = pull
                    entries.append({"predicate": predicate, "model": f"akashic:item/{name}_pulling_{stage}"})
        return entries

    # The trident is missing: before 1.21.4 its model in the hand is not a file that a number could choose.
    for item, overrides in (("netherite_sword", numbered(SWORDS, 7001) + numbered(SCYTHES, 7301)
                             + numbered([f"{name}_left" for name in LEFT], 7501)),
                            ("netherite_axe", numbered(AXES, 7401)), ("netherite_pickaxe", numbered(PICKAXES, 7201))):
        write_json(f"assets/minecraft/models/item/{item}.json", {
            "parent": "minecraft:item/handheld", "textures": {"layer0": f"minecraft:item/{item}"},
            "overrides": overrides})
    vanilla = [{"predicate": {"pulling": 1}, "model": "minecraft:item/bow_pulling_0"},
               {"predicate": {"pulling": 1, "pull": 0.65}, "model": "minecraft:item/bow_pulling_1"},
               {"predicate": {"pulling": 1, "pull": 0.9}, "model": "minecraft:item/bow_pulling_2"}]
    hand = {"thirdperson_righthand": ([-80, 260, -40], [-1, -2, 2.5], .9),
            "thirdperson_lefthand": ([-80, -280, 40], [-1, -2, 2.5], .9),
            "firstperson_righthand": ([0, -90, 25], [1.13, 3.2, 1.13], .68),
            "firstperson_lefthand": ([0, 90, -25], [1.13, 3.2, 1.13], .68)}
    write_json("assets/minecraft/models/item/bow.json", {
        "parent": "minecraft:item/generated", "textures": {"layer0": "minecraft:item/bow"},
        "display": {k: {"rotation": r, "translation": t, "scale": [s] * 3} for k, (r, t, s) in hand.items()},
        "overrides": vanilla + numbered(BOWS, 7101, True)})


def write_icon(sword):
    icon = Image.new("RGBA", (128, 128), (28, 20, 44, 255))
    icon.alpha_composite(sword.resize((128, 128), Image.Resampling.NEAREST))
    icon.save(PACK / "pack.png")


def write_preview(images, target):
    cell, columns = 200, 6
    names = [n for n in images if not n.endswith(("_0", "_1"))]
    rows = math.ceil(len(names) / columns)
    sheets = []
    for i in range(FRAMES if target.endswith(".gif") else 1):
        sheet = Image.new("RGBA", (cell * columns, cell * rows), (35, 32, 48, 255))
        for n, name in enumerate(names):
            frame = images[name][i % len(images[name])].resize((192, 192), Image.Resampling.NEAREST)
            sheet.alpha_composite(frame, (n % columns * cell + 4, n // columns * cell + 4))
        sheets.append(sheet.convert("RGB").quantize(255, dither=Image.Dither.NONE))
    if len(sheets) > 1:
        sheets[0].save(target, save_all=True, append_images=sheets[1:], duration=100, loop=0)
    else:
        sheets[0].save(target)


if __name__ == "__main__":
    main()
