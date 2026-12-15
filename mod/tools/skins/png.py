"""Tiny PNG reader/writer (RGBA), no dependencies."""
import zlib, struct


def write(path, w, h, px):
    raw = b''.join(b'\x00' + bytes(c for p in row for c in p) for row in px)

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    with open(path, 'wb') as f:
        f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def read(data):
    """PNG bytes -> (w, h, rows of (r,g,b,a)). Handles RGBA, RGB, palette and grey, any bit depth <= 8."""
    i = 8; w = h = 0; idat = b''; ct = 6; bd = 8; pal = None; trns = None
    while i < len(data):
        n = struct.unpack('>I', data[i:i + 4])[0]; t = data[i + 4:i + 8]; c = data[i + 8:i + 8 + n]; i += 12 + n
        if t == b'IHDR': w, h, bd, ct = struct.unpack('>IIBB', c[:10])
        elif t == b'PLTE': pal = [tuple(c[j:j + 3]) for j in range(0, len(c), 3)]
        elif t == b'tRNS': trns = c
        elif t == b'IDAT': idat += c
    ch = {6: 4, 2: 3, 3: 1, 4: 2, 0: 1}[ct]
    raw = zlib.decompress(idat); bpp = max(1, ch * bd // 8); st = (w * ch * bd + 7) // 8
    rows = []; prev = bytearray(st); o = 0
    for y in range(h):
        f = raw[o]; line = bytearray(raw[o + 1:o + 1 + st]); o += 1 + st
        for x in range(st):
            a = line[x - bpp] if x >= bpp else 0; b = prev[x]; cc = prev[x - bpp] if x >= bpp else 0
            if f == 1: line[x] = (line[x] + a) & 255
            elif f == 2: line[x] = (line[x] + b) & 255
            elif f == 3: line[x] = (line[x] + (a + b) // 2) & 255
            elif f == 4:
                pp = a + b - cc; pa, pb, pc = abs(pp - a), abs(pp - b), abs(pp - cc)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else cc)) & 255
        prev = line; r = []
        for x in range(w):
            if ct == 6: r.append(tuple(line[x * 4:x * 4 + 4]))
            elif ct == 2: r.append(tuple(line[x * 3:x * 3 + 3]) + (255,))
            elif ct == 3:
                q = (line[x * bd // 8] >> (8 - bd - (x * bd % 8))) & ((1 << bd) - 1) if bd < 8 else line[x]
                r.append(pal[q] + ((trns[q] if trns and q < len(trns) else 255),))
            elif ct == 4: r.append((line[2 * x],) * 3 + (line[2 * x + 1],))
            else:
                q = (line[x * bd // 8] >> (8 - bd - (x * bd % 8))) & ((1 << bd) - 1) if bd < 8 else line[x]
                q = q * 255 // ((1 << bd) - 1); r.append((q, q, q, 255))
        rows.append(r)
    return w, h, rows


def hexc(s, a=255):
    s = s.lstrip('#'); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (a[3] if len(a) > 3 else 255,)
