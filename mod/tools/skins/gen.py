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
    # skins with a shape of their own
    'dagger': dict(name='Ядовитый кинжал', metal=R('0c1410', '1e2a24', '34463c', '566a5c', '8aa08e', 'd0e8d4'), grip=R('0a0610', '1a1024', '2c1c3c', '42305a', '5a4878'),
                   trim=SILVER, gem=C('7cff3a'), glow=C('7cff3a'), pattern=['runes'], effect='POISON'),
    'claymore': dict(name='Двуручник', metal=R('14161a', '343a42', '5a626c', '8a94a0', 'c0c8d0', 'f4f8fc'), grip=R('1a0606', '3a0c0c', '5a1614', '7a2420', '9a3a30'),
                     trim=R('0e0e10', '26262a', '44444a', '6a6a72', '96969e'), gem=C('ff8a1f'), glow=C('ffa040'), pattern=['runes', 'fuller'], effect='FIRE'),
    'katana': dict(name='Катана', metal=R('1a1c22', '3a3e48', '6a707c', 'a8b0ba', 'dce2e8', 'ffffff'), grip=R('0a0a0e', '2a0a10', '6a1420', 'c02a30', 'f0e8e0'),
                   trim=R('060606', '141414', '24242a', '3a3a42', '56565e'), accent=GOLD, gem=C('ff2a3a'), glow=C('ffffff'), pattern=[], effect='SAKURA'),
    'jarl': dict(name='Секира ярла', metal=R('0a1014', '1a242c', '2a3844', '42566a', '6a8296', 'b0c8d8'), wood=R('1a0e06', '3a2410', '5a3a1c', '7a5228', '9a6c3a'),
                 grip=LEATHER, trim=BRONZE, gem=C('5ad1ff'), glow=C('7fe8ff'), pattern=['runes'], effect='ICE'),
    'thunder': dict(name='Гром', metal=R('06080e', '121826', '1e2638', '2e3a52', '46546e', '6a7a96'), wood=R('0a0a0e', '1a1a22', '2c2c38', '42424f', '5a5a68'),
                    grip=LEATHER, trim=R('1a2a3a', '3a5a7a', '8ab0d0', 'd8f0ff', 'ffffff'), gem=C('7ff0ff'), glow=C('6fe8ff'), pattern=['lightning'], effect='STORM'),
    'morning': dict(name='Моргенштерн', metal=R('0a0a0c', '1e1e24', '34343c', '50505a', '74747e', 'a0a0aa'), wood=R('1a0f08', '2e1a0e', '4a2c18', '64402a', '7e563a'),
                    grip=DARKGRIP, trim=R('1a0204', '4a0a10', '8a1420', 'c42a2a', 'ff6a5a'), gem=C('ff2a2a'), glow=C('ff5a4a'), pattern='polish', effect='BLOOD'),
    'longbow': dict(name='Длинный лук', metal=GOLD, wood=R('2a1606', '5a3410', '8a5a22', 'b8843c', 'e0b870'), grip=LEATHER,
                    trim=GOLD, gem=C('5cff9d'), glow=C('e8ffd0'), pattern='polish', effect='NATURE'),
    'bone': dict(name='Костяной лук', metal=R('3a3428', '6a6050', 'a89c84', 'd8ccb0', 'f4ecd8'), wood=R('3a3428', '6a6050', 'a89c84', 'd8ccb0', 'f4ecd8'), grip=DARKGRIP,
                 trim=R('1a1814', '4a4438', '8a8070', 'd0c8b0', 'f8f0e0'), gem=C('ff3030'), glow=C('ff3a2a'), pattern='polish', effect='BONE'),
    'living': dict(name='Живой арбалет', metal=R('1a0410', '4a0a24', '8a1a3a', 'c43a5a', 'f07a8a'), wood=R('1a0410', '4a0a24', '8a1a3a', 'c43a5a', 'f07a8a'),
                   grip=R('0a0206', '2a0812', '4a1020', '6a1a30', '8a2a40'), trim=R('3a3428', '6a6050', 'a89c84', 'd8ccb0', 'f4ecd8'), gem=C('ffd030'), glow=C('b8ff3a'),
                   pattern='veins', effect='BIO'),
    'scope': dict(name='Арбалет с прицелом', metal=R('1a1a1e', '3a3a44', '6a6a78', '9a9aa8', 'c4c4d0', 'ececf4'), wood=R('101014', '22222a', '363640', '4c4c58', '686876'),
                  grip=DARKGRIP, trim=R('3a1404', '8a3a08', 'e07010', 'ff9a30', 'ffd080'), gem=C('ff2020'), glow=C('ff3030'), pattern='polish', effect='SCOPE'),
    'coral': dict(name='Коралловый', metal=R('3a0a14', '8a1a30', 'e04a50', 'ff8a6a', 'ffc8a0', 'fff0e0'), grip=R('061c24', '0c3440', '144c5c', '1e6a7a', '3a8a9a'),
                  trim=SILVER, gem=C('fff0f8'), glow=C('e0fffa'), pattern='bubbles', effect='WATER'),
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
    'sword': ['katana', 'claymore', 'dagger', 'starfall', 'nebula', 'emerald', 'jungle', 'flame', 'magma', 'frost', 'glacier', 'shadow', 'void', 'solar', 'storm', 'crimson', 'knight'],
    'axe': ['jarl', 'norse', 'storm', 'flame', 'magma', 'frost', 'emerald', 'shadow', 'solar', 'crimson', 'knight'],
    'pickaxe': ['starfall', 'emerald', 'flame', 'magma', 'frost', 'shadow', 'solar', 'storm', 'knight'],
    'shovel': ['starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'knight'],
    'hoe': ['starfall', 'emerald', 'jungle', 'flame', 'frost', 'shadow', 'solar'],
    'spear': ['starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'storm', 'crimson', 'knight'],
    'mace': ['thunder', 'morning', 'storm', 'norse', 'magma', 'frost', 'solar', 'shadow', 'crimson', 'void'],
    'trident': ['coral', 'thunder', 'ocean', 'storm', 'frost', 'solar', 'shadow', 'emerald'],
    'bow': ['longbow', 'bone', 'starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'storm', 'crimson'],
    'crossbow': ['living', 'scope', 'knight', 'flame', 'frost', 'shadow', 'solar', 'storm', 'void'],
    'shield': ['knight', 'starfall', 'emerald', 'flame', 'frost', 'shadow', 'solar', 'norse', 'crimson'],
    'armor': ['starfall', 'nebula', 'emerald', 'flame', 'magma', 'frost', 'glacier', 'shadow', 'void', 'solar', 'storm', 'crimson', 'knight'],
    'elytra': ['demon', 'angel', 'dragon', 'phoenix', 'void', 'frost', 'starfall'],
    'totem': ['self'],
}
NAMES = {('mace', 'storm'): 'Молот бури', ('mace', 'norse'): 'Северный молот', ('axe', 'norse'): 'Северная секира',
         ('totem', 'self'): 'Мой скин', ('elytra', 'frost'): 'Ледяные', ('mace', 'thunder'): 'Громовой молот', ('trident', 'thunder'): 'Громовой трезубец', ('elytra', 'starfall'): 'Звёздные'}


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


def flip_all(img):
    out = img.flip_x()
    if getattr(img, 'base', None): out.base = [list(reversed(r)) for r in img.base]
    if getattr(img, 'gmap', None): out.gmap = [list(reversed(r)) for r in img.gmap]
    return out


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
    img.base = [r[:] for r in img.px]   # before the details: animation fades them in and out
    img.gmap = gmap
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
    if 'wood' in th:
        return {'wood': th['wood'], 'metal': th['metal'], 'grip': th['grip'], 'trim': th['trim']}
    return {'wood': th['metal'] if th['pattern'] in ('polish',) else th['grip'] if th['grip'] not in (LEATHER, DARKGRIP) else th['metal'],
            'metal': th['metal'], 'grip': th['grip'], 'trim': th['trim']}


def make_frames(names, tid, th, seed):
    out = {}
    for n in names:
        img, g, f = recolor(vanilla('item/' + n), cls_bow, th, ramps=bow_ramps(th))
        bevel(img, g, f, ('wood',))
        img.gmap = g
        if tid in ('longbow', 'bone'): bow_decorate(img, g, th, tid, n)
        if tid in ('living', 'scope'): crossbow_decorate(img, g, th, tid, n)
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


def emblem(img, cx, cy, th):
    """A small badge on the chest: a ring of trim with the gem inside."""
    for dy in range(-3, 4):
        for dx in range(-3, 4):
            m = abs(dx) + abs(dy)
            x, y = cx + dx, cy + dy
            if not (0 <= x < img.w and 0 <= y < img.h) or not img.px[y][x][3]: continue
            if m == 3: img.px[y][x] = ramp_at(th['trim'], 0.9 if dy < 0 or (dy == 0 and dx < 0) else 0.45)[:3] + (255,)
            elif m == 4 and abs(dx) < 3 and abs(dy) < 3: img.px[y][x] = mix(img.px[y][x], (0, 0, 0, 255), 0.35)
            elif m <= 2: img.px[y][x] = ramp_at(th['metal'], 0.15)[:3] + (255,)
    gem(img, cx, cy, th, 2)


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
            emblem(img, 48, 51, th)    # chest
            gem(img, 24, 19, th, 1)    # forehead
        imgs[layer] = img
    return imgs


# Base parts of a 64x64 skin: (u, v, w, h, d) in skin pixels; the outer layer of each part sits elsewhere.
SKIN_PARTS = {
    'head': ((0, 0, 8, 8, 8), (32, 0)), 'body': ((16, 16, 8, 12, 4), (16, 32)),
    'right_arm': ((40, 16, 4, 12, 4), (40, 32)), 'left_arm': ((32, 48, 4, 12, 4), (48, 48)),
    'right_leg': ((0, 16, 4, 12, 4), (0, 32)), 'left_leg': ((16, 48, 4, 12, 4), (0, 48)),
}


def make_totem_placeholder():
    """A plain 64x64 skin; the mod copies the player's own skin over it at runtime."""
    img = Img(64, 64)
    cols = {'head': C('c8b8a0'), 'body': C('5a7aa8'), 'right_arm': C('c8b8a0'), 'left_arm': C('c8b8a0'), 'right_leg': C('3a3a6a'), 'left_leg': C('3a3a6a')}
    for name, ((u, v, w, h, d), _) in SKIN_PARTS.items():
        for y in range(v, v + d + h):
            for x in range(u, u + 2 * (d + w)):
                if y < v + d and not (u + d <= x < u + d + 2 * w): continue
                img.px[y][x] = mix(cols[name], (0, 0, 0, 255), 0.2 if (x + y) % 2 else 0.0)
    return img


def box(x0, y0, z0, w, h, d, u, v, sw, sh, sd, grow=0.0):
    """A cuboid textured like a player model part. Model units, the skin sprite is 64 px = 16 units wide."""
    q = lambda a, b, c, e: [a / 4, b / 4, c / 4, e / 4]
    return {'from': [round(x0 - grow, 4), round(y0 - grow, 4), round(z0 - grow, 4)],
            'to': [round(x0 + w + grow, 4), round(y0 + h + grow, 4), round(z0 + d + grow, 4)],
            'faces': {
                'south': {'uv': q(u + sd, v + sd, u + sd + sw, v + sd + sh), 'texture': '#skin'},
                'north': {'uv': q(u + 2 * sd + sw, v + sd, u + 2 * sd + 2 * sw, v + sd + sh), 'texture': '#skin'},
                'west': {'uv': q(u, v + sd, u + sd, v + sd + sh), 'texture': '#skin'},
                'east': {'uv': q(u + sd + sw, v + sd, u + 2 * sd + sw, v + sd + sh), 'texture': '#skin'},
                'up': {'uv': q(u + sd, v, u + sd + sw, v + sd), 'texture': '#skin'},
                'down': {'uv': q(u + sd + sw, v + sd, u + sd + 2 * sw, v), 'texture': '#skin'}}}


def write_totem_model(js, key, slim=False):
    """The totem as a small 3D player: head, body, arms and legs from the player's skin, with its outer layer.
    Half a model unit per skin pixel, so the whole figure is 16 units tall. It faces south (the front of an item)."""
    t = 'starfall:item/skin/' + key + '_skin'
    aw = 3 if slim else 4
    S = 0.5
    # where each part goes: x0 (left edge, the player's right side is -x), y0, z0 in model units
    place = {'head': (6, 12, 6), 'body': (6, 6, 7), 'right_leg': (6, 0, 7), 'left_leg': (8, 0, 7),
             'right_arm': (6 - aw * S, 6, 7), 'left_arm': (10, 6, 7)}
    els = []
    for layer in (0, 1):
        for name, ((u, v, w, h, d), (ou, ov)) in SKIN_PARTS.items():
            if 'arm' in name: w = aw
            x0, y0, z0 = place[name]
            uu, vv = (u, v) if layer == 0 else (ou, ov)
            grow = 0 if layer == 0 else (0.25 if name == 'head' else 0.13)
            els.append(box(x0, y0, z0, w * S, h * S, d * S, uu, vv, w, h, d, grow))
    hand = lambda r: {'rotation': r, 'translation': [0, 3, 1], 'scale': [0.55, 0.55, 0.55]}
    js({'textures': {'skin': t, 'particle': t}, 'elements': els,
        'display': {'gui': {'rotation': [15, -30, 0], 'translation': [0, 0, 0], 'scale': [0.92, 0.92, 0.92]},
                    'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.45, 0.45, 0.45]},
                    'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [0.75, 0.75, 0.75]},
                    'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [1, 1, 1]},
                    'thirdperson_righthand': hand([0, 0, 0]), 'thirdperson_lefthand': hand([0, 0, 0]),
                    'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
                    'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]}}},
       f'models/item/skin/{key}{"_slim" if slim else ""}.json')


# ------------------------------------------------------------------------------------------------------------- writing
# ------------------------------------------------------------------------------------------------------------ own shapes
# Skins with a silhouette of their own (a dagger, a greatsword, a bearded axe, a war hammer...). They are drawn from
# simple parts in item space (16 units, y down): u runs along the handle from the grip towards the top right corner,
# v goes across it, v > 0 is the upper left side (the lit side, like vanilla items).
SQ = 1 / math.sqrt(2)


class Shape:
    def __init__(self, grip):
        self.G = grip
        self.parts = []
        self.gems = []

    def uv(self, x, y):
        dx, dy = x - self.G[0], y - self.G[1]
        return (dx - dy) * SQ, (-dx - dy) * SQ

    def xy(self, u, v):
        return self.G[0] + (u - v) * SQ, self.G[1] - (u + v) * SQ

    def add(self, group, fn):
        self.parts.append((group, fn))
        return self


def p_blade(u0, u1, w0, w1, tip=0.0, curve=0.0, hamon=False):
    def f(u, v):
        if not (u0 <= u <= u1): return None
        t = (u - u0) / (u1 - u0)
        hw = w0 + (w1 - w0) * t
        if tip and u > u1 - tip: hw *= (u1 - u) / tip
        if hw <= 0.05: return None
        s = (v - curve * t * t) / hw
        if abs(s) > 1: return None
        if hamon and s > 0.05 + 0.2 * math.sin(u * 2.4): return 0.93
        if s > 0.6: return 0.95
        if s < -0.65: return 0.3
        return 0.58 + 0.2 * s
    return f


def p_bar(u0, u1, hw, wrap=0.0, diamond=False):
    def f(u, v):
        if not (u0 <= u <= u1 and abs(v) <= hw): return None
        if diamond:
            a, b = int(math.floor(u * 1.6 + v * 1.3)), int(math.floor(u * 1.6 - v * 1.3))
            return 0.9 if (a + b) % 2 == 0 else 0.22
        base = 0.55 + 0.25 * v / hw
        if wrap and int((u - u0) * wrap) % 2: base -= 0.22
        return base
    return f


def p_disc(uc, vc, r):
    def f(u, v):
        if math.hypot(u - uc, v - vc) > r: return None
        return 0.55 + 0.35 * (v - vc) / r
    return f


def p_guard(u0, u1, hw, sweep=0.0):
    def f(u, v):
        s = v / hw
        if abs(s) > 1: return None
        uu = u - sweep * s * s
        if not (u0 <= uu <= u1): return None
        if abs(s) > 0.85 and abs(uu - (u0 + u1) / 2) > (u1 - u0) * 0.3: return None  # rounded ends
        return 0.55 + 0.3 * s
    return f


def p_poly(pts, lit=True, f0=0.42, f1=0.84):
    vs = [p[1] for p in pts]
    lo, hi = min(vs), max(vs)

    def f(u, v):
        inside = False
        for i in range(len(pts)):
            (a1, b1), (a2, b2) = pts[i], pts[(i + 1) % len(pts)]
            if (b1 > v) != (b2 > v) and u < a1 + (v - b1) * (a2 - a1) / (b2 - b1):
                inside = not inside
        if not inside: return None
        return f0 + (f1 - f0) * (v - lo) / max(hi - lo, 1e-6) if lit else 0.6
    return f


def p_rect(u0, u1, v0, v1, cut=0.0, f0=0.42, f1=0.84):
    return p_poly(f0=f0, f1=f1, pts=[(u0 + cut, v0), (u1 - cut, v0), (u1, v0 + cut), (u1, v1 - cut), (u1 - cut, v1), (u0 + cut, v1), (u0, v1 - cut), (u0, v0 + cut)])


def render(S, th, k=2):
    """Rasterize a Shape at k x 16 pixels with the theme's ramps and a dark outline, like a vanilla item."""
    W = 16 * k
    ramps = {'metal': th['metal'], 'grip': th['grip'], 'trim': th['trim'], 'wood': th.get('wood', th['grip']),
             'accent': th.get('accent', GOLD), 'glow': [mix(th['glow'], (0, 0, 0, 255), 0.45), th['glow'], mix(th['glow'], WHITE, 0.7)],
             'gem': [mix(th['gem'], (0, 0, 0, 255), 0.5), th['gem'], mix(th['gem'], WHITE, 0.6)]}
    img = Img(W, W)
    gmap = [[None] * W for _ in range(W)]
    fmap = [[0.0] * W for _ in range(W)]
    umap = [[0.0] * W for _ in range(W)]
    for y in range(W):
        for x in range(W):
            u, v = S.uv((x + .5) / k, (y + .5) / k)
            g = f = None
            for grp, fn in S.parts:
                r = fn(u, v)
                if r is not None: g, f = grp, r
            if g is not None:
                gmap[y][x], fmap[y][x], umap[y][x] = g, f, u
    for y in range(W):
        for x in range(W):
            if gmap[y][x] is None: continue
            if any(not (0 <= x + dx < W and 0 <= y + dy < W) or gmap[y + dy][x + dx] is None for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                fmap[y][x] = 0.04
    for y in range(W):
        for x in range(W):
            g = gmap[y][x]
            if g is None: continue
            f = fmap[y][x]
            ramp = ramps[g]
            if f <= 0.05:
                c = mix(ramp[0], (0, 0, 0, 255), 0.35)
            else:
                c = ramp_at(ramp, f)
                if g == 'metal' and th.get('tip'):
                    t = max(0.0, min(1.0, (umap[y][x] / 19 - 0.35) / 0.55))
                    c = mix(c, ramp_at(th['tip'], f), t * t * (3 - 2 * t))
            img.px[y][x] = c[:3] + (255,)
    for (u, v, r) in S.gems:
        x, y = S.xy(u, v)
        gem(img, int(x * k) - (1 if r == 1 else 0), int(y * k) - (1 if r == 1 else 0), th, r)
    return img, gmap, fmap


def bright_edge(img, gmap, fmap, S, cond, color, k=2):
    """The cutting edge: metal pixels next to the outline where cond(u, v) holds get a bright line."""
    W = img.w
    out = [r[:] for r in img.px]
    for y in range(W):
        for x in range(W):
            if gmap[y][x] != 'metal' or fmap[y][x] <= 0.05: continue
            u, v = S.uv((x + .5) / k, (y + .5) / k)
            if not cond(u, v): continue
            if any(0 <= x + dx < W and 0 <= y + dy < W and (gmap[y + dy][x + dx] is None or fmap[y + dy][x + dx] <= 0.05) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out[y][x] = color[:3] + (255,)
                fmap[y][x] = 0.97
    img.px = out


def shape_dagger():
    S = Shape((3.6, 12.4))
    S.add('trim', p_disc(-0.9, 0, 1.05))
    S.add('grip', p_bar(-0.3, 2.6, 0.72, wrap=1.6))
    S.add('trim', p_guard(2.6, 3.5, 2.9, sweep=0.9))
    S.add('metal', p_blade(3.5, 12.4, 1.45, 0.95, tip=3.6))
    S.gems.append((3.05, 0, 1))
    return S


def shape_claymore():
    S = Shape((2.0, 14.0))
    S.add('trim', p_disc(-1.0, 0, 1.25))
    S.add('grip', p_bar(-0.3, 3.7, 0.85, wrap=1.4))
    S.add('trim', p_guard(3.7, 4.9, 4.4, sweep=1.2))
    S.add('metal', p_blade(4.9, 19.4, 2.05, 1.55, tip=2.8))
    S.gems.append((4.3, 0, 2))
    return S


def shape_katana():
    S = Shape((2.3, 13.7))
    S.add('trim', p_disc(-0.6, 0, 0.95))
    S.add('grip', p_bar(-0.3, 4.0, 0.85, diamond=True))
    S.add('trim', p_disc(4.55, 0, 1.75))
    S.add('accent', p_bar(4.7, 5.45, 0.95))
    S.add('metal', p_blade(5.4, 19.3, 1.05, 0.8, tip=2.4, curve=0.9, hamon=True))
    return S


def shape_jarl_axe():
    S = Shape((2.4, 13.6))
    S.add('wood', p_bar(-0.4, 14.6, 0.78))
    S.add('grip', p_bar(0.0, 3.4, 0.84, wrap=1.8))
    S.add('grip', p_bar(6.4, 7.4, 0.84))
    S.add('trim', p_disc(-0.9, 0, 0.95))
    S.add('trim', p_bar(14.2, 14.9, 0.98))
    S.add('metal', p_poly([(13.3, 1.0), (13.7, 3.0), (13.7, 5.2), (12.7, 6.2), (11.0, 6.8), (8.8, 6.6), (6.6, 5.8), (7.2, 4.6), (8.6, 3.2), (9.3, 1.0)], f0=0.25, f1=0.62))
    S.add('metal', p_poly([(10.4, -1.0), (12.6, -1.0), (12.0, -2.8), (11.0, -2.8)], f0=0.2, f1=0.45))
    S.add('trim', p_rect(10.2, 13.0, -1.05, 1.05, 0.3))
    S.add('glow', p_poly([(8.4, 4.9), (12.7, 4.6), (12.7, 4.05), (8.6, 4.35)]))
    S.add('glow', p_poly([(10.9, 2.0), (11.6, 2.7), (10.9, 3.4), (10.2, 2.7)]))
    return S


def shape_hammer():
    S = Shape((2.2, 13.8))
    S.add('wood', p_bar(-0.4, 12.0, 0.8))
    S.add('grip', p_bar(0.0, 3.8, 0.86, wrap=1.8))
    S.add('trim', p_disc(-0.9, 0, 1.0))
    S.add('metal', p_rect(10.2, 14.6, -4.3, 4.3, 0.8, f0=0.3, f1=0.7))
    S.add('trim', p_rect(10.2, 14.6, 3.3, 4.3, 0.6))
    S.add('trim', p_rect(10.2, 14.6, -4.3, -3.3, 0.6))
    S.add('trim', p_rect(11.6, 13.2, -0.8, 0.8, 0.3))
    for side in (1, -1):   # a lightning bolt on each half of the head
        S.add('glow', p_poly([(13.9, side * 1.4), (12.2, side * 2.3), (12.9, side * 2.4), (10.9, side * 3.2), (12.6, side * 2.0), (11.9, side * 1.9)]))
    S.gems.append((12.4, 0, 2))
    return S


def shape_morningstar():
    S = Shape((2.2, 13.8))
    S.add('wood', p_bar(-0.4, 10.6, 0.75))
    S.add('grip', p_bar(0.0, 3.6, 0.82, wrap=1.8))
    S.add('trim', p_disc(-0.9, 0, 0.95))
    S.add('trim', p_bar(9.9, 10.7, 1.05))
    for i in range(8):
        a = math.radians(22.5 + i * 45)
        cu, cv = math.cos(a), math.sin(a)
        pu, pv = -cv, cu
        S.add('trim', p_poly([(13.0 + cu * 2.3 + pu * 0.85, cv * 2.3 + pv * 0.85), (13.0 + cu * 4.3, cv * 4.3), (13.0 + cu * 2.3 - pu * 0.85, cv * 2.3 - pv * 0.85)]))
    S.add('metal', p_disc(13.0, 0, 2.9))
    return S


SHAPES = {'dagger': shape_dagger, 'claymore': shape_claymore, 'katana': shape_katana, 'jarl': shape_jarl_axe,
          'thunder': shape_hammer, 'morning': shape_morningstar}
# how much bigger the model is in hand (1 = vanilla size); the grip stays in the hand
GIANT = {('sword', 'claymore'): 1.28, ('axe', 'jarl'): 1.22, ('mace', 'thunder'): 1.12, ('mace', 'morning'): 1.1,
         ('bow', 'longbow'): 1.35, ('crossbow', 'scope'): 1.08}


def make_shape(kind, tid, th):
    S = SHAPES[tid]()
    img, g, f = render(S, th)
    for y in range(img.h):   # glowing parts start dark: the animation lights them up and dims them again
        for x in range(img.w):
            if g[y][x] == 'glow': f[y][x] = 0.0
    if tid == 'jarl':
        bright_edge(img, g, f, S, lambda u, v: v > 4.4, mix(th['glow'], WHITE, 0.5))
    elif tid in ('dagger', 'claymore'):
        bright_edge(img, g, f, S, lambda u, v: True, mix(th['glow'], WHITE, 0.35) if tid == 'dagger' else ramp_at(th['metal'], 1.0))
    finish(img, g, f, th, kind + tid, 1.0, blade=kind == 'sword')
    for y in range(img.h):
        for x in range(img.w):
            if g[y][x] == 'glow': img.base[y][x] = ramp_at(th['metal'], 0.12)[:3] + (255,)
    for (u, v, r) in S.gems:  # gems again on top of the pattern
        x, y = S.xy(u, v)
        gem(img, int(x * 2) - (1 if r == 1 else 0), int(y * 2) - (1 if r == 1 else 0), th, r)
    return img


# ------------------------------------------------------------------------------------------------- display (giant ones)
def rxyz(rx, ry, rz, v):
    rx, ry, rz = map(math.radians, (rx, ry, rz))
    x, y, z = v
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    return x, y, z


def vanilla_display(name):
    """The display block of a vanilla item model, following parents."""
    disp = {}
    while name:
        m = json.loads(JAR.read(f'assets/minecraft/models/{name}.json'))
        for k2, v in m.get('display', {}).items(): disp.setdefault(k2, v)
        p = m.get('parent', '')
        name = p.replace('minecraft:', '') if p.startswith(('item/', 'minecraft:item/')) else None
    return disp


def giant_display(parent, k0, grip):
    """Scales the in-hand model by k around the grip point (item pixels, y down), so the hand still holds the grip.
    In first person it grows half as much, so it doesn't cover the view."""
    disp = vanilla_display(parent)
    gx, gy = grip[0] / 16 - 0.5, (16 - grip[1]) / 16 - 0.5
    out = {}
    for key, e in disp.items():
        if not key.startswith(('thirdperson', 'firstperson')): continue
        k = k0 if key.startswith('third') else 1 + (k0 - 1) * 0.5
        rot = e.get('rotation', [0, 0, 0]); tr = e.get('translation', [0, 0, 0]); sc = e.get('scale', [1, 1, 1])
        d = rxyz(*rot, (gx * sc[0] * (k - 1), gy * sc[1] * (k - 1), 0))
        out[key] = {'rotation': rot, 'translation': [round(tr[i] - d[i] * 16, 3) for i in range(3)], 'scale': [round(s * k, 3) for s in sc]}
    return out


# --------------------------------------------------------------------------------------------------- bows, crossbows
def wood_pixels(gmap):
    return [(x, y) for y in range(len(gmap)) for x in range(len(gmap[0])) if gmap[y][x] == 'wood']


def paint(img, x, y, c):
    if 0 <= x < img.w and 0 <= y < img.h: img.px[y][x] = c[:3] + (255,)


def bow_decorate(img, gmap, th, style, frame):
    Wp = wood_pixels(gmap)
    if not Wp: return
    t1 = max(Wp, key=lambda p: (p[0] - p[1], -p[1]))   # top right end
    t2 = min(Wp, key=lambda p: (p[0] - p[1], -p[0]))   # bottom left end
    m = min(p[0] + p[1] for p in Wp)
    mid = [p for p in Wp if p[0] + p[1] <= m + 2]
    gx = sum(p[0] for p in mid) / len(mid); gy = sum(p[1] for p in mid) / len(mid)
    if style == 'longbow':
        for (x, y) in Wp:
            if math.hypot(x - gx, y - gy) < 3.6:
                img.px[y][x] = ramp_at(th['grip'], 0.35 if (x + y) % 3 == 0 else 0.7)[:3] + (255,)
            for t in (t1, t2):
                if math.hypot(x - t[0], y - t[1]) < 3.2:
                    img.px[y][x] = ramp_at(th['trim'], 0.85 if (x - y) % 2 else 0.6)[:3] + (255,)
        # leaf blades past both ends
        for t, (dx, dy) in ((t1, (1, -1)), (t2, (-1, 1))):
            for i in range(1, 5):
                for w in (-1, 0, 1) if i in (2, 3) else (0,):
                    paint(img, t[0] + dx * i + w, t[1] + dy * i + w, ramp_at(th['trim'], 0.95 if w == 0 else 0.55))
        gem(img, int(gx) - 1, int(gy) - 1, th, 1)
    elif style == 'bone':
        # joints along the limbs
        dist = {}
        start = min(Wp, key=lambda p: math.hypot(p[0] - gx, p[1] - gy))
        q = [start]; dist[start] = 0
        Ws = set(Wp)
        while q:
            p = q.pop(0)
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                n = (p[0] + dx, p[1] + dy)
                if n in Ws and n not in dist:
                    dist[n] = dist[p] + 1; q.append(n)
        for p, d in dist.items():
            if d % 6 == 5: img.px[p[1]][p[0]] = mix(img.px[p[1]][p[0]], (0, 0, 0, 255), 0.45)
        # horns past both ends, curling outwards
        for t, dirs in ((t1, ((1, -1), (1, -1), (1, 0), (1, 0), (1, 1))), (t2, ((-1, 1), (-1, 1), (0, 1), (0, 1), (1, 1)))):
            x, y = t
            for i, (dx, dy) in enumerate(dirs):
                x += dx; y += dy
                paint(img, x, y, ramp_at(th['trim'], 0.8 - i * 0.16))
                if i < 2: paint(img, x - dy, y + dx, ramp_at(th['trim'], 0.4))
        # a small skull on the grip; its eyes glow
        sk = ['.###.', '#####', '#.#.#', '.###.', '.#.#.']
        x0, y0 = int(gx) - 2, int(gy) - 2
        img.base = [r[:] for r in img.px]
        for j, row in enumerate(sk):
            for i, ch in enumerate(row):
                if ch == '#': paint(img, x0 + i, y0 + j, ramp_at(th['trim'], 0.9 if j < 2 else 0.7))
                elif ch == '.' and j == 2: paint(img, x0 + i, y0 + j, (20, 8, 8, 255))
        img.base = [r[:] for r in img.px]
        for i in (1, 3): paint(img, x0 + i, y0 + 2, th['glow'])


SCOPE_AT = []


def crossbow_decorate(img, gmap, th, style, frame):
    Wp = wood_pixels(gmap)
    if not Wp: return
    if style == 'living':
        # the iron parts become bone, spines grow out of the flesh, glowing veins run through it and an eye looks at you
        for y in range(img.h):
            for x in range(img.w):
                if gmap[y][x] == 'keep':
                    img.px[y][x] = ramp_at(th['trim'], lum(img.px[y][x]) / 255 * 1.1)[:3] + (255,)
        rng = random.Random('living' + frame)
        Ws = set(Wp)
        for (x, y) in Wp:
            if (x * 3 + y * 5) % 11 == 0 and (x + 1, y - 1) not in Ws and 0 <= x + 1 < img.w and 0 <= y - 1 < img.h and img.px[y - 1][x + 1][3] == 0:
                paint(img, x + 1, y - 1, ramp_at(th['trim'], 0.9))
        # the eye sits on the stock: the wood pixels furthest down right
        sx = sorted(Wp, key=lambda p: p[0] + p[1])
        stock = sx[len(sx) * 2 // 3:]
        cx = int(sum(p[0] for p in stock) / len(stock)) - 3; cy = int(sum(p[1] for p in stock) / len(stock)) - 2
        eye = ['.oooo.', 'oyyKyo', 'oyKKyo', '.oooo.']
        img.eye = []
        for j, row in enumerate(eye):
            for i, ch in enumerate(row):
                c = {'o': ramp_at(th['grip'], 0.1), 'y': th['gem'], 'K': (8, 4, 4, 255)}.get(ch)
                if c:
                    paint(img, cx + i, cy + j, c)
                    lid = ramp_at(th['wood'], 0.1 if j == 2 else 0.5) if ch != 'o' else c
                    img.eye.append((cx + i, cy + j, lid))
        img.base = [r[:] for r in img.px]
        d = dist_map(gmap, 'wood', img.w, img.h)
        inner = [p for p in Wp if d[p[1]][p[0]] >= 2]
        for _ in range(5):
            if not inner: break
            x, y = rng.choice(inner)
            for (a, b) in walk(rng, d, x, y, rng.randint(4, 8), 2):
                img.px[b][a] = mix(th['glow'], img.px[b][a], 0.25)
        img.base_eye = True
    elif style == 'scope':
        for y in range(img.h):
            for x in range(img.w):
                if gmap[y][x] == 'keep':
                    img.px[y][x] = ramp_at(th['trim'], lum(img.px[y][x]) / 255 * 1.2)[:3] + (255,)
        # the scope lies along the stock, a bit above it (measured on the first frame, kept for the others)
        if frame != 'crossbow_standby' and SCOPE_AT: Wp = SCOPE_AT[0]
        else: SCOPE_AT[:] = [Wp]
        sx = sorted(Wp, key=lambda p: p[0] + p[1])
        stock = sx[len(sx) // 3:]
        mx = sum(p[0] for p in stock) / len(stock); my = sum(p[1] for p in stock) / len(stock)
        cxx = sum((p[0] - mx) ** 2 for p in stock); cyy = sum((p[1] - my) ** 2 for p in stock); cxy = sum((p[0] - mx) * (p[1] - my) for p in stock)
        ang = 0.5 * math.atan2(2 * cxy, cxx - cyy)
        ax, ay = math.cos(ang), math.sin(ang)
        if ax < 0: ax, ay = -ax, -ay
        nx, ny = ay, -ax          # perpendicular towards the upper right
        if nx - ny < 0: nx, ny = -nx, -ny
        ox, oy = mx + nx * 4.2, my + ny * 4.2
        L = 7
        for t in range(-L, L + 1):
            for w in (-2, -1, 0, 1, 2):
                x = int(round(ox + ax * t + nx * w)); y = int(round(oy + ay * t + ny * w))
                edge = abs(w) == 2 or abs(t) == L
                ring = abs(t) in (L - 2, 2 - L)
                c = (10, 10, 12, 255) if edge else ramp_at(th['trim'], 0.7) if ring else ramp_at(th['metal'], 0.9 if w > 0 else 0.6 if w == 0 else 0.35)
                paint(img, x, y, c)
        for t in (-4, 4):   # mounts
            for s in (2.5, 3.5):
                paint(img, int(round(ox + ax * t - nx * s)), int(round(oy + ay * t - ny * s)), ramp_at(th['trim'], 0.5))
        img.base = [r[:] for r in img.px]
        for w in (-1, 0, 1):   # the lens at the front (towards the prod, up left)
            x = int(round(ox - ax * L + nx * w)); y = int(round(oy - ay * L + ny * w))
            paint(img, x, y, mix(th['glow'], WHITE, 0.3) if w == 1 else th['glow'])


# ---------------------------------------------------------------------------------------------------------- tridents
def trident_decorate(img, gmap, th, style):
    rng = random.Random('trident' + style)
    if style == 'coral':
        base = getattr(img, 'base', None)
        metal = [(x, y) for y in range(img.h) for x in range(img.w) if gmap[y][x] == 'metal']
        tops = [p for p in metal if p[0] - p[1] > 2]
        for _ in range(9):
            x, y = rng.choice(tops)
            dx, dy = rng.choice(((1, -1), (-1, -1), (1, 0), (0, -1)))
            for i in range(rng.randint(2, 4)):
                x += dx; y += dy
                if not (0 <= x < img.w and 0 <= y < img.h) or img.px[y][x][3]: break
                paint(img, x, y, ramp_at(th['metal'], 0.85 - i * 0.12))
                if base: base[y][x] = img.px[y][x]
                if rng.random() < 0.4: dx, dy = rng.choice(((1, -1), (-1, -1), (0, -1)))
    elif style == 'thunder':
        img.base = [r[:] for r in img.px]
        metal = [(x, y) for y in range(img.h) for x in range(img.w) if gmap[y][x] == 'metal' and x - y > 6]
        for _ in range(6):
            x, y = rng.choice(metal)
            for i in range(rng.randint(3, 6)):
                x += rng.choice((1, 1, 0)); y -= rng.choice((1, 1, 0)) if rng.random() < 0.6 else -1
                if not (0 <= x < img.w and 0 <= y < img.h): break
                if img.px[y][x][3] == 0: paint(img, x, y, mix(th['glow'], WHITE, 0.5 if i < 2 else 0.1))


# -------------------------------------------------------------------------------------------------------------- wings
def wing_face(th, tid, style):
    """One wing as seen from behind: 20 x 40 pixels, x = 0 at the spine, y = 0 at the shoulder."""
    img = Img(20, 40)
    g = [[None] * 20 for _ in range(40)]
    rng = random.Random('wing' + tid)
    if style == 'membrane':
        ends = [(0, 19), (2, 23), (7, 31), (13, 37), (19, 39)]
        bottom = [0] * 20
        for (x1, y1), (x2, y2) in zip(ends, ends[1:]):
            for x in range(x1, x2 + 1):
                t = (x - x1) / max(1, x2 - x1)
                bottom[x] = int(y1 + (y2 - y1) * t - 3.2 * math.sin(math.pi * t))
        for x in range(20):
            for y in range(0, bottom[x] + 1):
                f = 0.62 - 0.32 * y / 40 + rng.uniform(-0.03, 0.03)
                img.px[y][x] = ramp_at(th['metal'], f)[:3] + (255,); g[y][x] = 'metal'
        wrist = (19, 1)
        for (ex, ey) in ends[1:]:
            n = max(abs(ex - wrist[0]), abs(ey - wrist[1]))
            for i in range(n + 1):
                x = round(wrist[0] + (ex - wrist[0]) * i / n); y = round(wrist[1] + (ey - wrist[1]) * i / n)
                if 0 <= y < 40 and 0 <= x < 20 and g[y][x]:
                    img.px[y][x] = ramp_at(th['trim'], 0.75 - 0.4 * i / n)[:3] + (255,); g[y][x] = 'trim'
                    if x - 1 >= 0 and g[y][x - 1] == 'metal': img.px[y][x - 1] = mix(img.px[y][x - 1], (0, 0, 0, 255), 0.3)
        for x in range(20):
            for y in (0, 1, 2):
                img.px[y][x] = ramp_at(th['trim'], 0.9 - y * 0.25 - x * 0.01)[:3] + (255,); g[y][x] = 'trim'
        for (x, y) in ((19, 0), (18, 0), (19, 3), (18, 4)):
            img.px[y][x] = mix(th['glow'], WHITE, 0.3)[:3] + (255,)
    else:
        pointed = th['pattern'] in ('frost', 'crystals') or tid == 'frost'
        lengths = [25, 29, 33, 37, 40]
        tip = th.get('tip')
        for i, L in enumerate(lengths):
            for lx in range(4):
                x = i * 4 + lx
                end = L - (abs(lx - 1.5) * 2.2 if pointed else (1 if lx in (0, 3) else 0))
                for y in range(8, int(end)):
                    f = 0.72 - 0.3 * (y - 8) / 32
                    if lx == 3: f -= 0.28
                    elif lx == 1: f += 0.18
                    c = ramp_at(th['metal'], f)
                    if tip and y > end * 0.55: c = mix(c, ramp_at(tip, f), min(1.0, (y - end * 0.55) / (end * 0.3)))
                    img.px[y][x] = c[:3] + (255,); g[y][x] = 'metal'
        # coverts: rows of round little feathers over the top of the primaries
        for y in range(0, 15):
            for x in range(20):
                row = y // 4; xx = (x + (row % 2) * 2) % 4; yy = y % 4
                if y >= 12 and (xx in (0, 3)) and yy == 3: continue
                f = 0.86 - yy * 0.07 - (0.25 if xx == 3 else 0) - row * 0.03
                img.px[y][x] = ramp_at(th['metal'], f)[:3] + (255,); g[y][x] = 'metal'
        for x in range(20):
            for y in (0, 1):
                img.px[y][x] = ramp_at(th['trim'], 0.95 - y * 0.3)[:3] + (255,); g[y][x] = 'trim'
    if th['pattern'] not in ('membrane', 'feathers'):
        pattern(img, g, th, 'wingface' + tid, 0.7)
    # the arm rises from the shoulder to the wing tip: columns near the spine start lower, so the top is an arch
    out = Img(20, 40)
    for x in range(20):
        drop = round(6 * (1 - x / 19) ** 1.6)
        for y in range(40 - drop):
            out.px[y + drop][x] = img.px[y][x]
    for x in (18, 19):   # the wrist sticks out a little above the arch
        out.px[0][x] = ramp_at(th['trim'], 0.95)[:3] + (255,)
    return out


def make_wings(tid, th):
    style = 'membrane' if th['pattern'] == 'membrane' else 'feathers'
    face = wing_face(th, tid, style)
    img = Img(128, 64)
    for y in range(40):
        for x in range(20):
            img.px[4 + y][72 + x] = face.px[y][x]          # one face only: a second one floats under the wing like a shadow
    icon, g2, f2 = recolor(vanilla('item/elytra'), cls_all, th)
    finish(icon, g2, f2, th, 'wingicon' + tid, 0.6)
    broken, g3, f3 = recolor(vanilla('item/elytra_broken'), cls_all, th)
    bevel(broken, g3, f3)
    return img, icon, broken


# ---------------------------------------------------------------------------------------------------------- animation
# Animated item textures (a .mcmeta next to the png): runes and veins pulse, stars twinkle, lightning flickers,
# polished metal gets a light sheen running over it now and then.
ANIM = {'storm': 'flicker', 'thunder': 'flicker', 'flame': 'pulse', 'magma': 'pulse', 'shadow': 'pulse', 'norse': 'pulse',
        'jarl': 'pulse', 'claymore': 'pulse', 'dagger': 'pulse', 'bone': 'pulse', 'scope': 'pulse', 'living': 'blink',
        'starfall': 'twinkle', 'nebula': 'twinkle', 'void': 'twinkle', 'ocean': 'twinkle', 'coral': 'twinkle',
        'solar': 'sheen', 'knight': 'sheen', 'frost': 'sheen', 'glacier': 'sheen', 'emerald': 'sheen', 'katana': 'sheen',
        'longbow': 'sheen', 'morning': 'sheen'}


def components(pts):
    left = set(pts); out = []
    while left:
        p = left.pop(); comp = [p]; q = [p]
        while q:
            x, y = q.pop()
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    n = (x + dx, y + dy)
                    if n in left: left.remove(n); comp.append(n); q.append(n)
        out.append(comp)
    return out


def animate(img, mode, seed):
    rng = random.Random('anim' + seed)
    W, H = img.w, img.h
    fin = img.px
    base = getattr(img, 'base', None) or fin
    gm = getattr(img, 'gmap', None)
    if mode == 'sheen':
        mask = [(x, y) for y in range(H) for x in range(W) if fin[y][x][3] and (gm is None or gm[y][x] in ('metal', 'wood', 'trim'))]
        frames = []
        for i in range(30):
            fr = [r[:] for r in fin]
            p = -6 + i * 3.4
            if i < 22:
                for (x, y) in mask:
                    dd = abs(x + y - p)
                    if dd < 1.3: fr[y][x] = mix(fr[y][x], WHITE, 0.5)
                    elif dd < 2.6: fr[y][x] = mix(fr[y][x], WHITE, 0.2)
            frames.append(fr)
        return frames, 2, False
    diff = [(x, y) for y in range(H) for x in range(W) if fin[y][x] != base[y][x]]
    eye = getattr(img, 'eye', None)
    if not diff and not eye: return None
    comps = components(diff)
    ph = [rng.random() for _ in comps]
    n = 12 if mode == 'flicker' else 20
    on = [[rng.random() < 0.55 for _ in range(n)] for _ in comps]
    frames = []
    for i in range(n):
        fr = [r[:] for r in base]
        for ci, comp in enumerate(comps):
            if mode == 'flicker': a = 1.0 if on[ci][i] else 0.12
            elif mode == 'twinkle': a = 0.15 + 0.85 * max(0.0, math.sin(2 * math.pi * (i / n + ph[ci]))) ** 2
            else: a = 0.3 + 0.7 * (0.5 + 0.5 * math.sin(2 * math.pi * (i / n + ph[ci] * 0.3)))
            for (x, y) in comp: fr[y][x] = mix(base[y][x], fin[y][x], a)
        if eye and i in (n - 3, n - 2):
            for (x, y, c) in eye: fr[y][x] = c[:3] + (255,)
        frames.append(fr)
    return frames, (2 if mode == 'flicker' else 3), mode != 'flicker'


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

    def save_tex(img, rel, tid):
        mode = ANIM.get(tid)
        res = animate(img, mode, rel) if mode else None
        if not res:
            save(img, rel)
            return
        frames, ft, interp = res
        save(Img(img.w, img.h * len(frames), [row for fr in frames for row in fr]), rel)
        anim = {'frametime': ft}
        if interp: anim['interpolate'] = True
        js({'animation': anim}, rel + '.mcmeta')

    def disp(kind, tid, parent, grip):
        k = GIANT.get((kind, tid))
        return {'display': giant_display(parent, k, grip)} if k else None

    def simple_item(key, mid=None):
        js({'model': {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + (mid or key)}}, f'items/skin/{key}.json')

    previews = {}
    for kind, ids in KINDS.items():
        for tid in ids:
            th = THEMES.get(tid)
            key = f'{kind}_{tid}'
            if kind in TOOL_TEMPLATE or kind == 'mace':
                parent = 'item/handheld_mace' if kind == 'mace' else 'item/handheld'
                if tid in SHAPES:
                    img = make_shape(kind, tid, th); grip = SHAPES[tid]().xy(1.5, 0)
                else:
                    img = make_mace(tid, th) if kind == 'mace' else make_tool(kind, tid, th); grip = (3.0, 13.0)
                save_tex(img, f'textures/item/skin/{key}.png', tid)
                model(key, 'minecraft:' + parent, extra=disp(kind, tid, parent, grip)); simple_item(key); previews[key] = img
            elif kind in ('spear', 'trident'):
                if kind == 'spear':
                    icon, hand = make_spear(tid, th)
                    swap = 1.95
                else:
                    icon = make_trident(tid, th)
                    if tid in ('coral', 'thunder'): trident_decorate(icon, icon.gmap, th, tid)
                    hand = None; swap = 1.0
                save_tex(icon, f'textures/item/skin/{key}.png', tid)
                model(key, 'minecraft:item/generated')
                if hand is not None:
                    save_tex(hand, f'textures/item/skin/{key}_in_hand.png', tid)
                    model(key + '_in_hand', 'minecraft:item/spear_in_hand')
                else:
                    save(make_trident_3d(tid, th), f'textures/item/skin/{key}_3d.png')
                    write_trident_models(js, key)
                item = {'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context',
                                  'cases': [{'when': ['gui', 'ground', 'fixed', 'on_shelf'], 'model': {'type': 'minecraft:model', 'model': 'starfall:item/skin/' + key}}],
                                  'fallback': {'type': 'minecraft:model', 'model': f'starfall:item/skin/{key}_in_hand'}}}
                if kind == 'trident':
                    item['model']['fallback'] = {'type': 'minecraft:condition', 'property': 'minecraft:using_item',
                                                 'on_false': {'type': 'minecraft:model', 'model': f'starfall:item/skin/{key}_in_hand'},
                                                 'on_true': {'type': 'minecraft:model', 'model': f'starfall:item/skin/{key}_throwing'}}
                if swap != 1.0: item['swap_animation_scale'] = swap
                js(item, f'items/skin/{key}.json'); previews[key] = icon
            elif kind == 'bow':
                fr = make_frames(['bow', 'bow_pulling_0', 'bow_pulling_1', 'bow_pulling_2'], tid, th, key)
                for n, img in fr.items():
                    k2 = key + n[3:]
                    save_tex(img, f'textures/item/skin/{k2}.png', tid)
                    model(k2, 'minecraft:item/bow', extra=disp(kind, tid, 'item/bow', (4.5, 5.0)))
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
                    save_tex(img, f'textures/item/skin/{k2}.png', tid)
                    model(k2, 'minecraft:item/crossbow', extra=disp(kind, tid, 'item/crossbow', (4.0, 11.0)))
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
                img = make_totem_placeholder(); save(img, f'textures/item/skin/{key}_skin.png')
                write_totem_model(js, key); write_totem_model(js, key, slim=True)
                simple_item(key); simple_item(key + '_slim'); previews[key] = img
    write_java(out)
    write_previews(out, previews)
    print(len(previews), 'skins')


def make_trident_3d(tid, th):
    """The trident's entity texture (32 x 32) in the skin's colours: prongs and base are metal, the pole is the grip."""
    head = lambda x, y: y < 6 and not (x >= 12)
    img, g, f = recolor(vanilla('entity/trident'), lambda p, x, y: 'metal' if head(x, y) else 'grip', th)
    return finish(img, g, f, th, 'trident3d' + tid, 0.6)


def write_trident_models(js, key):
    """A 3D trident shaped like vanilla's (TridentEntityModel), so it looks and sits in the hand the same way.
    The special trident renderer draws the model flipped (scale 1, -1, -1) in the same frame as json models; json
    coordinates must stay within -16..32, so the model is built at half size around the centre and the displays
    are scaled up twice."""
    t = 'starfall:item/skin/' + key + '_3d'
    def cub(name, uv, x, y, z, w, h, d):
        # model box -> flipped item space (pixels) -> half size around 8
        x0, x1, y0, y1, z0, z1 = x, x + w, -(y + h), -y, -(z + d), -z
        hv = lambda c: round(8 + (c - 8) / 2, 4)
        u, v = uv
        q = lambda a, b, c2, d2: [a / 2, b / 2, c2 / 2, d2 / 2]   # 32 px texture -> 0..16 uv
        k, l, m, n, o = u + d, u + d + w, u + d + w + w, u + d + w + d, u + d + w + d + w
        p, qq, r = v, v + d, v + d + h
        faces = {'south': {'uv': q(k, qq, l, r)}, 'north': {'uv': q(n, qq, o, r)}, 'west': {'uv': q(u, qq, k, r)},
                 'east': {'uv': q(l, qq, n, r)}, 'up': {'uv': q(k, p, l, qq)}, 'down': {'uv': q(l, qq, m, p)}}
        for fc in faces.values(): fc['texture'] = '#0'
        return {'name': name, 'from': [hv(x0), hv(y0), hv(z0)], 'to': [hv(x1), hv(y1), hv(z1)], 'faces': faces}
    els = [cub('pole', (0, 6), -0.5, 2, -0.5, 1, 25, 1), cub('base', (4, 0), -1.5, 0, -0.5, 3, 2, 1),
           cub('left_spike', (4, 3), -2.5, -3, -0.5, 1, 4, 1), cub('middle_spike', (0, 0), -0.5, -4, -0.5, 1, 4, 1),
           cub('right_spike', (4, 3), 1.5, -3, -0.5, 1, 4, 1)]
    def doubled(name):
        d = json.loads(JAR.read(f'assets/minecraft/models/item/{name}.json'))['display']
        return {k2: dict(e, scale=[c * 2 for c in e.get('scale', [1, 1, 1])]) for k2, e in d.items() if k2.startswith(('thirdperson', 'firstperson'))}
    for suffix, vanilla_name in (('_in_hand', 'trident_in_hand'), ('_throwing', 'trident_throwing')):
        js({'gui_light': 'front', 'textures': {'0': t, 'particle': t}, 'elements': els, 'display': doubled(vanilla_name)},
           f'models/item/skin/{key}{suffix}.json')


def write_shield_models(js, key):
    t = 'starfall:item/skin/' + key
    u = lambda x0, y0, x1, y1: [x0 / 4, y0 / 4, x1 / 4, y1 / 4]   # 64x64 layout of the shield texture, in model units
    plate = {'from': [-6, -11, 1], 'to': [6, 11, 2], 'faces': {
        'south': {'uv': u(1, 1, 13, 23), 'texture': '#0'}, 'north': {'uv': u(14, 1, 26, 23), 'texture': '#0'},
        'east': {'uv': u(0, 1, 1, 23), 'texture': '#0'}, 'west': {'uv': u(13, 1, 14, 23), 'texture': '#0'},
        'up': {'uv': u(1, 0, 13, 1), 'texture': '#0'}, 'down': {'uv': u(13, 0, 25, 1), 'texture': '#0'}}}
    handle = {'from': [-1, -3, -5], 'to': [1, 3, 1], 'faces': {f: {'uv': u(26, 6, 32, 12) if f in ('east', 'west') else u(32, 6, 34, 12) if f in ('north', 'south') else u(32, 0, 34, 6), 'texture': '#0'}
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
