"""
Starfall skins generator.

Every skin keeps the shape of the vanilla item or armor (read from the Minecraft client jar at build time, never stored
in the repository), gets its own colors at double resolution and its own details: bevels, runes, stars, cracks, frost,
gems and trims. Usage:

    python gen.py <minecraft-client.jar> <out-dir>

Writes textures, models, item definitions and equipment files under <out-dir>/assets/starfall, a Java table with the
skin list, and preview sheets.
"""
import colorsys, json, math, os, random, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png import read, write, hexc as C, mix

T = (0, 0, 0, 0)
WHITE = (255, 255, 255, 255)


def ramp_at(ramp, f):
    f = max(0.0, min(1.0, f)) * (len(ramp) - 1)
    i = min(int(f), len(ramp) - 2)
    return mix(ramp[i], ramp[i + 1], f - i)


def R(*hexes):
    return [C(h) for h in hexes]


# ---------------------------------------------------------------------------------------------------------------- themes
# metal: main ramp dark -> light; tip: optional second ramp (gradient towards the tip); grip: handle ramp;
# trim: guard / pommel / armor edging; gem: gem color; glow: color of runes, cracks and sparkles; pattern: details.
LEATHER = R('1a0f08', '3a2614', '5a3b22', '7a5230', '9a6c42')
DARKGRIP = R('0a0a0e', '1a1a22', '2c2c38', '42424f', '5a5a68')
GOLD = R('3a2604', '7a5410', 'c9922e', 'ffd36b', 'fff2c0')
SILVER = R('2a2e34', '5a626c', '9aa4ae', 'd8dee4', 'ffffff')
IRON = R('101012', '2a2a2e', '46464c', '6a6a72', '8e8e96')
BRONZE = R('2a1606', '5a3410', '8a5a22', 'c08a44', 'e8c080')

THEMES = {
    'starfall': dict(name='Звездопад', metal=R('141033', '2b2f8a', '3b4fd8', '6a7cff', 'b9a8ff', 'f4ecff'),
                     tip=R('1d0f3a', '4a1f8a', '8a3fd8', 'c36cff', 'ff9ef0', 'fff0fb'), grip=R('120d24', '2b1f45', '4a3570', '6b52a0', '8f74c8'),
                     trim=GOLD, gem=C('ff6be6'), glow=C('ffffff'), pattern='stars', effect='STAR'),
    'nebula': dict(name='Туманность', metal=R('1a0b24', '4a1450', '8a2a8a', 'd04fb0', 'ff8ad8', 'ffe0f6'),
                   tip=R('0f0b2a', '2a1a6a', '4a3ab0', '7a6ae0', 'b0a8ff', 'f0eeff'), grip=R('1e0f24', '3a1a40', '5a2a60', '7a3a80', '9a5aa0'),
                   trim=SILVER, gem=C('8afff0'), glow=C('ffe0ff'), pattern='stars', effect='NEBULA'),
    'emerald': dict(name='Изумруд', metal=R('021a06', '064a12', '0d8a22', '1fc23a', '6aee5a', 'd8ffb8'), grip=LEATHER,
                    trim=GOLD, gem=C('b8ff4a'), glow=C('eaffb0'), pattern='veins', effect='NATURE'),
    'jungle': dict(name='Джунгли', metal=R('14260a', '2e4f16', '4f7f22', '7fb33a', 'b8e06a', 'eaffc0'),
                   grip=R('1a1006', '3a2610', '5a4018', '7a5a26', '9a7a3a'), trim=BRONZE, gem=C('ffd84a'), glow=C('d8ff8a'), pattern='veins', effect='NATURE'),
    'flame': dict(name='Пламя', metal=R('2a0904', '7a1208', 'd8341f', 'ff6a1f', 'ffb23b', 'fff3c4'),
                  tip=R('3a1404', '9a3a08', 'ff8a1f', 'ffc23b', 'fff08a', 'ffffff'), grip=DARKGRIP, trim=IRON, gem=C('ffe066'), glow=C('ffe9a0'),
                  pattern='embers', effect='FIRE'),
    'magma': dict(name='Магма', metal=R('0a0706', '1c1512', '2e2420', '463733', '5e4a44', '7a6259'), grip=DARKGRIP,
                  trim=R('3a0a00', '8a2a04', 'ff6a00', 'ffb040', 'fff0b0'), gem=C('ff7a1f'), glow=C('ff8a1f'), pattern='cracks', effect='LAVA'),
    'frost': dict(name='Мороз', metal=R('0d1d2e', '2a6fa8', '5ab8f0', '9adcff', 'd6f4ff', 'ffffff'),
                  grip=R('0d1626', '1a283b', '2b3f5c', '45608a', '6a8ab0'), trim=SILVER, gem=C('8ff0ff'), glow=C('ffffff'), pattern='frost', effect='ICE'),
    'glacier': dict(name='Ледник', metal=R('06142e', '0f3a7a', '1f6fd0', '3fa8ff', '8fd8ff', 'e6fbff'),
                    grip=R('0a0f1e', '16223e', '22365e', '33507e', '4a6aa0'), trim=R('1a3a5a', '3a6a9a', '8ab8e0', 'd0ecff', 'ffffff'), gem=C('e6fbff'), glow=C('ffffff'),
                    pattern='crystals', effect='ICE'),
    'shadow': dict(name='Тень', metal=R('050308', '140a1e', '2a1838', '4a2a5e', '7a3ea8', 'b06ad8'), grip=DARKGRIP,
                   trim=R('101014', '24242c', '3c3c48', '5e5e6e', '8a8a9a'), gem=C('ff3b8a'), glow=C('ff4f9a'), pattern='runes', effect='SHADOW'),
    'void': dict(name='Бездна', metal=R('05000a', '140825', '26103f', '3a1a5c', '5a2a88', '8a50c0'), grip=DARKGRIP,
                 trim=R('1a0a2a', '3a1a5a', '6a2ab0', 'a860ff', 'e0c0ff'), gem=C('c070ff'), glow=C('b84dff'), pattern='voidstars', effect='VOID'),
    'solar': dict(name='Солнце', metal=R('3a1404', '8a3006', 'e06a0c', 'ffa01e', 'ffd860', 'fff6d0'),
                  tip=R('5a2a04', 'c06a10', 'ffc030', 'fff080', 'fffbe0', 'ffffff'), grip=R('1a0404', '3a0a0a', '6a1414', '8a2020', 'b03030'),
                  trim=R('6a5a3a', 'b8a880', 'fff6d6', 'ffffff', 'ffffff'), gem=C('ff2a1a'), glow=C('fffbe0'), pattern=['rays'], effect='SUN'),
    'storm': dict(name='Буря', metal=R('0a0e1e', '1a2444', '2c3e6e', '46629c', '7a96c8', 'c8dcff'), grip=R('0a0a14', '161a2e', '242c48', '343e62', '48567e'),
                  trim=R('1a2a3a', '3a5a7a', '8ab0d0', 'd8f0ff', 'ffffff'), gem=C('7ff0ff'), glow=C('6fe8ff'), pattern=['lightning'], effect='STORM'),
    'norse': dict(name='Северный', metal=R('0e1012', '22262a', '363c42', '50585e', '6e767c', '949ca0'), grip=LEATHER,
                  trim=BRONZE, gem=C('5ad1ff'), glow=C('7fdcff'), pattern=['runes', 'fuller'], effect='STEEL'),
    'crimson': dict(name='Багровый', metal=R('1a0204', '4a0a10', '8a1420', 'c42a2a', 'ff5a4a', 'ffc0b0'), grip=DARKGRIP,
                    trim=R('0a0a0a', '2a2420', '6a5030', 'c9a050', 'ffe0a0'), gem=C('ff2a2a'), glow=C('ff8070'), pattern='veins_dark', effect='BLOOD'),
    'knight': dict(name='Рыцарский', metal=R('0c1224', '1c2a4a', '34487a', '5a72a8', '9ab0d8', 'e8f0ff'),
                   grip=R('0a0e2a', '141e4a', '22306e', '33479a', '4a62c0'), trim=GOLD, gem=C('ff2a3a'), glow=C('ffffff'), pattern=['fuller', 'polish'], effect='STEEL'),
    'ocean': dict(name='Глубина', metal=R('020a24', '06204e', '0c3e7a', '146aa0', '2aa8c0', 'a8fff0'),
                  grip=R('061c24', '0c3440', '144c5c', '1e6a7a', '3a8a9a'), trim=R('3a3a44', '8a8a9a', 'e8e0f0', 'fff8ff', 'ffffff'), gem=C('fff0f8'), glow=C('c0fff4'),
                  pattern='bubbles', effect='WATER'),
    # wings only
    'demon': dict(name='Демон', metal=R('0a0204', '2a050a', '5a0a14', '8a1420', 'b8282a', 'e05040'), grip=DARKGRIP,
                  trim=R('000000', '0a0a0a', '1a1414', '2a2020', '3a2a2a'), gem=C('ff4020'), glow=C('ff6a30'), pattern='membrane', effect='FIRE'),
    'angel': dict(name='Ангел', metal=R('7a7a8a', 'a8a8b8', 'd0d0de', 'e8e8f2', 'f8f8ff', 'ffffff'), grip=LEATHER,
                  trim=GOLD, gem=C('ffe080'), glow=C('fff4c0'), pattern='feathers', effect='SUN'),
    'dragon': dict(name='Дракон', metal=R('0a1a0a', '14361a', '1f5a2a', '2f8a3a', '5ab84a', 'a0e070'), grip=DARKGRIP,
                   trim=R('1a140a', '3a2a14', '6a5020', 'a08040', 'd0b070'), gem=C('ffd040'), glow=C('d0ff80'), pattern='membrane', effect='NATURE'),
    'phoenix': dict(name='Феникс', metal=R('3a0a04', '8a1a08', 'd8401a', 'ff8a1f', 'ffc23b', 'fff3c4'),
                    tip=R('5a1a04', 'c04a08', 'ffa020', 'ffe060', 'fff8c0', 'ffffff'), grip=DARKGRIP, trim=GOLD, gem=C('ffe066'), glow=C('ffe9a0'),
                    pattern='feathers', effect='FIRE'),
}

# Which skins each kind gets, in display order. Name overrides per kind.
KINDS = {
    'sword': ['starfall', 'nebula', 'emerald', 'jungle', 'flame', 'magma', 'frost', 'glacier', 'shadow', 'void', 'solar', 'storm', 'crimson', 'knight'],
    'axe': ['norse', 'storm', 'flame', 'magma', 'frost', 'emerald', 'shadow', 'solar', 'crimson', 'knight'],
    'pickaxe': ['starfall', 'emerald', 'flame', 'magma', 'frost', 'shadow', 'solar', 'storm', 'knight'],
    'shovel': ['starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'knight'],
    'hoe': ['starfall', 'emerald', 'jungle', 'flame', 'frost', 'shadow', 'solar'],
    'spear': ['starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'storm', 'crimson', 'knight'],
    'mace': ['storm', 'norse', 'magma', 'frost', 'solar', 'shadow', 'crimson', 'void'],
    'trident': ['ocean', 'storm', 'frost', 'solar', 'shadow', 'emerald'],
    'bow': ['starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'storm', 'crimson'],
    'crossbow': ['knight', 'flame', 'frost', 'shadow', 'solar', 'storm', 'void'],
    'shield': ['knight', 'starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'norse', 'crimson'],
    'armor': ['starfall', 'nebula', 'emerald', 'flame', 'magma', 'frost', 'glacier', 'shadow', 'void', 'solar', 'storm', 'crimson', 'knight'],
    'elytra': ['demon', 'angel', 'dragon', 'phoenix', 'void', 'frost', 'starfall'],
    'totem': ['self'],
}
NAMES = {('mace', 'storm'): 'Молот бури', ('mace', 'norse'): 'Северный молот', ('axe', 'norse'): 'Северная секира',
         ('totem', 'self'): 'Мой скин', ('elytra', 'frost'): 'Ледяные', ('elytra', 'starfall'): 'Звёздные'}


# ------------------------------------------------------------------------------------------------------------ templates
class Img:
    def __init__(self, w, h, px=None):
        self.w, self.h = w, h
        self.px = px or [[T] * w for _ in range(h)]

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < self.w and 0 <= y < self.h else T

    def up(self, k=2):
        return Img(self.w * k, self.h * k, [[p for p in row for _ in range(k)] for row in self.px for _ in range(k)])

    def flip_x(self):
        return Img(self.w, self.h, [list(reversed(r)) for r in self.px])


JAR = None


def vanilla(path):
    w, h, px = read(JAR.read('assets/minecraft/textures/' + path + '.png'))
    return Img(w, h, [list(r) for r in px])


def hsv(p):
    h, s, v = colorsys.rgb_to_hsv(p[0] / 255, p[1] / 255, p[2] / 255)
    return h * 360, s, v


def lum(p):
    return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]


# classifiers: pixel (+16-space position) -> group
def cls_diamond(p, x, y):
    h, s, v = hsv(p)
    if 150 <= h <= 190 and s > 0.3 or s < 0.12: return 'metal'
    if h < 28 and s > 0.5: return 'trim'
    return 'grip'


def cls_sword(p, x, y):
    g = cls_diamond(p, x, y)
    if g != 'metal': return g
    t = (x - y + 15) / math.sqrt(2); s = (x + y - 15) / math.sqrt(2)
    if t < 3.0 or (abs(s) > 1.5 and t < 11): return 'trim'
    return 'metal'


def cls_mace(p, x, y):
    h, s, v = hsv(p)
    return 'grip' if s > 0.35 or (h > 240 and s > 0.1) else 'metal'


def cls_trident(p, x, y):
    return 'metal' if hsv(p)[1] < 0.12 else 'grip'


def cls_bow(p, x, y):
    h, s, v = hsv(p)
    if s < 0.12: return 'string'
    if 10 <= h <= 55 and s > 0.3: return 'wood'
    return 'keep'


def cls_shield(p, x, y):
    return 'trim' if hsv(p)[1] < 0.12 else 'metal'


def cls_all(p, x, y):
    return 'metal'


# ------------------------------------------------------------------------------------------------------------- painting
def recolor(src, classify, th, k=2, ramps=None, gradient='diag', tint=None):
    """Upscale a vanilla texture by k and repaint each part with the theme's ramps, keeping vanilla's light and shade."""
    ramps = ramps or {'metal': th['metal'], 'grip': th['grip'], 'trim': th['trim'], 'wood': th.get('wood', th['grip'])}
    groups = {}
    for y in range(src.h):
        for x in range(src.w):
            p = src.px[y][x]
            if p[3] < 8: continue
            groups.setdefault(classify(p, x, y), set()).add(p[:3])
    rank = {}
    for g, cols in groups.items():
        ls = sorted(set(round(lum(c)) for c in cols))
        lo, hi = ls[0], ls[-1]
        for c in cols:
            L = round(lum(c)); r = ls.index(L) / max(1, len(ls) - 1); n = (L - lo) / max(1, hi - lo)
            rank[(g, c)] = 0.5 * r + 0.5 * n if len(ls) > 1 else 0.6
    out = Img(src.w * k, src.h * k)
    gmap = [[None] * out.w for _ in range(out.h)]
    fmap = [[0.0] * out.w for _ in range(out.h)]
    for y in range(out.h):
        for x in range(out.w):
            sx, sy = x // k, y // k
            p = src.px[sy][sx]
            if p[3] < 8: continue
            g = classify(p, sx, sy); f = rank[(g, p[:3])]
            gmap[y][x] = g; fmap[y][x] = f
            if g == 'keep':
                c = p
            elif g == 'string':
                c = mix(p, tint or th['glow'], 0.35)
            else:
                ramp = ramps.get(g, th['metal'])
                c = ramp_at(ramp, f)
                if g == 'metal' and th.get('tip'):
                    t = (x - y + out.h) / (out.w + out.h) if gradient == 'diag' else 1 - y / out.h
                    t = max(0.0, min(1.0, (t - 0.35) / 0.55))
                    c = mix(c, ramp_at(th['tip'], f), t * t * (3 - 2 * t))
            out.px[y][x] = c[:3] + (p[3],)
    return out, gmap, fmap


def dist_map(gmap, group, w, h):
    """Chebyshev distance from each pixel of a group to the nearest pixel outside it."""
    INF = 99
    d = [[0 if gmap[y][x] != group else INF for x in range(w)] for y in range(h)]
    for y in range(h):
        for x in range(w):
            if d[y][x]:
                for dx, dy in ((-1, 0), (0, -1), (-1, -1), (1, -1)):
                    xx, yy = x + dx, y + dy
                    d[y][x] = min(d[y][x], (d[yy][xx] if 0 <= xx < w and 0 <= yy < h else 0) + 1)
    for y in range(h - 1, -1, -1):
        for x in range(w - 1, -1, -1):
            if d[y][x]:
                for dx, dy in ((1, 0), (0, 1), (1, 1), (-1, 1)):
                    xx, yy = x + dx, y + dy
                    d[y][x] = min(d[y][x], (d[yy][xx] if 0 <= xx < w and 0 <= yy < h else 0) + 1)
    return d


def bevel(img, gmap, fmap, groups=('metal', 'trim')):
    """Light comes from the top left: those edges get a bright line, the opposite edges a soft shadow."""
    out = [row[:] for row in img.px]
    for y in range(img.h):
        for x in range(img.w):
            g = gmap[y][x]
            if g not in groups or fmap[y][x] < 0.18: continue
            def other(xx, yy):
                return not (0 <= xx < img.w and 0 <= yy < img.h) or gmap[yy][xx] != g
            p = img.px[y][x]
            if other(x - 1, y) or other(x, y - 1):
                out[y][x] = mix(p, WHITE, 0.28)
            elif other(x + 1, y) or other(x, y + 1):
                out[y][x] = mix(p, (0, 0, 0, 255), 0.18)
    img.px = out


def walk(rng, d, x, y, n, mind=1):
    pts = [(x, y)]
    dx, dy = rng.choice(((1, 0), (-1, 0), (0, 1), (0, -1), (1, -1), (-1, 1)))
    for _ in range(n):
        if rng.random() < 0.35: dx, dy = rng.choice(((1, 0), (-1, 0), (0, 1), (0, -1), (1, -1), (-1, 1), (1, 1), (-1, -1)))
        nx, ny = x + dx, y + dy
        if not (0 <= ny < len(d) and 0 <= nx < len(d[0])) or d[ny][nx] < mind: break
        x, y = nx, ny; pts.append((x, y))
    return pts


def pattern(img, gmap, th, seed, scale=1.0, blade=False):
    rng = random.Random(seed)
    w, h = img.w, img.h
    d = dist_map(gmap, 'metal', w, h)
    cells = [(x, y) for y in range(h) for x in range(w) if d[y][x] >= 2]
    if not cells: return
    area = len(cells)
    glow = th['glow']; px = img.px
    for P in (th['pattern'] if isinstance(th['pattern'], list) else [th['pattern']]):
        if P == 'fuller' and not blade: continue  # an inlaid line only makes sense along a blade
        extra(P, img, gmap, th, rng, d, cells, area, scale, glow, px, w, h)


def extra(P, img, gmap, th, rng, d, cells, area, scale, glow, px, w, h):
    if P == 'lightning':
        # bright zig-zag bolts: white core with a glow around it
        for _ in range(max(3, int(area / 32 * scale))):
            x, y = rng.choice(cells)
            pts = [(x, y)]
            steps = rng.randint(6, 12)
            dirs = ((1, -1), (1, 0)) if rng.random() < 0.5 else ((-1, 1), (0, 1))
            for k in range(steps):
                dx, dy = dirs[(k // rng.randint(1, 2)) % 2]
                if rng.random() < 0.25: dx, dy = dy, dx
                nx, ny = x + dx, y + dy
                if not (0 <= ny < h and 0 <= nx < w) or gmap[ny][nx] != 'metal': break
                x, y = nx, ny; pts.append((x, y))
            for (a, b) in pts:
                for ex, ey in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    xx, yy = a + ex, b + ey
                    if 0 <= yy < h and 0 <= xx < w and gmap[yy][xx] == 'metal' and (xx, yy) not in pts:
                        px[yy][xx] = mix(px[yy][xx], glow, 0.55)
            for (a, b) in pts:
                px[b][a] = mix(glow, WHITE, 0.75)
        return
    if P == 'fuller':
        # an inlaid line of the trim metal along the middle of the blade (local maxima of the distance to the edge)
        for y in range(h):
            for x in range(w):
                if d[y][x] >= 2 and all(d[y + j][x + i] <= d[y][x] for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1)) if 0 <= y + j < h and 0 <= x + i < w):
                    px[y][x] = ramp_at(th['trim'], 0.8 if (x + y) % 3 else 0.55)
        return
    if P == 'rays':
        for x, y in cells:
            if (x + y) % 6 == 0: px[y][x] = mix(px[y][x], glow, 0.7)
            elif (x + y) % 6 == 1: px[y][x] = mix(px[y][x], glow, 0.3)
        for x, y in rng.sample(cells, max(1, area // 70)):
            px[y][x] = WHITE
        return
    if P in ('stars', 'voidstars', 'embers', 'bubbles'):
        n = max(2, int(area * (0.05 if P != 'bubbles' else 0.03)))
        for x, y in rng.sample(cells, min(n, area)):
            px[y][x] = mix(px[y][x], glow if P != 'embers' else rng.choice((glow, th['tip'][3] if th.get('tip') else glow)), 0.55 + rng.random() * 0.4)
        big = [(x, y) for x, y in cells if d[y][x] >= 3]
        for x, y in rng.sample(big, min(len(big), max(1, int(area / 140 * scale)))):
            px[y][x] = WHITE if P != 'voidstars' else mix(glow, WHITE, 0.5)
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                px[y + dy][x + dx] = mix(px[y + dy][x + dx], glow, 0.75)
    elif P in ('veins', 'veins_dark'):
        col = th['metal'][1] if P == 'veins_dark' else mix(th['metal'][1], th['metal'][2], 0.3)
        for _ in range(max(2, int(area / 70 * scale))):
            x, y = rng.choice(cells)
            for (a, b) in walk(rng, d, x, y, rng.randint(4, 9), 2):
                px[b][a] = mix(px[b][a], col, 0.7)
        for x, y in rng.sample(cells, max(1, area // 60)):
            px[y][x] = mix(px[y][x], glow, 0.6)
    elif P == 'cracks':
        for _ in range(max(3, int(area / 45 * scale))):
            x, y = rng.choice(cells)
            for i, (a, b) in enumerate(walk(rng, d, x, y, rng.randint(5, 12), 1)):
                px[b][a] = mix(glow, (255, 230, 150, 255), 0.4 if i % 3 == 0 else 0.0)
    elif P in ('frost', 'crystals'):
        edge = [(x, y) for y in range(h) for x in range(w) if d[y][x] in (1, 2) and gmap[y][x] == 'metal']
        for x, y in edge:
            if rng.random() < (0.45 if P == 'frost' else 0.25): px[y][x] = mix(px[y][x], WHITE, 0.55)
        for x, y in rng.sample(cells, min(area, max(1, int(area / 90 * scale)))):
            px[y][x] = WHITE
            for dx, dy in (((1, 0), (-1, 0), (0, 1), (0, -1)) if P == 'frost' else ((1, -1), (-1, 1))):
                px[y + dy][x + dx] = mix(px[y + dy][x + dx], WHITE, 0.6)
    elif P in ('runes', 'runes_dim'):
        a = 0.9 if P == 'runes' else 0.55
        chosen = []
        deep = [c for c in cells if d[c[1]][c[0]] >= 2]
        rng.shuffle(deep)
        for x, y in deep:
            if all(abs(x - u) + abs(y - v) > 6 for u, v in chosen):
                chosen.append((x, y))
            if len(chosen) >= max(2, int(area / 55 * scale)): break
        for x, y in chosen:
            shape = rng.choice((((0, 0), (0, 1), (1, 0)), ((0, 0), (1, 1), (0, 1)), ((0, 0), (1, 0), (1, 1)), ((0, 0), (0, 1)), ((0, 0), (1, 1))))
            for dx, dy in shape:
                xx, yy = x + dx, y + dy
                if 0 <= yy < h and 0 <= xx < w and gmap[yy][xx] == 'metal':
                    px[yy][xx] = mix(px[yy][xx], glow, a)
    elif P == 'polish':
        for x, y in cells:
            if (x + y) % 9 == 0 and d[y][x] >= 2: px[y][x] = mix(px[y][x], WHITE, 0.35)
    elif P == 'feathers':
        for y in range(h):
            for x in range(w):
                if gmap[y][x] == 'metal' and ((y + x // 2) % 5 == 0):
                    px[y][x] = mix(px[y][x], th['metal'][1], 0.45)
    elif P == 'membrane':
        pass  # handled by wings()


def gem(img, cx, cy, th, r=1):
    """A small faceted gem (r=1: 2x2, r=2: diamond of 3 rows)."""
    g = th['gem']
    pts = [(0, 0), (1, 0), (0, 1), (1, 1)] if r == 1 else [(0, -1), (-1, 0), (0, 0), (1, 0), (0, 1)]
    for dx, dy in pts:
        x, y = cx + dx, cy + dy
        if 0 <= x < img.w and 0 <= y < img.h and img.px[y][x][3]:
            img.px[y][x] = mix(g, (0, 0, 0, 255), 0.25) if dx + dy > 0 else g
    if 0 <= cy < img.h and 0 <= cx < img.w and img.px[cy][cx][3]:
        img.px[cy][cx] = mix(g, WHITE, 0.6)


def finish(img, gmap, fmap, th, seed, scale=1.0, groups=('metal', 'trim'), blade=False):
    bevel(img, gmap, fmap, groups)
    pattern(img, gmap, th, seed, scale, blade)
    return img


# ------------------------------------------------------------------------------------------------------------- per kind
TOOL_TEMPLATE = {'sword': 'diamond_sword', 'axe': 'diamond_axe', 'pickaxe': 'diamond_pickaxe', 'shovel': 'diamond_shovel', 'hoe': 'diamond_hoe'}


def make_tool(kind, tid, th):
    cls = cls_sword if kind == 'sword' else cls_diamond
    img, g, f = recolor(vanilla('item/' + TOOL_TEMPLATE[kind]), cls, th)
    finish(img, g, f, th, kind + tid, blade=kind == 'sword')
    if kind == 'sword': gem(img, 10, 20, th)
    return img


def make_mace(tid, th):
    img, g, f = recolor(vanilla('item/mace'), cls_mace, th)
    return finish(img, g, f, th, 'mace' + tid, 1.4)


def make_trident(tid, th):
    img, g, f = recolor(vanilla('item/trident'), cls_trident, th)
    return finish(img, g, f, th, 'trident' + tid)


def make_spear(tid, th):
    a, g, f = recolor(vanilla('item/diamond_spear'), cls_diamond, th)
    finish(a, g, f, th, 'spear' + tid, blade=True)
    b, g, f = recolor(vanilla('item/diamond_spear_in_hand'), cls_diamond, th, gradient='anti')
    finish(b, g, f, th, 'spearh' + tid, blade=True)
    return a, b


def bow_ramps(th):
    return {'wood': th['metal'] if th['pattern'] in ('polish',) else th['grip'] if th['grip'] not in (LEATHER, DARKGRIP) else th['metal'],
            'metal': th['metal'], 'grip': th['grip'], 'trim': th['trim']}


def make_frames(names, tid, th, seed):
    out = {}
    for n in names:
        img, g, f = recolor(vanilla('item/' + n), cls_bow, th, ramps=bow_ramps(th))
        bevel(img, g, f, ('wood',))
        out[n] = img
    return out


SHIELD_GROUPS = ('metal', 'trim')


def make_shield(tid, th):
    img, g, f = recolor(vanilla('entity/shield_base_nopattern'), cls_shield, th)
    finish(img, g, f, th, 'shield' + tid, 0.5)
    # emblem on the front face: vanilla front face is at (1,1) 12x22 -> (2,2) 24x44 at 2x
    cx, cy = 14, 24
    for y in range(cy - 9, cy + 10):
        for x in range(cx - 9, cx + 10):
            m = abs(x - cx) + abs(y - cy) * 0.8
            if m <= 5.2:
                img.px[y][x] = ramp_at([mix(th['gem'], (0, 0, 0, 255), 0.45), th['gem'], mix(th['gem'], WHITE, 0.5)], 1 - m / 5.2 + (0.25 if x < cx else 0))
            elif 6.2 <= m <= 7.6:
                img.px[y][x] = ramp_at(th['trim'], 0.8 if x + y < cx + cy else 0.45)
            elif 7.6 < m <= 8.4:
                img.px[y][x] = ramp_at(th['trim'], 0.1)
    return img


def make_armor(tid, th):
    seed = 'armor' + tid
    imgs = {}
    for layer in ('humanoid', 'humanoid_leggings'):
        img, g, f = recolor(vanilla(f'entity/equipment/{layer}/diamond'), cls_all, th, gradient='vert')
        bevel(img, g, f)
        pattern(img, g, th, seed + layer, 0.6)
        # trim along every open edge, like a rim of a different metal
        out = [r[:] for r in img.px]
        for y in range(img.h):
            for x in range(img.w):
                if not img.px[y][x][3]: continue
                if not img.get(x, y + 1)[3] or not img.get(x, y - 1)[3]:
                    out[y][x] = ramp_at(th['trim'], 0.8 if not img.get(x, y - 1)[3] else 0.5)
        img.px = out
        if layer == 'humanoid':
            gem(img, 48, 51, th, 2)    # chest
            gem(img, 24, 19, th, 1)    # forehead
        imgs[layer] = img
    return imgs


def make_wings(tid, th):
    img, g, f = recolor(vanilla('entity/equipment/wings/elytra'), cls_all, th, gradient='vert')
    rng = random.Random('wings' + tid)
    if th['pattern'] == 'membrane':
        # bones fan out from the shoulder (top left of the wing face, (34,2) -> (68,4) at 2x)
        ox, oy = 69, 4
        angles = [math.radians(a) for a in (12, 38, 62, 84)]
        for y in range(img.h):
            for x in range(img.w):
                if not img.px[y][x][3]: continue
                dx, dy = x - ox, y - oy
                r = math.hypot(dx, dy); a = math.atan2(dy, dx)
                near = min(abs(a - b) for b in angles) * max(r, 1)
                if near < 1.1:
                    img.px[y][x] = ramp_at(th['trim'], 0.9 - min(r, 40) / 60)
                elif near < 2.0:
                    img.px[y][x] = mix(img.px[y][x], (0, 0, 0, 255), 0.25)
        # scalloped trailing edge between the bones
        for x in range(img.w):
            col = [y for y in range(img.h) if img.px[y][x][3]]
            if not col or x < 68: continue
            bottom = max(col)
            a = math.atan2(bottom - oy, x - ox)
            gap = min(abs(a - b) for b in angles)
            cut = int(gap * 9)
            for y in range(bottom - min(cut, 5) + 1, bottom + 1):
                img.px[y][x] = T
    else:
        pattern(img, g, th, 'wings' + tid, 0.8)
        for y in range(img.h):
            for x in range(img.w):
                if img.px[y][x][3] and (y // 2 + x // 3) % 4 == 0:
                    img.px[y][x] = mix(img.px[y][x], th['metal'][1], 0.35)
    bevel(img, g, f)
    icon, g2, f2 = recolor(vanilla('item/elytra'), cls_all, th)
    finish(icon, g2, f2, th, 'wingicon' + tid, 0.6)
    broken, g3, f3 = recolor(vanilla('item/elytra_broken'), cls_all, th)
    bevel(broken, g3, f3)
    return img, icon, broken


def make_totem_placeholder(back=False):
    """A plain 32x32 figure (front or back); the mod paints the player's own skin over it at runtime."""
    img = Img(32, 32)
    body = C('8a8a96'); dark = C('4a4a56'); face = C('6a6a76') if back else C('c8b8a0')
    for y in range(32):
        for x in range(32):
            c = None
            if 12 <= x <= 19 and y <= 7: c = face if not back and 1 <= y <= 6 and 13 <= x <= 18 else dark
            elif 12 <= x <= 19 and 8 <= y <= 19: c = body
            elif (8 <= x <= 11 or 20 <= x <= 23) and 8 <= y <= 19: c = body if y < 17 else face
            elif 12 <= x <= 19 and 20 <= y <= 31: c = dark
            if c: img.px[y][x] = c
    return img


def write_totem_model(js, key):
    """Two sided: the front of the skin on one side, its back on the other (a generated item shows one picture twice)."""
    t = 'starfall:item/skin/' + key
    js({'gui_light': 'front', 'textures': {'front': t, 'back': t + '_back', 'particle': t},
        'elements': [{'from': [0, 0, 7.5], 'to': [16, 16, 8.5], 'faces': {
            'south': {'uv': [0, 0, 16, 16], 'texture': '#front'}, 'north': {'uv': [0, 0, 16, 16], 'texture': '#back'}}}],
        'display': {'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]},
                    'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [1, 1, 1]},
                    'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [0.55, 0.55, 0.55]},
                    'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
                    'fixed': {'rotation': [0, 180, 0], 'scale': [1, 1, 1]}}}, f'models/item/skin/{key}.json')


# ------------------------------------------------------------------------------------------------------------- writing
def main():
    global JAR
    JAR = zipfile.ZipFile(sys.argv[1])
    out = sys.argv[2]
    A = os.path.join(out, 'assets', 'starfall')

    def save(img, rel):
        p = os.path.join(A, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        write(p, img.w, img.h, img.px)

    def js(obj, rel):
        p = os.path.join(A, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'w', encoding='utf-8', newline='\n') as fh:
            json.dump(obj, fh, indent=2)

    def tex(key):
        return 'starfall:item/skin/' + key

    def model(key, parent, texture=None, extra=None):
        m = {'parent': parent, 'textures': {'layer0': tex(texture or key)}}
        if extra: m.update(extra)
        js(m, f'models/item/skin/{key}.json')

    def simple_item(key, mid=None):
        js({'model': {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + (mid or key)}}, f'items/skin/{key}.json')

    previews = {}
    for kind, ids in KINDS.items():
        for tid in ids:
            th = THEMES.get(tid)
            key = f'{kind}_{tid}'
            if kind in TOOL_TEMPLATE:
                img = make_tool(kind, tid, th); save(img, f'textures/item/skin/{key}.png')
                model(key, 'minecraft:item/handheld'); simple_item(key); previews[key] = img
            elif kind == 'mace':
                img = make_mace(tid, th); save(img, f'textures/item/skin/{key}.png')
                model(key, 'minecraft:item/handheld_mace'); simple_item(key); previews[key] = img
            elif kind in ('spear', 'trident'):
                if kind == 'spear':
                    icon, hand = make_spear(tid, th)
                    swap = 1.95
                else:
                    icon = make_trident(tid, th); hand = icon.flip_x(); swap = 1.0
                save(icon, f'textures/item/skin/{key}.png'); save(hand, f'textures/item/skin/{key}_in_hand.png')
                model(key, 'minecraft:item/generated'); model(key + '_in_hand', 'minecraft:item/spear_in_hand')
                item = {'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context',
                                  'cases': [{'when': ['gui', 'ground', 'fixed', 'on_shelf'], 'model': {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + key}}],
                                  'fallback': {'type': 'minecraft:model', 'model': f'starfall:item/skin/{key}_in_hand'}}}
                if swap != 1.0: item['swap_animation_scale'] = swap
                js(item, f'items/skin/{key}.json'); previews[key] = icon
            elif kind == 'bow':
                fr = make_frames(['bow', 'bow_pulling_0', 'bow_pulling_1', 'bow_pulling_2'], tid, th, key)
                for n, img in fr.items():
                    k2 = key + n[3:]
                    save(img, f'textures/item/skin/{k2}.png')
                    model(k2, 'minecraft:item/bow')
                m = lambda s: {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + key + s}
                js({'model': {'type': 'minecraft:condition', 'property': 'minecraft:using_item', 'on_false': m(''),
                              'on_true': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'scale': 0.05,
                                          'entries': [{'threshold': 0.65, 'model': m('_pulling_1')}, {'threshold': 0.9, 'model': m('_pulling_2')}],
                                          'fallback': m('_pulling_0')}}}, f'items/skin/{key}.json')
                previews[key] = fr['bow']
            elif kind == 'crossbow':
                fr = make_frames(['crossbow_standby', 'crossbow_pulling_0', 'crossbow_pulling_1', 'crossbow_pulling_2', 'crossbow_arrow', 'crossbow_firework'], tid, th, key)
                for n, img in fr.items():
                    k2 = key + n[8:].replace('_standby', '')
                    save(img, f'textures/item/skin/{k2}.png')
                    model(k2, 'minecraft:item/crossbow')
                m = lambda s: {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + key + s}
                js({'model': {'type': 'minecraft:select', 'property': 'minecraft:charge_type',
                              'cases': [{'when': 'arrow', 'model': m('_arrow')}, {'when': 'rocket', 'model': m('_firework')}],
                              'fallback': {'type': 'minecraft:condition', 'property': 'minecraft:using_item', 'on_false': m(''),
                                           'on_true': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:crossbow/pull',
                                                       'entries': [{'threshold': 0.58, 'model': m('_pulling_1')}, {'threshold': 1.0, 'model': m('_pulling_2')}],
                                                       'fallback': m('_pulling_0')}}}}, f'items/skin/{key}.json')
                previews[key] = fr['crossbow_standby']
            elif kind == 'shield':
                img = make_shield(tid, th); save(img, f'textures/item/skin/{key}.png')
                write_shield_models(js, key)
                previews[key] = img
            elif kind == 'armor':
                imgs = make_armor(tid, th)
                for layer, img in imgs.items():
                    save(img, f'textures/entity/equipment/{layer}/skin_{tid}.png')
                js({'layers': {'humanoid': [{'texture': f'starfall:skin_{tid}'}], 'humanoid_leggings': [{'texture': f'starfall:skin_{tid}'}]}}, f'equipment/skin_{tid}.json')
                previews[key] = imgs['humanoid']
            elif kind == 'elytra':
                wing, icon, broken = make_wings(tid, th)
                save(wing, f'textures/entity/equipment/wings/wings_{tid}.png')
                js({'layers': {'wings': [{'texture': f'starfall:wings_{tid}'}]}}, f'equipment/wings_{tid}.json')
                save(icon, f'textures/item/skin/{key}.png'); save(broken, f'textures/item/skin/{key}_broken.png')
                model(key, 'minecraft:item/generated'); model(key + '_broken', 'minecraft:item/generated')
                js({'model': {'type': 'minecraft:condition', 'property': 'minecraft:broken',
                              'on_false': {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + key},
                              'on_true': {'type': 'minecraft:model', 'model': f'starfall:item/skin/{key}_broken'}}}, f'items/skin/{key}.json')
                previews[key] = wing
            elif kind == 'totem':
                img = make_totem_placeholder(); save(img, f'textures/item/skin/{key}.png')
                save(make_totem_placeholder(True), f'textures/item/skin/{key}_back.png')
                write_totem_model(js, key); simple_item(key); previews[key] = img
    write_java(out)
    write_previews(out, previews)
    print(len(previews), 'skins')


def write_shield_models(js, key):
    t = 'starfall:item/skin/' + key
    u = lambda x0, y0, x1, y1: [x0 / 4, y0 / 4, x1 / 4, y1 / 4]   # 64x64 layout of the shield texture, in model units
    plate = {'from': [2, -3, 9], 'to': [14, 19, 10], 'faces': {
        'south': {'uv': u(1, 1, 13, 23), 'texture': '#0'}, 'north': {'uv': u(14, 1, 26, 23), 'texture': '#0'},
        'east': {'uv': u(0, 1, 1, 23), 'texture': '#0'}, 'west': {'uv': u(13, 1, 14, 23), 'texture': '#0'},
        'up': {'uv': u(1, 0, 13, 1), 'texture': '#0'}, 'down': {'uv': u(13, 0, 25, 1), 'texture': '#0'}}}
    handle = {'from': [7, 5, 3], 'to': [9, 11, 9], 'faces': {f: {'uv': u(26, 6, 32, 12) if f in ('east', 'west') else u(32, 6, 34, 12) if f in ('north', 'south') else u(32, 0, 34, 6), 'texture': '#0'}
                                                            for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
    base = {'gui_light': 'front', 'textures': {'0': t, 'particle': t}, 'elements': [plate, handle]}
    hold = dict(base, display={
        'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [10, 6, -4], 'scale': [1, 1, 1]},
        'thirdperson_lefthand': {'rotation': [0, 90, 0], 'translation': [10, 6, 12], 'scale': [1, 1, 1]},
        'firstperson_righthand': {'rotation': [0, 180, 5], 'translation': [-10, 2, -10], 'scale': [1.25, 1.25, 1.25]},
        'firstperson_lefthand': {'rotation': [0, 180, 5], 'translation': [10, 0, -10], 'scale': [1.25, 1.25, 1.25]},
        'gui': {'rotation': [15, -25, -5], 'translation': [2, 3, 0], 'scale': [0.65, 0.65, 0.65]},
        'fixed': {'rotation': [0, 180, 0], 'translation': [-4.5, 4.5, -5], 'scale': [0.55, 0.55, 0.55]},
        'on_shelf': {'rotation': [0, 0, 0], 'translation': [11, 18.5, 8.7], 'scale': [1.4, 1.4, 1.4]},
        'ground': {'rotation': [0, 0, 0], 'translation': [2, 4, 2], 'scale': [0.25, 0.25, 0.25]}})
    block = dict(base, display={
        'thirdperson_righthand': {'rotation': [45, 155, 0], 'translation': [-3.49, 11, -2], 'scale': [1, 1, 1]},
        'thirdperson_lefthand': {'rotation': [45, 155, 0], 'translation': [11.51, 7, 2.5], 'scale': [1, 1, 1]},
        'firstperson_righthand': {'rotation': [0, 180, -5], 'translation': [-15, 5, -11], 'scale': [1.25, 1.25, 1.25]},
        'firstperson_lefthand': {'rotation': [0, 180, -5], 'translation': [5, 5, -11], 'scale': [1.25, 1.25, 1.25]},
        'gui': {'rotation': [15, -25, -5], 'translation': [2, 3, 0], 'scale': [0.65, 0.65, 0.65]}})
    js(hold, f'models/item/skin/{key}.json')
    js(block, f'models/item/skin/{key}_blocking.json')
    js({'model': {'type': 'minecraft:condition', 'property': 'minecraft:using_item',
                  'on_false': {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + key},
                  'on_true': {'type': 'minecraft:model', 'model': f'starfall:item/skin/{key}_blocking'}}}, f'items/skin/{key}.json')


def write_java(out):
    def jstr(s): return '"' + s.replace('"', '\\"') + '"'
    lines = ['package dev.starfall.client.skins;', '', '// Generated by tools/skins/gen.py, do not edit by hand.', 'final class SkinData {',
             '\tprivate SkinData() {', '\t}', '']
    lines.append('\t/** kind -> skin ids, in display order. */')
    lines.append('\tstatic final java.util.Map<String, String[]> IDS = java.util.Map.ofEntries(')
    lines.append(',\n'.join(f'\t\tjava.util.Map.entry({jstr(k)}, new String[]{{{", ".join(jstr(t) for t in v)}}})' for k, v in KINDS.items()) + ');')
    lines.append('')
    lines.append('\t/** "kind/id" or "id" -> Russian name (translated through L.t). */')
    names = {t: th['name'] for t, th in THEMES.items()}
    names['self'] = 'Мой скин'
    ent = [f'\t\tjava.util.Map.entry({jstr(k)}, {jstr(v)})' for k, v in names.items()]
    ent += [f'\t\tjava.util.Map.entry({jstr(k + "/" + t)}, {jstr(v)})' for (k, t), v in NAMES.items()]
    lines.append('\tstatic final java.util.Map<String, String> NAMES = java.util.Map.ofEntries(\n' + ',\n'.join(ent) + ');')
    lines.append('')
    lines.append('\t/** id -> effect name (SkinEffects.Effect). */')
    ent = [f'\t\tjava.util.Map.entry({jstr(t)}, {jstr(th["effect"])})' for t, th in THEMES.items()]
    lines.append('\tstatic final java.util.Map<String, String> EFFECTS = java.util.Map.ofEntries(\n' + ',\n'.join(ent) + ');')
    lines.append('}')
    os.makedirs(os.path.join(out, 'java'), exist_ok=True)
    with open(os.path.join(out, 'java', 'SkinData.java'), 'w', encoding='utf-8', newline='\n') as fh:
        fh.write('\n'.join(lines) + '\n')


def write_previews(out, previews):
    bg = (44, 44, 54, 255)
    for name, keys in (('weapons', [k for k in previews if not k.startswith(('armor', 'elytra', 'shield'))]),
                       ('armor', [k for k in previews if k.startswith(('armor', 'elytra', 'shield'))])):
        if not keys: continue
        cell = 140 if name == 'armor' else 100
        cols = 10 if name == 'weapons' else 5
        rows = (len(keys) + cols - 1) // cols
        sheet = [[bg] * (cols * cell) for _ in range(rows * cell)]
        for i, k in enumerate(keys):
            img = previews[k]
            s = max(1, (cell - 8) // max(img.w, img.h))
            ox, oy = (i % cols) * cell + 4, (i // cols) * cell + 4
            for y in range(img.h):
                for x in range(img.w):
                    p = img.px[y][x]
                    if p[3] < 128: continue
                    for yy in range(s):
                        row = sheet[oy + y * s + yy]
                        for xx in range(s): row[ox + x * s + xx] = p[:3] + (255,)
        write(os.path.join(out, f'_preview_{name}.png'), len(sheet[0]), len(sheet), sheet)


if __name__ == '__main__':
    main()
