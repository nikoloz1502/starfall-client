import zlib, struct
def write(path, w, h, px):
    """px: list of rows, each a list of (r,g,b,a)"""
    raw = b''.join(b'\x00' + bytes(c for p in row for c in p) for row in px)
    def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))
def hexc(s, a=255):
    s = s.lstrip('#'); return (int(s[0:2],16), int(s[2:4],16), int(s[4:6],16), a)
def mix(a, b, t):
    return tuple(round(a[i] + (b[i]-a[i])*t) for i in range(3)) + (255,)
def upscale(px, k, bg=(40,40,48,255)):
    out=[]
    for row in px:
        r=[]
        for p in row:
            q = p if p[3] else bg
            r += [q]*k
        out += [r]*k
    return out
