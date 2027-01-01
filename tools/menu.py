"""Draws the menus: their background, the lights of the slots, the letters of the title, the buttons and the
frame around tooltips.

Usage: python tools/menu.py      (needs Pillow)

The background is one letter of the font akashic:menu, which the plugin writes into the title of the inventory.
MenuDesign.java knows the same letters, places and widths; MenuDesignTest compares them with these files.
Places are pixels of the interface, counted from the upper left corner of the window.
"""
import math
from concurrent.futures import ProcessPoolExecutor

from PIL import Image

from textures import (AXES, BOWS, FRAMES, LEFT, PACK, PICKAXES, RAMPS, SCYTHES, SIZE, SPEARS, SWORDS, TEXTURES, TRIDENTS,
                      model, noise, plain, render, save, segment, wave, write_json)

FONT = PACK / "assets/akashic/textures/font"
TOOLTIP = PACK / "assets/akashic/textures/gui/sprites/tooltip"
sin, cos, pi, hypot = math.sin, math.cos, math.pi, math.hypot

WIDTH = 176
# How far the ornaments reach out of the window: left and right, above, below.
SIDE, ABOVE, BELOW = 17, 24, 17
# The game accepts letters of up to 256 pixels, so a background is cut into two of them.
CUT = 200
GOLD = RAMPS["gold"]
LINE = (24, 11, 16)                                          # around everything golden
NIGHT = [(9, 6, 20), (13, 9, 28), (18, 13, 38), (24, 17, 50), (32, 23, 65), (43, 31, 84)]
AMETHYST = [(38, 12, 84), (74, 26, 150), (122, 52, 214), (168, 98, 246), (214, 164, 255), (250, 236, 255)]


class Picture:
    """An image with the places of the window."""

    def __init__(self, left, top, width, height):
        self.left, self.top = left, top
        self.image = Image.new("RGBA", (width, height))

    def places(self):
        for y in range(self.image.height):
            for x in range(self.image.width):
                yield x + self.left, y + self.top

    def get(self, x, y):
        x, y = x - self.left, y - self.top
        inside = 0 <= x < self.image.width and 0 <= y < self.image.height
        return self.image.getpixel((x, y)) if inside else (0, 0, 0, 0)

    def put(self, x, y, color, strength=1.0):
        """strength is how much of what is below gets covered."""
        px, py = x - self.left, y - self.top
        if not (0 <= px < self.image.width and 0 <= py < self.image.height):
            return
        if strength < 1:
            below = self.image.getpixel((px, py))
            if not below[3]:
                self.image.putpixel((px, py), tuple(color[:3]) + (round(255 * strength),))
                return
            color = [round(b + (c - b) * strength) for b, c in zip(below, color)]
        self.image.putpixel((px, py), tuple(color[:3]) + (255,))

    def box(self, x, y, width, height, color, strength=1.0):
        for py in range(y, y + height):
            for px in range(x, x + width):
                self.put(px, py, color, strength)

    def stamp(self, x, y, rows, colors, mirror=False):
        """Draws rows of letters, each of which stands for a color. A space is nothing."""
        for dy, row in enumerate(rows):
            for dx, letter in enumerate(reversed(row) if mirror else row):
                if letter in colors:
                    self.put(x + dx, y + dy, colors[letter])

    def relief(self, strokes, ramp=GOLD, line=LINE):
        """Round metal wires. A stroke is a list of (x, y, radius)."""
        found = {}
        for stroke in strokes:
            for (ax, ay, ar), (bx, by, br) in zip(stroke, stroke[1:]):
                reach = max(ar, br) + 1
                for y in range(math.floor(min(ay, by) - reach), math.ceil(max(ay, by) + reach) + 1):
                    for x in range(math.floor(min(ax, bx) - reach), math.ceil(max(ax, bx) + reach) + 1):
                        distance, t = segment(x, y, (ax, ay), (bx, by)) if (ax, ay) != (bx, by) \
                            else (hypot(x - ax, y - ay), 0)
                        radius = ar + (br - ar) * t
                        if distance < radius:
                            dx, dy = x - ax - (bx - ax) * t, y - ay - (by - ay) * t
                            depth = distance / radius
                            if (x, y) not in found or depth < found[x, y][0]:
                                found[x, y] = depth, .6 - .42 * (dx * .55 + dy * .83) / radius
        for x, y in found:
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if (nx, ny) not in found:
                    self.put(nx, ny, line)
        for (x, y), (_, shade) in found.items():
            self.put(x, y, tone(ramp, shade))

    def gem(self, cx, cy, wide, high, ramp=AMETHYST):
        """A cut stone in a golden setting."""
        for x, y in list(self.places()):
            a, b = (x - cx) / wide, (y - cy) / high
            size = abs(a) * .62 + abs(b) * .62 + max(abs(a), abs(b)) * .38
            outer = 1 + 1.35 / min(wide, high)
            if size <= 1:
                # The table in the middle is flat, the facets around it catch the light one by one.
                if size < .48:
                    shade = .62 + (.3 if a + b < -.22 else 0)
                else:
                    shade = .46 - .36 * (a * .5 + b * .86) / size
                self.put(x, y, tone(ramp, shade))
            elif size <= outer:
                self.put(x, y, tone(GOLD, .56 - .44 * (a * .55 + b * .83) / size))
            elif size <= outer + 1 / min(wide, high):
                self.put(x, y, LINE)


def tone(ramp, shade):
    return ramp[max(0, min(len(ramp) - 1, int(shade * len(ramp))))]


def mixed(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def curl(x, y, heading, length, bend, wind, thick, thin, steps=40):
    """A scroll: it starts at a place in a direction and winds up more and more towards its end."""
    stroke = []
    for i in range(steps + 1):
        t = i / steps
        stroke.append((x, y, thick + (thin - thick) * t))
        heading += (bend + wind * t ** 3) / steps
        x, y = x + cos(heading) * length / steps, y + sin(heading) * length / steps
    x, y, _ = stroke[-1]
    return [stroke, [(x, y, thin + .45), (x + .01, y, thin + .45)]]


def flipped(strokes, x=None, y=None):
    """Mirrored at a vertical or horizontal line."""
    return [[(px if x is None else 2 * x - px, py if y is None else 2 * y - py, r) for px, py, r in stroke]
            for stroke in strokes]


def night(picture, x, y, width, height, light=(.5, 0), reach=1.0):
    """The dark ground, lighter around one place, with stars."""
    for py in range(y, y + height):
        for px in range(x, x + width):
            distance = hypot((px - x) / width - light[0], ((py - y) / height - light[1]) * height / width)
            value = max(0, 1 - distance / reach) * 3.2 + .8
            # Ordered dithering, as smooth colors would look out of place next to the pixels of the game.
            step = ((px % 2) * 2 + (py % 2) * 3) % 4 / 4
            picture.put(px, py, NIGHT[min(len(NIGHT) - 1, int(value + step * .55))])
            star = noise(px * 7.13 + py * 131.7)
            if star > .991:
                picture.put(px, py, (196, 176, 255) if star > .996 else (104, 84, 160))


def moulding(picture, x, y, width, height):
    """The golden frame, eight pixels wide, with an inlay of dark stone. Light comes from the upper left."""
    inlay = [(30, 17, 58), (46, 28, 86)]
    sides = {"top": [LINE, GOLD[5], GOLD[4], GOLD[2], inlay[0], inlay[1], GOLD[3], LINE],
             "left": [LINE, GOLD[4], GOLD[3], GOLD[1], inlay[0], inlay[1], GOLD[2], LINE],
             "right": [LINE, GOLD[1], GOLD[2], GOLD[4], inlay[1], inlay[0], GOLD[2], LINE],
             "bottom": [LINE, GOLD[0], GOLD[2], GOLD[3], inlay[1], inlay[0], GOLD[3], LINE]}
    for py in range(y, y + height):
        for px in range(x, x + width):
            depths = {"top": py - y, "left": px - x, "right": x + width - 1 - px, "bottom": y + height - 1 - py}
            side = min(depths, key=depths.get)
            if depths[side] < 8:
                picture.put(px, py, sides[side][depths[side]])
    # Small golden lozenges in the inlay.
    for along in range(0, width // 2 - 12, 10):
        for px in (x + width // 2 - 1 - along, x + width // 2 + along):
            for py in (y + 4, y + height - 6):
                picture.put(px, py, GOLD[4])
                picture.put(px, py + 1, GOLD[2])
    for along in range(0, height // 2 - 12, 10):
        for py in (y + height // 2 - 1 - along, y + height // 2 + along):
            for px in (x + 4, x + width - 6):
                picture.put(px, py, GOLD[4])
                picture.put(px + 1, py, GOLD[2])


def slot(picture, x, y, ground=NIGHT[1], edge=(5, 3, 12), light=(52, 39, 92)):
    """A quiet, empty slot of 18 pixels."""
    picture.box(x, y, 18, 18, ground)
    picture.box(x, y, 18, 1, edge)
    picture.box(x, y, 1, 18, edge)
    picture.box(x + 1, y + 17, 17, 1, light)
    picture.box(x + 17, y + 1, 1, 17, light)
    picture.box(x + 1, y + 1, 16, 1, edge, .45)
    picture.box(x + 1, y + 2, 1, 15, edge, .45)


def corners(picture, left, top, right, bottom):
    """Scrolls that grow out of a gem in each corner."""
    for mx in (False, True):
        for my in (False, True):
            strokes = []
            for x, y, heading, length, bend, wind, thick, thin in (
                    (left + 3, top - 1, .02, 33, -.2, -22, 1.8, .8), (left + 8, top + 9, .06, 13, -.1, 15, 1.2, .5)):
                # At the bottom the inner ones would be behind the items of the hotbar.
                if my and thick < 1.5:
                    continue
                one = curl(x, y, heading, length, bend, wind, thick, thin)
                # The same once more on the other side of the diagonal.
                strokes += one + [[(left + py - top, top + px - left, r) for px, py, r in stroke] for stroke in one]
            if mx:
                strokes = flipped(strokes, x=(left + right) / 2)
            if my:
                strokes = flipped(strokes, y=(top + bottom) / 2)
            picture.relief(strokes)
            picture.gem(right - 1 if mx else left + 1, bottom - 1 if my else top + 1, 4.6, 4.6)


def crest(picture, cx, y):
    """The large gem above the title, with wings."""
    half = []
    for x, dy, heading, length, bend, wind, thick in ((5, 3, -.1, 54, .12, -21, 2.1), (5, -1, -.5, 29, .75, -18, 1.7),
                                                      (3, -5, -.95, 15, .9, -14, 1.3)):
        half += curl(cx + x, y + dy, heading, length, bend, wind, thick, .8)
    picture.relief(half + flipped(half, x=cx))
    picture.relief([[(cx, y - 13.5, .8), (cx, y - 9, 1.6)], [(cx - 4, y - 11, .7), (cx - 3, y - 7, 1.3)],
                    [(cx + 4, y - 11, .7), (cx + 3, y - 7, 1.3)]])
    picture.gem(cx, y, 6.4, 7.4)


def pendant(picture, cx, y):
    half = curl(cx + 4, y, -.02, 28, .1, 21, 1.6, .8)
    picture.relief(half + flipped(half, x=cx))
    picture.gem(cx, y, 4, 4.6)


def flourish(picture, cx, y):
    """Fills the empty place between the buttons."""
    half = curl(cx + 4.5, y + 1, -.35, 31, .75, 17, 1.4, .7) + curl(cx + 4.5, y, .4, 17, -.8, -13, 1.1, .6)
    picture.relief(half + flipped(half, x=cx))
    picture.gem(cx, y, 3.6, 3.6)


def ribbon(picture, y):
    """The plate behind the word "Inventory", which the game writes in dark grey, and a line next to it."""
    for py in range(y, y + 11):
        end = 86 - abs(py - y - 5)
        for px in range(5, end + 1):
            row = py - y
            if row in (0, 10) or px in (5, end):
                picture.put(px, py, LINE)
            else:
                shade = GOLD[5] if row == 1 else GOLD[2] if row == 9 else mixed((248, 222, 150), (222, 172, 88), row / 9)
                picture.put(px, py, shade)
    for px in range(90, 170):
        t = abs(px - 129.5) / 40
        picture.put(px, y + 5, mixed(GOLD[4], GOLD[1], t))
        if 6 < px - 90 < 73:
            picture.put(px, y + 3, GOLD[1], .55)
            picture.put(px, y + 7, GOLD[1], .55)
    picture.gem(129.5, y + 5, 3.5, 3.5)
    for px in (108, 151):
        picture.stamp(px - 2, y + 3, ("  o  ", " oho ", "ohmdo", " odo ", "  o  "),
                      {"o": LINE, "h": GOLD[5], "m": GOLD[3], "d": GOLD[1]})


def plaque(picture):
    """The dark field behind the title."""
    for py in range(3, 16):
        for px in range(4, WIDTH - 4):
            light = max(0, 1 - abs(px - 87.5) / 84)
            picture.put(px, py, mixed((14, 9, 30), (56, 32, 104), light * (1 - abs(py - 9) / 9)))
    for px in range(10, WIDTH - 10):
        t = abs(px - 87.5) / 78
        picture.put(px, 15, mixed(GOLD[4], GOLD[0], t))
        picture.put(px, 16, LINE)


def window(rows):
    """What both menus have in common. rows are the rows above the inventory of the player."""
    height = 114 + 18 * rows
    picture = Picture(-SIDE, -ABOVE, WIDTH + 2 * SIDE, ABOVE + height + BELOW)
    night(picture, 0, 0, WIDTH, height, light=(.5, .28), reach=.75)
    moulding(picture, -4, -4, WIDTH + 8, height + 8)
    plaque(picture)
    ribbon(picture, 19 + 18 * rows)
    for row in range(4):
        y = 30 + 18 * rows + 18 * row + (4 if row == 3 else 0)
        for column in range(9):
            slot(picture, 7 + 18 * column, y, NIGHT[1] if row < 3 else NIGHT[2])
    corners(picture, -4, -4, WIDTH + 3, height + 3)
    crest(picture, 87.5, -8)
    pendant(picture, 87.5, height + 2)
    return picture


def catalog():
    picture = window(6)
    for row in range(5):
        for column in range(9):
            slot(picture, 7 + 18 * column, 17 + 18 * row)
    # The lowest row has the buttons.
    picture.box(5, 107, WIDTH - 10, 18, (20, 12, 36))
    picture.box(5, 107, WIDTH - 10, 1, GOLD[2])
    picture.box(5, 108, WIDTH - 10, 1, LINE)
    flourish(picture, 114.5, 116)
    return picture


def recipe():
    picture = window(5)
    altar(picture, 25, 35)
    medallion(picture, 141.5, 61.5)
    for i in range(3):
        for dy in range(-4, 5):
            x = 83 + i * 5 + 4 - abs(dy)
            picture.put(x - 1, 62 + dy, LINE)
            picture.put(x + 2, 62 + dy, LINE)
            for dx in range(2):
                picture.put(x + dx, 62 + dy, GOLD[3 + (i + (dy < 0)) // 2 + (1 - dx) // 2])
    flourish(picture, 87.5, 99)
    return picture


def altar(picture, x, y):
    """The crafting grid."""
    picture.box(x - 4, y - 4, 62, 62, LINE)
    for i, (upper, lower) in enumerate(((GOLD[4], GOLD[1]), (GOLD[3], GOLD[2]))):
        a, size = 3 - i, 60 - 2 * i
        picture.box(x - a, y - a, size, 1, upper)
        picture.box(x - a, y - a, 1, size, upper)
        picture.box(x - a, y - a + size - 1, size, 1, lower)
        picture.box(x - a + size - 1, y - a, 1, size, lower)
    for row in range(3):
        for column in range(3):
            slot(picture, x + 18 * column, y + 18 * row, NIGHT[3], light=(74, 56, 124))
    # Cut corners, because the button to go back touches one of them.
    for cx, dx in ((x - 4, 1), (x + 57, -1)):
        for cy, dy in ((y - 4, 1), (y + 57, -1)):
            for i in range(4):
                for j in range(4 - i):
                    picture.put(cx + dx * i, cy + dy * j, NIGHT[2])
                picture.put(cx + dx * i, cy + dy * (4 - i), LINE)
                picture.put(cx + dx * (i + 1), cy + dy * (4 - i), GOLD[3 if dy > 0 else 1])
            picture.put(cx + dx * 4, cy, LINE)
    for cy in (y - 2.5, y + 55.5):
        picture.gem(x + 26.5, cy, 3, 3)


def medallion(picture, cx, cy):
    """The magic circle behind the finished weapon."""
    for x, y in list(picture.places()):
        dx, dy = x - cx, y - cy
        distance, angle = hypot(dx, dy), math.atan2(dy, dx)
        if distance > 26.9:
            continue
        if distance > 25.9 or 21.6 < distance <= 22.5:
            picture.put(x, y, LINE)
        elif distance > 24:
            picture.put(x, y, tone(GOLD, .56 - .44 * (dx * .55 + dy * .83) / distance))
        elif distance > 22.5:
            picture.put(x, y, tone(GOLD, .56 + .4 * (dx * .55 + dy * .83) / distance))
        else:
            glow = max(0, 1 - distance / 22.5)
            color = mixed((22, 12, 46), (112, 62, 188), glow ** 1.25)
            # Rays, an eight-pointed star and a thin ring.
            if cos(angle * 16) > .55:
                color = mixed(color, (150, 104, 232), .2 * (1 - glow))
            star = min(max(abs(dx), abs(dy)), (abs(dx) + abs(dy)) * math.sqrt(.5))
            if 14.2 < star <= 15.2 or 19 < distance <= 20:
                color = mixed(color, (190, 142, 255), .5)
            picture.put(x, y, color)
    for dx in (-17, 17):
        for dy in (-17, 17):
            picture.gem(cx + dx, cy + dy, 2.7, 2.7)


# --- Lights of the slots --------------------------------------------------------------------------------------------

LOCK = (" ooooo ", " ohhho ", "oohohoo", "ommmmmo", "ommkmmo", "odddddo", "ooooooo")


def lit(edge, bright, ground, glow, lock=False):
    """A slot with a weapon in it."""
    picture = Picture(0, 0, 18, 18)
    for x, y in picture.places():
        distance = hypot(x - 8.5, y - 8.5) / 11
        picture.put(x, y, mixed(glow, ground, min(1, distance)))
    for i in range(18):
        for x, y in ((i, 0), (0, i), (i, 17), (17, i)):
            picture.put(x, y, edge)
        if 0 < i < 17:
            for x, y in ((i, 1), (1, i)):
                picture.put(x, y, bright, .28)
    # Bright corners.
    for x, y in ((0, 0), (17, 0), (0, 17), (17, 17)):
        for step in range(4):
            for px, py in ((x + step if x == 0 else x - step, y), (x, y + step if y == 0 else y - step)):
                picture.put(px, py, mixed(bright, edge, step / 5))
    if lock:
        picture.stamp(10, 10, LOCK, {"o": (30, 6, 12), "h": (255, 190, 170), "m": (226, 84, 84), "d": (160, 36, 50),
                                     "k": (40, 6, 12)})
    return picture.image


def tab(selected):
    picture = Picture(0, 0, 18, 18)
    ground, glow = ((86, 46, 14), (222, 150, 48)) if selected else ((28, 18, 48), (54, 37, 88))
    for x, y in picture.places():
        picture.put(x, y, mixed(glow, ground, min(1, hypot(x - 8.5, y - (13 if selected else 8.5)) / 13)))
    edges = (GOLD[5], GOLD[3]) if selected else (GOLD[2], GOLD[0])
    for i in range(18):
        picture.put(i, 0, LINE), picture.put(0, i, LINE), picture.put(i, 17, LINE), picture.put(17, i, LINE)
        if 0 < i < 17:
            picture.put(i, 1, edges[0]), picture.put(1, i, edges[0])
            picture.put(i, 16, edges[1]), picture.put(16, i, edges[1])
    for x in (0, 17):
        for y in (0, 17):
            picture.put(x, y, (20, 12, 36))
    return picture.image


# What a slot looks like, in the order of MenuDesign.Light.
LIGHTS = {
    "free": lambda: lit((84, 64, 140), (204, 172, 255), (26, 18, 52), (124, 106, 172)),
    "mine": lambda: lit((200, 122, 34), (255, 240, 168), (38, 20, 10), (128, 78, 26)),
    "taken": lambda: lit((92, 22, 38), (190, 62, 70), (24, 8, 16), (72, 20, 34), lock=True),
    "button": lambda: tab(False),
    "selected": lambda: tab(True),
}

# --- Letters --------------------------------------------------------------------------------------------------------

LARGE = {
    "A": "..#..|.###.|.#.#.|#...#|#####|#...#|#...#", "B": "####.|#...#|#...#|####.|#...#|#...#|####.",
    "C": ".###.|#...#|#....|#....|#....|#...#|.###.", "D": "####.|#...#|#...#|#...#|#...#|#...#|####.",
    "E": "#####|#....|#....|####.|#....|#....|#####", "F": "#####|#....|#....|####.|#....|#....|#....",
    "G": ".###.|#...#|#....|#.###|#...#|#...#|.###.", "H": "#...#|#...#|#...#|#####|#...#|#...#|#...#",
    "I": "###|.#.|.#.|.#.|.#.|.#.|###", "J": "..###|...#.|...#.|...#.|...#.|#..#.|.##..",
    "K": "#...#|#..#.|#.#..|##...|#.#..|#..#.|#...#", "L": "#....|#....|#....|#....|#....|#....|#####",
    "M": "#...#|##.##|#.#.#|#.#.#|#...#|#...#|#...#", "N": "#...#|##..#|##..#|#.#.#|#..##|#..##|#...#",
    "O": ".###.|#...#|#...#|#...#|#...#|#...#|.###.", "P": "####.|#...#|#...#|####.|#....|#....|#....",
    "Q": ".###.|#...#|#...#|#...#|#.#.#|#..#.|.##.#", "R": "####.|#...#|#...#|####.|#.#..|#..#.|#...#",
    "S": ".####|#....|#....|.###.|....#|....#|####.", "T": "#####|..#..|..#..|..#..|..#..|..#..|..#..",
    "U": "#...#|#...#|#...#|#...#|#...#|#...#|.###.", "V": "#...#|#...#|#...#|#...#|.#.#.|.#.#.|..#..",
    "W": "#...#|#...#|#...#|#.#.#|#.#.#|##.##|#...#", "X": "#...#|#...#|.#.#.|..#..|.#.#.|#...#|#...#",
    "Y": "#...#|#...#|.#.#.|..#..|..#..|..#..|..#..", "Z": "#####|....#|...#.|..#..|.#...|#....|#####",
    "0": ".###.|#...#|#..##|#.#.#|##..#|#...#|.###.", "1": ".#.|##.|.#.|.#.|.#.|.#.|###",
    "2": ".###.|#...#|....#|..##.|.#...|#....|#####", "3": ".###.|#...#|....#|..##.|....#|#...#|.###.",
    "4": "...#.|..##.|.#.#.|#..#.|#####|...#.|...#.", "5": "#####|#....|####.|....#|....#|#...#|.###.",
    "6": ".###.|#....|#....|####.|#...#|#...#|.###.", "7": "#####|....#|...#.|...#.|..#..|..#..|..#..",
    "8": ".###.|#...#|#...#|.###.|#...#|#...#|.###.", "9": ".###.|#...#|#...#|.####|....#|....#|.###.",
    ":": ".|.|#|.|.|.|#", ".": ".|.|.|.|.|.|#", ",": "..|..|..|..|..|.#|#.", "'": "#|#|.|.|.|.|.",
    "-": "...|...|...|###|...|...|...", "!": "#|#|#|#|#|.|#", "?": ".###.|#...#|....#|..##.|..#..|.....|..#..",
    "(": ".#|#.|#.|#.|#.|#.|.#", ")": "#.|.#|.#|.#|.#|.#|#.", "/": "..#|..#|.#.|.#.|.#.|#..|#..",
    "&": ".##..|#..#.|#.#..|.#...|#.#.#|#..#.|.##.#",
}
SMALL = {
    "a": ".##.|#..#|####|#..#|#..#", "b": "###.|#..#|###.|#..#|###.", "c": ".###|#...|#...|#...|.###",
    "d": "###.|#..#|#..#|#..#|###.", "e": "####|#...|###.|#...|####", "f": "####|#...|###.|#...|#...",
    "g": ".###|#...|#.##|#..#|.###", "h": "#..#|#..#|####|#..#|#..#", "i": "#|#|#|#|#",
    "j": "..#|..#|..#|#.#|.#.", "k": "#..#|#.#.|##..|#.#.|#..#", "l": "#...|#...|#...|#...|####",
    "m": "#...#|##.##|#.#.#|#...#|#...#", "n": "#..#|##.#|#.##|#..#|#..#", "o": ".##.|#..#|#..#|#..#|.##.",
    "p": "###.|#..#|###.|#...|#...", "q": ".##.|#..#|#..#|#.#.|.#.#", "r": "###.|#..#|###.|#.#.|#..#",
    "s": ".###|#...|.##.|...#|###.", "t": "###|.#.|.#.|.#.|.#.", "u": "#..#|#..#|#..#|#..#|.##.",
    "v": "#.#|#.#|#.#|#.#|.#.", "w": "#...#|#...#|#.#.#|##.##|#...#", "x": "#..#|#..#|.##.|#..#|#..#",
    "y": "#.#|#.#|.#.|.#.|.#.", "z": "####|..#.|.#..|#...|####",
}
LETTERS = "".join(LARGE) + "".join(SMALL)
SPACE = 4
COLUMNS, CELL = 16, 8


def letters():
    """White at the top and grey below, so that every color gets a metallic look, with a dark edge underneath."""
    rows = math.ceil(len(LETTERS) / COLUMNS)
    image = Image.new("RGBA", (COLUMNS * CELL, rows * CELL))
    for i, letter in enumerate(LETTERS):
        shape = {**LARGE, **SMALL}[letter].split("|")
        dots = {(x, y + 7 - len(shape)) for y, row in enumerate(shape) for x, dot in enumerate(row) if dot == "#"}
        for x, y in dots:
            shade = [255, 255, 255, 250, 240, 228, 214][y]
            if (x, y + 1) not in dots:
                image.putpixel((i % COLUMNS * CELL + x, i // COLUMNS * CELL + y + 1), (44, 38, 52, 255))
            image.putpixel((i % COLUMNS * CELL + x, i // COLUMNS * CELL + y), (shade, shade, shade, 255))
    return image


def advance(letter):
    return SPACE if letter == " " else len({**LARGE, **SMALL}[letter].split("|")[0]) + 1


# --- The font -------------------------------------------------------------------------------------------------------

def bitmap(name, x_chars, top, height):
    """top is where the picture starts in the window. The title of a window is at 6, and its letters end 7 below."""
    return {"type": "bitmap", "file": f"akashic:font/{name}.png", "ascent": 13 - top, "height": height,
            "chars": x_chars}


def write_font():
    FONT.mkdir(parents=True, exist_ok=True)
    moves = {" ": SPACE}
    for i in range(8):
        moves[chr(0xE000 + i)] = 2 ** i                       # to the right
        moves[chr(0xE010 + i)] = -2 ** i                      # to the left
    providers = [{"type": "space", "advances": moves}]
    for i, (name, picture) in enumerate((("catalog", catalog()), ("recipe", recipe()))):
        for half, (top, bottom) in enumerate(((0, CUT), (CUT, picture.image.height))):
            picture.image.crop((0, top, picture.image.width, bottom)).save(FONT / f"{name}_{half}.png", optimize=True)
            providers.append(bitmap(f"{name}_{half}", [chr(0xE020 + 2 * i + half)], top - ABOVE, bottom - top))
    for i, (name, draw) in enumerate(LIGHTS.items()):
        draw().save(FONT / f"slot_{name}.png", optimize=True)
        for row in range(6):
            providers.append(bitmap(f"slot_{name}", [chr(0xE100 + 16 * i + row)], 17 + 18 * row, 18))
    letters().save(FONT / "letters.png", optimize=True)
    lines = [LETTERS[i:i + COLUMNS].ljust(COLUMNS, "\0") for i in range(0, len(LETTERS), COLUMNS)]
    providers.append(bitmap("letters", lines, 6, CELL))
    # Anything else, for example in a translated title, looks as usual.
    providers.append({"type": "reference", "id": "minecraft:default"})
    write_json("assets/akashic/font/menu.json", {"providers": providers})
    # Only players with this pack have this text. Everybody else sees the plain title instead.
    write_json("assets/akashic/lang/en_us.json", {"akashic.menu": "%1$s"})


# --- Buttons --------------------------------------------------------------------------------------------------------
# In their own coordinates: 0 is the middle, x goes to the right and y up, both to about 31. Some are drawn along
# the diagonal like a weapon, with a towards the upper right and b towards the lower right.

def tube(x, y, points, wide, narrow=None):
    """A round bar along some points, as (shade, how far along it), or None next to it."""
    best = None
    for i in range(len(points) - 1):
        (ax, ay), (bx, by) = points[i], points[i + 1]
        distance, t = segment(x, y, points[i], points[i + 1])
        along = (i + t) / (len(points) - 1)
        radius = wide + ((wide if narrow is None else narrow) - wide) * along
        if distance <= radius and (best is None or distance / radius < best[0]):
            dx, dy = x - ax - (bx - ax) * t, y - ay - (by - ay) * t
            best = distance / radius, .58 + .4 * (dy * .8 - dx * .5) / radius, along
    return best and best[1:]


def stone(x, y, cx, cy, radius, ramp="violet"):
    """A gem in a golden ring."""
    distance = hypot(x - cx, y - cy)
    if distance <= radius:
        return ramp, .6 + .34 * ((y - cy) - (x - cx)) / radius
    return ("gold", .55 + .4 * ((y - cy) - (x - cx)) / distance / 1.4) if distance <= radius + 2 else None


def icon_sword(a, b):
    if hypot(a + 36, b) <= 4.4:
        return "gold", .6 - .09 * b
    if -33 < a < -20 and abs(b) <= 2.8:
        return ("gold", .7) if (a + b * .7) % 4.4 < 1.3 else ("violet", .5 - .12 * b)
    if hypot(a + 17.5, b) <= 3.4:
        return stone(a, -b, -17.5, 0, 2.2)
    guard = a + 17.5 - abs(b) ** 1.6 * .07
    if abs(guard) <= 2.7 and abs(b) <= 13:
        return "gold", .6 + .13 * guard - .012 * b
    width = 5.6 if a < 26 else 5.6 * (40 - a) / 14
    if -16 < a < 40 and abs(b) <= width:
        return ("gold", .75) if abs(b) < 1 and a < 24 else ("steel", .86 if b < 0 else .5)
    return None


def icon_close(x, y):
    d = math.sqrt(2)
    return icon_sword((x + y) / d, (x - y) / d) or icon_sword((y - x) / d, (-x - y) / d)


def icon_range(a, b):
    if a > 30 and abs(b) <= (43 - a) * .5 and a > 30 + abs(b) * .3:
        return "steel", .85 if b < 0 else .5
    if -40 < a < -28 and 1.2 < abs(b) < 5.5 - abs(a + 34) * .3:
        return "violet", .75 - .05 * b
    limb = 17 - (b / 32) ** 2 * 26
    thick = 4.4 - 2.4 * abs(b) / 32
    if abs(b) <= 32 and abs(a - limb) <= thick * (1.3 if abs(b) > 27 else 1):
        return ("violet", .55 + .1 * (a - limb)) if abs(b) < 5.5 else ("gold", .6 + .3 * (a - limb) / thick - .006 * b)
    if abs(b) <= 1.4 and -38 < a < 34:
        return "wood", .72 - .2 * b
    return ("string", .8) if abs(a + 8) <= .8 and abs(b) <= 31 else None


def icon_trident(a, b):
    side = abs(b)
    for tip, middle in ((43, 0), (35, 13)):
        width = 3 if a < tip - 9 else 3 * (tip - a) / 9
        if 12 < a < tip and abs(side - middle) <= width:
            return ("ice", .85 if b < middle * (1 if b > 0 else -1) else .55)
        barb = tip - 9 - a
        if 0 <= barb < 5 and abs(side - middle) <= 5.4 - barb:
            return "ice", .6
    fork = tube(a, side, [(9, 0), (9, 7), (13, 13), (20, 13)], 2.8)
    if hypot(a - 9, b) <= 5.4:
        return stone(a, -b, 9, 0, 3.4)
    if fork:
        return "gold", .62 - .02 * b
    if hypot(a + 39, b) <= 3.6:
        return "gold", .6 - .1 * b
    if -39 < a < 9 and abs(b) <= 2.4:
        return ("gold", .7) if a % 12 < 3 else ("violet", .55 - .14 * b)
    return None


def icon_pickaxe(a, b):
    middle, thick = 25 - (b / 33) ** 2 * 20, 6.4 - 5 * (abs(b) / 33) ** 1.5
    if hypot(a - 25, b) <= 6.2:
        return stone(a, -b, 25, 0, 4.2)
    if abs(b) <= 33 and abs(a - middle) <= thick:
        return ("steel", .9) if a - middle > thick - 1.6 and abs(b) > 9 else ("gold", .56 + .3 * (a - middle) / thick - .005 * b)
    if hypot(a + 39, b) <= 3.8:
        return "gold", .6 - .1 * b
    if -39 < a < 20 and abs(b) <= 2.7:
        return ("gold", .7) if a % 14 < 3 else ("wood", .6 - .14 * b)
    return None


def icon_owners(x, y):
    for cx, cy, radius in ((0, 22, 4), (-14, 16, 3), (14, 16, 3), (-26, 9, 3), (26, 9, 3)):
        found = stone(x, y, cx, cy, radius - 1.4, "blood" if cx == 0 else "violet")
        if found:
            return found
    round_ = .62 - .012 * x
    bottom = -20 - 4 * math.sqrt(max(0, 1 - (x / 25) ** 2))
    if abs(x) <= 25 and bottom <= y <= bottom + 9:
        rim = min(y - bottom, bottom + 9 - y)
        jewel = stone(x, y, round(x / 12.5) * 12.5, bottom + 4.5, 1.9, "blood" if round(x / 12.5) % 2 else "violet")
        return jewel if rim >= 1.6 and jewel else ("gold", round_ + (.25 if rim < 1.6 and y > bottom + 5 else -.1))
    tips = ((-26, 6), (-20, -8), (-14, 13), (-7, -6), (0, 18), (7, -6), (14, 13), (20, -8), (26, 6))
    for (ax, ay), (bx, by) in zip(tips, tips[1:]):
        if ax <= x <= bx and bottom + 8 < y <= ay + (by - ay) * (x - ax) / (bx - ax):
            return "gold", round_ + (.2 if (x - ax < 2.4) != (ay > by) else 0)
    return None


def icon_back(x, y):
    if -30 <= x <= -9 and abs(y - 8) <= (x + 30) * .82:
        return "gold", .62 + .018 * (y - 8) - .008 * (x + 20)
    bar = tube(x, y, [(-10, 8), (6, 8), (15, 6), (21, 0), (21, -8), (15, -14), (6, -16), (-8, -16)], 5.4, 4.2)
    return stone(x, y, 21, -4, 2.4) if hypot(x - 21, y + 4) <= 3.6 else bar and ("gold", bar[0])


def icon_take(x, y):
    if hypot(x, y - 1) <= 6.6:
        return stone(x, y, 0, 1, 4.6)
    top = 20 - max(0, abs(x) - 18) ** 2 * .16
    if abs(x) > 26 or not -23 <= y <= top:
        return None
    if abs(y - 1) <= 2 or y < -19.5 or y > top - 3 or 21.5 < abs(x) or 9 < abs(x) < 13:
        return "gold", .6 + (.2 if y > 0 else 0) - .008 * x
    return "violet", (.62 if y > 1 else .42) - .006 * x + (.1 if y % 7 < 1.4 else 0)


def icon_craft(x, y):
    a, b = (x + y) / math.sqrt(2), (x - y) / math.sqrt(2)
    if 6 < a < 24 and -26 < b < -10:                                          # the head of the hammer
        return ("gold", .62 + .03 * (a - 15)) if b < -22 or b > -14 else ("violet", .55 + .03 * (a - 15))
    if 12.6 < a < 17.4 and -10 <= b < 16:
        return "wood", .6 + .12 * (a - 15)
    if -10 <= y <= -1 and (-20 <= x <= 25 or x < -20 and -1 - y <= (x + 31) * .8):
        return ("gold", .85 - .006 * x) if y > -3.4 else ("steel", .5 - .006 * x + .02 * (y + 5))
    waist = 9 + abs(y + 16) ** 1.7 * .25
    if -24 < y < -10 and abs(x - 3) <= waist:
        return "steel", .42 - .012 * (x - 3)
    if -30 <= y <= -24 and abs(x - 3) <= 21:
        return ("gold", .7 - .006 * x) if y > -26 else ("steel", .4 - .006 * x)
    return None


def icon_locked(x, y):
    ring = hypot(x, y - 6)
    if 9 <= ring <= 15.5 and y > 6 or 9 <= abs(x) <= 15.5 and -2 < y <= 6:
        middle = ring - 12.2 if y > 6 else abs(x) - 12.2
        return "steel", .72 - .13 * abs(middle) - .01 * x
    if abs(x) <= 21 and -27 <= y <= 0:
        rim = min(21 - abs(x), y + 27, -y)
        if rim < 3:
            return "gold", .6 + .012 * y + .2 - .008 * x
        if hypot(x, y + 11) <= 4 or abs(x) <= 1.8 and -21 < y < -11:
            return "black", .1
        return "blood", .62 + .012 * y - .006 * x
    return None


def icon_nobody(x, y):
    for cy in (21, -21):
        if abs(y - cy) <= 5 and abs(x) <= 27:
            return ("gold", .6 + .07 * (y - cy)) if abs(x) > 21 else ("holy", .55 + .08 * (y - cy))
    if abs(x) <= 19 and abs(y) < 17:
        if hypot(x, y + 7) <= 5.4:
            return stone(x, y, 0, -7, 3.6, "blood")
        writing = y > 0 and y % 5 < 1.6 and abs(x) < 13 - (y < 5) * 5
        return ("wood", .5) if writing else ("holy", .66 - .008 * x)
    return None


DIAGONAL = {"range": icon_range, "trident": icon_trident, "pickaxe": icon_pickaxe}
UPRIGHT = {"close": icon_close, "owners": icon_owners, "back": icon_back, "take": icon_take, "craft": icon_craft,
           "locked": icon_locked, "nobody": icon_nobody}


def button(name):
    """All pictures of a button: a light runs over it, and it sparkles."""
    def shape(u, v, p):
        x, y = u + v - SIZE / 2 + .5, u - v - SIZE / 2 + .5
        if name in DIAGONAL:
            found = DIAGONAL[name]((x + y) / math.sqrt(2), (x - y) / math.sqrt(2))
        else:
            found = UPRIGHT[name](x, y)
        if not found:
            return None
        light = wave(((u + v * .3) / SIZE - 1.6 * p) / 1.6, .07)
        return found[0], min(.99, max(0, found[1]) + .45 * light)

    def sparks(p):
        out = []
        for i in range(4):
            q = (p + noise(i + 3)) % 1
            if q < .5:
                out.append((14 + 36 * noise(i + 60), 40 * noise(i + 90) - 20, "*star" if i % 2 else "*sand", 1 - 1.6 * q))
        return out

    return [render(shape, i / FRAMES, sparks(i / FRAMES)) for i in range(FRAMES)]


def write_buttons():
    (TEXTURES / "menu").mkdir(parents=True, exist_ok=True)
    names = [*DIAGONAL, *UPRIGHT]
    with ProcessPoolExecutor() as pool:
        for name, frames in zip(names, pool.map(button, names)):
            save(f"menu/{name}", frames)
            model(f"menu/{name}", "minecraft:item/generated")
            write_json(f"assets/akashic/items/menu/{name}.json", {"model": plain(f"menu/{name}")})


def write_large_weapons():
    """Three times as large, for the finished weapon next to its recipe."""
    for name in (*SWORDS, *SCYTHES, *AXES, *SPEARS, *TRIDENTS, *PICKAXES, *BOWS):
        write_json(f"assets/akashic/models/item/large/{name}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"akashic:item/{name}{'_pair' if name in LEFT else ''}"},
            "display": {"gui": {"scale": [3, 3, 3]}}})
        write_json(f"assets/akashic/items/large/{name}.json", {"model": plain(f"large/{name}"),
                                                               "oversized_in_gui": True})


# --- Tooltips -------------------------------------------------------------------------------------------------------

def write_tooltip():
    """Three pixels around the text, then nine for the frame. The game stretches everything but the corners."""
    TOOLTIP.mkdir(parents=True, exist_ok=True)
    size, border, edge = 100, 16, 6
    ground, frame = Picture(0, 0, size, size), Picture(0, 0, size, size)
    ground.box(edge, edge, size - 2 * edge, size - 2 * edge, (14, 9, 28), .96)
    for i, color in enumerate((LINE, GOLD[4], GOLD[2], LINE)):
        for along in range(edge + i, size - edge - i):
            for x, y in ((along, edge + i), (edge + i, along)):
                frame.put(x, y, color)
            for x, y in ((along, size - 1 - edge - i), (size - 1 - edge - i, along)):
                frame.put(x, y, {GOLD[4]: GOLD[2], GOLD[2]: GOLD[3]}.get(color, color))
    for mx in (False, True):
        for my in (False, True):
            strokes = [[(9, 5.2, 1.7), (12.5, 4.6, 1.3), (17, 6, .5)]]
            strokes += [[(y, x, r) for x, y, r in stroke] for stroke in strokes]
            strokes = flipped(strokes, x=49.5) if mx else strokes
            frame.relief(flipped(strokes, y=49.5) if my else strokes)
            frame.gem(91.5 if mx else 7.5, 91.5 if my else 7.5, 3.2, 3.2)
    for name, picture in (("background", ground), ("frame", frame)):
        picture.image.save(TOOLTIP / f"menu_{name}.png", optimize=True)
        write_json(f"assets/akashic/textures/gui/sprites/tooltip/menu_{name}.png.mcmeta", {"gui": {"scaling": {
            "type": "nine_slice", "width": size, "height": size, "border": border, "stretch_inner": True}}})


def main():
    write_font()
    write_buttons()
    write_large_weapons()
    write_tooltip()


if __name__ == "__main__":
    main()
